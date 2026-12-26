package com.hrk.myfinance

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.hrk.myfinance.data.local.AppDatabase
import com.hrk.myfinance.data.local.entity.SyncOpType
import com.hrk.myfinance.data.local.entity.SyncStatus
import com.hrk.myfinance.data.preferences.SettingsDataStore
import com.hrk.myfinance.data.remote.FinanceApiService
import com.hrk.myfinance.data.remote.NetworkModule
import com.hrk.myfinance.data.repository.BhavcopyRepository
import com.hrk.myfinance.data.repository.BhavcopyUploadOutcome
import com.hrk.myfinance.data.repository.PortfolioRepository
import com.hrk.myfinance.data.repository.StagedBhavcopy
import com.hrk.myfinance.data.repository.SyncBatchOutcome
import com.hrk.myfinance.data.repository.SyncRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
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
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
class BhavcopySyncTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var server: MockWebServer
    private lateinit var portfolioRepo: PortfolioRepository
    private lateinit var bhavcopyRepo: BhavcopyRepository
    private lateinit var syncRepo: SyncRepository
    private val dbName = "custom_quicken_fy26_27"

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        server = MockWebServer()
        server.start()
        val moshi = NetworkModule.createMoshi()
        val client = OkHttpClient.Builder()
            .connectTimeout(1, TimeUnit.SECONDS)
            .readTimeout(1, TimeUnit.SECONDS)
            .writeTimeout(1, TimeUnit.SECONDS)
            .build()
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(FinanceApiService::class.java)

        val settings = SettingsDataStore(context)
        portfolioRepo = PortfolioRepository(db, api, settings)
        bhavcopyRepo = BhavcopyRepository(context, db, api, moshi, portfolioRepo)
        syncRepo = SyncRepository(db, api, moshi, portfolioRepo)
    }

    @After
    fun teardown() {
        db.close()
        server.shutdown()
        File(context.filesDir, "bhavcopy").deleteRecursively()
    }

    private fun createTempBhavcopy(): StagedBhavcopy {
        val dir = File(context.filesDir, "bhavcopy/$dbName").apply { mkdirs() }
        val file = File(dir, "cm25DEC2026bhav.csv").apply {
            writeText("SYMBOL,SERIES,CLOSE,PREVCLOSE,HIGH,LOW,TIMESTAMP\nINFY,EQ,1600,1550,1610,1540,25-DEC-2026\n")
        }
        return StagedBhavcopy(
            localPath = file.absolutePath,
            originalName = "cm25DEC2026bhav.csv",
            mimeType = "text/csv",
        )
    }

    @Test
    fun offlineBhavcopy_queuesPendingAndSyncsOnReconnectWithCleanup() = runTest {
        val staged = createTempBhavcopy()
        val outcome = bhavcopyRepo.uploadOrQueueBhavcopy(dbName, staged, isOnline = false)

        assertTrue(outcome is BhavcopyUploadOutcome.Queued)
        assertTrue(File(staged.localPath).exists())

        val queued = db.syncQueueDao().observeAll().first()
        assertEquals(1, queued.size)
        assertEquals(SyncOpType.UPLOAD_BHAVCOPY, queued[0].operationType)
        assertEquals(SyncStatus.PENDING, queued[0].status)
        assertEquals(dbName, queued[0].targetDb)

        // Reconnect: /bhavcopy-upload succeeds, followed by /investments/consolidated + /investments/indices refresh
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"success":true,"updated_count":1,"historical_archived_count":1,"trade_date":"2026-12-25","price_date":"2026-12-25"}"""),
        )
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"holdings":[],"portfolio_xirr":null}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{}"""))

        val batchOutcome = syncRepo.processQueueFifo()
        assertEquals(SyncBatchOutcome.AllDone, batchOutcome)

        val uploadReq = server.takeRequest()
        assertEquals("/bhavcopy-upload", uploadReq.path)
        assertEquals(dbName, uploadReq.getHeader("X-Database-Name"))
        assertTrue(uploadReq.body.readUtf8().contains("name=\"file\""))

        assertTrue(db.syncQueueDao().observeAll().first().isEmpty())
        assertFalse(File(staged.localPath).exists())
    }

    @Test
    fun bhavcopyTimeout_marksNeedsVerifyWithoutDeletingFile() = runTest {
        val staged = createTempBhavcopy()
        bhavcopyRepo.uploadOrQueueBhavcopy(dbName, staged, isOnline = false)

        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))

        syncRepo.processQueueFifo()

        val items = db.syncQueueDao().observeAll().first()
        assertEquals(1, items.size)
        assertEquals(SyncStatus.NEEDS_VERIFY, items[0].status)
        assertTrue(File(staged.localPath).exists())
    }
}
