package com.hrk.myfinance.domain

import com.hrk.myfinance.data.local.entity.PortfolioHoldingEntity
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

data class PortfolioHoldingRow(
    val key: String,
    val symbol: String,
    val security: String,
    val shortName: String,
    val assetClass: String,
    val member: String,
    val accountLabel: String,
    val shares: Double,
    val avgPrice: Double,
    val totalCost: Double,
    val cmp: Double,
    val prevClose: Double,
    val marketValue: Double,
    val dayGain: Double,
    val dayGainPct: Double,
    val totalPnl: Double,
    val totalPnlPct: Double,
    val xirr: Double?,
)

data class PortfolioSummaryTotals(
    val currentValue: Double,
    val totalInvested: Double,
    val dayGain: Double,
    val dayGainPct: Double,
    val totalPnl: Double,
    val totalPnlPct: Double,
    val xirr: Double?,
)

data class AllocationSlice(
    val groupKey: String,
    val label: String,
    val amount: Double,
    val percentage: Double,
)

data class MemberInvestmentChip(
    val memberId: String,
    val displayName: String,
    val initials: String,
    val marketValue: Double,
    val dayGain: Double,
)

data class AssetGroupBucket(
    val groupKey: String,
    val title: String,
    val totalMarketValue: Double,
    val totalCost: Double,
    val dayGain: Double,
    val dayGainPct: Double,
    val totalPnl: Double,
    val totalPnlPct: Double,
    val sharePct: Double,
    val holdings: List<PortfolioHoldingRow>,
)

object PortfolioCalculator {

    fun classifyAssetClass(accountType: String): String {
        val t = accountType.lowercase(Locale.ROOT)
        return when {
            t.contains("mutual fund") || t.contains("mf") -> "Mutual Funds"
            t.contains("index") -> "Index Funds"
            t.contains("fixed deposit") || t.contains("fd") -> "Fixed Deposits"
            t.contains("bond") -> "Bonds"
            t.contains("sgb") || t.contains("gold") -> "Sovereign Gold Bonds"
            else -> "Equity"
        }
    }

    fun formatXirr(xirr: Double?): String {
        if (xirr == null || xirr.isNaN() || xirr.isInfinite()) return "--"
        val sign = if (xirr >= 0) "+" else ""
        return String.format(Locale.US, "%s%.2f%%", sign, xirr)
    }

    fun compute(
        holdings: List<PortfolioHoldingEntity>,
        assetClassFilter: String = "ALL",
        memberFilter: String = "ALL",
        accountFilter: String = "ALL",
        isSummaryMode: Boolean = true,
        serverPortfolioXirr: Double? = null,
    ): Pair<PortfolioSummaryTotals, List<PortfolioHoldingRow>> {
        val filtered = holdings.filter { h ->
            val assetOk = assetClassFilter == "ALL" || classifyAssetClass(h.accountType) == assetClassFilter
            val mem = h.member.trim().ifEmpty { "Unassigned" }
            val memberOk = memberFilter == "ALL" || mem == memberFilter
            val accOk = accountFilter == "ALL" || h.accountName == accountFilter
            assetOk && memberOk && accOk
        }

        val totalCostPaise = filtered.sumOf { MoneyMath.toPaise(it.totalCost) }
        val totalMktPaise = filtered.sumOf { MoneyMath.toPaise(it.marketValue) }
        val totalDayGainPaise = filtered.sumOf { computeItemDayGainPaise(it) }
        val prevMktPaise = totalMktPaise - totalDayGainPaise
        val totalPnlPaise = totalMktPaise - totalCostPaise

        val summary = PortfolioSummaryTotals(
            currentValue = MoneyMath.fromPaise(totalMktPaise),
            totalInvested = MoneyMath.fromPaise(totalCostPaise),
            dayGain = MoneyMath.fromPaise(totalDayGainPaise),
            dayGainPct = pct(totalDayGainPaise, prevMktPaise),
            totalPnl = MoneyMath.fromPaise(totalPnlPaise),
            totalPnlPct = pct(totalPnlPaise, totalCostPaise),
            xirr = serverPortfolioXirr,
        )

        val rows = if (!isSummaryMode) {
            filtered.map { h ->
                toHoldingRow(
                    key = "${h.accountId}:${h.symbol}:${h.security}",
                    items = listOf(h),
                )
            }
        } else {
            filtered
                .groupBy { h -> h.security.ifBlank { h.symbol } }
                .map { (groupKey, items) ->
                    toHoldingRow(key = "sum:$groupKey", items = items)
                }
        }.sortedByDescending { it.marketValue }

        return summary to rows
    }

