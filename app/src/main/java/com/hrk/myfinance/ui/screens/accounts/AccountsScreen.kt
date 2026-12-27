package com.hrk.myfinance.ui.screens.accounts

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hrk.myfinance.AppContainer
import com.hrk.myfinance.data.local.entity.AccountEntity
import com.hrk.myfinance.domain.AccountsNetWorthSummary
import com.hrk.myfinance.domain.AccountsSummaryCalculator
import com.hrk.myfinance.domain.MoneyMath
import com.hrk.myfinance.domain.PayeeHistoryResolver
import com.hrk.myfinance.ui.components.AttachmentViewerSheet
import com.hrk.myfinance.ui.components.QuickEntrySpeedDialFab
import com.hrk.myfinance.ui.components.ViewerAttachmentItem
import com.hrk.myfinance.ui.components.toViewerItem
import com.hrk.myfinance.ui.screens.entry.BankingEntrySheet
import com.hrk.myfinance.ui.screens.entry.EntryTarget
import com.hrk.myfinance.ui.theme.JetBrainsMono
import com.hrk.myfinance.ui.theme.PlusJakartaSans
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

private enum class AccountGroupMode { TYPE, MEMBER }

private data class AccountsPalette(
    val isDark: Boolean,
    val screenBg: Color,
    val cardBg: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val emerald: Color,
    val negative: Color,
    val chipActiveBg: Color,
    val chipActiveText: Color,
    val pillNeutralBg: Color,
)

