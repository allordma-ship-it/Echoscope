package com.sonopulse.echoguide

import com.sonopulse.echoguide.core.ui.acceptNumberInput
import com.sonopulse.echoguide.core.ui.rangeLabel
import com.sonopulse.echoguide.features.calculators.EchoCalc
import com.sonopulse.echoguide.features.calculators.EchoInputRange
import com.sonopulse.echoguide.features.calculators.Severity
import com.sonopulse.echoguide.features.calculators.inRange
import com.sonopulse.echoguide.features.calculators.invalid
import com.sonopulse.echoguide.features.calculators.normalizeNumberInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EchoCalcTest {

    @Test
    fun continuityEquation() {
        // LVOT 2.0 cm → area 3.14 cm²; SV = 3.14 × 20 = 62.8 ml; AVA = 62.8 / 80 = 0.785 cm²
        val r = EchoCalc.continuity(2.0, 20.0, 80.0)
        assertEquals(3.1416, r.lvotAreaCm2, 1e-3)
        assertEquals(62.83, r.strokeVolumeMl, 0.01)
        assertEquals(0.785, r.avaCm2, 0.001)
        assertEquals(0.25, r.dvi, 1e-9)
        assertEquals(Severity.SEVERE, r.severity)
    }

    @Test
    fun avaGrades() {
        assertEquals(Severity.NORMAL, EchoCalc.avaSeverity(2.5))
        assertEquals(Severity.MILD, EchoCalc.avaSeverity(1.8))
        assertEquals(Severity.MILD, EchoCalc.avaSeverity(1.5))
        assertEquals(Severity.MODERATE, EchoCalc.avaSeverity(1.2))
        assertEquals(Severity.SEVERE, EchoCalc.avaSeverity(0.8))
    }

    @Test
    fun rightAtrialPressureFromTheIvc() {
        assertEquals(3, EchoCalc.rightAtrialPressure(1.8, 60.0))
        assertEquals(15, EchoCalc.rightAtrialPressure(2.5, 30.0))
        assertEquals(8, EchoCalc.rightAtrialPressure(1.8, 30.0))
        assertEquals(8, EchoCalc.rightAtrialPressure(2.5, 60.0))
    }

    @Test
    fun rvsp() {
        val r = EchoCalc.rvsp(3.0, 2.5, 30.0)          // 4·9 = 36 + 15
        assertEquals(36.0, r.gradientMmHg, 1e-9)
        assertEquals(51.0, r.rvspMmHg, 1e-9)
        assertEquals(Severity.MODERATE, r.phProbability)
        assertEquals(Severity.NORMAL, EchoCalc.rvsp(2.5, 1.5, 70.0).phProbability)
        assertEquals(Severity.SEVERE, EchoCalc.rvsp(3.8, 1.5, 70.0).phProbability)
    }

    @Test
    fun diastolicGrades() {
        // Impaired relaxation: E/A 0.6, E 45
        assertEquals(1, EchoCalc.diastolic(45.0, 75.0, 6.0, 8.0).grade)
        // Restrictive: E/A ≥ 2
        assertEquals(3, EchoCalc.diastolic(110.0, 45.0, 5.0, 7.0).grade)
        // Pseudonormal: E/A 1.3, E/e' avg 100/6 = 16.7 > 14, TR 3.0 > 2.8 → 2 of 2 positive
        val pseudo = EchoCalc.diastolic(100.0, 77.0, 5.0, 7.0, trVmax = 3.0)
        assertEquals(16.67, pseudo.eOverEPrimeAverage, 0.01)
        assertEquals(2, pseudo.grade)
        // Normal-range E/A with only E/e' known → indeterminate
        assertNull(EchoCalc.diastolic(80.0, 70.0, 10.0, 14.0).grade)
        // 3 criteria, only 1 positive → grade I
        assertEquals(1, EchoCalc.diastolic(80.0, 70.0, 5.0, 5.0, trVmax = 2.5, lavi = 30.0).grade)
    }

    @Test
    fun mitralValveAreaFromPht() {
        val r = EchoCalc.mvaPht(220.0)
        assertEquals(1.0, r.mvaCm2, 1e-9)
        assertEquals(Severity.MODERATE, r.severity)
        assertEquals(Severity.SEVERE, EchoCalc.mvaPht(300.0).severity)
        assertEquals(Severity.MILD, EchoCalc.mvaPht(100.0).severity)
    }

    @Test
    fun arabicAndPersianDigitsAreAccepted() {
        // Arabic-Indic (٢٫٥) and Eastern Arabic / Persian (۲٫۵) digits pass the field filter (isDigit)
        // and are converted before parsing.
        assertEquals("2.5", normalizeNumberInput("\u0662\u066B\u0665"))
        assertEquals("2.5", normalizeNumberInput("\u06F2\u066B\u06F5"))
        assertEquals(true, "\u06F2\u06F5".all { it.isDigit() })
    }

    @Test
    fun normalLvefAlgorithmA() {
        // Normal adult: E/A 1.3, e' 10 / 14, E/e' 6.7, TR 2.3, LAVI 25 → 0 of 4 → normal (grade 0)
        val normal = EchoCalc.diastolic(80.0, 60.0, 10.0, 14.0, trVmax = 2.3, lavi = 25.0, normalLvef = true)
        assertEquals(0, normal.grade)
        assertEquals(0, normal.normalEfCriteriaPositive)
        assertEquals(4, normal.normalEfCriteriaAvailable)
        // Athlete: E/A > 2 with normal e' → normal, not "restrictive grade III"
        val athlete = EchoCalc.diastolic(95.0, 40.0, 13.0, 18.0, normalLvef = true)
        assertEquals(0, athlete.grade)
        assertEquals(3, EchoCalc.diastolic(95.0, 40.0, 13.0, 18.0).grade)   // reduced EF path unchanged
        // 2 of 4 (e' septal 6, LAVI 38) → indeterminate
        assertNull(EchoCalc.diastolic(80.0, 60.0, 6.0, 12.0, trVmax = 2.4, lavi = 38.0, normalLvef = true).grade)
        // 3 of 4 (E/e' 16.7, e' ↓, TR 3.0, LAVI 30) → dysfunction → algorithm B: E/e' and TR positive → grade II
        val dysfunction = EchoCalc.diastolic(100.0, 77.0, 5.0, 7.0, trVmax = 3.0, lavi = 30.0, normalLvef = true)
        assertEquals(3, dysfunction.normalEfCriteriaPositive)
        assertEquals(2, dysfunction.grade)
        assertEquals(true, dysfunction.gradedByAlgorithmB)
    }

    @Test
    fun numberFieldRejectsASecondDecimalSeparator() {
        assertEquals(true, acceptNumberInput("2.5"))
        assertEquals(true, acceptNumberInput("2,"))
        assertEquals(true, acceptNumberInput("\u0662\u066B\u0665"))          // ٢٫٥
        assertEquals(true, acceptNumberInput("\u06F2\u06F5"))                 // ۲۵
        assertEquals(false, acceptNumberInput("2..5"))
        assertEquals(false, acceptNumberInput("2.5,1"))
        assertEquals(false, acceptNumberInput("\u0662\u066B\u0665."))
        assertEquals(false, acceptNumberInput("2a"))
        assertEquals(false, acceptNumberInput("-2"))
        assertEquals(false, acceptNumberInput("12345678"))                    // more than 7 characters
    }

    @Test
    fun wrongUnitsAreRejected() {
        assertNull("IVC 18 mm typed as cm", "18".inRange(EchoInputRange.IVC_CM))
        assertNull("E 0.8 m/s typed as cm/s", "0.8".inRange(EchoInputRange.MITRAL_E_A_CM_S))
        assertNull("e' 0.08 m/s typed as cm/s", "0.08".inRange(EchoInputRange.E_PRIME_CM_S))
        assertNull("TR 280 cm/s typed as m/s", "280".inRange(EchoInputRange.TR_VMAX_M_S))
        assertNull("LVOT VTI 0.2 m typed as cm", "0.2".inRange(EchoInputRange.LVOT_VTI_CM))
        assertNull("height 1.10 m typed as cm", "1.10".inRange(EchoInputRange.HEIGHT_CM))
        assertTrue("18".invalid(EchoInputRange.IVC_CM))
        assertFalse("an empty field is not an error", "".invalid(EchoInputRange.IVC_CM))
    }

    @Test
    fun plausibleValuesAreAccepted() {
        assertEquals(1.8, "1,8".inRange(EchoInputRange.IVC_CM)!!, 1e-9)
        assertEquals(80.0, "٨٠".inRange(EchoInputRange.MITRAL_E_A_CM_S)!!, 1e-9)
        assertEquals(3.0, "3".inRange(EchoInputRange.E_PRIME_CM_S)!!, 1e-9)
        // Preterm newborn and adolescent
        assertEquals(0.6, "0.6".inRange(EchoInputRange.WEIGHT_KG)!!, 1e-9)
        assertEquals(31.0, "31".inRange(EchoInputRange.HEIGHT_CM)!!, 1e-9)
        assertEquals(185.0, "185".inRange(EchoInputRange.HEIGHT_CM)!!, 1e-9)
        assertEquals("0.2–5", rangeLabel(EchoInputRange.IVC_CM))
    }
}
