package com.hrk.myfinance.ui.screens.reports

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hrk.myfinance.AppContainer
import com.hrk.myfinance.data.local.entity.AccountEntity
import com.hrk.myfinance.data.local.entity.CategoryEntity
import com.hrk.myfinance.data.local.entity.TransactionEntity
import com.hrk.myfinance.domain.AccountsSummaryCalculator
import com.hrk.myfinance.domain.DateBounds
import com.hrk.myfinance.domain.IncomeExpenseCategoryRow
import com.hrk.myfinance.domain.MoneyMath
import com.hrk.myfinance.domain.ReportDatePreset
import com.hrk.myfinance.domain.ReportsCalculator
import com.hrk.myfinance.domain.SplitMath
import com.hrk.myfinance.ui.components.AttachmentViewerSheet
import com.hrk.myfinance.ui.components.ViewerAttachmentItem
import com.hrk.myfinance.ui.theme.JetBrainsMono
import com.hrk.myfinance.ui.theme.PlusJakartaSans
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

private data class IeDrillTarget(
    val title: String,
    val isIncome: Boolean,
    val transactions: List<TransactionEntity>,
    val totalPaise: Long,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IncomeExpenseDetailScreen(
    container: AppContainer,
    dbName: String,
    accounts: List<AccountEntity>,
    transactions: List<TransactionEntity>,
    categories: List<CategoryEntity>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isOnline by container.connectivityObserver.isOnline.collectAsState()

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val screenBg = if (isDark) MaterialTheme.colorScheme.background else Color(0xFFEDF2F0)
    val cardBg = if (isDark) MaterialTheme.colorScheme.surface else Color.White
    val borderColor = if (isDark) Color(0xFF232F44) else Color(0xFFB8C7C0)
    val textPrimary = if (isDark) Color(0xFFF1F5F9) else Color(0xFF020617)
    val textSecondary = if (isDark) Color(0xFF94A3B8) else Color(0xFF334155)
    val emerald = if (isDark) Color(0xFF10B981) else Color(0xFF047857)
    val negative = if (isDark) Color(0xFFF87171) else Color(0xFFB91C1C)

    val todayIso = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val defaultFy = remember(todayIso) { ReportsCalculator.resolveDateBounds(ReportDatePreset.FY_26_27, todayIso).start }
    var fromDate by rememberSaveable { mutableStateOf(defaultFy) }
    var toDate by rememberSaveable { mutableStateOf(todayIso) }
    var pickFrom by remember { mutableStateOf(false) }
    var pickTo by remember { mutableStateOf(false) }
    var filtersExpanded by rememberSaveable { mutableStateOf(false) }
    var memberFilter by rememberSaveable { mutableStateOf("All") }
    var memberMenu by remember { mutableStateOf(false) }
    var viewMode by rememberSaveable { mutableStateOf("Combined") } // Combined | Income Only | Expense Only
    var groupBy by rememberSaveable { mutableStateOf("Cat / Tag") }
    var groupByMenu by remember { mutableStateOf(false) }
    var detailMode by rememberSaveable { mutableStateOf("Summary") } // Summary | Detailed
    var exportingPdf by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var pdfViewerItem by remember { mutableStateOf<Pair<String, List<ViewerAttachmentItem>>?>(null) }
    var drillTarget by remember { mutableStateOf<IeDrillTarget?>(null) }

    val availableMembers = remember(accounts) {
        listOf("All") + accounts.map { it.member.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
    }
    val groupByOptions = listOf("Cat / Tag", "Tag / Cat", "Category Only", "Tag / Member", "Month", "Account", "Payee")
    val bounds = remember(fromDate, toDate) { DateBounds(fromDate, toDate) }
    val result = remember(transactions, accounts, categories, bounds, memberFilter, groupBy) {
        ReportsCalculator.computeIncomeExpenseDetailed(
            transactions = transactions,
            accounts = accounts,
            categories = categories,
            bounds = bounds,
            memberFilter = memberFilter,
            groupBy = groupBy,
        )
    }

    fun fmt(paise: Long): String = AccountsSummaryCalculator.formatInr(MoneyMath.fromPaise(paise))
    fun fmtPlain(paise: Long): String = fmt(paise).replace("₹", "").trim()

    // Dedicated Click-to-View Split / Detail View (instead of Expand/Collapse accordions)
    drillTarget?.let { target ->
        IeDrillDownView(
            target = target,
            accounts = accounts,
            fmt = ::fmt,
            onBack = { drillTarget = null },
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

    if (pickFrom || pickTo) {
        val currentIso = if (pickFrom) fromDate else toDate
        val initMs = remember(currentIso) {
            runCatching {
                SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(currentIso)?.time
            }.getOrNull() ?: System.currentTimeMillis()
        }
        val state = rememberDatePickerState(initialSelectedDateMillis = initMs)
        DatePickerDialog(
            onDismissRequest = { pickFrom = false; pickTo = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { ms ->
                        val iso = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(ms))
                        if (pickFrom) fromDate = iso else toDate = iso
                    }
                    pickFrom = false; pickTo = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickFrom = false; pickTo = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }

    Column(modifier = modifier.fillMaxSize().background(screenBg)) {
        // 1. Top Action Row: ← Back + Title | CSV + PDF
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = cardBg,
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onBack),
            ) {
                Row(modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = emerald, modifier = Modifier.size(15.dp))
                    Text("Back", fontFamily = PlusJakartaSans, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = emerald)
                }
            }
            Text(
                text = "Income & Expense Report",
                fontFamily = PlusJakartaSans,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            // CSV Export (Offline local share)
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = cardBg,
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                    val sb = StringBuilder("Side,Category/Tag,Txns,Amount,SharePct\n")
                    result.incomeRows.forEach { r ->
                        sb.append("Income,\"${r.label}\",${r.count},${MoneyMath.fromPaise(r.amountPaise)},${String.format(Locale.US, "%.2f", r.sharePct)}\n")
                    }
                    result.expenseRows.forEach { r ->
                        sb.append("Expense,\"${r.label}\",${r.count},${MoneyMath.fromPaise(r.amountPaise)},${String.format(Locale.US, "%.2f", r.sharePct)}\n")
                    }
                    runCatching {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/csv"
                            putExtra(Intent.EXTRA_SUBJECT, "Income_Expense_${fromDate}_${toDate}.csv")
                            putExtra(Intent.EXTRA_TEXT, sb.toString())
                        }
                        context.startActivity(Intent.createChooser(send, "Share CSV Report"))
                    }
                },
            ) {
                Row(modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Icon(Icons.Rounded.Download, contentDescription = "CSV", tint = emerald, modifier = Modifier.size(13.dp))
                    Text("CSV", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = emerald)
                }
            }
            // PDF Export (ReportLab)
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = cardBg,
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = !exportingPdf) {
                    scope.launch {
                        exportingPdf = true
                        statusMsg = null
                        val rType = when (viewMode) {
                            "Income Only" -> "income"
                            "Expense Only" -> "expense"
                            else -> "all"
                        }
                        try {
                            val resp = withContext(Dispatchers.IO) {
                                container.apiService.downloadIncomeExpensePdf(
                                    dbName = dbName,
                                    startDate = fromDate,
                                    endDate = toDate,
                                    member = if (memberFilter == "All") null else memberFilter,
                                    reportType = rType,
                                    groupBy = groupBy.lowercase(Locale.ROOT),
                                    includeSplits = detailMode == "Detailed",
                                )
                            }
                            if (resp.isSuccessful) {
                                val bytes = withContext(Dispatchers.IO) { resp.body()?.bytes() }
                                if (bytes != null && bytes.isNotEmpty()) {
                                    val dir = File(context.cacheDir, "pdfs").apply { mkdirs() }
                                    val outFile = File(dir, "Income_Expense_${fromDate}_${toDate}.pdf")
                                    withContext(Dispatchers.IO) { outFile.writeBytes(bytes) }
                                    pdfViewerItem = "Income & Expense" to listOf(
                                        ViewerAttachmentItem(outFile.name, outFile.name, "application/pdf", outFile, null, false),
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
                Row(modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = "PDF", tint = negative, modifier = Modifier.size(13.dp))
                    Text(if (exportingPdf) "..." else "PDF", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = textPrimary)
                }
            }
        }

        if (!statusMsg.isNullOrBlank()) {
            Text(statusMsg.orEmpty(), fontSize = 10.5.sp, color = negative, modifier = Modifier.padding(horizontal = 14.dp, vertical = 1.dp))
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // 2. Collapsible Filters Card
            item(key = "filters") {
                Surface(shape = RoundedCornerShape(12.dp), color = cardBg, border = BorderStroke(1.dp, borderColor), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Row(modifier = Modifier.fillMaxWidth().clickable { filtersExpanded = !filtersExpanded }, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Filters • ${if (memberFilter == "All") "All Members" else memberFilter} • $groupBy",
                                fontFamily = PlusJakartaSans,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = textPrimary,
                            )
                            Icon(if (filtersExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = textSecondary, modifier = Modifier.size(18.dp))
                        }
                        AnimatedVisibility(visible = filtersExpanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    DateTriggerPill("FROM", formatIeDate(fromDate), cardBg, borderColor, textPrimary, textSecondary, emerald, { pickFrom = true }, Modifier.weight(1f))
                                    DateTriggerPill("TO", formatIeDate(toDate), cardBg, borderColor, textPrimary, textSecondary, emerald, { pickTo = true }, Modifier.weight(1f))
                                }
                                Box {
                                    Surface(shape = RoundedCornerShape(8.dp), color = cardBg, border = BorderStroke(1.dp, borderColor), modifier = Modifier.fillMaxWidth().clickable { memberMenu = true }) {
                                        Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text("MEMBER: ${if (memberFilter == "All") "All Members" else memberFilter}", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = textPrimary)
                                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = textSecondary, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    DropdownMenu(expanded = memberMenu, onDismissRequest = { memberMenu = false }) {
                                        availableMembers.forEach { m ->
                                            DropdownMenuItem(text = { Text(if (m == "All") "All Members" else m, fontSize = 13.sp) }, onClick = { memberFilter = m; memberMenu = false })
                                        }
                                    }
                                }
                                SegmentedPillRow(listOf("Combined", "Income Only", "Expense Only"), viewMode, { viewMode = it }, borderColor, emerald, textPrimary)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        Surface(shape = RoundedCornerShape(8.dp), color = cardBg, border = BorderStroke(1.dp, borderColor), modifier = Modifier.fillMaxWidth().clickable { groupByMenu = true }) {
                                            Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                Text("Group By: $groupBy", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = textSecondary, modifier = Modifier.size(15.dp))
                                            }
                                        }
                                        DropdownMenu(expanded = groupByMenu, onDismissRequest = { groupByMenu = false }) {
                                            groupByOptions.forEach { opt ->
                                                DropdownMenuItem(text = { Text(opt, fontSize = 13.sp) }, onClick = { groupBy = opt; groupByMenu = false })
                                            }
                                        }
                                    }
                                    Box(modifier = Modifier.weight(0.9f)) {
                                        SegmentedPillRow(listOf("Summary", "Detailed"), detailMode, { detailMode = it }, borderColor, emerald, textPrimary)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. 2x2 KPI Summary Grid
            item(key = "kpi-grid") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IeKpiCard("TOTAL INCOME", fmt(result.totalIncomePaise), Color(0xFFECFDF5), emerald, borderColor, Modifier.weight(1f))
                        IeKpiCard("TOTAL EXPENSES", fmt(result.totalExpensePaise), Color(0xFFFEF2F2), negative, borderColor, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val netPrefix = if (result.netSurplusPaise >= 0L) "+" else ""
                        IeKpiCard("NET SURPLUS", "$netPrefix${fmt(result.netSurplusPaise)}", Color(0xFFEFF6FF), Color(0xFF1D4ED8), borderColor, Modifier.weight(1f))
                        IeKpiCard("SAVINGS RATE", String.format(Locale.US, "%.2f%%", result.savingsRatePct), Color(0xFFFFFBEB), Color(0xFFB45309), borderColor, Modifier.weight(1f))
                    }
                }
            }

            // 4. INCOME CATEGORY SUMMARY Table
            if (viewMode == "Combined" || viewMode == "Income Only") {
                item(key = "inc-hdr") {
                    IeSectionHeader("▲ INCOME CATEGORY SUMMARY", "${result.incomeTxnCount} Txns", Color(0xFFECFDF5), emerald, borderColor)
                }
                item(key = "inc-tbl") {
                    IeCategoryTable(
                        rows = result.incomeRows,
                        showSubRows = detailMode == "Detailed",
                        accent = emerald,
                        cardBg = cardBg,
                        borderColor = borderColor,
                        textPrimary = textPrimary,
                        textSecondary = textSecondary,
                        fmtPlain = ::fmtPlain,
                        onRowClick = { row ->
                            drillTarget = IeDrillTarget(row.label, true, row.transactions, row.amountPaise)
                        },
                        onSubRowClick = { sub ->
                            drillTarget = IeDrillTarget(sub.label, true, sub.transactions, sub.amountPaise)
                        },
                    )
                }
            }

            // 5. EXPENSE CATEGORY SUMMARY Table
            if (viewMode == "Combined" || viewMode == "Expense Only") {
                item(key = "exp-hdr") {
                    IeSectionHeader("▼ EXPENSE CATEGORY SUMMARY", "${result.expenseTxnCount} Txns", Color(0xFFFEF2F2), negative, borderColor)
                }
                item(key = "exp-tbl") {
                    IeCategoryTable(
                        rows = result.expenseRows,
                        showSubRows = detailMode == "Detailed",
                        accent = negative,
                        cardBg = cardBg,
                        borderColor = borderColor,
                        textPrimary = textPrimary,
                        textSecondary = textSecondary,
                        fmtPlain = ::fmtPlain,
                        onRowClick = { row ->
                            drillTarget = IeDrillTarget(row.label, false, row.transactions, row.amountPaise)
                        },
                        onSubRowClick = { sub ->
                            drillTarget = IeDrillTarget(sub.label, false, sub.transactions, sub.amountPaise)
                        },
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
                    context.startActivity(Intent.createChooser(intent, "Open Income & Expense PDF"))
                }
            },
            onDismiss = { pdfViewerItem = null },
        )
    }
}

@Composable
private fun IeCategoryTable(
    rows: List<IncomeExpenseCategoryRow>,
    showSubRows: Boolean,
    accent: Color,
    cardBg: Color,
    borderColor: Color,
    textPrimary: Color,
    textSecondary: Color,
    fmtPlain: (Long) -> String,
    onRowClick: (IncomeExpenseCategoryRow) -> Unit,
    onSubRowClick: (com.hrk.myfinance.domain.IncomeExpenseSubRow) -> Unit,
) {
    Surface(shape = RoundedCornerShape(10.dp), color = cardBg, border = BorderStroke(1.dp, borderColor), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth().background(textSecondary.copy(alpha = 0.08f)).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("CATEGORY / TAG", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = textSecondary, modifier = Modifier.weight(1f))
                Text("TXNS", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = textSecondary, textAlign = TextAlign.End, modifier = Modifier.width(38.dp))
                Text("AMOUNT (₹)", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = textSecondary, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.width(108.dp))
                Text("% SHARE", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = textSecondary, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.width(50.dp))
            }
            HorizontalDivider(color = borderColor)
            if (rows.isEmpty()) {
                Text("No matching transactions.", fontSize = 12.sp, color = textSecondary, modifier = Modifier.padding(12.dp))
            }
            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onRowClick(row) }.padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(row.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(row.count.toString(), fontFamily = JetBrainsMono, fontSize = 11.sp, color = textSecondary, textAlign = TextAlign.End, modifier = Modifier.width(38.dp))
                    Text(fmtPlain(row.amountPaise), fontFamily = JetBrainsMono, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = accent, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.width(108.dp))
                    Text(String.format(Locale.US, "%.1f%%", row.sharePct), fontFamily = JetBrainsMono, fontSize = 10.5.sp, color = textSecondary, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.width(50.dp))
                }
                if (showSubRows && row.subRows.size > 1) {
                    row.subRows.forEach { sub ->
                        Row(
                            modifier = Modifier.fillMaxWidth().background(textSecondary.copy(alpha = 0.03f)).clickable { onSubRowClick(sub) }.padding(start = 20.dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(sub.label, fontSize = 11.sp, color = textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text(sub.count.toString(), fontFamily = JetBrainsMono, fontSize = 10.sp, color = textSecondary, textAlign = TextAlign.End, modifier = Modifier.width(38.dp))
                            Text(fmtPlain(sub.amountPaise), fontFamily = JetBrainsMono, fontSize = 10.5.sp, fontWeight = FontWeight.Medium, color = textPrimary, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.width(108.dp))
                            Text(String.format(Locale.US, "%.1f%%", sub.sharePct), fontFamily = JetBrainsMono, fontSize = 9.5.sp, color = textSecondary, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.width(50.dp))
                        }
                    }
                }
                HorizontalDivider(color = borderColor, thickness = 0.6.dp)
            }
        }
    }
}

@Composable
private fun IeDrillDownView(
    target: IeDrillTarget,
    accounts: List<AccountEntity>,
    fmt: (Long) -> String,
    onBack: () -> Unit,
    screenBg: Color,
    cardBg: Color,
    borderColor: Color,
    textPrimary: Color,
    textSecondary: Color,
    emerald: Color,
    negative: Color,
) {
    val accMap = remember(accounts) { accounts.associateBy { it.id } }
    val accent = if (target.isIncome) emerald else negative
    val expandedSplits = remember { mutableStateMapOf<String, Boolean>() }

    // Group split vouchers so SPLIT (N) renders cleanly matching the Ledger view
    val groupedRows = remember(target.transactions) {
        val buckets = LinkedHashMap<String, MutableList<TransactionEntity>>()
        target.transactions.forEach { t ->
            val code = t.splitGroupCode?.trim()?.ifBlank { null }
                ?: SplitMath.extractSplitInfo(t.memo)?.splitId?.let { "S-$it" }
            val key = if (code != null) "split::${t.accountId}::${t.date.take(10)}::$code" else "single::${t.localId}"
            buckets.getOrPut(key) { mutableListOf() }.add(t)
        }
        buckets.values.toList()
    }

    Column(modifier = Modifier.fillMaxSize().background(screenBg)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(shape = RoundedCornerShape(8.dp), color = cardBg, border = BorderStroke(1.dp, borderColor), modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onBack)) {
                Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = emerald, modifier = Modifier.size(15.dp))
                    Text("Back", fontFamily = PlusJakartaSans, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = emerald)
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(target.title, fontFamily = PlusJakartaSans, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${if (target.isIncome) "Income" else "Expense"} • ${target.transactions.size} entries", fontSize = 11.sp, color = textSecondary)
            }
        }

        LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(groupedRows, key = { it.first().localId }) { grp ->
                val first = grp.first()
                val sumPaise = grp.sumOf { MoneyMath.toPaise(it.amount) }
                val hasSplit = grp.size > 1
                val isExp = expandedSplits[first.localId] == true
                Surface(shape = RoundedCornerShape(10.dp), color = cardBg, border = BorderStroke(1.dp, borderColor), modifier = Modifier.fillMaxWidth().clickable { if (hasSplit) expandedSplits[first.localId] = !isExp }) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(first.payee.ifBlank { first.category }, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val sub = listOf(formatIeDate(first.date), accMap[first.accountId]?.name.orEmpty(), first.tag, SplitMath.cleanMemo(first.memo)).filter { it.isNotBlank() }.joinToString(" • ")
                                Text(sub, fontSize = 10.5.sp, color = textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(fmt(abs(sumPaise)), fontFamily = JetBrainsMono, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = accent)
                                if (hasSplit) {
                                    Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFF6366F1).copy(alpha = 0.14f)) {
                                        Text("SPLIT (${grp.size})", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4338CA), modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                                    }
                                }
                            }
                        }
                        AnimatedVisibility(visible = hasSplit && isExp) {
                            Column(modifier = Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                HorizontalDivider(color = borderColor)
                                grp.forEach { line ->
                                    val lp = MoneyMath.toPaise(line.amount)
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(listOf(line.category, line.tag, SplitMath.cleanMemo(line.memo)).filter { it.isNotBlank() }.joinToString(" • "), fontSize = 10.5.sp, color = textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                        Text(fmt(abs(lp)), fontFamily = JetBrainsMono, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = accent)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Surface(color = cardBg, border = BorderStroke(1.dp, borderColor), shadowElevation = 6.dp, modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${target.transactions.size} Transactions", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = textSecondary)
                Text(fmt(target.totalPaise), fontFamily = JetBrainsMono, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = accent)
            }
        }
    }
}

@Composable
private fun IeKpiCard(label: String, value: String, bg: Color, accent: Color, borderColor: Color, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(10.dp), color = bg, border = BorderStroke(1.dp, borderColor), modifier = modifier) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(label, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = accent)
            Text(value, fontFamily = JetBrainsMono, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = accent, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun IeSectionHeader(title: String, countText: String, bg: Color, accent: Color, borderColor: Color) {
    Surface(shape = RoundedCornerShape(8.dp), color = bg, border = BorderStroke(1.dp, borderColor), modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = accent)
            Text(countText, fontFamily = JetBrainsMono, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = accent)
        }
    }
}

