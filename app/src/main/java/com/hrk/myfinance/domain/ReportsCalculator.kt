package com.hrk.myfinance.domain

import com.hrk.myfinance.data.local.dao.AccountPendingDelta
import com.hrk.myfinance.data.local.entity.AccountEntity
import com.hrk.myfinance.data.local.entity.CategoryEntity
import com.hrk.myfinance.data.local.entity.PortfolioHoldingEntity
import com.hrk.myfinance.data.local.entity.TransactionEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

enum class ReportCategoryGroup(val label: String) {
    CORE("CORE STATEMENTS"),
    ANALYSIS("ANALYSIS & LEDGERS"),
}

enum class ReportType(
    val id: String,
    val title: String,
    val subtitle: String,
    val group: ReportCategoryGroup,
) {
    BALANCE_SHEET("balance_sheet", "Balance Sheet", "Assets vs Liabilities & Net Worth", ReportCategoryGroup.CORE),
    PROFIT_LOSS("profit_loss", "Profit & Loss Statement", "Income vs Expense & Net Surplus", ReportCategoryGroup.CORE),
    ACCOUNT_LEDGER("account_ledger", "Account Ledger", "Running balance statement (F4)", ReportCategoryGroup.CORE),
    INCOME_EXPENSE("income_expense", "Income & Expense", "Grouped by Category, Tag, Month or Payee", ReportCategoryGroup.ANALYSIS),
    ACC_SUMMARY("acc_summary", "Acc Summary", "Grouped balances (By Type / Member)", ReportCategoryGroup.ANALYSIS),
    CASH_BALANCES("cash_balances", "Cash Balances", "Bank, Investment, Credit & Loan", ReportCategoryGroup.ANALYSIS),
    BANKING_TXNS("banking_txns", "Banking Txns", "Filterable transaction register", ReportCategoryGroup.ANALYSIS),
    HOLDINGS_REPORT("holdings_report", "Holdings Report", "Qty, Avg Cost, Value & Unrealized P&L", ReportCategoryGroup.ANALYSIS),
    REALIZED_GAINS("realized_gains", "Realized Gains", "Short/Long term realized sales P&L", ReportCategoryGroup.ANALYSIS),
    CUSTOM_REPORT("custom_report", "Custom Report", "Multi-filter transaction builder", ReportCategoryGroup.ANALYSIS),
    SPLIT_REPORT("split_report", "Split Entry Report", "Split groups & category breakdown", ReportCategoryGroup.ANALYSIS);

    companion object {
        fun fromId(id: String): ReportType = entries.firstOrNull { it.id == id } ?: BALANCE_SHEET
    }
}

enum class ReportDatePreset(val label: String) {
    FY_26_27("FY 26-27"),
    THIS_MONTH("This Month"),
    LAST_MONTH("Last Month"),
    LAST_30_DAYS("Last 30 Days"),
    ALL_TIME("All"),
}

data class DateBounds(val start: String, val end: String)

data class ReportLineItem(
    val label: String,
    val subtitle: String = "",
    val amountPaise: Long,
    val count: Int = 1,
)

data class ReportSection(
    val title: String,
    val totalPaise: Long,
    val items: List<ReportLineItem>,
)

data class BalanceSheetResult(
    val assetSections: List<ReportSection>,
    val liabilitySections: List<ReportSection>,
    val totalAssetsPaise: Long,
    val totalLiabilitiesPaise: Long,
    val netWorthPaise: Long,
    val openingInvestedCapitalPaise: Long = netWorthPaise,
    val currentPeriodSurplusPaise: Long = 0L,
    val unrealizedMarketGainPaise: Long = 0L,
) {
    val totalLiabAndNetWorthPaise: Long get() = totalLiabilitiesPaise + netWorthPaise
}

data class ProfitLossResult(
    val incomeItems: List<ReportLineItem>,
    val expenseItems: List<ReportLineItem>,
    val totalIncomePaise: Long,
    val totalExpensePaise: Long,
    val netSurplusPaise: Long,
)

data class ProfitLossGroup(
    val parent: String,
    val totalPaise: Long,
    val items: List<ReportLineItem>,
) {
    val hasChildren: Boolean
        get() = items.size > 1 || (items.size == 1 && items.first().label != parent)
}

data class AccountLedgerRow(
    val localId: String,
    val date: String,
    val payee: String,
    val category: String,
    val tag: String = "",
    val memo: String,
    val amountPaise: Long,
    val runningBalancePaise: Long,
    val isReconciled: Boolean = false,
    val isTransfer: Boolean = false,
    val splitGroupCode: String? = null,
    val splitLines: List<TransactionEntity> = emptyList(),
    val txn: TransactionEntity? = null,
)

data class GroupedCashFlowRow(
    val label: String,
    val incomePaise: Long,
    val expensePaise: Long,
    val netPaise: Long,
    val count: Int,
)

