package com.hrk.myfinance

import com.hrk.myfinance.data.local.entity.AccountEntity
import com.hrk.myfinance.data.local.dao.AccountPendingDelta
import com.hrk.myfinance.domain.AccountsSummaryCalculator
import org.junit.Assert.assertEquals
import org.junit.Test

class AccountsSummaryCalculatorTest {

    @Test
    fun netWorthSummary_computesPaiseExactTotalsAndBreakdown() {
        val accounts = listOf(
            AccountEntity(
                id = 1L,
                dbName = "custom_quicken_fy26_27",
                name = "Cash Account",
                type = "Cash",
                currencyId = 1L,
                currencyCode = "INR",
                currencySymbol = "₹",
                exchangeRate = 1.0,
                balance = 1000.55,
                member = "HRK",
                updatedAt = 10_000L,
            ),
            AccountEntity(
                id = 2L,
                dbName = "custom_quicken_fy26_27",
                name = "Amazon Pay",
                type = "Checking",
                currencyId = 1L,
                currencyCode = "INR",
                currencySymbol = "₹",
                exchangeRate = 1.0,
                balance = 239.00,
                member = "HRK",
                updatedAt = 12_000L,
            ),
            AccountEntity(
                id = 3L,
                dbName = "custom_quicken_fy26_27",
                name = "HDFC Bank",
                type = "Savings",
                currencyId = 1L,
                currencyCode = "INR",
                currencySymbol = "₹",
                exchangeRate = 1.0,
                balance = 38029.74,
                member = "HRK",
                updatedAt = 15_000L,
            ),
        )
        val deltas = mapOf(
            1L to AccountPendingDelta(accountId = 1L, pendingCount = 1, netDelta = 100.00),
        )

        val summary = AccountsSummaryCalculator.computeNetWorthSummary(accounts, deltas, privacyMasked = false)
        assertEquals(39369.29, summary.totalNetWorth, 0.001)
        assertEquals(1339.55, summary.cashTotal, 0.001)
        assertEquals(38029.74, summary.savingsTotal, 0.001)
        assertEquals("₹1,339.55 Cash • ₹38,029.74 Savings", summary.breakdownText)
        assertEquals(15_000L, summary.latestUpdatedAt)

        val masked = AccountsSummaryCalculator.computeNetWorthSummary(accounts, deltas, privacyMasked = true)
        assertEquals("₹•••• Cash • ₹•••• Savings", masked.breakdownText)
    }

    @Test
    fun deriveMonogram_andRelativeFreshness_workCorrectly() {
        assertEquals("AP", AccountsSummaryCalculator.deriveMonogram("Amazon Pay"))
        assertEquals("CA", AccountsSummaryCalculator.deriveMonogram("Cash Account"))
        assertEquals("BOB", AccountsSummaryCalculator.deriveMonogram("Bank of Baroda"))
        assertEquals("HDFC", AccountsSummaryCalculator.deriveMonogram("HDFC Bank"))
        assertEquals("ICICI", AccountsSummaryCalculator.deriveMonogram("ICICI Savings"))
        assertEquals("KOTAK", AccountsSummaryCalculator.deriveMonogram("Kotak Mahindra"))
        assertEquals("SBI", AccountsSummaryCalculator.deriveMonogram("SBI Salary"))

        val now = 1_000_000_000L
        assertEquals("updated just now", AccountsSummaryCalculator.formatRelativeFreshness(now - 15_000L, now))
        assertEquals("updated 5m ago", AccountsSummaryCalculator.formatRelativeFreshness(now - 300_000L, now))
        assertEquals("updated 2h ago", AccountsSummaryCalculator.formatRelativeFreshness(now - 7_200_000L, now))
    }
}
