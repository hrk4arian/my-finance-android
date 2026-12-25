package com.hrk.myfinance.domain

import com.hrk.myfinance.data.local.entity.AccountEntity
import com.hrk.myfinance.data.local.entity.TransactionEntity
import java.util.Locale
import kotlin.math.abs

data class GroupedHistoryEntry(
    val accountId: Long,
    val date: String,
    val payee: String,
    val category: String,
    val tag: String,
    val memo: String,
    val amount: Double,
    val splitGroupCode: String? = null,
    val splitCount: Int = 1,
    val sortOrderKey: Long = 0L,
)

enum class EntryAutoFillMode {
    EXPENSE,
    INCOME,
    TRANSFER,
    SPLIT,
}

data class PayeeAutoFillResult(
    val payee: String,
    val mode: EntryAutoFillMode,
    val category: String,
    val targetAccountId: Long?,
    val tag: String,
    val memo: String,
    val amountText: String,
    val signedAmount: Double,
)

object PayeeHistoryResolver {
    private val SPLIT_TAG_REGEX = Regex("""^(\[S-[A-Za-z0-9]+\])""")

    fun isBankingAccount(acc: AccountEntity): Boolean =
        acc.type != "Google Sheet" && !acc.type.contains("Investment", ignoreCase = true)

    fun extractTransferTargetName(category: String?): String {
        val s = category?.trim().orEmpty()
        return if (s.startsWith("[") && s.endsWith("]") && s.length >= 2) {
            s.substring(1, s.length - 1).trim()
        } else {
            ""
        }
    }

    fun resolveTransferTargetAccountId(
        category: String?,
        bankingAccounts: List<AccountEntity>,
        activeAccountId: Long?,
    ): Long? {
        val targetName = extractTransferTargetName(category).lowercase(Locale.ROOT)
        if (targetName.isEmpty()) return null
        return bankingAccounts.firstOrNull { acc ->
            acc.name.trim().lowercase(Locale.ROOT) == targetName && acc.id != activeAccountId
        }?.id
    }

    /**
     * Exact port of groupSplitTransactionsForHistory in payeeHistory.js:
     * Collapses [S-XXXX] split sub-entries into one main entry per split group
     * with paise-exact summed amount and dominant category/tag (by largest |amount|).
     */
    fun groupSplitTransactionsForHistory(txns: List<TransactionEntity>): List<GroupedHistoryEntry> {
        if (txns.isEmpty()) return emptyList()
        val out = mutableListOf<GroupedHistoryEntry>()
        val splitGroupIndex = mutableMapOf<String, Int>()
        val dominantAbsPaise = mutableMapOf<String, Long>()
        val groupPaise = mutableMapOf<String, Long>()

        for (t in txns) {
            val match = SPLIT_TAG_REGEX.find(t.memo.trimStart())
            if (match == null) {
                out.add(
                    GroupedHistoryEntry(
                        accountId = t.accountId,
                        date = t.date.take(10),
                        payee = t.payee,
                        category = t.category,
                        tag = t.tag,
                        memo = SplitMath.cleanMemo(t.memo),
                        amount = t.amount,
                        splitGroupCode = null,
                        splitCount = 1,
                        sortOrderKey = t.serverId ?: t.localUpdatedAt,
                    ),
                )
                continue
            }

            val splitCode = match.groupValues[1].uppercase(Locale.ROOT)
            val key = "${t.accountId}::${t.date.take(10)}::${t.payee.trim().lowercase(Locale.ROOT)}::$splitCode"
            val paise = MoneyMath.toPaise(t.amount)
            val absPaise = abs(paise)
            val orderKey = t.serverId ?: t.localUpdatedAt

            val existingIdx = splitGroupIndex[key]
            if (existingIdx == null) {
                splitGroupIndex[key] = out.size
                dominantAbsPaise[key] = absPaise
                groupPaise[key] = paise
                out.add(
                    GroupedHistoryEntry(
                        accountId = t.accountId,
                        date = t.date.take(10),
                        payee = t.payee,
                        category = t.category,
                        tag = t.tag,
                        memo = SplitMath.cleanMemo(t.memo),
                        amount = MoneyMath.fromPaise(paise),
                        splitGroupCode = splitCode,
                        splitCount = 1,
                        sortOrderKey = orderKey,
                    ),
                )
            } else {
                val grp = out[existingIdx]
                val newSumPaise = (groupPaise[key] ?: 0L) + paise
                groupPaise[key] = newSumPaise
                val newCount = grp.splitCount + 1
                var newCat = grp.category
                var newTag = grp.tag
                val curDom = dominantAbsPaise[key] ?: 0L
                if (absPaise > curDom) {
                    dominantAbsPaise[key] = absPaise
                    if (t.category.isNotBlank()) newCat = t.category
                    if (t.tag.isNotBlank()) newTag = t.tag
                } else if (newTag.isBlank() && t.tag.isNotBlank()) {
                    newTag = t.tag
                }
                out[existingIdx] = grp.copy(
                    amount = MoneyMath.fromPaise(newSumPaise),
                    category = newCat,
                    tag = newTag,
                    splitCount = newCount,
                    sortOrderKey = maxOf(grp.sortOrderKey, orderKey),
                    memo = "",
                )
            }
        }
        return out
    }

