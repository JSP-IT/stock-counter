package fi.jspit.stockcounter.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fi.jspit.stockcounter.R
import fi.jspit.stockcounter.model.Item
import fi.jspit.stockcounter.model.Session
import fi.jspit.stockcounter.model.differencesOf
import fi.jspit.stockcounter.tasks.DiscrepancyTaskFile

/**
 * Follow-up tasks of a completed count: the user chooses differences, can look at the exact content of the file, and
 * saves it. [exportId] is null until the count has one.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksScreen(
    session: Session?,
    exportId: String?,
    items: List<Item>,
    uncountedAsZero: Boolean,
    onBack: () -> Unit,
    onSave: (content: String) -> Unit,
) {
    val differences = remember(items, uncountedAsZero) { differencesOf(items, uncountedAsZero) }
    var chosenIds by rememberSaveable { mutableStateOf(listOf<Long>()) }
    var showing by rememberSaveable { mutableStateOf(false) }
    val chosen = remember(differences, chosenIds) { chosenIds.toSet().let { ids -> differences.filter { it.id in ids } } }
    val name = session?.name.orEmpty()
    val completedAt = session?.completedAt
    // The content is made of the products only when it is needed: when shown and when saved.
    val content: (() -> String)? = if (completedAt != null && exportId != null && chosen.isNotEmpty()) {
        { DiscrepancyTaskFile.content(name, completedAt, exportId, chosen) }
    } else {
        null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back)) } },
                title = { Text(stringResource(R.string.tasks_title)) },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).testTag("taskList"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { Text(stringResource(R.string.tasks_intro), style = MaterialTheme.typography.bodyLarge) }
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        pluralStringResource(R.plurals.tasks_chosen, chosen.size, chosen.size),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f).testTag("chosenCount"),
                    )
                    TextButton(
                        onClick = { chosenIds = if (chosen.isEmpty()) differences.take(DiscrepancyTaskFile.MAX_TASKS).map { it.id } else emptyList() },
                        modifier = Modifier.testTag("chooseAll"),
                    ) {
                        Text(stringResource(if (chosen.isEmpty()) R.string.tasks_choose_all else R.string.tasks_choose_none))
                    }
                }
            }
            if (chosen.size >= DiscrepancyTaskFile.MAX_TASKS) {
                item { Text(stringResource(R.string.tasks_limit, DiscrepancyTaskFile.MAX_TASKS), style = MaterialTheme.typography.bodyMedium) }
            }
            items(differences, key = { it.id }) { item ->
                val checked = item.id in chosenIds
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .toggleable(checked, enabled = checked || chosen.size < DiscrepancyTaskFile.MAX_TASKS, role = Role.Checkbox) {
                            chosenIds = if (it) chosenIds + item.id else chosenIds - item.id
                        }
                        .testTag("task-${item.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = checked, onCheckedChange = null)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(item.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOfNotNull(
                                item.location.takeIf { it.isNotBlank() },
                                item.expected?.let { stringResource(R.string.label_expected_short, quantityText(it, item.unit)) },
                                item.counted?.let { stringResource(R.string.label_counted_short, quantityText(it, item.unit)) },
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    StatusBadge(item)
                }
            }
            item {
                Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider()
                    Text(stringResource(R.string.tasks_content), style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = { showing = true }, enabled = content != null, modifier = Modifier.fillMaxWidth().height(56.dp).testTag("showContent")) {
                        Text(stringResource(R.string.tasks_show_content))
                    }
                    Button(onClick = { content?.let { onSave(it()) } }, enabled = content != null, modifier = Modifier.fillMaxWidth().height(56.dp).testTag("saveTasks")) {
                        Icon(Icons.Filled.FileDownload, contentDescription = null)
                        Text("  " + stringResource(R.string.action_save_file))
                    }
                    Text(stringResource(R.string.tasks_privacy), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    if (showing && content != null) {
        val lines = remember(chosen, exportId) { content().trimEnd().lines() }
        AlertDialog(
            onDismissRequest = { showing = false },
            title = { Text(stringResource(R.string.tasks_file_content)) },
            text = {
                LazyColumn(Modifier.testTag("fileContent")) {
                    items(lines) { Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace) }
                }
            },
            confirmButton = { TextButton(onClick = { showing = false }, modifier = Modifier.testTag("closeContent")) { Text(stringResource(R.string.action_ok)) } },
        )
    }
}
