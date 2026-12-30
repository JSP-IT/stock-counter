package fi.jspit.stockcounter.ui

import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import fi.jspit.stockcounter.data.EquipmentScan
import fi.jspit.stockcounter.openInBrowser
import fi.jspit.stockcounter.suite.SignInMethod
import fi.jspit.stockcounter.tasks.DiscrepancyTaskFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.time.LocalDate

private const val SESSION = "session/{id}"

@Composable
fun StockCounterNav(container: AppContainer, navController: NavHostController = rememberNavController()) {
    NavHost(navController, startDestination = "sessions") {
        composable("sessions") {
            val vm = viewModel { SessionsViewModel(container.repository) }
            val sessions by vm.sessions.collectAsStateWithLifecycle()
            val suite by container.suite.state.collectAsStateWithLifecycle()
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
                // Shown only when the integration has been set up in the settings.
                onEquipment = if (suite.config != null) ({ navController.navigate(EQUIPMENT) }) else null,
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
                        val ok = writeTo(context, uri) { vm.export(options, it) }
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
                onTasks = { navController.navigate("session/$id/tasks?uncountedAsZero=$it") },
                onComplete = vm::setComplete,
            )
        }
        composable(
            "$SESSION/tasks?uncountedAsZero={uncountedAsZero}",
            arguments = listOf(
                navArgument("id") { type = NavType.LongType },
                navArgument("uncountedAsZero") { type = NavType.BoolType; defaultValue = false },
            ),
        ) { entry ->
            val id = entry.arguments!!.getLong("id")
            val parent = remember(entry) { navController.getBackStackEntry(SESSION) }
            val vm = sessionViewModel(container, parent, id)
            val session by vm.session.collectAsStateWithLifecycle()
            val items by vm.items.collectAsStateWithLifecycle()
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            var pending by remember { mutableStateOf<String?>(null) }
            val saved = stringResource(R.string.tasks_saved)
            val failed = stringResource(R.string.tasks_failed)
            LaunchedEffect(id) { vm.ensureExportId() }
            val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(DiscrepancyTaskFile.MIME_TYPE)) { uri ->
                val content = pending
                if (uri != null && content != null) {
                    scope.launch {
                        val ok = writeTo(context, uri) { out -> withContext(Dispatchers.IO) { out.use { it.write(content.toByteArray()) } } }
                        Toast.makeText(context, if (ok) saved else failed, Toast.LENGTH_LONG).show()
                    }
                }
            }
            TasksScreen(
                session = session,
                exportId = session?.exportId,
                items = items.orEmpty(),
                uncountedAsZero = entry.arguments!!.getBoolean("uncountedAsZero"),
                onBack = { navController.popBackStack() },
                onSave = { content ->
                    pending = content
                    saveLauncher.launch(ReportExport.fileName(session?.name.orEmpty(), LocalDate.now(), "json"))
                },
            )
        }
        composable("settings") {
            val preferences by container.settings.preferences.collectAsStateWithLifecycle()
            val context = LocalContext.current
            val version = remember {
                runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
            }
            val suite by container.suite.state.collectAsStateWithLifecycle()
            SettingsScreen(
                preferences = preferences,
                language = container.settings.language,
                version = version,
                suiteConfigured = suite.config != null,
                onBack = { navController.popBackStack() },
                onLanguage = container.settings::setLanguage,
                onChange = container.settings::update,
                onSuite = { navController.navigate(EQUIPMENT_SETUP) },
            )
        }
        equipmentRoutes(container, navController)
    }
}

private const val EQUIPMENT = "equipment"
private const val EQUIPMENT_SETUP = "equipment/setup"
private const val EQUIPMENT_SCAN = "equipment/scan"
private const val EQUIPMENT_RESULT = "equipment/result"

