package com.sonopulse.echoguide

import com.sonopulse.echoguide.core.ui.acceptNumberInput
import com.sonopulse.echoguide.core.ui.rangeLabel
import com.sonopulse.echoguide.features.calculators.DiastolicOutcome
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

    private fun outcome(
        e: Double, a: Double, sept: Double, lat: Double, tr: Double? = null,
        lavi: Double? = null, lars: Double? = null, pv: Double? = null, ivrt: Double? = null
    ) = EchoCalc.diastolic(e, a, sept, lat, tr, lavi, lars, pv, ivrt).outcome

    @Test
    fun diastologyPrimaryStep() {
        // All three normal: also the athlete with E/A > 2
        assertEquals(DiastolicOutcome.NORMAL, outcome(80.0, 60.0, 10.0, 14.0, tr = 2.3))
        assertEquals(DiastolicOutcome.NORMAL, outcome(95.0, 40.0, 13.0, 18.0, tr = 2.3))
        // Only e' reduced: grade 1 with E/A ≤ 0.8, otherwise more variables are needed
        assertEquals(DiastolicOutcome.GRADE_1, outcome(48.0, 60.0, 6.0, 8.0, tr = 2.3))
        assertEquals(DiastolicOutcome.NEEDS_MORE_DATA, outcome(60.0, 60.0, 6.0, 8.0, tr = 2.3))
        // All three abnormal: E/A separates grade 2 and 3
        assertEquals(DiastolicOutcome.GRADE_2, outcome(100.0, 77.0, 5.0, 7.0, tr = 3.0))
        assertEquals(DiastolicOutcome.GRADE_3, outcome(110.0, 55.0, 5.0, 7.0, tr = 3.0))
        // A normal second-step value does not overrule three abnormal primary variables
        assertEquals(DiastolicOutcome.GRADE_2, outcome(100.0, 77.0, 5.0, 7.0, tr = 3.0, lavi = 25.0))
    }

    @Test
    fun diastologyCutOffs() {
        fun r(e: Double, sept: Double, lat: Double) = EchoCalc.diastolic(e, 70.0, sept, lat)
        assertTrue(r(50.0, 6.0, 12.0).ePrimeReduced)
        assertTrue(r(50.0, 9.0, 7.0).ePrimeReduced)
        assertFalse(r(50.0, 6.1, 7.1).ePrimeReduced)
        assertTrue("septal 15", r(105.0, 7.0, 12.0).eOverEPrimeIncreased)
        assertTrue("lateral 13", r(104.0, 12.0, 8.0).eOverEPrimeIncreased)
        assertFalse(r(90.0, 7.0, 9.0).eOverEPrimeIncreased)
        // TR 2.8 m/s counts as increased
        assertEquals(1, EchoCalc.diastolic(80.0, 60.0, 10.0, 14.0, trVmax = 2.8).primaryPositive)
        assertEquals(0, EchoCalc.diastolic(80.0, 60.0, 10.0, 14.0, trVmax = 2.79).primaryPositive)
    }

    @Test
    fun diastologySecondStep() {
        // Discordant (e' and E/e' abnormal, TR normal): each second-step variable alone can decide
        fun second(lavi: Double? = null, lars: Double? = null, pv: Double? = null, ivrt: Double? = null, a: Double = 77.0) =
            outcome(100.0, a, 5.0, 7.0, 2.4, lavi, lars, pv, ivrt)
        assertEquals(DiastolicOutcome.NEEDS_MORE_DATA, second())
        assertEquals(DiastolicOutcome.GRADE_2, second(lavi = 35.0))
        assertEquals(DiastolicOutcome.GRADE_2, second(lars = 18.0))
        assertEquals(DiastolicOutcome.GRADE_2, second(pv = 0.67))
        assertEquals(DiastolicOutcome.GRADE_2, second(ivrt = 70.0))
        assertEquals(DiastolicOutcome.GRADE_3, second(lavi = 35.0, a = 50.0))
        assertEquals(DiastolicOutcome.NORMAL_LAP, second(lavi = 34.0, lars = 25.0, pv = 1.1, ivrt = 90.0))
        // One positive among several is enough (LARS 25 % normal, LAVI 40 increased)
        assertEquals(DiastolicOutcome.GRADE_2, second(lavi = 40.0, lars = 25.0))
        // Without TR the first step is incomplete, even when e' and E/e' are normal
        assertEquals(DiastolicOutcome.NEEDS_MORE_DATA, outcome(80.0, 60.0, 10.0, 14.0))
        assertEquals(DiastolicOutcome.NORMAL_LAP, outcome(80.0, 60.0, 10.0, 14.0, lavi = 25.0))
    }

    @Test
    fun mitralValveAreaFromPht() {
        val r = EchoCalc.mvaPht(220.0)
        assertEquals(1.0, r.mvaCm2, 1e-9)
        assertEquals(Severity.SEVERE, r.severity)
        assertTrue("PHT 220 ms: very severe", r.verySevere)
        // ACC/AHA 2020: 150 ms = 1.47 cm² is severe, 140 ms = 1.57 cm² is not
        assertEquals(Severity.SEVERE, EchoCalc.mvaPht(150.0).severity)
        assertFalse(EchoCalc.mvaPht(150.0).verySevere)
        assertEquals(Severity.MILD, EchoCalc.mvaPht(140.0).severity)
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
