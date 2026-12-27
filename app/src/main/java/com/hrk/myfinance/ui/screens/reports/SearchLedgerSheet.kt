package com.hrk.myfinance.ui.screens.reports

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hrk.myfinance.data.local.entity.AccountEntity
import com.hrk.myfinance.data.local.entity.TransactionEntity
import com.hrk.myfinance.domain.AccountsSummaryCalculator
import com.hrk.myfinance.ui.theme.PlusJakartaSans
import java.util.Locale

sealed class SearchLedgerItem(
    val id: String,
    val name: String,
    val subtitle: String,
    val badge: String,
    val section: String,
) {
    class Account(val entity: AccountEntity, section: String, badge: String) : SearchLedgerItem(
        id = "acc-${entity.id}",
        name = entity.name,
        subtitle = listOf(entity.type, entity.member).filter { it.isNotBlank() }.joinToString(" • "),
        badge = badge,
        section = section,
    )

    class Payee(payeeName: String, count: Int) : SearchLedgerItem(
        id = "payee-${payeeName.lowercase(Locale.ROOT)}",
        name = payeeName,
        subtitle = "Payee • Vendor / Party Ledger ($count)",
        badge = "Payee",
        section = "PAYEES",
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchLedgerSheet(
    accounts: List<AccountEntity>,
    transactions: List<TransactionEntity>,
    selectedAccountId: Long?,
    onSelectAccount: (AccountEntity) -> Unit,
    onSelectPayee: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val sheetBg = if (isDark) MaterialTheme.colorScheme.surface else Color.White
    val borderColor = if (isDark) Color(0xFF232F44) else Color(0xFFCBD5E1)
    val textPrimary = if (isDark) Color(0xFFF1F5F9) else Color(0xFF020617)
    val textSecondary = if (isDark) Color(0xFF94A3B8) else Color(0xFF475569)
    val emerald = if (isDark) Color(0xFF10B981) else Color(0xFF065F46)
    val inputBg = if (isDark) Color(0xFF0F172A) else Color(0xFFF8FAFC)

    var query by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf("All") }

    val allItems = remember(accounts, transactions) {
        val accItems = accounts.filter { !it.isClosed }.map { acc ->
            when (AccountsSummaryCalculator.classifyAccountGroup(acc)) {
                "CASH & CHECKING", "SAVINGS", "CREDIT CARDS" ->
                    SearchLedgerItem.Account(acc, "BANKS", "Bank")
                "INVESTMENTS" ->
                    SearchLedgerItem.Account(acc, "INVESTMENTS", "Investment")
                else ->
                    SearchLedgerItem.Account(acc, "ACCOUNTS", "Account")
            }
        }
        val payeeCounts = LinkedHashMap<String, Pair<String, Int>>()
        transactions.forEach { t ->
            if (!t.isPendingDelete) {
                val p = t.payee.trim()
                if (p.isNotEmpty()) {
                    val key = p.lowercase(Locale.ROOT)
                    val existing = payeeCounts[key]
                    payeeCounts[key] = if (existing == null) (p to 1) else (existing.first to existing.second + 1)
                }
            }
        }
        val payeeItems = payeeCounts.values
            .sortedBy { it.first.lowercase(Locale.ROOT) }
            .map { (name, cnt) -> SearchLedgerItem.Payee(name, cnt) }
        accItems + payeeItems
    }

    val filteredItems = remember(allItems, query, activeFilter) {
        val q = query.trim().lowercase(Locale.ROOT)
        allItems.filter { item ->
            val filterOk = when (activeFilter) {
                "Accounts" -> item is SearchLedgerItem.Account
                "Payees" -> item is SearchLedgerItem.Payee
                "Banks" -> item.section == "BANKS"
                "Investments" -> item.section == "INVESTMENTS"
                else -> true
            }
            val queryOk = q.isEmpty() ||
                item.name.lowercase(Locale.ROOT).contains(q) ||
                item.subtitle.lowercase(Locale.ROOT).contains(q)
            filterOk && queryOk
        }
    }

    val grouped = remember(filteredItems) {
        val order = listOf("PAYEES", "BANKS", "INVESTMENTS", "ACCOUNTS")
        val map = filteredItems.groupBy { it.section }
        order.mapNotNull { key ->
            val list = map[key]
            if (list.isNullOrEmpty()) null else key to list
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetBg,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 8.dp, bottom = 2.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(borderColor),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .padding(bottom = 12.dp),
        ) {
            // Top Row: Title + Close ×
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Search Ledger",
                    fontFamily = PlusJakartaSans,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = textPrimary,
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Rounded pill search input
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .height(42.dp)
                    .background(inputBg, RoundedCornerShape(999.dp))
                    .border(1.dp, borderColor, RoundedCornerShape(999.dp))
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Type account or payee name...",
                                fontSize = 13.5.sp,
                                color = textSecondary,
                                maxLines = 1,
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.5.sp,
                                color = textPrimary,
                            ),
                            cursorBrush = SolidColor(emerald),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (query.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear",
                            tint = textSecondary,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { query = "" },
                        )
                    }
                }
            }

            // Horizontal filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("All", "Accounts", "Payees", "Banks", "Investments").forEach { pill ->
                    val active = activeFilter == pill
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (active) emerald else inputBg,
                        border = BorderStroke(1.dp, if (active) emerald else borderColor),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { activeFilter = pill },
                    ) {
                        Text(
                            text = pill,
                            fontFamily = PlusJakartaSans,
                            fontSize = 11.5.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) Color.White else textPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            HorizontalDivider(color = borderColor)

            // Grouped Results List
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (grouped.isEmpty()) {
                    item {
                        Text(
                            text = "No matching accounts or payees.",
                            fontSize = 13.sp,
                            color = textSecondary,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
                grouped.forEach { (sectionTitle, items) ->
                    item(key = "hdr-$sectionTitle") {
                        Text(
                            text = sectionTitle,
                            fontFamily = PlusJakartaSans,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = textSecondary,
                            modifier = Modifier.padding(start = 6.dp, top = 8.dp, bottom = 2.dp),
                        )
                    }
                    items(items, key = { it.id }) { item ->
                        val isSelected = item is SearchLedgerItem.Account && item.entity.id == selectedAccountId
                        val (icon, tint) = iconAndTint(item, emerald)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) emerald.copy(alpha = 0.1f) else Color.Transparent,
                            border = if (isSelected) BorderStroke(1.dp, emerald.copy(alpha = 0.45f)) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    when (item) {
                                        is SearchLedgerItem.Account -> onSelectAccount(item.entity)
                                        is SearchLedgerItem.Payee -> onSelectPayee(item.name)
                                    }
                                    onDismiss()
                                },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(tint.copy(alpha = 0.13f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = tint,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        fontFamily = PlusJakartaSans,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (item.subtitle.isNotBlank()) {
                                        Text(
                                            text = item.subtitle,
                                            fontSize = 11.sp,
                                            color = textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = tint.copy(alpha = 0.12f),
                                ) {
                                    Text(
                                        text = item.badge,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = tint,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = borderColor)
            Text(
                text = "Showing ${filteredItems.size} matching results",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = textSecondary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

private fun iconAndTint(item: SearchLedgerItem, emerald: Color): Pair<ImageVector, Color> = when (item.section) {
    "BANKS" -> Icons.Rounded.AccountBalance to emerald
    "INVESTMENTS" -> Icons.AutoMirrored.Rounded.TrendingUp to Color(0xFF4F46E5)
    "ACCOUNTS" -> Icons.Rounded.AccountBalanceWallet to Color(0xFFD97706)
    else -> Icons.Rounded.Storefront to Color(0xFF0284C7)
}
