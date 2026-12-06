package com.sonopulse.echoguide.features.cockpit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.decode.SvgDecoder
import coil.request.ImageRequest
import com.sonopulse.echoguide.R
import com.sonopulse.echoguide.core.data.AppLanguage
import com.sonopulse.echoguide.core.data.CaliperOverlay
import com.sonopulse.echoguide.core.data.ColorLoop
import com.sonopulse.echoguide.core.data.EchoView
import com.sonopulse.echoguide.core.data.GuideStep
import com.sonopulse.echoguide.core.data.SchemaLabel
import com.sonopulse.echoguide.core.data.StepPhase
import com.sonopulse.echoguide.core.media.EchoImages
import com.sonopulse.echoguide.core.media.LoopBox
import com.sonopulse.echoguide.core.media.LoopState
import com.sonopulse.echoguide.core.media.MediaRegistry
import com.sonopulse.echoguide.core.ui.EchoCritical
import com.sonopulse.echoguide.core.ui.EchoCriticalFill
import com.sonopulse.echoguide.core.ui.EchoMuted
import com.sonopulse.echoguide.core.ui.EchoOnAccent
import com.sonopulse.echoguide.core.ui.EchoOutline
import com.sonopulse.echoguide.core.ui.EchoPalette
import com.sonopulse.echoguide.core.ui.EchoPrimaryFill
import com.sonopulse.echoguide.core.ui.EchoText
import com.sonopulse.echoguide.core.ui.FullScreenDialog
import com.sonopulse.echoguide.core.ui.SVG_HEIGHT
import com.sonopulse.echoguide.core.ui.SVG_WIDTH
import com.sonopulse.echoguide.core.ui.echoColors
import com.sonopulse.echoguide.core.ui.ltr
import com.sonopulse.echoguide.features.valves.NyquistBar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.launch

/** True when the step's calipers belong on the current video frame (frozen phase or a live Doppler/colour step). */
private fun videoCaliperVisible(step: GuideStep?, loop: LoopState, caliperOn: Boolean): Boolean =
    caliperOn && loop.ready && step != null && step.overlays.any { it.video != null } &&
        (step.requiredPhase == StepPhase.LIVE || loop.frozenPhase != null)

/** Drag-to-practice is offered on a frozen frame for steps with caliper lines. */
private fun practiceActive(step: GuideStep?, loop: LoopState, caliperOn: Boolean): Boolean =
    caliperOn && loop.ready && loop.frozenPhase != null && loop.videoAspect > 0f &&
        step != null && step.overlays.any { it.type == CaliperOverlay.LINE && it.video != null }

/** Colour loop a step asks for: its colour box ("Color · MV") names the valve; -1 = the 2D loop. */
internal fun colorIndexForStep(step: GuideStep?, colorLoops: List<ColorLoop>): Int {
    val area = step?.overlays?.firstOrNull { it.type == CaliperOverlay.AREA } ?: return -1
    return colorLoops.indexOfFirst { it.valve.isNotEmpty() && area.label.contains(it.valve) }
}

