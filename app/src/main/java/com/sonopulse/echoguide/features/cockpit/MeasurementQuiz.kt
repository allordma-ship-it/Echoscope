package com.sonopulse.echoguide.features.cockpit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sonopulse.echoguide.R
import com.sonopulse.echoguide.core.data.CaliperOverlay
import com.sonopulse.echoguide.core.ui.EchoCaution
import com.sonopulse.echoguide.core.ui.EchoCritical
import com.sonopulse.echoguide.core.ui.EchoMuted
import com.sonopulse.echoguide.core.ui.EchoNormal
import com.sonopulse.echoguide.core.ui.EchoPrimary
import com.sonopulse.echoguide.core.ui.EchoPrimaryFill
import com.sonopulse.echoguide.core.ui.EchoSurface
import com.sonopulse.echoguide.core.ui.EchoText
import com.sonopulse.echoguide.core.ui.ltr
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------------------------
// "Test your measurement": place the caliper yourself, then compare with the reference
// ---------------------------------------------------------------------------------------------

enum class QuizGrade { EXCELLENT, GOOD, RETRY }

/**
 * Result of one quiz caliper. [lengthDeviationPercent] is signed (+ = too long);
 * [endpointOffsetPercent] is the mean distance of the two ends from the reference ends, in % of
 * the reference length (the ends may be placed in either order).
 */
data class CaliperScore(
    val lengthDeviationPercent: Double,
    val endpointOffsetPercent: Double,
    val grade: QuizGrade
) {
    /** 100 % for an exact length, minus the absolute length deviation. */
    val accuracyPercent: Int get() = (100 - abs(lengthDeviationPercent)).coerceIn(0.0, 100.0).roundToInt()
}

object MeasurementQuiz {
    /**
     * Compares a placed caliper with the reference, both `[x1, y1, x2, y2]` normalised to the
     * video frame; [aspect] (width / height) turns them into true proportions first.
     * Excellent: length within ±5 % and ends within 10 % of the length; good: ±10 % / 20 %.
     */
    fun score(reference: List<Float>, attempt: List<Float>, aspect: Float): CaliperScore {
        fun x(c: List<Float>, i: Int) = c[2 * i] * aspect.toDouble()
        fun y(c: List<Float>, i: Int) = c[2 * i + 1].toDouble()
        fun dist(a: List<Float>, i: Int, b: List<Float>, j: Int) = hypot(x(a, i) - x(b, j), y(a, i) - y(b, j))
        val refLength = dist(reference, 0, reference, 1).coerceAtLeast(1e-6)
        val length = dist(attempt, 0, attempt, 1)
        val sameOrder = (dist(attempt, 0, reference, 0) + dist(attempt, 1, reference, 1)) / 2
        val swapped = (dist(attempt, 0, reference, 1) + dist(attempt, 1, reference, 0)) / 2
        val deviation = (length - refLength) / refLength * 100
        val offset = min(sameOrder, swapped) / refLength * 100
        val grade = when {
            abs(deviation) <= 5 && offset <= 10 -> QuizGrade.EXCELLENT
            abs(deviation) <= 10 && offset <= 20 -> QuizGrade.GOOD
            else -> QuizGrade.RETRY
        }
        return CaliperScore(deviation, offset, grade)
    }

    /** Neutral start line for quiz caliper [index] of [count]: short, horizontal, near the centre. */
    fun startPosition(index: Int, count: Int): List<Float> {
        val y = 0.5f + (index - (count - 1) / 2f) * 0.12f
        return listOf(0.42f, y, 0.58f, y)
    }

    /** Indices of the step's calipers that take part in the quiz (lines with a video position). */
    fun quizIndices(overlays: List<CaliperOverlay>): List<Int> =
        overlays.indices.filter { overlays[it].type == CaliperOverlay.LINE && isNormalizedBox(overlays[it].video) }
}

@Composable
private fun gradeColor(grade: QuizGrade): Color = when (grade) {
    QuizGrade.EXCELLENT -> EchoNormal
    QuizGrade.GOOD -> EchoCaution
    QuizGrade.RETRY -> EchoCritical
}

private fun signed(value: Double): String = (if (value > 0) "+" else "") + String.format(Locale.US, "%.0f", value)

/**
 * Bottom panel of the quiz: instruction and "Check" before, the score of every caliper and
 * "Try again" after checking; "End test" leaves the quiz.
 */
@Composable
internal fun MeasurementQuizPanel(
    overlays: List<CaliperOverlay>,
    scores: Map<Int, CaliperScore>?,
    onCheck: () -> Unit,
    onRetry: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(EchoSurface, RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(stringResource(R.string.quiz_measure_title), color = EchoPrimary, style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold)
        if (scores == null) {
            Text(stringResource(R.string.quiz_measure_instruction), color = EchoText, style = MaterialTheme.typography.bodySmall)
        } else {
            scores.forEach { (index, score) ->
                val color = gradeColor(score.grade)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(color.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
                        .border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(ltr(overlays[index].label), color = EchoText, style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold)
                        Text(
                            stringResource(R.string.quiz_measure_detail,
                                ltr(signed(score.lengthDeviationPercent) + " %"),
                                ltr(String.format(Locale.US, "%.0f", score.endpointOffsetPercent) + " %")),
                            color = EchoMuted, style = MaterialTheme.typography.labelSmall
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(ltr("${score.accuracyPercent} %"), color = color, fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            stringResource(when (score.grade) {
                                QuizGrade.EXCELLENT -> R.string.quiz_grade_excellent
                                QuizGrade.GOOD -> R.string.quiz_grade_good
                                QuizGrade.RETRY -> R.string.quiz_grade_retry
                            }),
                            color = color, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            Text(stringResource(R.string.quiz_measure_reference_shown), color = EchoMuted, style = MaterialTheme.typography.labelSmall)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (scores == null) {
                Button(onClick = onCheck, colors = ButtonDefaults.buttonColors(containerColor = EchoPrimaryFill)) {
                    Text(stringResource(R.string.quiz_check), color = Color.White)
                }
            } else {
                Button(onClick = onRetry, colors = ButtonDefaults.buttonColors(containerColor = EchoPrimaryFill)) {
                    Text(stringResource(R.string.quiz_try_again), color = Color.White)
                }
            }
            OutlinedButton(onClick = onExit) { Text(stringResource(R.string.quiz_end)) }
        }
    }
}
