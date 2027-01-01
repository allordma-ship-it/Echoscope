package com.sonopulse.echoguide.features.calculators

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.sonopulse.echoguide.R
import com.sonopulse.echoguide.core.data.AppLanguage
import com.sonopulse.echoguide.core.ui.EchoMuted
import com.sonopulse.echoguide.core.ui.EchoNumberField
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

// ---------------------------------------------------------------------------------------------
// LVEF (biplane Simpson), LV mass / RWT (Devereux) and PISA – ASE/EACVI 2015, ASE 2017, ESC 2021
// ---------------------------------------------------------------------------------------------

enum class Sex { MALE, FEMALE }

/** LVEF categories: sex-specific normal limit (ASE/EACVI 2015), then the ESC 2021 heart-failure ranges. */
enum class LvefCategory { NORMAL, BELOW_SEX_NORMAL, MILDLY_REDUCED, REDUCED }

data class LvefResult(
    val efPercent: Double,
    val strokeVolumeMl: Double,
    val cardiacOutputLMin: Double?,
    val cardiacIndex: Double?,
    val edvIndex: Double?,
    val esvIndex: Double?,
    val category: LvefCategory
)

enum class LvGeometry { NORMAL, CONCENTRIC_REMODELING, CONCENTRIC_HYPERTROPHY, ECCENTRIC_HYPERTROPHY }

data class LvMassResult(
    val massG: Double,
    val massIndex: Double,
    val relativeWallThickness: Double,
    val massIncreased: Boolean,
    val concentric: Boolean,
    val geometry: LvGeometry
)

enum class RegurgitantValve { MITRAL, TRICUSPID }

data class PisaResult(
    val flowRateMlS: Double,
    val eroaCm2: Double,
    val regurgitantVolumeMl: Double?,
    val eroaSeverity: Severity,
    val volumeSeverity: Severity?
) {
    /** EROA and regurgitant volume point to different grades. */
    val discordant: Boolean get() = volumeSeverity != null && volumeSeverity != eroaSeverity
}

object AdvancedEchoCalc {
    /** Mosteller: BSA (m²) = √(height (cm) × weight (kg) / 3600). */
    fun mostellerBsa(weightKg: Double, heightCm: Double): Double = sqrt(heightCm * weightKg / 3600.0)

    /** Lower normal LVEF limit (ASE/EACVI 2015, Lang): 52 % in men, 54 % in women. */
    fun lvefNormalLimit(sex: Sex): Int = if (sex == Sex.MALE) 52 else 54

    /** Classified on the displayed (rounded) EF: ≤ 40 reduced, 41–49 mildly reduced (ESC 2021). */
    fun lvefCategory(efPercent: Double, sex: Sex): LvefCategory {
        val ef = efPercent.roundToInt()
        return when {
            ef <= 40 -> LvefCategory.REDUCED
            ef < 50 -> LvefCategory.MILDLY_REDUCED
            ef < lvefNormalLimit(sex) -> LvefCategory.BELOW_SEX_NORMAL
            else -> LvefCategory.NORMAL
        }
    }

    /**
     * EF = (EDV − ESV) / EDV, SV = EDV − ESV, CO = SV × HR, CI = CO / BSA; null when ESV ≥ EDV.
     * Volumes are the biplane method-of-discs (Simpson) volumes from A4C and A2C.
     */
    fun lvef(edvMl: Double, esvMl: Double, sex: Sex, heartRate: Double? = null, bsa: Double? = null): LvefResult? {
        if (edvMl <= 0 || esvMl <= 0 || esvMl >= edvMl) return null
        val sv = edvMl - esvMl
        val ef = sv / edvMl * 100
        val co = heartRate?.let { sv * it / 1000.0 }
        return LvefResult(
            efPercent = ef,
            strokeVolumeMl = sv,
            cardiacOutputLMin = co,
            cardiacIndex = if (co != null && bsa != null) co / bsa else null,
            edvIndex = bsa?.let { edvMl / it },
            esvIndex = bsa?.let { esvMl / it },
            category = lvefCategory(ef, sex)
        )
    }

