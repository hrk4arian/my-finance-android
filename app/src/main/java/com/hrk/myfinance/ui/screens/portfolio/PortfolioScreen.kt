package com.hrk.myfinance.ui.screens.portfolio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.NumberFormat
import com.hrk.myfinance.AppContainer
import com.hrk.myfinance.data.local.entity.MarketIndexEntity
import com.hrk.myfinance.data.local.entity.SyncQueueEntity
import com.hrk.myfinance.data.repository.BhavcopyUploadOutcome
import com.hrk.myfinance.domain.AllocationSlice
import com.hrk.myfinance.domain.AssetGroupBucket
import com.hrk.myfinance.domain.MemberInvestmentChip
import com.hrk.myfinance.domain.PortfolioCalculator
import com.hrk.myfinance.domain.PortfolioSummaryTotals
import com.hrk.myfinance.sync.SyncScheduler
import com.hrk.myfinance.ui.components.AllocationDonutChartSection
import com.hrk.myfinance.ui.components.PortfolioLoadingSkeleton
import com.hrk.myfinance.ui.components.assetClassAccentColor
import com.hrk.myfinance.ui.theme.JetBrainsMono
import com.hrk.myfinance.ui.theme.NegativeBg
import com.hrk.myfinance.ui.theme.PortfolioEmeraldBright
import com.hrk.myfinance.ui.theme.PortfolioEmeraldPrimary
import com.hrk.myfinance.ui.theme.PortfolioPalette
import com.hrk.myfinance.ui.theme.PortfolioTypography
import com.hrk.myfinance.ui.theme.PositiveBg
import com.hrk.myfinance.ui.theme.rememberPortfolioPalette
import kotlinx.coroutines.launch
import java.util.Locale

private enum class PortfolioSubTab(val label: String) {
    OVERVIEW("Overview"),
    HOLDINGS("Holdings"),
    ANALYTICS("Analytics"),
}

private enum class HeroTimeframe(val label: String, val supported: Boolean) {
    ONE_DAY("1D", true),
    ONE_WEEK("1W", false),
    ONE_MONTH("1M", false),
    ONE_YEAR("1Y", false),
    THREE_YEARS("3Y", false),
    ALL("ALL", true),
}

