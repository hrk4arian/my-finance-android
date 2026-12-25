package com.hrk.myfinance.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.hrk.myfinance.R

val PlusJakartaSans = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold),
)

val JetBrainsMono = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono, FontWeight.Bold),
)

val PortfolioTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = JetBrainsMono,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-1.0).sp,
    ),
    displayMedium = TextStyle(
        fontFamily = JetBrainsMono,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.75).sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = PlusJakartaSans,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.25).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = PlusJakartaSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.15).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = PlusJakartaSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = PlusJakartaSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.1.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = PlusJakartaSans,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = PlusJakartaSans,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = PlusJakartaSans,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = PlusJakartaSans,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 15.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = PlusJakartaSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.15.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = PlusJakartaSans,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.2.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = JetBrainsMono,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.25.sp,
    ),
)

// Obsidian & Dark Slate core surfaces
val ObsidianBg = Color(0xFF0D1117)
val DarkSlateSurface = Color(0xFF121824)
val ElevatedSlate = Color(0xFF172030)
val HigherSlate = Color(0xFF1E293B)
val SubtleBorder = Color(0xFF232F44)
val HighlightBorder = Color(0xFF2D3E58)

// Emerald / Teal Brand Accents
val PortfolioEmeraldPrimary = Color(0xFF10B981)
val PortfolioEmeraldDeep = Color(0xFF059669)
val PortfolioEmeraldBright = Color(0xFF34D399)
val PortfolioEmeraldContainer = Color(0xFF064E3B)
val PortfolioEmeraldTint = Color(0x2610B981)

// Asset Allocation & Semantic Chart Palette
val ChartEquity = Color(0xFF10B981)
val ChartMutualFunds = Color(0xFF06B6D4)
val ChartIndexFunds = Color(0xFF3B82F6)
val ChartFixedDeposits = Color(0xFFF59E0B)
val ChartOtherAssets = Color(0xFF8B5CF6)
val ChartGold = Color(0xFFEAB308)

// Status & Text Tokens
val PortfolioTextPrimary = Color(0xFFF1F5F9)
val PortfolioTextSecondary = Color(0xFF94A3B8)
val PortfolioTextMuted = Color(0xFF64748B)

val PositiveGreen = Color(0xFF10B981)
val PositiveBg = Color(0x1F10B981)
val NegativeRed = Color(0xFFF87171)
val NegativeBg = Color(0x1FEF4444)
val WarningAmber = Color(0xFFFBBF24)
val WarningBg = Color(0x1FF59E0B)
val InfoCyan = Color(0xFF22D3EE)
val InfoBg = Color(0x1F06B6D4)

// Member Avatar Tints
val MemberHrkColor = Color(0xFF10B981)
val MemberAhkColor = Color(0xFF06B6D4)
val MemberSrkColor = Color(0xFFF59E0B)
val MemberJhkColor = Color(0xFF3B82F6)
val MemberSaloniColor = Color(0xFF8B5CF6)

// Asset Group Drill-Down Palette
val DrillDownBg = Color(0xFF111622)
val DrillDownSurface = Color(0xFF171E2C)
val DrillDownSheetBg = Color(0xFF161B26)
val DrillDownDivider = Color(0xFF263042)
val FilterChipActiveGreen = Color(0xFF0E8A63)
val BadgePositiveSolid = Color(0xFF15803D)
val BadgeNegativeSolid = Color(0xFFB91C1C)

data class PortfolioPalette(
    val isDark: Boolean,
    val screenBg: Color,
    val cardBg: Color,
    val elevatedBg: Color,
    val higherBg: Color,
    val subtleBorder: Color,
    val highlightBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val positiveText: Color,
    val negativeText: Color,
    val drillDownBg: Color,
    val drillDownSurface: Color,
    val drillDownSheetBg: Color,
    val drillDownDivider: Color,
)

@Composable
fun rememberPortfolioPalette(): PortfolioPalette {
    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.background.luminance() < 0.5f
    return remember(isDark, colorScheme) {
        if (isDark) {
            PortfolioPalette(
                isDark = true,
                screenBg = ObsidianBg,
                cardBg = DarkSlateSurface,
                elevatedBg = ElevatedSlate,
                higherBg = HigherSlate,
                subtleBorder = SubtleBorder,
                highlightBorder = HighlightBorder,
                textPrimary = PortfolioTextPrimary,
                textSecondary = PortfolioTextSecondary,
                textMuted = PortfolioTextMuted,
                positiveText = PositiveGreen,
                negativeText = NegativeRed,
                drillDownBg = DrillDownBg,
                drillDownSurface = DrillDownSurface,
                drillDownSheetBg = DrillDownSheetBg,
                drillDownDivider = DrillDownDivider,
            )
        } else {
            PortfolioPalette(
                isDark = false,
                screenBg = colorScheme.background,
                cardBg = colorScheme.surface,
                elevatedBg = colorScheme.surfaceContainerLow,
                higherBg = colorScheme.surfaceContainer,
                subtleBorder = colorScheme.outlineVariant,
                highlightBorder = colorScheme.outline,
                textPrimary = colorScheme.onSurface,
                textSecondary = colorScheme.onSurfaceVariant,
                textMuted = colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                positiveText = PortfolioEmeraldDeep,
                negativeText = Color(0xFFDC2626),
                drillDownBg = colorScheme.background,
                drillDownSurface = colorScheme.surfaceContainerLow,
                drillDownSheetBg = colorScheme.surface,
                drillDownDivider = colorScheme.outlineVariant,
            )
        }
    }
}
