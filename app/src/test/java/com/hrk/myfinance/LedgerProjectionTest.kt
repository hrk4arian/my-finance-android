package com.hrk.myfinance

import com.hrk.myfinance.data.local.entity.LedgerRowEntity
import com.hrk.myfinance.data.local.entity.TransactionEntity
import com.hrk.myfinance.domain.LedgerEntryType
import com.hrk.myfinance.domain.LedgerProjection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LedgerProjectionTest {

    @Test
    fun netExpense_computesPaiseRunningBalancesAndSplitCount() {
        val rows = listOf(
            LedgerRowEntity(
                localId = "r1",
                dbName = "db",
                ledgerName = "Blinkit",
                txId = 100L,
                txDate = "2026-12-20",
                contraLedger = "HDFC",
                category = "Groceries",
                tag = "Home",
                memo = "Milk",
                debit = 300.15,
                credit = 0.0,
                runningBalance = 300.15,
                isReconciled = true,
                bankRefNo = "UTR123",
                reconciledAt = "2026-12-21",
            ),
            LedgerRowEntity(
                localId = "r2",
                dbName = "db",
                ledgerName = "Blinkit",
                txId = 101L,
                txDate = "2026-12-21",
                contraLedger = "HDFC",
                category = "Refund",
                tag = "Home",
                memo = "Damaged item",
                debit = 0.0,
                credit = 50.10,
                runningBalance = 250.05,
                isReconciled = false,
            ),
        )
        val rawTxn = TransactionEntity(
            localId = "db:100",
            dbName = "db",
            serverId = 100L,
            clientUuid = "s100",
            accountId = 1L,
            date = "2026-12-20",
            payee = "Blinkit",
            category = "Groceries",
            memo = "[S-ABC123] Milk",
            amount = -300.15,
        )

        val net = LedgerProjection.projectNetExpense(
            rows = rows,
            ledgerName = "Blinkit",
            isPayeeLedger = true,
            memberFilter = "Home",
            txnByServerId = mapOf(100L to rawTxn),
            splitCountsByCode = mapOf("ABC123" to 3),
        )

        assertTrue(net.isFiltered)
        assertEquals(300.15, net.totalDebit, 0.001)
        assertEquals(50.10, net.totalCredit, 0.001)
        assertEquals(250.05, net.closingBalance, 0.001)
        assertEquals(LedgerEntryType.SPLIT, net.lines[0].entryType)
        assertEquals("SPLIT · 3", net.lines[0].vchLabel)
    }

    @Test
    fun partyLedger_expandsDebitIntoPurchaseCreditAndPaymentDebit() {
        val rows = listOf(
            LedgerRowEntity(
                localId = "r1",
                dbName = "db",
                ledgerName = "Blinkit",
                txId = 100L,
                txDate = "2026-12-20",
                contraLedger = "HDFC",
                category = "Groceries",
                tag = "Home",
                memo = "Milk",
                debit = 300.0,
                credit = 0.0,
                runningBalance = 300.0,
                isReconciled = true,
                bankRefNo = "UTR123",
                reconciledAt = "2026-12-21",
            ),
        )
        val net = LedgerProjection.projectNetExpense(rows, "Blinkit", isPayeeLedger = true)
        val party = LedgerProjection.projectPartyLedger(net)

        assertEquals(2, party.lines.size)
        assertEquals("PURCHASE", party.lines[0].vchLabel)
        assertEquals("By Purchases", party.lines[0].particulars)
        assertEquals(300.0, party.lines[0].credit, 0.001)
        assertEquals(-300.0, party.lines[0].displayBalance, 0.001)

        assertEquals("PAYMENT", party.lines[1].vchLabel)
        assertEquals("To HDFC", party.lines[1].particulars)
        assertEquals(300.0, party.lines[1].debit, 0.001)
        assertEquals(0.0, party.lines[1].displayBalance, 0.001)
        assertTrue(party.lines[1].memo.contains("Ref: UTR123"))
        assertTrue(party.lines[1].memo.contains("Txn #100"))
    }
}
