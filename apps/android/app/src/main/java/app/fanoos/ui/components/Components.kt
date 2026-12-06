package app.fanoos.ui.components

import androidx.compose.animation.core.animateFloatAsState
import app.fanoos.ui.theme.Gutter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import app.fanoos.container
import app.fanoos.data.Channel
import app.fanoos.data.Video
import app.fanoos.ui.nav.sharedArtwork
import app.fanoos.ui.theme.Fanoos
import coil3.compose.AsyncImage

/** Absolute URL for a server path (images are proxied through Fanoos core). */
@Composable
fun rememberUrl(path: String?): String? {
    val server = LocalContext.current.container.server
    return remember(path, server.baseUrl) { server.resolve(path) }
}

/** Presses sink in slightly and spring back: the app's tactile feel. */
@Composable
fun Modifier.pressScale(interaction: MutableInteractionSource, pressed: Float = 0.96f): Modifier {
    val isPressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (isPressed) pressed else 1f, spring(dampingRatio = 0.55f, stiffness = 600f), label = "press")
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

/** A tappable card surface with press feedback and an optional long press. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.tappable(onLongClick: (() -> Unit)? = null, onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    return pressScale(interaction).combinedClickable(interactionSource = interaction, indication = null, onLongClick = onLongClick, onClick = onClick)
}

/** A warm shimmer for loading placeholders. */
@Composable
fun Modifier.shimmer(shape: androidx.compose.ui.graphics.Shape = MaterialTheme.shapes.medium): Modifier {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val x by transition.animateFloat(-1f, 2f, infiniteRepeatable(tween(1400), RepeatMode.Restart), label = "x")
    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    val light = MaterialTheme.colorScheme.surfaceContainerHighest
    return clip(shape).drawWithContent {
        drawRect(Brush.linearGradient(listOf(base, light, base), start = androidx.compose.ui.geometry.Offset(size.width * x - size.width, 0f), end = androidx.compose.ui.geometry.Offset(size.width * x, size.height)))
    }
}

@Composable
fun Badge(text: String, modifier: Modifier = Modifier, container: Color = Color.Black.copy(alpha = 0.72f), content: Color = Color.White) {
    Box(modifier.clip(RoundedCornerShape(6.dp)).background(container).padding(horizontal = 6.dp, vertical = 2.dp)) {
        Text(text, color = content, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold))
    }
}

/** The service an item comes from: a dot in its colour. */
@Composable
fun ServiceDot(color: String?, modifier: Modifier = Modifier, size: Dp = 8.dp) {
    val c = Format.cssColor(color) ?: return
    Box(modifier.size(size).clip(CircleShape).background(c))
}

/**
 * A 16:9 thumbnail: artwork, duration, live/episode badges and a progress line in amber.
 * `sharedKey` lets the artwork fly into the player.
 */
@Composable
fun Thumbnail(
    video: Video,
    modifier: Modifier = Modifier,
    progress: Float? = null,
    sharedKey: String? = null,
    corner: Dp = 14.dp,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val url = rememberUrl(video.thumbnail.ifBlank { video.poster })
    Box(modifier.aspectRatio(16f / 9f).clip(RoundedCornerShape(corner)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        AsyncImage(
            model = url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().let { if (sharedKey != null) it.sharedArtwork(sharedKey, corner.value.toInt()) else it },
        )
        Row(Modifier.align(Alignment.BottomEnd).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            when {
                video.live -> Badge("LIVE", container = MaterialTheme.colorScheme.error, content = MaterialTheme.colorScheme.onError)
                video.upcoming -> Badge("Upcoming")
                video.duration > 0 -> Badge(Format.duration(video.duration))
            }
        }
        video.episode?.label?.let { Badge(it, Modifier.align(Alignment.TopStart).padding(8.dp)) }
        if (progress != null && progress > 0f) {
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color.White.copy(alpha = 0.25f))) {
                Box(Modifier.fillMaxWidth(progress.coerceIn(0.02f, 1f)).height(4.dp).background(Fanoos.colors.brand))
            }
        }
        overlay()
    }
}

