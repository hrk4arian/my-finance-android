package com.hrk.myfinance.domain

import com.hrk.myfinance.data.local.entity.CategoryEntity
import com.squareup.moshi.Moshi
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.abs

data class ParsedInvoiceResult(
    val date: String?,
    val payee: String?,
    val memo: String?,
    val totalPaise: Long,
    val splitLines: List<SplitLineInput>,
)

object InvoiceJsonParser {
    private val moshi = Moshi.Builder().build()
    private val anyAdapter = moshi.adapter(Any::class.java)

    fun parse(
        rawJson: String,
        categories: List<CategoryEntity> = emptyList(),
        defaultCategory: String = "",
        defaultTag: String = "",
    ): Result<ParsedInvoiceResult> {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Invoice JSON is empty."))
        }
        var root: Any? = runCatching { anyAdapter.fromJson(trimmed) }.getOrNull()
            ?: return Result.failure(IllegalArgumentException("Invalid JSON format."))

        // Unwrap stringified output/stdout if returned by a converter wrapper
        if (root is Map<*, *>) {
            val wrapped = (root["output"] as? String) ?: (root["stdout"] as? String)
            if (!wrapped.isNullOrBlank()) {
                runCatching { anyAdapter.fromJson(wrapped.trim()) }.getOrNull()?.let { root = it }
            }
        }

        if (root is Map<*, *>) {
            val errMsg = (root["detail"] ?: root["error"])?.toString()?.trim()
            if (!errMsg.isNullOrEmpty()) {
                return Result.failure(IllegalStateException(errMsg))
            }
        }

        val rawItems = mutableListOf<Map<*, *>>()
        var firstInv: Map<*, *>? = null
        var summaryTotalPaise = 0L

        when (root) {
            is List<*> -> {
                root.filterIsInstance<Map<*, *>>().forEach { rawItems.add(it) }
            }
            is Map<*, *> -> {
                val invoices = (root["invoices"] as? List<*>)?.filterIsInstance<Map<*, *>>().orEmpty()
                if (invoices.isNotEmpty()) {
                    firstInv = invoices.first()
                    invoices.forEach { inv ->
                        extractItemList(inv).forEach { rawItems.add(it) }
                        val invSummary = inv["summary"] as? Map<*, *>
                        val invTotal = toPaiseAny(invSummary?.get("grand_total") ?: inv["grand_total"] ?: inv["total"])
                        summaryTotalPaise += invTotal
                        val invFee = toPaiseAny(inv["fee"])
                        if (invFee > 0L) {
                            val hasFeeRow = extractItemList(inv).any { item ->
                                val d = (item["description"] ?: item["memo"] ?: "").toString().lowercase(Locale.ROOT)
                                d.contains("handling") || d.contains("platform fee")
                            }
                            if (!hasFeeRow) {
                                rawItems.add(
                                    mapOf(
                                        "description" to "Handling / Platform Fee",
                                        "qty" to 1,
                                        "total" to MoneyMath.fromPaise(invFee),
                                    ),
                                )
                            }
                        }
                    }
                } else {
                    extractItemList(root).forEach { rawItems.add(it) }
                    if (rawItems.isEmpty()) {
                        val nested = root["data"] as? Map<*, *>
                        if (nested != null) {
                            extractItemList(nested).forEach { rawItems.add(it) }
                        }
                    }
                }
            }
        }

        if (rawItems.isEmpty()) {
            return Result.failure(IllegalArgumentException("No split line items found in parsed invoice data."))
        }

        val mapped = rawItems.map { item ->
            val rawCat = (item["category"] ?: item["category_name"] ?: "").toString().trim()
            val matchedCat = if (rawCat.isNotEmpty()) {
                categories.firstOrNull { it.name.equals(rawCat, ignoreCase = true) }?.name ?: rawCat
            } else {
                defaultCategory
            }
            val amtPaise = toPaiseAny(item["amount"] ?: item["total"] ?: item["net_amount"] ?: item["price"])
            val signedDisplayPaise = when {
                amtPaise == 0L -> 0L
                amtPaise < 0L -> amtPaise
                SplitMath.isDiscountCategory(matchedCat) -> -abs(amtPaise)
                else -> amtPaise
            }
            val baseMemo = (
                item["memo"]
                    ?: item["description"]
                    ?: item["item_name"]
                    ?: item["name"]
                    ?: item["title"]
                    ?: ""
                ).toString().trim()
            val qtyStr = formatQty(item["qty"])
            val finalMemo = if (
                baseMemo.isNotEmpty() &&
                qtyStr != null &&
                !baseMemo.contains("/Qty.", ignoreCase = true) &&
                !baseMemo.contains("Handling / Platform Fee", ignoreCase = true)
            ) {
                "$baseMemo /Qty. $qtyStr"
            } else {
                baseMemo
            }
            val lineTag = item["tag"]?.toString()?.trim().orEmpty().ifEmpty { defaultTag }
            SplitLineInput(
                amountText = if (signedDisplayPaise != 0L) {
                    String.format(Locale.US, "%.2f", MoneyMath.fromPaise(signedDisplayPaise))
                } else {
                    ""
                },
                category = matchedCat,
                tag = lineTag,
                memo = finalMemo,
            )
        }

