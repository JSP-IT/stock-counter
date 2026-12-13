package fi.jspit.stockcounter.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import fi.jspit.stockcounter.R
import fi.jspit.stockcounter.suite.Addresses
import fi.jspit.stockcounter.suite.SignInMethod
import fi.jspit.stockcounter.suite.SuiteConfig

/**
 * Setting up "Count equipment from the suite": the address of Equipment Checkout and how to sign in. The addresses
 * are entered once. Turning the integration off forgets them and every token.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EquipmentSetupScreen(
    config: SuiteConfig?,
    hasToken: Boolean,
    onBack: () -> Unit,
    onSave: (SuiteConfig, String?) -> Unit,
    onRemove: () -> Unit,
    signedIn: Boolean = false,
    onSignOut: () -> Unit = {},
) {
    var equipment by rememberSaveable { mutableStateOf(config?.equipmentUrl.orEmpty()) }
    var issuer by rememberSaveable { mutableStateOf(config?.issuer.orEmpty()) }
    var method by rememberSaveable { mutableStateOf(config?.method ?: SignInMethod.SUITE) }
    var token by rememberSaveable { mutableStateOf("") }
    var tried by rememberSaveable { mutableStateOf(false) }
    var confirmRemove by rememberSaveable { mutableStateOf(false) }
    val equipmentUrl = Addresses.normalize(equipment)
    val issuerUrl = Addresses.normalize(issuer)
    val tokenOk = token.isNotBlank() || (hasToken && config != null && config.method == SignInMethod.API_TOKEN && config.equipmentUrl == equipmentUrl)
    val valid = equipmentUrl != null && if (method == SignInMethod.SUITE) issuerUrl != null else tokenOk
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back)) } },
                title = { Text(stringResource(R.string.equipment_setup_title)) },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.equipment_setup_body), style = MaterialTheme.typography.bodyLarge)
            OutlinedTextField(
                value = equipment,
                onValueChange = { equipment = it.take(300) },
                label = { Text(stringResource(R.string.equipment_setup_checkout)) },
                supportingText = {
                    Text(stringResource(if (tried && equipmentUrl == null) R.string.equipment_setup_address_error else R.string.equipment_setup_checkout_hint))
                },
                isError = tried && equipmentUrl == null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth().testTag("checkoutAddress"),
            )
            Text(stringResource(R.string.equipment_setup_method), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.semantics { heading() })
            Column(Modifier.selectableGroup()) {
                MethodChoice(stringResource(R.string.equipment_setup_method_suite), method == SignInMethod.SUITE, "methodSuite") { method = SignInMethod.SUITE }
                MethodChoice(stringResource(R.string.equipment_setup_method_token), method == SignInMethod.API_TOKEN, "methodToken") { method = SignInMethod.API_TOKEN }
            }
            if (method == SignInMethod.SUITE) {
                OutlinedTextField(
                    value = issuer,
                    onValueChange = { issuer = it.take(300) },
                    label = { Text(stringResource(R.string.equipment_setup_issuer)) },
                    supportingText = {
                        Text(stringResource(if (tried && issuerUrl == null) R.string.equipment_setup_address_error else R.string.equipment_setup_issuer_hint))
                    },
                    isError = tried && issuerUrl == null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth().testTag("issuerAddress"),
                )
            } else {
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it.take(500) },
                    label = { Text(stringResource(R.string.equipment_setup_token)) },
                    supportingText = {
                        Text(stringResource(if (tried && !tokenOk) R.string.equipment_setup_token_error else if (hasToken) R.string.equipment_setup_token_kept else R.string.equipment_setup_token_hint))
                    },
                    isError = tried && !tokenOk,
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth().testTag("apiToken"),
                )
            }
            Text(stringResource(R.string.equipment_setup_privacy), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(
                onClick = {
                    tried = true
                    if (valid && equipmentUrl != null) {
                        onSave(SuiteConfig(equipmentUrl, method, if (method == SignInMethod.SUITE) issuerUrl.orEmpty() else ""), token.trim().ifEmpty { null })
                    }
                },
                modifier = Modifier.fillMaxWidth().height(56.dp).testTag("saveSetup"),
            ) { Text(stringResource(R.string.action_save)) }
            if (config != null) {
                HorizontalDivider()
                if (signedIn && config.method == SignInMethod.SUITE) {
                    OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("signOut")) {
                        Text(stringResource(R.string.equipment_sign_out))
                    }
                }
                OutlinedButton(onClick = { confirmRemove = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Text(stringResource(R.string.equipment_setup_remove))
                }
            }
        }
    }
    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text(stringResource(R.string.equipment_setup_remove_title)) },
            text = { Text(stringResource(R.string.equipment_setup_remove_body)) },
            confirmButton = { TextButton(onClick = { confirmRemove = false; onRemove() }) { Text(stringResource(R.string.equipment_setup_remove)) } },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun MethodChoice(label: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected, role = Role.RadioButton, onClick = onClick).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, modifier = Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
    }
}