data class IncomeExpenseSubRow(
    val label: String,
    val count: Int,
    val amountPaise: Long,
    val sharePct: Double,
    val transactions: List<TransactionEntity>,
)

data class IncomeExpenseCategoryRow(
    val label: String,
    val count: Int,
    val amountPaise: Long,
    val sharePct: Double,
    val subRows: List<IncomeExpenseSubRow>,
    val transactions: List<TransactionEntity>,
)

data class IncomeExpenseDetailedResult(
    val incomeRows: List<IncomeExpenseCategoryRow>,
    val expenseRows: List<IncomeExpenseCategoryRow>,
    val totalIncomePaise: Long,
    val totalExpensePaise: Long,
    val netSurplusPaise: Long,
    val savingsRatePct: Double,
    val incomeTxnCount: Int,
    val expenseTxnCount: Int,
)

data class HoldingsReportGroup(
    val assetClass: String,
    val totalCostPaise: Long,
    val marketValuePaise: Long,
    val unrealizedPnlPaise: Long,
    val holdings: List<PortfolioHoldingEntity>,
)

data class SplitReportGroup(
    val code: String,
    val date: String,
    val accountName: String,
    val payee: String,
    val totalPaise: Long,
    val lines: List<TransactionEntity>,
)

data class SplitReportResult(
    val groups: List<SplitReportGroup>,
    val categorySummary: List<ReportLineItem>,
    val totalNetPaise: Long,
)

object ReportsCalculator {

