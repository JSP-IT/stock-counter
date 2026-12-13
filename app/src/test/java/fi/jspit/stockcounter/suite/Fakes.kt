package fi.jspit.stockcounter.suite

import android.content.Context
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList

/** Stands in for the Android Keystore, which Robolectric does not have. The stored bytes never equal the secret. */
class FakeCipher : SecretCipher {
    var broken = false

    override fun encrypt(plain: ByteArray): ByteArray = byteArrayOf(1) + plain.map { (it.toInt() xor 0x5A).toByte() }

    override fun decrypt(data: ByteArray): ByteArray {
        if (broken || data.isEmpty() || data[0] != 1.toByte()) throw IllegalStateException("cannot decrypt")
        return data.drop(1).map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
    }
}

/** Answers requests with [handler] and keeps them for checking. With no handler the server cannot be reached. */
class FakeTransport(var handler: (HttpRequest) -> HttpResponse = { throw IOException("offline") }) : HttpTransport {
    val requests: MutableList<HttpRequest> = CopyOnWriteArrayList()

    override fun send(request: HttpRequest): HttpResponse {
        requests += request
        return handler(request)
    }
}

/** An integration with empty preferences, a fake cipher and [transport]. */
fun testSuite(context: Context, transport: HttpTransport = FakeTransport(), cipher: SecretCipher = FakeCipher(), clock: () -> Long = System::currentTimeMillis): SuiteIntegration {
    val prefs = context.getSharedPreferences("suite", Context.MODE_PRIVATE)
    val secrets = context.getSharedPreferences("suite_secrets", Context.MODE_PRIVATE)
    prefs.edit().clear().commit()
    secrets.edit().clear().commit()
    return SuiteIntegration(prefs, SecureStore(secrets, cipher), transport, clock)
}

const val ISSUER = "https://auth.example.com/realms/jsp-suite"
const val CHECKOUT = "https://equipment.example.com"

/** The discovery document of the example suite. */
val discovery = """
    {"issuer":"$ISSUER",
     "authorization_endpoint":"$ISSUER/protocol/openid-connect/auth",
     "token_endpoint":"$ISSUER/protocol/openid-connect/token"}
""".trimIndent()

fun json(status: Int, body: String) = HttpResponse(status, body)
