package app.fanoos.ui.screens

import androidx.compose.animation.AnimatedContent
import app.fanoos.ui.theme.Gutter
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.fanoos.AppContainer
import app.fanoos.container
import app.fanoos.data.ChannelPage
import app.fanoos.data.Me
import app.fanoos.data.Video
import app.fanoos.data.friendly
import app.fanoos.ui.components.Avatar
import app.fanoos.ui.components.ErrorState
import app.fanoos.ui.components.Format
import app.fanoos.ui.components.MessageState
import app.fanoos.ui.components.PosterCard
import app.fanoos.ui.components.VideoCard
import app.fanoos.ui.components.VideoRow
import app.fanoos.ui.components.rememberUrl
import app.fanoos.ui.nav.LocalNavigator
import app.fanoos.ui.theme.Fanoos
import coil3.compose.AsyncImage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class ChannelModel(private val c: AppContainer, val backend: String, val id: String) : ScreenModel() {
    val section = MutableStateFlow<String?>(null)
    val page = resource { c.api.channel(backend, id, section.value) }
    val more = MutableStateFlow<List<Video>>(emptyList())
    val next = MutableStateFlow<String?>(null)
    val loadingMore = MutableStateFlow(false)
    val followers = MutableStateFlow<Set<String>>(emptySet())

    init {
        viewModelScope.launch { followers.value = runCatching { c.api.followers(backend, id).toSet() }.getOrDefault(emptySet()) }
    }

    fun select(s: String) {
        section.value = s
        more.value = emptyList(); next.value = null
        page.load()
    }

    fun loadMore(cursor: String) {
        if (loadingMore.value) return
        loadingMore.value = true
        viewModelScope.launch {
            runCatching { c.api.channel(backend, id, section.value, cursor) }.onSuccess { p ->
                more.value = more.value + p.videos
                next.value = p.next ?: ""
            }
            loadingMore.value = false
        }
    }

    suspend fun follow(accountId: String, on: Boolean) {
        followers.value = if (on) followers.value + accountId else followers.value - accountId
        try {
            c.api.follow(accountId, id, on)
        } catch (e: Exception) {
            followers.value = if (on) followers.value - accountId else followers.value + accountId
            throw e
        }
    }
}

