package com.hrk.myfinance

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.hrk.myfinance.data.local.AppDatabase
import com.hrk.myfinance.data.local.entity.CachedPdfEntity
import com.hrk.myfinance.data.remote.FinanceApiService
import com.hrk.myfinance.data.remote.NetworkModule
import com.hrk.myfinance.data.repository.PdfCacheRepository
import com.hrk.myfinance.ui.components.ReconciliationDisplayHelper
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.File

@RunWith(RobolectricTestRunner::class)
class ReconciliationDisplayTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var server: MockWebServer
    private lateinit var pdfRepo: PdfCacheRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        server = MockWebServer()
        server.start()
        val moshi = NetworkModule.createMoshi()
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient())
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(FinanceApiService::class.java)
        pdfRepo = PdfCacheRepository(context, db, api)
    }

    @After
    fun tearDown() {
        db.close()
        server.shutdown()
    }

    @Test
    fun reconciliationDisplay_doesNotFabricateVerifiedLabelsWhenUnreconciled() {
        val unrecRef = ReconciliationDisplayHelper.resolveReferenceLabel(
            isReconciled = false,
            bankRefNo = null,
            splitId = null,
            serverId = 456L,
        )
        assertEquals("TXN-456", unrecRef)

        val unrecSub = ReconciliationDisplayHelper.resolveReconciledHeaderSubtitle(456L, isReconciled = false)
        assertTrue(unrecSub.contains("Unreconciled"))
        assertFalse(unrecSub.contains("Verified"))
        assertFalse(unrecSub.contains("Matched"))

        val recRef = ReconciliationDisplayHelper.resolveReferenceLabel(
            isReconciled = true,
            bankRefNo = "HDFCR520261225",
            splitId = null,
            serverId = 456L,
        )
        assertEquals("HDFCR520261225", recRef)
    }

    @Test
    fun pdfCache_fallsBackToLocalCachedFileWhenOffline() = runTest {
        val cacheKey = pdfRepo.buildRegisterCacheKey(1L, null, null, null, true)
        val cachedFile = File(context.filesDir, "pdfs/Register_test.pdf").apply {
            parentFile?.mkdirs()
            writeBytes("%PDF-1.4\n%cached".toByteArray())
        }
        db.cachedPdfDao().upsert(CachedPdfEntity("custom_quicken_fy26_27", cacheKey, "BANKING_REGISTER", cachedFile.absolutePath))

        // Simulate server 500 / offline error -> falls back to cached file
        server.enqueue(MockResponse().setResponseCode(500))
        val res = pdfRepo.fetchOrGetCachedRegisterPdf(
            dbName = "custom_quicken_fy26_27",
            accountId = 1L,
            accountName = "HDFC",
            startDate = null,
            endDate = null,
            search = null,
            bw = true,
        )
        assertTrue(res.isSuccess)
        assertEquals(cachedFile.absolutePath, res.getOrNull()?.absolutePath)
    }
}
