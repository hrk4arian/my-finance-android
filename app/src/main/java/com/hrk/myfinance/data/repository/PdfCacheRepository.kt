package com.hrk.myfinance.data.repository

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.hrk.myfinance.data.local.AppDatabase
import com.hrk.myfinance.data.local.entity.CachedPdfEntity
import com.hrk.myfinance.data.remote.FinanceApiService
import java.io.File

class PdfCacheRepository(
    private val context: Context,
    private val db: AppDatabase,
    private val api: FinanceApiService,
) {
    private val pdfDao = db.cachedPdfDao()

    private fun pdfDir(): File =
        File(context.filesDir, "pdfs").apply { if (!exists()) mkdirs() }

    fun buildLedgerCacheKey(
        ledgerName: String,
        startDate: String?,
        endDate: String?,
        memberFilter: String?,
        search: String?,
        viewMode: String,
    ): String = listOf(
        "LEDGER",
        ledgerName.trim(),
        startDate.orEmpty(),
        endDate.orEmpty(),
        memberFilter.orEmpty(),
        search.orEmpty(),
        viewMode,
    ).joinToString("|")

    fun buildRegisterCacheKey(
        accountId: Long,
        startDate: String?,
        endDate: String?,
        search: String?,
        bw: Boolean,
    ): String = listOf(
        "REGISTER",
        accountId.toString(),
        startDate.orEmpty(),
        endDate.orEmpty(),
        search.orEmpty(),
        bw.toString(),
    ).joinToString("|")

    suspend fun getCachedFile(dbName: String, cacheKey: String): File? {
        val entry = pdfDao.getByKey(dbName, cacheKey) ?: return null
        val file = File(entry.filePath)
        return if (file.exists() && file.length() > 0L) file else null
    }

    suspend fun fetchOrGetCachedLedgerPdf(
        dbName: String,
        ledgerName: String,
        startDate: String?,
        endDate: String?,
        memberFilter: String?,
        search: String?,
        viewMode: String,
    ): Result<File> {
        val cacheKey = buildLedgerCacheKey(ledgerName, startDate, endDate, memberFilter, search, viewMode)
        return runCatching {
            val res = api.downloadAccountLedgerPdf(
                dbName = dbName,
                dbQuery = dbName,
                accountName = ledgerName.takeIf { it.isNotBlank() && it != "All Ledgers" },
                startDate = startDate?.takeIf { it.isNotBlank() },
                endDate = endDate?.takeIf { it.isNotBlank() },
                member = memberFilter?.takeIf { it.isNotBlank() && it != "All" },
                search = search?.takeIf { it.isNotBlank() },
                viewMode = viewMode,
            )
            if (!res.isSuccessful) error("Ledger PDF HTTP ${res.code()}")
            val bytes = res.body()?.bytes() ?: error("Empty PDF response")
            val safeName = ledgerName.replace(Regex("[^A-Za-z0-9_-]+"), "_").ifBlank { "All" }
            val outFile = File(pdfDir(), "Ledger_${dbName}_${safeName}_${viewMode}.pdf")
            outFile.writeBytes(bytes)
            pdfDao.upsert(CachedPdfEntity(dbName, cacheKey, "LEDGER", outFile.absolutePath))
            outFile
        }.recoverCatching { err ->
            getCachedFile(dbName, cacheKey) ?: throw IllegalStateException(
                "Offline and no cached Ledger PDF found (${err.message ?: "network error"}).",
            )
        }
    }

    suspend fun fetchOrGetCachedRegisterPdf(
        dbName: String,
        accountId: Long,
        accountName: String,
        startDate: String?,
        endDate: String?,
        search: String?,
        bw: Boolean = true,
    ): Result<File> {
        val cacheKey = buildRegisterCacheKey(accountId, startDate, endDate, search, bw)
        return runCatching {
            val res = api.downloadBankingRegisterPdf(
                dbName = dbName,
                accountId = accountId,
                dbQuery = dbName,
                startDate = startDate?.takeIf { it.isNotBlank() },
                endDate = endDate?.takeIf { it.isNotBlank() },
                search = search?.takeIf { it.isNotBlank() },
                bw = bw,
            )
            if (!res.isSuccessful) error("Register PDF HTTP ${res.code()}")
            val bytes = res.body()?.bytes() ?: error("Empty PDF response")
            val safeName = accountName.replace(Regex("[^A-Za-z0-9_-]+"), "_").ifBlank { "Account_$accountId" }
            val outFile = File(pdfDir(), "Register_${dbName}_${safeName}.pdf")
            outFile.writeBytes(bytes)
            pdfDao.upsert(CachedPdfEntity(dbName, cacheKey, "BANKING_REGISTER", outFile.absolutePath))
            outFile
        }.recoverCatching { err ->
            getCachedFile(dbName, cacheKey) ?: throw IllegalStateException(
                "Offline and no cached Register PDF found (${err.message ?: "network error"}).",
            )
        }
    }

    fun openPdf(file: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun sharePdf(file: File, title: String): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
