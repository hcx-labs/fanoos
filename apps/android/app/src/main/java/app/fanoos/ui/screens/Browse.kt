package app.fanoos.ui.screens

import androidx.compose.animation.AnimatedContent
import app.fanoos.ui.theme.Gutter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.fanoos.AppContainer
import app.fanoos.container
import app.fanoos.data.Channel
import app.fanoos.data.Me
import app.fanoos.data.SearchSection
import app.fanoos.data.Video
import app.fanoos.data.friendly
import app.fanoos.ui.components.ChannelTile
import app.fanoos.ui.components.ErrorState
import app.fanoos.ui.components.RowSkeleton
import app.fanoos.ui.components.MessageState
import app.fanoos.ui.components.PosterCard
import app.fanoos.ui.components.ServiceDot
import app.fanoos.ui.components.VideoRow
import app.fanoos.ui.nav.LocalNavigator
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * A tab's title in display type: one compact line, level with Home's logo. Screens pad their whole
 * list for the status bar rather than this title, so nothing scrolls under the clock.
 */
@Composable
fun ScreenTitle(title: String, modifier: Modifier = Modifier, inset: androidx.compose.ui.unit.Dp = Gutter, trailing: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(start = inset, end = (inset - 8.dp).coerceAtLeast(0.dp)), verticalAlignment = Alignment.CenterVertically) {
        // A fixed height, so a trailing action appearing never shifts the title.
        Spacer(Modifier.height(44.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
private fun ChipRow(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(options, key = { it.first }) { (id, label) -> ServiceChip(label, null, selected == id) { onSelect(id) } }
    }
}

// Following ----------------------------------------------------------------------------------

class FollowingModel(c: AppContainer) : ScreenModel() {
    val following = resource { c.api.following() }
}

@Composable
fun FollowingScreen(me: Me) {
    val c = LocalContext.current.container
    val model: FollowingModel = viewModel { FollowingModel(c) }
    val nav = LocalNavigator.current
    val state by model.following.state.collectAsStateWithLifecycle()
    val refreshing by model.following.refreshing.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf("channels") }
    val all = state.data ?: emptyList()
    val kinds = remember(all) {
        listOfNotNull(
            ("channels" to "Channels").takeIf { all.any { it.isChannel } },
            ("shows" to "Shows").takeIf { all.any { it.isSeries } },
            ("libraries" to "Libraries").takeIf { all.any { it.isLibrary } },
        )
    }
    LaunchedEffect(kinds) { if (kinds.isNotEmpty() && kinds.none { it.first == kind }) kind = kinds.first().first }
    val shown = remember(all, kind, filter) {
        all.filter {
            when (kind) { "shows" -> it.isSeries; "libraries" -> it.isLibrary; else -> it.isChannel } &&
                it.name.contains(filter.trim(), ignoreCase = true)
        }.sortedWith(compareByDescending<Channel> { it.unseen > 0 }.thenBy { it.name.lowercase() })
    }

    PullToRefreshBox(isRefreshing = refreshing, onRefresh = { model.following.load(refresh = true) }) {
        LazyVerticalGrid(
            columns = if (kind == "channels") GridCells.Adaptive(96.dp) else GridCells.Adaptive(112.dp),
            contentPadding = PaddingValues(start = Gutter, end = Gutter, bottom = LocalBottomPadding.current + 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    ScreenTitle("Following", inset = 0.dp)
                    SearchField(filter, { filter = it }, "Filter by name", Modifier.padding(vertical = 4.dp))
                    if (kinds.size > 1) Box(Modifier.padding(top = 2.dp)) { ChipRowFlat(kinds, kind) { kind = it } }
                }
            }
            when (val s = state) {
                is Load.Loading -> item(span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { LoadingIndicator() } }
                is Load.Failed -> item(span = { GridItemSpan(maxLineSpan) }) { ErrorState(s.message, onRetry = { model.following.load() }) }
                is Load.Ready -> {
                    if (shown.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                        MessageState(
                            if (filter.isBlank()) "Not following anything yet" else "No matches",
                            if (filter.isBlank()) "Channels and shows your linked accounts follow show up here." else "Nothing you follow is called “$filter”.",
                            icon = Icons.Rounded.Subscriptions,
                        )
                    }
                    items(shown, key = { it.key }) { ch ->
                        val open = { nav.channel(ch) }
                        if (kind == "channels") ChannelTile(ch, onClick = open, modifier = Modifier.animateItem())
                        else PosterCard(
                            ch.name, ch.poster ?: ch.avatar ?: ch.banner,
                            listOfNotNull(ch.year?.toString(), ch.videoCount?.let { "$it ${me.backend(ch.slug)?.info?.nouns?.videos ?: "items"}" }).joinToString(" · ").ifBlank { null },
                            onClick = open, badge = ch.unseen.takeIf { it > 0 }?.let { "$it new" }, modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChipRowFlat(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (id, label) -> ServiceChip(label, null, selected == id) { onSelect(id) } }
    }
}

/** A pill-shaped search field. */
@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, focus: FocusRequester? = null, onSearch: (() -> Unit)? = null) {
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    TextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Rounded.Search, null) },
        trailingIcon = { AnimatedVisibility(value.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) { IconButton({ onChange("") }) { Icon(Icons.Rounded.Close, "Clear") } } },
        singleLine = true,
        shape = CircleShape,
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh, focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide(); focusManager.clearFocus(); onSearch?.invoke() }),
        modifier = modifier.fillMaxWidth().let { if (focus != null) it.focusRequester(focus) else it },
    )
}

