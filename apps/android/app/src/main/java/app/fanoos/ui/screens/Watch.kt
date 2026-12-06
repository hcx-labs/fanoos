package app.fanoos.ui.screens

import android.content.pm.ActivityInfo
import app.fanoos.ui.theme.Gutter
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.unit.sp
import androidx.compose.material3.IconButton
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.blur
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.fanoos.LocalMainActivity
import app.fanoos.container
import app.fanoos.data.Comment
import app.fanoos.data.Me
import app.fanoos.data.Video
import app.fanoos.data.friendly
import app.fanoos.ui.components.Avatar
import app.fanoos.ui.components.ErrorState
import app.fanoos.ui.components.Format
import app.fanoos.ui.components.VideoRow
import app.fanoos.ui.components.shimmer
import app.fanoos.ui.components.tappable
import app.fanoos.ui.nav.LocalNavigator
import app.fanoos.ui.player.LocalPlayerHost
import app.fanoos.ui.player.VideoPlayer
import app.fanoos.ui.player.WatchModel
import app.fanoos.ui.theme.Fanoos
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun WatchScreen(me: Me, backend: String, id: String, start: Long, origin: String, posterHint: String?) {
    val c = LocalContext.current.container
    val activity = LocalMainActivity.current
    val host = LocalPlayerHost.current
    // Remembered, so a screen on its way out keeps showing its own item rather than reopening it.
    val model: WatchModel = remember(backend, id) { host.open(backend, id, start) }
    val nav = LocalNavigator.current
    val app by c.appData.state.collectAsStateWithLifecycle()
    val load by model.detail.state.collectAsStateWithLifecycle()
    val ended by model.ended.collectAsStateWithLifecycle()
    val detail = load.data
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    var fullscreenRequested by remember { mutableStateOf(false) }
    val fullscreen = landscape || fullscreenRequested
    val inPip = activity?.inPip ?: false
    val next: Video? = detail?.let { d -> d.video.episode?.nextId?.let { nid -> d.next.firstOrNull { it.id == nid } ?: d.video.copy(id = nid, title = "Next episode") } ?: d.next.firstOrNull() }

    // Full screen: landscape, no system bars; back leaves it first.
    DisposableEffect(fullscreen, activity) {
        val window = activity?.window ?: return@DisposableEffect onDispose {}
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (fullscreen) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else controller.show(WindowInsetsCompat.Type.systemBars())
        onDispose {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    fun setFullscreen(on: Boolean) {
        fullscreenRequested = on
        activity?.requestedOrientation = if (on) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
    DisposableEffect(Unit) { onDispose { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED } }
    BackHandler(fullscreen && !inPip) { setFullscreen(false); if (landscape) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }

    LightStatusBarIcons()

    // Autoplay: count down, then the next episode or video.
    var countdown by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(ended, next, app.settings.autoplayNext) {
        countdown = null
        if (!ended || next == null || !app.settings.autoplayNext) return@LaunchedEffect
        for (s in 6 downTo 1) { countdown = s; delay(1000) }
        countdown = null
        nav.watch(next.slug, next.id)
    }

    val sharedKey = "art/$origin/$backend/$id"
    val poster = detail?.video?.thumbnail ?: posterHint
    val player: @Composable (Modifier) -> Unit = { m ->
        Box(m) {
            VideoPlayer(
                model, detail, poster, sharedKey, fullscreen, minimal = inPip,
                onFullscreen = { setFullscreen(!fullscreen); if (landscape && fullscreen) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT },
                onBack = { if (fullscreen) setFullscreen(false) else nav.back() },
                onNext = next?.let { n -> { nav.watch(n.slug, n.id) } },
                modifier = Modifier.fillMaxSize(),
            )
            AnimatedVisibility(countdown != null, enter = fadeIn() + scaleIn(initialScale = 0.9f), exit = fadeOut(), modifier = Modifier.align(Alignment.Center)) {
                UpNextCard(next, countdown ?: 0, onPlay = { next?.let { nav.watch(it.slug, it.id) } }, onCancel = { countdown = null; model.ended.value = false })
            }
        }
    }

    if (fullscreen || inPip) {
        player(Modifier.fillMaxSize().background(Color.Black))
        return
    }

    var comments by remember { mutableStateOf(false) }
    var actionsFor by remember { mutableStateOf<Video?>(null) }
    val ambient by model.ambientFrame.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    AmbientBackdrop(ambient)
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().background(if (ambient != null) Color.Transparent else Color.Black).statusBarsPadding()) {
            player(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        }
        when (val l = load) {
            is Load.Loading -> DetailsSkeleton()
            is Load.Failed -> ErrorState(l.message, onRetry = { model.detail.load() })
            is Load.Ready -> {
                val d = l.data
                val v = d.video
                val title = v.displayTitle(app.settings.dearrow)
                val nextPanel = MaterialTheme.colorScheme.surfaceContainerHigh
                LazyColumn(Modifier.fillMaxSize()) {
                    item(key = "title") {
                        Column(Modifier.padding(start = Gutter, end = Gutter, top = 10.dp, bottom = 4.dp)) {
                            v.episode?.let { e ->
                                Text(
                                    listOfNotNull(e.seriesTitle.ifBlank { null }, e.seasonTitle, e.label).joinToString(" · "),
                                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                                )
                                Spacer(Modifier.height(2.dp))
                            }
                            val community = app.settings.dearrow && !v.altTitle.isNullOrBlank()
                            var original by remember(v.key) { mutableStateOf(false) }
                            Row(verticalAlignment = Alignment.Top) {
                                Text(title, style = WatchTitle, modifier = Modifier.weight(1f))
                                if (community) {
                                    IconButton({ original = !original }, Modifier.size(28.dp).offset(x = 5.dp)) {
                                        Icon(Icons.Rounded.AutoFixHigh, "About this title", tint = if (original) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                            AnimatedVisibility(community && original) {
                                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.padding(top = 8.dp).fillMaxWidth()) {
                                    Column(Modifier.padding(12.dp)) {
                                        Text("Community title from DeArrow. The original title:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(Modifier.height(4.dp))
                                        Text(v.title, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            // Wraps rather than truncates: at large text sizes the segments drop to their own line.
                            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    listOfNotNull(Format.views(v.views, v.viewsApprox).ifBlank { null }, Format.ago(v.published).ifBlank { null }, v.rating).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                if (v.segments.isNotEmpty()) SegmentSummary(v.segments, app.settings.segments) { model.seekTo(it) }
                            }
                        }
                    }
                    item(key = "channel") {
                        Row(
                            Modifier.fillMaxWidth().clickable { nav.channel(d.channel) }.padding(horizontal = Gutter, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Avatar(d.channel.avatar ?: v.channelAvatar, d.channel.name.ifBlank { v.channelName }, 36.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(d.channel.name.ifBlank { v.channelName }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (d.channel.verified || v.channelVerified) Icon(Icons.Rounded.CheckCircle, "Verified", Modifier.padding(start = 4.dp).size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                d.channel.subscribers?.takeIf { it > 0 }?.let { Text("${Format.compact(it)} subscribers", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                        }
                    }
                    item(key = "actions") { ActionRow(me, d.video, title, app.settings.dislikes) { comments = true } }
                    if ((v.episode?.versions?.size ?: 0) > 1) item(key = "dubs") {
                        LazyRow(contentPadding = PaddingValues(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                            items(v.episode!!.versions, key = { it.id }) { ver ->
                                ServiceChip(Format.language(ver.audio), null, ver.id == v.id) {
                                    if (ver.id != v.id) { c.appData.language("audio", ver.audio); nav.watch(v.slug, ver.id, model.player.currentPosition / 1000) }
                                }
                            }
                        }
                    }
                    item(key = "description") { Description(v) { ms -> model.seekTo(ms) } }
                    if (d.next.isNotEmpty()) {
                        // Up next sits on its own raised panel, apart from the video's details. No drag handle:
                        // it scrolls with the page, and a handle would promise a sheet that isn't there.
                        item(key = "next-h") {
                            Row(
                                Modifier.padding(top = 4.dp).fillMaxWidth()
                                    .background(nextPanel, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                                    .padding(start = Gutter, end = Gutter, top = 12.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(if (v.episode != null) "More episodes" else "Up next", style = MaterialTheme.typography.titleMedium, modifier = Modifier.alignByBaseline())
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (v.episode != null) "From this show" else "This channel, then channels you follow",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.alignByBaseline(),
                                )
                            }
                        }
                        items(d.next, key = { "n-${it.key}" }) { n ->
                            VideoRow(
                                n, n.displayTitle(app.settings.dearrow), "next", progressOf(app, n),
                                onClick = { nav.watch(n, "next") }, onMore = { actionsFor = n },
                                modifier = Modifier.background(nextPanel).padding(horizontal = Gutter, vertical = 6.dp),
                            )
                        }
                    }
                    item(key = "end") {
                        Spacer(Modifier.fillMaxWidth().then(if (d.next.isNotEmpty()) Modifier.background(nextPanel) else Modifier).navigationBarsPadding().height(20.dp))
                    }
                }
                if (comments) CommentsSheet(v) { comments = false }
            }
        }
    }
    }
    actionsFor?.let { v -> VideoActionsSheet(v, v.displayTitle(app.settings.dearrow), "next") { actionsFor = null } }
}

@Composable
private fun UpNextCard(next: Video?, seconds: Int, onPlay: () -> Unit, onCancel: () -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = Color.Black.copy(alpha = 0.8f), contentColor = Color.White) {
        Column(Modifier.padding(20.dp).width(260.dp)) {
            Text("Up next in $seconds", style = MaterialTheme.typography.labelLarge, color = Fanoos.colors.brand)
            Spacer(Modifier.height(4.dp))
            Text(next?.displayTitle(true) ?: "", style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(12.dp))
            LinearWavyProgressIndicator(progress = { (6 - seconds + 1) / 6f }, color = Fanoos.colors.brand, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onPlay, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)) { Text("Play now") }
                TextButton(onCancel) { Text("Cancel", color = Color.White) }
            }
        }
    }
}

/** Like/dislike (as the default account), Watch later and Share, in a row of tonal pills. */
@Composable
private fun ActionRow(me: Me, video: Video, title: String, showDislikes: Boolean, onComments: () -> Unit) {
    val context = LocalContext.current
    val c = context.container
    val app by c.appData.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val backend = me.backend(video.slug)
    val account = me.accountsOn(video.slug).firstOrNull { it.canWrite }
    val canRate = backend?.can("ratings") == true && account != null
    var rating by remember(video.key) { mutableStateOf("none") }
    var likes by remember(video.key) { mutableStateOf(video.likes ?: 0.0) }
    LaunchedEffect(video.key, canRate) { if (canRate) rating = runCatching { c.api.rating(account!!.id, video.id) }.getOrDefault("none") }
    fun rate(r: String) {
        val prev = rating
        val next = if (rating == r) "none" else r
        rating = next
        likes += (if (next == "like") 1 else 0) - (if (prev == "like") 1 else 0)
        scope.launch { runCatching { c.api.rate(account!!.id, video.id, next) }.onFailure { rating = prev } }
    }
    val link = serviceUrl(video)
    LazyRow(contentPadding = PaddingValues(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
        if (video.likes != null || canRate) item {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.height(ActionHeight)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.fillMaxHeight().clickable(enabled = canRate) { rate("like") }.padding(start = 12.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        AnimatedContent(rating == "like", transitionSpec = { scaleIn() togetherWith scaleOut() }, label = "like") { on ->
                            Icon(if (on) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp, "Like", tint = if (on) Fanoos.colors.like else MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
                        }
                        if (likes > 0) { Spacer(Modifier.width(6.dp)); Text(Format.compact(likes), style = MaterialTheme.typography.labelLarge) }
                    }
                    if (showDislikes || canRate) {
                        VerticalDivider(Modifier.height(18.dp))
                        Row(Modifier.fillMaxHeight().clickable(enabled = canRate) { rate("dislike") }.padding(start = 10.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (rating == "dislike") Icons.Rounded.ThumbDown else Icons.Outlined.ThumbDown, "Dislike", tint = if (rating == "dislike") Fanoos.colors.dislike else MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
                            video.dislikes?.takeIf { showDislikes && it > 0 }?.let { Spacer(Modifier.width(6.dp)); Text(Format.compact(it), style = MaterialTheme.typography.labelLarge) }
                        }
                    }
                }
            }
        }
        item {
            val saved = video.key in app.watchLater
            ActionPill({ c.appData.toggleWatchLater(video.key) }, if (saved) "Saved" else "Watch later") {
                AnimatedContent(saved, transitionSpec = { (scaleIn() + fadeIn()) togetherWith (scaleOut() + fadeOut()) }, label = "save") { s ->
                    Icon(if (s) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.PlaylistAdd, null, Modifier.size(18.dp))
                }
            }
        }
        if (backend?.can("comments") == true) item {
            ActionPill(onComments, video.commentCount?.takeIf { it > 0 }?.let { "${Format.compact(it)} comments" } ?: "Comments") {
                Icon(Icons.AutoMirrored.Rounded.Comment, null, Modifier.size(18.dp))
            }
        }
        if (link != null) item {
            ActionPill({ shareVideo(context, title, link) }, "Share") { Icon(Icons.Rounded.Share, null, Modifier.size(18.dp)) }
        }
    }
}

/** Compact, so the row reads as one strip of actions rather than a line of buttons. */
private val ActionHeight = 36.dp

/** The watch page's title: the display face, a size down from section headings so long titles stay to two or three lines. */
private val WatchTitle @Composable get() = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, lineHeight = 23.sp)

@Composable
private fun ActionPill(onClick: () -> Unit, label: String, icon: @Composable () -> Unit) {
    FilledTonalButton(onClick, shapes = ButtonDefaults.shapes(), contentPadding = PaddingValues(start = 12.dp, end = 14.dp), modifier = Modifier.height(ActionHeight)) {
        icon()
        Spacer(Modifier.width(6.dp))
        Text(label)
    }
}

/** Description card: a teaser that opens to the full text and the chapters (tap to jump). */
@Composable
private fun Description(video: Video, onSeek: (Long) -> Unit) {
    var open by remember(video.key) { mutableStateOf(false) }
    if (video.description.isBlank() && video.chapters.isEmpty()) return
    Surface(
        onClick = { open = !open },
        shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.padding(horizontal = Gutter, vertical = 10.dp).fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp).animateContentSize()) {
            Text(
                if (open) video.description else Format.teaser(video.description),
                style = MaterialTheme.typography.bodyMedium, maxLines = if (open) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
            )
            if (open && video.chapters.isNotEmpty()) {
                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                Text("Chapters", style = MaterialTheme.typography.titleSmall)
                video.chapters.forEach { ch ->
                    Row(Modifier.fillMaxWidth().clickable { onSeek((ch.start * 1000).toLong()) }.padding(vertical = 8.dp)) {
                        Text(Format.duration(ch.start), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(64.dp))
                        Text(ch.title, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Text(if (open) "Show less" else "Show more", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun DetailsSkeleton() {
    Column(Modifier.padding(horizontal = Gutter, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.fillMaxWidth(0.9f).height(20.dp).shimmer())
        Box(Modifier.fillMaxWidth(0.5f).height(12.dp).shimmer())
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).shimmer(CircleShape))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.fillMaxWidth(0.4f).height(16.dp).shimmer())
        }
        Box(Modifier.fillMaxWidth().height(36.dp).shimmer(CircleShape))
        Box(Modifier.fillMaxWidth().height(80.dp).shimmer(MaterialTheme.shapes.medium))
    }
}

/** Comments, with Top / Newest and replies, in a tall sheet. */
@Composable
private fun CommentsSheet(video: Video, onDismiss: () -> Unit) {
    val c = LocalContext.current.container
    var sort by remember { mutableStateOf("top") }
    val comments = remember { mutableStateListOf<Comment>() }
    var next by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var count by remember { mutableStateOf<Double?>(null) }
    val scope = rememberCoroutineScope()
    fun load(reset: Boolean) {
        loading = true
        scope.launch {
            try {
                val page = c.api.comments(video.slug, video.id, sort, if (reset) null else next)
                if (reset) comments.clear()
                comments.addAll(page.comments)
                next = page.next
                count = page.count ?: count
                error = null
            } catch (e: Exception) {
                error = e.friendly()
            } finally {
                loading = false
            }
        }
    }
    LaunchedEffect(sort) { load(reset = true) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Row(Modifier.padding(horizontal = Gutter), verticalAlignment = Alignment.CenterVertically) {
            Text(count?.let { "${Format.compact(it)} comments" } ?: "Comments", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            ServiceChip("Top", null, sort == "top") { sort = "top" }
            Spacer(Modifier.width(8.dp))
            ServiceChip("Newest", null, sort == "new") { sort = "new" }
        }
        LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(Gutter)) {
            items(comments, key = { it.id }) { cm -> CommentItem(video, cm) }
            item {
                Box(Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(), contentAlignment = Alignment.Center) {
                    when {
                        loading -> LoadingIndicator()
                        error != null -> TextButton({ load(comments.isEmpty()) }) { Text("$error Try again") }
                        next != null -> TextButton({ load(false) }) { Text("More comments") }
                        comments.isEmpty() -> Text("No comments yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentItem(video: Video, comment: Comment, depth: Int = 0) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    var replies by remember { mutableStateOf<List<Comment>?>(null) }
    var loading by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = (depth * 8).dp)) {
        Avatar(comment.avatar, comment.author, if (depth > 0) 28.dp else 36.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (comment.pinned) Icon(Icons.Rounded.PushPin, "Pinned", Modifier.size(14.dp).padding(end = 4.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    comment.author, style = MaterialTheme.typography.labelLarge,
                    color = if (comment.byCreator) Fanoos.colors.brand else MaterialTheme.colorScheme.onSurface,
                )
                Text("  ${comment.publishedText}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(2.dp))
            Text(comment.text, style = MaterialTheme.typography.bodyMedium)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                Icon(Icons.Outlined.ThumbUp, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                if (comment.likes > 0) Text(" ${Format.compact(comment.likes)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (comment.hearted) Icon(Icons.Rounded.Favorite, "Hearted by the creator", Modifier.padding(start = 10.dp).size(14.dp), tint = MaterialTheme.colorScheme.error)
            }
            val token = comment.replies
            if (comment.replyCount > 0 && token != null && replies == null) {
                TextButton({
                    loading = true
                    scope.launch { replies = runCatching { c.api.replies(video.slug, token).comments }.getOrDefault(emptyList()); loading = false }
                }, contentPadding = PaddingValues(0.dp)) {
                    if (loading) LoadingIndicator(Modifier.size(20.dp)) else Text("${comment.replyCount} ${if (comment.replyCount == 1) "reply" else "replies"}")
                }
            }
            AnimatedVisibility(replies != null, enter = fadeIn() + slideInVertically(), exit = fadeOut() + slideOutVertically()) {
                Column { replies?.forEach { CommentItem(video, it, depth + 1) } }
            }
        }
    }
}


/**
 * The ambient glow: the video's colours, blurred and faded, behind the player and the top of the
 * page. Frames cross-fade, so the light drifts with the picture rather than flickering.
 */
@Composable
private fun AmbientBackdrop(frame: androidx.compose.ui.graphics.ImageBitmap?) {
    val dark = app.fanoos.ui.theme.Fanoos.colors.dark
    val strength by androidx.compose.animation.core.animateFloatAsState(if (frame != null) (if (dark) 0.75f else 0.45f) else 0f, tween(800), label = "ambient")
    if (strength == 0f) return
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val height = (config.screenWidthDp * 9f / 16f).dp + 360.dp
    androidx.compose.animation.Crossfade(frame, animationSpec = tween(500), label = "frame") { f ->
        if (f == null) return@Crossfade
        androidx.compose.foundation.Canvas(
            Modifier.fillMaxWidth().height(height)
                .graphicsLayer {
                    alpha = strength
                    scaleX = 1.15f
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                }
                .blur(72.dp, androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded)
                .drawWithContent {
                    drawContent()
                    // Fade out downwards into the page.
                    drawRect(
                        Brush.verticalGradient(0f to Color.Black, 0.45f to Color.Black.copy(alpha = 0.8f), 1f to Color.Transparent),
                        blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                    )
                },
        ) {
            drawImage(
                f, dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()),
                filterQuality = androidx.compose.ui.graphics.FilterQuality.Low,
            )
        }
    }
}

/**
 * SponsorBlock and intro/credits segments in one short line beside the views: a dot per kind and the
 * time skipped. Tap for the list; tap a segment to jump to it.
 */
@Composable
private fun SegmentSummary(segments: List<app.fanoos.data.Segment>, actions: Map<String, app.fanoos.data.SegmentAction>, onSeek: (Long) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val colors = app.fanoos.ui.theme.Fanoos.colors.segments
    val names = app.fanoos.data.SegmentCategories.toMap()
    val total = segments.sumOf { it.end - it.start }
    val skipped = segments.filter { actions[it.category] == app.fanoos.data.SegmentAction.Skip }.sumOf { it.end - it.start }
    Box {
        Row(
            Modifier.clip(CircleShape).clickable { open = true }.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            segments.map { it.category }.distinct().forEach { kind ->
                Box(Modifier.size(7.dp).clip(CircleShape).background(colors[kind] ?: MaterialTheme.colorScheme.primary))
            }
            Text(
                if (skipped > 0) "${Format.duration(skipped)} skipped" else "${Format.duration(total)} marked",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 3.dp),
            )
        }
        androidx.compose.material3.DropdownMenu(open, { open = false }, shape = MaterialTheme.shapes.medium) {
            segments.sortedBy { it.start }.forEach { seg ->
                val verb = when (actions[seg.category]) {
                    app.fanoos.data.SegmentAction.Skip -> "skipped"
                    app.fanoos.data.SegmentAction.Mute -> "muted"
                    else -> null
                }
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(names[seg.category] ?: seg.category, style = MaterialTheme.typography.bodyMedium) },
                    leadingIcon = { Box(Modifier.size(8.dp).clip(CircleShape).background(colors[seg.category] ?: MaterialTheme.colorScheme.primary)) },
                    trailingIcon = {
                        Text(
                            listOfNotNull("${Format.duration(seg.start)}–${Format.duration(seg.end)}", verb).joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    onClick = { open = false; onSeek((seg.start * 1000).toLong()) },
                    contentPadding = PaddingValues(horizontal = 12.dp),
                )
            }
        }
    }
}
