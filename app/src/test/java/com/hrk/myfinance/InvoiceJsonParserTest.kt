package com.hrk.myfinance

import com.hrk.myfinance.data.local.entity.CategoryEntity
import com.hrk.myfinance.domain.InvoiceJsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InvoiceJsonParserTest {

    @Test
    fun parseGenericInvoiceJson_mapsSellerMemoDateQtyFeeAndTotal() {
        val json = """
            {
              "source_file": "blinkit.pdf",
              "total_invoices": 1,
              "invoices": [
                {
                  "seller_name": "Blinkit Commerce",
                  "invoice_number": "INV-2026-8841",
                  "invoice_date": "27/12/2026",
                  "line_items": [
                    { "description": "Organic Milk 1L", "qty": 2, "total": 140.00, "category": "groceries" },
                    { "description": "Coupon Discount", "qty": 1, "total": 15.00, "category": "Discount" }
                  ],
                  "fee": 9.50,
                  "grand_total": 134.50
                }
              ]
            }
        """.trimIndent()

        val categories = listOf(
            CategoryEntity("db", 1L, "Groceries", "Expense"),
            CategoryEntity("db", 2L, "Discount", "Expense"),
        )

        val result = InvoiceJsonParser.parse(json, categories = categories, defaultTag = "Home")
        assertTrue(result.isSuccess)
        val parsed = result.getOrThrow()

        assertEquals("2026-12-27", parsed.date)
        assertEquals("Blinkit Commerce", parsed.payee)
        assertEquals("Blinkit Commerce / INV-2026-8841", parsed.memo)
        assertEquals(13450L, parsed.totalPaise)
        assertEquals(3, parsed.splitLines.size)

        assertEquals("Groceries", parsed.splitLines[0].category)
        assertEquals("140.00", parsed.splitLines[0].amountText)
        assertEquals("Organic Milk 1L /Qty. 2", parsed.splitLines[0].memo)
        assertEquals("Home", parsed.splitLines[0].tag)

        assertEquals("Discount", parsed.splitLines[1].category)
        assertEquals("-15.00", parsed.splitLines[1].amountText)

        assertEquals("Handling / Platform Fee", parsed.splitLines[2].memo)
        assertEquals("9.50", parsed.splitLines[2].amountText)
    }
}
