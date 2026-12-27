package com.hrk.myfinance.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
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
import com.hrk.myfinance.domain.ReportType
import com.hrk.myfinance.ui.screens.accounts.AccountsScreen
import com.hrk.myfinance.ui.screens.auth.LoginSettingsScreen
import com.hrk.myfinance.ui.screens.ledger.LedgerReportScreen
import com.hrk.myfinance.ui.screens.portfolio.PortfolioScreen
import com.hrk.myfinance.ui.screens.register.BankingRegisterScreen
import com.hrk.myfinance.ui.screens.reports.ReportDetailScreen
import com.hrk.myfinance.ui.screens.reports.ReportsHubScreen
import com.hrk.myfinance.ui.theme.JetBrainsMono
import com.hrk.myfinance.ui.theme.PlusJakartaSans
import kotlinx.coroutines.launch

val LocalNavBarCollapsed = compositionLocalOf { false }

sealed class TopRoute(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    data object Accounts : TopRoute("accounts", "Accounts", Icons.Rounded.AccountBalance, Icons.Outlined.AccountBalance)
    data object Ledger : TopRoute("ledger", "Ledger", Icons.AutoMirrored.Rounded.ReceiptLong, Icons.AutoMirrored.Outlined.ReceiptLong)
    data object Reports : TopRoute("reports", "Reports", Icons.AutoMirrored.Rounded.ReceiptLong, Icons.AutoMirrored.Outlined.ReceiptLong)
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
    var pendingLedgerTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    val tabs = listOf(TopRoute.Accounts, TopRoute.Reports, TopRoute.Portfolio, TopRoute.Settings)
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val barSurfaceColor = if (isDark) MaterialTheme.colorScheme.surface else Color.White
    val hairlineColor = if (isDark) Color(0xFF232F44) else Color(0xFFB8C7C0)
    val titleColor = if (isDark) MaterialTheme.colorScheme.onSurface else Color(0xFF020617)
    val mutedColor = if (isDark) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF334155)
    val activeEmerald = if (isDark) Color(0xFF10B981) else Color(0xFF065F46)
    val activeIndicator = if (isDark) Color(0xFF064E3B) else Color(0xFFD1FAE5)
    val dbPillBg = if (isDark) Color(0xFF1E293B) else Color.White
    val dbPillBorder = if (isDark) Color(0xFF2D3E58) else Color(0xFF065F46)

    var isNavCollapsed by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {},
        bottomBar = {},
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding()),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = Color(0xFF062C22),
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, Color(0xFF0F4C3A)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                        ) {
                            Text(
                                text = "MyFinance",
                                fontFamily = PlusJakartaSans,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color(0xFF065F46),
                                border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.55f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Storage,
                                        contentDescription = null,
                                        tint = Color(0xFF34D399),
                                        modifier = Modifier.size(10.dp),
                                    )
                                    Text(
                                        text = settings.activeDb,
                                        fontFamily = JetBrainsMono,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color.White,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }

                        SyncStatusChip(
                            isOnline = isOnline,
                            queueItems = queueItems,
                            onClick = { showSyncSheet = true },
                        )
                    }
                }
            }

            CompositionLocalProvider(LocalNavBarCollapsed provides isNavCollapsed) {
                NavHost(
                    navController = navController,
                    startDestination = TopRoute.Accounts.route,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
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
                    onSelectAccount = { targetId ->
                        if (targetId != accountId) {
                            navController.navigate("register/$targetId") {
                                popUpTo("register/$accountId") { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    },
                )
            }
            composable(TopRoute.Ledger.route) {
                LedgerReportScreen(
                    container = container,
                    dbName = settings.activeDb,
                    isOnline = isOnline,
                    initialLedgerName = pendingLedgerTarget?.first,
                    initialSearchQuery = pendingLedgerTarget?.second,
                    onConsumedInitialTarget = { pendingLedgerTarget = null },
                )
            }
            composable(TopRoute.Portfolio.route) {
                PortfolioScreen(
                    container = container,
                    dbName = settings.activeDb,
                    isOnline = isOnline,
                    queueItems = queueItems,
                    onOpenSyncQueue = { showSyncSheet = true },
                    onOpenFullLedger = { ledgerName, search ->
                        pendingLedgerTarget = ledgerName to search
                        navController.navigate(TopRoute.Ledger.route) {
                            popUpTo(navController.graph.startDestinationId) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
            composable(TopRoute.Settings.route) {
                LoginSettingsScreen(container = container, settings = settings)
            }
            composable("reports") {
                ReportsHubScreen(
                    onBack = { navController.popBackStack() },
                    onOpenReport = { type ->
                        navController.navigate("report/${type.id}") {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(
                route = "report/{reportId}",
                arguments = listOf(navArgument("reportId") { type = NavType.StringType }),
            ) { backStackEntry ->
                val reportId = backStackEntry.arguments?.getString("reportId").orEmpty()
                ReportDetailScreen(
                    container = container,
                    dbName = settings.activeDb,
                    reportType = ReportType.fromId(reportId),
                    onBack = { navController.popBackStack() },
                    onOpenLedger = { ledgerName, search ->
                        pendingLedgerTarget = ledgerName to search.orEmpty()
                        navController.navigate(TopRoute.Ledger.route) {
                            popUpTo(navController.graph.startDestinationId) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
            }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding(),
                contentAlignment = Alignment.BottomCenter,
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = !isNavCollapsed,
                    enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 8.dp, top = 2.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // Subtle downward-chevron handle centered on the top edge of the floating dock
                        Surface(
                            shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
                            color = Color(0xFF064E3B),
                            border = BorderStroke(1.dp, Color(0xFF0F4C3A)),
                            modifier = Modifier
                                .width(56.dp)
                                .height(20.dp)
                                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                                .pointerInput(Unit) {
                                    detectVerticalDragGestures { _, dragAmount ->
                                        if (dragAmount > 8f) isNavCollapsed = true
                                    }
                                }
                                .clickable { isNavCollapsed = true },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Collapse navigation",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(32.dp),
                            color = Color(0xFF062C22),
                            shadowElevation = 10.dp,
                            border = BorderStroke(1.dp, Color(0xFF0F4C3A)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(58.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                tabs.forEach { tab ->
                                    val selected = currentRoute == tab.route ||
                                        (tab == TopRoute.Reports && (currentRoute.startsWith("report") || currentRoute == TopRoute.Ledger.route))
                                    Surface(
                                        shape = RoundedCornerShape(24.dp),
                                        color = if (selected) Color(0xFF065F46) else Color.Transparent,
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(24.dp))
                                            .clickable {
                                                navController.navigate(tab.route) {
                                                    popUpTo(navController.graph.startDestinationId) { saveState = true }
                                                    launchSingleTop = true
                                                    restoreState = true
                                                }
                                            },
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxSize(),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = tab.label,
                                                    tint = if (selected) Color.White else Color(0xFFA7F3D0).copy(alpha = 0.78f),
                                                    modifier = Modifier.size(19.dp),
                                                )
                                                if (selected) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(5.dp)
                                                            .clip(CircleShape)
                                                            .background(Color(0xFF10B981)),
                                                    )
                                                }
                                            }
                                            Text(
                                                text = tab.label,
                                                fontFamily = PlusJakartaSans,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                fontSize = 10.5.sp,
                                                color = if (selected) Color.White else Color(0xFFA7F3D0).copy(alpha = 0.78f),
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = isNavCollapsed,
                    enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                ) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
                        color = Color(0xFF064E3B),
                        shadowElevation = 8.dp,
                        border = BorderStroke(1.dp, Color(0xFF0F4C3A)),
                        modifier = Modifier
                            .width(60.dp)
                            .height(24.dp)
                            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                            .pointerInput(Unit) {
                                detectVerticalDragGestures { _, dragAmount ->
                                    if (dragAmount < -8f) isNavCollapsed = false
                                }
                            }
                            .clickable { isNavCollapsed = false },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowUp,
                                contentDescription = "Expand navigation",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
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