@Composable
private fun DateTriggerPill(label: String, display: String, cardBg: Color, borderColor: Color, textPrimary: Color, textSecondary: Color, emerald: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(8.dp), color = cardBg, border = BorderStroke(1.dp, borderColor), modifier = modifier.clickable(onClick = onClick)) {
        Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text(label, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = textSecondary)
                Text(display, fontFamily = JetBrainsMono, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = textPrimary)
            }
            Icon(Icons.Rounded.CalendarToday, contentDescription = null, tint = emerald, modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
private fun SegmentedPillRow(options: List<String>, selected: String, onSelect: (String) -> Unit, borderColor: Color, emerald: Color, textPrimary: Color) {
    Surface(shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, borderColor), color = Color.Transparent, modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth()) {
            options.forEach { opt ->
                val active = opt == selected
                Box(
                    modifier = Modifier.weight(1f).background(if (active) emerald else Color.Transparent).clickable { onSelect(opt) }.padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(opt, fontSize = 10.5.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, color = if (active) Color.White else textPrimary, maxLines = 1)
                }
            }
        }
    }
}

private fun formatIeDate(iso: String): String {
    val p = iso.take(10).split("-")
    return if (p.size == 3) "${p[2]}/${p[1]}/${p[0]}" else iso
}
