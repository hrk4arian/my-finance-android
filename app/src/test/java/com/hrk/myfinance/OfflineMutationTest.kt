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
import com.hrk.myfinance.data.remote.dto.QueuedSplitLinePayload
import com.hrk.myfinance.data.remote.dto.QueuedTransactionPayload
import com.hrk.myfinance.data.repository.FinanceRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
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

@RunWith(RobolectricTestRunner::class)
class OfflineMutationTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: FinanceRepository
    private val dbName = "custom_quicken_fy26_27"

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val moshi = NetworkModule.createMoshi()
        val api = Retrofit.Builder()
            .baseUrl("http://127.0.0.1:8000/")
            .client(OkHttpClient())
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(FinanceApiService::class.java)
        repo = FinanceRepository(db, api, moshi)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun effectiveBalance_avoidsDoubleCountingOnPendingCreateAndPendingDelete() = runTest {
        db.accountDao().upsertAll(
            listOf(AccountEntity(dbName, 1L, "HDFC", "Savings", 2000.0, 1L, "INR", "₹", 1.0)),
        )
        // Server already includes synced txn id=90 (-300.0)
        val synced = TransactionEntity(
            localId = "$dbName:90",
            dbName = dbName,
            serverId = 90L,
            clientUuid = "server:$dbName:90",
            accountId = 1L,
            date = "2026-12-20",
            payee = "SyncedPayee",
            amount = -300.0,
            syncStatus = SyncStatus.SYNCED,
        )
        db.transactionDao().upsertAll(listOf(synced))
        assertEquals(2000.0, repo.getEffectiveBalance(dbName, 1L), 0.001)

        // Add offline PENDING txn (-150.0) -> effectiveBalance = 1850.0
        repo.enqueueCreateSingle(
            dbName,
            QueuedTransactionPayload(1L, "HDFC", "2026-12-25", "Offline", amount = -150.0),
        )
        assertEquals(1850.0, repo.getEffectiveBalance(dbName, 1L), 0.001)

        // Offline delete of synced (-300.0) -> effectiveBalance = 2150.0
        repo.enqueueDeleteSingle(dbName, synced.localId)
        assertEquals(2150.0, repo.getEffectiveBalance(dbName, 1L), 0.001)
    }

    @Test
    fun splitGroup_coalescesEditBeforeSync_andDeletesCleanly() = runTest {
        val uuid = repo.enqueueCreateSplitGroup(
            dbName = dbName,
            splitGroupCode = "S-TST123",
            payload = QueuedTransactionPayload(
                accountId = 1L,
                accountName = "HDFC",
                date = "2026-12-25",
                payee = "Amazon",
                parentMemo = "Order 1",
                splitLines = listOf(
                    QueuedSplitLinePayload("l1", null, -100.0, "Books", memo = "Book"),
                    QueuedSplitLinePayload("l2", null, -50.0, "Electronics", memo = "Cable"),
                ),
            ),
        )
        assertEquals(1, db.syncQueueDao().observeAll().first().size)

        // Edit before sync -> coalesces into same CREATE_SPLIT_GROUP queue row
        repo.enqueueEditSplitGroup(
            dbName = dbName,
            accountId = 1L,
            splitGroupCode = "S-TST123",
            updatedPayload = QueuedTransactionPayload(
                accountId = 1L,
                accountName = "HDFC",
                date = "2026-12-25",
                payee = "Amazon",
                parentMemo = "Order 1 Updated",
                splitLines = listOf(
                    QueuedSplitLinePayload("l1", null, -120.0, "Books", memo = "Book"),
                ),
            ),
        )
        val queueAfterEdit = db.syncQueueDao().observeAll().first()
        assertEquals(1, queueAfterEdit.size)
        assertEquals(SyncOpType.CREATE_SPLIT_GROUP, queueAfterEdit.single().operationType)
        assertEquals(uuid, queueAfterEdit.single().clientUuid)
        assertEquals(1, db.transactionDao().getSplitGroupRows(dbName, 1L, "S-TST123").size)

        // Delete before sync -> removes both local rows and queue item
        repo.enqueueDeleteSplitGroup(dbName, 1L, "S-TST123")
        assertTrue(db.transactionDao().getSplitGroupRows(dbName, 1L, "S-TST123").isEmpty())
        assertNull(db.syncQueueDao().getByClientUuid(uuid))
    }
}
