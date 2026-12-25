package com.hrk.myfinance.ui.screens.entry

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.hrk.myfinance.AppContainer
import com.hrk.myfinance.data.local.entity.AccountEntity
import com.hrk.myfinance.data.local.entity.CategoryEntity
import com.hrk.myfinance.data.local.entity.TagEntity
import com.hrk.myfinance.data.local.entity.TransactionEntity
import com.hrk.myfinance.data.remote.dto.QueuedSplitLinePayload
import com.hrk.myfinance.data.remote.dto.QueuedTransactionPayload
import com.hrk.myfinance.domain.EntryAutoFillMode
import com.hrk.myfinance.domain.MoneyMath
import com.hrk.myfinance.domain.PayeeHistoryResolver
import com.hrk.myfinance.domain.SplitLineInput
import com.hrk.myfinance.domain.SplitMath
import com.hrk.myfinance.sync.SyncScheduler
import com.hrk.myfinance.ui.screens.accounts.formatCurrency
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

sealed class EntryTarget {
    data class NewSingle(val account: AccountEntity) : EntryTarget()
    data class EditSingle(val account: AccountEntity, val txn: TransactionEntity) : EntryTarget()
    data class EditSplit(
        val account: AccountEntity,
        val splitGroupCode: String,
        val subTxns: List<TransactionEntity>,
    ) : EntryTarget()
}

