package com.hrk.myfinance.domain

import com.hrk.myfinance.data.local.entity.PortfolioHoldingEntity
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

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

    private fun pct(numPaise: Long, denomPaise: Long): Double {
        if (denomPaise <= 0L) return 0.0
        return BigDecimal.valueOf(numPaise)
            .multiply(BigDecimal(100))
            .divide(BigDecimal.valueOf(denomPaise), 2, RoundingMode.HALF_UP)
            .toDouble()
    }
}