        val sumPaise = SplitMath.computeSplitTotals(mapped).netPaise
        val rootMap = root as? Map<*, *>
        val rootSummary = rootMap?.get("summary") as? Map<*, *>
        val metaTotalPaise = if (summaryTotalPaise > 0L) {
            summaryTotalPaise
        } else {
            toPaiseAny(rootSummary?.get("grand_total") ?: rootMap?.get("grand_total") ?: rootMap?.get("total") ?: rootMap?.get("amount"))
        }
        val finalTotalPaise = if (sumPaise > 0L) sumPaise else metaTotalPaise

        val inv = firstInv ?: rootMap
        val rawDate = rootMap?.get("date")
            ?: rootMap?.get("invoice_date")
            ?: firstInv?.get("invoice_date")
            ?: firstInv?.get("date")
        val normalizedDate = normalizeDate(rawDate?.toString())

        val sellerObj = firstInv?.get("seller") as? Map<*, *> ?: rootMap?.get("seller") as? Map<*, *>
        val sellerName = (
            inv?.get("seller_name")
                ?: sellerObj?.get("name")
                ?: ""
            ).toString().trim()
        val invoiceNo = (inv?.get("invoice_number") ?: rootMap?.get("invoice_number") ?: "").toString().trim()
        val parsedPayee = (
            rootMap?.get("payee")
                ?: rootMap?.get("merchant")
                ?: sellerName
            ).toString().trim().ifEmpty { null }

        val explicitMemo = (inv?.get("memo") ?: rootMap?.get("memo"))?.toString()?.trim().orEmpty()
        val headerMemo = explicitMemo.ifEmpty {
            listOf(sellerName, invoiceNo).filter { it.isNotEmpty() }.joinToString(" / ")
        }.ifEmpty { null }

        return Result.success(
            ParsedInvoiceResult(
                date = normalizedDate,
                payee = parsedPayee,
                memo = headerMemo,
                totalPaise = finalTotalPaise,
                splitLines = mapped,
            ),
        )
    }

    private fun extractItemList(map: Map<*, *>): List<Map<*, *>> {
        val raw = map["line_items"]
            ?: map["items"]
            ?: map["splits"]
            ?: map["lines"]
            ?: map["entries"]
        return (raw as? List<*>)?.filterIsInstance<Map<*, *>>().orEmpty()
    }

    private fun toPaiseAny(value: Any?): Long {
        if (value == null) return 0L
        return when (value) {
            is Number -> {
                BigDecimal.valueOf(value.toDouble())
                    .multiply(BigDecimal(100))
                    .setScale(0, RoundingMode.HALF_UP)
                    .toLong()
            }
            else -> {
                val cleaned = value.toString().replace(",", "").replace("₹", "").trim()
                MoneyMath.toPaise(cleaned) ?: 0L
            }
        }
    }

    private fun formatQty(qty: Any?): String? {
        if (qty == null) return null
        val d = when (qty) {
            is Number -> qty.toDouble()
            else -> qty.toString().trim().toDoubleOrNull() ?: return null
        }
        if (d <= 0.0) return null
        val asInt = d.toInt()
        return if (abs(d - asInt.toDouble()) < 1e-6) asInt.toString() else d.toString()
    }

    private fun normalizeDate(raw: String?): String? {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return null
        if (Regex("""^\d{4}-\d{2}-\d{2}$""").matches(clean)) return clean
        val formats = listOf("dd/MM/yyyy", "dd-MM-yyyy", "dd MMM yyyy", "dd-MMM-yyyy", "yyyy/MM/dd")
        for (pattern in formats) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }.parse(clean)
            }.getOrNull()
            if (parsed != null) {
                return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(parsed)
            }
        }
        return null
    }
}
