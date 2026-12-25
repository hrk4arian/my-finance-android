package com.hrk.myfinance

import com.hrk.myfinance.data.local.entity.PortfolioHoldingEntity
import com.hrk.myfinance.domain.PortfolioCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PortfolioCalculatorTest {

    private fun sampleHoldings(): List<PortfolioHoldingEntity> = listOf(
        PortfolioHoldingEntity(
            dbName = "db",
            symbol = "INFY.NS",
            accountId = 1L,
            accountName = "HRK (Z)",
            accountType = "Investment (Equity)",
            member = "HRK",
            security = "Infosys",
            shortName = "INFY",
            classification = "Large Cap",
            shares = 10.0,
            avgPrice = 1400.0,
            totalCost = 14000.0,
            cmp = 1600.0,
            prevClose = 1550.0,
            marketValue = 16000.0,
            xirr = 18.5,
        ),
        PortfolioHoldingEntity(
            dbName = "db",
            symbol = "INFY.NS",
            accountId = 2L,
            accountName = "AHK (Z)",
            accountType = "Investment (Equity)",
            member = "AHK",
            security = "Infosys",
            shortName = "INFY",
            classification = "Large Cap",
            shares = 5.0,
            avgPrice = 1500.0,
            totalCost = 7500.0,
            cmp = 1600.0,
            prevClose = 1550.0,
            marketValue = 8000.0,
            xirr = 12.0,
        ),
        PortfolioHoldingEntity(
            dbName = "db",
            symbol = "SC:122639",
            accountId = 3L,
            accountName = "HRK (MF)",
            accountType = "Investment (Mutual Fund)",
            member = "HRK",
            security = "Parag Parikh Flexi Cap",
            shortName = "PPFAS",
            classification = "Equity Scheme",
            shares = 100.0,
            avgPrice = 50.0,
            totalCost = 5000.0,
            cmp = 60.0,
            prevClose = 0.0, // missing prevClose edge case -> dayGain = 0
            marketValue = 6000.0,
            xirr = null,
        ),
    )

    @Test
    fun summaryVsDetailed_preservesTotalsAndFilters() {
        val holdings = sampleHoldings()

        val (sumTotals, sumRows) = PortfolioCalculator.compute(
            holdings = holdings,
            isSummaryMode = true,
            serverPortfolioXirr = 15.25,
        )
        val (detTotals, detRows) = PortfolioCalculator.compute(
            holdings = holdings,
            isSummaryMode = false,
            serverPortfolioXirr = 15.25,
        )

        assertEquals(2, sumRows.size) // Infosys aggregated + PPFAS
        assertEquals(3, detRows.size)
        assertEquals(sumTotals.currentValue, detTotals.currentValue, 0.001)
        assertEquals(30000.0, sumTotals.currentValue, 0.001)
        assertEquals(26500.0, sumTotals.totalInvested, 0.001)
        assertEquals(3500.0, sumTotals.totalPnl, 0.001)
        assertEquals(13.21, sumTotals.totalPnlPct, 0.01)
        // Day gain: (1600-1550)*(10+5) = 750.0; PPFAS prevClose=0 -> 0
        assertEquals(750.0, sumTotals.dayGain, 0.001)
        assertEquals("+15.25%", PortfolioCalculator.formatXirr(sumTotals.xirr))

        // Filter by Member + Asset Class
        val (hrkMfTotals, hrkMfRows) = PortfolioCalculator.compute(
            holdings = holdings,
            assetClassFilter = "Mutual Funds",
            memberFilter = "HRK",
            isSummaryMode = true,
        )
        assertEquals(1, hrkMfRows.size)
        assertEquals(6000.0, hrkMfTotals.currentValue, 0.001)
        assertNull(hrkMfRows.first().xirr)
        assertEquals("--", PortfolioCalculator.formatXirr(hrkMfRows.first().xirr))
    }

    @Test
    fun zeroCost_edgeCaseDoesNotDivideByZero() {
        val zeroCost = listOf(
            PortfolioHoldingEntity(
                dbName = "db",
                symbol = "BONUS",
                accountId = 1L,
                accountName = "HRK (Z)",
                accountType = "Investment (Equity)",
                member = "HRK",
                security = "Bonus Share",
                shortName = "BONUS",
                classification = "Equity",
                shares = 10.0,
                avgPrice = 0.0,
                totalCost = 0.0,
                cmp = 100.0,
                prevClose = 95.0,
                marketValue = 1000.0,
                xirr = null,
            ),
        )
        val (totals, _) = PortfolioCalculator.compute(zeroCost)
        assertEquals(0.0, totals.totalPnlPct, 0.001)
        assertEquals(50.0, totals.dayGain, 0.001)
    }

    @Test
    fun allocationSlices_useHoldingsOnlyAndSumTo100Percent() {
        val holdings = sampleHoldings()
        val slices = PortfolioCalculator.computeAllocationSlices(holdings)

        assertEquals(listOf("Equity", "Mutual Funds"), slices.map { it.groupKey })
        assertEquals(24000.0, slices[0].amount, 0.001)
        assertEquals(6000.0, slices[1].amount, 0.001)
        assertEquals(80.0, slices[0].percentage, 0.01)
        assertEquals(20.0, slices[1].percentage, 0.01)
        assertEquals(100.0, slices.sumOf { it.percentage }, 0.05)

        val hrkSlices = PortfolioCalculator.computeAllocationSlices(holdings, memberFilter = "HRK")
        assertEquals(16000.0, hrkSlices.first { it.groupKey == "Equity" }.amount, 0.001)
        assertEquals(6000.0, hrkSlices.first { it.groupKey == "Mutual Funds" }.amount, 0.001)
        assertEquals(100.0, hrkSlices.sumOf { it.percentage }, 0.05)
    }

    @Test
    fun memberChips_andAssetGroups_matchFilteredTotals() {
        val holdings = sampleHoldings()
        val chips = PortfolioCalculator.computeMemberChips(holdings)

        assertEquals(2, chips.size)
        assertEquals("HRK", chips[0].memberId)
        assertEquals(22000.0, chips[0].marketValue, 0.001)
        assertEquals("AHK", chips[1].memberId)
        assertEquals(8000.0, chips[1].marketValue, 0.001)

        chips.forEach { chip ->
            val (totals, _) = PortfolioCalculator.compute(holdings, memberFilter = chip.memberId)
            assertEquals(chip.marketValue, totals.currentValue, 0.001)
        }

        val (_, rows) = PortfolioCalculator.compute(holdings, isSummaryMode = false)
        val groups = PortfolioCalculator.computeAssetGroups(rows)
        assertEquals(2, groups.size)
        assertEquals("Equity", groups[0].groupKey)
        assertEquals(2, groups[0].holdings.size)
        assertEquals(24000.0, groups[0].totalMarketValue, 0.001)
        assertEquals(80.0, groups[0].sharePct, 0.01)
    }

    @Test
    fun indianInrFormatting_formatsLakhsCroresAndGrouping() {
        assertEquals("₹15,24,500.00", PortfolioCalculator.formatIndianInr(1524500.0, withDecimals = true))
        assertEquals("₹15,24,500", PortfolioCalculator.formatIndianInr(1524500.0, withDecimals = false))
        assertEquals("-₹50,000.00", PortfolioCalculator.formatIndianInr(-50000.0, withDecimals = true))
        assertEquals("+₹12,345", PortfolioCalculator.formatIndianInr(12345.0, withDecimals = false, showSign = true))

        assertEquals("₹1.52Cr", PortfolioCalculator.formatCompactInr(1_52_00_000.0, decimals = 2))
        assertEquals("₹15.2L", PortfolioCalculator.formatCompactInr(15_20_000.0, decimals = 1))
        assertEquals("+₹45.5K", PortfolioCalculator.formatCompactInr(45_500.0, showSign = true))
        assertEquals("₹850", PortfolioCalculator.formatCompactInr(850.0))
    }
}