    /** ASE-corrected cube formula (Devereux 1986): 0.8 × 1.04 × [(IVSd + LVIDd + LVPWd)³ − LVIDd³] + 0.6 g (cm). */
    fun devereuxMass(ivsdCm: Double, lviddCm: Double, lvpwdCm: Double): Double =
        0.8 * (1.04 * ((ivsdCm + lviddCm + lvpwdCm).pow(3) - lviddCm.pow(3))) + 0.6

    /** Upper normal LVMI by the linear method (ASE/EACVI 2015): 115 g/m² men, 95 g/m² women. */
    fun lvmiUpperLimit(sex: Sex): Double = if (sex == Sex.MALE) 115.0 else 95.0

    /**
     * LV mass, LVMI and RWT = 2 × LVPWd / LVIDd; geometry (ASE/EACVI 2015): normal mass and RWT ≤ 0.42
     * normal, RWT > 0.42 concentric remodelling; increased mass with RWT > 0.42 concentric, ≤ 0.42
     * eccentric hypertrophy.
     */
    fun lvMass(ivsdCm: Double, lviddCm: Double, lvpwdCm: Double, sex: Sex, bsa: Double): LvMassResult {
        val mass = devereuxMass(ivsdCm, lviddCm, lvpwdCm)
        val lvmi = mass / bsa
        val rwt = 2 * lvpwdCm / lviddCm
        val increased = lvmi > lvmiUpperLimit(sex)
        val concentric = rwt > 0.42
        val geometry = when {
            increased && concentric -> LvGeometry.CONCENTRIC_HYPERTROPHY
            increased -> LvGeometry.ECCENTRIC_HYPERTROPHY
            concentric -> LvGeometry.CONCENTRIC_REMODELING
            else -> LvGeometry.NORMAL
        }
        return LvMassResult(mass, lvmi, rwt, increased, concentric, geometry)
    }

    /**
     * PISA: flow = 2πr² × Va, EROA = flow / Vmax, RVol = EROA × VTI (r cm, Va cm/s, Vmax m/s, VTI cm).
     * Grading (ASE 2017, Zoghbi): EROA < 0.20 mild, 0.20–0.39 moderate, ≥ 0.40 cm² severe for MR and TR;
     * RVol MR < 30 / 30–59 / ≥ 60 ml, TR < 30 / 30–44 / ≥ 45 ml.
     */
    fun pisa(radiusCm: Double, aliasingCmS: Double, vmaxMS: Double, vtiCm: Double?, valve: RegurgitantValve): PisaResult {
        val flow = 2 * PI * radiusCm.pow(2) * aliasingCmS
        val eroa = flow / (vmaxMS * 100)
        val rvol = vtiCm?.let { eroa * it }
        return PisaResult(flow, eroa, rvol, eroaSeverity(eroa), rvol?.let { volumeSeverity(it, valve) })
    }

    fun eroaSeverity(eroaCm2: Double): Severity = when {
        eroaCm2 >= 0.40 -> Severity.SEVERE
        eroaCm2 >= 0.20 -> Severity.MODERATE
        else -> Severity.MILD
    }

    fun volumeSeverity(rvolMl: Double, valve: RegurgitantValve): Severity = when {
        rvolMl >= (if (valve == RegurgitantValve.MITRAL) 60.0 else 45.0) -> Severity.SEVERE
        rvolMl >= 30.0 -> Severity.MODERATE
        else -> Severity.MILD
    }
}

// ---------------------------------------------------------------------------------------------
// UI
// ---------------------------------------------------------------------------------------------

internal fun String.inRange(range: ClosedFloatingPointRange<Double>): Double? = num()?.takeIf { it in range }

internal fun String.invalid(range: ClosedFloatingPointRange<Double>): Boolean = isNotBlank() && inRange(range) == null

@Composable
private fun SexSelector(sex: Sex, onSex: (Sex) -> Unit, showReset: Boolean = false, onReset: (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilterChip(selected = sex == Sex.MALE, onClick = { onSex(Sex.MALE) }, label = { Text(stringResource(R.string.calc_sex_male)) })
        FilterChip(selected = sex == Sex.FEMALE, onClick = { onSex(Sex.FEMALE) }, label = { Text(stringResource(R.string.calc_sex_female)) })
        Spacer(Modifier.weight(1f))
        if (showReset && onReset != null) {
            TextButton(onClick = onReset) { Text(stringResource(R.string.zscore_reset)) }
        }
    }
}

