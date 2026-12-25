package com.hrk.myfinance.ui.screens.register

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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import com.hrk.myfinance.domain.MoneyMath
import com.hrk.myfinance.domain.SplitMath
import com.hrk.myfinance.ui.components.TransactionDetailsModel
import com.hrk.myfinance.ui.components.TransactionDetailsSheet
import com.hrk.myfinance.ui.screens.accounts.formatCurrency
import com.hrk.myfinance.ui.screens.entry.BankingEntrySheet
import com.hrk.myfinance.ui.screens.entry.EntryTarget
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

enum class RegisterFilterChip(val label: String) {
    ALL("All"),
    INCOME("Income"),
    EXPENSE("Expense"),
    TRANSFERS("Transfers"),
    UNCATEGORIZED("Uncategorized"),
}

data class RegisterRowItem(
    val key: String,
    val isGroup: Boolean,
    val splitGroupCode: String?,
    val date: String,
    val payee: String,
    val category: String,
    val tag: String,
    val memo: String,
    val parentMemo: String?,
    val amount: Double,
    val runningBalance: Double,
    val isReconciled: Boolean,
    val syncStatus: String,
    val syncError: String?,
    val singleTxn: TransactionEntity?,
    val subTxns: List<TransactionEntity>,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BankingRegisterScreen(
    container: AppContainer,
    dbName: String,
    accountId: Long,
    isOnline: Boolean,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accounts by container.financeRepository.observeAccounts(dbName).collectAsState(initial = emptyList())
    val account: AccountEntity? = remember(accounts, accountId) { accounts.firstOrNull { it.id == accountId } }
    val rawTxns by container.financeRepository.observeAccountTransactions(dbName, accountId).collectAsState(initial = emptyList())
    val allDbTxns by container.financeRepository.observeAllTransactions(dbName).collectAsState(initial = emptyList())
    val categories by container.financeRepository.observeCategories(dbName).collectAsState(initial = emptyList())
    val tags by container.financeRepository.observeTags(dbName).collectAsState(initial = emptyList())
    val pendingDeltas by container.financeRepository.observeAccountPendingDeltas(dbName).collectAsState(initial = emptyMap())

    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(RegisterFilterChip.ALL) }
    val expandedSplits = remember { mutableStateMapOf<String, Boolean>() }
    var isRefreshing by remember { mutableStateOf(false) }
    var refreshError by remember { mutableStateOf<String?>(null) }
    var detailsModel by remember { mutableStateOf<TransactionDetailsModel?>(null) }
    var detailsEditAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var detailsLocalTxnId by remember { mutableStateOf<String?>(null) }
    var detailsSplitCode by remember { mutableStateOf<String?>(null) }
    var entryTarget by remember { mutableStateOf<EntryTarget?>(null) }
    var guardMessage by remember { mutableStateOf<String?>(null) }
    var pdfActionFile by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(dbName, accountId, isOnline) {
        if (isOnline && rawTxns.isEmpty()) {
            isRefreshing = true
            val res = container.financeRepository.refreshAccountTransactions(dbName, accountId)
            refreshError = res.exceptionOrNull()?.message
            isRefreshing = false
        }
    }

    val groupedNewestFirst = remember(rawTxns) {
        buildGroupedRegisterRows(rawTxns).reversed()
    }

    val filteredRows = remember(groupedNewestFirst, searchQuery, activeFilter) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        groupedNewestFirst.filter { row ->
            val matchesSearch = q.isEmpty() ||
                row.payee.lowercase(Locale.ROOT).contains(q) ||
                row.category.lowercase(Locale.ROOT).contains(q) ||
                row.memo.lowercase(Locale.ROOT).contains(q) ||
                row.tag.lowercase(Locale.ROOT).contains(q) ||
                row.subTxns.any {
                    it.category.lowercase(Locale.ROOT).contains(q) ||
                        it.memo.lowercase(Locale.ROOT).contains(q)
                }
            if (!matchesSearch) return@filter false

            val cat = row.category.trim()
            val isTransfer = cat.startsWith("[") && cat.endsWith("]")
            when (activeFilter) {
                RegisterFilterChip.ALL -> true
                RegisterFilterChip.INCOME -> row.amount > 0.0 && !isTransfer
                RegisterFilterChip.EXPENSE -> row.amount < 0.0 && !isTransfer
                RegisterFilterChip.TRANSFERS -> isTransfer
                RegisterFilterChip.UNCATEGORIZED -> {
                    val low = cat.lowercase(Locale.ROOT)
                    low.isEmpty() || low == "uncategorized" || low == "- split entries -"
                }
            }
        }
    }

    val currencySym = account?.currencySymbol ?: "₹"
    val effectiveBal = remember(account, pendingDeltas) {
        val serverBal = account?.balance ?: 0.0
        val delta = pendingDeltas[accountId]?.netDelta ?: 0.0
        MoneyMath.addAmounts(serverBal, delta)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = account?.name ?: "Account #$accountId",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Bal: ${formatCurrency(currencySym, effectiveBal)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = if (effectiveBal < -0.005) Color(0xFFB91C1C) else Color(0xFF047857),
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            scope.launch {
                                val res = container.pdfCacheRepository.fetchOrGetCachedRegisterPdf(
                                    dbName = dbName,
                                    accountId = accountId,
                                    accountName = account?.name ?: "Account_$accountId",
                                    startDate = null,
                                    endDate = null,
                                    search = searchQuery.takeIf { it.isNotBlank() },
                                    bw = true,
                                )
                                res.onSuccess { file -> pdfActionFile = file }
                                    .onFailure { err -> refreshError = err.message }
                            }
                        },
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Register PDF")
                    }
                },
            )
        },
        floatingActionButton = {
            if (account != null) {
                FloatingActionButton(
                    onClick = {
                        entryTarget = EntryTarget.NewSingle(account)
                    },
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "New Transaction")
                }
            }
        },
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                scope.launch {
                    isRefreshing = true
                    refreshError = null
                    val res = container.financeRepository.refreshAccountTransactions(dbName, accountId)
                    refreshError = res.exceptionOrNull()?.message
                    isRefreshing = false
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search payee, category, memo, tag...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RegisterFilterChip.entries.forEach { chip ->
                        FilterChip(
                            selected = activeFilter == chip,
                            onClick = { activeFilter = chip },
                            label = { Text(chip.label) },
                        )
                    }
                }

                if (!refreshError.isNullOrBlank()) {
                    Text(
                        text = refreshError.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }

                if (filteredRows.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("No transactions match.", style = MaterialTheme.typography.bodyMedium)
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(filteredRows, key = { it.key }) { item ->
                            val isExpanded = item.splitGroupCode != null && (expandedSplits[item.splitGroupCode] == true)
                            RegisterTransactionCard(
                                item = item,
                                currencySymbol = currencySym,
                                isExpanded = isExpanded,
                                onToggleSplit = {
                                    item.splitGroupCode?.let { code ->
                                        expandedSplits[code] = !(expandedSplits[code] ?: false)
                                    }
                                },
                                onCardTap = {
                                    scope.launch {
                                        val serverIds = if (item.isGroup) {
                                            item.subTxns.mapNotNull { it.serverId }
                                        } else {
                                            listOfNotNull(item.singleTxn?.serverId)
                                        }
                                        val recLines = container.financeRepository.getReconcileLinesForTransactions(dbName, serverIds)
                                        val firstSub = item.subTxns.firstOrNull()
                                        val src = item.singleTxn ?: firstSub
                                        val distinctRefs = (
                                            listOfNotNull(src?.bankRefNo) +
                                                item.subTxns.mapNotNull { it.bankRefNo } +
                                                recLines.mapNotNull { it.bankRefNo }
                                            ).map { it.trim() }.filter { it.isNotEmpty() }.distinct()

                                        detailsEditAction = {
                                            val acc = account
                                            if (acc != null) {
                                                val guard = checkEditGuard(item, acc)
                                                if (guard != null) {
                                                    guardMessage = guard
                                                } else if (item.isGroup && item.splitGroupCode != null) {
                                                    entryTarget = EntryTarget.EditSplit(acc, item.splitGroupCode, item.subTxns)
                                                } else if (item.singleTxn != null) {
                                                    entryTarget = EntryTarget.EditSingle(acc, item.singleTxn)
                                                }
                                            }
                                        }
                                        val parsedAtts = container.receiptRepository.parseAttachments(src?.attachmentsJson)
                                        detailsLocalTxnId = src?.localId
                                        detailsSplitCode = item.splitGroupCode
                                        detailsModel = TransactionDetailsModel(
                                            serverId = src?.serverId,
                                            accountName = account?.name ?: "Account #$accountId",
                                            date = item.date,
                                            payee = item.payee,
                                            category = item.category,
                                            tag = item.tag,
                                            memo = item.memo,
                                            parentMemo = item.parentMemo,
                                            amount = item.amount,
                                            currencySymbol = currencySym,
                                            runningBalance = item.runningBalance,
                                            splitId = item.splitGroupCode?.removePrefix("S-"),
                                            subTxns = item.subTxns,
                                            isReconciled = item.isReconciled || distinctRefs.isNotEmpty() || recLines.isNotEmpty(),
                                            bankRefNo = distinctRefs.joinToString(", ").ifBlank { null },
                                            bankNarration = src?.bankNarration ?: item.subTxns.firstNotNullOfOrNull { it.bankNarration },
                                            bankValueDate = src?.bankValueDate ?: item.subTxns.firstNotNullOfOrNull { it.bankValueDate },
                                            reconciledAt = src?.reconciledAt ?: item.subTxns.firstNotNullOfOrNull { it.reconciledAt },
                                            reconcileLines = recLines,
                                            syncStatus = item.syncStatus,
                                            syncError = item.syncError,
                                            attachments = parsedAtts,
                                        )
                                    }
                                },
                                onEditTap = {
                                    val acc = account ?: return@RegisterTransactionCard
                                    val guard = checkEditGuard(item, acc)
                                    if (guard != null) {
                                        guardMessage = guard
                                    } else if (item.isGroup && item.splitGroupCode != null) {
                                        entryTarget = EntryTarget.EditSplit(acc, item.splitGroupCode, item.subTxns)
                                    } else if (item.singleTxn != null) {
                                        entryTarget = EntryTarget.EditSingle(acc, item.singleTxn)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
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
            onAttachReceipt = detailsLocalTxnId?.let { localId ->
                { uri ->
                    scope.launch {
                        container.receiptRepository.stageUri(dbName, uri).onSuccess { staged ->
                            container.receiptRepository.enqueueReceiptForTransaction(
                                dbName = dbName,
                                localTransactionId = localId,
                                accountId = accountId,
                                splitGroupCode = detailsSplitCode,
                                staged = staged,
                            )
                            com.hrk.myfinance.sync.SyncScheduler.enqueueSync(context)
                            detailsModel = null
                        }
                    }
                }
            },
        )
    }

    pdfActionFile?.let { file ->
        AlertDialog(
            onDismissRequest = { pdfActionFile = null },
            title = { Text("Register PDF Ready") },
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
                        context.startActivity(container.pdfCacheRepository.sharePdf(file, "Share Register PDF"))
                        pdfActionFile = null
                    },
                ) { Text("Share") }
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

    entryTarget?.let { target ->
        BankingEntrySheet(
            container = container,
            dbName = dbName,
            target = target,
            accounts = accounts,
            activeTransactions = rawTxns,
            allDbTransactions = allDbTxns,
            categories = categories,
            tags = tags,
            onDismiss = { entryTarget = null },
        )
    }
}

@Composable
private fun RegisterTransactionCard(
    item: RegisterRowItem,
    currencySymbol: String,
    isExpanded: Boolean,
    onToggleSplit: () -> Unit,
    onCardTap: () -> Unit,
    onEditTap: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCardTap),
        shape = MaterialTheme.shapes.medium,
        tonalElevation = 1.dp,
        shadowElevation = 1.dp,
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
                            text = item.payee.ifBlank { item.category.ifBlank { "Transaction" } },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (item.isReconciled) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Reconciled",
                                tint = Color(0xFF059669),
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        if (item.syncStatus != SyncStatus.SYNCED) {
                            SyncBadge(item.syncStatus)
                        }
                    }

                    Text(
                        text = "${item.date} • ${item.category.ifBlank { "Uncategorized" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (item.memo.isNotBlank() || item.tag.isNotBlank()) {
                        Text(
                            text = listOfNotNull(
                                item.tag.takeIf { it.isNotBlank() },
                                item.memo.takeIf { it.isNotBlank() },
                            ).joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = formatCurrency(currencySymbol, item.amount),
                            style = MaterialTheme.typography.titleSmall,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = if (item.amount >= 0) Color(0xFF047857) else Color(0xFFB91C1C),
                        )
                        Text(
                            text = "Bal ${formatCurrency(currencySymbol, item.runningBalance)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onEditTap) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit Transaction",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (item.isGroup && item.splitGroupCode != null) {
                Row(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .clickable(onClick = onToggleSplit),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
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
                            Text(
                                text = "SPLIT (${item.subTxns.size})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Icon(
                                imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (isExpanded) "Collapse split" else "Expand split",
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }

                if (isExpanded) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        item.subTxns.forEach { sub ->
                            val cleanMemo = SplitMath.cleanMemo(sub.memo)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = listOfNotNull(
                                        sub.category.takeIf { it.isNotBlank() },
                                        cleanMemo.takeIf { it.isNotBlank() },
                                    ).joinToString(" — "),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = formatCurrency(currencySymbol, sub.amount),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncBadge(status: String) {
    val (bg, fg) = when (status) {
        SyncStatus.FAILED, SyncStatus.NEEDS_VERIFY -> Color(0xFFFEE2E2) to Color(0xFF991B1B)
        SyncStatus.NEEDS_AUTH -> Color(0xFFFEF3C7) to Color(0xFF92400E)
        else -> Color(0xFFDBEAFE) to Color(0xFF1E40AF)
    }
    Surface(color = bg, contentColor = fg, shape = MaterialTheme.shapes.small) {
        Text(
            text = status,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
        )
    }
}

private fun checkEditGuard(item: RegisterRowItem, account: AccountEntity): String? {
    val cat = item.category.trim()
    val isTransfer = cat.startsWith("[") && cat.endsWith("]")
    val isSelf = isTransfer && cat.substring(1, cat.length - 1).trim().equals(account.name.trim(), ignoreCase = true)
    val isOpening = item.payee.trim().equals("opening balance", ignoreCase = true)
    if (isTransfer && item.amount > 0.0 && !isSelf && !isOpening) {
        return "This is an incoming transfer. Please edit or delete it from the originating source account."
    }
    val memoToCheck = if (item.isGroup) item.subTxns.joinToString(" ") { it.memo } else item.memo
    if (memoToCheck.contains("Auto-Sync:")) {
        return "This transaction is locked by an Investment trade."
    }
    return null
}

internal fun buildGroupedRegisterRows(chronologicalTxns: List<TransactionEntity>): List<RegisterRowItem> {
    if (chronologicalTxns.isEmpty()) return emptyList()
    var runningPaise = 0L
    val withBal = chronologicalTxns.map { t ->
        runningPaise += MoneyMath.toPaise(t.amount)
        t to MoneyMath.fromPaise(runningPaise)
    }

    val splitMap = LinkedHashMap<String, MutableList<Pair<TransactionEntity, Double>>>()
    val lastIdx = mutableMapOf<String, Int>()
    withBal.forEachIndexed { idx, pair ->
        val info = SplitMath.extractSplitInfo(pair.first.memo)
        if (info != null) {
            val code = "S-${info.splitId}"
            splitMap.getOrPut(code) { mutableListOf() }.add(pair)
            lastIdx[code] = idx
        }
    }

    val result = mutableListOf<RegisterRowItem>()
    withBal.forEachIndexed { idx, (t, bal) ->
        val info = SplitMath.extractSplitInfo(t.memo)
        if (info != null) {
            val code = "S-${info.splitId}"
            if (lastIdx[code] == idx) {
                val members = splitMap[code].orEmpty().map { it.first }
                val sumAmt = MoneyMath.sumAmounts(members.map { it.amount })
                val cats = members.map { it.category }.filter { it.isNotBlank() }.distinct()
                val tags = members.map { it.tag }.filter { it.isNotBlank() }.distinct()
                val pMemo = members.firstNotNullOfOrNull { it.parentMemo?.takeIf { pm -> pm.isNotBlank() } }
                    ?: info.groupMemo.takeIf { it.isNotBlank() }
                val subMemos = members.map { SplitMath.cleanMemo(it.memo) }.filter { it.isNotBlank() }.distinct()
                val aggStatus = members.firstOrNull { it.syncStatus != SyncStatus.SYNCED }?.syncStatus ?: SyncStatus.SYNCED
                val aggError = members.firstNotNullOfOrNull { it.syncError }

                result.add(
                    RegisterRowItem(
                        key = "group-$code-${members.first().localId}",
                        isGroup = true,
                        splitGroupCode = code,
                        date = members.first().date,
                        payee = members.first().payee,
                        category = cats.joinToString(", ").ifBlank { "- Split Entries -" },
                        tag = tags.joinToString(", "),
                        memo = pMemo ?: subMemos.joinToString(", ").ifBlank { "Split (${members.size} items)" },
                        parentMemo = pMemo,
                        amount = sumAmt,
                        runningBalance = bal,
                        isReconciled = members.any { it.isReconciled },
                        syncStatus = aggStatus,
                        syncError = aggError,
                        singleTxn = null,
                        subTxns = members,
                    ),
                )
            }
        } else {
            result.add(
                RegisterRowItem(
                    key = t.localId,
                    isGroup = false,
                    splitGroupCode = null,
                    date = t.date,
                    payee = t.payee,
                    category = t.category,
                    tag = t.tag,
                    memo = t.memo,
                    parentMemo = t.parentMemo,
                    amount = t.amount,
                    runningBalance = bal,
                    isReconciled = t.isReconciled,
                    syncStatus = t.syncStatus,
                    syncError = t.syncError,
                    singleTxn = t,
                    subTxns = emptyList(),
                ),
            )
        }
    }
    return result
}
