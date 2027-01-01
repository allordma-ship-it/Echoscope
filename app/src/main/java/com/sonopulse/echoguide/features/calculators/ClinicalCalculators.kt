package com.sonopulse.echoguide.features.calculators

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.unit.sp
import com.sonopulse.echoguide.R
import com.sonopulse.echoguide.core.data.AppLanguage
import com.sonopulse.echoguide.core.data.GuideStep
import com.sonopulse.echoguide.core.ui.EchoCaution
import com.sonopulse.echoguide.core.ui.EchoCritical
import com.sonopulse.echoguide.core.ui.EchoMuted
import com.sonopulse.echoguide.core.ui.EchoNormal
import com.sonopulse.echoguide.core.ui.EchoNumberField
import com.sonopulse.echoguide.core.ui.EchoPrimary
import com.sonopulse.echoguide.core.ui.EchoPrimaryFill
import com.sonopulse.echoguide.core.ui.EchoSky
import com.sonopulse.echoguide.core.ui.EchoText
import com.sonopulse.echoguide.core.ui.ltr
import java.util.Locale
import kotlin.math.PI
import kotlin.math.pow

// ---------------------------------------------------------------------------------------------
// Clinical echo calculations (ASE / EACVI 2009, 2015, 2017; ASE 2025 diastology; ACC/AHA 2020; ESC/ERS 2022)
// ---------------------------------------------------------------------------------------------

enum class Severity { NORMAL, MILD, MODERATE, SEVERE, INDETERMINATE }

/** Aortic valve area by the continuity equation. */
data class ContinuityResult(val lvotAreaCm2: Double, val strokeVolumeMl: Double, val avaCm2: Double, val dvi: Double, val severity: Severity)

/** Right-atrial pressure from the IVC and the systolic PA / RV pressure from the TR jet. */
data class RvspResult(val rapMmHg: Int, val gradientMmHg: Double, val rvspMmHg: Double, val phProbability: Severity)

/** What the ASE 2025 algorithm concludes. */
enum class DiastolicOutcome {
    NORMAL,
    GRADE_1,
    GRADE_2,
    GRADE_3,
    /** LA pressure likely normal after the second step, but the criteria for a grade are not met. */
    NORMAL_LAP,
    /** Primary variables discordant or incomplete and no second-step variable entered. */
    NEEDS_MORE_DATA
}

/** Diastolic function and LA pressure (ASE 2025): the outcome and how many criteria led to it. */
data class DiastolicResult(
    val eOverA: Double,
    val eOverEPrimeAverage: Double,
    val outcome: DiastolicOutcome,
    val ePrimeReduced: Boolean,
    val eOverEPrimeIncreased: Boolean,
    /** Primary criteria (e', E/e', TR Vmax): positive / available. */
    val primaryPositive: Int,
    val primaryAvailable: Int,
    /** Second step (LARS, pulmonary vein S/D, LAVI, IVRT): positive / available; 0 / 0 when not needed or not entered. */
    val secondStepPositive: Int = 0,
    val secondStepAvailable: Int = 0
)

/** [severity] is MILD above 1.5 cm² (not severe) and SEVERE at or below; [verySevere] at ≤ 1.0 cm². */
data class MvaResult(val mvaCm2: Double, val severity: Severity, val verySevere: Boolean)

/**
 * Accepted calculator inputs. Wide enough for extreme pathology, narrow enough to reject the usual
 * unit mistakes (mm for cm, m/s for cm/s, m for cm) instead of computing a wrong result from them.
 */
object EchoInputRange {
    val LVOT_DIAMETER_CM = 1.0..4.0
    val LVOT_VTI_CM = 3.0..60.0
    val AV_VTI_CM = 5.0..250.0
    val TR_VMAX_M_S = 0.5..7.0
    val IVC_CM = 0.2..5.0
    val COLLAPSE_PERCENT = 0.0..100.0
    val MITRAL_E_A_CM_S = 10.0..300.0
    val E_PRIME_CM_S = 1.0..35.0
    val LAVI_ML_M2 = 5.0..250.0
    val LARS_PERCENT = 1.0..80.0
    val PV_S_D = 0.1..5.0
    val IVRT_MS = 20.0..200.0
    val PHT_MS = 20.0..800.0
    val WEIGHT_KG = 0.4..250.0
    val HEIGHT_CM = 25.0..250.0
}

