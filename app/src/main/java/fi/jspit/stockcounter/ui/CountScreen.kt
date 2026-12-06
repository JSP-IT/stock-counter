package fi.jspit.stockcounter.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fi.jspit.stockcounter.R
import fi.jspit.stockcounter.csv.ImportException
import fi.jspit.stockcounter.csv.ImportProblem
import fi.jspit.stockcounter.data.NewItem
import fi.jspit.stockcounter.model.Barcodes
import fi.jspit.stockcounter.model.Item
import fi.jspit.stockcounter.model.Quantity
import fi.jspit.stockcounter.model.Session

/** What the counting screen can ask the rest of the app to do. */
class CountActions(
    val onBack: () -> Unit,
    val onScan: () -> Unit,
    val onSummary: () -> Unit,
    val onImport: () -> Unit,
    val onFilter: (ItemFilter) -> Unit,
    val onSetCounted: (Long, Quantity?) -> Unit,
    val onAdd: (Long, Quantity) -> Unit,
    val onNote: (Long, String) -> Unit,
    val onAddItem: (NewItem) -> Unit,
    val onDeleteItem: (Long) -> Unit,
    val onRename: (String) -> Unit,
    val onComplete: (Boolean) -> Unit,
    val onDelete: () -> Unit,
    val onDismissImport: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CountScreen(
    session: Session?,
    list: CountListState?,
    filter: ItemFilter,
    import: ImportState?,
    actions: CountActions,
    initialSheetItem: Long? = null,
) {
    var sheetItem by rememberSaveable { mutableStateOf(initialSheetItem) }
    var adding by rememberSaveable { mutableStateOf<String?>(null) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val readOnly = session?.isComplete == true
    val items = list?.items.orEmpty()

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = actions.onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back)) } },
                title = {
                    Column {
                        Text(session?.name.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (list != null && items.isNotEmpty()) {
                            Text(
                                pluralStringResource(R.plurals.counted_of, items.size, list.counted, items.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = actions.onSummary, modifier = Modifier.testTag("summary")) {
                        Icon(Icons.Filled.Assessment, contentDescription = stringResource(R.string.summary_title))
                    }
                    IconButton(onClick = { menu = true }, modifier = Modifier.testTag("menu")) {
                        Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.action_more))
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (!readOnly) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.action_import)) }, onClick = { menu = false; actions.onImport() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.action_add_product)) }, onClick = { menu = false; adding = "" }, modifier = Modifier.testTag("addProduct"))
                        }
                        DropdownMenuItem(text = { Text(stringResource(R.string.action_rename)) }, onClick = { menu = false; renaming = true })
                        DropdownMenuItem(
                            text = { Text(stringResource(if (readOnly) R.string.action_reopen else R.string.action_complete)) },
                            onClick = { menu = false; actions.onComplete(!readOnly) },
                        )
                        DropdownMenuItem(text = { Text(stringResource(R.string.action_delete_count)) }, onClick = { menu = false; confirmDelete = true })
                    }
                },
            )
        },
        bottomBar = {
            if (!readOnly && items.isNotEmpty()) {
                Surface(tonalElevation = 3.dp) {
                    Button(
                        onClick = actions.onScan,
                        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).height(64.dp).testTag("scan"),
                    ) {
                        Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.size(12.dp))
                        Text(stringResource(R.string.action_scan), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (readOnly) {
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.count_complete_banner), modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
            when {
                list == null -> Unit
                items.isEmpty() -> EmptyState(
                    icon = Icons.Filled.Inventory2,
                    title = stringResource(R.string.count_empty_title),
                    body = stringResource(R.string.count_empty_body),
                ) {
                    if (!readOnly) {
                        Button(onClick = actions.onImport, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                            Icon(Icons.Filled.FileUpload, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text(stringResource(R.string.action_import))
                        }
                        OutlinedButton(onClick = { adding = "" }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                            Text(stringResource(R.string.action_add_product))
                        }
                        OutlinedButton(onClick = actions.onScan, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                            Text(stringResource(R.string.action_scan_to_add))
                        }
                    }
                }
                else -> {
                    FilterBar(filter, list, actions.onFilter, onExactCode = { code ->
                        val found = list.index.find(code)
                        when {
                            found.size == 1 -> sheetItem = found.single().id
                            found.isEmpty() && !readOnly -> adding = code
                        }
                    })
                    if (list.visible.isEmpty()) {
                        Text(
                            stringResource(R.string.count_no_matches),
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    LazyColumn(Modifier.fillMaxSize().testTag("items"), contentPadding = PaddingValues(bottom = 16.dp)) {
                        items(list.visible, key = { it.id }) { item ->
                            ItemRow(item, onClick = { sheetItem = item.id })
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }

    val shown = sheetItem?.let { id -> items.firstOrNull { it.id == id } }
    if (shown != null) {
        CountSheet(
            item = shown,
            readOnly = readOnly,
            onDismiss = { sheetItem = null },
            onSetCounted = { actions.onSetCounted(shown.id, it) },
            onAdd = { actions.onAdd(shown.id, it) },
            onNote = { actions.onNote(shown.id, it) },
            onDelete = if (shown.addedDuringCount) ({ sheetItem = null; actions.onDeleteItem(shown.id) }) else null,
        )
    }
    adding?.let { code ->
        AddItemDialog(
            barcode = code,
            locations = list?.locations.orEmpty(),
            defaultLocation = filter.location.orEmpty(),
            onDismiss = { adding = null },
            onAdd = { adding = null; actions.onAddItem(it) },
        )
    }
    if (renaming && session != null) {
        NameDialog(stringResource(R.string.action_rename), session.name, stringResource(R.string.action_save), onDismiss = { renaming = false }) {
            renaming = false
            actions.onRename(it)
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_count_title)) },
            text = { Text(stringResource(R.string.delete_count_body, session?.name.orEmpty())) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; actions.onDelete() }, modifier = Modifier.testTag("confirmDelete")) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    import?.let { ImportDialog(it, actions.onDismissImport) }
}

@Composable
private fun FilterBar(filter: ItemFilter, list: CountListState, onFilter: (ItemFilter) -> Unit, onExactCode: (String) -> Unit) {
    var locationMenu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = filter.query,
            onValueChange = { onFilter(filter.copy(query = it.take(100))) },
            modifier = Modifier.fillMaxWidth().testTag("search"),
            singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (filter.query.isNotEmpty()) {
                    IconButton(onClick = { onFilter(filter.copy(query = "")) }) { Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.action_clear_search)) }
                }
            },
            placeholder = { Text(stringResource(R.string.search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            // A hardware barcode scanner types the code and presses Enter: the product opens directly.
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { if (filter.query.isNotBlank()) onExactCode(filter.query.trim()) }),
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (list.locations.isNotEmpty()) {
                Column {
                    FilterChip(
                        selected = filter.location != null,
                        onClick = { locationMenu = true },
                        label = { Text(filter.location ?: stringResource(R.string.filter_all_locations)) },
                        leadingIcon = { Icon(Icons.Filled.Place, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.testTag("locationFilter"),
                    )
                    DropdownMenu(expanded = locationMenu, onDismissRequest = { locationMenu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.filter_all_locations)) }, onClick = { locationMenu = false; onFilter(filter.copy(location = null)) })
                        list.locations.forEach { location ->
                            DropdownMenuItem(text = { Text(location) }, onClick = { locationMenu = false; onFilter(filter.copy(location = location)) })
                        }
                    }
                }
            }
            FilterChip(selected = filter.status == StatusFilter.ALL, onClick = { onFilter(filter.copy(status = StatusFilter.ALL)) }, label = { Text(stringResource(R.string.filter_all)) })
            FilterChip(
                selected = filter.status == StatusFilter.NOT_COUNTED,
                onClick = { onFilter(filter.copy(status = StatusFilter.NOT_COUNTED)) },
                label = { Text(stringResource(R.string.filter_not_counted)) },
                modifier = Modifier.testTag("filterNotCounted"),
            )
            FilterChip(
                selected = filter.status == StatusFilter.DIFFERENCES,
                onClick = { onFilter(filter.copy(status = StatusFilter.DIFFERENCES)) },
                label = { Text(stringResource(R.string.filter_differences)) },
                modifier = Modifier.testTag("filterDifferences"),
            )
        }
    }
}

@Composable
private fun ItemRow(item: Item, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp).testTag("item-${item.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val details = listOf(item.sku, item.location).filter { it.isNotBlank() }.joinToString(" · ")
            if (details.isNotEmpty()) {
                Text(details, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            StatusBadge(item)
        }
        Spacer(Modifier.size(12.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                item.counted?.let { quantityText(it) } ?: "–",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            item.expected?.let {
                Text(stringResource(R.string.label_expected_short, quantityText(it, item.unit)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Counting one product: big buttons, the typed quantity and a note. Every change is saved at once. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CountSheet(
    item: Item,
    readOnly: Boolean,
    onDismiss: () -> Unit,
    onSetCounted: (Quantity?) -> Unit,
    onAdd: (Quantity) -> Unit,
    onNote: (String) -> Unit,
    onDelete: (() -> Unit)?,
) {
    val separator = decimalSeparator()
    var text by remember(item.id) { mutableStateOf(item.counted?.format(separator).orEmpty()) }
    var note by remember(item.id) { mutableStateOf(item.note) }
    // The field follows changes made with the buttons (and by scans) while it is not being edited.
    var editing by remember(item.id) { mutableStateOf(false) }
    LaunchedEffect(item.counted) { if (!editing) text = item.counted?.format(separator).orEmpty() }
    val parsed = parseTyped(text, separator)
    val error = text.isNotBlank() && (parsed !is Quantity.ParseResult.Ok || parsed.quantity.isNegative)

    fun commit() {
        editing = false
        when {
            text.isBlank() -> onSetCounted(null)
            parsed is Quantity.ParseResult.Ok && !parsed.quantity.isNegative -> onSetCounted(parsed.quantity)
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            if (!readOnly) {
                if (editing) commit()
                onNote(note)
            }
            onDismiss()
        },
        sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)),
        modifier = Modifier.testTag("countSheet"),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(item.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            val details = buildList {
                if (item.sku.isNotBlank()) add(stringResource(R.string.label_sku_value, item.sku))
                if (item.barcodes.isNotEmpty()) add(stringResource(R.string.label_barcode_value, item.barcodes.joinToString(", ")))
                if (item.location.isNotBlank()) add(stringResource(R.string.label_location_value, item.location))
            }
            details.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    item.expected?.let { stringResource(R.string.label_expected_value, quantityText(it, item.unit)) } ?: stringResource(R.string.label_not_in_list),
                    style = MaterialTheme.typography.titleMedium,
                )
                StatusBadge(item)
            }
            QuantityStepper(
                text = text,
                onTextChange = { text = it.take(20); editing = true },
                onMinus = { editing = false; onAdd(Quantity.of(-1)) },
                onPlus = { editing = false; onAdd(Quantity.ONE) },
                onCommit = ::commit,
                isError = error,
                enabled = !readOnly,
            )
            if (error) Text(stringResource(R.string.error_quantity), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5L, 10L, 25L).forEach { n ->
                    OutlinedButton(onClick = { editing = false; onAdd(Quantity.of(n)) }, enabled = !readOnly, modifier = Modifier.weight(1f).height(48.dp)) { Text("+$n") }
                }
            }
            if (item.expected != null) {
                OutlinedButton(
                    onClick = { editing = false; onSetCounted(item.expected) },
                    enabled = !readOnly && !item.expected.isNegative,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("setExpected"),
                ) { Text(stringResource(R.string.action_as_expected_value, quantityText(item.expected, item.unit)), maxLines = 1) }
            }
            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(1000) },
                label = { Text(stringResource(R.string.label_note)) },
                enabled = !readOnly,
                modifier = Modifier.fillMaxWidth().testTag("note"),
                minLines = 2,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!readOnly) {
                    TextButton(onClick = { text = ""; editing = false; onSetCounted(null) }) { Text(stringResource(R.string.action_clear_count)) }
                    if (onDelete != null) TextButton(onClick = onDelete) { Text(stringResource(R.string.action_remove_product), color = MaterialTheme.colorScheme.error) }
                }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = {
                        if (!readOnly) {
                            commit()
                            onNote(note)
                        }
                        onDismiss()
                    },
                    enabled = readOnly || !error,
                    modifier = Modifier.height(48.dp).testTag("done"),
                ) { Text(stringResource(R.string.action_done)) }
            }
        }
    }
}

