package app.fanoos.ui.player

import android.graphics.Color as AndroidColor
import app.fanoos.ui.theme.Gutter
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import app.fanoos.container
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import app.fanoos.data.Chapter
import app.fanoos.data.Segment
import app.fanoos.data.VideoDetail
import app.fanoos.ui.components.Format
import app.fanoos.ui.components.rememberUrl
import app.fanoos.ui.nav.sharedArtwork
import app.fanoos.ui.theme.Fanoos
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Where a double-tap seek landed, for the ripple of "10 s" feedback. */
private data class SeekFeedback(val forward: Boolean, val id: Long = System.nanoTime())

/**
 * The player: video, poster until the first frame, gestures and controls. Controls fade away
 * while playing; tap to bring them back, double-tap the sides to jump 10 seconds.
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoPlayer(
    model: WatchModel,
    detail: VideoDetail?,
    posterUrl: String?,
    sharedKey: String,
    fullscreen: Boolean,
    minimal: Boolean,
    onFullscreen: () -> Unit,
    onBack: () -> Unit,
    onNext: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val playing by model.playing.collectAsStateWithLifecycle()
    val buffering by model.buffering.collectAsStateWithLifecycle()
    val ended by model.ended.collectAsStateWithLifecycle()
    val firstFrame by model.firstFrame.collectAsStateWithLifecycle()
    val error by model.error.collectAsStateWithLifecycle()
    val segment by model.segment.collectAsStateWithLifecycle()
    val notice by model.notice.collectAsStateWithLifecycle()
    var controls by remember { mutableStateOf(true) }
    var interacted by remember { mutableIntStateOf(0) }
    var feedback by remember { mutableStateOf<SeekFeedback?>(null) }
    var sheet by remember { mutableStateOf(false) }
    val unavailable = detail?.stream?.unavailable
    val poster = rememberUrl(posterUrl)

    // Hide the controls a few seconds after the last touch while playing.
    LaunchedEffect(controls, playing, interacted) {
        if (controls && playing) { delay(3500); controls = false }
    }
    LaunchedEffect(feedback) { if (feedback != null) { delay(650); feedback = null } }
    LaunchedEffect(notice) { if (notice != null) { delay(5000); model.notice.value = null } }

    var playerView by remember { mutableStateOf<PlayerView?>(null) }
    AmbientCapture(model, playerView, enabled = !minimal && firstFrame)
    Box(modifier.background(Color.Black)) {
        PlayerSurface(model, Modifier.fillMaxSize(), onView = { playerView = it })
        // The thumbnail flies in from the list and holds the frame until video arrives.
        val posterAlpha by animateFloatAsState(if (firstFrame) 0f else 1f, tween(450), label = "poster")
        if (posterAlpha > 0f) {
            AsyncImage(poster, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().sharedArtwork(sharedKey, if (fullscreen) 0 else 0).graphicsLayer { alpha = posterAlpha })
        }
        if (minimal) return@Box

        // Gestures.
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val width = constraints.maxWidth
            Box(
                Modifier.fillMaxSize().pointerInput(width) {
                    detectTapGestures(
                        onTap = { controls = !controls; interacted++ },
                        onDoubleTap = { o ->
                            when {
                                o.x < width / 3f -> { model.seekTo(model.player.currentPosition - 10_000); feedback = SeekFeedback(false) }
                                o.x > width * 2 / 3f -> { model.seekTo(model.player.currentPosition + 10_000); feedback = SeekFeedback(true) }
                                else -> model.togglePlay()
                            }
                            interacted++
                        },
                    )
                },
            )
            feedback?.let { f ->
                Box(Modifier.align(if (f.forward) Alignment.CenterEnd else Alignment.CenterStart).padding(horizontal = 40.dp)) {
                    AnimatedContent(f, transitionSpec = { (scaleIn(initialScale = 0.6f) + fadeIn()) togetherWith fadeOut() }, label = "seek") { fb ->
                        Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.45f)) {
                            Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(if (fb.forward) Icons.Rounded.FastForward else Icons.Rounded.FastRewind, null, tint = Color.White)
                                Spacer(Modifier.width(6.dp))
                                Text("10 s", color = Color.White, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }

        // Controls.
        AnimatedVisibility((controls || !playing) && firstFrame && error == null && unavailable == null, enter = fadeIn(tween(180)), exit = fadeOut(tween(260)), modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.55f), 0.3f to Color.Transparent, 0.65f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f)))) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White) }
                    Text(
                        detail?.video?.displayTitle(true) ?: "", color = Color.White, style = MaterialTheme.typography.titleSmall,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).graphicsLayer { alpha = if (fullscreen) 1f else 0f },
                    )
                    if (detail?.stream?.subtitles?.isNotEmpty() == true) IconButton({ sheet = true }) { Icon(Icons.Rounded.ClosedCaption, "Subtitles", tint = Color.White) }
                    IconButton({ sheet = true }) { Icon(Icons.Rounded.Tune, "Playback settings", tint = Color.White) }
                }
                Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    IconButton({ model.seekTo(model.player.currentPosition - 10_000); interacted++ }, Modifier.size(52.dp)) { Icon(Icons.Rounded.FastRewind, "Back 10 seconds", tint = Color.White, modifier = Modifier.size(30.dp)) }
                    PlayButton(playing, ended, buffering && firstFrame) { model.togglePlay(); interacted++ }
                    IconButton({ model.seekTo(model.player.currentPosition + 10_000); interacted++ }, Modifier.size(52.dp)) { Icon(Icons.Rounded.FastForward, "Forward 10 seconds", tint = Color.White, modifier = Modifier.size(30.dp)) }
                }
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = if (fullscreen) 24.dp else 4.dp).padding(bottom = if (fullscreen) 16.dp else 0.dp)) {
                    Timeline(model, detail?.video?.segments.orEmpty(), detail?.video?.chapters.orEmpty(), onScrub = { interacted++ }) {
                        if (onNext != null) IconButton(onNext) { Icon(Icons.Rounded.SkipNext, "Next", tint = Color.White) }
                        IconButton(onFullscreen) { Icon(if (fullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, "Full screen", tint = Color.White) }
                    }
                }
            }
        }

        // Loading: just the poster, a quiet spinner and a way back; controls arrive with the picture.
        if (!firstFrame && error == null && unavailable == null) {
            IconButton(onBack, Modifier.padding(4.dp)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White) }
        }
        if (buffering && !(controls && firstFrame) && error == null && unavailable == null) {
            LoadingIndicator(Modifier.align(Alignment.Center).size(48.dp), color = Color.White.copy(alpha = 0.9f))
        }

        // "Skip intro" while inside a segment the viewer chose to see.
        AnimatedVisibility(
            segment?.action == app.fanoos.data.SegmentAction.Show,
            enter = slideInHorizontally { it } + fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = if (fullscreen) 96.dp else 64.dp),
        ) {
            Button(
                onClick = { model.skipSegment() },
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                shapes = ButtonDefaults.shapes(),
            ) {
                Icon(Icons.Rounded.SkipNext, null)
                Spacer(Modifier.width(6.dp))
                Text("Skip ${segment?.category?.let(::segmentLabel) ?: ""}")
            }
        }

        // "Skipped sponsor · Undo".
        AnimatedVisibility(notice != null, enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut(), modifier = Modifier.align(Alignment.TopCenter).padding(top = 52.dp)) {
            val n = notice
            Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.72f)) {
                Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(Fanoos.colors.segments[model.segment.value?.category] ?: Fanoos.colors.brand))
                    Spacer(Modifier.width(8.dp))
                    Text(n?.text ?: "", color = Color.White, style = MaterialTheme.typography.labelLarge)
                    n?.undoTo?.let { to -> TextButton({ model.undoSkip(to) }) { Text("Undo", color = Fanoos.colors.brand) } }
                }
            }
        }

        if (error != null || unavailable != null) {
            IconButton(onBack, Modifier.padding(4.dp).zIndex(1f)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White) }
        }
        (error ?: unavailable?.reason)?.let { message ->
            Column(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.82f)).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Text(if (unavailable != null) "Can't play this here" else "Playback stopped", color = Color.White, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Text(message, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                if (unavailable == null || unavailable.code == "starting") {
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { if (unavailable != null) model.detail.load() else model.retry() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Try again", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
    if (sheet && detail != null) TracksSheet(model, detail) { sheet = false }
}

/**
 * The picture itself. During a transition two of these can exist for one player (the watch screen's
 * and the mini player's): the newest takes the picture, and the older one is on its way out.
 */