object EchoCalc {
    /** LVOT area = π (D/2)², SV = area × LVOT VTI, AVA = SV / AV VTI (cm, cm², ml). */
    fun continuity(lvotDiameterCm: Double, lvotVtiCm: Double, avVtiCm: Double): ContinuityResult {
        val area = PI * (lvotDiameterCm / 2).pow(2)
        val sv = area * lvotVtiCm
        val ava = sv / avVtiCm
        return ContinuityResult(area, sv, ava, lvotVtiCm / avVtiCm, avaSeverity(ava))
    }

    /** Normal > 2.0, mild 1.5–2.0, moderate 1.0–1.5, severe < 1.0 cm². */
    fun avaSeverity(ava: Double): Severity = when {
        ava > 2.0 -> Severity.NORMAL
        ava >= 1.5 -> Severity.MILD
        ava >= 1.0 -> Severity.MODERATE
        else -> Severity.SEVERE
    }

    /**
     * RAP (ASE 2010 / 2015): IVC ≤ 2.1 cm and collapse > 50 % → 3 mmHg; IVC > 2.1 cm and
     * collapse < 50 % → 15 mmHg; otherwise 8 mmHg.
     */
    fun rightAtrialPressure(ivcCm: Double, collapsePercent: Double): Int = when {
        ivcCm <= 2.1 && collapsePercent > 50 -> 3
        ivcCm > 2.1 && collapsePercent < 50 -> 15
        else -> 8
    }

    /** RVSP = 4 · TR Vmax² + RAP; PH probability by TR Vmax (ESC/ERS 2022: ≤ 2.8, 2.9–3.4, > 3.4 m/s). */
    fun rvsp(trVmax: Double, ivcCm: Double, collapsePercent: Double): RvspResult {
        val rap = rightAtrialPressure(ivcCm, collapsePercent)
        val gradient = 4 * trVmax.pow(2)
        val probability = when {
            trVmax <= 2.8 -> Severity.NORMAL
            trVmax <= 3.4 -> Severity.MODERATE
            else -> Severity.SEVERE
        }
        return RvspResult(rap, gradient, gradient + rap, probability)
    }

