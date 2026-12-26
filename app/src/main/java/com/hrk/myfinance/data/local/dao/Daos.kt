package com.hrk.myfinance.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.hrk.myfinance.data.local.entity.AccountEntity
import com.hrk.myfinance.data.local.entity.BankReconcileLineEntity
import com.hrk.myfinance.data.local.entity.CachedPdfEntity
import com.hrk.myfinance.data.local.entity.CategoryEntity
import com.hrk.myfinance.data.local.entity.CurrencyEntity
import com.hrk.myfinance.data.local.entity.LedgerRowEntity
import com.hrk.myfinance.data.local.entity.MarketIndexEntity
import com.hrk.myfinance.data.local.entity.PortfolioHoldingEntity
import com.hrk.myfinance.data.local.entity.SyncQueueEntity
import com.hrk.myfinance.data.local.entity.SyncStatus
import com.hrk.myfinance.data.local.entity.TagEntity
import com.hrk.myfinance.data.local.entity.TransactionEntity
import com.hrk.myfinance.data.local.entity.UnifiedLedgerEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts WHERE dbName = :dbName ORDER BY name COLLATE NOCASE ASC")
    fun observeAccounts(dbName: String): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE dbName = :dbName AND id = :accountId LIMIT 1")
    suspend fun getAccount(dbName: String, accountId: Long): AccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(accounts: List<AccountEntity>)

    @Query("DELETE FROM accounts WHERE dbName = :dbName")
    suspend fun deleteByDb(dbName: String)

    @Query("UPDATE accounts SET balance = balance + :delta WHERE dbName = :dbName AND id = :accountId")
    suspend fun adjustBalance(dbName: String, accountId: Long, delta: Double)

    @Transaction
    suspend fun replaceForDb(dbName: String, accounts: List<AccountEntity>) {
        deleteByDb(dbName)
        if (accounts.isNotEmpty()) upsertAll(accounts)
    }
}

@Dao
interface LookupDao {
    @Query("SELECT * FROM currencies WHERE dbName = :dbName ORDER BY isHome DESC, name ASC")
    fun observeCurrencies(dbName: String): Flow<List<CurrencyEntity>>

    @Query("SELECT * FROM categories WHERE dbName = :dbName ORDER BY name COLLATE NOCASE ASC")
    fun observeCategories(dbName: String): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM tags WHERE dbName = :dbName ORDER BY name COLLATE NOCASE ASC")
    fun observeTags(dbName: String): Flow<List<TagEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCurrencies(items: List<CurrencyEntity>)