    private fun computeItemDayGainPaise(h: PortfolioHoldingEntity): Long {
        val prev = if (h.prevClose > 0.0) h.prevClose else h.cmp
        if (prev <= 0.0 || h.shares <= 0.0) return 0L
        val diff = BigDecimal.valueOf(h.cmp).subtract(BigDecimal.valueOf(prev))
        return diff.multiply(BigDecimal.valueOf(h.shares))
            .multiply(BigDecimal(100))
            .setScale(0, RoundingMode.HALF_UP)
            .toLong()
    }

    private fun toHoldingRow(key: String, items: List<PortfolioHoldingEntity>): PortfolioHoldingRow {
        val first = items.first()
        val shares = items.sumOf { it.shares }
        val costPaise = items.sumOf { MoneyMath.toPaise(it.totalCost) }
        val mktPaise = items.sumOf { MoneyMath.toPaise(it.marketValue) }
        val dayGainPaise = items.sumOf { computeItemDayGainPaise(it) }
        val prevMktPaise = mktPaise - dayGainPaise
        val pnlPaise = mktPaise - costPaise

        val avgCost = if (shares > 0.0) {
            BigDecimal.valueOf(costPaise, 2)
                .divide(BigDecimal.valueOf(shares), 2, RoundingMode.HALF_UP)
                .toDouble()
        } else {
            0.0
        }

        // Preserve server XIRR cleanly: single item uses its server XIRR; aggregated uses cost-weighted XIRR only if all items have non-null XIRR.
        val aggXirr: Double? = if (items.size == 1) {
            first.xirr
        } else if (costPaise > 0L && items.all { it.xirr != null }) {
            val weighted = items.sumOf { (it.xirr ?: 0.0) * it.totalCost }
            BigDecimal.valueOf(weighted / MoneyMath.fromPaise(costPaise))
                .setScale(2, RoundingMode.HALF_UP)
                .toDouble()
        } else {
            null
        }

        val accLabel = items.map { it.accountName }.filter { it.isNotBlank() }.distinct().joinToString(", ")

        return PortfolioHoldingRow(
            key = key,
            symbol = first.symbol,
            security = first.security,
            shortName = first.shortName,
            assetClass = classifyAssetClass(first.accountType),
            member = first.member,
            accountLabel = accLabel,
            shares = shares,
            avgPrice = avgCost,
            totalCost = MoneyMath.fromPaise(costPaise),
            cmp = first.cmp,
            prevClose = first.prevClose,
            marketValue = MoneyMath.fromPaise(mktPaise),
            dayGain = MoneyMath.fromPaise(dayGainPaise),
            dayGainPct = pct(dayGainPaise, prevMktPaise),
            totalPnl = MoneyMath.fromPaise(pnlPaise),
            totalPnlPct = pct(pnlPaise, costPaise),
            xirr = aggXirr,
        )
    }

    fun computeAllocationSlices(
        holdings: List<PortfolioHoldingEntity>,
        memberFilter: String = "ALL",
        accountFilter: String = "ALL",
    ): List<AllocationSlice> {
        val filtered = holdings.filter { h ->
            val mem = h.member.trim().ifEmpty { "Unassigned" }
            val memberOk = memberFilter == "ALL" || mem == memberFilter
            val accOk = accountFilter == "ALL" || h.accountName == accountFilter
            memberOk && accOk
        }
        val groupedPaise = filtered
            .groupBy { classifyAssetClass(it.accountType) }
            .mapValues { (_, items) -> items.sumOf { MoneyMath.toPaise(it.marketValue) } }
            .filterValues { it > 0L }

        val totalPaise = groupedPaise.values.sum()
        if (totalPaise <= 0L) return emptyList()

        return groupedPaise.entries
            .sortedByDescending { it.value }
            .map { (assetClass, paise) ->
                AllocationSlice(
                    groupKey = assetClass,
                    label = assetClass,
                    amount = MoneyMath.fromPaise(paise),
                    percentage = pct(paise, totalPaise),
                )
            }
    }

    fun computeMemberChips(holdings: List<PortfolioHoldingEntity>): List<MemberInvestmentChip> {
        return holdings
            .groupBy { it.member.trim().ifEmpty { "Unassigned" } }
            .map { (memberId, items) ->
                val mktPaise = items.sumOf { MoneyMath.toPaise(it.marketValue) }
                val dayGainPaise = items.sumOf { computeItemDayGainPaise(it) }
                val initials = when {
                    memberId == "Unassigned" -> "UN"
                    memberId.length <= 3 -> memberId.uppercase(Locale.ROOT)
                    else -> memberId.take(2).uppercase(Locale.ROOT)
                }
                MemberInvestmentChip(
                    memberId = memberId,
                    displayName = memberId,
                    initials = initials,
                    marketValue = MoneyMath.fromPaise(mktPaise),
                    dayGain = MoneyMath.fromPaise(dayGainPaise),
                )
            }
            .sortedByDescending { it.marketValue }
    }

