package com.hrk.myfinance.ui.screens.register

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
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
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import com.hrk.myfinance.data.local.entity.TransactionEntity
import com.hrk.myfinance.data.remote.dto.InvestmentHistoryDto
import com.hrk.myfinance.domain.AccountsSummaryCalculator
import com.hrk.myfinance.domain.MoneyMath
import com.hrk.myfinance.domain.PortfolioCalculator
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
import java.util.Locale
import kotlin.math.abs

enum class RegisterFilterChip(val label: String) {
    ALL("All"),
    BUYS_INFLOWS("Buys / Inflows"),
    SELLS_DIVS("Sells / Divs"),
    CHARGES("Charges"),
    TRANSFERS("Transfers"),
    INCOME("Income"),
}

private data class RegisterSummaryTotals(
    val buysInflows: Double,
    val sellsDivs: Double,
    val charges: Double,
    val netCash: Double,
)

private data class RegisterPalette(
    val isDark: Boolean,
    val screenBg: Color,
    val cardBg: Color,
    val border: Color,
    val cardBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val emerald: Color,
    val purple: Color,
    val amber: Color,
    val negative: Color,
)

@Composable
private fun rememberRegisterPalette(): RegisterPalette {
    val cs = MaterialTheme.colorScheme
    val isDark = cs.background.luminance() < 0.5f
    return remember(isDark, cs) {
        if (isDark) {
            RegisterPalette(
                isDark = true,
                screenBg = cs.background,
                cardBg = cs.surface,
                border = Color(0xFF232F44),
                cardBorder = Color(0xFF232F44),
                textPrimary = Color(0xFFF1F5F9),
                textSecondary = Color(0xFF94A3B8),
                emerald = Color(0xFF10B981),
                purple = Color(0xFFA78BFA),
                amber = Color(0xFFFBBF24),
                negative = Color(0xFFF87171),
            )
        } else {
            RegisterPalette(
                isDark = false,
                screenBg = Color(0xFFEDF2F0),
                cardBg = Color.White,
                border = Color(0xFFB8C7C0),
                cardBorder = Color(0xFFCBD5E1),
                textPrimary = Color(0xFF020617),
                textSecondary = Color(0xFF334155),
                emerald = Color(0xFF047857),
                purple = Color(0xFF7C3AED),
                amber = Color(0xFFD97706),
                negative = Color(0xFFB91C1C),
            )
        }
    }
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
    val attachmentCount: Int = 0,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BankingRegisterScreen(
    container: AppContainer,
    dbName: String,
    accountId: Long,
    isOnline: Boolean,
    onBack: () -> Unit,
    onSelectAccount: (Long) -> Unit = {},
) {
    val palette = rememberRegisterPalette()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accounts by container.financeRepository.observeAccounts(dbName).collectAsState(initial = emptyList())
    val account: AccountEntity? = remember(accounts, accountId) { accounts.firstOrNull { it.id == accountId } }
    val isInvestmentAccount = remember(account) {
        val t = account?.type.orEmpty().lowercase(Locale.ROOT)
        t.contains("investment") || t.contains("mutual fund")
    }
    val rawTxns by container.financeRepository.observeAccountTransactions(dbName, accountId).collectAsState(initial = emptyList())
    val allDbTxns by container.financeRepository.observeAllTransactions(dbName).collectAsState(initial = emptyList())
    val categories by container.financeRepository.observeCategories(dbName).collectAsState(initial = emptyList())
    val tags by container.financeRepository.observeTags(dbName).collectAsState(initial = emptyList())
    val pendingDeltas by container.financeRepository.observeAccountPendingDeltas(dbName).collectAsState(initial = emptyMap())

    var investmentTxns by remember(dbName, accountId) { mutableStateOf<List<InvestmentHistoryDto>>(emptyList()) }
    var accountAttachments by remember(dbName, accountId) {
        mutableStateOf(container.receiptRepository.getCachedAccountAttachments(dbName, accountId))
    }
    var attachmentsExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchVisible by remember { mutableStateOf(false) }
    var activeFilter by remember { mutableStateOf(RegisterFilterChip.ALL) }
    var typeMenuExpanded by remember { mutableStateOf(false) }
    var accountMenuExpanded by remember { mutableStateOf(false) }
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
    var attachmentViewerTarget by remember { mutableStateOf<Pair<String, List<ViewerAttachmentItem>>?>(null) }

    LaunchedEffect(dbName, accountId, isOnline, isInvestmentAccount) {
        isRefreshing = true
        if (isInvestmentAccount) {
            val invRes = container.portfolioRepository.getAccountInvestments(dbName, accountId, isOnline)
            invRes.onSuccess { investmentTxns = it }
                .onFailure { err -> refreshError = err.message }
        }
        if (isOnline && rawTxns.isEmpty()) {
            val res = container.financeRepository.refreshAccountTransactions(dbName, accountId)
            if (refreshError == null) refreshError = res.exceptionOrNull()?.message
        }
        if (isOnline) {
            container.financeRepository.refreshAccountAttachments(dbName, accountId, container.receiptRepository)
                .onSuccess { accountAttachments = it }
        }
        isRefreshing = false
    }

    val groupedNewestFirst = remember(rawTxns, investmentTxns, isInvestmentAccount) {
        val bankRows = buildGroupedRegisterRows(
            if (isInvestmentAccount) rawTxns.filter { !it.memo.contains("Auto-Sync:") } else rawTxns,
        ).reversed()
        if (!isInvestmentAccount || investmentTxns.isEmpty()) {
            bankRows
        } else {
            val invRows = buildInvestmentRegisterRows(investmentTxns)
            (invRows + bankRows).sortedByDescending { it.date }
        }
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
            val memoLow = row.memo.lowercase(Locale.ROOT)
            val catLow = cat.lowercase(Locale.ROOT)
            val payeeLow = row.payee.lowercase(Locale.ROOT)
            val isTransfer = cat.startsWith("[") && cat.endsWith("]")
            val isCharge = isChargeRow(catLow, memoLow, payeeLow)
            val isSellOrDiv = !isCharge && !isTransfer && (row.amount > 0.0 || memoLow.contains("sell") || memoLow.contains("div"))
            val isBuyOrInflow = !isCharge && (row.amount < 0.0 || (isTransfer && row.amount > 0.0) || memoLow.contains("buy"))
            when (activeFilter) {
                RegisterFilterChip.ALL -> true
                RegisterFilterChip.BUYS_INFLOWS -> isBuyOrInflow
                RegisterFilterChip.SELLS_DIVS -> isSellOrDiv
                RegisterFilterChip.CHARGES -> isCharge
                RegisterFilterChip.TRANSFERS -> isTransfer
                RegisterFilterChip.INCOME -> row.amount > 0.0 && !isTransfer
            }
        }
    }

    val summaryTotals = remember(filteredRows) {
        var buysPaise = 0L
        var sellsPaise = 0L
        var chargesPaise = 0L
        var netPaise = 0L
        filteredRows.forEach { row ->
            val amtPaise = MoneyMath.toPaise(row.amount)
            netPaise += amtPaise
            val cat = row.category.trim()
            val catLow = cat.lowercase(Locale.ROOT)
            val memoLow = row.memo.lowercase(Locale.ROOT)
            val payeeLow = row.payee.lowercase(Locale.ROOT)
            val isTransfer = cat.startsWith("[") && cat.endsWith("]")
            val isCharge = isChargeRow(catLow, memoLow, payeeLow)
            when {
                isCharge -> chargesPaise += kotlin.math.abs(amtPaise)
                !isTransfer && (row.amount > 0.0 || memoLow.contains("sell") || memoLow.contains("div")) -> {
                    sellsPaise += kotlin.math.abs(amtPaise)
                }
                row.amount < 0.0 || (isTransfer && row.amount > 0.0) || memoLow.contains("buy") -> {
                    buysPaise += kotlin.math.abs(amtPaise)
                }
            }
        }
        RegisterSummaryTotals(
            buysInflows = MoneyMath.fromPaise(buysPaise),
            sellsDivs = MoneyMath.fromPaise(sellsPaise),
            charges = MoneyMath.fromPaise(chargesPaise),
            netCash = MoneyMath.fromPaise(netPaise),
        )
    }

    val currencySym = account?.currencySymbol ?: "₹"
    val effectiveBal = remember(account, pendingDeltas) {
        val serverBal = account?.balance ?: 0.0
        val delta = pendingDeltas[accountId]?.netDelta ?: 0.0
        MoneyMath.addAmounts(serverBal, delta)
    }

    Scaffold(
        containerColor = palette.screenBg,
        topBar = {
            Surface(color = palette.cardBg, modifier = Modifier.fillMaxWidth()) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = palette.textPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            Box {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (palette.isDark) palette.cardBg else Color(0xFFF1F5F9),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(enabled = accounts.isNotEmpty()) { accountMenuExpanded = true },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Text(
                                            text = account?.name ?: "Account #$accountId",
                                            fontFamily = PlusJakartaSans,
                                            fontSize = 15.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = palette.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = "Switch account",
                                            tint = if (palette.isDark) palette.emerald else Color(0xFF065F46),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }

                                DropdownMenu(
                                    expanded = accountMenuExpanded,
                                    onDismissRequest = { accountMenuExpanded = false },
                                ) {
                                    val categoryOrder = listOf(
                                        "CASH & CHECKING",
                                        "SAVINGS",
                                        "CREDIT CARDS",
                                        "INVESTMENTS",
                                        "ASSETS & INSURANCE",
                                        "LOANS & DEBT",
                                        "OTHER",
                                    )
                                    val groupedAccounts = accounts
                                        .groupBy { AccountsSummaryCalculator.classifyAccountGroup(it) }
                                    categoryOrder.forEach { categoryTitle ->
                                        val groupList = groupedAccounts[categoryTitle]
                                            ?.sortedBy { it.name.lowercase(Locale.ROOT) }
                                            .orEmpty()
                                        if (groupList.isNotEmpty()) {
                                            Text(
                                                text = categoryTitle,
                                                fontFamily = PlusJakartaSans,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.7.sp,
                                                color = if (palette.isDark) palette.emerald else Color(0xFF065F46),
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            )
                                            groupList.forEach { acc ->
                                                val isActive = acc.id == accountId
                                                DropdownMenuItem(
                                                    text = {
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                            verticalAlignment = Alignment.CenterVertically,
                                                        ) {
                                                            Column(modifier = Modifier.weight(1f)) {
                                                                Text(
                                                                    text = acc.name,
                                                                    fontFamily = PlusJakartaSans,
                                                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                                                )
                                                                Text(
                                                                    text = acc.type,
                                                                    fontFamily = PlusJakartaSans,
                                                                    fontSize = 10.5.sp,
                                                                    color = palette.textSecondary,
                                                                )
                                                            }
                                                            if (isActive) {
                                                                Spacer(Modifier.width(10.dp))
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
                                                        accountMenuExpanded = false
                                                        onSelectAccount(acc.id)
                                                    },
                                                )
                                            }
                                            HorizontalDivider(color = palette.border, thickness = 0.5.dp)
                                        }
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.padding(start = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AccountBalanceWallet,
                                    contentDescription = null,
                                    tint = if (effectiveBal < -0.005) palette.negative else palette.emerald,
                                    modifier = Modifier.size(11.dp),
                                )
                                Text(
                                    text = "Balance: ${formatCurrency(currencySym, effectiveBal)}",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (effectiveBal < -0.005) palette.negative else palette.emerald,
                                )
                            }
                        }

                        val emeraldBorder = if (palette.isDark) palette.emerald else Color(0xFF065F46)
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = palette.cardBg,
                            border = BorderStroke(1.dp, emeraldBorder),
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .clickable {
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
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.PictureAsPdf,
                                    contentDescription = "Register PDF",
                                    tint = emeraldBorder,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = palette.border, thickness = 1.dp)
                }
            }
        },
        floatingActionButton = {
            if (account != null) {
                FloatingActionButton(
                    onClick = {
                        entryTarget = EntryTarget.NewSingle(account)
                    },
                    shape = CircleShape,
                    containerColor = Color(0xFF059669),
                    contentColor = Color.White,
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
                    if (isInvestmentAccount) {
                        val invRes = container.portfolioRepository.getAccountInvestments(dbName, accountId, isOnline)
                        invRes.onSuccess { investmentTxns = it }
                            .onFailure { err -> refreshError = err.message }
                    }
                    val res = container.financeRepository.refreshAccountTransactions(dbName, accountId)
                    if (refreshError == null) refreshError = res.exceptionOrNull()?.message
                    isRefreshing = false
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .background(palette.screenBg)
                .padding(innerPadding),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Compact Single-Row Toolbar: Type Dropdown • Account Attachments • Search Icon
                val emeraldBorder = if (palette.isDark) palette.emerald else Color(0xFF065F46)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = palette.cardBg,
                            border = BorderStroke(1.dp, emeraldBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { typeMenuExpanded = true },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Type: ${activeFilter.label}",
                                    fontFamily = PlusJakartaSans,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Filter by type",
                                    tint = palette.textPrimary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = typeMenuExpanded,
                            onDismissRequest = { typeMenuExpanded = false },
                        ) {
                            RegisterFilterChip.entries.forEach { chip ->
                                val selected = activeFilter == chip
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = chip.label,
                                                fontFamily = PlusJakartaSans,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            )
                                            if (selected) {
                                                Spacer(Modifier.width(10.dp))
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
                                        activeFilter = chip
                                        typeMenuExpanded = false
                                    },
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (attachmentsExpanded) Color(0xFFD1FAE5) else palette.cardBg,
                        border = BorderStroke(1.dp, if (accountAttachments.isNotEmpty() || attachmentsExpanded) emeraldBorder else palette.border),
                        modifier = Modifier
                            .height(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { attachmentsExpanded = !attachmentsExpanded },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AttachFile,
                                contentDescription = "Account attachments",
                                tint = if (accountAttachments.isNotEmpty() || attachmentsExpanded) emeraldBorder else palette.textSecondary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "Files (${accountAttachments.size})",
                                fontFamily = PlusJakartaSans,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (accountAttachments.isNotEmpty() || attachmentsExpanded) emeraldBorder else palette.textPrimary,
                                maxLines = 1,
                            )
                            Icon(
                                imageVector = if (attachmentsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = palette.textSecondary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }

                    val searchActive = searchVisible || searchQuery.isNotBlank()
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (searchActive) emeraldBorder else palette.cardBg,
                        border = BorderStroke(1.dp, if (searchActive) emeraldBorder else palette.border),
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                searchVisible = !searchVisible
                                if (!searchVisible) searchQuery = ""
                            },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Search register",
                                tint = if (searchActive) Color.White else palette.textPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                if (attachmentsExpanded) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.cardBg,
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "Account Statements & Attachments (${accountAttachments.size})",
                                fontFamily = PlusJakartaSans,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                            )
                            if (accountAttachments.isEmpty()) {
                                Text(
                                    text = "No account-level statements cached.",
                                    fontFamily = PlusJakartaSans,
                                    fontSize = 11.sp,
                                    color = palette.textSecondary,
                                )
                            } else {
                                accountAttachments.forEach { att ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable {
                                                attachmentViewerTarget = (account?.name ?: "Account") to
                                                    accountAttachments.map { it.toViewerItem(container, dbName) }
                                            }
                                            .padding(vertical = 4.dp, horizontal = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AttachFile,
                                            contentDescription = null,
                                            tint = emeraldBorder,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = att.filename,
                                            fontFamily = PlusJakartaSans,
                                            fontSize = 11.5.sp,
                                            color = palette.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 4-Column Summary Totals Card
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.cardBg,
                    border = BorderStroke(1.dp, palette.border),
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .padding(vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RegisterSummaryColumn(
                            label = "BUYS / INFLOWS",
                            value = formatCurrency(currencySym, summaryTotals.buysInflows),
                            valueColor = palette.emerald,
                            labelColor = if (palette.isDark) palette.textSecondary else Color(0xFF475569),
                            modifier = Modifier.weight(1f),
                        )
                        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(palette.border))
                        RegisterSummaryColumn(
                            label = "SELLS / DIVS",
                            value = formatCurrency(currencySym, summaryTotals.sellsDivs),
                            valueColor = palette.purple,
                            labelColor = if (palette.isDark) palette.textSecondary else Color(0xFF475569),
                            modifier = Modifier.weight(1f),
                        )
                        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(palette.border))
                        RegisterSummaryColumn(
                            label = "CHARGES",
                            value = formatCurrency(currencySym, summaryTotals.charges),
                            valueColor = palette.amber,
                            labelColor = if (palette.isDark) palette.textSecondary else Color(0xFF475569),
                            modifier = Modifier.weight(1f),
                        )
                        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(palette.border))
                        RegisterSummaryColumn(
                            label = "NET CASH",
                            value = formatCurrency(currencySym, summaryTotals.netCash),
                            valueColor = if (palette.isDark) palette.textPrimary else Color(0xFF0F172A),
                            labelColor = if (palette.isDark) palette.textSecondary else Color(0xFF475569),
                            modifier = Modifier.weight(1f),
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

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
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
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = 12.dp,
                                end = 12.dp,
                                top = if (searchVisible) 54.dp else 4.dp,
                                bottom = 84.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            items(filteredRows, key = { it.key }) { item ->
                                val isExpanded = item.splitGroupCode != null && (expandedSplits[item.splitGroupCode] == true)
                                val entryAttCount = remember(item.singleTxn?.attachmentsJson, item.subTxns) {
                                    if (item.isGroup) {
                                        item.subTxns.flatMap { container.receiptRepository.parseAttachments(it.attachmentsJson) }
                                            .distinctBy { it.clientUuid ?: it.filename ?: it.originalName }
                                            .size
                                    } else {
                                        container.receiptRepository.parseAttachments(item.singleTxn?.attachmentsJson).size
                                    }
                                }
                                RegisterTransactionCard(
                                    item = item.copy(attachmentCount = entryAttCount),
                                    accountName = account?.name.orEmpty(),
                                    currencySymbol = currencySym,
                                    palette = palette,
                                    isExpanded = isExpanded,
                                    onAttachmentsTap = {
                                        val atts = if (item.isGroup) {
                                            item.subTxns.flatMap { container.receiptRepository.parseAttachments(it.attachmentsJson) }
                                                .distinctBy { it.clientUuid ?: it.filename ?: it.originalName }
                                        } else {
                                            container.receiptRepository.parseAttachments(item.singleTxn?.attachmentsJson)
                                        }
                                        attachmentViewerTarget = (item.payee.ifBlank { "Transaction" }) to
                                            atts.map { it.toViewerItem(container, dbName) }
                                    },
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

                if (searchVisible) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = palette.cardBg,
                        border = BorderStroke(1.dp, palette.border),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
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
                                        text = "Search payee, company, category...",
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
private fun RegisterSummaryColumn(
    label: String,
    value: String,
    valueColor: Color,
    labelColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = label,
            fontFamily = PlusJakartaSans,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.4.sp,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            fontFamily = JetBrainsMono,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun buildInvestmentRegisterRows(items: List<InvestmentHistoryDto>): List<RegisterRowItem> {
    val chronological = items.sortedWith(compareBy<InvestmentHistoryDto> { it.date }.thenBy { it.id })
    var runningPaise = 0L
    val out = chronological.map { dto ->
        val actionNorm = dto.action.trim().uppercase(Locale.ROOT)
        val isOutflow = actionNorm == "BUY" || actionNorm == "CHARGES" || actionNorm == "CHARGE" ||
            actionNorm == "WITHDRAW" || actionNorm == "MISCEXP"
        val signedAmt = if (isOutflow) -abs(dto.amount) else abs(dto.amount)
        runningPaise += MoneyMath.toPaise(signedAmt)

        val qtyPricePrefix = if (dto.shares > 0.0 && dto.price > 0.0) {
            "${PortfolioCalculator.formatQuantity(dto.shares)} qty @ ${PortfolioCalculator.formatIndianInr(dto.price, withDecimals = true)}"
        } else {
            ""
        }
        val memoText = listOfNotNull(
            qtyPricePrefix.takeIf { it.isNotBlank() },
            dto.memo?.trim()?.takeIf { it.isNotBlank() },
        ).joinToString(" • ")

        RegisterRowItem(
            key = "inv-${dto.id}",
            isGroup = false,
            splitGroupCode = null,
            date = dto.date,
            payee = dto.security.ifBlank { actionNorm },
            category = actionNorm.ifBlank { "INVESTMENT" },
            tag = dto.tag.orEmpty(),
            memo = memoText,
            parentMemo = null,
            amount = signedAmt,
            runningBalance = MoneyMath.fromPaise(runningPaise),
            isReconciled = false,
            syncStatus = SyncStatus.SYNCED,
            syncError = null,
            singleTxn = null,
            subTxns = emptyList(),
        )
    }
    return out.reversed()
}

private fun isChargeRow(catLow: String, memoLow: String, payeeLow: String): Boolean {
    val hay = "$catLow $memoLow $payeeLow"
    return hay.contains("charge") || hay.contains("brokerage") || hay.contains("stt") ||
        hay.contains("stamp") || hay.contains("gst") || hay.contains("fee")
}

@Composable
private fun RegisterTransactionCard(
    item: RegisterRowItem,
    accountName: String,
    currencySymbol: String,
    palette: RegisterPalette,
    isExpanded: Boolean,
    onAttachmentsTap: () -> Unit,
    onToggleSplit: () -> Unit,
    onCardTap: () -> Unit,
    onEditTap: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onCardTap),
        shape = RoundedCornerShape(12.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, palette.cardBorder),
        shadowElevation = 1.dp,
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
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = item.payee.ifBlank { item.category.ifBlank { "Transaction" } },
                            fontFamily = PlusJakartaSans,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (item.isReconciled) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Reconciled",
                                tint = palette.emerald,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        if (item.attachmentCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color(0xFFD1FAE5),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable(onClick = onAttachmentsTap),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AttachFile,
                                        contentDescription = "${item.attachmentCount} attachments",
                                        tint = Color(0xFF065F46),
                                        modifier = Modifier.size(11.dp),
                                    )
                                    Text(
                                        text = item.attachmentCount.toString(),
                                        fontFamily = JetBrainsMono,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF065F46),
                                    )
                                }
                            }
                        }
                        if (item.syncStatus != SyncStatus.SYNCED) {
                            SyncBadge(item.syncStatus)
                        }
                    }

                    val catLabel = item.category.ifBlank { "Uncategorized" }
                    Text(
                        text = buildString {
                            append(item.date)
                            append(" • ")
                            append(catLabel)
                            if (accountName.isNotBlank()) append(" • $accountName")
                        },
                        fontFamily = PlusJakartaSans,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (item.memo.isNotBlank() || item.tag.isNotBlank()) {
                        Text(
                            text = listOfNotNull(
                                item.tag.takeIf { it.isNotBlank() },
                                item.memo.takeIf { it.isNotBlank() },
                            ).joinToString(" • "),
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
                        val amtText = if (item.amount > 0.0) {
                            "+${formatCurrency(currencySymbol, item.amount)}"
                        } else {
                            formatCurrency(currencySymbol, abs(item.amount))
                        }
                        Text(
                            text = amtText,
                            fontFamily = JetBrainsMono,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (item.amount >= 0.0) palette.emerald else palette.textPrimary,
                        )
                        Text(
                            text = "Bal ${formatCurrency(currencySymbol, item.runningBalance)}",
                            fontFamily = JetBrainsMono,
                            fontSize = 10.5.sp,
                            color = palette.textSecondary,
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    IconButton(
                        onClick = onEditTap,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Edit Transaction",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(16.dp),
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
                                    fontFamily = JetBrainsMono,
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
