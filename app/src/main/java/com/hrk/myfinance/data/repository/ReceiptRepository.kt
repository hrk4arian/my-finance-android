package com.hrk.myfinance.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import androidx.room.withTransaction
import com.hrk.myfinance.data.local.AppDatabase
import com.hrk.myfinance.data.local.entity.SyncOpType
import com.hrk.myfinance.data.local.entity.SyncQueueEntity
import com.hrk.myfinance.data.local.entity.SyncStatus
import com.hrk.myfinance.data.remote.dto.AccountAttachmentDto
import com.hrk.myfinance.data.remote.dto.AttachmentDto
import com.hrk.myfinance.data.remote.dto.QueuedTransactionPayload
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import java.io.File
import java.util.UUID

data class StagedReceipt(
    val file: File,
    val originalName: String,
    val mimeType: String,
)

class ReceiptRepository(
    private val context: Context,
    private val db: AppDatabase,
    private val moshi: Moshi,
) {
    private val txnDao = db.transactionDao()
    private val queueDao = db.syncQueueDao()
    private val payloadAdapter = moshi.adapter(QueuedTransactionPayload::class.java)
    private val attachmentListAdapter = moshi.adapter<List<AttachmentDto>>(
        Types.newParameterizedType(List::class.java, AttachmentDto::class.java),
    )
    private val accountAttachmentListAdapter = moshi.adapter<List<AccountAttachmentDto>>(
        Types.newParameterizedType(List::class.java, AccountAttachmentDto::class.java),
    )

    private fun accountAttachmentsDir(dbName: String): File =
        File(context.filesDir, "account_attachments/$dbName").apply { if (!exists()) mkdirs() }

    private fun attachmentFilesCacheDir(dbName: String): File =
        File(context.filesDir, "attachment_files/$dbName").apply { if (!exists()) mkdirs() }

    fun getCachedAttachmentFile(dbName: String, filename: String): File? {
        val safeName = filename.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val file = File(attachmentFilesCacheDir(dbName), safeName)
        return if (file.exists() && file.length() > 0L) file else null
    }

    suspend fun downloadAndCacheAttachment(
        dbName: String,
        api: com.hrk.myfinance.data.remote.FinanceApiService,
        baseUrl: String,
        remotePath: String,
        filename: String,
    ): Result<File> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val existing = getCachedAttachmentFile(dbName, filename)
            if (existing != null) return@runCatching existing
            val cleanBase = baseUrl.trimEnd('/')
            val fullUrl = if (remotePath.startsWith("http://") || remotePath.startsWith("https://")) {
                remotePath
            } else {
                "$cleanBase/${remotePath.trimStart('/')}"
            }
            val res = api.downloadFileByUrl(dbName, fullUrl)
            if (!res.isSuccessful) error("Server returned HTTP ${res.code()}")
            val body = res.body() ?: error("Empty attachment body")
            val safeName = filename.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val outFile = File(attachmentFilesCacheDir(dbName), safeName)
            try {
                body.byteStream().use { input ->
                    outFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                if (outFile.length() == 0L) {
                    outFile.delete()
                    error("Downloaded file was empty")
                }
            } catch (t: Throwable) {
                outFile.delete()
                throw t
            }
            outFile
        }
    }

    fun openFileSafely(file: File, mimeType: String): Result<Unit> = runCatching {
        if (!file.exists()) error("Cached file not found on device")
        val intent = openFileIntent(file, mimeType)
        context.startActivity(intent)
    }

    fun inferMimeType(filename: String, fallback: String? = null): String {
        if (!fallback.isNullOrBlank() && fallback != "application/octet-stream") return fallback
        val ext = filename.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "pdf" -> "application/pdf"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "txt", "csv" -> "text/plain"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        }
    }

    fun getCachedAccountAttachments(dbName: String, accountId: Long): List<AccountAttachmentDto> {
        val file = File(accountAttachmentsDir(dbName), "$accountId.json")
        if (!file.exists()) return emptyList()
        return runCatching {
            accountAttachmentListAdapter.fromJson(file.readText()).orEmpty()
        }.getOrDefault(emptyList())
    }

    fun saveCachedAccountAttachments(dbName: String, accountId: Long, list: List<AccountAttachmentDto>) {
        val file = File(accountAttachmentsDir(dbName), "$accountId.json")
        file.writeText(accountAttachmentListAdapter.toJson(list))
    }

    fun getAllCachedAccountAttachmentCounts(dbName: String): Map<Long, Int> {
        val dir = accountAttachmentsDir(dbName)
        val result = mutableMapOf<Long, Int>()
        dir.listFiles()?.forEach { f ->
            if (f.extension == "json") {
                val accId = f.nameWithoutExtension.toLongOrNull() ?: return@forEach
                val count = runCatching {
                    accountAttachmentListAdapter.fromJson(f.readText()).orEmpty().size
                }.getOrDefault(0)
                if (count > 0) result[accId] = count
            }
        }
        return result
    }

    private fun receiptsDir(dbName: String): File =
        File(context.filesDir, "receipts/$dbName").apply { if (!exists()) mkdirs() }

    fun stageUri(dbName: String, uri: Uri): Result<StagedReceipt> = runCatching {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri) ?: "application/octet-stream"
        val displayName = queryDisplayName(uri) ?: "receipt_${System.currentTimeMillis()}"
        val ext = resolveExtension(displayName, mime)
        val outFile = File(receiptsDir(dbName), "${UUID.randomUUID()}.$ext")

        resolver.openInputStream(uri)?.use { input ->
            outFile.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: error("Unable to read selected file")

        StagedReceipt(file = outFile, originalName = displayName, mimeType = mime)
    }

    suspend fun enqueueReceiptForClientUuid(
        dbName: String,
        parentClientUuid: String,
        accountId: Long,
        splitGroupCode: String?,
        staged: StagedReceipt,
    ): String {
        val localId = txnDao.getByClientUuid(parentClientUuid).firstOrNull()?.localId ?: parentClientUuid
        return enqueueReceiptForTransaction(
            dbName = dbName,
            localTransactionId = localId,
            accountId = accountId,
            splitGroupCode = splitGroupCode,
            staged = staged,
        )
    }

    suspend fun enqueueReceiptForTransaction(
        dbName: String,
        localTransactionId: String,
        accountId: Long,
        splitGroupCode: String?,
        staged: StagedReceipt,
    ): String {
        val receiptUuid = UUID.randomUUID().toString()
        val newAtt = AttachmentDto(
            originalName = staged.originalName,
            filename = staged.file.name,
            path = null,
            localPath = staged.file.absolutePath,
            mimeType = staged.mimeType,
            pendingUpload = true,
            clientUuid = receiptUuid,
        )

        db.withTransaction {
            val targetRows = if (!splitGroupCode.isNullOrBlank()) {
                txnDao.getSplitGroupRows(dbName, accountId, splitGroupCode)
            } else {
                listOfNotNull(txnDao.getByLocalId(localTransactionId))
            }

            if (targetRows.isNotEmpty()) {
                val updated = targetRows.map { row ->
                    val existing = parseAttachments(row.attachmentsJson)
                    row.copy(
                        attachmentsJson = attachmentListAdapter.toJson(existing + newAtt),
                        localUpdatedAt = System.currentTimeMillis(),
                    )
                }
                txnDao.upsertAll(updated)
            }

            val payload = QueuedTransactionPayload(
                accountId = accountId,
                accountName = "",
                date = targetRows.firstOrNull()?.date.orEmpty(),
                payee = targetRows.firstOrNull()?.payee.orEmpty(),
                splitGroupCode = splitGroupCode,
                localTransactionId = localTransactionId,
                localReceiptPath = staged.file.absolutePath,
                receiptOriginalName = staged.originalName,
                receiptMimeType = staged.mimeType,
            )

            queueDao.insert(
                SyncQueueEntity(
                    clientUuid = receiptUuid,
                    targetDb = dbName,
                    operationType = SyncOpType.UPLOAD_RECEIPT,
                    accountId = accountId,
                    splitGroupCode = splitGroupCode,
                    payloadJson = payloadAdapter.toJson(payload),
                    status = SyncStatus.PENDING,
                ),
            )
        }
        return receiptUuid
    }

    fun parseAttachments(json: String?): List<AttachmentDto> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching { attachmentListAdapter.fromJson(json).orEmpty() }.getOrDefault(emptyList())
    }

    fun openFileIntent(file: File, mimeType: String): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun shareFileIntent(file: File, mimeType: String, title: String): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return c.getString(idx)
            }
        }
        return uri.lastPathSegment
    }

    private fun resolveExtension(displayName: String, mimeType: String): String {
        val fromName = displayName.substringAfterLast('.', "").lowercase().filter { it.isLetterOrDigit() }
        if (fromName.isNotBlank() && fromName.length <= 5) return fromName
        return MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)?.lowercase() ?: "bin"
    }
}
