package com.hrk.myfinance.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

object SyncStatus {
    const val SYNCED = "SYNCED"
    const val PENDING = "PENDING"
    const val SYNCING = "SYNCING"
    const val FAILED = "FAILED"
    const val NEEDS_AUTH = "NEEDS_AUTH"
    const val NEEDS_VERIFY = "NEEDS_VERIFY"

    val PROTECTED_LOCAL_STATUSES = setOf(PENDING, SYNCING, FAILED, NEEDS_AUTH, NEEDS_VERIFY)
}

object SyncOpType {
    const val CREATE_SINGLE = "CREATE_SINGLE"
    const val UPDATE_SINGLE = "UPDATE_SINGLE"
    const val DELETE_SINGLE = "DELETE_SINGLE"
    const val CREATE_SPLIT_GROUP = "CREATE_SPLIT_GROUP"
    const val UPDATE_SPLIT_GROUP = "UPDATE_SPLIT_GROUP"
    const val DELETE_SPLIT_GROUP = "DELETE_SPLIT_GROUP"
    const val UPLOAD_RECEIPT = "UPLOAD_RECEIPT"
    const val UPLOAD_BHAVCOPY = "UPLOAD_BHAVCOPY"
    const val CREATE_INVESTMENT = "CREATE_INVESTMENT"
}

@Entity(
    tableName = "accounts",
    primaryKeys = ["dbName", "id"],
)
data class AccountEntity(
    val dbName: String,
    val id: Long,
    val name: String,
    val type: String,
    val balance: Double,
    val currencyId: Long?,
    val currencyCode: String,
    val currencySymbol: String,
    val exchangeRate: Double,
    val description: String = "",
    val member: String = "",
    val openingBalance: Double = 0.0,
    val openingDate: String? = null,
    val hideInSidebar: Boolean = false,
    val excludeFromNetWorth: Boolean = false,
    val isClosed: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "currencies",
    primaryKeys = ["dbName", "id"],
)
data class CurrencyEntity(
    val dbName: String,
    val id: Long,
    val name: String,
    val code: String?,
    val symbol: String,
    val exchangeRate: Double,
    val isHome: Boolean,
    val isActive: Boolean,
)

@Entity(
    tableName = "categories",
    primaryKeys = ["dbName", "id"],
)
data class CategoryEntity(
    val dbName: String,
    val id: Long,
    val name: String,
    val type: String,
)

@Entity(
    tableName = "tags",
    indices = [Index(value = ["dbName", "name"], unique = true)],
)
data class TagEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0,
    val dbName: String,
    val serverId: Long?,
    val name: String,
    val member: String? = null,
)

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["dbName", "accountId", "date"]),
        Index(value = ["dbName", "serverId"]),
        Index(value = ["clientUuid"]),
        Index(value = ["dbName", "splitGroupCode"]),
    ],
)
data class TransactionEntity(
    @PrimaryKey val localId: String,
    val dbName: String,
    val serverId: Long? = null,
    val clientUuid: String,
    val accountId: Long,
    val date: String,
    val payee: String = "",
    val category: String = "",
    val tag: String = "",
    val memo: String = "",
    val parentMemo: String? = null,
    val amount: Double,
    val attachmentsJson: String = "[]",
    val splitGroupCode: String? = null,
    val isReconciled: Boolean = false,
    val bankNarration: String? = null,
    val bankRefNo: String? = null,
    val bankValueDate: String? = null,
    val reconciledAt: String? = null,
    val isPendingDelete: Boolean = false,
    val syncStatus: String = SyncStatus.SYNCED,
    val syncError: String? = null,
    val localUpdatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "bank_reconcile_lines",
    indices = [Index(value = ["dbName", "transactionServerId"])],
)
data class BankReconcileLineEntity(
    @PrimaryKey val localId: String,
    val dbName: String,
    val serverId: Long,
    val accountId: Long,
    val transactionServerId: Long,
    val bankTxnDate: String,
    val bankValueDate: String? = null,
    val bankRefNo: String? = null,
    val bankNarration: String,
    val direction: String,
    val amount: String,
    val reconciledAt: String? = null,
)

@Entity(
    tableName = "sync_queue",
    indices = [
        Index(value = ["clientUuid"], unique = true),
        Index(value = ["status", "id"]),
        Index(value = ["targetDb", "accountId"]),
    ],
)
data class SyncQueueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val clientUuid: String,
    val targetDb: String,
    val operationType: String,
    val accountId: Long,
    val splitGroupCode: String? = null,
    val payloadJson: String,
    val status: String = SyncStatus.PENDING,
    val retryCount: Int = 0,
    val lastError: String? = null,
    val httpStatus: Int? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "unified_ledgers",
    primaryKeys = ["dbName", "ledgerKind", "ledgerName"],
)
data class UnifiedLedgerEntity(
    val dbName: String,
    val ledgerKind: String,
    val ledgerName: String,
    val balance: Double = 0.0,
)

@Entity(
    tableName = "ledger_rows",
    indices = [Index(value = ["dbName", "ledgerName", "txDate"])],
)
data class LedgerRowEntity(
    @PrimaryKey val localId: String,
    val dbName: String,
    val ledgerName: String,
    val txId: Long,
    val txDate: String,
    val contraLedger: String,
    val category: String,
    val tag: String,
    val memo: String,
    val debit: Double,
    val credit: Double,
    val runningBalance: Double,
    val isReconciled: Boolean = false,
    val bankRefNo: String? = null,
    val reconciledAt: String? = null,
)

@Entity(
    tableName = "portfolio_holdings",
    primaryKeys = ["dbName", "symbol", "accountId"],
)
data class PortfolioHoldingEntity(
    val dbName: String,
    val symbol: String,
    val accountId: Long,
    val accountName: String,
    val accountType: String,
    val member: String,
    val security: String,
    val shortName: String,
    val classification: String,
    val shares: Double,
    val avgPrice: Double,
    val totalCost: Double,
    val cmp: Double,
    val prevClose: Double,
    val marketValue: Double,
    val xirr: Double? = null,
    val cagr: Double? = null,
    val dividendYield: Double = 0.0,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "market_indices",
    primaryKeys = ["dbName", "label"],
)
data class MarketIndexEntity(
    val dbName: String,
    val label: String,
    val value: Double,
    val change: Double?,
    val prevClose: Double?,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "cached_pdfs",
    primaryKeys = ["dbName", "cacheKey"],
)
data class CachedPdfEntity(
    val dbName: String,
    val cacheKey: String,
    val reportType: String,
    val filePath: String,
    val downloadedAt: Long = System.currentTimeMillis(),
)