private enum class SingleDirection { PAYMENT, DEPOSIT, TRANSFER }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BankingEntrySheet(
    container: AppContainer,
    dbName: String,
    target: EntryTarget,
    accounts: List<AccountEntity>,
    activeTransactions: List<TransactionEntity>,
    allDbTransactions: List<TransactionEntity>,
    categories: List<CategoryEntity>,
    tags: List<TagEntity>,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bankingAccounts = remember(accounts) { accounts.filter { PayeeHistoryResolver.isBankingAccount(it) } }
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }

    val initialAccount = when (target) {
        is EntryTarget.NewSingle -> target.account
        is EntryTarget.EditSingle -> target.account
        is EntryTarget.EditSplit -> target.account
    }
    val isNew = target is EntryTarget.NewSingle
    var isSplitMode by remember { mutableStateOf(target is EntryTarget.EditSplit) }

    var date by remember {
        mutableStateOf(
            when (target) {
                is EntryTarget.NewSingle -> today
                is EntryTarget.EditSingle -> target.txn.date
                is EntryTarget.EditSplit -> target.subTxns.firstOrNull()?.date ?: today
            },
        )
    }
    var payee by remember {
        mutableStateOf(
            when (target) {
                is EntryTarget.NewSingle -> ""
                is EntryTarget.EditSingle -> target.txn.payee
                is EntryTarget.EditSplit -> target.subTxns.firstOrNull()?.payee.orEmpty()
            },
        )
    }
    var category by remember {
        mutableStateOf(
            when (target) {
                is EntryTarget.NewSingle -> ""
                is EntryTarget.EditSingle -> target.txn.category
                is EntryTarget.EditSplit -> ""
            },
        )
    }
    var tag by remember {
        mutableStateOf(
            when (target) {
                is EntryTarget.NewSingle -> ""
                is EntryTarget.EditSingle -> target.txn.tag
                is EntryTarget.EditSplit -> target.subTxns.firstOrNull()?.tag.orEmpty()
            },
        )
    }
    var memo by remember {
        mutableStateOf(
            when (target) {
                is EntryTarget.NewSingle -> ""
                is EntryTarget.EditSingle -> target.txn.memo
                is EntryTarget.EditSplit -> target.subTxns.firstOrNull()?.parentMemo.orEmpty()
            },
        )
    }

    val initialTransferTargetId = remember(target, bankingAccounts) {
        if (target is EntryTarget.EditSingle) {
            PayeeHistoryResolver.resolveTransferTargetAccountId(target.txn.category, bankingAccounts, initialAccount.id)
        } else {
            null
        }
    }

    var singleDirection by remember {
        mutableStateOf(
            when (target) {
                is EntryTarget.EditSingle -> when {
                    initialTransferTargetId != null -> SingleDirection.TRANSFER
                    target.txn.amount > 0.0 -> SingleDirection.DEPOSIT
                    else -> SingleDirection.PAYMENT
                }
                else -> SingleDirection.PAYMENT
            },
        )
    }
    var transferTargetId by remember { mutableStateOf(initialTransferTargetId) }
    var amountText by remember {
        mutableStateOf(
            if (target is EntryTarget.EditSingle && abs(target.txn.amount) > 0.0) {
                String.format(Locale.US, "%.2f", abs(target.txn.amount))
            } else {
                ""
            },
        )
    }

    var splitIsDeposit by remember {
        mutableStateOf(
            target is EntryTarget.EditSplit &&
                MoneyMath.sumAmounts(target.subTxns.map { it.amount }) > 0.0,
        )
    }

    val splitLines = remember {
        mutableStateListOf<SplitLineInput>().apply {
            if (target is EntryTarget.EditSplit) {
                val groupSum = MoneyMath.sumAmounts(target.subTxns.map { it.amount })
                val isGroupOutflow = groupSum < 0.0
                target.subTxns.forEach { sub ->
                    val displaySigned = if (isGroupOutflow) -sub.amount else sub.amount
                    add(
                        SplitLineInput(
                            localId = sub.localId,
                            serverId = sub.serverId,
                            amountText = String.format(Locale.US, "%.2f", displaySigned),
                            category = sub.category,
                            tag = sub.tag,
                            memo = SplitMath.cleanMemo(sub.memo),
                        ),
                    )
                }
            } else {
                add(SplitLineInput(amountText = "", category = ""))
                add(SplitLineInput(amountText = "", category = ""))
            }
        }
    }

    var payeeExpanded by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val stagedReceipts = remember { mutableStateListOf<com.hrk.myfinance.data.repository.StagedReceipt>() }

    val docPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            container.receiptRepository.stageUri(dbName, uri)
                .onSuccess { stagedReceipts.add(it) }
                .onFailure { errorMsg = it.message ?: "Failed to stage attachment" }
        }
    }

    val payeeSuggestions = remember(activeTransactions, allDbTransactions) {
        PayeeHistoryResolver.buildPayeeSuggestions(activeTransactions, allDbTransactions)
    }
    val filteredPayees = remember(payeeSuggestions, payee) {
        val q = payee.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) payeeSuggestions.take(10)
        else payeeSuggestions.filter { it.payee.lowercase(Locale.ROOT).contains(q) }.take(10)
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = when {
                        isSplitMode && target is EntryTarget.EditSplit -> "Edit Split [${target.splitGroupCode}]"
                        isSplitMode -> "New Split Group"
                        target is EntryTarget.EditSingle -> "Edit Transaction"
                        else -> "New Entry • ${initialAccount.name}"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                if (isNew) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = !isSplitMode,
                            onClick = { isSplitMode = false },
                            label = { Text("Single") },
                        )
                        FilterChip(
                            selected = isSplitMode,
                            onClick = { isSplitMode = true },
                            label = { Text("Split") },
                        )
                    }
                }
            }

            if (!errorMsg.isNullOrBlank()) {
                Text(errorMsg.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            OutlinedTextField(
                value = date,
                onValueChange = { date = it },
                label = { Text("Date (YYYY-MM-DD)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            ExposedDropdownMenuBox(
                expanded = payeeExpanded && filteredPayees.isNotEmpty(),
                onExpandedChange = { payeeExpanded = it },
            ) {
                OutlinedTextField(
                    value = payee,
                    onValueChange = {
                        payee = it
                        payeeExpanded = true
                    },
                    label = { Text("Payee") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryEditable),
                )
                ExposedDropdownMenu(
                    expanded = payeeExpanded && filteredPayees.isNotEmpty(),
                    onDismissRequest = { payeeExpanded = false },
                ) {
                    filteredPayees.forEach { item ->
                        DropdownMenuItem(
                            text = { Text("${item.payee}  (${item.category.ifBlank { "—" }})") },
                            onClick = {
                                payeeExpanded = false
                                val mode = when {
                                    isSplitMode -> EntryAutoFillMode.SPLIT
                                    singleDirection == SingleDirection.TRANSFER -> EntryAutoFillMode.TRANSFER
                                    singleDirection == SingleDirection.DEPOSIT -> EntryAutoFillMode.INCOME
                                    else -> EntryAutoFillMode.EXPENSE
                                }
                                val res = PayeeHistoryResolver.applyPayeeHistory(
                                    chosenPayee = item.payee,
                                    currentMode = mode,
                                    currentAmountText = amountText,
                                    activeAccountId = initialAccount.id,
                                    bankingAccounts = bankingAccounts,
                                    activeTransactions = activeTransactions,
                                    allTransactions = allDbTransactions,
                                )
                                payee = res.payee
                                if (res.tag.isNotBlank() && tag.isBlank()) tag = res.tag
                                if (!isSplitMode) {
                                    category = res.category
                                    memo = res.memo
                                    amountText = res.amountText
                                    when (res.mode) {
                                        EntryAutoFillMode.TRANSFER -> {
                                            singleDirection = SingleDirection.TRANSFER
                                            transferTargetId = res.targetAccountId
                                        }
                                        EntryAutoFillMode.INCOME -> singleDirection = SingleDirection.DEPOSIT
                                        EntryAutoFillMode.EXPENSE -> singleDirection = SingleDirection.PAYMENT
                                        EntryAutoFillMode.SPLIT -> Unit
                                    }
                                }
                            },
                        )
                    }
                }
            }

            if (!isSplitMode) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = singleDirection == SingleDirection.PAYMENT,
                        onClick = { singleDirection = SingleDirection.PAYMENT },
                        label = { Text("Payment") },
                    )
                    FilterChip(
                        selected = singleDirection == SingleDirection.DEPOSIT,
                        onClick = { singleDirection = SingleDirection.DEPOSIT },
                        label = { Text("Deposit") },
                    )
                    FilterChip(
                        selected = singleDirection == SingleDirection.TRANSFER,
                        onClick = { singleDirection = SingleDirection.TRANSFER },
                        label = { Text("Transfer") },
                    )
                }

                if (singleDirection == SingleDirection.TRANSFER) {
                    val targets = bankingAccounts.filter { it.id != initialAccount.id }
                    var accMenu by remember { mutableStateOf(false) }
                    val selectedTarget = targets.firstOrNull { it.id == transferTargetId }
                    ExposedDropdownMenuBox(expanded = accMenu, onExpandedChange = { accMenu = it }) {
                        OutlinedTextField(
                            value = selectedTarget?.name ?: "",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Transfer To / From Account") },
                            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                        )
                        ExposedDropdownMenu(expanded = accMenu, onDismissRequest = { accMenu = false }) {
                            targets.forEach { acc ->
                                DropdownMenuItem(
                                    text = { Text(acc.name) },
                                    onClick = {
                                        transferTargetId = acc.id
                                        category = "[${acc.name}]"
                                        accMenu = false
                                    },
                                )
                            }
                        }
                    }
                } else {
                    CategorySelectorField(
                        value = category,
                        categories = categories,
                        onValueChange = { category = it },
                    )
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount (${initialAccount.currencySymbol})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                TagSelectorField(value = tag, tags = tags, onValueChange = { tag = it })

                OutlinedTextField(
                    value = memo,
                    onValueChange = { memo = it },
                    label = { Text("Memo") },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !splitIsDeposit,
                        onClick = { splitIsDeposit = false },
                        label = { Text("Payment Split") },
                    )
                    FilterChip(
                        selected = splitIsDeposit,
                        onClick = { splitIsDeposit = true },
                        label = { Text("Deposit Split") },
                    )
                }

                TagSelectorField(value = tag, tags = tags, onValueChange = { tag = it })

                OutlinedTextField(
                    value = memo,
                    onValueChange = { memo = it },
                    label = { Text("Group Memo (parent_memo)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                splitLines.forEachIndexed { idx, line ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Line #${idx + 1}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                if (splitLines.size > 1) {
                                    IconButton(onClick = { splitLines.removeAt(idx) }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Remove line")
                                    }
                                }
                            }
                            CategorySelectorField(
                                value = line.category,
                                categories = categories,
                                onValueChange = { splitLines[idx] = line.copy(category = it) },
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = line.memo,
                                    onValueChange = { splitLines[idx] = line.copy(memo = it) },
                                    label = { Text("Item Memo") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1.4f),
                                )
                                OutlinedTextField(
                                    value = line.amountText,
                                    onValueChange = { splitLines[idx] = line.copy(amountText = it) },
                                    label = { Text("Amt") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = { splitLines.add(SplitLineInput(amountText = "", category = "", tag = tag)) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Text("Add Split Line", modifier = Modifier.padding(start = 6.dp))
                }

                val totals = SplitMath.computeSplitTotals(splitLines)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Gross: ${formatCurrency(initialAccount.currencySymbol, totals.gross)}",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                    Text(
                        text = "Net: ${formatCurrency(initialAccount.currencySymbol, totals.net)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF047857),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { docPickerLauncher.launch(arrayOf("image/*", "application/pdf")) },
                ) {
                    Icon(Icons.Rounded.AttachFile, contentDescription = null)
                    Text("Attach Receipt", modifier = Modifier.padding(start = 6.dp))
                }
                if (stagedReceipts.isNotEmpty()) {
                    Text(
                        text = "${stagedReceipts.size} staged",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            if (stagedReceipts.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    stagedReceipts.forEachIndexed { idx, rec ->
                        AssistChip(
                            onClick = { stagedReceipts.removeAt(idx) },
                            label = { Text(rec.originalName) },
                            trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = "Remove") },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!isNew) {
                    OutlinedButton(
                        enabled = !busy,
                        onClick = {
                            scope.launch {
                                busy = true
                                when (target) {
                                    is EntryTarget.EditSingle -> container.financeRepository.enqueueDeleteSingle(dbName, target.txn.localId)
                                    is EntryTarget.EditSplit -> container.financeRepository.enqueueDeleteSplitGroup(dbName, initialAccount.id, target.splitGroupCode)
                                    is EntryTarget.NewSingle -> Unit
                                }
                                SyncScheduler.enqueueSync(context)
                                busy = false
                                onDismiss()
                            }
                        },
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                    }
                }

                TextButton(onClick = onDismiss, enabled = !busy, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }

                Button(
                    enabled = !busy,
                    modifier = Modifier.weight(1.4f),
                    onClick = {
                        scope.launch {
                            errorMsg = null
                            if (payee.isBlank()) {
                                errorMsg = "Payee is required."
                                return@launch
                            }
                            if (!isSplitMode) {
                                val paise = MoneyMath.toPaise(amountText)
                                if (paise == null || paise <= 0L) {
                                    errorMsg = "Enter an amount greater than 0."
                                    return@launch
                                }
                                val signedAmt = if (singleDirection == SingleDirection.DEPOSIT) {
                                    MoneyMath.fromPaise(paise)
                                } else {
                                    -MoneyMath.fromPaise(paise)
                                }
                                val targetAcc = if (singleDirection == SingleDirection.TRANSFER) {
                                    bankingAccounts.firstOrNull { it.id == transferTargetId }
                                } else {
                                    null
                                }
                                if (singleDirection == SingleDirection.TRANSFER && targetAcc == null) {
                                    errorMsg = "Select a transfer target account."
                                    return@launch
                                }

                                val payload = QueuedTransactionPayload(
                                    accountId = initialAccount.id,
                                    accountName = initialAccount.name,
                                    date = date.trim(),
                                    payee = payee.trim(),
                                    category = targetAcc?.let { "[${it.name}]" } ?: category.trim(),
                                    tag = tag.trim(),
                                    memo = memo.trim(),
                                    amount = signedAmt,
                                    isTransfer = targetAcc != null,
                                    targetAccountId = targetAcc?.id,
                                    targetAccountName = targetAcc?.name,
                                )

                                busy = true
                                when (target) {
                                    is EntryTarget.NewSingle -> {
                                        val parentUuid = container.financeRepository.enqueueCreateSingle(dbName, payload)
                                        stagedReceipts.forEach { rec ->
                                            container.receiptRepository.enqueueReceiptForClientUuid(
                                                dbName = dbName,
                                                parentClientUuid = parentUuid,
                                                accountId = initialAccount.id,
                                                splitGroupCode = null,
                                                staged = rec,
                                            )
                                        }
                                    }
                                    is EntryTarget.EditSingle -> {
                                        container.financeRepository.enqueueEditSingle(dbName, target.txn.localId, payload)
                                        stagedReceipts.forEach { rec ->
                                            container.receiptRepository.enqueueReceiptForTransaction(
                                                dbName = dbName,
                                                localTransactionId = target.txn.localId,
                                                accountId = initialAccount.id,
                                                splitGroupCode = null,
                                                staged = rec,
                                            )
                                        }
                                    }
                                    is EntryTarget.EditSplit -> Unit
                                }
                                SyncScheduler.enqueueSync(context)
                                busy = false
                                onDismiss()
                            } else {
                                val nonZero = splitLines.mapNotNull { line ->
                                    val eff = SplitMath.getSplitEffectivePaise(line.amountText, line.category)
                                    if (eff == 0L) null else line to eff
                                }
                                if (nonZero.isEmpty()) {
                                    errorMsg = "Enter at least one non-zero split line."
                                    return@launch
                                }
                                val batchCode = if (target is EntryTarget.EditSplit) {
                                    target.splitGroupCode
                                } else {
                                    SplitMath.formatSplitTag(SplitMath.generateBatchCode())
                                }
                                val queuedLines = nonZero.map { (line, effPaise) ->
                                    val signedAmt = SplitMath.toSignedDbAmount(effPaise, splitIsDeposit)
                                    val targetName = PayeeHistoryResolver.extractTransferTargetName(line.category)
                                    val targetAcc = if (targetName.isNotEmpty()) {
                                        bankingAccounts.firstOrNull { it.name.trim().equals(targetName, ignoreCase = true) }
                                    } else {
                                        null
                                    }
                                    QueuedSplitLinePayload(
                                        localId = line.localId.ifBlank { UUID.randomUUID().toString() },
                                        serverId = line.serverId,
                                        amount = signedAmt,
                                        category = line.category.trim(),
                                        tag = line.tag.ifBlank { tag }.trim(),
                                        memo = line.memo.trim(),
                                        isTransfer = targetAcc != null,
                                        targetAccountId = targetAcc?.id,
                                        targetAccountName = targetAcc?.name,
                                    )
                                }
                                val payload = QueuedTransactionPayload(
                                    accountId = initialAccount.id,
                                    accountName = initialAccount.name,
                                    date = date.trim(),
                                    payee = payee.trim(),
                                    tag = tag.trim(),
                                    parentMemo = memo.trim().ifBlank { null },
                                    splitGroupCode = batchCode,
                                    splitLines = queuedLines,
                                )

                                busy = true
                                if (target is EntryTarget.EditSplit) {
                                    container.financeRepository.enqueueEditSplitGroup(dbName, initialAccount.id, batchCode, payload)
                                    val firstLocalId = target.subTxns.firstOrNull()?.localId.orEmpty()
                                    if (firstLocalId.isNotBlank()) {
                                        stagedReceipts.forEach { rec ->
                                            container.receiptRepository.enqueueReceiptForTransaction(
                                                dbName = dbName,
                                                localTransactionId = firstLocalId,
                                                accountId = initialAccount.id,
                                                splitGroupCode = batchCode,
                                                staged = rec,
                                            )
                                        }
                                    }
                                } else {
                                    val parentUuid = container.financeRepository.enqueueCreateSplitGroup(dbName, batchCode, payload)
                                    stagedReceipts.forEach { rec ->
                                        container.receiptRepository.enqueueReceiptForClientUuid(
                                            dbName = dbName,
                                            parentClientUuid = parentUuid,
                                            accountId = initialAccount.id,
                                            splitGroupCode = batchCode,
                                            staged = rec,
                                        )
                                    }
                                }
                                SyncScheduler.enqueueSync(context)
                                busy = false
                                onDismiss()
                            }
                        }
                    },
                ) {
                    Text(if (isNew) "Save Offline" else "Update")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategorySelectorField(
    value: String,
    categories: List<CategoryEntity>,
    onValueChange: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val filtered = remember(categories, value) {
        val q = value.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) categories.take(12)
        else categories.filter { it.name.lowercase(Locale.ROOT).contains(q) }.take(12)
    }
    ExposedDropdownMenuBox(expanded = expanded && filtered.isNotEmpty(), onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = value,
            onValueChange = {
                onValueChange(it)
                expanded = true
            },
            label = { Text("Category") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryEditable),
        )
        ExposedDropdownMenu(expanded = expanded && filtered.isNotEmpty(), onDismissRequest = { expanded = false }) {
            filtered.forEach { cat ->
                DropdownMenuItem(
                    text = { Text("${cat.name} (${cat.type})") },
                    onClick = {
                        onValueChange(cat.name)
                        expanded = false
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TagSelectorField(
    value: String,
    tags: List<TagEntity>,
    onValueChange: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val filtered = remember(tags, value) {
        val q = value.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) tags.take(10)
        else tags.filter { it.name.lowercase(Locale.ROOT).contains(q) }.take(10)
    }
    ExposedDropdownMenuBox(expanded = expanded && filtered.isNotEmpty(), onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = value,
            onValueChange = {
                onValueChange(it)
                expanded = true
            },
            label = { Text("Tag") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryEditable),
        )
        ExposedDropdownMenu(expanded = expanded && filtered.isNotEmpty(), onDismissRequest = { expanded = false }) {
            filtered.forEach { t ->
                DropdownMenuItem(
                    text = { Text(t.name) },
                    onClick = {
                        onValueChange(t.name)
                        expanded = false
                    },
                )
            }
        }
    }
}
