package app.fanoos.ui.screens

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.fanoos.BuildConfig
import app.fanoos.container
import app.fanoos.data.DevicePrefs
import app.fanoos.data.Me
import app.fanoos.data.SegmentAction
import app.fanoos.data.SegmentCategories
import app.fanoos.ui.components.Avatar
import app.fanoos.ui.components.Badge
import app.fanoos.ui.components.LanternMark
import app.fanoos.ui.components.ServiceDot
import app.fanoos.ui.nav.LocalNavigator
import app.fanoos.ui.theme.Fanoos
import app.fanoos.ui.theme.Gutter
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Column(Modifier.padding(horizontal = Gutter, vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 16.dp, bottom = 6.dp))
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.padding(vertical = 4.dp)) { content() }
        }
    }
}

private val clear @Composable get() = ListItemDefaults.colors(containerColor = Color.Transparent)

/** A row's value as a text button, its label lined up with the switches' right edge. */
@Composable
private fun ValueButton(label: String, onClick: () -> Unit) {
    TextButton(onClick, contentPadding = PaddingValues(horizontal = 8.dp), modifier = Modifier.offset(x = 8.dp)) { Text(label) }
}

@Composable
private fun Toggle(title: String, description: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = description?.let { { Text(it) } },
        trailingContent = { Switch(checked, onChange) },
        colors = clear,
    )
}

@Composable
private fun <T> Choice(title: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text(title) },
        trailingContent = {
            Box {
                ValueButton(options.firstOrNull { it.first == selected }?.second ?: "") { open = true }
                DropdownMenu(open, { open = false }, shape = MaterialTheme.shapes.medium) {
                    options.forEach { (value, label) -> DropdownMenuItem({ Text(label) }, { onSelect(value); open = false }) }
                }
            }
        },
        colors = clear,
    )
}

