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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hrk.myfinance.data.local.entity.PortfolioHoldingEntity
import com.hrk.myfinance.domain.AllocationSlice
import com.hrk.myfinance.domain.PortfolioCalculator
import com.hrk.myfinance.ui.components.assetClassAccentColor
import com.hrk.myfinance.ui.theme.ChartEquity
import com.hrk.myfinance.ui.theme.InfoCyan
import com.hrk.myfinance.ui.theme.JetBrainsMono
import com.hrk.myfinance.ui.theme.PortfolioEmeraldBright
import com.hrk.myfinance.ui.theme.PortfolioEmeraldPrimary
import com.hrk.myfinance.ui.theme.PortfolioPalette
import java.util.Locale

@Composable
fun PortfolioAnalyticsView(
    holdings: List<PortfolioHoldingEntity>,
    allocationSlices: List<AllocationSlice>,
    serverXirr: Double?,
    onSelectMember: (String) -> Unit,
    palette: PortfolioPalette,
    modifier: Modifier = Modifier,
) {
    val analytics = remember(holdings) {
        PortfolioCalculator.computeAnalyticsSummary(holdings)
    }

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
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "analytics_header") {
                Column {
                    Text(
                        text = "Analytics",
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "XIRR performance, member contribution & investment ratios",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
            }

            item(key = "cost_vs_value_card") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = palette.cardBg,
                    border = BorderStroke(1.dp, palette.subtleBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Capital & Unrealised Return",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = PortfolioCalculator.formatPercent(analytics.totalPnlPct),
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                                color = if (analytics.totalPnl >= 0) palette.positiveText else palette.negativeText,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text("Invested Cost", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                                Text(
                                    text = PortfolioCalculator.formatIndianInr(analytics.totalInvested, withDecimals = false),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = palette.textPrimary,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Current Value", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                                Text(
                                    text = PortfolioCalculator.formatIndianInr(analytics.totalCurrentValue, withDecimals = false),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = if (palette.isDark) PortfolioEmeraldBright else PortfolioEmeraldPrimary,
                                )
                            }
                        }

                        val ratio = if (analytics.totalCurrentValue > 0.0) {
                            (analytics.totalInvested / analytics.totalCurrentValue).toFloat().coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        LinearProgressIndicator(
                            progress = { ratio },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = PortfolioEmeraldPrimary,
                            trackColor = palette.higherBg,
                        )

                        Text(
                            text = "Note: Historical growth curve (1W/1M/1Y/3Y) is omitted because finance-api does not expose a historical return-series endpoint.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textMuted,
                        )
                    }
                }
            }

            item(key = "health_metrics") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Portfolio Health",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        HealthMetricTile(
                            title = "Equity + MF Exposure",
                            value = String.format(Locale.US, "%.1f%%", analytics.equityAndMfSharePct),
                            subtitle = PortfolioCalculator.formatCompactInr(analytics.equityAndMfValue, decimals = 2),
                            accent = ChartEquity,
                            palette = palette,
                            modifier = Modifier.weight(1f),
                        )
                        HealthMetricTile(
                            title = "Portfolio XIRR",
                            value = PortfolioCalculator.formatXirr(serverXirr),
                            subtitle = "${analytics.holdingsCount} holdings • ${analytics.distinctAccountsCount} accts",
                            accent = InfoCyan,
                            palette = palette,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        HealthMetricTile(
                            title = "Unrealised P&L",
                            value = PortfolioCalculator.formatCompactInr(analytics.totalPnl, decimals = 2, showSign = true),
                            subtitle = PortfolioCalculator.formatPercent(analytics.totalPnlPct),
                            accent = if (analytics.totalPnl >= 0) palette.positiveText else palette.negativeText,
                            palette = palette,
                            modifier = Modifier.weight(1f),
                        )
                        HealthMetricTile(
                            title = "1D Momentum",
                            value = PortfolioCalculator.formatCompactInr(analytics.dayGain, decimals = 2, showSign = true),
                            subtitle = PortfolioCalculator.formatPercent(analytics.dayGainPct),
                            accent = if (analytics.dayGain >= 0) palette.positiveText else palette.negativeText,
                            palette = palette,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            if (allocationSlices.isNotEmpty()) {
                item(key = "asset_class_mix") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = palette.cardBg,
                        border = BorderStroke(1.dp, palette.subtleBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "Asset Class Share",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary,
                            )
                            allocationSlices.forEach { slice ->
                                val accent = assetClassAccentColor(slice.groupKey)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = slice.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = palette.textPrimary,
                                        )
                                        Text(
                                            text = "${PortfolioCalculator.formatCompactInr(slice.amount, decimals = 1)} (${String.format(Locale.US, "%.1f%%", slice.percentage)})",
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = JetBrainsMono,
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                            color = palette.textSecondary,
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { (slice.percentage / 100.0).toFloat().coerceIn(0f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp)),
                                        color = accent,
                                        trackColor = palette.higherBg,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (analytics.memberShares.isNotEmpty()) {
                item(key = "member_allocation") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = palette.cardBg,
                        border = BorderStroke(1.dp, palette.subtleBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "Member Investment Share",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary,
                            )
                            analytics.memberShares.forEach { share ->
                                val accent = memberBadgeColor(share.memberId)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onSelectMember(share.memberId) }
                                        .padding(vertical = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(accent),
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = share.memberId,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = palette.textPrimary,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = "${PortfolioCalculator.formatCompactInr(share.marketValue, decimals = 1)} • ${String.format(Locale.US, "%.1f%%", share.sharePct)}",
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = JetBrainsMono,
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                            color = palette.textPrimary,
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { (share.sharePct / 100.0).toFloat().coerceIn(0f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp)),
                                        color = accent,
                                        trackColor = palette.higherBg,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthMetricTile(
    title: String,
    value: String,
    subtitle: String,
    accent: Color,
    palette: PortfolioPalette,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, palette.subtleBorder),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                ),
                color = accent,
                maxLines = 1,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                color = palette.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun memberBadgeColor(memberId: String): Color = when (memberId.uppercase(Locale.ROOT)) {
    "HRK" -> Color(0xFF10B981)
    "AHK" -> Color(0xFF06B6D4)
    "SRK" -> Color(0xFFF59E0B)
    "JHK" -> Color(0xFF3B82F6)
    "SALONI" -> Color(0xFF8B5CF6)
    else -> PortfolioEmeraldPrimary
}
