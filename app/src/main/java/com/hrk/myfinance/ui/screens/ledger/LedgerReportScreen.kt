package com.hrk.myfinance.ui.screens.ledger

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hrk.myfinance.AppContainer
import com.hrk.myfinance.data.local.entity.AccountEntity
import com.hrk.myfinance.data.local.entity.SyncStatus
import com.hrk.myfinance.data.local.entity.TransactionEntity
import com.hrk.myfinance.data.local.entity.UnifiedLedgerEntity
import com.hrk.myfinance.domain.LedgerEntryType
import com.hrk.myfinance.domain.LedgerProjection
import com.hrk.myfinance.domain.LedgerViewMode
import com.hrk.myfinance.domain.MoneyMath
import com.hrk.myfinance.domain.SplitMath
import com.hrk.myfinance.ui.components.TransactionDetailsModel
import com.hrk.myfinance.ui.components.TransactionDetailsSheet
import com.hrk.myfinance.ui.screens.accounts.formatCurrency
import com.hrk.myfinance.ui.screens.entry.BankingEntrySheet
import com.hrk.myfinance.ui.screens.entry.EntryTarget
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerReportScreen(
    container: AppContainer,
    dbName: String,
    isOnline: Boolean,
    modifier: Modifier = Modifier,
) {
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
    var viewMode by remember { mutableStateOf(LedgerViewMode.NET_EXPENSE) }

    var showLedgerPicker by remember { mutableStateOf(false) }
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
        modifier = modifier.fillMaxSize(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top controls: Ledger selector + PDF button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { showLedgerPicker = true },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = selectedLedger.ifBlank { "Select Ledger (F1)" },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = {
                        if (selectedLedger.isBlank()) return@IconButton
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
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Ledger PDF")
                }
            }

            if (isPayeeLedger) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = viewMode == LedgerViewMode.NET_EXPENSE,
                        onClick = { viewMode = LedgerViewMode.NET_EXPENSE },
                        label = { Text("Net Expense") },
                    )
                    FilterChip(
                        selected = viewMode == LedgerViewMode.PARTY_LEDGER,
                        onClick = { viewMode = LedgerViewMode.PARTY_LEDGER },
                        label = { Text("Party Ledger (Bill + Payment)") },
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = startDate,
                    onValueChange = { startDate = it },
                    label = { Text("From") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = endDate,
                    onValueChange = { endDate = it },
                    label = { Text("To") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Filter particulars, category, memo...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            )

            if (memberTags.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    memberTags.forEach { tag ->
                        FilterChip(
                            selected = memberFilter == tag,
                            onClick = { memberFilter = tag },
                            label = { Text(tag) },
                        )
                    }
                }
            }

            // Summary KPI Strip
            Surface(
                tonalElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                shape = MaterialTheme.shapes.medium,
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text("Debits", style = MaterialTheme.typography.labelSmall)
                        Text(
                            formatCurrency("₹", displayProjection.totalDebit),
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Column {
                        Text("Credits", style = MaterialTheme.typography.labelSmall)
                        Text(
                            formatCurrency("₹", displayProjection.totalCredit),
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Closing", style = MaterialTheme.typography.labelSmall)
                        Text(
                            LedgerProjection.formatDrCrBalance("₹", displayProjection.closingBalance),
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            if (!errorMsg.isNullOrBlank()) {
                Text(
                    text = errorMsg.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                )
            }

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(displayProjection.lines, key = { it.key }) { row ->
                    val splitExpanded = row.splitId != null && (expandedSplits[row.splitId] == true)
                    val siblings = remember(row.splitId, allDbTxns) {
                        if (row.splitId == null) emptyList()
                        else allDbTxns.filter { SplitMath.extractSplitInfo(it.memo)?.splitId == row.splitId }
                    }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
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
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top,
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = row.particulars,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (row.isReconciled) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = "Reconciled",
                                                tint = Color(0xFF059669),
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${row.txDate} • ${row.vchLabel}${row.subLabel.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (row.memo.isNotBlank()) {
                                        Text(
                                            text = row.memo,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                            style = MaterialTheme.typography.titleSmall,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isCr) Color(0xFFB91C1C) else Color(0xFF047857),
                                        )
                                        Text(
                                            text = LedgerProjection.formatDrCrBalance("₹", row.displayBalance),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(onClick = { buildEditAction(row.txId).second.invoke() }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit", modifier = Modifier.size(18.dp))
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
                                        color = Color(0xFFF3E8FF),
                                        contentColor = Color(0xFF6B21A8),
                                        shape = MaterialTheme.shapes.small,
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(row.vchLabel, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                            Icon(
                                                imageVector = if (splitExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                    }
                                }
                                if (splitExpanded && siblings.isNotEmpty()) {
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        siblings.forEach { sub ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Text(
                                                    text = "${sub.category} — ${SplitMath.cleanMemo(sub.memo)}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = formatCurrency("₹", sub.amount),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontFamily = FontFamily.Monospace,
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
        }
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
                context.startActivity(container.receiptRepository.openFileIntent(file, mime))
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

private fun defaultFyStartDate(): String {
    val cal = Calendar.getInstance()
    val year = if (cal.get(Calendar.MONTH) >= Calendar.APRIL) cal.get(Calendar.YEAR) else cal.get(Calendar.YEAR) - 1
    return "$year-04-01"
}

private fun todayIsoDate(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