/** Round avatar, falling back to initials on a stable tint. */
@Composable
fun Avatar(url: String?, name: String, size: Dp, modifier: Modifier = Modifier) {
    val absolute = rememberUrl(url)
    Box(modifier.size(size).clip(CircleShape).background(Format.hue(name)), contentAlignment = Alignment.Center) {
        Text(Format.initials(name), color = Color.White, fontSize = (size.value * 0.38f).sp, fontWeight = FontWeight.SemiBold)
        if (absolute != null) AsyncImage(absolute, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

/** "12K views" (or "340 watching" while live). Counts are rounded: these lines are for scanning. */
private fun videoViews(video: Video): String? {
    val count = if (video.views > 0) Format.compact(video.views) else null
    return if (video.live) count?.let { "$it watching" } ?: "Live now" else count?.let { "$it ${if (video.views == 1.0) "view" else "views"}" }
}

/** "3 days ago", or when it premieres; nothing while live. */
private fun videoWhen(video: Video): String? = when {
    video.live -> null
    video.upcoming -> "Premieres ${Format.ago(video.published)}"
    else -> Format.ago(video.published).ifBlank { null }
}

/**
 * One line of details where the end matters most: "Channel · 12K views · 3 days ago". When it
 * doesn't fit (long names, large text), the start gives way and the date stays whole.
 */
@Composable
fun MetaLine(lead: String?, tail: String?, modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.bodySmall
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier) {
        if (!lead.isNullOrBlank()) Text(lead, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        if (!tail.isNullOrBlank()) Text(if (lead.isNullOrBlank()) tail else " · $tail", style = style, color = color, maxLines = 1, softWrap = false)
    }
}

/** The feed's card: full-width artwork, then avatar, title and meta. */
@Composable
fun VideoCard(
    video: Video,
    title: String,
    origin: String,
    progress: Float?,
    onClick: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
    serviceColor: String? = null,
    watched: Boolean = false,
) {
    Column(modifier.tappable(onLongClick = onMore, onClick = onClick).graphicsLayer { alpha = if (watched) 0.6f else 1f }) {
        Thumbnail(video, Modifier.fillMaxWidth(), progress = progress, sharedKey = "art/$origin/${video.key}")
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Avatar(video.channelAvatar, video.channelName, 36.dp)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp, lineHeight = 20.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ServiceDot(serviceColor, size = 7.dp)
                    if (video.channelVerified) Icon(Icons.Rounded.CheckCircle, null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    MetaLine(video.channelName, listOfNotNull(videoViews(video), videoWhen(video)).joinToString(" · "))
                }
            }
            // Nudged right so the dots line up with the page's right margin, not the button's padding.
            IconButton(onClick = onMore, modifier = Modifier.size(32.dp).offset(x = 10.dp)) {
                Icon(Icons.Rounded.MoreVert, "More", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Compact row: small artwork beside the text (Up next, search, Library). */
@Composable
fun VideoRow(
    video: Video,
    title: String,
    origin: String,
    progress: Float?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onMore: (() -> Unit)? = null,
    thumbWidth: Dp = 148.dp,
) {
    Row(modifier.fillMaxWidth().tappable(onLongClick = onMore, onClick = onClick)) {
        Thumbnail(video, Modifier.width(thumbWidth), progress = progress, sharedKey = "art/$origin/${video.key}", corner = 10.dp)
        Column(Modifier.weight(1f).padding(start = 10.dp, top = 1.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            Text(video.channelName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            MetaLine(videoViews(video), videoWhen(video))
        }
        if (onMore != null) {
            // Narrow, and nudged right so the dots sit on the page's right margin.
            IconButton(onClick = onMore, modifier = Modifier.size(width = 24.dp, height = 32.dp).offset(x = 8.dp)) {
                Icon(Icons.Rounded.MoreVert, "More", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** A card in a horizontal shelf. */
@Composable
fun ShelfCard(video: Video, title: String, origin: String, progress: Float?, onClick: () -> Unit, onMore: (() -> Unit)? = null, width: Dp = 224.dp) {
    Column(Modifier.width(width).tappable(onLongClick = onMore, onClick = onClick)) {
        Thumbnail(video, Modifier.fillMaxWidth(), progress = progress, sharedKey = "art/$origin/${video.key}")
        Spacer(Modifier.height(6.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            listOfNotNull(video.episode?.seriesTitle?.takeIf { it.isNotBlank() } ?: video.channelName, video.episode?.label).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Portrait key art for shows and movies. */
@Composable
fun PosterCard(title: String, image: String?, subtitle: String?, onClick: () -> Unit, modifier: Modifier = Modifier, badge: String? = null) {
    val url = rememberUrl(image)
    Column(modifier.tappable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
            Text(title, Modifier.align(Alignment.Center).padding(12.dp), style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (url != null) AsyncImage(url, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            badge?.let { Badge(it, Modifier.align(Alignment.TopEnd).padding(6.dp), container = Fanoos.colors.brand, content = Fanoos.colors.onBrand) }
        }
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
    }
}

/** A followed channel: avatar with an amber count of new uploads. */
@Composable
fun ChannelTile(channel: Channel, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.tappable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            Avatar(channel.avatar, channel.name, 76.dp)
            if (channel.unseen > 0) {
                Box(
                    Modifier.align(Alignment.TopEnd).clip(CircleShape).background(Fanoos.colors.brand).padding(horizontal = 6.dp, vertical = 1.dp),
                ) { Text(if (channel.unseen > 99) "99+" else "${channel.unseen}", style = MaterialTheme.typography.labelSmall, color = Fanoos.colors.onBrand, fontWeight = FontWeight.Bold) }
            }
        }
        Spacer(Modifier.height(6.dp))
        // Small enough that one-word names ("CinnamonToastKen") fit a column instead of breaking mid-word.
        Text(channel.name, style = MaterialTheme.typography.labelMedium, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
    }
}

/** A section heading in display type, with an optional action. */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, subtitle: String? = null, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (action != null && onAction != null) TextButton(onClick = onAction) { Text(action) }
    }
}

/** A titled horizontal row of items. */
@Composable
fun <T> Shelf(title: String, items: List<T>, key: (T) -> Any, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null, item: @Composable (T) -> Unit) {
    Column(modifier) {
        SectionHeader(title, Modifier.padding(horizontal = Gutter), action = action, onAction = onAction)
        Spacer(Modifier.height(8.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(items, key = key) { item(it) }
        }
    }
}

/** Empty and error states: an icon (or the lantern), a line, and what to do about it. */
@Composable
fun MessageState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    action: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(64.dp)) {
            Box(contentAlignment = Alignment.Center) {
                if (icon != null) Icon(icon, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                else LanternMark(height = 32.dp, lit = true, frame = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (action != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            Button(onClick = onAction) { Text(action) }
        }
    }
}

@Composable
fun ErrorState(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) =
    MessageState("Couldn't load this", message, modifier, icon = Icons.Rounded.CloudOff, action = "Try again", onAction = onRetry)

/** Placeholder feed cards while loading. */
@Composable
fun FeedSkeleton(count: Int = 3, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = Gutter), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        repeat(count) {
            Column {
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).shimmer())
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(36.dp).shimmer(CircleShape))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.fillMaxWidth(0.9f).height(14.dp).shimmer(RoundedCornerShape(4.dp)))
                        Box(Modifier.fillMaxWidth(0.5f).height(12.dp).shimmer(RoundedCornerShape(4.dp)))
                    }
                }
            }
        }
    }
}

/** Placeholder rows while a list of [VideoRow]s loads. */
@Composable
fun RowSkeleton(count: Int = 6, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = Gutter), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(count) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.width(148.dp).aspectRatio(16f / 9f).shimmer(RoundedCornerShape(10.dp)))
                Column(Modifier.weight(1f).padding(top = 3.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.fillMaxWidth(0.95f).height(14.dp).shimmer(RoundedCornerShape(4.dp)))
                    Box(Modifier.fillMaxWidth(0.6f).height(14.dp).shimmer(RoundedCornerShape(4.dp)))
                    Box(Modifier.fillMaxWidth(0.4f).height(12.dp).shimmer(RoundedCornerShape(4.dp)))
                }
            }
        }
    }
}
