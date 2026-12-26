package fi.jspit.stockcounter.suite

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI

/** An HTTP request of the suite integration. Bodies are text: JSON or a form. */
data class HttpRequest(
    val method: String,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val body: String? = null,
)

data class HttpResponse(val status: Int, val body: String)

/** Sends requests. Throws [IOException] when the server cannot be reached. Tests replace it. */
fun interface HttpTransport {
    fun send(request: HttpRequest): HttpResponse
}

/**
 * The integration's errors. Their messages never contain tokens, codes or other secrets, and nothing is logged.
 */
sealed class SuiteException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** No network, a timeout, or a certificate the phone does not trust. */
    class Unreachable(cause: Throwable) : SuiteException("unreachable", cause)

    /** The sign-in has expired or the token was refused: sign in again (or check the API token). */
    class SignInNeeded : SuiteException("sign in needed")

    /** The person or token has no access to what was asked. */
    class Forbidden : SuiteException("forbidden")

    /** The server answered with an error: its `error` code and `message`, as the interoperability standard has them. */
    class Server(val status: Int, val code: String, val detail: String) : SuiteException("HTTP $status $code")

    /**
     * The sign-in or token is for another Equipment Checkout than [address], where the request would go. It is
     * never sent there.
     */
    class AddressChanged(val address: String) : SuiteException("another address is configured")

    /** The answer was not what the app expected. */
    class BadAnswer : SuiteException("unexpected answer")
}

/** HTTPS requests with [HttpURLConnection], with time limits and without following redirects. */
class UrlConnectionTransport(private val timeoutMillis: Int = 20_000) : HttpTransport {
    override fun send(request: HttpRequest): HttpResponse {
        val connection = URI.create(request.url).toURL().openConnection() as HttpURLConnection
        try {
            connection.requestMethod = request.method
            connection.connectTimeout = timeoutMillis
            connection.readTimeout = timeoutMillis
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            request.headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            val body = request.body
            if (body != null) {
                val bytes = body.toByteArray(Charsets.UTF_8)
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { it.write(bytes) }
            }
            val status = connection.responseCode
            val stream = if (status >= 400) connection.errorStream else connection.inputStream
            return HttpResponse(status, stream?.use { readLimited(it) }.orEmpty())
        } catch (e: IllegalArgumentException) {
            throw IOException("invalid address", e)
        } finally {
            connection.disconnect()
        }
    }

    private fun readLimited(input: InputStream): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            if (out.size() > MAX_ANSWER) throw IOException("answer too large")
        }
        return out.toString("UTF-8")
    }

    private companion object {
        const val MAX_ANSWER = 32 * 1024 * 1024
    }
}

/** The JSON of a successful answer, or the matching [SuiteException]. */
internal fun HttpResponse.json(): JSONObject {
    if (status in 200..299) {
        return runCatching { JSONObject(body) }.getOrElse { throw SuiteException.BadAnswer() }
    }
    if (status == 401) throw SuiteException.SignInNeeded()
    if (status == 403) throw SuiteException.Forbidden()
    val problem = runCatching { JSONObject(body) }.getOrNull()
    throw SuiteException.Server(status, problem?.text("error").orEmpty(), problem?.text("message").orEmpty())
}

/** A string member; "" when it is missing or null. */
internal fun JSONObject.text(name: String): String = if (isNull(name)) "" else optString(name)

/** Encodes a query or form value: spaces as %20. */
internal fun encode(value: String): String = java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")

/** Addresses of the suite and Equipment Checkout: HTTPS only. */
object Addresses {
    /**
     * The address as the app keeps it: https, without a trailing slash, query or fragment. A missing scheme means
     * https. Null when the text is not such an address.
     */
    fun normalize(text: String): String? {
        var t = text.trim().trimEnd('/')
        if (t.isEmpty() || t.any { it.isWhitespace() }) return null
        if (!t.contains("://")) t = "https://$t"
        val uri = runCatching { URI(t) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank()) return null
        if (uri.rawQuery != null || uri.rawFragment != null || uri.rawUserInfo != null) return null
        return t
    }

    fun isHttps(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        return uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
    }
}
