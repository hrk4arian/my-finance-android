package com.hrk.myfinance

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.hrk.myfinance.data.local.AppDatabase
import com.hrk.myfinance.data.local.entity.AccountEntity
import com.hrk.myfinance.data.local.entity.SyncOpType
import com.hrk.myfinance.data.local.entity.SyncStatus
import com.hrk.myfinance.data.local.entity.TransactionEntity
import com.hrk.myfinance.data.remote.FinanceApiService
import com.hrk.myfinance.data.remote.NetworkModule
import com.hrk.myfinance.data.remote.dto.QueuedTransactionPayload
import com.hrk.myfinance.data.repository.FinanceRepository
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
class SyncEngineTest {

    private lateinit var db: AppDatabase
    private lateinit var server: MockWebServer
    private lateinit var api: FinanceApiService
    private lateinit var financeRepo: FinanceRepository
    private lateinit var syncRepo: SyncRepository

    private val dbName = "custom_quicken_fy26_27"

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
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
        api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(FinanceApiService::class.java)

        financeRepo = FinanceRepository(db, api, moshi)
        syncRepo = SyncRepository(db, api, moshi)
    }

    @After
    fun tearDown() {
        db.close()
        server.shutdown()
    }

    @Test
    fun fifoSync_sendsTargetDbPerItem_andTransitionsToSynced() = runTest {
        val uuid1 = financeRepo.enqueueCreateSingle(
            dbName = "custom_quicken_fy26_27",
            payload = QueuedTransactionPayload(
                accountId = 1L,
                accountName = "HDFC",
                date = "2026-12-25",
                payee = "Blinkit",
                category = "Groceries",
                amount = -250.0,
            ),
        )
        val uuid2 = financeRepo.enqueueCreateSingle(
            dbName = "custom_quicken",
            payload = QueuedTransactionPayload(
                accountId = 1L,
                accountName = "HDFC",
                date = "2026-12-25",
                payee = "Swiggy",
                category = "Food",
                amount = -150.0,
            ),
        )

        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"status":"success","id":101}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"status":"success","id":102}"""))

        val outcome = syncRepo.processQueueFifo()
        assertEquals(SyncBatchOutcome.AllDone, outcome)

        val req1 = server.takeRequest()
        val req2 = server.takeRequest()
        assertEquals("custom_quicken_fy26_27", req1.getHeader("X-Database-Name"))
        assertEquals("custom_quicken", req2.getHeader("X-Database-Name"))

        assertTrue(syncRepo.observeQueue().first().isEmpty())
        assertEquals(101L, db.transactionDao().getByClientUuid(uuid1).first().serverId)
        assertEquals(SyncStatus.SYNCED, db.transactionDao().getByClientUuid(uuid2).first().syncStatus)
    }

    @Test
    fun syncTransitions_4xxMarksFailed_401MarksNeedsAuth_timeoutCreateMarksNeedsVerify() = runTest {
        val uuid400 = financeRepo.enqueueCreateSingle(
            dbName = dbName,
            payload = QueuedTransactionPayload(1L, "HDFC", "2026-12-25", "Bad", amount = -10.0),
        )
        val uuidTimeout = financeRepo.enqueueCreateSingle(
            dbName = dbName,
            payload = QueuedTransactionPayload(1L, "HDFC", "2026-12-25", "Timeout", amount = -20.0),
        )
        val uuid401 = financeRepo.enqueueCreateSingle(
            dbName = dbName,
            payload = QueuedTransactionPayload(1L, "HDFC", "2026-12-25", "Auth", amount = -30.0),
        )

        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"detail":"Bad category"}"""))
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"detail":"Unauthorized"}"""))

        val outcome = syncRepo.processQueueFifo()
        assertEquals(SyncBatchOutcome.BlockedNeedsAuth, outcome)

        val q400 = db.syncQueueDao().getByClientUuid(uuid400)!!
        val qTimeout = db.syncQueueDao().getByClientUuid(uuidTimeout)!!
        val q401 = db.syncQueueDao().getByClientUuid(uuid401)!!

        assertEquals(SyncStatus.FAILED, q400.status)
        assertEquals(SyncStatus.NEEDS_VERIFY, qTimeout.status)
        assertEquals(SyncStatus.NEEDS_AUTH, q401.status)
    }

    @Test
    fun coalesceAndDeleteBeforeSync_andPullProtection() = runTest {
        val uuid = financeRepo.enqueueCreateSingle(
            dbName = dbName,
            payload = QueuedTransactionPayload(1L, "HDFC", "2026-12-25", "Draft", amount = -100.0),
        )
        val localRow = db.transactionDao().getByClientUuid(uuid).first()

        // Edit unsynced CREATE_SINGLE -> coalesces into existing PENDING queue item
        financeRepo.enqueueEditSingle(
            dbName = dbName,
            existingLocalId = localRow.localId,
            updatedPayload = QueuedTransactionPayload(1L, "HDFC", "2026-12-25", "Edited", amount = -125.0),
        )
        assertEquals(1, syncRepo.observeQueue().first().size)
        assertEquals(-125.0, db.transactionDao().getByLocalId(localRow.localId)!!.amount, 0.001)

        // Seed a SYNCED row on server (id=50) and queue an offline delete on it
        val syncedRow = TransactionEntity(
            localId = "$dbName:50",
            dbName = dbName,
            serverId = 50L,
            clientUuid = "server:$dbName:50",
            accountId = 1L,
            date = "2026-12-24",
            payee = "Old",
            amount = -40.0,
            syncStatus = SyncStatus.SYNCED,
        )
        db.transactionDao().upsertAll(listOf(syncedRow))
        financeRepo.enqueueDeleteSingle(dbName, syncedRow.localId)

        // Pull refresh returns server id=50 and server id=51:
        // id=50 must NOT be resurrected (it is isPendingDelete=1), and local unsynced row must remain intact.
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                [
                  {"id":50,"account_id":1,"date":"2026-12-24","payee":"Old","amount":-40.0},
                  {"id":51,"account_id":1,"date":"2026-12-24","payee":"ServerNew","amount":-60.0}
                ]
                """.trimIndent(),
            ),
        )
        val pullResult = financeRepo.refreshAccountTransactions(dbName, 1L)
        assertTrue(pullResult.isSuccess)

        val visible = db.transactionDao().observeAccountTransactions(dbName, 1L).first()
        assertEquals(2, visible.size) // Edited local (-125) + ServerNew (-60); id=50 stays hidden!
        assertTrue(visible.any { it.localId == localRow.localId })
        assertTrue(visible.any { it.serverId == 51L })

        // Delete unsynced local row -> removes both local row and queue item
        financeRepo.enqueueDeleteSingle(dbName, localRow.localId)
        assertNull(db.transactionDao().getByLocalId(localRow.localId))
        assertEquals(SyncOpType.DELETE_SINGLE, syncRepo.observeQueue().first().single().operationType)
    }

    @Test
    fun effectiveBalance_combinesServerBalanceAndUnsyncedDeltas() = runTest {
        db.accountDao().upsertAll(
            listOf(
                AccountEntity(
                    dbName = dbName,
                    id = 1L,
                    name = "HDFC",
                    type = "Savings",
                    balance = 1000.0,
                    currencyId = 1L,
                    currencyCode = "INR",
                    currencySymbol = "₹",
                    exchangeRate = 1.0,
                ),
            ),
        )
        financeRepo.enqueueCreateSingle(
            dbName = dbName,
            payload = QueuedTransactionPayload(1L, "HDFC", "2026-12-25", "Coffee", amount = -150.0),
        )
        assertEquals(850.0, financeRepo.getEffectiveBalance(dbName, 1L), 0.001)
    }

    @Test
    fun splitGroupSync_doesNotDoublePrefixMemo() = runTest {
        financeRepo.enqueueCreateSplitGroup(
            dbName = dbName,
            splitGroupCode = "S-NODUP1",
            payload = QueuedTransactionPayload(
                accountId = 1L,
                accountName = "HDFC",
                date = "2026-12-25",
                payee = "Blinkit",
                splitLines = listOf(
                    com.hrk.myfinance.data.remote.dto.QueuedSplitLinePayload(
                        localId = "l1",
                        serverId = null,
                        amount = -100.0,
                        category = "Groceries",
                        memo = "[S-NODUP1] Milk",
                    ),
                ),
            ),
        )
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"status":"success","id":777}"""))
        val outcome = syncRepo.processQueueFifo()
        assertEquals(SyncBatchOutcome.AllDone, outcome)

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("[S-NODUP1] Milk"))
        assertEquals(1, Regex("\\[S-NODUP1\\]").findAll(body).count())
    }
}
