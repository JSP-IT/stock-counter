package fi.jspit.stockcounter.ui

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fi.jspit.stockcounter.AppContainer
import fi.jspit.stockcounter.R
import fi.jspit.stockcounter.csv.ProductImport
import fi.jspit.stockcounter.data.EquipmentRepository
import fi.jspit.stockcounter.data.InventoryDatabase
import fi.jspit.stockcounter.data.InventoryRepository
import fi.jspit.stockcounter.model.ItemStatus
import fi.jspit.stockcounter.model.Quantity
import fi.jspit.stockcounter.settings.AppSettings
import fi.jspit.stockcounter.suite.testSuite
import fi.jspit.stockcounter.ui.theme.StockCounterTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The critical counting workflows, run on the real screens with an in-memory database.
 * Only the height is set: under Robolectric a dialog with the platform default width never settles when the screen
 * width is given as a qualifier.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "h891dp")
class CountingFlowTest {
    @get:Rule
    val rule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: InventoryDatabase
    private lateinit var repository: InventoryRepository

    /** Waits for a condition on stored data, letting the screens and the database work in between. */
    private fun waitUntil(condition: () -> Boolean) {
        val end = System.nanoTime() + 5_000_000_000
        while (true) {
            rule.waitForIdle()
            if (condition()) return
            check(System.nanoTime() < end) { "The condition was not met in 5 seconds" }
            Thread.sleep(20)
        }
    }

    private fun s(id: Int, vararg args: Any) = context.getString(id, *args)

    @Before
    fun setUp() {
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        db = InventoryDatabase.open(context, null)
        repository = InventoryRepository(db)
        rule.setContent {
            StockCounterTheme { StockCounterNav(AppContainer(repository, AppSettings(context), EquipmentRepository(db), testSuite(context))) }
        }
    }

    @After
    fun tearDown() = db.close()

    private fun exampleSession(): Long = runBlocking {
        val id = repository.createSession("Shop")
        repository.importProducts(id, ProductImport.parse(context.assets.open("sample-products.csv").use { it.readBytes() }))
        id
    }

    private fun items(id: Long) = runBlocking { repository.itemsNow(id) }

    @Test
    fun `try the example, find a product and count it`() {
        // The empty list shows once the database has answered, which on a cold start can take a moment.
        rule.waitForText(s(R.string.sessions_empty_title))
        rule.onNodeWithText(s(R.string.sessions_empty_title)).assertIsDisplayed()
        rule.onNodeWithText(s(R.string.action_try_example)).performClick()
        rule.waitForTag("items")
        rule.onNodeWithTag("search").performTextInput("Espresso")
        waitUntil { rule.onAllNodesWithText("Kahvipavut tumma paahto 1 kg").fetchSemanticsNodes().isEmpty() }

        rule.onNodeWithText("Espressopavut 500 g").performClick()
        rule.waitForTag("countSheet")
        repeat(3) { rule.onNodeWithTag("plus").performClick() }
        rule.onNodeWithTag("minus").performClick()
        val id = runBlocking { repository.sessions.first().single().id }
        waitUntil { items(id).first { it.sku == "KAH-003" }.counted == Quantity.of(2) }
        rule.onNodeWithTag("note").performTextInput("Two opened bags")
        rule.onNodeWithTag("done").performClick()

        rule.waitForText("${s(R.string.status_short)} −18")
        val espresso = items(id).first { it.sku == "KAH-003" }
        assertEquals(ItemStatus.SHORT, espresso.status)
        assertEquals("Two opened bags", espresso.note)
    }

