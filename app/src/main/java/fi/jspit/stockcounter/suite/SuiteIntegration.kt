package fi.jspit.stockcounter.suite

import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

/** How the app signs in to Equipment Checkout. */
enum class SignInMethod {
    /** The person's own account in JSP-IT Business Suite, through the browser. */
    SUITE,

    /** An API token made in Equipment Checkout (with write access). */
    API_TOKEN,
}

/** The addresses of the integration. [issuer] is the suite's sign-in address; unused with an API token. */
data class SuiteConfig(val equipmentUrl: String, val method: SignInMethod, val issuer: String)

/** Why a sign-in did not finish. */
enum class SignInProblem { CANCELLED, EXPIRED, REFUSED, UNREACHABLE, FAILED }

/** The state of the integration as the screens show it. [config] is null when it has not been set up. */
data class SuiteState(
    val config: SuiteConfig? = null,
    val signedIn: Boolean = false,
    val signingIn: Boolean = false,
    val problem: SignInProblem? = null,
)

/**
 * Counting equipment from JSP-IT Business Suite. It is off until the addresses are entered. Sign-in uses OpenID
 * Connect with PKCE in the system browser; the tokens are kept encrypted with a key in the Android Keystore
 * ([secrets]) and are never logged or shown. With an API token, the token is kept the same way.
 */
