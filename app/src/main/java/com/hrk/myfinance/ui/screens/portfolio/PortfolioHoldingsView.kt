package com.hrk.myfinance.ui.screens.portfolio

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hrk.myfinance.data.local.entity.PortfolioHoldingEntity
import com.hrk.myfinance.domain.HoldingSortOption
import com.hrk.myfinance.domain.MemberInvestmentChip
import com.hrk.myfinance.domain.MoneyMath
import com.hrk.myfinance.domain.PortfolioCalculator
import com.hrk.myfinance.domain.PortfolioGroupBy
import com.hrk.myfinance.domain.PortfolioHoldingRow
import com.hrk.myfinance.ui.components.assetClassAccentColor
import com.hrk.myfinance.ui.theme.JetBrainsMono
import com.hrk.myfinance.ui.theme.NegativeBg
import com.hrk.myfinance.ui.theme.PlusJakartaSans
import com.hrk.myfinance.ui.theme.PortfolioEmeraldBright
import com.hrk.myfinance.ui.theme.PortfolioEmeraldPrimary
import com.hrk.myfinance.ui.theme.PortfolioPalette
import com.hrk.myfinance.ui.theme.PositiveBg
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PortfolioHoldingsView(
    holdings: List<PortfolioHoldingEntity>,
    memberChips: List<MemberInvestmentChip>,
    selectedMember: String,
    onSelectMember: (String) -> Unit,
    selectedCategory: String?,
    onSelectCategory: (String?) -> Unit,
    palette: PortfolioPalette,
    modifier: Modifier = Modifier,
) {
    var searchVisible by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var sortOption by rememberSaveable { mutableStateOf(HoldingSortOption.VALUE_DESC) }
    var groupBy by rememberSaveable { mutableStateOf(PortfolioGroupBy.ASSET_CLASS) }
    var inspectedHolding by remember { mutableStateOf<PortfolioHoldingRow?>(null) }

    var groupByMenuExpanded by remember { mutableStateOf(false) }
    var classMenuExpanded by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    val collapsedGroups = remember { mutableStateMapOf<String, Boolean>() }

    val availableCategories = remember(holdings) {
        holdings
            .map { PortfolioCalculator.classifyAssetClass(it.accountType) }
            .distinct()
            .sortedWith(compareBy<String> { PortfolioCalculator.assetClassOrder(it) }.thenBy { it })
    }

    val (_, computedRows) = remember(holdings, selectedCategory, selectedMember) {
        PortfolioCalculator.compute(
            holdings = holdings,
            assetClassFilter = selectedCategory ?: "ALL",
            memberFilter = selectedMember,
            accountFilter = "ALL",
            isSummaryMode = false,
            serverPortfolioXirr = null,
        )
    }

    val filteredRows = remember(computedRows, searchQuery, sortOption) {
        PortfolioCalculator.filterAndSortHoldings(
            rows = computedRows,
            query = searchQuery,
            sortOption = sortOption,
        )
    }

    val totalFiltered = remember(filteredRows) {
        MoneyMath.fromPaise(filteredRows.sumOf { MoneyMath.toPaise(it.marketValue) })
    }
    val groupedSections = remember(filteredRows, groupBy) {
        val grouped = filteredRows.groupBy { row ->
            when (groupBy) {
                PortfolioGroupBy.ASSET_CLASS -> row.assetClass.uppercase(Locale.ROOT)
                PortfolioGroupBy.BROKER_ACCOUNT -> row.accountLabel.ifBlank { "Unassigned" }.uppercase(Locale.ROOT)
                PortfolioGroupBy.INDEX_CATEGORY -> row.classification.ifBlank { row.assetClass }.uppercase(Locale.ROOT)
            }
        }
        grouped.entries
            .map { (title, list) ->
                val totalPaise = list.sumOf { MoneyMath.toPaise(it.marketValue) }
                Triple(title, MoneyMath.fromPaise(totalPaise), list)
            }
            .sortedWith(
                when (groupBy) {
                    PortfolioGroupBy.ASSET_CLASS -> compareBy<Triple<String, Double, List<PortfolioHoldingRow>>> {
                        PortfolioCalculator.assetClassOrder(it.second.let { _ -> it.third.firstOrNull()?.assetClass.orEmpty() })
                    }.thenByDescending { it.second }
                    else -> compareByDescending { it.second }
                },
            )
    }
    val emeraldBorder = if (palette.isDark) PortfolioEmeraldPrimary else Color(0xFF065F46)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.screenBg),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
        ) {
            // 1. Compact Header & Title Section
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Holdings",
                        fontFamily = PlusJakartaSans,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "${filteredRows.size} instruments • ${if (selectedMember == "ALL") "All Members" else selectedMember}",
                        fontFamily = PlusJakartaSans,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textSecondary,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (palette.isDark) palette.elevatedBg else Color(0xFFD1FAE5),
                ) {
                    Text(
                        text = PortfolioCalculator.formatCompactInr(totalFiltered, decimals = 2),
                        fontFamily = JetBrainsMono,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (palette.isDark) PortfolioEmeraldBright else Color(0xFF047857),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            // 2. Single-Row Consolidated Toolbar (Group by + Class + Sort + Search)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Group by: Asset Class ⌄
                Box {
                    HoldingsToolbarPill(
                        label = "Group by: ${groupBy.label}",
                        borderColor = emeraldBorder,
                        onClick = { groupByMenuExpanded = true },
                        palette = palette,
                    )
                    DropdownMenu(
                        expanded = groupByMenuExpanded,
                        onDismissRequest = { groupByMenuExpanded = false },
                    ) {
                        PortfolioGroupBy.entries.forEach { mode ->
                            val isSelected = groupBy == mode
                            DropdownMenuItem(
                                text = {
                                    DropdownOptionRow(mode.label, isSelected, palette)
                                },
                                onClick = {
                                    groupBy = mode
                                    collapsedGroups.clear()
                                    groupByMenuExpanded = false
                                },
                            )
                        }
                    }
                }

                // Class: All ⌄
                Box {
                    HoldingsToolbarPill(
                        label = "Class: ${selectedCategory ?: "All"}",
                        borderColor = emeraldBorder,
                        onClick = { classMenuExpanded = true },
                        palette = palette,
                    )
                    DropdownMenu(
                        expanded = classMenuExpanded,
                        onDismissRequest = { classMenuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = {
                                DropdownOptionRow("All Classes", selectedCategory == null, palette)
                            },
                            onClick = {
                                onSelectCategory(null)
                                classMenuExpanded = false
                            },
                        )
                        availableCategories.forEach { cat ->
                            val isSelected = selectedCategory == cat
                            DropdownMenuItem(
                                text = {
                                    DropdownOptionRow(cat, isSelected, palette)
                                },
                                onClick = {
                                    onSelectCategory(cat)
                                    classMenuExpanded = false
                                },
                            )
                        }
                    }
                }

                // Sort: Value ⌄
                Box {
                    HoldingsToolbarPill(
                        label = "Sort: ${sortOption.label}",
                        borderColor = palette.subtleBorder,
                        onClick = { sortMenuExpanded = true },
                        palette = palette,
                    )
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false },
                    ) {
                        HoldingSortOption.entries.forEach { option ->
                            val isSelected = sortOption == option
                            DropdownMenuItem(
                                text = {
                                    DropdownOptionRow(option.label, isSelected, palette)
                                },
                                onClick = {
                                    sortOption = option
                                    sortMenuExpanded = false
                                },
                            )
                        }
                    }
                }

                // Search icon button
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (searchVisible) emeraldBorder else palette.cardBg,
                    border = BorderStroke(1.dp, if (searchVisible) emeraldBorder else palette.subtleBorder),
                    modifier = Modifier
                        .size(29.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            searchVisible = !searchVisible
                            if (!searchVisible) searchQuery = ""
                        },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search holdings",
                            tint = if (searchVisible) Color.White else palette.textPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            // 3. Holdings List + Floating Search Overlay
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                if (filteredRows.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = palette.cardBg,
                        border = BorderStroke(1.dp, palette.subtleBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SearchOff,
                                contentDescription = null,
                                tint = palette.textMuted,
                                modifier = Modifier.size(34.dp),
                            )
                            Text(
                                text = "No matching holdings",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = "Try clearing your search or filter selection.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = if (searchVisible) 52.dp else 4.dp,
                            bottom = 84.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        groupedSections.forEach { (groupName, groupTotal, sectionRows) ->
                            val isCollapsed = collapsedGroups[groupName] == true
                            item(key = "hdr_${groupBy.name}_$groupName") {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = palette.cardBg,
                                    border = BorderStroke(1.dp, palette.subtleBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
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
                                                tint = palette.textPrimary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = "$groupName (${sectionRows.size})",
                                                fontFamily = PlusJakartaSans,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = palette.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Text(
                                            text = PortfolioCalculator.formatIndianInr(groupTotal, withDecimals = false),
                                            fontFamily = JetBrainsMono,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = palette.positiveText,
                                        )
                                    }
                                }
                            }
                            if (!isCollapsed) {
                                items(
                                    items = sectionRows,
                                    key = { "${groupName}_${it.key}" },
                                ) { row ->
                                    HoldingDetailCard(
                                        row = row,
                                        onClick = { inspectedHolding = row },
                                        palette = palette,
                                    )
                                }
                            }
                        }
                    }
                }

                if (searchVisible) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = palette.cardBg,
                        border = BorderStroke(1.dp, palette.subtleBorder),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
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
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "Search symbol, security, or account...",
                                        fontFamily = PlusJakartaSans,
                                        fontSize = 12.5.sp,
                                        color = palette.textSecondary,
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        fontFamily = PlusJakartaSans,
                                        fontSize = 12.5.sp,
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

    inspectedHolding?.let { holding ->
        ModalBottomSheet(
            onDismissRequest = { inspectedHolding = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = palette.cardBg,
            contentColor = palette.textPrimary,
        ) {
            HoldingInspectorSheet(holding = holding, palette = palette)
        }
    }
}

