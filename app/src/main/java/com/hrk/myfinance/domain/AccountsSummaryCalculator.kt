package com.hrk.myfinance.domain

import com.hrk.myfinance.data.local.entity.AccountEntity
import com.hrk.myfinance.data.local.dao.AccountPendingDelta
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

data class AccountsNetWorthSummary(
    val totalNetWorth: Double,
    val cashTotal: Double,
    val savingsTotal: Double,
    val otherTotal: Double = 0.0,
    val breakdownText: String,
    val latestUpdatedAt: Long?,
)

object AccountsSummaryCalculator {

    fun classifyAccountGroup(acc: AccountEntity): String {
        val baseType = acc.type.split(" (").firstOrNull()?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val nameLower = acc.name.lowercase(Locale.ROOT)
        return when {
            baseType.contains("investment") || baseType.contains("mutual fund") -> "INVESTMENTS"
            Regex("""\blic\b|policy|insurance|ppf|nps""").containsMatchIn(nameLower) || baseType == "asset" -> "ASSETS & INSURANCE"
            baseType == "checking" || baseType == "cash" -> "CASH & CHECKING"
            baseType == "savings" -> "SAVINGS"
            baseType == "credit card" -> "CREDIT CARDS"
            baseType == "loan" -> "LOANS & DEBT"
            else -> "OTHER"
        }
    }

    fun computeNetWorthSummary(
        accounts: List<AccountEntity>,
        pendingDeltas: Map<Long, AccountPendingDelta>,
        privacyMasked: Boolean = false,
    ): AccountsNetWorthSummary {
        var totalPaise = 0L
        var cashPaise = 0L
        var savingsPaise = 0L
        var otherPaise = 0L
        var latestUpdatedAt: Long? = null

        accounts.forEach { acc ->
            val delta = pendingDeltas[acc.id]?.netDelta ?: 0.0
            val effPaise = MoneyMath.toPaise(acc.balance) + MoneyMath.toPaise(delta)
            totalPaise += effPaise
            when (classifyAccountGroup(acc)) {
                "CASH & CHECKING" -> cashPaise += effPaise
                "SAVINGS" -> savingsPaise += effPaise
                else -> otherPaise += effPaise
            }
            if (latestUpdatedAt == null || acc.updatedAt > latestUpdatedAt) {
                latestUpdatedAt = acc.updatedAt
            }
        }

        val parts = buildList {
            if (cashPaise != 0L || accounts.any { classifyAccountGroup(it) == "CASH & CHECKING" }) {
                val amt = if (privacyMasked) "₹••••" else formatInr(MoneyMath.fromPaise(cashPaise))
                add("$amt Cash")
            }
            if (savingsPaise != 0L || accounts.any { classifyAccountGroup(it) == "SAVINGS" }) {
                val amt = if (privacyMasked) "₹••••" else formatInr(MoneyMath.fromPaise(savingsPaise))
                add("$amt Savings")
            }
            if (otherPaise != 0L) {
                val amt = if (privacyMasked) "₹••••" else formatInr(MoneyMath.fromPaise(otherPaise))
                add("$amt Other")
            }
        }

        return AccountsNetWorthSummary(
            totalNetWorth = MoneyMath.fromPaise(totalPaise),
            cashTotal = MoneyMath.fromPaise(cashPaise),
            savingsTotal = MoneyMath.fromPaise(savingsPaise),
            otherTotal = MoneyMath.fromPaise(otherPaise),
            breakdownText = if (parts.isEmpty()) "No accounts" else parts.joinToString(" • "),
            latestUpdatedAt = latestUpdatedAt,
        )
    }

    fun deriveMonogram(accountName: String): String {
        val clean = accountName.trim()
        if (clean.isEmpty()) return "AC"
        val upper = clean.uppercase(Locale.ROOT)
        return when {
            upper.contains("BANK OF BARODA") || Regex("""\bBOB\b""").containsMatchIn(upper) -> "BOB"
            upper.contains("HDFC") -> "HDFC"
            upper.contains("ICICI") -> "ICICI"
            upper.contains("KOTAK") -> "KOTAK"
            Regex("""\bSBI\b""").containsMatchIn(upper) || upper.contains("STATE BANK") -> "SBI"
            upper.contains("AXIS") -> "AXIS"
            upper.contains("AMAZON PAY") -> "AP"
            upper.contains("CASH") -> "CA"
            else -> {
                val words = clean.split(Regex("""[\s\-_()]+""")).filter { it.isNotBlank() }
                when {
                    words.size >= 2 -> "${words[0].first().uppercaseChar()}${words[1].first().uppercaseChar()}"
                    words.size == 1 -> words[0].take(2).uppercase(Locale.ROOT)
                    else -> "AC"
                }
            }
        }
    }

    fun formatRelativeFreshness(updatedAtMs: Long?, nowMs: Long = System.currentTimeMillis()): String {
        if (updatedAtMs == null || updatedAtMs <= 0L) return "not synced"
        val diffSec = ((nowMs - updatedAtMs) / 1000L).coerceAtLeast(0L)
        return when {
            diffSec < 60L -> "updated just now"
            diffSec < 3600L -> "updated ${diffSec / 60L}m ago"
            diffSec < 86400L -> "updated ${diffSec / 3600L}h ago"
            else -> "updated ${diffSec / 86400L}d ago"
        }
    }

    fun formatInr(amount: Double, symbol: String = "₹"): String {
        val fmt = NumberFormat.getNumberInstance(Locale.Builder().setLanguage("en").setRegion("IN").build()).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
        val prefix = if (amount < -0.005) "-" else ""
        return "$prefix$symbol${fmt.format(abs(amount))}"
    }
}