@OptIn(UnstableApi::class)
@Composable
fun PlayerSurface(model: WatchModel, modifier: Modifier = Modifier, captions: Boolean = true, onView: (PlayerView?) -> Unit = {}) {
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                useController = false
                setShutterBackgroundColor(AndroidColor.TRANSPARENT)
                setKeepContentOnPlayerReset(true)
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                subtitleView?.apply {
                    visibility = if (captions) android.view.View.VISIBLE else android.view.View.GONE
                    setApplyEmbeddedStyles(true)
                    setFractionalTextSize(0.0533f * 1.05f)
                    setStyle(CaptionStyleCompat(AndroidColor.WHITE, AndroidColor.argb(140, 0, 0, 0), AndroidColor.TRANSPARENT, CaptionStyleCompat.EDGE_TYPE_NONE, AndroidColor.WHITE, null))
                }
                player = model.player
                onView(this)
            }
        },
        update = { it.player = model.player },
        // Lets go of the player; the picture is only cleared if this view still had it.
        onRelease = { it.player = null; onView(null) },
        modifier = modifier,
    )
}

private fun segmentLabel(category: String) = when (category) {
    "intro" -> "intro"; "outro" -> "credits"; "preview" -> "recap"; "sponsor" -> "sponsor"; "selfpromo" -> "promo"
    "interaction" -> "reminder"; "filler" -> "filler"; "music_offtopic" -> "non-music"; else -> "segment"
}

