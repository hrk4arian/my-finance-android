package com.hrk.myfinance.ui.screens.entry

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hrk.myfinance.AppContainer
import com.hrk.myfinance.data.local.entity.AccountEntity
import com.hrk.myfinance.data.local.entity.CategoryEntity
import com.hrk.myfinance.data.local.entity.TagEntity
import com.hrk.myfinance.data.local.entity.TransactionEntity
import com.hrk.myfinance.data.remote.dto.InvestmentCreateRequest
import com.hrk.myfinance.data.remote.dto.QueuedSplitLinePayload
import com.hrk.myfinance.data.remote.dto.QueuedTransactionPayload
import com.hrk.myfinance.domain.EntryAutoFillMode
import com.hrk.myfinance.domain.MoneyMath
import com.hrk.myfinance.domain.PayeeHistoryResolver
import com.hrk.myfinance.domain.SplitLineInput
import com.hrk.myfinance.domain.SplitMath
import com.hrk.myfinance.sync.SyncScheduler
import com.hrk.myfinance.ui.screens.accounts.formatCurrency
import com.hrk.myfinance.ui.theme.JetBrainsMono
import com.hrk.myfinance.ui.theme.PlusJakartaSans
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

enum class QuickEntryMode { PAYMENT, DEPOSIT, TRANSFER, SPLIT }

sealed class EntryTarget {
    data class NewSingle(
        val account: AccountEntity,
        val initialMode: QuickEntryMode? = null,
    ) : EntryTarget()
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
    val lockedMode = (target as? EntryTarget.NewSingle)?.initialMode
    val isInvestmentAccount = remember(initialAccount) {
        val t = initialAccount.type.lowercase(Locale.ROOT)
        t.contains("investment") || t.contains("mutual fund")
    }
    var isSplitMode by remember {
        mutableStateOf(target is EntryTarget.EditSplit || lockedMode == QuickEntryMode.SPLIT)
    }
    var splitTargetAmountText by remember { mutableStateOf("") }