    @Query("DELETE FROM currencies WHERE dbName = :dbName")
    suspend fun deleteCurrencies(dbName: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategories(items: List<CategoryEntity>)

    @Query("DELETE FROM categories WHERE dbName = :dbName")
    suspend fun deleteCategories(dbName: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTags(items: List<TagEntity>)

    @Query("DELETE FROM tags WHERE dbName = :dbName")
    suspend fun deleteTags(dbName: String)

    @Transaction
    suspend fun replaceAllLookups(
        dbName: String,
        currencies: List<CurrencyEntity>,
        categories: List<CategoryEntity>,
        tags: List<TagEntity>,
    ) {
        deleteCurrencies(dbName)
        if (currencies.isNotEmpty()) upsertCurrencies(currencies)
        deleteCategories(dbName)
        if (categories.isNotEmpty()) upsertCategories(categories)
        deleteTags(dbName)
        if (tags.isNotEmpty()) upsertTags(tags)
    }
}

data class AccountPendingDelta(
    val accountId: Long,
    val netDelta: Double,
    val pendingCount: Int,
)

@Dao
interface TransactionDao {
    @Query(
        """
        SELECT * FROM transactions
        WHERE dbName = :dbName AND accountId = :accountId AND isPendingDelete = 0
        ORDER BY date ASC, serverId ASC, localUpdatedAt ASC
        """
    )
    fun observeAccountTransactions(dbName: String, accountId: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE dbName = :dbName AND isPendingDelete = 0 ORDER BY date DESC, serverId DESC")
    fun observeAllForDb(dbName: String): Flow<List<TransactionEntity>>

    @Query(
        """
        SELECT accountId,
               COALESCE(SUM(CASE WHEN syncStatus != 'SYNCED' AND isPendingDelete = 0 THEN amount ELSE 0.0 END), 0.0) -
               COALESCE(SUM(CASE WHEN isPendingDelete = 1 THEN amount ELSE 0.0 END), 0.0) AS netDelta,
               COUNT(CASE WHEN syncStatus != 'SYNCED' OR isPendingDelete = 1 THEN 1 END) AS pendingCount
        FROM transactions
        WHERE dbName = :dbName
        GROUP BY accountId
        """
    )
    fun observeAccountPendingDeltas(dbName: String): Flow<List<AccountPendingDelta>>

    @Query(
        """
        SELECT * FROM transactions
        WHERE dbName = :dbName AND accountId = :accountId AND splitGroupCode = :splitGroupCode AND isPendingDelete = 0
        ORDER BY serverId ASC, localUpdatedAt ASC
        """
    )
    suspend fun getSplitGroupRows(dbName: String, accountId: Long, splitGroupCode: String): List<TransactionEntity>

    @Query(
        """
        SELECT COALESCE(SUM(amount), 0.0) FROM transactions
        WHERE dbName = :dbName AND accountId = :accountId
          AND syncStatus != 'SYNCED' AND isPendingDelete = 0
        """
    )
    suspend fun getUnsyncedNetDelta(dbName: String, accountId: Long): Double

    @Query(
        """
        SELECT COALESCE(SUM(amount), 0.0) FROM transactions
        WHERE dbName = :dbName AND accountId = :accountId AND isPendingDelete = 1
        """
    )
    suspend fun getPendingDeleteNetAmount(dbName: String, accountId: Long): Double

    @Query("SELECT * FROM transactions WHERE localId = :localId LIMIT 1")
    suspend fun getByLocalId(localId: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE clientUuid = :clientUuid")
    suspend fun getByClientUuid(clientUuid: String): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE dbName = :dbName AND serverId = :serverId LIMIT 1")
    suspend fun getByServerId(dbName: String, serverId: Long): TransactionEntity?

    @Query(
        """
        SELECT serverId FROM transactions
        WHERE dbName = :dbName AND accountId = :accountId
          AND serverId IS NOT NULL
          AND (syncStatus != 'SYNCED' OR isPendingDelete = 1)
        """
    )
    suspend fun getProtectedServerIds(dbName: String, accountId: Long): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<TransactionEntity>)

    @Query(
        """
        DELETE FROM transactions
        WHERE dbName = :dbName AND accountId = :accountId
          AND syncStatus = 'SYNCED' AND isPendingDelete = 0
        """
    )
    suspend fun deleteSyncedForAccount(dbName: String, accountId: Long)

    @Query("DELETE FROM transactions WHERE clientUuid = :clientUuid")
    suspend fun deleteByClientUuid(clientUuid: String)

    @Query("DELETE FROM transactions WHERE localId = :localId")
    suspend fun deleteByLocalId(localId: String)

    @Query(
        """
        UPDATE transactions
        SET syncStatus = :status, syncError = :error, localUpdatedAt = :now
        WHERE clientUuid = :clientUuid
        """
    )
    suspend fun updateSyncStateByClientUuid(
        clientUuid: String,
        status: String,
        error: String?,
        now: Long = System.currentTimeMillis(),
    )

    @Query("DELETE FROM bank_reconcile_lines WHERE dbName = :dbName AND accountId = :accountId")
    suspend fun deleteReconcileLinesForAccount(dbName: String, accountId: Long)

    @Query("SELECT * FROM bank_reconcile_lines WHERE dbName = :dbName AND transactionServerId IN (:txIds) ORDER BY bankTxnDate ASC, serverId ASC")
    suspend fun getReconcileLinesForTxIds(dbName: String, txIds: List<Long>): List<BankReconcileLineEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReconcileLines(lines: List<BankReconcileLineEntity>)

    /**
     * Pull-protection merge:
     * 1) Never deletes or overwrites local rows in PENDING/SYNCING/FAILED/NEEDS_AUTH/NEEDS_VERIFY
     *    or rows marked isPendingDelete = 1.
     * 2) Skips incoming server rows whose serverId matches a protected local row.
     */
    @Transaction
    suspend fun mergeServerTransactions(
        dbName: String,
        accountId: Long,
        serverRows: List<TransactionEntity>,
        reconcileLines: List<BankReconcileLineEntity>,
    ) {
        val protectedIds = getProtectedServerIds(dbName, accountId).toHashSet()
        deleteSyncedForAccount(dbName, accountId)
        val safeInsert = serverRows.filter { row ->
            row.serverId == null || !protectedIds.contains(row.serverId)
        }
        if (safeInsert.isNotEmpty()) {
            upsertAll(safeInsert)
        }
        deleteReconcileLinesForAccount(dbName, accountId)
        if (reconcileLines.isNotEmpty()) {
            upsertReconcileLines(reconcileLines)
        }
    }
}

@Dao
interface SyncQueueDao {
    @Query("SELECT * FROM sync_queue ORDER BY id ASC")
    fun observeAll(): Flow<List<SyncQueueEntity>>

    @Query("SELECT COUNT(*) FROM sync_queue WHERE status IN ('PENDING', 'SYNCING', 'FAILED', 'NEEDS_AUTH', 'NEEDS_VERIFY')")
    fun observeActiveCount(): Flow<Int>

    @Query("SELECT * FROM sync_queue WHERE status = 'PENDING' ORDER BY id ASC")
    suspend fun getPendingFifo(): List<SyncQueueEntity>

    @Query("SELECT * FROM sync_queue WHERE clientUuid = :clientUuid LIMIT 1")
    suspend fun getByClientUuid(clientUuid: String): SyncQueueEntity?

    @Query("SELECT * FROM sync_queue WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): SyncQueueEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: SyncQueueEntity): Long

    @Update
    suspend fun update(item: SyncQueueEntity)

    @Query("DELETE FROM sync_queue WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM sync_queue WHERE clientUuid = :clientUuid")
    suspend fun deleteByClientUuid(clientUuid: String)

    @Query(
        """
        UPDATE sync_queue
        SET status = :status, retryCount = :retryCount, lastError = :lastError, httpStatus = :httpStatus, updatedAt = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun updateStatus(
        id: Long,
        status: String,
        retryCount: Int,
        lastError: String?,
        httpStatus: Int?,
        updatedAt: Long = System.currentTimeMillis(),
    )

    @Query("UPDATE sync_queue SET status = 'PENDING', lastError = NULL, httpStatus = NULL, updatedAt = :now WHERE id = :id")
    suspend fun resetToPending(id: Long, now: Long = System.currentTimeMillis())

    @Query(
        """
        UPDATE sync_queue
        SET status = 'PENDING', lastError = NULL, httpStatus = NULL, updatedAt = :now
        WHERE status IN ('FAILED', 'NEEDS_AUTH', 'NEEDS_VERIFY')
        """
    )
    suspend fun resetAllRetryableToPending(now: Long = System.currentTimeMillis())
}

@Dao
interface LedgerCacheDao {
    @Query("SELECT * FROM unified_ledgers WHERE dbName = :dbName ORDER BY ledgerKind ASC, ledgerName COLLATE NOCASE ASC")
    fun observeLedgers(dbName: String): Flow<List<UnifiedLedgerEntity>>

    @Query("SELECT * FROM ledger_rows WHERE dbName = :dbName AND ledgerName = :ledgerName ORDER BY txDate ASC, txId ASC")
    fun observeLedgerRows(dbName: String, ledgerName: String): Flow<List<LedgerRowEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLedgers(items: List<UnifiedLedgerEntity>)

    @Query("DELETE FROM unified_ledgers WHERE dbName = :dbName")
    suspend fun deleteLedgers(dbName: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLedgerRows(items: List<LedgerRowEntity>)

    @Query("DELETE FROM ledger_rows WHERE dbName = :dbName AND ledgerName = :ledgerName")
    suspend fun deleteLedgerRows(dbName: String, ledgerName: String)

    @Transaction
    suspend fun replaceLedgers(dbName: String, items: List<UnifiedLedgerEntity>) {
        deleteLedgers(dbName)
        if (items.isNotEmpty()) upsertLedgers(items)
    }

    @Transaction
    suspend fun replaceLedgerRows(dbName: String, ledgerName: String, items: List<LedgerRowEntity>) {
        deleteLedgerRows(dbName, ledgerName)
        if (items.isNotEmpty()) upsertLedgerRows(items)
    }
}

@Dao
interface PortfolioDao {
    @Query("SELECT * FROM portfolio_holdings WHERE dbName = :dbName ORDER BY totalCost DESC")
    fun observeHoldings(dbName: String): Flow<List<PortfolioHoldingEntity>>

    @Query("SELECT * FROM market_indices WHERE dbName = :dbName")
    fun observeIndices(dbName: String): Flow<List<MarketIndexEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHoldings(items: List<PortfolioHoldingEntity>)

    @Query("DELETE FROM portfolio_holdings WHERE dbName = :dbName")
    suspend fun deleteHoldings(dbName: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertIndices(items: List<MarketIndexEntity>)

    @Query("DELETE FROM market_indices WHERE dbName = :dbName")
    suspend fun deleteIndices(dbName: String)

    @Transaction
    suspend fun replaceHoldings(dbName: String, items: List<PortfolioHoldingEntity>) {
        deleteHoldings(dbName)
        if (items.isNotEmpty()) upsertHoldings(items)
    }

    @Transaction
    suspend fun replaceIndices(dbName: String, items: List<MarketIndexEntity>) {
        deleteIndices(dbName)
        if (items.isNotEmpty()) upsertIndices(items)
    }
}

@Dao
interface CachedPdfDao {
    @Query("SELECT * FROM cached_pdfs WHERE dbName = :dbName AND cacheKey = :cacheKey LIMIT 1")
    suspend fun getByKey(dbName: String, cacheKey: String): CachedPdfEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CachedPdfEntity)
}
