package fi.jspit.stockcounter.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import fi.jspit.stockcounter.R
import fi.jspit.stockcounter.csv.CsvFormat
import fi.jspit.stockcounter.settings.Language
import fi.jspit.stockcounter.settings.Preferences
import fi.jspit.stockcounter.settings.ThemeMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    preferences: Preferences,
    language: Language,
    version: String,
    onBack: () -> Unit,
    onLanguage: (Language) -> Unit,
    onChange: ((Preferences) -> Preferences) -> Unit,
    suiteConfigured: Boolean = false,
    onSuite: () -> Unit = {},
) {
    var licences by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back)) } },
                title = { Text(stringResource(R.string.settings_title)) },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Heading(stringResource(R.string.settings_language))
            Language.entries.forEach { l ->
                Choice(
                    label = when (l) {
                        Language.SYSTEM -> stringResource(R.string.settings_language_system)
                        Language.FINNISH -> "Suomi"
                        Language.ENGLISH -> "English"
                    },
                    selected = language == l,
                ) { onLanguage(l) }
            }
            HorizontalDivider()
            Heading(stringResource(R.string.settings_theme))
            ThemeMode.entries.forEach { t ->
                Choice(
                    label = stringResource(
                        when (t) {
                            ThemeMode.SYSTEM -> R.string.settings_theme_system
                            ThemeMode.LIGHT -> R.string.settings_theme_light
                            ThemeMode.DARK -> R.string.settings_theme_dark
                        },
                    ),
                    selected = preferences.theme == t,
                ) { onChange { p -> p.copy(theme = t) } }
            }
            HorizontalDivider()
            Heading(stringResource(R.string.settings_csv_format))
            CsvFormat.entries.forEach { f ->
                Choice(stringResource(if (f == CsvFormat.FINNISH) R.string.format_finnish else R.string.format_english), preferences.csvFormat == f) {
                    onChange { p -> p.copy(csvFormat = f) }
                }
            }
            HorizontalDivider()
            Heading(stringResource(R.string.settings_scanning))
            Toggle(stringResource(R.string.scan_add_one), preferences.addOnScan) { v -> onChange { it.copy(addOnScan = v) } }
            Toggle(stringResource(R.string.settings_beep), preferences.beep) { v -> onChange { it.copy(beep = v) } }
            HorizontalDivider()
            Heading(stringResource(R.string.settings_suite))
            Text(stringResource(R.string.settings_suite_body), style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = onSuite, modifier = Modifier.heightIn(min = 48.dp).testTag("suiteSetup")) {
                Text(stringResource(if (suiteConfigured) R.string.settings_suite_change else R.string.settings_suite_set_up))
            }
            HorizontalDivider()
            Heading(stringResource(R.string.settings_about))
            Text(stringResource(R.string.settings_version, version), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(R.string.settings_privacy), style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = { licences = true }) { Text(stringResource(R.string.settings_licences)) }
        }
    }
    if (licences) {
        val context = LocalContext.current
        val text = remember { runCatching { context.assets.open("third-party-licences.txt").bufferedReader().use { it.readText() } }.getOrDefault("") }
        AlertDialog(
            onDismissRequest = { licences = false },
            title = { Text(stringResource(R.string.settings_licences)) },
            text = {
                Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                    Text(text, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                }
            },
            confirmButton = { TextButton(onClick = { licences = false }) { Text(stringResource(R.string.action_ok)) } },
        )
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, modifier = Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = null)
    }
}
