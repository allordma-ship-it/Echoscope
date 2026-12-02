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
import com.sonopulse.echoguide.core.data.EchoView
import com.sonopulse.echoguide.core.data.GalleryImage
import com.sonopulse.echoguide.core.data.GuideStep
import com.sonopulse.echoguide.core.data.ORIENTATION_ASPECT
import com.sonopulse.echoguide.core.data.SchemaLabel
import com.sonopulse.echoguide.core.data.localizedOrientationAsset
import com.sonopulse.echoguide.core.ui.AtlasCard
import com.sonopulse.echoguide.core.ui.EchoMuted
import com.sonopulse.echoguide.core.ui.EchoPalette
import com.sonopulse.echoguide.core.ui.EchoSky
import com.sonopulse.echoguide.core.ui.EchoText
import com.sonopulse.echoguide.core.ui.FullScreenDialog
import com.sonopulse.echoguide.core.ui.SVG_HEIGHT
import com.sonopulse.echoguide.core.ui.SVG_WIDTH
import com.sonopulse.echoguide.core.ui.ZoomableDiagram
import com.sonopulse.echoguide.core.ui.echoColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.launch

/** Panels a view can show on the right: orientation, schema (always) and atlas. */
internal fun diagramModesFor(view: EchoView): List<DiagramMode> = buildList {
    if (view.orientationAsset != null) add(DiagramMode.PROBE)
    add(DiagramMode.SCHEMA)
    if (view.diagramAsset != null) add(DiagramMode.ATLAS)
}

/** Asset, aspect and calipers of one diagram panel. */
internal class DiagramSource(
    val asset: String,
    val aspect: Float,
    val background: Color,
    val overlays: List<CaliperOverlay>,
    val coords: (CaliperOverlay) -> List<Float>?,
    /** Legacy caliper in 600x420 SVG units, only for the old schematic fallback. */
    val svgCaliper: List<Float>? = null,
    /** Probe panel: falls back to a drawn clock badge so it can never stay blank. */
    val isProbe: Boolean = false,
    /** Caption and licence credit of a gallery page (shown in full screen). */
    val caption: String? = null,
    val credit: String? = null,
    /** Structure names of a vector schema (drawn as pills; caliper labels avoid them). */
    val labels: List<SchemaLabel> = emptyList()
)

/** Number of pages a panel mode has: the illustration plus its Echocardiographer.org gallery. */
internal fun pageCount(view: EchoView, mode: DiagramMode): Int = when (mode) {
    DiagramMode.PROBE -> 1 + view.probeGallery.size
    DiagramMode.ATLAS -> (if (view.diagramAsset != null) 1 else 0) + view.atlasGallery.size
    DiagramMode.SCHEMA -> view.schemaGallery.size.coerceAtLeast(1)
}

private fun galleryPage(image: GalleryImage, language: AppLanguage, background: Color) =
    DiagramSource(image.asset, image.aspect, background, emptyList(), { null },
        caption = image.caption.get(language), credit = image.credit)

internal fun diagramSource(
    view: EchoView,
    mode: DiagramMode,
    step: GuideStep?,
    caliperOn: Boolean,
    language: AppLanguage,
    page: Int = 0,
    darkTheme: Boolean = true,
    /** End-systole (ES step or ES key): the schema shows its contracted version. */
    systolic: Boolean = false
): DiagramSource {
    val overlays = if (caliperOn) step?.overlays.orEmpty() else emptyList()
    val atlas = view.diagramAsset
    val orientation = view.orientationAsset
    // Pages after the first come from the view's Echocardiographer.org gallery (no calipers).
    if (mode == DiagramMode.PROBE && page >= 1) {
        view.probeGallery.getOrNull(page - 1)?.let { return galleryPage(it, language, Color.Black) }
    }
    if (mode == DiagramMode.ATLAS) {
        val galleryIndex = if (atlas != null) page - 1 else page
        if (galleryIndex >= 0) view.atlasGallery.getOrNull(galleryIndex)?.let { return galleryPage(it, language, Color.Black) }
    }
    return when {
        mode == DiagramMode.PROBE && orientation != null ->
            DiagramSource(localizedOrientationAsset(orientation, language), ORIENTATION_ASPECT, SchemaBackground, emptyList(), { null },
                isProbe = true)
        mode == DiagramMode.PROBE ->
            // A view without an illustration still gets the clock badge (see ProbeOrientationFallback).
            DiagramSource("orientation/${view.id}.svg", ORIENTATION_ASPECT, SchemaBackground, emptyList(), { null }, isProbe = true)
        mode == DiagramMode.ATLAS && atlas != null ->
            DiagramSource(atlas, view.diagramAspect, if (atlas.endsWith(".png")) EchoPalette.AtlasCard else Color.Black, overlays, { it.diagram },
                credit = view.diagramCredit?.get(language))
        // Schema = real medical drawings / labelled frames from Echocardiographer.org (paged).
        mode == DiagramMode.SCHEMA && view.schemaGallery.isNotEmpty() -> {
            val image = view.schemaGallery[page.coerceIn(0, view.schemaGallery.lastIndex)]
            // The view drawing carries the step's calipers, PW gates and CW / M-mode cursors.
            if (image.calipers) {
                // Original drawing in the active theme (scripts/schema_raster.py: *_dark.webp / *_light.webp),
                // its end-systolic version when the step / frozen frame is ES.
                val base = if (systolic) image.systolicAsset ?: image.asset else image.asset
                val asset = if (darkTheme) base else base.replace("_dark.webp", "_light.webp")
                DiagramSource(asset, image.aspect, Color.Transparent, overlays, { it.schema },
                    caption = image.caption.get(language), credit = image.credit, labels = image.labels)
            } else {
                galleryPage(image, language, Color.Black)
            }
        }
        else ->
            DiagramSource(view.svgAsset, SVG_WIDTH / SVG_HEIGHT, EchoPalette.BgPrimary, emptyList(), { null },
                svgCaliper = if (caliperOn) step?.caliper else null)
    }
}