    /**
     * ASE 2025 (Nagueh, J Am Soc Echocardiogr 2025;38:537-569, Figure 3): adults in sinus rhythm,
     * irrespective of LVEF.
     *
     * Primary variables: reduced e' (septal ≤ 6, lateral ≤ 7 or average ≤ 6.5 cm/s), increased E/e'
     * (septal ≥ 15, lateral ≥ 13 or average ≥ 14) and TR Vmax ≥ 2.8 m/s.
     *  - none positive → normal; only e' reduced with E/A ≤ 0.8 → grade 1;
     *  - all three positive → elevated LA pressure: grade 2 (E/A < 2) or 3 (E/A ≥ 2);
     *  - anything else, or no TR Vmax → second step: LARS ≤ 18 %, pulmonary vein S/D ≤ 0.67,
     *    LAVI > 34 ml/m² or IVRT ≤ 70 ms. Any positive → elevated LA pressure, graded by E/A;
     *    all entered ones negative → LA pressure likely normal, no grade.
     */
    fun diastolic(
        eCmS: Double,
        aCmS: Double,
        ePrimeSeptal: Double,
        ePrimeLateral: Double,
        trVmax: Double? = null,
        lavi: Double? = null,
        larsPercent: Double? = null,
        pvSOverD: Double? = null,
        ivrtMs: Double? = null
    ): DiastolicResult {
        val ea = eCmS / aCmS
        val ePrimeAvg = (ePrimeSeptal + ePrimeLateral) / 2
        val eeAvg = eCmS / ePrimeAvg
        val reduced = ePrimeSeptal <= 6 || ePrimeLateral <= 7 || ePrimeAvg <= 6.5
        val increased = eCmS / ePrimeSeptal >= 15 || eCmS / ePrimeLateral >= 13 || eeAvg >= 14
        val trHigh = trVmax?.let { it >= 2.8 }
        val primary = listOfNotNull(reduced, increased, trHigh)
        val positive = primary.count { it }
        fun result(outcome: DiastolicOutcome, secondPositive: Int = 0, secondAvailable: Int = 0) =
            DiastolicResult(ea, eeAvg, outcome, reduced, increased, positive, primary.size, secondPositive, secondAvailable)
        val elevated = if (ea >= 2) DiastolicOutcome.GRADE_3 else DiastolicOutcome.GRADE_2

        if (trHigh != null) {
            when {
                positive == 0 -> return result(DiastolicOutcome.NORMAL)
                positive == 3 -> return result(elevated)
                positive == 1 && reduced && ea <= 0.8 -> return result(DiastolicOutcome.GRADE_1)
            }
        }
        val second = listOfNotNull(
            larsPercent?.let { it <= 18 },
            pvSOverD?.let { it <= 0.67 },
            lavi?.let { it > 34 },
            ivrtMs?.let { it <= 70 }
        )
        val outcome = when {
            second.isEmpty() -> DiastolicOutcome.NEEDS_MORE_DATA
            second.any { it } -> elevated
            else -> DiastolicOutcome.NORMAL_LAP
        }
        return result(outcome, second.count { it }, second.size)
    }

    /** MVA = 220 / PHT; ACC/AHA 2020: severe ≤ 1.5 cm² (PHT ≥ 150 ms), very severe ≤ 1.0 cm² (PHT ≥ 220 ms). */
    fun mvaPht(phtMs: Double): MvaResult {
        val mva = 220.0 / phtMs
        return MvaResult(mva, if (mva <= 1.5) Severity.SEVERE else Severity.MILD, verySevere = mva <= 1.0)
    }
}

// ---------------------------------------------------------------------------------------------
// UI
// ---------------------------------------------------------------------------------------------

/** Calculator tabs; the step chips in the cockpit open the matching one. */
enum class EchoCalculator(@StringRes val labelRes: Int) {
    ZSCORE(R.string.calc_tab_zscore),
    LVEF(R.string.calc_tab_lvef),
    LV_MASS(R.string.calc_tab_lvmass),
    AVA(R.string.calc_tab_ava),
    PISA(R.string.calc_tab_pisa),
    RVSP(R.string.calc_tab_rvsp),
    DIASTOLE(R.string.calc_tab_diastole),
    MVA(R.string.calc_tab_mva);
}

/** Calculator a guided step links to (by its caliper / Doppler label), if any. */
fun calculatorForStep(step: GuideStep?): EchoCalculator? {
    val labels = step?.overlays.orEmpty().map { it.label }
    return when {
        // PLAX end-diastolic IVSd / LVIDd / LVPWd (not "LVIDd (FS)" of the PSAX fractional shortening step).
        labels.any { it == "IVSd" || it == "LVIDd" || it == "LVPWd" } -> EchoCalculator.LV_MASS
        labels.any { it.startsWith("LV length") } -> EchoCalculator.LVEF
        labels.any { it.contains("LVOT") || it.contains("CW · AV") } -> EchoCalculator.AVA
        labels.any { it.contains("TR") || it.contains("IVC") } -> EchoCalculator.RVSP
        labels.any { it.contains("E/A") || it.startsWith("e'") } -> EchoCalculator.DIASTOLE
        else -> null
    }
}


internal fun Double.f(decimals: Int): String = String.format(Locale.US, "%.${decimals}f", this)

internal fun String.num(): Double? = normalizeNumberInput(this).trim().toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() }

