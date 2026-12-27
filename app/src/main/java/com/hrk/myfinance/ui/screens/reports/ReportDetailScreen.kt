package com.hrk.myfinance.ui.screens.reports

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hrk.myfinance.AppContainer
import com.hrk.myfinance.data.local.entity.AccountEntity
import com.hrk.myfinance.data.local.entity.CategoryEntity
import com.hrk.myfinance.data.local.entity.TagEntity
import com.hrk.myfinance.domain.AccountLedgerRow
import com.hrk.myfinance.domain.AccountsSummaryCalculator
import com.hrk.myfinance.domain.BalanceSheetResult
import com.hrk.myfinance.domain.DateBounds
import com.hrk.myfinance.domain.MoneyMath
import com.hrk.myfinance.domain.ProfitLossResult
import com.hrk.myfinance.domain.ReportDatePreset
import com.hrk.myfinance.domain.ReportLineItem
import com.hrk.myfinance.domain.ReportSection
import com.hrk.myfinance.domain.ReportType
import com.hrk.myfinance.domain.ReportsCalculator
import com.hrk.myfinance.domain.SplitMath
import com.hrk.myfinance.ui.components.AttachmentViewerSheet
import com.hrk.myfinance.ui.components.ViewerAttachmentItem
import com.hrk.myfinance.ui.screens.entry.BankingEntrySheet
import com.hrk.myfinance.ui.screens.entry.EntryTarget
import com.hrk.myfinance.ui.theme.JetBrainsMono
import com.hrk.myfinance.ui.theme.PlusJakartaSans
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
fun ReportDetailScreen(
    container: AppContainer,
    dbName: String,
    reportType: ReportType,
    onBack: () -> Unit,
    onOpenLedger: (String, String?) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val accounts by container.database.accountDao().observeAccounts(dbName).collectAsState(initial = emptyList())
    val pendingDeltaList by container.database.transactionDao().observeAccountPendingDeltas(dbName).collectAsState(initial = emptyList())
    val pendingDeltas = remember(pendingDeltaList) { pendingDeltaList.associateBy { it.accountId } }
    val transactions by container.database.transactionDao().observeAllForDb(dbName).collectAsState(initial = emptyList())
    val categories by container.database.lookupDao().observeCategories(dbName).collectAsState(initial = emptyList())
    val tags by container.database.lookupDao().observeTags(dbName).collectAsState(initial = emptyList())
    val holdings by container.database.portfolioDao().observeHoldings(dbName).collectAsState(initial = emptyList())

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val screenBg = if (isDark) MaterialTheme.colorScheme.background else Color(0xFFEDF2F0)
    val cardBg = if (isDark) MaterialTheme.colorScheme.surface else Color.White
    val borderColor = if (isDark) Color(0xFF232F44) else Color(0xFFB8C7C0)
    val textPrimary = if (isDark) Color(0xFFF1F5F9) else Color(0xFF020617)
    val textSecondary = if (isDark) Color(0xFF94A3B8) else Color(0xFF334155)
    val emerald = if (isDark) Color(0xFF10B981) else Color(0xFF047857)
    val negative = if (isDark) Color(0xFFF87171) else Color(0xFFB91C1C)

    var selectedPreset by rememberSaveable { mutableStateOf(ReportDatePreset.FY_26_27) }
    val bounds = remember(selectedPreset) { ReportsCalculator.resolveDateBounds(selectedPreset) }
    var privacyMasked by rememberSaveable { mutableStateOf(false) }

    val showDatePresets = reportType != ReportType.BALANCE_SHEET &&
        reportType != ReportType.ACC_SUMMARY &&
        reportType != ReportType.CASH_BALANCES &&
        reportType != ReportType.HOLDINGS_REPORT &&
        reportType != ReportType.ACCOUNT_LEDGER &&
        reportType != ReportType.PROFIT_LOSS

    val showPrivacyToggle = reportType == ReportType.BALANCE_SHEET ||
        reportType == ReportType.ACC_SUMMARY ||
        reportType == ReportType.CASH_BALANCES

    fun fmt(paise: Long): String =
        if (privacyMasked) "₹••••••" else AccountsSummaryCalculator.formatInr(MoneyMath.fromPaise(paise))

    fun fmtDrCr(paise: Long): String {
        if (privacyMasked) return "₹••••••"
        val suffix = if (paise >= 0L) "Dr" else "Cr"
        return "${AccountsSummaryCalculator.formatInr(MoneyMath.fromPaise(abs(paise)))} $suffix"
    }

    // Specialized full-screen mobile views matching desktop screenshots
    if (reportType == ReportType.BALANCE_SHEET) {
        var bsDrillAccountName by remember { mutableStateOf<String?>(null) }
        if (bsDrillAccountName != null) {
            val matchedAccId = accounts.firstOrNull { it.name.equals(bsDrillAccountName, ignoreCase = true) }?.id
            AccountLedgerMobileView(
                container = container,
                dbName = dbName,
                accounts = accounts,
                transactions = transactions,
                categories = categories,
                tags = tags,
                selectedPreset = selectedPreset,
                onSelectPreset = { selectedPreset = it },
                bounds = bounds,
                fmt = ::fmt,
                fmtDrCr = ::fmtDrCr,
                onBack = { bsDrillAccountName = null },
                onOpenPayeeLedger = { payeeName -> onOpenLedger(payeeName, null) },
                initialAccountId = matchedAccId,
                screenBg = screenBg,
                cardBg = cardBg,
                borderColor = borderColor,
                textPrimary = textPrimary,
                textSecondary = textSecondary,
                emerald = emerald,
                negative = negative,
            )
            return
        }
        val todayIso = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
        val fyBounds = remember(todayIso) { ReportsCalculator.resolveDateBounds(ReportDatePreset.FY_26_27, todayIso) }
        val bs = remember(accounts, pendingDeltas, holdings, transactions, categories, fyBounds) {
            ReportsCalculator.computeBalanceSheet(accounts, pendingDeltas, holdings, transactions, categories, fyBounds)
        }
        BalanceSheetMobileView(
            container = container,
            dbName = dbName,
            bs = bs,
            asOfIso = todayIso,
            asOfDate = formatDisplayDate(todayIso),
            fmt = ::fmt,
            privacyMasked = privacyMasked,
            onTogglePrivacy = { privacyMasked = !privacyMasked },
            onBack = onBack,
            onOpenLedger = { name -> bsDrillAccountName = name },
            screenBg = screenBg,
            cardBg = cardBg,
            borderColor = borderColor,
            textPrimary = textPrimary,
            textSecondary = textSecondary,
            emerald = emerald,
            negative = negative,
        )
        return
    }

    if (reportType == ReportType.ACCOUNT_LEDGER) {
        AccountLedgerMobileView(
            container = container,
            dbName = dbName,
            accounts = accounts,
            transactions = transactions,
            categories = categories,
            tags = tags,
            selectedPreset = selectedPreset,
            onSelectPreset = { selectedPreset = it },
            bounds = bounds,
            fmt = ::fmt,
            fmtDrCr = ::fmtDrCr,
            onBack = onBack,
            onOpenPayeeLedger = { payeeName -> onOpenLedger(payeeName, null) },
            screenBg = screenBg,
            cardBg = cardBg,
            borderColor = borderColor,
            textPrimary = textPrimary,
            textSecondary = textSecondary,
            emerald = emerald,
            negative = negative,
        )
        return
    }

    if (reportType == ReportType.PROFIT_LOSS) {
        var pnlCategoryScope by remember { mutableStateOf<Pair<String, Set<String>>?>(null) }
        if (pnlCategoryScope != null) {
            AccountLedgerMobileView(
                container = container,
                dbName = dbName,
                accounts = accounts,
                transactions = transactions,
                categories = categories,
                tags = tags,
                selectedPreset = selectedPreset,
                onSelectPreset = { selectedPreset = it },
                bounds = bounds,
                fmt = ::fmt,
                fmtDrCr = ::fmtDrCr,
                onBack = { pnlCategoryScope = null },
                onOpenPayeeLedger = { payeeName -> onOpenLedger(payeeName, null) },
                initialCategoryScope = pnlCategoryScope,
                screenBg = screenBg,
                cardBg = cardBg,
                borderColor = borderColor,
                textPrimary = textPrimary,
                textSecondary = textSecondary,
                emerald = emerald,
                negative = negative,
            )
            return
        }
        val pnl = remember(transactions, categories, bounds) {
            ReportsCalculator.computeProfitLoss(transactions, categories, bounds)
        }
        ProfitLossMobileView(
            container = container,
            dbName = dbName,
            pnl = pnl,
            bounds = bounds,
            selectedPreset = selectedPreset,
            onSelectPreset = { selectedPreset = it },
            fmt = ::fmt,
            onBack = onBack,
            onOpenLedger = { cat -> pnlCategoryScope = cat to setOf(cat) },
            onOpenCategoryScope = { heading, cats -> pnlCategoryScope = heading to cats },
            screenBg = screenBg,
            cardBg = cardBg,
            borderColor = borderColor,
            textPrimary = textPrimary,
            textSecondary = textSecondary,
            emerald = emerald,
            negative = negative,
        )
        return
    }

    if (reportType == ReportType.INCOME_EXPENSE) {
        IncomeExpenseDetailScreen(
            container = container,
            dbName = dbName,
            accounts = accounts,
            transactions = transactions,
            categories = categories,
            onBack = onBack,
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(screenBg),
    ) {
        // Top Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BackPillButton(cardBg = cardBg, borderColor = borderColor, emerald = emerald, onClick = onBack)
            Text(
                text = reportType.title,
                fontFamily = PlusJakartaSans,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (showPrivacyToggle) {
                IconButton(
                    onClick = { privacyMasked = !privacyMasked },
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = if (privacyMasked) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = "Toggle privacy",
                        tint = textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        if (showDatePresets) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ReportDatePreset.entries.forEach { preset ->
                    FilterChip(
                        selected = selectedPreset == preset,
                        onClick = { selectedPreset = preset },
                        label = { Text(preset.label, fontSize = 11.5.sp) },
                    )
                }
            }
        }

        var footerLeftLabel by remember(reportType) { mutableStateOf("Total") }
        var footerLeftValue by remember(reportType) { mutableStateOf("₹0.00") }
        var footerMidLabel by remember(reportType) { mutableStateOf<String?>(null) }
        var footerMidValue by remember(reportType) { mutableStateOf<String?>(null) }
        var footerRightLabel by remember(reportType) { mutableStateOf("Net") }
        var footerRightValue by remember(reportType) { mutableStateOf("₹0.00") }
        var footerRightColor by remember(reportType) { mutableStateOf(emerald) }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (reportType) {
                ReportType.INCOME_EXPENSE -> {
                    val groupOptions = listOf("Category", "Tag", "Month", "Account", "Payee")
                    var groupBy by rememberSaveable { mutableStateOf("Category") }
                    val rows = remember(transactions, accounts, bounds, groupBy) {
                        ReportsCalculator.computeIncomeExpense(transactions, accounts, bounds, groupBy)
                    }
                    val totalInc = rows.sumOf { it.incomePaise }
                    val totalExp = rows.sumOf { it.expensePaise }
                    footerLeftLabel = "Income"
                    footerLeftValue = fmt(totalInc)
                    footerMidLabel = "Expense"
                    footerMidValue = fmt(totalExp)
                    footerRightLabel = "Net"
                    footerRightValue = fmt(totalInc - totalExp)
                    footerRightColor = if (totalInc - totalExp >= 0L) emerald else negative

                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            groupOptions.forEach { opt ->
                                FilterChip(selected = groupBy == opt, onClick = { groupBy = opt }, label = { Text(opt, fontSize = 11.sp) })
                            }
                        }
                        LazyColumn(
                            contentPadding = PaddingValues(14.dp, 4.dp, 14.dp, 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(rows, key = { it.label }) { row ->
                                Surface(shape = RoundedCornerShape(10.dp), color = cardBg, border = BorderStroke(1.dp, borderColor)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(row.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${row.count} txns • +${fmt(row.incomePaise)} / -${fmt(row.expensePaise)}", fontFamily = JetBrainsMono, fontSize = 10.5.sp, color = textSecondary)
                                        }
                                        Text(fmt(row.netPaise), fontFamily = JetBrainsMono, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (row.netPaise >= 0L) emerald else negative)
                                    }
                                }
                            }
                        }
                    }
                }

                ReportType.ACC_SUMMARY -> {
                    var byMember by rememberSaveable { mutableStateOf(false) }
                    val sections = remember(accounts, pendingDeltas, byMember) {
                        val grouped = if (byMember) {
                            accounts.filter { !it.isClosed }.groupBy { it.member.trim().ifEmpty { "Unassigned" }.uppercase(Locale.ROOT) }
                        } else {
                            accounts.filter { !it.isClosed }.groupBy { AccountsSummaryCalculator.classifyAccountGroup(it) }
                        }
                        grouped.entries.sortedBy { it.key }.map { (title, list) ->
                            val items = list.map { acc ->
                                val paise = MoneyMath.toPaise(acc.balance) + MoneyMath.toPaise(pendingDeltas[acc.id]?.netDelta ?: 0.0)
                                ReportLineItem(acc.name, acc.type, paise)
                            }.sortedBy { it.label }
                            ReportSection(title, items.sumOf { it.amountPaise }, items)
                        }
                    }
                    val total = sections.sumOf { it.totalPaise }
                    footerLeftLabel = "Accounts"
                    footerLeftValue = accounts.count { !it.isClosed }.toString()
                    footerMidLabel = null
                    footerRightLabel = "Total"
                    footerRightValue = fmt(total)
                    footerRightColor = if (total >= 0L) emerald else negative

                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = !byMember, onClick = { byMember = false }, label = { Text("By Type", fontSize = 11.5.sp) })
                            FilterChip(selected = byMember, onClick = { byMember = true }, label = { Text("By Member", fontSize = 11.5.sp) })
                        }
                        CollapsibleSectionsList(sections, ::fmt, cardBg, borderColor, textPrimary, textSecondary, emerald, negative)
                    }
                }

                ReportType.CASH_BALANCES -> {
                    val sections = remember(accounts, pendingDeltas) {
                        ReportsCalculator.computeCashBalances(accounts, pendingDeltas)
                    }
                    val net = sections.sumOf { it.totalPaise }
                    val bankTotal = sections.firstOrNull { it.title == "Bank Accounts" }?.totalPaise ?: 0L
                    footerLeftLabel = "Bank & Cash"
                    footerLeftValue = fmt(bankTotal)
                    footerMidLabel = null
                    footerRightLabel = "Total"
                    footerRightValue = fmt(net)
                    footerRightColor = if (net >= 0L) emerald else negative

                    CollapsibleSectionsList(sections, ::fmt, cardBg, borderColor, textPrimary, textSecondary, emerald, negative)
                }

                ReportType.BANKING_TXNS, ReportType.CUSTOM_REPORT -> {
                    var search by remember { mutableStateOf("") }
                    var txType by remember { mutableStateOf("All") }
                    var catFilter by remember { mutableStateOf("") }
                    var tagFilter by remember { mutableStateOf("") }
                    val filtered = remember(transactions, bounds, search, txType, catFilter, tagFilter) {
                        ReportsCalculator.filterTransactions(
                            transactions = transactions,
                            bounds = bounds,
                            categoryFilter = catFilter,
                            tagFilter = tagFilter,
                            query = search,
                            txType = txType,
                        )
                    }
                    val inflow = filtered.filter { it.amount > 0 }.sumOf { MoneyMath.toPaise(it.amount) }
                    val outflow = filtered.filter { it.amount < 0 }.sumOf { MoneyMath.toPaise(-it.amount) }
                    footerLeftLabel = "In"
                    footerLeftValue = fmt(inflow)
                    footerMidLabel = "Out"
                    footerMidValue = fmt(outflow)
                    footerRightLabel = "${filtered.size} rows"
                    footerRightValue = fmt(inflow - outflow)
                    footerRightColor = if (inflow - outflow >= 0L) emerald else negative

                    Column(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            OutlinedTextField(
                                value = search,
                                onValueChange = { search = it },
                                placeholder = { Text("Search payee, category, memo...", fontSize = 13.sp) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (reportType == ReportType.CUSTOM_REPORT) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedTextField(value = catFilter, onValueChange = { catFilter = it }, placeholder = { Text("Category", fontSize = 12.sp) }, singleLine = true, modifier = Modifier.weight(1f))
                                    OutlinedTextField(value = tagFilter, onValueChange = { tagFilter = it }, placeholder = { Text("Tag", fontSize = 12.sp) }, singleLine = true, modifier = Modifier.weight(1f))
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("All", "Income", "Expense", "Transfer").forEach { t ->
                                        FilterChip(selected = txType == t, onClick = { txType = t }, label = { Text(t, fontSize = 11.sp) })
                                    }
                                }
                            }
                        }
                        LazyColumn(
                            contentPadding = PaddingValues(14.dp, 4.dp, 14.dp, 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(filtered.take(250), key = { it.localId }) { tx ->
                                val paise = MoneyMath.toPaise(tx.amount)
                                Surface(shape = RoundedCornerShape(10.dp), color = cardBg, border = BorderStroke(1.dp, borderColor)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(tx.payee.ifBlank { "Entry" }, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${tx.date.take(10)} • ${tx.category}${if (tx.tag.isNotBlank()) " • ${tx.tag}" else ""}", fontSize = 11.sp, color = textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Text(fmt(paise), fontFamily = JetBrainsMono, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (paise >= 0L) emerald else negative)
                                    }
                                }
                            }
                        }
                    }
                }

                ReportType.HOLDINGS_REPORT -> {
                    val groups = remember(holdings) { ReportsCalculator.computeHoldingsReport(holdings) }
                    val totalCost = groups.sumOf { it.totalCostPaise }
                    val totalValue = groups.sumOf { it.marketValuePaise }
                    val pnl = totalValue - totalCost
                    footerLeftLabel = "Invested"
                    footerLeftValue = fmt(totalCost)
                    footerMidLabel = "Current"
                    footerMidValue = fmt(totalValue)
                    footerRightLabel = "P&L"
                    footerRightValue = fmt(pnl)
                    footerRightColor = if (pnl >= 0L) emerald else negative

                    LazyColumn(
                        contentPadding = PaddingValues(14.dp, 4.dp, 14.dp, 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        groups.forEach { grp ->
                            item(key = "grp-${grp.assetClass}") {
                                Surface(shape = RoundedCornerShape(10.dp), color = emerald.copy(alpha = 0.1f), border = BorderStroke(1.dp, borderColor)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text("${grp.assetClass.uppercase(Locale.ROOT)} (${grp.holdings.size})", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = textPrimary)
                                        Text(fmt(grp.marketValuePaise), fontFamily = JetBrainsMono, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = emerald)
                                    }
                                }
                            }
                            items(grp.holdings, key = { "${it.symbol}:${it.accountId}" }) { h ->
                                val costP = MoneyMath.toPaise(h.totalCost)
                                val mvP = MoneyMath.toPaise(h.marketValue)
                                val p = mvP - costP
                                Surface(shape = RoundedCornerShape(10.dp), color = cardBg, border = BorderStroke(1.dp, borderColor)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(h.shortName.ifBlank { h.security }, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${h.shares} qty • Avg ${AccountsSummaryCalculator.formatInr(h.avgPrice)}", fontFamily = JetBrainsMono, fontSize = 10.5.sp, color = textSecondary)
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(fmt(mvP), fontFamily = JetBrainsMono, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = textPrimary)
                                            Text(fmt(p), fontFamily = JetBrainsMono, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = if (p >= 0L) emerald else negative)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                ReportType.REALIZED_GAINS -> {
                    val sections = remember(transactions, accounts, bounds) {
                        ReportsCalculator.computeRealizedGains(transactions, accounts, bounds)
                    }
                    val total = sections.sumOf { it.totalPaise }
                    footerLeftLabel = "Entries"
                    footerLeftValue = sections.sumOf { it.items.size }.toString()
                    footerMidLabel = null
                    footerRightLabel = "Total"
                    footerRightValue = fmt(total)
                    footerRightColor = if (total >= 0L) emerald else negative

                    CollapsibleSectionsList(sections, ::fmt, cardBg, borderColor, textPrimary, textSecondary, emerald, negative)
                }

                ReportType.SPLIT_REPORT -> {
                    val result = remember(transactions, accounts, bounds) {
                        ReportsCalculator.computeSplitReport(transactions, accounts, bounds)
                    }
                    val expandedCodes = remember { mutableStateMapOf<String, Boolean>() }
                    footerLeftLabel = "Groups"
                    footerLeftValue = result.groups.size.toString()
                    footerMidLabel = "Categories"
                    footerMidValue = result.categorySummary.size.toString()
                    footerRightLabel = "Net"
                    footerRightValue = fmt(result.totalNetPaise)
                    footerRightColor = if (result.totalNetPaise >= 0L) emerald else negative

                    LazyColumn(
                        contentPadding = PaddingValues(14.dp, 4.dp, 14.dp, 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (result.groups.isEmpty()) {
                            item {
                                Text("No split transactions found in this period.", fontSize = 13.sp, color = textSecondary, modifier = Modifier.padding(vertical = 24.dp))
                            }
                        }
                        items(result.groups, key = { "${it.accountName}:${it.date}:${it.code}" }) { grp ->
                            val isExp = expandedCodes[grp.code] == true
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = cardBg,
                                border = BorderStroke(1.dp, borderColor),
                                modifier = Modifier.fillMaxWidth().clickable { expandedCodes[grp.code] = !isExp },
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(grp.payee.ifBlank { grp.code }, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = textPrimary)
                                            Text("${grp.date} • ${grp.accountName} • ${grp.lines.size} lines", fontSize = 11.sp, color = textSecondary)
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(fmt(grp.totalPaise), fontFamily = JetBrainsMono, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (grp.totalPaise >= 0L) emerald else negative)
                                            Icon(if (isExp) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = textSecondary, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    AnimatedVisibility(visible = isExp) {
                                        Column(modifier = Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            HorizontalDivider(color = borderColor)
                                            grp.lines.forEach { line ->
                                                val p = MoneyMath.toPaise(line.amount)
                                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(line.category.ifBlank { "Uncategorized" }, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = textPrimary)
                                                        val lm = SplitMath.cleanMemo(line.memo)
                                                        if (lm.isNotBlank() || line.tag.isNotBlank()) {
                                                            Text(listOf(line.tag, lm).filter { it.isNotBlank() }.joinToString(" • "), fontSize = 10.5.sp, color = textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                        }
                                                    }
                                                    Text(fmt(p), fontFamily = JetBrainsMono, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = if (p >= 0L) emerald else negative)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (result.categorySummary.isNotEmpty()) {
                            item {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text("CATEGORY SUMMARY", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = textSecondary)
                            }
                            items(result.categorySummary, key = { "cat-${it.label}" }) { item ->
                                Surface(shape = RoundedCornerShape(10.dp), color = cardBg, border = BorderStroke(1.dp, borderColor)) {
                                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${item.label} (${item.count})", fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = textPrimary)
                                        Text(fmt(item.amountPaise), fontFamily = JetBrainsMono, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (item.amountPaise >= 0L) emerald else negative)
                                    }
                                }
                            }
                        }
                    }
                }
                else -> Unit
            }
        }

        // Sticky Summary Footer Card
        Surface(
            color = cardBg,
            tonalElevation = 3.dp,
            shadowElevation = 6.dp,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(footerLeftLabel, fontSize = 10.sp, color = textSecondary)
                    Text(footerLeftValue, fontFamily = JetBrainsMono, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = textPrimary)
                }
                if (footerMidLabel != null && footerMidValue != null) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(footerMidLabel!!, fontSize = 10.sp, color = textSecondary)
                        Text(footerMidValue!!, fontFamily = JetBrainsMono, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = textPrimary)
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(footerRightLabel, fontSize = 10.sp, color = textSecondary)
                    Text(footerRightValue, fontFamily = JetBrainsMono, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = footerRightColor)
                }
            }
        }
    }
}

// =========================================================================
// 1. BALANCE SHEET MOBILE VIEW (Match Screenshot 1 & Desktop Mobile View)
// =========================================================================
@Composable
private fun BalanceSheetMobileView(
    container: AppContainer,
    dbName: String,
    bs: BalanceSheetResult,
    asOfIso: String,
    asOfDate: String,
    fmt: (Long) -> String,
    privacyMasked: Boolean,
    onTogglePrivacy: () -> Unit,
    onBack: () -> Unit,
    onOpenLedger: (String) -> Unit,
    onOpenCategoryScope: (String, Set<String>) -> Unit = { h, _ -> onOpenLedger(h) },
    screenBg: Color,
    cardBg: Color,
    borderColor: Color,
    textPrimary: Color,
    textSecondary: Color,
    emerald: Color,
    negative: Color,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isOnline by container.connectivityObserver.isOnline.collectAsState()
    var headerExpanded by remember { mutableStateOf(true) }
    var activeTab by remember { mutableStateOf(0) } // 0 = Liabilities & Net Worth, 1 = Assets
    var stackedMode by remember { mutableStateOf(false) } // Split default highlights active card
    var selectedRowKey by remember { mutableStateOf<String?>(null) }
    val collapsed = remember { mutableStateMapOf<String, Boolean>() }
    var refreshing by remember { mutableStateOf(false) }
    var exportingPdf by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var pdfViewerItem by remember { mutableStateOf<Pair<String, List<ViewerAttachmentItem>>?>(null) }

    fun fmtPlain(paise: Long): String {
        if (privacyMasked) return "••••••"
        val formatted = AccountsSummaryCalculator.formatInr(MoneyMath.fromPaise(paise))
        return formatted.replace("₹", "").trim()
    }

    val capitalSection = remember(bs) {
        ReportSection(
            title = "Capital / Net Worth",
            totalPaise = bs.netWorthPaise,
            items = listOf(
                ReportLineItem("Opening / Invested Capital", "", bs.openingInvestedCapitalPaise),
                ReportLineItem("Current Period Surplus", "", bs.currentPeriodSurplusPaise),
                ReportLineItem("Unrealized Market Gain", "", bs.unrealizedMarketGainPaise),
            ),
        )
    }

    Column(modifier = Modifier.fillMaxSize().background(screenBg)) {
        // 1. Top Action Row: ← Back | ↻ Refresh + PDF
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BackPillButton(cardBg, borderColor, emerald, onBack)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = !refreshing) {
                        scope.launch {
                            refreshing = true
                            statusMsg = null
                            container.financeRepository.refreshAccountsAndLookups(dbName)
                                .onFailure { statusMsg = "Offline — showing cached Room balances." }
                            refreshing = false
                        }
                    },
                ) {
                    Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = emerald, modifier = Modifier.size(14.dp))
                        Text(if (refreshing) "..." else "Refresh", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = emerald)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = !exportingPdf) {
                        scope.launch {
                            exportingPdf = true
                            statusMsg = null
                            try {
                                val resp = withContext(Dispatchers.IO) {
                                    container.apiService.downloadBalanceSheetPdf(
                                        dbName = dbName,
                                        asOfDate = asOfIso,
                                        valuation = "market",
                                    )
                                }
                                if (resp.isSuccessful) {
                                    val bytes = withContext(Dispatchers.IO) { resp.body()?.bytes() }
                                    if (bytes != null && bytes.isNotEmpty()) {
                                        val dir = File(context.cacheDir, "pdfs").apply { mkdirs() }
                                        val outFile = File(dir, "Balance_Sheet_$asOfIso.pdf")
                                        withContext(Dispatchers.IO) { outFile.writeBytes(bytes) }
                                        pdfViewerItem = "Balance Sheet" to listOf(
                                            ViewerAttachmentItem(
                                                filename = outFile.name,
                                                cacheKey = outFile.name,
                                                mimeType = "application/pdf",
                                                localFile = outFile,
                                                remotePath = null,
                                                pendingUpload = false,
                                            ),
                                        )
                                    } else statusMsg = "Server returned empty PDF."
                                } else statusMsg = "PDF export failed (HTTP ${resp.code()})."
                            } catch (_: Exception) {
                                statusMsg = "Offline or server unreachable — cannot export PDF."
                            } finally {
                                exportingPdf = false
                            }
                        }
                    },
                ) {
                    Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = "PDF", tint = negative, modifier = Modifier.size(14.dp))
                        Text(if (exportingPdf) "..." else "PDF", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = textPrimary)
                    }
                }
            }
        }

        if (!statusMsg.isNullOrBlank()) {
            Text(statusMsg.orEmpty(), fontSize = 10.5.sp, color = negative, modifier = Modifier.padding(horizontal = 14.dp, vertical = 1.dp))
        }

        // 2. Collapsible Header Card
        Surface(
            color = cardBg,
            border = BorderStroke(1.dp, borderColor),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { headerExpanded = !headerExpanded },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Balance Sheet", fontFamily = PlusJakartaSans, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = textPrimary)
                        Text(
                            text = "$asOfDate • Market Value • Net: ${fmt(bs.netWorthPaise)}",
                            fontFamily = JetBrainsMono,
                            fontSize = 10.5.sp,
                            color = textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onTogglePrivacy, modifier = Modifier.size(28.dp)) {
                        Icon(if (privacyMasked) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = null, tint = textSecondary, modifier = Modifier.size(17.dp))
                    }
                    Icon(if (headerExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = textSecondary, modifier = Modifier.size(18.dp))
                }

                AnimatedVisibility(visible = headerExpanded) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KpiTabCard(
                            label = "LIABILITIES & NET WORTH",
                            value = fmt(bs.totalLiabAndNetWorthPaise),
                            accent = negative,
                            selected = stackedMode || activeTab == 0,
                            cardBg = cardBg,
                            borderColor = borderColor,
                            onClick = { activeTab = 0; stackedMode = false },
                            modifier = Modifier.weight(1f),
                        )
                        KpiTabCard(
                            label = "ASSETS",
                            value = fmt(bs.totalAssetsPaise),
                            accent = emerald,
                            selected = stackedMode || activeTab == 1,
                            cardBg = cardBg,
                            borderColor = borderColor,
                            onClick = { activeTab = 1; stackedMode = false },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // 3. Hint & Split/Stacked Toggle Row
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Tap row to select • Tap again or Ledger → to open",
                fontSize = 9.5.sp,
                color = textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            SplitStackedToggle(stacked = stackedMode, onToggle = { stackedMode = it }, borderColor = borderColor, emerald = emerald)
        }

        // 4. Exact Two-Column Tabular Grid (LABEL | AMOUNT (₹))
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (stackedMode || activeTab == 0) {
                item(key = "tbl-liab") {
                    BalanceSheetTableCard(
                        headerTitle = "LIABILITIES & NET WORTH",
                        sections = bs.liabilitySections,
                        subtotalLabel = "Total Liabilities",
                        subtotalPaise = bs.totalLiabilitiesPaise,
                        capitalSection = capitalSection,
                        footerLabel = "Total Liabilities & Net Worth",
                        footerPaise = bs.totalLiabAndNetWorthPaise,
                        accent = negative,
                        capitalAccent = Color(0xFF1D4ED8),
                        cardBg = cardBg,
                        borderColor = borderColor,
                        textPrimary = textPrimary,
                        textSecondary = textSecondary,
                        emerald = emerald,
                        fmtPlain = ::fmtPlain,
                        fmt = fmt,
                        collapsed = collapsed,
                        selectedRowKey = selectedRowKey,
                        onSelectRow = { key, drillable, label ->
                            if (drillable && selectedRowKey == key) onOpenLedger(label)
                            else selectedRowKey = key
                        },
                        onOpenLedger = onOpenLedger,
                    )
                }
            }
            if (stackedMode || activeTab == 1) {
                item(key = "tbl-assets") {
                    BalanceSheetTableCard(
                        headerTitle = "ASSETS",
                        sections = bs.assetSections,
                        subtotalLabel = null,
                        subtotalPaise = 0L,
                        capitalSection = null,
                        footerLabel = "Total Assets",
                        footerPaise = bs.totalAssetsPaise,
                        accent = emerald,
                        capitalAccent = emerald,
                        cardBg = cardBg,
                        borderColor = borderColor,
                        textPrimary = textPrimary,
                        textSecondary = textSecondary,
                        emerald = emerald,
                        fmtPlain = ::fmtPlain,
                        fmt = fmt,
                        collapsed = collapsed,
                        selectedRowKey = selectedRowKey,
                        onSelectRow = { key, drillable, label ->
                            if (drillable && selectedRowKey == key) onOpenLedger(label)
                            else selectedRowKey = key
                        },
                        onOpenLedger = onOpenLedger,
                    )
                }
            }
        }
    }

    pdfViewerItem?.let { (title, items) ->
        AttachmentViewerSheet(
            title = "$title PDF",
            items = items,
            dbName = dbName,
            isOnline = isOnline,
            container = container,
            imageLoader = container.imageLoader,
            onOpenLocalFile = { file, _ ->
                runCatching {
                    val intent = container.pdfCacheRepository.openPdf(file)
                    context.startActivity(android.content.Intent.createChooser(intent, "Open Balance Sheet PDF"))
                }
            },
            onDismiss = { pdfViewerItem = null },
        )
    }
}

