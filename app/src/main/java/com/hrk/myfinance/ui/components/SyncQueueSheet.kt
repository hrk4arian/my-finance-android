package com.hrk.myfinance.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hrk.myfinance.data.local.entity.SyncQueueEntity
import com.hrk.myfinance.data.local.entity.SyncStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncQueueSheet(
    isOnline: Boolean,
    queueItems: List<SyncQueueEntity>,
    onSyncNow: () -> Unit,
    onRetryItem: (Long) -> Unit,
    onRetryAll: () -> Unit,
    onDiscardItem: (Long) -> Unit = {},
    onDismiss: () -> Unit,
) {
    var confirmDiscardId by remember { mutableStateOf<Long?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Sync Queue",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (isOnline) "Connected • ${queueItems.size} queued" else "Offline • ${queueItems.size} queued",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (queueItems.any { it.status == SyncStatus.FAILED || it.status == SyncStatus.NEEDS_AUTH || it.status == SyncStatus.NEEDS_VERIFY }) {
                        OutlinedButton(onClick = onRetryAll) {
                            Text("Retry All")
                        }
                    }
                    Button(onClick = onSyncNow, enabled = isOnline && queueItems.isNotEmpty()) {
                        Text("Sync Now")
                    }
                }
            }

            if (queueItems.isEmpty()) {
                Text(
                    text = "All offline changes are synced.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(queueItems, key = { it.id }) { item ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    val bhavcopyName = if (item.operationType == "UPLOAD_BHAVCOPY") {
                                        Regex(""""bhavcopyFileName"\s*:\s*"([^"]+)"""")
                                            .find(item.payloadJson)?.groupValues?.getOrNull(1)
                                    } else {
                                        null
                                    }
                                    Text(
                                        text = buildString {
                                            append(item.operationType)
                                            item.splitGroupCode?.let { append(" [$it]") }
                                            bhavcopyName?.let { append(" • $it") }
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                                    )
                                    Text(
                                        text = item.status,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when (item.status) {
                                            SyncStatus.FAILED, SyncStatus.NEEDS_VERIFY -> MaterialTheme.colorScheme.error
                                            SyncStatus.NEEDS_AUTH -> MaterialTheme.colorScheme.tertiary
                                            else -> MaterialTheme.colorScheme.primary
                                        },
                                    )
                                }
                                Text(
                                    text = "DB: ${item.targetDb} • Retries: ${item.retryCount}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (!item.lastError.isNullOrBlank()) {
                                    Text(
                                        text = item.lastError,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                                if (item.status != SyncStatus.PENDING && item.status != SyncStatus.SYNCING) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                    ) {
                                        TextButton(onClick = { confirmDiscardId = item.id }) {
                                            Text("Discard", color = MaterialTheme.colorScheme.error)
                                        }
                                        TextButton(onClick = { onRetryItem(item.id) }) {
                                            Text("Retry")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    confirmDiscardId?.let { idToDiscard ->
        AlertDialog(
            onDismissRequest = { confirmDiscardId = null },
            title = { Text("Discard Queued Item?") },
            text = { Text("This will remove the item from the sync queue without uploading it to the server.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDiscardItem(idToDiscard)
                        confirmDiscardId = null
                    },
                ) { Text("Discard", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscardId = null }) { Text("Cancel") }
            },
        )
    }
}
