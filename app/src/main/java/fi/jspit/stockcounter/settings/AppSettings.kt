package fi.jspit.stockcounter.settings

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit
import androidx.core.os.LocaleListCompat
import fi.jspit.stockcounter.csv.CsvFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class Language(val tag: String) { SYSTEM(""), FINNISH("fi"), ENGLISH("en") }

data class Preferences(
    val theme: ThemeMode,
    val csvFormat: CsvFormat,
    /** Each scan adds one to the count of the scanned product. When off, a scan only selects the product. */
    val addOnScan: Boolean,
    val beep: Boolean,
)

/** Settings kept on the device. The language is kept by Android (per-app language) through AppCompat. */
class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())

    val preferences: StateFlow<Preferences> = state.asStateFlow()

    private fun read() = Preferences(
        theme = prefs.getString(KEY_THEME, null)?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
        csvFormat = prefs.getString(KEY_CSV, null)?.let { runCatching { CsvFormat.valueOf(it) }.getOrNull() }
            ?: if (Locale.getDefault().language == "fi") CsvFormat.FINNISH else CsvFormat.ENGLISH,
        addOnScan = prefs.getBoolean(KEY_ADD_ON_SCAN, true),
        beep = prefs.getBoolean(KEY_BEEP, true),
    )

    fun update(change: (Preferences) -> Preferences) {
        val next = change(state.value)
        prefs.edit {
            putString(KEY_THEME, next.theme.name)
            putString(KEY_CSV, next.csvFormat.name)
            putBoolean(KEY_ADD_ON_SCAN, next.addOnScan)
            putBoolean(KEY_BEEP, next.beep)
        }
        state.value = next
    }

    val language: Language
        get() = when (AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore('-')) {
            "fi" -> Language.FINNISH
            "en" -> Language.ENGLISH
            else -> Language.SYSTEM
        }

    fun setLanguage(language: Language) {
        AppCompatDelegate.setApplicationLocales(
            if (language == Language.SYSTEM) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(language.tag),
        )
    }

    private companion object {
        const val KEY_THEME = "theme"
        const val KEY_CSV = "csv_format"
        const val KEY_ADD_ON_SCAN = "add_on_scan"
        const val KEY_BEEP = "beep"
    }
}
