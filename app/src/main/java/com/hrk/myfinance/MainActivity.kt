package com.hrk.myfinance

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.hrk.myfinance.data.preferences.AppSettings
import com.hrk.myfinance.ui.navigation.MyFinanceNavShell
import com.hrk.myfinance.ui.theme.MyFinanceTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as MyFinanceApp).container

        setContent {
            val settings by container.settingsDataStore.settingsFlow.collectAsState(initial = AppSettings())
            MyFinanceTheme(themeMode = settings.themeMode) {
                MyFinanceNavShell(container = container)
            }
        }
    }
}
