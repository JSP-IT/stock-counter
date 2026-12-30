package fi.jspit.stockcounter.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fi.jspit.stockcounter.csv.ExportOptions
import fi.jspit.stockcounter.csv.ImportException
import fi.jspit.stockcounter.csv.ProductImport
import fi.jspit.stockcounter.csv.ReportExport
import fi.jspit.stockcounter.data.CountChange
import fi.jspit.stockcounter.data.ImportResult
import fi.jspit.stockcounter.data.InventoryRepository
import fi.jspit.stockcounter.data.NewItem
import fi.jspit.stockcounter.data.SessionProgress
import fi.jspit.stockcounter.model.BarcodeIndex
import fi.jspit.stockcounter.model.Item
import fi.jspit.stockcounter.model.ItemStatus
import fi.jspit.stockcounter.model.Quantity
import fi.jspit.stockcounter.model.Session
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.OutputStream

class SessionsViewModel(private val repository: InventoryRepository) : ViewModel() {
    /** Null while loading. */
    val sessions: StateFlow<List<SessionProgress>?> =
        repository.sessions.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun create(name: String, onCreated: (Long) -> Unit) {
        viewModelScope.launch { onCreated(repository.createSession(name)) }
    }

    /** Creates a session with the example product list, for trying the app. */
    fun createExample(name: String, csv: ByteArray, onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            val id = repository.createSession(name)
            val parsed = withContext(Dispatchers.Default) { ProductImport.parse(csv) }
            repository.importProducts(id, parsed)
            onCreated(id)
        }
    }
}

enum class StatusFilter { ALL, NOT_COUNTED, DIFFERENCES }

data class ItemFilter(val query: String = "", val location: String? = null, val status: StatusFilter = StatusFilter.ALL)

/** The list on the counting screen. */
data class CountListState(
    val items: List<Item>,
    val visible: List<Item>,
    val locations: List<String>,
    val index: BarcodeIndex,
) {
    val counted get() = items.count { it.counted != null }
}

/** What the last scan found. */
sealed interface ScanResult {
    val code: String

    /** One product; [added] tells whether the scan added one to its count. */
    data class Found(override val code: String, val itemId: Long, val added: Boolean) : ScanResult

    /** Several products have the code (for example in several locations); the user chooses. */
    data class Several(override val code: String, val itemIds: List<Long>) : ScanResult

    /** No product has the code. */
    data class Unknown(override val code: String) : ScanResult
}

sealed interface ImportState {
    data object Running : ImportState
    data class Done(val result: ImportResult) : ImportState
    data class Failed(val reason: ImportException.Reason, val line: Int) : ImportState
}

