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
import com.sonopulse.echoguide.core.data.EchoView
import com.sonopulse.echoguide.core.ui.EchoBackground
import com.sonopulse.echoguide.core.ui.EchoCaution
import com.sonopulse.echoguide.core.ui.EchoMuted
import com.sonopulse.echoguide.core.ui.EchoNormal
import com.sonopulse.echoguide.core.ui.EchoOnAccent
import com.sonopulse.echoguide.core.ui.EchoOutline
import com.sonopulse.echoguide.core.ui.EchoPrimary
import com.sonopulse.echoguide.core.ui.EchoPrimaryFill
import com.sonopulse.echoguide.core.ui.EchoSurfaceHigh
import com.sonopulse.echoguide.core.ui.EchoText
import com.sonopulse.echoguide.core.ui.FullScreenDialog
import com.sonopulse.echoguide.features.calculators.EchoCard
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.launch

/** Full reference tables (adult ED/ES & pediatric) and the clinical checklist for the view. */
@Composable
internal fun ReferenceDialog(
    view: EchoView,
    language: AppLanguage,
    isChecked: (Int) -> Boolean,
    onToggle: (Int, Boolean) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    var showChecklist by rememberSaveable { mutableStateOf(false) }
    FullScreenDialog(onDismiss) {
        Text(view.title.get(language), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = EchoText)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(false to R.string.tab_measurements, true to R.string.tab_checklist).forEach { (checklist, label) ->
                FilterChip(
                    selected = showChecklist == checklist,
                    onClick = { showChecklist = checklist },
                    label = { Text(stringResource(label)) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = EchoPrimaryFill, selectedLabelColor = EchoOnAccent)
                )
            }
        }
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            if (showChecklist) ChecklistPanel(view, language, isChecked, onToggle, onReset) else MeasurementsPanel(view, language)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Lower deck
// ---------------------------------------------------------------------------------------------

@Composable
internal fun MeasurementsPanel(view: EchoView, language: AppLanguage) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        EchoCard {
            Text(
                text = stringResource(R.string.adult_reference),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = EchoPrimary
            )
            Row(modifier = Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                PhaseChip("ED")
                Text(stringResource(R.string.phase_ed_hint), style = MaterialTheme.typography.labelSmall, color = EchoMuted)
                Spacer(Modifier.width(10.dp))
                PhaseChip("ES")
                Text(stringResource(R.string.phase_es_hint), style = MaterialTheme.typography.labelSmall, color = EchoMuted)
            }
            view.referenceMeasurements.adult.forEachIndexed { index, m ->
                if (index > 0) HorizontalDivider(color = EchoOutline)
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = m.parameter.get(language),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = EchoText,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = m.normal.get(language),
                            style = MaterialTheme.typography.bodyMedium,
                            color = EchoNormal,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (m.phases.isNotEmpty()) {
                        Row(modifier = Modifier.padding(top = 2.dp)) { m.phases.forEach { PhaseChip(it) } }
                    }
                    val note = m.note?.get(language).orEmpty()
                    if (note.isNotBlank()) {
                        Text(
                            text = note,
                            style = MaterialTheme.typography.bodySmall,
                            color = EchoMuted
                        )
                    }
                }
            }
        }
        EchoCard {
            Text(
                text = stringResource(R.string.pediatric_reference),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = EchoCaution
            )
            view.referenceMeasurements.pediatric.forEachIndexed { index, p ->
                if (index > 0) HorizontalDivider(color = EchoOutline)
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    Text(
                        text = p.parameter.get(language),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = EchoText
                    )
                    Text(
                        text = p.focus.get(language),
                        style = MaterialTheme.typography.bodySmall,
                        color = EchoMuted
                    )
                }
            }
        }
    }
}

@Composable
internal fun ChecklistPanel(
    view: EchoView,
    language: AppLanguage,
    isChecked: (Int) -> Boolean,
    onToggle: (Int, Boolean) -> Unit,
    onReset: (() -> Unit)? = null
) {
    val total = view.checklist.size
    val done = view.checklist.indices.count { isChecked(it) }
    EchoCard {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.checklist_progress, done, total),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (done == total) EchoNormal else EchoCaution,
                    modifier = Modifier.weight(1f)
                )
                if (onReset != null) ChecklistResetButton(enabled = done > 0, onReset = onReset)
            }
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { if (total == 0) 0f else done.toFloat() / total },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp)),
                color = EchoPrimary,
                trackColor = EchoSurfaceHigh,
                drawStopIndicator = {}
            )
            Spacer(Modifier.height(8.dp))
            view.checklist.forEachIndexed { index, item ->
                val itemChecked = isChecked(index)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onToggle(index, !itemChecked) }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = itemChecked,
                        onCheckedChange = { onToggle(index, it) },
                        colors = CheckboxDefaults.colors(
                            checkedColor = EchoPrimary,
                            checkmarkColor = EchoBackground,
                            uncheckedColor = EchoMuted
                        )
                    )
                    Text(
                        text = item.get(language),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (itemChecked) EchoMuted else EchoText,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/** "Reset checklist": unticks every item of the current view / valve (persisted). */
@Composable
internal fun ChecklistResetButton(enabled: Boolean, onReset: () -> Unit) {
    TextButton(onClick = onReset, enabled = enabled) {
        Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(stringResource(R.string.checklist_reset), style = MaterialTheme.typography.labelMedium)
    }
}
