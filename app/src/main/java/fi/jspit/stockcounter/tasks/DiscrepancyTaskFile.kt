package fi.jspit.stockcounter.tasks

import fi.jspit.stockcounter.model.Item
import fi.jspit.stockcounter.model.Quantity
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * The file of follow-up tasks: chosen differences of a completed count, for importing into Business Checklists. The
 * format is defined in docs/discrepancy-tasks.md of business-checklists; samples/stock-counter-discrepancy-tasks.json
 * is its example. The file has only what a task needs: no costs, notes or times of single products, and nothing of the
 * products that were not chosen. The app saves it where the user chooses and sends it nowhere.
 */
object DiscrepancyTaskFile {
    const val FORMAT = "stock-counter-discrepancy-tasks"
    const val FORMAT_VERSION = 1
    const val MIME_TYPE = "application/json"

    /** The most tasks in one file. */
    const val MAX_TASKS = 200

    /**
     * The content of the file. [exportId] is the count's own random id: with the item's id it makes a source id that
     * stays the same in every export, so that Business Checklists never makes the same task twice. An item that was
     * not counted is written as such and counts as missing.
     */
    fun content(countName: String, completedAt: Long, exportId: String, items: List<Item>): String {
        require(items.size in 1..MAX_TASKS) { "1 to $MAX_TASKS tasks" }
        val tasks = JSONArray()
        for (item in items) {
            val product = JSONObject()
            val sku = clean(item.sku, 100)
            if (sku.isNotEmpty()) product.put("sku", sku)
            // One code is enough to find the product.
            val barcode = clean(item.barcodes.firstOrNull().orEmpty(), 100)
            if (sku.isEmpty() && barcode.isNotEmpty()) product.put("barcode", barcode)
            mapOf("name" to clean(item.name, 300), "location" to clean(item.location, 100), "unit" to clean(item.unit, 20))
                .forEach { (key, value) -> if (value.isNotEmpty()) product.put(key, value) }
            val difference = (item.counted ?: Quantity.ZERO) - (item.expected ?: Quantity.ZERO)
            tasks.put(
                JSONObject()
                    .put("sourceId", "stock-counter:discrepancy:$exportId-${item.id}")
                    .put("product", product)
                    .put("expected", item.expected?.format() ?: JSONObject.NULL)
                    .put("counted", item.counted?.format() ?: JSONObject.NULL)
                    .put("difference", difference.format()),
            )
        }
        val file = JSONObject()
            .put("format", FORMAT)
            .put("formatVersion", FORMAT_VERSION)
            .put(
                "count",
                JSONObject()
                    .put("name", clean(countName, 100))
                    .put("completedAt", Instant.ofEpochMilli(completedAt).truncatedTo(ChronoUnit.SECONDS).toString()),
            )
            .put("tasks", tasks)
        // Android writes "/" as "\/", which is the same in JSON but harder to read for the user who looks at the file.
        return file.toString(2).replace("\\/", "/") + "\n"
    }

    /** One line of text without control characters, at most [max] characters. */
    private fun clean(text: String, max: Int): String =
        text.replace(Regex("[\\s\\p{Cntrl}]+"), " ").trim().take(max).let { if (it.lastOrNull()?.isHighSurrogate() == true) it.dropLast(1) else it }
}