    @Test
    fun `typing a quantity with decimals and filtering differences`() {
        val id = exampleSession()
        openSession("Shop")
        rule.waitForTag("items")
        rule.onNodeWithTag("items").performScrollToNode(hasText("Kaurakeksi 1,5 kg"))
        rule.onNodeWithText("Kaurakeksi 1,5 kg").performClick()
        rule.waitForTag("countSheet")
        rule.onNodeWithTag("quantity").performTextReplacement("2.25")
        rule.onNodeWithTag("quantity").performImeAction()
        rule.onNodeWithTag("done").performClick()
        waitUntil { items(id).first { it.sku == "LEI-003" }.counted == Quantity(2_250) }

        rule.onNodeWithTag("filterDifferences").performClick()
        waitUntil { rule.onAllNodesWithText("Kahvipavut tumma paahto 1 kg").fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithText("Kaurakeksi 1,5 kg").assertIsDisplayed()
        rule.onNodeWithTag("filterNotCounted").performClick()
        rule.waitForText("Kahvipavut tumma paahto 1 kg")
        rule.onAllNodesWithText("Kaurakeksi 1,5 kg").assertCountEquals(0)
    }

    @Test
    fun `scanning adds one per scan and an unknown code becomes a new product`() {
        val id = exampleSession()
        openSession("Shop")
        rule.waitForTag("scan")
        rule.onNodeWithTag("scan").performClick()
        // Without camera permission the scanner asks for it; codes can still be typed, as from a keyboard scanner.
        rule.waitForTag("allowCamera")

        repeat(2) { typeCode("2000123000015") }
        waitUntil { items(id).first { it.sku == "KAH-001" }.counted == Quantity.of(2) }
        rule.waitForText(s(R.string.scan_counted, "2 kg"))

        // The carton barcode of the oat drink finds the same product.
        typeCode("(01)02000999000010")
        waitUntil { items(id).first { it.sku == "MAI-001" }.counted == Quantity.ONE }

        rule.onNodeWithTag("scanPlus").performClick()
        waitUntil { items(id).first { it.sku == "MAI-001" }.counted == Quantity.of(2) }
        rule.onNodeWithText(s(R.string.action_undo)).performClick()
        waitUntil { items(id).first { it.sku == "MAI-001" }.counted == Quantity.ONE }

        typeCode("4006381333931")
        rule.waitForTag("scanUnknown")
        rule.onNodeWithTag("scanAddProduct").performClick()
        rule.onNodeWithTag("addName").performTextInput("Marker pen")
        rule.onNodeWithTag("confirmAdd").performClick()
        waitUntil { items(id).any { it.name == "Marker pen" } }
        val added = items(id).first { it.name == "Marker pen" }
        assertEquals(listOf("4006381333931"), added.barcodes)
        assertEquals(ItemStatus.UNEXPECTED, added.status)
        rule.waitForText("Marker pen")

        // With "add 1 for each scan" off a scan only selects the product.
        rule.onNodeWithTag("addOnScan").performClick()
        typeCode("2000123000015")
        rule.waitForText("Kahvipavut tumma paahto 1 kg")
        assertEquals(Quantity.of(2), items(id).first { it.sku == "KAH-001" }.counted)
    }

    @Test
    fun `the summary shows differences and completing makes the count read-only`() {
        val id = exampleSession()
        runBlocking {
            val all = repository.itemsNow(id)
            all.take(10).forEach { repository.setCounted(it.id, it.expected) }
            repository.setCounted(all[10].id, Quantity.of(1))
            repository.setCounted(all[11].id, Quantity.of(50))
        }
        openSession("Shop")
        rule.waitForTag("summary")
        rule.onNodeWithTag("summary").performClick()
        rule.waitForText(s(R.string.summary_progress, 12, 22, 54))
        rule.onNodeWithTag("summaryList").performScrollToNode(hasTestTag("difference-${items(id)[10].id}"))
        rule.onNodeWithTag("summaryList").performScrollToNode(hasText(s(R.string.summary_uncounted_as_zero)))
        rule.onNodeWithText(s(R.string.summary_uncounted_as_zero)).performClick()
        rule.waitForText(s(R.string.summary_progress, 22, 22, 100))
        rule.onNodeWithTag("summaryList").performScrollToNode(hasTestTag("complete"))
        rule.onNodeWithTag("complete").performClick()
        waitUntil { runBlocking { repository.sessionNow(id)!!.isComplete } }

        rule.onNodeWithContentDescription(s(R.string.action_back)).performClick()
        rule.waitForText(s(R.string.count_complete_banner))
        rule.onAllNodesWithTag("scan").assertCountEquals(0)
    }

    @Test
    @Config(qualifiers = "fi-h891dp")
    fun `the interface is in Finnish when the phone is`() {
        rule.onNodeWithText("Inventaariolaskuri").assertIsDisplayed()
        // The empty list shows once the database has answered.
        rule.waitForText("Kokeile esimerkkiaineistolla")
        rule.onNodeWithText("Kokeile esimerkkiaineistolla").assertIsDisplayed()
    }

    private fun openSession(name: String) {
        rule.waitForText(name)
        // The card merges its texts into one clickable node.
        rule.onNode(hasText(name, substring = true) and hasClickAction()).performClick()
    }

    private fun typeCode(code: String) {
        rule.onNodeWithTag("typeCode").performClick()
        rule.onNodeWithTag("codeField").performTextInput(code)
        rule.onNodeWithTag("confirmCode").performClick()
        rule.waitForIdle()
    }
}

private fun ComposeContentTestRule.waitForTag(tag: String) =
    waitUntil(5_000) { onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }

private fun ComposeContentTestRule.waitForText(text: String) =
    waitUntil(5_000) { onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
