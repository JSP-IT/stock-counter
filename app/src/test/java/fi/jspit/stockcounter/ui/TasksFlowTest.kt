package fi.jspit.stockcounter.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.core.app.ActivityOptionsCompat
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fi.jspit.stockcounter.AppContainer
import fi.jspit.stockcounter.csv.ProductImport
import fi.jspit.stockcounter.data.EquipmentRepository
import fi.jspit.stockcounter.data.InventoryDatabase
import fi.jspit.stockcounter.data.InventoryRepository
import fi.jspit.stockcounter.model.Quantity
import fi.jspit.stockcounter.settings.AppSettings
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
import java.io.File

/** Saving follow-up tasks of a completed count, on the real screens, without a network or the suite set up. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "h891dp")
class TasksFlowTest {
    @get:Rule
    val rule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val target = File(context.cacheDir, "tasks.json")
    private lateinit var db: InventoryDatabase
    private lateinit var repository: InventoryRepository
    private lateinit var nav: NavHostController
    private var suggestedName: String? = null

    /** Stands in for Android's "save as" dialog: the user accepts the name and the file goes to [target]. */
    private val picker = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                suggestedName = input as String
                dispatchResult(requestCode, Uri.fromFile(target))
            }
        }
    }

    @Before
    fun setUp() {
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        target.delete()
        db = InventoryDatabase.open(context, null)
        repository = InventoryRepository(db)
        rule.setContent {
            nav = rememberNavController()
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides picker) {
                StockCounterTheme { StockCounterNav(AppContainer(repository, AppSettings(context), EquipmentRepository(db), testSuite(context)), nav) }
            }
        }
    }

    @After
    fun tearDown() = db.close()

    private fun waitUntil(condition: () -> Boolean) {
        val end = System.nanoTime() + 5_000_000_000
        while (true) {
            rule.waitForIdle()
            if (condition()) return
            check(System.nanoTime() < end) { "The condition was not met in 5 seconds" }
            Thread.sleep(20)
        }
    }

    private fun scrollTo(list: String, tag: String) = rule.onNodeWithTag(list).performScrollToNode(hasTestTag(tag))

    private fun open(route: String, tag: String) {
        rule.runOnIdle { nav.navigate(route) }
        waitUntil { rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun `two chosen differences of a completed count are saved as a file`() {
        val id = runBlocking {
            val id = repository.createSession("Shop")
            repository.importProducts(id, ProductImport.parse("SKU;Name;Location;Expected\nA;Apple;Shelf 1;10\nB;Banana;Shelf 1;5\nC;Cherry;Shelf 2;2\nD;Date;Shelf 2;4\n".toByteArray()))
            repository.itemsNow(id).zip(listOf(8L, 6L, 2L, 3L)).forEach { (item, n) -> repository.setCounted(item.id, Quantity.of(n)) }
            id
        }
        val (apple, _, _, date) = runBlocking { repository.itemsNow(id) }
        open("session/$id", "summary")
        open("session/$id/summary", "summaryList")
        waitUntil { runCatching { scrollTo("summaryList", "tasks") }.isSuccess }
        // The differences of a count that is still going on can change.
        rule.onNodeWithTag("tasks").assertIsNotEnabled()
        runBlocking { repository.setComplete(id, true) }
        waitUntil { runCatching { rule.onNodeWithTag("tasks").assertIsEnabled() }.isSuccess }
        rule.onNodeWithTag("tasks").performClick()
        waitUntil { rule.onAllNodesWithTag("task-${apple.id}").fetchSemanticsNodes().isNotEmpty() }

        // Nothing is chosen for the user.
        scrollTo("taskList", "saveTasks")
        rule.onNodeWithTag("saveTasks").assertIsNotEnabled()
        for (item in listOf(apple, date)) {
            scrollTo("taskList", "task-${item.id}")
            rule.onNodeWithTag("task-${item.id}").performClick()
        }
        waitUntil { runBlocking { repository.sessionNow(id)!!.exportId != null } }

        // The user can see the content before saving it.
        scrollTo("taskList", "showContent")
        waitUntil { runCatching { rule.onNodeWithTag("showContent").assertIsEnabled() }.isSuccess }
        rule.onNodeWithTag("showContent").performClick()
        waitUntil { rule.onAllNodesWithTag("fileContent").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("fileContent").performScrollToNode(hasText("\"sku\": \"D\"", substring = true))
        rule.onNodeWithTag("closeContent").performClick()

        scrollTo("taskList", "saveTasks")
        rule.onNodeWithTag("saveTasks").performClick()
        waitUntil { target.length() > 0 }
        assertTrue(suggestedName, suggestedName!!.startsWith("Shop ") && suggestedName!!.endsWith(".json"))
        val exportId = runBlocking { repository.sessionNow(id)!!.exportId }
        val tasks = JSONObject(target.readText()).getJSONArray("tasks")
        assertEquals(
            listOf("stock-counter:discrepancy:$exportId-${apple.id}" to "-2", "stock-counter:discrepancy:$exportId-${date.id}" to "-1"),
            (0 until tasks.length()).map { tasks.getJSONObject(it).run { getString("sourceId") to getString("difference") } },
        )
        // Making the file changes nothing in the count.
        assertEquals(listOf(8L, 6L, 2L, 3L).map(Quantity::of), runBlocking { repository.itemsNow(id) }.map { it.counted })
    }
}