/** The amber flame of a play button: morphs between play, pause and replay. */
@Composable
private fun PlayButton(playing: Boolean, ended: Boolean, buffering: Boolean, onClick: () -> Unit) {
    val scale by animateFloatAsState(if (playing) 0.92f else 1f, label = "playScale")
    Surface(onClick = onClick, shape = CircleShape, color = Fanoos.colors.brand, contentColor = Fanoos.colors.onBrand, modifier = Modifier.size(72.dp).graphicsLayer { scaleX = scale; scaleY = scale }) {
        Box(contentAlignment = Alignment.Center) {
            if (buffering) LoadingIndicator(Modifier.size(44.dp), color = Fanoos.colors.onBrand)
            else AnimatedContent(if (ended) 2 else if (playing) 1 else 0, transitionSpec = { (scaleIn(initialScale = 0.5f) + fadeIn()) togetherWith (scaleOut(targetScale = 0.5f) + fadeOut()) }, label = "play") { s ->
                Icon(
                    when (s) { 2 -> Icons.Rounded.Replay; 1 -> Icons.Rounded.Pause; else -> Icons.Rounded.PlayArrow },
                    if (s == 1) "Pause" else "Play", Modifier.size(40.dp),
                )
            }
        }
    }
}

/**
 * Seek bar: amber progress, buffered, skippable segments in their SponsorBlock colours and
 * chapter gaps. It thickens under the finger and shows the time (and chapter) being scrubbed to.
 */
