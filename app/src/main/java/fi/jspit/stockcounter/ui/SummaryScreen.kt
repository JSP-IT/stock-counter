package fi.jspit.stockcounter.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fi.jspit.stockcounter.R
import fi.jspit.stockcounter.csv.CsvFormat
import fi.jspit.stockcounter.csv.ExportOptions
import fi.jspit.stockcounter.model.Counting
import fi.jspit.stockcounter.model.Item
import fi.jspit.stockcounter.model.Session
import fi.jspit.stockcounter.model.Summary
import fi.jspit.stockcounter.model.differencesOf
import fi.jspit.stockcounter.ui.theme.LocalStatusColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SummaryScreen(
    session: Session?,
    items: List<Item>,
    defaultFormat: CsvFormat,
    onBack: () -> Unit,
    onExport: (ExportOptions) -> Unit,
    onTasks: (uncountedAsZero: Boolean) -> Unit,
    onComplete: (Boolean) -> Unit,
) {
    var uncountedAsZero by rememberSaveable { mutableStateOf(false) }
    var exporting by rememberSaveable { mutableStateOf(false) }
    val summary = remember(items, uncountedAsZero) { Summary.of(items, uncountedAsZero) }
    val differences = remember(items, uncountedAsZero) { differencesOf(items, uncountedAsZero) }
    val colors = LocalStatusColors.current

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back)) } },
                title = { Text(stringResource(R.string.summary_title)) },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).testTag("summaryList"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(session?.name.orEmpty(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        stringResource(R.string.summary_progress, summary.counted, summary.items, summary.progressPercent),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.testTag("summaryProgress"),
                    )
                    LinearProgressIndicator(progress = { summary.progressPercent / 100f }, modifier = Modifier.fillMaxWidth().height(8.dp))
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile(stringResource(R.string.status_match), summary.matches.toString(), colors.match, colors.matchContainer, Modifier.weight(1f))
                        StatTile(stringResource(R.string.status_short), summary.short.toString(), colors.short, colors.shortContainer, Modifier.weight(1f).testTag("tileShort"))
                        StatTile(stringResource(R.string.status_over), summary.over.toString(), colors.over, colors.overContainer, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile(stringResource(R.string.status_unexpected), summary.unexpected.toString(), colors.over, colors.overContainer, Modifier.weight(1f))
                        StatTile(stringResource(R.string.status_not_counted), summary.notCounted.toString(), colors.neutral, colors.neutralContainer, Modifier.weight(1f))
                    }
                }
            }
            item {
                Row(
                    Modifier.fillMaxWidth().toggleable(uncountedAsZero, role = Role.Switch) { uncountedAsZero = it },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.summary_uncounted_as_zero), style = MaterialTheme.typography.bodyLarge)
                        Text(stringResource(R.string.summary_uncounted_as_zero_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = uncountedAsZero, onCheckedChange = null)
                }
            }
            summary.value?.let { value ->
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(stringResource(R.string.summary_value_title), style = MaterialTheme.typography.titleMedium)
                            ValueRow(stringResource(R.string.summary_value_expected), moneyText(value.expectedCents))
                            ValueRow(stringResource(R.string.summary_value_counted), moneyText(value.countedCents))
                            ValueRow(stringResource(R.string.summary_value_over), moneyText(value.overCents, signed = true))
                            ValueRow(stringResource(R.string.summary_value_short), moneyText(value.shortCents).replace('-', '−'))
                            HorizontalDivider()
                            ValueRow(stringResource(R.string.summary_value_net), moneyText(value.netDifferenceCents, signed = true).replace('-', '−'), bold = true)
                            Text(stringResource(R.string.summary_value_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (summary.locations.size > 1 || summary.locations.singleOrNull()?.location?.isNotBlank() == true) {
                item { Text(stringResource(R.string.summary_by_location), style = MaterialTheme.typography.titleMedium) }
                items(summary.locations, key = { "loc-" + it.location }) { loc ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(loc.location.ifBlank { stringResource(R.string.summary_no_location) }, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            pluralStringResource(R.plurals.counted_of, loc.items, loc.counted, loc.items) +
                                if (loc.discrepancies > 0) " · " + pluralStringResource(R.plurals.differences, loc.discrepancies, loc.discrepancies) else "",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            item {
                Text(
                    if (differences.isEmpty()) stringResource(R.string.summary_no_differences) else stringResource(R.string.summary_differences),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            items(differences, key = { "diff-" + it.id }) { item ->
                val counted = Counting.effectiveCounted(item, uncountedAsZero)
                val shown = item.copy(counted = counted)
                Row(Modifier.fillMaxWidth().testTag("difference-${item.id}"), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(item.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOfNotNull(
                                item.location.takeIf { it.isNotBlank() },
                                item.expected?.let { stringResource(R.string.label_expected_short, quantityText(it, item.unit)) },
                                counted?.let { stringResource(R.string.label_counted_short, quantityText(it, item.unit)) },
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    StatusBadge(shown)
                }
            }
            item {
                Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { exporting = true }, modifier = Modifier.fillMaxWidth().height(56.dp).testTag("export")) {
                        Icon(Icons.Filled.FileDownload, contentDescription = null)
                        Text("  " + stringResource(R.string.action_export))
                    }
                    if (session != null && differences.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { onTasks(uncountedAsZero) },
                            enabled = session.isComplete,
                            modifier = Modifier.fillMaxWidth().height(56.dp).testTag("tasks"),
                        ) {
                            Text(stringResource(R.string.action_make_tasks))
                        }
                        if (!session.isComplete) {
                            Text(stringResource(R.string.tasks_complete_first), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (session != null) {
                        OutlinedButton(onClick = { onComplete(!session.isComplete) }, modifier = Modifier.fillMaxWidth().height(56.dp).testTag("complete")) {
                            Text(stringResource(if (session.isComplete) R.string.action_reopen else R.string.action_complete))
                        }
                    }
                    Text(stringResource(R.string.export_privacy), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    if (exporting) {
        ExportDialog(
            defaultFormat = defaultFormat,
            uncountedAsZero = uncountedAsZero,
            onDismiss = { exporting = false },
            onExport = {
                exporting = false
                onExport(it)
            },
        )
    }
}

@Composable
private fun ValueRow(label: String, value: String, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
private fun ExportDialog(defaultFormat: CsvFormat, uncountedAsZero: Boolean, onDismiss: () -> Unit, onExport: (ExportOptions) -> Unit) {
    var format by rememberSaveable { mutableStateOf(defaultFormat) }
    var onlyDifferences by rememberSaveable { mutableStateOf(false) }
    var asZero by rememberSaveable { mutableStateOf(uncountedAsZero) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.action_export)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.export_format), style = MaterialTheme.typography.titleSmall)
                CsvFormat.entries.forEach { f ->
                    Row(
                        Modifier.fillMaxWidth().selectable(format == f, role = Role.RadioButton) { format = f }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = format == f, onClick = null)
                        Text(stringResource(if (f == CsvFormat.FINNISH) R.string.format_finnish else R.string.format_english), modifier = Modifier.padding(start = 8.dp))
                    }
                }
                CheckRow(stringResource(R.string.export_only_differences), onlyDifferences) { onlyDifferences = it }
                CheckRow(stringResource(R.string.summary_uncounted_as_zero), asZero) { asZero = it }
            }
        },
        confirmButton = {
            TextButton(onClick = { onExport(ExportOptions(format, onlyDifferences, asZero)) }, modifier = Modifier.testTag("confirmExport")) {
                Text(stringResource(R.string.action_save_file))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox, onValueChange = onChange).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(label, modifier = Modifier.padding(start = 8.dp))
    }
}
