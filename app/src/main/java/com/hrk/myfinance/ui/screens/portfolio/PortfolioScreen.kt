package com.hrk.myfinance.ui.screens.portfolio

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hrk.myfinance.AppContainer
import com.hrk.myfinance.data.local.entity.MarketIndexEntity
import com.hrk.myfinance.domain.PortfolioCalculator
import com.hrk.myfinance.domain.PortfolioHoldingRow
import com.hrk.myfinance.ui.screens.accounts.formatCurrency
import com.hrk.myfinance.ui.screens.accounts.formatSignedCurrency
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PortfolioScreen(
    container: AppContainer,
    dbName: String,
    isOnline: Boolean,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val holdings by container.portfolioRepository.observeHoldings(dbName).collectAsState(initial = emptyList())
    val indices by container.portfolioRepository.observeIndices(dbName).collectAsState(initial = emptyList())
    val lastSyncAt by container.portfolioRepository.observeLastSyncAt(dbName).collectAsState(initial = null)
    val serverXirr by container.portfolioRepository.observePortfolioXirr(dbName).collectAsState(initial = null)

    var assetClassFilter by remember { mutableStateOf("ALL") }
    var memberFilter by remember { mutableStateOf("ALL") }
    var accountFilter by remember { mutableStateOf("ALL") }
    var isSummaryMode by remember { mutableStateOf(true) }
    var selectedIndexPos by remember { mutableIntStateOf(0) }
    var showIndexMenu by remember { mutableStateOf(false) }

    var isRefreshing by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var selectedRow by remember { mutableStateOf<PortfolioHoldingRow?>(null) }

    LaunchedEffect(dbName, isOnline) {
        if (isOnline && holdings.isEmpty()) {
            isRefreshing = true
            val res = container.portfolioRepository.refreshPortfolio(dbName)
            statusMsg = res.exceptionOrNull()?.message
            isRefreshing = false
        }
    }

    val assetClasses = remember(holdings) {
        listOf("ALL") + holdings.map { PortfolioCalculator.classifyAssetClass(it.accountType) }.distinct().sorted()
    }
    val members = remember(holdings) {
        listOf("ALL") + holdings.map { it.member.trim().ifEmpty { "Unassigned" } }.distinct().sorted()
    }
    val accountNames = remember(holdings) {
        listOf("ALL") + holdings.map { it.accountName }.filter { it.isNotBlank() }.distinct().sorted()
    }

    val (summary, rows) = remember(holdings, assetClassFilter, memberFilter, accountFilter, isSummaryMode, serverXirr) {
        PortfolioCalculator.compute(
            holdings = holdings,
            assetClassFilter = assetClassFilter,
            memberFilter = memberFilter,
            accountFilter = accountFilter,
            isSummaryMode = isSummaryMode,
            serverPortfolioXirr = if (assetClassFilter == "ALL" && memberFilter == "ALL" && accountFilter == "ALL") serverXirr else null,
        )
    }

    val selectedIndex: MarketIndexEntity? = indices.getOrNull(selectedIndexPos) ?: indices.firstOrNull()

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = {
            scope.launch {
                isRefreshing = true
                statusMsg = null
                val res = container.portfolioRepository.refreshPortfolio(dbName)
                statusMsg = res.exceptionOrNull()?.message
                isRefreshing = false
            }
        },
        modifier = modifier.fillMaxSize(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Centered Index Selector Pill + Live Refresh button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        tonalElevation = 2.dp,
                        modifier = Modifier.clickable(enabled = indices.isNotEmpty()) { showIndexMenu = true },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (selectedIndex != null) {
                                Text(
                                    text = selectedIndex.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = formatIndexNumber(selectedIndex.value),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = FontFamily.Monospace,
                                )
                                val chg = selectedIndex.change
                                if (chg != null) {
                                    Text(
                                        text = "${if (chg >= 0) "▲+" else "▼"}${String.format(Locale.US, "%.2f", chg)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = if (chg >= 0) Color(0xFF059669) else Color(0xFFDC2626),
                                    )
                                }
                            } else {
                                Text("Indices", style = MaterialTheme.typography.labelMedium)
                            }
                            Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Select Index", modifier = Modifier.size(18.dp))
                        }
                    }

                    DropdownMenu(expanded = showIndexMenu, onDismissRequest = { showIndexMenu = false }) {
                        indices.forEachIndexed { idx, item ->
                            DropdownMenuItem(
                                text = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(item.label, fontWeight = FontWeight.SemiBold)
                                        Text(formatIndexNumber(item.value), fontFamily = FontFamily.Monospace)
                                    }
                                },
                                onClick = {
                                    selectedIndexPos = idx
                                    showIndexMenu = false
                                },
                            )
                        }
                    }
                }

                IconButton(
                    enabled = isOnline && !isRefreshing,
                    onClick = {
                        scope.launch {
                            isRefreshing = true
                            statusMsg = null
                            val res = container.portfolioRepository.triggerLivePriceRefresh(dbName)
                            statusMsg = res.fold(
                                onSuccess = { "Live prices refreshed from server." },
                                onFailure = { it.message },
                            )
                            isRefreshing = false
                        }
                    },
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh Live Prices")
                }
            }

            if (!isOnline || lastSyncAt != null) {
                val tsLabel = lastSyncAt?.let { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date(it)) } ?: "Never"
                Surface(
                    color = if (isOnline) MaterialTheme.colorScheme.surfaceVariant else Color(0xFFFEF3C7),
                    contentColor = if (isOnline) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF92400E),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (!isOnline) {
                            Icon(Icons.Rounded.CloudOff, contentDescription = null, modifier = Modifier.size(14.dp))
                        }
                        Text(
                            text = if (isOnline) "Prices as of $tsLabel" else "Offline • Cached prices as of $tsLabel",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }

            if (!statusMsg.isNullOrBlank()) {
                Text(
                    text = statusMsg.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                )
            }

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "hero") {
                    Surface(
                        color = Color(0xFF143D2B),
                        contentColor = Color.White,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                Column {
                                    Text("CURRENT VALUE", style = MaterialTheme.typography.labelSmall, color = Color(0xFFA7F3D0))
                                    Text(
                                        text = formatCurrency("₹", summary.currentValue),
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    val isSubsetFiltered = assetClassFilter != "ALL" || memberFilter != "ALL" || accountFilter != "ALL"
                                    Text(
                                        text = if (isSubsetFiltered) "PORTFOLIO XIRR (ALL)" else "PORTFOLIO XIRR",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFA7F3D0),
                                    )
                                    Text(
                                        text = PortfolioCalculator.formatXirr(summary.xirr),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF6EE7B7),
                                    )
                                }
                            }

                            HorizontalDivider(color = Color(0xFF1E4F39))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column {
                                    Text("INVESTED", style = MaterialTheme.typography.labelSmall, color = Color(0xFFA7F3D0))
                                    Text(
                                        text = formatCurrency("₹", summary.totalInvested),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("DAY'S P&L", style = MaterialTheme.typography.labelSmall, color = Color(0xFFA7F3D0))
                                    Text(
                                        text = "${formatSignedCurrency("₹", summary.dayGain)} (${String.format(Locale.US, "%+.2f%%", summary.dayGainPct)})",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        color = if (summary.dayGain >= 0) Color(0xFF6EE7B7) else Color(0xFFF28B82),
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("TOTAL P&L", style = MaterialTheme.typography.labelSmall, color = Color(0xFFA7F3D0))
                                    Text(
                                        text = "${formatSignedCurrency("₹", summary.totalPnl)} (${String.format(Locale.US, "%+.2f%%", summary.totalPnlPct)})",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        color = if (summary.totalPnl >= 0) Color(0xFF6EE7B7) else Color(0xFFF28B82),
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "filters") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = isSummaryMode,
                                onClick = { isSummaryMode = true },
                                label = { Text("Summary") },
                            )
                            FilterChip(
                                selected = !isSummaryMode,
                                onClick = { isSummaryMode = false },
                                label = { Text("Detailed") },
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            assetClasses.forEach { ac ->
                                FilterChip(
                                    selected = assetClassFilter == ac,
                                    onClick = { assetClassFilter = ac },
                                    label = { Text(if (ac == "ALL") "All Assets" else ac) },
                                )
                            }
                        }

                        if (members.size > 2) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                members.forEach { m ->
                                    FilterChip(
                                        selected = memberFilter == m,
                                        onClick = { memberFilter = m },
                                        label = { Text(if (m == "ALL") "All Members" else m) },
                                    )
                                }
                            }
                        }

                        if (accountNames.size > 2) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                accountNames.forEach { acc ->
                                    FilterChip(
                                        selected = accountFilter == acc,
                                        onClick = { accountFilter = acc },
                                        label = { Text(if (acc == "ALL") "All Accounts" else acc) },
                                    )
                                }
                            }
                        }
                    }
                }

                if (rows.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            text = "No holdings match the active filters. Pull down to sync.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp),
                        )
                    }
                } else {
                    items(rows, key = { it.key }) { row ->
                        HoldingCard(row = row, onClick = { selectedRow = row })
                    }
                }
            }
        }
    }

    selectedRow?.let { row ->
        AlertDialog(
            onDismissRequest = { selectedRow = null },
            title = { Text(row.shortName.ifBlank { row.security }) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Symbol: ${row.symbol}", style = MaterialTheme.typography.bodySmall)
                    Text("Asset Class: ${row.assetClass}", style = MaterialTheme.typography.bodySmall)
                    Text("Account(s): ${row.accountLabel}", style = MaterialTheme.typography.bodySmall)
                    Text("Units: ${String.format(Locale.US, "%.3f", row.shares)}", style = MaterialTheme.typography.bodySmall)
                    Text("Avg Cost: ${formatCurrency("₹", row.avgPrice)} • LTP: ${formatCurrency("₹", row.cmp)}", style = MaterialTheme.typography.bodySmall)
                    Text("Invested: ${formatCurrency("₹", row.totalCost)} • Market: ${formatCurrency("₹", row.marketValue)}", style = MaterialTheme.typography.bodySmall)
                    Text("Day's P&L: ${formatSignedCurrency("₹", row.dayGain)} (${String.format(Locale.US, "%+.2f%%", row.dayGainPct)})", style = MaterialTheme.typography.bodySmall)
                    Text("Total P&L: ${formatSignedCurrency("₹", row.totalPnl)} (${String.format(Locale.US, "%+.2f%%", row.totalPnlPct)})", style = MaterialTheme.typography.bodySmall)
                    Text("XIRR: ${PortfolioCalculator.formatXirr(row.xirr)}", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedRow = null }) { Text("Close") }
            },
        )
    }
}

@Composable
private fun HoldingCard(row: PortfolioHoldingRow, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = row.shortName.ifBlank { row.security },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${row.symbol} • ${String.format(Locale.US, "%.2f", row.shares)} u @ ${formatCurrency("₹", row.avgPrice)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatCurrency("₹", row.marketValue),
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "LTP ${formatCurrency("₹", row.cmp)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Day: ${formatSignedCurrency("₹", row.dayGain)} (${String.format(Locale.US, "%+.2f%%", row.dayGainPct)})",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = if (row.dayGain >= 0) Color(0xFF047857) else Color(0xFFB91C1C),
                )
                Text(
                    text = "P&L: ${formatSignedCurrency("₹", row.totalPnl)} (${String.format(Locale.US, "%+.2f%%", row.totalPnlPct)})",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    color = if (row.totalPnl >= 0) Color(0xFF047857) else Color(0xFFB91C1C),
                )
            }
        }
    }
}

private fun formatIndexNumber(v: Double): String =
    String.format(Locale("en", "IN"), "%,.2f", v)
