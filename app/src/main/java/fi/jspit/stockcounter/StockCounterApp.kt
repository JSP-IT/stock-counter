package fi.jspit.stockcounter

import android.app.Application
import android.content.Context
import fi.jspit.stockcounter.data.EquipmentRepository
import fi.jspit.stockcounter.data.InventoryDatabase
import fi.jspit.stockcounter.data.InventoryRepository
import fi.jspit.stockcounter.settings.AppSettings
import fi.jspit.stockcounter.suite.KeystoreCipher
import fi.jspit.stockcounter.suite.SecureStore
import fi.jspit.stockcounter.suite.SuiteIntegration
import fi.jspit.stockcounter.suite.UrlConnectionTransport

/** Creates the shared objects once. Tests replace [container] before the activity starts. */
class StockCounterApp : Application() {
    lateinit var container: AppContainer

    override fun onCreate() {
        super.onCreate()
        if (!::container.isInitialized) {
            val db = InventoryDatabase.open(this)
            val suite = SuiteIntegration(
                prefs = getSharedPreferences("suite", Context.MODE_PRIVATE),
                secrets = SecureStore(getSharedPreferences("suite_secrets", Context.MODE_PRIVATE), KeystoreCipher()),
                transport = UrlConnectionTransport(),
            )
            container = AppContainer(InventoryRepository(db), AppSettings(this), EquipmentRepository(db), suite)
        }
    }
}

class AppContainer(
    val repository: InventoryRepository,
    val settings: AppSettings,
    val equipment: EquipmentRepository,
    val suite: SuiteIntegration,
)