@Composable
private fun BalanceSheetTableCard(
    headerTitle: String,
    sections: List<ReportSection>,
    subtotalLabel: String?,
    subtotalPaise: Long,
    capitalSection: ReportSection?,
    footerLabel: String,
    footerPaise: Long,
    accent: Color,
    capitalAccent: Color,
    cardBg: Color,
    borderColor: Color,
    textPrimary: Color,
    textSecondary: Color,
    emerald: Color,
    fmtPlain: (Long) -> String,
    fmt: (Long) -> String,
    collapsed: MutableMap<String, Boolean>,
    selectedRowKey: String?,
    onSelectRow: (key: String, drillable: Boolean, label: String) -> Unit,
    onOpenLedger: (String) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = cardBg,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Sticky Column Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .background(textSecondary.copy(alpha = 0.08f)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = headerTitle,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                    color = textSecondary,
                    modifier = Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 7.dp),
                )
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(borderColor))
                Text(
                    text = "AMOUNT (₹)",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                    color = textSecondary,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.width(128.dp).padding(horizontal = 8.dp, vertical = 7.dp),
                )
            }
            HorizontalDivider(color = borderColor)

            // Sections
            sections.forEach { sec ->
                val isCol = collapsed["$headerTitle:${sec.title}"] == true
                BsTableRow(
                    label = sec.title,
                    subLabel = "",
                    amountText = fmtPlain(sec.totalPaise),
                    isGroupHeader = true,
                    isIndented = false,
                    isSelected = false,
                    isCollapsed = isCol,
                    amountColor = accent,
                    bgColor = accent.copy(alpha = 0.07f),
                    borderColor = borderColor,
                    textPrimary = textPrimary,
                    textSecondary = textSecondary,
                    emerald = emerald,
                    showDrillPill = false,
                    onClick = { collapsed["$headerTitle:${sec.title}"] = !isCol },
                    onDrill = {},
                )
                if (!isCol) {
                    sec.items.forEach { item ->
                        val rk = "$headerTitle:${sec.title}:${item.label}"
                        val isSel = selectedRowKey == rk
                        BsTableRow(
                            label = item.label,
                            subLabel = item.subtitle,
                            amountText = fmtPlain(item.amountPaise),
                            isGroupHeader = false,
                            isIndented = true,
                            isSelected = isSel,
                            isCollapsed = false,
                            amountColor = textPrimary,
                            bgColor = if (isSel) emerald.copy(alpha = 0.1f) else cardBg,
                            borderColor = borderColor,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            emerald = emerald,
                            showDrillPill = isSel,
                            onClick = { onSelectRow(rk, true, item.label) },
                            onDrill = { onOpenLedger(item.label) },
                        )
                    }
                }
            }

            // Extra Subtotal Row (Total Liabilities)
            if (subtotalLabel != null) {
                BsTableRow(
                    label = subtotalLabel,
                    subLabel = "",
                    amountText = fmtPlain(subtotalPaise),
                    isGroupHeader = true,
                    isIndented = false,
                    isSelected = false,
                    isCollapsed = null,
                    amountColor = accent,
                    bgColor = accent.copy(alpha = 0.11f),
                    borderColor = borderColor,
                    textPrimary = textPrimary,
                    textSecondary = textSecondary,
                    emerald = emerald,
                    showDrillPill = false,
                    onClick = {},
                    onDrill = {},
                )
            }

            // Capital / Net Worth Section
            if (capitalSection != null) {
                val capCol = collapsed["$headerTitle:${capitalSection.title}"] == true
                BsTableRow(
                    label = capitalSection.title,
                    subLabel = "",
                    amountText = fmtPlain(capitalSection.totalPaise),
                    isGroupHeader = true,
                    isIndented = false,
                    isSelected = false,
                    isCollapsed = capCol,
                    amountColor = capitalAccent,
                    bgColor = capitalAccent.copy(alpha = 0.08f),
                    borderColor = borderColor,
                    textPrimary = textPrimary,
                    textSecondary = textSecondary,
                    emerald = emerald,
                    showDrillPill = false,
                    onClick = { collapsed["$headerTitle:${capitalSection.title}"] = !capCol },
                    onDrill = {},
                )
                if (!capCol) {
                    capitalSection.items.forEach { item ->
                        BsTableRow(
                            label = item.label,
                            subLabel = "",
                            amountText = fmtPlain(item.amountPaise),
                            isGroupHeader = false,
                            isIndented = true,
                            isSelected = false,
                            isCollapsed = null,
                            amountColor = if (item.amountPaise < 0L) accent else capitalAccent,
                            bgColor = cardBg,
                            borderColor = borderColor,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            emerald = emerald,
                            showDrillPill = false,
                            onClick = {},
                            onDrill = {},
                        )
                    }
                }
            }

            // Footer Total Row (with ₹ symbol)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .background(accent.copy(alpha = 0.06f)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = footerLabel,
                    fontFamily = PlusJakartaSans,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = textPrimary,
                    modifier = Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 10.dp),
                )
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(borderColor))
                Text(
                    text = fmt(footerPaise),
                    fontFamily = JetBrainsMono,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.width(128.dp).padding(horizontal = 8.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun BsTableRow(
    label: String,
    subLabel: String,
    amountText: String,
    isGroupHeader: Boolean,
    isIndented: Boolean,
    isSelected: Boolean,
    isCollapsed: Boolean?,
    amountColor: Color,
    bgColor: Color,
    borderColor: Color,
    textPrimary: Color,
    textSecondary: Color,
    emerald: Color,
    showDrillPill: Boolean,
    onClick: () -> Unit,
    onDrill: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(bgColor)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(start = if (isIndented) 20.dp else 10.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (isGroupHeader && isCollapsed != null) {
                Icon(
                    imageVector = if (isCollapsed) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowUp,
                    contentDescription = null,
                    tint = textSecondary,
                    modifier = Modifier.size(14.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    fontFamily = PlusJakartaSans,
                    fontSize = if (isGroupHeader) 12.sp else 11.5.sp,
                    fontWeight = if (isGroupHeader) FontWeight.Bold else FontWeight.Normal,
                    color = textPrimary,
                )
                if (subLabel.isNotBlank()) {
                    Text(subLabel, fontSize = 9.5.sp, color = textSecondary)
                }
            }
            if (showDrillPill) {
                LedgerJumpPill(emerald = emerald, onClick = onDrill)
            }
        }
        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(if (isSelected) emerald else borderColor))
        Text(
            text = amountText,
            fontFamily = JetBrainsMono,
            fontSize = if (isGroupHeader) 12.sp else 11.5.sp,
            fontWeight = if (isGroupHeader) FontWeight.Bold else FontWeight.Medium,
            color = amountColor,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.width(128.dp).padding(horizontal = 8.dp, vertical = 7.dp),
        )
    }
    HorizontalDivider(color = if (isSelected) emerald else borderColor, thickness = if (isSelected) 1.dp else 0.7.dp)
}

// =========================================================================
// 2. ACCOUNT LEDGER MOBILE VIEW (Match Screenshot 2 & Desktop Mobile View)
// =========================================================================
@Composable
private fun AccountLedgerMobileView(
    container: AppContainer,
    dbName: String,
    accounts: List<AccountEntity>,
    transactions: List<com.hrk.myfinance.data.local.entity.TransactionEntity>,
    categories: List<CategoryEntity>,
    tags: List<TagEntity>,
    selectedPreset: ReportDatePreset,
    onSelectPreset: (ReportDatePreset) -> Unit,
    bounds: DateBounds,
    fmt: (Long) -> String,
    fmtDrCr: (Long) -> String,
    onBack: () -> Unit,
    onOpenPayeeLedger: (String) -> Unit,
    initialCategoryScope: Pair<String, Set<String>>? = null,
    initialAccountId: Long? = null,
    screenBg: Color,
    cardBg: Color,
    borderColor: Color,
    textPrimary: Color,
    textSecondary: Color,
    emerald: Color,
    negative: Color,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedAccId by remember(accounts, initialAccountId) { mutableStateOf(initialAccountId ?: accounts.firstOrNull()?.id) }
    var selectedPayeeName by remember { mutableStateOf<String?>(null) }
    var activeCategoryScope by remember(initialCategoryScope) { mutableStateOf(initialCategoryScope) }
    var showLedgerSearch by remember { mutableStateOf(false) }
    var showDateDialog by remember { mutableStateOf(false) }
    var customBounds by remember { mutableStateOf<DateBounds?>(null) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var activeChip by remember { mutableStateOf("All") }
    var exportingPdf by remember { mutableStateOf(false) }
    var pdfStatusMsg by remember { mutableStateOf<String?>(null) }
    var pdfViewerItem by remember { mutableStateOf<Pair<String, List<ViewerAttachmentItem>>?>(null) }
    val isOnline by container.connectivityObserver.isOnline.collectAsState()
    var editTarget by remember { mutableStateOf<EntryTarget?>(null) }
    val expandedSplits = remember { mutableStateMapOf<String, Boolean>() }

    val effectiveBounds = customBounds ?: bounds
    val selectedAcc = accounts.firstOrNull { it.id == selectedAccId } ?: accounts.firstOrNull()
    val openingBalancePaise = remember(selectedAcc, selectedPayeeName, activeCategoryScope, transactions, effectiveBounds.start) {
        if (activeCategoryScope != null || !selectedPayeeName.isNullOrBlank() || selectedAcc == null) 0L
        else ReportsCalculator.computeOpeningBalancePaise(selectedAcc, transactions, effectiveBounds.start)
    }
    val allRows = remember(selectedAcc, selectedPayeeName, activeCategoryScope, transactions, effectiveBounds) {
        val catScope = activeCategoryScope
        if (catScope != null) {
            ReportsCalculator.computeCategoryGroupLedger(
                headingName = catScope.first,
                categoriesToMatch = catScope.second,
                transactions = transactions,
                bounds = effectiveBounds,
            )
        } else if (!selectedPayeeName.isNullOrBlank()) {
            ReportsCalculator.computePayeeLedger(selectedPayeeName!!, transactions, effectiveBounds)
        } else if (selectedAcc == null) {
            emptyList()
        } else {
            ReportsCalculator.computeGroupedAccountLedger(selectedAcc, transactions, effectiveBounds)
        }
    }

    val filteredRows = remember(allRows, activeChip, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        allRows.filter { row ->
            val chipOk = when (activeChip) {
                "Receipts" -> row.amountPaise > 0L && !row.isTransfer
                "Payments" -> row.amountPaise < 0L && !row.isTransfer
                "Contra" -> row.isTransfer
                "High" -> abs(row.amountPaise) >= 1_000_000L
                else -> true
            }
            val searchOk = q.isEmpty() ||
                row.payee.lowercase(Locale.ROOT).contains(q) ||
                row.category.lowercase(Locale.ROOT).contains(q) ||
                row.memo.lowercase(Locale.ROOT).contains(q)
            chipOk && searchOk
        }
    }

    val reconciledCount = allRows.count { it.isReconciled }
    val totalDebits = filteredRows.filter { it.amountPaise < 0L }.sumOf { abs(it.amountPaise) }
    val totalCredits = filteredRows.filter { it.amountPaise > 0L }.sumOf { it.amountPaise }
    val closingPaise = allRows.lastOrNull()?.runningBalancePaise ?: openingBalancePaise
    val dateGrouped = remember(filteredRows) { filteredRows.groupBy { it.date } }

    Column(modifier = Modifier.fillMaxSize().background(screenBg)) {
        // Top Bar
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BackPillButton(cardBg, borderColor, emerald, onBack)
            Box(modifier = Modifier.weight(1f)) {
                Column(modifier = Modifier.clickable { showLedgerSearch = true }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = activeCategoryScope?.first ?: selectedPayeeName ?: selectedAcc?.name ?: "Search Ledger",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = textSecondary, modifier = Modifier.size(16.dp))
                    }
                    Text("${formatDisplayDate(effectiveBounds.start)} – ${formatDisplayDate(effectiveBounds.end)}", fontSize = 10.5.sp, color = textSecondary)
                }
            }
            if (showLedgerSearch) {
                SearchLedgerSheet(
                    accounts = accounts,
                    transactions = transactions,
                    selectedAccountId = if (selectedPayeeName == null) selectedAccId else null,
                    onSelectAccount = { acc ->
                        activeCategoryScope = null
                        selectedPayeeName = null
                        selectedAccId = acc.id
                    },
                    onSelectPayee = { payeeName ->
                        activeCategoryScope = null
                        selectedPayeeName = payeeName
                    },
                    onDismiss = { showLedgerSearch = false },
                )
            }
            IconButton(onClick = { showSearch = !showSearch }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.Search, contentDescription = "Search", tint = textPrimary, modifier = Modifier.size(19.dp))
            }
        }

        if (!pdfStatusMsg.isNullOrBlank()) {
            Text(
                text = pdfStatusMsg.orEmpty(),
                fontSize = 11.sp,
                color = negative,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp),
            )
        }

        if (showSearch) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search payee, category, memo...", fontSize = 13.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
            )
        }

        // Balance Header Card with Opening, Closing, Date Range & ReportLab PDF Export
        Surface(color = cardBg, border = BorderStroke(1.dp, borderColor), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(fmtDrCr(closingPaise), fontFamily = JetBrainsMono, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = textPrimary)
                        Text("Closing • $reconciledCount/${allRows.size} Reconciled • Open: ${fmtDrCr(openingBalancePaise)}", fontSize = 10.5.sp, color = textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(shape = RoundedCornerShape(8.dp), color = emerald.copy(alpha = 0.1f), border = BorderStroke(1.dp, emerald), modifier = Modifier.clickable { showDateDialog = true }) {
                        Row(modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Rounded.DateRange, contentDescription = null, tint = emerald, modifier = Modifier.size(14.dp))
                            Text(if (customBounds != null) "Custom" else selectedPreset.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = emerald)
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = cardBg,
                        border = BorderStroke(1.dp, borderColor),
                        modifier = Modifier.clickable(enabled = !exportingPdf) {
                            scope.launch {
                                exportingPdf = true
                                pdfStatusMsg = null
                                val ledgerName = selectedPayeeName ?: selectedAcc?.name.orEmpty()
                                val viewMode = if (!selectedPayeeName.isNullOrBlank()) "party_ledger" else "net_expense"
                                try {
                                    val resp = withContext(Dispatchers.IO) {
                                        container.apiService.downloadAccountLedgerPdf(
                                            dbName = dbName,
                                            dbQuery = dbName,
                                            accountName = ledgerName,
                                            startDate = effectiveBounds.start,
                                            endDate = effectiveBounds.end,
                                            search = searchQuery.trim().ifBlank { null },
                                            viewMode = viewMode,
                                        )
                                    }
                                    if (resp.isSuccessful) {
                                        val bytes = withContext(Dispatchers.IO) { resp.body()?.bytes() }
                                        if (bytes != null && bytes.isNotEmpty()) {
                                            val dir = File(context.cacheDir, "pdfs").apply { mkdirs() }
                                            val safe = ledgerName.replace(Regex("""[^a-zA-Z0-9_-]+"""), "_").ifBlank { "Ledger" }
                                            val outFile = File(dir, "Ledger_${safe}_${effectiveBounds.start}_${effectiveBounds.end}.pdf")
                                            withContext(Dispatchers.IO) { outFile.writeBytes(bytes) }
                                            pdfViewerItem = ledgerName to listOf(
                                                ViewerAttachmentItem(
                                                    filename = outFile.name,
                                                    cacheKey = outFile.name,
                                                    mimeType = "application/pdf",
                                                    localFile = outFile,
                                                    remotePath = null,
                                                    pendingUpload = false,
                                                ),
                                            )
                                        } else {
                                            pdfStatusMsg = "Server returned empty PDF."
                                        }
                                    } else {
                                        pdfStatusMsg = "PDF export failed (HTTP ${resp.code()})."
                                    }
                                } catch (e: Exception) {
                                    pdfStatusMsg = "Offline or server unreachable — cannot generate ReportLab PDF."
                                } finally {
                                    exportingPdf = false
                                }
                            }
                        },
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = negative, modifier = Modifier.size(14.dp))
                            Text(if (exportingPdf) "Exporting..." else "Export PDF", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = textPrimary)
                        }
                    }
                }
            }
        }

        // Horizontal Filter Chips
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf("All (${allRows.size})" to "All", "Receipts" to "Receipts", "Payments" to "Payments", "Contra" to "Contra", "High" to "High").forEach { (label, key) ->
                FilterChip(selected = activeChip == key, onClick = { activeChip = key }, label = { Text(label, fontSize = 11.sp) })
            }
        }

        // Date-Grouped Transaction Cards with Expandable Split Breakdown & Edit Mode
        LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            dateGrouped.forEach { (dateIso, rows) ->
                item(key = "dt-$dateIso") {
                    Text(formatLongDate(dateIso), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = textSecondary, modifier = Modifier.padding(top = 6.dp, bottom = 2.dp))
                }
                items(rows, key = { it.localId }) { row ->
                    val isSplit = row.splitGroupCode != null && row.splitLines.size > 1
                    val isExp = expandedSplits[row.localId] == true
                    LedgerTxnCard(
                        row = row,
                        isExpanded = isExp,
                        onToggleExpand = { if (isSplit) expandedSplits[row.localId] = !isExp },
                        onEdit = {
                            val txn = row.txn ?: return@LedgerTxnCard
                            val acc = accounts.firstOrNull { it.id == txn.accountId } ?: selectedAcc ?: return@LedgerTxnCard
                            editTarget = if (isSplit && row.splitGroupCode != null) {
                                EntryTarget.EditSplit(acc, row.splitGroupCode, row.splitLines)
                            } else {
                                EntryTarget.EditSingle(acc, txn)
                            }
                        },
                        fmt = fmt,
                        fmtDrCr = fmtDrCr,
                        cardBg = cardBg,
                        borderColor = borderColor,
                        textPrimary = textPrimary,
                        textSecondary = textSecondary,
                        emerald = emerald,
                        negative = negative,
                    )
                }
            }
        }

        // Sticky Bottom 4-Column Summary Bar
        Surface(color = cardBg, tonalElevation = 3.dp, shadowElevation = 6.dp, border = BorderStroke(1.dp, borderColor), modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                SummaryCol("TOTAL DEBITS", fmt(totalDebits), negative, Modifier.weight(1f))
                SummaryCol("TOTAL CREDITS", fmt(totalCredits), emerald, Modifier.weight(1f))
                SummaryCol("CLOSING BAL", fmtDrCr(closingPaise), textPrimary, Modifier.weight(1.1f))
                SummaryCol("ENTRIES", filteredRows.size.toString(), textPrimary, Modifier.weight(0.6f))
            }
        }
    }

    if (showDateDialog) {
        var fromTxt by remember { mutableStateOf(effectiveBounds.start) }
        var toTxt by remember { mutableStateOf(effectiveBounds.end) }
        AlertDialog(
            onDismissRequest = { showDateDialog = false },
            title = { Text("Date Range", fontFamily = PlusJakartaSans, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ReportDatePreset.entries.forEach { preset ->
                            FilterChip(
                                selected = customBounds == null && selectedPreset == preset,
                                onClick = {
                                    customBounds = null
                                    onSelectPreset(preset)
                                    val b = ReportsCalculator.resolveDateBounds(preset)
                                    fromTxt = b.start
                                    toTxt = b.end
                                    showDateDialog = false
                                },
                                label = { Text(preset.label, fontSize = 11.sp) },
                            )
                        }
                    }
                    OutlinedTextField(value = fromTxt, onValueChange = { fromTxt = it }, label = { Text("From (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = toTxt, onValueChange = { toTxt = it }, label = { Text("To (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (fromTxt.length == 10 && toTxt.length == 10) {
                            customBounds = DateBounds(fromTxt.trim(), toTxt.trim())
                        }
                        showDateDialog = false
                    },
                ) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showDateDialog = false }) { Text("Cancel") }
            },
        )
    }

    pdfViewerItem?.let { (title, items) ->
        AttachmentViewerSheet(
            title = "$title Ledger PDF",
            items = items,
            dbName = dbName,
            isOnline = isOnline,
            container = container,
            imageLoader = container.imageLoader,
            onOpenLocalFile = { file, _ ->
                runCatching {
                    val intent = container.pdfCacheRepository.openPdf(file)
                    context.startActivity(android.content.Intent.createChooser(intent, "Open Ledger PDF"))
                }
            },
            onDismiss = { pdfViewerItem = null },
        )
    }

    editTarget?.let { target ->
        BankingEntrySheet(
            container = container,
            dbName = dbName,
            target = target,
            accounts = accounts,
            categories = categories,
            tags = tags,
            activeTransactions = transactions.filter { it.accountId == selectedAcc?.id },
            allDbTransactions = transactions,
            onDismiss = { editTarget = null },
        )
    }
}

