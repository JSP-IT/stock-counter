package fi.jspit.stockcounter.suite

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.net.URI
import java.net.URLDecoder

/** The OpenID Connect client and Equipment Checkout's inventory API against a fake server. org.json needs Robolectric. */
@RunWith(AndroidJUnit4::class)
class SuiteClientTest {
    private var now = 1_000_000L
    private val transport = FakeTransport()
    private val oidc = OidcClient(transport) { now }
    private val api = EquipmentApi(transport)

    private fun form(body: String?): Map<String, String> = body.orEmpty().split('&').associate {
        val (k, v) = it.split('=', limit = 2)
        k to URLDecoder.decode(v, "UTF-8")
    }

    private fun query(url: String) = form(URI(url).rawQuery)

    @Test
    fun `discovery reads the endpoints and checks the issuer`() {
        transport.handler = { json(200, discovery) }
        val endpoints = oidc.discover("$ISSUER/")
        assertEquals("$ISSUER/protocol/openid-connect/token", endpoints.token)
        assertEquals("$ISSUER/.well-known/openid-configuration", transport.requests.single().url)

        transport.handler = { json(200, discovery.replace("\"issuer\":\"$ISSUER\"", "\"issuer\":\"https://evil.example.com\"")) }
        expect<SuiteException.BadAnswer> { oidc.discover(ISSUER) }
        transport.handler = { json(200, discovery.replace("https://auth.example.com/realms/jsp-suite/protocol", "http://auth.example.com/realms/jsp-suite/protocol")) }
        expect<SuiteException.BadAnswer> { oidc.discover(ISSUER) }
    }

    @Test
    fun `the sign-in address asks for a code with PKCE S256`() {
        val endpoints = OidcEndpoints(ISSUER, "$ISSUER/protocol/openid-connect/auth", "$ISSUER/protocol/openid-connect/token")
        val url = oidc.authorizationUrl(endpoints, "stock-counter", "fi.jspit.stockcounter:/oauth2redirect", "openid profile email", "challenge-1", "state-1")
        val q = query(url)
        assertTrue(url.startsWith("$ISSUER/protocol/openid-connect/auth?"))
        assertEquals("code", q["response_type"])
        assertEquals("stock-counter", q["client_id"])
        assertEquals("fi.jspit.stockcounter:/oauth2redirect", q["redirect_uri"])
        assertEquals("openid profile email", q["scope"])
        assertEquals("S256", q["code_challenge_method"])
        assertEquals("challenge-1", q["code_challenge"])
        assertEquals("state-1", q["state"])
        assertFalse(url.contains("+"))
    }

    @Test
    fun `the code is exchanged for tokens and the tokens are refreshed`() {
        transport.handler = { json(200, """{"access_token":"access-1","token_type":"Bearer","expires_in":300,"refresh_token":"refresh-1"}""") }
        val tokens = oidc.exchange("$ISSUER/token", "stock-counter", "fi.jspit.stockcounter:/oauth2redirect", "code-1", "verifier-1")
        assertEquals(Tokens("access-1", "refresh-1", now + 300_000), tokens)
        val sent = form(transport.requests.single().body)
        assertEquals("authorization_code", sent["grant_type"])
        assertEquals("code-1", sent["code"])
        assertEquals("verifier-1", sent["code_verifier"])
        assertEquals("application/x-www-form-urlencoded", transport.requests.single().headers["Content-Type"])

        // Without a new refresh token the old one is kept.
        transport.handler = { json(200, """{"access_token":"access-2","token_type":"bearer","expires_in":60}""") }
        assertEquals(Tokens("access-2", "refresh-1", now + 60_000), oidc.refresh("$ISSUER/token", "stock-counter", "refresh-1"))

        transport.handler = { json(400, """{"error":"invalid_grant"}""") }
        expect<SuiteException.SignInNeeded> { oidc.refresh("$ISSUER/token", "stock-counter", "refresh-1") }
        transport.handler = { json(200, """{"access_token":"x","token_type":"mac"}""") }
        expect<SuiteException.BadAnswer> { oidc.exchange("$ISSUER/token", "stock-counter", "r", "c", "v") }
    }

