package com.sonopulse.echoguide.features.quiz

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.sonopulse.echoguide.R
import com.sonopulse.echoguide.core.data.AppLanguage
import com.sonopulse.echoguide.core.data.EchoProtocol
import com.sonopulse.echoguide.core.data.EchoView
import com.sonopulse.echoguide.core.data.PathologyCase
import com.sonopulse.echoguide.core.media.EchoImages
import com.sonopulse.echoguide.core.media.LoopBox
import com.sonopulse.echoguide.core.media.MediaRegistry
import com.sonopulse.echoguide.core.media.rememberEchoPlayer
import com.sonopulse.echoguide.core.media.rememberLoopState
import com.sonopulse.echoguide.core.ui.EchoCritical
import com.sonopulse.echoguide.core.ui.EchoMuted
import com.sonopulse.echoguide.core.ui.EchoNormal
import com.sonopulse.echoguide.core.ui.EchoPrimary
import com.sonopulse.echoguide.core.ui.EchoPrimaryFill
import com.sonopulse.echoguide.core.ui.EchoSky
import com.sonopulse.echoguide.core.ui.EchoText
import com.sonopulse.echoguide.core.ui.ltr
import kotlin.random.Random

// ---------------------------------------------------------------------------------------------
// Spot quiz: name the standard view or the pathology shown in a real loop / image
// ---------------------------------------------------------------------------------------------

enum class SpotQuizMode(val labelRes: Int) {
    VIEWS(R.string.quiz_spot_mode_views),
    PATHOLOGY(R.string.quiz_spot_mode_pathology),
    MIXED(R.string.quiz_spot_mode_mixed)
}

enum class SpotQuizKind { VIEW, PATHOLOGY }

/** One question: the media to show, the correct id and the shuffled answer ids (answer included). */
data class SpotQuestion(
    val kind: SpotQuizKind,
    val asset: String,
    val isLoop: Boolean,
    val aspect: Float,
    val answerId: String,
    val optionIds: List<String>
) {
    val key: String get() = "${kind.name}:$answerId"
}

object SpotQuiz {
    const val OPTIONS = 4

    /** Views with a real (not simulated) 2D loop. */
    fun quizViews(protocol: EchoProtocol): List<EchoView> = protocol.allViews.filter { !it.videoSource.isSimulated }

    /** Pathology cases with at least one bundled loop or image. */
    fun quizCases(protocol: EchoProtocol): List<PathologyCase> = protocol.pathology.filter { it.media.isNotEmpty() }

    /**
     * A new question; null when the protocol has too few items for [OPTIONS] distinct answers.
     * When [previousKey] is supplied and more than one candidate exists, avoids repeating the same
     * item twice in a row.
     */
    fun question(
        protocol: EchoProtocol,
        mode: SpotQuizMode,
        random: Random,
        previousKey: String? = null
    ): SpotQuestion? {
        val views = quizViews(protocol)
        val cases = quizCases(protocol)
        val kinds = buildList {
            if (mode != SpotQuizMode.PATHOLOGY && views.size >= OPTIONS) add(SpotQuizKind.VIEW)
            if (mode != SpotQuizMode.VIEWS && cases.size >= OPTIONS) add(SpotQuizKind.PATHOLOGY)
        }
        if (kinds.isEmpty()) return null
        return when (kinds.random(random)) {
            SpotQuizKind.VIEW -> {
                val pool = views.filter { "${SpotQuizKind.VIEW.name}:${it.id}" != previousKey }.ifEmpty { views }
                val view = pool.random(random)
                val options = (views.filter { it.id != view.id }.shuffled(random).take(OPTIONS - 1) + view).shuffled(random)
                SpotQuestion(SpotQuizKind.VIEW, view.videoAsset, true, 4f / 3f, view.id, options.map { it.id })
            }
            SpotQuizKind.PATHOLOGY -> {
                val pool = cases.filter { "${SpotQuizKind.PATHOLOGY.name}:${it.id}" != previousKey }.ifEmpty { cases }
                val case = pool.random(random)
                // Prefer the case's own pathology loops: the first media can be a generic colour loop.
                val media = case.media.filter { it.asset.startsWith("pathology/") }.ifEmpty { case.media }.random(random).displayed()
                val options = (cases.filter { it.id != case.id }.shuffled(random).take(OPTIONS - 1) + case).shuffled(random)
                SpotQuestion(SpotQuizKind.PATHOLOGY, media.asset, media.isLoop, media.aspect, case.id, options.map { it.id })
            }
        }
    }
}