    fun computeAssetGroups(rows: List<PortfolioHoldingRow>): List<AssetGroupBucket> {
        val totalMktPaise = rows.sumOf { MoneyMath.toPaise(it.marketValue) }
        return rows
            .groupBy { it.assetClass }
            .map { (assetClass, items) ->
                val mktPaise = items.sumOf { MoneyMath.toPaise(it.marketValue) }
                val costPaise = items.sumOf { MoneyMath.toPaise(it.totalCost) }
                val dayGainPaise = items.sumOf { MoneyMath.toPaise(it.dayGain) }
                val prevMktPaise = mktPaise - dayGainPaise
                val pnlPaise = mktPaise - costPaise
                AssetGroupBucket(
                    groupKey = assetClass,
                    title = assetClass,
                    totalMarketValue = MoneyMath.fromPaise(mktPaise),
                    totalCost = MoneyMath.fromPaise(costPaise),
                    dayGain = MoneyMath.fromPaise(dayGainPaise),
                    dayGainPct = pct(dayGainPaise, prevMktPaise),
                    totalPnl = MoneyMath.fromPaise(pnlPaise),
                    totalPnlPct = pct(pnlPaise, costPaise),
                    sharePct = pct(mktPaise, totalMktPaise),
                    holdings = items.sortedByDescending { it.marketValue },
                )
            }
            .sortedByDescending { it.totalMarketValue }
    }

    fun formatIndianInr(
        amount: Double,
        withDecimals: Boolean = true,
        showSign: Boolean = false,
    ): String {
        val safe = if (amount.isNaN() || amount.isInfinite()) 0.0 else amount
        val signPrefix = when {
            safe < -0.0001 -> "-"
            showSign && safe > 0.0001 -> "+"
            else -> ""
        }
        val absVal = abs(safe)
        val symbols = DecimalFormatSymbols(Locale.US)
        val formatter = if (withDecimals) {
            DecimalFormat("0.00", symbols)
        } else {
            DecimalFormat("0", symbols)
        }
        val raw = formatter.format(absVal)
        val parts = raw.split(".")
        val intPart = parts[0]
        val groupedInt = groupIndianDigits(intPart)
        val formatted = if (withDecimals && parts.size > 1) "$groupedInt.${parts[1]}" else groupedInt
        return "${signPrefix}₹$formatted"
    }

    fun formatCompactInr(
        amount: Double,
        decimals: Int = 2,
        showSign: Boolean = false,
    ): String {
        val safe = if (amount.isNaN() || amount.isInfinite()) 0.0 else amount
        val signPrefix = when {
            safe < -0.0001 -> "-"
            showSign && safe > 0.0001 -> "+"
            else -> ""
        }
        val absVal = abs(safe)
        val (scaled, suffix) = when {
            absVal >= 1_00_00_000.0 -> (absVal / 1_00_00_000.0) to "Cr"
            absVal >= 1_00_000.0 -> (absVal / 1_00_000.0) to "L"
            absVal >= 1_000.0 -> (absVal / 1_000.0) to "K"
            else -> return "${signPrefix}₹${String.format(Locale.US, "%.0f", absVal)}"
        }
        val dec = if (suffix == "K") 1 else decimals.coerceIn(0, 2)
        val numStr = String.format(Locale.US, "%.${dec}f", scaled)
        return "${signPrefix}₹$numStr$suffix"
    }

    fun formatPercent(pctValue: Double, showSign: Boolean = true): String {
        val safe = if (pctValue.isNaN() || pctValue.isInfinite()) 0.0 else pctValue
        val sign = when {
            safe < -0.0001 -> "-"
            showSign && safe > 0.0001 -> "+"
            else -> ""
        }
        return String.format(Locale.US, "%s%.2f%%", sign, abs(safe))
    }

    private fun groupIndianDigits(digits: String): String {
        if (digits.length <= 3) return digits
        val lastThree = digits.takeLast(3)
        val remaining = digits.dropLast(3)
        val pairs = remaining.reversed().chunked(2).joinToString(",").reversed()
        return "$pairs,$lastThree"
    }

    private fun pct(numPaise: Long, denomPaise: Long): Double {
        if (denomPaise <= 0L) return 0.0
        return BigDecimal.valueOf(numPaise)
            .multiply(BigDecimal(100))
            .divide(BigDecimal.valueOf(denomPaise), 2, RoundingMode.HALF_UP)
            .toDouble()
    }
}
