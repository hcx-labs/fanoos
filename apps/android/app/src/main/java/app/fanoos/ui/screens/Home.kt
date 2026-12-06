package app.fanoos.ui.screens

import androidx.compose.animation.AnimatedContent
import app.fanoos.ui.theme.Gutter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsDraggedAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.fanoos.AppContainer
import app.fanoos.container
import app.fanoos.data.AppState
import app.fanoos.data.Me
import app.fanoos.data.Video
import app.fanoos.ui.components.Avatar
import app.fanoos.ui.components.Badge
import app.fanoos.ui.components.ErrorState
import app.fanoos.ui.components.FanoosLogo
import app.fanoos.ui.components.FeedSkeleton
import app.fanoos.ui.components.Format
import app.fanoos.ui.components.MessageState
import app.fanoos.ui.components.SectionHeader
import app.fanoos.ui.components.ServiceDot
import app.fanoos.ui.components.ShelfCard
import app.fanoos.ui.components.VideoCard
import app.fanoos.ui.components.rememberUrl
import app.fanoos.ui.components.shimmer
import app.fanoos.ui.components.tappable
import app.fanoos.ui.nav.LocalNavigator
import app.fanoos.ui.nav.sharedArtwork
import app.fanoos.ui.theme.Fanoos
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlin.math.absoluteValue
import java.time.Duration
import java.time.Instant

class HomeModel(private val c: AppContainer) : ScreenModel() {
    val feed = resource { c.api.feed() }
    /** Positions saved to the Fanoos account (most recent first), then those services keep themselves. */
    val resume = resource {
        val keys = c.appData.state.value.progress.keys.reversed().take(12)
        val local = c.api.videos(keys)
        val remote = runCatching { c.api.continueWatching() }.getOrDefault(emptyList())
        val seen = local.map { it.key }.toSet()
        local + remote.filter { it.key !in seen }
    }

    fun refresh() {
        feed.load(refresh = true)
        resume.load(refresh = true)
    }
}

private fun bucket(iso: String): String {
    val then = Format.parse(iso) ?: return "Earlier"
    val age = Duration.between(then, Instant.now()).toDays()
    return when {
        age < 1 -> "Today"
        age < 7 -> "This week"
        age < 30 -> "This month"
        else -> "Earlier"
    }
}

/** Saved position as a share of the video, for progress lines. */
fun progressOf(app: AppState, video: Video): Float? {
    val seconds = app.progress[video.key] ?: video.progress ?: return null
    return if (video.duration > 0) (seconds / video.duration).toFloat().coerceIn(0f, 1f) else null
}

