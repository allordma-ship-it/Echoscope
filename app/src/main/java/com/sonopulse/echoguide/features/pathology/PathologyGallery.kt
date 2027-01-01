package com.sonopulse.echoguide.features.pathology

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.sonopulse.echoguide.R
import com.sonopulse.echoguide.core.data.AppLanguage
import com.sonopulse.echoguide.core.data.CaseMedia
import com.sonopulse.echoguide.core.data.EchoProtocol
import com.sonopulse.echoguide.core.data.EchoView
import com.sonopulse.echoguide.core.data.LocalizedText
import com.sonopulse.echoguide.core.data.PathologyCase
import com.sonopulse.echoguide.core.media.EchoImages
import com.sonopulse.echoguide.core.media.LoopBox
import com.sonopulse.echoguide.core.media.MediaRegistry
import com.sonopulse.echoguide.core.media.rememberEchoPlayer
import com.sonopulse.echoguide.core.media.rememberLoopState
import com.sonopulse.echoguide.core.ui.EchoCritical
import com.sonopulse.echoguide.core.ui.EchoCriticalFill
import com.sonopulse.echoguide.core.ui.EchoMuted
import com.sonopulse.echoguide.core.ui.EchoNormal
import com.sonopulse.echoguide.core.ui.EchoPrimary
import com.sonopulse.echoguide.core.ui.EchoPrimaryFill
import com.sonopulse.echoguide.core.ui.EchoSky
import com.sonopulse.echoguide.core.ui.EchoSurface
import com.sonopulse.echoguide.core.ui.EchoText
import com.sonopulse.echoguide.core.ui.openSafeHttpsUrl

/** Pathology groups in display order. */
private val GROUPS = listOf(
    "aortic" to LocalizedText("Aortic valve", "Aortenklappe", "الصمام الأبهري"),
    "mitral" to LocalizedText("Mitral valve", "Mitralklappe", "الصمام التاجي"),
    "tricuspid" to LocalizedText("Tricuspid valve / RV / PH", "Trikuspidalklappe / RV / PH", "ثلاثي الشرف / البطين الأيمن"),
    "cardiomyopathy" to LocalizedText("Cardiomyopathies", "Kardiomyopathien", "اعتلالات العضلة القلبية"),
    "pericardium" to LocalizedText("Pericardium", "Perikard", "التامور"),
    "aorta" to LocalizedText("Aorta", "Aorta", "الأبهر"),
    "congenital" to LocalizedText("Septal defects / shunts", "Septumdefekte / Shunts", "عيوب الحاجز والتحويلات"),
)

/**
 * "Pathologie" viewer: chips per case (grouped), the selected case's real loop or image, what to
 * look for compared with normal, and its licence; optional online video link.
 */
