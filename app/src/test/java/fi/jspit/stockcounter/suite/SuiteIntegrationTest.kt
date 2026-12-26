package fi.jspit.stockcounter.suite

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.net.URI
import java.net.URLDecoder

@RunWith(AndroidJUnit4::class)
class SuiteIntegrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private var now = 5_000_000L
    private val transport = FakeTransport()
    private val cipher = FakeCipher()
    private lateinit var suite: SuiteIntegration
    private var tokenCalls = 0

    @Before
    fun setUp() {
        suite = testSuite(context, transport, cipher) { now }
        transport.handler = { request ->
            when {
                request.url.endsWith("/.well-known/openid-configuration") -> json(200, discovery)
                request.url.endsWith("/protocol/openid-connect/token") -> {
                    tokenCalls++
                    json(200, """{"access_token":"access-$tokenCalls","token_type":"Bearer","expires_in":300,"refresh_token":"refresh-$tokenCalls"}""")
                }
                else -> json(404, "{}")
            }
        }
    }

    private fun stored(): String = context.getSharedPreferences("suite_secrets", Context.MODE_PRIVATE).all.values.joinToString()

    private fun query(url: String): Map<String, String> = URI(url).rawQuery.split('&').associate {
        val (k, v) = it.split('=', limit = 2)
        k to URLDecoder.decode(v, "UTF-8")
    }

    private fun signIn() {
        suite.configure(SuiteConfig(CHECKOUT, SignInMethod.SUITE, ISSUER), null)
        val state = query(suite.beginSignIn())["state"]
        suite.completeSignIn("code-1", state, null)
    }

    @Test
    fun `it is off until the addresses are entered`() {
        assertNull(suite.state.value.config)
        assertFalse(suite.state.value.signedIn)
        expectProblem<SuiteException.SignInNeeded> { suite.accessToken(CHECKOUT) }
    }

    @Test
    fun `signing in keeps the tokens encrypted and refreshes them`() {
        signIn()
        assertTrue(suite.state.value.signedIn)
        assertEquals("access-1", suite.accessToken(CHECKOUT))
        val exchange = transport.requests.last { it.method == "POST" }
        assertTrue(exchange.body!!.contains("code_verifier="))
        assertFalse("tokens are not stored in the clear", stored().contains("access-1") || stored().contains("refresh-1"))

        // Within 30 seconds of expiry the token is refreshed with the refresh token.
        now += 280_000
        assertEquals("access-2", suite.accessToken(CHECKOUT))
        assertTrue(transport.requests.last().body!!.contains("refresh_token=refresh-1"))

        // A refused refresh token means signing in again.
        now += 400_000
        transport.handler = { json(400, """{"error":"invalid_grant"}""") }
        expectProblem<SuiteException.SignInNeeded> { suite.accessToken(CHECKOUT) }
        assertFalse(suite.state.value.signedIn)
    }

    @Test
    fun `a redirect that does not answer this sign-in is refused`() {
        suite.configure(SuiteConfig(CHECKOUT, SignInMethod.SUITE, ISSUER), null)
        suite.beginSignIn()
        val e = expectProblem<SuiteIntegration.SignInEnded> { suite.completeSignIn("code-1", "forged", null) }
        assertEquals(SignInProblem.EXPIRED, e.problem)
        // The pending sign-in is used once: the real redirect after a forged one must start again.
        assertEquals(0, tokenCalls)

        val state = query(suite.beginSignIn())["state"]
        now += 11 * 60_000
        assertEquals(SignInProblem.EXPIRED, expectProblem<SuiteIntegration.SignInEnded> { suite.completeSignIn("code-1", state, null) }.problem)

        val again = query(suite.beginSignIn())["state"]
        assertEquals(SignInProblem.CANCELLED, expectProblem<SuiteIntegration.SignInEnded> { suite.completeSignIn(null, again, "access_denied") }.problem)
        assertEquals(0, tokenCalls)
        assertFalse(suite.state.value.signedIn)
    }

    @Test
    fun `changing the addresses or signing out forgets the tokens`() {
        signIn()
        suite.configure(SuiteConfig(CHECKOUT, SignInMethod.SUITE, ISSUER), null)
        assertTrue("saving the same addresses keeps the sign-in", suite.state.value.signedIn)
        suite.configure(SuiteConfig("https://other.example.com", SignInMethod.SUITE, ISSUER), null)
        assertFalse(suite.state.value.signedIn)

        signIn()
        suite.signOut()
        assertFalse(suite.state.value.signedIn)
        assertEquals("", stored())

        suite.remove()
        assertNull(suite.state.value.config)
    }

    @Test
    fun `credentials are not given for another address than their own`() {
        suite.configure(SuiteConfig("https://other.example.com", SignInMethod.API_TOKEN, ""), "eqc_other")
        val e = expectProblem<SuiteException.AddressChanged> { suite.accessToken(CHECKOUT) }
        assertEquals(CHECKOUT, e.address)
        assertEquals("eqc_other", suite.accessToken("https://other.example.com"))
    }

    @Test
    fun `tokens that arrive after the addresses were changed are not kept`() {
        suite.configure(SuiteConfig(CHECKOUT, SignInMethod.SUITE, ISSUER), null)
        val state = query(suite.beginSignIn())["state"]
        transport.handler = {
            suite.configure(SuiteConfig("https://other.example.com", SignInMethod.SUITE, ISSUER), null)
            json(200, """{"access_token":"access-1","token_type":"Bearer","expires_in":300,"refresh_token":"refresh-1"}""")
        }
        expectProblem<SuiteIntegration.SignInEnded> { suite.completeSignIn("code-1", state, null) }
        assertFalse(suite.state.value.signedIn)
        assertEquals("", stored())
    }

    @Test
    fun `an API token is kept encrypted and used as it is`() {
        suite.configure(SuiteConfig(CHECKOUT, SignInMethod.API_TOKEN, ""), "eqc_example")
        assertTrue(suite.state.value.signedIn)
        assertEquals("eqc_example", suite.accessToken(CHECKOUT))
        assertFalse(stored().contains("eqc_example"))
        assertTrue(transport.requests.isEmpty())
    }

    @Test
    fun `a secret that can no longer be decrypted means signing in again`() {
        signIn()
        cipher.broken = true
        expectProblem<SuiteException.SignInNeeded> { suite.accessToken(CHECKOUT) }
        cipher.broken = false
        assertFalse(suite.state.value.signedIn)
    }

    private inline fun <reified T : Throwable> expectProblem(block: () -> Unit): T {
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
