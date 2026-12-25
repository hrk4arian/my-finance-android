package com.hrk.myfinance.ui.screens.portfolio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hrk.myfinance.data.local.entity.PortfolioHoldingEntity
import com.hrk.myfinance.domain.DrillDownHoldingRow
import com.hrk.myfinance.domain.GroupDetailSortOption
import com.hrk.myfinance.domain.PnlDisplayMode
import com.hrk.myfinance.domain.PortfolioCalculator
import com.hrk.myfinance.domain.RightMetricMode
import com.hrk.myfinance.ui.theme.BadgeNegativeSolid
import com.hrk.myfinance.ui.theme.BadgePositiveSolid
import com.hrk.myfinance.ui.theme.FilterChipActiveGreen
import com.hrk.myfinance.ui.theme.JetBrainsMono
import com.hrk.myfinance.ui.theme.PortfolioEmeraldBright
import com.hrk.myfinance.ui.theme.PortfolioEmeraldContainer
import com.hrk.myfinance.ui.theme.PortfolioEmeraldPrimary
import com.hrk.myfinance.ui.theme.PortfolioPalette
import kotlin.math.abs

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
) {
    var selectedAccount by rememberSaveable(assetGroup) { mutableStateOf<String?>(null) }
    var pnlMode by rememberSaveable(assetGroup) { mutableStateOf(PnlDisplayMode.DAYS_PNL) }
    var rightMetricMode by rememberSaveable(assetGroup) {
        mutableStateOf(
            if (assetGroup == "Equity" || assetGroup == "Mutual Funds" || assetGroup == "Index Funds") {
                RightMetricMode.INV_PRICE
            } else {
                RightMetricMode.LATEST_VALUE
            },
        )
    }
    var sortOption by rememberSaveable(assetGroup) { mutableStateOf(GroupDetailSortOption.DAYS_GAIN) }
    var showSortSheet by remember { mutableStateOf(false) }

    val groupHoldings = remember(holdings, assetGroup) {
        holdings.filter { PortfolioCalculator.classifyAssetClass(it.accountType) == assetGroup }
    }
    val availableAccounts = remember(groupHoldings) {
        groupHoldings.map { it.accountName }.filter { it.isNotBlank() }.distinct()
    }
    val activeAccount = if (selectedAccount != null && selectedAccount in availableAccounts) {
        selectedAccount
    } else {
        null
    }

    val tableRows = remember(groupHoldings, assetGroup, activeAccount, sortOption) {
        PortfolioCalculator.buildDrillDownRows(
            holdings = groupHoldings,
            assetGroup = assetGroup,
            selectedAccount = activeAccount,
            sortOption = sortOption,
        )
    }

    val totalValue = remember(tableRows) { tableRows.sumOf { it.currentValue } }
    val totalDayChange = remember(tableRows) { tableRows.sumOf { it.dayChangeAmount } }
    val totalDayChangePct = remember(totalValue, totalDayChange) {
        val prev = totalValue - totalDayChange
        if (abs(prev) > 0.001 && totalDayChange != 0.0) {
            (totalDayChange / abs(prev)) * 100.0
        } else {
            0.0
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
                totalValue = totalValue,
                dayChangePercent = totalDayChangePct,
                isLiveUpdating = isLiveUpdating,
                onTriggerLiveUpdate = onTriggerLiveUpdate,
                onBackClick = onNavigateBack,
                palette = palette,
            )

            AccountFilterStrip(
                accounts = availableAccounts,
                selectedAccount = activeAccount,
                onSelectAccount = { selectedAccount = it },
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

            if (tableRows.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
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
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    items(
                        items = tableRows,
                        key = { it.rowId },
                    ) { row ->
                        HoldingTableRow(
                            row = row,
                            pnlMode = pnlMode,
                            rightMetricMode = rightMetricMode,
                            palette = palette,
                        )
                        HorizontalDivider(
                            color = palette.drillDownDivider,
                            thickness = 1.dp,
                        )
                    }
                }
            }

            GroupDetailStickyFooter(
                totalValue = totalValue,
                totalDayChange = totalDayChange,
                totalDayChangePct = totalDayChangePct,
                activeSortLabel = sortOption.label,
                onSortClick = { showSortSheet = true },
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
    totalValue: Double,
    dayChangePercent: Double,
    isLiveUpdating: Boolean,
    onTriggerLiveUpdate: () -> Unit,
    onBackClick: () -> Unit,
    palette: PortfolioPalette,
) {
    val isDayPositive = dayChangePercent >= 0.0
    val pillBg = if (isDayPositive) BadgePositiveSolid else BadgeNegativeSolid
    val liveActionLabel = when (assetGroup) {
        "Equity" -> "Yahoo"
        "Mutual Funds", "Index Funds" -> "AMFI"
        else -> "Live"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.drillDownBg)
            .padding(start = 6.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onBackClick,
            modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back to Portfolio",
                tint = palette.textPrimary,
            )
        }

        Text(
            text = groupTitle,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
            ),
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        Spacer(modifier = Modifier.width(6.dp))
        LivePricePillButton(
            label = liveActionLabel,
            isLoading = isLiveUpdating,
            onClick = onTriggerLiveUpdate,
            palette = palette,
        )

        Spacer(modifier = Modifier.width(8.dp))

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = PortfolioCalculator.formatIndianInr(totalValue, withDecimals = false),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                ),
                color = if (totalValue < 0.0) palette.negativeText else palette.textPrimary,
            )
            Spacer(modifier = Modifier.height(3.dp))
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = pillBg,
            ) {
                Text(
                    text = PortfolioCalculator.formatPercent(dayChangePercent, showSign = true),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                    ),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun LivePricePillButton(
    label: String,
    isLoading: Boolean,
    onClick: () -> Unit,
    palette: PortfolioPalette,
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = !isLoading, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = PortfolioEmeraldContainer.copy(alpha = if (palette.isDark) (if (isLoading) 0.45f else 0.72f) else 0.14f),
            border = BorderStroke(
                width = 1.dp,
                color = PortfolioEmeraldPrimary.copy(alpha = if (isLoading) 0.4f else 0.75f),
            ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                val accent = if (palette.isDark) PortfolioEmeraldBright else PortfolioEmeraldPrimary
                if (isLoading) {
                    CircularProgressIndicator(
                        strokeWidth = 1.8.dp,
                        color = accent,
                        modifier = Modifier.size(13.dp),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Refresh live prices",
                        tint = accent,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.5.sp,
                    ),
                    color = accent,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun AccountFilterStrip(
    accounts: List<String>,
    selectedAccount: String?,
    onSelectAccount: (String?) -> Unit,
    palette: PortfolioPalette,
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.drillDownBg)
            .padding(bottom = 12.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "acct_all") {
            AccountFilterPill(
                label = "All",
                selected = selectedAccount == null,
                onClick = { onSelectAccount(null) },
                palette = palette,
            )
        }
        items(accounts, key = { it }) { account ->
            AccountFilterPill(
                label = account,
                selected = selectedAccount == account,
                onClick = { onSelectAccount(account) },
                palette = palette,
            )
        }
    }
}

@Composable
private fun AccountFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    palette: PortfolioPalette,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (selected) FilterChipActiveGreen else Color.Transparent,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) FilterChipActiveGreen else palette.drillDownDivider,
        ),
        modifier = Modifier
            .height(36.dp)
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 12.sp,
                ),
                color = if (selected) Color.White else palette.textSecondary,
                maxLines = 1,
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
    val accent = if (palette.isDark) PortfolioEmeraldBright else PortfolioEmeraldPrimary
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(color = palette.drillDownDivider, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.drillDownSurface)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = leftColumnTitle,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                ),
                color = palette.textSecondary,
                modifier = Modifier.weight(1.35f),
            )

            Row(
                modifier = Modifier
                    .weight(1.0f)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onTogglePnlMode)
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.ArrowDropDown,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = pnlMode.headerLabel,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.5.sp,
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
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.ArrowDropDown,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = rightMetricMode.headerLabel,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.5.sp,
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
    pnlMode: PnlDisplayMode,
    rightMetricMode: RightMetricMode,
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
                PortfolioCalculator.formatIndianNumber(row.avgBuyPrice, withDecimals = true)
            } else {
                "—"
            }
        }
        RightMetricMode.LATEST_VALUE -> {
            PortfolioCalculator.formatIndianNumber(row.currentValue, withDecimals = false)
        }
        RightMetricMode.INVESTED -> {
            if (row.investedAmount > 0.0) {
                PortfolioCalculator.formatIndianNumber(row.investedAmount, withDecimals = false)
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

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.drillDownBg)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1.35f)
                .padding(end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = row.instrumentName,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp,
                ),
                color = palette.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (qtySubTag.isNotEmpty()) "$cmpText ($qtySubTag)" else cmpText,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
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
                modifier = Modifier.widthIn(min = 84.dp),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = PortfolioCalculator.formatIndianNumber(badgeAmount, withDecimals = false),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp,
                        ),
                        color = Color.White,
                        maxLines = 1,
                    )
                    Text(
                        text = PortfolioCalculator.formatPercent(badgePercent, showSign = true),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Medium,
                            fontSize = 10.sp,
                        ),
                        color = Color.White.copy(alpha = 0.9f),
                        maxLines = 1,
                    )
                }
            }
        }

        Text(
            text = rightValueText,
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp,
            ),
            color = palette.textPrimary,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.weight(0.95f),
        )
    }
}

@Composable
private fun GroupDetailStickyFooter(
    totalValue: Double,
    totalDayChange: Double,
    totalDayChangePct: Double,
    activeSortLabel: String,
    onSortClick: () -> Unit,
    palette: PortfolioPalette,
) {
    val isPositive = totalDayChange >= 0.0
    val dayChangeColor = if (isPositive) palette.positiveText else palette.negativeText

    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(color = palette.drillDownDivider, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.drillDownSurface)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Total: ${PortfolioCalculator.formatIndianInr(totalValue, withDecimals = false)}",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.5.sp,
                    ),
                    color = palette.textPrimary,
                )
                Text(
                    text = "Day's Change: ${PortfolioCalculator.formatIndianInr(totalDayChange, withDecimals = false, showSign = true)} (${PortfolioCalculator.formatPercent(totalDayChangePct)})",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.5.sp,
                    ),
                    color = dayChangeColor,
                )
            }

            OutlinedButton(
                onClick = onSortClick,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, palette.drillDownDivider),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Menu,
                    contentDescription = null,
                    tint = palette.textPrimary,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Sort: $activeSortLabel",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                    ),
                    color = palette.textPrimary,
                )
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
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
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
