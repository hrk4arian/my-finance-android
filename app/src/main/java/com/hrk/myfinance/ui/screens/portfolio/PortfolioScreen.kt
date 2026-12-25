package com.hrk.myfinance.ui.screens.portfolio

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hrk.myfinance.AppContainer
import com.hrk.myfinance.data.local.entity.MarketIndexEntity
import com.hrk.myfinance.data.local.entity.SyncQueueEntity
import com.hrk.myfinance.domain.AllocationSlice
import com.hrk.myfinance.domain.AssetGroupBucket
import com.hrk.myfinance.domain.MemberInvestmentChip
import com.hrk.myfinance.domain.PortfolioCalculator
import com.hrk.myfinance.domain.PortfolioHoldingRow
import com.hrk.myfinance.domain.PortfolioSummaryTotals
import com.hrk.myfinance.ui.components.AllocationDonutChartSection
import com.hrk.myfinance.ui.components.assetClassAccentColor
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val EmeraldPrimary = Color(0xFF10B981)
private val EmeraldBright = Color(0xFF34D399)
private val EmeraldContainer = Color(0xFF064E3B)
private val PositiveGreen = Color(0xFF10B981)
private val PositiveBg = Color(0x1F10B981)
private val NegativeRed = Color(0xFFF87171)
private val NegativeBg = Color(0x1FEF4444)
private val WarningAmber = Color(0xFFFBBF24)
private val WarningBg = Color(0x1FF59E0B)
private val InfoCyan = Color(0xFF22D3EE)

private data class PortfolioPalette(
    val isDark: Boolean,
    val screenBg: Color,
    val cardBg: Color,
    val elevatedBg: Color,
    val higherBg: Color,
    val subtleBorder: Color,
    val highlightBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val positiveText: Color,
    val negativeText: Color,
)

@Composable
private fun rememberPortfolioPalette(): PortfolioPalette {
    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.background.luminance() < 0.5f
    return remember(isDark, colorScheme) {
        if (isDark) {
            PortfolioPalette(
                isDark = true,
                screenBg = Color(0xFF0D1117),
                cardBg = Color(0xFF121824),
                elevatedBg = Color(0xFF172030),
                higherBg = Color(0xFF1E293B),
                subtleBorder = Color(0xFF232F44),
                highlightBorder = Color(0xFF2D3E58),
                textPrimary = Color(0xFFF1F5F9),
                textSecondary = Color(0xFF94A3B8),
                textMuted = Color(0xFF64748B),
                positiveText = PositiveGreen,
                negativeText = NegativeRed,
            )
        } else {
            PortfolioPalette(
                isDark = false,
                screenBg = colorScheme.background,
                cardBg = colorScheme.surface,
                elevatedBg = colorScheme.surfaceContainerLow,
                higherBg = colorScheme.surfaceContainer,
                subtleBorder = colorScheme.outlineVariant,
                highlightBorder = colorScheme.outline,
                textPrimary = colorScheme.onSurface,
                textSecondary = colorScheme.onSurfaceVariant,
                textMuted = colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                positiveText = Color(0xFF059669),
                negativeText = Color(0xFFDC2626),
            )
        }
    }
}

