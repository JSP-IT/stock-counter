package fi.jspit.stockcounter.model

import org.junit.Assert.assertEquals
import org.junit.Test

class QuantityTest {
    private fun ok(text: String, decimalComma: Boolean = true): Long =
        (Quantity.parse(text, decimalComma) as Quantity.ParseResult.Ok).quantity.milli

    @Test
    fun `whole numbers and decimals with either separator`() {
        assertEquals(12_000, ok("12"))
        assertEquals(12_500, ok("12,5"))
        assertEquals(12_500, ok("12.5"))
        assertEquals(250, ok("0,25"))
        assertEquals(1_234, ok("1,234", decimalComma = true))
        assertEquals(-3_000, ok("-3"))
        assertEquals(3_000, ok("+3"))
    }

    @Test
    fun `grouping with spaces, points and commas`() {
        assertEquals(1_250_500, ok("1 250,50"))
        assertEquals(1_250_500, ok("1.250,50"))
        assertEquals(1_250_500, ok("1,250.50"))
        assertEquals(1_250_000, ok("1,250", decimalComma = false))
        assertEquals(1_250_000, ok("1.250", decimalComma = true))
        assertEquals(1_250_300_000, ok("1.250.300"))
        assertEquals(1_250_000, ok("1\u00A0250"))
        assertEquals(1_250_000, ok("1'250"))
    }

    @Test
    fun `invalid input is reported`() {
        assertEquals(Quantity.ParseResult.Empty, Quantity.parse("  "))
        assertEquals(Quantity.ParseResult.Invalid, Quantity.parse("abc"))
        assertEquals(Quantity.ParseResult.Invalid, Quantity.parse("1,2,3"))
        assertEquals(Quantity.ParseResult.Invalid, Quantity.parse("1.2.3,4.5"))
        assertEquals(Quantity.ParseResult.Invalid, Quantity.parse("12,"))
        assertEquals(Quantity.ParseResult.Invalid, Quantity.parse("-"))
        assertEquals(Quantity.ParseResult.Invalid, Quantity.parse("1e5"))
        assertEquals(Quantity.ParseResult.TooManyDecimals, Quantity.parse("0,0001"))
        assertEquals(Quantity.ParseResult.TooLarge, Quantity.parse("1000000001"))
        assertEquals(Quantity.ParseResult.TooLarge, Quantity.parse("99999999999999999999999"))
    }

    @Test
    fun `formatting drops trailing zeros and uses the given separator`() {
        assertEquals("12", Quantity(12_000).format())
        assertEquals("12,5", Quantity(12_500).format(','))
        assertEquals("0.125", Quantity(125).format())
        assertEquals("-3", Quantity(-3_000).format())
        assertEquals("+2", Quantity(2_000).formatSigned())
        assertEquals("-0,5", Quantity(-500).formatSigned(','))
        assertEquals("0", Quantity.ZERO.formatSigned())
    }

    @Test
    fun `arithmetic is exact`() {
        var total = Quantity.ZERO
        repeat(10) { total += Quantity(100) }
        assertEquals(Quantity.ONE, total)
        assertEquals(Quantity(-500), Quantity(1_000) - Quantity(1_500))
    }
}
