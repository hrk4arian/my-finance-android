package com.hrk.myfinance.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hrk.myfinance.data.local.entity.SyncQueueEntity
import com.hrk.myfinance.data.local.entity.SyncStatus

@Composable
fun SyncStatusChip(
    isOnline: Boolean,
    queueItems: List<SyncQueueEntity>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val failedCount = queueItems.count {
        it.status == SyncStatus.FAILED || it.status == SyncStatus.NEEDS_VERIFY
    }
    val authCount = queueItems.count { it.status == SyncStatus.NEEDS_AUTH }
    val pendingCount = queueItems.count {
        it.status == SyncStatus.PENDING || it.status == SyncStatus.SYNCING
    }

    val (bg, fg, icon, label) = when {
        authCount > 0 -> Quad(
            Color(0xFFFEF3C7),
            Color(0xFF92400E),
            Icons.Rounded.Lock,
            "$authCount Auth",
        )
        failedCount > 0 -> Quad(
            Color(0xFFFEE2E2),
            Color(0xFF991B1B),
            Icons.Rounded.ErrorOutline,
            "$failedCount Failed",
        )
        pendingCount > 0 -> Quad(
            Color(0xFFDBEAFE),
            Color(0xFF1E40AF),
            Icons.Rounded.Sync,
            "$pendingCount Pending",
        )
        !isOnline -> Quad(
            Color(0xFFE2E8F0),
            Color(0xFF334155),
            Icons.Rounded.CloudOff,
            "Offline",
        )
        else -> Quad(
            Color(0xFFD1FAE5),
            Color(0xFF065F46),
            Icons.Rounded.CloudDone,
            "Online",
        )
    }

    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = bg,
        contentColor = fg,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

private data class Quad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
)