/** One counting session: shared by the counting, scanning and summary screens of the session. */
class SessionViewModel(
    private val repository: InventoryRepository,
    val sessionId: Long,
) : ViewModel() {
    val session: StateFlow<Session?> = repository.session(sessionId).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val itemsFlow = repository.items(sessionId)
    val items: StateFlow<List<Item>?> = itemsFlow.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _filter = MutableStateFlow(ItemFilter())
    val filter: StateFlow<ItemFilter> = _filter.asStateFlow()

    val list: StateFlow<CountListState?> = combine(itemsFlow, _filter) { items, filter -> listState(items, filter) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _scan = MutableStateFlow<ScanResult?>(null)
    val scan: StateFlow<ScanResult?> = _scan.asStateFlow()

    private val _import = MutableStateFlow<ImportState?>(null)
    val import: StateFlow<ImportState?> = _import.asStateFlow()

    /** The last change of a count, for undo: the item and its count before the change. */
    private var lastChange: Pair<Long, Quantity?>? = null
    private val countWrites = Mutex()
    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    fun setFilter(filter: ItemFilter) {
        _filter.value = filter
    }

    fun item(id: Long): Item? = items.value?.firstOrNull { it.id == id }

    fun setCounted(itemId: Long, counted: Quantity?) {
        viewModelScope.launch { changeCount(itemId) { repository.setCounted(itemId, counted) } }
    }

    fun addToCount(itemId: Long, delta: Quantity) {
        viewModelScope.launch { changeCount(itemId) { repository.addToCount(itemId, delta) } }
    }

    /**
     * Count changes run one at a time and in the order they were made. Each reads the stored count, so quick taps
     * and scans all count even before the screen has caught up.
     */
    private suspend fun changeCount(itemId: Long, change: suspend () -> CountChange?) = countWrites.withLock {
        val result = change()
        if (result != null && result.before != result.after) remember(itemId, result.before)
        result
    }

    fun setNote(itemId: Long, note: String) {
        if (item(itemId)?.note == note.trim()) return
        viewModelScope.launch { repository.setNote(itemId, note) }
    }

    fun undo() {
        viewModelScope.launch {
            countWrites.withLock {
                val (itemId, previous) = lastChange ?: return@withLock
                lastChange = null
                _canUndo.value = false
                repository.setCounted(itemId, previous)
            }
        }
    }

    private fun remember(itemId: Long, previous: Quantity?) {
        lastChange = itemId to previous
        _canUndo.value = true
    }

    /**
     * Handles a scanned or typed code. Products in the location chosen in the filter come first; when exactly one
     * product matches it is selected and, if [addOne], its count grows by one.
     */
    suspend fun onCode(code: String, addOne: Boolean): ScanResult {
        val state = list.filterNotNull().first()
        val matches = state.index.find(code)
        val location = _filter.value.location
        val preferred = if (location != null) matches.filter { it.location == location }.ifEmpty { matches } else matches
        val result = when (preferred.size) {
            0 -> ScanResult.Unknown(code)
            1 -> {
                val item = preferred.single()
                if (addOne && session.value?.isComplete != true) {
                    changeCount(item.id) { repository.addToCount(item.id, Quantity.ONE) }
                }
                ScanResult.Found(code, item.id, addOne)
            }
            else -> ScanResult.Several(code, preferred.map { it.id })
        }
        _scan.value = result
        return result
    }

    fun choose(code: String, itemId: Long, addOne: Boolean) {
        val item = item(itemId) ?: return
        if (addOne) addToCount(itemId, Quantity.ONE)
        _scan.value = ScanResult.Found(code, item.id, addOne)
    }

    fun clearScan() {
        _scan.value = null
    }

    fun importCsv(bytes: ByteArray) {
        _import.value = ImportState.Running
        viewModelScope.launch {
            _import.value = try {
                val parsed = withContext(Dispatchers.Default) { ProductImport.parse(bytes) }
                ImportState.Done(repository.importProducts(sessionId, parsed))
            } catch (e: ImportException) {
                ImportState.Failed(e.reason, e.line)
            }
        }
    }

    fun importFailed(reason: ImportException.Reason) {
        _import.value = ImportState.Failed(reason, 0)
    }

    fun dismissImport() {
        _import.value = null
    }

    fun addItem(item: NewItem, onAdded: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val id = repository.addItem(sessionId, item)
            _scan.value?.let { scan -> if (scan is ScanResult.Unknown) _scan.value = ScanResult.Found(scan.code, id, false) }
            onAdded(id)
        }
    }

    fun deleteItem(itemId: Long) {
        viewModelScope.launch { repository.deleteItem(itemId) }
    }

    fun rename(name: String, note: String) {
        viewModelScope.launch { repository.renameSession(sessionId, name, note) }
    }

    fun setComplete(complete: Boolean) {
        viewModelScope.launch { repository.setComplete(sessionId, complete) }
    }

    fun ensureExportId() {
        viewModelScope.launch { repository.ensureExportId(sessionId) }
    }

    fun delete(onDeleted: () -> Unit) {
        viewModelScope.launch {
            repository.deleteSession(sessionId)
            onDeleted()
        }
    }

    suspend fun export(options: ExportOptions, out: OutputStream) = withContext(Dispatchers.IO) {
        out.use { ReportExport.write(repository.itemsNow(sessionId), options, it) }
    }

    companion object {
        fun listState(items: List<Item>, filter: ItemFilter): CountListState {
            val index = BarcodeIndex(items)
            val query = filter.query.trim().lowercase()
            val byCode = if (query.isEmpty()) emptySet() else index.find(query).map { it.id }.toSet()
            val visible = items.filter { item ->
                (filter.location == null || item.location == filter.location) &&
                    when (filter.status) {
                        StatusFilter.ALL -> true
                        StatusFilter.NOT_COUNTED -> item.status == ItemStatus.NOT_COUNTED
                        StatusFilter.DIFFERENCES -> item.status.isDiscrepancy
                    } &&
                    (
                        query.isEmpty() || item.id in byCode || item.name.lowercase().contains(query) ||
                            item.sku.lowercase().contains(query) || item.barcodes.any { it.lowercase().contains(query) }
                        )
            }
            val locations = items.map { it.location }.filter { it.isNotBlank() }.distinct().sortedBy { it.lowercase() }
            return CountListState(items, visible, locations, index)
        }
    }
}
