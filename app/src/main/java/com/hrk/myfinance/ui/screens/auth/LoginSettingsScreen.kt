package com.hrk.myfinance.ui.screens.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.hrk.myfinance.AppContainer
import com.hrk.myfinance.data.preferences.AppSettings
import com.hrk.myfinance.ui.theme.PlusJakartaSans
import kotlinx.coroutines.launch

@Composable
fun LoginSettingsScreen(
    container: AppContainer,
    settings: AppSettings,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var lanUrl by remember(settings.lanUrl) { mutableStateOf(settings.lanUrl) }
    var tailscaleUrl by remember(settings.tailscaleUrl) { mutableStateOf(settings.tailscaleUrl) }
    var activeMode by remember(settings.activeServerMode) { mutableStateOf(settings.activeServerMode) }
    var activeDb by remember(settings.activeDb) { mutableStateOf(settings.activeDb) }
    var deviceKey by remember(settings.deviceKey) { mutableStateOf(settings.deviceKey) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var isFetchingAll by remember { mutableStateOf(false) }
    var fetchProgress by remember { mutableStateOf<String?>(null) }

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val screenBg = if (isDark) Color(0xFF0A0F0D) else Color(0xFFEDF2F0)
    val cardBg = if (isDark) Color(0xFF131B18) else Color(0xFFFFFFFF)
    val borderColor = if (isDark) Color(0xFF27362F) else Color(0xFFB8C7C0)
    val primaryText = if (isDark) Color(0xFFF8FAFC) else Color(0xFF020617)
    val secondaryText = if (isDark) Color(0xFF94A3B8) else Color(0xFF334155)
    val emeraldPrimary = Color(0xFF065F46)

    LaunchedEffect(settings.lanUrl, settings.tailscaleUrl, settings.activeServerMode, settings.activeDb) {
        lanUrl = settings.lanUrl
        tailscaleUrl = settings.tailscaleUrl
        activeMode = settings.activeServerMode
        activeDb = settings.activeDb
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(screenBg)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "Server & Device Auth",
            style = MaterialTheme.typography.headlineSmall.copy(fontFamily = PlusJakartaSans),
            fontWeight = FontWeight.Bold,
            color = primaryText,
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = cardBg),
            border = BorderStroke(1.dp, borderColor),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Offline Data Cache",
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = PlusJakartaSans),
                    fontWeight = FontWeight.Bold,
                    color = primaryText,
                )
                Text(
                    text = "Download all accounts, banking & investment transactions, split rows, portfolio holdings, indices, and attachment metadata into local storage for offline use.",
                    style = MaterialTheme.typography.bodySmall,
                    color = secondaryText,
                )
                Button(
                    enabled = !busy && !isFetchingAll,
                    onClick = {
                        scope.launch {
                            isFetchingAll = true
                            fetchProgress = "Starting offline sync…"
                            val res = container.financeRepository.fetchAllOfflineData(
                                dbName = activeDb,
                                portfolioRepository = container.portfolioRepository,
                                receiptRepository = container.receiptRepository,
                                baseUrl = container.activeBaseUrlRef.get(),
                                onProgress = { msg -> fetchProgress = msg },
                            )
                            res.onSuccess { summary ->
                                val failNote = if (summary.failedFilesCount > 0) " (${summary.failedFilesCount} failed)" else ""
                                fetchProgress = "Synced ${summary.totalRecords} records • ${summary.downloadedFilesCount} files cached$failNote"
                            }.onFailure { err ->
                                fetchProgress = "Offline fetch failed: ${err.message ?: "Server unreachable"}"
                            }
                            isFetchingAll = false
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = emeraldPrimary,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (isFetchingAll) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color.White,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Fetching Offline Data…", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Fetch All Data (Offline)", fontWeight = FontWeight.Bold)
                    }
                }
                if (!fetchProgress.isNullOrBlank()) {
                    Text(
                        text = fetchProgress.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = if (fetchProgress!!.startsWith("Offline fetch failed")) MaterialTheme.colorScheme.error else Color(0xFF047857),
                    )
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = cardBg),
            border = BorderStroke(1.dp, borderColor),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Primary Write Server", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

                OutlinedTextField(
                    value = lanUrl,
                    onValueChange = { lanUrl = it },
                    label = { Text("LAN Server URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = tailscaleUrl,
                    onValueChange = { tailscaleUrl = it },
                    label = { Text("Tailscale Alternate URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = activeMode == AppSettings.SERVER_MODE_LAN,
                        onClick = { activeMode = AppSettings.SERVER_MODE_LAN },
                        label = { Text("Use LAN") },
                    )
                    FilterChip(
                        selected = activeMode == AppSettings.SERVER_MODE_TAILSCALE,
                        onClick = { activeMode = AppSettings.SERVER_MODE_TAILSCALE },
                        label = { Text("Use Tailscale") },
                    )
                }

                Text("Active Database (X-Database-Name)", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = activeDb == AppSettings.DEFAULT_DB,
                        onClick = { activeDb = AppSettings.DEFAULT_DB },
                        label = { Text("FY 26-27") },
                    )
                    FilterChip(
                        selected = activeDb == AppSettings.SECONDARY_DB,
                        onClick = { activeDb = AppSettings.SECONDARY_DB },
                        label = { Text("FY 25-26") },
                    )
                }

                Button(
                    enabled = !busy,
                    onClick = {
                        scope.launch {
                            busy = true
                            container.settingsDataStore.updateServerUrls(lanUrl, tailscaleUrl, activeMode)
                            container.settingsDataStore.setActiveDb(activeDb)
                            val health = runCatching { container.apiService.health(activeDb) }
                            statusMsg = health.fold(
                                onSuccess = { res ->
                                    if (res.isSuccessful) {
                                        "Connected: ${res.body()?.status ?: "ok"} (${res.body()?.activeDb ?: activeDb})"
                                    } else {
                                        "Server returned HTTP ${res.code()}"
                                    }
                                },
                                onFailure = { err -> "Health check failed: ${err.message}" },
                            )
                            busy = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Save & Test Connection")
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Device API Key", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (settings.deviceName.isNotBlank()) {
                    Text(
                        text = "Signed in as: ${settings.deviceName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                OutlinedTextField(
                    value = deviceKey,
                    onValueChange = { deviceKey = it },
                    label = { Text("X-Device-Key (hrk_live_...)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = !busy && deviceKey.isNotBlank(),
                        onClick = {
                            scope.launch {
                                busy = true
                                container.settingsDataStore.updateServerUrls(lanUrl, tailscaleUrl, activeMode)
                                val res = runCatching { container.apiService.verifyDeviceKey(deviceKey.trim()) }
                                statusMsg = res.fold(
                                    onSuccess = { r ->
                                        if (r.isSuccessful) {
                                            val devName = r.body()?.device?.deviceName ?: "Device Key"
                                            container.settingsDataStore.setDeviceAuth(deviceKey.trim(), devName)
                                            "Verified device: $devName"
                                        } else {
                                            "Verify failed: HTTP ${r.code()}"
                                        }
                                    },
                                    onFailure = { err -> "Verify failed: ${err.message}" },
                                )
                                busy = false
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Verify Key")
                    }
                    OutlinedButton(
                        enabled = !busy,
                        onClick = {
                            scope.launch {
                                busy = true
                                val res = runCatching { container.apiService.tailscaleAutoLogin() }
                                statusMsg = res.fold(
                                    onSuccess = { r ->
                                        if (r.isSuccessful && r.body()?.authenticated == true) {
                                            val devName = r.body()?.device?.deviceName ?: "Tailscale Device"
                                            container.settingsDataStore.setDeviceAuth(deviceKey.trim(), devName)
                                            "Tailscale auto-login OK: $devName"
                                        } else {
                                            "Auto-login failed: HTTP ${r.code()}"
                                        }
                                    },
                                    onFailure = { err -> "Auto-login failed: ${err.message}" },
                                )
                                busy = false
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Tailscale Auto")
                    }
                }
            }
        }

        if (!statusMsg.isNullOrBlank()) {
            Text(
                text = statusMsg.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
