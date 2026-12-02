package com.sonopulse.echoguide

import com.sonopulse.echoguide.core.data.CaliperOverlay
import com.sonopulse.echoguide.core.data.GuideStep
import com.sonopulse.echoguide.core.data.LocalizedText
import com.sonopulse.echoguide.features.calculators.AdvancedEchoCalc
import com.sonopulse.echoguide.features.calculators.EchoCalculator
import com.sonopulse.echoguide.features.calculators.LvGeometry
import com.sonopulse.echoguide.features.calculators.LvefCategory
import com.sonopulse.echoguide.features.calculators.RegurgitantValve
import com.sonopulse.echoguide.features.calculators.Severity
import com.sonopulse.echoguide.features.calculators.Sex
import com.sonopulse.echoguide.features.calculators.calculatorForStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdvancedCalculatorsTest {

    @Test
    fun mostellerBsa() {
        assertEquals(1.84, AdvancedEchoCalc.mostellerBsa(70.0, 175.0), 0.01)
    }

    @Test
    fun lvefStrokeVolumeOutputAndIndex() {
        val r = AdvancedEchoCalc.lvef(edvMl = 120.0, esvMl = 50.0, sex = Sex.MALE, heartRate = 70.0, bsa = 2.0)!!
        assertEquals(58.33, r.efPercent, 0.01)
        assertEquals(70.0, r.strokeVolumeMl, 1e-9)
        assertEquals(4.9, r.cardiacOutputLMin!!, 1e-9)
        assertEquals(2.45, r.cardiacIndex!!, 1e-9)
        assertEquals(60.0, r.edvIndex!!, 1e-9)
        assertEquals(25.0, r.esvIndex!!, 1e-9)
        assertEquals(LvefCategory.NORMAL, r.category)
        // Without heart rate / BSA only EF and SV
        val bare = AdvancedEchoCalc.lvef(120.0, 50.0, Sex.FEMALE)!!
        assertNull(bare.cardiacOutputLMin)
        assertNull(bare.cardiacIndex)
        assertNull(bare.edvIndex)
    }

    @Test
    fun lvefRejectsImpossibleVolumes() {
        assertNull(AdvancedEchoCalc.lvef(50.0, 50.0, Sex.MALE))
        assertNull(AdvancedEchoCalc.lvef(40.0, 60.0, Sex.MALE))
    }

    @Test
    fun lvefCategoriesAreSexSpecificAndFollowEsc2021() {
        assertEquals(LvefCategory.NORMAL, AdvancedEchoCalc.lvefCategory(52.0, Sex.MALE))
        assertEquals(LvefCategory.BELOW_SEX_NORMAL, AdvancedEchoCalc.lvefCategory(52.0, Sex.FEMALE))
        assertEquals(LvefCategory.NORMAL, AdvancedEchoCalc.lvefCategory(54.0, Sex.FEMALE))
        assertEquals(LvefCategory.BELOW_SEX_NORMAL, AdvancedEchoCalc.lvefCategory(50.0, Sex.MALE))
        assertEquals(LvefCategory.MILDLY_REDUCED, AdvancedEchoCalc.lvefCategory(49.4, Sex.MALE))
        assertEquals(LvefCategory.BELOW_SEX_NORMAL, AdvancedEchoCalc.lvefCategory(49.6, Sex.MALE)) // shown as 50 %
        assertEquals(LvefCategory.MILDLY_REDUCED, AdvancedEchoCalc.lvefCategory(41.0, Sex.FEMALE))
        assertEquals(LvefCategory.REDUCED, AdvancedEchoCalc.lvefCategory(40.0, Sex.FEMALE))
        assertEquals(LvefCategory.REDUCED, AdvancedEchoCalc.lvefCategory(25.0, Sex.MALE))
    }

    @Test
    fun devereuxMass() {
        // 0.8 × 1.04 × (7³ − 5³) + 0.6 = 181.976 g
        assertEquals(181.976, AdvancedEchoCalc.devereuxMass(1.0, 5.0, 1.0), 1e-9)
    }

    @Test
    fun lvGeometryClassification() {
        val bsa = 2.0
        // Normal: 0.9 / 4.8 / 0.9 → ~157 g, LVMI ~79, RWT 0.375
        AdvancedEchoCalc.lvMass(0.9, 4.8, 0.9, Sex.MALE, bsa).let {
            assertEquals(LvGeometry.NORMAL, it.geometry)
            assertEquals(0.375, it.relativeWallThickness, 1e-9)
            assertFalse(it.massIncreased)
        }
        // Concentric remodelling: thick walls in a small cavity, normal mass
        AdvancedEchoCalc.lvMass(1.1, 4.0, 1.1, Sex.MALE, bsa).let {
            assertEquals(LvGeometry.CONCENTRIC_REMODELING, it.geometry)
            assertTrue(it.relativeWallThickness > 0.42)
            assertFalse(it.massIncreased)
        }
        // Concentric hypertrophy
        AdvancedEchoCalc.lvMass(1.5, 5.0, 1.4, Sex.MALE, bsa).let {
            assertEquals(LvGeometry.CONCENTRIC_HYPERTROPHY, it.geometry)
            assertTrue(it.massIncreased)
        }
        // Eccentric hypertrophy: dilated cavity, normal walls
        AdvancedEchoCalc.lvMass(1.0, 6.6, 1.0, Sex.MALE, bsa).let {
            assertEquals(LvGeometry.ECCENTRIC_HYPERTROPHY, it.geometry)
            assertTrue(it.massIncreased)
            assertTrue(it.relativeWallThickness <= 0.42)
        }
    }

    @Test
    fun lvmiThresholdDependsOnSex() {
        // LVMI ≈ 100 g/m²: increased in women (> 95), normal in men (≤ 115)
        val mass = AdvancedEchoCalc.devereuxMass(1.0, 5.0, 1.0)
        val bsa = mass / 100.0
        assertTrue(AdvancedEchoCalc.lvMass(1.0, 5.0, 1.0, Sex.FEMALE, bsa).massIncreased)
        assertFalse(AdvancedEchoCalc.lvMass(1.0, 5.0, 1.0, Sex.MALE, bsa).massIncreased)
    }

    @Test
    fun pisaEroaAndRegurgitantVolume() {
        // r 1.0 cm, Va 40 cm/s, Vmax 5 m/s → EROA = 2π·40/500 = 0.503 cm², RVol = 0.503 × 150 = 75 ml
        val r = AdvancedEchoCalc.pisa(1.0, 40.0, 5.0, 150.0, RegurgitantValve.MITRAL)
        assertEquals(251.33, r.flowRateMlS, 0.01)
        assertEquals(0.5027, r.eroaCm2, 1e-4)
        assertEquals(75.4, r.regurgitantVolumeMl!!, 0.1)
        assertEquals(Severity.SEVERE, r.eroaSeverity)
        assertEquals(Severity.SEVERE, r.volumeSeverity)
        assertFalse(r.discordant)
        // Without VTI only the EROA is graded
        assertNull(AdvancedEchoCalc.pisa(0.6, 40.0, 5.0, null, RegurgitantValve.MITRAL).regurgitantVolumeMl)
    }

    @Test
    fun pisaThresholdsAse2017() {
        assertEquals(Severity.MILD, AdvancedEchoCalc.eroaSeverity(0.19))
        assertEquals(Severity.MODERATE, AdvancedEchoCalc.eroaSeverity(0.20))
        assertEquals(Severity.MODERATE, AdvancedEchoCalc.eroaSeverity(0.39))
        assertEquals(Severity.SEVERE, AdvancedEchoCalc.eroaSeverity(0.40))
        assertEquals(Severity.MODERATE, AdvancedEchoCalc.volumeSeverity(50.0, RegurgitantValve.MITRAL))
        assertEquals(Severity.SEVERE, AdvancedEchoCalc.volumeSeverity(60.0, RegurgitantValve.MITRAL))
        assertEquals(Severity.SEVERE, AdvancedEchoCalc.volumeSeverity(50.0, RegurgitantValve.TRICUSPID))
        assertEquals(Severity.MODERATE, AdvancedEchoCalc.volumeSeverity(44.0, RegurgitantValve.TRICUSPID))
        assertEquals(Severity.MILD, AdvancedEchoCalc.volumeSeverity(29.0, RegurgitantValve.TRICUSPID))
        // Moderate EROA with a severe TR volume is flagged as discordant
        val tr = AdvancedEchoCalc.pisa(0.6, 40.0, 3.0, 160.0, RegurgitantValve.TRICUSPID)
        assertEquals(Severity.MODERATE, tr.eroaSeverity)
        assertEquals(Severity.SEVERE, tr.volumeSeverity)
        assertTrue(tr.discordant)
    }

    private fun step(vararg labels: String) = GuideStep(
        title = LocalizedText("t"),
        instruction = LocalizedText("i"),
        caliperOverlay = labels.firstOrNull()?.let { CaliperOverlay(CaliperOverlay.LINE, it) },
        extraOverlays = labels.drop(1).map { CaliperOverlay(CaliperOverlay.LINE, it) }
    )

    @Test
    fun stepsLinkToTheNewCalculators() {
        assertEquals(EchoCalculator.LV_MASS, calculatorForStep(step("IVSd")))
        assertEquals(EchoCalculator.LV_MASS, calculatorForStep(step("LVIDd")))
        assertEquals(EchoCalculator.LV_MASS, calculatorForStep(step("LVPWd")))
        assertNull(calculatorForStep(step("LVIDd (FS)")))
        assertEquals(EchoCalculator.LVEF, calculatorForStep(step("LV length (EDV)")))
        assertEquals(EchoCalculator.LVEF, calculatorForStep(step("LV length (A2C)")))
        assertNull(calculatorForStep(step("LA length")))
        assertEquals(EchoCalculator.AVA, calculatorForStep(step("PW · LVOT", "CW · AV")))
        assertNotNull(calculatorForStep(step("e' septal", "e' lateral")))
    }
}
