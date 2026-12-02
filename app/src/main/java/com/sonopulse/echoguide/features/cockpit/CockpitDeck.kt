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
import com.sonopulse.echoguide.core.data.EchoProtocol
import com.sonopulse.echoguide.core.data.EchoView
import com.sonopulse.echoguide.core.data.ORIENTATION_ASPECT
import com.sonopulse.echoguide.core.data.localizedOrientationAsset
import com.sonopulse.echoguide.core.ui.EchoBackground
import com.sonopulse.echoguide.core.ui.EchoCaution
import com.sonopulse.echoguide.core.ui.EchoCritical
import com.sonopulse.echoguide.core.ui.EchoMuted
import com.sonopulse.echoguide.core.ui.EchoNormal
import com.sonopulse.echoguide.core.ui.EchoOutline
import com.sonopulse.echoguide.core.ui.EchoPalette
import com.sonopulse.echoguide.core.ui.EchoPrimary
import com.sonopulse.echoguide.core.ui.EchoSky
import com.sonopulse.echoguide.core.ui.EchoSurface
import com.sonopulse.echoguide.core.ui.EchoSurfaceHigh
import com.sonopulse.echoguide.core.ui.EchoText
import com.sonopulse.echoguide.core.ui.ExampleDialog
import com.sonopulse.echoguide.core.ui.FullScreenDialog
import com.sonopulse.echoguide.features.calculators.CalculatorBody
import com.sonopulse.echoguide.features.calculators.calculatorForStep
import com.sonopulse.echoguide.features.pathology.PathologyGallery
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.launch

@Composable
internal fun DeckTabBar(selected: DeckTab, onSelect: (DeckTab) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(EchoSurface)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        DeckTab.entries.forEach { tab ->
            val active = tab == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (active) EchoPrimary.copy(alpha = 0.18f) else Color.Transparent)
                    .clickable { onSelect(tab) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(tab.labelRes),
                    color = if (active) EchoPrimary else EchoMuted,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun DeckCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(14.dp))
            .background(EchoSurface)
            .border(1.dp, EchoOutline, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content
    )
}

/** Tab 1: the active step with its normal-range badge and inline step navigation. */
@Composable
internal fun StepCard(
    protocol: EchoProtocol,
    view: EchoView,
    nav: StepNavigator,
    language: AppLanguage,
    onOpenReference: () -> Unit,
    onDialogOpenChanged: (Boolean) -> Unit = {}
) {
    var noteOpen by remember { mutableStateOf(false) }
    var exampleOpen by remember { mutableStateOf(false) }
    var calculatorOpen by remember { mutableStateOf(false) }
    var pathologyOpen by remember { mutableStateOf(false) }
    // Reports a full-screen dialog over the cockpit so its loop pauses; cleared when the card leaves.
    val dialogOpen = pathologyOpen || calculatorOpen || exampleOpen
    val reportDialog by rememberUpdatedState(onDialogOpenChanged)
    LaunchedEffect(dialogOpen) { reportDialog(dialogOpen) }
    DisposableEffect(Unit) { onDispose { reportDialog(false) } }
    val step = nav.step
    val calculator = calculatorForStep(step)
    val cases = protocol.pathologyFor(view.id)
    DeckCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = step?.title?.get(language) ?: view.title.get(language),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = EchoPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (step != null && step.examples.isNotEmpty()) {
                SmallPill(stringResource(R.string.step_example), EchoCaution) { exampleOpen = true }
                Spacer(Modifier.width(6.dp))
            }
            if (step?.note != null) {
                SmallPill(stringResource(R.string.guided_note), EchoCaution) { noteOpen = true }
                Spacer(Modifier.width(6.dp))
            }
            SmallPill(stringResource(R.string.cockpit_reference), EchoSky, onClick = onOpenReference)
        }
        // Linked tools: the step's calculator and real pathology cases of this view.
        if (calculator != null || cases.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                calculator?.let { c ->
                    SmallPill("∑ " + stringResource(c.labelRes), EchoNormal) { calculatorOpen = true }
                }
                if (cases.isNotEmpty()) {
                    SmallPill(stringResource(R.string.pathology_title) + " (${cases.size})", EchoCritical) { pathologyOpen = true }
                }
            }
        }
        // Long instructions wrap inside the card; the card itself never pushes the page to scroll.
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text(
                text = step?.instruction?.get(language) ?: view.probePosition.get(language),
                style = MaterialTheme.typography.bodyMedium,
                color = EchoText
            )
        }
        step?.normal?.let { normal ->
            Text(
                text = stringResource(R.string.guided_normal, normal.get(language)),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = EchoNormal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(EchoNormal.copy(alpha = 0.14f))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
        StepNavBar(nav)
    }
    if (calculatorOpen && calculator != null) {
        FullScreenDialog(onDismiss = { calculatorOpen = false }) {
            CalculatorBody(calculator, language, Modifier.weight(1f))
        }
    }
    if (pathologyOpen) {
        FullScreenDialog(onDismiss = { pathologyOpen = false }) {
            PathologyGallery(protocol, cases, language, Modifier.weight(1f))
        }
    }
    if (exampleOpen && step != null && step.examples.isNotEmpty()) {
        ExampleDialog(step.examples, step.title.get(language), language) { exampleOpen = false }
    }
    if (noteOpen && step?.note != null) {
        // Resolved here, in the app language (the dialog window has the device configuration).
        val done = stringResource(R.string.guided_done)
        val noteTitle = stringResource(R.string.guided_note_title)
        AlertDialog(
            onDismissRequest = { noteOpen = false },
            confirmButton = { TextButton(onClick = { noteOpen = false }) { Text(done) } },
            title = { Text(noteTitle, color = EchoCaution, fontWeight = FontWeight.Bold) },
            text = { Text(step.note.get(language), color = EchoText) },
            containerColor = EchoSurface
        )
    }
}

