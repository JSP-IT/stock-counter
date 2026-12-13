package fi.jspit.stockcounter

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.core.net.toUri
import fi.jspit.stockcounter.suite.SuiteIntegration

/**
 * Receives the browser's redirect after signing in to the suite (fi.jspit.stockcounter:/oauth2redirect), hands the
 * code to the integration and returns to the app. It has no screen.
 */
class OAuthRedirectActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent?.data
        if (uri != null && uri.scheme == SuiteIntegration.REDIRECT_SCHEME && uri.path == "/oauth2redirect") {
            (application as StockCounterApp).container.suite.onRedirect(
                code = uri.getQueryParameter("code"),
                state = uri.getQueryParameter("state"),
                error = uri.getQueryParameter("error"),
            )
        }
        startActivity(
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
        finish()
    }
}

/**
 * Opens an address in the browser, as a Custom Tab when the browser supports them (the session extra asks for one;
 * other browsers ignore it). The sign-in page is never shown inside the app, as RFC 8252 asks. False when the phone
 * has no browser.
 */
fun openInBrowser(context: Context, url: String): Boolean {
    val intent = Intent(Intent.ACTION_VIEW, url.toUri())
        .addCategory(Intent.CATEGORY_BROWSABLE)
        .putExtras(Bundle().apply { putBinder(CUSTOM_TABS_SESSION, null) })
    return try {
        context.startActivity(intent)
        true
    } catch (e: android.content.ActivityNotFoundException) {
        false
    }
}

private const val CUSTOM_TABS_SESSION = "android.support.customtabs.extra.SESSION"
