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
