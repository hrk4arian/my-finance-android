package com.hrk.myfinance.ui.screens.portfolio

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hrk.myfinance.data.local.entity.PortfolioHoldingEntity
import com.hrk.myfinance.data.local.entity.TransactionEntity
import com.hrk.myfinance.domain.DrillDownHoldingRow
import com.hrk.myfinance.domain.GroupDetailSortOption
import com.hrk.myfinance.domain.HoldingTransactionItem
import com.hrk.myfinance.domain.MoneyMath
import com.hrk.myfinance.domain.PnlDisplayMode
import com.hrk.myfinance.domain.PortfolioCalculator
import com.hrk.myfinance.domain.RightMetricMode
import com.hrk.myfinance.ui.navigation.LocalNavBarCollapsed
import com.hrk.myfinance.ui.theme.BadgeNegativeSolid
import com.hrk.myfinance.ui.theme.BadgePositiveSolid
import com.hrk.myfinance.ui.theme.JetBrainsMono
import com.hrk.myfinance.ui.theme.PlusJakartaSans
import com.hrk.myfinance.ui.theme.PortfolioEmeraldBright
import com.hrk.myfinance.ui.theme.PortfolioEmeraldPrimary
import com.hrk.myfinance.ui.theme.PortfolioPalette
import java.util.Locale
import kotlin.math.abs

