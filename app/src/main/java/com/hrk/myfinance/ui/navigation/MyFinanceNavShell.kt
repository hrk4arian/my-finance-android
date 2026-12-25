package com.hrk.myfinance.ui.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.hrk.myfinance.AppContainer
import com.hrk.myfinance.data.preferences.AppSettings
import com.hrk.myfinance.sync.SyncScheduler
import com.hrk.myfinance.ui.components.SyncQueueSheet
import com.hrk.myfinance.ui.components.SyncStatusChip
import com.hrk.myfinance.ui.screens.accounts.AccountsScreen
import com.hrk.myfinance.ui.screens.auth.LoginSettingsScreen
import com.hrk.myfinance.ui.screens.ledger.LedgerReportScreen
import com.hrk.myfinance.ui.screens.portfolio.PortfolioScreen
import com.hrk.myfinance.ui.screens.register.BankingRegisterScreen
import com.hrk.myfinance.ui.theme.JetBrainsMono
import com.hrk.myfinance.ui.theme.PlusJakartaSans
import kotlinx.coroutines.launch

sealed class TopRoute(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    data object Accounts : TopRoute("accounts", "Accounts", Icons.Rounded.AccountBalance, Icons.Outlined.AccountBalance)
    data object Ledger : TopRoute("ledger", "Ledger", Icons.AutoMirrored.Rounded.ReceiptLong, Icons.AutoMirrored.Outlined.ReceiptLong)
    data object Portfolio : TopRoute("portfolio", "Portfolio", Icons.Rounded.Assessment, Icons.Outlined.Assessment)
    data object Settings : TopRoute("settings", "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyFinanceNavShell(container: AppContainer) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: TopRoute.Settings.route

    val settings by container.settingsDataStore.settingsFlow.collectAsState(initial = AppSettings())
    val isOnline by container.connectivityObserver.isOnline.collectAsState()
    val queueItems by container.syncRepository.observeQueue().collectAsState(initial = emptyList())
    var showSyncSheet by remember { mutableStateOf(false) }

    val tabs = listOf(TopRoute.Accounts, TopRoute.Ledger, TopRoute.Portfolio, TopRoute.Settings)
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val barSurfaceColor = if (isDark) MaterialTheme.colorScheme.surface else Color.White
    val hairlineColor = if (isDark) Color(0xFF232F44) else Color(0xFFB8C7C0)
    val titleColor = if (isDark) MaterialTheme.colorScheme.onSurface else Color(0xFF020617)
    val mutedColor = if (isDark) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF334155)
    val activeEmerald = if (isDark) Color(0xFF10B981) else Color(0xFF065F46)
    val activeIndicator = if (isDark) Color(0xFF064E3B) else Color(0xFFD1FAE5)
    val dbPillBg = if (isDark) Color(0xFF1E293B) else Color.White
    val dbPillBorder = if (isDark) Color(0xFF2D3E58) else Color(0xFF065F46)

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = barSurfaceColor,
                        titleContentColor = titleColor,
                    ),
                    title = {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "MyFinance",
                                fontFamily = PlusJakartaSans,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = titleColor,
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = dbPillBg,
                                border = BorderStroke(1.dp, dbPillBorder),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Storage,
                                        contentDescription = null,
                                        tint = activeEmerald,
                                        modifier = Modifier.size(11.dp),
                                    )
                                    Text(
                                        text = settings.activeDb,
                                        fontFamily = JetBrainsMono,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (isDark) mutedColor else Color(0xFF0F172A),
                                    )
                                }
                            }
                        }
                    },
                    actions = {
                        SyncStatusChip(
                            isOnline = isOnline,
                            queueItems = queueItems,
                            onClick = { showSyncSheet = true },
                            modifier = Modifier.padding(end = 12.dp),
                        )
                    },
                )
                HorizontalDivider(color = hairlineColor, thickness = 1.dp)
            }
        },
        bottomBar = {
            Column {
                HorizontalDivider(color = hairlineColor, thickness = 1.dp)
                NavigationBar(
                    containerColor = barSurfaceColor,
                    tonalElevation = 0.dp,
                ) {
                    tabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.startDestinationId) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label,
                                )
                            },
                            label = {
                                Text(
                                    text = tab.label,
                                    fontFamily = PlusJakartaSans,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 11.sp,
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = activeEmerald,
                                selectedTextColor = activeEmerald,
                                indicatorColor = activeIndicator,
                                unselectedIconColor = mutedColor,
                                unselectedTextColor = mutedColor,
                            ),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TopRoute.Accounts.route,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(TopRoute.Accounts.route) {
                AccountsScreen(
                    container = container,
                    dbName = settings.activeDb,
                    isOnline = isOnline,
                    onOpenAccount = { accountId ->
                        navController.navigate("register/$accountId")
                    },
                )
            }
            composable(
                route = "register/{accountId}",
                arguments = listOf(navArgument("accountId") { type = NavType.LongType }),
            ) { backStackEntry ->
                val accountId = backStackEntry.arguments?.getLong("accountId") ?: return@composable
                BankingRegisterScreen(
                    container = container,
                    dbName = settings.activeDb,
                    accountId = accountId,
                    isOnline = isOnline,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(TopRoute.Ledger.route) {
                LedgerReportScreen(
                    container = container,
                    dbName = settings.activeDb,
                    isOnline = isOnline,
                )
            }
            composable(TopRoute.Portfolio.route) {
                PortfolioScreen(
                    container = container,
                    dbName = settings.activeDb,
                    isOnline = isOnline,
                    queueItems = queueItems,
                    onOpenSyncQueue = { showSyncSheet = true },
                )
            }
            composable(TopRoute.Settings.route) {
                LoginSettingsScreen(container = container, settings = settings)
            }
        }
    }

    if (showSyncSheet) {
        SyncQueueSheet(
            isOnline = isOnline,
            queueItems = queueItems,
            onSyncNow = { SyncScheduler.enqueueSync(context, replace = true) },
            onRetryItem = { id ->
                scope.launch {
                    container.syncRepository.retryItem(id)
                    SyncScheduler.enqueueSync(context, replace = true)
                }
            },
            onRetryAll = {
                scope.launch {
                    container.syncRepository.retryAllFailed()
                    SyncScheduler.enqueueSync(context, replace = true)
                }
            },
            onDiscardItem = { id ->
                scope.launch {
                    container.syncRepository.discardItem(id)
                }
            },
            onDismiss = { showSyncSheet = false },
        )
    }
}

@Composable
private fun PlaceholderScreen(title: String, subtitle: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}
