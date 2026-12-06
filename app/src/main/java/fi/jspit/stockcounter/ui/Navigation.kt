package fi.jspit.stockcounter.ui

import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import fi.jspit.stockcounter.AppContainer
import fi.jspit.stockcounter.R
import fi.jspit.stockcounter.csv.Csv
import fi.jspit.stockcounter.csv.ExportOptions
import fi.jspit.stockcounter.csv.ImportException
import fi.jspit.stockcounter.csv.ReportExport
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.LocalDate

private const val SESSION = "session/{id}"

@Composable
fun StockCounterNav(container: AppContainer, navController: NavHostController = rememberNavController()) {
    NavHost(navController, startDestination = "sessions") {
        composable("sessions") {
            val vm = viewModel { SessionsViewModel(container.repository) }
            val sessions by vm.sessions.collectAsStateWithLifecycle()
            val context = LocalContext.current
            val exampleName = stringResource(R.string.example_count_name)
            SessionsScreen(
                sessions = sessions,
                onOpen = { navController.navigate("session/$it") },
                onCreate = { name -> vm.create(name) { navController.navigate("session/$it") } },
                onCreateExample = {
                    val csv = context.assets.open("sample-products.csv").use { it.readBytes() }
                    vm.createExample(exampleName, csv) { navController.navigate("session/$it") }
                },
                onSettings = { navController.navigate("settings") },
            )
        }
        composable(SESSION, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
            val id = entry.arguments!!.getLong("id")
            val vm = sessionViewModel(container, entry, id)
            val session by vm.session.collectAsStateWithLifecycle()
            val list by vm.list.collectAsStateWithLifecycle()
            val filter by vm.filter.collectAsStateWithLifecycle()
            val import by vm.import.collectAsStateWithLifecycle()
            val context = LocalContext.current
            val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) {
                    try {
                        val bytes = readLimited(context, uri)
                        if (bytes == null) vm.importFailed(ImportException.Reason.TOO_LARGE) else vm.importCsv(bytes)
                    } catch (e: IOException) {
                        vm.importFailed(ImportException.Reason.BAD_FILE)
                    } catch (e: SecurityException) {
                        vm.importFailed(ImportException.Reason.BAD_FILE)
                    }
                }
            }
            CountScreen(
                session = session,
                list = list,
                filter = filter,
                import = import,
                actions = CountActions(
                    onBack = { navController.popBackStack() },
                    onScan = { navController.navigate("session/$id/scan") },
                    onSummary = { navController.navigate("session/$id/summary") },
                    onImport = { importLauncher.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream")) },
                    onFilter = vm::setFilter,
                    onSetCounted = vm::setCounted,
                    onAdd = vm::addToCount,
                    onNote = vm::setNote,
                    onAddItem = { vm.addItem(it) },
                    onDeleteItem = vm::deleteItem,
                    onRename = { vm.rename(it, session?.note.orEmpty()) },
                    onComplete = vm::setComplete,
                    onDelete = { vm.delete { navController.popBackStack("sessions", inclusive = false) } },
                    onDismissImport = vm::dismissImport,
                ),
            )
        }
        composable("$SESSION/scan", arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
            val id = entry.arguments!!.getLong("id")
            val parent = remember(entry) { navController.getBackStackEntry(SESSION) }
            val vm = sessionViewModel(container, parent, id)
            val preferences by container.settings.preferences.collectAsStateWithLifecycle()
            val result by vm.scan.collectAsStateWithLifecycle()
            val items by vm.items.collectAsStateWithLifecycle()
            val list by vm.list.collectAsStateWithLifecycle()
            val session by vm.session.collectAsStateWithLifecycle()
            val canUndo by vm.canUndo.collectAsStateWithLifecycle()
            val filter by vm.filter.collectAsStateWithLifecycle()
            val itemsById = remember(items) { items.orEmpty().associateBy { it.id } }
            val scope = rememberCoroutineScope()
            val haptics = LocalHapticFeedback.current
            val tone = remember { runCatching { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70) }.getOrNull() }
            DisposableEffect(Unit) { onDispose { tone?.release() } }
            var sheetItem by rememberSaveable { mutableStateOf<Long?>(null) }
            var adding by rememberSaveable { mutableStateOf<String?>(null) }
            val readOnly = session?.isComplete == true
            ScannerScreen(
                result = result,
                itemsById = itemsById,
                addOnScan = preferences.addOnScan && !readOnly,
                canUndo = canUndo && !readOnly,
                actions = ScanActions(
                    onBack = {
                        vm.clearScan()
                        navController.popBackStack()
                    },
                    onCode = { code ->
                        scope.launch {
                            val outcome = vm.onCode(code, preferences.addOnScan && !readOnly)
                            val known = outcome !is ScanResult.Unknown
                            haptics.performHapticFeedback(if (known) HapticFeedbackType.Confirm else HapticFeedbackType.Reject)
                            if (preferences.beep) tone?.startTone(if (known) ToneGenerator.TONE_PROP_BEEP else ToneGenerator.TONE_PROP_NACK, 120)
                        }
                    },
                    onChoose = { code, itemId -> vm.choose(code, itemId, preferences.addOnScan && !readOnly) },
                    onAdd = { itemId, delta -> if (!readOnly) vm.addToCount(itemId, delta) },
                    onOpenItem = { sheetItem = it },
                    onAddProduct = { if (!readOnly) adding = it },
                    onUndo = vm::undo,
                    onAddOnScan = { v -> container.settings.update { it.copy(addOnScan = v) } },
                    onDismissResult = vm::clearScan,
                ),
            )
            sheetItem?.let { itemsById[it] }?.let { item ->
                CountSheet(
                    item = item,
                    readOnly = readOnly,
                    onDismiss = { sheetItem = null },
                    onSetCounted = { vm.setCounted(item.id, it) },
                    onAdd = { vm.addToCount(item.id, it) },
                    onNote = { vm.setNote(item.id, it) },
                    onDelete = null,
                )
            }
            adding?.let { code ->
                AddItemDialog(
                    barcode = code,
                    locations = list?.locations.orEmpty(),
                    defaultLocation = filter.location.orEmpty(),
                    onDismiss = { adding = null },
                    onAdd = { adding = null; vm.addItem(it) },
                )
            }
        }
        composable("$SESSION/summary", arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
            val id = entry.arguments!!.getLong("id")
            val parent = remember(entry) { navController.getBackStackEntry(SESSION) }
            val vm = sessionViewModel(container, parent, id)
            val session by vm.session.collectAsStateWithLifecycle()
            val items by vm.items.collectAsStateWithLifecycle()
            val preferences by container.settings.preferences.collectAsStateWithLifecycle()
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            var pending by remember { mutableStateOf<ExportOptions?>(null) }
            val saved = stringResource(R.string.export_saved)
            val failed = stringResource(R.string.export_failed)
            val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
                val options = pending
                if (uri != null && options != null) {
                    scope.launch {
                        val ok = try {
                            val out = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("No output stream")
                            vm.export(options, out)
                            true
                        } catch (e: IOException) {
                            false
                        } catch (e: SecurityException) {
                            false
                        }
                        Toast.makeText(context, if (ok) saved else failed, Toast.LENGTH_LONG).show()
                    }
                }
            }
            SummaryScreen(
                session = session,
                items = items.orEmpty(),
                defaultFormat = preferences.csvFormat,
                onBack = { navController.popBackStack() },
                onExport = { options ->
                    pending = options
                    exportLauncher.launch(ReportExport.fileName(session?.name.orEmpty(), LocalDate.now()))
                },
                onComplete = vm::setComplete,
            )
        }
        composable("settings") {
            val preferences by container.settings.preferences.collectAsStateWithLifecycle()
            val context = LocalContext.current
            val version = remember {
                runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
            }
            SettingsScreen(
                preferences = preferences,
                language = container.settings.language,
                version = version,
                onBack = { navController.popBackStack() },
                onLanguage = container.settings::setLanguage,
                onChange = container.settings::update,
            )
        }
    }
}

@Composable
private fun sessionViewModel(container: AppContainer, owner: ViewModelStoreOwner, id: Long): SessionViewModel =
    viewModel(viewModelStoreOwner = owner, key = "session-$id") { SessionViewModel(container.repository, id) }

/** Reads a chosen file; null when it is larger than the import limit. */
private fun readLimited(context: android.content.Context, uri: Uri): ByteArray? {
    val out = ByteArrayOutputStream()
    context.contentResolver.openInputStream(uri)?.use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            if (out.size() > Csv.MAX_BYTES) return null
        }
    } ?: throw IOException("The file could not be opened")
    return out.toByteArray()
}