@Composable
internal fun SplitStage(
    view: EchoView,
    player: ExoPlayer,
    loop: LoopState,
    step: GuideStep?,
    caliperOn: Boolean,
    onToggleCaliper: () -> Unit,
    practice: SnapshotStateMap<String, List<Float>>,
    practicePrefix: String,
    onResetPractice: (() -> Unit)?,
    colorLoop: ColorLoop?,
    onCycleColor: (() -> Unit)?,
    videoAsset: String,
    diagramMode: DiagramMode,
    modes: List<DiagramMode>,
    onSelectMode: (DiagramMode) -> Unit,
    diagramPage: Int,
    onSelectPage: (Int) -> Unit,
    videoAttached: Boolean,
    onOpenVideo: () -> Unit,
    onOpenDiagram: () -> Unit,
    language: AppLanguage,
    modifier: Modifier = Modifier
) {
    // 2D calipers belong to the 2D loop: hidden while a colour loop plays.
    val overlays = if (colorLoop == null) step?.overlays.orEmpty() else emptyList()
    val practising = videoAttached && practiceActive(step, loop, caliperOn)
    // Imaging stays left-to-right in Arabic too: cine left, diagram right, probe sectors and
    // calipers never mirrored (anatomical orientation of the screen is fixed).
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(modifier),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        StageCard(
            modifier = Modifier.weight(0.52f),
            onClick = onOpenVideo,
            controls = {
                if (practising) {
                    CaliperPracticeLayer(
                        overlays = overlays,
                        practice = practice,
                        keyPrefix = practicePrefix,
                        videoAspect = loop.videoAspect,
                        captureFrame = loop::captureFrame,
                        modifier = Modifier.fillMaxSize(),
                        onTap = onOpenVideo
                    )
                }
                if (overlays.isNotEmpty() || onCycleColor != null) {
                    Row(
                        modifier = Modifier.align(Alignment.TopEnd).padding(5.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (onCycleColor != null) ColorToggleChip(colorLoop, onCycleColor)
                        if (onResetPractice != null && overlays.isNotEmpty()) CaliperResetChip(onResetPractice)
                        if (overlays.isNotEmpty()) CaliperToggle(caliperOn, onToggleCaliper)
                    }
                }
            }
        ) {
            LoopBox(player, loop, videoAsset, attached = videoAttached, modifier = Modifier.fillMaxSize())
            colorLoop?.let { NyquistBar(it.nyquistCmS, Modifier.align(Alignment.CenterStart).padding(start = 3.dp).width(36.dp).height(96.dp)) }
            if (!practising && videoAttached && videoCaliperVisible(step, loop, caliperOn) && loop.videoAspect > 0f) {
                CaliperCanvas(overlays, { it.video }, loop.videoAspect, Modifier.fillMaxSize())
            }
            SourceBadge(
                simulated = colorLoop == null && view.videoSource.isSimulated,
                code = viewCode(view.id) + if (colorLoop != null) " · Color" else "",
                // bottom-left, so the colour / caliper chips at the top never collide with it
                modifier = Modifier.align(Alignment.BottomStart).padding(5.dp)
            )
            loop.frozenPhase?.let { FrozenBadge(it, Modifier.align(Alignment.BottomStart).padding(start = 5.dp, bottom = 26.dp)) }
        }
        // End-systole (ES step, or the loop frozen on ES): the schema contracts with the real heart.
        val systolic = step?.requiredPhase == StepPhase.ES || loop.frozenPhase == StepPhase.ES
        val source = diagramSource(view, diagramMode, step, caliperOn, language, diagramPage, MaterialTheme.echoColors.isDark, systolic)
        val showsSystole = systolic && diagramMode == DiagramMode.SCHEMA && view.schemaGallery.getOrNull(diagramPage)?.systolicAsset != null
        val pageTotal = pageCount(view, diagramMode)
        StageCard(
            modifier = Modifier.weight(0.48f),
            onClick = onOpenDiagram,
            background = source.background,
            controls = {
                if (modes.size > 1) {
                    DiagramModePills(diagramMode, modes, onSelectMode, Modifier.align(Alignment.TopCenter).padding(top = 4.dp))
                }
                if (pageTotal > 1) {
                    PageStepper(diagramPage, pageTotal, onSelectPage, Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp))
                }
                if (showsSystole) {
                    // compact "ES" chip under the mode pills: the schema shows the contracted ventricle
                    Text(
                        "ES",
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 6.dp, top = PillsHeight + 8.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(EchoCriticalFill)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }

            }
        ) {
            DiagramThumb(
                assetPath = source.asset,
                aspectRatio = source.aspect,
                caliper = source.svgCaliper,
                contentDescription = view.title.get(language),
                overlays = source.overlays,
                overlayCoords = source.coords,
                labels = source.labels,
                topInset = if (modes.size > 1) PillsHeight else 0.dp,
                fallback = probeFallback(source, view, language)
            )
        }
    }
    }
}