private enum class HeroTimeframe(val label: String, val supported: Boolean) {
    ONE_DAY("1D", true),
    ONE_WEEK("1W", false),
    ONE_MONTH("1M", false),
    ONE_YEAR("1Y", false),
    THREE_YEARS("3Y", false),
    ALL("ALL", true),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PortfolioScreen(
    container: AppContainer,
    dbName: String,
    isOnline: Boolean,
    queueItems: List<SyncQueueEntity> = emptyList(),
    onOpenSyncQueue: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val palette = rememberPortfolioPalette()
    val scope = rememberCoroutineScope()

    val holdings by container.portfolioRepository.observeHoldings(dbName).collectAsState(initial = emptyList())
    val indices by container.portfolioRepository.observeIndices(dbName).collectAsState(initial = emptyList())
    val lastSyncAt by container.portfolioRepository.observeLastSyncAt(dbName).collectAsState(initial = null)
    val serverXirr by container.portfolioRepository.observePortfolioXirr(dbName).collectAsState(initial = null)

    var selectedAssetClass by remember { mutableStateOf<String?>(null) }
    var memberFilter by remember { mutableStateOf("ALL") }
    var isSummaryMode by remember { mutableStateOf(true) }
    var selectedTimeframe by remember { mutableStateOf(HeroTimeframe.ALL) }
    var isRefreshing by remember { mutableStateOf(false) }
    var refreshError by remember { mutableStateOf<String?>(null) }
    var selectedHolding by remember { mutableStateOf<PortfolioHoldingRow?>(null) }
    var showAllocationDetailsSheet by remember { mutableStateOf(false) }
    var selectedIndexPos by remember { mutableIntStateOf(0) }
    var expandedGroups by remember { mutableStateOf<Set<String>>(setOf("Equity", "Mutual Funds")) }

    LaunchedEffect(dbName, isOnline) {
        if (isOnline && holdings.isEmpty()) {
            isRefreshing = true
            val res = container.portfolioRepository.refreshPortfolio(dbName)
            refreshError = res.exceptionOrNull()?.message
            isRefreshing = false
        }
    }

    val memberChips = remember(holdings) {
        PortfolioCalculator.computeMemberChips(holdings)
    }
    val allocationSlices = remember(holdings, memberFilter) {
        PortfolioCalculator.computeAllocationSlices(holdings, memberFilter = memberFilter)
    }
    val (summary, rows) = remember(holdings, selectedAssetClass, memberFilter, isSummaryMode, serverXirr) {
        PortfolioCalculator.compute(
            holdings = holdings,
            assetClassFilter = selectedAssetClass ?: "ALL",
            memberFilter = memberFilter,
            accountFilter = "ALL",
            isSummaryMode = isSummaryMode,
            serverPortfolioXirr = serverXirr,
        )
    }
    val assetGroups = remember(rows) {
        PortfolioCalculator.computeAssetGroups(rows)
    }

    LaunchedEffect(assetGroups) {
        if (assetGroups.isNotEmpty() && expandedGroups.none { k -> assetGroups.any { it.groupKey == k } }) {
            expandedGroups = setOf(assetGroups.first().groupKey)
        }
    }

    val isFiltered = memberFilter != "ALL" || selectedAssetClass != null

    val triggerPullRefresh: () -> Unit = {
        scope.launch {
            isRefreshing = true
            refreshError = null
            if (isOnline) {
                val res = container.portfolioRepository.refreshPortfolio(dbName)
                refreshError = res.exceptionOrNull()?.message
            } else {
                refreshError = "Offline — showing cached investments"
            }
            isRefreshing = false
        }
    }

    val triggerLivePriceRefresh: () -> Unit = {
        scope.launch {
            isRefreshing = true
            refreshError = null
            if (isOnline) {
                val res = container.portfolioRepository.triggerLivePriceRefresh(dbName)
                refreshError = res.exceptionOrNull()?.message
            } else {
                refreshError = "Offline — cannot refresh live prices"
            }
            isRefreshing = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.screenBg),
    ) {
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = triggerPullRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(key = "header") {
                    PortfolioTopHeader(
                        isOnline = isOnline,
                        isRefreshing = isRefreshing,
                        dbName = dbName,
                        queueItems = queueItems,
                        indices = indices,
                        selectedIndexPos = selectedIndexPos,
                        onSelectIndex = { selectedIndexPos = it },
                        onRefreshClick = triggerLivePriceRefresh,
                        onOpenSyncQueue = onOpenSyncQueue,
                        palette = palette,
                    )
                }

                if (!isOnline || lastSyncAt != null || refreshError != null) {
                    item(key = "status_banner") {
                        OfflineAndFreshnessBanner(
                            isOnline = isOnline,
                            lastSyncAt = lastSyncAt,
                            errorMessage = refreshError,
                            palette = palette,
                        )
                    }
                }

                item(key = "hero_card") {
                    HeroInvestmentCard(
                        summary = summary,
                        selectedTimeframe = selectedTimeframe,
                        onSelectTimeframe = { selectedTimeframe = it },
                        isFiltered = isFiltered,
                        activeFilterLabel = buildList {
                            if (memberFilter != "ALL") add(memberFilter)
                            if (selectedAssetClass != null) add(selectedAssetClass!!)
                        }.joinToString(" • "),
                    )
                }

                if (memberChips.isNotEmpty()) {
                    item(key = "member_strip") {
                        MemberFilterChipsRow(
                            chips = memberChips,
                            selectedMember = memberFilter,
                            onSelectMember = { memberFilter = it },
                            palette = palette,
                        )
                    }
                }

                if (allocationSlices.isNotEmpty()) {
                    item(key = "allocation_card") {
                        AssetAllocationCard(
                            slices = allocationSlices,
                            totalValue = allocationSlices.sumOf { it.amount },
                            selectedKey = selectedAssetClass,
                            onSliceSelected = { selectedAssetClass = it },
                            onViewDetailsClick = { showAllocationDetailsSheet = true },
                            palette = palette,
                        )
                    }
                }

                item(key = "groups_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Asset Groups & Holdings",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = palette.textPrimary,
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = palette.elevatedBg,
                                border = BorderStroke(1.dp, palette.subtleBorder),
                            ) {
                                Text(
                                    text = "${assetGroups.size} groups",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textSecondary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (isFiltered) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = NegativeBg,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            selectedAssetClass = null
                                            memberFilter = "ALL"
                                        },
                                ) {
                                    Text(
                                        text = "Clear",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = palette.negativeText,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSummaryMode) EmeraldContainer.copy(alpha = if (palette.isDark) 0.9f else 0.14f) else palette.elevatedBg,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSummaryMode) EmeraldPrimary.copy(alpha = 0.5f) else palette.subtleBorder,
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { isSummaryMode = !isSummaryMode },
                            ) {
                                Text(
                                    text = if (isSummaryMode) "Summary" else "Detailed",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isSummaryMode) EmeraldBright else palette.textSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }

                if (assetGroups.isEmpty()) {
                    item(key = "empty_state") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = palette.cardBg,
                            border = BorderStroke(1.dp, palette.subtleBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "No investment holdings match the active filter",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.textPrimary,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = if (isOnline) "Pull down or tap refresh to fetch latest consolidated holdings." else "Connect to your finance-api server to sync investment holdings.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                } else {
                    items(assetGroups, key = { it.groupKey }) { group ->
                        val isExpanded = group.groupKey in expandedGroups || assetGroups.size == 1
                        AssetGroupExpandableCard(
                            group = group,
                            isExpanded = isExpanded,
                            onToggleExpand = {
                                expandedGroups = if (group.groupKey in expandedGroups) {
                                    expandedGroups - group.groupKey
                                } else {
                                    expandedGroups + group.groupKey
                                }
                            },
                            onHoldingClick = { selectedHolding = it },
                            palette = palette,
                        )
                    }
                }
            }
        }
    }

    selectedHolding?.let { holding ->
        HoldingDetailDialog(
            holding = holding,
            onDismiss = { selectedHolding = null },
        )
    }

    if (showAllocationDetailsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAllocationDetailsSheet = false },
            containerColor = palette.cardBg,
            contentColor = palette.textPrimary,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Investment Asset Allocation",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = palette.textPrimary,
                )
                Text(
                    text = if (memberFilter == "ALL") "All Members • Investments Only" else "$memberFilter • Investments Only",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
                HorizontalDivider(color = palette.subtleBorder)
                assetGroups.forEach { group ->
                    val dotColor = assetClassAccentColor(group.groupKey)
                    val pnlColor = if (group.totalPnl >= 0) palette.positiveText else palette.negativeText
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                selectedAssetClass = if (selectedAssetClass == group.groupKey) null else group.groupKey
                                showAllocationDetailsSheet = false
                            }
                            .padding(vertical = 8.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = group.title,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.textPrimary,
                            )
                            Text(
                                text = "${group.holdings.size} holdings • Cost ${PortfolioCalculator.formatCompactInr(group.totalCost, decimals = 1)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = PortfolioCalculator.formatIndianInr(group.totalMarketValue, withDecimals = false),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = palette.textPrimary,
                            )
                            Text(
                                text = "${PortfolioCalculator.formatCompactInr(group.totalPnl, decimals = 1, showSign = true)} (${PortfolioCalculator.formatPercent(group.totalPnlPct)})",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = pnlColor,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun PortfolioTopHeader(
    isOnline: Boolean,
    isRefreshing: Boolean,
    dbName: String,
    queueItems: List<SyncQueueEntity>,
    indices: List<MarketIndexEntity>,
    selectedIndexPos: Int,
    onSelectIndex: (Int) -> Unit,
    onRefreshClick: () -> Unit,
    onOpenSyncQueue: () -> Unit,
    palette: PortfolioPalette,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "refresh_spin")
    val spinAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "spin",
    )

    val pendingCount = queueItems.count { it.status == "PENDING" || it.status == "SYNCING" }
    val failedCount = queueItems.count { it.status == "FAILED" || it.status == "NEEDS_AUTH" || it.status == "NEEDS_VERIFY" }
    val (statusLabel, statusColor, statusBg) = when {
        failedCount > 0 -> Triple("$failedCount Failed", NegativeRed, NegativeBg)
        pendingCount > 0 -> Triple("$pendingCount Pending", WarningAmber, WarningBg)
        isOnline -> Triple("Online", EmeraldBright, PositiveBg)
        else -> Triple("Offline", palette.textSecondary, palette.elevatedBg)
    }

    var indexMenuExpanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color(0xFF064E3B), Color(0xFF0F241D)),
                            ),
                        )
                        .border(
                            width = 1.5.dp,
                            brush = Brush.sweepGradient(listOf(EmeraldPrimary, InfoCyan, EmeraldBright)),
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "HK",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                        ),
                        color = EmeraldBright,
                    )
                }

                Column {
                    Text(
                        text = "Portfolio",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.3).sp,
                        ),
                        color = palette.textPrimary,
                    )
                    Text(
                        text = if (isOnline) "Investments • Live" else "Investments • Cached",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isOnline) EmeraldBright else palette.textSecondary,
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = EmeraldContainer.copy(alpha = if (palette.isDark) 0.65f else 0.14f),
                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(enabled = !isRefreshing, onClick = onRefreshClick),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh live prices",
                        tint = if (palette.isDark) EmeraldBright else EmeraldPrimary,
                        modifier = Modifier
                            .size(20.dp)
                            .rotate(if (isRefreshing) spinAngle else 0f),
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = statusBg,
                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f)),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onOpenSyncQueue),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sync,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = statusColor,
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = palette.elevatedBg,
                border = BorderStroke(1.dp, palette.subtleBorder),
            ) {
                Text(
                    text = dbName,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = palette.textSecondary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }

            if (indices.isNotEmpty()) {
                val activeIdx = indices[selectedIndexPos.coerceIn(0, indices.lastIndex)]
                val activePct = indexPctChange(activeIdx)
                val idxColor = if (activePct >= 0) palette.positiveText else palette.negativeText
                Box {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = palette.elevatedBg,
                        border = BorderStroke(1.dp, palette.subtleBorder),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { indexMenuExpanded = true },
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = activeIdx.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.textPrimary,
                            )
                            Text(
                                text = String.format(Locale.US, "%.0f", activeIdx.value),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = palette.textSecondary,
                            )
                            Text(
                                text = PortfolioCalculator.formatPercent(activePct),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = idxColor,
                            )
                            Icon(
                                imageVector = Icons.Rounded.ArrowDropDown,
                                contentDescription = "Select index",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = indexMenuExpanded,
                        onDismissRequest = { indexMenuExpanded = false },
                    ) {
                        indices.forEachIndexed { idx, item ->
                            val itemPct = indexPctChange(item)
                            val itemColor = if (itemPct >= 0) palette.positiveText else palette.negativeText
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text("${item.label} (${String.format(Locale.US, "%.2f", item.value)})")
                                        Spacer(Modifier.width(12.dp))
                                        Text(
                                            text = PortfolioCalculator.formatPercent(itemPct),
                                            color = itemColor,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                },
                                onClick = {
                                    onSelectIndex(idx)
                                    indexMenuExpanded = false
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OfflineAndFreshnessBanner(
    isOnline: Boolean,
    lastSyncAt: Long?,
    errorMessage: String?,
    palette: PortfolioPalette,
) {
    val timeText = remember(lastSyncAt) {
        if (lastSyncAt != null) {
            SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date(lastSyncAt))
        } else {
            null
        }
    }
    val isWarning = !isOnline || errorMessage != null
    val bgColor = if (isWarning) WarningBg else palette.elevatedBg
    val borderColor = if (isWarning) WarningAmber.copy(alpha = 0.4f) else palette.subtleBorder
    val textColor = if (isWarning) (if (palette.isDark) WarningAmber else Color(0xFFB45309)) else palette.textSecondary

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!isOnline) {
                Icon(
                    imageVector = Icons.Rounded.CloudOff,
                    contentDescription = null,
                    tint = textColor,
                    modifier = Modifier.size(16.dp),
                )
            }
            val msg = when {
                errorMessage != null -> errorMessage
                !isOnline && timeText != null -> "Offline mode • Prices as of $timeText"
                !isOnline -> "Offline mode • Cached investments"
                timeText != null -> "Prices as of $timeText"
                else -> ""
            }
            Text(
                text = msg,
                style = MaterialTheme.typography.labelSmall,
                color = textColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HeroInvestmentCard(
    summary: PortfolioSummaryTotals,
    selectedTimeframe: HeroTimeframe,
    onSelectTimeframe: (HeroTimeframe) -> Unit,
    isFiltered: Boolean,
    activeFilterLabel: String,
) {
    val isDayPositive = summary.dayGain >= 0
    val dayColor = if (isDayPositive) EmeraldBright else NegativeRed
    val dayBg = if (isDayPositive) PositiveBg else NegativeBg

    val isTotalPositive = summary.totalPnl >= 0
    val totalColor = if (isTotalPositive) EmeraldBright else NegativeRed
    val totalBg = if (isTotalPositive) PositiveBg else NegativeBg

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF0B141A),
        border = BorderStroke(1.dp, Color(0xFF1E3A34)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color(0xFF0A1412), Color(0xFF0F241D), Color(0xFF0B151D)),
                        ),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0x4510B981), Color.Transparent),
                            center = Offset(size.width * 0.82f, size.height * 0.14f),
                            radius = size.maxDimension * 0.72f,
                        ),
                        center = Offset(size.width * 0.82f, size.height * 0.14f),
                        radius = size.maxDimension * 0.72f,
                    )
                }
                .padding(18.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (isFiltered) "Investments ($activeFilterLabel)" else "Current Investments",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFF94A3B8),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = dayBg,
                        border = BorderStroke(1.dp, dayColor.copy(alpha = 0.35f)),
                    ) {
                        Text(
                            text = "1D: ${PortfolioCalculator.formatCompactInr(summary.dayGain, decimals = 1, showSign = true)} (${PortfolioCalculator.formatPercent(summary.dayGainPct)})",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = dayColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                Text(
                    text = PortfolioCalculator.formatIndianInr(summary.currentValue, withDecimals = true),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                    ),
                    color = Color(0xFFF1F5F9),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "Invested",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF94A3B8),
                        )
                        Text(
                            text = PortfolioCalculator.formatIndianInr(summary.totalInvested, withDecimals = false),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = Color(0xFFE2E8F0),
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "Current",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF94A3B8),
                        )
                        Text(
                            text = PortfolioCalculator.formatIndianInr(summary.currentValue, withDecimals = false),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = Color(0xFFE2E8F0),
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selectedTimeframe.supported) totalBg else Color(0x1F64748B),
                    border = BorderStroke(
                        1.dp,
                        if (selectedTimeframe.supported) totalColor.copy(alpha = 0.28f) else Color(0x3364748B),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val xirrLabel = if (isFiltered) "PORTFOLIO XIRR (ALL)" else "XIRR"
                    val pillText = when (selectedTimeframe) {
                        HeroTimeframe.ONE_DAY -> {
                            "1D Return: ${PortfolioCalculator.formatIndianInr(summary.dayGain, withDecimals = false, showSign = true)} (${PortfolioCalculator.formatPercent(summary.dayGainPct)})"
                        }
                        HeroTimeframe.ALL -> {
                            "${PortfolioCalculator.formatIndianInr(summary.totalPnl, withDecimals = false, showSign = true)} (${PortfolioCalculator.formatPercent(summary.totalPnlPct)}) • $xirrLabel ${PortfolioCalculator.formatXirr(summary.xirr)}"
                        }
                        else -> "${selectedTimeframe.label}: -- (historical series unavailable)"
                    }
                    Text(
                        text = pillText,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = if (selectedTimeframe == HeroTimeframe.ONE_DAY) dayColor else if (selectedTimeframe == HeroTimeframe.ALL) totalColor else Color(0xFF94A3B8),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x660D1117))
                        .border(1.dp, Color(0xFF1F352E), RoundedCornerShape(12.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    HeroTimeframe.entries.forEach { tf ->
                        val selected = selectedTimeframe == tf
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(
                                    when {
                                        selected -> EmeraldPrimary.copy(alpha = 0.24f)
                                        else -> Color.Transparent
                                    },
                                )
                                .clickable(enabled = tf.supported) {
                                    onSelectTimeframe(tf)
                                }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = tf.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = when {
                                    selected -> EmeraldBright
                                    tf.supported -> Color(0xFFCBD5E1)
                                    else -> Color(0xFF475569)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MemberFilterChipsRow(
    chips: List<MemberInvestmentChip>,
    selectedMember: String,
    onSelectMember: (String) -> Unit,
    palette: PortfolioPalette,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val isAll = selectedMember == "ALL"
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (isAll) EmeraldPrimary.copy(alpha = 0.16f) else palette.cardBg,
            border = BorderStroke(1.dp, if (isAll) EmeraldPrimary else palette.subtleBorder),
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .clickable { onSelectMember("ALL") },
        ) {
            Text(
                text = "All",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (isAll) (if (palette.isDark) EmeraldBright else EmeraldPrimary) else palette.textSecondary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }

        chips.forEach { chip ->
            val selected = selectedMember == chip.memberId
            val accent = memberAccentColor(chip.memberId)
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (selected) accent.copy(alpha = 0.16f) else palette.cardBg,
                border = BorderStroke(1.dp, if (selected) accent else palette.subtleBorder),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable {
                        onSelectMember(if (selected) "ALL" else chip.memberId)
                    },
            ) {
                Row(
                    modifier = Modifier.padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = chip.initials.take(2),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = accent,
                        )
                    }
                    Text(
                        text = "${chip.displayName} ${PortfolioCalculator.formatCompactInr(chip.marketValue, decimals = 1)}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = if (selected) palette.textPrimary else palette.textSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun AssetAllocationCard(
    slices: List<AllocationSlice>,
    totalValue: Double,
    selectedKey: String?,
    onSliceSelected: (String?) -> Unit,
    onViewDetailsClick: () -> Unit,
    palette: PortfolioPalette,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, palette.subtleBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Asset Allocation",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = palette.textPrimary,
                )
                Text(
                    text = "View Details",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (palette.isDark) EmeraldBright else EmeraldPrimary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onViewDetailsClick)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }

            AllocationDonutChartSection(
                slices = slices,
                totalValue = totalValue,
                selectedKey = selectedKey,
                onSliceSelected = onSliceSelected,
                textPrimary = palette.textPrimary,
                textSecondary = palette.textSecondary,
                selectedRowBg = palette.elevatedBg,
                trackColor = palette.higherBg,
            )
        }
    }
}

@Composable
private fun AssetGroupExpandableCard(
    group: AssetGroupBucket,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onHoldingClick: (PortfolioHoldingRow) -> Unit,
    palette: PortfolioPalette,
) {
    val accent = assetClassAccentColor(group.groupKey)
    val pnlPositive = group.totalPnl >= 0
    val badgeColor = if (pnlPositive) palette.positiveText else palette.negativeText
    val badgeBg = if (pnlPositive) PositiveBg else NegativeBg

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, palette.subtleBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.14f))
                        .border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = groupIcon(group.groupKey),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = group.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${group.holdings.size} holdings • ${PortfolioCalculator.formatPercent(group.sharePct, showSign = false)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = PortfolioCalculator.formatIndianInr(group.totalMarketValue, withDecimals = false),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = palette.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = badgeBg,
                    ) {
                        Text(
                            text = "${PortfolioCalculator.formatCompactInr(group.totalPnl, decimals = 1, showSign = true)} (${PortfolioCalculator.formatPercent(group.totalPnlPct)})",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                Icon(
                    imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (isExpanded) "Collapse ${group.title}" else "Expand ${group.title}",
                    tint = palette.textMuted,
                    modifier = Modifier.size(20.dp),
                )
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HorizontalDivider(color = palette.subtleBorder)
                    group.holdings.forEach { row ->
                        HoldingRowItem(
                            row = row,
                            onClick = { onHoldingClick(row) },
                            palette = palette,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HoldingRowItem(
    row: PortfolioHoldingRow,
    onClick: () -> Unit,
    palette: PortfolioPalette,
) {
    val dayColor = if (row.dayGain >= 0) palette.positiveText else palette.negativeText
    val totalColor = if (row.totalPnl >= 0) palette.positiveText else palette.negativeText

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.elevatedBg,
        border = BorderStroke(1.dp, palette.subtleBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = row.shortName.ifBlank { row.security },
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildString {
                            append(row.symbol.ifBlank { row.assetClass })
                            if (row.member.isNotBlank()) append(" • ${row.member}")
                            if (row.accountLabel.isNotBlank()) append(" • ${row.accountLabel}")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = PortfolioCalculator.formatIndianInr(row.marketValue, withDecimals = false),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "LTP ${PortfolioCalculator.formatIndianInr(row.cmp, withDecimals = true)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = palette.textSecondary,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "${String.format(Locale.US, "%.2f", row.shares)} u @ ${PortfolioCalculator.formatIndianInr(row.avgPrice, withDecimals = true)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = palette.textMuted,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "1D ${PortfolioCalculator.formatPercent(row.dayGainPct)}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = dayColor,
                    )
                    Text(
                        text = "P&L ${PortfolioCalculator.formatPercent(row.totalPnlPct)}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = totalColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun HoldingDetailDialog(
    holding: PortfolioHoldingRow,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = holding.security.ifBlank { holding.symbol },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Symbol: ${holding.symbol}")
                Text("Asset Class: ${holding.assetClass}")
                Text("Member: ${holding.member.ifBlank { "Unassigned" }}")
                if (holding.accountLabel.isNotBlank()) Text("Account: ${holding.accountLabel}")
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text("Units: ${String.format(Locale.US, "%.4f", holding.shares)}")
                Text("Avg Cost: ${PortfolioCalculator.formatIndianInr(holding.avgPrice, withDecimals = true)}")
                Text("Invested: ${PortfolioCalculator.formatIndianInr(holding.totalCost, withDecimals = true)}")
                Text("LTP: ${PortfolioCalculator.formatIndianInr(holding.cmp, withDecimals = true)}")
                Text("Current Value: ${PortfolioCalculator.formatIndianInr(holding.marketValue, withDecimals = true)}")
                Text("Day's P&L: ${PortfolioCalculator.formatIndianInr(holding.dayGain, withDecimals = true, showSign = true)} (${PortfolioCalculator.formatPercent(holding.dayGainPct)})")
                Text("Total P&L: ${PortfolioCalculator.formatIndianInr(holding.totalPnl, withDecimals = true, showSign = true)} (${PortfolioCalculator.formatPercent(holding.totalPnlPct)})")
                Text("XIRR: ${PortfolioCalculator.formatXirr(holding.xirr)}")
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

private fun indexPctChange(item: MarketIndexEntity): Double {
    val chg = item.change ?: return 0.0
    val prev = item.prevClose
    return if (prev != null && prev > 0.0) (chg / prev) * 100.0 else chg
}

private fun memberAccentColor(memberId: String): Color = when (memberId.uppercase(Locale.ROOT)) {
    "HRK" -> Color(0xFF10B981)
    "AHK" -> Color(0xFF06B6D4)
    "SRK" -> Color(0xFFF59E0B)
    "JHK" -> Color(0xFF3B82F6)
    "SALONI" -> Color(0xFF8B5CF6)
    else -> EmeraldPrimary
}

private fun groupIcon(groupKey: String): ImageVector = when (groupKey) {
    "Equity" -> Icons.AutoMirrored.Rounded.ShowChart
    "Mutual Funds", "Index Funds" -> Icons.Rounded.PieChart
    "Fixed Deposits", "Bonds" -> Icons.Rounded.AccountBalance
    "Sovereign Gold Bonds" -> Icons.Rounded.Shield
    else -> Icons.AutoMirrored.Rounded.ShowChart
}