/** Adding a product that is not in the product list, for example after scanning an unknown barcode. */
@Composable
fun AddItemDialog(barcode: String, locations: List<String>, defaultLocation: String, onDismiss: () -> Unit, onAdd: (NewItem) -> Unit) {
    val separator = decimalSeparator()
    var name by rememberSaveable { mutableStateOf("") }
    var sku by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf(barcode) }
    var location by rememberSaveable { mutableStateOf(defaultLocation) }
    var counted by rememberSaveable { mutableStateOf("1") }
    val parsed = parseTyped(counted, separator)
    val countError = counted.isNotBlank() && (parsed !is Quantity.ParseResult.Ok || parsed.quantity.isNegative)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.action_add_product)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.add_product_hint), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(name, { name = it.take(300) }, label = { Text(stringResource(R.string.label_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("addName"))
                OutlinedTextField(sku, { sku = it.take(100) }, label = { Text(stringResource(R.string.label_sku)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(code, { code = it.take(Barcodes.MAX_LENGTH) }, label = { Text(stringResource(R.string.label_barcode)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(location, { location = it.take(100) }, label = { Text(stringResource(R.string.label_location)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (locations.isNotEmpty()) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        locations.take(20).forEach { FilterChip(selected = location == it, onClick = { location = it }, label = { Text(it) }) }
                    }
                }
                OutlinedTextField(
                    counted, { counted = it.take(20) },
                    label = { Text(stringResource(R.string.label_counted)) },
                    singleLine = true,
                    isError = countError,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("addCounted"),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = (name.isNotBlank() || sku.isNotBlank()) && !countError,
                onClick = {
                    onAdd(
                        NewItem(
                            sku = sku.trim(),
                            barcodes = Barcodes.split(code),
                            name = name.trim(),
                            location = location.trim(),
                            unit = "",
                            expected = null,
                            counted = (parsed as? Quantity.ParseResult.Ok)?.quantity,
                        ),
                    )
                },
                modifier = Modifier.testTag("confirmAdd"),
            ) { Text(stringResource(R.string.action_add)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun ImportDialog(state: ImportState, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = { if (state !is ImportState.Running) onDismiss() },
        title = { Text(stringResource(R.string.import_title)) },
        text = {
            when (state) {
                ImportState.Running -> Text(stringResource(R.string.import_running))
                is ImportState.Failed -> Text(importErrorText(state.reason, state.line))
                is ImportState.Done -> Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("importResult")) {
                    Text(pluralStringResource(R.plurals.import_added, state.result.added, state.result.added))
                    if (state.result.updated > 0) Text(pluralStringResource(R.plurals.import_updated, state.result.updated, state.result.updated))
                    val problems = state.result.problems
                    if (problems.isNotEmpty()) {
                        Text(pluralStringResource(R.plurals.import_skipped, problems.size, problems.size), color = MaterialTheme.colorScheme.error)
                        problems.take(8).forEach { Text(problemText(it), style = MaterialTheme.typography.bodySmall) }
                        if (problems.size > 8) Text("…", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            if (state !is ImportState.Running) TextButton(onClick = onDismiss, modifier = Modifier.testTag("importOk")) { Text(stringResource(R.string.action_ok)) }
        },
    )
}

@Composable
private fun importErrorText(reason: ImportException.Reason, line: Int): String = when (reason) {
    ImportException.Reason.TOO_LARGE -> stringResource(R.string.import_error_too_large)
    ImportException.Reason.EMPTY -> stringResource(R.string.import_error_empty)
    ImportException.Reason.UNCLOSED_QUOTE -> stringResource(R.string.import_error_quote, line)
    ImportException.Reason.NO_KNOWN_COLUMNS -> stringResource(R.string.import_error_columns)
    ImportException.Reason.NO_NAME_OR_SKU_COLUMN -> stringResource(R.string.import_error_name_column)
    ImportException.Reason.TOO_MANY_ROWS -> stringResource(R.string.import_error_rows)
    ImportException.Reason.BAD_FILE -> stringResource(R.string.import_error_file)
}

@Composable
private fun problemText(problem: ImportProblem): String {
    val reason = when (problem.kind) {
        ImportProblem.Kind.NO_NAME_OR_SKU -> stringResource(R.string.problem_no_name)
        ImportProblem.Kind.BAD_NUMBER -> stringResource(R.string.problem_number)
        ImportProblem.Kind.TOO_MANY_DECIMALS -> stringResource(R.string.problem_decimals)
        ImportProblem.Kind.NEGATIVE_COST -> stringResource(R.string.problem_negative_cost)
        ImportProblem.Kind.TOO_LONG -> stringResource(R.string.problem_too_long)
        ImportProblem.Kind.DUPLICATE -> stringResource(R.string.problem_duplicate)
    }
    return stringResource(R.string.problem_line, problem.line, reason)
}
