package com.hrk.myfinance.domain

import com.hrk.myfinance.data.local.entity.LedgerRowEntity
import com.hrk.myfinance.data.local.entity.TransactionEntity
import java.util.Locale

enum class LedgerEntryType {
    SPLIT,
    TRANSFER,
    DEPOSIT,
    PAYMENT,
}

enum class LedgerViewMode {
    NET_EXPENSE,
    PARTY_LEDGER,
}

data class ProjectedLedgerLine(
    val key: String,
    val txId: Long,
    val txDate: String,
    val vchLabel: String,
    val particulars: String,
    val subLabel: String,
    val category: String,
    val tag: String,
    val memo: String,
    val debit: Double,
    val credit: Double,
    val displayBalance: Double,
    val entryType: LedgerEntryType,
    val splitId: String?,
    val splitCount: Int,
    val isReconciled: Boolean,
    val bankRefNo: String?,
    val reconciledAt: String?,
    val isSynthetic: Boolean = false,
)

data class LedgerProjectionResult(
    val lines: List<ProjectedLedgerLine>,
    val totalDebit: Double,
    val totalCredit: Double,
    val closingBalance: Double,
    val isFiltered: Boolean,
)

object LedgerProjection {

    fun classifyLedgerEntryType(
        category: String,
        contraLedger: String,
        memo: String,
        debit: Double,
        credit: Double,
        isPayeeLedger: Boolean,
        ledgerName: String,
        rawTxn: TransactionEntity? = null,
    ): LedgerEntryType {
        val rawMemo = rawTxn?.memo ?: memo
        if (SplitMath.extractSplitInfo(rawMemo) != null) {
            return LedgerEntryType.SPLIT
        }
        val cat = (rawTxn?.category ?: category).trim()
        val payee = (rawTxn?.payee ?: contraLedger).trim().lowercase(Locale.ROOT)
        val isTransferCat = cat.startsWith("[") && cat.endsWith("]")
        val isSelf = isTransferCat && ledgerName.isNotBlank() &&
            cat.substring(1, cat.length - 1).trim().equals(ledgerName.trim(), ignoreCase = true)
        val isOpening = payee == "opening balance"
        if (isTransferCat && !isSelf && !isOpening) {
            return LedgerEntryType.TRANSFER
        }

        if (rawTxn != null) {
            if (rawTxn.amount > 0.0) return LedgerEntryType.DEPOSIT
            if (rawTxn.amount < 0.0) return LedgerEntryType.PAYMENT
        }

        if (isPayeeLedger) {
            return if (credit > 0.0 && debit == 0.0) LedgerEntryType.DEPOSIT else LedgerEntryType.PAYMENT
        }
        return if (debit > 0.0 && credit == 0.0) LedgerEntryType.DEPOSIT else LedgerEntryType.PAYMENT
    }

    fun projectNetExpense(
        rows: List<LedgerRowEntity>,
        ledgerName: String,
        isPayeeLedger: Boolean,
        memberFilter: String = "All",
        searchQuery: String = "",
        txnByServerId: Map<Long, TransactionEntity> = emptyMap(),
        splitCountsByCode: Map<String, Int> = emptyMap(),
    ): LedgerProjectionResult {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        val isFiltered = memberFilter != "All" || q.isNotEmpty()

        val filtered = rows.filter { r ->
            if (memberFilter != "All") {
                val rowTags = r.tag.split(",").map { it.trim() }
                if (!rowTags.contains(memberFilter)) return@filter false
            }
            if (q.isNotEmpty()) {
                val hay = listOf(
                    r.txDate,
                    r.contraLedger,
                    r.category,
                    r.tag,
                    r.memo,
                    r.debit.toString(),
                    r.credit.toString(),
                ).joinToString(" ").lowercase(Locale.ROOT)
                if (!hay.contains(q)) return@filter false
            }
            true
        }

        var totalDebitPaise = 0L
        var totalCreditPaise = 0L
        var runningPaise = 0L

        val lines = filtered.map { r ->
            val drPaise = MoneyMath.toPaise(r.debit)
            val crPaise = MoneyMath.toPaise(r.credit)
            totalDebitPaise += drPaise
            totalCreditPaise += crPaise
            runningPaise += (drPaise - crPaise)

            val rawTxn = txnByServerId[r.txId]
            val entryType = classifyLedgerEntryType(
                category = r.category,
                contraLedger = r.contraLedger,
                memo = r.memo,
                debit = r.debit,
                credit = r.credit,
                isPayeeLedger = isPayeeLedger,
                ledgerName = ledgerName,
                rawTxn = rawTxn,
            )
            val splitInfo = SplitMath.extractSplitInfo(rawTxn?.memo ?: r.memo)
            val splitId = splitInfo?.splitId
            val splitCount = splitId?.let { splitCountsByCode[it] ?: 0 } ?: 0
            val vchLabel = when (entryType) {
                LedgerEntryType.SPLIT -> if (splitCount > 1) "SPLIT · $splitCount" else "SPLIT"
                LedgerEntryType.TRANSFER -> "TRANSFER"
                LedgerEntryType.DEPOSIT -> "DEPOSIT"
                LedgerEntryType.PAYMENT -> "PAYMENT"
            }

            ProjectedLedgerLine(
                key = r.localId,
                txId = r.txId,
                txDate = r.txDate,
                vchLabel = vchLabel,
                particulars = r.contraLedger.ifBlank { "Uncategorized" },
                subLabel = r.category,
                category = r.category,
                tag = r.tag,
                memo = r.memo,
                debit = r.debit,
                credit = r.credit,
                displayBalance = if (isFiltered) MoneyMath.fromPaise(runningPaise) else r.runningBalance,
                entryType = entryType,
                splitId = splitId,
                splitCount = splitCount,
                isReconciled = r.isReconciled,
                bankRefNo = r.bankRefNo,
                reconciledAt = r.reconciledAt,
            )
        }

        val closing = lines.lastOrNull()?.displayBalance ?: 0.0
        return LedgerProjectionResult(
            lines = lines,
            totalDebit = MoneyMath.fromPaise(totalDebitPaise),
            totalCredit = MoneyMath.fromPaise(totalCreditPaise),
            closingBalance = closing,
            isFiltered = isFiltered,
        )
    }

