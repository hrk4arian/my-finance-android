package com.hrk.myfinance

import com.hrk.myfinance.data.local.entity.AccountEntity
import com.hrk.myfinance.data.local.entity.CategoryEntity
import com.hrk.myfinance.data.local.entity.TransactionEntity
import com.hrk.myfinance.domain.DateBounds
import com.hrk.myfinance.domain.ReportsCalculator
import org.junit.Assert.assertEquals
import org.junit.Test

class ReportsCalculatorTest {

    private val accounts = listOf(
        AccountEntity("db", 1L, "HDFC Bank", "Savings", 10000.0, 1L, "INR", "₹", 1.0, openingBalance = 5000.0),
        AccountEntity("db", 2L, "Amazon Card", "Credit Card", -2000.0, 1L, "INR", "₹", 1.0),
        AccountEntity("db", 3L, "Wallet", "Cash", 500.0, 1L, "INR", "₹", 1.0),
    )

    private val categories = listOf(
        CategoryEntity("db", 1L, "Salary", "Income"),
        CategoryEntity("db", 2L, "Groceries", "Expense"),
    )

    private val txns = listOf(
        TransactionEntity("t1", "db", 1L, "u1", 1L, "2026-05-01", "Employer", "Salary", "HRK", "May salary", amount = 50000.0),
        TransactionEntity("t2", "db", 2L, "u2", 1L, "2026-05-02", "HDFC->Wallet", "[Wallet]", "", "ATM", amount = -1000.0),
        TransactionEntity("t3", "db", 3L, "u3", 1L, "2026-05-03", "Blinkit", "Groceries", "Home", "[S-AAA111] Milk", amount = -200.0, splitGroupCode = "S-AAA111"),
        TransactionEntity("t4", "db", 4L, "u4", 1L, "2026-05-03", "Blinkit", "Groceries", "Home", "[S-AAA111] Bread", amount = -100.0, splitGroupCode = "S-AAA111"),
    )

    @Test
    fun computeBalanceSheet_separatesAssetsAndLiabilities() {
        val bs = ReportsCalculator.computeBalanceSheet(accounts, emptyMap(), emptyList())
        assertEquals(1050000L, bs.totalAssetsPaise)
        assertEquals(200000L, bs.totalLiabilitiesPaise)
        assertEquals(850000L, bs.netWorthPaise)
    }

    @Test
    fun computeProfitLoss_excludesTransfers() {
        val pnl = ReportsCalculator.computeProfitLoss(txns, categories, DateBounds("2026-04-01", "2027-03-31"))
        assertEquals(5000000L, pnl.totalIncomePaise)
        assertEquals(30000L, pnl.totalExpensePaise)
        assertEquals(4970000L, pnl.netSurplusPaise)
    }

    @Test
    fun computeAccountLedger_calculatesRunningBalanceInPaise() {
        val rows = ReportsCalculator.computeAccountLedger(accounts[0], txns, DateBounds("2026-04-01", "2027-03-31"))
        assertEquals(4, rows.size)
        // Ascending order by date; latest row last: 5000 + 50000 - 1000 - 200 - 100 = 53700
        assertEquals(5370000L, rows.last().runningBalancePaise)
    }

    @Test
    fun computeSplitReport_groupsSplitLinesAndCategorySummary() {
        val split = ReportsCalculator.computeSplitReport(txns, accounts, DateBounds("2026-04-01", "2027-03-31"))
        assertEquals(1, split.groups.size)
        assertEquals(-30000L, split.groups[0].totalPaise)
        assertEquals(2, split.groups[0].lines.size)
        assertEquals(1, split.categorySummary.size)
        assertEquals(-30000L, split.categorySummary[0].amountPaise)
    }

    @Test
    fun computePayeeLedger_groupsSplitChildrenIntoParentRow() {
        val blinkitTxns = listOf(
            TransactionEntity("b1", "db", 10L, "ub1", 1L, "2026-12-09", "Blinkit", "Food", "Home", "[S-BLK9] Handling Charges", amount = -11.0),
            TransactionEntity("b2", "db", 11L, "ub2", 1L, "2026-12-09", "Blinkit", "Food", "Home", "[S-BLK9] Sunfeast", amount = -92.0),
            TransactionEntity("b3", "db", 12L, "ub3", 1L, "2026-12-09", "Blinkit", "Food", "Home", "[S-BLK9] Britannia", amount = -154.0),
            TransactionEntity("b4", "db", 13L, "ub4", 1L, "2026-12-09", "Blinkit", "Food", "Home", "[S-BLK9] Organic", amount = -169.0),
        )
        val rows = ReportsCalculator.computePayeeLedger("Blinkit", blinkitTxns, DateBounds("2026-04-01", "2027-03-31"))
        assertEquals(1, rows.size)
        assertEquals(-42600L, rows[0].amountPaise)
        assertEquals(-42600L, rows[0].runningBalancePaise)
        assertEquals("S-BLK9", rows[0].splitGroupCode)
        assertEquals(4, rows[0].splitLines.size)
    }
}