@Composable
fun Timeline(model: WatchModel, segments: List<Segment>, chapters: List<Chapter>, onScrub: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    var position by remember { mutableLongStateOf(0L) }
    var buffered by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var scrub by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(model) {
        while (true) {
            position = model.player.currentPosition
            buffered = model.player.bufferedPosition
            duration = model.player.duration.takeIf { it > 0 && it != C.TIME_UNSET } ?: 0L
            delay(200)
        }
    }
    val brand = Fanoos.colors.brand
    val segColors = Fanoos.colors.segments
    val thick by animateDpAsState(if (scrub != null) 8.dp else 4.dp, label = "thick")
    val thumb by animateDpAsState(if (scrub != null) 9.dp else 6.dp, label = "thumb")
    val shown = scrub?.let { (it * duration).toLong() } ?: position
    val fraction = if (duration > 0) shown.toFloat() / duration else 0f
    Column {
        Box(Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.CenterStart) {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(Format.duration(shown / 1000.0), color = Color.White, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                Text(" / " + Format.duration(duration / 1000.0), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.weight(1f))
                actions()
            }
            if (scrub != null && duration > 0) {
                val chapter = chapters.lastOrNull { it.start * 1000 <= shown }?.title
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val px = with(LocalDensity.current) { maxWidth.toPx() }
                    Surface(
                        shape = RoundedCornerShape(8.dp), color = Color.Black.copy(alpha = 0.8f),
                        modifier = Modifier.offset { IntOffset(((fraction * px) - 60.dp.toPx()).coerceIn(0f, px - 120.dp.toPx()).roundToInt(), 0) }.width(120.dp),
                    ) {
                        Text(
                            listOfNotNull(Format.duration(shown / 1000.0), chapter).joinToString(" · "), color = Color.White,
                            style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Canvas(
                Modifier.weight(1f).height(24.dp).padding(horizontal = 12.dp)
                    .pointerInput(duration) {
                        detectTapGestures { o -> if (duration > 0) { model.seekTo((o.x / size.width * duration).toLong()); onScrub() } }
                    }
                    .pointerInput(duration) {
                        detectHorizontalDragGestures(
                            onDragStart = { o -> scrub = (o.x / size.width).coerceIn(0f, 1f); onScrub() },
                            onDragEnd = { scrub?.let { model.seekTo((it * duration).toLong()) }; scrub = null },
                            onDragCancel = { scrub = null },
                            onHorizontalDrag = { change, _ -> scrub = (change.position.x / size.width).coerceIn(0f, 1f); onScrub() },
                        )
                    },
            ) {
                val h = thick.toPx()
                val y = size.height / 2 - h / 2
                val r = CornerRadius(h / 2)
                fun bar(from: Float, to: Float, color: Color) {
                    if (to > from) drawRoundRect(color, Offset(from * size.width, y), Size((to - from) * size.width, h), r)
                }
                bar(0f, 1f, Color.White.copy(alpha = 0.25f))
                if (duration > 0) {
                    bar(0f, (buffered.toFloat() / duration).coerceIn(0f, 1f), Color.White.copy(alpha = 0.4f))
                    segments.forEach { s -> bar((s.start * 1000 / duration).toFloat(), (s.end * 1000 / duration).toFloat().coerceAtMost(1f), segColors[s.category] ?: brand) }
                    bar(0f, fraction.coerceIn(0f, 1f), brand)
                    // Chapter boundaries as small gaps.
                    chapters.drop(1).forEach { ch ->
                        val x = (ch.start * 1000 / duration).toFloat() * size.width
                        drawRect(Color.Black, Offset(x - 1.5f, y), Size(3f, h))
                    }
                }
                drawCircle(brand, thumb.toPx(), Offset(fraction.coerceIn(0f, 1f) * size.width, size.height / 2))
            }
        }
    }
}

/** Quality, speed, audio and subtitles, in one sheet. */
@OptIn(UnstableApi::class)
@Composable
private fun TracksSheet(model: WatchModel, detail: VideoDetail, onDismiss: () -> Unit) {
    val tracks by model.tracks.collectAsStateWithLifecycle()
    val speed by model.speed.collectAsStateWithLifecycle()
    val subtitle by model.subtitle.collectAsStateWithLifecycle()
    val source by model.source.collectAsStateWithLifecycle()
    val providerAudio by model.providerAudio.collectAsStateWithLifecycle()
    val height by model.videoHeight.collectAsStateWithLifecycle()
    val nav = app.fanoos.ui.nav.LocalNavigator.current
    val stream = detail.stream
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = Gutter).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val sources = (stream.audioTracks.firstOrNull { it.id == providerAudio }?.sources?.takeIf { it.isNotEmpty() } ?: stream.sources)
            val videoGroup = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_VIDEO }
            val heights = videoGroup?.let { g -> (0 until g.length).filter { g.isTrackSupported(it) }.map { g.getTrackFormat(it).height }.filter { it > 0 }.distinct().sortedDescending() }.orEmpty()
            if (sources.size > 1) Section("Quality") {
                sources.forEach { s -> Choice(s.label, (source ?: stream.defaultSource) == s.id) { model.chooseSource(s.id) } }
            } else if (heights.size > 1) Section("Quality${height?.let { " · now ${it}p" } ?: ""}") {
                val overridden = model.player.trackSelectionParameters.overrides.keys.any { it.type == C.TRACK_TYPE_VIDEO }
                Choice("Auto", !overridden) { model.chooseHeight(null) }
                heights.forEach { h -> Choice("${h}p", overridden && height == h) { model.chooseHeight(h) } }
            }
            Section("Speed") {
                listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { s -> Choice("${s}×".replace(".0×", "×"), speed == s) { model.setSpeed(s) } }
            }
            val versions = detail.video.episode?.versions.orEmpty()
            // Several audio tracks in one language are codecs (Opus/AAC), not choices: offer languages only.
            val streamAudio = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO && it.isSupported }
                .groupBy { it.getTrackFormat(0).language?.substringBefore('-') ?: "" }
                .map { (_, same) -> same.firstOrNull { it.isSelected } ?: same.first() }
            when {
                versions.size > 1 -> Section("Audio") {
                    versions.forEach { v ->
                        Choice(Format.language(v.audio) + if (v.original) " (original)" else "", v.id == detail.video.id) {
                            onDismiss()
                            nav.watch(detail.video.slug, v.id, model.player.currentPosition / 1000)
                        }
                    }
                }
                stream.audioTracks.size > 1 -> Section("Audio") {
                    stream.audioTracks.forEach { t -> Choice(t.label.ifBlank { Format.language(t.locale) }, (providerAudio ?: stream.audioTracks.firstOrNull { it.selected }?.id) == t.id) { model.chooseProviderAudio(t.id) } }
                }
                streamAudio.size > 1 -> Section("Audio") {
                    streamAudio.forEach { g ->
                        val f = g.getTrackFormat(0)
                        Choice(Format.language(f.language ?: "").ifBlank { f.label ?: "Track" }, g.isSelected) { model.chooseStreamAudio(g) }
                    }
                }
            }
            if (stream.subtitles.isNotEmpty()) Section("Subtitles") {
                Choice("Off", subtitle.isNullOrEmpty()) { model.chooseSubtitle("") }
                stream.subtitles.forEach { s -> Choice(WatchModel.subtitleLabel(s), subtitle == s.key) { model.chooseSubtitle(s.key) } }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(2.dp))
        // No extra row spacing: each chip's touch target already pads it above and below.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected, onClick, { Text(label) }, shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primary, selectedLabelColor = MaterialTheme.colorScheme.onPrimary),
    )
}

