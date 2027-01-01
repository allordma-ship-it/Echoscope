package com.sonopulse.echoguide.features.calculators

import androidx.annotation.StringRes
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sonopulse.echoguide.R
import com.sonopulse.echoguide.core.ui.EchoCaution
import com.sonopulse.echoguide.core.ui.EchoCritical
import com.sonopulse.echoguide.core.ui.EchoNormal
import com.sonopulse.echoguide.core.ui.EchoNumberField
import com.sonopulse.echoguide.core.ui.ltr
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow

/**
 * Pediatric reference model of the Pediatric Heart Network Normal Echocardiogram Database:
 * Lopez L, Colan SD, Stylianou M, et al. Relationship of echocardiographic Z scores adjusted for
 * body surface area to age, sex, race, and ethnicity. Circ Cardiovasc Imaging 2017;10:e006979,
 * Table 2 (healthy non-obese children ≤ 18 years, BSA by Haycock).
 *
 * Z = (X / BSA^[alpha] − [mean]) / [sd], with X in the paper's unit ([unitIsCm]: cm, otherwise mm;
 * the app always takes millimetres). The indexed value X / BSA^α is normally distributed, so the
 * predicted mean is [mean]·BSA^α and Z ± 2 is ([mean] ± 2·[sd])·BSA^α.
 */
enum class CardiacStructure(
    @StringRes val labelRes: Int,
    val alpha: Double,
    val mean: Double,
    val sd: Double,
    val unitIsCm: Boolean = true,
    val group: StructureGroup
) {
    MITRAL_AP(R.string.zs_mv_ap, 0.50, 2.31, 0.24, group = StructureGroup.VALVE),
    MITRAL_LAT(R.string.zs_mv_lat, 0.50, 2.23, 0.22, group = StructureGroup.VALVE),
    TRICUSPID_AP(R.string.zs_tv_ap, 0.50, 2.36, 0.28, group = StructureGroup.VALVE),
    TRICUSPID_LAT(R.string.zs_tv_lat, 0.50, 2.36, 0.29, group = StructureGroup.VALVE),
    AORTIC_ANNULUS(R.string.zs_aortic_annulus, 0.50, 1.48, 0.14, group = StructureGroup.VALVE),
    PULMONARY_ANNULUS_SAX(R.string.zs_pv_sax, 0.50, 1.91, 0.24, group = StructureGroup.VALVE),
    PULMONARY_ANNULUS_LAX(R.string.zs_pv_lax, 0.50, 2.01, 0.28, group = StructureGroup.VALVE),
    AORTIC_SINUSES(R.string.zs_aortic_sinuses, 0.50, 2.06, 0.18, group = StructureGroup.AORTA),
    SINOTUBULAR_JUNCTION(R.string.zs_stj, 0.50, 1.69, 0.16, group = StructureGroup.AORTA),
    ASCENDING_AORTA(R.string.zs_aao, 0.50, 1.79, 0.18, group = StructureGroup.AORTA),
    ARCH_PROXIMAL(R.string.zs_arch_prox, 0.50, 1.53, 0.23, group = StructureGroup.AORTA),
    ARCH_DISTAL(R.string.zs_arch_dist, 0.50, 1.36, 0.19, group = StructureGroup.AORTA),
    ISTHMUS(R.string.zs_isthmus, 0.50, 1.25, 0.18, group = StructureGroup.AORTA),
    LMCA(R.string.zs_lmca, 0.45, 2.95, 0.57, unitIsCm = false, group = StructureGroup.CORONARY),
    LAD(R.string.zs_lad, 0.45, 1.90, 0.34, unitIsCm = false, group = StructureGroup.CORONARY),
    RCA(R.string.zs_rca, 0.45, 2.32, 0.55, unitIsCm = false, group = StructureGroup.CORONARY),
    MAIN_PA(R.string.zs_main_pa, 0.50, 1.82, 0.24, group = StructureGroup.PULMONARY),
    RIGHT_PA(R.string.zs_rpa, 0.50, 1.07, 0.18, group = StructureGroup.PULMONARY),
    LEFT_PA(R.string.zs_lpa, 0.50, 1.10, 0.18, group = StructureGroup.PULMONARY),
    LVIDD(R.string.zs_lvidd, 0.45, 3.89, 0.33, group = StructureGroup.LV),
    IVSD(R.string.zs_ivsd, 0.40, 0.58, 0.09, group = StructureGroup.LV),
    LVPWD(R.string.zs_lvpwd, 0.40, 0.57, 0.09, group = StructureGroup.LV);

    private val mmPerUnit: Double get() = if (unitIsCm) 10.0 else 1.0

    val isCoronary: Boolean get() = group == StructureGroup.CORONARY

    fun predictedMeanMm(bsa: Double): Double = mean * bsa.pow(alpha) * mmPerUnit

    fun zScore(measuredMm: Double, bsa: Double): Double =
        (measuredMm / mmPerUnit / bsa.pow(alpha) - mean) / sd

    /** Value (mm) that corresponds to the given Z-score at this BSA. */
    fun valueAtZ(z: Double, bsa: Double): Double = (mean + z * sd) * bsa.pow(alpha) * mmPerUnit
}

