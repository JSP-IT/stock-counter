package fi.jspit.stockcounter.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageAnalysis
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.NoPhotography
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import fi.jspit.stockcounter.R
import fi.jspit.stockcounter.model.Item
import fi.jspit.stockcounter.model.Quantity
import fi.jspit.stockcounter.model.ScanDebouncer
import zxingcpp.BarcodeReader
import java.util.concurrent.Executors

class ScanActions(
    val onBack: () -> Unit,
    val onCode: (String) -> Unit,
    val onChoose: (String, Long) -> Unit,
    val onAdd: (Long, Quantity) -> Unit,
    val onOpenItem: (Long) -> Unit,
    val onAddProduct: (String) -> Unit,
    val onUndo: () -> Unit,
    val onAddOnScan: (Boolean) -> Unit,
    val onDismissResult: () -> Unit,
)

/**
 * Scanning: the camera on top, the last scanned product below with big buttons. [camera] draws the camera view
 * and reports codes; tests replace it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerScreen(
    result: ScanResult?,
    itemsById: Map<Long, Item>,
    addOnScan: Boolean,
    canUndo: Boolean,
    actions: ScanActions,
    camera: @Composable (torch: Boolean, onCode: (String) -> Unit) -> Unit = { torch, onCode -> CameraScanner(torch, onCode) },
) {
    var torch by rememberSaveable { mutableStateOf(false) }
    var typing by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = actions.onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back)) } },
                title = { Text(stringResource(R.string.action_scan)) },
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
                // The frame shows where to hold the code; the whole picture is read.
                Box(Modifier.fillMaxWidth(0.8f).height(150.dp).border(BorderStroke(3.dp, Color.White.copy(alpha = 0.85f)), RoundedCornerShape(16.dp)))
            }
            Surface(tonalElevation = 3.dp) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.scan_add_one), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Switch(checked = addOnScan, onCheckedChange = actions.onAddOnScan, modifier = Modifier.testTag("addOnScan"))
                    }
                    ScanResultCard(result, itemsById, canUndo, actions)
                }
            }
        }
    }
    if (typing) {
        TypeCodeDialog(onDismiss = { typing = false }, onCode = { typing = false; actions.onCode(it) })
    }
}

@Composable
private fun ScanResultCard(result: ScanResult?, itemsById: Map<Long, Item>, canUndo: Boolean, actions: ScanActions) {
    Card(Modifier.fillMaxWidth().testTag("scanResult")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (result) {
                null -> Text(stringResource(R.string.scan_hint), style = MaterialTheme.typography.bodyLarge)
                is ScanResult.Found -> {
                    val item = itemsById[result.itemId]
                    if (item == null) {
                        Text(stringResource(R.string.scan_hint))
                    } else {
                        Text(item.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (item.location.isNotBlank()) Text(stringResource(R.string.label_location_value, item.location), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.scan_counted, item.counted?.let { quantityText(it, item.unit) } ?: "–"),
                                style = MaterialTheme.typography.headlineSmall,
                                modifier = Modifier.weight(1f).testTag("scanCounted"),
                            )
                            StatusBadge(item)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = { actions.onAdd(item.id, Quantity.of(-1)) }, modifier = Modifier.weight(1f).height(56.dp)) { Text("−1", style = MaterialTheme.typography.titleLarge) }
                            FilledTonalButton(onClick = { actions.onAdd(item.id, Quantity.ONE) }, modifier = Modifier.weight(1f).height(56.dp).testTag("scanPlus")) { Text("+1", style = MaterialTheme.typography.titleLarge) }
                            Button(onClick = { actions.onOpenItem(item.id) }, modifier = Modifier.weight(1.3f).height(56.dp)) { Text(stringResource(R.string.action_edit_count), maxLines = 1) }
                        }
                        if (canUndo) {
                            TextButton(onClick = actions.onUndo) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.action_undo))
                            }
                        }
                    }
                }
                is ScanResult.Several -> {
                    Text(stringResource(R.string.scan_several, result.code), style = MaterialTheme.typography.titleMedium)
                    result.itemIds.mapNotNull { itemsById[it] }.forEach { item ->
                        OutlinedButton(onClick = { actions.onChoose(result.code, item.id) }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                            Text(listOf(item.title, item.location).filter { it.isNotBlank() }.joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                is ScanResult.Unknown -> {
                    Text(stringResource(R.string.scan_unknown, result.code), style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("scanUnknown"))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { actions.onAddProduct(result.code) }, modifier = Modifier.weight(1f).height(56.dp).testTag("scanAddProduct")) { Text(stringResource(R.string.action_add_product)) }
                        OutlinedButton(onClick = actions.onDismissResult, modifier = Modifier.weight(1f).height(56.dp)) { Text(stringResource(R.string.action_ignore)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun TypeCodeDialog(onDismiss: () -> Unit, onCode: (String) -> Unit) {
    var code by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.action_type_code)) },
        text = {
            OutlinedTextField(
                value = code,
                onValueChange = { code = it.take(100) },
                label = { Text(stringResource(R.string.label_barcode_or_sku)) },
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

/** The camera with barcode reading, or a request for the camera permission when it has not been given. */
@Composable
fun CameraScanner(torch: Boolean, onCode: (String) -> Unit) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var denied by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        denied = !it
    }
    if (granted) {
        CameraPreview(torch, onCode)
    } else {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Filled.NoPhotography, contentDescription = null, tint = Color.White, modifier = Modifier.size(48.dp))
            Text(stringResource(R.string.camera_permission_body), color = Color.White, textAlign = TextAlign.Center)
            Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }, modifier = Modifier.testTag("allowCamera")) { Text(stringResource(R.string.action_allow_camera)) }
            if (denied) {
                OutlinedButton(onClick = {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                }) { Text(stringResource(R.string.action_open_settings), color = Color.White) }
            }
        }
    }
}

