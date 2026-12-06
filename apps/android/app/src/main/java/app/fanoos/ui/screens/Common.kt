package app.fanoos.ui.screens

import android.content.Intent
import app.fanoos.ui.theme.Gutter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.fanoos.container
import app.fanoos.data.Video
import app.fanoos.data.friendly
import app.fanoos.ui.components.Thumbnail
import app.fanoos.ui.nav.LocalNavigator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.fanoos.data.FreshFetch

/** Space the floating navigation bar covers, for scrolling content to clear it. */
val LocalBottomPadding = compositionLocalOf { 0.dp }

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ready<T>(val data: T) : Load<T>
    data class Failed(val message: String) : Load<Nothing>
}

val <T> Load<T>.data: T? get() = (this as? Load.Ready)?.data

/**
 * Something a screen loads. Refreshing keeps what's shown while the new copy loads; a failed
 * refresh keeps it too, and says so in `refreshError`.
 */
class Resource<T>(private val scope: CoroutineScope, private val fetch: suspend () -> T) {
    private val _state = MutableStateFlow<Load<T>>(Load.Loading)
    val state: StateFlow<Load<T>> = _state.asStateFlow()
    val refreshing = MutableStateFlow(false)
    val refreshError = MutableStateFlow<String?>(null)
    private var job: Job? = null

    init {
        load()
    }

    fun load(refresh: Boolean = false) {
        job?.cancel()
        val shown = _state.value is Load.Ready
        if (!refresh || !shown) _state.value = Load.Loading
        refreshing.value = refresh
        refreshError.value = null
        job = scope.launch {
            try {
                _state.value = Load.Ready(if (refresh) withContext(FreshFetch) { fetch() } else fetch())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (refresh && shown) refreshError.value = e.friendly() else _state.value = Load.Failed(e.friendly())
            } finally {
                refreshing.value = false
            }
        }
    }

    /** Change what's shown without a request (optimistic updates). */
    fun update(change: (T) -> T) {
        (_state.value as? Load.Ready)?.let { _state.value = Load.Ready(change(it.data)) }
    }
}

abstract class ScreenModel : ViewModel() {
    protected fun <T> resource(fetch: suspend () -> T) = Resource(viewModelScope, fetch)
}

/** Share a link to an item on its service, as the web app's share button does. */
fun shareVideo(context: android.content.Context, title: String, url: String) {
    val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url).putExtra(Intent.EXTRA_SUBJECT, title)
    context.startActivity(Intent.createChooser(intent, "Share"))
}

/** The service's own URL for a video ("Open on YouTube"), from the backend's info. */
@Composable
fun serviceUrl(video: Video): String? {
    val me = LocalContext.current.container.session.me ?: return null
    val template = me.backend(video.slug)?.info?.urls?.video?.takeIf { it.isNotBlank() } ?: return null
    return template.replace("{id}", video.id)
}

@Composable
private fun SheetAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        leadingContent = { Icon(icon, null) },
        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

/** Long-press actions for any video, in a bottom sheet. */
@Composable
fun VideoActionsSheet(video: Video, title: String, origin: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val c = context.container
    val nav = LocalNavigator.current
    val app by c.appData.state.collectAsStateWithLifecycle()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val link = serviceUrl(video)
    fun close(then: () -> Unit) {
        scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss(); then() }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            Row(Modifier.padding(horizontal = Gutter), verticalAlignment = Alignment.CenterVertically) {
                Thumbnail(video, Modifier.width(112.dp), corner = 10.dp)
                Spacer(Modifier.size(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(video.channelName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            SheetAction(Icons.Rounded.PlayArrow, "Play") { close { nav.watch(video, origin) } }
            val later = video.key in app.watchLater
            SheetAction(if (later) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.PlaylistAdd, if (later) "Remove from Watch later" else "Save to Watch later") {
                c.appData.toggleWatchLater(video.key); close {}
            }
            if (video.channelId.isNotBlank()) SheetAction(Icons.Rounded.AccountCircle, "Go to ${video.episode?.seriesTitle?.ifBlank { null } ?: video.channelName}") {
                close { nav.channel(video.slug, video.episode?.seriesId?.ifBlank { null } ?: video.channelId) }
            }
            if (video.key in app.progress) SheetAction(Icons.Rounded.RemoveCircleOutline, "Remove from Continue watching") {
                c.appData.forgetProgress(video.key); close {}
            }
            if (link != null) SheetAction(Icons.Rounded.Share, "Share") { close { shareVideo(context, title, link) } }
            if (video.channelId.isNotBlank()) SheetAction(Icons.Rounded.VisibilityOff, "Hide ${video.channelName}") {
                c.appData.toggleMute(video.channelKey); close {}
            }
        }
    }
}

/** Vertical breathing room at the end of a scrolling screen. */
@Composable
fun EndSpacer(extra: Dp = 24.dp) = Spacer(Modifier.height(LocalBottomPadding.current + extra))

val Arrangement.Gap16 get() = Arrangement.spacedBy(16.dp)

/** Light status-bar icons while [light] (over video or artwork); restores the theme's choice after. */
@Composable
fun LightStatusBarIcons(light: Boolean = true) {
    val activity = app.fanoos.LocalMainActivity.current ?: return
    androidx.compose.runtime.DisposableEffect(light, activity) {
        val controller = androidx.core.view.WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        val before = controller.isAppearanceLightStatusBars
        if (light) controller.isAppearanceLightStatusBars = false
        onDispose { controller.isAppearanceLightStatusBars = before }
    }
}
