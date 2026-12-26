package fi.jspit.stockcounter.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fi.jspit.stockcounter.R
import fi.jspit.stockcounter.data.EquipmentCount
import fi.jspit.stockcounter.data.EquipmentItem
import fi.jspit.stockcounter.data.EquipmentResult
import fi.jspit.stockcounter.data.EquipmentScan
import fi.jspit.stockcounter.suite.SignInMethod
import fi.jspit.stockcounter.suite.SignInProblem
import fi.jspit.stockcounter.suite.SuiteState
import fi.jspit.stockcounter.ui.theme.LocalStatusColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

class EquipmentActions(
    val onBack: () -> Unit,
    val onSetup: () -> Unit,
    val onSignIn: () -> Unit,
    val onDownload: (String) -> Unit,
    val onScan: () -> Unit,
    val onResult: () -> Unit,
    val onSetFound: (String, Boolean) -> Unit,
    val onDiscard: () -> Unit,
    val onDismissProblem: () -> Unit,
)

/** Counting equipment from the suite: signing in, downloading the item list and the count in progress. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EquipmentScreen(
    suite: SuiteState,
    loaded: LoadedCount?,
    work: EquipmentWork,
    problem: EquipmentProblem?,
    actions: EquipmentActions,
) {
    var confirmNew by rememberSaveable { mutableStateOf(false) }
    val method = suite.config?.method ?: SignInMethod.SUITE
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = actions.onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back)) } },
                title = { Text(stringResource(R.string.equipment_title)) },
                actions = {
                    IconButton(onClick = actions.onSetup) { Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.equipment_setup_title)) }
                },
            )
        },
    ) { padding ->
        val count = loaded?.count
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).testTag("equipment"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (problem != null) item { ProblemCard(problem, method, actions.onSignIn, actions.onDismissProblem) }
            suite.problem?.let { p -> item { SignInProblemCard(p) } }
            if (method == SignInMethod.SUITE && !suite.signedIn) {
                item { SignInCard(busy = work == EquipmentWork.SIGNING_IN || suite.signingIn, onSignIn = actions.onSignIn) }
            }
            when {
                loaded == null -> item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
                count == null -> item { DownloadCard(enabled = suite.signedIn, busy = work == EquipmentWork.DOWNLOADING, onDownload = actions.onDownload) }
                else -> {
                    item {
                        CountCard(count, actions) {
                            if (count.found > 0 && !count.sent) {
                                confirmNew = true
                            } else {
                                actions.onDiscard()
                            }
                        }
                    }
                    item { SectionHeading(stringResource(R.string.equipment_items)) }
                    items(count.items, key = { it.id }) { ItemRow(it, count.editable, actions.onSetFound) }
                }
            }
        }
    }
    if (confirmNew) {
        AlertDialog(
            onDismissRequest = { confirmNew = false },
            title = { Text(stringResource(R.string.equipment_new_title)) },
            text = { Text(stringResource(R.string.equipment_new_body)) },
            confirmButton = {
                TextButton(onClick = { confirmNew = false; actions.onDiscard() }, modifier = Modifier.testTag("confirmNew")) {
                    Text(stringResource(R.string.equipment_new_confirm))
                }
            },
            dismissButton = { TextButton(onClick = { confirmNew = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun SignInCard(busy: Boolean, onSignIn: () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.equipment_sign_in_body), style = MaterialTheme.typography.bodyLarge)
            Button(onClick = onSignIn, enabled = !busy, modifier = Modifier.fillMaxWidth().height(56.dp).testTag("signIn")) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(stringResource(R.string.equipment_sign_in))
            }
        }
    }
}

@Composable
private fun DownloadCard(enabled: Boolean, busy: Boolean, onDownload: (String) -> Unit) {
    var location by rememberSaveable { mutableStateOf("") }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.equipment_download_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Text(stringResource(R.string.equipment_download_body), style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(
                value = location,
                onValueChange = { location = it.take(200) },
                label = { Text(stringResource(R.string.equipment_location_label)) },
                supportingText = { Text(stringResource(R.string.equipment_location_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (enabled && !busy) onDownload(location) }),
                modifier = Modifier.fillMaxWidth().testTag("location"),
            )
            Button(onClick = { onDownload(location) }, enabled = enabled && !busy, modifier = Modifier.fillMaxWidth().height(56.dp).testTag("download")) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(stringResource(if (busy) R.string.equipment_downloading else R.string.equipment_download))
            }
        }
    }
}

@Composable
private fun CountCard(count: EquipmentCount, actions: EquipmentActions, onNew: () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                count.location.ifBlank { stringResource(R.string.equipment_all_locations) },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(R.string.equipment_downloaded, dateTime(count.downloadedAt)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (count.items.isNotEmpty()) {
                LinearProgressIndicator(progress = { count.found.toFloat() / count.items.size }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
            }
            Text(foundOf(count), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag("foundOf"))
            if (count.unknown.isNotEmpty()) {
                Text(pluralStringResource(R.plurals.equipment_unknown_count, count.unknown.size, count.unknown.size), style = MaterialTheme.typography.bodyMedium)
            }
            when {
                count.sent -> Text(stringResource(R.string.equipment_sent_at, dateTime(count.sentAt ?: 0L)), color = MaterialTheme.colorScheme.primary)
                count.fixed -> Text(stringResource(R.string.equipment_not_sent_yet), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (count.editable) {
                Button(onClick = actions.onScan, modifier = Modifier.fillMaxWidth().height(56.dp).testTag("equipmentScan")) { Text(stringResource(R.string.action_scan)) }
            }
            OutlinedButton(onClick = actions.onResult, modifier = Modifier.fillMaxWidth().height(56.dp).testTag("equipmentResult")) { Text(stringResource(R.string.equipment_result)) }
            TextButton(onClick = onNew, modifier = Modifier.heightIn(min = 48.dp).testTag("newEquipmentCount")) { Text(stringResource(R.string.equipment_new)) }
        }
    }
}

@Composable
private fun ItemRow(item: EquipmentItem, editable: Boolean, onSetFound: (String, Boolean) -> Unit) {
    val found = item.foundAt != null
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .toggleable(found, enabled = editable, role = Role.Checkbox) { onSetFound(item.id, it) }
            .padding(vertical = 4.dp)
            .testTag("item-${item.assetTag}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = found, onCheckedChange = null, enabled = editable)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(item.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOf(item.assetTag, item.location).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ResultBadge(item.result, counting = true)
    }
}

/** The result of an item as an icon and a text, never colour alone. While counting, "missing" reads "not found yet". */
@Composable
private fun ResultBadge(result: EquipmentResult, counting: Boolean) {
    val c = LocalStatusColors.current
    val (icon, color, container, label) = when (result) {
        EquipmentResult.FOUND -> Quad(Icons.Filled.CheckCircle, c.match, c.matchContainer, stringResource(R.string.equipment_status_found))
        EquipmentResult.ON_LOAN -> Quad(Icons.Filled.Schedule, c.over, c.overContainer, stringResource(R.string.equipment_status_on_loan))
        EquipmentResult.MISSING -> Quad(
            Icons.Filled.ReportProblem,
            if (counting) c.neutral else c.short,
            if (counting) c.neutralContainer else c.shortContainer,
            stringResource(if (counting) R.string.equipment_status_not_found else R.string.equipment_status_missing),
        )
    }
    Row(
        Modifier.padding(start = 8.dp).background(container, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, color = color, style = MaterialTheme.typography.labelLarge)
    }
}

