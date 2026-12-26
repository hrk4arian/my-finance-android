package com.hrk.myfinance.data.repository

import androidx.room.withTransaction
import com.hrk.myfinance.data.local.AppDatabase
import com.hrk.myfinance.data.local.entity.AccountEntity
import com.hrk.myfinance.data.local.entity.BankReconcileLineEntity
import com.hrk.myfinance.data.local.entity.CategoryEntity
import com.hrk.myfinance.data.local.entity.CurrencyEntity
import com.hrk.myfinance.data.local.entity.SyncOpType
import com.hrk.myfinance.data.local.entity.SyncQueueEntity
import com.hrk.myfinance.data.local.entity.SyncStatus
import com.hrk.myfinance.data.local.entity.TagEntity
import com.hrk.myfinance.data.local.entity.TransactionEntity
import com.hrk.myfinance.data.remote.FinanceApiService
import com.hrk.myfinance.data.remote.dto.InvestmentCreateRequest
import com.hrk.myfinance.data.remote.dto.QueuedSplitLinePayload
import com.hrk.myfinance.data.remote.dto.QueuedTransactionPayload
import com.hrk.myfinance.data.remote.dto.TransactionDto
import com.hrk.myfinance.domain.MoneyMath
import com.squareup.moshi.Moshi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

data class AttachmentDownloadFailure(
    val filename: String,
    val cacheKey: String,
    val sourceLabel: String,
    val remotePath: String,
    val requestUrl: String,
    val reason: String,
)

data class OfflineFetchSummary(
    val accountsCount: Int,
    val transactionsCount: Int,
    val holdingsCount: Int,
    val attachmentsCount: Int,
    val downloadedFilesCount: Int = 0,
    val unchangedFilesCount: Int = 0,
    val failedFilesCount: Int = 0,
    val failedAttachments: List<AttachmentDownloadFailure> = emptyList(),
) {
    val totalRecords: Int get() = accountsCount + transactionsCount + holdingsCount + attachmentsCount
    val readyFilesCount: Int get() = downloadedFilesCount + unchangedFilesCount
}

