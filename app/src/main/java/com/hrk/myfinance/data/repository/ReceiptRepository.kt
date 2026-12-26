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

data class AttachmentDownloadOutcome(
    val file: File,
    val wasUpdated: Boolean,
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

    private val etagPrefs by lazy {
        context.getSharedPreferences("attachment_etags", Context.MODE_PRIVATE)
    }

    private fun etagKey(dbName: String, filename: String): String {
        val safeName = filename.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return "$dbName::$safeName"
    }

    fun getStoredEtag(dbName: String, filename: String): String? =
        etagPrefs.getString(etagKey(dbName, filename), null)?.takeIf { it.isNotBlank() }

    fun saveStoredEtag(dbName: String, filename: String, etag: String?) {
        val clean = etag?.trim()?.takeIf { it.isNotBlank() } ?: return
        etagPrefs.edit().putString(etagKey(dbName, filename), clean).apply()
    }

    fun clearStoredEtag(dbName: String, filename: String) {
        etagPrefs.edit().remove(etagKey(dbName, filename)).apply()
    }

    fun getCachedAttachmentFile(dbName: String, filename: String): File? {
        val safeName = filename.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val file = File(attachmentFilesCacheDir(dbName), safeName)
        return if (file.exists() && file.length() > 0L) file else null
    }

    fun buildEncodedAttachmentUrl(baseUrl: String, remotePath: String): String {
        if (remotePath.startsWith("http://") || remotePath.startsWith("https://")) {
            return remotePath
        }
        val cleanBase = baseUrl.trimEnd('/')
        val qIdx = remotePath.indexOf('?')
        val pathPart = if (qIdx >= 0) remotePath.substring(0, qIdx) else remotePath
        val queryPart = if (qIdx >= 0) remotePath.substring(qIdx) else ""
        val encodedPath = pathPart.trimStart('/')
            .split('/')
            .filter { it.isNotEmpty() }
            .joinToString("/") { seg ->
                val decoded = runCatching { Uri.decode(seg) }.getOrDefault(seg)
                Uri.encode(decoded)
            }
        return "$cleanBase/$encodedPath$queryPart"
    }

    suspend fun downloadAndCacheAttachment(
        dbName: String,
        api: com.hrk.myfinance.data.remote.FinanceApiService,
        baseUrl: String,
        remotePath: String,
        filename: String,
        forceValidate: Boolean = false,
    ): Result<File> = downloadAndCacheAttachmentWithOutcome(
        dbName = dbName,
        api = api,
        baseUrl = baseUrl,
        remotePath = remotePath,
        filename = filename,
        forceValidate = forceValidate,
    ).map { it.file }

    suspend fun downloadAndCacheAttachmentWithOutcome(
        dbName: String,
        api: com.hrk.myfinance.data.remote.FinanceApiService,
        baseUrl: String,
        remotePath: String,
        filename: String,
        forceValidate: Boolean = false,
    ): Result<AttachmentDownloadOutcome> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val existing = getCachedAttachmentFile(dbName, filename)
            if (!forceValidate && existing != null) {
                return@runCatching AttachmentDownloadOutcome(file = existing, wasUpdated = false)
            }

            val fullUrl = buildEncodedAttachmentUrl(baseUrl, remotePath)
            val storedEtag = if (existing != null) getStoredEtag(dbName, filename) else null
            val res = api.downloadFileByUrl(
                dbName = dbName,
                url = fullUrl,
                ifNoneMatch = storedEtag,
            )

            if (res.code() == 304 && existing != null) {
                return@runCatching AttachmentDownloadOutcome(file = existing, wasUpdated = false)
            }
            if (!res.isSuccessful) {
                error("HTTP ${res.code()} ${res.message()} ($fullUrl)")
            }

            val body = res.body() ?: error("Empty attachment body ($fullUrl)")
            val safeName = filename.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val cacheDir = attachmentFilesCacheDir(dbName)
            val outFile = File(cacheDir, safeName)
            val tempFile = File(cacheDir, "$safeName.tmp.${System.nanoTime()}")
            try {
                body.byteStream().use { input ->
                    tempFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                if (!tempFile.exists() || tempFile.length() <= 0L) {
                    tempFile.delete()
                    error("Downloaded file was empty (0 bytes)")
                }
                if (outFile.exists() && !outFile.delete()) {
                    // Overwrite in place if delete fails
                    tempFile.copyTo(outFile, overwrite = true)
                    tempFile.delete()
                } else if (!tempFile.renameTo(outFile)) {
                    tempFile.copyTo(outFile, overwrite = true)
                    tempFile.delete()
                }
                saveStoredEtag(dbName, filename, res.headers()["ETag"])
            } catch (t: Throwable) {
                tempFile.delete()
                throw t
            }
            AttachmentDownloadOutcome(file = outFile, wasUpdated = true)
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

        try {
            resolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: error("Unable to read selected file")
            if (!outFile.exists() || outFile.length() <= 0L) {
                outFile.delete()
                error("Selected file is empty (0 bytes) or unreadable")
            }
        } catch (t: Throwable) {
            outFile.delete()
            throw t
        }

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
        if (!staged.file.exists() || staged.file.length() <= 0L) {
            staged.file.delete()
            error("Cannot attach empty (0-byte) or missing file: ${staged.originalName}")
        }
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