    fun resolveDateBounds(preset: ReportDatePreset, todayIso: String = todayIso()): DateBounds {
        val parts = todayIso.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
        val month = parts.getOrNull(1)?.toIntOrNull() ?: 12
        return when (preset) {
            ReportDatePreset.FY_26_27 -> {
                val fyStart = if (month >= 4) year else year - 1
                DateBounds("$fyStart-04-01", "${fyStart + 1}-03-31")
            }
            ReportDatePreset.THIS_MONTH -> {
                val cal = Calendar.getInstance().apply {
                    set(year, month - 1, 1)
                }
                val lastDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                val mm = String.format(Locale.US, "%02d", month)
                DateBounds("$year-$mm-01", "$year-$mm-${String.format(Locale.US, "%02d", lastDay)}")
            }
            ReportDatePreset.LAST_MONTH -> {
                val cal = Calendar.getInstance().apply {
                    set(year, month - 1, 1)
                    add(Calendar.MONTH, -1)
                }
                val y = cal.get(Calendar.YEAR)
                val m = cal.get(Calendar.MONTH) + 1
                val lastDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                val mm = String.format(Locale.US, "%02d", m)
                DateBounds("$y-$mm-01", "$y-$mm-${String.format(Locale.US, "%02d", lastDay)}")
            }
            ReportDatePreset.LAST_30_DAYS -> {
                val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                val endCal = Calendar.getInstance().apply {
                    val day = parts.getOrNull(2)?.toIntOrNull() ?: 1
                    set(year, month - 1, day)
                }
                val startCal = (endCal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, -29) }
                DateBounds(sdf.format(startCal.time), sdf.format(endCal.time))
            }
            ReportDatePreset.ALL_TIME -> DateBounds("1900-01-01", "2999-12-31")
        }
    }

    private fun todayIso(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun effectiveAccountPaise(acc: AccountEntity, pendingDeltas: Map<Long, AccountPendingDelta>): Long {
        val delta = pendingDeltas[acc.id]?.netDelta ?: 0.0
        return MoneyMath.toPaise(acc.balance) + MoneyMath.toPaise(delta)
    }

    private fun isTransferCategory(category: String): Boolean {
        val c = category.trim()
        return c.startsWith("[") && c.endsWith("]")
    }

    private fun inRange(date: String, bounds: DateBounds): Boolean {
        val d = date.take(10)
        return d >= bounds.start && d <= bounds.end
    }

    fun computeBalanceSheet(
        accounts: List<AccountEntity>,
        pendingDeltas: Map<Long, AccountPendingDelta>,
        holdings: List<PortfolioHoldingEntity>,
        transactions: List<TransactionEntity> = emptyList(),
        categories: List<CategoryEntity> = emptyList(),
        fyBounds: DateBounds? = null,
    ): BalanceSheetResult {
        val visible = accounts.filter { !it.isClosed && !it.excludeFromNetWorth }
        val liquidItems = mutableListOf<ReportLineItem>()
        val invItems = mutableListOf<ReportLineItem>()
        val fixedItems = mutableListOf<ReportLineItem>()
        val ccItems = mutableListOf<ReportLineItem>()
        val loanItems = mutableListOf<ReportLineItem>()

        visible.forEach { acc ->
            val paise = effectiveAccountPaise(acc, pendingDeltas)
            val grp = AccountsSummaryCalculator.classifyAccountGroup(acc)
            val subTag = when {
                grp == "INVESTMENTS" && acc.type.contains("mutual", ignoreCase = true) -> "MF"
                grp == "INVESTMENTS" && acc.type.contains("fd", ignoreCase = true) -> "FD"
                grp == "INVESTMENTS" -> "Equity"
                else -> ""
            }
            val item = ReportLineItem(label = acc.name, subtitle = subTag, amountPaise = paise)
            when (grp) {
                "CASH & CHECKING", "SAVINGS" -> liquidItems.add(item)
                "INVESTMENTS" -> invItems.add(item)
                "ASSETS & INSURANCE" -> fixedItems.add(item)
                "CREDIT CARDS" -> ccItems.add(item.copy(amountPaise = abs(paise)))
                "LOANS & DEBT" -> loanItems.add(item.copy(amountPaise = abs(paise)))
                else -> if (paise >= 0L) fixedItems.add(item) else loanItems.add(item.copy(amountPaise = abs(paise)))
            }
        }

        if (invItems.isEmpty() && holdings.isNotEmpty()) {
            val byClass = holdings.groupBy { PortfolioCalculator.classifyAssetClass(it.accountType) }
            byClass.forEach { (cls, list) ->
                val mvPaise = list.sumOf { MoneyMath.toPaise(it.marketValue) }
                invItems.add(ReportLineItem(label = cls, subtitle = "${list.size} holdings", amountPaise = mvPaise))
            }
        }

        val assetSections = buildList {
            if (liquidItems.isNotEmpty()) add(ReportSection("Liquid Cash & Bank Accounts", liquidItems.sumOf { it.amountPaise }, liquidItems.sortedBy { it.label.lowercase(Locale.ROOT) }))
            if (invItems.isNotEmpty()) add(ReportSection("Investments", invItems.sumOf { it.amountPaise }, invItems.sortedBy { it.label.lowercase(Locale.ROOT) }))
            if (fixedItems.isNotEmpty()) add(ReportSection("Fixed Assets", fixedItems.sumOf { it.amountPaise }, fixedItems.sortedBy { it.label.lowercase(Locale.ROOT) }))
        }
        val liabilitySections = buildList {
            if (ccItems.isNotEmpty()) add(ReportSection("Credit Cards", ccItems.sumOf { it.amountPaise }, ccItems.sortedBy { it.label.lowercase(Locale.ROOT) }))
            if (loanItems.isNotEmpty()) add(ReportSection("Overdrafts & Loans", loanItems.sumOf { it.amountPaise }, loanItems.sortedBy { it.label.lowercase(Locale.ROOT) }))
        }

        val totalAssets = assetSections.sumOf { it.totalPaise }
        val totalLiab = liabilitySections.sumOf { it.totalPaise }
        val netWorth = totalAssets - totalLiab
        val unrealizedPaise = holdings.sumOf { MoneyMath.toPaise(it.marketValue) - MoneyMath.toPaise(it.totalCost) }
        val surplusPaise = if (transactions.isNotEmpty() && fyBounds != null) {
            computeProfitLoss(transactions, categories, fyBounds).netSurplusPaise
        } else {
            0L
        }
        val openingCapitalPaise = netWorth - surplusPaise - unrealizedPaise

        return BalanceSheetResult(
            assetSections = assetSections,
            liabilitySections = liabilitySections,
            totalAssetsPaise = totalAssets,
            totalLiabilitiesPaise = totalLiab,
            netWorthPaise = netWorth,
            openingInvestedCapitalPaise = openingCapitalPaise,
            currentPeriodSurplusPaise = surplusPaise,
            unrealizedMarketGainPaise = unrealizedPaise,
        )
    }

    fun computeProfitLoss(
        transactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
        bounds: DateBounds,
        tagFilter: String = "All",
    ): ProfitLossResult {
        val catTypeMap = categories.associate { it.name.lowercase(Locale.ROOT) to it.type.lowercase(Locale.ROOT) }
        val filtered = transactions.filter { t ->
            !t.isPendingDelete &&
                inRange(t.date, bounds) &&
                !isTransferCategory(t.category) &&
                (tagFilter == "All" || t.tag.equals(tagFilter, ignoreCase = true))
        }

        val incomeMap = LinkedHashMap<String, Pair<Long, Int>>()
        val expenseMap = LinkedHashMap<String, Pair<Long, Int>>()
        filtered.forEach { t ->
            val catName = t.category.trim().ifEmpty { "Uncategorized" }
            val paise = MoneyMath.toPaise(t.amount)
            val catType = catTypeMap[catName.lowercase(Locale.ROOT)].orEmpty()
            val isIncome = catType == "income" || (catType.isEmpty() && paise > 0L)
            if (isIncome) {
                val cur = incomeMap[catName] ?: (0L to 0)
                incomeMap[catName] = (cur.first + paise) to (cur.second + 1)
            } else {
                val cur = expenseMap[catName] ?: (0L to 0)
                expenseMap[catName] = (cur.first + (-paise)) to (cur.second + 1)
            }
        }

        val incomeItems = incomeMap.map { (k, v) -> ReportLineItem(k, "${v.second} txns", v.first, v.second) }
            .sortedByDescending { it.amountPaise }
        val expenseItems = expenseMap.map { (k, v) -> ReportLineItem(k, "${v.second} txns", v.first, v.second) }
            .sortedByDescending { it.amountPaise }
        val totalIncome = incomeItems.sumOf { it.amountPaise }
        val totalExpense = expenseItems.sumOf { it.amountPaise }

        return ProfitLossResult(
            incomeItems = incomeItems,
            expenseItems = expenseItems,
            totalIncomePaise = totalIncome,
            totalExpensePaise = totalExpense,
            netSurplusPaise = totalIncome - totalExpense,
        )
    }

    /**
     * Groups flat "Parent:Child" categories into desktop-style parent-child ProfitLossGroup buckets.
     * Standalone categories without ":" become non-collapsible drillable rows.
     */
    fun groupProfitLossItems(items: List<ReportLineItem>): List<ProfitLossGroup> {
        val buckets = LinkedHashMap<String, MutableList<ReportLineItem>>()
        items.forEach { item ->
            val raw = item.label.trim()
            val idx = raw.indexOf(':')
            if (idx > 0 && idx < raw.length - 1) {
                val parent = raw.substring(0, idx).trim()
                val child = raw.substring(idx + 1).trim()
                buckets.getOrPut(parent) { mutableListOf() }.add(
                    item.copy(label = child, subtitle = raw),
                )
            } else {
                buckets.getOrPut(raw) { mutableListOf() }.add(
                    item.copy(label = raw, subtitle = raw),
                )
            }
        }
        return buckets.map { (parent, children) ->
            ProfitLossGroup(
                parent = parent,
                totalPaise = children.sumOf { it.amountPaise },
                items = children.sortedByDescending { it.amountPaise },
            )
        }.sortedByDescending { it.totalPaise }
    }

    fun computeOpeningBalancePaise(
        account: AccountEntity,
        transactions: List<TransactionEntity>,
        startDate: String,
    ): Long {
        val base = MoneyMath.toPaise(account.openingBalance)
        val prior = transactions
            .filter { it.accountId == account.id && !it.isPendingDelete && it.date.take(10) < startDate }
            .sumOf { MoneyMath.toPaise(it.amount) }
        return base + prior
    }

    fun computeAccountLedger(
        account: AccountEntity,
        transactions: List<TransactionEntity>,
        bounds: DateBounds,
    ): List<AccountLedgerRow> {
        val accTxns = transactions
            .filter { it.accountId == account.id && !it.isPendingDelete }
            .sortedWith(compareBy<TransactionEntity> { it.date }.thenBy { it.serverId ?: Long.MAX_VALUE })
        val splitSiblings = accTxns.groupBy { t ->
            t.splitGroupCode?.ifBlank { null }
                ?: SplitMath.extractSplitInfo(t.memo)?.splitId?.let { "S-$it" }
        }
        var running = MoneyMath.toPaise(account.openingBalance)
        val out = mutableListOf<AccountLedgerRow>()
        for (t in accTxns) {
            val paise = MoneyMath.toPaise(t.amount)
            running += paise
            if (inRange(t.date, bounds)) {
                val code = t.splitGroupCode?.ifBlank { null }
                    ?: SplitMath.extractSplitInfo(t.memo)?.splitId?.let { "S-$it" }
                val siblings = if (code != null) splitSiblings[code].orEmpty() else emptyList()
                out.add(
                    AccountLedgerRow(
                        localId = t.localId,
                        date = t.date.take(10),
                        payee = t.payee,
                        category = t.category,
                        tag = t.tag,
                        memo = SplitMath.cleanMemo(t.memo),
                        amountPaise = paise,
                        runningBalancePaise = running,
                        isReconciled = t.isReconciled,
                        isTransfer = isTransferCategory(t.category),
                        splitGroupCode = code,
                        splitLines = siblings,
                        txn = t,
                    ),
                )
            }
        }
        return out
    }

    /**
     * Groups split sibling rows ([S-XXXX] / splitGroupCode) sharing the same accountId + date
     * into a single parent ledger card with paise-exact summed amount, running balance, and
     * full child splitLines attached for inline expansion and EditSplit routing.
     */
    fun computeGroupedAccountLedger(
        account: AccountEntity,
        transactions: List<TransactionEntity>,
        bounds: DateBounds,
    ): List<AccountLedgerRow> {
        val accTxns = transactions
            .filter { it.accountId == account.id && !it.isPendingDelete }
            .sortedWith(compareBy<TransactionEntity> { it.date }.thenBy { it.serverId ?: Long.MAX_VALUE })
        return buildGroupedLedgerRows(
            txns = accTxns,
            openingBalancePaise = MoneyMath.toPaise(account.openingBalance),
            bounds = bounds,
        )
    }

    fun computePayeeLedger(
        payeeName: String,
        transactions: List<TransactionEntity>,
        bounds: DateBounds,
    ): List<AccountLedgerRow> {
        val target = payeeName.trim().lowercase(Locale.ROOT)
        if (target.isEmpty()) return emptyList()
        val matching = transactions
            .filter { !it.isPendingDelete && it.payee.trim().lowercase(Locale.ROOT) == target }
            .sortedWith(compareBy<TransactionEntity> { it.date }.thenBy { it.serverId ?: Long.MAX_VALUE })
        return buildGroupedLedgerRows(
            txns = matching,
            openingBalancePaise = 0L,
            bounds = bounds,
        )
    }

    /**
     * Offline Room query for P&L group / category drill-down across ALL accounts:
     * Matches every transaction (including split line items) whose category belongs to
     * [categoriesToMatch] or equals/starts with [headingName]:, filtered by [bounds] and [tagFilter].
     */
    fun computeCategoryGroupLedger(
        headingName: String,
        categoriesToMatch: Set<String>,
        transactions: List<TransactionEntity>,
        bounds: DateBounds,
        tagFilter: String = "All",
    ): List<AccountLedgerRow> {
        val headingLow = headingName.trim().lowercase(Locale.ROOT)
        val matchSet = categoriesToMatch.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }.toSet()
        val matching = transactions
            .filter { t ->
                if (t.isPendingDelete) return@filter false
                if (tagFilter != "All" && !t.tag.equals(tagFilter, ignoreCase = true)) return@filter false
                val catLow = t.category.trim().lowercase(Locale.ROOT)
                if (catLow.startsWith("[") && catLow.endsWith("]")) return@filter false
                catLow in matchSet ||
                    (headingLow.isNotEmpty() && (catLow == headingLow || catLow.startsWith("$headingLow:")))
            }
            .sortedWith(compareBy<TransactionEntity> { it.date }.thenBy { it.serverId ?: Long.MAX_VALUE })
        return buildGroupedLedgerRows(
            txns = matching,
            openingBalancePaise = 0L,
            bounds = bounds,
        )
    }

    private fun buildGroupedLedgerRows(
        txns: List<TransactionEntity>,
        openingBalancePaise: Long,
        bounds: DateBounds,
    ): List<AccountLedgerRow> {
        val buckets = LinkedHashMap<String, MutableList<TransactionEntity>>()
        txns.forEach { t ->
            val code = resolveSplitCode(t)
            val key = if (code != null) {
                "split::${t.accountId}::${t.date.take(10)}::$code"
            } else {
                "single::${t.localId}"
            }
            buckets.getOrPut(key) { mutableListOf() }.add(t)
        }

        var running = openingBalancePaise
        val out = mutableListOf<AccountLedgerRow>()
        buckets.values.forEach { group ->
            val first = group.first()
            val groupSumPaise = group.sumOf { MoneyMath.toPaise(it.amount) }
            running += groupSumPaise
            val d = first.date.take(10)
            if (d >= bounds.start && d <= bounds.end) {
                val code = resolveSplitCode(first)
                val isMultiSplit = code != null && group.size > 1
                val dominant = group.maxByOrNull { abs(MoneyMath.toPaise(it.amount)) } ?: first
                val displayMemo = if (isMultiSplit) {
                    first.parentMemo?.trim().orEmpty().ifBlank { "Split (${group.size} items)" }
                } else {
                    SplitMath.cleanMemo(first.memo)
                }
                out.add(
                    AccountLedgerRow(
                        localId = first.localId,
                        date = d,
                        payee = first.payee,
                        category = dominant.category,
                        tag = dominant.tag.ifBlank { group.firstOrNull { it.tag.isNotBlank() }?.tag.orEmpty() },
                        memo = displayMemo,
                        amountPaise = groupSumPaise,
                        runningBalancePaise = running,
                        isReconciled = group.all { it.isReconciled },
                        isTransfer = !isMultiSplit && isTransferCategory(first.category),
                        splitGroupCode = code,
                        splitLines = if (code != null) group else emptyList(),
                        txn = first,
                    ),
                )
            }
        }
        return out
    }

    private fun resolveSplitCode(t: TransactionEntity): String? =
        t.splitGroupCode?.trim()?.ifBlank { null }
            ?: SplitMath.extractSplitInfo(t.memo)?.splitId?.let { "S-$it" }

    fun computeIncomeExpense(
        transactions: List<TransactionEntity>,
        accounts: List<AccountEntity>,
        bounds: DateBounds,
        groupBy: String,
    ): List<GroupedCashFlowRow> {
        val accMap = accounts.associateBy { it.id }
        val filtered = transactions.filter { !it.isPendingDelete && inRange(it.date, bounds) && !isTransferCategory(it.category) }
        val buckets = LinkedHashMap<String, Triple<Long, Long, Int>>()
        filtered.forEach { t ->
            val key = when (groupBy) {
                "Tag" -> t.tag.ifBlank { "Untagged" }
                "Month" -> t.date.take(7).ifBlank { "Unknown" }
                "Account" -> accMap[t.accountId]?.name ?: "Account #${t.accountId}"
                "Payee" -> t.payee.ifBlank { "Unknown" }
                else -> t.category.ifBlank { "Uncategorized" }
            }
            val paise = MoneyMath.toPaise(t.amount)
            val cur = buckets[key] ?: Triple(0L, 0L, 0)
            val inc = if (paise > 0L) cur.first + paise else cur.first
            val exp = if (paise < 0L) cur.second + abs(paise) else cur.second
            buckets[key] = Triple(inc, exp, cur.third + 1)
        }
        return buckets.map { (label, v) ->
            GroupedCashFlowRow(
                label = label,
                incomePaise = v.first,
                expensePaise = v.second,
                netPaise = v.first - v.second,
                count = v.third,
            )
        }.sortedByDescending { abs(it.netPaise) }
    }

    /**
     * Exact offline Income & Expense calculation matching desktop IncomeExpenseReport.jsx:
     * - Excludes [Transfer] bracket categories and pending deletes
     * - Filters by [bounds] and [memberFilter] ("All" or specific member via account.member / txn.tag)
     * - Supports Group By: "Cat / Tag", "Tag / Cat", "Category Only", "Tag / Member", "Month", "Account", "Payee"
     * - Computes Summary rows, Detailed sub-rows, TXNS counts, % Share, Net Surplus, and Savings Rate
     */
    fun computeIncomeExpenseDetailed(
        transactions: List<TransactionEntity>,
        accounts: List<AccountEntity>,
        categories: List<CategoryEntity>,
        bounds: DateBounds,
        memberFilter: String = "All",
        groupBy: String = "Cat / Tag",
    ): IncomeExpenseDetailedResult {
        val accMap = accounts.associateBy { it.id }
        val catTypeMap = categories.associate { it.name.lowercase(Locale.ROOT) to it.type.lowercase(Locale.ROOT) }
        val memberLow = memberFilter.trim().lowercase(Locale.ROOT)

        val filtered = transactions.filter { t ->
            if (t.isPendingDelete || !inRange(t.date, bounds) || isTransferCategory(t.category)) return@filter false
            if (memberLow != "all" && memberLow.isNotEmpty()) {
                val accMember = accMap[t.accountId]?.member?.trim()?.lowercase(Locale.ROOT).orEmpty()
                val tagLow = t.tag.trim().lowercase(Locale.ROOT)
                accMember == memberLow || tagLow == memberLow
            } else {
                true
            }
        }

        val incomeTxns = mutableListOf<TransactionEntity>()
        val expenseTxns = mutableListOf<TransactionEntity>()
        filtered.forEach { t ->
            val paise = MoneyMath.toPaise(t.amount)
            val catType = catTypeMap[t.category.trim().lowercase(Locale.ROOT)].orEmpty()
            val isIncome = catType == "income" || (catType.isEmpty() && paise > 0L)
            if (isIncome) incomeTxns.add(t) else expenseTxns.add(t)
        }

        fun primaryKey(t: TransactionEntity): String = when (groupBy) {
            "Tag / Cat", "Tag / Member" -> t.tag.trim().ifEmpty { "Untagged" }
            "Month" -> t.date.take(7).ifEmpty { "Unknown" }
            "Account" -> accMap[t.accountId]?.name ?: "Account #${t.accountId}"
            "Payee" -> t.payee.trim().ifEmpty { "Unknown" }
            else -> t.category.trim().ifEmpty { "Uncategorized" }
        }

        fun secondaryKey(t: TransactionEntity): String = when (groupBy) {
            "Cat / Tag" -> t.tag.trim().ifEmpty { "Untagged" }
            "Tag / Cat" -> t.category.trim().ifEmpty { "Uncategorized" }
            "Month", "Account", "Payee" -> t.category.trim().ifEmpty { "Uncategorized" }
            else -> ""
        }

        fun buildSide(rows: List<TransactionEntity>, isIncome: Boolean): Pair<List<IncomeExpenseCategoryRow>, Long> {
            val totalPaise = rows.sumOf { if (isIncome) MoneyMath.toPaise(it.amount) else -MoneyMath.toPaise(it.amount) }
            val byPrimary = rows.groupBy { primaryKey(it) }
            val out = byPrimary.map { (pKey, pList) ->
                val pAmt = pList.sumOf { if (isIncome) MoneyMath.toPaise(it.amount) else -MoneyMath.toPaise(it.amount) }
                val share = if (totalPaise != 0L) (pAmt.toDouble() * 100.0) / abs(totalPaise.toDouble()) else 0.0
                val subs = if (groupBy == "Category Only" || groupBy == "Tag / Member") {
                    emptyList()
                } else {
                    pList.groupBy { secondaryKey(it) }
                        .filterKeys { it.isNotEmpty() }
                        .map { (sKey, sList) ->
                            val sAmt = sList.sumOf { if (isIncome) MoneyMath.toPaise(it.amount) else -MoneyMath.toPaise(it.amount) }
                            val sShare = if (pAmt != 0L) (sAmt.toDouble() * 100.0) / abs(pAmt.toDouble()) else 0.0
                            IncomeExpenseSubRow(sKey, sList.size, sAmt, sShare, sList)
                        }
                        .sortedByDescending { abs(it.amountPaise) }
                }
                IncomeExpenseCategoryRow(
                    label = pKey,
                    count = pList.size,
                    amountPaise = pAmt,
                    sharePct = share,
                    subRows = subs,
                    transactions = pList.sortedWith(compareBy<TransactionEntity> { it.date }.thenBy { it.serverId ?: 0L }),
                )
            }.sortedByDescending { abs(it.amountPaise) }
            return out to totalPaise
        }

        val (incRows, totalInc) = buildSide(incomeTxns, true)
        val (expRows, totalExp) = buildSide(expenseTxns, false)
        val net = totalInc - totalExp
        val savingsRate = if (totalInc > 0L) (net.toDouble() * 100.0) / totalInc.toDouble() else 0.0

        return IncomeExpenseDetailedResult(
            incomeRows = incRows,
            expenseRows = expRows,
            totalIncomePaise = totalInc,
            totalExpensePaise = totalExp,
            netSurplusPaise = net,
            savingsRatePct = savingsRate,
            incomeTxnCount = incomeTxns.size,
            expenseTxnCount = expenseTxns.size,
        )
    }

    fun computeCashBalances(
        accounts: List<AccountEntity>,
        pendingDeltas: Map<Long, AccountPendingDelta>,
    ): List<ReportSection> {
        val buckets = LinkedHashMap<String, MutableList<ReportLineItem>>()
        val order = listOf("Bank Accounts", "Investment Accounts", "Credit & Loan Accounts", "Other Accounts")
        order.forEach { buckets[it] = mutableListOf() }

        accounts.filter { !it.isClosed }.forEach { acc ->
            val paise = effectiveAccountPaise(acc, pendingDeltas)
            val grp = when (AccountsSummaryCalculator.classifyAccountGroup(acc)) {
                "CASH & CHECKING", "SAVINGS" -> "Bank Accounts"
                "INVESTMENTS" -> "Investment Accounts"
                "CREDIT CARDS", "LOANS & DEBT" -> "Credit & Loan Accounts"
                else -> "Other Accounts"
            }
            buckets.getOrPut(grp) { mutableListOf() }.add(
                ReportLineItem(label = acc.name, subtitle = acc.type, amountPaise = paise),
            )
        }

        return order.mapNotNull { key ->
            val items = buckets[key]?.sortedBy { it.label }.orEmpty()
            if (items.isEmpty()) null else ReportSection(key, items.sumOf { it.amountPaise }, items)
        }
    }

    fun computeHoldingsReport(holdings: List<PortfolioHoldingEntity>): List<HoldingsReportGroup> {
        val grouped = holdings.groupBy { PortfolioCalculator.classifyAssetClass(it.accountType) }
        return grouped.map { (cls, list) ->
            val cost = list.sumOf { MoneyMath.toPaise(it.totalCost) }
            val mv = list.sumOf { MoneyMath.toPaise(it.marketValue) }
            HoldingsReportGroup(
                assetClass = cls,
                totalCostPaise = cost,
                marketValuePaise = mv,
                unrealizedPnlPaise = mv - cost,
                holdings = list.sortedByDescending { it.marketValue },
            )
        }.sortedByDescending { it.marketValuePaise }
    }

    fun computeRealizedGains(
        transactions: List<TransactionEntity>,
        accounts: List<AccountEntity>,
        bounds: DateBounds,
    ): List<ReportSection> {
        val accMap = accounts.associateBy { it.id }
        val invTxns = transactions.filter { t ->
            if (t.isPendingDelete || !inRange(t.date, bounds)) return@filter false
            val accType = accMap[t.accountId]?.type.orEmpty().lowercase(Locale.ROOT)
            val catLow = t.category.lowercase(Locale.ROOT)
            val memoLow = t.memo.lowercase(Locale.ROOT)
            (accType.contains("investment") || accType.contains("mutual fund")) &&
                (catLow.contains("sell") || memoLow.contains("sell") || catLow.contains("realized") || memoLow.contains("gain"))
        }
        val buckets = LinkedHashMap<String, MutableList<ReportLineItem>>()
        invTxns.forEach { t ->
            val accType = accMap[t.accountId]?.type.orEmpty().lowercase(Locale.ROOT)
            val grp = when {
                accType.contains("mutual fund") -> "MUTUAL FUNDS GAINS"
                accType.contains("fixed deposit") -> "FD / OTHER GAINS"
                else -> "EQUITY GAINS"
            }
            buckets.getOrPut(grp) { mutableListOf() }.add(
                ReportLineItem(
                    label = t.payee.ifBlank { t.category.ifBlank { "Sale" } },
                    subtitle = "${t.date.take(10)} • ${accMap[t.accountId]?.name ?: ""}",
                    amountPaise = MoneyMath.toPaise(t.amount),
                ),
            )
        }
        return buckets.map { (title, list) ->
            ReportSection(title, list.sumOf { it.amountPaise }, list.sortedByDescending { it.subtitle })
        }
    }

    fun computeSplitReport(
        transactions: List<TransactionEntity>,
        accounts: List<AccountEntity>,
        bounds: DateBounds,
    ): SplitReportResult {
        val accMap = accounts.associateBy { it.id }
        val splitRows = transactions.filter { t ->
            !t.isPendingDelete &&
                inRange(t.date, bounds) &&
                (t.splitGroupCode != null || SplitMath.extractSplitInfo(t.memo) != null)
        }
        val buckets = LinkedHashMap<String, MutableList<TransactionEntity>>()
        val catTotals = LinkedHashMap<String, Pair<Long, Int>>()

        splitRows.forEach { t ->
            val code = t.splitGroupCode?.ifBlank { null }
                ?: SplitMath.extractSplitInfo(t.memo)?.splitId?.let { "S-$it" }
                ?: "SPLIT"
            val key = "${t.accountId}::${t.date.take(10)}::$code"
            buckets.getOrPut(key) { mutableListOf() }.add(t)

            val cat = t.category.ifBlank { "Uncategorized" }
            val cur = catTotals[cat] ?: (0L to 0)
            catTotals[cat] = (cur.first + MoneyMath.toPaise(t.amount)) to (cur.second + 1)
        }

        val groups = buckets.values.map { rows ->
            val first = rows.first()
            val code = first.splitGroupCode?.ifBlank { null }
                ?: SplitMath.extractSplitInfo(first.memo)?.splitId?.let { "S-$it" }
                ?: "SPLIT"
            SplitReportGroup(
                code = code,
                date = first.date.take(10),
                accountName = accMap[first.accountId]?.name ?: "Account #${first.accountId}",
                payee = first.payee,
                totalPaise = rows.sumOf { MoneyMath.toPaise(it.amount) },
                lines = rows,
            )
        }.sortedByDescending { it.date }

        val catSummary = catTotals.map { (k, v) -> ReportLineItem(k, "${v.second} lines", v.first, v.second) }
            .sortedBy { it.amountPaise }
        return SplitReportResult(
            groups = groups,
            categorySummary = catSummary,
            totalNetPaise = groups.sumOf { it.totalPaise },
        )
    }

    fun filterTransactions(
        transactions: List<TransactionEntity>,
        bounds: DateBounds,
        accountId: Long? = null,
        categoryFilter: String = "",
        tagFilter: String = "",
        payeeFilter: String = "",
        query: String = "",
        txType: String = "All",
    ): List<TransactionEntity> {
        val q = query.trim().lowercase(Locale.ROOT)
        val catF = categoryFilter.trim().lowercase(Locale.ROOT)
        val tagF = tagFilter.trim().lowercase(Locale.ROOT)
        val payF = payeeFilter.trim().lowercase(Locale.ROOT)
        return transactions.filter { t ->
            if (t.isPendingDelete || !inRange(t.date, bounds)) return@filter false
            if (accountId != null && t.accountId != accountId) return@filter false
            if (catF.isNotEmpty() && !t.category.lowercase(Locale.ROOT).contains(catF)) return@filter false
            if (tagF.isNotEmpty() && !t.tag.lowercase(Locale.ROOT).contains(tagF)) return@filter false
            if (payF.isNotEmpty() && !t.payee.lowercase(Locale.ROOT).contains(payF)) return@filter false
            val matchesType = when (txType) {
                "Income" -> t.amount > 0.0 && !isTransferCategory(t.category)
                "Expense" -> t.amount < 0.0 && !isTransferCategory(t.category)
                "Transfer" -> isTransferCategory(t.category)
                else -> true
            }
            if (!matchesType) return@filter false
            if (q.isEmpty()) true
            else {
                t.payee.lowercase(Locale.ROOT).contains(q) ||
                    t.category.lowercase(Locale.ROOT).contains(q) ||
                    t.tag.lowercase(Locale.ROOT).contains(q) ||
                    t.memo.lowercase(Locale.ROOT).contains(q)
            }
        }.sortedWith(compareByDescending<TransactionEntity> { it.date }.thenByDescending { it.serverId ?: 0L })
    }
}