@Composable
private fun LedgerTxnCard(
    row: AccountLedgerRow,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onEdit: () -> Unit,
    fmt: (Long) -> String,
    fmtDrCr: (Long) -> String,
    cardBg: Color,
    borderColor: Color,
    textPrimary: Color,
    textSecondary: Color,
    emerald: Color,
    negative: Color,
) {
    val (icon, tint, typeLabel) = when {
        row.isTransfer -> Triple(Icons.Rounded.SwapHoriz, Color(0xFF2563EB), "TRANSFER")
        row.amountPaise > 0L -> Triple(Icons.Rounded.ArrowDownward, emerald, "DEPOSIT")
        else -> Triple(Icons.Rounded.ArrowUpward, negative, "PAYMENT")
    }
    val hasSplit = row.splitGroupCode != null && row.splitLines.size > 1
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = cardBg,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth().clickable { onToggleExpand() },
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(modifier = Modifier.size(32.dp).clip(CircleShape).background(tint.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(row.payee.ifBlank { row.category.ifBlank { "Entry" } }, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val sub = listOf(row.category, row.tag, row.memo).filter { it.isNotBlank() }.joinToString(" • ")
                    if (sub.isNotBlank()) Text(sub, fontSize = 10.5.sp, color = textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Bal: ${fmtDrCr(row.runningBalancePaise)}", fontFamily = JetBrainsMono, fontSize = 10.sp, color = textSecondary)
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text((if (row.amountPaise > 0L) "+" else "") + fmt(row.amountPaise), fontFamily = JetBrainsMono, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = tint)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (hasSplit) {
                            Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFF6366F1).copy(alpha = 0.14f)) {
                                Text("SPLIT (${row.splitLines.size})", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4338CA), modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                            }
                        }
                        Surface(shape = RoundedCornerShape(4.dp), color = tint.copy(alpha = 0.12f)) {
                            Text(typeLabel, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = tint, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                        }
                        IconButton(onClick = onEdit, modifier = Modifier.size(20.dp)) {
                            Icon(Icons.Outlined.Edit, contentDescription = "Edit entry", tint = emerald, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
            AnimatedVisibility(visible = hasSplit && isExpanded) {
                Column(modifier = Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    HorizontalDivider(color = borderColor)
                    row.splitLines.forEach { sub ->
                        val sp = MoneyMath.toPaise(sub.amount)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = listOf(sub.category, sub.tag, SplitMath.cleanMemo(sub.memo)).filter { it.isNotBlank() }.joinToString(" • "),
                                fontSize = 10.5.sp,
                                color = textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(fmt(sp), fontFamily = JetBrainsMono, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = if (sp >= 0L) emerald else negative)
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// 3. PROFIT & LOSS MOBILE VIEW (Match Screenshot 3 & Desktop Mobile View)
// =========================================================================
@Composable
private fun ProfitLossMobileView(
    container: AppContainer,
    dbName: String,
    pnl: ProfitLossResult,
    bounds: DateBounds,
    selectedPreset: ReportDatePreset,
    onSelectPreset: (ReportDatePreset) -> Unit,
    fmt: (Long) -> String,
    onBack: () -> Unit,
    onOpenLedger: (String) -> Unit,
    onOpenCategoryScope: (String, Set<String>) -> Unit = { h, _ -> onOpenLedger(h) },
    screenBg: Color,
    cardBg: Color,
    borderColor: Color,
    textPrimary: Color,
    textSecondary: Color,
    emerald: Color,
    negative: Color,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isOnline by container.connectivityObserver.isOnline.collectAsState()
    var headerExpanded by remember { mutableStateOf(true) }
    var activeTab by remember { mutableStateOf(0) } // 0 = Expenses (DR), 1 = Income (CR)
    var stackedMode by remember { mutableStateOf(false) }
    var selectedRowKey by remember { mutableStateOf<String?>(null) }
    val collapsed = remember { mutableStateMapOf<String, Boolean>() }
    var refreshing by remember { mutableStateOf(false) }
    var exportingPdf by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var pdfViewerItem by remember { mutableStateOf<Pair<String, List<ViewerAttachmentItem>>?>(null) }

    val expenseGroups = remember(pnl.expenseItems) { ReportsCalculator.groupProfitLossItems(pnl.expenseItems) }
    val incomeGroups = remember(pnl.incomeItems) { ReportsCalculator.groupProfitLossItems(pnl.incomeItems) }

    fun fmtPlain(paise: Long): String {
        val formatted = AccountsSummaryCalculator.formatInr(MoneyMath.fromPaise(paise))
        return formatted.replace("₹", "").trim()
    }

    Column(modifier = Modifier.fillMaxSize().background(screenBg)) {
        // 1. Top Action Row: ← Back | ↻ Refresh + PDF
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BackPillButton(cardBg, borderColor, emerald, onBack)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = !refreshing) {
                        scope.launch {
                            refreshing = true
                            statusMsg = null
                            container.financeRepository.refreshAccountsAndLookups(dbName)
                                .onFailure { statusMsg = "Offline — showing cached Room data." }
                            refreshing = false
                        }
                    },
                ) {
                    Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = emerald, modifier = Modifier.size(14.dp))
                        Text(if (refreshing) "..." else "Refresh", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = emerald)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = !exportingPdf) {
                        scope.launch {
                            exportingPdf = true
                            statusMsg = null
                            try {
                                val resp = withContext(Dispatchers.IO) {
                                    container.apiService.downloadPnlPdf(
                                        dbName = dbName,
                                        startDate = bounds.start,
                                        endDate = bounds.end,
                                        tag = null,
                                    )
                                }
                                if (resp.isSuccessful) {
                                    val bytes = withContext(Dispatchers.IO) { resp.body()?.bytes() }
                                    if (bytes != null && bytes.isNotEmpty()) {
                                        val dir = File(context.cacheDir, "pdfs").apply { mkdirs() }
                                        val outFile = File(dir, "PnL_Statement_${bounds.start}_${bounds.end}.pdf")
                                        withContext(Dispatchers.IO) { outFile.writeBytes(bytes) }
                                        pdfViewerItem = "P&L Statement" to listOf(
                                            ViewerAttachmentItem(
                                                filename = outFile.name,
                                                cacheKey = outFile.name,
                                                mimeType = "application/pdf",
                                                localFile = outFile,
                                                remotePath = null,
                                                pendingUpload = false,
                                            ),
                                        )
                                    } else statusMsg = "Server returned empty PDF."
                                } else statusMsg = "PDF export failed (HTTP ${resp.code()})."
                            } catch (_: Exception) {
                                statusMsg = "Offline or server unreachable — cannot export PDF."
                            } finally {
                                exportingPdf = false
                            }
                        }
                    },
                ) {
                    Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = "PDF", tint = negative, modifier = Modifier.size(14.dp))
                        Text(if (exportingPdf) "..." else "PDF", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = textPrimary)
                    }
                }
            }
        }

        if (!statusMsg.isNullOrBlank()) {
            Text(statusMsg.orEmpty(), fontSize = 10.5.sp, color = negative, modifier = Modifier.padding(horizontal = 14.dp, vertical = 1.dp))
        }

        // 2. Collapsible Header Card
        Surface(color = cardBg, border = BorderStroke(1.dp, borderColor), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth().clickable { headerExpanded = !headerExpanded }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Profit & Loss Statement", fontFamily = PlusJakartaSans, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = textPrimary)
                        Text("${formatDisplayDate(bounds.start)} – ${formatDisplayDate(bounds.end)} • Tag: All • Net: ${fmt(pnl.netSurplusPaise)}", fontFamily = JetBrainsMono, fontSize = 10.5.sp, color = textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(if (headerExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = textSecondary, modifier = Modifier.size(18.dp))
                }
                AnimatedVisibility(visible = headerExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ReportDatePreset.entries.forEach { preset ->
                                FilterChip(selected = selectedPreset == preset, onClick = { onSelectPreset(preset) }, label = { Text(preset.label, fontSize = 11.sp) })
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            KpiTabCard("EXPENSES (DR)", fmt(pnl.totalExpensePaise), negative, stackedMode || activeTab == 0, cardBg, borderColor, { activeTab = 0; stackedMode = false }, Modifier.weight(1f))
                            KpiTabCard("INCOME (CR)", fmt(pnl.totalIncomePaise), emerald, stackedMode || activeTab == 1, cardBg, borderColor, { activeTab = 1; stackedMode = false }, Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // 3. Hint & Split/Stacked Toggle Row
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Tap row to select • Tap again or Ledger → to open", fontSize = 9.5.sp, color = textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            SplitStackedToggle(stacked = stackedMode, onToggle = { stackedMode = it }, borderColor = borderColor, emerald = emerald)
        }

        // 4. Two-Column Tabular Grid
        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (stackedMode || activeTab == 0) {
                item(key = "pnl-tbl-exp") {
                    PnlTableCard(
                        headerTitle = "EXPENSES / DEBIT",
                        groups = expenseGroups,
                        footerLabel = "Total Expenses",
                        footerPaise = pnl.totalExpensePaise,
                        accent = negative,
                        cardBg = cardBg,
                        borderColor = borderColor,
                        textPrimary = textPrimary,
                        textSecondary = textSecondary,
                        emerald = emerald,
                        fmtPlain = ::fmtPlain,
                        fmt = fmt,
                        collapsed = collapsed,
                        selectedRowKey = selectedRowKey,
                        onSelectRow = { rk, heading, cats ->
                            if (selectedRowKey == rk) onOpenCategoryScope(heading, cats) else selectedRowKey = rk
                        },
                        onOpenScope = onOpenCategoryScope,
                    )
                }
            }
            if (stackedMode || activeTab == 1) {
                item(key = "pnl-tbl-inc") {
                    PnlTableCard(
                        headerTitle = "INCOME / CREDIT",
                        groups = incomeGroups,
                        footerLabel = "Total Income",
                        footerPaise = pnl.totalIncomePaise,
                        accent = emerald,
                        cardBg = cardBg,
                        borderColor = borderColor,
                        textPrimary = textPrimary,
                        textSecondary = textSecondary,
                        emerald = emerald,
                        fmtPlain = ::fmtPlain,
                        fmt = fmt,
                        collapsed = collapsed,
                        selectedRowKey = selectedRowKey,
                        onSelectRow = { rk, heading, cats ->
                            if (selectedRowKey == rk) onOpenCategoryScope(heading, cats) else selectedRowKey = rk
                        },
                        onOpenScope = onOpenCategoryScope,
                    )
                }
            }
        }
    }

    pdfViewerItem?.let { (title, items) ->
        AttachmentViewerSheet(
            title = "$title PDF",
            items = items,
            dbName = dbName,
            isOnline = isOnline,
            container = container,
            imageLoader = container.imageLoader,
            onOpenLocalFile = { file, _ ->
                runCatching {
                    val intent = container.pdfCacheRepository.openPdf(file)
                    context.startActivity(android.content.Intent.createChooser(intent, "Open P&L PDF"))
                }
            },
            onDismiss = { pdfViewerItem = null },
        )
    }
}

@Composable
private fun PnlTableCard(
    headerTitle: String,
    groups: List<com.hrk.myfinance.domain.ProfitLossGroup>,
    footerLabel: String,
    footerPaise: Long,
    accent: Color,
    cardBg: Color,
    borderColor: Color,
    textPrimary: Color,
    textSecondary: Color,
    emerald: Color,
    fmtPlain: (Long) -> String,
    fmt: (Long) -> String,
    collapsed: MutableMap<String, Boolean>,
    selectedRowKey: String?,
    onSelectRow: (key: String, heading: String, cats: Set<String>) -> Unit,
    onOpenScope: (String, Set<String>) -> Unit,
) {
    Surface(shape = RoundedCornerShape(10.dp), color = cardBg, border = BorderStroke(1.dp, borderColor), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min).background(textSecondary.copy(alpha = 0.08f)), verticalAlignment = Alignment.CenterVertically) {
                Text(headerTitle, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp, color = textSecondary, modifier = Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 7.dp))
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(borderColor))
                Text("AMOUNT (₹)", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp, color = textSecondary, maxLines = 1, softWrap = false, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.width(128.dp).padding(horizontal = 8.dp, vertical = 7.dp))
            }
            HorizontalDivider(color = borderColor)

            groups.forEach { grp ->
                val gk = "$headerTitle:${grp.parent}"
                if (grp.hasChildren) {
                    val isCol = collapsed[gk] == true
                    val isGroupSel = selectedRowKey == gk
                    val allGroupCats = (grp.items.map { it.subtitle.ifBlank { it.label } } + grp.parent).toSet()
                    BsTableRow(
                        label = grp.parent,
                        subLabel = "",
                        amountText = fmtPlain(grp.totalPaise),
                        isGroupHeader = true,
                        isIndented = false,
                        isSelected = isGroupSel,
                        isCollapsed = isCol,
                        amountColor = accent,
                        bgColor = if (isGroupSel) emerald.copy(alpha = 0.12f) else accent.copy(alpha = 0.07f),
                        borderColor = borderColor,
                        textPrimary = textPrimary,
                        textSecondary = textSecondary,
                        emerald = emerald,
                        showDrillPill = isGroupSel,
                        onClick = {
                            if (isGroupSel) {
                                collapsed[gk] = !isCol
                            } else {
                                onSelectRow(gk, grp.parent, allGroupCats)
                            }
                        },
                        onDrill = { onOpenScope(grp.parent, allGroupCats) },
                    )
                    if (!isCol) {
                        grp.items.forEach { child ->
                            val ck = "$gk:${child.subtitle}"
                            val isSel = selectedRowKey == ck
                            val drillCat = child.subtitle.ifBlank { child.label }
                            BsTableRow(
                                label = child.label,
                                subLabel = "",
                                amountText = fmtPlain(child.amountPaise),
                                isGroupHeader = false,
                                isIndented = true,
                                isSelected = isSel,
                                isCollapsed = null,
                                amountColor = textPrimary,
                                bgColor = if (isSel) emerald.copy(alpha = 0.1f) else cardBg,
                                borderColor = borderColor,
                                textPrimary = textPrimary,
                                textSecondary = textSecondary,
                                emerald = emerald,
                                showDrillPill = isSel,
                                onClick = { onSelectRow(ck, child.label, setOf(drillCat)) },
                                onDrill = { onOpenScope(child.label, setOf(drillCat)) },
                            )
                        }
                    }
                } else {
                    val isSel = selectedRowKey == gk
                    val drillCat = grp.items.firstOrNull()?.subtitle?.ifBlank { grp.parent } ?: grp.parent
                    BsTableRow(
                        label = grp.parent,
                        subLabel = "",
                        amountText = fmtPlain(grp.totalPaise),
                        isGroupHeader = false,
                        isIndented = false,
                        isSelected = isSel,
                        isCollapsed = null,
                        amountColor = accent,
                        bgColor = if (isSel) emerald.copy(alpha = 0.1f) else cardBg,
                        borderColor = borderColor,
                        textPrimary = textPrimary,
                        textSecondary = textSecondary,
                        emerald = emerald,
                        showDrillPill = isSel,
                        onClick = { onSelectRow(gk, grp.parent, setOf(drillCat)) },
                        onDrill = { onOpenScope(grp.parent, setOf(drillCat)) },
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min).background(accent.copy(alpha = 0.06f)), verticalAlignment = Alignment.CenterVertically) {
                Text(footerLabel, fontFamily = PlusJakartaSans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = textPrimary, modifier = Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 10.dp))
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(borderColor))
                Text(fmt(footerPaise), fontFamily = JetBrainsMono, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = accent, maxLines = 1, softWrap = false, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.width(128.dp).padding(horizontal = 8.dp, vertical = 10.dp))
            }
        }
    }
}

