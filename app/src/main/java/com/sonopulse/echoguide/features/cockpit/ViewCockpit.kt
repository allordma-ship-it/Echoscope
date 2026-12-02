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
import com.sonopulse.echoguide.LocalOpenSettings
import com.sonopulse.echoguide.R
import com.sonopulse.echoguide.SettingsGearButton
import com.sonopulse.echoguide.core.data.AppLanguage
import com.sonopulse.echoguide.core.data.ChecklistKeys
import com.sonopulse.echoguide.core.data.EchoProtocol
import com.sonopulse.echoguide.core.data.EchoView
import com.sonopulse.echoguide.core.data.GuideStep
import com.sonopulse.echoguide.core.data.LocalizedText
import com.sonopulse.echoguide.core.data.StepPhase
import com.sonopulse.echoguide.core.data.rememberChecklist
import com.sonopulse.echoguide.core.media.rememberEchoPlayer
import com.sonopulse.echoguide.core.media.rememberLoopState
import com.sonopulse.echoguide.core.ui.EchoBackground
import com.sonopulse.echoguide.core.ui.EchoCautionFill
import com.sonopulse.echoguide.core.ui.EchoMuted
import com.sonopulse.echoguide.core.ui.EchoOnAccent
import com.sonopulse.echoguide.core.ui.EchoOutline
import com.sonopulse.echoguide.core.ui.EchoPrimary
import com.sonopulse.echoguide.core.ui.EchoPrimaryFill
import com.sonopulse.echoguide.core.ui.EchoSurface
import com.sonopulse.echoguide.core.ui.EchoText
import com.sonopulse.echoguide.core.ui.ltr
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.launch

/** Step navigation shown inside the cockpit's step card ("< Zurück | 27 / 45 | Weiter >"). */
class StepNavigator(
    val step: GuideStep?,
    val counter: String,
    val canGoBack: Boolean,
    val isLast: Boolean,
    val onBack: () -> Unit,
    val onNext: () -> Unit
)

internal enum class DeckTab(val labelRes: Int) {
    STEPS(R.string.cockpit_tab_steps),
    CONSOLE(R.string.cockpit_tab_console),
    TIMING(R.string.cockpit_tab_timing)
}

private val StageHeight = 205.dp

/**
 * Zero-scroll clinical cockpit for one view, shared by the view-detail screen and the guided exam:
 * slim 48 dp top bar → 205 dp split stage (cine loop 52 % | diagram 48 %) → 54 dp ECG/transport bar →
 * a three-tab lower deck (steps · console · timing & probe) that fills the remaining height.
 * The Ablauf button opens a drawer with all views; credits live in the (i) dialog.
 */
