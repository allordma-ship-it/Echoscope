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
// Clinical echo calculations (ASE / EACVI 2009, 2016, 2017; ESC/ERS 2022 pulmonary hypertension)
// ---------------------------------------------------------------------------------------------

enum class Severity { NORMAL, MILD, MODERATE, SEVERE, INDETERMINATE }

/** Aortic valve area by the continuity equation. */
data class ContinuityResult(val lvotAreaCm2: Double, val strokeVolumeMl: Double, val avaCm2: Double, val dvi: Double, val severity: Severity)

/** Right-atrial pressure from the IVC and the systolic PA / RV pressure from the TR jet. */
data class RvspResult(val rapMmHg: Int, val gradientMmHg: Double, val rvspMmHg: Double, val phProbability: Severity)

/** Diastolic function (ASE/EACVI 2016 algorithms A and B, LV filling pressure). */
data class DiastolicResult(
    val eOverA: Double,
    val eOverEPrimeAverage: Double,
    val grade: Int?,                    // 0 = normal diastolic function, 1, 2, 3 or null = indeterminate
    val criteriaPositive: Int,
    val criteriaAvailable: Int,
    /** Algorithm A (normal LVEF) criteria: positive / available; null when Algorithm A was not applied. */
    val normalEfCriteriaPositive: Int? = null,
    val normalEfCriteriaAvailable: Int? = null
) {
    /** True when the grade comes from Algorithm B ([criteriaPositive] / [criteriaAvailable] are its filling-pressure criteria). */
    val gradedByAlgorithmB: Boolean
        get() = normalEfCriteriaAvailable == null || (normalEfCriteriaPositive ?: 0) * 2 > normalEfCriteriaAvailable
}