    // InvestmentView entry form state
    var invAction by remember { mutableStateOf("Buy") }
    var invSecurity by remember { mutableStateOf("") }
    var invSymbol by remember { mutableStateOf("") }
    var invSharesText by remember { mutableStateOf("") }
    var invPriceText by remember { mutableStateOf("") }
    var invCommissionText by remember { mutableStateOf("") }
    var invTotalText by remember { mutableStateOf("") }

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
                is EntryTarget.NewSingle -> when (target.initialMode) {
                    QuickEntryMode.DEPOSIT -> SingleDirection.DEPOSIT
                    QuickEntryMode.TRANSFER -> SingleDirection.TRANSFER
                    else -> SingleDirection.PAYMENT
                }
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
                        isInvestmentAccount && isNew -> "New Investment • ${initialAccount.name}"
                        lockedMode == QuickEntryMode.PAYMENT -> "New Payment • ${initialAccount.name}"
                        lockedMode == QuickEntryMode.DEPOSIT -> "New Deposit • ${initialAccount.name}"
                        lockedMode == QuickEntryMode.TRANSFER -> "New Transfer • ${initialAccount.name}"
                        lockedMode == QuickEntryMode.SPLIT -> "New Split • ${initialAccount.name}"
                        isSplitMode && target is EntryTarget.EditSplit -> "Edit Split [${target.splitGroupCode}]"
                        isSplitMode -> "New Split Group"
                        target is EntryTarget.EditSingle -> "Edit Transaction"
                        else -> "New Entry • ${initialAccount.name}"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                if (isNew && !isInvestmentAccount && lockedMode == null) {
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

            if (isInvestmentAccount && isNew) {
                val invActions = listOf("Buy", "Sell", "Dividend", "Interest", "Charges", "Deposit", "Withdraw")
                val isCashAction = invAction == "Deposit" || invAction == "Withdraw"
                val disableQtyPrice = isCashAction || invAction == "Dividend" || invAction == "Interest"

                fun recalcInvTotal(s: String, p: String, c: String, act: String): String {
                    val shares = s.trim().toBigDecimalOrNull() ?: return invTotalText
                    val price = p.trim().toBigDecimalOrNull() ?: return invTotalText
                    val comm = c.trim().toBigDecimalOrNull() ?: BigDecimal.ZERO
                    val gross = shares.multiply(price)
                    val total = if (act == "Sell") gross.subtract(comm) else gross.add(comm)
                    return total.setScale(2, RoundingMode.HALF_UP).toPlainString()
                }

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    invActions.forEach { act ->
                        FilterChip(
                            selected = invAction == act,
                            onClick = {
                                invAction = act
                                if (act == "Dividend" && memo.isBlank()) memo = "Dividend Yield"
                                if (act == "Interest" && memo.isBlank()) memo = "Interest Income"
                            },
                            label = { Text(act) },
                        )
                    }
                }

                if (!isCashAction) {
                    OutlinedTextField(
                        value = invSecurity,
                        onValueChange = {
                            invSecurity = it
                            if (invSymbol.isBlank()) invSymbol = it
                        },
                        label = { Text("Security / Company Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = invSymbol,
                        onValueChange = { invSymbol = it },
                        label = { Text("Ticker / Symbol") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (!disableQtyPrice) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = invSharesText,
                            onValueChange = {
                                invSharesText = it
                                invTotalText = recalcInvTotal(it, invPriceText, invCommissionText, invAction)
                            },
                            label = { Text("Qty") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = invPriceText,
                            onValueChange = {
                                invPriceText = it
                                invTotalText = recalcInvTotal(invSharesText, it, invCommissionText, invAction)
                            },
                            label = { Text("Price") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = invCommissionText,
                            onValueChange = {
                                invCommissionText = it
                                invTotalText = recalcInvTotal(invSharesText, invPriceText, it, invAction)
                            },
                            label = { Text("Charges") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                OutlinedTextField(
                    value = invTotalText,
                    onValueChange = { invTotalText = it },
                    label = { Text("Total Amount (${initialAccount.currencySymbol})") },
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
                if (lockedMode == null) {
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
                var editingSplitRowIdx by remember { mutableStateOf<Int?>(null) }
                val totals = SplitMath.computeSplitTotals(splitLines)
                val targetPaise = MoneyMath.toPaise(splitTargetAmountText) ?: 0L
                val displayTotalPaise = if (targetPaise > 0L) targetPaise else totals.netPaise
                val remainingPaise = displayTotalPaise - totals.netPaise
                val isBalanced = totals.netPaise > 0L && remainingPaise == 0L

                // 1. Mobile Split Top Summary Header Card (matching SplitEntryModal.jsx)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column {
                                Text(
                                    text = "Split: ${formatCurrency(initialAccount.currencySymbol, MoneyMath.fromPaise(displayTotalPaise))}",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Text(
                                        text = "Available Balance •",
                                        fontFamily = PlusJakartaSans,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(if (isBalanced) Color(0xFF059669) else Color(0xFFDC2626)),
                                    )
                                    Text(
                                        text = if (isBalanced) "Balanced" else "Unbalanced",
                                        fontFamily = PlusJakartaSans,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isBalanced) Color(0xFF059669) else Color(0xFFDC2626),
                                    )
                                }
                            }
                            Text(
                                text = "Allocated: ${formatCurrency(initialAccount.currencySymbol, totals.net)} / ${formatCurrency(initialAccount.currencySymbol, MoneyMath.fromPaise(displayTotalPaise))}",
                                fontFamily = JetBrainsMono,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilterChip(
                                selected = !splitIsDeposit,
                                onClick = { splitIsDeposit = false },
                                label = { Text("Payment") },
                            )
                            FilterChip(
                                selected = splitIsDeposit,
                                onClick = { splitIsDeposit = true },
                                label = { Text("Deposit") },
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFECFDF5),
                                border = BorderStroke(1.dp, Color(0xFF065F46)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        splitLines.add(SplitLineInput(amountText = "", category = "", tag = tag))
                                        editingSplitRowIdx = splitLines.lastIndex
                                    },
                            ) {
                                Text(
                                    text = "+ Add Split",
                                    fontFamily = PlusJakartaSans,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF065F46),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = splitTargetAmountText,
                        onValueChange = { splitTargetAmountText = it },
                        label = { Text("Target Total (${initialAccount.currencySymbol})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = memo,
                        onValueChange = { memo = it },
                        label = { Text("Group Memo") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }

                TagSelectorField(value = tag, tags = tags, onValueChange = { tag = it })

                // 2. Mobile Split Row Cards (exact #1 badge + stacked inputs + Copy/Pencil/Trash)
                var runningAllocPaise = 0L
                splitLines.forEachIndexed { idx, line ->
                    val effPaise = SplitMath.getSplitEffectivePaise(line.amountText, line.category)
                    runningAllocPaise += effPaise
                    val rowRemainingPaise = displayTotalPaise - runningAllocPaise
                    val isInflowLine = (splitIsDeposit && effPaise >= 0L) || (!splitIsDeposit && effPaise < 0L)
                    val isEditingMeta = editingSplitRowIdx == idx

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            // Left Column: Numbered Badge
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.padding(top = 2.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFEEF2FF)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "#${idx + 1}",
                                        fontFamily = PlusJakartaSans,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF3730A3),
                                    )
                                }
                                Text(
                                    text = "Split ${idx + 1}",
                                    fontFamily = PlusJakartaSans,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            // Right Column: Amount, Category, Meta Line, Inline Tag/Memo, Bottom Actions
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                OutlinedTextField(
                                    value = line.amountText,
                                    onValueChange = { splitLines[idx] = line.copy(amountText = it) },
                                    prefix = {
                                        Text(
                                            text = if (isInflowLine) "+${initialAccount.currencySymbol}" else "-${initialAccount.currencySymbol}",
                                            fontFamily = JetBrainsMono,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isInflowLine) Color(0xFF059669) else Color(0xFFDC2626),
                                        )
                                    },
                                    placeholder = { Text("0.00") },
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.End,
                                        color = if (isInflowLine) Color(0xFF059669) else Color(0xFFDC2626),
                                    ),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )

                                CategorySelectorField(
                                    value = line.category,
                                    categories = categories,
                                    onValueChange = { splitLines[idx] = line.copy(category = it) },
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    val displayTag = line.tag.ifBlank { tag.ifBlank { "Untagged" } }
                                    val displayMemo = line.memo.ifBlank { "No memo" }
                                    Text(
                                        text = "$displayTag • $displayMemo",
                                        fontFamily = PlusJakartaSans,
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(
                                        onClick = { docPickerLauncher.launch(arrayOf("image/*", "application/pdf")) },
                                        modifier = Modifier.size(26.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AttachFile,
                                            contentDescription = "Attach receipt",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(15.dp),
                                        )
                                    }
                                }

                                if (isEditingMeta) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            TagSelectorField(
                                                value = line.tag,
                                                tags = tags,
                                                onValueChange = { splitLines[idx] = line.copy(tag = it) },
                                            )
                                        }
                                        OutlinedTextField(
                                            value = line.memo,
                                            onValueChange = { splitLines[idx] = line.copy(memo = it) },
                                            label = { Text("Memo / note...") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1.2f),
                                        )
                                    }
                                }

                                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Bal: ${formatCurrency(initialAccount.currencySymbol, MoneyMath.fromPaise(rowRemainingPaise))} remaining",
                                        fontFamily = JetBrainsMono,
                                        fontSize = 10.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        IconButton(
                                            onClick = {
                                                splitLines.add(
                                                    idx + 1,
                                                    line.copy(localId = "", serverId = null),
                                                )
                                            },
                                            modifier = Modifier.size(28.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ContentCopy,
                                                contentDescription = "Duplicate split",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(15.dp),
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                editingSplitRowIdx = if (isEditingMeta) null else idx
                                            },
                                            modifier = Modifier.size(28.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Edit,
                                                contentDescription = "Edit tag & memo",
                                                tint = if (isEditingMeta) Color(0xFF065F46) else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(15.dp),
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                if (splitLines.size == 1) {
                                                    splitLines[0] = SplitLineInput(amountText = "", category = "", tag = tag)
                                                } else {
                                                    splitLines.removeAt(idx)
                                                }
                                            },
                                            modifier = Modifier.size(28.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Delete,
                                                contentDescription = "Remove split",
                                                tint = Color(0xFFDC2626),
                                                modifier = Modifier.size(15.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Centered Add Split Row Button
                OutlinedButton(
                    onClick = {
                        splitLines.add(SplitLineInput(amountText = "", category = "", tag = tag))
                        editingSplitRowIdx = splitLines.lastIndex
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Text("Add Split Row", modifier = Modifier.padding(start = 6.dp))
                }

                // 4. Docked 4-Column Summary Totals Strip (TOTAL SPLIT | ALLOCATED | REMAINING | STATUS)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp, horizontal = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SplitStripMetric(
                            label = "TOTAL SPLIT",
                            value = formatCurrency(initialAccount.currencySymbol, MoneyMath.fromPaise(displayTotalPaise)),
                            valueColor = Color(0xFFDC2626),
                            modifier = Modifier.weight(1f),
                        )
                        SplitStripMetric(
                            label = "ALLOCATED",
                            value = formatCurrency(initialAccount.currencySymbol, totals.net),
                            valueColor = Color(0xFF059669),
                            modifier = Modifier.weight(1f),
                        )
                        SplitStripMetric(
                            label = "REMAINING",
                            value = formatCurrency(initialAccount.currencySymbol, MoneyMath.fromPaise(remainingPaise)),
                            valueColor = if (isBalanced) Color(0xFF059669) else Color(0xFFDC2626),
                            modifier = Modifier.weight(1f),
                        )
                        SplitStripMetric(
                            label = "STATUS",
                            value = if (isBalanced) "Balanced" else "Unbalanced",
                            valueColor = if (isBalanced) Color(0xFF059669) else Color(0xFFDC2626),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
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
                            val invalidReceipt = stagedReceipts.firstOrNull { !it.file.exists() || it.file.length() <= 0L }
                            if (invalidReceipt != null) {
                                invalidReceipt.file.delete()
                                stagedReceipts.remove(invalidReceipt)
                                errorMsg = "Attachment ${invalidReceipt.originalName} is empty (0 bytes) or unreadable."
                                return@launch
                            }
                            if (isInvestmentAccount && isNew) {
                                val isCashAction = invAction == "Deposit" || invAction == "Withdraw"
                                val disableQtyPrice = isCashAction || invAction == "Dividend" || invAction == "Interest"
                                if (!isCashAction && invSecurity.isBlank()) {
                                    errorMsg = "Security / Company Name is required."
                                    return@launch
                                }
                                val totalPaise = MoneyMath.toPaise(invTotalText)
                                if (totalPaise == null || totalPaise <= 0L) {
                                    errorMsg = "Enter a total amount greater than 0."
                                    return@launch
                                }
                                val sharesVal = if (disableQtyPrice) 0.0 else (invSharesText.trim().toDoubleOrNull() ?: 0.0)
                                val priceVal = if (disableQtyPrice) 0.0 else (invPriceText.trim().toDoubleOrNull() ?: 0.0)
                                val commVal = if (disableQtyPrice) 0.0 else (invCommissionText.trim().toDoubleOrNull() ?: 0.0)
                                val req = InvestmentCreateRequest(
                                    accountId = initialAccount.id,
                                    date = date.trim(),
                                    action = invAction,
                                    security = if (isCashAction) "Cash Transfer ($invAction)" else invSecurity.trim(),
                                    memo = memo.trim(),
                                    tag = tag.trim(),
                                    symbol = if (isCashAction) "CASH" else invSymbol.trim().ifBlank { invSecurity.trim() },
                                    shares = sharesVal,
                                    price = priceVal,
                                    commission = commVal,
                                    amount = MoneyMath.fromPaise(totalPaise),
                                )
                                busy = true
                                val parentUuid = container.financeRepository.enqueueCreateInvestment(dbName, req)
                                stagedReceipts.forEach { rec ->
                                    container.receiptRepository.enqueueReceiptForClientUuid(
                                        dbName = dbName,
                                        parentClientUuid = parentUuid,
                                        accountId = initialAccount.id,
                                        splitGroupCode = null,
                                        staged = rec,
                                    )
                                }
                                SyncScheduler.enqueueSync(context)
                                busy = false
                                onDismiss()
                                return@launch
                            }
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
                                if (nonZero.any { (line, _) -> line.category.isBlank() }) {
                                    errorMsg = "Every split line requires a category."
                                    return@launch
                                }
                                val splitTotals = SplitMath.computeSplitTotals(splitLines)
                                val targetPaise = MoneyMath.toPaise(splitTargetAmountText) ?: 0L
                                if (targetPaise > 0L && targetPaise != splitTotals.netPaise) {
                                    val rem = MoneyMath.fromPaise(targetPaise - splitTotals.netPaise)
                                    errorMsg = "Split lines must match Target Total (remaining: ${formatCurrency(initialAccount.currencySymbol, rem)})."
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

@Composable
private fun SplitStripMetric(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            fontFamily = PlusJakartaSans,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            fontFamily = JetBrainsMono,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