@Composable
fun ViewCockpit(
    protocol: EchoProtocol,
    view: EchoView,
    language: AppLanguage,
    navigator: StepNavigator,
    onSelectView: (EchoView) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    /** Opens the reference dialog (normal values) right away, e.g. from the global search. */
    initialReferenceOpen: Boolean = false
) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var diagramOverlay by rememberSaveable { mutableStateOf(false) }
    var referenceOpen by rememberSaveable { mutableStateOf(initialReferenceOpen) }
    // A full-screen dialog of the step card (pathology, calculator, example) covers the cockpit.
    var stepDialogOpen by remember { mutableStateOf(false) }
    // The cockpit loop pauses under every full-screen dialog that hides it and resumes afterwards.
    val player = rememberEchoPlayer(suspended = diagramOverlay || referenceOpen || stepDialogOpen)
    // 2D ⇄ colour Doppler: -1 = the view's 2D loop, otherwise an index into its colour loops.
    val colorLoops = remember(view.id) { protocol.colorLoopsFor(view.id) }
    var colorIndex by rememberSaveable(view.id) { mutableIntStateOf(-1) }
    val colorLoop = colorLoops.getOrNull(colorIndex)
    val cycleColor: () -> Unit = { colorIndex = if (colorIndex + 1 < colorLoops.size) colorIndex + 1 else -1 }
    val videoAsset = colorLoop?.asset ?: view.videoAsset
    val loop = rememberLoopState(player, videoAsset)

    var tab by rememberSaveable { mutableStateOf(DeckTab.STEPS) }
    var videoOverlay by rememberSaveable { mutableStateOf(false) }
    val checklist = rememberChecklist(ChecklistKeys.view(view.id))
    val (caliperOn, toggleCaliper) = rememberCaliperEnabled()
    val step = navigator.step
    val stepIndex = step?.let { view.steps.indexOf(it) } ?: -1

    // Right-hand panel: the probe-orientation illustration on step 1, the vector schema from
    // step 2 on; the atlas stays one tap away and is remembered once chosen for this view.
    val modes = remember(view) { diagramModesFor(view) }
    var preferAtlas by rememberSaveable(view.id) { mutableStateOf(false) }
    var manualMode by remember(view.id, stepIndex) { mutableStateOf<DiagramMode?>(null) }
    val autoMode = when {
        stepIndex <= 0 && DiagramMode.PROBE in modes -> DiagramMode.PROBE
        preferAtlas && DiagramMode.ATLAS in modes -> DiagramMode.ATLAS
        else -> DiagramMode.SCHEMA
    }
    val diagramMode = manualMode?.takeIf { it in modes } ?: autoMode
    val pages = remember(view.id) { mutableStateMapOf<DiagramMode, Int>() }
    val diagramPage = (pages[diagramMode] ?: 0).coerceIn(0, (pageCount(view, diagramMode) - 1).coerceAtLeast(0))
    val selectPage: (Int) -> Unit = { pages[diagramMode] = it }
    val selectMode: (DiagramMode) -> Unit = { mode ->
        manualMode = mode
        if (mode != DiagramMode.PROBE) preferAtlas = mode == DiagramMode.ATLAS
    }

    // Trainee-dragged caliper positions, keyed per view / step / caliper; Reset clears a step.
    val practice = remember { mutableStateMapOf<String, List<Float>>() }
    val practicePrefix = "${view.id}#$stepIndex"
    val practised = practice.keys.any { it.startsWith("$practicePrefix#") }
    val resetPractice: () -> Unit = { practice.keys.filter { it.startsWith("$practicePrefix#") }.forEach(practice::remove) }

    // Colour Doppler follows the step: every step change (Weiter / Zurück) returns to the 2D loop,
    // unless the new step is itself a colour Doppler step of a valve this view has a colour loop for.
    LaunchedEffect(view.id, stepIndex) {
        colorIndex = colorIndexForStep(step, colorLoops)
    }

    // Measurement steps open on the frame they are measured on (ED / ES / end-expiration);
    // orientation, Doppler and colour steps keep the loop running.
    LaunchedEffect(view.id, step, videoAsset) {
        // Colour loops have no ECG: they always play.
        val phase = if (colorLoop != null) StepPhase.LIVE else step?.requiredPhase ?: StepPhase.LIVE
        loop.requestPhase(phase, view.ecg, step?.freezeAtMs)
    }

    BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }

    ModalNavigationDrawer(
        drawerState = drawerState,
        modifier = modifier,
        drawerContent = {
            ProtocolDrawer(protocol, view, language) { selected ->
                scope.launch { drawerState.close() }
                onSelectView(selected)
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(EchoBackground)
        ) {
            SlimTopBar(
                title = view.title.get(language),
                onBack = onBack,
                onDrawer = { scope.launch { drawerState.open() } }
            )
            // Apical views as separate, isolated views: 2- / 3- / 4- / 5-chamber pills switch between
            // them (each has its own loop, steps, schema and state).
            if (view.id in APICAL_FAMILY) {
                ApicalFamilyBar(current = view.id, language = language) { id ->
                    protocol.allViews.firstOrNull { it.id == id }?.let(onSelectView)
                }
            }
            // Phones: one column (stage 205 dp, ECG, tabs). Tablets / landscape (≥ 600 dp wide): two
            // columns filling the whole screen – large video + diagram with the ECG on the left, the
            // steps / console / timing deck on the right.
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                // Two columns on tablets; phones in landscape (low height) keep the single column.
                val wide = maxWidth >= 600.dp && maxHeight >= 480.dp
                val stage: @Composable (Modifier) -> Unit = { stageModifier ->
                    SplitStage(
                    view = view,
                    player = player,
                    loop = loop,
                    step = step,
                    caliperOn = caliperOn,
                    onToggleCaliper = toggleCaliper,
                    practice = practice,
                    practicePrefix = practicePrefix,
                    onResetPractice = if (practised) resetPractice else null,
                    colorLoop = colorLoop,
                    onCycleColor = if (colorLoops.isNotEmpty()) cycleColor else null,
                    videoAsset = videoAsset,
                    diagramMode = diagramMode,
                    modes = modes,
                    onSelectMode = selectMode,
                    diagramPage = diagramPage,
                    onSelectPage = selectPage,
                    videoAttached = !videoOverlay,
                    onOpenVideo = { videoOverlay = true },
                    onOpenDiagram = { diagramOverlay = true },
                    language = language,
                    modifier = stageModifier
                                    )
                }
                val deck: @Composable ColumnScope.() -> Unit = {
                    DeckTabBar(selected = tab, onSelect = { tab = it })
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when (tab) {
                            DeckTab.STEPS -> StepCard(protocol, view, navigator, language, onOpenReference = { referenceOpen = true }, onDialogOpenChanged = { stepDialogOpen = it })
                            DeckTab.CONSOLE -> EchoControlConsole(view, protocol.consoleControls, language,
                                onColorKey = if (colorLoops.isNotEmpty()) cycleColor else null)
                            DeckTab.TIMING -> TimingProbePanel(view, language) {
                                selectMode(DiagramMode.PROBE)
                                diagramOverlay = true
                            }
                        }
                    }
                }
                if (wide) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(0.62f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) { stage(Modifier.fillMaxHeight()) }
                            EcgTransportBar(player = player, loop = loop, timing = view.ecg)
                        }
                        Column(modifier = Modifier.weight(0.38f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            deck()
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(start = 10.dp, end = 10.dp, bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        stage(Modifier.height(StageHeight))
                        EcgTransportBar(player = player, loop = loop, timing = view.ecg)
                        deck()
                    }
                }
            }
        }
    }

    if (videoOverlay) {
        // Licence credit of the clip on screen (CC BY-SA / CC BY-NC attribution).
        val credit = colorLoop?.let { stringResource(R.string.player_real_credit, it.author, it.license, "The POCUS Atlas") }
            ?: view.videoSource.let { src ->
                if (src.isSimulated) stringResource(R.string.player_simulated_note)
                else stringResource(R.string.player_real_credit, src.author.orEmpty(), src.license.orEmpty(), src.platform)
            }
        VideoOverlay(
            player, loop, videoAsset, if (colorLoop == null) step else null, caliperOn, toggleCaliper,
            practice, practicePrefix, if (practised) resetPractice else null, credit
        ) { videoOverlay = false }
    }
    if (diagramOverlay) {
        DiagramOverlay(view, step, caliperOn, toggleCaliper, diagramMode, modes, selectMode, diagramPage, selectPage, language,
            systolic = step?.requiredPhase == StepPhase.ES || loop.frozenPhase == StepPhase.ES) {
            diagramOverlay = false
        }
    }
    if (referenceOpen) {
        ReferenceDialog(
            view = view,
            language = language,
            isChecked = { i -> checklist.isChecked("$i") },
            onToggle = { i, value -> checklist.setChecked("$i", value) },
            onReset = checklist::reset,
            onDismiss = { referenceOpen = false }
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Top bar & drawer
// ---------------------------------------------------------------------------------------------

@Composable
private fun SlimTopBar(
    title: String,
    onBack: (() -> Unit)?,
    onDrawer: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cockpit_back), tint = EchoText)
            }
        } else {
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = EchoText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        LocalOpenSettings.current?.let { SettingsGearButton(it, Modifier.size(40.dp)) }
        IconButton(onClick = onDrawer, modifier = Modifier.size(40.dp)) {
            Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = stringResource(R.string.guided_protocol_list), tint = EchoPrimary)
        }
    }
}