class SuiteIntegration(
    private val prefs: SharedPreferences,
    private val secrets: SecureStore,
    transport: HttpTransport,
    private val clock: () -> Long = System::currentTimeMillis,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val oidc = OidcClient(transport, clock)
    val api = EquipmentApi(transport)
    private val lock = Any()
    private val mutableState = MutableStateFlow(SuiteState(config = readConfig(), signedIn = hasCredentials()))

    val state: StateFlow<SuiteState> = mutableState.asStateFlow()

    val config: SuiteConfig? get() = mutableState.value.config

    /** Saves the addresses. Changing them signs out. [apiToken] is kept when the method is [SignInMethod.API_TOKEN]. */
    fun configure(config: SuiteConfig, apiToken: String?) = synchronized(lock) {
        val previous = readConfig()
        if (previous != config) secrets.forget(TOKENS, PENDING, API_TOKEN)
        prefs.edit {
            putString(KEY_EQUIPMENT, config.equipmentUrl)
            putString(KEY_METHOD, config.method.name)
            putString(KEY_ISSUER, config.issuer)
        }
        if (config.method == SignInMethod.API_TOKEN) {
            secrets.forget(TOKENS, PENDING)
            if (!apiToken.isNullOrBlank()) secrets.put(API_TOKEN, apiToken.trim())
        } else {
            secrets.forget(API_TOKEN)
        }
        publish()
    }

    /** Turns the integration off and forgets the addresses and every token. */
    fun remove() = synchronized(lock) {
        secrets.forget(TOKENS, PENDING, API_TOKEN)
        prefs.edit { clear() }
        publish()
    }

    /** Forgets the tokens on the phone. The browser may still be signed in to the suite. */
    fun signOut() = synchronized(lock) {
        secrets.forget(TOKENS, PENDING)
        publish()
    }

    /**
     * Starts signing in: reads the suite's sign-in endpoints and returns the address to open in the browser. The
     * PKCE verifier and the state are kept (encrypted) for ten minutes for the redirect back to the app.
     */
    fun beginSignIn(): String {
        val config = config ?: throw SuiteException.BadAnswer()
        val endpoints = rethrowIo { oidc.discover(config.issuer) }
        val verifier = Pkce.verifier()
        val state = Pkce.randomToken(16)
        val pending = JSONObject()
            .put("state", state)
            .put("verifier", verifier)
            .put("token", endpoints.token)
            .put("created", clock())
        synchronized(lock) { secrets.put(PENDING, pending.toString()) }
        mutableState.value = mutableState.value.copy(problem = null)
        return oidc.authorizationUrl(endpoints, CLIENT_ID, REDIRECT_URI, SCOPE, Pkce.challenge(verifier), state)
    }

    /** Handles the browser's redirect back to the app (the query of [REDIRECT_URI]) in the background. */
    fun onRedirect(code: String?, state: String?, error: String?) {
        mutableState.value = mutableState.value.copy(signingIn = true, problem = null)
        scope.launch {
            val problem = try {
                completeSignIn(code, state, error)
                null
            } catch (e: SuiteException.Unreachable) {
                SignInProblem.UNREACHABLE
            } catch (e: SuiteException.SignInNeeded) {
                SignInProblem.REFUSED
            } catch (e: SignInEnded) {
                e.problem
            } catch (e: SuiteException) {
                SignInProblem.FAILED
            } catch (e: RuntimeException) {
                SignInProblem.FAILED
            }
            synchronized(lock) {
                mutableState.value = SuiteState(readConfig(), hasCredentials(), signingIn = false, problem = problem)
            }
        }
    }

    /** Exchanges the code for tokens when the redirect answers the sign-in this app started. */
    fun completeSignIn(code: String?, state: String?, error: String?) {
        val config = config
        val pending = synchronized(lock) {
            val text = secrets.get(PENDING)
            secrets.forget(PENDING)
            text
        }?.let { runCatching { JSONObject(it) }.getOrNull() } ?: throw SignInEnded(SignInProblem.EXPIRED)
        if (state == null || state != pending.text("state")) throw SignInEnded(SignInProblem.EXPIRED)
        if (clock() - pending.optLong("created") > PENDING_MILLIS) throw SignInEnded(SignInProblem.EXPIRED)
        if (!error.isNullOrEmpty()) throw SignInEnded(if (error == "access_denied") SignInProblem.CANCELLED else SignInProblem.FAILED)
        if (code.isNullOrEmpty()) throw SignInEnded(SignInProblem.FAILED)
        val tokens = rethrowIo { oidc.exchange(pending.text("token"), CLIENT_ID, REDIRECT_URI, code, pending.text("verifier")) }
        synchronized(lock) {
            // The addresses were changed during the exchange: these tokens belong to the earlier ones.
            if (readConfig() != config) throw SignInEnded(SignInProblem.EXPIRED)
            saveTokens(tokens, pending.text("token"))
            publish()
        }
    }

    fun clearProblem() {
        mutableState.value = mutableState.value.copy(problem = null)
    }

    /**
     * A valid access token for the Equipment Checkout at [equipmentUrl]: the API token, or the suite's access token, refreshed when it
     * expires within 30 seconds. Throws [SuiteException.SignInNeeded] when the person has to sign in again,
     * and [SuiteException.AddressChanged] when the credentials were given for another address: they never go to an
     * address they were not given for.
     */
    fun accessToken(equipmentUrl: String): String = synchronized(lock) {
        val config = readConfig() ?: throw SuiteException.SignInNeeded()
        if (config.equipmentUrl != equipmentUrl) throw SuiteException.AddressChanged(equipmentUrl)
        if (config.method == SignInMethod.API_TOKEN) return@synchronized secrets.get(API_TOKEN) ?: throw SuiteException.SignInNeeded()
        val stored = secrets.get(TOKENS)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: throw signedOut()
        val access = stored.text("access")
        if (access.isNotEmpty() && stored.optLong("expires") - EXPIRY_MARGIN > clock()) return@synchronized access
        val refresh = stored.text("refresh").ifEmpty { null } ?: throw signedOut()
        val tokens = try {
            rethrowIo { oidc.refresh(stored.text("endpoint"), CLIENT_ID, refresh) }
        } catch (e: SuiteException.SignInNeeded) {
            throw signedOut()
        }
        saveTokens(tokens, stored.text("endpoint"))
        tokens.accessToken
    }

    /** Called when Equipment Checkout refuses the token: the person has to sign in again. */
    fun tokenRefused() = synchronized(lock) {
        if (readConfig()?.method == SignInMethod.SUITE) secrets.forget(TOKENS)
        publish()
    }

    private fun signedOut(): SuiteException.SignInNeeded {
        secrets.forget(TOKENS)
        publish()
        return SuiteException.SignInNeeded()
    }

    private fun saveTokens(tokens: Tokens, endpoint: String) {
        val json = JSONObject()
            .put("access", tokens.accessToken)
            .put("refresh", tokens.refreshToken ?: "")
            .put("expires", tokens.expiresAt)
            .put("endpoint", endpoint)
        secrets.put(TOKENS, json.toString())
    }

    private fun publish() {
        mutableState.value = mutableState.value.copy(config = readConfig(), signedIn = hasCredentials())
    }

    private fun readConfig(): SuiteConfig? {
        val equipment = prefs.getString(KEY_EQUIPMENT, null) ?: return null
        val method = prefs.getString(KEY_METHOD, null)?.let { runCatching { SignInMethod.valueOf(it) }.getOrNull() } ?: return null
        return SuiteConfig(equipment, method, prefs.getString(KEY_ISSUER, null).orEmpty())
    }

    private fun hasCredentials(): Boolean = when (readConfig()?.method) {
        SignInMethod.API_TOKEN -> secrets.get(API_TOKEN) != null
        SignInMethod.SUITE -> secrets.get(TOKENS) != null
        null -> false
    }

    /** A sign-in that ended without tokens. */
    class SignInEnded(val problem: SignInProblem) : SuiteException("sign-in ended")

    companion object {
        /** The suite's public client for this app (Keycloak), with PKCE S256 and the Equipment Checkout audience. */
        const val CLIENT_ID = "stock-counter"
        const val REDIRECT_SCHEME = "fi.jspit.stockcounter"
        const val REDIRECT_URI = "$REDIRECT_SCHEME:/oauth2redirect"
        const val SCOPE = "openid profile email"

        private const val PENDING_MILLIS = 10 * 60 * 1000L
        private const val EXPIRY_MARGIN = 30 * 1000L
        private const val KEY_EQUIPMENT = "equipment_url"
        private const val KEY_METHOD = "method"
        private const val KEY_ISSUER = "issuer"
        private const val TOKENS = "tokens"
        private const val PENDING = "pending"
        private const val API_TOKEN = "api_token"
    }
}

/** Runs [block], turning network errors into [SuiteException.Unreachable]. */
internal inline fun <T> rethrowIo(block: () -> T): T = try {
    block()
} catch (e: java.io.IOException) {
    throw SuiteException.Unreachable(e)
}