@Composable
private fun StepNavBar(nav: StepNavigator) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(EchoBackground),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextButton(onClick = nav.onBack, enabled = nav.canGoBack, modifier = Modifier.weight(1f)) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.guided_previous), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            text = nav.counter,
            color = EchoMuted,
            style = MaterialTheme.typography.labelLarge,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center
        )
        TextButton(onClick = nav.onNext, modifier = Modifier.weight(1f)) {
            Text(
                stringResource(if (nav.isLast) R.string.guided_restart else R.string.guided_next),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun SmallPill(text: String, color: Color, onClick: () -> Unit) {
    Text(
        text = text,
        color = color,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, color.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp)
    )
}

/** Tab 3: probe orientation clock, ED/ES measurement rules and view-specific optimisation tips. */
@Composable
internal fun TimingProbePanel(view: EchoView, language: AppLanguage, onOpenOrientation: () -> Unit) {
    val ed = view.referenceMeasurements.adult.filter { "ED" in it.phases }.map { it.parameter.get(language) }
    val es = view.referenceMeasurements.adult.filter { "ES" in it.phases }.map { it.parameter.get(language) }
    val tips = view.steps.mapNotNull { it.note?.get(language) }
    DeckCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val orientation = view.orientationAsset
            if (orientation != null) {
                // "How the probe sees the heart": torso, transducer, index marker and scan plane.
                Box(
                    modifier = Modifier
                        .width(112.dp)
                        .aspectRatio(ORIENTATION_ASPECT)
                        .clip(RoundedCornerShape(8.dp))
                        .background(SchemaBackground)
                        .border(1.dp, EchoOutline, RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenOrientation)
                ) {
                    DiagramThumb(
                        assetPath = localizedOrientationAsset(orientation, language),
                        aspectRatio = ORIENTATION_ASPECT,
                        caliper = null,
                        contentDescription = stringResource(R.string.diagram_probe)
                    )
                }
            } else {
                NotchClock(hours = view.notchHours, modifier = Modifier.size(58.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.notch_label, view.notchClock),
                    color = EchoCaution,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    view.probePosition.get(language),
                    color = EchoText,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            view.timingNote?.let {
                Text(it.get(language), color = EchoText, style = MaterialTheme.typography.bodySmall)
            }
            if (view.ecg.nominal) {
                Text(stringResource(R.string.ecg_nominal), color = EchoCaution, style = MaterialTheme.typography.labelSmall)
            }
            if (ed.isNotEmpty()) PhaseRule("ED", stringResource(R.string.phase_ed_hint), ed.joinToString(" · "))
            if (es.isNotEmpty()) PhaseRule("ES", stringResource(R.string.phase_es_hint), es.joinToString(" · "))
            if (tips.isNotEmpty()) {
                Text(stringResource(R.string.cockpit_tips), color = EchoSky, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                tips.forEach { tip ->
                    Row {
                        Text("•", color = EchoCaution, modifier = Modifier.width(12.dp))
                        Text(tip, color = EchoText, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun PhaseRule(phase: String, hint: String, items: String) {
    Row(verticalAlignment = Alignment.Top) {
        PhaseChip(phase)
        Column(modifier = Modifier.weight(1f)) {
            Text(hint, color = EchoMuted, style = MaterialTheme.typography.labelSmall)
            Text(items, color = EchoText, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Shared building blocks (also used by the reference dialog)
// ---------------------------------------------------------------------------------------------

/** Clock face showing where the transducer index mark (notch) points. */
@Composable
internal fun NotchClock(hours: List<Double>, modifier: Modifier = Modifier) {
    // Theme colours are read here, in composition; the canvas lambda only draws.
    val face = EchoSurfaceHigh
    val rim = EchoOutline
    val majorTick = EchoMuted
    val index = EchoPrimary
    Canvas(modifier = modifier) {
        val radius = size.minDimension / 2f
        val c = center
        drawCircle(color = face, radius = radius)
        drawCircle(color = rim, radius = radius, style = Stroke(width = 2.dp.toPx()))
        for (h in 0 until 12) {
            val angle = h * PI / 6.0
            val outer = Offset(c.x + radius * 0.92f * sin(angle).toFloat(), c.y - radius * 0.92f * cos(angle).toFloat())
            val inner = Offset(c.x + radius * 0.78f * sin(angle).toFloat(), c.y - radius * 0.78f * cos(angle).toFloat())
            drawLine(
                color = if (h % 3 == 0) majorTick else rim,
                start = inner,
                end = outer,
                strokeWidth = (if (h % 3 == 0) 2.5f else 1.5f).dp.toPx(),
                cap = StrokeCap.Round
            )
        }
        hours.forEach { hour ->
            val angle = (hour % 12.0) * PI / 6.0
            val tip = Offset(c.x + radius * 0.66f * sin(angle).toFloat(), c.y - radius * 0.66f * cos(angle).toFloat())
            drawLine(color = index, start = c, end = tip, strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(color = index, radius = 5.dp.toPx(), center = tip)
        }
        drawCircle(color = index, radius = 3.dp.toPx(), center = c)
    }
}

@Composable
internal fun LegendRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        listOf(
            EchoPalette.Myocardium to stringResource(R.string.legend_myocardium),
            EchoPalette.Oxygenated to stringResource(R.string.legend_oxygenated),
            EchoPalette.Deoxygenated to stringResource(R.string.legend_deoxygenated),
            EchoCaution to stringResource(R.string.legend_valves),
            EchoPalette.Gate to stringResource(R.string.legend_doppler),
            EchoCaution to stringResource(R.string.legend_notch)
        ).forEach { (color, label) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(color)
                )
                Spacer(Modifier.width(4.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, color = EchoMuted)
            }
        }
    }
}

/** Small ED (teal) / ES (orange) chip showing which ECG phase to freeze for a measurement. */
@Composable
internal fun PhaseChip(phase: String) {
    val color = if (phase == "ES") EchoCritical else EchoNormal
    Box(
        modifier = Modifier
            .padding(end = 4.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.15f))
            .border(1.dp, color.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 1.dp)
    ) {
        Text(phase, color = color, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
    }
}
