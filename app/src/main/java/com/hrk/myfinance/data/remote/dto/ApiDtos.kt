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
