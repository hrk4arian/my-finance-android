package com.hrk.myfinance.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.AsyncImage
import com.hrk.myfinance.data.local.entity.BankReconcileLineEntity
import com.hrk.myfinance.data.local.entity.SyncStatus
import com.hrk.myfinance.data.local.entity.TransactionEntity
import com.hrk.myfinance.data.remote.dto.AttachmentDto
import com.hrk.myfinance.domain.SplitMath
import com.hrk.myfinance.ui.screens.accounts.formatCurrency
import java.io.File
import kotlin.math.abs

data class TransactionDetailsModel(
    val serverId: Long?,
    val accountName: String,
    val date: String,
    val payee: String,
    val category: String,
    val tag: String,
    val memo: String,
    val parentMemo: String?,
    val amount: Double,
    val currencySymbol: String,
    val runningBalance: Double?,
    val splitId: String?,
    val subTxns: List<TransactionEntity>,
    val isReconciled: Boolean,
    val bankRefNo: String?,
    val bankNarration: String?,
    val bankValueDate: String?,
    val reconciledAt: String?,
    val reconcileLines: List<BankReconcileLineEntity>,
    val syncStatus: String,
    val syncError: String?,
    val attachments: List<AttachmentDto> = emptyList(),
)

object ReconciliationDisplayHelper {
    fun resolveReferenceLabel(
        isReconciled: Boolean,
        bankRefNo: String?,
        splitId: String?,
        serverId: Long?,
    ): String {
        if (isReconciled && !bankRefNo.isNullOrBlank()) return bankRefNo.trim()
        if (!splitId.isNullOrBlank()) return "S-$splitId"
        return serverId?.let { "TXN-$it" } ?: "LOCAL-PENDING"
    }