// Search -------------------------------------------------------------------------------------

class SearchModel(private val c: AppContainer) : ScreenModel() {
    val results = MutableStateFlow<Load<List<SearchSection>>?>(null)
    private var job: Job? = null

    fun search(query: String, type: String, onLink: (backend: String, type: String, id: String, start: Double?) -> Unit) {
        val q = query.trim()
        if (q.isEmpty()) return
        job?.cancel()
        results.value = Load.Loading
        c.appData.searched(q)
        job = viewModelScope.launch {
            // A pasted link opens what it points to.
            if (q.startsWith("http://") || q.startsWith("https://")) {
                val found = runCatching { c.api.resolve(q) }.getOrNull()
                if (found != null) {
                    results.value = null
                    onLink(found.backend, found.type, found.id, found.start)
                    return@launch
                }
            }
            results.value = try {
                Load.Ready(c.api.search(q, type = type))
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Load.Failed(e.friendly())
            }
        }
    }
}

@Composable
fun SearchScreen(me: Me) {
    val c = LocalContext.current.container
    val model: SearchModel = viewModel { SearchModel(c) }
    val nav = LocalNavigator.current
    val app by c.appData.state.collectAsStateWithLifecycle()
    val results by model.results.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf("all") }
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var actionsFor by remember { mutableStateOf<Video?>(null) }
    LaunchedEffect(Unit) { if (results == null) runCatching { focus.requestFocus() } }
    fun go() {
        focusManager.clearFocus()
        model.search(query, type) { backend, kind, id, start ->
            if (kind == "channel") nav.channel(backend, id) else nav.watch(backend, id, start?.toLong() ?: 0)
        }
    }

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = LocalBottomPadding.current + 24.dp)) {
        item(key = "title") {
            ScreenTitle("Search")
            SearchField(query, { query = it }, "Search everything, or paste a link", Modifier.padding(horizontal = Gutter, vertical = 4.dp), focus) { go() }
            Box(Modifier.padding(top = 2.dp, bottom = 4.dp)) {
                ChipRow(listOf("all" to "Everything", "video" to "Videos", "channel" to "Channels"), type) { type = it; if (results != null) go() }
            }
        }
        when (val r = results) {
            null -> {
                if (app.searches.isNotEmpty()) {
                    item(key = "recent-h") {
                        Row(Modifier.padding(start = Gutter, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Recent", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            TextButton({ c.appData.clearSearches() }) { Text("Clear") }
                        }
                    }
                    items(app.searches, key = { "recent-$it" }) { s ->
                        Row(
                            Modifier.fillMaxWidth().animateItem().clickable { query = s; go() }.padding(start = Gutter, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.History, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(12.dp))
                            Text(s, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            IconButton({ c.appData.forgetSearch(s) }, Modifier.size(44.dp)) { Icon(Icons.Rounded.Close, "Forget", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                } else item(key = "hint") {
                    MessageState("Find anything", "Search every service you've linked at once, or paste a YouTube or Crunchyroll link to open it.", icon = Icons.Rounded.Search)
                }
            }
            is Load.Loading -> item(key = "loading") { RowSkeleton(6, Modifier.padding(top = 12.dp)) }
            is Load.Failed -> item(key = "error") { ErrorState(r.message, onRetry = { go() }) }
            is Load.Ready -> {
                val sections = r.data.filter { it.channels.isNotEmpty() || it.videos.isNotEmpty() || it.error != null }
                if (sections.isEmpty()) item(key = "none") { MessageState("No results", "Nothing matched “${query.trim()}”.", icon = Icons.Rounded.Search) }
                sections.forEach { section ->
                    val backend = me.backend(section.backend)
                    item(key = "s-${section.backend}") {
                        Row(Modifier.padding(start = Gutter, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            ServiceDot(backend?.info?.color, size = 10.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(backend?.name ?: section.backend, style = MaterialTheme.typography.titleLarge)
                        }
                        section.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = Gutter)) }
                    }
                    if (section.channels.isNotEmpty()) item(key = "c-${section.backend}") {
                        LazyRow(contentPadding = PaddingValues(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                            items(section.channels, key = { it.key }) { ch ->
                                if (ch.isChannel) ChannelTile(ch, onClick = { nav.channel(ch) }, modifier = Modifier.width(96.dp))
                                else PosterCard(ch.name, ch.poster ?: ch.avatar, ch.year?.toString(), onClick = { nav.channel(ch) }, modifier = Modifier.width(112.dp))
                            }
                        }
                    }
                    items(section.videos, key = { "v-${section.backend}-${it.id}" }) { v ->
                        VideoRow(
                            v, v.displayTitle(app.settings.dearrow), "search", progressOf(app, v),
                            onClick = { nav.watch(v, "search") }, onMore = { actionsFor = v },
                            modifier = Modifier.padding(horizontal = Gutter, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
    actionsFor?.let { v -> VideoActionsSheet(v, v.displayTitle(app.settings.dearrow), "search") { actionsFor = null } }
}

// Library ------------------------------------------------------------------------------------

class LibraryModel(private val c: AppContainer) : ScreenModel() {
    val later = resource { c.api.videos(c.appData.state.value.watchLater.take(100)) }
    val history = resource { c.api.videos(c.appData.state.value.history.take(100).map { it.key }) }
}

@Composable
fun LibraryScreen() {
    val c = LocalContext.current.container
    val model: LibraryModel = viewModel { LibraryModel(c) }
    val nav = LocalNavigator.current
    val app by c.appData.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(0) }
    val later by model.later.state.collectAsStateWithLifecycle()
    val history by model.history.state.collectAsStateWithLifecycle()
    var actionsFor by remember { mutableStateOf<Video?>(null) }

    // Saved from another screen or device: fetch what isn't loaded yet.
    LaunchedEffect(app.watchLater) {
        val loaded = later.data?.map { it.key }?.toSet() ?: return@LaunchedEffect
        if (app.watchLater.any { it !in loaded }) model.later.load(refresh = true)
    }
    LaunchedEffect(app.history.firstOrNull()) {
        val loaded = history.data?.map { it.key }?.toSet() ?: return@LaunchedEffect
        if (app.history.take(100).any { it.key !in loaded }) model.history.load(refresh = true)
    }

    val laterList = remember(later, app.watchLater) { val order = app.watchLater.withIndex().associate { it.value to it.index }; (later.data ?: emptyList()).filter { it.key in order }.sortedBy { order[it.key] } }
    val historyList = remember(history, app.history) { val order = app.history.withIndex().associate { it.value.key to it.index }; (history.data ?: emptyList()).filter { it.key in order }.sortedBy { order[it.key] } }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        ScreenTitle("Library") {
            if (tab == 1 && historyList.isNotEmpty()) TextButton({ c.appData.clearHistory() }) { Text("Clear history") }
        }
        // Chips, like every other tab's filters, rather than a second tab bar.
        Row(Modifier.padding(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ServiceChip("Watch later", null, tab == 0) { tab = 0 }
            ServiceChip("History", null, tab == 1) { tab = 1 }
        }
        AnimatedContent(tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "library", modifier = Modifier.weight(1f)) { t ->
            val (state, list) = if (t == 0) later to laterList else history to historyList
            when (state) {
                is Load.Loading -> RowSkeleton(6, Modifier.padding(top = 8.dp))
                is Load.Failed -> ErrorState(state.message, onRetry = { if (t == 0) model.later.load() else model.history.load() })
                is Load.Ready -> if (list.isEmpty()) {
                    if (t == 0) MessageState("Nothing saved yet", "Long-press any video and choose Save to Watch later.", icon = Icons.AutoMirrored.Rounded.PlaylistAdd)
                    else MessageState("No history", if (app.settings.keepHistory) "Videos you watch appear here." else "Watch history is off in Settings.", icon = Icons.Rounded.History)
                } else LazyColumn(contentPadding = PaddingValues(top = 2.dp, bottom = LocalBottomPadding.current + 24.dp)) {
                    items(list, key = { it.key }) { v ->
                        val dismiss = rememberSwipeToDismissBoxState()
                        SwipeToDismissBox(
                            state = dismiss,
                            enableDismissFromStartToEnd = false,
                            onDismiss = { _ -> if (t == 0) c.appData.toggleWatchLater(v.key) else c.appData.forgetHistory(v.key) },
                            backgroundContent = {
                                Box(Modifier.fillMaxSize().padding(horizontal = Gutter).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.errorContainer), contentAlignment = Alignment.CenterEnd) {
                                    Icon(Icons.Rounded.Delete, "Remove", Modifier.padding(end = Gutter), tint = MaterialTheme.colorScheme.onErrorContainer)
                                }
                            },
                            modifier = Modifier.animateItem(),
                        ) {
                            Box(Modifier.background(MaterialTheme.colorScheme.background).padding(horizontal = Gutter, vertical = 6.dp)) {
                                VideoRow(v, v.displayTitle(app.settings.dearrow), "library", progressOf(app, v), onClick = { nav.watch(v, "library") }, onMore = { actionsFor = v })
                            }
                        }
                    }
                }
            }
        }
    }
    actionsFor?.let { v -> VideoActionsSheet(v, v.displayTitle(app.settings.dearrow), "library") { actionsFor = null } }
}
