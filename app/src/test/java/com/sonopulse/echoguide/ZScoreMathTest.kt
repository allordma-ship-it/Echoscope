package com.sonopulse.echoguide

import com.sonopulse.echoguide.features.calculators.CardiacStructure
import com.sonopulse.echoguide.features.calculators.KawasakiClass
import com.sonopulse.echoguide.features.calculators.KawasakiCriteria
import com.sonopulse.echoguide.features.calculators.ZInterpretation
import com.sonopulse.echoguide.features.calculators.ZScoreMath
import com.sonopulse.echoguide.features.calculators.normalizeNumberInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ZScoreMathTest {

    @Test
    fun haycockBsaMatchesReferenceValues() {
        // 70 kg / 175 cm adult ≈ 1.85 m²; 10 kg / 75 cm infant ≈ 0.46 m²
        assertEquals(1.85, ZScoreMath.haycockBsa(70.0, 175.0), 0.01)
        assertEquals(0.46, ZScoreMath.haycockBsa(10.0, 75.0), 0.01)
    }

    @Test
    fun lopezWorkedExampleMitralLateral() {
        // Lopez et al. 2017: mitral (lateral) diameter 11 mm at BSA 0.3 m² → Z ≈ −1.0 (α 0.50, mean 2.23, SD 0.22)
        assertEquals(-1.0, CardiacStructure.MITRAL_LAT.zScore(11.0, 0.3), 0.05)
    }

    @Test
    fun phnTable2CoefficientsAreUsed() {
        CardiacStructure.LMCA.let { assertEquals(0.45, it.alpha, 0.0); assertEquals(2.95, it.mean, 0.0); assertEquals(0.57, it.sd, 0.0) }
        CardiacStructure.ASCENDING_AORTA.let { assertEquals(0.50, it.alpha, 0.0); assertEquals(1.79, it.mean, 0.0); assertEquals(0.18, it.sd, 0.0) }
        CardiacStructure.ARCH_DISTAL.let { assertEquals(1.36, it.mean, 0.0); assertEquals(0.19, it.sd, 0.0) }
        // Coronaries are in millimetres in the paper: at BSA 1 the predicted LMCA is 2.95 mm, the aortic root 20.6 mm.
        assertEquals(2.95, CardiacStructure.LMCA.predictedMeanMm(1.0), 1e-9)
        assertEquals(20.6, CardiacStructure.AORTIC_SINUSES.predictedMeanMm(1.0), 1e-9)
        assertEquals(22, CardiacStructure.entries.size)
    }

    @Test
    fun zScoreIsZeroAtPredictedMeanAndLinearInTheIndexedValue() {
        listOf(0.25, 1.0, 1.8).forEach { bsa ->
            CardiacStructure.entries.forEach { s ->
                assertEquals(0.0, s.zScore(s.predictedMeanMm(bsa), bsa), 1e-9)
                assertEquals(2.0, s.zScore(s.valueAtZ(2.0, bsa), bsa), 1e-9)
                assertEquals(-2.0, s.zScore(s.valueAtZ(-2.0, bsa), bsa), 1e-9)
                assertTrue(s.valueAtZ(-2.0, bsa) > 0)
            }
        }
    }

    @Test
    fun kawasakiCoronaryClassificationAha2017() {
        assertEquals(KawasakiClass.NO_INVOLVEMENT, KawasakiCriteria.classify(1.9, 2.5))
        assertEquals(KawasakiClass.DILATION, KawasakiCriteria.classify(2.0, 3.0))
        assertEquals(KawasakiClass.SMALL_ANEURYSM, KawasakiCriteria.classify(2.5, 3.5))
        assertEquals(KawasakiClass.MEDIUM_ANEURYSM, KawasakiCriteria.classify(7.0, 6.0))
        assertEquals(KawasakiClass.LARGE_ANEURYSM, KawasakiCriteria.classify(7.0, 8.0))   // ≥ 8 mm
        assertEquals(KawasakiClass.LARGE_ANEURYSM, KawasakiCriteria.classify(10.0, 6.0))  // Z ≥ 10
        // A large LMCA at BSA 0.5: Z from the PHN model feeds the classification
        val z = CardiacStructure.LMCA.zScore(6.0, 0.5)
        assertEquals(KawasakiClass.MEDIUM_ANEURYSM, KawasakiCriteria.classify(z, 6.0))
    }

    @Test
    fun interpretationThresholds() {
        assertEquals(ZInterpretation.NORMAL, ZScoreMath.interpret(2.0))
        assertEquals(ZInterpretation.NORMAL, ZScoreMath.interpret(-1.5))
        assertEquals(ZInterpretation.BORDERLINE, ZScoreMath.interpret(2.01))
        assertEquals(ZInterpretation.BORDERLINE, ZScoreMath.interpret(-2.5))
        assertEquals(ZInterpretation.SIGNIFICANT, ZScoreMath.interpret(2.51))
    }

    @Test
    fun arabicAndGermanNumberInputIsNormalized() {
        assertEquals("12.5", normalizeNumberInput("١٢٫٥"))   // Arabic-Indic digits + Arabic decimal separator
        assertEquals("12.5", normalizeNumberInput("۱۲.۵"))   // Eastern Arabic-Indic digits
        assertEquals("12.5", normalizeNumberInput("12,5"))   // German decimal comma
        assertEquals("70", normalizeNumberInput("70"))
    }
}