@Composable
fun ChannelScreen(me: Me, backend: String, id: String) {
    val c = LocalContext.current.container
    val model: ChannelModel = viewModel(key = "$backend/$id") { ChannelModel(c, backend, id) }
    val nav = LocalNavigator.current
    val app by c.appData.state.collectAsStateWithLifecycle()
    val state by model.page.state.collectAsStateWithLifecycle()
    val more by model.more.collectAsStateWithLifecycle()
    val nextCursor by model.next.collectAsStateWithLifecycle()
    val loadingMore by model.loadingMore.collectAsStateWithLifecycle()
    val followers by model.followers.collectAsStateWithLifecycle()
    val section by model.section.collectAsStateWithLifecycle()
    val grid = rememberLazyGridState()
    var actionsFor by remember { mutableStateOf<Video?>(null) }
    val scope = rememberCoroutineScope()
    var followError by remember { mutableStateOf<String?>(null) }
    val page = state.data
    val videos = remember(page, more) { (page?.videos ?: emptyList()) + more }
    val cursor = if (nextCursor == "") null else nextCursor ?: page?.next
    val isShow = page?.channel?.isSeries == true || page?.sections?.isNotEmpty() == true
    val backendInfo = me.backend(backend)

    // Infinite scroll: fetch the next batch near the end.
    LaunchedEffect(grid, cursor) {
        snapshotFlow { grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { last ->
            if (cursor != null && last >= grid.layoutInfo.totalItemsCount - 6) model.loadMore(cursor)
        }
    }
    val scrolled by remember { derivedStateOf { grid.firstVisibleItemIndex > 0 || grid.firstVisibleItemScrollOffset > 400 } }

    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = if (page?.channels?.isNotEmpty() == true && videos.isEmpty()) GridCells.Adaptive(112.dp) else GridCells.Adaptive(340.dp),
            state = grid,
            contentPadding = PaddingValues(bottom = LocalBottomPadding.current + 24.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            when (val s = state) {
                is Load.Loading -> item(span = { GridItemSpan(maxLineSpan) }, key = "header") { Box(Modifier.fillMaxWidth().padding(top = 160.dp), contentAlignment = Alignment.Center) { LoadingIndicator() } }
                is Load.Failed -> item(span = { GridItemSpan(maxLineSpan) }, key = "header") { Box(Modifier.statusBarsPadding().padding(top = 56.dp)) { ErrorState(s.message, onRetry = { model.page.load() }) } }
                is Load.Ready -> {
                    val ch = s.data.channel
                    item(span = { GridItemSpan(maxLineSpan) }, key = "header") {
                        ChannelHeader(s.data, grid.firstVisibleItemScrollOffset.takeIf { grid.firstVisibleItemIndex == 0 } ?: 0)
                    }
                    item(span = { GridItemSpan(maxLineSpan) }, key = "actions") {
                        val accounts = me.accountsOn(backend).filter { it.canWrite }
                        val canFollow = backendInfo?.can("follow") == true && accounts.isNotEmpty() && ch.isChannel
                        val following = followers.isNotEmpty()
                        Column(Modifier.padding(horizontal = Gutter)) {
                            if (canFollow || followers.isNotEmpty()) {
                                val nouns = backendInfo?.info?.nouns
                                AnimatedContent(following, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "follow") { on ->
                                    if (on) FilledTonalButton(
                                        onClick = { if (canFollow) scope.launch { runCatching { model.follow(followers.first(), false) }.onFailure { followError = it.friendly() } } },
                                        shapes = ButtonDefaults.shapes(),
                                    ) { Icon(Icons.Rounded.Check, null); Spacer(Modifier.width(8.dp)); Text(nouns?.following ?: "Following") }
                                    else Button(
                                        onClick = { scope.launch { runCatching { model.follow(accounts.first().id, true) }.onFailure { followError = it.friendly() } } },
                                        enabled = canFollow,
                                        shapes = ButtonDefaults.shapes(),
                                    ) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(8.dp)); Text(nouns?.follow ?: "Follow") }
                                }
                                followError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                            }
                            ch.description?.takeIf { it.isNotBlank() }?.let { d ->
                                var open by remember { mutableStateOf(false) }
                                Text(
                                    d, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = if (open) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 12.dp).animateContentSize().clickableNoRipple { open = !open },
                                )
                            }
                            if (s.data.sections.size > 1) {
                                Spacer(Modifier.height(16.dp))
                                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(s.data.sections.size) { i ->
                                        val sec = s.data.sections[i]
                                        ServiceChip(sec.label + (sec.count?.let { " · $it" } ?: ""), null, (section ?: s.data.section) == sec.id) { model.select(sec.id) }
                                    }
                                }
                            }
                            Spacer(Modifier.height(16.dp))
                        }
                    }
                    if (s.data.channels.isNotEmpty()) {
                        items(s.data.channels, key = { "ch-${it.key}" }) { sub ->
                            PosterCard(sub.name, sub.poster ?: sub.avatar, sub.year?.toString(), onClick = { nav.channel(sub) }, modifier = Modifier.padding(horizontal = 4.dp))
                        }
                    }
                    if (videos.isEmpty() && s.data.channels.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { MessageState("Nothing here yet", "No ${backendInfo?.info?.nouns?.videos ?: "videos"} to show.") }
                    items(videos, key = { "v-${it.key}" }) { item ->
                        // Listings omit the uploader's avatar; it's this channel's.
                        val v = if (item.channelAvatar == null && item.channelId == ch.id) item.copy(channelAvatar = ch.avatar) else item
                        val title = v.displayTitle(app.settings.dearrow)
                        if (isShow) VideoRow(v, title, "channel", progressOf(app, v), onClick = { nav.watch(v, "channel") }, onMore = { actionsFor = v }, modifier = Modifier.padding(horizontal = Gutter, vertical = 8.dp))
                        else VideoCard(v, title, "channel", progressOf(app, v), onClick = { nav.watch(v, "channel") }, onMore = { actionsFor = v }, watched = app.watched(v.key), modifier = Modifier.padding(horizontal = Gutter, vertical = 12.dp))
                    }
                    if (loadingMore) item(span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { LoadingIndicator() } }
                }
            }
        }
        LightStatusBarIcons(!scrolled && page?.channel?.banner != null)
        // Once the banner scrolls away, the status bar gets a backdrop so titles never run under it.
        androidx.compose.animation.AnimatedVisibility(scrolled, enter = androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.fadeOut()) {
            Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background.copy(alpha = 0.94f)).statusBarsPadding())
        }
        // Back button floats over the banner, gaining a backdrop once scrolled.
        FilledTonalIconButton(
            onClick = { nav.back() },
            modifier = Modifier.statusBarsPadding().padding(12.dp),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = if (scrolled) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Black.copy(alpha = 0.4f),
                contentColor = if (scrolled) MaterialTheme.colorScheme.onSurface else Color.White,
            ),
        ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
    }
    actionsFor?.let { v -> VideoActionsSheet(v, v.displayTitle(app.settings.dearrow), "channel") { actionsFor = null } }
}

@Composable
private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    return clickable(interactionSource = interaction, indication = null, onClick = onClick)
}

/** Pulls content up over what's above it, and gives that space back to what follows (an offset would leave a gap). */
private fun Modifier.overlapAbove(by: androidx.compose.ui.unit.Dp) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val shift = by.roundToPx()
    layout(placeable.width, (placeable.height - shift).coerceAtLeast(0)) { placeable.place(0, -shift) }
}

/** Banner with parallax, the avatar or poster overlapping it, and the name in display type. */
@Composable
private fun ChannelHeader(page: ChannelPage, scroll: Int) {
    val ch = page.channel
    val banner = rememberUrl(ch.banner ?: ch.poster ?: page.videos.firstOrNull()?.thumbnail)
    val tall = ch.isSeries || ch.isLibrary
    Column {
        Box(Modifier.fillMaxWidth().aspectRatio(if (tall) 1.3f else 2.2f)) {
            AsyncImage(
                banner, null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().graphicsLayer { translationY = scroll * 0.45f; alpha = 1f - (scroll / 900f).coerceIn(0f, 0.6f) },
            )
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.35f), 0.4f to Color.Transparent, 1f to MaterialTheme.colorScheme.background)))
        }
        Row(Modifier.padding(horizontal = Gutter).overlapAbove(36.dp).padding(bottom = 10.dp), verticalAlignment = Alignment.Bottom) {
            if (!tall) {
                Box(Modifier.size(84.dp).background(MaterialTheme.colorScheme.background, CircleShape).padding(4.dp)) { Avatar(ch.avatar, ch.name, 76.dp) }
                Spacer(Modifier.width(14.dp))
            }
            Column(Modifier.weight(1f).padding(bottom = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(ch.name, style = MaterialTheme.typography.headlineMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (ch.verified) Icon(Icons.Rounded.CheckCircle, "Verified", Modifier.padding(start = 6.dp).size(18.dp), tint = Fanoos.colors.brand)
                }
                Text(
                    listOfNotNull(ch.handle, ch.subscribers?.takeIf { it > 0 }?.let { "${Format.compact(it)} subscribers" }, ch.year?.toString(), ch.videoCount?.let { "$it items" }).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
