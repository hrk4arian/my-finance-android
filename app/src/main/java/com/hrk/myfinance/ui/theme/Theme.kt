package com.hrk.myfinance.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val EmeraldPrimary = Color(0xFF143D2B)
val EmeraldAccent = Color(0xFF2FA86E)
val EmeraldMintBg = Color(0xFFEAF6F0)
val EmeraldDarkBg = Color(0xFF0B1E16)

private val LightColors = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    secondary = EmeraldAccent,
    onSecondary = Color.White,
    background = Color(0xFFF8FAFC),
    surface = Color.White,
    surfaceVariant = EmeraldMintBg,
)

private val DarkColors = darkColorScheme(
    primary = EmeraldAccent,
    onPrimary = Color(0xFF062015),
    secondary = Color(0xFF6EE7B7),
    background = Color(0xFF0B1220),
    surface = Color(0xFF111B2E),
    surfaceVariant = EmeraldDarkBg,
)

@Composable
fun MyFinanceTheme(
    themeMode: String = "system",
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        content = content,
    )
}