    private fun item(id: String, tag: String, onLoan: Boolean = false) =
        """{"id":"$id","assetTag":"$tag","name":"Item $tag","location":"Storage room","onLoan":$onLoan,"missing":false,"codes":["$CHECKOUT/equipment/$id","$tag"]}"""

    @Test
    fun `the items are downloaded page by page`() {
        val a = "6f1c5d2a-0b7e-4c1f-9a51-3d2e8b7c4a10"
        val b = "0d3a8f61-2c4b-4e7a-8f90-1b2c3d4e5f60"
        transport.handler = { request ->
            if ("cursor=" in request.url) {
                json(200, """{"items":[${item(b, "DEMO-ST-01", onLoan = true)}],"nextCursor":null,"nextAfter":null}""")
            } else {
                json(200, """{"items":[${item(a, "DEMO-TL-01")}],"nextCursor":"c 1","nextAfter":"$a"}""")
            }
        }
        val items = api.items(CHECKOUT, "token-1", "Storage room")
        assertEquals(listOf(a, b), items.map { it.id })
        assertTrue(items[1].onLoan)
        assertEquals(listOf("$CHECKOUT/equipment/$a", "DEMO-TL-01"), items[0].codes)
        val first = transport.requests[0]
        assertEquals("$CHECKOUT/api/v1/inventory/items?limit=500&location=Storage%20room", first.url)
        assertEquals("Bearer token-1", first.headers["Authorization"])
        assertTrue(transport.requests[1].url.endsWith("&cursor=c%201"))
    }

    @Test
    fun `a count is sent with its Idempotency-Key`() {
        transport.handler = { json(201, """{"id":"c-1","url":"$CHECKOUT/inventory/c-1","totals":{"markedMissing":1}}""") }
        val payload = CountPayload("2026-12-13T10:00:00Z", "Storage room", listOf("a"), listOf("b"), listOf("c"), listOf("OLD-77"))
        val sent = api.send(CHECKOUT, "token-1", payload, "key-1")
        assertEquals(SentCount("c-1", "$CHECKOUT/inventory/c-1", 1), sent)
        val request = transport.requests.single()
        assertEquals("POST", request.method)
        assertEquals("$CHECKOUT/api/v1/inventory/counts", request.url)
        assertEquals("key-1", request.headers["Idempotency-Key"])
        val body = JSONObject(request.body!!)
        assertEquals("stock-counter", body.getString("app"))
        assertEquals("2026-12-13T10:00:00Z", body.getString("countedAt"))
        assertEquals("b", body.getJSONArray("missing").getString(0))
        assertEquals("OLD-77", body.getJSONArray("unknown").getString(0))
    }

    @Test
    fun `errors follow the interoperability standard`() {
        val payload = CountPayload("2026-12-13T10:00:00Z", "", listOf("a"), emptyList(), emptyList(), emptyList())
        transport.handler = { json(401, """{"error":"unauthorized","message":"Sign in"}""") }
        expect<SuiteException.SignInNeeded> { api.send(CHECKOUT, "t", payload, "k") }
        transport.handler = { json(403, """{"error":"forbidden","message":"No"}""") }
        expect<SuiteException.Forbidden> { api.send(CHECKOUT, "t", payload, "k") }
        transport.handler = { json(422, """{"error":"validation","message":"Check the count."}""") }
        val e = expect<SuiteException.Server> { api.send(CHECKOUT, "t", payload, "k") }
        assertEquals(422, e.status)
        assertEquals("validation", e.code)
        assertEquals("Check the count.", e.detail)
        transport.handler = { json(200, "<html>proxy</html>") }
        expect<SuiteException.BadAnswer> { api.items(CHECKOUT, "t", "") }
        transport.handler = { json(502, "Bad gateway") }
        val gateway = expect<SuiteException.Server> { api.items(CHECKOUT, "t", "") }
        assertEquals("", gateway.detail)
    }

    private inline fun <reified T : Throwable> expect(block: () -> Unit): T {
        try {
            block()
        } catch (e: Throwable) {
            if (e is T) return e
            throw e
        }
        fail("Expected ${T::class.simpleName}")
        throw AssertionError()
    }
}
