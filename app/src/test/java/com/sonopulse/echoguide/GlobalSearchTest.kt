package com.sonopulse.echoguide

import androidx.test.core.app.ApplicationProvider
import com.sonopulse.echoguide.core.data.EchoRepository
import com.sonopulse.echoguide.core.data.LocalizedText
import com.sonopulse.echoguide.core.data.ProtocolState
import com.sonopulse.echoguide.features.calculators.EchoCalculator
import com.sonopulse.echoguide.features.search.SearchCategory
import com.sonopulse.echoguide.features.search.SearchEntry
import com.sonopulse.echoguide.features.search.SearchTarget
import com.sonopulse.echoguide.features.search.buildSearchIndex
import com.sonopulse.echoguide.features.search.normalizeForSearch
import com.sonopulse.echoguide.features.search.searchIndex
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Global offline search: normalisation, trilingual matching, ranking and targets. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GlobalSearchTest {

    private val index: List<SearchEntry> by lazy {
        val protocol = runBlocking { (EchoRepository.load(ApplicationProvider.getApplicationContext()) as ProtocolState.Ready).protocol }
        val labels = mapOf(
            EchoCalculator.DIASTOLE to LocalizedText("Diastology", "Diastologie", "الوظيفة الانبساطية"),
            EchoCalculator.AVA to LocalizedText("AVA (continuity)", "KÖF (Kontinuität)", "مساحة الأبهري")
        )
        buildSearchIndex(protocol, labels)
    }

    private fun search(q: String) = searchIndex(index, q)

    @Test
    fun normalisationFoldsAccentsAndArabicVariants() {
        assertEquals(normalizeForSearch("الابهري"), normalizeForSearch("الأبهري"))
        assertEquals(normalizeForSearch("تضيق"), normalizeForSearch("تَضَيُّق"))         // harakat
        assertEquals("grosse aortenklappe", normalizeForSearch("Größe  Aortenklappe!"))
        assertEquals("25", normalizeForSearch("٢٥"))
        assertEquals(normalizeForSearch("مضخة"), normalizeForSearch("مضخه"))              // teh marbuta
    }

    @Test
    fun everyCategoryIsIndexed() {
        assertEquals(SearchCategory.entries.toSet(), index.map { it.category }.toSet())
    }

    @Test
    fun findsTheAorticValveInEveryLanguage() {
        listOf("aortic valve", "Aortenklappe", "الصمام الابهري", "aortenkl").forEach { q ->
            assertTrue(q, search(q).any { it.target == SearchTarget.Valve("aortic") })
        }
        // the valve is among the first hits for its name (a guided step is also titled "Aortenklappe")
        assertTrue(search("Aortenklappe").take(3).any { it.target == SearchTarget.Valve("aortic") })
    }

    @Test
    fun findsStepsValuesPathologyAndCalculators() {
        assertTrue(search("TAPSE").any { it.target is SearchTarget.Step && (it.target as SearchTarget.Step).viewId == "apical_4c" })
        assertTrue(search("TAPSE").any { it.category == SearchCategory.REFERENCE })
        assertTrue(search("تضيق ابهري").any { it.target == SearchTarget.Pathology("as_severe") })
        assertEquals(SearchTarget.Calculator(EchoCalculator.DIASTOLE), search("diastol").first { it.category == SearchCategory.CALCULATOR }.target)
        assertTrue(search("E/e'").any { it.target == SearchTarget.Calculator(EchoCalculator.DIASTOLE) })
        assertTrue(search("continuity").any { it.target == SearchTarget.Calculator(EchoCalculator.AVA) })
        assertTrue(search("plax").any { it.target == SearchTarget.View("plax_standard") })
    }

    @Test
    fun findsThePhase3Calculators() {
        fun calc(q: String) = search(q).filter { it.category == SearchCategory.CALCULATOR }.map { it.target }
        assertTrue(SearchTarget.Calculator(EchoCalculator.LVEF) in calc("simpson"))
        assertTrue(SearchTarget.Calculator(EchoCalculator.LVEF) in calc("Herzzeitvolumen"))
        assertTrue(SearchTarget.Calculator(EchoCalculator.LV_MASS) in calc("hypertrophy"))
        assertTrue(SearchTarget.Calculator(EchoCalculator.LV_MASS) in calc("ضخامة"))
        assertTrue(SearchTarget.Calculator(EchoCalculator.PISA) in calc("EROA"))
        assertTrue(SearchTarget.Calculator(EchoCalculator.PISA) in calc("Mitralinsuffizienz"))
        assertTrue(SearchTarget.Calculator(EchoCalculator.ZSCORE) in calc("kawasaki"))
    }

    @Test
    fun allWordsMustMatch() {
        assertTrue(search("").isEmpty())
        assertTrue(search("aortic xyzzy").isEmpty())
        assertTrue(search("mitral stenosis").all { r ->
            val text = normalizeForSearch(listOfNotNull(r.title.en, r.title.de, r.title.ar, r.context?.en, r.context?.de, r.context?.ar).joinToString(" "))
            "mitral" in text || "stenos" in text || r.category == SearchCategory.CALCULATOR
        })
    }

    @Test
    fun findsPediatricReferencesPathologyFindingsAndFiltersByCategory() {
        // Pediatric reference measurements are indexed alongside adult ones
        assertTrue(search("pediatric").any { it.category == SearchCategory.REFERENCE })
        assertTrue(search("أطفال").any { it.category == SearchCategory.REFERENCE })
        // Pathology cases match localized group names and clinical findings
        assertTrue(search("التامور").any { it.category == SearchCategory.PATHOLOGY })
        assertTrue(search("tamponade").any { it.category == SearchCategory.PATHOLOGY })
        // Category filter restricts results strictly to the chosen category
        val onlyCalcs = searchIndex(index, "mitral", category = SearchCategory.CALCULATOR)
        assertTrue(onlyCalcs.isNotEmpty())
        assertTrue(onlyCalcs.all { it.category == SearchCategory.CALCULATOR })
    }
}