/** CameraX preview with zxing-cpp reading every frame on a background thread. */
@Composable
private fun CameraPreview(torch: Boolean, onCode: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnCode by rememberUpdatedState(onCode)
    val controller = remember { LifecycleCameraController(context) }
    DisposableEffect(lifecycleOwner) {
        val executor = Executors.newSingleThreadExecutor()
        val reader = BarcodeReader(
            BarcodeReader.Options().apply {
                formats = SupportedFormats.all
                tryHarder = true
                tryRotate = true
                tryInvert = true
            },
        )
        val debouncer = ScanDebouncer()
        val mainExecutor = ContextCompat.getMainExecutor(context)
        controller.imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
        controller.setImageAnalysisAnalyzer(executor) { image ->
            val text = image.use { runCatching { reader.read(it) }.getOrDefault(emptyList()) }
                .firstNotNullOfOrNull { result -> result.text?.takeIf { it.isNotBlank() } }
            if (text != null && debouncer.accept(text, System.currentTimeMillis())) {
                mainExecutor.execute { currentOnCode(text) }
            }
        }
        controller.bindToLifecycle(lifecycleOwner)
        onDispose {
            controller.clearImageAnalysisAnalyzer()
            controller.unbind()
            executor.shutdown()
        }
    }
    DisposableEffect(torch) {
        controller.enableTorch(torch)
        onDispose { }
    }
    AndroidView(
        factory = { PreviewView(it).apply { this.controller = controller; scaleType = PreviewView.ScaleType.FILL_CENTER } },
        modifier = Modifier.fillMaxSize(),
    )
}

/** The barcode types the scanner reads. Listed in the README. */
object SupportedFormats {
    val all: Set<BarcodeReader.Format> = setOf(
        BarcodeReader.Format.EAN_13,
        BarcodeReader.Format.EAN_8,
        BarcodeReader.Format.UPC_A,
        BarcodeReader.Format.UPC_E,
        BarcodeReader.Format.CODE_128,
        BarcodeReader.Format.CODE_39,
        BarcodeReader.Format.CODE_93,
        BarcodeReader.Format.CODABAR,
        BarcodeReader.Format.ITF,
        BarcodeReader.Format.DATA_BAR,
        BarcodeReader.Format.DATA_BAR_EXP,
        BarcodeReader.Format.QR_CODE,
        BarcodeReader.Format.DATA_MATRIX,
        BarcodeReader.Format.PDF_417,
        BarcodeReader.Format.AZTEC,
    )
}