@Composable
private fun HoldingsToolbarPill(
    label: String,
    borderColor: Color,
    onClick: () -> Unit,
    palette: PortfolioPalette,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                fontFamily = PlusJakartaSans,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary,
                maxLines = 1,
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = palette.textSecondary,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
private fun DropdownOptionRow(
    label: String,
    isSelected: Boolean,
    palette: PortfolioPalette,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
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
}

@Composable
private fun HoldingDetailCard(
    row: PortfolioHoldingRow,
    onClick: () -> Unit,
    palette: PortfolioPalette,
) {
    val accent = assetClassAccentColor(row.assetClass)
    val dayColor = if (row.dayGain >= 0) palette.positiveText else palette.negativeText
    val dayBg = if (row.dayGain >= 0) PositiveBg else NegativeBg
    val totalColor = if (row.totalPnl >= 0) palette.positiveText else palette.negativeText

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, palette.subtleBorder),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = row.shortName.ifBlank { row.security },
                        fontFamily = PlusJakartaSans,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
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
                        fontFamily = PlusJakartaSans,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = PortfolioCalculator.formatIndianInr(row.marketValue, withDecimals = false),
                        fontFamily = JetBrainsMono,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                    )
                    Surface(shape = RoundedCornerShape(5.dp), color = dayBg) {
                        Text(
                            text = "1D ${PortfolioCalculator.formatPercent(row.dayGainPct)}",
                            fontFamily = JetBrainsMono,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = dayColor,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp),
                        )
                    }
                }
            }

            HorizontalDivider(color = palette.subtleBorder)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(5.dp),
                    color = accent.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = row.assetClass,
                        fontFamily = PlusJakartaSans,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }

                Text(
                    text = "${PortfolioCalculator.formatQuantity(row.shares)} u • LTP ${PortfolioCalculator.formatIndianInr(row.cmp, withDecimals = true)}",
                    fontFamily = JetBrainsMono,
                    fontSize = 10.sp,
                    color = palette.textMuted,
                )

                Text(
                    text = "${PortfolioCalculator.formatCompactInr(row.totalPnl, decimals = 1, showSign = true)} (${PortfolioCalculator.formatPercent(row.totalPnlPct)})",
                    fontFamily = JetBrainsMono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = totalColor,
                )
            }
        }
    }
}