private enum class GroupDetailGroupBy(val label: String) {
    ASSET_CLASS("Asset Class"),
    BROKER_ACCOUNT("Broker / Account"),
    INDEX_CATEGORY("Index Category"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PortfolioGroupDetailScreen(
    assetGroup: String,
    groupTitle: String,
    holdings: List<PortfolioHoldingEntity>,
    isLiveUpdating: Boolean,
    onTriggerLiveUpdate: () -> Unit,
    onNavigateBack: () -> Unit,
    palette: PortfolioPalette,
    modifier: Modifier = Modifier,
    availableGroups: List<String> = emptyList(),
    onSelectGroup: (String) -> Unit = {},
    dbName: String = "custom_quicken_fy26_27",
    isOnline: Boolean = true,
    transactions: List<TransactionEntity> = emptyList(),
    isUploadingBhavcopy: Boolean = false,
    onUploadBhavcopyClick: (() -> Unit)? = null,
    onOpenFullLedger: (String, String) -> Unit = { _, _ -> },
    onLoadHoldingHistory: (suspend (DrillDownHoldingRow, String?) -> List<HoldingTransactionItem>)? = null,
    onShowMessage: (String) -> Unit = {},
) {
    var selectedAccount by rememberSaveable(assetGroup) { mutableStateOf<String?>(null) }
    var expandedRowId by rememberSaveable(assetGroup) { mutableStateOf<String?>(null) }
    var expandedHistory by remember { mutableStateOf<List<HoldingTransactionItem>>(emptyList()) }
    var isLoadingHistory by remember { mutableStateOf(false) }
    var searchVisible by rememberSaveable(assetGroup) { mutableStateOf(false) }
    var searchQuery by rememberSaveable(assetGroup) { mutableStateOf("") }
    var pnlMode by rememberSaveable(assetGroup) { mutableStateOf(PnlDisplayMode.DAYS_PNL) }
    var rightMetricMode by rememberSaveable(assetGroup) {
        mutableStateOf(RightMetricMode.LATEST_VALUE)
    }
    var sortOption by rememberSaveable(assetGroup) { mutableStateOf(GroupDetailSortOption.NAME) }
    var groupByMode by rememberSaveable(assetGroup) { mutableStateOf(GroupDetailGroupBy.ASSET_CLASS) }
    var showSortSheet by remember { mutableStateOf(false) }
    val collapsedGroups = remember { mutableStateMapOf<String, Boolean>() }

    val groupHoldings = remember(holdings, assetGroup) {
        holdings.filter { PortfolioCalculator.classifyAssetClass(it.accountType) == assetGroup }
    }
    val availableAccounts = remember(groupHoldings) {
        groupHoldings.map { it.accountName }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val activeAccount = if (selectedAccount != null && selectedAccount in availableAccounts) {
        selectedAccount
    } else {
        null
    }

    val tableRows = remember(groupHoldings, assetGroup, activeAccount, sortOption, searchQuery) {
        val base = PortfolioCalculator.buildDrillDownRows(
            holdings = groupHoldings,
            assetGroup = assetGroup,
            selectedAccount = activeAccount,
            sortOption = sortOption,
        )
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) {
            base
        } else {
            base.filter { row ->
                row.instrumentName.lowercase(Locale.ROOT).contains(q) ||
                    row.symbol.lowercase(Locale.ROOT).contains(q) ||
                    row.accountLabel.lowercase(Locale.ROOT).contains(q)
            }
        }
    }

    val totalValue = remember(tableRows) {
        MoneyMath.fromPaise(tableRows.sumOf { MoneyMath.toPaise(it.currentValue) })
    }
    val totalInvested = remember(tableRows) {
        MoneyMath.fromPaise(tableRows.sumOf { MoneyMath.toPaise(it.investedAmount) })
    }
    val totalDayChange = remember(tableRows) {
        MoneyMath.fromPaise(tableRows.sumOf { MoneyMath.toPaise(it.dayChangeAmount) })
    }
    val totalDayChangePct = remember(totalValue, totalDayChange) {
        val prev = totalValue - totalDayChange
        if (abs(prev) > 0.001 && totalDayChange != 0.0) {
            (totalDayChange / abs(prev)) * 100.0
        } else {
            0.0
        }
    }
    val totalUnrealisedGain = remember(tableRows) {
        MoneyMath.fromPaise(tableRows.sumOf { MoneyMath.toPaise(it.unrealisedGain) })
    }
    val totalUnrealisedPct = remember(totalInvested, totalUnrealisedGain) {
        if (abs(totalInvested) > 0.001) (totalUnrealisedGain / totalInvested) * 100.0 else 0.0
    }
    val groupedSections = remember(tableRows, groupByMode, assetGroup) {
        val grouped = tableRows.groupBy { row ->
            when (groupByMode) {
                GroupDetailGroupBy.ASSET_CLASS -> assetGroup.uppercase(Locale.ROOT)
                GroupDetailGroupBy.BROKER_ACCOUNT -> row.accountLabel.ifBlank { "Multi-Account" }.uppercase(Locale.ROOT)
                GroupDetailGroupBy.INDEX_CATEGORY -> row.classification.ifBlank { assetGroup }.uppercase(Locale.ROOT)
            }
        }
        grouped.entries
            .map { (title, list) ->
                val sumPaise = list.sumOf { MoneyMath.toPaise(it.currentValue) }
                Triple(title, MoneyMath.fromPaise(sumPaise), list)
            }
            .sortedByDescending { it.second }
    }

    LaunchedEffect(expandedRowId, activeAccount, tableRows) {
        val id = expandedRowId
        if (id == null) {
            expandedHistory = emptyList()
            isLoadingHistory = false
            return@LaunchedEffect
        }
        val row = tableRows.firstOrNull { it.rowId == id } ?: return@LaunchedEffect
        if (onLoadHoldingHistory != null) {
            isLoadingHistory = true
            expandedHistory = onLoadHoldingHistory(row, activeAccount)
            isLoadingHistory = false
        } else {
            expandedHistory = PortfolioCalculator.extractHoldingTransactions(row, groupHoldings, transactions)
            isLoadingHistory = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.drillDownBg),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp),
        ) {
            GroupDetailTopBar(
                assetGroup = assetGroup,
                groupTitle = groupTitle,
                availableGroups = availableGroups.ifEmpty { listOf(assetGroup) },
                onSelectGroup = onSelectGroup,
                dbName = dbName,
                isOnline = isOnline,
                totalValue = totalValue,
                dayChange = if (pnlMode == PnlDisplayMode.DAYS_PNL) totalDayChange else totalUnrealisedGain,
                dayChangePercent = if (pnlMode == PnlDisplayMode.DAYS_PNL) totalDayChangePct else totalUnrealisedPct,
                onBackClick = onNavigateBack,
                palette = palette,
            )

            SingleRowToolbar(
                assetGroup = assetGroup,
                accounts = availableAccounts,
                selectedAccount = activeAccount,
                onSelectAccount = { selectedAccount = it },
                groupByMode = groupByMode,
                onSelectGroupBy = { groupByMode = it },
                isLiveUpdating = isLiveUpdating,
                onTriggerLiveUpdate = onTriggerLiveUpdate,
                isUploadingBhavcopy = isUploadingBhavcopy,
                onUploadBhavcopyClick = onUploadBhavcopyClick,
                searchVisible = searchVisible,
                onToggleSearch = {
                    searchVisible = !searchVisible
                    if (!searchVisible) searchQuery = ""
                },
                palette = palette,
            )

            GroupDetailTableHeader(
                leftColumnTitle = if (assetGroup == "Equity") "Company" else "Instrument",
                pnlMode = pnlMode,
                rightMetricMode = rightMetricMode,
                onTogglePnlMode = { pnlMode = pnlMode.toggle() },
                onCycleRightMetric = { rightMetricMode = rightMetricMode.next() },
                palette = palette,
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                if (tableRows.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "No holdings in this group",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = if (searchVisible) PaddingValues(top = 56.dp, bottom = 12.dp) else PaddingValues(bottom = 12.dp),
                    ) {
                        if (groupedSections.isNotEmpty()) {
                            groupedSections.forEach { (groupName, groupTotal, sectionRows) ->
                                val isCollapsed = collapsedGroups[groupName] == true
                                item(key = "sec_hdr_${groupByMode.name}_$groupName") {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = palette.cardBg,
                                        border = BorderStroke(1.dp, if (palette.isDark) palette.subtleBorder else Color(0xFFCBD5E1)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 4.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { collapsedGroups[groupName] = !isCollapsed },
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Icon(
                                                    imageVector = if (isCollapsed) Icons.AutoMirrored.Rounded.KeyboardArrowRight else Icons.Rounded.KeyboardArrowDown,
                                                    contentDescription = null,
                                                    tint = if (palette.isDark) palette.textPrimary else Color(0xFF1E293B),
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Text(
                                                    text = "$groupName (${sectionRows.size})",
                                                    fontFamily = PlusJakartaSans,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (palette.isDark) palette.textPrimary else Color(0xFF1E293B),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            Text(
                                                text = PortfolioCalculator.formatIndianInr(groupTotal, withDecimals = false),
                                                fontFamily = JetBrainsMono,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (palette.isDark) PortfolioEmeraldBright else Color(0xFF047857),
                                            )
                                        }
                                    }
                                }
                                if (!isCollapsed) {
                                    items(
                                        items = sectionRows,
                                        key = { "${groupName}_${it.rowId}" },
                                    ) { row ->
                                        val isExpanded = expandedRowId == row.rowId
                                        val weightPct = if (totalValue > 0.0) (row.currentValue / totalValue) * 100.0 else 0.0
                                        val txItems = if (isExpanded) expandedHistory else emptyList()
                                        val targetLedger = remember(row, groupHoldings, activeAccount) {
                                            activeAccount
                                                ?: groupHoldings.firstOrNull {
                                                    it.security.equals(row.instrumentName, ignoreCase = true) ||
                                                        it.symbol.equals(row.symbol, ignoreCase = true)
                                                }?.accountName
                                                ?: row.accountLabel
                                        }
                                        HoldingTableRow(
                                            row = row,
                                            weightPct = weightPct,
                                            pnlMode = pnlMode,
                                            rightMetricMode = rightMetricMode,
                                            isExpanded = isExpanded,
                                            isLoadingHistory = isExpanded && isLoadingHistory,
                                            txItems = txItems,
                                            onToggleExpand = {
                                                expandedRowId = if (isExpanded) null else row.rowId
                                            },
                                            onFundamentalsClick = {
                                                onShowMessage("Fundamentals for ${row.instrumentName} coming soon")
                                            },
                                            onOpenFullLedgerClick = {
                                                val searchSym = row.symbol.substringAfter(':').substringBefore('.').ifBlank { row.instrumentName }
                                                onOpenFullLedger(targetLedger, searchSym)
                                            },
                                            palette = palette,
                                        )
                                        HorizontalDivider(
                                            color = palette.drillDownDivider,
                                            thickness = 1.dp,
                                        )
                                    }
                                }
                            }
                        } else {
                            items(
                                items = tableRows,
                                key = { it.rowId },
                            ) { row ->
                                val isExpanded = expandedRowId == row.rowId
                                val weightPct = if (totalValue > 0.0) (row.currentValue / totalValue) * 100.0 else 0.0
                                val txItems = if (isExpanded) expandedHistory else emptyList()
                                val targetLedger = remember(row, groupHoldings, activeAccount) {
                                    activeAccount
                                        ?: groupHoldings.firstOrNull {
                                            it.security.equals(row.instrumentName, ignoreCase = true) ||
                                                it.symbol.equals(row.symbol, ignoreCase = true)
                                        }?.accountName
                                        ?: row.accountLabel
                                }
                                HoldingTableRow(
                                    row = row,
                                    weightPct = weightPct,
                                    pnlMode = pnlMode,
                                    rightMetricMode = rightMetricMode,
                                    isExpanded = isExpanded,
                                    isLoadingHistory = isExpanded && isLoadingHistory,
                                    txItems = txItems,
                                    onToggleExpand = {
                                        expandedRowId = if (isExpanded) null else row.rowId
                                    },
                                    onFundamentalsClick = {
                                        onShowMessage("Fundamentals for ${row.instrumentName} coming soon")
                                    },
                                    onOpenFullLedgerClick = {
                                        val searchSym = row.symbol.substringAfter(':').substringBefore('.').ifBlank { row.instrumentName }
                                        onOpenFullLedger(targetLedger, searchSym)
                                    },
                                    palette = palette,
                                )
                                HorizontalDivider(
                                    color = palette.drillDownDivider,
                                    thickness = 1.dp,
                                )
                            }
                        }
                    }
                }

                if (searchVisible) {
                    FloatingSearchPill(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        onClose = {
                            searchQuery = ""
                            searchVisible = false
                        },
                        palette = palette,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }

            GroupDetailStickyFooter(
                totalValue = totalValue,
                pnlMode = pnlMode,
                totalDayChange = totalDayChange,
                totalDayChangePct = totalDayChangePct,
                totalUnrealisedGain = totalUnrealisedGain,
                totalUnrealisedPct = totalUnrealisedPct,
                selectedSort = sortOption,
                onSelectSort = { sortOption = it },
                palette = palette,
            )
        }
    }

    if (showSortSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSortSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = palette.drillDownSheetBg,
            contentColor = palette.textPrimary,
            dragHandle = null,
        ) {
            SortByBottomSheetContent(
                selectedSort = sortOption,
                onSelectSort = { chosen ->
                    sortOption = chosen
                    showSortSheet = false
                },
                onClose = { showSortSheet = false },
                palette = palette,
            )
        }
    }
}

@Composable
private fun GroupDetailTopBar(
    assetGroup: String,
    groupTitle: String,
    availableGroups: List<String>,
    onSelectGroup: (String) -> Unit,
    dbName: String,
    isOnline: Boolean,
    totalValue: Double,
    dayChange: Double,
    dayChangePercent: Double,
    onBackClick: () -> Unit,
    palette: PortfolioPalette,
) {
    val isDayPositive = dayChange >= 0.0
    val pillBg = if (isDayPositive) Color(0xFF047857) else BadgeNegativeSolid
    val emeraldBorder = if (palette.isDark) PortfolioEmeraldPrimary else Color(0xFF065F46)
    val cardBorder = if (palette.isDark) palette.subtleBorder else Color(0xFFCBD5E1)
    var groupMenuExpanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, cardBorder),
        shadowElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            // Core Heading Row: Back + Equity ⌄ on left, Total + P&L pill on right
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Portfolio",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(19.dp),
                        )
                    }

                    Box {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = palette.cardBg,
                            border = BorderStroke(1.dp, emeraldBorder),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { groupMenuExpanded = true },
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(
                                    text = groupTitle,
                                    fontFamily = PlusJakartaSans,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.5.sp,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Switch asset group",
                                    tint = palette.textPrimary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = groupMenuExpanded,
                            onDismissRequest = { groupMenuExpanded = false },
                        ) {
                            availableGroups.forEach { grp ->
                                val isSelected = grp == assetGroup
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = grp,
                                                fontFamily = PlusJakartaSans,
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
                                        groupMenuExpanded = false
                                        onSelectGroup(grp)
                                    },
                                )
                            }
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = PortfolioCalculator.formatIndianInr(totalValue, withDecimals = false),
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.5.sp,
                        color = if (totalValue < 0.0) palette.negativeText else palette.textPrimary,
                    )
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = pillBg,
                    ) {
                        Text(
                            text = "${PortfolioCalculator.formatCompactInr(dayChange, decimals = 1, showSign = true)} (${PortfolioCalculator.formatPercent(dayChangePercent)})",
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SingleRowToolbar(
    assetGroup: String,
    accounts: List<String>,
    selectedAccount: String?,
    onSelectAccount: (String?) -> Unit,
    groupByMode: GroupDetailGroupBy,
    onSelectGroupBy: (GroupDetailGroupBy) -> Unit,
    isLiveUpdating: Boolean,
    onTriggerLiveUpdate: () -> Unit,
    isUploadingBhavcopy: Boolean,
    onUploadBhavcopyClick: (() -> Unit)?,
    searchVisible: Boolean,
    onToggleSearch: () -> Unit,
    palette: PortfolioPalette,
) {
    var memberMenuExpanded by remember { mutableStateOf(false) }
    var groupByMenuExpanded by remember { mutableStateOf(false) }
    val emeraldBorder = if (palette.isDark) PortfolioEmeraldPrimary else Color(0xFF065F46)
    val accent = if (palette.isDark) PortfolioEmeraldBright else Color(0xFF065F46)
    val liveLabel = when (assetGroup) {
        "Equity" -> "NSE"
        "Mutual Funds", "Index Funds" -> "AMFI"
        else -> "Live"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.drillDownBg)
            .horizontalScroll(rememberScrollState())
            .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 1. Member: All ⌄
        Box {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = palette.cardBg,
                border = BorderStroke(1.dp, emeraldBorder),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { memberMenuExpanded = true },
            ) {
                Row(
                    modifier = Modifier.padding(start = 7.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Member: ${selectedAccount ?: "All"}",
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.5.sp,
                        color = palette.textPrimary,
                        maxLines = 1,
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Filter by member",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(14.dp),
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
                                text = "All",
                                fontFamily = PlusJakartaSans,
                                fontWeight = if (selectedAccount == null) FontWeight.Bold else FontWeight.Normal,
                            )
                            if (selectedAccount == null) {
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
                        onSelectAccount(null)
                        memberMenuExpanded = false
                    },
                )
                accounts.forEach { account ->
                    val isSelected = selectedAccount == account
                    DropdownMenuItem(
                        text = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = account,
                                    fontFamily = PlusJakartaSans,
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
                            onSelectAccount(account)
                            memberMenuExpanded = false
                        },
                    )
                }
            }
        }

        // 2. Group by: Asset Class ⌄ compact dropdown pill
        Box {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = palette.cardBg,
                border = BorderStroke(1.dp, emeraldBorder),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { groupByMenuExpanded = true },
            ) {
                Row(
                    modifier = Modifier.padding(start = 7.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Group by: ${groupByMode.label}",
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.5.sp,
                        color = palette.textPrimary,
                        maxLines = 1,
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Group by",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }

            DropdownMenu(
                expanded = groupByMenuExpanded,
                onDismissRequest = { groupByMenuExpanded = false },
            ) {
                GroupDetailGroupBy.entries.forEach { mode ->
                    val isSelected = mode == groupByMode
                    DropdownMenuItem(
                        text = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = mode.label,
                                    fontFamily = PlusJakartaSans,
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
                            onSelectGroupBy(mode)
                            groupByMenuExpanded = false
                        },
                    )
                }
            }
        }

        // 3. NSE compact pill
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = palette.cardBg,
            border = BorderStroke(1.dp, emeraldBorder),
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = !isLiveUpdating, onClick = onTriggerLiveUpdate),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                if (isLiveUpdating) {
                    CircularProgressIndicator(
                        strokeWidth = 1.6.dp,
                        color = accent,
                        modifier = Modifier.size(11.dp),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh $liveLabel",
                        tint = accent,
                        modifier = Modifier.size(12.dp),
                    )
                }
                Text(
                    text = liveLabel,
                    fontFamily = PlusJakartaSans,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.5.sp,
                    color = accent,
                    maxLines = 1,
                )
            }
        }

        // 3. Bhavcopy compact pill
        if (onUploadBhavcopyClick != null) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = palette.cardBg,
                border = BorderStroke(1.dp, emeraldBorder),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !isUploadingBhavcopy, onClick = onUploadBhavcopyClick),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    if (isUploadingBhavcopy) {
                        CircularProgressIndicator(
                            strokeWidth = 1.6.dp,
                            color = accent,
                            modifier = Modifier.size(11.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.UploadFile,
                            contentDescription = "Upload Bhavcopy",
                            tint = accent,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                    Text(
                        text = if (isUploadingBhavcopy) "Uploading" else "Bhavcopy",
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.5.sp,
                        color = accent,
                        maxLines = 1,
                    )
                }
            }
        }

        // 5. Search icon button on the far right
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (searchVisible) emeraldBorder else palette.cardBg,
            border = BorderStroke(1.dp, if (searchVisible) emeraldBorder else palette.subtleBorder),
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onToggleSearch),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search holdings",
                    tint = if (searchVisible) Color.White else palette.textPrimary,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

