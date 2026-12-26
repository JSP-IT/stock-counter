package fi.jspit.stockcounter.ui

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fi.jspit.stockcounter.AppContainer
import fi.jspit.stockcounter.R
import fi.jspit.stockcounter.data.EquipmentRepository
import fi.jspit.stockcounter.data.InventoryDatabase
import fi.jspit.stockcounter.data.InventoryRepository
import fi.jspit.stockcounter.settings.AppSettings
import fi.jspit.stockcounter.suite.CHECKOUT
import fi.jspit.stockcounter.suite.FakeTransport
import fi.jspit.stockcounter.suite.SignInMethod
import fi.jspit.stockcounter.suite.SuiteConfig
import fi.jspit.stockcounter.suite.SuiteIntegration
import fi.jspit.stockcounter.suite.json
import fi.jspit.stockcounter.suite.testSuite
import fi.jspit.stockcounter.ui.theme.StockCounterTheme
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.IOException

/** Counting equipment from the suite on the real screens, against a fake Equipment Checkout. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "h891dp")
class EquipmentFlowTest {
    @get:Rule
    val rule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: InventoryDatabase
    private lateinit var equipment: EquipmentRepository
    private lateinit var suite: SuiteIntegration
    private val transport = FakeTransport()
    private var sendFails = true

    private val light = "6f1c5d2a-0b7e-4c1f-9a51-3d2e8b7c4a10"
    private val stand = "0d3a8f61-2c4b-4e7a-8f90-1b2c3d4e5f60"
    private val camera = "1b2c3d4e-5f60-4718-8293-a4b5c6d7e8f9"

    private fun item(id: String, tag: String, name: String, onLoan: Boolean = false) =
        """{"id":"$id","assetTag":"$tag","name":"$name","location":"Storage room","onLoan":$onLoan,"missing":false,"codes":["$CHECKOUT/equipment/$id","$tag"]}"""

    private fun s(id: Int, vararg args: Any) = context.getString(id, *args)

    @Before
    fun setUp() {
        transport.handler = { request ->
            when {
                request.method == "GET" && request.url.startsWith("$CHECKOUT/api/v1/inventory/items") -> json(
                    200,
                    """{"items":[${item(light, "DEMO-TL-01", "Laser level")},${item(stand, "DEMO-ST-01", "Light stand")},${item(camera, "DEMO-CA-02", "Camera body", onLoan = true)}],"nextCursor":null}""",
                )
                request.method == "POST" && request.url == "$CHECKOUT/api/v1/inventory/counts" -> {
                    if (sendFails) {
                        sendFails = false
                        throw IOException("connection reset")
                    }
                    json(201, """{"id":"c-1","url":"$CHECKOUT/inventory/c-1","totals":{"markedMissing":1}}""")
                }
                else -> json(404, """{"error":"not_found","message":"Not found"}""")
            }
        }
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        db = InventoryDatabase.open(context, null)
        equipment = EquipmentRepository(db)
        suite = testSuite(context, transport)
        suite.configure(SuiteConfig(CHECKOUT, SignInMethod.API_TOKEN, ""), "example-token")
        rule.setContent {
            StockCounterTheme { StockCounterNav(AppContainer(InventoryRepository(db), AppSettings(context), equipment, suite)) }
        }
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun `download, scan offline, and send with a retry that records the count once`() {
        rule.waitForTag("equipmentEntry")
        rule.onNodeWithTag("equipmentEntry").performClick()
        rule.waitForTag("download")
        rule.onNodeWithTag("location").performTextInput("Storage room")
        rule.onNodeWithTag("download").performClick()
        rule.waitForTag("equipmentScan")
        val listRequest = transport.requests.first()
        assertTrue(listRequest.url.endsWith("location=Storage%20room"))
        assertEquals("Bearer example-token", listRequest.headers["Authorization"])

        // Scanning needs no network: the label's address and a typed asset tag both find items.
        val requestsBefore = transport.requests.size
        rule.onNodeWithTag("equipmentScan").performClick()
        typeCode("$CHECKOUT/equipment/$light")
        rule.waitForTag("scanFound")
        rule.onNodeWithText("Laser level").assertIsDisplayed()
        typeCode("OLD-77")
        rule.waitForTag("scanUnknown")
        assertEquals(requestsBefore, transport.requests.size)

        rule.onNodeWithTag("scanDone").performClick()
        rule.waitForTag("send")
        rule.onNodeWithTag("send").performClick()
        // The first attempt fails: a clear message, and the result stays.
        rule.waitForTag("problem")
        rule.onNodeWithText(s(R.string.problem_unreachable)).assertIsDisplayed()
        rule.onNodeWithTag("send").performClick()
        rule.waitForTag("sent")

        val sends = transport.requests.filter { it.method == "POST" }
        assertEquals(2, sends.size)
        assertEquals(sends[0].headers["Idempotency-Key"], sends[1].headers["Idempotency-Key"])
        assertEquals(sends[0].body, sends[1].body)
        val body = JSONObject(sends[1].body!!)
        assertEquals(light, body.getJSONArray("found").getString(0))
        assertEquals(stand, body.getJSONArray("missing").getString(0))
        assertEquals(camera, body.getJSONArray("onLoan").getString(0))
        assertEquals("OLD-77", body.getJSONArray("unknown").getString(0))
        assertEquals("Storage room", body.getString("location"))
        assertTrue(runBlocking { equipment.currentNow()!!.sent })

        rule.onNodeWithTag("resultList").performScrollToNode(hasTestTag("finish"))
        rule.onNodeWithTag("finish").performClick()
        rule.waitForTag("download")
    }

    @Test
    fun `a count is not sent when the address was changed, and can be sent after changing it back`() {
        sendFails = false
        rule.waitForTag("equipmentEntry")
        rule.onNodeWithTag("equipmentEntry").performClick()
        rule.waitForTag("download")
        rule.onNodeWithTag("download").performClick()
        rule.waitForTag("equipmentScan")
        rule.onNodeWithTag("equipmentScan").performClick()
        typeCode("DEMO-TL-01")
        rule.waitForTag("scanFound")
        rule.onNodeWithTag("scanDone").performClick()
        rule.waitForTag("send")

        // Another address with its own token: nothing goes to either address, and the count can still be changed.
        val requestsBefore = transport.requests.size
        suite.configure(SuiteConfig("https://other.example.com", SignInMethod.API_TOKEN, ""), "other-token")
        rule.onNodeWithTag("send").performClick()
        rule.waitForTag("problem")
        rule.onNodeWithText(s(R.string.problem_address_changed, CHECKOUT)).assertIsDisplayed()
        assertEquals(requestsBefore, transport.requests.size)
        val kept = runBlocking { equipment.currentNow()!! }
        assertEquals(1, kept.found)
        assertTrue(!kept.sent && !kept.fixed)

        suite.configure(SuiteConfig(CHECKOUT, SignInMethod.API_TOKEN, ""), "example-token")
        rule.onNodeWithTag("resultList").performScrollToNode(hasTestTag("send"))
        rule.onNodeWithTag("send").performClick()
        rule.waitForTag("sent")
        val send = transport.requests.single { it.method == "POST" }
        assertEquals("$CHECKOUT/api/v1/inventory/counts", send.url)
        assertEquals("Bearer example-token", send.headers["Authorization"])
        assertTrue(transport.requests.none { it.headers["Authorization"] == "Bearer other-token" })
    }

    @Test
    fun `an unreachable Equipment Checkout leaves the app usable`() {
        transport.handler = { throw IOException("offline") }
        rule.waitForTag("equipmentEntry")
        rule.onNodeWithTag("equipmentEntry").performClick()
        rule.waitForTag("download")
        rule.onNodeWithTag("download").performClick()
        rule.waitForTag("problem")
        rule.onNodeWithText(s(R.string.problem_unreachable)).assertIsDisplayed()
        rule.onAllNodesWithTag("equipmentScan").fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
    }

    @Test
    fun `the entry is hidden until the integration is set up`() {
        suite.remove()
        rule.waitForText(s(R.string.sessions_empty_title))
        rule.onAllNodesWithTag("equipmentEntry").fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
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