class FinanceRepository(
    private val db: AppDatabase,
    private val api: FinanceApiService,
    private val moshi: Moshi,
) {
    private val accountDao = db.accountDao()
    private val lookupDao = db.lookupDao()
    private val txnDao = db.transactionDao()
    private val queueDao = db.syncQueueDao()
    private val ledgerDao = db.ledgerCacheDao()
    private val payloadAdapter = moshi.adapter(QueuedTransactionPayload::class.java)
    private val investmentPayloadAdapter = moshi.adapter(InvestmentCreateRequest::class.java)
    private val attachmentListAdapter = moshi.adapter<List<com.hrk.myfinance.data.remote.dto.AttachmentDto>>(
        com.squareup.moshi.Types.newParameterizedType(
            List::class.java,
            com.hrk.myfinance.data.remote.dto.AttachmentDto::class.java,
        ),
    )

    fun observeAccounts(dbName: String): Flow<List<AccountEntity>> =
        accountDao.observeAccounts(dbName)

    fun observeAccountTransactions(dbName: String, accountId: Long): Flow<List<TransactionEntity>> =
        txnDao.observeAccountTransactions(dbName, accountId)

    fun observeAllTransactions(dbName: String): Flow<List<TransactionEntity>> =
        txnDao.observeAllForDb(dbName)

    fun observeAccountPendingDeltas(dbName: String): Flow<Map<Long, com.hrk.myfinance.data.local.dao.AccountPendingDelta>> =
        txnDao.observeAccountPendingDeltas(dbName).map { list ->
            list.associateBy { it.accountId }
        }

    fun observeCategories(dbName: String): Flow<List<CategoryEntity>> =
        lookupDao.observeCategories(dbName)

    fun observeTags(dbName: String): Flow<List<TagEntity>> =
        lookupDao.observeTags(dbName)

    fun observeUnifiedLedgers(dbName: String): Flow<List<com.hrk.myfinance.data.local.entity.UnifiedLedgerEntity>> =
        ledgerDao.observeLedgers(dbName)

    fun observeLedgerRows(dbName: String, ledgerName: String): Flow<List<com.hrk.myfinance.data.local.entity.LedgerRowEntity>> =
        ledgerDao.observeLedgerRows(dbName, ledgerName)

    suspend fun getReconcileLinesForTransactions(dbName: String, serverIds: List<Long>): List<BankReconcileLineEntity> {
        if (serverIds.isEmpty()) return emptyList()
        return txnDao.getReconcileLinesForTxIds(dbName, serverIds)
    }

    suspend fun refreshUnifiedLedgers(dbName: String): Result<Unit> = runCatching {
        val res = api.getUnifiedLedgers(dbName)
        if (!res.isSuccessful) error("Ledgers HTTP ${res.code()}")
        val items = res.body().orEmpty().map { dto ->
            com.hrk.myfinance.data.local.entity.UnifiedLedgerEntity(
                dbName = dbName,
                ledgerKind = dto.ledgerKind,
                ledgerName = dto.ledgerName,
            )
        }
        ledgerDao.replaceLedgers(dbName, items)
    }

    suspend fun refreshLedgerReport(
        dbName: String,
        ledgerName: String,
        startDate: String? = null,
        endDate: String? = null,
    ): Result<Unit> = runCatching {
        val res = api.getLedgerReport(
            dbName = dbName,
            name = ledgerName,
            startDate = startDate?.takeIf { it.isNotBlank() },
            endDate = endDate?.takeIf { it.isNotBlank() },
        )
        if (!res.isSuccessful) error("Ledger report HTTP ${res.code()}")
        val rows = res.body().orEmpty().mapIndexed { idx, dto ->
            com.hrk.myfinance.data.local.entity.LedgerRowEntity(
                localId = "$dbName:$ledgerName:${dto.txId}:$idx",
                dbName = dbName,
                ledgerName = ledgerName,
                txId = dto.txId,
                txDate = dto.txDate.take(10),
                contraLedger = dto.contraLedger.orEmpty(),
                category = dto.category.orEmpty(),
                tag = dto.tag.orEmpty(),
                memo = dto.memo.orEmpty(),
                debit = dto.debit,
                credit = dto.credit,
                runningBalance = dto.runningBalance,
                isReconciled = dto.isReconciled,
                bankRefNo = dto.bankRefNo,
                reconciledAt = dto.reconciledAt,
            )
        }
        ledgerDao.replaceLedgerRows(dbName, ledgerName, rows)
    }

    /**
     * Effective account balance = server balance + net delta of local unsynced entries
     * minus any synced rows queued for offline deletion (which are still in server balance).
     * This prevents double-counting when mixing cached server balances and pending offline writes.
     */
    suspend fun getEffectiveBalance(dbName: String, accountId: Long): Double {
        val serverBalance = accountDao.getAccount(dbName, accountId)?.balance ?: 0.0
        val unsyncedDelta = txnDao.getUnsyncedNetDelta(dbName, accountId)
        val pendingDeleteSum = txnDao.getPendingDeleteNetAmount(dbName, accountId)
        return MoneyMath.fromPaise(
            MoneyMath.toPaise(serverBalance) +
                MoneyMath.toPaise(unsyncedDelta) -
                MoneyMath.toPaise(pendingDeleteSum),
        )
    }

    suspend fun refreshAccountsAndLookups(dbName: String): Result<Unit> = runCatching {
        val accRes = api.getAccounts(dbName)
        if (!accRes.isSuccessful) error("Accounts HTTP ${accRes.code()}")
        val currRes = api.getCurrencies(dbName)
        val catRes = api.getCategories(dbName)
        val tagRes = api.getTags(dbName)

        val accounts = accRes.body().orEmpty().map { dto ->
            AccountEntity(
                dbName = dbName,
                id = dto.id,
                name = dto.name,
                type = dto.type,
                balance = dto.balance,
                currencyId = dto.currencyId,
                currencyCode = dto.currencyCode ?: "INR",
                currencySymbol = dto.currencySymbol ?: "₹",
                exchangeRate = dto.exchangeRate ?: 1.0,
                description = dto.description.orEmpty(),
                member = dto.member.orEmpty(),
                openingBalance = dto.openingBalance ?: 0.0,
                openingDate = dto.openingDate,
                hideInSidebar = dto.hideInSidebar == true,
                excludeFromNetWorth = dto.excludeFromNetWorth == true,
                isClosed = dto.isClosed == true,
            )
        }
        accountDao.replaceForDb(dbName, accounts)

        val currencies = if (currRes.isSuccessful) {
            currRes.body().orEmpty().map { c ->
                CurrencyEntity(dbName, c.id, c.name, c.code, c.symbol, c.exchangeRate, c.isHome, c.isActive)
            }
        } else {
            emptyList()
        }
        val categories = if (catRes.isSuccessful) {
            catRes.body().orEmpty().map { c -> CategoryEntity(dbName, c.id, c.name, c.type) }
        } else {
            emptyList()
        }
        val tags = if (tagRes.isSuccessful) {
            tagRes.body().orEmpty().map { t -> TagEntity(dbName = dbName, serverId = t.id, name = t.name, member = t.member) }
        } else {
            emptyList()
        }
        if (currencies.isNotEmpty() || categories.isNotEmpty() || tags.isNotEmpty()) {
            lookupDao.replaceAllLookups(dbName, currencies, categories, tags)
        }
    }

    suspend fun refreshAccountTransactions(dbName: String, accountId: Long): Result<Unit> = runCatching {
        val res = api.getTransactions(dbName, accountId)
        if (!res.isSuccessful) error("Transactions HTTP ${res.code()}")
        val dtos = res.body().orEmpty()
        val entities = mutableListOf<TransactionEntity>()
        val lines = mutableListOf<BankReconcileLineEntity>()

        for (dto in dtos) {
            val existing = txnDao.getByServerId(dbName, dto.id)
            val pendingAtts = existing?.let { row ->
                runCatching { attachmentListAdapter.fromJson(row.attachmentsJson).orEmpty() }
                    .getOrDefault(emptyList())
                    .filter { it.pendingUpload }
            }.orEmpty()
            val mergedAtts = (dto.attachments.orEmpty() + pendingAtts).distinctBy { it.clientUuid ?: it.filename ?: it.originalName }
            entities.add(dto.toEntity(dbName, mergedAtts))
            dto.bankReconcileLines.orEmpty().forEach { ln ->
                lines.add(
                    BankReconcileLineEntity(
                        localId = "$dbName:${dto.id}:${ln.id}",
                        dbName = dbName,
                        serverId = ln.id,
                        accountId = dto.accountId,
                        transactionServerId = dto.id,
                        bankTxnDate = ln.bankTxnDate,
                        bankValueDate = ln.bankValueDate,
                        bankRefNo = ln.bankRefNo,
                        bankNarration = ln.bankNarration,
                        direction = ln.direction,
                        amount = ln.amount,
                        reconciledAt = ln.reconciledAt,
                    ),
                )
            }
        }
        txnDao.mergeServerTransactions(dbName, accountId, entities, lines)
    }

    /**
     * Save a new single transaction offline (Payment / Deposit / Transfer) inside one Room transaction.
     */
    suspend fun enqueueCreateSingle(
        dbName: String,
        payload: QueuedTransactionPayload,
    ): String {
        val clientUuid = UUID.randomUUID().toString()
        val localId = UUID.randomUUID().toString()
        val categoryText = if (payload.isTransfer && !payload.targetAccountName.isNullOrBlank()) {
            "[${payload.targetAccountName.trim()}]"
        } else {
            payload.category
        }

        val entity = TransactionEntity(
            localId = localId,
            dbName = dbName,
            serverId = null,
            clientUuid = clientUuid,
            accountId = payload.accountId,
            date = payload.date,
            payee = payload.payee,
            category = categoryText,
            tag = payload.tag,
            memo = payload.memo,
            parentMemo = payload.parentMemo,
            amount = MoneyMath.round2(payload.amount),
            syncStatus = SyncStatus.PENDING,
        )
        val toInsert = mutableListOf(entity)
        if (payload.isTransfer && payload.targetAccountId != null) {
            toInsert.add(
                TransactionEntity(
                    localId = UUID.randomUUID().toString(),
                    dbName = dbName,
                    serverId = null,
                    clientUuid = clientUuid,
                    accountId = payload.targetAccountId,
                    date = payload.date,
                    payee = payload.payee,
                    category = "[${payload.accountName.trim()}]",
                    tag = payload.tag,
                    memo = payload.memo,
                    parentMemo = payload.parentMemo,
                    amount = -MoneyMath.round2(payload.amount),
                    syncStatus = SyncStatus.PENDING,
                ),
            )
        }
        val queueItem = SyncQueueEntity(
            clientUuid = clientUuid,
            targetDb = dbName,
            operationType = SyncOpType.CREATE_SINGLE,
            accountId = payload.accountId,
            payloadJson = payloadAdapter.toJson(payload),
            status = SyncStatus.PENDING,
        )
        db.withTransaction {
            txnDao.upsertAll(toInsert)
            queueDao.insert(queueItem)
        }
        return clientUuid
    }

    /**
     * Save an atomic [S-XXXX] split group offline inside one Room transaction.
     */
    suspend fun enqueueCreateSplitGroup(
        dbName: String,
        splitGroupCode: String,
        payload: QueuedTransactionPayload,
    ): String {
        val clientUuid = UUID.randomUUID().toString()
        val linesWithIds = payload.splitLines.map { line ->
            if (line.localId.isBlank()) line.copy(localId = UUID.randomUUID().toString()) else line
        }
        val finalPayload = payload.copy(splitGroupCode = splitGroupCode, splitLines = linesWithIds)

        val entities = linesWithIds.map { line ->
            val cleanLineMemo = line.memo.trim()
            val formattedMemo = if (cleanLineMemo.isNotEmpty()) {
                "[$splitGroupCode] $cleanLineMemo"
            } else {
                "[$splitGroupCode]"
            }
            TransactionEntity(
                localId = line.localId,
                dbName = dbName,
                serverId = null,
                clientUuid = clientUuid,
                accountId = payload.accountId,
                date = payload.date,
                payee = payload.payee,
                category = if (line.isTransfer && !line.targetAccountName.isNullOrBlank()) {
                    "[${line.targetAccountName.trim()}]"
                } else {
                    line.category
                },
                tag = line.tag.ifBlank { payload.tag },
                memo = formattedMemo,
                parentMemo = payload.parentMemo,
                amount = MoneyMath.round2(line.amount),
                splitGroupCode = splitGroupCode,
                syncStatus = SyncStatus.PENDING,
            )
        }

        val queueItem = SyncQueueEntity(
            clientUuid = clientUuid,
            targetDb = dbName,
            operationType = SyncOpType.CREATE_SPLIT_GROUP,
            accountId = payload.accountId,
            splitGroupCode = splitGroupCode,
            payloadJson = payloadAdapter.toJson(finalPayload),
            status = SyncStatus.PENDING,
        )

        db.withTransaction {
            txnDao.upsertAll(entities)
            queueDao.insert(queueItem)
        }
        return clientUuid
    }

    /**
     * Edit an existing transaction. If the row is still an unsynced local CREATE_SINGLE,
     * coalesce the edit directly into its existing PENDING queue item.
     */
    suspend fun enqueueEditSingle(
        dbName: String,
        existingLocalId: String,
        updatedPayload: QueuedTransactionPayload,
    ) {
        db.withTransaction {
            val existing = txnDao.getByLocalId(existingLocalId) ?: return@withTransaction
            val existingQueue = queueDao.getByClientUuid(existing.clientUuid)

            if (existing.serverId == null && existingQueue != null &&
                existingQueue.operationType == SyncOpType.CREATE_SINGLE &&
                existingQueue.status == SyncStatus.PENDING
            ) {
                val updatedRow = existing.copy(
                    date = updatedPayload.date,
                    payee = updatedPayload.payee,
                    category = updatedPayload.category,
                    tag = updatedPayload.tag,
                    memo = updatedPayload.memo,
                    parentMemo = updatedPayload.parentMemo,
                    amount = MoneyMath.round2(updatedPayload.amount),
                    localUpdatedAt = System.currentTimeMillis(),
                )
                txnDao.upsertAll(listOf(updatedRow))
                queueDao.update(
                    existingQueue.copy(
                        payloadJson = payloadAdapter.toJson(updatedPayload),
                        updatedAt = System.currentTimeMillis(),
                    ),
                )
            } else {
                if (existing.syncStatus == SyncStatus.SYNCED) {
                    accountDao.adjustBalance(dbName, existing.accountId, -existing.amount)
                }
                val newClientUuid = UUID.randomUUID().toString()
                val updatedRow = existing.copy(
                    clientUuid = newClientUuid,
                    date = updatedPayload.date,
                    payee = updatedPayload.payee,
                    category = updatedPayload.category,
                    tag = updatedPayload.tag,
                    memo = updatedPayload.memo,
                    parentMemo = updatedPayload.parentMemo,
                    amount = MoneyMath.round2(updatedPayload.amount),
                    syncStatus = SyncStatus.PENDING,
                    syncError = null,
                    localUpdatedAt = System.currentTimeMillis(),
                )
                txnDao.upsertAll(listOf(updatedRow))
                queueDao.insert(
                    SyncQueueEntity(
                        clientUuid = newClientUuid,
                        targetDb = dbName,
                        operationType = SyncOpType.UPDATE_SINGLE,
                        accountId = updatedPayload.accountId,
                        payloadJson = payloadAdapter.toJson(updatedPayload.copy(serverId = existing.serverId)),
                        status = SyncStatus.PENDING,
                    ),
                )
            }
        }
    }

    /**
     * Delete a transaction offline:
     * - If never synced to server (serverId == null), delete both local row and its queue item.
     * - If synced on server (serverId != null), mark isPendingDelete = true so pull refreshes
     *   cannot resurrect it before SyncWorker deletes it on the server.
     */
    suspend fun enqueueDeleteSingle(dbName: String, localId: String) {
        db.withTransaction {
            val existing = txnDao.getByLocalId(localId) ?: return@withTransaction
            if (existing.serverId == null) {
                txnDao.deleteByClientUuid(existing.clientUuid)
                queueDao.deleteByClientUuid(existing.clientUuid)
            } else {
                val deleteClientUuid = UUID.randomUUID().toString()
                txnDao.upsertAll(
                    listOf(
                        existing.copy(
                            clientUuid = deleteClientUuid,
                            isPendingDelete = true,
                            syncStatus = SyncStatus.PENDING,
                            syncError = null,
                            localUpdatedAt = System.currentTimeMillis(),
                        ),
                    ),
                )
                val payload = QueuedTransactionPayload(
                    accountId = existing.accountId,
                    accountName = "",
                    date = existing.date,
                    payee = existing.payee,
                    serverId = existing.serverId,
                )
                queueDao.insert(
                    SyncQueueEntity(
                        clientUuid = deleteClientUuid,
                        targetDb = dbName,
                        operationType = SyncOpType.DELETE_SINGLE,
                        accountId = existing.accountId,
                        payloadJson = payloadAdapter.toJson(payload),
                        status = SyncStatus.PENDING,
                    ),
                )
            }
        }
    }

    /**
     * Edit an existing [S-XXXX] split group atomically.
     * Coalesces if the entire split group is still an unsynced CREATE_SPLIT_GROUP.
     */
    suspend fun enqueueEditSplitGroup(
        dbName: String,
        accountId: Long,
        splitGroupCode: String,
        updatedPayload: QueuedTransactionPayload,
    ) {
        db.withTransaction {
            val existingRows = txnDao.getSplitGroupRows(dbName, accountId, splitGroupCode)
            if (existingRows.isEmpty()) return@withTransaction

            val firstClientUuid = existingRows.first().clientUuid
            val existingQueue = queueDao.getByClientUuid(firstClientUuid)
            val allUnsynced = existingRows.all { it.serverId == null }

            val linesWithIds = updatedPayload.splitLines.map { line ->
                if (line.localId.isBlank()) line.copy(localId = UUID.randomUUID().toString()) else line
            }
            val keptServerIds = linesWithIds.mapNotNull { it.serverId }.toSet()
            val removedServerIds = existingRows.mapNotNull { it.serverId }.filter { it !in keptServerIds }

            val targetClientUuid = if (allUnsynced && existingQueue != null &&
                existingQueue.operationType == SyncOpType.CREATE_SPLIT_GROUP &&
                existingQueue.status == SyncStatus.PENDING
            ) {
                firstClientUuid
            } else {
                UUID.randomUUID().toString()
            }

            val newEntities = linesWithIds.map { line ->
                val cleanLineMemo = line.memo.trim()
                val formattedMemo = if (cleanLineMemo.isNotEmpty()) {
                    "[$splitGroupCode] $cleanLineMemo"
                } else {
                    "[$splitGroupCode]"
                }
                TransactionEntity(
                    localId = line.localId,
                    dbName = dbName,
                    serverId = line.serverId,
                    clientUuid = targetClientUuid,
                    accountId = accountId,
                    date = updatedPayload.date,
                    payee = updatedPayload.payee,
                    category = if (line.isTransfer && !line.targetAccountName.isNullOrBlank()) {
                        "[${line.targetAccountName.trim()}]"
                    } else {
                        line.category
                    },
                    tag = line.tag.ifBlank { updatedPayload.tag },
                    memo = formattedMemo,
                    parentMemo = updatedPayload.parentMemo,
                    amount = MoneyMath.round2(line.amount),
                    splitGroupCode = splitGroupCode,
                    syncStatus = SyncStatus.PENDING,
                    localUpdatedAt = System.currentTimeMillis(),
                )
            }

            val finalPayload = updatedPayload.copy(
                splitGroupCode = splitGroupCode,
                splitLines = linesWithIds,
                removedServerIds = removedServerIds,
            )

            // Replace old local rows for this group
            existingRows.forEach { txnDao.deleteByLocalId(it.localId) }
            txnDao.upsertAll(newEntities)

            if (targetClientUuid == firstClientUuid && existingQueue != null) {
                queueDao.update(
                    existingQueue.copy(
                        payloadJson = payloadAdapter.toJson(finalPayload),
                        updatedAt = System.currentTimeMillis(),
                    ),
                )
            } else {
                queueDao.insert(
                    SyncQueueEntity(
                        clientUuid = targetClientUuid,
                        targetDb = dbName,
                        operationType = SyncOpType.UPDATE_SPLIT_GROUP,
                        accountId = accountId,
                        splitGroupCode = splitGroupCode,
                        payloadJson = payloadAdapter.toJson(finalPayload),
                        status = SyncStatus.PENDING,
                    ),
                )
            }
        }
    }

    /**
     * Delete an entire [S-XXXX] split group offline.
     */
    suspend fun enqueueDeleteSplitGroup(
        dbName: String,
        accountId: Long,
        splitGroupCode: String,
    ) {
        db.withTransaction {
            val existingRows = txnDao.getSplitGroupRows(dbName, accountId, splitGroupCode)
            if (existingRows.isEmpty()) return@withTransaction

            val serverIds = existingRows.mapNotNull { it.serverId }
            if (serverIds.isEmpty()) {
                existingRows.forEach { row ->
                    txnDao.deleteByLocalId(row.localId)
                    queueDao.deleteByClientUuid(row.clientUuid)
                }
            } else {
                val deleteClientUuid = UUID.randomUUID().toString()
                txnDao.upsertAll(
                    existingRows.map { row ->
                        row.copy(
                            clientUuid = deleteClientUuid,
                            isPendingDelete = true,
                            syncStatus = SyncStatus.PENDING,
                            syncError = null,
                            localUpdatedAt = System.currentTimeMillis(),
                        )
                    },
                )
                val payload = QueuedTransactionPayload(
                    accountId = accountId,
                    accountName = "",
                    date = existingRows.first().date,
                    payee = existingRows.first().payee,
                    splitGroupCode = splitGroupCode,
                    removedServerIds = serverIds,
                )
                queueDao.insert(
                    SyncQueueEntity(
                        clientUuid = deleteClientUuid,
                        targetDb = dbName,
                        operationType = SyncOpType.DELETE_SPLIT_GROUP,
                        accountId = accountId,
                        splitGroupCode = splitGroupCode,
                        payloadJson = payloadAdapter.toJson(payload),
                        status = SyncStatus.PENDING,
                    ),
                )
            }
        }
    }

    suspend fun enqueueCreateInvestment(
        dbName: String,
        req: InvestmentCreateRequest,
    ): String {
        val clientUuid = UUID.randomUUID().toString()
        val localId = UUID.randomUUID().toString()
        val signedAmt = when (req.action.lowercase()) {
            "sell", "dividend", "interest", "deposit" -> kotlin.math.abs(req.amount)
            else -> -kotlin.math.abs(req.amount)
        }
        val detailMemo = buildString {
            if (req.shares > 0.0 && req.price > 0.0) {
                append("${req.shares} qty @ ₹${MoneyMath.round2(req.price)}")
                if (req.commission > 0.0) append(" + ₹${MoneyMath.round2(req.commission)} chg")
            }
            if (req.memo.isNotBlank()) {
                if (isNotEmpty()) append(" • ")
                append(req.memo.trim())
            }
        }
        val entity = TransactionEntity(
            localId = localId,
            dbName = dbName,
            serverId = null,
            clientUuid = clientUuid,
            accountId = req.accountId,
            date = req.date,
            payee = req.security.ifBlank { req.symbol },
            category = req.action.uppercase(),
            tag = req.tag,
            memo = detailMemo,
            amount = MoneyMath.round2(signedAmt),
            syncStatus = SyncStatus.PENDING,
        )
        val queueItem = SyncQueueEntity(
            clientUuid = clientUuid,
            targetDb = dbName,
            operationType = SyncOpType.CREATE_INVESTMENT,
            accountId = req.accountId,
            payloadJson = investmentPayloadAdapter.toJson(req),
            status = SyncStatus.PENDING,
        )
        db.withTransaction {
            txnDao.upsertAll(listOf(entity))
            queueDao.insert(queueItem)
        }
        return clientUuid
    }

    suspend fun refreshAccountAttachments(
        dbName: String,
        accountId: Long,
        receiptRepository: ReceiptRepository,
    ): Result<List<com.hrk.myfinance.data.remote.dto.AccountAttachmentDto>> = runCatching {
        val res = api.getAccountAttachments(dbName, accountId)
        if (!res.isSuccessful) error("Attachments HTTP ${res.code()}")
        val list = res.body().orEmpty()
        receiptRepository.saveCachedAccountAttachments(dbName, accountId, list)
        list
    }

    suspend fun fetchAllOfflineData(
        dbName: String,
        portfolioRepository: PortfolioRepository,
        receiptRepository: ReceiptRepository,
        baseUrl: String,
        onProgress: (String) -> Unit,
    ): Result<OfflineFetchSummary> = runCatching {
        onProgress("Fetching accounts & lookups…")
        refreshAccountsAndLookups(dbName).getOrThrow()

        val accounts = accountDao.observeAccounts(dbName).first()
        var txnCount = 0
        var attCount = 0
        data class PendingAttachmentItem(
            val remotePath: String,
            val cacheKey: String,
            val displayName: String,
            val sourceLabel: String,
        )
        val pendingDownloads = linkedMapOf<String, PendingAttachmentItem>()

        accounts.forEachIndexed { idx, acc ->
            onProgress("Fetching transactions (${idx + 1}/${accounts.size}): ${acc.name}…")
            if (acc.type.contains("Investment", ignoreCase = true)) {
                runCatching { portfolioRepository.getAccountInvestments(dbName, acc.id, isOnline = true) }
            }
            val txRes = refreshAccountTransactions(dbName, acc.id)
            if (txRes.isSuccess) {
                txnCount += txnDao.observeAccountTransactions(dbName, acc.id).first().size
            }
            val attRes = refreshAccountAttachments(dbName, acc.id, receiptRepository)
            attRes.onSuccess { list ->
                attCount += list.size
                list.forEach { dto ->
                    if (dto.url.isNotBlank()) {
                        pendingDownloads.putIfAbsent(
                            dto.url,
                            PendingAttachmentItem(
                                remotePath = dto.url,
                                cacheKey = dto.filename,
                                displayName = dto.filename,
                                sourceLabel = "Account: ${acc.name}",
                            ),
                        )
                    }
                }
            }
        }

        // Collect all entry-wise & split attachments from cached transactions
        val allCachedTxns = txnDao.observeAllForDb(dbName).first()
        allCachedTxns.forEach { row ->
            val atts = receiptRepository.parseAttachments(row.attachmentsJson)
            atts.forEach { att ->
                if (!att.pendingUpload) {
                    val remote = att.path?.takeIf { it.isNotBlank() }
                        ?: att.filename?.takeIf { it.isNotBlank() }?.let { "/attachments/entries/$it" }
                    val key = att.filename?.takeIf { it.isNotBlank() }
                        ?: remote?.substringAfterLast('/')?.substringBefore('?')
                        ?: att.originalName
                    val display = att.originalName?.takeIf { it.isNotBlank() } ?: key.orEmpty()
                    if (!remote.isNullOrBlank() && !key.isNullOrBlank()) {
                        pendingDownloads.putIfAbsent(
                            remote,
                            PendingAttachmentItem(
                                remotePath = remote,
                                cacheKey = key,
                                displayName = display,
                                sourceLabel = "Txn: ${row.payee.ifBlank { row.category }} (${row.date})",
                            ),
                        )
                    }
                }
            }
        }

        onProgress("Fetching ledgers…")
        runCatching { refreshUnifiedLedgers(dbName) }

        onProgress("Fetching portfolio & market prices…")
        runCatching { portfolioRepository.refreshPortfolio(dbName) }
        val holdingsCount = portfolioRepository.observeHoldings(dbName).first().size

        var downloadedFiles = 0
        var unchangedFiles = 0
        val failedList = mutableListOf<AttachmentDownloadFailure>()
        val downloadEntries = pendingDownloads.values.toList()
        downloadEntries.forEachIndexed { idx, item ->
            onProgress(
                "Checking attachments (${idx + 1}/${downloadEntries.size}) • $downloadedFiles updated, $unchangedFiles unchanged…",
            )
            val encodedUrl = receiptRepository.buildEncodedAttachmentUrl(baseUrl, item.remotePath)
            try {
                val res = receiptRepository.downloadAndCacheAttachmentWithOutcome(
                    dbName = dbName,
                    api = api,
                    baseUrl = baseUrl,
                    remotePath = item.remotePath,
                    filename = item.cacheKey,
                    forceValidate = true,
                )
                res.onSuccess { outcome ->
                    if (outcome.wasUpdated) downloadedFiles++ else unchangedFiles++
                }.onFailure { err ->
                    val reason = err.message ?: err.javaClass.simpleName
                    android.util.Log.w("OfflineFetch", "Failed ${item.displayName} [$encodedUrl]: $reason")
                    failedList.add(
                        AttachmentDownloadFailure(
                            filename = item.displayName,
                            cacheKey = item.cacheKey,
                            sourceLabel = item.sourceLabel,
                            remotePath = item.remotePath,
                            requestUrl = encodedUrl,
                            reason = reason,
                        ),
                    )
                }
            } catch (t: Throwable) {
                val reason = t.message ?: t.javaClass.simpleName
                android.util.Log.w("OfflineFetch", "Failed ${item.displayName} [$encodedUrl]: $reason")
                failedList.add(
                    AttachmentDownloadFailure(
                        filename = item.displayName,
                        cacheKey = item.cacheKey,
                        sourceLabel = item.sourceLabel,
                        remotePath = item.remotePath,
                        requestUrl = encodedUrl,
                        reason = reason,
                    ),
                )
            }
        }

        OfflineFetchSummary(
            accountsCount = accounts.size,
            transactionsCount = txnCount,
            holdingsCount = holdingsCount,
            attachmentsCount = attCount,
            downloadedFilesCount = downloadedFiles,
            unchangedFilesCount = unchangedFiles,
            failedFilesCount = failedList.size,
            failedAttachments = failedList,
        )
    }

    suspend fun retryFailedAttachments(
        dbName: String,
        receiptRepository: ReceiptRepository,
        baseUrl: String,
        failures: List<AttachmentDownloadFailure>,
    ): Pair<Int, List<AttachmentDownloadFailure>> {
        var recovered = 0
        val remaining = mutableListOf<AttachmentDownloadFailure>()
        failures.forEach { item ->
            val res = try {
                receiptRepository.downloadAndCacheAttachment(
                    dbName = dbName,
                    api = api,
                    baseUrl = baseUrl,
                    remotePath = item.remotePath,
                    filename = item.cacheKey,
                )
            } catch (t: Throwable) {
                Result.failure(t)
            }
            res.onSuccess { recovered++ }
                .onFailure { err ->
                    remaining.add(item.copy(reason = err.message ?: err.javaClass.simpleName))
                }
        }
        return recovered to remaining
    }

    private fun TransactionDto.toEntity(
        dbName: String,
        mergedAttachments: List<com.hrk.myfinance.data.remote.dto.AttachmentDto> = attachments.orEmpty(),
    ): TransactionEntity {
        val splitRegex = Regex("""^\[(S-[A-Za-z0-9]+)(?:\|[^\]]*)?\]""")
        val splitCode = memo?.trimStart()?.let { splitRegex.find(it)?.groupValues?.getOrNull(1)?.uppercase() }
        return TransactionEntity(
            localId = "$dbName:$id",
            dbName = dbName,
            serverId = id,
            clientUuid = "server:$dbName:$id",
            accountId = accountId,
            date = date.take(10),
            payee = payee.orEmpty(),
            category = category.orEmpty(),
            tag = tag.orEmpty(),
            memo = memo.orEmpty(),
            parentMemo = parentMemo,
            amount = amount,
            attachmentsJson = attachmentListAdapter.toJson(mergedAttachments),
            splitGroupCode = splitCode,
            isReconciled = isReconciled,
            bankNarration = bankNarration,
            bankRefNo = bankRefNo,
            bankValueDate = bankValueDate,
            reconciledAt = reconciledAt,
            isPendingDelete = false,
            syncStatus = SyncStatus.SYNCED,
        )
    }
}
