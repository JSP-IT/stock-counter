package fi.jspit.stockcounter.model

/** Matching scanned codes to the barcodes of a product list. */
object Barcodes {
    const val MAX_LENGTH = 100

    /** Splits a barcode cell into codes. Several codes are separated by "|", spaces or commas. */
    fun split(text: String): List<String> =
        text.split('|', ' ', ',', '\n', '\t').map { clean(it) }.filter { it.isNotEmpty() }.distinct()

    /** Removes control characters and surrounding spaces. */
    fun clean(code: String): String = code.filterNot { it.isISOControl() }.trim()

    /**
     * The forms under which a code may appear in a product list. The same product can be printed or listed as
     * UPC-A (12 digits) or as EAN-13 with a leading zero, and GS1 codes (GS1-128, GS1 DataMatrix, DataBar) carry
     * the product number as a 14-digit GTIN in application identifier 01. All of them match each other.
     */
    fun variants(code: String): Set<String> {
        val c = clean(code)
        if (c.isEmpty()) return emptySet()
        val result = linkedSetOf(c)
        gtinOf(c)?.let { gtin -> result += digitVariants(gtin) }
        if (c.all { it in '0'..'9' }) result += digitVariants(c)
        return result
    }

    private fun digitVariants(digits: String): Set<String> {
        if (digits.length !in 8..14) return setOf(digits)
        val core = digits.trimStart('0')
        // GTIN-8, UPC-A, EAN-13 and GTIN-14 of the same number differ only by leading zeros.
        return (maxOf(core.length, 8)..14).map { core.padStart(it, '0') }.toSet()
    }

    /** The GTIN in a GS1 element string: "(01)06414893400017(17)..." or the raw form "0106414893400017...". */
    private fun gtinOf(code: String): String? {
        val text = code.removePrefix("]C1").removePrefix("]d2").removePrefix("]e0").removePrefix(GS)
        if (text.startsWith("(01)") && text.length >= 18) {
            return text.substring(4, 18).takeIf { s -> s.all { it in '0'..'9' } }
        }
        if (text.startsWith("01") && text.length >= 16 && text.length > 14) {
            return text.substring(2, 16).takeIf { s -> s.all { it in '0'..'9' } }
        }
        return null
    }

    private const val GS = "\u001D"
}

/** Finds the products that carry a scanned code. Built once per list of items. */
class BarcodeIndex(items: List<Item>) {
    private val byCode: Map<String, List<Item>> = buildMap<String, MutableList<Item>> {
        for (item in items) {
            val codes = item.barcodes.flatMap { Barcodes.variants(it) } + listOfNotNull(item.sku.takeIf { it.isNotBlank() }?.trim())
            for (code in codes.toSet()) getOrPut(code.lowercase()) { mutableListOf() }.add(item)
        }
    }

    /** The items whose barcode (or SKU) matches [code], in list order. */
    fun find(code: String): List<Item> =
        Barcodes.variants(code).flatMap { byCode[it.lowercase()].orEmpty() }.distinctBy { it.id }
}

/**
 * Turns the stream of codes seen by the camera into scans. A code held in front of the camera is seen in many
 * frames, but counts once; it counts again when a different code was scanned in between, or after it has been out
 * of sight for [gapMillis].
 */
class ScanDebouncer(private val gapMillis: Long = 1200) {
    private var lastCode: String? = null
    private var lastSeen = Long.MIN_VALUE

    /** Called for every frame with the code it contains; returns true when this sighting is a new scan. */
    fun accept(code: String, now: Long): Boolean {
        val isNew = code != lastCode || now - lastSeen > gapMillis
        lastCode = code
        lastSeen = now
        return isNew
    }

    fun reset() {
        lastCode = null
        lastSeen = Long.MIN_VALUE
    }
}
