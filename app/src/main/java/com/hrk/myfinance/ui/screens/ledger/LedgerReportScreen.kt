package com.hrk.myfinance.ui.screens.ledger

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hrk.myfinance.AppContainer
import com.hrk.myfinance.data.local.entity.AccountEntity
import com.hrk.myfinance.data.local.entity.SyncStatus
import com.hrk.myfinance.data.local.entity.UnifiedLedgerEntity
import com.hrk.myfinance.domain.LedgerEntryType
import com.hrk.myfinance.domain.LedgerProjection
import com.hrk.myfinance.domain.LedgerViewMode
import com.hrk.myfinance.domain.SplitMath
import com.hrk.myfinance.ui.components.AttachmentViewerSheet
import com.hrk.myfinance.ui.components.TransactionDetailsModel
import com.hrk.myfinance.ui.components.TransactionDetailsSheet
import com.hrk.myfinance.ui.components.ViewerAttachmentItem
import com.hrk.myfinance.ui.components.toViewerItem
import com.hrk.myfinance.ui.screens.accounts.formatCurrency
import com.hrk.myfinance.ui.screens.entry.BankingEntrySheet
import com.hrk.myfinance.ui.screens.entry.EntryTarget
import com.hrk.myfinance.ui.theme.JetBrainsMono
import com.hrk.myfinance.ui.theme.PlusJakartaSans
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private data class LedgerPalette(
    val isDark: Boolean,
    val screenBg: Color,
    val cardBg: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val emerald: Color,
    val negative: Color,
    val pillNeutralBg: Color,
    val chipActiveBg: Color,
    val chipActiveText: Color,
)

