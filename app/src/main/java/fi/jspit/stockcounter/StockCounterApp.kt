package fi.jspit.stockcounter

import android.app.Application
import fi.jspit.stockcounter.data.InventoryDatabase
import fi.jspit.stockcounter.data.InventoryRepository
import fi.jspit.stockcounter.settings.AppSettings

/** Creates the shared objects once. Tests replace [container] before the activity starts. */
class StockCounterApp : Application() {
    lateinit var container: AppContainer

    override fun onCreate() {
        super.onCreate()
        if (!::container.isInitialized) {
            val db = InventoryDatabase.open(this)
            container = AppContainer(InventoryRepository(db), AppSettings(this))
        }
    }
}

class AppContainer(val repository: InventoryRepository, val settings: AppSettings)
