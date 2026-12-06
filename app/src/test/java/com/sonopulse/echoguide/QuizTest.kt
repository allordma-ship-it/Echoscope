package com.sonopulse.echoguide

import androidx.test.core.app.ApplicationProvider
import com.sonopulse.echoguide.core.data.EchoProtocol
import com.sonopulse.echoguide.core.data.EchoRepository
import com.sonopulse.echoguide.core.data.ProtocolState
import com.sonopulse.echoguide.features.cockpit.MeasurementQuiz
import com.sonopulse.echoguide.features.cockpit.QuizGrade
import com.sonopulse.echoguide.features.quiz.SpotQuiz
import com.sonopulse.echoguide.features.quiz.SpotQuizKind
import com.sonopulse.echoguide.features.quiz.SpotQuizMode
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Measurement quiz scoring and spot-quiz question generation. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QuizTest {

    private val protocol: EchoProtocol by lazy {
        runBlocking { (EchoRepository.load(ApplicationProvider.getApplicationContext()) as ProtocolState.Ready).protocol }
    }

    private val reference = listOf(0.2f, 0.5f, 0.6f, 0.5f)

    @Test
    fun exactCaliperIsExcellentInEitherDirection() {
        val exact = MeasurementQuiz.score(reference, reference, 4f / 3f)
        assertEquals(QuizGrade.EXCELLENT, exact.grade)
        assertEquals(100, exact.accuracyPercent)
        assertEquals(0.0, exact.endpointOffsetPercent, 1e-9)
        // The two ends may be placed the other way round.
        val swapped = MeasurementQuiz.score(reference, listOf(0.6f, 0.5f, 0.2f, 0.5f), 4f / 3f)
        assertEquals(QuizGrade.EXCELLENT, swapped.grade)
        assertEquals(0.0, swapped.endpointOffsetPercent, 1e-6)
    }

    @Test
    fun lengthDeviationAndGrades() {
        // 8 % too long, one end moved by 0.032 of a 0.4 length (8 %) → good
        val good = MeasurementQuiz.score(reference, listOf(0.2f, 0.5f, 0.632f, 0.5f), 1f)
        assertEquals(8.0, good.lengthDeviationPercent, 0.01)
        assertEquals(QuizGrade.GOOD, good.grade)
        assertEquals(92, good.accuracyPercent)
        // 25 % too short → off target
        val off = MeasurementQuiz.score(reference, listOf(0.2f, 0.5f, 0.5f, 0.5f), 1f)
        assertEquals(-25.0, off.lengthDeviationPercent, 0.01)
        assertEquals(QuizGrade.RETRY, off.grade)
        // Right length in the wrong place is not excellent either
        val shifted = MeasurementQuiz.score(reference, listOf(0.2f, 0.7f, 0.6f, 0.7f), 1f)
        assertEquals(0.0, shifted.lengthDeviationPercent, 0.01)
        assertEquals(QuizGrade.RETRY, shifted.grade)
    }

    @Test
    fun aspectRatioIsRespected() {
        // A vertical caliper: 0.1 of the height. Moving the end 0.02 of the WIDTH sideways is
        // 0.02·aspect in true units, i.e. larger on a wide frame.
        val vertical = listOf(0.5f, 0.4f, 0.5f, 0.5f)
        val moved = listOf(0.5f, 0.4f, 0.52f, 0.5f)
        val square = MeasurementQuiz.score(vertical, moved, 1f).endpointOffsetPercent
        val wide = MeasurementQuiz.score(vertical, moved, 2f).endpointOffsetPercent
        assertEquals(10.0, square, 0.01)
        assertEquals(20.0, wide, 0.01)
    }

    @Test
    fun quizStartsAwayFromTheReferenceForEveryPlaxCaliper() {
        val plax = protocol.allViews.first { it.id == "plax_standard" }
        val lines = plax.steps.flatMap { step -> MeasurementQuiz.quizIndices(step.overlays).map { step.overlays[it] } }
        assertTrue(lines.map { it.label }.containsAll(listOf("IVSd", "LVIDd", "LVPWd")))
        val starts = (0 until 3).map { MeasurementQuiz.startPosition(it, 3) }
        assertEquals(3, starts.toSet().size)
        starts.forEach { s -> assertTrue(s.all { it in 0f..1f }) }
        // Doppler gates and colour boxes are not part of the quiz.
        val a4c = protocol.allViews.first { it.id == "apical_4c" }
        assertTrue(a4c.steps.first { s -> s.overlays.any { it.label == "PW · E/A" } }.let { MeasurementQuiz.quizIndices(it.overlays).isEmpty() })
    }

    @Test
    fun spotQuestionsHaveFourDistinctOptionsIncludingTheAnswer() {
        val random = Random(42)
        repeat(60) {
            val q = SpotQuiz.question(protocol, SpotQuizMode.MIXED, random)!!
            assertEquals(SpotQuiz.OPTIONS, q.optionIds.toSet().size)
            assertTrue(q.answerId in q.optionIds)
            when (q.kind) {
                SpotQuizKind.VIEW -> {
                    val view = protocol.allViews.first { it.id == q.answerId }
                    assertEquals(view.videoAsset, q.asset)
                    assertTrue(!view.videoSource.isSimulated)
                }
                SpotQuizKind.PATHOLOGY -> {
                    val case = protocol.pathology.first { it.id == q.answerId }
                    assertTrue(case.media.any { it.asset == q.asset })
                }
            }
        }
    }

    @Test
    fun spotQuizModesAndDeterminism() {
        val r = Random(7)
        repeat(20) { assertEquals(SpotQuizKind.VIEW, SpotQuiz.question(protocol, SpotQuizMode.VIEWS, r)!!.kind) }
        repeat(20) { assertEquals(SpotQuizKind.PATHOLOGY, SpotQuiz.question(protocol, SpotQuizMode.PATHOLOGY, r)!!.kind) }
        // Same seed and number → same question (survives recomposition / rotation).
        assertEquals(SpotQuiz.question(protocol, SpotQuizMode.MIXED, Random(99)), SpotQuiz.question(protocol, SpotQuizMode.MIXED, Random(99)))
        assertNotEquals(0, SpotQuiz.quizViews(protocol).size)
        assertTrue(SpotQuiz.quizCases(protocol).size >= SpotQuiz.OPTIONS)
    }

    @Test
    fun spotQuizAvoidsConsecutiveRepeats() {
        val r = Random(123)
        var prevKey: String? = null
        repeat(60) {
            val q = SpotQuiz.question(protocol, SpotQuizMode.VIEWS, r, previousKey = prevKey)!!
            assertNotEquals(prevKey, q.key)
            prevKey = q.key
        }
    }
}