    fun resolveReconciledHeaderSubtitle(serverId: Long?, isReconciled: Boolean): String {
        val idPart = serverId?.let { "ID #$it" } ?: "Offline Entry"
        val recPart = if (isReconciled) "Reconciled" else "Unreconciled"
        return "$idPart • Active • $recPart"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionDetailsSheet(
    model: TransactionDetailsModel,
    onDismiss: () -> Unit,
    onEdit: (() -> Unit)?,
    imageLoader: ImageLoader? = null,
    baseUrl: String = "",
    onOpenLocalFile: ((File, String) -> Unit)? = null,
    onAttachReceipt: ((Uri) -> Unit)? = null,
) {
    val context = LocalContext.current
    val attachLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) onAttachReceipt?.invoke(uri)
    }
    var splitExpanded by remember(model.serverId, model.splitId) { mutableStateOf(true) }
    val heroBg = Color(0xFF143D2B)
    val heroBorder = Color(0xFF1E4F39)
    val isPositive = model.amount >= 0.0
    val isTransfer = model.category.trim().startsWith("[") && model.category.trim().endsWith("]")
    val transferTarget = if (isTransfer) model.category.trim().drop(1).dropLast(1).trim() else ""
    val cleanMemo = SplitMath.cleanMemo(model.memo)
    val effectiveMemo = cleanMemo.ifBlank { model.parentMemo.orEmpty().trim() }
    val refLabel = ReconciliationDisplayHelper.resolveReferenceLabel(
        isReconciled = model.isReconciled,
        bankRefNo = model.bankRefNo,
        splitId = model.splitId,
        serverId = model.serverId,
    )

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column {
                Text(
                    text = "Transaction Details",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = ReconciliationDisplayHelper.resolveReconciledHeaderSubtitle(model.serverId, model.isReconciled),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (model.isReconciled) Color(0xFF059669) else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (model.syncStatus != SyncStatus.SYNCED) {
                Surface(
                    color = if (model.syncStatus == SyncStatus.FAILED || model.syncStatus == SyncStatus.NEEDS_VERIFY) {
                        Color(0xFFFEE2E2)
                    } else {
                        Color(0xFFDBEAFE)
                    },
                    contentColor = if (model.syncStatus == SyncStatus.FAILED || model.syncStatus == SyncStatus.NEEDS_VERIFY) {
                        Color(0xFF991B1B)
                    } else {
                        Color(0xFF1E40AF)
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Sync Status: ${model.syncStatus}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        if (!model.syncError.isNullOrBlank()) {
                            Text(text = model.syncError, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            // Hero Summary Card
            Surface(
                color = heroBg,
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = formatCurrency(model.currencySymbol, abs(model.amount)),
                            style = MaterialTheme.typography.headlineSmall,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Text(
                            text = "${if (isPositive) "+" else "-"}${formatCurrency(model.currencySymbol, abs(model.amount))}",
                            style = MaterialTheme.typography.titleSmall,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = if (isPositive) Color(0xFF6EE7B7) else Color(0xFFF28B82),
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = model.payee.ifBlank { "Transaction" },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (model.isReconciled) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Reconciled",
                                tint = Color(0xFF34D399),
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }

                    Text(
                        text = if (isTransfer) {
                            "${if (model.amount < 0) "Transfer to" else "Transfer from"} $transferTarget"
                        } else {
                            model.category.ifBlank { "Uncategorized" }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFD1FAE5),
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HeroPill(model.accountName.ifBlank { "Account" })
                        if (model.tag.isNotBlank()) HeroPill(model.tag)
                    }
                }
            }

            // Payment Details Card
            Text(
                text = "PAYMENT DETAILS",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(
                color = heroBg,
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DetailRow(if (isTransfer) "From Account" else "Account", model.accountName.ifBlank { "—" })
                    if (isTransfer) {
                        HorizontalDivider(color = heroBorder)
                        DetailRow("To Account", transferTarget)
                    }
                    HorizontalDivider(color = heroBorder)
                    DetailRow("Date", model.date)
                    if (model.runningBalance != null) {
                        HorizontalDivider(color = heroBorder)
                        DetailRow("Running Balance", formatCurrency(model.currencySymbol, model.runningBalance))
                    }
                    HorizontalDivider(color = heroBorder)
                    DetailRow("Reference / UTR", refLabel)
                }
            }

            // Split Breakdown (only when splits exist)
            if (model.subTxns.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { splitExpanded = !splitExpanded },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "SPLIT BREAKDOWN (${model.subTxns.size})",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Icon(
                        imageVector = if (splitExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                    )
                }
                if (splitExpanded) {
                    Surface(
                        color = heroBg,
                        contentColor = Color.White,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            model.subTxns.forEachIndexed { idx, sub ->
                                if (idx > 0) HorizontalDivider(color = heroBorder)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = SplitMath.cleanMemo(sub.memo).ifBlank { sub.category.ifBlank { "Item" } },
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                        )
                                        Text(
                                            text = sub.category.ifBlank { "Uncategorized" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFA7F3D0),
                                        )
                                    }
                                    Text(
                                        text = formatCurrency(model.currencySymbol, abs(sub.amount)),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Notes & Dynamic Bank Reconciliation Card
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "RECEIPTS & ATTACHMENTS (${model.attachments.size})",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (onAttachReceipt != null) {
                    OutlinedButton(
                        onClick = { attachLauncher.launch(arrayOf("image/*", "application/pdf")) },
                    ) {
                        Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(14.dp))
                        Text("Attach Receipt", modifier = Modifier.padding(start = 4.dp), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            if (model.attachments.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    model.attachments.forEach { att ->
                        val localFile = att.localPath?.let { File(it) }?.takeIf { it.exists() }
                        val remoteUrl = att.path?.takeIf { it.isNotBlank() && baseUrl.isNotBlank() }?.let { "${baseUrl.trimEnd('/')}$it" }
                        val isPdf = (att.mimeType?.contains("pdf", ignoreCase = true) == true) ||
                            (att.originalName ?: att.filename ?: "").endsWith(".pdf", ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            tonalElevation = 2.dp,
                            modifier = Modifier
                                .width(128.dp)
                                .clickable(enabled = localFile != null && onOpenLocalFile != null) {
                                    if (localFile != null && onOpenLocalFile != null) {
                                        onOpenLocalFile(localFile, att.mimeType ?: if (isPdf) "application/pdf" else "image/*")
                                    }
                                },
                        ) {
                            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (!isPdf && imageLoader != null && (localFile != null || remoteUrl != null)) {
                                    AsyncImage(
                                        model = localFile ?: remoteUrl,
                                        imageLoader = imageLoader,
                                        contentDescription = att.originalName ?: att.filename,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(72.dp)
                                            .clip(RoundedCornerShape(8.dp)),
                                    )
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().height(48.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(28.dp))
                                    }
                                }
                                Text(
                                    text = att.originalName ?: att.filename ?: "Receipt",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (att.pendingUpload) {
                                    Surface(color = Color(0xFFDBEAFE), contentColor = Color(0xFF1E40AF), shape = RoundedCornerShape(4.dp)) {
                                        Text(
                                            text = "Pending Upload",
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Text(
                text = "NOTES & RECONCILIATION",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(
                color = heroBg,
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Memo / Notes",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFA7F3D0),
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = effectiveMemo.ifBlank { "No additional memo or notes." },
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (cleanMemo.isNotBlank() && !model.parentMemo.isNullOrBlank() && model.parentMemo != cleanMemo) {
                        Text(
                            text = "Group note: ${model.parentMemo}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFD1FAE5),
                        )
                    }

                    if (model.isReconciled) {
                        HorizontalDivider(color = heroBorder)
                        Text(
                            text = "Bank Statement Memo • Reconciled${model.reconciledAt?.let { " · ${it.take(10)}" }.orEmpty()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF6EE7B7),
                            fontWeight = FontWeight.Bold,
                        )
                        if (model.reconcileLines.size >= 2) {
                            model.reconcileLines.forEach { ln ->
                                Surface(
                                    color = Color.White.copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(
                                                text = "${ln.bankTxnDate}${ln.bankValueDate?.let { " · Val: $it" }.orEmpty()}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = FontFamily.Monospace,
                                            )
                                            Text(
                                                text = "${if (ln.direction == "debit") "-" else "+"}${model.currencySymbol}${ln.amount}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                        Text(
                                            text = "Ref: ${ln.bankRefNo ?: "—"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                        )
                                        Text(
                                            text = ln.bankNarration,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                        )
                                    }
                                }
                            }
                        } else {
                            if (!model.bankValueDate.isNullOrBlank()) {
                                Text(
                                    text = "Value Date: ${model.bankValueDate.take(10)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                            if (!model.bankNarration.isNullOrBlank()) {
                                Text(
                                    text = model.bankNarration,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("Close")
                }
                if (onEdit != null) {
                    Button(
                        onClick = {
                            onDismiss()
                            onEdit()
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("Edit", modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroPill(text: String) {
    Surface(
        color = Color.White.copy(alpha = 0.14f),
        contentColor = Color.White,
        shape = RoundedCornerShape(999.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = Color(0xFFD1FAE5))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
        )
    }
}
