package com.hrk.myfinance

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.hrk.myfinance.data.local.AppDatabase
import com.hrk.myfinance.data.local.entity.SyncOpType
import com.hrk.myfinance.data.local.entity.SyncStatus
import com.hrk.myfinance.data.remote.FinanceApiService
import com.hrk.myfinance.data.remote.NetworkModule
import com.hrk.myfinance.data.remote.dto.QueuedSplitLinePayload
import com.hrk.myfinance.data.remote.dto.QueuedTransactionPayload
import com.hrk.myfinance.data.repository.FinanceRepository
import com.hrk.myfinance.data.repository.ReceiptRepository
import com.hrk.myfinance.data.repository.StagedReceipt
import com.hrk.myfinance.data.repository.SyncBatchOutcome
import com.hrk.myfinance.data.repository.SyncRepository
import kotlinx.coroutines.flow.first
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
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
class ReceiptSyncTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var server: MockWebServer
    private lateinit var financeRepo: FinanceRepository
    private lateinit var receiptRepo: ReceiptRepository
    private lateinit var syncRepo: SyncRepository
    private val dbName = "custom_quicken_fy26_27"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        server = MockWebServer()
        server.start()

        val moshi = NetworkModule.createMoshi()
        val client = OkHttpClient.Builder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(2, TimeUnit.SECONDS)
            .build()
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(FinanceApiService::class.java)

        financeRepo = FinanceRepository(db, api, moshi)
        receiptRepo = ReceiptRepository(context, db, moshi)
        syncRepo = SyncRepository(db, api, moshi)
    }

    @After
    fun tearDown() {
        db.close()
        server.shutdown()
    }

    private fun tempReceiptFile(name: String): File =
        File(context.filesDir, "receipts/test/$name").apply {
            parentFile?.mkdirs()
            writeBytes("%PDF-1.4\n%receipt".toByteArray())
        }

    @Test
    fun receiptUpload_resolvesServerIdAfterPrecedingCreate_andPreservesOnPull() = runTest {
        val parentUuid = financeRepo.enqueueCreateSingle(
            dbName = dbName,
            payload = QueuedTransactionPayload(1L, "HDFC", "2026-12-25", "Blinkit", amount = -200.0),
        )
        val localId = db.transactionDao().getByClientUuid(parentUuid).first().localId
        val file = tempReceiptFile("bill1.pdf")
        receiptRepo.enqueueReceiptForClientUuid(
            dbName = dbName,
            parentClientUuid = parentUuid,
            accountId = 1L,
            splitGroupCode = null,
            staged = StagedReceipt(file, "bill1.pdf", "application/pdf"),
        )

        val queued = syncRepo.observeQueue().first()
        assertEquals(2, queued.size)
        assertEquals(SyncOpType.UPLOAD_RECEIPT, queued[1].operationType)

        // 1. CREATE_SINGLE succeeds -> returns server id 901
        // 2. UPLOAD_RECEIPT resolves serverId 901 and POSTs to /transactions/901/attach
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"status":"success","id":901}"""))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"status":"success","file":{"originalName":"bill1.pdf","filename":"bank_bill1.pdf","path":"/attachments/entries/bank_bill1.pdf","uploadedAt":"2026-12-25T12:00:00"}}""",
            ),
        )

        val outcome = syncRepo.processQueueFifo()
        assertEquals(SyncBatchOutcome.AllDone, outcome)

        val req1 = server.takeRequest()
        val req2 = server.takeRequest()
        assertEquals("/transactions", req1.path)
        assertEquals("/transactions/901/attach", req2.path)

        val row = db.transactionDao().getByLocalId(localId)!!
        val atts = receiptRepo.parseAttachments(row.attachmentsJson)
        assertEquals(1, atts.size)
        assertFalse(atts[0].pendingUpload)
        assertEquals("/attachments/entries/bank_bill1.pdf", atts[0].path)
    }

    @Test
    fun receiptUpload_defersWhenParentFailed_andPullPreservesPendingReceipt() = runTest {
        val parentUuid = financeRepo.enqueueCreateSingle(
            dbName = dbName,
            payload = QueuedTransactionPayload(1L, "HDFC", "2026-12-25", "Bad", amount = -50.0),
        )
        val file = tempReceiptFile("bill2.pdf")
        receiptRepo.enqueueReceiptForClientUuid(
            dbName = dbName,
            parentClientUuid = parentUuid,
            accountId = 1L,
            splitGroupCode = null,
            staged = StagedReceipt(file, "bill2.pdf", "application/pdf"),
        )

        // Parent CREATE_SINGLE fails with 400 -> UPLOAD_RECEIPT must defer without sending a request or incrementing retryCount
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"detail":"Invalid"}"""))
        syncRepo.processQueueFifo()
        assertEquals(1, server.requestCount)

        val qItems = syncRepo.observeQueue().first()
        val receiptItem = qItems.first { it.operationType == SyncOpType.UPLOAD_RECEIPT }
        assertEquals(SyncStatus.PENDING, receiptItem.status)
        assertEquals(0, receiptItem.retryCount)

        // Also test pull-merge preservation on a SYNCED row (id=500) with a pending local attachment
        val syncedRow = com.hrk.myfinance.data.local.entity.TransactionEntity(
            localId = "$dbName:500",
            dbName = dbName,
            serverId = 500L,
            clientUuid = "server:$dbName:500",
            accountId = 1L,
            date = "2026-12-24",
            payee = "Swiggy",
            amount = -100.0,
            syncStatus = SyncStatus.SYNCED,
        )
        db.transactionDao().upsertAll(listOf(syncedRow))
        receiptRepo.enqueueReceiptForTransaction(
            dbName = dbName,
            localTransactionId = syncedRow.localId,
            accountId = 1L,
            splitGroupCode = null,
            staged = StagedReceipt(tempReceiptFile("swiggy.pdf"), "swiggy.pdf", "application/pdf"),
        )

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """[{"id":500,"account_id":1,"date":"2026-12-24","payee":"Swiggy","amount":-100.0,"attachments":[]}]""",
            ),
        )
        assertTrue(financeRepo.refreshAccountTransactions(dbName, 1L).isSuccess)
        val mergedAtts = receiptRepo.parseAttachments(db.transactionDao().getByServerId(dbName, 500L)!!.attachmentsJson)
        assertEquals(1, mergedAtts.size)
        assertTrue(mergedAtts[0].pendingUpload)
        assertEquals("swiggy.pdf", mergedAtts[0].originalName)
    }

    @Test
    fun splitGroupReceipt_usesAttachBatchEndpoint() = runTest {
        val parentUuid = financeRepo.enqueueCreateSplitGroup(
            dbName = dbName,
            splitGroupCode = "S-RCPT1",
            payload = QueuedTransactionPayload(
                accountId = 1L,
                accountName = "HDFC",
                date = "2026-12-25",
                payee = "Blinkit",
                splitLines = listOf(
                    QueuedSplitLinePayload("sl1", null, -60.0, "Groceries", memo = "Milk"),
                    QueuedSplitLinePayload("sl2", null, -40.0, "Snacks", memo = "Chips"),
                ),
            ),
        )
        receiptRepo.enqueueReceiptForClientUuid(
            dbName = dbName,
            parentClientUuid = parentUuid,
            accountId = 1L,
            splitGroupCode = "S-RCPT1",
            staged = StagedReceipt(tempReceiptFile("split.pdf"), "split.pdf", "application/pdf"),
        )

        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"status":"success","id":801}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"status":"success","id":802}"""))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"status":"success","file":{"originalName":"split.pdf","filename":"bank_split.pdf","path":"/attachments/entries/bank_split.pdf"},"linked_ids":[801,802]}""",
            ),
        )

        assertEquals(SyncBatchOutcome.AllDone, syncRepo.processQueueFifo())
        server.takeRequest()
        server.takeRequest()
        val batchReq = server.takeRequest()
        assertEquals("/transactions/attach-batch", batchReq.path)
        assertTrue(batchReq.body.readUtf8().contains("801,802"))
    }
}