@Composable
private fun FloatingSearchPill(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    palette: PortfolioPalette,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, palette.subtleBorder),
        shadowElevation = 4.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = palette.textSecondary,
                modifier = Modifier.size(17.dp),
            )
            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(
                        text = "Search holdings...",
                        fontFamily = PlusJakartaSans,
                        fontSize = 13.sp,
                        color = palette.textSecondary,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        fontFamily = PlusJakartaSans,
                        fontSize = 13.sp,
                        color = palette.textPrimary,
                    ),
                    cursorBrush = SolidColor(palette.positiveText),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Close search",
                tint = palette.textSecondary,
                modifier = Modifier
                    .size(18.dp)
                    .clickable(onClick = onClose),
            )
        }
    }
}

@Composable
private fun GroupDetailTableHeader(
    leftColumnTitle: String,
    pnlMode: PnlDisplayMode,
    rightMetricMode: RightMetricMode,
    onTogglePnlMode: () -> Unit,
    onCycleRightMetric: () -> Unit,
    palette: PortfolioPalette,
) {
    val accent = if (palette.isDark) PortfolioEmeraldBright else Color(0xFF065F46)
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(color = palette.drillDownDivider, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.drillDownSurface)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = leftColumnTitle,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp,
                ),
                color = palette.textSecondary,
                modifier = Modifier.weight(1.35f),
            )

            Row(
                modifier = Modifier
                    .weight(1.0f)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onTogglePnlMode)
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.ArrowDropDown,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = pnlMode.headerLabel,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                    ),
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                modifier = Modifier
                    .weight(0.95f)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onCycleRightMetric)
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.ArrowDropDown,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = rightMetricMode.headerLabel,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                    ),
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        HorizontalDivider(color = palette.drillDownDivider, thickness = 1.dp)
    }
}