enum class StructureGroup { VALVE, AORTA, CORONARY, PULMONARY, LV }

/** Coronary artery classification in Kawasaki disease by Z-score (AHA scientific statement 2017, McCrindle et al.). */
enum class KawasakiClass { NO_INVOLVEMENT, DILATION, SMALL_ANEURYSM, MEDIUM_ANEURYSM, LARGE_ANEURYSM }

object KawasakiCriteria {
    fun classify(z: Double, diameterMm: Double): KawasakiClass = when {
        z >= 10.0 || (z >= 2.5 && diameterMm >= 8.0) -> KawasakiClass.LARGE_ANEURYSM
        z >= 5.0 -> KawasakiClass.MEDIUM_ANEURYSM
        z >= 2.5 -> KawasakiClass.SMALL_ANEURYSM
        z >= 2.0 -> KawasakiClass.DILATION
        else -> KawasakiClass.NO_INVOLVEMENT
    }
}

enum class ZInterpretation { NORMAL, BORDERLINE, SIGNIFICANT }

object ZScoreMath {
    /** Haycock formula: BSA (m²) = 0.024265 × W(kg)^0.5378 × H(cm)^0.3964. */
    fun haycockBsa(weightKg: Double, heightCm: Double): Double =
        0.024265 * weightKg.pow(0.5378) * heightCm.pow(0.3964)

    fun interpret(z: Double): ZInterpretation = when {
        abs(z) <= 2.0 -> ZInterpretation.NORMAL
        abs(z) <= 2.5 -> ZInterpretation.BORDERLINE
        else -> ZInterpretation.SIGNIFICANT
    }
}

private val ZTeal: Color @Composable get() = EchoNormal       // normal
private val ZAmber: Color @Composable get() = EchoCaution     // borderline
private val ZRed: Color @Composable get() = EchoCritical      // abnormal

/** Accepts Western, Arabic-Indic (٠–٩) and Eastern Arabic-Indic (۰–۹) digits, with '.', ',' or '٫'. */
internal fun normalizeNumberInput(input: String): String = buildString(input.length) {
    input.forEach { c ->
        append(
            when (c) {
                in '\u0660'..'\u0669' -> '0' + (c - '\u0660')
                in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0')
                ',', '\u066B' -> '.'
                else -> c
            }
        )
    }
}

private fun String.toPositiveDoubleOrNull(): Double? =
    normalizeNumberInput(this).trim().toDoubleOrNull()?.takeIf { it > 0.0 && it.isFinite() }

