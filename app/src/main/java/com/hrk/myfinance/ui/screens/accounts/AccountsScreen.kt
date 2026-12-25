package com.hrk.myfinance.ui.screens.accounts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hrk.myfinance.AppContainer
import com.hrk.myfinance.data.local.entity.AccountEntity
import com.hrk.myfinance.domain.MoneyMath
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

private enum class AccountGroupMode { TYPE, MEMBER }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(
    container: AppContainer,
    dbName: String,
    isOnline: Boolean,
    onOpenAccount: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val accounts by container.financeRepository.observeAccounts(dbName).collectAsState(initial = emptyList())
    val pendingDeltas by container.financeRepository.observeAccountPendingDeltas(dbName).collectAsState(initial = emptyMap())

    var groupMode by remember { mutableStateOf(AccountGroupMode.TYPE) }
    var showHidden by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var refreshError by remember { mutableStateOf<String?>(null) }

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

    val grouped = remember(visibleAccounts, groupMode) {
        if (groupMode == AccountGroupMode.MEMBER) {
            visibleAccounts
                .groupBy { it.member.trim().ifEmpty { "Unassigned / Family" } }
                .toSortedMap(String.CASE_INSENSITIVE_ORDER)
                .map { (k, v) -> k to v.sortedBy { it.name.lowercase(Locale.ROOT) } }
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
            val buckets = visibleAccounts.groupBy { classifyAccountGroup(it) }
            order.mapNotNull { key ->
                val list = buckets[key]?.sortedBy { it.name.lowercase(Locale.ROOT) }
                if (list.isNullOrEmpty()) null else key to list
            }
        }
    }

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
        modifier = modifier.fillMaxSize(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = groupMode == AccountGroupMode.TYPE,
                        onClick = { groupMode = AccountGroupMode.TYPE },
                        label = { Text("By Type") },
                    )
                    FilterChip(
                        selected = groupMode == AccountGroupMode.MEMBER,
                        onClick = { groupMode = AccountGroupMode.MEMBER },
                        label = { Text("By Member") },
                    )
                }
                IconButton(onClick = { showHidden = !showHidden }) {
                    Icon(
                        imageVector = if (showHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                        contentDescription = if (showHidden) "Hide sidebar-hidden accounts" else "Show hidden accounts",
                    )
                }
            }

            if (!refreshError.isNullOrBlank()) {
                Text(
                    text = refreshError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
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
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Pull down to sync from finance-api or verify Server & Auth in Settings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    grouped.forEach { (sectionTitle, items) ->
                        item(key = "hdr-$sectionTitle") {
                            Text(
                                text = sectionTitle,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                            )
                        }
                        items(items, key = { "${it.dbName}:${it.id}" }) { acc ->
                            val deltaInfo = pendingDeltas[acc.id]
                            val effectiveBal = MoneyMath.addAmounts(acc.balance, deltaInfo?.netDelta ?: 0.0)
                            AccountRowCard(
                                account = acc,
                                effectiveBalance = effectiveBal,
                                pendingCount = deltaInfo?.pendingCount ?: 0,
                                pendingDelta = deltaInfo?.netDelta ?: 0.0,
                                onClick = { onOpenAccount(acc.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountRowCard(
    account: AccountEntity,
    effectiveBalance: Double,
    pendingCount: Int,
    pendingDelta: Double,
    onClick: () -> Unit,
) {
    val isNeg = effectiveBalance < -0.005
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = account.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = account.type,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (account.member.isNotBlank()) {
                        Text(
                            text = "• ${account.member}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (pendingCount > 0) {
                        Surface(
                            color = Color(0xFFDBEAFE),
                            contentColor = Color(0xFF1E40AF),
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Text(
                                text = "$pendingCount pending (${formatSignedCurrency(account.currencySymbol, pendingDelta)})",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
            Text(
                text = formatCurrency(account.currencySymbol, effectiveBalance),
                style = MaterialTheme.typography.titleSmall,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = if (isNeg) Color(0xFFB91C1C) else Color(0xFF047857),
            )
        }
    }
}

private fun classifyAccountGroup(acc: AccountEntity): String {
    val baseType = acc.type.split(" (").firstOrNull()?.trim()?.lowercase(Locale.ROOT).orEmpty()
    val nameLower = acc.name.lowercase(Locale.ROOT)
    return when {
        baseType.contains("investment") || baseType.contains("mutual fund") -> "INVESTMENTS"
        Regex("""\blic\b|policy|insurance|ppf|nps""").containsMatchIn(nameLower) || baseType == "asset" -> "ASSETS & INSURANCE"
        baseType == "checking" || baseType == "cash" -> "CASH & CHECKING"
        baseType == "savings" -> "SAVINGS"
        baseType == "credit card" -> "CREDIT CARDS"
        baseType == "loan" -> "LOANS & DEBT"
        else -> "OTHER"
    }
}

internal fun formatCurrency(symbol: String, amount: Double): String {
    val fmt = NumberFormat.getNumberInstance(Locale("en", "IN")).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }
    val prefix = if (amount < -0.005) "-" else ""
    return "$prefix$symbol${fmt.format(kotlin.math.abs(amount))}"
}

internal fun formatSignedCurrency(symbol: String, amount: Double): String {
    val fmt = NumberFormat.getNumberInstance(Locale("en", "IN")).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }
    val sign = if (amount >= 0) "+" else "-"
    return "$sign$symbol${fmt.format(kotlin.math.abs(amount))}"
}
