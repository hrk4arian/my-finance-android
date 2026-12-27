package com.hrk.myfinance

import com.hrk.myfinance.data.local.entity.AccountEntity
import com.hrk.myfinance.data.local.entity.TransactionEntity
import com.hrk.myfinance.domain.EntryAutoFillMode
import com.hrk.myfinance.domain.PayeeHistoryResolver
import org.junit.Assert.assertEquals
import org.junit.Test

class PayeeHistoryResolverTest {

    private val accounts = listOf(
        AccountEntity("db", 1L, "HDFC", "Savings", 1000.0, 1L, "INR", "₹", 1.0),
        AccountEntity("db", 2L, "ICICI", "Savings", 500.0, 1L, "INR", "₹", 1.0),
    )

    @Test
    fun groupSplitTransactionsForHistory_sumsAmountAndPicksDominantCategory() {
        val txns = listOf(
            TransactionEntity(
                localId = "1",
                dbName = "db",
                serverId = 10L,
                clientUuid = "u1",
                accountId = 1L,
                date = "2026-12-20",
                payee = "Blinkit",
                category = "Groceries",
                tag = "Home",
                memo = "[S-ABC123] Milk",
                amount = -250.0,
            ),
            TransactionEntity(
                localId = "2",
                dbName = "db",
                serverId = 11L,
                clientUuid = "u2",
                accountId = 1L,
                date = "2026-12-20",
                payee = "Blinkit",
                category = "Snacks",
                tag = "",
                memo = "[S-ABC123] Chips",
                amount = -50.0,
            ),
        )

        val grouped = PayeeHistoryResolver.groupSplitTransactionsForHistory(txns)
        assertEquals(1, grouped.size)
        assertEquals(-300.0, grouped[0].amount, 0.001)
        assertEquals("Groceries", grouped[0].category)
        assertEquals("Home", grouped[0].tag)
        assertEquals(2, grouped[0].splitCount)
    }

    @Test
    fun applyPayeeHistory_autoFillsTransferTargetAndStandardExpense() {
        val activeTxns = listOf(
            TransactionEntity(
                localId = "t1",
                dbName = "db",
                serverId = 20L,
                clientUuid = "u20",
                accountId = 1L,
                date = "2026-12-21",
                payee = "ICICI Transfer",
                category = "[ICICI]",
                tag = "Self",
                memo = "Monthly sweep",
                amount = -5000.0,
            ),
        )

        val res = PayeeHistoryResolver.applyPayeeHistory(
            chosenPayee = "ICICI Transfer",
            currentMode = EntryAutoFillMode.EXPENSE,
            currentAmountText = "",
            activeAccountId = 1L,
            bankingAccounts = accounts,
            activeTransactions = activeTxns,
        )

        assertEquals(EntryAutoFillMode.TRANSFER, res.mode)
        assertEquals(2L, res.targetAccountId)
        assertEquals("[ICICI]", res.category)
        assertEquals("5000.00", res.amountText)
    }

    @Test
    fun getRecentPayeeHistory_reconstructsSplitLinesAndSingleFallback() {
        val txns = listOf(
            TransactionEntity(
                localId = "s1",
                dbName = "db",
                serverId = 100L,
                clientUuid = "u100",
                accountId = 1L,
                date = "2026-12-22",
                payee = "Amazon",
                category = "Electronics",
                tag = "Tech",
                memo = "[S-XYZ999] Cable",
                amount = -400.0,
            ),
            TransactionEntity(
                localId = "s2",
                dbName = "db",
                serverId = 101L,
                clientUuid = "u101",
                accountId = 1L,
                date = "2026-12-22",
                payee = "Amazon",
                category = "Discount",
                tag = "Tech",
                memo = "[S-XYZ999] Cashback",
                amount = 50.0,
            ),
            TransactionEntity(
                localId = "s3",
                dbName = "db",
                serverId = 90L,
                clientUuid = "u90",
                accountId = 2L,
                date = "2026-12-10",
                payee = "Amazon",
                category = "Books",
                tag = "Reading",
                memo = "Kindle",
                amount = -199.0,
            ),
        )

        val history = PayeeHistoryResolver.getRecentPayeeHistory(
            payeeName = "amazon",
            activeAccountId = 1L,
            accounts = accounts,
            activeTransactions = txns,
            allTransactions = emptyList(),
            limit = 3,
        )

        assertEquals(2, history.size)
        assertEquals(true, history[0].isSplit)
        assertEquals(-350.0, history[0].signedAmount, 0.001)
        assertEquals(2, history[0].splitLines.size)
        assertEquals("400.00", history[0].splitLines[0].amountText)
        assertEquals("Cable", history[0].splitLines[0].memo)
        assertEquals("-50.00", history[0].splitLines[1].amountText)

        assertEquals(false, history[1].isSplit)
        assertEquals(-199.0, history[1].signedAmount, 0.001)
        assertEquals(1, history[1].splitLines.size)
        assertEquals("Books", history[1].splitLines[0].category)
    }
}
