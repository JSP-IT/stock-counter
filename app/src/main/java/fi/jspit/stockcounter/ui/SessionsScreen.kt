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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fi.jspit.stockcounter.R
import fi.jspit.stockcounter.data.SessionProgress
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionsScreen(
    sessions: List<SessionProgress>?,
    onOpen: (Long) -> Unit,
    onCreate: (String) -> Unit,
    onCreateExample: () -> Unit,
    onSettings: () -> Unit,
    onEquipment: (() -> Unit)? = null,
) {
    var creating by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings_title)) }
                },
            )
        },
        floatingActionButton = {
            if (!sessions.isNullOrEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = { creating = true },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.action_new_count)) },
                    modifier = Modifier.testTag("newCount"),
                )
            }
        },
    ) { padding ->
        when {
            sessions == null -> Column(Modifier.fillMaxSize().padding(padding), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                CircularProgressIndicator()
            }
            sessions.isEmpty() -> Column(Modifier.fillMaxSize().padding(padding), verticalArrangement = Arrangement.Center) {
                EmptyState(
                    icon = Icons.Filled.Inventory2,
                    title = stringResource(R.string.sessions_empty_title),
                    body = stringResource(R.string.sessions_empty_body),
                ) {
                    Button(onClick = { creating = true }, modifier = Modifier.fillMaxWidth().height(56.dp).testTag("newCount")) {
                        Text(stringResource(R.string.action_new_count))
                    }
                    OutlinedButton(onClick = onCreateExample, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                        Text(stringResource(R.string.action_try_example))
                    }
                    if (onEquipment != null) EquipmentEntry(onEquipment)
                }
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val open = sessions.filter { it.completedAt == null }
                val done = sessions.filter { it.completedAt != null }
                if (onEquipment != null) item { EquipmentEntry(onEquipment) }
                if (open.isNotEmpty()) {
                    item { SectionTitle(stringResource(R.string.sessions_in_progress)) }
                    items(open, key = { it.id }) { SessionCard(it, onOpen) }
                }
                if (done.isNotEmpty()) {
                    item { SectionTitle(stringResource(R.string.sessions_completed)) }
                    items(done, key = { it.id }) { SessionCard(it, onOpen) }
                }
            }
        }
    }
    if (creating) {
        NameDialog(
            title = stringResource(R.string.action_new_count),
            initial = stringResource(R.string.default_count_name, DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(currentLocale()).format(java.time.LocalDate.now())),
            confirm = stringResource(R.string.action_create),
            onDismiss = { creating = false },
            onConfirm = {
                creating = false
                onCreate(it)
            },
        )
    }
}

/** The way to "Count equipment from the suite", shown only when it has been set up. */
@Composable
private fun EquipmentEntry(onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().testTag("equipmentEntry"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.QrCodeScanner, contentDescription = null)
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Text(stringResource(R.string.equipment_entry), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.equipment_entry_body), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun SessionCard(session: SessionProgress, onOpen: (Long) -> Unit) {
    val updated = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(currentLocale())
        .format(Instant.ofEpochMilli(session.updatedAt).atZone(ZoneId.systemDefault()))
    Card(
        onClick = { onOpen(session.id) },
        modifier = Modifier.fillMaxWidth().testTag("session-${session.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(session.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (session.completedAt != null) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = stringResource(R.string.sessions_completed), tint = MaterialTheme.colorScheme.primary)
                }
            }
            Text(stringResource(R.string.sessions_updated, updated), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (session.items > 0) {
                LinearProgressIndicator(progress = { session.counted.toFloat() / session.items }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
            }
            Text(
                pluralStringResource(R.plurals.counted_of, session.items, session.counted, session.items) +
                    if (session.discrepancies > 0) " · " + pluralStringResource(R.plurals.differences, session.discrepancies, session.discrepancies) else "",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** A dialog asking for a name, used for new and renamed counts. */
@Composable
fun NameDialog(title: String, initial: String, confirm: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(100) },
                label = { Text(stringResource(R.string.label_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("nameField"),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name.trim()) }, enabled = name.isNotBlank(), modifier = Modifier.testTag("confirm")) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