@Composable
fun PortfolioScreen(
    container: AppContainer,
    dbName: String,
    isOnline: Boolean,
    queueItems: List<SyncQueueEntity> = emptyList(),
    onOpenSyncQueue: () -> Unit = {},
    onOpenFullLedger: (String, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme,
        typography = PortfolioTypography,
    ) {
        PortfolioScreenContent(
            container = container,
            dbName = dbName,
            isOnline = isOnline,
            onOpenFullLedger = onOpenFullLedger,
            modifier = modifier,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PortfolioScreenContent(
    container: AppContainer,
    dbName: String,
    isOnline: Boolean,
    onOpenFullLedger: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = rememberPortfolioPalette()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val holdings by container.portfolioRepository.observeHoldings(dbName).collectAsState(initial = emptyList())
    val rawIndices by container.portfolioRepository.observeIndices(dbName).collectAsState(initial = emptyList())
    val indices = remember(rawIndices) {
        val order = listOf("NIFTY 50", "SENSEX", "NIFTY MIDCAP 100", "NIFTY SMALLCAP 100")
        rawIndices.sortedBy { item ->
            val pos = order.indexOf(item.label)
            if (pos >= 0) pos else Int.MAX_VALUE
        }
    }
    val serverXirr by container.portfolioRepository.observePortfolioXirr(dbName).collectAsState(initial = null)
    val allDbTxns by container.financeRepository.observeAllTransactions(dbName).collectAsState(initial = emptyList())

    var subTab by rememberSaveable { mutableStateOf(PortfolioSubTab.OVERVIEW) }
    var activeDetailGroup by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedAssetClass by remember { mutableStateOf<String?>(null) }
    var memberFilter by remember { mutableStateOf("ALL") }
    var selectedTimeframe by remember { mutableStateOf(HeroTimeframe.ALL) }
    var isRefreshing by remember { mutableStateOf(false) }
    var isUploadingBhavcopy by remember { mutableStateOf(false) }
    var refreshError by remember { mutableStateOf<String?>(null) }
    var selectedIndexPos by remember { mutableIntStateOf(0) }

    val bhavcopyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isUploadingBhavcopy = true
            val stagedRes = container.bhavcopyRepository.stageBhavcopyUri(dbName, uri)
            stagedRes.onFailure { err ->
                snackbarHostState.showSnackbar(err.message ?: "Unable to read Bhavcopy file")
            }.onSuccess { staged ->
                when (val outcome = container.bhavcopyRepository.uploadOrQueueBhavcopy(dbName, staged, isOnline)) {
                    is BhavcopyUploadOutcome.Uploaded -> {
                        val dateNote = outcome.tradeDate?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                        snackbarHostState.showSnackbar("Bhavcopy applied: ${outcome.updatedCount} symbols updated$dateNote")
                    }
                    is BhavcopyUploadOutcome.Queued -> {
                        SyncScheduler.enqueueSync(context)
                        snackbarHostState.showSnackbar(outcome.message)
                    }
                    is BhavcopyUploadOutcome.Failed -> {
                        snackbarHostState.showSnackbar(outcome.message)
                    }
                }
            }
            isUploadingBhavcopy = false
        }
    }

    val launchBhavcopyPicker: () -> Unit = {
        bhavcopyLauncher.launch(
            arrayOf(
                "text/csv",
                "text/comma-separated-values",
                "application/csv",
                "application/zip",
                "*/*",
            ),
        )
    }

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
    val (summary, rows) = remember(holdings, selectedAssetClass, memberFilter, serverXirr) {
        PortfolioCalculator.compute(
            holdings = holdings,
            assetClassFilter = selectedAssetClass ?: "ALL",
            memberFilter = memberFilter,
            accountFilter = "ALL",
            isSummaryMode = false,
            serverPortfolioXirr = serverXirr,
        )
    }
    val assetGroups = remember(rows) {
        PortfolioCalculator.computeAssetGroups(rows)
    }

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

    val triggerEquityNseMcpRefresh: () -> Unit = {
        scope.launch {
            isRefreshing = true
            refreshError = null
            if (isOnline) {
                val res = container.portfolioRepository.refreshEquityNseMcp(dbName)
                res.onSuccess {
                    snackbarHostState.showSnackbar("NSE Live MCP prices refreshed")
                }.onFailure { err ->
                    val msg = err.message ?: "NSE Live MCP refresh failed"
                    refreshError = msg
                    snackbarHostState.showSnackbar(msg)
                }
            } else {
                val msg = "Offline — cannot refresh NSE Live MCP prices"
                refreshError = msg
                snackbarHostState.showSnackbar(msg)
            }
            isRefreshing = false
        }
    }

    if (activeDetailGroup != null) {
        val memberFilteredHoldings = remember(holdings, memberFilter) {
            if (memberFilter == "ALL") {
                holdings
            } else {
                holdings.filter { it.member.trim().ifEmpty { "Unassigned" } == memberFilter }
            }
        }
        Box(modifier = modifier.fillMaxSize()) {
            val availableGroups = remember(memberFilteredHoldings) {
                PortfolioCalculator.computeAssetGroups(
                    PortfolioCalculator.compute(
                        holdings = memberFilteredHoldings,
                        isSummaryMode = false,
                    ).second,
                ).map { it.groupKey }
            }
            PortfolioGroupDetailScreen(
                assetGroup = activeDetailGroup!!,
                groupTitle = activeDetailGroup!!,
                holdings = memberFilteredHoldings,
                availableGroups = availableGroups,
                onSelectGroup = { activeDetailGroup = it },
                dbName = dbName,
                isOnline = isOnline,
                transactions = allDbTxns,
                isLiveUpdating = isRefreshing,
                onTriggerLiveUpdate = if (activeDetailGroup == "Equity") triggerEquityNseMcpRefresh else triggerLivePriceRefresh,
                onNavigateBack = { activeDetailGroup = null },
                palette = palette,
                isUploadingBhavcopy = isUploadingBhavcopy,
                onUploadBhavcopyClick = launchBhavcopyPicker,
                onOpenFullLedger = onOpenFullLedger,
                onLoadHoldingHistory = { row, selectedAccName ->
                    val accountId = selectedAccName?.let { name ->
                        memberFilteredHoldings.firstOrNull { it.accountName == name }?.accountId
                    }
                    container.portfolioRepository.getSecurityHistory(
                        dbName = dbName,
                        security = row.instrumentName,
                        accountId = accountId,
                        isOnline = isOnline,
                    )
                },
                onShowMessage = { msg ->
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                },
                modifier = Modifier.fillMaxSize(),
            )
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        return
    }

    val isFiltered = memberFilter != "ALL" || selectedAssetClass != null

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.screenBg),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PortfolioTopHeader(
                    isOnline = isOnline,
                    isRefreshing = isRefreshing,
                    indices = indices,
                    selectedIndexPos = selectedIndexPos,
                    onSelectIndex = { selectedIndexPos = it },
                    onRefreshClick = triggerLivePriceRefresh,
                    palette = palette,
                )

                PortfolioControlsRow(
                    activeTab = subTab,
                    onSelectTab = { subTab = it },
                    memberChips = memberChips,
                    selectedMember = memberFilter,
                    onSelectMember = { memberFilter = it },
                    palette = palette,
                )
            }

        when (subTab) {
            PortfolioSubTab.OVERVIEW -> {
                PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = triggerPullRefresh,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (isRefreshing && holdings.isEmpty()) {
                        PortfolioLoadingSkeleton(
                            palette = palette,
                            modifier = Modifier.widthIn(max = 720.dp),
                        )
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = 720.dp),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (!refreshError.isNullOrBlank()) {
                                    item(key = "error_banner") {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = NegativeBg,
                                            border = BorderStroke(1.dp, palette.negativeText.copy(alpha = 0.35f)),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(
                                                text = refreshError.orEmpty(),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = palette.negativeText,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            )
                                        }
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

                                if (allocationSlices.isNotEmpty()) {
                                    item(key = "allocation_card") {
                                        AssetAllocationCard(
                                            slices = allocationSlices,
                                            totalValue = allocationSlices.sumOf { it.amount },
                                            selectedKey = selectedAssetClass,
                                            onSliceSelected = { selectedAssetClass = it },
                                            onViewDetailsClick = {
                                                val targetGroup = selectedAssetClass ?: assetGroups.firstOrNull()?.groupKey
                                                if (targetGroup != null) {
                                                    activeDetailGroup = targetGroup
                                                } else {
                                                    subTab = PortfolioSubTab.HOLDINGS
                                                }
                                            },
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
                                                color = palette.cardBg,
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
                                    }
                                }

                                if (assetGroups.isEmpty()) {
                                    item(key = "empty_state") {
                                        Surface(
                                            shape = RoundedCornerShape(18.dp),
                                            color = palette.cardBg,
                                            border = BorderStroke(1.dp, palette.subtleBorder),
                                            shadowElevation = 1.dp,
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
                                        AssetGroupSummaryCard(
                                            group = group,
                                            onClick = { activeDetailGroup = group.groupKey },
                                            palette = palette,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            PortfolioSubTab.HOLDINGS -> {
                PortfolioHoldingsView(
                    holdings = holdings,
                    memberChips = memberChips,
                    selectedMember = memberFilter,
                    onSelectMember = { memberFilter = it },
                    selectedCategory = selectedAssetClass,
                    onSelectCategory = { selectedAssetClass = it },
                    palette = palette,
                    modifier = Modifier.weight(1f),
                )
            }

            PortfolioSubTab.ANALYTICS -> {
                PortfolioAnalyticsView(
                    holdings = holdings,
                    allocationSlices = allocationSlices,
                    serverXirr = serverXirr,
                    onSelectMember = { mem ->
                        memberFilter = mem
                        subTab = PortfolioSubTab.OVERVIEW
                    },
                    palette = palette,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Composable
private fun PortfolioTopHeader(
    isOnline: Boolean,
    isRefreshing: Boolean,
    indices: List<MarketIndexEntity>,
    selectedIndexPos: Int,
    onSelectIndex: (Int) -> Unit,
    onRefreshClick: () -> Unit,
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

    var indexMenuExpanded by remember { mutableStateOf(false) }

    val indexNumberFormatter = remember {
        NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = 1
            maximumFractionDigits = 1
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF065F46))
                    .border(1.5.dp, Color(0xFF10B981), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "HK",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.4.sp,
                    ),
                    color = Color.White,
                )
            }

            Column {
                Text(
                    text = "Portfolio",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp,
                    ),
                    color = palette.textPrimary,
                    maxLines = 1,
                )
                Text(
                    text = if (isOnline) "Investments • Live" else "Investments • Cached",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    color = if (isOnline) palette.positiveText else palette.textSecondary,
                    maxLines = 1,
                )
            }
        }

        if (indices.isNotEmpty()) {
            Box(
                modifier = Modifier.padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xFF111827),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { indexMenuExpanded = !indexMenuExpanded },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Index",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                            ),
                            color = Color.White,
                            maxLines = 1,
                        )
                        Icon(
                            imageVector = if (indexMenuExpanded) {
                                Icons.Rounded.KeyboardArrowUp
                            } else {
                                Icons.Rounded.KeyboardArrowDown
                            },
                            contentDescription = "Market indices",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                DropdownMenu(
                    expanded = indexMenuExpanded,
                    onDismissRequest = { indexMenuExpanded = false },
                    containerColor = palette.cardBg,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, palette.subtleBorder),
                    modifier = Modifier.widthIn(min = 320.dp),
                ) {
                    indices.forEachIndexed { idx, item ->
                        val chg = item.change
                        val itemPct = indexPctChange(item)
                        val isUp = (chg ?: 0.0) >= 0.0
                        val itemColor = if (isUp) palette.positiveText else palette.negativeText
                        val arrow = if (isUp) "▲" else "▼"
                        val changeText = if (chg != null) {
                            val sign = if (chg > 0.0) "+" else ""
                            "$arrow $sign${String.format(Locale.US, "%.2f", chg)} (${PortfolioCalculator.formatPercent(itemPct)})"
                        } else {
                            "--"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectIndex(idx)
                                    indexMenuExpanded = false
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                ),
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = indexNumberFormatter.format(item.value),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = palette.textPrimary,
                                maxLines = 1,
                            )
                            Text(
                                text = changeText,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = if (chg != null) itemColor else palette.textMuted,
                                maxLines = 1,
                            )
                        }
                        if (idx < indices.lastIndex) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = palette.subtleBorder.copy(alpha = 0.65f),
                            )
                        }
                    }

                    HorizontalDivider(
                        thickness = 1.dp,
                        color = palette.subtleBorder,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.screenBg.copy(alpha = 0.55f))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "NSE MCP • BSE/MC",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.sp,
                            ),
                            color = palette.textMuted,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    indexMenuExpanded = false
                                    onRefreshClick()
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh indices",
                                tint = palette.textPrimary,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = "Refresh",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                ),
                                color = palette.textPrimary,
                            )
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Surface(
                shape = CircleShape,
                color = palette.cardBg,
                border = BorderStroke(1.dp, palette.subtleBorder),
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(enabled = !isRefreshing, onClick = onRefreshClick),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh live prices",
                        tint = palette.positiveText,
                        modifier = Modifier
                            .size(18.dp)
                            .rotate(if (isRefreshing) spinAngle else 0f),
                    )
                }
            }
        }
    }
}