@Composable
private fun StageCard(
    modifier: Modifier,
    onClick: () -> Unit,
    background: Color = Color.Black,
    controls: @Composable BoxScope.() -> Unit = {},
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .border(1.dp, EchoOutline, RoundedCornerShape(12.dp))
    ) {
        content()
        // Transparent tap layer above the (Android) video view so the whole card opens the overlay.
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable(onClick = onClick)
        )
        Icon(
            Icons.Filled.OpenInFull,
            contentDescription = stringResource(R.string.cockpit_enlarge),
            tint = Color.White.copy(alpha = 0.85f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(5.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f))
                .padding(4.dp)
        )
        // Interactive controls sit above the tap layer.
        controls()
    }
}

/** "A5C · LIVE" (real loop, green pulse dot) or "SIM" badge on the cine card. */
@Composable
private fun SourceBadge(simulated: Boolean, code: String, modifier: Modifier = Modifier) {
    val color = if (simulated) EchoPalette.Amber else EchoPalette.EcgTrace
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color.Black.copy(alpha = 0.66f))
            .border(1.dp, color.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
            .padding(horizontal = 5.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!simulated) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text = ltr(if (simulated) stringResource(R.string.badge_simulated) else "$code · ${stringResource(R.string.badge_live)}"),
            color = color,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

/**
 * Non-interactive diagram preview fitted into its card, with an optional caliper on SVG diagrams
 * ([caliper], SVG units) or a normalised measurement [overlay] on the atlas illustration.
 */
@Composable
internal fun DiagramThumb(
    assetPath: String,
    aspectRatio: Float,
    caliper: List<Float>?,
    contentDescription: String,
    overlays: List<CaliperOverlay> = emptyList(),
    overlayCoords: (CaliperOverlay) -> List<Float>? = { it.diagram },
    /** Space kept free above the image (e.g. for the mode pills). */
    topInset: Dp = 0.dp,
    /** Shown instead of a blank box when the asset is missing or cannot be decoded. */
    fallback: (@Composable () -> Unit)? = null,
    labels: List<SchemaLabel> = emptyList()
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { EchoImages.loader(context) }
    val isSvg = assetPath.endsWith(".svg", ignoreCase = true)
    Box(
        modifier = Modifier.fillMaxSize().padding(start = 4.dp, end = 4.dp, bottom = 4.dp, top = 4.dp + topInset),
        contentAlignment = Alignment.Center
    ) {
        Box(modifier = Modifier.aspectRatio(aspectRatio, matchHeightConstraintsFirst = true)) {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(MediaRegistry.assetUri(assetPath))
                    .apply { if (isSvg) decoderFactory(SvgDecoder.Factory()) }
                    .build(),
                imageLoader = imageLoader,
                contentDescription = contentDescription,
                contentScale = ContentScale.FillBounds,
                error = { fallback?.invoke() },
                modifier = Modifier.fillMaxSize()
            )
            SchemaLabelLayer(labels, Modifier.fillMaxSize(), compact = true)
            if (overlays.isNotEmpty()) {
                CaliperCanvas(overlays, overlayCoords, aspect = 0f, modifier = Modifier.fillMaxSize(),
                    avoid = labels.filter { it.kind == "left" || it.kind == "right" })
            }
            if (isSvg && caliper != null && caliper.size == 4) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val sx = size.width / SVG_WIDTH
                    val sy = size.height / SVG_HEIGHT
                    val a = Offset(caliper[0] * sx, caliper[1] * sy)
                    val b = Offset(caliper[2] * sx, caliper[3] * sy)
                    drawLine(CaliperRed, a, b, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                    val dx = b.x - a.x
                    val dy = b.y - a.y
                    val len = sqrt(dx * dx + dy * dy)
                    if (len > 0f) {
                        val t = 4.dp.toPx()
                        val px = -dy / len * t
                        val py = dx / len * t
                        listOf(a, b).forEach { p ->
                            drawLine(CaliperRed, Offset(p.x - px, p.y - py), Offset(p.x + px, p.y + py), strokeWidth = 2.dp.toPx())
                        }
                    }
                }
            }
        }
    }
}

