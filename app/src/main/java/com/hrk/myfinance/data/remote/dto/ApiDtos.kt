package com.hrk.myfinance.data.remote.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class HealthResponse(
    val status: String,
    @Json(name = "tailscale_node") val tailscaleNode: String? = null,
    @Json(name = "active_db") val activeDb: String? = null,
)

@JsonClass(generateAdapter = true)
data class DeviceInfoDto(
    val id: Long? = null,
    @Json(name = "device_name") val deviceName: String? = null,
    @Json(name = "key_prefix") val keyPrefix: String? = null,
    val scope: String? = null,
    @Json(name = "allowed_member") val allowedMember: String? = null,
    @Json(name = "is_active") val isActive: Boolean? = null,
)

@JsonClass(generateAdapter = true)
data class DeviceVerifyResponse(
    val valid: Boolean? = null,
    val authenticated: Boolean? = null,
    @Json(name = "auth_mode") val authMode: String? = null,
    @Json(name = "resolved_ip") val resolvedIp: String? = null,
    val device: DeviceInfoDto? = null,
)

@JsonClass(generateAdapter = true)
data class AccountDto(
    val id: Long,
    val name: String,
    val type: String,
    val balance: Double = 0.0,
    @Json(name = "currency_id") val currencyId: Long? = null,
    @Json(name = "currency_code") val currencyCode: String? = "INR",
    @Json(name = "currency_symbol") val currencySymbol: String? = "₹",
    @Json(name = "exchange_rate") val exchangeRate: Double? = 1.0,
    val description: String? = "",
    val member: String? = "",
    @Json(name = "opening_balance") val openingBalance: Double? = 0.0,
    @Json(name = "opening_date") val openingDate: String? = null,
    @Json(name = "hide_in_sidebar") val hideInSidebar: Boolean? = false,
    @Json(name = "exclude_from_net_worth") val excludeFromNetWorth: Boolean? = false,
    @Json(name = "is_closed") val isClosed: Boolean? = false,
)

@JsonClass(generateAdapter = true)
data class CurrencyDto(
    val id: Long,
    val name: String,
    val code: String? = null,
    val symbol: String,
    @Json(name = "exchange_rate") val exchangeRate: Double = 1.0,
    @Json(name = "is_home") val isHome: Boolean = false,
    @Json(name = "is_active") val isActive: Boolean = true,
)

@JsonClass(generateAdapter = true)
data class CategoryDto(
    val id: Long,
    val name: String,
    val type: String,
)

@JsonClass(generateAdapter = true)
data class TagDto(
    val id: Long? = null,
    val name: String,
    val member: String? = null,
)

