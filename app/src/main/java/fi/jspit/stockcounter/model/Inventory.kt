package fi.jspit.stockcounter.model

import java.math.BigDecimal
import java.math.RoundingMode

/** One counting session, such as "Year-end count 2026" or "Back store, March". */
data class Session(
    val id: Long,
    val name: String,
    val note: String,
    val createdAt: Long,
    val updatedAt: Long,
    /** When the count was marked complete; null while counting is still going on. */
    val completedAt: Long?,
    /** A random id that tells this count from the counts of other phones in exported files; null until one is made. */
    val exportId: String? = null,
) {
    val isComplete get() = completedAt != null
}

/** One product in one location of a session: what the books say ([expected]) and what was found ([counted]). */
data class Item(
    val id: Long,
    val sessionId: Long,
    val sku: String,
    /** Barcodes of the product, possibly several (for example the EAN of a single item and of a carton). */
    val barcodes: List<String>,
    val name: String,
    val location: String,
    val unit: String,
    /** The quantity in the product list; null for products added during the count. */
    val expected: Quantity?,
    /** The counted quantity; null until the product is counted. */
    val counted: Quantity?,
    /** Unit cost in cents, when the product list has one. Used for the value of differences. */
    val unitCostCents: Long?,
    val note: String,
    val addedDuringCount: Boolean,
    val countedAt: Long?,
) {
    val status: ItemStatus get() = statusOf(expected, counted)

    /** Counted minus expected; null while not counted. A product not in the list counts as expected zero. */
    val difference: Quantity? get() = counted?.let { it - (expected ?: Quantity.ZERO) }

    /** The title shown in lists: the name, or the SKU or barcode when there is no name. */
    val title: String get() = name.ifBlank { sku.ifBlank { barcodes.firstOrNull().orEmpty() } }
}

enum class ItemStatus {
    /** Not counted yet. */
    NOT_COUNTED,

    /** Counted and the same as expected. */
    MATCH,

    /** More was found than expected. */
    OVER,

    /** Less was found than expected. */
    SHORT,

    /** Found and counted, but not in the product list. */
    UNEXPECTED,
    ;

    val isDiscrepancy get() = this == OVER || this == SHORT || this == UNEXPECTED
}

fun statusOf(expected: Quantity?, counted: Quantity?): ItemStatus = when {
    counted == null -> ItemStatus.NOT_COUNTED
    expected == null -> ItemStatus.UNEXPECTED
    counted == expected -> ItemStatus.MATCH
    counted > expected -> ItemStatus.OVER
    else -> ItemStatus.SHORT
}

/** Rules for the arithmetic of counting, kept in one place so that the UI, the summary and the report agree. */
object Counting {
    /** Adds [delta] to a count; a count never goes below zero. Not counted plus something starts from zero. */
    fun add(counted: Quantity?, delta: Quantity): Quantity {
        val result = (counted ?: Quantity.ZERO) + delta
        return when {
            result.isNegative -> Quantity.ZERO
            result > Quantity.MAX -> Quantity.MAX
            else -> result
        }
    }

    /** The value of a quantity at a unit cost, in cents, rounded half up. */
    fun valueCents(quantity: Quantity, unitCostCents: Long): Long =
        BigDecimal.valueOf(quantity.milli).multiply(BigDecimal.valueOf(unitCostCents))
            .divide(BigDecimal.valueOf(1000), 0, RoundingMode.HALF_UP).longValueExact()

    /**
     * The difference used in summaries and reports. When [uncountedAsZero] is set, products that were not counted
     * are taken as counted zero, so a product that was not found shows as missing instead of not counted.
     */
    fun effectiveCounted(item: Item, uncountedAsZero: Boolean): Quantity? =
        item.counted ?: if (uncountedAsZero && item.expected != null) Quantity.ZERO else null
}

/**
 * The products whose count differs from the list, in location and name order. When [uncountedAsZero] is set, products
 * that were not counted are taken as missing.
 */
fun differencesOf(items: List<Item>, uncountedAsZero: Boolean = false): List<Item> = items
    .filter { statusOf(it.expected, Counting.effectiveCounted(it, uncountedAsZero)).isDiscrepancy }
    .sortedWith(compareBy({ it.location.lowercase() }, { it.title.lowercase() }))

/** The figures of a count: how far it is and what differs. */
data class Summary(
    val items: Int,
    val counted: Int,
    val notCounted: Int,
    val matches: Int,
    val over: Int,
    val short: Int,
    val unexpected: Int,
    /** Present only when at least one product has a unit cost. */
    val value: ValueSummary?,
    val locations: List<LocationSummary>,
) {
    val discrepancies get() = over + short + unexpected

    /** Counted share of all products, 0–100. */
    val progressPercent: Int get() = if (items == 0) 0 else (counted * 100L / items).toInt()

    companion object {
        fun of(items: List<Item>, uncountedAsZero: Boolean = false): Summary {
            val statuses = items.map { item -> statusOf(item.expected, Counting.effectiveCounted(item, uncountedAsZero)) }
            val withCost = items.filter { it.unitCostCents != null }
            val value = if (withCost.isEmpty()) null else {
                var expected = 0L
                var counted = 0L
                var over = 0L
                var short = 0L
                for (item in withCost) {
                    val cost = item.unitCostCents!!
                    item.expected?.let { expected += Counting.valueCents(it, cost) }
                    val c = Counting.effectiveCounted(item, uncountedAsZero) ?: continue
                    counted += Counting.valueCents(c, cost)
                    val diff = Counting.valueCents(c - (item.expected ?: Quantity.ZERO), cost)
                    if (diff > 0) over += diff else short += diff
                }
                ValueSummary(expectedCents = expected, countedCents = counted, overCents = over, shortCents = short)
            }
            val locations = items.indices.groupBy { items[it].location }.map { (location, indices) ->
                LocationSummary(
                    location = location,
                    items = indices.size,
                    counted = indices.count { statuses[it] != ItemStatus.NOT_COUNTED },
                    discrepancies = indices.count { statuses[it].isDiscrepancy },
                )
            }.sortedBy { it.location.lowercase() }
            return Summary(
                items = items.size,
                counted = statuses.count { it != ItemStatus.NOT_COUNTED },
                notCounted = statuses.count { it == ItemStatus.NOT_COUNTED },
                matches = statuses.count { it == ItemStatus.MATCH },
                over = statuses.count { it == ItemStatus.OVER },
                short = statuses.count { it == ItemStatus.SHORT },
                unexpected = statuses.count { it == ItemStatus.UNEXPECTED },
                value = value,
                locations = locations,
            )
        }
    }
}

/** Values in cents. [shortCents] is zero or negative. Only counted products contribute to the counted value. */
data class ValueSummary(val expectedCents: Long, val countedCents: Long, val overCents: Long, val shortCents: Long) {
    val netDifferenceCents get() = overCents + shortCents
}

data class LocationSummary(val location: String, val items: Int, val counted: Int, val discrepancies: Int)