private val CaliperRed = EchoPalette.Gate

// ---------------------------------------------------------------------------------------------
// Full-screen overlays
// ---------------------------------------------------------------------------------------------

/** Pinch-to-zoom container: two fingers zoom, one finger pans while zoomed, double-tap toggles 2.5×. */
@Composable
private fun ZoomBox(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    fun clamp(raw: Offset, s: Float): Offset {
        val mx = size.width * (s - 1f) / 2f
        val my = size.height * (s - 1f) / 2f
        return Offset(raw.x.coerceIn(-mx, mx), raw.y.coerceIn(-my, my))
    }
    Box(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { size = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        // A caliper end being dragged inside the content owns the gesture.
                        if (event.changes.any { it.isConsumed }) continue
                        if (event.changes.count { it.pressed } >= 2 || scale > 1f) {
                            val s = (scale * event.calculateZoom()).coerceIn(1f, 5f)
                            offset = clamp(offset + event.calculatePan(), s)
                            scale = s
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { tap ->
                    if (scale > 1f) {
                        scale = 1f; offset = Offset.Zero
                    } else {
                        scale = 2.5f
                        offset = clamp((Offset(size.width / 2f, size.height / 2f) - tap) * 1.5f, 2.5f)
                    }
                })
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale; scaleY = scale
                    translationX = offset.x; translationY = offset.y
                },
            content = content
        )
    }
}

