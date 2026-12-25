package com.hrk.myfinance

import com.hrk.myfinance.domain.SplitLineInput
import com.hrk.myfinance.domain.SplitMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitMathTest {

    @Test
    fun extractSplitInfo_parsesGroupAndLineMemo() {
        val info = SplitMath.extractSplitInfo("[S-KQWHMB|Blinkit Order] Milk & Bread")
        assertNotNull(info)
        assertEquals("KQWHMB", info!!.splitId)
        assertEquals("Blinkit Order", info.groupMemo)
        assertEquals("Milk & Bread", info.lineMemo)

        assertNull(SplitMath.extractSplitInfo("Regular memo"))
    }

    @Test
    fun discountCategory_negatesPositiveAmount_whileNonDiscountCreditPreservesNegativeEffective() {
        assertTrue(SplitMath.isDiscountCategory("Promotional Discount"))
        assertTrue(SplitMath.isDiscountCategory("Cashback Earned"))
        assertFalse(SplitMath.isDiscountCategory("Groceries"))

        // Positive entry in a Discount category -> -1000 paise (-10.00)
        assertEquals(-1000L, SplitMath.getSplitEffectivePaise("10.00", "Discount"))

        // Non-discount credit on a Payment split (e.g. [S-KQWHMB] row 2456 +0.02):
        // User enters -0.02 -> effective is -2 paise -> signed DB amount for Payment split is +0.02
        val effPaise = SplitMath.getSplitEffectivePaise("-0.02", "Groceries")
        assertEquals(-2L, effPaise)
        assertEquals(0.02, SplitMath.toSignedDbAmount(effPaise, isDeposit = false), 0.0001)
    }

    @Test
    fun computeSplitTotals_usesExactPaiseWithoutFloatDrift() {
        val lines = listOf(
            SplitLineInput(amountText = "100.10", category = "Groceries"),
            SplitLineInput(amountText = "50.25", category = "Household"),
            SplitLineInput(amountText = "10.00", category = "Cashback"),
            SplitLineInput(amountText = "-0.02", category = "Rounding"),
        )
        val totals = SplitMath.computeSplitTotals(lines)
        assertEquals(15035L, totals.grossPaise)
        assertEquals(-1002L, totals.adjustmentPaise)
        assertEquals(14033L, totals.netPaise)
        assertEquals(140.33, totals.net, 0.0001)
    }
}
