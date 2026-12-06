package fi.jspit.stockcounter

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fi.jspit.stockcounter.ui.StockCounterNav
import fi.jspit.stockcounter.ui.theme.StockCounterTheme

/** The only activity. AppCompat provides the per-app language on all supported Android versions. */
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as StockCounterApp).container
        setContent {
            val preferences by container.settings.preferences.collectAsStateWithLifecycle()
            StockCounterTheme(preferences.theme) {
                StockCounterNav(container)
            }
        }
    }
}