/**
 * Ambient mode: twice a second while playing, copy a tiny version of the video frame for the glow
 * behind the player. Protected (DRM) video can't be copied, so it gets no glow, as on the web.
 */
@Composable
private fun AmbientCapture(model: WatchModel, view: PlayerView?, enabled: Boolean) {
    val on = LocalContext.current.container.appData.state.collectAsStateWithLifecycle().value.settings.ambient
    val playing by model.playing.collectAsStateWithLifecycle()
    LaunchedEffect(view, enabled, on, playing) {
        if (!on) { model.ambientFrame.value = null; return@LaunchedEffect }
        val surface = view?.videoSurfaceView as? android.view.SurfaceView ?: return@LaunchedEffect
        if (!enabled) return@LaunchedEffect
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        var failures = 0
        while (true) {
            val holder = surface.holder.surface
            if (holder != null && holder.isValid && surface.width > 0) {
                val bitmap = android.graphics.Bitmap.createBitmap(32, 18, android.graphics.Bitmap.Config.ARGB_8888)
                val ok = kotlinx.coroutines.suspendCancellableCoroutine { cont ->
                    runCatching {
                        android.view.PixelCopy.request(surface, bitmap, { result -> if (cont.isActive) cont.resumeWith(Result.success(result == android.view.PixelCopy.SUCCESS)) }, handler)
                    }.onFailure { if (cont.isActive) cont.resumeWith(Result.success(false)) }
                }
                if (ok) { failures = 0; model.ambientFrame.value = bitmap.asImageBitmap() }
                else if (++failures >= 3) { model.ambientFrame.value = null; return@LaunchedEffect }
            }
            if (!playing) return@LaunchedEffect
            delay(500)
        }
    }
}
