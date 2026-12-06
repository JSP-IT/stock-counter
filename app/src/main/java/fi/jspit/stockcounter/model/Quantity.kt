package fi.jspit.stockcounter.model

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * An exact quantity with at most three decimals (for example 2.5 kg), stored in thousandths so that adding and
 * comparing never suffers from floating-point rounding.
 */
@JvmInline
value class Quantity(val milli: Long) : Comparable<Quantity> {

    operator fun plus(other: Quantity) = Quantity(Math.addExact(milli, other.milli))

    operator fun minus(other: Quantity) = Quantity(Math.subtractExact(milli, other.milli))

    override fun compareTo(other: Quantity) = milli.compareTo(other.milli)

    val isNegative get() = milli < 0

    fun toBigDecimal(): BigDecimal = BigDecimal.valueOf(milli, 3).stripTrailingZeros().let {
        if (it.scale() < 0) it.setScale(0) else it
    }

    /** The quantity with the given decimal separator and no grouping, for example "1250,5". */
    fun format(decimalSeparator: Char = '.'): String =
        toBigDecimal().toPlainString().replace('.', decimalSeparator)

    /** The quantity with a sign, for differences: "+2", "-0,5", "0". */
    fun formatSigned(decimalSeparator: Char = '.'): String =
        if (milli > 0) "+" + format(decimalSeparator) else format(decimalSeparator)

    override fun toString() = format()

    companion object {
        val ZERO = Quantity(0)
        val ONE = Quantity(1000)

        /** The largest quantity accepted anywhere in the app: one billion. */
        val MAX = Quantity(1_000_000_000_000L)

        fun of(whole: Long) = Quantity(Math.multiplyExact(whole, 1000L))

        /**
         * Parses a quantity written by a person or a spreadsheet: "12", "12.5", "12,5", "1 250,50", "1,250.50",
         * "-3". Spaces (also non-breaking) and apostrophes are grouping. When only one separator appears and it is
         * followed by exactly three digits per group, it is grouping unless [decimalComma] says that a comma is the
         * decimal separator (for example in a semicolon-separated file).
         */
        fun parse(text: String, decimalComma: Boolean = true): ParseResult {
            var s = text.trim().filterNot { it == ' ' || it == NBSP || it == NARROW_NBSP || it == '\'' }
            if (s.isEmpty()) return ParseResult.Empty
            var negative = false
            if (s.startsWith('-') || s.startsWith(MINUS_SIGN)) {
                negative = true
                s = s.substring(1)
            } else if (s.startsWith('+')) {
                s = s.substring(1)
            }
            if (s.isEmpty() || s.any { !(it.isAsciiDigit() || it == ',' || it == '.') }) return ParseResult.Invalid
            val lastComma = s.lastIndexOf(',')
            val lastDot = s.lastIndexOf('.')
            val normalized = when {
                lastComma >= 0 && lastDot >= 0 -> {
                    val decimal = if (lastComma > lastDot) ',' else '.'
                    val grouping = if (decimal == ',') '.' else ','
                    if (s.count { it == decimal } > 1) return ParseResult.Invalid
                    s.replace(grouping.toString(), "").replace(decimal, '.')
                }
                lastComma >= 0 || lastDot >= 0 -> {
                    val separator = if (lastComma >= 0) ',' else '.'
                    val groups = s.split(separator)
                    val looksGrouped = groups.size >= 2 && groups.first().length in 1..3 && groups.drop(1).all { it.length == 3 }
                    val isDecimalHint = (separator == ',') == decimalComma
                    when {
                        groups.size > 2 && looksGrouped -> s.replace(separator.toString(), "")
                        groups.size > 2 -> return ParseResult.Invalid
                        looksGrouped && !isDecimalHint -> s.replace(separator.toString(), "")
                        else -> s.replace(separator, '.')
                    }
                }
                else -> s
            }
            if (normalized.startsWith('.') || normalized.endsWith('.')) return ParseResult.Invalid
            val value = runCatching { BigDecimal(normalized) }.getOrNull() ?: return ParseResult.Invalid
            if (value.stripTrailingZeros().scale() > 3) return ParseResult.TooManyDecimals
            val milli = value.setScale(3, RoundingMode.UNNECESSARY).unscaledValue()
            if (milli.bitLength() > 62 || milli.toLong() > MAX.milli) return ParseResult.TooLarge
            return ParseResult.Ok(Quantity(if (negative) -milli.toLong() else milli.toLong()))
        }

        private fun Char.isAsciiDigit() = this in '0'..'9'

        private const val NBSP = '\u00A0'
        private const val NARROW_NBSP = '\u202F'
        private const val MINUS_SIGN = '\u2212'
    }

    sealed interface ParseResult {
        data class Ok(val quantity: Quantity) : ParseResult
        data object Empty : ParseResult
        data object Invalid : ParseResult
        data object TooManyDecimals : ParseResult
        data object TooLarge : ParseResult
    }
}
