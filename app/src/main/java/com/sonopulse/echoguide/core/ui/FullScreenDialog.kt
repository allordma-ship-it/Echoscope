package com.sonopulse.echoguide.core.ui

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
import com.sonopulse.echoguide.core.data.GalleryImage
import com.sonopulse.echoguide.features.cockpit.GalleryFooter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.launch

@Composable
internal fun FullScreenDialog(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    // The dialog window is drawn edge to edge, but its own insets can arrive as zero (e.g. 3-button
    // navigation): take the activity's system-bar insets as a floor so the play / speed / page
    // controls always sit above the navigation bar, plus 16 dp to keep them easy to reach.
    val hostBars = WindowInsets.systemBars.asPaddingValues()
    val layoutDirection = LocalLayoutDirection.current
    // A dialog is a separate window whose composition gets the activity's own Context and
    // Configuration: re-provide the in-app language (LocalizedRoot) so stringResource() inside
    // the dialog follows it instead of the device language.
    val appContext = LocalContext.current
    val appConfiguration = LocalConfiguration.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
      CompositionLocalProvider(LocalContext provides appContext, LocalConfiguration provides appConfiguration, LocalLayoutDirection provides layoutDirection) {
        val bars = WindowInsets.systemBars.asPaddingValues()
        val top = maxOf(bars.calculateTopPadding(), hostBars.calculateTopPadding())
        val end = maxOf(bars.calculateEndPadding(layoutDirection), hostBars.calculateEndPadding(layoutDirection))
        Box(modifier = Modifier.fillMaxSize().background(EchoBackground)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = maxOf(bars.calculateStartPadding(layoutDirection), hostBars.calculateStartPadding(layoutDirection)),
                        top = top,
                        end = end,
                        bottom = maxOf(bars.calculateBottomPadding(), hostBars.calculateBottomPadding())
                    )
                    // room for the close button above the content
                    .padding(start = 10.dp, top = 10.dp + CloseButtonSize + 8.dp, end = 10.dp, bottom = 10.dp + DialogBottomLift),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                content()
            }
            // Close (X): drawn last, so it stays on top of any video, image or zoomed content.
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = top, end = end)
                    .padding(16.dp)
                    .size(CloseButtonSize)
                    .clip(CircleShape)
                    .background(EchoPalette.CloseScrim)
                    .border(1.dp, Color.White.copy(alpha = 0.85f), CircleShape)
            ) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.about_close), tint = Color.White)
            }
        }
      }
    }
}

private val CloseButtonSize = 44.dp

/** Extra space under the bottom control row of full-screen dialogs (above the navigation bar). */
internal val DialogBottomLift = 16.dp

/** Full-screen viewer for a step's real example recordings (PW / CW / TDI / M-mode). */
@Composable
internal fun ExampleDialog(examples: List<GalleryImage>, title: String, language: AppLanguage, onDismiss: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    val image = examples[page.coerceIn(0, examples.size - 1)]
    FullScreenDialog(onDismiss) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = EchoText)
        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            ZoomableDiagram(
                assetPath = image.asset,
                contentDescription = image.caption.get(language),
                aspectRatio = image.aspect,
                background = Color.Black
            )
        }
        GalleryFooter(image.caption.get(language), image.credit, page, examples.size) { page = it }
    }
}
