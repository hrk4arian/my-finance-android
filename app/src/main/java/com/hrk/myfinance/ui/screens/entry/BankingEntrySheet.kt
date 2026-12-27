package com.hrk.myfinance.ui.screens.entry

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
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
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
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
import com.hrk.myfinance.domain.InvoiceJsonParser
import com.hrk.myfinance.domain.MoneyMath
import com.hrk.myfinance.domain.ParsedInvoiceResult
import com.hrk.myfinance.domain.PayeeHistoryResolver
import com.hrk.myfinance.domain.SplitLineInput
import com.hrk.myfinance.domain.SplitMath
import com.hrk.myfinance.sync.SyncScheduler
import com.hrk.myfinance.ui.screens.accounts.formatCurrency
import com.hrk.myfinance.ui.theme.JetBrainsMono
import com.hrk.myfinance.ui.theme.PlusJakartaSans
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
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
    var selectedAccountId by remember { mutableStateOf(initialAccount.id) }
    val selectedAccount = remember(selectedAccountId, bankingAccounts, initialAccount) {
        bankingAccounts.firstOrNull { it.id == selectedAccountId } ?: initialAccount
    }
    var isSplitMode by remember {
        mutableStateOf(target is EntryTarget.EditSplit || lockedMode == QuickEntryMode.SPLIT)
    }
    val initialSplitSumPaise = remember(target) {
        if (target is EntryTarget.EditSplit) {
            target.subTxns.sumOf { MoneyMath.toPaise(it.amount) }
        } else {
            0L
        }
    }
    var splitPaymentText by remember {
        mutableStateOf(
            if (target is EntryTarget.EditSplit && initialSplitSumPaise < 0L) {
                String.format(Locale.US, "%.2f", MoneyMath.fromPaise(abs(initialSplitSumPaise)))
            } else {
                ""
            },
        )
    }
    var splitDepositText by remember {
        mutableStateOf(
            if (target is EntryTarget.EditSplit && initialSplitSumPaise > 0L) {
                String.format(Locale.US, "%.2f", MoneyMath.fromPaise(initialSplitSumPaise))
            } else {
                ""
            },
        )
    }
    var showDatePicker by remember { mutableStateOf(false) }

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
    var parsingInvoice by remember { mutableStateOf(false) }
    val stagedReceipts = remember { mutableStateListOf<com.hrk.myfinance.data.repository.StagedReceipt>() }

    fun applyParsedInvoice(parsed: ParsedInvoiceResult) {
        splitLines.clear()
        splitLines.addAll(parsed.splitLines)
        val hasHeaderAmt = (MoneyMath.toPaise(if (splitIsDeposit) splitDepositText else splitPaymentText) ?: 0L) > 0L
        if (!hasHeaderAmt && parsed.totalPaise > 0L) {
            splitIsDeposit = false
            splitPaymentText = String.format(Locale.US, "%.2f", MoneyMath.fromPaise(parsed.totalPaise))
            splitDepositText = ""
        }
        if (!parsed.date.isNullOrBlank()) date = parsed.date
        if (payee.isBlank() && !parsed.payee.isNullOrBlank()) payee = parsed.payee
        if (!parsed.memo.isNullOrBlank()) memo = parsed.memo
    }

    val docPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            container.receiptRepository.stageUri(dbName, uri)
                .onSuccess { stagedReceipts.add(it) }
                .onFailure { errorMsg = it.message ?: "Failed to stage attachment" }
        }
    }

    val invoicePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                errorMsg = null
                val mime = context.contentResolver.getType(uri)?.lowercase(Locale.ROOT).orEmpty()
                val displayName = context.contentResolver.query(
                    uri,
                    arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                } ?: uri.lastPathSegment ?: "invoice"
                val isJson = displayName.lowercase(Locale.ROOT).endsWith(".json") || mime.contains("json")

                if (isJson) {
                    val text = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    }
                    if (text.isNullOrBlank()) {
                        errorMsg = "Selected JSON file is empty or unreadable."
                        return@launch
                    }
                    InvoiceJsonParser.parse(
                        rawJson = text,
                        categories = categories,
                        defaultCategory = category,
                        defaultTag = tag,
                    ).onSuccess { parsed ->
                        applyParsedInvoice(parsed)
                    }.onFailure { err ->
                        errorMsg = err.message ?: "Failed to parse invoice JSON."
                    }
                } else {
                    val stagedRes = container.receiptRepository.stageUri(dbName, uri)
                    val staged = stagedRes.getOrElse { err ->
                        errorMsg = err.message ?: "Failed to read invoice file."
                        return@launch
                    }
                    if (stagedReceipts.none { it.originalName == staged.originalName && it.file.length() == staged.file.length() }) {
                        stagedReceipts.add(staged)
                    }
                    parsingInvoice = true
                    try {
                        val responseBody = withContext(Dispatchers.IO) {
                            val converterPart = "generic.py".toRequestBody("text/plain".toMediaType())
                            val filePart = MultipartBody.Part.createFormData(
                                "pdf_file",
                                staged.originalName,
                                staged.file.asRequestBody(staged.mimeType.toMediaType()),
                            )
                            container.apiService.parseCustomScript(dbName, converterPart, filePart)
                        }
                        if (responseBody.isSuccessful) {
                            val jsonStr = withContext(Dispatchers.IO) { responseBody.body()?.string().orEmpty() }
                            InvoiceJsonParser.parse(
                                rawJson = jsonStr,
                                categories = categories,
                                defaultCategory = category,
                                defaultTag = tag,
                            ).onSuccess { parsed ->
                                applyParsedInvoice(parsed)
                            }.onFailure { err ->
                                errorMsg = err.message ?: "Parsed invoice had no split items."
                            }
                        } else {
                            val errText = withContext(Dispatchers.IO) { responseBody.errorBody()?.string().orEmpty() }
                            errorMsg = "Invoice parse failed (HTTP ${responseBody.code()}). PDF kept attached as receipt.${if (errText.isNotBlank()) " $errText" else ""}"
                        }
                    } catch (e: Exception) {
                        errorMsg = "Offline or server unreachable — PDF attached as receipt. Pick a .json file for offline split import."
                    } finally {
                        parsingInvoice = false
                    }
                }
            }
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
    val recentPayeeHistory = remember(payee, selectedAccount.id, activeTransactions, allDbTransactions, bankingAccounts) {
        PayeeHistoryResolver.getRecentPayeeHistory(
            payeeName = payee,
            activeAccountId = selectedAccount.id,
            accounts = bankingAccounts,
            activeTransactions = activeTransactions,
            allTransactions = allDbTransactions,
            limit = 2,
        )
    }

    fun updateHeaderCategory(nextCat: String) {
        val prevCat = category
        category = nextCat
        if (nextCat.isNotBlank()) {
            splitLines.indices.forEach { i ->
                val cur = splitLines[i].category
                if (cur.isBlank() || (prevCat.isNotBlank() && cur.equals(prevCat, ignoreCase = true))) {
                    splitLines[i] = splitLines[i].copy(category = nextCat)
                }
            }
        }
    }

    fun updateHeaderTag(nextTag: String) {
        val prevTag = tag
        tag = nextTag
        if (nextTag.isNotBlank()) {
            splitLines.indices.forEach { i ->
                val cur = splitLines[i].tag
                if (cur.isBlank() || (prevTag.isNotBlank() && cur.equals(prevTag, ignoreCase = true))) {
                    splitLines[i] = splitLines[i].copy(tag = nextTag)
                }
            }
        }
    }

    fun applyHistorySnapshot(snap: com.hrk.myfinance.domain.PayeeHistorySnapshot) {
        payee = snap.payee
        val histCat = snap.category.trim()
        val isTransferCat = histCat.startsWith("[") && histCat.endsWith("]")
        if (category.isBlank() && histCat.isNotBlank() && !isTransferCat) {
            updateHeaderCategory(histCat)
        }
        if (tag.isBlank() && snap.tag.isNotBlank()) updateHeaderTag(snap.tag)
        if (memo.isBlank() && snap.memo.isNotBlank()) memo = snap.memo
        val hasCurrentAmount = (MoneyMath.toPaise(if (splitIsDeposit) splitDepositText else splitPaymentText) ?: 0L) > 0L
        if (!hasCurrentAmount && abs(snap.signedAmount) > 0.0) {
            val absAmt = String.format(Locale.US, "%.2f", abs(snap.signedAmount))
            if (snap.signedAmount > 0.0) {
                splitIsDeposit = true
                splitDepositText = absAmt
                splitPaymentText = ""
            } else {
                splitIsDeposit = false
                splitPaymentText = absAmt
                splitDepositText = ""
            }
        }
        // Desktop QuickEntryModal.jsx parity: Payee History recalls up to Memo only; never auto-copies split lines.
    }

    if (showDatePicker) {
        val initialMillis = remember(date) {
            runCatching {
                SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                    timeZone = java.util.TimeZone.getTimeZone("UTC")
                }.parse(date)?.time
            }.getOrNull() ?: System.currentTimeMillis()
        }
        val dpState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        dpState.selectedDateMillis?.let { ms ->
                            date = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                                timeZone = java.util.TimeZone.getTimeZone("UTC")
                            }.format(Date(ms))
                        }
                        showDatePicker = false
                    },
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = dpState)
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 6.dp, bottom = 2.dp)
                    .width(34.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.outlineVariant),
            )
        },
    ) {
        val splitTotals = SplitMath.computeSplitTotals(splitLines)
        val splitHeaderTargetText = if (splitIsDeposit) splitDepositText else splitPaymentText
        val splitTargetPaise = MoneyMath.toPaise(splitHeaderTargetText) ?: 0L
        val splitDisplayTotalPaise = if (splitTargetPaise > 0L) splitTargetPaise else splitTotals.netPaise
        val splitRemainingPaise = splitDisplayTotalPaise - splitTotals.netPaise
        val splitNonZeroCount = splitLines.count { SplitMath.getSplitEffectivePaise(it.amountText, it.category) != 0L }
        val isSplitBalanced = splitTotals.netPaise > 0L && splitRemainingPaise == 0L

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding(),
        ) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 4.dp)
                .padding(bottom = if (isSplitMode && !isInvestmentAccount) 8.dp else 18.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            if (isSplitMode && !isInvestmentAccount) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onDismiss),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = Color(0xFF065F46),
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "Back",
                                fontFamily = PlusJakartaSans,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF065F46),
                            )
                        }
                    }
                    Text(
                        text = if (target is EntryTarget.EditSplit) "Edit Split [${target.splitGroupCode}]" else "Split Entry",
                        fontFamily = PlusJakartaSans,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isSplitBalanced) Color(0xFFD1FAE5) else Color(0xFFF1F5F9),
                        border = BorderStroke(1.dp, if (isSplitBalanced) Color(0xFF059669) else Color(0xFFCBD5E1)),
                    ) {
                        val pillText = if (splitTargetPaise > 0L) {
                            "Splits: $splitNonZeroCount | Rem: ${formatCurrency(selectedAccount.currencySymbol, MoneyMath.fromPaise(splitRemainingPaise))}"
                        } else {
                            "Splits: $splitNonZeroCount | Total: ${formatCurrency(selectedAccount.currencySymbol, MoneyMath.fromPaise(splitDisplayTotalPaise))}"
                        }
                        Text(
                            text = pillText,
                            fontFamily = JetBrainsMono,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSplitBalanced) Color(0xFF065F46) else Color(0xFF0F172A),
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                    }
                }
            } else {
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
                            else -> if (target is EntryTarget.EditSingle) "Edit Transaction" else "New Entry • ${initialAccount.name}"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
                        fontWeight = FontWeight.Bold,
                    )
                    if (isNew && !isInvestmentAccount && lockedMode == null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = !isSplitMode,
                                onClick = { isSplitMode = false },
                                label = { Text("Single", fontSize = 12.sp) },
                            )
                            FilterChip(
                                selected = isSplitMode,
                                onClick = { isSplitMode = true },
                                label = { Text("Split", fontSize = 12.sp) },
                            )
                        }
                    }
                }
            }

            if (!errorMsg.isNullOrBlank()) {
                Text(errorMsg.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            if (isInvestmentAccount && isNew) {
                CompactEntryField(
                    label = "Date (YYYY-MM-DD)",
                    value = date,
                    onValueChange = { date = it },
                )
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
            if (!isSplitMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CompactEntryField(
                        label = "Date (YYYY-MM-DD)",
                        value = date,
                        onValueChange = { date = it },
                        modifier = Modifier.weight(1f),
                    )
                    CompactEntryField(
                        label = "Amount (${initialAccount.currencySymbol})",
                        value = amountText,
                        onValueChange = { amountText = it },
                        placeholder = "0.00",
                        keyboardType = KeyboardType.Decimal,
                        modifier = Modifier.weight(1f),
                    )
                }

                // Row 2: Payee (compact autocomplete)
                ExposedDropdownMenuBox(
                    expanded = payeeExpanded && filteredPayees.isNotEmpty(),
                    onExpandedChange = { payeeExpanded = it },
                ) {
                    CompactEntryField(
                        label = "Payee",
                        value = payee,
                        onValueChange = {
                            payee = it
                            payeeExpanded = true
                        },
                        placeholder = "Enter payee...",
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
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                modifier = Modifier.height(38.dp),
                                text = {
                                    Text(
                                        text = "${item.payee}  (${item.category.ifBlank { "—" }})",
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                onClick = {
                                    payeeExpanded = false
                                    val mode = when (singleDirection) {
                                        SingleDirection.TRANSFER -> EntryAutoFillMode.TRANSFER
                                        SingleDirection.DEPOSIT -> EntryAutoFillMode.INCOME
                                        SingleDirection.PAYMENT -> EntryAutoFillMode.EXPENSE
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
                                },
                            )
                        }
                    }
                }

                if (lockedMode == null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = singleDirection == SingleDirection.PAYMENT,
                            onClick = { singleDirection = SingleDirection.PAYMENT },
                            label = { Text("Payment", fontSize = 12.sp) },
                        )
                        FilterChip(
                            selected = singleDirection == SingleDirection.DEPOSIT,
                            onClick = { singleDirection = SingleDirection.DEPOSIT },
                            label = { Text("Deposit", fontSize = 12.sp) },
                        )
                        FilterChip(
                            selected = singleDirection == SingleDirection.TRANSFER,
                            onClick = { singleDirection = SingleDirection.TRANSFER },
                            label = { Text("Transfer", fontSize = 12.sp) },
                        )
                    }
                }

                // Row 3: Category (or Transfer Account) + Tag side-by-side
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (singleDirection == SingleDirection.TRANSFER) {
                            val targets = bankingAccounts.filter { it.id != initialAccount.id }
                            var accMenu by remember { mutableStateOf(false) }
                            val selectedTarget = targets.firstOrNull { it.id == transferTargetId }
                            ExposedDropdownMenuBox(expanded = accMenu, onExpandedChange = { accMenu = it }) {
                                CompactEntryField(
                                    label = "Transfer Account",
                                    value = selectedTarget?.name ?: "",
                                    onValueChange = {},
                                    readOnly = true,
                                    placeholder = "Select account",
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                                )
                                ExposedDropdownMenu(expanded = accMenu, onDismissRequest = { accMenu = false }) {
                                    targets.forEach { acc ->
                                        DropdownMenuItem(
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                            modifier = Modifier.height(38.dp),
                                            text = { Text(acc.name, fontSize = 13.sp) },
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
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        TagSelectorField(value = tag, tags = tags, onValueChange = { tag = it })
                    }
                }

                // Row 4: Memo (single compact row)
                CompactEntryField(
                    label = "Memo / Notes",
                    value = memo,
                    onValueChange = { memo = it },
                    placeholder = "Optional note...",
                )
            } else {
                val transferAccountBrackets = remember(bankingAccounts, selectedAccount.id) {
                    bankingAccounts.filter { it.id != selectedAccount.id }.map { "[${it.name}]" }
                }
                val formattedDisplayDate = remember(date) {
                    val parts = date.split("-")
                    if (parts.size == 3) "${parts[2]}/${parts[1]}/${parts[0]}" else date
                }
                var accountDropdownExpanded by remember { mutableStateOf(false) }

                // 1. Quick Entry Mobile Header Card
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // Row 1: DATE (DD/MM/YYYY picker) + ACCOUNT dropdown with live balance
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { showDatePicker = true },
                            ) {
                                CompactEntryField(
                                    label = "DATE",
                                    value = formattedDisplayDate,
                                    onValueChange = {},
                                    readOnly = true,
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.CalendarToday,
                                            contentDescription = "Pick date",
                                            tint = Color(0xFF065F46),
                                            modifier = Modifier
                                                .size(15.dp)
                                                .clickable { showDatePicker = true },
                                        )
                                    },
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "ACCOUNT",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color(0xFF94A3B8) else Color(0xFF334155),
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = formatCurrency(selectedAccount.currencySymbol, selectedAccount.balance),
                                        fontFamily = JetBrainsMono,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selectedAccount.balance >= 0.0) Color(0xFF059669) else Color(0xFFDC2626),
                                        maxLines = 1,
                                    )
                                }
                                ExposedDropdownMenuBox(
                                    expanded = accountDropdownExpanded,
                                    onExpandedChange = { accountDropdownExpanded = it },
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color(0xFF0F172A) else Color.White,
                                        border = BorderStroke(1.dp, Color(0xFF065F46)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(40.dp)
                                            .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = selectedAccount.name,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Icon(
                                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                                contentDescription = "Select account",
                                                tint = Color(0xFF065F46),
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                    ExposedDropdownMenu(
                                        expanded = accountDropdownExpanded,
                                        onDismissRequest = { accountDropdownExpanded = false },
                                    ) {
                                        bankingAccounts.forEach { acc ->
                                            DropdownMenuItem(
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                                modifier = Modifier.height(38.dp),
                                                text = {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically,
                                                    ) {
                                                        Text(
                                                            text = "${acc.name} (${acc.type})",
                                                            fontSize = 12.5.sp,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f),
                                                        )
                                                        Text(
                                                            text = formatCurrency(acc.currencySymbol, acc.balance),
                                                            fontFamily = JetBrainsMono,
                                                            fontSize = 11.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (acc.balance >= 0.0) Color(0xFF059669) else Color(0xFFDC2626),
                                                        )
                                                    }
                                                },
                                                onClick = {
                                                    selectedAccountId = acc.id
                                                    accountDropdownExpanded = false
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Row 2: PAYEE NAME with searchable autocomplete
                        ExposedDropdownMenuBox(
                            expanded = payeeExpanded && filteredPayees.isNotEmpty(),
                            onExpandedChange = { payeeExpanded = it },
                        ) {
                            CompactEntryField(
                                label = "PAYEE NAME",
                                value = payee,
                                onValueChange = {
                                    payee = it
                                    payeeExpanded = true
                                },
                                placeholder = "Enter or search payee...",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(MenuAnchorType.PrimaryEditable),
                            )
                            ExposedDropdownMenu(
                                expanded = payeeExpanded && filteredPayees.isNotEmpty(),
                                onDismissRequest = { payeeExpanded = false },
                            ) {
                                filteredPayees.forEach { item ->
                                    val subtitle = if (item.splitCount > 1) {
                                        "Split (${item.splitCount}) • ${formatCurrency(selectedAccount.currencySymbol, abs(item.amount))}"
                                    } else {
                                        "${item.category.ifBlank { "—" }} • ${formatCurrency(selectedAccount.currencySymbol, abs(item.amount))}"
                                    }
                                    DropdownMenuItem(
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                        modifier = Modifier.height(40.dp),
                                        text = {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = item.payee,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                Text(
                                                    text = subtitle,
                                                    fontSize = 11.sp,
                                                    color = Color(0xFF475569),
                                                    maxLines = 1,
                                                )
                                            }
                                        },
                                        onClick = {
                                            payeeExpanded = false
                                            val res = PayeeHistoryResolver.applyPayeeHistory(
                                                chosenPayee = item.payee,
                                                currentMode = EntryAutoFillMode.SPLIT,
                                                currentAmountText = splitHeaderTargetText,
                                                activeAccountId = selectedAccount.id,
                                                bankingAccounts = bankingAccounts,
                                                activeTransactions = activeTransactions,
                                                allTransactions = allDbTransactions,
                                            )
                                            payee = res.payee
                                            val histCat = res.category.trim()
                                            val isTransferCat = histCat.startsWith("[") && histCat.endsWith("]")
                                            if (category.isBlank() && histCat.isNotBlank() && !isTransferCat) {
                                                updateHeaderCategory(histCat)
                                            }
                                            if (tag.isBlank() && res.tag.isNotBlank()) updateHeaderTag(res.tag)
                                            if (memo.isBlank() && res.memo.isNotBlank()) memo = res.memo
                                            val hasCurrentAmount = (MoneyMath.toPaise(splitHeaderTargetText) ?: 0L) > 0L
                                            if (!hasCurrentAmount && res.amountText.isNotBlank()) {
                                                if (res.signedAmount > 0.0) {
                                                    splitIsDeposit = true
                                                    splitDepositText = res.amountText
                                                    splitPaymentText = ""
                                                } else {
                                                    splitIsDeposit = false
                                                    splitPaymentText = res.amountText
                                                    splitDepositText = ""
                                                }
                                            }
                                        },
                                    )
                                }
                            }
                        }

                        // Payee History Quick-Recall Strip (100% offline from Room)
                        if (recentPayeeHistory.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                recentPayeeHistory.forEach { snap ->
                                    val snapDate = remember(snap.date) {
                                        val p = snap.date.split("-")
                                        if (p.size == 3) "${p[2]}/${p[1]}/${p[0]}" else snap.date
                                    }
                                    val desc = if (snap.isSplit) {
                                        "Split (${snap.splitLines.size})"
                                    } else {
                                        snap.category.ifBlank { "Uncategorized" }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFECFDF5),
                                        border = BorderStroke(1.dp, Color(0xFFA7F3D0)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { applyHistorySnapshot(snap) },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.History,
                                                contentDescription = null,
                                                tint = Color(0xFF065F46),
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Text(
                                                text = "$snapDate • ${snap.accountName} • $desc",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = Color(0xFF064E3B),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text(
                                                text = formatCurrency(selectedAccount.currencySymbol, abs(snap.signedAmount)),
                                                fontFamily = JetBrainsMono,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (snap.signedAmount >= 0.0) Color(0xFF047857) else Color(0xFFDC2626),
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = Color(0xFF065F46),
                                            ) {
                                                Text(
                                                    text = "Apply",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Row 3: PAYMENT (-) & DEPOSIT (+) (mutually exclusive)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CompactEntryField(
                                label = "PAYMENT (-)",
                                value = splitPaymentText,
                                onValueChange = { next ->
                                    splitPaymentText = next
                                    if (next.isNotBlank()) {
                                        splitDepositText = ""
                                        splitIsDeposit = false
                                    }
                                },
                                placeholder = "0.00",
                                keyboardType = KeyboardType.Decimal,
                                textAlign = TextAlign.End,
                                fontFamily = JetBrainsMono,
                                valueColor = Color(0xFFDC2626),
                                modifier = Modifier.weight(1f),
                            )
                            CompactEntryField(
                                label = "DEPOSIT (+)",
                                value = splitDepositText,
                                onValueChange = { next ->
                                    splitDepositText = next
                                    if (next.isNotBlank()) {
                                        splitPaymentText = ""
                                        splitIsDeposit = true
                                    }
                                },
                                placeholder = "0.00",
                                keyboardType = KeyboardType.Decimal,
                                textAlign = TextAlign.End,
                                fontFamily = JetBrainsMono,
                                valueColor = Color(0xFF059669),
                                modifier = Modifier.weight(1f),
                            )
                        }

                        // Row 4: Default CATEGORY (propagates to blank/matching split rows)
                        CategorySelectorField(
                            value = category,
                            categories = categories,
                            extraAccountOptions = transferAccountBrackets,
                            placeholder = "Category or [Account]...",
                            onValueChange = { nextCat -> updateHeaderCategory(nextCat) },
                            modifier = Modifier.fillMaxWidth(),
                        )

                        // Row 5: TAG dropdown + MEMO / NOTES
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(modifier = Modifier.weight(0.95f)) {
                                TagSelectorField(
                                    value = tag,
                                    tags = tags,
                                    onValueChange = { nextTag -> updateHeaderTag(nextTag) },
                                    placeholder = "None / All",
                                )
                            }
                            CompactEntryField(
                                label = "MEMO / NOTES",
                                value = memo,
                                onValueChange = { memo = it },
                                placeholder = "Optional memo or reference...",
                                modifier = Modifier.weight(1.25f),
                            )
                        }
                    }
                }

                // 2. Stacked Compact Split Line-Item Cards
                var runningAllocPaise = 0L
                splitLines.forEachIndexed { idx, line ->
                    val effPaise = SplitMath.getSplitEffectivePaise(line.amountText, line.category)
                    runningAllocPaise += effPaise
                    val rowRemainingPaise = splitDisplayTotalPaise - runningAllocPaise
                    val isInflowLine = (splitIsDeposit && effPaise >= 0L) || (!splitIsDeposit && effPaise < 0L)

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            // Top row: #1 badge + Split label on left, Remaining + Delete (×) top-right
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color(0xFFD1FAE5),
                                    ) {
                                        Text(
                                            text = "#${idx + 1}",
                                            fontFamily = JetBrainsMono,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF065F46),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        )
                                    }
                                    Text(
                                        text = "Split ${idx + 1}",
                                        fontFamily = PlusJakartaSans,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (splitTargetPaise > 0L) {
                                        Text(
                                            text = "Bal: ${formatCurrency(selectedAccount.currencySymbol, MoneyMath.fromPaise(rowRemainingPaise))}",
                                            fontFamily = JetBrainsMono,
                                            fontSize = 10.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                        modifier = Modifier.size(24.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove split ${idx + 1}",
                                            tint = Color(0xFFDC2626),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }

                            // Row A (Full width): CATEGORY (with [Transfer Account] autocomplete)
                            CategorySelectorField(
                                value = line.category,
                                categories = categories,
                                extraAccountOptions = transferAccountBrackets,
                                placeholder = "Category or [Account]...",
                                onValueChange = { splitLines[idx] = line.copy(category = it) },
                                modifier = Modifier.fillMaxWidth(),
                            )

                            // Row B (2 columns): AMOUNT + TAG
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CompactEntryField(
                                    label = "AMOUNT",
                                    value = line.amountText,
                                    onValueChange = { splitLines[idx] = line.copy(amountText = it) },
                                    placeholder = "0.00",
                                    keyboardType = KeyboardType.Decimal,
                                    textAlign = TextAlign.End,
                                    fontFamily = JetBrainsMono,
                                    prefixText = if (isInflowLine) "+${selectedAccount.currencySymbol}" else "-${selectedAccount.currencySymbol}",
                                    prefixColor = if (isInflowLine) Color(0xFF059669) else Color(0xFFDC2626),
                                    valueColor = if (isInflowLine) Color(0xFF059669) else Color(0xFFDC2626),
                                    modifier = Modifier.weight(1f),
                                )
                                Box(modifier = Modifier.weight(1f)) {
                                    TagSelectorField(
                                        value = line.tag,
                                        tags = tags,
                                        onValueChange = { splitLines[idx] = line.copy(tag = it) },
                                        placeholder = tag.ifBlank { "Optional" },
                                    )
                                }
                            }

                            // Row C (Full width): LINE MEMO
                            CompactEntryField(
                                label = "LINE MEMO",
                                value = line.memo,
                                onValueChange = { splitLines[idx] = line.copy(memo = it) },
                                placeholder = "Item / Qty...",
                                imeAction = if (idx == splitLines.lastIndex) ImeAction.Done else ImeAction.Next,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                // 3. Compact Action Row: + Add Split | Upload Invoice | Attach Receipt
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            val prefillAmount = if (splitTargetPaise > 0L && splitRemainingPaise != 0L) {
                                String.format(Locale.US, "%.2f", MoneyMath.fromPaise(splitRemainingPaise))
                            } else {
                                ""
                            }
                            splitLines.add(
                                SplitLineInput(
                                    amountText = prefillAmount,
                                    category = category,
                                    tag = tag,
                                ),
                            )
                        },
                        border = BorderStroke(1.dp, Color(0xFF065F46)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = Color(0xFF065F46),
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = "Add Split",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF065F46),
                            maxLines = 1,
                            modifier = Modifier.padding(start = 3.dp),
                        )
                    }
                    OutlinedButton(
                        enabled = !parsingInvoice,
                        onClick = {
                            invoicePickerLauncher.launch(arrayOf("application/pdf", "application/json", "text/plain"))
                        },
                        border = BorderStroke(1.dp, Color(0xFF065F46)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1.05f)
                            .height(38.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.UploadFile,
                            contentDescription = null,
                            tint = Color(0xFF065F46),
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = if (parsingInvoice) "Parsing..." else "Invoice",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF065F46),
                            maxLines = 1,
                            modifier = Modifier.padding(start = 3.dp),
                        )
                    }
                    OutlinedButton(
                        onClick = { docPickerLauncher.launch(arrayOf("image/*", "application/pdf")) },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AttachFile,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = if (stagedReceipts.isEmpty()) "Receipt" else "Files (${stagedReceipts.size})",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier.padding(start = 3.dp),
                        )
                    }
                }
            }
            }

            if (!isSplitMode || isInvestmentAccount) {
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
        } // end scrollable Column

        if (isSplitMode && !isInvestmentAccount) {
            val nonZeroLines = splitLines.mapNotNull { line ->
                val eff = SplitMath.getSplitEffectivePaise(line.amountText, line.category)
                if (eff == 0L) null else line to eff
            }
            val missingCategory = nonZeroLines.any { (line, _) -> line.category.isBlank() }
            val unbalanced = splitTargetPaise > 0L && splitTargetPaise != splitTotals.netPaise
            val validationHint = when {
                payee.isBlank() -> "Enter payee name"
                nonZeroLines.isEmpty() -> "Enter at least one non-zero split line"
                missingCategory -> "Every non-zero split line requires a category"
                unbalanced -> "Remaining must be ${formatCurrency(selectedAccount.currencySymbol, 0.0)}"
                else -> null
            }
            val canSaveSplit = !busy && validationHint == null

            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp,
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "Allocated",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = formatCurrency(selectedAccount.currencySymbol, splitTotals.net),
                                fontFamily = JetBrainsMono,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF047857),
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Remaining",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = formatCurrency(selectedAccount.currencySymbol, MoneyMath.fromPaise(splitRemainingPaise)),
                                fontFamily = JetBrainsMono,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (splitRemainingPaise == 0L) Color(0xFF047857) else Color(0xFFDC2626),
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Lines",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "${nonZeroLines.size}/${splitLines.size}",
                                fontFamily = JetBrainsMono,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    if (validationHint != null) {
                        Text(
                            text = validationHint,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFFDC2626),
                            maxLines = 1,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!isNew) {
                            OutlinedButton(
                                enabled = !busy,
                                onClick = {
                                    scope.launch {
                                        busy = true
                                        if (target is EntryTarget.EditSplit) {
                                            container.financeRepository.enqueueDeleteSplitGroup(dbName, initialAccount.id, target.splitGroupCode)
                                        }
                                        SyncScheduler.enqueueSync(context)
                                        busy = false
                                        onDismiss()
                                    }
                                },
                                modifier = Modifier.height(42.dp),
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                        Button(
                            enabled = canSaveSplit,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF065F46),
                                contentColor = Color.White,
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp),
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
                                    val batchCode = if (target is EntryTarget.EditSplit) {
                                        target.splitGroupCode
                                    } else {
                                        SplitMath.formatSplitTag(SplitMath.generateBatchCode())
                                    }
                                    val queuedLines = nonZeroLines.map { (line, effPaise) ->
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
                                        accountId = selectedAccount.id,
                                        accountName = selectedAccount.name,
                                        date = date.trim(),
                                        payee = payee.trim(),
                                        tag = tag.trim(),
                                        parentMemo = memo.trim().ifBlank { null },
                                        splitGroupCode = batchCode,
                                        splitLines = queuedLines,
                                    )

                                    busy = true
                                    if (target is EntryTarget.EditSplit) {
                                        container.financeRepository.enqueueEditSplitGroup(dbName, selectedAccount.id, batchCode, payload)
                                        val firstLocalId = target.subTxns.firstOrNull()?.localId.orEmpty()
                                        if (firstLocalId.isNotBlank()) {
                                            stagedReceipts.forEach { rec ->
                                                container.receiptRepository.enqueueReceiptForTransaction(
                                                    dbName = dbName,
                                                    localTransactionId = firstLocalId,
                                                    accountId = selectedAccount.id,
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
                                                accountId = selectedAccount.id,
                                                splitGroupCode = batchCode,
                                                staged = rec,
                                            )
                                        }
                                    }
                                    SyncScheduler.enqueueSync(context)
                                    busy = false
                                    onDismiss()
                                }
                            },
                        ) {
                            Text(
                                text = if (target is EntryTarget.EditSplit) "Update Split Entry" else "Save Split Entry",
                                fontFamily = PlusJakartaSans,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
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
                        }
                    },
                ) {
                    Text(if (isNew) "Save Offline" else "Update")
                }
            }
        }
        } // end outer Column
    }
}