@Composable
private fun rememberAccountsPalette(): AccountsPalette {
    val cs = MaterialTheme.colorScheme
    val isDark = cs.background.luminance() < 0.5f
    return remember(isDark, cs) {
        if (isDark) {
            AccountsPalette(
                isDark = true,
                screenBg = cs.background,
                cardBg = cs.surface,
                border = Color(0xFF232F44),
                textPrimary = Color(0xFFF1F5F9),
                textSecondary = Color(0xFF94A3B8),
                emerald = Color(0xFF10B981),
                negative = Color(0xFFF87171),
                chipActiveBg = Color(0xFF10B981),
                chipActiveText = Color(0xFF062015),
                pillNeutralBg = Color(0xFF1E293B),
            )
        } else {
            AccountsPalette(
                isDark = false,
                screenBg = Color(0xFFEDF2F0),
                cardBg = Color.White,
                border = Color(0xFFB8C7C0),
                textPrimary = Color(0xFF020617),
                textSecondary = Color(0xFF334155),
                emerald = Color(0xFF047857),
                negative = Color(0xFFB91C1C),
                chipActiveBg = Color(0xFF064E3B),
                chipActiveText = Color.White,
                pillNeutralBg = Color(0xFF065F46),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(
    container: AppContainer,
    dbName: String,
    isOnline: Boolean,
    onOpenAccount: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = rememberAccountsPalette()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accounts by container.financeRepository.observeAccounts(dbName).collectAsState(initial = emptyList())
    val pendingDeltas by container.financeRepository.observeAccountPendingDeltas(dbName).collectAsState(initial = emptyMap())
    val allDbTxns by container.financeRepository.observeAllTransactions(dbName).collectAsState(initial = emptyList())
    val categories by container.financeRepository.observeCategories(dbName).collectAsState(initial = emptyList())
    val tags by container.financeRepository.observeTags(dbName).collectAsState(initial = emptyList())

    var groupMode by rememberSaveable { mutableStateOf(AccountGroupMode.TYPE) }
    var privacyMasked by rememberSaveable { mutableStateOf(false) }
    var showHidden by rememberSaveable { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var refreshError by remember { mutableStateOf<String?>(null) }
    var attachmentViewerTarget by remember { mutableStateOf<Pair<String, List<ViewerAttachmentItem>>?>(null) }
    var entryTarget by remember { mutableStateOf<EntryTarget?>(null) }

    LaunchedEffect(dbName, isOnline) {
        if (isOnline && accounts.isEmpty()) {
            isRefreshing = true
            val res = container.financeRepository.refreshAccountsAndLookups(dbName)
            refreshError = res.exceptionOrNull()?.message
            isRefreshing = false
        }
    }

    val visibleAccounts = remember(accounts, showHidden) {
        accounts.filter { showHidden || !it.hideInSidebar }
    }
    val hasHiddenAccounts = remember(accounts) {
        accounts.any { it.hideInSidebar }
    }

    val netWorthSummary = remember(visibleAccounts, pendingDeltas, privacyMasked) {
        AccountsSummaryCalculator.computeNetWorthSummary(
            accounts = visibleAccounts,
            pendingDeltas = pendingDeltas,
            privacyMasked = privacyMasked,
        )
    }

    val grouped = remember(visibleAccounts, groupMode) {
        if (groupMode == AccountGroupMode.MEMBER) {
            visibleAccounts
                .groupBy { it.member.trim().ifEmpty { "Unassigned / Family" } }
                .toSortedMap(String.CASE_INSENSITIVE_ORDER)
                .map { (k, v) -> k.uppercase(Locale.ROOT) to v.sortedBy { it.name.lowercase(Locale.ROOT) } }
        } else {
            val order = listOf(
                "CASH & CHECKING",
                "SAVINGS",
                "CREDIT CARDS",
                "INVESTMENTS",
                "ASSETS & INSURANCE",
                "LOANS & DEBT",
                "OTHER",
            )
            val buckets = visibleAccounts.groupBy { AccountsSummaryCalculator.classifyAccountGroup(it) }
            order.mapNotNull { key ->
                val list = buckets[key]?.sortedBy { it.name.lowercase(Locale.ROOT) }
                if (list.isNullOrEmpty()) null else key to list
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                scope.launch {
                    isRefreshing = true
                    refreshError = null
                    val res = container.financeRepository.refreshAccountsAndLookups(dbName)
                    refreshError = res.exceptionOrNull()?.message
                    isRefreshing = false
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .background(palette.screenBg),
        ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Filter Row & Privacy Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SegmentedModePill(
                        label = "By Type",
                        selected = groupMode == AccountGroupMode.TYPE,
                        onClick = { groupMode = AccountGroupMode.TYPE },
                        palette = palette,
                    )
                    SegmentedModePill(
                        label = "By Member",
                        selected = groupMode == AccountGroupMode.MEMBER,
                        onClick = { groupMode = AccountGroupMode.MEMBER },
                        palette = palette,
                    )
                    if (hasHiddenAccounts) {
                        SegmentedModePill(
                            label = if (showHidden) "All" else "+Hidden",
                            selected = showHidden,
                            onClick = { showHidden = !showHidden },
                            palette = palette,
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = palette.cardBg,
                    border = BorderStroke(1.dp, if (palette.isDark) palette.border else Color(0xFF0F172A)),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable { privacyMasked = !privacyMasked },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (privacyMasked) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (privacyMasked) "Show balances" else "Mask balances",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (!refreshError.isNullOrBlank()) {
                Text(
                    text = refreshError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.negative,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            if (visibleAccounts.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "No cached accounts yet",
                        fontFamily = PlusJakartaSans,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "Pull down to sync from finance-api or verify Server & Auth in Settings.",
                        fontFamily = PlusJakartaSans,
                        fontSize = 13.sp,
                        color = palette.textSecondary,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "net_worth_hero") {
                        TotalNetWorthHeroCard(
                            summary = netWorthSummary,
                            privacyMasked = privacyMasked,
                            palette = palette,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    grouped.forEach { (sectionTitle, items) ->
                        item(key = "hdr-$sectionTitle") {
                            val groupTotalPaise = remember(items, pendingDeltas) {
                                items.sumOf { acc ->
                                    val delta = pendingDeltas[acc.id]?.netDelta ?: 0.0
                                    MoneyMath.toPaise(acc.balance) + MoneyMath.toPaise(delta)
                                }
                            }
                            val groupTotalSymbol = remember(items) {
                                items.firstOrNull()?.currencySymbol?.takeIf { sym ->
                                    items.all { it.currencySymbol == sym }
                                } ?: "₹"
                            }
                            val groupTotalText = if (privacyMasked) {
                                "${groupTotalSymbol}••••••"
                            } else {
                                AccountsSummaryCalculator.formatInr(
                                    amount = MoneyMath.fromPaise(groupTotalPaise),
                                    symbol = groupTotalSymbol,
                                )
                            }
                            val groupTotalColor = when {
                                privacyMasked -> palette.textSecondary
                                groupTotalPaise < 0L -> palette.negative
                                groupTotalPaise > 0L -> palette.emerald
                                else -> palette.textSecondary
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp, bottom = 2.dp, end = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = sectionTitle,
                                        fontFamily = PlusJakartaSans,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.8.sp,
                                        color = palette.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = palette.pillNeutralBg,
                                    ) {
                                        Text(
                                            text = items.size.toString(),
                                            fontFamily = JetBrainsMono,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = groupTotalText,
                                    fontFamily = JetBrainsMono,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = groupTotalColor,
                                    maxLines = 1,
                                )
                            }
                        }

                        items(items, key = { "${it.dbName}:${it.id}" }) { acc ->
                            val deltaInfo = pendingDeltas[acc.id]
                            val effectiveBal = MoneyMath.addAmounts(acc.balance, deltaInfo?.netDelta ?: 0.0)
                            val accAttCount = remember(dbName, acc.id, isRefreshing) {
                                container.receiptRepository.getCachedAccountAttachments(dbName, acc.id).size
                            }
                            AccountRowCard(
                                account = acc,
                                effectiveBalance = effectiveBal,
                                pendingCount = deltaInfo?.pendingCount ?: 0,
                                pendingDelta = deltaInfo?.netDelta ?: 0.0,
                                attachmentCount = accAttCount,
                                privacyMasked = privacyMasked,
                                palette = palette,
                                onAttachmentsClick = {
                                    val cached = container.receiptRepository.getCachedAccountAttachments(dbName, acc.id)
                                    attachmentViewerTarget = acc.name to cached.map { it.toViewerItem(container, dbName) }
                                },
                                onClick = { onOpenAccount(acc.id) },
                            )
                        }
                    }
                }
            }
        }
        }

        val defaultEntryAccount = remember(visibleAccounts, accounts) {
            visibleAccounts.firstOrNull { PayeeHistoryResolver.isBankingAccount(it) }
                ?: accounts.firstOrNull { PayeeHistoryResolver.isBankingAccount(it) }
                ?: visibleAccounts.firstOrNull()
                ?: accounts.firstOrNull()
        }
        if (defaultEntryAccount != null) {
            QuickEntrySpeedDialFab(
                onSelectMode = { mode ->
                    entryTarget = EntryTarget.NewSingle(defaultEntryAccount, mode)
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
            )
        }
    }

    entryTarget?.let { target ->
        BankingEntrySheet(
            container = container,
            dbName = dbName,
            target = target,
            accounts = accounts,
            activeTransactions = allDbTxns,
            allDbTransactions = allDbTxns,
            categories = categories,
            tags = tags,
            onDismiss = { entryTarget = null },
        )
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
                context.startActivity(container.receiptRepository.openFileIntent(file, mime))
            },
            onDismiss = { attachmentViewerTarget = null },
        )
    }
}

@Composable
private fun SegmentedModePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    palette: AccountsPalette,
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (selected) palette.chipActiveBg else palette.cardBg,
        border = if (selected) null else BorderStroke(1.dp, if (palette.isDark) palette.border else Color(0xFF0F172A)),
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            fontFamily = PlusJakartaSans,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) palette.chipActiveText else palette.textPrimary,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun TotalNetWorthHeroCard(
    summary: AccountsNetWorthSummary,
    privacyMasked: Boolean,
    palette: AccountsPalette,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF065F46),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFF065F46), Color(0xFF059669)),
                    ),
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "TOTAL NET WORTH",
                        fontFamily = PlusJakartaSans,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.0.sp,
                        color = Color(0xFFD1FAE5),
                    )
                    Icon(
                        imageVector = Icons.Rounded.AccountBalanceWallet,
                        contentDescription = null,
                        tint = Color(0xFFD1FAE5),
                        modifier = Modifier.size(18.dp),
                    )
                }

                Text(
                    text = if (privacyMasked) "₹••,•••.••" else AccountsSummaryCalculator.formatInr(summary.totalNetWorth),
                    fontFamily = JetBrainsMono,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                    color = Color.White,
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NetWorthBreakdownColumn(
                            label = "Cash:",
                            value = if (privacyMasked) "₹••••" else AccountsSummaryCalculator.formatInr(summary.cashTotal),
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(Color(0xFFE2E8F0)),
                        )
                        NetWorthBreakdownColumn(
                            label = "Savings:",
                            value = if (privacyMasked) "₹••••" else AccountsSummaryCalculator.formatInr(summary.savingsTotal),
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(Color(0xFFE2E8F0)),
                        )
                        NetWorthBreakdownColumn(
                            label = "Other:",
                            value = if (privacyMasked) "₹••••" else AccountsSummaryCalculator.formatInr(summary.otherTotal),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Text(
                    text = AccountsSummaryCalculator.formatRelativeFreshness(summary.latestUpdatedAt),
                    fontFamily = PlusJakartaSans,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFFECFDF5),
                    maxLines = 1,
                    modifier = Modifier.align(Alignment.End),
                )
            }
        }
    }
}