@Composable
private fun ProtocolDrawer(protocol: EchoProtocol, current: EchoView, language: AppLanguage, onSelect: (EchoView) -> Unit) {
    ModalDrawerSheet(drawerContainerColor = EchoSurface, modifier = Modifier.width(300.dp)) {
        Text(
            text = stringResource(R.string.guided_sequence_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = EchoText,
            modifier = Modifier.padding(16.dp)
        )
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            var number = 0
            protocol.windows.forEach { window ->
                Text(
                    text = window.title.get(language).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = EchoMuted,
                    modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 4.dp)
                )
                window.views.forEach { v ->
                    number++
                    val active = v.id == current.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) EchoPrimary.copy(alpha = 0.14f) else Color.Transparent)
                            .clickable { onSelect(v) }
                            .padding(horizontal = 8.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        NumberBadge(number, if (active) EchoPrimaryFill else EchoCautionFill)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(v.title.get(language), color = EchoText, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                            Text(
                                pluralStringResource(R.plurals.guided_steps_count, v.steps.size, v.steps.size),
                                color = EchoMuted,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun NumberBadge(number: Int, color: Color) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(color),
        contentAlignment = Alignment.Center
    ) {
        Text(number.toString(), color = EchoOnAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

// ---------------------------------------------------------------------------------------------
// Split stage: cine loop (52 %) | diagram (48 %)
// ---------------------------------------------------------------------------------------------

/** Short scanner label of a view (shown on the cine badge and the apical pills). */
internal fun viewCode(viewId: String): String = when (viewId) {
    "subcostal_4c" -> "SC 4C"
    "subcostal_ivc" -> "IVC"
    "plax_standard" -> "PLAX"
    "psax_av" -> "PSAX AV"
    "psax_papillary" -> "PSAX PM"
    "apical_4c" -> "A4C"
    "apical_5c" -> "A5C"
    "apical_2c" -> "A2C"
    "apical_3c" -> "A3C"
    "suprasternal_arch" -> "SSN"
    else -> viewId.uppercase()
}

/** The apical views, each an independent view with its own loop, steps and schema. */
internal val APICAL_FAMILY = listOf("apical_2c", "apical_3c", "apical_4c", "apical_5c")

@Composable
private fun ApicalFamilyBar(current: String, language: AppLanguage, onSelect: (String) -> Unit) {
    val labels = mapOf(
        "apical_2c" to LocalizedText("2-Chamber", "2-Kammer", "ثنائي الحجرات"),
        "apical_3c" to LocalizedText("3-Chamber", "3-Kammer", "ثلاثي الحجرات"),
        "apical_4c" to LocalizedText("4-Chamber", "4-Kammer", "رباعي الحجرات"),
        "apical_5c" to LocalizedText("5-Chamber", "5-Kammer", "خماسي الحجرات")
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = 10.dp, end = 10.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        APICAL_FAMILY.forEach { id ->
            val active = id == current
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (active) EchoPrimaryFill else EchoSurface)
                    .border(1.dp, if (active) EchoPrimaryFill else EchoOutline, RoundedCornerShape(16.dp))
                    .clickable(enabled = !active) { onSelect(id) }
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(ltr(viewCode(id)), color = if (active) EchoOnAccent else EchoPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(6.dp))
                Text(labels.getValue(id).get(language), color = if (active) EchoOnAccent else EchoText, fontSize = 12.sp)
            }
        }
    }
}