@Composable
private fun rememberLedgerPalette(): LedgerPalette {
    val cs = MaterialTheme.colorScheme
    val isDark = cs.background.luminance() < 0.5f
    return remember(isDark, cs) {
        if (isDark) {
            LedgerPalette(
                isDark = true,
                screenBg = cs.background,
                cardBg = cs.surface,
                border = Color(0xFF232F44),
                textPrimary = Color(0xFFF1F5F9),
                textSecondary = Color(0xFF94A3B8),
                emerald = Color(0xFF10B981),
                negative = Color(0xFFF87171),
                pillNeutralBg = Color(0xFF1E293B),
                chipActiveBg = Color(0xFF10B981),
                chipActiveText = Color(0xFF062015),
            )
        } else {
            LedgerPalette(
                isDark = false,
                screenBg = Color(0xFFEDF2F0),
                cardBg = Color.White,
                border = Color(0xFFB8C7C0),
                textPrimary = Color(0xFF020617),
                textSecondary = Color(0xFF334155),
                emerald = Color(0xFF047857),
                negative = Color(0xFFB91C1C),
                pillNeutralBg = Color(0xFFE2ECE8),
                chipActiveBg = Color(0xFF064E3B),
                chipActiveText = Color.White,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerReportScreen(
    container: AppContainer,
    dbName: String,
    isOnline: Boolean,
    modifier: Modifier = Modifier,
    initialLedgerName: String? = null,
    initialSearchQuery: String? = null,
    onConsumedInitialTarget: () -> Unit = {},
) {
    val palette = rememberLedgerPalette()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val ledgers by container.financeRepository.observeUnifiedLedgers(dbName).collectAsState(initial = emptyList())
    val accounts by container.financeRepository.observeAccounts(dbName).collectAsState(initial = emptyList())
    val allDbTxns by container.financeRepository.observeAllTransactions(dbName).collectAsState(initial = emptyList())
    val categories by container.financeRepository.observeCategories(dbName).collectAsState(initial = emptyList())
    val tags by container.financeRepository.observeTags(dbName).collectAsState(initial = emptyList())

    var selectedLedger by remember { mutableStateOf("") }
    var startDate by remember { mutableStateOf(defaultFyStartDate()) }
    var endDate by remember { mutableStateOf(todayIsoDate()) }
    var memberFilter by remember { mutableStateOf("All") }
    var searchQuery by remember { mutableStateOf("") }
    var searchVisible by remember { mutableStateOf(false) }
    var viewMode by remember { mutableStateOf(LedgerViewMode.NET_EXPENSE) }

    var showLedgerPicker by remember { mutableStateOf(false) }
    var showDateRangeDialog by remember { mutableStateOf(false) }
    var showTagMenu by remember { mutableStateOf(false) }
    var pickerSearch by remember { mutableStateOf("") }
    var pickerFilter by remember { mutableStateOf("All") }

    val expandedSplits = remember { mutableStateMapOf<String, Boolean>() }
    var isRefreshing by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var detailsModel by remember { mutableStateOf<TransactionDetailsModel?>(null) }
    var detailsEditAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var entryTarget by remember { mutableStateOf<EntryTarget?>(null) }
    var guardMessage by remember { mutableStateOf<String?>(null) }
    var pdfActionFile by remember { mutableStateOf<File?>(null) }
    var attachmentViewerTarget by remember { mutableStateOf<Pair<String, List<ViewerAttachmentItem>>?>(null) }

    LaunchedEffect(dbName, isOnline) {
        if (isOnline && ledgers.isEmpty()) {
            container.financeRepository.refreshUnifiedLedgers(dbName)
        }
    }

    LaunchedEffect(ledgers) {
        if (selectedLedger.isBlank() && ledgers.isNotEmpty()) {
            selectedLedger = ledgers.first().ledgerName
        }
    }

    LaunchedEffect(initialLedgerName, initialSearchQuery, ledgers) {
        val target = initialLedgerName?.trim().orEmpty()
        if (target.isNotBlank() && ledgers.isNotEmpty()) {
            val matched = ledgers.firstOrNull { it.ledgerName.equals(target, ignoreCase = true) }
                ?: ledgers.firstOrNull { it.ledgerName.contains(target, ignoreCase = true) }
            if (matched != null) {
                selectedLedger = matched.ledgerName
                memberFilter = "All"
                viewMode = LedgerViewMode.NET_EXPENSE
            }
            searchQuery = initialSearchQuery.orEmpty()
            if (searchQuery.isNotBlank()) searchVisible = true
            onConsumedInitialTarget()
        }
    }

    val rawRows by container.financeRepository.observeLedgerRows(dbName, selectedLedger).collectAsState(initial = emptyList())

    LaunchedEffect(dbName, selectedLedger, startDate, endDate, isOnline) {
        if (selectedLedger.isNotBlank() && isOnline) {
            isRefreshing = true
            val res = container.financeRepository.refreshLedgerReport(dbName, selectedLedger, startDate, endDate)
            errorMsg = res.exceptionOrNull()?.message
            isRefreshing = false
        }
    }

    val selectedLedgerMeta = remember(ledgers, selectedLedger) {
        ledgers.firstOrNull { it.ledgerName == selectedLedger }
    }
    val isPayeeLedger = selectedLedgerMeta?.ledgerKind == "Payee"
    val isPartyActive = isPayeeLedger && viewMode == LedgerViewMode.PARTY_LEDGER

    val txnByServerId = remember(allDbTxns) {
        allDbTxns.mapNotNull { t -> t.serverId?.let { it to t } }.toMap()
    }
    val splitCountsByCode = remember(allDbTxns) {
        val counts = mutableMapOf<String, Int>()
        allDbTxns.forEach { t ->
            val sid = SplitMath.extractSplitInfo(t.memo)?.splitId ?: return@forEach
            counts[sid] = (counts[sid] ?: 0) + 1
        }
        counts
    }
    val memberTags = remember(rawRows) {
        val set = sortedSetOf<String>()
        rawRows.forEach { r ->
            r.tag.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { set.add(it) }
        }
        listOf("All") + set.toList()
    }

    val netProjection = remember(rawRows, selectedLedger, isPayeeLedger, memberFilter, searchQuery, txnByServerId, splitCountsByCode) {
        LedgerProjection.projectNetExpense(
            rows = rawRows,
            ledgerName = selectedLedger,
            isPayeeLedger = isPayeeLedger,
            memberFilter = memberFilter,
            searchQuery = searchQuery,
            txnByServerId = txnByServerId,
            splitCountsByCode = splitCountsByCode,
        )
    }
    val displayProjection = remember(netProjection, isPartyActive) {
        if (isPartyActive) LedgerProjection.projectPartyLedger(netProjection) else netProjection
    }

    fun buildEditAction(txId: Long): Pair<AccountEntity?, () -> Unit> {
        val matched = txnByServerId[txId]
        val acc = accounts.firstOrNull { it.id == matched?.accountId }
        return acc to {
            if (matched == null || acc == null) {
                guardMessage = "Pull the source account register first to edit this transaction."
            } else {
                val cat = matched.category.trim()
                val isTransfer = cat.startsWith("[") && cat.endsWith("]")
                val isSelf = isTransfer && cat.drop(1).dropLast(1).trim().equals(acc.name.trim(), ignoreCase = true)
                val isOpening = matched.payee.trim().equals("opening balance", ignoreCase = true)
                if (isTransfer && matched.amount > 0.0 && !isSelf && !isOpening) {
                    guardMessage = "This is an incoming transfer. Edit it from the originating source account."
                } else if (matched.memo.contains("Auto-Sync:")) {
                    guardMessage = "This transaction is locked by an Investment trade."
                } else {
                    val splitId = SplitMath.extractSplitInfo(matched.memo)?.splitId
                    if (splitId != null) {
                        val code = "S-$splitId"
                        val siblings = allDbTxns.filter {
                            it.accountId == acc.id && SplitMath.extractSplitInfo(it.memo)?.splitId == splitId
                        }
                        entryTarget = EntryTarget.EditSplit(acc, code, siblings)
                    } else {
                        entryTarget = EntryTarget.EditSingle(acc, matched)
                    }
                }
            }
        }
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = {
            scope.launch {
                isRefreshing = true
                errorMsg = null
                container.financeRepository.refreshUnifiedLedgers(dbName)
                if (selectedLedger.isNotBlank()) {
                    val res = container.financeRepository.refreshLedgerReport(dbName, selectedLedger, startDate, endDate)
                    errorMsg = res.exceptionOrNull()?.message
                }
                isRefreshing = false
            }
        },
        modifier = modifier
            .fillMaxSize()
            .background(palette.screenBg),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Account Selector Row & PDF Export
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.cardBg,
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showLedgerPicker = true },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = selectedLedger.ifBlank { "Select Ledger" },
                            fontFamily = PlusJakartaSans,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Select ledger",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.cardBg,
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            if (selectedLedger.isBlank()) return@clickable
                            scope.launch {
                                val modeStr = if (isPartyActive) "party_ledger" else "net_expense"
                                val res = container.pdfCacheRepository.fetchOrGetCachedLedgerPdf(
                                    dbName = dbName,
                                    ledgerName = selectedLedger,
                                    startDate = startDate,
                                    endDate = endDate,
                                    memberFilter = memberFilter,
                                    search = searchQuery,
                                    viewMode = modeStr,
                                )
                                res.onSuccess { file -> pdfActionFile = file }
                                    .onFailure { err -> errorMsg = err.message }
                            }
                        },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.PictureAsPdf,
                            contentDescription = "Export Ledger PDF",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }

            if (isPayeeLedger) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LedgerModePill(
                        label = "Net Expense",
                        selected = viewMode == LedgerViewMode.NET_EXPENSE,
                        onClick = { viewMode = LedgerViewMode.NET_EXPENSE },
                        palette = palette,
                    )
                    LedgerModePill(
                        label = "Party Ledger (Bill + Payment)",
                        selected = viewMode == LedgerViewMode.PARTY_LEDGER,
                        onClick = { viewMode = LedgerViewMode.PARTY_LEDGER },
                        palette = palette,
                    )
                }
            }

            // 2. Single-Line Filter Row: Date Range • Tag Dropdown • Search Icon
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = palette.cardBg,
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showDateRangeDialog = true },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarToday,
                            contentDescription = "Date range",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = formatDateRangeLabel(startDate, endDate),
                            fontFamily = PlusJakartaSans,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Box {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.cardBg,
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showTagMenu = true },
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "Tag: $memberFilter",
                                fontFamily = PlusJakartaSans,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Select tag",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showTagMenu,
                        onDismissRequest = { showTagMenu = false },
                    ) {
                        memberTags.forEach { tag ->
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = tag,
                                            fontFamily = PlusJakartaSans,
                                            fontWeight = if (memberFilter == tag) FontWeight.SemiBold else FontWeight.Normal,
                                        )
                                        if (memberFilter == tag) {
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = palette.emerald,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    memberFilter = tag
                                    showTagMenu = false
                                },
                            )
                        }
                    }
                }

                val searchActive = searchVisible || searchQuery.isNotBlank()
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (searchActive) palette.emerald else palette.cardBg,
                    border = BorderStroke(1.dp, if (searchActive) palette.emerald else palette.border),
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            searchVisible = !searchVisible
                            if (!searchVisible) searchQuery = ""
                        },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search ledger",
                            tint = if (searchActive) Color.White else palette.textPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            // 3. Slim 3-Column Summary Strip
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = palette.cardBg,
                border = BorderStroke(1.dp, palette.border),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SummaryMetricCell(
                        label = "Debits",
                        value = formatCurrency("₹", displayProjection.totalDebit),
                        valueColor = palette.textPrimary,
                        palette = palette,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(palette.border),
                    )
                    SummaryMetricCell(
                        label = "Credits",
                        value = formatCurrency("₹", displayProjection.totalCredit),
                        valueColor = palette.textPrimary,
                        palette = palette,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(palette.border),
                    )
                    SummaryMetricCell(
                        label = "Closing",
                        value = LedgerProjection.formatDrCrBalance("₹", displayProjection.closingBalance),
                        valueColor = if (displayProjection.closingBalance >= -0.005) palette.emerald else palette.textPrimary,
                        palette = palette,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (!errorMsg.isNullOrBlank()) {
                Text(
                    text = errorMsg.orEmpty(),
                    color = palette.negative,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                )
            }

            // 4. Minimalistic Transaction Rows + Floating Search Pill Overlay
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = if (searchVisible) 56.dp else 4.dp,
                        bottom = 24.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(displayProjection.lines, key = { it.key }) { row ->
                        val splitExpanded = row.splitId != null && (expandedSplits[row.splitId] == true)
                        val siblings = remember(row.splitId, allDbTxns) {
                            if (row.splitId == null) emptyList()
                            else allDbTxns.filter { SplitMath.extractSplitInfo(it.memo)?.splitId == row.splitId }
                        }
                        val matchedTxn = txnByServerId[row.txId]
                        val rowAtts = remember(matchedTxn?.attachmentsJson, siblings) {
                            if (row.splitId != null && siblings.isNotEmpty()) {
                                siblings.flatMap { container.receiptRepository.parseAttachments(it.attachmentsJson) }
                                    .distinctBy { it.clientUuid ?: it.filename ?: it.originalName }
                            } else {
                                container.receiptRepository.parseAttachments(matchedTxn?.attachmentsJson)
                            }
                        }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.cardBg,
                        border = BorderStroke(1.dp, palette.border),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                scope.launch {
                                    val matched = txnByServerId[row.txId]
                                    val (acc, editFn) = buildEditAction(row.txId)
                                    val subItems = if (row.splitId != null) {
                                        allDbTxns.filter { SplitMath.extractSplitInfo(it.memo)?.splitId == row.splitId }
                                    } else emptyList()
                                    val lookupIds = (listOfNotNull(matched?.serverId ?: row.txId) + subItems.mapNotNull { it.serverId }).distinct()
                                    val recLines = container.financeRepository.getReconcileLinesForTransactions(dbName, lookupIds)
                                    val signedAmt = if (row.credit > 0 && row.debit == 0.0) -row.credit else row.debit

                                    detailsEditAction = editFn
                                    detailsModel = TransactionDetailsModel(
                                        serverId = row.txId,
                                        accountName = acc?.name ?: selectedLedger,
                                        date = row.txDate,
                                        payee = row.particulars,
                                        category = row.category.ifBlank { row.vchLabel },
                                        tag = row.tag,
                                        memo = matched?.memo ?: row.memo,
                                        parentMemo = matched?.parentMemo,
                                        amount = signedAmt,
                                        currencySymbol = acc?.currencySymbol ?: "₹",
                                        runningBalance = row.displayBalance,
                                        splitId = row.splitId,
                                        subTxns = subItems,
                                        isReconciled = row.isReconciled || matched?.isReconciled == true || recLines.isNotEmpty(),
                                        bankRefNo = row.bankRefNo ?: matched?.bankRefNo,
                                        bankNarration = matched?.bankNarration,
                                        bankValueDate = matched?.bankValueDate,
                                        reconciledAt = row.reconciledAt ?: matched?.reconciledAt,
                                        reconcileLines = recLines,
                                        syncStatus = matched?.syncStatus ?: SyncStatus.SYNCED,
                                        syncError = matched?.syncError,
                                        attachments = container.receiptRepository.parseAttachments(matched?.attachmentsJson),
                                    )
                                }
                            },
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = row.particulars,
                                            fontFamily = PlusJakartaSans,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = palette.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (row.isReconciled) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = "Reconciled",
                                                tint = palette.emerald,
                                                modifier = Modifier.size(13.dp),
                                            )
                                        }
                                        if (rowAtts.isNotEmpty()) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = Color(0xFFD1FAE5),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .clickable {
                                                        attachmentViewerTarget = row.particulars to
                                                            rowAtts.map { it.toViewerItem(container, dbName) }
                                                    },
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.AttachFile,
                                                        contentDescription = "${rowAtts.size} attachments",
                                                        tint = Color(0xFF065F46),
                                                        modifier = Modifier.size(11.dp),
                                                    )
                                                    Text(
                                                        text = rowAtts.size.toString(),
                                                        fontFamily = JetBrainsMono,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFF065F46),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Text(
                                        text = "${row.txDate} • ${row.vchLabel}${row.subLabel.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()}",
                                        fontFamily = PlusJakartaSans,
                                        fontSize = 11.sp,
                                        color = palette.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (row.memo.isNotBlank()) {
                                        Text(
                                            text = row.memo,
                                            fontFamily = PlusJakartaSans,
                                            fontSize = 11.sp,
                                            color = palette.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(horizontalAlignment = Alignment.End) {
                                        val isCr = row.credit > 0.0 && row.debit == 0.0
                                        val amt = if (isCr) row.credit else row.debit
                                        Text(
                                            text = "${if (isCr) "Cr " else "Dr "}${formatCurrency("₹", amt)}",
                                            fontFamily = JetBrainsMono,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isCr) palette.textPrimary else palette.emerald,
                                        )
                                        Text(
                                            text = LedgerProjection.formatDrCrBalance("₹", row.displayBalance),
                                            fontFamily = JetBrainsMono,
                                            fontSize = 10.5.sp,
                                            color = palette.textSecondary,
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    IconButton(
                                        onClick = { buildEditAction(row.txId).second.invoke() },
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Edit,
                                            contentDescription = "Edit",
                                            tint = palette.textSecondary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }

                            if (row.entryType == LedgerEntryType.SPLIT && row.splitId != null) {
                                Row(
                                    modifier = Modifier
                                        .padding(top = 6.dp)
                                        .clickable { expandedSplits[row.splitId] = !splitExpanded },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Surface(
                                        color = palette.pillNeutralBg,
                                        contentColor = palette.textPrimary,
                                        shape = RoundedCornerShape(6.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                text = row.vchLabel,
                                                fontFamily = PlusJakartaSans,
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            Icon(
                                                imageVector = if (splitExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                    }
                                }
                                if (splitExpanded && siblings.isNotEmpty()) {
                                    HorizontalDivider(
                                        color = palette.border,
                                        modifier = Modifier.padding(vertical = 6.dp),
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        siblings.forEach { sub ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Text(
                                                    text = "${sub.category} — ${SplitMath.cleanMemo(sub.memo)}",
                                                    fontFamily = PlusJakartaSans,
                                                    fontSize = 11.5.sp,
                                                    color = palette.textSecondary,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(end = 8.dp),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = formatCurrency("₹", sub.amount),
                                                    fontFamily = JetBrainsMono,
                                                    fontSize = 11.5.sp,
                                                    color = palette.textPrimary,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                }

                if (searchVisible) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = palette.cardBg,
                        border = BorderStroke(1.dp, palette.border),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = palette.textSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                            Box(modifier = Modifier.weight(1f)) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "Filter particulars, category, memo...",
                                        fontFamily = PlusJakartaSans,
                                        fontSize = 12.5.sp,
                                        color = palette.textSecondary,
                                        maxLines = 1,
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = PlusJakartaSans,
                                        fontSize = 12.5.sp,
                                        color = palette.textPrimary,
                                    ),
                                    cursorBrush = SolidColor(palette.emerald),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close search",
                                tint = palette.textSecondary,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable {
                                        searchQuery = ""
                                        searchVisible = false
                                    },
                            )
                        }
                    }
                }
            }
        }
    }

    attachmentViewerTarget?.let { (title, items) ->
        AttachmentViewerSheet(
            title = "Attachments • $title",
            items = items,
            dbName = dbName,
            isOnline = isOnline,
            container = container,
            imageLoader = container.imageLoader,
            onOpenLocalFile = { file, mime ->
                container.receiptRepository.openFileSafely(file, mime)
            },
            onDismiss = { attachmentViewerTarget = null },
        )
    }

    if (showDateRangeDialog) {
        var tempStart by remember(startDate) { mutableStateOf(startDate) }
        var tempEnd by remember(endDate) { mutableStateOf(endDate) }
        AlertDialog(
            onDismissRequest = { showDateRangeDialog = false },
            title = {
                Text(
                    text = "Select Date Range",
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = tempStart,
                        onValueChange = { tempStart = it },
                        label = { Text("From (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = tempEnd,
                        onValueChange = { tempEnd = it },
                        label = { Text("To (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            tempStart = defaultFyStartDate()
                            tempEnd = todayIsoDate()
                        }) { Text("Current FY") }
                        TextButton(onClick = {
                            tempStart = monthStartIsoDate()
                            tempEnd = todayIsoDate()
                        }) { Text("This Month") }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    startDate = tempStart.trim()
                    endDate = tempEnd.trim()
                    showDateRangeDialog = false
                }) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showDateRangeDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showLedgerPicker) {
        LedgerPickerSheet(
            ledgers = ledgers,
            search = pickerSearch,
            filter = pickerFilter,
            onSearchChange = { pickerSearch = it },
            onFilterChange = { pickerFilter = it },
            onSelect = { name ->
                selectedLedger = name
                memberFilter = "All"
                viewMode = LedgerViewMode.NET_EXPENSE
                showLedgerPicker = false
            },
            onDismiss = { showLedgerPicker = false },
        )
    }

    detailsModel?.let { model ->
        TransactionDetailsSheet(
            model = model,
            onDismiss = { detailsModel = null },
            onEdit = detailsEditAction,
            imageLoader = container.imageLoader,
            baseUrl = container.activeBaseUrlRef.get(),
            onOpenLocalFile = { file, mime ->
                container.receiptRepository.openFileSafely(file, mime)
            },
        )
    }

    guardMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { guardMessage = null },
            title = { Text("Cannot Edit Here") },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { guardMessage = null }) { Text("OK") } },
        )
    }

    pdfActionFile?.let { file ->
        AlertDialog(
            onDismissRequest = { pdfActionFile = null },
            title = { Text("Ledger PDF Ready") },
            text = { Text(file.name) },
            confirmButton = {
                TextButton(
                    onClick = {
                        context.startActivity(container.pdfCacheRepository.openPdf(file))
                        pdfActionFile = null
                    },
                ) { Text("Open") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        context.startActivity(container.pdfCacheRepository.sharePdf(file, "Share Ledger PDF"))
                        pdfActionFile = null
                    },
                ) { Text("Share") }
            },
        )
    }

    entryTarget?.let { target ->
        BankingEntrySheet(
            container = container,
            dbName = dbName,
            target = target,
            accounts = accounts,
            activeTransactions = allDbTxns.filter { it.accountId == (target as? EntryTarget.EditSingle)?.account?.id || it.accountId == (target as? EntryTarget.EditSplit)?.account?.id },
            allDbTransactions = allDbTxns,
            categories = categories,
            tags = tags,
            onDismiss = {
                entryTarget = null
                if (isOnline && selectedLedger.isNotBlank()) {
                    scope.launch {
                        container.financeRepository.refreshLedgerReport(dbName, selectedLedger, startDate, endDate)
                    }
                }
            },
        )
    }
}

