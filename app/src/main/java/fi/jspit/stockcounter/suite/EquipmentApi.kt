package fi.jspit.stockcounter.suite

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** An item to count, from Equipment Checkout. [codes] identify it when scanned: its label's address and asset tag. */
data class RemoteItem(
    val id: String,
    val assetTag: String,
    val name: String,
    val location: String,
    val onLoan: Boolean,
    val missing: Boolean,
    val codes: List<String>,
)

/** The result of a count, as sent to Equipment Checkout. */
data class CountPayload(
    val countedAt: String,
    val location: String,
    val found: List<String>,
    val missing: List<String>,
    val onLoan: List<String>,
    val unknown: List<String>,
)

/** A count recorded in Equipment Checkout: its ID and the address of its page. */
data class SentCount(val id: String, val url: String, val markedMissing: Int)

/** The inventory endpoints of Equipment Checkout's API (/api/v1/inventory). */
class EquipmentApi(private val transport: HttpTransport) {
    /** All items to count, page by page, optionally of one location. */
    fun items(base: String, token: String, location: String): List<RemoteItem> {
        val out = mutableListOf<RemoteItem>()
        var cursor: String? = null
        var pages = 0
        do {
            val query = StringBuilder("limit=500")
            if (location.isNotBlank()) query.append("&location=").append(encode(location.trim()))
            val position = cursor
            if (position != null) query.append("&cursor=").append(encode(position))
            val json = transport.send(HttpRequest("GET", "$base/api/v1/inventory/items?$query", headers(token))).json()
            val items = json.optJSONArray("items") ?: throw SuiteException.BadAnswer()
            for (i in 0 until items.length()) out += item(items.getJSONObject(i))
            cursor = json.text("nextCursor").ifEmpty { null }
            pages++
            if (pages > MAX_PAGES) throw SuiteException.BadAnswer()
        } while (cursor != null)
        return out
    }

    /** Records a count. The same [idempotencyKey] records it once, however many times it is sent. */
    fun send(base: String, token: String, count: CountPayload, idempotencyKey: String): SentCount {
        val body = JSONObject()
            .put("countedAt", count.countedAt)
            .put("location", count.location)
            .put("app", APP_ID)
            .put("found", JSONArray(count.found))
            .put("missing", JSONArray(count.missing))
            .put("onLoan", JSONArray(count.onLoan))
            .put("unknown", JSONArray(count.unknown))
        val headers = headers(token) + mapOf("Content-Type" to "application/json", "Idempotency-Key" to idempotencyKey)
        val json = transport.send(HttpRequest("POST", "$base/api/v1/inventory/counts", headers, body.toString())).json()
        val id = json.text("id")
        if (id.isEmpty()) throw SuiteException.BadAnswer()
        return SentCount(id, json.text("url"), json.optJSONObject("totals")?.optInt("markedMissing") ?: 0)
    }

    private fun headers(token: String) = mapOf(
        "Authorization" to "Bearer $token",
        "Accept" to "application/json",
        "Accept-Language" to Locale.getDefault().toLanguageTag(),
    )

    private fun item(json: JSONObject): RemoteItem {
        val id = json.text("id")
        if (id.isEmpty()) throw SuiteException.BadAnswer()
        val assetTag = json.text("assetTag")
        val array = json.optJSONArray("codes")
        val codes = (0 until (array?.length() ?: 0)).map { array!!.optString(it) } + assetTag
        return RemoteItem(
            id = id,
            assetTag = assetTag,
            name = json.text("name"),
            location = json.text("location"),
            onLoan = json.optBoolean("onLoan"),
            missing = json.optBoolean("missing"),
            codes = codes.filter { it.isNotBlank() }.distinct(),
        )
    }

    companion object {
        /** The app's id in the suite, sent with each count. */
        const val APP_ID = "stock-counter"

        /** Equipment Checkout's limits for unknown codes: how many, and how long each. */
        const val MAX_UNKNOWN = 1000
        const val MAX_UNKNOWN_LENGTH = 500
        private const val MAX_PAGES = 200
    }
}

/** Finds the item a scanned code names. */
class EquipmentIndex(items: Collection<Pair<String, List<String>>>) {
    private val byCode = HashMap<String, String>()
    private val ids = HashSet<String>()

    init {
        for ((id, codes) in items) {
            ids += id
            for (code in codes) if (code.isNotBlank()) byCode.putIfAbsent(key(code), id)
        }
    }

    /**
     * The ID of the item with the code: one of its codes (the asset tag without regard to case), or an address that
     * ends in /equipment/{id}, so that labels printed under another address of the register match too. Null when no
     * item has it.
     */
    fun find(code: String): String? {
        val trimmed = code.trim()
        if (trimmed.isEmpty()) return null
        byCode[key(trimmed)]?.let { return it }
        val path = trimmed.substringBefore('?').substringBefore('#').trimEnd('/')
        val id = ITEM_PATH.find(path)?.groupValues?.get(1)?.lowercase(Locale.ROOT) ?: return null
        return id.takeIf { it in ids }
    }

    private fun key(code: String) = code.trim().lowercase(Locale.ROOT)

    private companion object {
        val ITEM_PATH = Regex("/equipment/([0-9a-fA-F-]{36})$")
    }
}
