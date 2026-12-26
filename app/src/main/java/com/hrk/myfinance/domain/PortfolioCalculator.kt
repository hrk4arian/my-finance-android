package com.hrk.myfinance.domain

import com.hrk.myfinance.data.local.entity.PortfolioHoldingEntity
import com.hrk.myfinance.data.local.entity.TransactionEntity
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
    val classification: String = "",
)

data class PortfolioSummaryTotals(
    val currentValue: Double,
    val totalInvested: Double,
    val dayGain: Double,
    val dayGainPct: Double,
    val totalPnl: Double,
    val totalPnlPct: Double,
    val xirr: Double?,
    val classification: String = "",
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

enum class PnlDisplayMode(val headerLabel: String) {
    DAYS_PNL("Day's P&L"),
    UNREALISED_PNL("Unrealised P&L");

    fun toggle(): PnlDisplayMode = when (this) {
        DAYS_PNL -> UNREALISED_PNL
        UNREALISED_PNL -> DAYS_PNL
    }
}

enum class RightMetricMode(val headerLabel: String) {
    INV_PRICE("Inv. Price"),
    LATEST_VALUE("Latest Value"),
    INVESTED("Invested"),
    QTY("Qty");

    fun next(): RightMetricMode = when (this) {
        INV_PRICE -> LATEST_VALUE
        LATEST_VALUE -> INVESTED
        INVESTED -> QTY
        QTY -> INV_PRICE
    }
}

enum class GroupDetailSortOption(val label: String) {
    NAME("Name"),
    DAYS_GAIN("Day's Gain"),
    DAYS_GAIN_PCT("Day's Gain%"),
    UNREALISED_GAIN("Unrealised Gain"),
    UNREALISED_GAIN_PCT("Unrealised Gain (%)"),
    LATEST_VALUE("Latest Value"),
    INVESTMENTS("Investments"),
    QUANTITY("Quantity"),
    INV_PRICE("Inv. Price"),
}

enum class HoldingSortOption(val label: String) {
    VALUE_DESC("Value"),
    GAIN_DESC("Total P&L"),
    DAY_CHANGE_DESC("1D Change"),
    NAME_ASC("Name"),
}

data class DrillDownHoldingRow(
    val rowId: String,
    val instrumentName: String,
    val symbol: String,
    val accountLabel: String,
    val accountCount: Int,
    val quantity: Double,
    val avgBuyPrice: Double,
    val currentPrice: Double,
    val investedAmount: Double,
    val currentValue: Double,
    val dayChangeAmount: Double,
    val dayChangePercent: Double,
    val unrealisedGain: Double,
    val unrealisedPercent: Double,
    val xirr: Double?,
    val classification: String = "",
)

enum class PortfolioGroupBy(val label: String) {
    ASSET_CLASS("Asset Class"),
    BROKER_ACCOUNT("Broker / Account"),
    INDEX_CATEGORY("Index Category"),
}

data class MemberAnalyticsShare(
    val memberId: String,
    val marketValue: Double,
    val investedAmount: Double,
    val totalPnl: Double,
    val totalPnlPct: Double,
    val sharePct: Double,
)

data class HoldingTransactionItem(
    val id: String,
    val isoDate: String,
    val formattedDate: String,
    val action: String,
    val qtyText: String,
    val priceText: String,
)

data class AnalyticsSummary(
    val totalCurrentValue: Double,
    val totalInvested: Double,
    val totalPnl: Double,
    val totalPnlPct: Double,
    val dayGain: Double,
    val dayGainPct: Double,
    val equityAndMfValue: Double,
    val equityAndMfSharePct: Double,
    val holdingsCount: Int,
    val distinctAccountsCount: Int,
    val memberShares: List<MemberAnalyticsShare>,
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
            classification = first.classification.trim(),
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
            .sortedWith(
                compareBy<Map.Entry<String, Long>> { assetClassOrder(it.key) }
                    .thenByDescending { it.value },
            )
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
            .sortedWith(
                compareBy<AssetGroupBucket> { assetClassOrder(it.groupKey) }
                    .thenByDescending { it.totalMarketValue },
            )
    }

    fun assetClassOrder(assetClass: String): Int = when (assetClass) {
        "Equity" -> 0
        "Mutual Funds" -> 1
        "Fixed Deposits" -> 2
        "Index Funds" -> 3
        "Bonds" -> 4
        "Sovereign Gold Bonds" -> 5
        else -> 6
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

    fun buildDrillDownRows(
        holdings: List<PortfolioHoldingEntity>,
        assetGroup: String,
        selectedAccount: String?,
        sortOption: GroupDetailSortOption,
    ): List<DrillDownHoldingRow> {
        val groupHoldings = holdings.filter { classifyAssetClass(it.accountType) == assetGroup }
        val rows: List<DrillDownHoldingRow> = if (selectedAccount == null) {
            groupHoldings
                .groupBy { h -> (h.security.ifBlank { h.symbol }).trim().lowercase(Locale.ROOT) }
                .values
                .map { group ->
                    val primary = group.first()
                    val totalQty = group.sumOf { it.shares }
                    val costPaise = group.sumOf { MoneyMath.toPaise(it.totalCost) }
                    val mktPaise = group.sumOf { MoneyMath.toPaise(it.marketValue) }
                    val dayGainPaise = group.sumOf { computeItemDayGainPaise(it) }
                    val prevMktPaise = mktPaise - dayGainPaise
                    val unrealisedPaise = mktPaise - costPaise

                    val weightedAvgBuy = if (totalQty > 0.0 && costPaise > 0L) {
                        BigDecimal.valueOf(costPaise, 2)
                            .divide(BigDecimal.valueOf(totalQty), 2, RoundingMode.HALF_UP)
                            .toDouble()
                    } else {
                        primary.avgPrice
                    }
                    val resolvedCmp = if (primary.cmp > 0.0) {
                        primary.cmp
                    } else if (totalQty > 0.0) {
                        BigDecimal.valueOf(mktPaise, 2)
                            .divide(BigDecimal.valueOf(totalQty), 2, RoundingMode.HALF_UP)
                            .toDouble()
                    } else {
                        MoneyMath.fromPaise(mktPaise)
                    }

                    val distinctAccounts = group.map { it.accountName }.filter { it.isNotBlank() }.distinct()
                    val accountSummary = if (distinctAccounts.size > 1) {
                        "${distinctAccounts.size} accts"
                    } else {
                        distinctAccounts.firstOrNull().orEmpty()
                    }
                    val aggXirr = if (group.size == 1) {
                        primary.xirr
                    } else if (costPaise > 0L && group.all { it.xirr != null }) {
                        val weighted = group.sumOf { (it.xirr ?: 0.0) * it.totalCost }
                        BigDecimal.valueOf(weighted / MoneyMath.fromPaise(costPaise))
                            .setScale(2, RoundingMode.HALF_UP)
                            .toDouble()
                    } else {
                        null
                    }

                    DrillDownHoldingRow(
                        rowId = "agg_${primary.symbol}_${primary.security.trim().lowercase(Locale.ROOT)}",
                        instrumentName = primary.security.ifBlank { primary.symbol },
                        symbol = primary.symbol,
                        accountLabel = accountSummary,
                        accountCount = distinctAccounts.size,
                        quantity = totalQty,
                        avgBuyPrice = weightedAvgBuy,
                        currentPrice = resolvedCmp,
                        investedAmount = MoneyMath.fromPaise(costPaise),
                        currentValue = MoneyMath.fromPaise(mktPaise),
                        dayChangeAmount = MoneyMath.fromPaise(dayGainPaise),
                        dayChangePercent = pct(dayGainPaise, prevMktPaise),
                        unrealisedGain = MoneyMath.fromPaise(unrealisedPaise),
                        unrealisedPercent = pct(unrealisedPaise, costPaise),
                        xirr = aggXirr,
                        classification = primary.classification.trim(),
                    )
                }
        } else {
            groupHoldings
                .filter { it.accountName == selectedAccount }
                .map { h ->
                    val costPaise = MoneyMath.toPaise(h.totalCost)
                    val mktPaise = MoneyMath.toPaise(h.marketValue)
                    val dayGainPaise = computeItemDayGainPaise(h)
                    val prevMktPaise = mktPaise - dayGainPaise
                    val unrealisedPaise = mktPaise - costPaise
                    val resolvedAvgBuy = if (h.avgPrice > 0.0) {
                        h.avgPrice
                    } else if (h.shares > 0.0 && costPaise > 0L) {
                        BigDecimal.valueOf(costPaise, 2)
                            .divide(BigDecimal.valueOf(h.shares), 2, RoundingMode.HALF_UP)
                            .toDouble()
                    } else {
                        0.0
                    }

                    DrillDownHoldingRow(
                        rowId = "${h.accountId}:${h.symbol}:${h.security}",
                        instrumentName = h.security.ifBlank { h.symbol },
                        symbol = h.symbol,
                        accountLabel = h.accountName,
                        accountCount = 1,
                        quantity = h.shares,
                        avgBuyPrice = resolvedAvgBuy,
                        currentPrice = if (h.cmp > 0.0) h.cmp else MoneyMath.fromPaise(mktPaise),
                        investedAmount = MoneyMath.fromPaise(costPaise),
                        currentValue = MoneyMath.fromPaise(mktPaise),
                        dayChangeAmount = MoneyMath.fromPaise(dayGainPaise),
                        dayChangePercent = pct(dayGainPaise, prevMktPaise),
                        unrealisedGain = MoneyMath.fromPaise(unrealisedPaise),
                        unrealisedPercent = pct(unrealisedPaise, costPaise),
                        xirr = h.xirr,
                        classification = h.classification.trim(),
                    )
                }
        }

        return when (sortOption) {
            GroupDetailSortOption.NAME -> rows.sortedBy { it.instrumentName.lowercase(Locale.ROOT) }
            GroupDetailSortOption.DAYS_GAIN -> rows.sortedByDescending { it.dayChangeAmount }
            GroupDetailSortOption.DAYS_GAIN_PCT -> rows.sortedByDescending { it.dayChangePercent }
            GroupDetailSortOption.UNREALISED_GAIN -> rows.sortedByDescending { it.unrealisedGain }
            GroupDetailSortOption.UNREALISED_GAIN_PCT -> rows.sortedByDescending { it.unrealisedPercent }
            GroupDetailSortOption.LATEST_VALUE -> rows.sortedByDescending { abs(it.currentValue) }
            GroupDetailSortOption.INVESTMENTS -> rows.sortedByDescending { it.investedAmount }
            GroupDetailSortOption.QUANTITY -> rows.sortedByDescending { it.quantity }
            GroupDetailSortOption.INV_PRICE -> rows.sortedByDescending { it.avgBuyPrice }
        }
    }

    fun filterAndSortHoldings(
        rows: List<PortfolioHoldingRow>,
        query: String,
        sortOption: HoldingSortOption,
    ): List<PortfolioHoldingRow> {
        val q = query.trim().lowercase(Locale.ROOT)
        val searched = if (q.isEmpty()) {
            rows
        } else {
            rows.filter { r ->
                r.security.lowercase(Locale.ROOT).contains(q) ||
                    r.shortName.lowercase(Locale.ROOT).contains(q) ||
                    r.symbol.lowercase(Locale.ROOT).contains(q) ||
                    r.accountLabel.lowercase(Locale.ROOT).contains(q) ||
                    r.member.lowercase(Locale.ROOT).contains(q)
            }
        }
        val comparator: Comparator<PortfolioHoldingRow> = when (sortOption) {
            HoldingSortOption.VALUE_DESC -> compareBy<PortfolioHoldingRow> { assetClassOrder(it.assetClass) }
                .thenByDescending { it.marketValue }
            HoldingSortOption.GAIN_DESC -> compareBy<PortfolioHoldingRow> { assetClassOrder(it.assetClass) }
                .thenByDescending { it.totalPnl }
            HoldingSortOption.DAY_CHANGE_DESC -> compareBy<PortfolioHoldingRow> { assetClassOrder(it.assetClass) }
                .thenByDescending { it.dayGain }
            HoldingSortOption.NAME_ASC -> compareBy<PortfolioHoldingRow> { assetClassOrder(it.assetClass) }
                .thenBy { it.shortName.ifBlank { it.security }.lowercase(Locale.ROOT) }
        }
        return searched.sortedWith(comparator)
    }

    fun computeAnalyticsSummary(holdings: List<PortfolioHoldingEntity>): AnalyticsSummary {
        val totalMktPaise = holdings.sumOf { MoneyMath.toPaise(it.marketValue) }
        val totalCostPaise = holdings.sumOf { MoneyMath.toPaise(it.totalCost) }
        val dayGainPaise = holdings.sumOf { computeItemDayGainPaise(it) }
        val prevMktPaise = totalMktPaise - dayGainPaise
        val totalPnlPaise = totalMktPaise - totalCostPaise

        val eqMfPaise = holdings
            .filter {
                val cls = classifyAssetClass(it.accountType)
                cls == "Equity" || cls == "Mutual Funds" || cls == "Index Funds"
            }
            .sumOf { MoneyMath.toPaise(it.marketValue) }

        val memberShares = holdings
            .groupBy { it.member.trim().ifEmpty { "Unassigned" } }
            .map { (memberId, items) ->
                val mktP = items.sumOf { MoneyMath.toPaise(it.marketValue) }
                val costP = items.sumOf { MoneyMath.toPaise(it.totalCost) }
                val pnlP = mktP - costP
                MemberAnalyticsShare(
                    memberId = memberId,
                    marketValue = MoneyMath.fromPaise(mktP),
                    investedAmount = MoneyMath.fromPaise(costP),
                    totalPnl = MoneyMath.fromPaise(pnlP),
                    totalPnlPct = pct(pnlP, costP),
                    sharePct = pct(mktP, totalMktPaise),
                )
            }
            .sortedByDescending { it.marketValue }

        return AnalyticsSummary(
            totalCurrentValue = MoneyMath.fromPaise(totalMktPaise),
            totalInvested = MoneyMath.fromPaise(totalCostPaise),
            totalPnl = MoneyMath.fromPaise(totalPnlPaise),
            totalPnlPct = pct(totalPnlPaise, totalCostPaise),
            dayGain = MoneyMath.fromPaise(dayGainPaise),
            dayGainPct = pct(dayGainPaise, prevMktPaise),
            equityAndMfValue = MoneyMath.fromPaise(eqMfPaise),
            equityAndMfSharePct = pct(eqMfPaise, totalMktPaise),
            holdingsCount = holdings.size,
            distinctAccountsCount = holdings.map { it.accountId }.distinct().size,
            memberShares = memberShares,
        )
    }

    fun formatIndianNumber(amount: Double, withDecimals: Boolean = true): String {
        val safe = if (amount.isNaN() || amount.isInfinite()) 0.0 else amount
        val sign = if (safe < -0.0001) "-" else ""
        val absVal = abs(safe)
        val symbols = DecimalFormatSymbols(Locale.US)
        val formatter = if (withDecimals) DecimalFormat("0.00", symbols) else DecimalFormat("0", symbols)
        val raw = formatter.format(absVal)
        val parts = raw.split(".")
        val groupedInt = groupIndianDigits(parts[0])
        val formatted = if (withDecimals && parts.size > 1) "$groupedInt.${parts[1]}" else groupedInt
        return "$sign$formatted"
    }

    fun formatQuantity(qty: Double): String {
        val safe = if (qty.isNaN() || qty.isInfinite()) 0.0 else qty
        return if (abs(safe - safe.toLong()) < 0.0001) {
            String.format(Locale.US, "%d", safe.toLong())
        } else {
            String.format(Locale.US, "%.2f", safe)
        }
    }

    fun extractHoldingTransactions(
        row: DrillDownHoldingRow,
        groupHoldings: List<PortfolioHoldingEntity>,
        transactions: List<TransactionEntity>,
    ): List<HoldingTransactionItem> {
        val baseSym = row.symbol
            .substringAfter(':')
            .substringBefore('.')
            .trim()
            .lowercase(Locale.ROOT)
        val nameLower = row.instrumentName.trim().lowercase(Locale.ROOT)
        val matchingAccountIds = groupHoldings
            .filter { h ->
                h.security.trim().equals(row.instrumentName, ignoreCase = true) ||
                    (baseSym.isNotEmpty() && h.symbol.lowercase(Locale.ROOT).contains(baseSym))
            }
            .map { it.accountId }
            .toSet()

        val qtyPriceRegex = Regex("""(\d+(?:\.\d+)?)\s*(?:shares?|units?|qty)?\s*@\s*₹?\s*(\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)

        return transactions
            .asSequence()
            .filter { t -> !t.isPendingDelete }
            .filter { t ->
                val accountMatch = matchingAccountIds.isEmpty() || t.accountId in matchingAccountIds
                val haystack = "${t.payee} ${t.memo} ${t.category}".lowercase(Locale.ROOT)
                val symMatch = baseSym.length >= 2 && haystack.contains(baseSym)
                val nameMatch = nameLower.length >= 3 && haystack.contains(nameLower)
                accountMatch && (symMatch || nameMatch)
            }
            .sortedByDescending { it.date }
            .take(8)
            .map { t ->
                val action = when {
                    t.memo.contains("sell", ignoreCase = true) -> "Sell"
                    t.memo.contains("buy", ignoreCase = true) -> "Buy"
                    t.amount > 0.0 -> "Sell"
                    else -> "Buy"
                }
                val m = qtyPriceRegex.find(t.memo)
                val qtyStr = m?.groupValues?.getOrNull(1) ?: "—"
                val priceStr = m?.groupValues?.getOrNull(2)?.toDoubleOrNull()?.let {
                    formatIndianInr(it, withDecimals = true)
                } ?: formatIndianInr(abs(t.amount), withDecimals = true)

                HoldingTransactionItem(
                    id = t.localId,
                    isoDate = t.date,
                    formattedDate = formatIsoToDdMmYyyy(t.date),
                    action = action,
                    qtyText = qtyStr,
                    priceText = priceStr,
                )
            }
            .toList()
    }

    private fun formatIsoToDdMmYyyy(iso: String): String {
        val parts = iso.trim().split("-")
        return if (parts.size == 3) "${parts[2]}/${parts[1]}/${parts[0]}" else iso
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