internal val SchemaBackground = EchoPalette.BgPrimary

internal fun probeFallback(source: DiagramSource, view: EchoView, language: AppLanguage): (@Composable () -> Unit)? =
    if (source.isProbe) ({ ProbeOrientationFallback(view, language) }) else null

/** Height reserved under the Sonde | Schema | Atlas pills so they never cover the diagram. */
internal val PillsHeight = 24.dp

/**
 * Drawn stand-in for the probe illustration (missing or undecodable asset): clock face with the
 * index direction and the window, so the Sonde panel is never blank.
 */
@Composable
private fun ProbeOrientationFallback(view: EchoView, language: AppLanguage) {
    Column(
        modifier = Modifier.fillMaxSize().background(SchemaBackground).padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        NotchClock(hours = view.notchHours, modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.notch_label, view.notchClock), color = EchoSky, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text(view.probePosition.get(language), color = EchoText, fontSize = 9.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center)
    }
}

@Composable
internal fun DiagramOverlay(
    view: EchoView,
    step: GuideStep?,
    caliperOn: Boolean,
    onToggleCaliper: () -> Unit,
    mode: DiagramMode,
    modes: List<DiagramMode>,
    onSelectMode: (DiagramMode) -> Unit,
    page: Int,
    onSelectPage: (Int) -> Unit,
    language: AppLanguage,
    systolic: Boolean = false,
    onDismiss: () -> Unit
) {
    val source = diagramSource(view, mode, step, caliperOn, language, page, MaterialTheme.echoColors.isDark, systolic)
    val pageTotal = pageCount(view, mode)
    FullScreenDialog(onDismiss) {
        val hasCaliper = mode != DiagramMode.PROBE && (step?.overlays.orEmpty().isNotEmpty() || step?.caliper != null)
        OverlayStatusRow(frozenPhase = null, hasCaliper = hasCaliper, caliperOn, onToggleCaliper)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (modes.size > 1) DiagramModePills(mode, modes, onSelectMode, large = true)

        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            ZoomableDiagram(
                assetPath = source.asset,
                contentDescription = view.title.get(language),
                aspectRatio = source.aspect,
                caliper = source.svgCaliper,
                background = source.background,
                overlays = source.overlays,
                overlayCoords = source.coords,
                labels = source.labels,
                fallback = probeFallback(source, view, language)
            )
        }
        if (source.asset == view.svgAsset) LegendRow()
        GalleryFooter(source.caption, source.credit, page, pageTotal, onSelectPage)
    }
}

/** "‹ 2 / 4 ›" stepper through the pages of a diagram panel. */
@Composable
internal fun PageStepper(page: Int, total: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, large: Boolean = false) {
    val size = if (large) 36.dp else 22.dp
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(size / 2))
            .background(Color.Black.copy(alpha = 0.62f)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = { onSelect((page - 1 + total) % total) }, modifier = Modifier.size(size)) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.gallery_previous),
                tint = Color.White, modifier = Modifier.size(size * 0.75f))
        }
        Text("${page + 1} / $total", color = Color.White, fontSize = if (large) 14.sp else 9.sp, fontWeight = FontWeight.Bold)
        IconButton(onClick = { onSelect((page + 1) % total) }, modifier = Modifier.size(size)) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.gallery_next),
                tint = Color.White, modifier = Modifier.size(size * 0.75f))
        }
    }
}

/** Caption, licence credit and page stepper under a full-screen diagram or example. */
@Composable
internal fun GalleryFooter(caption: String?, credit: String?, page: Int, total: Int, onSelectPage: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(modifier = Modifier.weight(1f)) {
            caption?.let { Text(it, color = EchoText, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold) }
            credit?.let { Text("© $it", color = EchoMuted, style = MaterialTheme.typography.labelSmall) }
            Text(stringResource(R.string.zoom_hint), style = MaterialTheme.typography.labelSmall, color = EchoMuted)
        }
        if (total > 1) PageStepper(page, total, onSelectPage, large = true)
    }
}