@Composable
private fun LedgerModePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    palette: LedgerPalette,
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (selected) palette.chipActiveBg else palette.cardBg,
        border = if (selected) null else BorderStroke(1.dp, palette.border),
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            fontFamily = PlusJakartaSans,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) palette.chipActiveText else palette.textPrimary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun SummaryMetricCell(
    label: String,
    value: String,
    valueColor: Color,
    palette: LedgerPalette,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            fontFamily = PlusJakartaSans,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            color = palette.textSecondary,
        )
        Text(
            text = value,
            fontFamily = JetBrainsMono,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LedgerPickerSheet(
    ledgers: List<UnifiedLedgerEntity>,
    search: String,
    filter: String,
    onSearchChange: (String) -> Unit,
    onFilterChange: (String) -> Unit,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val filtered = remember(ledgers, search, filter) {
        val q = search.trim().lowercase(Locale.ROOT)
        ledgers.filter { item ->
            val kindOk = when (filter) {
                "Accounts" -> item.ledgerKind == "Account"
                "Payees" -> item.ledgerKind == "Payee"
                else -> true
            }
            kindOk && (q.isEmpty() || item.ledgerName.lowercase(Locale.ROOT).contains(q))
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Select Ledger", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = search,
                onValueChange = onSearchChange,
                placeholder = { Text("Search account or payee...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "Accounts", "Payees").forEach { chip ->
                    FilterChip(
                        selected = filter == chip,
                        onClick = { onFilterChange(chip) },
                        label = { Text(chip) },
                    )
                }
            }
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(filtered, key = { "${it.ledgerKind}:${it.ledgerName}" }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(item.ledgerName) }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(item.ledgerName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            item.ledgerKind,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}

private fun formatDateRangeLabel(startIso: String, endIso: String): String {
    return try {
        val inFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val start = inFmt.parse(startIso) ?: return "$startIso – $endIso"
        val end = inFmt.parse(endIso) ?: return "$startIso – $endIso"
        val startCal = Calendar.getInstance().apply { time = start }
        val endCal = Calendar.getInstance().apply { time = end }
        val sameYear = startCal.get(Calendar.YEAR) == endCal.get(Calendar.YEAR)
        val outShort = SimpleDateFormat("dd MMM", Locale.US)
        val outFull = SimpleDateFormat("dd MMM yyyy", Locale.US)
        if (sameYear) {
            "${outShort.format(start)} – ${outFull.format(end)}"
        } else {
            "${outFull.format(start)} – ${outFull.format(end)}"
        }
    } catch (_: Exception) {
        "$startIso – $endIso"
    }
}

private fun defaultFyStartDate(): String {
    val cal = Calendar.getInstance()
    val year = if (cal.get(Calendar.MONTH) >= Calendar.APRIL) cal.get(Calendar.YEAR) else cal.get(Calendar.YEAR) - 1
    return "$year-04-01"
}

private fun monthStartIsoDate(): String {
    val cal = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1) }
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
}

private fun todayIsoDate(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