private data class Quad(val icon: ImageVector, val color: Color, val container: Color, val label: String)

@Composable
private fun SectionHeading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp).semantics { heading() },
    )
}

/** What went wrong and what to do, with sign-in again when that helps. */
@Composable
private fun ProblemCard(problem: EquipmentProblem, method: SignInMethod, onSignIn: () -> Unit, onDismiss: () -> Unit) {
    val text = when (problem) {
        EquipmentProblem.Unreachable -> stringResource(R.string.problem_unreachable)
        is EquipmentProblem.SignIn -> stringResource(if (problem.method == SignInMethod.API_TOKEN) R.string.problem_token_refused else R.string.problem_sign_in)
        EquipmentProblem.Forbidden -> stringResource(R.string.problem_forbidden)
        is EquipmentProblem.Refused -> if (problem.message.isBlank()) {
            stringResource(R.string.problem_refused_status, problem.status)
        } else {
            stringResource(R.string.problem_refused, problem.message)
        }
        is EquipmentProblem.AddressChanged -> stringResource(R.string.problem_address_changed, problem.address)
        EquipmentProblem.BadAnswer -> stringResource(R.string.problem_bad_answer)
        EquipmentProblem.NoBrowser -> stringResource(R.string.problem_no_browser)
    }
    Card(
        Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }.testTag("problem"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(if (problem == EquipmentProblem.Unreachable) Icons.Filled.CloudOff else Icons.Filled.ReportProblem, contentDescription = null)
                Spacer(Modifier.width(12.dp))
                Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (problem is EquipmentProblem.SignIn && method == SignInMethod.SUITE) {
                    Button(onClick = onSignIn, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.equipment_sign_in)) }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.action_ok)) }
            }
        }
    }
}