data class MvaResult(val mvaCm2: Double, val severity: Severity)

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
     * ASE/EACVI 2016 (Nagueh).
     *
     * Algorithm A ([normalLvef] = true, no myocardial disease) is applied first with up to four
     * criteria: average E/e' > 14, e' septal < 7 or e' lateral < 10 cm/s, TR Vmax > 2.8 m/s,
     * LAVI > 34 ml/m². Fewer than half positive → normal diastolic function (grade 0); exactly half →
     * indeterminate; more than half → diastolic dysfunction, graded with Algorithm B.
     *
     * Algorithm B (reduced LVEF / myocardial disease, or dysfunction by Algorithm A): E/A ≤ 0.8 with
     * E ≤ 50 cm/s → grade I; E/A ≥ 2 → grade III; otherwise count average E/e' > 14, TR Vmax > 2.8 m/s
     * and LAVI > 34 ml/m² (optional inputs): ≥ 2 of 3 (or 2 of 2) positive → grade II, ≤ 1 of 3
     * (0 of 2) → grade I, else indeterminate.
     */
    fun diastolic(
        eCmS: Double,
        aCmS: Double,
        ePrimeSeptal: Double,
        ePrimeLateral: Double,
        trVmax: Double? = null,
        lavi: Double? = null,
        normalLvef: Boolean = false
    ): DiastolicResult {
        val ea = eCmS / aCmS
        val eeAvg = eCmS / ((ePrimeSeptal + ePrimeLateral) / 2)
        var aPositive: Int? = null
        var aTotal: Int? = null
        if (normalLvef) {
            val a = listOfNotNull(eeAvg > 14, ePrimeSeptal < 7 || ePrimeLateral < 10, trVmax?.let { it > 2.8 }, lavi?.let { it > 34 })
            val positive = a.count { it }
            aPositive = positive
            aTotal = a.size
            when {
                positive * 2 < a.size -> return DiastolicResult(ea, eeAvg, 0, positive, a.size, positive, a.size)
                positive * 2 == a.size -> return DiastolicResult(ea, eeAvg, null, positive, a.size, positive, a.size)
            }
        }
        val criteria = listOfNotNull(eeAvg > 14, trVmax?.let { it > 2.8 }, lavi?.let { it > 34 })
        val positive = criteria.count { it }
        val grade = when {
            ea >= 2 -> 3
            ea <= 0.8 && eCmS <= 50 -> 1
            criteria.size >= 3 -> if (positive >= 2) 2 else 1
            criteria.size == 2 -> when (positive) { 2 -> 2; 0 -> 1; else -> null }
            else -> null
        }
        return DiastolicResult(ea, eeAvg, grade, positive, criteria.size, aPositive, aTotal)
    }

    /** MVA = 220 / PHT; mild > 1.5, moderate 1.0–1.5, severe < 1.0 cm² (ASE/EAE 2009). */
    fun mvaPht(phtMs: Double): MvaResult {
        val mva = 220.0 / phtMs
        val severity = when {
            mva > 1.5 -> Severity.MILD
            mva >= 1.0 -> Severity.MODERATE
            else -> Severity.SEVERE
        }
        return MvaResult(mva, severity)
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
    var normalLvef by rememberSaveable { mutableStateOf(true) }
    CalcTitle(stringResource(R.string.calc_diastolic_function_ase_eacvi_2016), language,
        "E/A · E/e' avg = E / ((e' sept + e' lat) / 2)")
    EchoCard {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = normalLvef,
                onClick = { normalLvef = true },
                label = { Text(stringResource(R.string.calc_normal_lvef)) },
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = !normalLvef,
                onClick = { normalLvef = false },
                label = { Text(stringResource(R.string.calc_reduced_lvef_myocardial_disease), maxLines = 2) },
                modifier = Modifier.weight(1f)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EchoNumberField(e, { e = it }, "E", e.invalid(EchoInputRange.MITRAL_E_A_CM_S), modifier = Modifier.weight(1f), unit = "cm/s",
                range = EchoInputRange.MITRAL_E_A_CM_S)
            EchoNumberField(a, { a = it }, "A", a.invalid(EchoInputRange.MITRAL_E_A_CM_S), modifier = Modifier.weight(1f), unit = "cm/s",
                range = EchoInputRange.MITRAL_E_A_CM_S)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EchoNumberField(sept, { sept = it }, "e' septal", sept.invalid(EchoInputRange.E_PRIME_CM_S), modifier = Modifier.weight(1f), unit = "cm/s",
                range = EchoInputRange.E_PRIME_CM_S)
            EchoNumberField(lat, { lat = it }, "e' lateral", lat.invalid(EchoInputRange.E_PRIME_CM_S), modifier = Modifier.weight(1f), unit = "cm/s",
                range = EchoInputRange.E_PRIME_CM_S)
        }
        Text(stringResource(R.string.calc_optional), style = MaterialTheme.typography.labelMedium, color = EchoMuted)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EchoNumberField(tr, { tr = it }, "TR Vmax", tr.invalid(EchoInputRange.TR_VMAX_M_S), modifier = Modifier.weight(1f), unit = "m/s",
                range = EchoInputRange.TR_VMAX_M_S)
            EchoNumberField(lavi, { lavi = it }, "LAVI", lavi.invalid(EchoInputRange.LAVI_ML_M2), ImeAction.Done, Modifier.weight(1f), unit = "ml/m²",
                range = EchoInputRange.LAVI_ML_M2)
        }
    }
    val ev = e.inRange(EchoInputRange.MITRAL_E_A_CM_S)
    val av = a.inRange(EchoInputRange.MITRAL_E_A_CM_S)
    val sv = sept.inRange(EchoInputRange.E_PRIME_CM_S)
    val lv = lat.inRange(EchoInputRange.E_PRIME_CM_S)
    // An implausible optional value blocks the result; ignoring it could change the grade unnoticed.
    val optionalInvalid = tr.invalid(EchoInputRange.TR_VMAX_M_S) || lavi.invalid(EchoInputRange.LAVI_ML_M2)
    EchoCard {
        if (ev == null || av == null || sv == null || lv == null || optionalInvalid) {
            Hint(stringResource(R.string.calc_enter_mitral_e_and_a), language)
        } else {
            val r = EchoCalc.diastolic(ev, av, sv, lv, tr.num(), lavi.num(), normalLvef)
            Row2("E/A", r.eOverA.f(2))
            Row2("E/e' (avg)", r.eOverEPrimeAverage.f(1) + if (r.eOverEPrimeAverage > 14) "  (> 14)" else "")
            Row2("e' septal / lateral", "${sv.f(0)} / ${lv.f(0)} cm/s" +
                if (sv < 7 || lv < 10) "  ↓" else "")
            if (r.normalEfCriteriaAvailable != null) {
                Row2(stringResource(R.string.calc_normal_ef_criteria_positive),
                    "${r.normalEfCriteriaPositive} / ${r.normalEfCriteriaAvailable}")
            }
            if (r.gradedByAlgorithmB && r.criteriaAvailable > 0) {
                Row2(stringResource(R.string.calc_filling_pressure_criteria_positive), "${r.criteriaPositive} / ${r.criteriaAvailable}")
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            val (sev, text) = when (r.grade) {
                0 -> Severity.NORMAL to stringResource(R.string.calc_normal_diastolic_function)
                1 -> Severity.MILD to stringResource(R.string.calc_grade_i_impaired_relaxation_normal)
                2 -> Severity.MODERATE to stringResource(R.string.calc_grade_ii_pseudonormal_elevated_la)
                3 -> Severity.SEVERE to stringResource(R.string.calc_grade_iii_restrictive_elevated_la)
                else -> Severity.INDETERMINATE to stringResource(R.string.calc_indeterminate_add_tr_vmax_lavi)
            }
            val value = when (r.grade) {
                null -> "?"
                0 -> stringResource(R.string.calc_normal)
                else -> "${stringResource(R.string.calc_grade)} ${r.grade}"
            }
            BigResult(stringResource(R.string.calc_filling_pattern), value, sev, text, language)
            Hint(stringResource(R.string.calc_normal_lvef_algorithm_a_e), language)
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
            BigResult("MVA", "${r.mvaCm2.f(2)} cm²", r.severity, when (r.severity) {
                Severity.MILD -> stringResource(R.string.calc_1_5_cm_no_significant)
                Severity.MODERATE -> stringResource(R.string.calc_1_0_1_5_cm)
                else -> stringResource(R.string.calc_1_0_cm_severe_stenosis)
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