/** "Count equipment from the suite": the count, its setup, scanning and the result. One view model for the count. */
private fun androidx.navigation.NavGraphBuilder.equipmentRoutes(container: AppContainer, navController: NavHostController) {
    composable(EQUIPMENT) { entry ->
        val vm = equipmentViewModel(container, entry)
        val suite by vm.suiteState.collectAsStateWithLifecycle()
        val loaded by vm.count.collectAsStateWithLifecycle()
        val work by vm.work.collectAsStateWithLifecycle()
        val problem by vm.problem.collectAsStateWithLifecycle()
        val context = LocalContext.current
        EquipmentScreen(
            suite = suite,
            loaded = loaded,
            work = work,
            problem = problem,
            actions = EquipmentActions(
                onBack = { navController.popBackStack() },
                onSetup = { navController.navigate(EQUIPMENT_SETUP) },
                onSignIn = { vm.signIn { url -> openInBrowser(context, url) } },
                onDownload = vm::download,
                onScan = { navController.navigate(EQUIPMENT_SCAN) },
                onResult = { navController.navigate(EQUIPMENT_RESULT) },
                onSetFound = vm::setFound,
                onDiscard = vm::discard,
                onDismissProblem = vm::dismissProblem,
            ),
        )
    }
    composable(EQUIPMENT_SETUP) {
        val suite by container.suite.state.collectAsStateWithLifecycle()
        val scope = rememberCoroutineScope()
        val config = suite.config
        EquipmentSetupScreen(
            config = config,
            hasToken = suite.signedIn && config?.method == SignInMethod.API_TOKEN,
            onBack = { navController.popBackStack() },
            onSave = { newConfig, token ->
                container.suite.configure(newConfig, token)
                // After the first setup the count opens; after a change the previous screen shows again.
                if (!navController.popBackStack(EQUIPMENT, inclusive = false)) {
                    navController.navigate(EQUIPMENT) { popUpTo(EQUIPMENT_SETUP) { inclusive = true } }
                }
            },
            onRemove = {
                container.suite.remove()
                scope.launch {
                    container.equipment.discard()
                    navController.popBackStack("sessions", inclusive = false)
                }
            },
            signedIn = suite.signedIn,
            onSignOut = container.suite::signOut,
        )
    }
    composable(EQUIPMENT_SCAN) { entry ->
        val parent = remember(entry) { navController.getBackStackEntry(EQUIPMENT) }
        val vm = equipmentViewModel(container, parent)
        val loaded by vm.count.collectAsStateWithLifecycle()
        val scan by vm.scan.collectAsStateWithLifecycle()
        val preferences by container.settings.preferences.collectAsStateWithLifecycle()
        val haptics = LocalHapticFeedback.current
        val tone = remember { runCatching { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70) }.getOrNull() }
        DisposableEffect(Unit) { onDispose { tone?.release() } }
        EquipmentScanScreen(
            count = loaded?.count,
            scan = scan,
            actions = EquipmentScanActions(
                onBack = {
                    vm.clearScan()
                    navController.popBackStack()
                },
                onCode = { code ->
                    vm.onCode(code) { result ->
                        val known = result is EquipmentScan.Found
                        haptics.performHapticFeedback(if (known) HapticFeedbackType.Confirm else HapticFeedbackType.Reject)
                        if (preferences.beep) tone?.startTone(if (known) ToneGenerator.TONE_PROP_BEEP else ToneGenerator.TONE_PROP_NACK, 120)
                    }
                },
                onRemoveUnknown = { vm.removeUnknown(it); vm.clearScan() },
                onDone = { navController.navigate(EQUIPMENT_RESULT) { popUpTo(EQUIPMENT) } },
            ),
        )
    }
    composable(EQUIPMENT_RESULT) { entry ->
        val parent = remember(entry) { navController.getBackStackEntry(EQUIPMENT) }
        val vm = equipmentViewModel(container, parent)
        val suite by vm.suiteState.collectAsStateWithLifecycle()
        val loaded by vm.count.collectAsStateWithLifecycle()
        val work by vm.work.collectAsStateWithLifecycle()
        val problem by vm.problem.collectAsStateWithLifecycle()
        val context = LocalContext.current
        EquipmentResultScreen(
            count = loaded?.count,
            method = suite.config?.method ?: SignInMethod.SUITE,
            work = work,
            problem = problem,
            actions = EquipmentResultActions(
                onBack = { navController.popBackStack() },
                onSend = vm::send,
                onSignIn = { vm.signIn { url -> openInBrowser(context, url) } },
                onOpen = { openInBrowser(context, it) },
                onFinish = {
                    vm.discard()
                    navController.popBackStack(EQUIPMENT, inclusive = false)
                },
                onRemoveUnknown = vm::removeUnknown,
                onDismissProblem = vm::dismissProblem,
            ),
        )
    }
}

@Composable
private fun equipmentViewModel(container: AppContainer, owner: ViewModelStoreOwner): EquipmentViewModel =
    viewModel(viewModelStoreOwner = owner, key = "equipment") { EquipmentViewModel(container.equipment, container.suite) }

@Composable
private fun sessionViewModel(container: AppContainer, owner: ViewModelStoreOwner, id: Long): SessionViewModel =
    viewModel(viewModelStoreOwner = owner, key = "session-$id") { SessionViewModel(container.repository, id) }

/** Writes to the file the user chose for saving; false when it cannot be written. [write] closes the stream. */
private suspend fun writeTo(context: android.content.Context, uri: Uri, write: suspend (OutputStream) -> Unit): Boolean = try {
    write(context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("No output stream"))
    true
} catch (e: IOException) {
    false
} catch (e: SecurityException) {
    false
}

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