@Composable
private fun SignInProblemCard(problem: SignInProblem) {
    val text = stringResource(
        when (problem) {
            SignInProblem.CANCELLED -> R.string.sign_in_cancelled
            SignInProblem.EXPIRED -> R.string.sign_in_expired
            SignInProblem.REFUSED -> R.string.sign_in_refused
            SignInProblem.UNREACHABLE -> R.string.problem_unreachable
            SignInProblem.FAILED -> R.string.sign_in_failed
        },
    )
    Card(
        Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Filled.ReportProblem, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Text(text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

class EquipmentScanActions(
    val onBack: () -> Unit,
    val onCode: (String) -> Unit,
    val onRemoveUnknown: (String) -> Unit,
    val onDone: () -> Unit,
)

/** Scanning the QR labels of equipment. Works without a network: the list is on the phone. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EquipmentScanScreen(
    count: EquipmentCount?,
    scan: EquipmentScan?,
    actions: EquipmentScanActions,
    camera: @Composable (torch: Boolean, onCode: (String) -> Unit) -> Unit = { torch, onCode -> CameraScanner(torch, onCode) },
) {
    var torch by rememberSaveable { mutableStateOf(false) }
    var typing by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = actions.onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back)) } },
                title = { Text(stringResource(R.string.equipment_scan_title)) },
                actions = {
                    IconButton(onClick = { torch = !torch }) {
                        Icon(
                            if (torch) Icons.Filled.FlashlightOff else Icons.Filled.FlashlightOn,
                            contentDescription = stringResource(if (torch) R.string.action_torch_off else R.string.action_torch_on),
                        )
                    }
                    IconButton(onClick = { typing = true }, modifier = Modifier.testTag("typeCode")) {
                        Icon(Icons.Filled.Keyboard, contentDescription = stringResource(R.string.action_type_code))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Box(Modifier.fillMaxWidth().weight(1f).background(Color.Black), contentAlignment = Alignment.Center) {
                camera(torch, actions.onCode)
                Box(Modifier.fillMaxWidth(0.6f).height(220.dp).border(BorderStroke(3.dp, Color.White.copy(alpha = 0.85f)), RoundedCornerShape(16.dp)))
            }
            Surface(tonalElevation = 3.dp) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (count != null) {
                        Text(foundOf(count), style = MaterialTheme.typography.bodyLarge)
                    }
                    ScanCard(count, scan, actions)
                    Button(onClick = actions.onDone, modifier = Modifier.fillMaxWidth().height(56.dp).testTag("scanDone")) { Text(stringResource(R.string.equipment_result)) }
                }
            }
        }
    }
    if (typing) {
        EquipmentCodeDialog(onDismiss = { typing = false }, onCode = { typing = false; actions.onCode(it) })
    }
}

@Composable
private fun ScanCard(count: EquipmentCount?, scan: EquipmentScan?, actions: EquipmentScanActions) {
    Card(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }.testTag("equipmentScanResult")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (scan) {
                null -> Text(stringResource(R.string.equipment_scan_hint), style = MaterialTheme.typography.bodyLarge)
                is EquipmentScan.Found -> {
                    val item = count?.items?.firstOrNull { it.id == scan.itemId }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = LocalStatusColors.current.match, modifier = Modifier.size(32.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item?.name.orEmpty(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(item?.assetTag.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text(
                        stringResource(if (scan.alreadyFound) R.string.equipment_scan_again else R.string.equipment_scan_found),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.testTag("scanFound"),
                    )
                }
                is EquipmentScan.Unknown -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Outlined.HelpOutline, contentDescription = null, tint = LocalStatusColors.current.over, modifier = Modifier.size(32.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.equipment_scan_unknown, scan.code), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).testTag("scanUnknown"))
                    }
                    OutlinedButton(onClick = { actions.onRemoveUnknown(scan.code) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.equipment_remove_unknown))
                    }
                }
                is EquipmentScan.Fixed -> Text(stringResource(R.string.equipment_scan_fixed), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun EquipmentCodeDialog(onDismiss: () -> Unit, onCode: (String) -> Unit) {
    var code by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.action_type_code)) },
        text = {
            OutlinedTextField(
                value = code,
                onValueChange = { code = it.take(500) },
                label = { Text(stringResource(R.string.equipment_code_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (code.isNotBlank()) onCode(code.trim()) }),
                modifier = Modifier.fillMaxWidth().testTag("codeField"),
            )
        },
        confirmButton = { TextButton(onClick = { onCode(code.trim()) }, enabled = code.isNotBlank(), modifier = Modifier.testTag("confirmCode")) { Text(stringResource(R.string.action_find)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

class EquipmentResultActions(
    val onBack: () -> Unit,
    val onSend: () -> Unit,
    val onSignIn: () -> Unit,
    val onOpen: (String) -> Unit,
    val onFinish: () -> Unit,
    val onRemoveUnknown: (String) -> Unit,
    val onDismissProblem: () -> Unit,
)

/** The result of the count and sending it to Equipment Checkout. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EquipmentResultScreen(
    count: EquipmentCount?,
    method: SignInMethod,
    work: EquipmentWork,
    problem: EquipmentProblem?,
    actions: EquipmentResultActions,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = actions.onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back)) } },
                title = { Text(stringResource(R.string.equipment_result)) },
            )
        },
    ) { padding ->
        if (count == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            ResultList(count, method, work, problem, actions, Modifier.padding(padding))
        }
    }
}

@Composable
private fun ResultList(count: EquipmentCount, method: SignInMethod, work: EquipmentWork, problem: EquipmentProblem?, actions: EquipmentResultActions, modifier: Modifier) {
    run {
        val c = LocalStatusColors.current
        val missing = count.items.filter { it.result == EquipmentResult.MISSING }
        val onLoan = count.items.filter { it.result == EquipmentResult.ON_LOAN }
        LazyColumn(
            modifier = modifier.fillMaxSize().testTag("resultList"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile(stringResource(R.string.equipment_status_found), count.found.toString(), c.match, c.matchContainer, Modifier.weight(1f).testTag("tileFound"))
                        StatTile(stringResource(R.string.equipment_status_on_loan), count.onLoan.toString(), c.over, c.overContainer, Modifier.weight(1f).testTag("tileOnLoan"))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile(stringResource(R.string.equipment_status_missing), count.missing.toString(), c.short, c.shortContainer, Modifier.weight(1f).testTag("tileMissing"))
                        StatTile(stringResource(R.string.equipment_status_unknown), count.unknown.size.toString(), c.neutral, c.neutralContainer, Modifier.weight(1f).testTag("tileUnknown"))
                    }
                }
            }
            item { Text(stringResource(R.string.equipment_result_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (problem != null) item { ProblemCard(problem, method, actions.onSignIn, actions.onDismissProblem) }
            item { SendCard(count, work, problem != null, actions) }
            if (missing.isNotEmpty()) {
                item { SectionHeading(stringResource(R.string.equipment_status_missing)) }
                items(missing, key = { "m-" + it.id }) { ResultRow(it) }
            }
            if (onLoan.isNotEmpty()) {
                item { SectionHeading(stringResource(R.string.equipment_status_on_loan)) }
                items(onLoan, key = { "l-" + it.id }) { ResultRow(it) }
            }
            if (count.unknown.isNotEmpty()) {
                item { SectionHeading(stringResource(R.string.equipment_status_unknown)) }
                items(count.unknown, key = { "u-$it" }) { code ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(code, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (count.editable) {
                            TextButton(onClick = { actions.onRemoveUnknown(code) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.equipment_remove_unknown)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SendCard(count: EquipmentCount, work: EquipmentWork, failed: Boolean, actions: EquipmentResultActions) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (count.sent) {
                Text(
                    stringResource(R.string.equipment_sent_at, dateTime(count.sentAt ?: 0L)),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("sent"),
                )
                val url = count.sentUrl
                if (!url.isNullOrBlank()) {
                    OutlinedButton(onClick = { actions.onOpen(url) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(stringResource(R.string.equipment_open_in_checkout)) }
                }
                Button(onClick = actions.onFinish, modifier = Modifier.fillMaxWidth().height(56.dp).testTag("finish")) { Text(stringResource(R.string.equipment_finish)) }
            } else {
                Text(stringResource(R.string.equipment_send_hint), style = MaterialTheme.typography.bodyMedium)
                if (count.fixed) Text(stringResource(R.string.equipment_not_sent_yet), style = MaterialTheme.typography.bodyMedium)
                val sending = work == EquipmentWork.SENDING
                Button(onClick = actions.onSend, enabled = !sending, modifier = Modifier.fillMaxWidth().height(56.dp).testTag("send")) {
                    if (sending) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(stringResource(if (sending) R.string.equipment_sending else if (failed || count.fixed) R.string.equipment_send_again else R.string.equipment_send))
                }
            }
        }
    }
}

@Composable
private fun ResultRow(item: EquipmentItem) {
    Column(Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(item.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            listOf(item.assetTag, item.location).filter { it.isNotBlank() }.joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun foundOf(count: EquipmentCount): String = pluralStringResource(R.plurals.equipment_found_of, count.items.size, count.found, count.items.size)

@Composable
private fun dateTime(millis: Long): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(currentLocale()).format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))