@Composable
fun SettingsScreen(me: Me) {
    val c = LocalContext.current.container
    val nav = LocalNavigator.current
    val uri = LocalUriHandler.current
    val app by c.appData.state.collectAsStateWithLifecycle()
    val theme by c.devicePrefs.theme.collectAsStateWithLifecycle()
    val dynamic by c.devicePrefs.dynamicColor.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var confirmSignOut by remember { mutableStateOf(false) }
    val s = app.settings

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = LocalBottomPadding.current + 24.dp)) {
        item {
            Row(Modifier.padding(start = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ nav.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                Text("Settings", style = MaterialTheme.typography.headlineSmall)
            }
        }
        item {
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.padding(horizontal = Gutter, vertical = 8.dp).fillMaxWidth()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(null, me.profile.name, 48.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(me.profile.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(me.profile.email, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                            Icon(Icons.Rounded.Dns, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f))
                            Spacer(Modifier.width(6.dp))
                            Text(c.server.host, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f))
                            if (me.profile.owner) { Spacer(Modifier.width(8.dp)); Badge("Owner", container = Fanoos.colors.brand, content = Fanoos.colors.onBrand) }
                        }
                    }
                }
            }
        }
        item {
            Group("Appearance") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("Theme", style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.size(10.dp))
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        DevicePrefs.ThemeMode.entries.forEachIndexed { i, mode ->
                            SegmentedButton(theme == mode, { c.devicePrefs.setTheme(mode) }, SegmentedButtonDefaults.itemShape(i, DevicePrefs.ThemeMode.entries.size)) { Text(mode.name) }
                        }
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Toggle("Wallpaper colours", "Use Material You colours instead of the Fanoos amber.", dynamic) { c.devicePrefs.setDynamicColor(it) }
                }
            }
        }
        item {
            Group("Playback") {
                Toggle("Autoplay next", "Play the next episode or video when one ends.", s.autoplayNext) { c.appData.setSetting("autoplayNext", it) }
                Toggle("Ambient mode", "A soft glow from the video's colours behind the player.", s.ambient) { c.appData.setSetting("ambient", it) }
                Toggle("Captions", "Turn on subtitles in your language when available.", s.captions) { c.appData.setSetting("captions", it) }
                Choice("Default speed", listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).map { it to "${it}×".replace(".0×", "×") }, s.speed) { c.appData.setSetting("speed", JsonPrimitive(it)) }
                Choice("Preferred quality", listOf("auto" to "Auto", "2160p" to "2160p", "1440p" to "1440p", "1080p" to "1080p", "720p" to "720p", "480p" to "480p"), s.quality) {
                    c.appData.setSetting("quality", JsonPrimitive(it))
                }
            }
        }
        item {
            Group("Feed") {
                Toggle("Hide watched", "Leave out videos you've finished.", s.hideWatched) { c.appData.setSetting("hideWatched", it) }
                Toggle("Community titles", "Replace clickbait titles with DeArrow's community titles.", s.dearrow) { c.appData.setSetting("dearrow", it) }
                Toggle("Show dislikes", "Estimated by Return YouTube Dislike.", s.dislikes) { c.appData.setSetting("dislikes", it) }
            }
        }
        item {
            Group("Skip segments") {
                Text(
                    "SponsorBlock segments on YouTube, intros and credits on shows.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                SegmentCategories.forEach { (id, label) ->
                    ListItem(
                        headlineContent = { Text(label) },
                        leadingContent = { Surface(shape = CircleShape, color = Fanoos.colors.segments[id] ?: Color.Gray, modifier = Modifier.size(12.dp)) {} },
                        trailingContent = {
                            var open by remember { mutableStateOf(false) }
                            Box {
                                ValueButton(s.segments[id]?.label ?: "Show") { open = true }
                                DropdownMenu(open, { open = false }, shape = MaterialTheme.shapes.medium) {
                                    SegmentAction.entries.forEach { a -> DropdownMenuItem({ Text(a.label) }, { c.appData.setSegment(id, a); open = false }) }
                                }
                            }
                        },
                        colors = clear,
                    )
                }
            }
        }
        item {
            Group("Privacy") {
                Toggle("Keep watch history", "Positions and history are saved to your Fanoos account.", s.keepHistory) { c.appData.setSetting("keepHistory", it) }
                Toggle("Keep recent searches", null, s.keepSearches) { c.appData.setSetting("keepSearches", it) }
                ListItem(
                    headlineContent = { Text("Clear watch history") },
                    trailingContent = { ValueButton("Clear") { c.appData.clearHistory() } },
                    colors = clear,
                )
            }
        }
        item {
            Group("Linked accounts") {
                if (me.accounts.isEmpty()) Text("No accounts linked yet.", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                me.accounts.forEach { a ->
                    val backend = me.backends.firstOrNull { it.id == a.backendId }
                    ListItem(
                        headlineContent = { Text(a.label.ifBlank { a.name }) },
                        supportingContent = { Text(listOfNotNull(backend?.name, a.name.takeIf { a.label.isNotBlank() && it != a.label }, a.plan).joinToString(" · ")) },
                        leadingContent = { Avatar(a.avatar, a.name, 40.dp) },
                        trailingContent = {
                            if (a.needsRelink) Icon(Icons.Rounded.Warning, "Link again", tint = MaterialTheme.colorScheme.error)
                            else ServiceDot(backend?.info?.color, size = 10.dp)
                        },
                        colors = clear,
                    )
                }
                ListItem(
                    headlineContent = { Text("Manage accounts on the web") },
                    supportingContent = { Text("Linking needs the service's sign-in page in a browser.") },
                    trailingContent = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                    colors = clear,
                    modifier = Modifier.clickable { c.server.resolve("/settings")?.let(uri::openUri) },
                )
            }
        }
        item {
            Column(Modifier.padding(horizontal = Gutter, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton({ confirmSignOut = true }, Modifier.fillMaxWidth()) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Sign out")
                }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    LanternMark(height = 18.dp, frame = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(8.dp))
                    Text("fanoos ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    if (confirmSignOut) AlertDialog(
        onDismissRequest = { confirmSignOut = false },
        title = { Text("Sign out?") },
        text = { Text("Your history, Watch later and preferences stay in your Fanoos account.") },
        confirmButton = { TextButton({ confirmSignOut = false; scope.launch { c.session.signOut() } }) { Text("Sign out") } },
        dismissButton = { TextButton({ confirmSignOut = false }) { Text("Cancel") } },
    )
}
