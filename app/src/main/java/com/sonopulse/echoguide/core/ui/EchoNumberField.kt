package com.sonopulse.echoguide.core.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sonopulse.echoguide.R

/** Decimal separators the number fields accept: '.', ',' and the Arabic decimal separator '٫'. */
private fun Char.isDecimalSeparator() = this == '.' || this == ',' || this == '٫'

/**
 * Input filter of [EchoNumberField]: digits in any script (Western, Arabic-Indic ٠–٩, Eastern
 * Arabic / Persian ۰–۹; converted later by [normalizeNumberInput]) and at most ONE decimal
 * separator, so "2..5" or "2.5,1" are rejected while typing instead of showing an error.
 */
internal fun acceptNumberInput(input: String, maxLength: Int = 7): Boolean =
    input.length <= maxLength &&
        input.all { it.isDigit() || it.isDecimalSeparator() } &&
        input.count { it.isDecimalSeparator() } <= 1

/** "0.2–5": the limits without trailing zeros. */
internal fun rangeLabel(range: ClosedFloatingPointRange<Double>): String =
    "${range.start.toString().removeSuffix(".0")}–${range.endInclusive.toString().removeSuffix(".0")}"

/** The one numeric input of the app (calculators and Z-scores): decimal keyboard, filtered input. */
@Composable
fun EchoNumberField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    isError: Boolean,
    imeAction: ImeAction = ImeAction.Next,
    modifier: Modifier = Modifier.fillMaxWidth(),
    /** Unit shown after the number ("cm/s"), so the label stays short enough not to be cut off. */
    unit: String? = null,
    /** Accepted values, shown under the field while [isError] is set (usually a wrong unit). */
    range: ClosedFloatingPointRange<Double>? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = { input -> if (acceptNumberInput(input)) onValueChange(input) },
        label = { Text(label, maxLines = 1) },
        singleLine = true,
        isError = isError,
        suffix = unit?.let { u -> { Text(ltr(u), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } },
        supportingText = if (isError && range != null) {
            { Text(stringResource(R.string.calc_valid_range, ltr(rangeLabel(range)))) }
        } else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = imeAction),
        modifier = modifier.padding(vertical = 3.dp)
    )
}
