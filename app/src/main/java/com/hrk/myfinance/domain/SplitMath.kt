package com.hrk.myfinance.domain

import java.math.BigDecimal
import java.util.Locale

data class SplitInfo(
    val splitId: String,
    val groupMemo: String,
    val lineMemo: String,
)

data class SplitLineInput(
    val localId: String = "",
    val serverId: Long? = null,
    val amountText: String,
    val category: String,
    val tag: String = "",
    val memo: String = "",
)

data class SplitTotals(
    val grossPaise: Long,
    val adjustmentPaise: Long,
    val netPaise: Long,
) {
    val gross: Double get() = MoneyMath.fromPaise(grossPaise)
    val adjustment: Double get() = MoneyMath.fromPaise(adjustmentPaise)
    val net: Double get() = MoneyMath.fromPaise(netPaise)
}

object SplitMath {
    private val SPLIT_REGEX = Regex("""^\[S-([A-Z0-9]+)(?:\|([^\]]*))?\]\s*(.*)$""", RegexOption.IGNORE_CASE)
    private val SPLIT_PREFIX_STRIP = Regex("""^\[S-[A-Za-z0-9]+(?:\|[^\]]*)?\]\s*""", RegexOption.IGNORE_CASE)

    fun extractSplitInfo(memo: String?): SplitInfo? {
        val raw = memo?.trimStart() ?: return null
        val match = SPLIT_REGEX.find(raw) ?: return null
        return SplitInfo(
            splitId = match.groupValues[1].uppercase(Locale.ROOT),
            groupMemo = match.groupValues[2].trim(),
            lineMemo = match.groupValues[3].trim(),
        )
    }

    fun cleanMemo(memo: String?): String {
        if (memo.isNullOrBlank()) return ""
        val info = extractSplitInfo(memo)
        val stripped = info?.lineMemo ?: memo.replace(SPLIT_PREFIX_STRIP, "").trim()
        return if (Regex("""^Split \(\d+ items?\)$""", RegexOption.IGNORE_CASE).matches(stripped)) "" else stripped
    }

    fun isDiscountCategory(category: String?): Boolean {
        val c = category?.trim()?.lowercase(Locale.ROOT) ?: return false
        return c.contains("discount") || c.contains("cashback")
    }

    /**
     * Exact port of BankingEntryForm.jsx getSplitEffectiveAmount using paise (Long):
     * - 0 -> 0L
     * - negative input -> preserved as negative (e.g. -0.02 non-discount credit on a Payment split)
     * - positive input + Discount/Cashback category -> negated (-abs)
     * - positive input + normal category -> +abs
     */
    fun getSplitEffectivePaise(amountText: String, category: String?): Long {
        val paise = MoneyMath.toPaise(amountText) ?: return 0L
        if (paise == 0L) return 0L
        if (paise < 0L) return paise
        return if (isDiscountCategory(category)) -kotlin.math.abs(paise) else paise
    }

    fun getSplitEffectiveAmount(amountText: String, category: String?): Double =
        MoneyMath.fromPaise(getSplitEffectivePaise(amountText, category))

    /**
     * Compute signed DB amount for a split line:
     * - On Payment splits (isDeposit = false): normal lines (+eff) become negative (-eff),
     *   while discount/non-discount credit lines (-eff, e.g. -0.02) become positive (+0.02),
     *   reducing the net outflow.
     * - On Deposit splits (isDeposit = true): sign is preserved as-is.
     */
    fun toSignedDbPaise(effectivePaise: Long, isDeposit: Boolean): Long =
        if (isDeposit) effectivePaise else -effectivePaise

    fun toSignedDbAmount(effectivePaise: Long, isDeposit: Boolean): Double =
        MoneyMath.fromPaise(toSignedDbPaise(effectivePaise, isDeposit))

    fun computeSplitTotals(lines: List<SplitLineInput>): SplitTotals {
        var gross = 0L
        var adj = 0L
        for (line in lines) {
            val eff = getSplitEffectivePaise(line.amountText, line.category)
            if (eff > 0L) {
                gross += eff
            } else if (eff < 0L) {
                adj += eff
            }
        }
        return SplitTotals(
            grossPaise = gross,
            adjustmentPaise = adj,
            netPaise = gross + adj,
        )
    }

    fun generateBatchCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString(6) {
            repeat(6) { append(chars.random()) }
        }
    }

    fun formatSplitTag(batchCode: String): String = "S-${batchCode.removePrefix("S-").removePrefix("s-").uppercase(Locale.ROOT)}"

    fun parseBigDecimalOrZero(raw: String): BigDecimal =
        raw.trim().replace(",", "").toBigDecimalOrNull() ?: BigDecimal.ZERO
}