@Composable
private fun PortfolioControlsRow(
    activeTab: PortfolioSubTab,
    onSelectTab: (PortfolioSubTab) -> Unit,
    memberChips: List<MemberInvestmentChip>,
    selectedMember: String,
    onSelectMember: (String) -> Unit,
    palette: PortfolioPalette,
) {
    var memberMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(palette.cardBg)
                .border(1.dp, palette.subtleBorder, RoundedCornerShape(12.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            PortfolioSubTab.entries.forEach { tab ->
                val selected = activeTab == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(
                            if (selected) {
                                if (palette.isDark) PortfolioEmeraldPrimary.copy(alpha = 0.24f) else Color(0xFF064E3B)
                            } else {
                                Color.Transparent
                            },
                        )
                        .clickable { onSelectTab(tab) }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = when {
                            selected && palette.isDark -> PortfolioEmeraldBright
                            selected -> Color.White
                            else -> palette.textSecondary
                        },
                        maxLines = 1,
                    )
                }
            }
        }

        Box {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = palette.cardBg,
                border = BorderStroke(1.dp, palette.subtleBorder),
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { memberMenuExpanded = true },
            ) {
                Row(
                    modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = if (selectedMember == "ALL") "Member: All" else "Member: $selectedMember",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.textPrimary,
                        maxLines = 1,
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Filter by member",
                        tint = palette.textSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            DropdownMenu(
                expanded = memberMenuExpanded,
                onDismissRequest = { memberMenuExpanded = false },
            ) {
                DropdownMenuItem(
                    text = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "All Members",
                                fontWeight = if (selectedMember == "ALL") FontWeight.Bold else FontWeight.Normal,
                            )
                            if (selectedMember == "ALL") {
                                Spacer(Modifier.width(12.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = palette.positiveText,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    },
                    onClick = {
                        onSelectMember("ALL")
                        memberMenuExpanded = false
                    },
                )
                memberChips.forEach { chip ->
                    val isSelected = selectedMember == chip.memberId
                    DropdownMenuItem(
                        text = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${chip.displayName}  ${PortfolioCalculator.formatCompactInr(chip.marketValue, decimals = 1)}",
                                    fontFamily = JetBrainsMono,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                )
                                if (isSelected) {
                                    Spacer(Modifier.width(12.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = palette.positiveText,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        },
                        onClick = {
                            onSelectMember(chip.memberId)
                            memberMenuExpanded = false
                        },
                    )
                }
            }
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
    Surface(
        shape = RoundedCornerShape(22.dp),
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
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (isFiltered) "Investments ($activeFilterLabel)" else "Current Investments",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = Color(0xFFD1FAE5),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.16f),
                    ) {
                        Text(
                            text = "1D: ${PortfolioCalculator.formatCompactInr(summary.dayGain, decimals = 1, showSign = true)} (${PortfolioCalculator.formatPercent(summary.dayGainPct)})",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                Text(
                    text = PortfolioCalculator.formatIndianInr(summary.currentValue, withDecimals = true),
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontSize = 26.sp,
                        lineHeight = 32.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = Color.White,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "Invested",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFD1FAE5),
                        )
                        Text(
                            text = PortfolioCalculator.formatIndianInr(summary.totalInvested, withDecimals = false),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = Color.White,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "Current",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFD1FAE5),
                        )
                        Text(
                            text = PortfolioCalculator.formatIndianInr(summary.currentValue, withDecimals = false),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = Color.White,
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.16f),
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
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.18f))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    HeroTimeframe.entries.forEach { tf ->
                        val selected = selectedTimeframe == tf
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (selected) Color.White else Color.Transparent,
                                )
                                .clickable(enabled = tf.supported) {
                                    onSelectTimeframe(tf)
                                }
                                .padding(vertical = 5.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = tf.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = when {
                                    selected -> Color(0xFF065F46)
                                    tf.supported -> Color.White
                                    else -> Color.White.copy(alpha = 0.42f)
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
        shadowElevation = 2.dp,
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
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = palette.positiveText,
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
private fun AssetGroupSummaryCard(
    group: AssetGroupBucket,
    onClick: () -> Unit,
    palette: PortfolioPalette,
) {
    val accent = assetClassAccentColor(group.groupKey)
    val pnlPositive = group.totalPnl >= 0
    val badgeColor = if (pnlPositive) palette.positiveText else palette.negativeText
    val badgeBg = if (pnlPositive) PositiveBg else NegativeBg

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, palette.subtleBorder),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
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
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${group.holdings.size} holdings • ${PortfolioCalculator.formatPercent(group.sharePct, showSign = false)} share",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = PortfolioCalculator.formatIndianInr(group.totalMarketValue, withDecimals = false),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.5.sp,
                    ),
                    color = palette.textPrimary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = badgeBg,
                ) {
                    Text(
                        text = "${PortfolioCalculator.formatCompactInr(group.totalPnl, decimals = 1, showSign = true)} (${PortfolioCalculator.formatPercent(group.totalPnlPct)})",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                        ),
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Open ${group.title} details",
                tint = palette.textMuted,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private fun indexPctChange(item: MarketIndexEntity): Double {
    val chg = item.change ?: return 0.0
    val prev = item.prevClose
    return if (prev != null && prev > 0.0) (chg / prev) * 100.0 else chg
}

private fun groupIcon(groupKey: String): ImageVector = when (groupKey) {
    "Equity" -> Icons.AutoMirrored.Rounded.ShowChart
    "Mutual Funds", "Index Funds" -> Icons.Rounded.PieChart
    "Fixed Deposits", "Bonds" -> Icons.Rounded.AccountBalance
    "Sovereign Gold Bonds" -> Icons.Rounded.Shield
    else -> Icons.AutoMirrored.Rounded.ShowChart
}