@Composable
private fun CompactEntryField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: (() -> Unit)? = null,
    readOnly: Boolean = false,
    textAlign: TextAlign = TextAlign.Start,
    fontFamily: FontFamily? = null,
    valueColor: Color? = null,
    prefixText: String? = null,
    prefixColor: Color? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
) {
    val focusManager = LocalFocusManager.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val labelColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF334155)
    val defaultTextColor = if (isDark) Color(0xFFF8FAFC) else Color(0xFF020617)
    val resolvedTextColor = valueColor ?: defaultTextColor
    val placeholderColor = if (isDark) Color(0xFF64748B) else Color(0xFF94A3B8)
    val containerColor = if (isDark) Color(0xFF0F172A) else Color.White
    val borderColor = if (value.isNotBlank()) Color(0xFF065F46) else if (isDark) Color(0xFF334155) else Color(0xFFCBD5E1)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = labelColor,
            maxLines = 1,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .background(containerColor, RoundedCornerShape(10.dp))
                .border(1.dp, borderColor, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (!prefixText.isNullOrEmpty()) {
                    Text(
                        text = prefixText,
                        fontFamily = fontFamily ?: JetBrainsMono,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = prefixColor ?: resolvedTextColor,
                    )
                }
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        Text(
                            text = placeholder,
                            fontSize = 14.sp,
                            fontFamily = fontFamily ?: MaterialTheme.typography.bodyMedium.fontFamily,
                            color = placeholderColor,
                            textAlign = textAlign,
                            maxLines = 1,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        singleLine = true,
                        readOnly = readOnly,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            fontFamily = fontFamily ?: MaterialTheme.typography.bodyMedium.fontFamily,
                            fontWeight = if (fontFamily == JetBrainsMono) FontWeight.Bold else FontWeight.Normal,
                            textAlign = textAlign,
                            color = resolvedTextColor,
                        ),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = keyboardType,
                            imeAction = imeAction,
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = {
                                if (onImeAction != null) onImeAction()
                                else focusManager.moveFocus(FocusDirection.Next)
                            },
                            onDone = {
                                if (onImeAction != null) onImeAction()
                                else focusManager.clearFocus()
                            },
                        ),
                        cursorBrush = SolidColor(Color(0xFF065F46)),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (trailingIcon != null) {
                    trailingIcon()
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
    modifier: Modifier = Modifier,
    extraAccountOptions: List<String> = emptyList(),
    placeholder: String = "Select category",
) {
    var expanded by remember { mutableStateOf(false) }
    val filteredCats = remember(categories, value) {
        val q = value.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) categories.take(12)
        else categories.filter { it.name.lowercase(Locale.ROOT).contains(q) }.take(12)
    }
    val filteredTransfers = remember(extraAccountOptions, value) {
        val q = value.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) extraAccountOptions.take(6)
        else extraAccountOptions.filter { it.lowercase(Locale.ROOT).contains(q) }.take(6)
    }
    val hasResults = filteredCats.isNotEmpty() || filteredTransfers.isNotEmpty()
    ExposedDropdownMenuBox(
        expanded = expanded && hasResults,
        onExpandedChange = { expanded = it },
        modifier = modifier,
    ) {
        CompactEntryField(
            label = "Category",
            value = value,
            onValueChange = {
                onValueChange(it)
                expanded = true
            },
            placeholder = placeholder,
            trailingIcon = {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Select category",
                    tint = Color(0xFF475569),
                    modifier = Modifier.size(16.dp),
                )
            },
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryEditable),
        )
        ExposedDropdownMenu(expanded = expanded && hasResults, onDismissRequest = { expanded = false }) {
            filteredCats.forEach { cat ->
                DropdownMenuItem(
                    text = { Text("${cat.name} (${cat.type})", fontSize = 13.sp, maxLines = 1) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                    modifier = Modifier.height(38.dp),
                    onClick = {
                        onValueChange(cat.name)
                        expanded = false
                    },
                )
            }
            filteredTransfers.forEach { accBracket ->
                DropdownMenuItem(
                    text = { Text("Transfer → $accBracket", fontSize = 13.sp, color = Color(0xFF065F46), maxLines = 1) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                    modifier = Modifier.height(38.dp),
                    onClick = {
                        onValueChange(accBracket)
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
    modifier: Modifier = Modifier,
    placeholder: String = "None / All",
) {
    var expanded by remember { mutableStateOf(false) }
    val filtered = remember(tags, value) {
        val q = value.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) tags.take(10)
        else tags.filter { it.name.lowercase(Locale.ROOT).contains(q) }.take(10)
    }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier,
    ) {
        CompactEntryField(
            label = "Tag",
            value = value,
            onValueChange = {
                onValueChange(it)
                expanded = true
            },
            placeholder = placeholder,
            trailingIcon = {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Select tag",
                    tint = Color(0xFF475569),
                    modifier = Modifier.size(16.dp),
                )
            },
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryEditable),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("None / All", fontSize = 13.sp, color = Color(0xFF64748B), maxLines = 1) },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                modifier = Modifier.height(38.dp),
                onClick = {
                    onValueChange("")
                    expanded = false
                },
            )
            filtered.forEach { t ->
                DropdownMenuItem(
                    text = { Text(t.name, fontSize = 13.sp, maxLines = 1) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                    modifier = Modifier.height(38.dp),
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