@Composable
internal fun VideoOverlay(
    player: ExoPlayer,
    loop: LoopState,
    assetPath: String,
    step: GuideStep?,
    caliperOn: Boolean,
    onToggleCaliper: () -> Unit,
    practice: SnapshotStateMap<String, List<Float>>,
    practicePrefix: String,
    onResetPractice: (() -> Unit)?,
    credit: String,
    onDismiss: () -> Unit
) {
    val overlays = step?.overlays.orEmpty()
    val practising = practiceActive(step, loop, caliperOn)
    // "Test your measurement": the step's caliper lines start at a neutral position, the reference
    // stays hidden until "Check", then each caliper is scored against it.
    val quizIndices = remember(overlays) { MeasurementQuiz.quizIndices(overlays) }
    var quizOn by remember(practicePrefix) { mutableStateOf(false) }
    var quizScores by remember(practicePrefix) { mutableStateOf<Map<Int, CaliperScore>?>(null) }
    val startQuiz: () -> Unit = {
        quizIndices.forEachIndexed { n, i ->
            practice[practiceKey(practicePrefix, i)] = MeasurementQuiz.startPosition(n, quizIndices.size)
        }
        quizScores = null
        quizOn = true
    }
    val endQuiz: () -> Unit = {
        quizIndices.forEach { practice.remove(practiceKey(practicePrefix, it)) }
        quizScores = null
        quizOn = false
    }
    FullScreenDialog(onDismiss) {
        OverlayStatusRow(
            loop.frozenPhase, overlays.isNotEmpty(), caliperOn, onToggleCaliper,
            onResetPractice = if (quizOn) null else onResetPractice,
            onStartQuiz = if (practising && !quizOn && quizIndices.isNotEmpty()) startQuiz else null
        )
        ZoomBox(modifier = Modifier.weight(1f).fillMaxWidth()) {
            LoopBox(player, loop, assetPath, attached = true, modifier = Modifier.fillMaxSize(), compactFallback = false)
            if (practising) {
                CaliperPracticeLayer(
                    overlays = overlays,
                    practice = practice,
                    keyPrefix = practicePrefix,
                    videoAspect = loop.videoAspect,
                    captureFrame = loop::captureFrame,
                    modifier = Modifier.fillMaxSize(),
                    showReference = !quizOn || quizScores != null
                )
            } else if (!quizOn && videoCaliperVisible(step, loop, caliperOn) && loop.videoAspect > 0f) {
                CaliperCanvas(overlays, { it.video }, loop.videoAspect, Modifier.fillMaxSize())
            }
        }
        if (quizOn) {
            MeasurementQuizPanel(
                overlays = overlays,
                scores = quizScores,
                onCheck = {
                    quizScores = quizIndices.mapNotNull { i ->
                        val reference = overlays[i].video ?: return@mapNotNull null
                        i to MeasurementQuiz.score(reference, practice[practiceKey(practicePrefix, i)] ?: reference, loop.videoAspect)
                    }.toMap()
                },
                onRetry = startQuiz,
                onExit = endQuiz
            )
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedIconButton(onClick = { loop.stepFrame(forward = false) }, enabled = loop.ready) {
                        Icon(Icons.Filled.SkipPrevious, contentDescription = stringResource(R.string.player_step_back))
                    }
                    FilledIconButton(onClick = { loop.togglePlay() }, enabled = loop.ready) {
                        Icon(
                            if (loop.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = stringResource(if (loop.isPlaying) R.string.player_pause else R.string.player_play)
                        )
                    }
                    OutlinedIconButton(onClick = { loop.stepFrame(forward = true) }, enabled = loop.ready) {
                        Icon(Icons.Filled.SkipNext, contentDescription = stringResource(R.string.player_step_forward))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(0.25f, 0.5f, 1.0f).forEach { option ->
                        FilterChip(
                            selected = loop.speed == option,
                            enabled = loop.ready,
                            onClick = { loop.setPlaybackSpeed(option) },
                            label = { Text("${option}x", fontSize = 12.sp) }
                        )
                    }
                }
            }
        }
        Text(credit, style = MaterialTheme.typography.labelSmall, color = EchoMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(stringResource(R.string.zoom_hint), style = MaterialTheme.typography.labelSmall, color = EchoMuted)
    }
}

/** "2D | Farbe MV" chip: cycles the view's 2D loop and its colour Doppler loops. */
@Composable
private fun ColorToggleChip(colorLoop: ColorLoop?, onCycle: () -> Unit) {
    val active = colorLoop != null
    Text(
        text = if (colorLoop != null) "${stringResource(R.string.color_toggle)} ${colorLoop.valve}" else stringResource(R.string.color_toggle),
        color = if (active) EchoOnAccent else EchoText,
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(11.dp))
            .background(if (active) EchoCriticalFill else Color.Black.copy(alpha = 0.6f))
            .border(1.dp, EchoCritical.copy(alpha = 0.8f), RoundedCornerShape(11.dp))
            .clickable(onClick = onCycle)
            .padding(horizontal = 7.dp, vertical = 3.dp)
    )
}

/** Starts "Test your measurement" on the frozen frame. */
@Composable
private fun QuizStartChip(onClick: () -> Unit) {
    Text(
        "✎ " + stringResource(R.string.quiz_measure_start),
        color = EchoOnAccent,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(11.dp))
            .background(EchoPrimaryFill)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp)
    )
}

/** Frozen-phase badge and Caliper ON/OFF toggle above a full-screen overlay. */
@Composable
internal fun OverlayStatusRow(
    frozenPhase: String?,
    hasCaliper: Boolean,
    caliperOn: Boolean,
    onToggleCaliper: () -> Unit,
    onResetPractice: (() -> Unit)? = null,
    onStartQuiz: (() -> Unit)? = null
) {
    if (frozenPhase == null && !hasCaliper) return
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        frozenPhase?.let { FrozenBadge(it) }
        Spacer(Modifier.weight(1f))
        if (onStartQuiz != null) QuizStartChip(onStartQuiz)
        if (onResetPractice != null) CaliperResetChip(onResetPractice)
        if (hasCaliper) CaliperToggle(caliperOn, onToggleCaliper)
    }
}
