package fi.jspit.stockcounter.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fi.jspit.stockcounter.R
import fi.jspit.stockcounter.model.Item
import fi.jspit.stockcounter.model.ItemStatus
import fi.jspit.stockcounter.model.Quantity
import fi.jspit.stockcounter.ui.theme.LocalStatusColors
import java.math.BigDecimal
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.util.Locale

/** The locale of the current configuration (the language chosen in the app or the system). */
@Composable
@ReadOnlyComposable
fun currentLocale(): Locale = LocalLocale.current.platformLocale

@Composable
@ReadOnlyComposable
fun decimalSeparator(): Char = DecimalFormatSymbols.getInstance(currentLocale()).decimalSeparator

/** Formats a quantity for the screen, with the unit when there is one: "12,5 kg". */
@Composable
@ReadOnlyComposable
fun quantityText(quantity: Quantity, unit: String = ""): String {
    val text = quantity.format(decimalSeparator())
    return if (unit.isBlank()) text else "$text $unit"
}

@Composable
@ReadOnlyComposable
fun moneyText(cents: Long, signed: Boolean = false): String {
    val format = NumberFormat.getNumberInstance(currentLocale()).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }
    val text = format.format(BigDecimal.valueOf(cents, 2))
    return if (signed && cents > 0) "+$text" else text
}

data class StatusStyle(val icon: ImageVector, val color: Color, val container: Color, val label: String)

@Composable
fun statusStyle(status: ItemStatus): StatusStyle {
    val c = LocalStatusColors.current
    return when (status) {
        ItemStatus.NOT_COUNTED -> StatusStyle(Icons.Filled.RemoveCircleOutline, c.neutral, c.neutralContainer, stringResource(R.string.status_not_counted))
        ItemStatus.MATCH -> StatusStyle(Icons.Filled.Check, c.match, c.matchContainer, stringResource(R.string.status_match))
        ItemStatus.OVER -> StatusStyle(Icons.Filled.ArrowUpward, c.over, c.overContainer, stringResource(R.string.status_over))
        ItemStatus.SHORT -> StatusStyle(Icons.Filled.ArrowDownward, c.short, c.shortContainer, stringResource(R.string.status_short))
        ItemStatus.UNEXPECTED -> StatusStyle(Icons.AutoMirrored.Outlined.HelpOutline, c.over, c.overContainer, stringResource(R.string.status_unexpected))
    }
}

/** The status of an item as an icon and a text, with the difference: "Short −3". */
@Composable
fun StatusBadge(item: Item, modifier: Modifier = Modifier) {
    val style = statusStyle(item.status)
    val difference = item.difference
    val text = if (difference != null && item.status != ItemStatus.MATCH && item.expected != null) {
        "${style.label} ${difference.formatSigned(decimalSeparator()).replace('-', '−')}"
    } else {
        style.label
    }
    Row(
        modifier = modifier
            .background(style.container, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(style.icon, contentDescription = null, tint = style.color, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, color = style.color, style = MaterialTheme.typography.labelLarge)
    }
}

/**
 * Big minus and plus buttons around a quantity field, for counting with gloves on. [onCommit] receives the
 * typed value when the keyboard's Done is pressed.
 */
@Composable
fun QuantityStepper(
    text: String,
    onTextChange: (String) -> Unit,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    onCommit: () -> Unit,
    isError: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val minus = stringResource(R.string.action_minus_one)
    val plus = stringResource(R.string.action_plus_one)
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        FilledTonalIconButton(onClick = onMinus, enabled = enabled, modifier = Modifier.size(72.dp).semantics { contentDescription = minus }.testTag("minus")) {
            Icon(Icons.Filled.Remove, contentDescription = null, modifier = Modifier.size(36.dp))
        }
        OutlinedTextField(
            value = text,
            onValueChange = onTextChange,
            modifier = Modifier.weight(1f).testTag("quantity"),
            enabled = enabled,
            singleLine = true,
            isError = isError,
            textStyle = MaterialTheme.typography.headlineMedium.copy(textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onCommit() }),
            label = { Text(stringResource(R.string.label_counted)) },
        )
        FilledTonalIconButton(onClick = onPlus, enabled = enabled, modifier = Modifier.size(72.dp).semantics { contentDescription = plus }.testTag("plus")) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(36.dp))
        }
    }
}

/** A labelled figure for summaries. */
@Composable
fun StatTile(label: String, value: String, color: Color, container: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(container, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = color)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = color)
    }
}

/** A centred message for empty lists. */
@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier, actions: @Composable () -> Unit = {}) {
    Box(modifier = modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Text(body, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            actions()
        }
    }
}

/** The text of a quantity field parsed with the decimal separator of the screen. Null when the text is invalid. */
fun parseTyped(text: String, decimalSeparator: Char): Quantity.ParseResult = Quantity.parse(text, decimalComma = decimalSeparator == ',')