@Composable
fun PathologyGallery(protocol: EchoProtocol, cases: List<PathologyCase>, language: AppLanguage, modifier: Modifier = Modifier) {
    if (cases.isEmpty()) return
    var selectedId by rememberSaveable(cases.map { it.id }.joinToString()) { mutableStateOf(cases.first().id) }
    val case = cases.firstOrNull { it.id == selectedId } ?: cases.first()
    var imageIndex by rememberSaveable(case.id) { mutableIntStateOf(0) }
    val uri = LocalUriHandler.current
    val context = LocalContext.current
    val imageLoader = remember(context) { EchoImages.loader(context) }
    Column(modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.pathology_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = EchoText)
        GROUPS.forEach { (groupId, groupTitle) ->
            val inGroup = cases.filter { it.group == groupId }
            if (inGroup.isNotEmpty()) {
                Text(groupTitle.get(language), color = EchoMuted, style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    inGroup.forEach { c ->
                        val selected = c.id == case.id
                        Text(
                            c.title.get(language),
                            color = if (selected) Color.White else EchoSky,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) EchoCriticalFill else Color.Transparent)
                                .border(1.dp, if (selected) EchoCriticalFill else EchoSky.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                .clickable { selectedId = c.id }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
        Text(case.title.get(language), color = EchoPrimary, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        // Media: real loops first, then the still images; each with its own credit and licence.
        val media = remember(case) { case.media.map { it.displayed() } }
        val index = imageIndex.coerceIn(0, (media.size - 1).coerceAtLeast(0))
        val item = media.getOrNull(index)
        // One player for every loop of every case (a single hardware decoder), paused while a still is
        // shown; none at all when the cases have stills only.
        // "Compare with normal": the first standard view of the case beside the finding.
        val normalView = remember(case.id) { case.views.firstNotNullOfOrNull { id -> protocol.allViews.firstOrNull { it.id == id } } }
        var compare by rememberSaveable(case.id) { mutableStateOf(false) }
        val comparing = compare && normalView != null
        val hasLoops = remember(cases) { cases.any { c -> c.media.any { it.isLoop } } }
        val player = if (hasLoops || comparing) rememberEchoPlayer() else null
        val showsLoop = item?.isLoop == true || comparing
        LaunchedEffect(player, showsLoop) {
            if (!showsLoop) player?.pause()
        }
        if (normalView != null && item != null) {
            Text(
                (if (comparing) "◧ " else "◨ ") + stringResource(R.string.pathology_compare),
                color = if (comparing) Color.White else EchoNormal,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (comparing) EchoPrimaryFill else Color.Transparent)
                    .border(1.dp, EchoNormal.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                    .clickable { compare = !compare }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
        if (item != null) {
            if (comparing && player != null) {
                CompareWithNormal(player, normalView, item, language)
            } else CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                val aspect = item.aspect.coerceIn(0.6f, 2.2f)
                val maxMediaWidth = minOf(520f, androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.52f * aspect).coerceAtLeast(220f).dp
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = maxMediaWidth)
                            .fillMaxWidth()
                            .aspectRatio(aspect)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black)
                    ) {
                        if (item.isLoop && player != null) {
                            val loop = rememberLoopState(player, item.asset)
                            LoopBox(player, loop, item.asset, attached = true, modifier = Modifier.matchParentSize())
                        } else {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(MediaRegistry.assetUri(item.asset)).build(),
                                contentDescription = item.caption.get(language),
                                imageLoader = imageLoader,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.matchParentSize()
                            )
                        }
                    }
                }
            }
            if (media.size > 1) {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    media.forEachIndexed { i, m ->
                        Text(
                            (if (m.isLoop) "▶ " else "▣ ") + m.caption.get(language),
                            fontSize = 11.sp,
                            color = if (i == index) Color.White else EchoMuted,
                            maxLines = 1,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (i == index) EchoPrimaryFill else EchoSurface)
                                .clickable { imageIndex = i }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            Text("© ${item.credit} · ${item.license}", color = EchoMuted, style = MaterialTheme.typography.labelSmall)
            Text(
                item.source,
                color = EchoSky.copy(alpha = 0.8f),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                modifier = Modifier.clickable { uri.openSafeHttpsUrl(item.source) }
            )
        }
        Text(case.findings.get(language), color = EchoText, style = MaterialTheme.typography.bodyMedium)
        case.onlineUrl?.let { url ->
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, EchoCritical.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                    .clickable { uri.openSafeHttpsUrl(url) }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text("▶ ", color = EchoCritical, fontSize = 12.sp)
                Text(stringResource(R.string.pathology_online), color = EchoSky, fontSize = 12.sp, modifier = Modifier.width(260.dp))
            }
        }
    }
}

/** Which side of the comparison plays on the gallery's single player. */
private enum class CompareSide { NORMAL, PATHOLOGY }

/**
 * Side-by-side comparison of the normal [view] loop and the pathology [item]. Only ONE loop plays
 * at a time on the shared player (a single hardware decoder): tapping the other side captures the
 * current frame, keeps it as a still on this side and starts that side's loop. A pathology still
 * image is shown as is, so the normal loop simply plays beside it.
 */
@Composable
private fun CompareWithNormal(player: androidx.media3.exoplayer.ExoPlayer, view: EchoView, item: CaseMedia, language: AppLanguage) {
    val context = LocalContext.current
    val imageLoader = remember(context) { EchoImages.loader(context) }
    var activeName by rememberSaveable(view.id, item.asset) {
        mutableStateOf(if (item.isLoop) CompareSide.PATHOLOGY.name else CompareSide.NORMAL.name)
    }
    val active = CompareSide.valueOf(activeName)
    val stills = remember(view.id, item.asset) { mutableStateMapOf<CompareSide, androidx.compose.ui.graphics.ImageBitmap>() }
    val activeAsset = if (active == CompareSide.NORMAL) view.videoAsset else item.asset
    val loop = rememberLoopState(player, activeAsset)
    fun activate(side: CompareSide) {
        if (side == active) return
        loop.captureFrame()?.let { stills[active] = it.asImageBitmap() }
        activeName = side.name
    }

    @Composable
    fun Pane(side: CompareSide, label: String, modifier: Modifier) {
        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, color = if (side == CompareSide.NORMAL) EchoNormal else EchoCritical, fontSize = 11.sp,
                fontWeight = FontWeight.Bold, maxLines = 1)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(if (side == CompareSide.PATHOLOGY) item.aspect.coerceIn(0.6f, 2.2f) else 4f / 3f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black)
                    .border(
                        1.5.dp,
                        if (side == active) (if (side == CompareSide.NORMAL) EchoNormal else EchoCritical) else Color.Transparent,
                        RoundedCornerShape(10.dp)
                    )
                    .clickable { activate(side) }
            ) {
                val isStillImage = side == CompareSide.PATHOLOGY && !item.isLoop
                when {
                    isStillImage -> AsyncImage(
                        model = ImageRequest.Builder(context).data(MediaRegistry.assetUri(item.asset)).build(),
                        contentDescription = item.caption.get(language),
                        imageLoader = imageLoader,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.matchParentSize()
                    )
                    side == active -> LoopBox(player, loop, activeAsset, attached = true, modifier = Modifier.matchParentSize())
                    else -> {
                        stills[side]?.let {
                            Image(it, contentDescription = label, contentScale = ContentScale.Fit, modifier = Modifier.matchParentSize())
                        }
                        Text(
                            "▶ " + stringResource(R.string.pathology_compare_tap),
                            color = Color.White,
                            fontSize = 11.sp,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.6f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }

    // Imaging keeps its left-to-right orientation in Arabic: normal always on the left.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
            Pane(CompareSide.NORMAL, stringResource(R.string.pathology_compare_normal, view.title.get(language)), Modifier.weight(1f))
            Pane(CompareSide.PATHOLOGY, stringResource(R.string.pathology_compare_case), Modifier.weight(1f))
        }
    }
    Text(stringResource(R.string.pathology_compare_hint), color = EchoMuted, style = MaterialTheme.typography.labelSmall)
    // Licence credit of the normal loop (the pathology credit follows below the comparison).
    val src = view.videoSource
    Text(
        if (src.isSimulated) stringResource(R.string.player_simulated_note)
        else stringResource(R.string.player_real_credit, src.author.orEmpty(), src.license.orEmpty(), src.platform),
        color = EchoMuted, style = MaterialTheme.typography.labelSmall
    )
}