@Composable
private fun HoldingInspectorSheet(
    holding: PortfolioHoldingRow,
    palette: PortfolioPalette,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = holding.security.ifBlank { holding.symbol },
            style = MaterialTheme.typography.titleLarge,
            color = palette.textPrimary,
        )
        Text(
            text = "${holding.symbol} • ${holding.assetClass} • ${holding.member.ifBlank { "Unassigned" }}",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary,
        )
        HorizontalDivider(color = palette.subtleBorder)

        InspectorRow("Account", holding.accountLabel.ifBlank { "—" }, palette)
        InspectorRow("Units", String.format(Locale.US, "%.4f", holding.shares), palette)
        InspectorRow("Avg Buy Price", PortfolioCalculator.formatIndianInr(holding.avgPrice, withDecimals = true), palette)
        InspectorRow("Invested Amount", PortfolioCalculator.formatIndianInr(holding.totalCost, withDecimals = true), palette)
        InspectorRow("Current Price (LTP)", PortfolioCalculator.formatIndianInr(holding.cmp, withDecimals = true), palette)
        InspectorRow("Current Value", PortfolioCalculator.formatIndianInr(holding.marketValue, withDecimals = true), palette)
        InspectorRow(
            "Day's P&L",
            "${PortfolioCalculator.formatIndianInr(holding.dayGain, withDecimals = true, showSign = true)} (${PortfolioCalculator.formatPercent(holding.dayGainPct)})",
            palette,
            valueColor = if (holding.dayGain >= 0) palette.positiveText else palette.negativeText,
        )
        InspectorRow(
            "Total P&L",
            "${PortfolioCalculator.formatIndianInr(holding.totalPnl, withDecimals = true, showSign = true)} (${PortfolioCalculator.formatPercent(holding.totalPnlPct)})",
            palette,
            valueColor = if (holding.totalPnl >= 0) palette.positiveText else palette.negativeText,
        )
        InspectorRow("XIRR", PortfolioCalculator.formatXirr(holding.xirr), palette)
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun InspectorRow(
    label: String,
    value: String,
    palette: PortfolioPalette,
    valueColor: Color = palette.textPrimary,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.SemiBold,
            ),
            color = valueColor,
        )
    }
}
