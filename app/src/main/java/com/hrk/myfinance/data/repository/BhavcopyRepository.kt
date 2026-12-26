package com.hrk.myfinance.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.hrk.myfinance.data.local.AppDatabase
import com.hrk.myfinance.data.local.entity.SyncOpType
import com.hrk.myfinance.data.local.entity.SyncQueueEntity
import com.hrk.myfinance.data.local.entity.SyncStatus
import com.hrk.myfinance.data.remote.FinanceApiService
import com.hrk.myfinance.data.remote.dto.QueuedTransactionPayload
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.UUID

data class StagedBhavcopy(
    val localPath: String,
    val originalName: String,
    val mimeType: String,
)

sealed class BhavcopyUploadOutcome {
    data class Uploaded(val updatedCount: Int, val tradeDate: String?, val priceDate: String?) : BhavcopyUploadOutcome()
    data class Queued(val message: String) : BhavcopyUploadOutcome()
    data class Failed(val message: String) : BhavcopyUploadOutcome()
}

class BhavcopyRepository(
    private val context: Context,
    private val db: AppDatabase,
    private val api: FinanceApiService,
    private val moshi: Moshi,
    private val portfolioRepository: PortfolioRepository,
) {
    private val queueDao = db.syncQueueDao()
    private val payloadAdapter = moshi.adapter(QueuedTransactionPayload::class.java)

    suspend fun stageBhavcopyUri(dbName: String, uri: Uri): Result<StagedBhavcopy> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            var displayName = "bhavcopy.csv"
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                    }
                }
            }
            val rawMime = resolver.getType(uri).orEmpty()
            val ext = when {
                displayName.lowercase(Locale.ROOT).endsWith(".zip") || rawMime.contains("zip") -> "zip"
                else -> "csv"
            }
            val mimeType = if (ext == "zip") "application/zip" else "text/csv"
            val safeDb = dbName.replace(Regex("""[^a-zA-Z0-9_\-]"""), "_")
            val dir = File(context.filesDir, "bhavcopy/$safeDb").apply { mkdirs() }
            val dest = File(dir, "${UUID.randomUUID()}.$ext")
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output)
                }
            } ?: error("Unable to read selected Bhavcopy file")
            StagedBhavcopy(
                localPath = dest.absolutePath,
                originalName = displayName,
                mimeType = mimeType,
            )
        }
    }

    suspend fun uploadOrQueueBhavcopy(
        dbName: String,
        staged: StagedBhavcopy,
        isOnline: Boolean,
    ): BhavcopyUploadOutcome = withContext(Dispatchers.IO) {
        val file = File(staged.localPath)
        if (!file.exists()) {
            return@withContext BhavcopyUploadOutcome.Failed("Staged Bhavcopy file missing")
        }

        if (!isOnline) {
            enqueueBhavcopy(dbName, staged)
            return@withContext BhavcopyUploadOutcome.Queued("Bhavcopy queued for sync")
        }

        try {
            val reqBody = file.asRequestBody(staged.mimeType.toMediaTypeOrNull())
            val part = MultipartBody.Part.createFormData("file", staged.originalName, reqBody)
            val res = api.uploadBhavcopy(dbName, part)
            if (res.isSuccessful) {
                val body = res.body()
                if (body?.success == true) {
                    runCatching { portfolioRepository.refreshPortfolio(dbName) }
                    runCatching { file.delete() }
                    return@withContext BhavcopyUploadOutcome.Uploaded(
                        updatedCount = body.updatedCount,
                        tradeDate = body.tradeDate,
                        priceDate = body.priceDate,
                    )
                } else {
                    runCatching { file.delete() }
                    return@withContext BhavcopyUploadOutcome.Failed(
                        body?.message ?: body?.error ?: "Bhavcopy upload rejected by server",
                    )
                }
            } else if (res.code() in 400..499 && res.code() != 401 && res.code() != 403) {
                val errTxt = res.errorBody()?.string()?.take(160).orEmpty()
                runCatching { file.delete() }
                return@withContext BhavcopyUploadOutcome.Failed("HTTP ${res.code()}${if (errTxt.isNotBlank()) ": $errTxt" else ""}")
            } else {
                enqueueBhavcopy(dbName, staged)
                return@withContext BhavcopyUploadOutcome.Queued("Server unavailable (${res.code()}) — Bhavcopy queued for sync")
            }
        } catch (_: IOException) {
            enqueueBhavcopy(dbName, staged)
            return@withContext BhavcopyUploadOutcome.Queued("Bhavcopy queued for sync")
        } catch (t: Throwable) {
            runCatching { file.delete() }
            return@withContext BhavcopyUploadOutcome.Failed(t.message ?: "Bhavcopy upload error")
        }
    }

    private suspend fun enqueueBhavcopy(dbName: String, staged: StagedBhavcopy) {
        val payload = QueuedTransactionPayload(
            accountId = 0L,
            accountName = "Portfolio",
            date = "",
            payee = staged.originalName,
            localBhavcopyPath = staged.localPath,
            bhavcopyFileName = staged.originalName,
            bhavcopyMimeType = staged.mimeType,
        )
        queueDao.insert(
            SyncQueueEntity(
                clientUuid = UUID.randomUUID().toString(),
                targetDb = dbName,
                operationType = SyncOpType.UPLOAD_BHAVCOPY,
                accountId = 0L,
                splitGroupCode = null,
                payloadJson = payloadAdapter.toJson(payload),
                status = SyncStatus.PENDING,
            ),
        )
    }
}
