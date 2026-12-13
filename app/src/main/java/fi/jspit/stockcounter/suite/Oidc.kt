package fi.jspit.stockcounter.suite

import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** Proof Key for Code Exchange (RFC 7636) with S256, and the random values of an authorization request. */
object Pkce {
    private val random = SecureRandom()

    /** A random URL-safe string made of [bytes] random bytes. */
    fun randomToken(bytes: Int = 32): String {
        val b = ByteArray(bytes)
        random.nextBytes(b)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b)
    }

    /** A code verifier: 43 characters from 32 random bytes. */
    fun verifier(): String = randomToken(32)

    /** The S256 code challenge of a verifier. */
    fun challenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }
}

/** The endpoints of an OpenID Connect provider, from its discovery document. */
data class OidcEndpoints(val issuer: String, val authorization: String, val token: String)

/** Tokens from the provider. [expiresAt] is in milliseconds since the epoch. */
data class Tokens(val accessToken: String, val refreshToken: String?, val expiresAt: Long)

/**
 * OpenID Connect for a public client on a phone (RFC 8252): the authorization code flow with PKCE in the system
 * browser, the code exchanged for tokens, and the tokens refreshed. Only HTTPS endpoints are used.
 */
class OidcClient(private val transport: HttpTransport, private val clock: () -> Long = System::currentTimeMillis) {
    /** Reads the discovery document of [issuer] and checks that it belongs to it. */
    fun discover(issuer: String): OidcEndpoints {
        val base = issuer.trimEnd('/')
        val json = transport.send(HttpRequest("GET", "$base/.well-known/openid-configuration", mapOf("Accept" to "application/json"))).json()
        val authorization = json.text("authorization_endpoint")
        val token = json.text("token_endpoint")
        if (json.text("issuer").trimEnd('/') != base || !Addresses.isHttps(authorization) || !Addresses.isHttps(token)) {
            throw SuiteException.BadAnswer()
        }
        return OidcEndpoints(base, authorization, token)
    }

    /** The address that starts the sign-in in the browser. */
    fun authorizationUrl(endpoints: OidcEndpoints, clientId: String, redirectUri: String, scope: String, challenge: String, state: String): String {
        val params = listOf(
            "response_type" to "code",
            "client_id" to clientId,
            "redirect_uri" to redirectUri,
            "scope" to scope,
            "state" to state,
            "code_challenge" to challenge,
            "code_challenge_method" to "S256",
        )
        val separator = if (endpoints.authorization.contains('?')) "&" else "?"
        return endpoints.authorization + separator + params.joinToString("&") { (k, v) -> "$k=${encode(v)}" }
    }

    /** Exchanges the authorization code for tokens. */
    fun exchange(tokenEndpoint: String, clientId: String, redirectUri: String, code: String, verifier: String): Tokens =
        tokens(
            tokenEndpoint,
            listOf(
                "grant_type" to "authorization_code",
                "code" to code,
                "redirect_uri" to redirectUri,
                "client_id" to clientId,
                "code_verifier" to verifier,
            ),
            previousRefresh = null,
        )

    /** Gets a new access token with the refresh token. */
    fun refresh(tokenEndpoint: String, clientId: String, refreshToken: String): Tokens =
        tokens(tokenEndpoint, listOf("grant_type" to "refresh_token", "refresh_token" to refreshToken, "client_id" to clientId), refreshToken)

    private fun tokens(endpoint: String, form: List<Pair<String, String>>, previousRefresh: String?): Tokens {
        val response = transport.send(
            HttpRequest(
                "POST",
                endpoint,
                mapOf("Content-Type" to "application/x-www-form-urlencoded", "Accept" to "application/json"),
                form.joinToString("&") { (k, v) -> "$k=${encode(v)}" },
            ),
        )
        // A refused code or refresh token (400 invalid_grant) means signing in again.
        if (response.status == 400 || response.status == 401) throw SuiteException.SignInNeeded()
        val json: JSONObject = response.json()
        val access = json.text("access_token")
        if (access.isEmpty() || !json.text("token_type").equals("bearer", ignoreCase = true)) throw SuiteException.BadAnswer()
        val expiresIn = json.optLong("expires_in", 300L).coerceIn(30L, 24 * 3600L)
        val refresh = json.text("refresh_token").ifEmpty { previousRefresh }
        return Tokens(access, refresh, clock() + expiresIn * 1000)
    }
}
