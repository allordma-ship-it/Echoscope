package com.sonopulse.echoguide.features.search

import androidx.annotation.StringRes
import com.sonopulse.echoguide.R
import com.sonopulse.echoguide.core.data.EchoProtocol
import com.sonopulse.echoguide.core.data.LocalizedText
import com.sonopulse.echoguide.features.calculators.EchoCalculator
import java.text.Normalizer

/** Where a search result leads. */
sealed interface SearchTarget {
    data class View(val viewId: String) : SearchTarget
    data class Step(val viewId: String, val stepIndex: Int) : SearchTarget
    /** A normal value: the view's reference dialog (measurements tab). */
    data class Reference(val viewId: String) : SearchTarget
    data class Valve(val valveId: String) : SearchTarget
    data class Pathology(val caseId: String) : SearchTarget
    data class Calculator(val calculator: EchoCalculator) : SearchTarget
}

enum class SearchCategory(@StringRes val labelRes: Int) {
    VIEW(R.string.search_cat_view),
    STEP(R.string.search_cat_step),
    REFERENCE(R.string.search_cat_reference),
    VALVE(R.string.search_cat_valve),
    PATHOLOGY(R.string.search_cat_pathology),
    CALCULATOR(R.string.search_cat_calculator)
}

/**
 * One searchable item. [title] and [context] are shown (in the app language); matching uses all
 * three languages plus [keywords], so a German or English term also finds an item while the app
 * runs in Arabic and vice versa.
 */
class SearchEntry(
    val category: SearchCategory,
    val title: LocalizedText,
    val context: LocalizedText?,
    val target: SearchTarget,
    keywords: String = ""
) {
    internal val normalizedTitles: List<String> = listOfNotNull(title.en, title.de, title.ar).map(::normalizeForSearch).distinct()
    internal val normalizedTitle: String = normalizedTitles.joinToString(" ")
    internal val normalizedBody: String =
        normalizeForSearch(listOfNotNull(context?.en, context?.de, context?.ar, keywords).joinToString(" "))
}

/**
 * Folds text for matching: lower case, Latin accents and umlauts removed (ä → a, ß → ss), Arabic
 * diacritics and tatweel removed, alef / yeh / teh-marbuta variants unified, Arabic-Indic digits
 * converted, punctuation turned into spaces.
 */
fun normalizeForSearch(input: String): String {
    val decomposed = Normalizer.normalize(input.lowercase(), Normalizer.Form.NFD)
    val sb = StringBuilder(decomposed.length)
    for (c in decomposed) {
        when {
            Character.getType(c) == Character.NON_SPACING_MARK.toInt() -> Unit   // Latin accents, Arabic harakat
            c == 'ـ' -> Unit                                                   // tatweel
            c == 'ß' -> sb.append("ss")
            c in "أإآٱ" -> sb.append('ا')
            c == 'ى' -> sb.append('ي')
            c == 'ة' -> sb.append('ه')
            c == 'ؤ' -> sb.append('و')
            c == 'ئ' -> sb.append('ي')
            c in '٠'..'٩' -> sb.append('0' + (c - '٠'))
            c in '۰'..'۹' -> sb.append('0' + (c - '۰'))
            c.isLetterOrDigit() || c == '\'' -> sb.append(c)
            else -> sb.append(' ')
        }
    }
    return sb.toString().replace(Regex("\\s+"), " ").trim()
}

/** Terms that find a calculator besides its name (all languages; abbreviations as used clinically). */
private val calculatorKeywords = mapOf(
    EchoCalculator.ZSCORE to "z score pediatric children paediatric kinder pädiatrie أطفال بسا bsa kawasaki coronary koronar lmca lad rca aorta arch bogen isthmus كاواساكي الشرايين التاجيه قوس الابهر",
    EchoCalculator.LVEF to "ejection fraction ef simpson biplane auswurffraktion sv co ci stroke volume cardiac output herzzeitvolumen herzindex الكسر القذفي النتاج القلبي المؤشر القلبي",
    EchoCalculator.LV_MASS to "lv mass lvmi rwt relative wall thickness hypertrophy remodeling devereux geometry masse hypertrophie wanddicke geometrie كتله البطين الايسر ضخامه سماكه الجدار",
    EchoCalculator.PISA to "pisa eroa regurgitant volume rvol mitral regurgitation tricuspid regurgitation mr tr insuffizienz mitralinsuffizienz trikuspidalinsuffizienz قلس تاجي ثلاثي الشرف",
    EchoCalculator.AVA to "continuity aortic stenosis kontinuitätsgleichung aortenstenose lvot vti تضيق الصمام الابهري معادله الاستمراريه",
    EchoCalculator.RVSP to "spap rvsp pulmonary hypertension pulmonale hypertonie tr ivc ارتفاع ضغط الشريان الرئوي",
    EchoCalculator.DIASTOLE to "diastolic function e/a e/e' lavi diastolische funktion الوظيفه الانبساطيه",
    EchoCalculator.MVA to "mitral stenosis pressure half time pht mitralstenose تضيق الصمام التاجي"
)