    fun buildPayeeSuggestions(
        activeTransactions: List<TransactionEntity>,
        otherAccountsTransactions: List<TransactionEntity> = emptyList(),
    ): List<GroupedHistoryEntry> {
        val combined = groupSplitTransactionsForHistory(activeTransactions + otherAccountsTransactions)
            .sortedWith(
                compareByDescending<GroupedHistoryEntry> { it.date }
                    .thenByDescending { it.sortOrderKey },
            )
        val byPayee = LinkedHashMap<String, GroupedHistoryEntry>()
        for (item in combined) {
            val cleanPayee = item.payee.trim()
            if (cleanPayee.isNotEmpty() && !byPayee.containsKey(cleanPayee.lowercase(Locale.ROOT))) {
                byPayee[cleanPayee.lowercase(Locale.ROOT)] = item.copy(payee = cleanPayee)
            }
        }
        return byPayee.values.sortedBy { it.payee.lowercase(Locale.ROOT) }
    }

    fun applyPayeeHistory(
        chosenPayee: String,
        currentMode: EntryAutoFillMode,
        currentAmountText: String,
        activeAccountId: Long?,
        bankingAccounts: List<AccountEntity>,
        activeTransactions: List<TransactionEntity>,
        allTransactions: List<TransactionEntity> = emptyList(),
    ): PayeeAutoFillResult {
        val trimmed = chosenPayee.trim()
        val lowerName = trimmed.lowercase(Locale.ROOT)

        val sortDesc = Comparator<GroupedHistoryEntry> { a, b ->
            val d = b.date.compareTo(a.date)
            if (d != 0) d else b.sortOrderKey.compareTo(a.sortOrderKey)
        }

        val groupedActive = groupSplitTransactionsForHistory(activeTransactions).sortedWith(sortDesc)
        val groupedGlobal = groupSplitTransactionsForHistory(allTransactions).sortedWith(sortDesc)

        val recent = groupedActive.firstOrNull { it.payee.trim().lowercase(Locale.ROOT) == lowerName }
            ?: groupedGlobal.firstOrNull { it.payee.trim().lowercase(Locale.ROOT) == lowerName }

        val histCat = recent?.category?.trim().orEmpty()
        val histTag = recent?.tag?.trim().orEmpty()
        val histMemo = if ((recent?.splitCount ?: 1) > 1) "" else recent?.memo.orEmpty()
        val histAmt = recent?.amount ?: 0.0

        val hasCustomAmount = (MoneyMath.toPaise(currentAmountText) ?: 0L) > 0L
        val resolvedAmount = if (!hasCustomAmount && abs(histAmt) > 0.0) {
            String.format(Locale.US, "%.2f", abs(histAmt))
        } else {
            currentAmountText
        }

        val transferHint = extractTransferTargetName(histCat)
        if (currentMode == EntryAutoFillMode.TRANSFER || transferHint.isNotEmpty()) {
            val targetId = resolveTransferTargetAccountId(histCat, bankingAccounts, activeAccountId)
            val targetAcc = bankingAccounts.firstOrNull { it.id == targetId }
            return PayeeAutoFillResult(
                payee = trimmed,
                mode = EntryAutoFillMode.TRANSFER,
                category = targetAcc?.let { "[${it.name}]" } ?: histCat,
                targetAccountId = targetId,
                tag = histTag,
                memo = histMemo,
                amountText = resolvedAmount,
                signedAmount = histAmt,
            )
        }

        if (currentMode == EntryAutoFillMode.SPLIT) {
            return PayeeAutoFillResult(
                payee = trimmed,
                mode = EntryAutoFillMode.SPLIT,
                category = if (transferHint.isEmpty()) histCat else "",
                targetAccountId = null,
                tag = histTag,
                memo = histMemo,
                amountText = resolvedAmount,
                signedAmount = histAmt,
            )
        }

        val nextMode = when {
            histAmt > 0.0 -> EntryAutoFillMode.INCOME
            histAmt < 0.0 -> EntryAutoFillMode.EXPENSE
            else -> currentMode
        }
        return PayeeAutoFillResult(
            payee = trimmed,
            mode = nextMode,
            category = histCat,
            targetAccountId = null,
            tag = histTag,
            memo = histMemo,
            amountText = resolvedAmount,
            signedAmount = histAmt,
        )
    }
}
