package com.hrk.myfinance.domain

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Exact monetary helpers using BigDecimal / paise (Long) to avoid IEEE-754 drift
 * in split-group sums, transfer contra-legs, and effectiveBalance deltas.
 */
object MoneyMath {
    private val HUNDRED = BigDecimal(100)

    fun toPaise(amount: Double): Long =
        BigDecimal.valueOf(amount)
            .multiply(HUNDRED)
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()

    fun toPaise(raw: String): Long? {
        val cleaned = raw.trim().replace(",", "")
        if (cleaned.isEmpty()) return null
        return runCatching {
            BigDecimal(cleaned)
                .multiply(HUNDRED)
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        }.getOrNull()
    }

    fun fromPaise(paise: Long): Double =
        BigDecimal.valueOf(paise, 2).toDouble()

    fun addAmounts(a: Double, b: Double): Double =
        fromPaise(toPaise(a) + toPaise(b))

    fun sumAmounts(values: Iterable<Double>): Double {
        var total = 0L
        for (v in values) {
            total += toPaise(v)
        }
        return fromPaise(total)
    }

    fun round2(amount: Double): Double = fromPaise(toPaise(amount))
}
