package fi.jspit.stockcounter.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import fi.jspit.stockcounter.AppContainer
import fi.jspit.stockcounter.csv.ProductImport
import fi.jspit.stockcounter.data.EquipmentRepository
import fi.jspit.stockcounter.data.InventoryDatabase
import fi.jspit.stockcounter.data.InventoryRepository
import fi.jspit.stockcounter.model.Quantity
import fi.jspit.stockcounter.settings.AppSettings
import fi.jspit.stockcounter.settings.ThemeMode
import fi.jspit.stockcounter.suite.CHECKOUT
import fi.jspit.stockcounter.suite.FakeTransport
import fi.jspit.stockcounter.suite.ISSUER
import fi.jspit.stockcounter.suite.RemoteItem
import fi.jspit.stockcounter.suite.SignInMethod
import fi.jspit.stockcounter.suite.SuiteConfig
import fi.jspit.stockcounter.suite.SuiteIntegration
import fi.jspit.stockcounter.suite.discovery
import fi.jspit.stockcounter.suite.json
import fi.jspit.stockcounter.suite.testSuite
import fi.jspit.stockcounter.ui.theme.StockCounterTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Renders the README screenshots into docs/screenshots, and their Finnish versions with the same data, translated,
 * into docs/screenshots/fi under the same file names. Skipped in normal test runs; run
 * `./gradlew testDebugUnitTest -Pscreenshots --tests "*ScreenshotTest*"` to render both languages.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val output = System.getProperty("stockcounter.screenshots")
    private var now = LocalDateTime.of(2026, 12, 4, 14, 30).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private lateinit var db: InventoryDatabase
    private lateinit var repository: InventoryRepository
    private lateinit var nav: NavHostController

    @Before
    fun setUp() {
        assumeTrue("Screenshots are rendered only with -Pscreenshots", output != null)
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        db = InventoryDatabase.open(context, null)
        repository = InventoryRepository(db) { now }
    }

    @After
    fun tearDown() {
        if (::db.isInitialized) db.close()
    }

    /** Saves the screen as docs/screenshots/[name].png, or as docs/screenshots/fi/[name].png for the Finnish set. */
    private fun capture(name: String, fi: Boolean = false) {
        rule.waitForIdle()
        val dir = if (fi) File(output, "fi").apply { mkdirs() } else File(output)
        captureScreenRoboImage(File(dir, "$name.png").path)
    }

    private fun show(dark: Boolean = false, suite: SuiteIntegration = testSuite(context)) {
        rule.setContent {
            nav = rememberNavController()
            StockCounterTheme(if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                StockCounterNav(AppContainer(repository, AppSettings(context), EquipmentRepository(db) { now }, suite), nav)
            }
        }
    }

    /** An equipment count from the demo register, partly scanned, with the integration set up. */
    private fun equipmentCount(fi: Boolean): SuiteIntegration = runBlocking {
        // Signed in to the example suite through a fake server.
        val transport = FakeTransport { request ->
            if (request.url.endsWith("/token")) {
                json(200, """{"access_token":"a","token_type":"Bearer","expires_in":300,"refresh_token":"r"}""")
            } else {
                json(200, discovery)
            }
        }
        val suite = testSuite(context, transport)
        suite.configure(SuiteConfig(CHECKOUT, SignInMethod.SUITE, ISSUER), null)
        val state = Regex("state=([^&]+)").find(suite.beginSignIn())!!.groupValues[1]
        suite.completeSignIn("code", state, null)
        val equipment = EquipmentRepository(db) { now }
        val location = if (fi) "Varasto" else "Storage room"
        fun item(n: Int, tag: String, name: String, nameFi: String, onLoan: Boolean = false): RemoteItem {
            val id = "00000000-0000-4000-8000-0000000000%02d".format(n)
            return RemoteItem(id, tag, if (fi) nameFi else name, location, onLoan, missing = false, codes = listOf("https://equipment.example.com/equipment/$id", tag))
        }
        val items = listOf(
            item(1, "DEMO-CA-01", "Camera body", "Kamerarunko"),
            item(2, "DEMO-CA-02", "Camera body", "Kamerarunko", onLoan = true),
            item(3, "DEMO-LS-01", "Zoom lens 24–70 mm", "Zoom-objektiivi 24–70 mm"),
            item(4, "DEMO-TR-01", "Tripod", "Kolmijalka"),
            item(5, "DEMO-TR-02", "Tripod", "Kolmijalka"),
            item(6, "DEMO-TL-01", "Laser level", "Laservaaituslaite"),
            item(7, "DEMO-TL-02", "Laser level", "Laservaaituslaite"),
            item(8, "DEMO-PR-01", "Projector", "Projektori", onLoan = true),
            item(9, "DEMO-MC-01", "Wireless microphone set", "Langaton mikrofonisarja"),
        )
        now -= HOUR
        equipment.start("https://equipment.example.com", location, items)
        now += HOUR
        listOf("DEMO-CA-01", "DEMO-LS-01", "DEMO-TR-01", "DEMO-TR-02", "DEMO-TL-01", "DEMO-MC-01", "DEMO-TL-04").forEach { equipment.scan(it) }
        suite
    }

    private fun equipment(fi: Boolean) {
        val suite = equipmentCount(fi)
        show(suite = suite)
        open("equipment")
        // The count is read from the database in the background: wait until it shows.
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("foundOf").fetchSemanticsNodes().isNotEmpty() }
        capture("08-equipment", fi)
    }

    private fun equipmentDark(fi: Boolean) {
        val suite = equipmentCount(fi)
        show(dark = true, suite = suite)
        open("equipment")
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("foundOf").fetchSemanticsNodes().isNotEmpty() }
        capture("11-equipment-dark", fi)
    }

    private fun equipmentResult(fi: Boolean) {
        val suite = equipmentCount(fi)
        show(suite = suite)
        open("equipment")
        open("equipment/result")
        capture("09-equipment-result", fi)
    }

    private fun equipmentResultDark(fi: Boolean) {
        val suite = equipmentCount(fi)
        show(dark = true, suite = suite)
        open("equipment")
        open("equipment/result")
        capture("10-equipment-result-dark", fi)
    }

    @Test fun equipment() = equipment(fi = false)

    @Test @Config(qualifiers = FI)
    fun equipmentFi() = equipment(fi = true)

    @Test @Config(qualifiers = DARK)
    fun equipmentDark() = equipmentDark(fi = false)

    @Test @Config(qualifiers = FI_DARK)
    fun equipmentDarkFi() = equipmentDark(fi = true)

    @Test fun equipmentResult() = equipmentResult(fi = false)

    @Test @Config(qualifiers = FI)
    fun equipmentResultFi() = equipmentResult(fi = true)

    @Test @Config(qualifiers = DARK)
    fun equipmentResultDark() = equipmentResultDark(fi = false)

    @Test @Config(qualifiers = FI_DARK)
    fun equipmentResultDarkFi() = equipmentResultDark(fi = true)

    private fun open(route: String) {
        rule.runOnIdle { nav.navigate(route) }
        rule.waitForIdle()
    }

    /**
     * The sample product list: samples/products-en.csv, or for the Finnish set the same twelve products from
     * samples/products-fi.csv (same names translated, units, quantities and prices; the Finnish file has more rows).
     */
    private fun sampleProducts(fi: Boolean): ByteArray {
        if (!fi) return File("../samples/products-en.csv").readBytes()
        val lines = File("../samples/products-fi.csv").readText().lines()
        val wanted = FINNISH_SKU.values.toSet()
        return (listOf(lines.first()) + lines.drop(1).filter { it.substringBefore(';') in wanted }).joinToString("\n").toByteArray()
    }

    /** The SKU of an English sample product, or of the same product in the Finnish sample list. */
    private fun sku(english: String, fi: Boolean) = if (fi) FINNISH_SKU.getValue(english) else english

    /** A count with the sample list, partly counted, with a few differences. */
    private fun sampleCount(fi: Boolean): Long = runBlocking {
        val bytes = sampleProducts(fi)
        now -= 9 * DAY
        val done = repository.createSession(if (fi) "Takahuone, marraskuu" else "Back room, November")
        repository.importProducts(done, ProductImport.parse(bytes))
        repository.itemsNow(done).forEach { repository.setCounted(it.id, it.expected) }
        repository.setComplete(done, true)
        now += 9 * DAY - HOUR

        val id = repository.createSession(sessionName(fi))
        repository.importProducts(id, ProductImport.parse(bytes))
        val items = repository.itemsNow(id)
        val counted = mapOf(
            sku("CB-1KG-D", fi) to Quantity.of(12),
            sku("CB-1KG-L", fi) to Quantity.of(7),
            sku("ESP-500", fi) to Quantity.of(20),
            sku("FLT-4", fi) to Quantity.of(17),
        )
        items.forEach { item -> counted[item.sku]?.let { repository.setCounted(item.id, it) } }
        items.drop(6).take(3).forEach { repository.setCounted(it.id, it.expected) }
        now += HOUR
        id
    }

    private fun sessionName(fi: Boolean) = if (fi) "Vuodenvaihde 2026" else "Year-end count 2026"

    private fun finnishCount(): Long = runBlocking {
        val id = repository.createSession("Vuodenvaihde 2026")
        repository.importProducts(id, ProductImport.parse(context.assets.open("sample-products.csv").use { it.readBytes() }))
        val items = repository.itemsNow(id)
        items.take(9).forEach { repository.setCounted(it.id, it.expected) }
        repository.setCounted(items[2].id, Quantity.of(18))
        repository.setCounted(items[4].id, Quantity(2_250))
        id
    }

    private fun sessions(fi: Boolean) {
        sampleCount(fi)
        show()
        rule.onNodeWithText(sessionName(fi)).assertExists()
        capture("01-sessions", fi)
    }

    private fun countList(fi: Boolean) {
        val id = sampleCount(fi)
        show()
        open("session/$id")
        capture("02-count-list", fi)
    }

    private fun countSheet(fi: Boolean) {
        val id = sampleCount(fi)
        show()
        open("session/$id")
        rule.onNodeWithText(if (fi) "Kahvipavut vaalea paahto 1 kg" else "Coffee beans light roast 1 kg").performClick()
        rule.onNodeWithTag("countSheet").assertExists()
        rule.mainClock.advanceTimeBy(1_000)
        capture("03-count-sheet", fi)
    }

    private fun scanner(fi: Boolean) {
        val id = sampleCount(fi)
        val items = runBlocking { repository.itemsNow(id) }
        val espresso = items.first { it.sku == sku("ESP-500", fi) }
        rule.setContent {
            StockCounterTheme(ThemeMode.LIGHT) {
                ScannerScreen(
                    result = ScanResult.Found(espresso.barcodes.first(), espresso.id, added = true),
                    itemsById = items.associateBy { it.id },
                    addOnScan = true,
                    canUndo = true,
                    actions = ScanActions({}, {}, { _, _ -> }, { _, _ -> }, {}, {}, {}, {}, {}),
                    camera = { _, _ -> FakeCamera() },
                )
            }
        }
        capture("04-scanner", fi)
    }

    private fun summary(fi: Boolean) {
        val id = sampleCount(fi)
        show()
        open("session/$id")
        open("session/$id/summary")
        capture("05-summary", fi)
    }

    private fun dark(fi: Boolean) {
        val id = sampleCount(fi)
        show(dark = true)
        open("session/$id")
        capture("06-dark", fi)
    }

    @Test fun sessions() = sessions(fi = false)

    @Test @Config(qualifiers = FI)
    fun sessionsFi() = sessions(fi = true)

    @Test fun countList() = countList(fi = false)

    @Test @Config(qualifiers = FI)
    fun countListFi() = countList(fi = true)

    @Test fun countSheet() = countSheet(fi = false)

    @Test @Config(qualifiers = FI)
    fun countSheetFi() = countSheet(fi = true)

    @Test fun scanner() = scanner(fi = false)

    @Test @Config(qualifiers = FI)
    fun scannerFi() = scanner(fi = true)

    @Test fun summary() = summary(fi = false)

    @Test @Config(qualifiers = FI)
    fun summaryFi() = summary(fi = true)

    @Test @Config(qualifiers = DARK)
    fun dark() = dark(fi = false)

    @Test @Config(qualifiers = FI_DARK)
    fun darkFi() = dark(fi = true)

    /** Already in Finnish, so it has no twin in docs/screenshots/fi. */
    @Test
    @Config(qualifiers = FI)
    fun finnish() {
        val id = finnishCount()
        show()
        open("session/$id")
        capture("07-finnish")
    }

    private companion object {
        const val HOUR = 3_600_000L
        const val DAY = 24 * HOUR

        /** English sample SKUs and the same products in samples/products-fi.csv. */
        val FINNISH_SKU = mapOf(
            "CB-1KG-D" to "KAH-001",
            "CB-1KG-L" to "KAH-002",
            "ESP-500" to "KAH-003",
            "FLT-4" to "KAH-004",
            "CUP-8OZ" to "KUP-001",
            "CUP-12OZ" to "KUP-002",
            "LID-8-12" to "KUP-003",
            "OAT-1L" to "MAI-001",
            "MILK-1L" to "MAI-002",
            "CRS-60" to "LEI-001",
            "SYR-VAN" to "SIR-001",
            "DET-5L" to "PUH-001",
        )
    }
}

private const val DARK = "w411dp-h891dp-night-xxhdpi"
private const val FI = "fi-w411dp-h891dp-xxhdpi"
private const val FI_DARK = "fi-w411dp-h891dp-night-xxhdpi"

/** Stands in for the camera picture: a product label with a barcode, slightly tilted. */
@androidx.compose.runtime.Composable
private fun FakeCamera() {
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF3B4A44), Color(0xFF1B2421)))),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.fillMaxWidth(0.7f).height(120.dp).rotate(-4f)
                .background(Color(0xFFF4F1E8), RoundedCornerShape(8.dp)).padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Canvas(Modifier.fillMaxSize()) {
                // Bar widths of an EAN-13 style pattern; only the look matters here.
                val pattern = "101000110100011010111101001100101110010110001010100111010110011011011001101100110100001101101100101"
                val bar = size.width / pattern.length
                pattern.forEachIndexed { i, c ->
                    if (c == '1') drawRect(Color(0xFF111111), Offset(i * bar, 0f), Size(bar + 0.5f, size.height))
                }
            }
        }
    }
}