@Composable
fun SpotQuizScreen(protocol: EchoProtocol, language: AppLanguage, modifier: Modifier = Modifier) {
    var modeName by rememberSaveable { mutableStateOf(SpotQuizMode.MIXED.name) }
    val mode = SpotQuizMode.valueOf(modeName)
    var seed by rememberSaveable { mutableLongStateOf(Random.nextLong()) }
    var number by rememberSaveable { mutableIntStateOf(0) }
    var previousKey by rememberSaveable { mutableStateOf<String?>(null) }
    var answered by rememberSaveable { mutableIntStateOf(0) }
    var correct by rememberSaveable { mutableIntStateOf(0) }
    val question = remember(protocol, mode, seed, number, previousKey) {
        SpotQuiz.question(protocol, mode, Random(seed + number), previousKey)
    }
    var chosen by rememberSaveable(mode, seed, number) { mutableStateOf<String?>(null) }

    fun title(kind: SpotQuizKind, id: String): String = when (kind) {
        SpotQuizKind.VIEW -> protocol.allViews.firstOrNull { it.id == id }?.title?.get(language)
        SpotQuizKind.PATHOLOGY -> protocol.pathology.firstOrNull { it.id == id }?.title?.get(language)
    }.orEmpty()

    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.quiz_spot_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                color = EchoText, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.quiz_spot_score, ltr("$correct"), ltr("$answered")), color = EchoPrimary,
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (answered > 0) {
                IconButton(onClick = {
                    answered = 0
                    correct = 0
                    previousKey = null
                    number = 0
                    seed = Random.nextLong()
                }) {
                    Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.quiz_spot_reset), tint = EchoMuted)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SpotQuizMode.entries.forEach { m ->
                FilterChip(selected = m == mode, onClick = {
                    if (m != mode) {
                        modeName = m.name
                        answered = 0
                        correct = 0
                        previousKey = null
                        number = 0
                        seed = Random.nextLong()
                    }
                }, label = { Text(stringResource(m.labelRes)) })
            }
        }
        if (question == null) {
            Text(stringResource(R.string.guided_empty), color = EchoMuted)
            return@Column
        }
        Text(
            stringResource(if (question.kind == SpotQuizKind.VIEW) R.string.quiz_spot_question_view else R.string.quiz_spot_question_pathology),
            color = EchoSky, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold
        )
        SpotMedia(question)
        question.optionIds.forEach { id ->
            val isAnswer = id == question.answerId
            val color = when {
                chosen == null -> EchoSky
                isAnswer -> EchoNormal
                id == chosen -> EchoCritical
                else -> EchoMuted
            }
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (chosen != null && (isAnswer || id == chosen)) color.copy(alpha = 0.14f) else Color.Transparent)
                    .border(1.dp, color.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                    .clickable(enabled = chosen == null, role = Role.Button) {
                        chosen = id
                        answered++
                        if (isAnswer) correct++
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    title(question.kind, id),
                    color = if (chosen != null && (isAnswer || id == chosen)) color else EchoText,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        chosen?.let { pick ->
            val right = pick == question.answerId
            Text(
                if (right) stringResource(R.string.quiz_spot_correct)
                else stringResource(R.string.quiz_spot_wrong, title(question.kind, question.answerId)),
                color = if (right) EchoNormal else EchoCritical,
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold
            )
            val explanation = when (question.kind) {
                SpotQuizKind.VIEW -> protocol.allViews.firstOrNull { it.id == question.answerId }?.probePosition
                SpotQuizKind.PATHOLOGY -> protocol.pathology.firstOrNull { it.id == question.answerId }?.findings
            }
            explanation?.let { Text(it.get(language), color = EchoText, style = MaterialTheme.typography.bodySmall) }
            Button(
                onClick = {
                    previousKey = question.key
                    number++
                },
                colors = ButtonDefaults.buttonColors(containerColor = EchoPrimaryFill)
            ) {
                Text(stringResource(R.string.quiz_spot_next), color = Color.White)
            }
        }
    }
}

/** The question's loop (on this screen's single player) or still image; imaging stays left-to-right. */
@Composable
private fun SpotMedia(question: SpotQuestion) {
    val context = LocalContext.current
    val player = rememberEchoPlayer(suspended = !question.isLoop)
    val aspect = question.aspect.coerceIn(0.8f, 2.0f)
    val maxMediaWidth = minOf(520f, androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.48f * aspect).coerceAtLeast(220f).dp
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .widthIn(max = maxMediaWidth)
                    .fillMaxWidth()
                    .aspectRatio(aspect)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black)
            ) {
                if (question.isLoop) {
                    val loop = rememberLoopState(player, question.asset)
                    LoopBox(player, loop, question.asset, attached = true, modifier = Modifier.matchParentSize())
                } else {
                    AsyncImage(
                        model = ImageRequest.Builder(context).data(MediaRegistry.assetUri(question.asset)).build(),
                        contentDescription = stringResource(R.string.quiz_spot_question_pathology),
                        imageLoader = remember(context) { EchoImages.loader(context) },
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.matchParentSize()
                    )
                }
            }
        }
    }
}