@Composable
private fun severityLabel(severity: Severity): String = stringResource(
    when (severity) {
        Severity.SEVERE -> R.string.calc_regurg_severe
        Severity.MODERATE -> R.string.calc_regurg_moderate
        else -> R.string.calc_regurg_mild
    }
)

@Composable
internal fun LvefCalculator(language: AppLanguage) {
    var edv by rememberSaveable { mutableStateOf("") }
    var esv by rememberSaveable { mutableStateOf("") }
    var hr by rememberSaveable { mutableStateOf("") }
    var weight by rememberSaveable { mutableStateOf("") }
    var height by rememberSaveable { mutableStateOf("") }
    var sexName by rememberSaveable { mutableStateOf(Sex.MALE.name) }
    val sex = Sex.valueOf(sexName)
    val volumes = 5.0..700.0
    val edvV = edv.inRange(volumes)
    val esvV = esv.inRange(volumes)
    val esvNotSmaller = edvV != null && esvV != null && esvV >= edvV
    val hasInput = edv.isNotEmpty() || esv.isNotEmpty() || hr.isNotEmpty() || weight.isNotEmpty() || height.isNotEmpty()
    CalcTitle(stringResource(R.string.calc_lvef_title), language, "EF = (EDV − ESV) / EDV · CO = SV × HR · CI = CO / BSA")
    EchoCard {
        SexSelector(
            sex = sex,
            onSex = { sexName = it.name },
            showReset = hasInput,
            onReset = { edv = ""; esv = ""; hr = ""; weight = ""; height = "" }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EchoNumberField(edv, { edv = it }, "EDV", edv.invalid(volumes), modifier = Modifier.weight(1f), unit = "ml")
            EchoNumberField(esv, { esv = it }, "ESV", esv.invalid(volumes) || esvNotSmaller, modifier = Modifier.weight(1f), unit = "ml")
        }
        Text(stringResource(R.string.calc_lvef_optional), style = MaterialTheme.typography.labelMedium, color = EchoMuted)
        EchoNumberField(hr, { hr = it }, stringResource(R.string.calc_heart_rate), hr.invalid(20.0..250.0), unit = "/min")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EchoNumberField(weight, { weight = it }, stringResource(R.string.calc_weight), weight.invalid(2.0..300.0),
                modifier = Modifier.weight(1f), unit = "kg")
            EchoNumberField(height, { height = it }, stringResource(R.string.calc_height), height.invalid(40.0..250.0),
                ImeAction.Done, Modifier.weight(1f), unit = "cm")
        }
    }
    val w = weight.inRange(2.0..300.0)
    val h = height.inRange(40.0..250.0)
    val bsa = if (w != null && h != null) AdvancedEchoCalc.mostellerBsa(w, h) else null
    val r = if (edvV != null && esvV != null) AdvancedEchoCalc.lvef(edvV, esvV, sex, hr.inRange(20.0..250.0), bsa) else null
    EchoCard {
        if (r == null) {
            Hint(stringResource(R.string.calc_lvef_hint), language)
        } else {
            Row2(stringResource(R.string.calc_stroke_volume_sv), "${r.strokeVolumeMl.f(0)} ml")
            r.cardiacOutputLMin?.let { Row2(stringResource(R.string.calc_cardiac_output), "${it.f(1)} l/min") }
            bsa?.let { Row2(stringResource(R.string.calc_bsa_mosteller), "${it.f(2)} m²") }
            r.cardiacIndex?.let { ci ->
                Row2(stringResource(R.string.calc_cardiac_index), "${ci.f(2)} l/min/m²" + when {
                    ci < 2.5 -> "  ↓"
                    ci > 4.0 -> "  ↑"
                    else -> ""
                })
            }
            if (r.edvIndex != null && r.esvIndex != null) {
                Row2("EDVi / ESVi", "${r.edvIndex.f(0)} / ${r.esvIndex.f(0)} ml/m²")
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            val (severity, text) = when (r.category) {
                LvefCategory.NORMAL -> Severity.NORMAL to stringResource(R.string.calc_lvef_normal)
                LvefCategory.BELOW_SEX_NORMAL -> Severity.MILD to stringResource(R.string.calc_lvef_below_normal)
                LvefCategory.MILDLY_REDUCED -> Severity.MODERATE to stringResource(R.string.calc_lvef_mildly_reduced)
                LvefCategory.REDUCED -> Severity.SEVERE to stringResource(R.string.calc_lvef_reduced)
            }
            BigResult("LVEF", "${r.efPercent.roundToInt()} %", severity, text, language)
            Hint(stringResource(R.string.calc_lvef_reference), language)
        }
    }
}

