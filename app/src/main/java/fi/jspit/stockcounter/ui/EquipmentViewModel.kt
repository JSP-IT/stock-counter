package fi.jspit.stockcounter.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fi.jspit.stockcounter.data.EquipmentCount
import fi.jspit.stockcounter.data.EquipmentRepository
import fi.jspit.stockcounter.data.EquipmentScan
import fi.jspit.stockcounter.suite.SignInMethod
import fi.jspit.stockcounter.suite.SuiteException
import fi.jspit.stockcounter.suite.SuiteIntegration
import fi.jspit.stockcounter.suite.SuiteState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import java.io.IOException

/** The equipment count once it has been read from the database; [count] is null when there is none. */
data class LoadedCount(val count: EquipmentCount?)

enum class EquipmentWork { NONE, SIGNING_IN, DOWNLOADING, SENDING }

/** Why talking to the suite or Equipment Checkout failed, for a message that says what to do. */
sealed interface EquipmentProblem {
    /** No network, or the server did not answer. Nothing was lost. */
    data object Unreachable : EquipmentProblem

    /** The sign-in has expired or the token was refused. */
    data class SignIn(val method: SignInMethod) : EquipmentProblem

    /** The account or token may not do this. */
    data object Forbidden : EquipmentProblem

    /** Equipment Checkout refused the request, with its message. */
    data class Refused(val status: Int, val message: String) : EquipmentProblem

    /** The count was made at [address], and the app now uses another one. The count was not sent anywhere. */
    data class AddressChanged(val address: String) : EquipmentProblem

    /** The answer did not come from Equipment Checkout or the suite: the addresses may be wrong. */
    data object BadAnswer : EquipmentProblem

    /** The phone has no browser for signing in. */
    data object NoBrowser : EquipmentProblem
}

class EquipmentViewModel(private val repository: EquipmentRepository, private val suite: SuiteIntegration) : ViewModel() {
    /** Null while loading. */
    val count: StateFlow<LoadedCount?> =
        repository.current.map { LoadedCount(it) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val suiteState: StateFlow<SuiteState> get() = suite.state

    private val mutableWork = MutableStateFlow(EquipmentWork.NONE)
    val work: StateFlow<EquipmentWork> = mutableWork.asStateFlow()

    private val mutableProblem = MutableStateFlow<EquipmentProblem?>(null)
    val problem: StateFlow<EquipmentProblem?> = mutableProblem.asStateFlow()

    private val mutableScan = MutableStateFlow<EquipmentScan?>(null)
    val scan: StateFlow<EquipmentScan?> = mutableScan.asStateFlow()

    /** Gets the sign-in address of the suite and gives it to [open], which opens the browser. */
    fun signIn(open: (String) -> Boolean) = launchWork(EquipmentWork.SIGNING_IN) {
        suite.clearProblem()
        val url = suite.beginSignIn()
        val opened = withContext(Dispatchers.Main) { open(url) }
        if (!opened) mutableProblem.value = EquipmentProblem.NoBrowser
    }

    /** Downloads the items to count and starts a new count with them. */
    fun download(location: String) = launchWork(EquipmentWork.DOWNLOADING) {
        val config = suite.config ?: return@launchWork
        val items = suite.api.items(config.equipmentUrl, suite.accessToken(config.equipmentUrl), location)
        repository.start(config.equipmentUrl, location, items)
        mutableScan.value = null
    }

    /**
     * Sends the result to the address it was counted from, and nowhere else: when the address has been changed, the
     * count stays on the phone unsent. A retry sends the same request with the same Idempotency-Key.
     */
    fun send() = launchWork(EquipmentWork.SENDING) {
        val count = repository.currentNow() ?: return@launchWork
        if (count.sent) return@launchWork
        val config = suite.config
        if (config != null && config.equipmentUrl != count.equipmentUrl) throw SuiteException.AddressChanged(count.equipmentUrl)
        val (payload, key) = repository.prepareSend() ?: return@launchWork
        val sent = suite.api.send(count.equipmentUrl, suite.accessToken(count.equipmentUrl), payload, key)
        repository.markSent(sent.id, sent.url)
    }

    /** Looks up a scanned code; [feedback] gets the result for the sound and vibration. */
    fun onCode(code: String, feedback: (EquipmentScan?) -> Unit = {}) {
        viewModelScope.launch {
            val result = repository.scan(code)
            mutableScan.value = result
            feedback(result)
        }
    }

    fun setFound(itemId: String, found: Boolean) {
        viewModelScope.launch { repository.setFound(itemId, found) }
    }

    fun removeUnknown(code: String) {
        viewModelScope.launch { repository.removeUnknown(code) }
    }

    fun clearScan() {
        mutableScan.value = null
    }

    fun dismissProblem() {
        mutableProblem.value = null
    }

    /** Removes the count from the phone. */
    fun discard() {
        viewModelScope.launch {
            repository.discard()
            mutableScan.value = null
        }
    }

    private fun launchWork(work: EquipmentWork, block: suspend () -> Unit) {
        if (mutableWork.value != EquipmentWork.NONE) return
        mutableWork.value = work
        mutableProblem.value = null
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { block() }
            } catch (e: SuiteException) {
                mutableProblem.value = problemOf(e)
            } catch (e: IOException) {
                mutableProblem.value = EquipmentProblem.Unreachable
            } catch (e: JSONException) {
                mutableProblem.value = EquipmentProblem.BadAnswer
            } finally {
                mutableWork.value = EquipmentWork.NONE
            }
        }
    }

    private fun problemOf(e: SuiteException): EquipmentProblem = when (e) {
        is SuiteException.Unreachable -> EquipmentProblem.Unreachable
        is SuiteException.SignInNeeded -> {
            suite.tokenRefused()
            EquipmentProblem.SignIn(suite.config?.method ?: SignInMethod.SUITE)
        }
        is SuiteException.Forbidden -> EquipmentProblem.Forbidden
        is SuiteException.Server -> EquipmentProblem.Refused(e.status, e.detail)
        is SuiteException.AddressChanged -> EquipmentProblem.AddressChanged(e.address)
        else -> EquipmentProblem.BadAnswer
    }
}