@Composable
private fun NetWorthBreakdownColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            fontFamily = PlusJakartaSans,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = Color(0xFF334155),
            maxLines = 1,
        )
        Text(
            text = value,
            fontFamily = JetBrainsMono,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF047857),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AccountRowCard(
    account: AccountEntity,
    effectiveBalance: Double,
    pendingCount: Int,
    pendingDelta: Double,
    attachmentCount: Int,
    privacyMasked: Boolean,
    palette: AccountsPalette,
    onAttachmentsClick: () -> Unit,
    onClick: () -> Unit,
) {
    val isNeg = effectiveBalance < -0.005
    val isPrimaryPositive = effectiveBalance >= 1000.0
    val balanceColor = when {
        privacyMasked -> palette.textPrimary
        isNeg -> palette.negative
        isPrimaryPositive -> palette.emerald
        else -> palette.textPrimary
    }

    val monogram = remember(account.name) {
        AccountsSummaryCalculator.deriveMonogram(account.name)
    }
    val (avatarBg, avatarFg) = remember(monogram) {
        monogramTint(monogram)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, palette.border),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(avatarBg),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = monogram,
                    fontFamily = PlusJakartaSans,
                    fontSize = if (monogram.length >= 4) 9.5.sp else 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = avatarFg,
                    maxLines = 1,
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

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
                        text = account.name,
                        fontFamily = PlusJakartaSans,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (attachmentCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFFD1FAE5),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onAttachmentsClick),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AttachFile,
                                    contentDescription = "$attachmentCount files",
                                    tint = Color(0xFF065F46),
                                    modifier = Modifier.size(10.dp),
                                )
                                Text(
                                    text = attachmentCount.toString(),
                                    fontFamily = JetBrainsMono,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF065F46),
                                )
                            }
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val subtitle = buildString {
                        append(account.type)
                        if (account.member.isNotBlank()) append(" • ${account.member}")
                    }
                    Text(
                        text = subtitle,
                        fontFamily = PlusJakartaSans,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (pendingCount > 0) {
                    Surface(
                        color = Color(0xFFDBEAFE),
                        contentColor = Color(0xFF1E40AF),
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        val deltaTxt = if (privacyMasked) "••••" else formatSignedCurrency(account.currencySymbol, pendingDelta)
                        Text(
                            text = "$pendingCount pending ($deltaTxt)",
                            fontFamily = JetBrainsMono,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            Text(
                text = if (privacyMasked) "${account.currencySymbol}••••••" else formatCurrency(account.currencySymbol, effectiveBalance),
                fontFamily = JetBrainsMono,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = balanceColor,
            )
        }
    }
}

private fun monogramTint(monogram: String): Pair<Color, Color> {
    val palette = listOf(
        Color(0xFF059669) to Color.White,
        Color(0xFF0284C7) to Color.White,
        Color(0xFF2563EB) to Color.White,
        Color(0xFFD97706) to Color.White,
        Color(0xFF7C3AED) to Color.White,
    )
    val idx = (monogram.hashCode() and 0x7FFFFFFF) % palette.size
    return palette[idx]
}

internal fun formatCurrency(symbol: String, amount: Double): String {
    val fmt = NumberFormat.getNumberInstance(Locale.Builder().setLanguage("en").setRegion("IN").build()).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }
    val prefix = if (amount < -0.005) "-" else ""
    return "$prefix$symbol${fmt.format(kotlin.math.abs(amount))}"
}

internal fun formatSignedCurrency(symbol: String, amount: Double): String {
    val fmt = NumberFormat.getNumberInstance(Locale.Builder().setLanguage("en").setRegion("IN").build()).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }
    val sign = if (amount >= 0) "+" else "-"
    return "$sign$symbol${fmt.format(kotlin.math.abs(amount))}"
}