private fun Double.fmt(decimals: Int): String = String.format(Locale.US, "%.${decimals}f", this)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZScoreCalculatorScreen(modifier: Modifier = Modifier) {
    var weightText by rememberSaveable { mutableStateOf("") }
    var heightText by rememberSaveable { mutableStateOf("") }
    var measuredText by rememberSaveable { mutableStateOf("") }
    var structureName by rememberSaveable { mutableStateOf(CardiacStructure.AORTIC_ANNULUS.name) }
    var menuExpanded by remember { mutableStateOf(false) }

    val structure = CardiacStructure.valueOf(structureName)
    val weight = weightText.inRange(EchoInputRange.WEIGHT_KG)
    val height = heightText.inRange(EchoInputRange.HEIGHT_CM)
    val measured = measuredText.toPositiveDoubleOrNull()?.takeIf { it <= 120.0 }
    val bsa = if (weight != null && height != null) ZScoreMath.haycockBsa(weight, height) else null

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.Calculate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.size(10.dp))
            Text(
                text = stringResource(R.string.zscore_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        EchoCard {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                EchoNumberField(
                    value = weightText,
                    onValueChange = { weightText = it },
                    label = stringResource(R.string.zscore_weight),
                    isError = weightText.isNotBlank() && weight == null,
                    modifier = Modifier.weight(1f),
                    range = EchoInputRange.WEIGHT_KG
                )
                EchoNumberField(
                    value = heightText,
                    onValueChange = { heightText = it },
                    label = stringResource(R.string.zscore_height),
                    isError = heightText.isNotBlank() && height == null,
                    modifier = Modifier.weight(1f),
                    range = EchoInputRange.HEIGHT_CM
                )
            }
            Spacer(Modifier.height(12.dp))
            ResultRow(
                label = stringResource(R.string.zscore_bsa),
                value = bsa?.let { "${it.fmt(3)} m²" } ?: "—"
            )
        }

        EchoCard {
            ExposedDropdownMenuBox(
                expanded = menuExpanded,
                onExpandedChange = { menuExpanded = it }
            ) {
                OutlinedTextField(
                    value = stringResource(structure.labelRes),
                    onValueChange = {},
                    readOnly = true,
                    singleLine = true,
                    label = { Text(stringResource(R.string.zscore_structure)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuExpanded) },
                    colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    CardiacStructure.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(stringResource(option.labelRes)) },
                            onClick = {
                                structureName = option.name
                                menuExpanded = false
                            },
                            contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            EchoNumberField(
                value = measuredText,
                onValueChange = { measuredText = it },
                label = stringResource(R.string.zscore_measured),
                isError = measuredText.isNotBlank() && measured == null,
                imeAction = ImeAction.Done,
                modifier = Modifier.fillMaxWidth()
            )
        }

        ResultCard(structure = structure, bsa = bsa, measured = measured)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = {
                weightText = ""
                heightText = ""
                measuredText = ""
                structureName = CardiacStructure.AORTIC_ANNULUS.name
            }) {
                Text(stringResource(R.string.zscore_reset))
            }
        }

        Row(verticalAlignment = Alignment.Top) {
            Icon(
                Icons.Outlined.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.size(6.dp))
            Text(
                text = stringResource(R.string.zscore_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ResultCard(structure: CardiacStructure, bsa: Double?, measured: Double?) {
    EchoCard {
        if (bsa == null) {
            Text(
                text = stringResource(R.string.zscore_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@EchoCard
        }

        val predicted = structure.predictedMeanMm(bsa)
        ResultRow(stringResource(R.string.zscore_predicted), "${predicted.fmt(1)} mm")
        ResultRow(
            stringResource(R.string.zscore_range),
            "${structure.valueAtZ(-2.0, bsa).fmt(1)} – ${structure.valueAtZ(2.0, bsa).fmt(1)} mm"
        )

        if (measured == null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.zscore_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@EchoCard
        }

        val z = structure.zScore(measured, bsa)
        val interpretation = ZScoreMath.interpret(z)
        val (color, labelRes) = when (interpretation) {
            ZInterpretation.NORMAL -> ZTeal to R.string.zscore_normal
            ZInterpretation.BORDERLINE -> ZAmber to R.string.zscore_borderline
            ZInterpretation.SIGNIFICANT -> ZRed to R.string.zscore_significant
        }

        HorizontalDivider(
            modifier = Modifier.padding(vertical = 12.dp),
            color = MaterialTheme.colorScheme.outlineVariant
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = stringResource(R.string.zscore_value),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = ltr((if (z > 0) "+" else "") + z.fmt(2)),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    color = color
                )
            }
            Box(
                modifier = Modifier
                    .background(color.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                    .border(1.dp, color, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(10.dp)
                            .background(color, CircleShape)
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelLarge,
                        color = color
                    )
                }
            }
        }
        if (structure.isCoronary) {
            val kd = KawasakiCriteria.classify(z, measured)
            val kdColor = when (kd) {
                KawasakiClass.NO_INVOLVEMENT -> ZTeal
                KawasakiClass.DILATION -> ZAmber
                else -> ZRed
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.zs_kawasaki_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(
                    when (kd) {
                        KawasakiClass.NO_INVOLVEMENT -> R.string.zs_kd_none
                        KawasakiClass.DILATION -> R.string.zs_kd_dilation
                        KawasakiClass.SMALL_ANEURYSM -> R.string.zs_kd_small
                        KawasakiClass.MEDIUM_ANEURYSM -> R.string.zs_kd_medium
                        KawasakiClass.LARGE_ANEURYSM -> R.string.zs_kd_large
                    }
                ),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = kdColor,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .fillMaxWidth()
                    .background(kdColor.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                    .border(1.dp, kdColor.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "${stringResource(structure.labelRes)}: ${ltr("${measured.fmt(1)} mm @ BSA ${bsa.fmt(2)} m²")}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ResultRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = ltr(value),
            style = MaterialTheme.typography.titleMedium,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

/** Standard card used across the app (theme card surface). */
@Composable
fun EchoCard(
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), content = content)
    }
}