@Composable
fun HomeScreen(me: Me) {
    val c = LocalContext.current.container
    val model: HomeModel = viewModel { HomeModel(c) }
    val nav = LocalNavigator.current
    val app by c.appData.state.collectAsStateWithLifecycle()
    val feed by model.feed.state.collectAsStateWithLifecycle()
    val resume by model.resume.state.collectAsStateWithLifecycle()
    val refreshing by model.feed.refreshing.collectAsStateWithLifecycle()
    var service by rememberSaveable { mutableStateOf("all") }
    var actionsFor by remember { mutableStateOf<Video?>(null) }
    val listState = rememberLazyListState()
    val pull = rememberPullToRefreshState()
    val dearrow = app.settings.dearrow
    val colorOf = remember(me) { me.backends.associate { it.slug to it.info?.color } }
    val showDots = me.feedBackends.size > 1

    val videos = remember(feed, app.muted, app.settings.hideWatched, app.history, app.progress, service) {
        (feed.data ?: emptyList()).filter { v ->
            v.channelKey !in app.muted &&
                (service == "all" || v.slug == service) &&
                !(app.settings.hideWatched && app.watched(v.key))
        }
    }
    val uploads = remember(videos) { videos.filter { it.episode == null } }
    val episodes = remember(videos) { videos.filter { it.episode != null } }
    val hero = remember(uploads, episodes) {
        val pool = (uploads.take(40) + episodes.take(10)).sortedByDescending { it.published }
        val seen = HashSet<String>()
        pool.filter { !it.upcoming && seen.add(it.channelKey) }.take(5)
    }
    val heroKeys = remember(hero) { hero.map { it.key }.toSet() }
    val inProgress = remember(resume, app.progress, service) {
        (resume.data ?: emptyList()).filter { (app.progress[it.key] != null || (it.progress ?: 0.0) > 0) && (service == "all" || it.slug == service) }
    }
    val grouped = remember(uploads, heroKeys) { uploads.filter { it.key !in heroKeys }.groupBy { bucket(it.published) } }
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = { model.refresh() },
        state = pull,
        indicator = {
            PullToRefreshDefaults.LoadingIndicator(state = pull, isRefreshing = refreshing, modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding())
        },
    ) {
        // The list starts below the status bar (which keeps the page's colour), so nothing scrolls
        // under the clock and the sticky headings stop beneath it.
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            item(key = "header") {
                Row(Modifier.fillMaxWidth().padding(start = Gutter, end = Gutter, top = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    FanoosLogo(height = 26.dp)
                    Spacer(Modifier.weight(1f))
                    Box(Modifier.tappable { nav.settings() }) { Avatar(null, me.profile.name, 32.dp) }
                }
            }
            if (showDots) item(key = "services") {
                LazyRow(contentPadding = PaddingValues(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                    item { ServiceChip("Everything", null, service == "all") { service = "all" } }
                    items(me.feedBackends, key = { it.slug }) { b -> ServiceChip(b.name, b.info?.color, service == b.slug) { service = b.slug } }
                }
            }
            when (val f = feed) {
                is Load.Loading -> item(key = "loading") {
                    Column {
                        Box(Modifier.padding(horizontal = Gutter).fillMaxWidth().aspectRatio(HeroAspect).shimmer(MaterialTheme.shapes.large))
                        Spacer(Modifier.height(24.dp))
                        FeedSkeleton(2)
                    }
                }
                is Load.Failed -> item(key = "error") { ErrorState(f.message, onRetry = { model.feed.load() }) }
                is Load.Ready -> {
                    if (me.inFeed.isEmpty()) item(key = "empty") {
                        val uri = LocalUriHandler.current
                        MessageState(
                            "Link an account to begin",
                            "Fanoos shows what your YouTube, Crunchyroll and Plex accounts follow. Link them in Fanoos on the web, then pull to refresh.",
                            icon = Icons.Rounded.Link,
                            action = "Open Fanoos settings",
                            onAction = { c.server.resolve("/settings")?.let(uri::openUri) },
                        )
                    } else if (videos.isEmpty()) item(key = "nothing") {
                        MessageState("All caught up", "Nothing new from the channels and shows you follow.")
                    }
                    if (hero.isNotEmpty()) item(key = "hero") {
                        HeroCarousel(hero, dearrow, app.watchLater, onPlay = { nav.watch(it, "hero") }, onLater = { c.appData.toggleWatchLater(it.key) })
                        Spacer(Modifier.height(20.dp))
                    }
                    if (inProgress.isNotEmpty()) item(key = "resume") {
                        ShelfSection("Continue watching") {
                            items(inProgress, key = { it.key }) { v ->
                                ShelfCard(v, v.displayTitle(dearrow), "resume", progressOf(app, v), onClick = { nav.watch(v, "resume") }, onMore = { actionsFor = v })
                            }
                        }
                    }
                    if (episodes.isNotEmpty()) item(key = "episodes") {
                        ShelfSection("New episodes") {
                            items(episodes.take(20), key = { it.key }) { v ->
                                ShelfCard(v, v.displayTitle(dearrow), "episodes", progressOf(app, v), onClick = { nav.watch(v, "episodes") }, onMore = { actionsFor = v })
                            }
                        }
                    }
                    for (label in listOf("Today", "This week", "This month", "Earlier")) {
                        val list = grouped[label] ?: continue
                        stickyHeader(key = "h-$label") {
                            Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(horizontal = Gutter, vertical = 8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(label, style = MaterialTheme.typography.titleLarge)
                                    Spacer(Modifier.width(8.dp))
                                    Badge("${list.size}", container = MaterialTheme.colorScheme.surfaceContainerHighest, content = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        items(list, key = { "feed-${it.key}" }) { v ->
                            VideoCard(
                                v, v.displayTitle(dearrow), "feed", progressOf(app, v),
                                onClick = { nav.watch(v, "feed") }, onMore = { actionsFor = v },
                                serviceColor = if (showDots) colorOf[v.slug] else null,
                                watched = app.watched(v.key),
                                modifier = Modifier.animateItem().padding(start = Gutter, end = Gutter, top = 4.dp, bottom = 16.dp),
                            )
                        }
                    }
                }
            }
            item(key = "end") { EndSpacer() }
        }
    }
    actionsFor?.let { v -> VideoActionsSheet(v, v.displayTitle(dearrow), "feed") { actionsFor = null } }
}

@Composable
private fun ShelfSection(title: String, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    Column(Modifier.padding(bottom = 20.dp)) {
        SectionHeader(title, Modifier.padding(horizontal = Gutter))
        Spacer(Modifier.height(8.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
fun ServiceChip(label: String, color: String?, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = if (color != null) ({ ServiceDot(color) }) else null,
        shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.secondary,
            selectedLabelColor = MaterialTheme.colorScheme.onSecondary,
        ),
    )
}

/** Wide enough to show the 16:9 artwork nearly whole, tall enough for the title and buttons over it. */
private const val HeroAspect = 1.25f

/**
 * The spotlight: the newest item from up to five channels, as cinematic cards. Pages scale
 * and the artwork drifts against the swipe (parallax); it advances on its own while left alone.
 */
@Composable
private fun HeroCarousel(videos: List<Video>, dearrow: Boolean, watchLater: List<String>, onPlay: (Video) -> Unit, onLater: (Video) -> Unit) {
    val pager = rememberPagerState { videos.size }
    val dragging by pager.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(pager.settledPage, dragging, videos.size) {
        if (dragging || videos.size < 2) return@LaunchedEffect
        delay(7000)
        pager.animateScrollToPage((pager.settledPage + 1) % videos.size, animationSpec = tween(900))
    }
    Column {
        HorizontalPager(pager, contentPadding = PaddingValues(horizontal = Gutter), pageSpacing = 8.dp, key = { videos[it].key }) { page ->
            val video = videos[page]
            val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
            val url = rememberUrl(video.thumbnail.ifBlank { video.poster })
            val later = video.key in watchLater
            Box(
                Modifier
                    .graphicsLayer {
                        val s = lerp(1f, 0.92f, offset.absoluteValue.coerceIn(0f, 1f))
                        scaleX = s; scaleY = s
                        alpha = lerp(1f, 0.6f, offset.absoluteValue.coerceIn(0f, 1f))
                    }
                    .fillMaxWidth()
                    .aspectRatio(HeroAspect)
                    .clip(MaterialTheme.shapes.large)
                    .background(Color.Black)
                    .tappable { onPlay(video) },
            ) {
                AsyncImage(
                    url, null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().sharedArtwork("art/hero/${video.key}", 20).graphicsLayer {
                        translationX = offset * size.width * 0.25f
                        scaleX = 1.12f; scaleY = 1.12f
                    },
                )
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.1f to Color.Transparent, 0.48f to Color.Black.copy(alpha = 0.68f), 1f to Color.Black.copy(alpha = 0.95f))))
                Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(video.channelAvatar, video.channelName, 24.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(video.episode?.seriesTitle?.ifBlank { null } ?: video.channelName, color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        Text("  ·  ${Format.ago(video.published)}", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelMedium)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(video.displayTitle(dearrow), color = Color.White, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        video.episode?.label?.let { Badge(it, container = Color.White.copy(alpha = 0.16f)) }
                        if (video.duration > 0) Badge(Format.duration(video.duration), container = Color.White.copy(alpha = 0.16f))
                        Format.views(video.views, video.viewsApprox).takeIf { it.isNotBlank() }?.let { Badge(it, container = Color.White.copy(alpha = 0.16f)) }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = { onPlay(video) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                            shapes = ButtonDefaults.shapes(),
                            contentPadding = PaddingValues(start = 12.dp, end = 16.dp),
                            modifier = Modifier.height(40.dp),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null)
                            Spacer(Modifier.width(4.dp))
                            Text("Watch now", style = MaterialTheme.typography.titleSmall)
                        }
                        Spacer(Modifier.width(8.dp))
                        FilledTonalIconButton(
                            onClick = { onLater(video) },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = Color.White.copy(alpha = 0.18f), contentColor = Color.White),
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.size(40.dp),
                        ) {
                            AnimatedContent(later, transitionSpec = { (scaleIn() + fadeIn()) togetherWith (scaleOut() + fadeOut()) }, label = "later") { saved ->
                                Icon(if (saved) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.PlaylistAdd, if (saved) "Saved to Watch later" else "Watch later")
                            }
                        }
                    }
                }
            }
        }
        if (videos.size > 1) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.Center) {
                repeat(videos.size) { i ->
                    val active = pager.currentPage == i
                    val width by animateDpAsState(if (active) 22.dp else 6.dp, label = "dot")
                    val alpha by animateFloatAsState(if (active) 1f else 0.35f, label = "dotAlpha")
                    Box(
                        Modifier.padding(horizontal = 3.dp).height(6.dp).width(width).clip(RoundedCornerShape(3.dp))
                            .background(if (active) Fanoos.colors.brand else MaterialTheme.colorScheme.onSurface.copy(alpha = alpha)),
                    )
                }
            }
        }
    }
}
