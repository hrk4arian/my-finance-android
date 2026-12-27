package com.hrk.myfinance.ui.screens.reports

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hrk.myfinance.domain.ReportCategoryGroup
import com.hrk.myfinance.domain.ReportType
import com.hrk.myfinance.ui.theme.PlusJakartaSans

@Composable
fun ReportsHubScreen(
    onBack: () -> Unit,
    onOpenReport: (ReportType) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val screenBg = if (isDark) MaterialTheme.colorScheme.background else Color(0xFFEDF2F0)
    val cardBg = if (isDark) MaterialTheme.colorScheme.surface else Color.White
    val borderColor = if (isDark) Color(0xFF232F44) else Color(0xFFB8C7C0)
    val textPrimary = if (isDark) Color(0xFFF1F5F9) else Color(0xFF020617)
    val textSecondary = if (isDark) Color(0xFF94A3B8) else Color(0xFF334155)
    val emerald = if (isDark) Color(0xFF10B981) else Color(0xFF065F46)

    val coreReports = ReportType.entries.filter { it.group == ReportCategoryGroup.CORE }
    val analysisReports = ReportType.entries.filter { it.group == ReportCategoryGroup.ANALYSIS }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(screenBg),
    ) {
        // Compact header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = cardBg,
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onBack),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = emerald,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Back",
                        fontFamily = PlusJakartaSans,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = emerald,
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Reports",
                    fontFamily = PlusJakartaSans,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = textPrimary,
                )
                Text(
                    text = "Offline Room SQLite • 11 reports",
                    fontFamily = PlusJakartaSans,
                    fontSize = 11.sp,
                    color = textSecondary,
                )
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "hdr-core") {
                Text(
                    text = ReportCategoryGroup.CORE.label,
                    fontFamily = PlusJakartaSans,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    color = textSecondary,
                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                )
            }
            items(coreReports, key = { it.id }) { report ->
                ReportHubCard(
                    report = report,
                    icon = reportIcon(report),
                    cardBg = cardBg,
                    borderColor = borderColor,
                    textPrimary = textPrimary,
                    textSecondary = textSecondary,
                    emerald = emerald,
                    onClick = { onOpenReport(report) },
                )
            }

            item(key = "hdr-analysis") {
                Text(
                    text = ReportCategoryGroup.ANALYSIS.label,
                    fontFamily = PlusJakartaSans,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    color = textSecondary,
                    modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                )
            }
            items(analysisReports, key = { it.id }) { report ->
                ReportHubCard(
                    report = report,
                    icon = reportIcon(report),
                    cardBg = cardBg,
                    borderColor = borderColor,
                    textPrimary = textPrimary,
                    textSecondary = textSecondary,
                    emerald = emerald,
                    onClick = { onOpenReport(report) },
                )
            }
        }
    }
}

@Composable
private fun ReportHubCard(
    report: ReportType,
    icon: ImageVector,
    cardBg: Color,
    borderColor: Color,
    textPrimary: Color,
    textSecondary: Color,
    emerald: Color,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = cardBg,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(emerald.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = emerald,
                    modifier = Modifier.size(19.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = report.title,
                    fontFamily = PlusJakartaSans,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textPrimary,
                )
                Text(
                    text = report.subtitle,
                    fontFamily = PlusJakartaSans,
                    fontSize = 11.5.sp,
                    color = textSecondary,
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Open",
                tint = textSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private fun reportIcon(type: ReportType): ImageVector = when (type) {
    ReportType.BALANCE_SHEET -> Icons.Rounded.AccountBalance
    ReportType.PROFIT_LOSS -> Icons.Rounded.Analytics
    ReportType.ACCOUNT_LEDGER -> Icons.AutoMirrored.Rounded.ReceiptLong
    ReportType.INCOME_EXPENSE -> Icons.Rounded.Payments
    ReportType.ACC_SUMMARY -> Icons.Rounded.Summarize
    ReportType.CASH_BALANCES -> Icons.Rounded.AccountBalanceWallet
    ReportType.BANKING_TXNS -> Icons.AutoMirrored.Rounded.ReceiptLong
    ReportType.HOLDINGS_REPORT -> Icons.Rounded.PieChart
    ReportType.REALIZED_GAINS -> Icons.Rounded.TrendingUp
    ReportType.CUSTOM_REPORT -> Icons.Rounded.FilterList
    ReportType.SPLIT_REPORT -> Icons.Rounded.CallSplit
}