@Composable
internal fun LvMassCalculator(language: AppLanguage) {
    var ivs by rememberSaveable { mutableStateOf("") }
    var lvid by rememberSaveable { mutableStateOf("") }
    var pw by rememberSaveable { mutableStateOf("") }
    var weight by rememberSaveable { mutableStateOf("") }
    var height by rememberSaveable { mutableStateOf("") }
    var sexName by rememberSaveable { mutableStateOf(Sex.MALE.name) }
    val sex = Sex.valueOf(sexName)
    val wall = 0.3..3.0
    val cavity = 2.0..9.0
    val hasInput = ivs.isNotEmpty() || lvid.isNotEmpty() || pw.isNotEmpty() || weight.isNotEmpty() || height.isNotEmpty()
    CalcTitle(stringResource(R.string.calc_lvmass_title), language,
        "0.8 × 1.04 × [(IVSd + LVIDd + LVPWd)³ − LVIDd³] + 0.6 g · RWT = 2·LVPWd / LVIDd")
    EchoCard {
        SexSelector(
            sex = sex,
            onSex = { sexName = it.name },
            showReset = hasInput,
            onReset = { ivs = ""; lvid = ""; pw = ""; weight = ""; height = "" }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EchoNumberField(ivs, { ivs = it }, "IVSd", ivs.invalid(wall), modifier = Modifier.weight(1f), unit = "cm")
            EchoNumberField(lvid, { lvid = it }, "LVIDd", lvid.invalid(cavity), modifier = Modifier.weight(1f), unit = "cm")
            EchoNumberField(pw, { pw = it }, "LVPWd", pw.invalid(wall), modifier = Modifier.weight(1f), unit = "cm")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EchoNumberField(weight, { weight = it }, stringResource(R.string.calc_weight), weight.invalid(2.0..300.0),
                modifier = Modifier.weight(1f), unit = "kg")
            EchoNumberField(height, { height = it }, stringResource(R.string.calc_height), height.invalid(40.0..250.0),
                ImeAction.Done, Modifier.weight(1f), unit = "cm")
        }
    }
    val i = ivs.inRange(wall)
    val l = lvid.inRange(cavity)
    val p = pw.inRange(wall)
    val w = weight.inRange(2.0..300.0)
    val h = height.inRange(40.0..250.0)
    EchoCard {
        if (i == null || l == null || p == null || w == null || h == null) {
            Hint(stringResource(R.string.calc_lvmass_hint), language)
        } else {
            val bsa = AdvancedEchoCalc.mostellerBsa(w, h)
            val r = AdvancedEchoCalc.lvMass(i, l, p, sex, bsa)
            Row2(stringResource(R.string.calc_lv_mass), "${r.massG.f(0)} g")
            Row2(stringResource(R.string.calc_bsa_mosteller), "${bsa.f(2)} m²")
            Row2("LVMI", "${r.massIndex.f(0)} g/m²" + if (r.massIncreased) "  (> ${AdvancedEchoCalc.lvmiUpperLimit(sex).f(0)})" else "")
            Row2("RWT", r.relativeWallThickness.f(2) + if (r.concentric) "  (> 0.42)" else "")
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            val (severity, label) = when (r.geometry) {
                LvGeometry.NORMAL -> Severity.NORMAL to stringResource(R.string.calc_geom_normal)
                LvGeometry.CONCENTRIC_REMODELING -> Severity.MILD to stringResource(R.string.calc_geom_concentric_remodeling)
                LvGeometry.CONCENTRIC_HYPERTROPHY -> Severity.SEVERE to stringResource(R.string.calc_geom_concentric_hypertrophy)
                LvGeometry.ECCENTRIC_HYPERTROPHY -> Severity.MODERATE to stringResource(R.string.calc_geom_eccentric_hypertrophy)
            }
            BigResult(stringResource(R.string.calc_geometry), "${r.massIndex.f(0)} g/m²", severity, label, language)
            Hint(stringResource(R.string.calc_lvmass_criteria), language)
        }
    }
}