@Composable
internal fun severityColor(s: Severity): Color = when (s) {
    Severity.NORMAL -> EchoNormal
    Severity.MILD -> EchoPrimary
    Severity.MODERATE -> EchoCaution
    Severity.SEVERE -> EchoCritical
    Severity.INDETERMINATE -> EchoCaution
}

/** Bottom-navigation screen: tabs for Z-Score and the four echo calculators. */
@Composable
fun ClinicalCalculatorsScreen(
    language: AppLanguage,
    modifier: Modifier = Modifier,
    initial: EchoCalculator = EchoCalculator.ZSCORE,
    /** Changed by the caller (global search) to select [initial] again. */
    requestKey: Int = 0
) {
    var tabName by rememberSaveable(initial, requestKey) { mutableStateOf(initial.name) }
    val tab = EchoCalculator.valueOf(tabName)
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            EchoCalculator.entries.forEach { c ->
                FilterChip(
                    selected = c == tab,
                    onClick = { tabName = c.name },
                    label = { Text(stringResource(c.labelRes), fontSize = 13.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EchoPrimaryFill,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }
        when (tab) {
            EchoCalculator.ZSCORE -> ZScoreCalculatorScreen(modifier = Modifier.weight(1f))
            else -> CalculatorBody(tab, language, Modifier.weight(1f))
        }
    }
}

/** One echo calculator (AVA, RVSP, diastology, MVA) – also shown in a dialog from a measurement step. */
@Composable
fun CalculatorBody(calculator: EchoCalculator, language: AppLanguage, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        when (calculator) {
            EchoCalculator.AVA -> AvaCalculator(language)
            EchoCalculator.RVSP -> RvspCalculator(language)
            EchoCalculator.DIASTOLE -> DiastoleCalculator(language)
            EchoCalculator.MVA -> MvaCalculator(language)
            EchoCalculator.LVEF -> LvefCalculator(language)
            EchoCalculator.LV_MASS -> LvMassCalculator(language)
            EchoCalculator.PISA -> PisaCalculator(language)
            EchoCalculator.ZSCORE -> ZScoreCalculatorScreen()
        }
        Text(
            stringResource(R.string.calc_orientation_aid_only_interpret_with),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun AvaCalculator(language: AppLanguage) {
    var d by rememberSaveable { mutableStateOf("") }
    var lvot by rememberSaveable { mutableStateOf("") }
    var av by rememberSaveable { mutableStateOf("") }
    CalcTitle(stringResource(R.string.calc_aortic_valve_area_continuity_equation), language,
        "SV = π·(D/2)²·VTI(LVOT)   ·   AVA = SV / VTI(AV)")
    EchoCard {
        EchoNumberField(d, { d = it }, stringResource(R.string.calc_lvot_diameter_cm), d.invalid(EchoInputRange.LVOT_DIAMETER_CM),
            range = EchoInputRange.LVOT_DIAMETER_CM)
        EchoNumberField(lvot, { lvot = it }, "LVOT VTI (cm)", lvot.invalid(EchoInputRange.LVOT_VTI_CM), range = EchoInputRange.LVOT_VTI_CM)
        EchoNumberField(av, { av = it }, "AV VTI (cm)", av.invalid(EchoInputRange.AV_VTI_CM), ImeAction.Done,
            range = EchoInputRange.AV_VTI_CM)
    }
    val dv = d.inRange(EchoInputRange.LVOT_DIAMETER_CM)
    val lv = lvot.inRange(EchoInputRange.LVOT_VTI_CM)
    val avv = av.inRange(EchoInputRange.AV_VTI_CM)
    EchoCard {
        if (dv == null || lv == null || avv == null) {
            Hint(stringResource(R.string.calc_enter_lvot_diameter_plax_mid), language)
        } else {
            val r = EchoCalc.continuity(dv, lv, avv)
            Row2(stringResource(R.string.calc_lvot_area), "${r.lvotAreaCm2.f(2)} cm²")
            Row2(stringResource(R.string.calc_stroke_volume_sv), "${r.strokeVolumeMl.f(0)} ml")
            Row2("DVI (VTI LVOT / AV)", r.dvi.f(2) + if (r.dvi < 0.25) "  (< 0.25)" else "")
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            BigResult("AVA", "${r.avaCm2.f(2)} cm²", r.severity, when (r.severity) {
                Severity.NORMAL -> stringResource(R.string.calc_normal_2_0_cm)
                Severity.MILD -> stringResource(R.string.calc_mild_stenosis_1_5_2)
                Severity.MODERATE -> stringResource(R.string.calc_moderate_stenosis_1_0_1)
                else -> stringResource(R.string.calc_severe_stenosis_1_0_cm)
            }, language)
        }
    }
}

@Composable
private fun RvspCalculator(language: AppLanguage) {
    var v by rememberSaveable { mutableStateOf("") }
    var ivc by rememberSaveable { mutableStateOf("") }
    var collapse by rememberSaveable { mutableStateOf("") }
    CalcTitle(stringResource(R.string.calc_systolic_pa_pressure_spap_rvsp), language,
        "RVSP = 4 · (TR Vmax)² + RAP")
    EchoCard {
        EchoNumberField(v, { v = it }, "TR Vmax (m/s)", v.invalid(EchoInputRange.TR_VMAX_M_S), range = EchoInputRange.TR_VMAX_M_S)
        EchoNumberField(ivc, { ivc = it }, stringResource(R.string.calc_ivc_diameter_cm),
            ivc.invalid(EchoInputRange.IVC_CM), range = EchoInputRange.IVC_CM)
        EchoNumberField(collapse, { collapse = it }, stringResource(R.string.calc_ivc_collapse_on_sniff),
            collapse.isNotBlank() && normalizeNumberInput(collapse).trim().toDoubleOrNull()?.takeIf { it in EchoInputRange.COLLAPSE_PERCENT } == null,
            ImeAction.Done, range = EchoInputRange.COLLAPSE_PERCENT)
    }
    val vv = v.inRange(EchoInputRange.TR_VMAX_M_S)
    val iv = ivc.inRange(EchoInputRange.IVC_CM)
    val c = normalizeNumberInput(collapse).trim().toDoubleOrNull()?.takeIf { it in EchoInputRange.COLLAPSE_PERCENT }
    EchoCard {
        if (vv == null || iv == null || c == null) {
            Hint(stringResource(R.string.calc_enter_tr_vmax_cw_a4c), language)
        } else {
            val r = EchoCalc.rvsp(vv, iv, c)
            Row2(stringResource(R.string.calc_rap_zvd_estimated), "${r.rapMmHg} mmHg")
            Row2("4·V² (RV–RA)", "${r.gradientMmHg.f(0)} mmHg")
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            BigResult("sPAP", "${r.rvspMmHg.f(0)} mmHg", r.phProbability, when (r.phProbability) {
                Severity.NORMAL -> stringResource(R.string.calc_tr_vmax_2_8_m)
                Severity.MODERATE -> stringResource(R.string.calc_tr_vmax_2_9_3)
                else -> stringResource(R.string.calc_tr_vmax_3_4_m)
            }, language)
        }
    }
}

@Composable
private fun DiastoleCalculator(language: AppLanguage) {
    var e by rememberSaveable { mutableStateOf("") }
    var a by rememberSaveable { mutableStateOf("") }
    var sept by rememberSaveable { mutableStateOf("") }
    var lat by rememberSaveable { mutableStateOf("") }
    var tr by rememberSaveable { mutableStateOf("") }
    var lavi by rememberSaveable { mutableStateOf("") }
    var lars by rememberSaveable { mutableStateOf("") }
    var pv by rememberSaveable { mutableStateOf("") }
    var ivrt by rememberSaveable { mutableStateOf("") }

    @Composable
    fun Field(value: String, onValue: (String) -> Unit, label: String, unit: String?, range: ClosedFloatingPointRange<Double>,
        modifier: Modifier, imeAction: ImeAction = ImeAction.Next) =
        EchoNumberField(value, onValue, label, value.invalid(range), imeAction, modifier, unit, range)

    CalcTitle(stringResource(R.string.calc_diastolic_function_title), language,
        "E/A · E/e' avg = E / ((e' sept + e' lat) / 2)")
    // Above the inputs: outside these conditions the result must not be used at all.
    Hint(stringResource(R.string.calc_diastolic_scope), language)
    EchoCard {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(e, { e = it }, "E", "cm/s", EchoInputRange.MITRAL_E_A_CM_S, Modifier.weight(1f))
            Field(a, { a = it }, "A", "cm/s", EchoInputRange.MITRAL_E_A_CM_S, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(sept, { sept = it }, "e' septal", "cm/s", EchoInputRange.E_PRIME_CM_S, Modifier.weight(1f))
            Field(lat, { lat = it }, "e' lateral", "cm/s", EchoInputRange.E_PRIME_CM_S, Modifier.weight(1f))
        }
        Field(tr, { tr = it }, "TR Vmax", "m/s", EchoInputRange.TR_VMAX_M_S, Modifier.fillMaxWidth())
        Text(stringResource(R.string.calc_diastolic_second_step), style = MaterialTheme.typography.labelMedium, color = EchoMuted)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(lars, { lars = it }, "LARS", "%", EchoInputRange.LARS_PERCENT, Modifier.weight(1f))
            Field(lavi, { lavi = it }, "LAVI", "ml/m²", EchoInputRange.LAVI_ML_M2, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(pv, { pv = it }, "PV S/D", null, EchoInputRange.PV_S_D, Modifier.weight(1f))
            Field(ivrt, { ivrt = it }, "IVRT", "ms", EchoInputRange.IVRT_MS, Modifier.weight(1f), ImeAction.Done)
        }
    }
    val ev = e.inRange(EchoInputRange.MITRAL_E_A_CM_S)
    val av = a.inRange(EchoInputRange.MITRAL_E_A_CM_S)
    val sv = sept.inRange(EchoInputRange.E_PRIME_CM_S)
    val lv = lat.inRange(EchoInputRange.E_PRIME_CM_S)
    // An implausible optional value blocks the result; ignoring it could change the grade unnoticed.
    val optionalInvalid = tr.invalid(EchoInputRange.TR_VMAX_M_S) || lavi.invalid(EchoInputRange.LAVI_ML_M2) ||
        lars.invalid(EchoInputRange.LARS_PERCENT) || pv.invalid(EchoInputRange.PV_S_D) || ivrt.invalid(EchoInputRange.IVRT_MS)
    EchoCard {
        if (ev == null || av == null || sv == null || lv == null || optionalInvalid) {
            Hint(stringResource(R.string.calc_enter_mitral_e_and_a), language)
        } else {
            val r = EchoCalc.diastolic(
                ev, av, sv, lv,
                trVmax = tr.inRange(EchoInputRange.TR_VMAX_M_S),
                lavi = lavi.inRange(EchoInputRange.LAVI_ML_M2),
                larsPercent = lars.inRange(EchoInputRange.LARS_PERCENT),
                pvSOverD = pv.inRange(EchoInputRange.PV_S_D),
                ivrtMs = ivrt.inRange(EchoInputRange.IVRT_MS)
            )
            Row2("E/A", r.eOverA.f(2))
            Row2("E/e' (avg)", r.eOverEPrimeAverage.f(1) + if (r.eOverEPrimeIncreased) "  ↑" else "")
            Row2("e' septal / lateral", "${sv.f(1)} / ${lv.f(1)} cm/s" + if (r.ePrimeReduced) "  ↓" else "")
            Row2(stringResource(R.string.calc_diastolic_primary_positive), "${r.primaryPositive} / ${r.primaryAvailable}")
            if (r.secondStepAvailable > 0) {
                Row2(stringResource(R.string.calc_diastolic_second_positive), "${r.secondStepPositive} / ${r.secondStepAvailable}")
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            val (sev, text) = when (r.outcome) {
                DiastolicOutcome.NORMAL -> Severity.NORMAL to stringResource(R.string.calc_normal_diastolic_function)
                DiastolicOutcome.GRADE_1 -> Severity.MILD to stringResource(R.string.calc_grade_i_impaired_relaxation_normal)
                DiastolicOutcome.GRADE_2 -> Severity.MODERATE to stringResource(R.string.calc_grade_ii_pseudonormal_elevated_la)
                DiastolicOutcome.GRADE_3 -> Severity.SEVERE to stringResource(R.string.calc_grade_iii_restrictive_elevated_la)
                DiastolicOutcome.NORMAL_LAP -> Severity.MILD to stringResource(R.string.calc_diastolic_normal_lap)
                DiastolicOutcome.NEEDS_MORE_DATA -> Severity.INDETERMINATE to stringResource(R.string.calc_diastolic_needs_more)
            }
            val grade = stringResource(R.string.calc_grade)
            val value = when (r.outcome) {
                DiastolicOutcome.NORMAL -> stringResource(R.string.calc_normal)
                DiastolicOutcome.GRADE_1 -> "$grade 1"
                DiastolicOutcome.GRADE_2 -> "$grade 2"
                DiastolicOutcome.GRADE_3 -> "$grade 3"
                DiastolicOutcome.NORMAL_LAP -> "LAP ↔"
                DiastolicOutcome.NEEDS_MORE_DATA -> "?"
            }
            BigResult(stringResource(R.string.calc_filling_pattern), value, sev, text, language)
            Hint(stringResource(R.string.calc_diastolic_criteria), language)
        }
    }
}

@Composable
private fun MvaCalculator(language: AppLanguage) {
    var pht by rememberSaveable { mutableStateOf("") }
    CalcTitle(stringResource(R.string.calc_mitral_valve_area_pressure_half), language,
        "MVA = 220 / PHT")
    EchoCard {
        EchoNumberField(pht, { pht = it }, "PHT (ms)", pht.invalid(EchoInputRange.PHT_MS), ImeAction.Done, range = EchoInputRange.PHT_MS)
    }
    val p = pht.inRange(EchoInputRange.PHT_MS)
    EchoCard {
        if (p == null) {
            Hint(stringResource(R.string.calc_measure_pht_on_the_cw), language)
        } else {
            val r = EchoCalc.mvaPht(p)
            BigResult("MVA", "${r.mvaCm2.f(2)} cm²", r.severity, when {
                r.verySevere -> stringResource(R.string.calc_ms_very_severe)
                r.severity == Severity.SEVERE -> stringResource(R.string.calc_ms_severe)
                else -> stringResource(R.string.calc_ms_not_severe)
            }, language)
            Hint(stringResource(R.string.calc_not_valid_right_after_balloon), language)
        }
    }
}

@Composable
internal fun CalcTitle(title: String, language: AppLanguage, formula: String) {
    Column {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = EchoText)
        Text(ltr(formula), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = EchoSky)
    }
}

@Composable
internal fun Row2(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = EchoMuted, modifier = Modifier.weight(1f))
        Text(ltr(value), style = MaterialTheme.typography.titleMedium, fontFamily = FontFamily.Monospace, color = EchoText)
    }
}

@Composable
internal fun Hint(text: String, language: AppLanguage) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = EchoMuted, modifier = Modifier.padding(top = 4.dp))
}

@Composable
internal fun BigResult(label: String, value: String, severity: Severity, text: String, language: AppLanguage) {
    val color = severityColor(severity)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Column {
            Text(label, style = MaterialTheme.typography.labelLarge, color = EchoMuted)
            Text(ltr(value), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = color)
        }
        Box(Modifier.size(14.dp).background(color, CircleShape))
    }
    Text(
        text,
        color = color,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .padding(top = 6.dp)
            .fillMaxWidth()
            .background(color.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
            .border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    )
}