// Shared Helpers
@Composable
private fun BackPillButton(cardBg: Color, borderColor: Color, emerald: Color, onClick: () -> Unit) {
    Surface(shape = RoundedCornerShape(8.dp), color = cardBg, border = BorderStroke(1.dp, borderColor), modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick)) {
        Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = emerald, modifier = Modifier.size(15.dp))
            Text("Back", fontFamily = PlusJakartaSans, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = emerald)
        }
    }
}

@Composable
private fun KpiTabCard(
    label: String,
    value: String,
    accent: Color,
    selected: Boolean,
    cardBg: Color,
    borderColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) accent.copy(alpha = 0.08f) else cardBg,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) accent else borderColor),
        modifier = modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(label, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, fontFamily = JetBrainsMono, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SplitStackedToggle(stacked: Boolean, onToggle: (Boolean) -> Unit, borderColor: Color, emerald: Color) {
    Surface(shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, borderColor), color = Color.Transparent) {
        Row {
            Text(
                text = "Split",
                fontSize = 10.5.sp,
                fontWeight = if (!stacked) FontWeight.Bold else FontWeight.Medium,
                color = if (!stacked) Color.White else emerald,
                modifier = Modifier.background(if (!stacked) emerald else Color.Transparent).clickable { onToggle(false) }.padding(horizontal = 8.dp, vertical = 4.dp),
            )
            Text(
                text = "Stacked",
                fontSize = 10.5.sp,
                fontWeight = if (stacked) FontWeight.Bold else FontWeight.Medium,
                color = if (stacked) Color.White else emerald,
                modifier = Modifier.background(if (stacked) emerald else Color.Transparent).clickable { onToggle(true) }.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun LedgerJumpPill(emerald: Color, onClick: () -> Unit) {
    Surface(shape = RoundedCornerShape(999.dp), color = emerald, modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = onClick)) {
        Row(modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Ledger", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(11.dp))
        }
    }
}

@Composable
private fun SummaryCol(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF64748B), maxLines = 1)
        Text(value, fontFamily = JetBrainsMono, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun formatDisplayDate(iso: String): String {
    val p = iso.take(10).split("-")
    return if (p.size == 3) "${p[2]}/${p[1]}/${p[0]}" else iso
}

private fun formatLongDate(iso: String): String {
    return runCatching {
        val d = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(iso.take(10)) ?: return iso
        SimpleDateFormat("EEEE, d MMM yyyy", Locale.US).format(d)
    }.getOrDefault(iso)
}

@Composable
private fun CollapsibleSectionsList(
    sections: List<ReportSection>,
    fmt: (Long) -> String,
    cardBg: Color,
    borderColor: Color,
    textPrimary: Color,
    textSecondary: Color,
    emerald: Color,
    negative: Color,
) {
    val collapsed = remember { mutableStateMapOf<String, Boolean>() }
    LazyColumn(contentPadding = PaddingValues(14.dp, 4.dp, 14.dp, 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (sections.isEmpty()) {
            item { Text("No local records found for this report.", fontSize = 13.sp, color = textSecondary, modifier = Modifier.padding(vertical = 24.dp)) }
        }
        sections.forEach { sec ->
            val isCollapsed = collapsed[sec.title] == true
            item(key = "sec-${sec.title}") {
                Surface(shape = RoundedCornerShape(10.dp), color = emerald.copy(alpha = 0.1f), border = BorderStroke(1.dp, borderColor), modifier = Modifier.fillMaxWidth().clickable { collapsed[sec.title] = !isCollapsed }) {
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(if (isCollapsed) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowUp, contentDescription = null, tint = textSecondary, modifier = Modifier.size(16.dp))
                            Text("${sec.title} (${sec.items.size})", fontFamily = PlusJakartaSans, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = textPrimary)
                        }
                        Text(fmt(sec.totalPaise), fontFamily = JetBrainsMono, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (sec.totalPaise >= 0L) emerald else negative)
                    }
                }
            }
            if (!isCollapsed) {
                items(sec.items, key = { "${sec.title}:${it.label}:${it.subtitle}" }) { item ->
                    Surface(shape = RoundedCornerShape(10.dp), color = cardBg, border = BorderStroke(1.dp, borderColor)) {
                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (item.subtitle.isNotBlank()) Text(item.subtitle, fontSize = 11.sp, color = textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(fmt(item.amountPaise), fontFamily = JetBrainsMono, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (item.amountPaise >= 0L) emerald else negative)
                        }
                    }
                }
            }
        }
    }
}