@Composable
private fun HoldingTableRow(
    row: DrillDownHoldingRow,
    weightPct: Double,
    pnlMode: PnlDisplayMode,
    rightMetricMode: RightMetricMode,
    isExpanded: Boolean,
    isLoadingHistory: Boolean,
    txItems: List<HoldingTransactionItem>,
    onToggleExpand: () -> Unit,
    onFundamentalsClick: () -> Unit,
    onOpenFullLedgerClick: () -> Unit,
    palette: PortfolioPalette,
) {
    val badgeAmount = when (pnlMode) {
        PnlDisplayMode.DAYS_PNL -> row.dayChangeAmount
        PnlDisplayMode.UNREALISED_PNL -> row.unrealisedGain
    }
    val badgePercent = when (pnlMode) {
        PnlDisplayMode.DAYS_PNL -> row.dayChangePercent
        PnlDisplayMode.UNREALISED_PNL -> row.unrealisedPercent
    }
    val badgeColor = if (badgeAmount >= 0.0) BadgePositiveSolid else BadgeNegativeSolid

    val rightValueText = when (rightMetricMode) {
        RightMetricMode.INV_PRICE -> {
            if (row.avgBuyPrice > 0.0) {
                PortfolioCalculator.formatIndianInr(row.avgBuyPrice, withDecimals = true)
            } else {
                "—"
            }
        }
        RightMetricMode.LATEST_VALUE -> {
            PortfolioCalculator.formatIndianInr(row.currentValue, withDecimals = false)
        }
        RightMetricMode.INVESTED -> {
            if (row.investedAmount > 0.0) {
                PortfolioCalculator.formatIndianInr(row.investedAmount, withDecimals = false)
            } else {
                "—"
            }
        }
        RightMetricMode.QTY -> PortfolioCalculator.formatQuantity(row.quantity)
    }

    val cmpText = if (row.currentPrice > 0.0) {
        PortfolioCalculator.formatIndianNumber(row.currentPrice, withDecimals = true)
    } else {
        PortfolioCalculator.formatIndianNumber(row.currentValue, withDecimals = false)
    }

    val qtySubTag = buildString {
        if (row.accountLabel.isNotBlank()) append(row.accountLabel)
        if (row.quantity > 0.0) {
            if (isNotEmpty()) append(" • ")
            append("${PortfolioCalculator.formatQuantity(row.quantity)} qty")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (palette.isDark) palette.drillDownBg else Color.White)
            .animateContentSize()
            .clickable(onClick = onToggleExpand),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1.35f)
                    .padding(end = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = row.instrumentName,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                    ),
                    color = palette.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (qtySubTag.isNotEmpty()) "$cmpText ($qtySubTag)" else cmpText,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.5.sp,
                    ),
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box(
                modifier = Modifier.weight(1.0f),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = badgeColor,
                    modifier = Modifier.widthIn(min = 80.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = PortfolioCalculator.formatIndianNumber(badgeAmount, withDecimals = false),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                            ),
                            color = Color.White,
                            maxLines = 1,
                        )
                        Text(
                            text = PortfolioCalculator.formatPercent(badgePercent, showSign = true),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Medium,
                                fontSize = 9.5.sp,
                            ),
                            color = Color.White.copy(alpha = 0.92f),
                            maxLines = 1,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(0.95f),
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    text = rightValueText,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                    ),
                    color = palette.textPrimary,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                )
                Text(
                    text = String.format(Locale.US, "%.1f%% wt", weightPct),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Medium,
                        fontSize = 9.5.sp,
                    ),
                    color = palette.textSecondary,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                )
            }
        }

        AnimatedVisibility(visible = isExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (palette.isDark) palette.elevatedBg else Color(0xFFF8FAFC))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                HorizontalDivider(color = palette.drillDownDivider, thickness = 1.dp)

                if (isLoadingHistory) {
                    Text(
                        text = "Loading transactions...",
                        fontFamily = PlusJakartaSans,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textSecondary,
                    )
                } else if (txItems.isEmpty()) {
                    Text(
                        text = "No investment transactions found — tap Open Full Ledger ↗",
                        fontFamily = PlusJakartaSans,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textSecondary,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        txItems.forEach { tx ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${tx.formattedDate} • ${tx.action}",
                                    fontFamily = PlusJakartaSans,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.textSecondary,
                                )
                                Text(
                                    text = if (tx.qtyText != "—") "${tx.qtyText} @ ${tx.priceText}" else tx.priceText,
                                    fontFamily = JetBrainsMono,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary,
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Fundamentals",
                        fontFamily = PlusJakartaSans,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = TextDecoration.Underline,
                        color = palette.textPrimary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onFundamentalsClick)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Open Full Ledger ↗",
                        fontFamily = PlusJakartaSans,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = TextDecoration.Underline,
                        color = palette.positiveText,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onOpenFullLedgerClick)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupDetailStickyFooter(
    totalValue: Double,
    pnlMode: PnlDisplayMode,
    totalDayChange: Double,
    totalDayChangePct: Double,
    totalUnrealisedGain: Double,
    totalUnrealisedPct: Double,
    selectedSort: GroupDetailSortOption,
    onSelectSort: (GroupDetailSortOption) -> Unit,
    palette: PortfolioPalette,
) {
    val activeAmt = if (pnlMode == PnlDisplayMode.DAYS_PNL) totalDayChange else totalUnrealisedGain
    val activePct = if (pnlMode == PnlDisplayMode.DAYS_PNL) totalDayChangePct else totalUnrealisedPct
    val activeLabel = if (pnlMode == PnlDisplayMode.DAYS_PNL) "Day's:" else "Total P&L:"
    val isPositive = activeAmt >= 0.0
    val dayChangeColor = if (isPositive) palette.positiveText else palette.negativeText
    val cardBorder = if (palette.isDark) palette.subtleBorder else Color(0xFFCBD5E1)
    var sortMenuExpanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, cardBorder),
        shadowElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Centered Sort By • <Option> ▾ pill above Totals
            Box(contentAlignment = Alignment.Center) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = palette.drillDownBg,
                    border = BorderStroke(1.dp, cardBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { sortMenuExpanded = true },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Menu,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = "Sort By • ${selectedSort.label}",
                            fontFamily = PlusJakartaSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            color = palette.textPrimary,
                            maxLines = 1,
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Sort options",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }

                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false },
                ) {
                    GroupDetailSortOption.entries.forEach { option ->
                        val isSelected = option == selectedSort
                        DropdownMenuItem(
                            text = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = option.label,
                                        fontFamily = PlusJakartaSans,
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
                                onSelectSort(option)
                                sortMenuExpanded = false
                            },
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = "Total:",
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.5.sp,
                        color = palette.textSecondary,
                    )
                    Text(
                        text = PortfolioCalculator.formatIndianInr(totalValue, withDecimals = false),
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = palette.textPrimary,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = activeLabel,
                        fontFamily = PlusJakartaSans,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.5.sp,
                        color = palette.textSecondary,
                    )
                    Text(
                        text = "${PortfolioCalculator.formatIndianInr(activeAmt, withDecimals = false, showSign = true)} (${PortfolioCalculator.formatPercent(activePct)})",
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        color = dayChangeColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun SortByBottomSheetContent(
    selectedSort: GroupDetailSortOption,
    onSelectSort: (GroupDetailSortOption) -> Unit,
    onClose: () -> Unit,
    palette: PortfolioPalette,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 24.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Sort by",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = palette.textPrimary,
            )
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Close sort menu",
                    tint = palette.textSecondary,
                )
            }
        }
        HorizontalDivider(color = palette.drillDownDivider, thickness = 1.dp)

        GroupDetailSortOption.entries.forEach { option ->
            val isSelected = option == selectedSort
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectSort(option) }
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = option.label,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    ),
                    color = if (isSelected) palette.textPrimary else palette.textSecondary,
                )
                RadioButton(
                    selected = isSelected,
                    onClick = { onSelectSort(option) },
                    colors = RadioButtonDefaults.colors(
                        selectedColor = PortfolioEmeraldPrimary,
                        unselectedColor = palette.textMuted,
                    ),
                )
            }
        }
    }
}