/** Localized group names for pathology cases, matching PathologyGallery. */
private val pathologyGroupLabels = mapOf(
    "aortic" to LocalizedText("Aortic valve", "Aortenklappe", "الصمام الأبهري"),
    "mitral" to LocalizedText("Mitral valve", "Mitralklappe", "الصمام التاجي"),
    "tricuspid" to LocalizedText("Tricuspid valve / RV / PH", "Trikuspidalklappe / RV / PH", "ثلاثي الشرف / البطين الأيمن"),
    "cardiomyopathy" to LocalizedText("Cardiomyopathies", "Kardiomyopathien", "اعتلالات العضلة القلبية"),
    "pericardium" to LocalizedText("Pericardium", "Perikard", "التامور"),
    "aorta" to LocalizedText("Aorta", "Aorta", "الأبهر"),
    "congenital" to LocalizedText("Septal defects / shunts", "Septumdefekte / Shunts", "عيوب الحاجز والتحويلات"),
)

/** Builds the offline index of views, guided steps, normal values, valves, pathology cases and calculators. */
fun buildSearchIndex(protocol: EchoProtocol, calculatorLabels: Map<EchoCalculator, LocalizedText>): List<SearchEntry> = buildList {
    protocol.allViews.forEach { v ->
        add(SearchEntry(SearchCategory.VIEW, v.title, v.probePosition, SearchTarget.View(v.id),
            v.keyStructures.joinToString(" ") { listOfNotNull(it.en, it.de, it.ar).joinToString(" ") } + " " + v.id.replace('_', ' ')))
        v.steps.forEachIndexed { i, step ->
            add(SearchEntry(SearchCategory.STEP, step.title, v.title, SearchTarget.Step(v.id, i),
                step.overlays.joinToString(" ") { it.label }))
        }
        v.referenceMeasurements.adult.forEach { m ->
            add(SearchEntry(SearchCategory.REFERENCE, m.parameter, joined(v.title, m.normal), SearchTarget.Reference(v.id)))
        }
        v.referenceMeasurements.pediatric.forEach { m ->
            add(SearchEntry(
                SearchCategory.REFERENCE,
                m.parameter,
                joined(v.title, m.focus),
                SearchTarget.Reference(v.id),
                "pediatric paediatric children kinder pädiatrie أطفال"
            ))
        }
    }
    protocol.valves.forEach { valve ->
        add(SearchEntry(SearchCategory.VALVE, valve.title, null, SearchTarget.Valve(valve.id), valve.short))
        valve.normals.forEach { n ->
            add(SearchEntry(SearchCategory.REFERENCE, n.parameter, joined(valve.title, n.value), SearchTarget.Valve(valve.id)))
        }
    }
    protocol.pathology.forEach { c ->
        val groupLabel = pathologyGroupLabels[c.group]
        val extraKeywords = listOfNotNull(c.group, c.findings.en, c.findings.de, c.findings.ar).joinToString(" ")
        add(SearchEntry(SearchCategory.PATHOLOGY, c.title, groupLabel, SearchTarget.Pathology(c.id), extraKeywords))
    }
    EchoCalculator.entries.forEach { calc ->
        val label = calculatorLabels[calc] ?: LocalizedText(calc.name)
        add(SearchEntry(SearchCategory.CALCULATOR, label, null, SearchTarget.Calculator(calc), calculatorKeywords[calc].orEmpty()))
    }
}

private fun joined(a: LocalizedText, b: LocalizedText) = LocalizedText(
    "${a.en} · ${b.en}",
    "${a.de ?: a.en} · ${b.de ?: b.en}",
    // The value is isolated (FSI … PDI) so "≥ 17 mm" keeps its order inside the Arabic line.
    "${a.ar ?: a.en} · \u2068${b.ar ?: b.en}\u2069"
)

/**
 * Ranked results for [query]: every query word must occur (as a word prefix or substring) in the
 * title or the context / keywords. Title matches rank first, prefix before substring.
 * When [category] is non-null, results are restricted to that category.
 */
fun searchIndex(index: List<SearchEntry>, query: String, limit: Int = 60, category: SearchCategory? = null): List<SearchEntry> {
    val normalizedQuery = normalizeForSearch(query)
    val tokens = normalizedQuery.split(' ').filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return emptyList()
    return index.asSequence()
        .filter { category == null || it.category == category }
        .mapNotNull { entry ->
            // The whole query is the item's name (in one of the languages): that item comes first.
            var score = if (normalizedQuery in entry.normalizedTitles) 300 else 0
            for (t in tokens) {
                score += when {
                    entry.normalizedTitles.any { it.startsWith(t) } -> 100
                    entry.normalizedTitle.contains(" $t") -> 60
                    entry.normalizedTitle.contains(t) -> 40
                    entry.normalizedBody.startsWith(t) || entry.normalizedBody.contains(" $t") -> 20
                    entry.normalizedBody.contains(t) -> 10
                    else -> return@mapNotNull null
                }
            }
            // Ties: shorter names (more specific) first, then views before steps before values …
            entry to score * 1000 - entry.normalizedTitle.length.coerceAtMost(500) - entry.category.ordinal
        }
        .sortedByDescending { it.second }
        .take(limit)
        .map { it.first }
        .toList()
}