@JsonClass(generateAdapter = true)
data class BankReconcileLineDto(
    val id: Long,
    @Json(name = "bank_txn_date") val bankTxnDate: String,
    @Json(name = "bank_value_date") val bankValueDate: String? = null,
    @Json(name = "bank_ref_no") val bankRefNo: String? = null,
    @Json(name = "bank_narration") val bankNarration: String,
    val direction: String,
    val amount: String,
    @Json(name = "reconciled_at") val reconciledAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class AttachmentDto(
    val originalName: String? = null,
    val filename: String? = null,
    val path: String? = null,
    val uploadedAt: String? = null,
    val localPath: String? = null,
    val mimeType: String? = null,
    val pendingUpload: Boolean = false,
    val clientUuid: String? = null,
)

@JsonClass(generateAdapter = true)
data class AttachFileResponse(
    val status: String,
    val file: AttachmentDto? = null,
    @Json(name = "linked_ids") val linkedIds: List<Long>? = null,
)

@JsonClass(generateAdapter = true)
data class TransactionDto(
    val id: Long,
    @Json(name = "account_id") val accountId: Long,
    val date: String,
    val payee: String? = "",
    val category: String? = "",
    val tag: String? = "",
    val memo: String? = "",
    @Json(name = "parent_memo") val parentMemo: String? = null,
    val amount: Double = 0.0,
    val attachments: List<AttachmentDto>? = emptyList(),
    @Json(name = "is_reconciled") val isReconciled: Boolean = false,
    @Json(name = "bank_narration") val bankNarration: String? = null,
    @Json(name = "bank_ref_no") val bankRefNo: String? = null,
    @Json(name = "bank_value_date") val bankValueDate: String? = null,
    @Json(name = "reconciled_at") val reconciledAt: String? = null,
    @Json(name = "bank_reconcile_lines") val bankReconcileLines: List<BankReconcileLineDto>? = emptyList(),
)

@JsonClass(generateAdapter = true)
data class TransactionCreateRequest(
    @Json(name = "account_id") val accountId: Long,
    val date: String,
    val payee: String,
    val category: String,
    val tag: String = "",
    val memo: String = "",
    @Json(name = "parent_memo") val parentMemo: String? = null,
    val amount: Double,
)

@JsonClass(generateAdapter = true)
data class TransactionCreateResponse(
    val status: String,
    val id: Long? = null,
)

@JsonClass(generateAdapter = true)
data class StatusResponse(
    val status: String,
)

/**
 * Atomic payload stored in SyncQueueEntity.payloadJson.
 * Supports single transactions, transfers (with partner leg), and [S-XXXX] split groups.
 */
@JsonClass(generateAdapter = true)
data class QueuedSplitLinePayload(
    val localId: String,
    val serverId: Long? = null,
    val amount: Double,
    val category: String,
    val tag: String = "",
    val memo: String = "",
    val isTransfer: Boolean = false,
    val targetAccountId: Long? = null,
    val targetAccountName: String? = null,
)

@JsonClass(generateAdapter = true)
data class QueuedTransactionPayload(
    val accountId: Long,
    val accountName: String,
    val date: String,
    val payee: String,
    val category: String = "",
    val tag: String = "",
    val memo: String = "",
    val parentMemo: String? = null,
    val amount: Double = 0.0,
    val serverId: Long? = null,
    val isTransfer: Boolean = false,
    val targetAccountId: Long? = null,
    val targetAccountName: String? = null,
    val splitGroupCode: String? = null,
    val splitLines: List<QueuedSplitLinePayload> = emptyList(),
    val removedServerIds: List<Long> = emptyList(),
    val localReceiptUris: List<String> = emptyList(),
    val localTransactionId: String? = null,
    val localReceiptPath: String? = null,
    val receiptOriginalName: String? = null,
    val receiptMimeType: String? = null,
    val localBhavcopyPath: String? = null,
    val bhavcopyFileName: String? = null,
    val bhavcopyMimeType: String? = null,
)

@JsonClass(generateAdapter = true)
data class BhavcopyUploadResponse(
    val success: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    @Json(name = "updated_count") val updatedCount: Int = 0,
    @Json(name = "historical_archived_count") val historicalArchivedCount: Int = 0,
    @Json(name = "trade_date") val tradeDate: String? = null,
    @Json(name = "price_date") val priceDate: String? = null,
)

@JsonClass(generateAdapter = true)
data class UnifiedLedgerDto(
    @Json(name = "ledger_name") val ledgerName: String,
    @Json(name = "ledger_kind") val ledgerKind: String,
)

@JsonClass(generateAdapter = true)
data class LedgerReportRowDto(
    @Json(name = "tx_id") val txId: Long,
    @Json(name = "tx_date") val txDate: String,
    @Json(name = "contra_ledger") val contraLedger: String? = "",
    val category: String? = "",
    val tag: String? = "",
    val memo: String? = "",
    val debit: Double = 0.0,
    val credit: Double = 0.0,
    @Json(name = "running_balance") val runningBalance: Double = 0.0,
    @Json(name = "bank_ref_no") val bankRefNo: String? = null,
    @Json(name = "bank_ref_nos") val bankRefNos: List<String>? = emptyList(),
    @Json(name = "reconciled_at") val reconciledAt: String? = null,
    @Json(name = "is_reconciled") val isReconciled: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class PortfolioHoldingDto(
    @Json(name = "account_id") val accountId: Long,
    @Json(name = "account_name") val accountName: String,
    @Json(name = "account_type") val accountType: String = "",
    val member: String? = "",
    val security: String,
    @Json(name = "short_name") val shortName: String? = null,
    val symbol: String? = null,
    val classification: String? = "Other Investments",
    val shares: Double = 0.0,
    @Json(name = "total_cost") val totalCost: Double = 0.0,
    @Json(name = "avg_cost") val avgCost: Double = 0.0,
    val cmp: Double = 0.0,
    @Json(name = "prev_close") val prevClose: Double = 0.0,
    @Json(name = "market_value") val marketValue: Double = 0.0,
    val xirr: Double? = null,
    val cagr: Double? = null,
    @Json(name = "dividend_yield") val dividendYield: Double? = 0.0,
)

@JsonClass(generateAdapter = true)
data class ConsolidatedPortfolioResponse(
    val holdings: List<PortfolioHoldingDto> = emptyList(),
    @Json(name = "portfolio_xirr") val portfolioXirr: Double? = null,
    @Json(name = "portfolio_cagr") val portfolioCagr: Double? = null,
    @Json(name = "as_of_date") val asOfDate: String? = null,
)

@JsonClass(generateAdapter = true)
data class LivePriceDto(
    @Json(name = "current_price") val currentPrice: Double? = null,
    @Json(name = "previous_close") val previousClose: Double? = null,
    @Json(name = "dividend_yield_pct") val dividendYieldPct: Double? = null,
)

@JsonClass(generateAdapter = true)
data class InvestmentHistoryDto(
    val id: Long = 0L,
    @Json(name = "account_id") val accountId: Long = 0L,
    val date: String = "",
    val action: String = "",
    val security: String = "",
    val symbol: String? = null,
    val shares: Double = 0.0,
    val price: Double = 0.0,
    val commission: Double = 0.0,
    val amount: Double = 0.0,
    val memo: String? = null,
    val tag: String? = null,
    val classification: String? = null,
)

@JsonClass(generateAdapter = true)
data class IndexQuoteDto(
    val value: Double = 0.0,
    val change: Double? = null,
    @Json(name = "prev_close") val prevClose: Double? = null,
    @Json(name = "stale_prev_close") val stalePrevClose: Boolean? = false,
)

@JsonClass(generateAdapter = true)
data class MarketIndicesResponse(
    val sensex: IndexQuoteDto? = null,
    val nifty: IndexQuoteDto? = null,
    val midcap: IndexQuoteDto? = null,
    val smallcap: IndexQuoteDto? = null,
)

@JsonClass(generateAdapter = true)
data class AccountAttachmentDto(
    val filename: String,
    val url: String = "",
)

@JsonClass(generateAdapter = true)
data class InvestmentCreateRequest(
    @Json(name = "account_id") val accountId: Long,
    val date: String,
    val action: String,
    val security: String,
    val memo: String = "",
    val tag: String = "",
    val symbol: String = "",
    val shares: Double = 0.0,
    val price: Double = 0.0,
    val commission: Double = 0.0,
    val amount: Double = 0.0,
)