    /**
     * Party Ledger (Bill + Payment) projection for Payee ledgers:
     * Retail outflow (debit > 0, credit == 0) expands into:
     *   1) Purchase (Credit) — "By Purchases"
     *   2) Payment (Debit)   — "To <Contra Account>" / "Against Bill"
     */
    fun projectPartyLedger(netResult: LedgerProjectionResult): LedgerProjectionResult {
        var totalDrPaise = 0L
        var totalCrPaise = 0L
        var runningPaise = 0L
        var pairIdx = 0
        val out = mutableListOf<ProjectedLedgerLine>()

        for (r in netResult.lines) {
            val drPaise = MoneyMath.toPaise(r.debit)
            val crPaise = MoneyMath.toPaise(r.credit)
            if (drPaise > 0L && crPaise == 0L) {
                runningPaise -= drPaise
                totalCrPaise += drPaise
                out.add(
                    r.copy(
                        key = "${r.txId}-purchase-$pairIdx",
                        vchLabel = "PURCHASE",
                        particulars = "By Purchases",
                        subLabel = r.category,
                        debit = 0.0,
                        credit = r.debit,
                        displayBalance = MoneyMath.fromPaise(runningPaise),
                        isSynthetic = true,
                    ),
                )

                val settlementParts = mutableListOf<String>()
                if (!r.bankRefNo.isNullOrBlank()) settlementParts.add("Ref: ${r.bankRefNo}")
                if (r.isReconciled) {
                    settlementParts.add(if (!r.reconciledAt.isNullOrBlank()) "Rec: ${r.reconciledAt.take(10)}" else "Reconciled")
                }
                if (settlementParts.isEmpty()) settlementParts.add("Against bill")
                settlementParts.add("Txn #${r.txId}")

                runningPaise += drPaise
                totalDrPaise += drPaise
                out.add(
                    r.copy(
                        key = "${r.txId}-payment-$pairIdx",
                        vchLabel = "PAYMENT",
                        particulars = "To ${r.particulars}",
                        subLabel = "Against Bill",
                        tag = "",
                        memo = settlementParts.joinToString(" • "),
                        debit = r.debit,
                        credit = 0.0,
                        displayBalance = MoneyMath.fromPaise(runningPaise),
                        isSynthetic = true,
                    ),
                )
                pairIdx += 1
            } else {
                totalDrPaise += drPaise
                totalCrPaise += crPaise
                runningPaise += (drPaise - crPaise)
                out.add(
                    r.copy(
                        key = "${r.txId}-single-$pairIdx",
                        vchLabel = if (crPaise > 0L && drPaise == 0L) "DEPOSIT" else r.vchLabel,
                        displayBalance = MoneyMath.fromPaise(runningPaise),
                        isSynthetic = true,
                    ),
                )
                pairIdx += 1
            }
        }

        return LedgerProjectionResult(
            lines = out,
            totalDebit = MoneyMath.fromPaise(totalDrPaise),
            totalCredit = MoneyMath.fromPaise(totalCrPaise),
            closingBalance = out.lastOrNull()?.displayBalance ?: 0.0,
            isFiltered = netResult.isFiltered,
        )
    }

    fun formatDrCrBalance(symbol: String, balance: Double): String {
        val absVal = kotlin.math.abs(balance)
        val formatted = String.format(Locale("en", "IN"), "%,.2f", absVal)
        return if (absVal < 0.005) "$symbol$formatted" else "$symbol$formatted ${if (balance >= 0) "Dr" else "Cr"}"
    }
}