@Composable
internal fun PisaCalculator(language: AppLanguage, initialValve: RegurgitantValve = RegurgitantValve.MITRAL) {
    var radius by rememberSaveable { mutableStateOf("") }
    var aliasing by rememberSaveable { mutableStateOf("") }
    var vmax by rememberSaveable { mutableStateOf("") }
    var vti by rememberSaveable { mutableStateOf("") }
    var valveName by rememberSaveable { mutableStateOf(initialValve.name) }
    val valve = RegurgitantValve.valueOf(valveName)
    val hasInput = radius.isNotEmpty() || aliasing.isNotEmpty() || vmax.isNotEmpty() || vti.isNotEmpty()
    CalcTitle(stringResource(R.string.calc_pisa_title), language, "EROA = 2πr² · Va / Vmax · RVol = EROA · VTI")
    EchoCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(selected = valve == RegurgitantValve.MITRAL, onClick = { valveName = RegurgitantValve.MITRAL.name },
                label = { Text(stringResource(R.string.calc_valve_mr)) })
            FilterChip(selected = valve == RegurgitantValve.TRICUSPID, onClick = { valveName = RegurgitantValve.TRICUSPID.name },
                label = { Text(stringResource(R.string.calc_valve_tr)) })
            Spacer(Modifier.weight(1f))
            if (hasInput) {
                TextButton(onClick = { radius = ""; aliasing = ""; vmax = ""; vti = "" }) {
                    Text(stringResource(R.string.zscore_reset))
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EchoNumberField(radius, { radius = it }, stringResource(R.string.calc_pisa_radius), radius.invalid(0.1..2.0),
                modifier = Modifier.weight(1f), unit = "cm")
            EchoNumberField(aliasing, { aliasing = it }, stringResource(R.string.calc_pisa_aliasing), aliasing.invalid(5.0..120.0),
                modifier = Modifier.weight(1f), unit = "cm/s")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EchoNumberField(vmax, { vmax = it }, stringResource(R.string.calc_pisa_vmax), vmax.invalid(1.0..8.0),
                modifier = Modifier.weight(1f), unit = "m/s")
            EchoNumberField(vti, { vti = it }, stringResource(R.string.calc_pisa_vti), vti.invalid(5.0..400.0),
                ImeAction.Done, Modifier.weight(1f), unit = "cm")
        }
    }
    val r = radius.inRange(0.1..2.0)
    val va = aliasing.inRange(5.0..120.0)
    val v = vmax.inRange(1.0..8.0)
    EchoCard {
        if (r == null || va == null || v == null) {
            Hint(stringResource(R.string.calc_pisa_hint), language)
        } else {
            val res = AdvancedEchoCalc.pisa(r, va, v, vti.inRange(5.0..400.0), valve)
            Row2(stringResource(R.string.calc_pisa_flow), "${res.flowRateMlS.f(0)} ml/s")
            res.regurgitantVolumeMl?.let { rv ->
                val volText = res.volumeSeverity?.let { " · ${severityLabel(it)}" }.orEmpty()
                Row2(stringResource(R.string.calc_rvol), "${rv.f(0)} ml$volText")
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            BigResult("EROA", "${res.eroaCm2.f(2)} cm²", res.eroaSeverity, severityLabel(res.eroaSeverity), language)
            if (res.discordant) Hint(stringResource(R.string.calc_pisa_discordant), language)
            Hint(stringResource(if (valve == RegurgitantValve.MITRAL) R.string.calc_pisa_mr_criteria else R.string.calc_pisa_tr_criteria), language)
        }
    }
}
