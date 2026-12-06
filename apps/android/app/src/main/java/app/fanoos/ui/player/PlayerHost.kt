package app.fanoos.ui.player

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.fanoos.AppContainer
import app.fanoos.container
import app.fanoos.ui.components.rememberUrl
import app.fanoos.ui.screens.data
import app.fanoos.ui.theme.Fanoos
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * What's playing, kept above the screens (one per activity) so it survives navigation: full size on
 * the watch screen, in the mini player everywhere else. Only one thing plays at a time; opening
 * another item, or closing the mini player, releases the previous one.
 */
class PlayerHost(private val context: Context, private val c: AppContainer) : ViewModel() {
    var current by mutableStateOf<WatchModel?>(null)
        private set

    /** The player for this item: the one already playing it, or a new one that replaces whatever was. */
    fun open(backend: String, id: String, start: Long): WatchModel {
        current?.let { if (it.backend == backend && it.id == id) return it }
        current?.release()
        return WatchModel(context, c, backend, id, start).also { current = it }
    }

    fun close() {
        current?.release()
        current = null
    }

    override fun onCleared() = close()
}

val LocalPlayerHost = staticCompositionLocalOf<PlayerHost> { error("No player host") }

private val MiniCorner = 14.dp

/** How long the watch screen takes to shrink away; the mini player takes over the picture after it. */
const val MiniHandover = 300

/**
 * The mini player: the video carries on in a small card docked above the navigation bar while the
 * app is browsed. Tap (or flick up) to return to the watch screen; swipe down or ✕ to stop.
 * [shown] is false while it slides away.
 */
@Composable
fun MiniPlayer(model: WatchModel, shown: Boolean, onExpand: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalContext.current.container
    val app by c.appData.state.collectAsStateWithLifecycle()
    val detail by model.detail.state.collectAsStateWithLifecycle()
    val playing by model.playing.collectAsStateWithLifecycle()
    val buffering by model.buffering.collectAsStateWithLifecycle()
    val ended by model.ended.collectAsStateWithLifecycle()
    val firstFrame by model.firstFrame.collectAsStateWithLifecycle()
    val video = detail.data?.video
    val container = MaterialTheme.colorScheme.surfaceContainerHighest
    val scope = rememberCoroutineScope()
    val drag = remember { Animatable(0f) }
    val dismissAt = with(LocalDensity.current) { 36.dp.toPx() }
    var progress by remember { mutableFloatStateOf(0f) }
    // The watch screen keeps the live picture while it shrinks away; until then, the thumbnail. And
    // once the watch screen takes the picture back, let go of it, so a return here asks for it afresh.
    var live by remember { mutableStateOf(false) }
    LaunchedEffect(shown) { if (shown) { delay(MiniHandover.toLong()); live = true } else live = false }
    LaunchedEffect(model) {
        while (true) {
            val duration = model.player.duration
            progress = if (duration > 0) (model.player.currentPosition.toFloat() / duration).coerceIn(0f, 1f) else 0f
            delay(500)
        }
    }
    Surface(
        color = container,
        shape = RoundedCornerShape(MiniCorner),
        shadowElevation = 8.dp,
        modifier = modifier
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .fillMaxWidth()
            .offset { IntOffset(0, drag.value.roundToInt()) }
            .draggable(
                rememberDraggableState { delta -> scope.launch { drag.snapTo((drag.value + delta).coerceAtLeast(0f)) } },
                Orientation.Vertical,
                onDragStopped = { velocity ->
                    when {
                        drag.value > dismissAt || velocity > 1200f -> onClose()
                        velocity < -800f -> onExpand()
                        else -> drag.animateTo(0f, spring())
                    }
                },
            )
            .clickable(onClick = onExpand),
    ) {
        Box {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.height(58.dp).aspectRatio(16f / 9f).background(Color.Black)) {
                    if (live) PlayerSurface(model, Modifier.fillMaxSize(), captions = false)
                    if (!live || !firstFrame) AsyncImage(rememberUrl(video?.thumbnail), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    // The video is its own surface, which the card's shape can't clip: paint the card's corners over it.
                    Box(Modifier.fillMaxSize().cornerMask(container, MiniCorner))
                }
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(video?.displayTitle(app.settings.dearrow) ?: "", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        video?.let { it.episode?.seriesTitle?.ifBlank { null } ?: it.channelName } ?: "",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton({ model.togglePlay() }) {
                    if (buffering && !playing) LoadingIndicator(Modifier.size(28.dp))
                    else AnimatedContent(if (ended) 2 else if (playing) 1 else 0, transitionSpec = { (scaleIn(initialScale = 0.6f) + fadeIn()) togetherWith (scaleOut(targetScale = 0.6f) + fadeOut()) }, label = "play") { s ->
                        Icon(when (s) { 2 -> Icons.Rounded.Replay; 1 -> Icons.Rounded.Pause; else -> Icons.Rounded.PlayArrow }, if (s == 1) "Pause" else "Play", Modifier.size(28.dp))
                    }
                }
                IconButton(onClose, Modifier.padding(end = 2.dp)) { Icon(Icons.Rounded.Close, "Stop and close", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(2.dp).background(MaterialTheme.colorScheme.outlineVariant)) {
                Box(Modifier.fillMaxWidth(progress).height(2.dp).background(Fanoos.colors.brand))
            }
        }
    }
}

/** Fills the two left corners outside a rounded rectangle, as the card around it would have clipped them. */
private fun Modifier.cornerMask(color: Color, radius: Dp) = drawWithContent {
    val r = CornerRadius(radius.toPx())
    val mask = Path().apply {
        fillType = PathFillType.EvenOdd
        addRect(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
        addRoundRect(RoundRect(0f, 0f, size.width, size.height, topLeftCornerRadius = r, bottomLeftCornerRadius = r))
    }
    drawPath(mask, color)
}
