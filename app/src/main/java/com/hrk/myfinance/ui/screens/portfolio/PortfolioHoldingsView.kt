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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hrk.myfinance.data.local.entity.PortfolioHoldingEntity
import com.hrk.myfinance.domain.HoldingSortOption
import com.hrk.myfinance.domain.MemberInvestmentChip
import com.hrk.myfinance.domain.PortfolioCalculator
import com.hrk.myfinance.domain.PortfolioHoldingRow
import com.hrk.myfinance.ui.components.assetClassAccentColor
import com.hrk.myfinance.ui.theme.JetBrainsMono
import com.hrk.myfinance.ui.theme.NegativeBg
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
    var searchQuery by remember { mutableStateOf("") }
    var sortOption by remember { mutableStateOf(HoldingSortOption.VALUE_DESC) }
    var inspectedHolding by remember { mutableStateOf<PortfolioHoldingRow?>(null) }

    val availableCategories = remember(holdings) {
        holdings.map { PortfolioCalculator.classifyAssetClass(it.accountType) }.distinct().sorted()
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

    val totalFiltered = remember(filteredRows) { filteredRows.sumOf { it.marketValue } }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.screenBg),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "holdings_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "Holdings",
                            style = MaterialTheme.typography.headlineMedium,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = "${filteredRows.size} instruments • ${if (selectedMember == "ALL") "All Members" else selectedMember}",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.elevatedBg,
                        border = BorderStroke(1.dp, palette.subtleBorder),
                    ) {
                        Text(
                            text = PortfolioCalculator.formatCompactInr(totalFiltered, decimals = 2),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = JetBrainsMono,
                                color = if (palette.isDark) PortfolioEmeraldBright else PortfolioEmeraldPrimary,
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            item(key = "search_bar") {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = "Search symbol, security, or account...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textMuted,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = palette.textSecondary,
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Clear search",
                                    tint = palette.textSecondary,
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.cardBg,
                        unfocusedContainerColor = palette.cardBg,
                        focusedBorderColor = PortfolioEmeraldPrimary,
                        unfocusedBorderColor = palette.subtleBorder,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        cursorColor = PortfolioEmeraldPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (memberChips.isNotEmpty()) {
                item(key = "member_filter_strip") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            CompactFilterChip(
                                label = "All",
                                selected = selectedMember == "ALL",
                                onClick = { onSelectMember("ALL") },
                                palette = palette,
                            )
                        }
                        items(memberChips, key = { it.memberId }) { member ->
                            CompactFilterChip(
                                label = member.displayName,
                                selected = selectedMember == member.memberId,
                                onClick = { onSelectMember(if (selectedMember == member.memberId) "ALL" else member.memberId) },
                                palette = palette,
                            )
                        }
                    }
                }
            }

            if (availableCategories.isNotEmpty()) {
                item(key = "category_filter_strip") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            CompactFilterChip(
                                label = "All Classes",
                                selected = selectedCategory == null,
                                onClick = { onSelectCategory(null) },
                                palette = palette,
                            )
                        }
                        items(availableCategories, key = { it }) { cat ->
                            CompactFilterChip(
                                label = cat,
                                selected = selectedCategory == cat,
                                accentColor = assetClassAccentColor(cat),
                                onClick = { onSelectCategory(if (selectedCategory == cat) null else cat) },
                                palette = palette,
                            )
                        }
                    }
                }
            }

            item(key = "sort_strip") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.FilterList,
                        contentDescription = null,
                        tint = palette.textMuted,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Sort:",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textMuted,
                    )
                    HoldingSortOption.entries.forEach { option ->
                        val active = sortOption == option
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) palette.elevatedBg else Color.Transparent,
                            border = BorderStroke(
                                1.dp,
                                if (active) PortfolioEmeraldPrimary.copy(alpha = 0.6f) else palette.subtleBorder,
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { sortOption = option },
                        ) {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) (if (palette.isDark) PortfolioEmeraldBright else PortfolioEmeraldPrimary) else palette.textSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }

            if (filteredRows.isEmpty()) {
                item(key = "empty_holdings") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = palette.cardBg,
                        border = BorderStroke(1.dp, palette.subtleBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SearchOff,
                                contentDescription = null,
                                tint = palette.textMuted,
                                modifier = Modifier.size(36.dp),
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
                }
            } else {
                items(
                    items = filteredRows,
                    key = { it.key },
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
private fun CompactFilterChip(
    label: String,
    selected: Boolean,
    accentColor: Color = PortfolioEmeraldPrimary,
    onClick: () -> Unit,
    palette: PortfolioPalette,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) accentColor.copy(alpha = 0.16f) else palette.cardBg,
        border = BorderStroke(1.dp, if (selected) accentColor else palette.subtleBorder),
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (selected) palette.textPrimary else palette.textSecondary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        )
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
        shape = RoundedCornerShape(16.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, palette.subtleBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = row.shortName.ifBlank { row.security },
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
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
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = palette.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Surface(shape = RoundedCornerShape(6.dp), color = dayBg) {
                        Text(
                            text = "1D ${PortfolioCalculator.formatPercent(row.dayGainPct)}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMono,
                                fontSize = 10.sp,
                            ),
                            color = dayColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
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
                    shape = RoundedCornerShape(6.dp),
                    color = accent.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = row.assetClass,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }

                Text(
                    text = "${PortfolioCalculator.formatQuantity(row.shares)} u • LTP ${PortfolioCalculator.formatIndianInr(row.cmp, withDecimals = true)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                    color = palette.textMuted,
                )

                Text(
                    text = "${PortfolioCalculator.formatCompactInr(row.totalPnl, decimals = 1, showSign = true)} (${PortfolioCalculator.formatPercent(row.totalPnlPct)})",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.SemiBold,
                    ),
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
