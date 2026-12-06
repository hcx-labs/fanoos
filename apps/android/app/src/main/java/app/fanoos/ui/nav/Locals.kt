package app.fanoos.ui.nav

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import app.fanoos.data.Channel
import app.fanoos.data.Video
import kotlinx.serialization.Serializable

// Destinations.
@Serializable data object HomeRoute
@Serializable data object FollowingRoute
@Serializable data object SearchRoute
@Serializable data object LibraryRoute
@Serializable data object SettingsRoute
@Serializable data class WatchRoute(val backend: String, val id: String, val start: Long = 0, val origin: String = "", val poster: String? = null)
@Serializable data class ChannelRoute(val backend: String, val id: String, val origin: String = "")

/** Where screens send people. */
interface Navigator {
    fun watch(video: Video, origin: String, start: Long = 0)
    fun watch(backend: String, id: String, start: Long = 0)
    fun channel(channel: Channel, origin: String = "")
    fun channel(backend: String, id: String)
    fun search()
    fun settings()
    fun back()
}

val LocalNavigator = staticCompositionLocalOf<Navigator> { error("No navigator") }
val LocalSharedScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalNavScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

private val artworkBounds = BoundsTransform { _: Rect, _: Rect -> spring(dampingRatio = 0.86f, stiffness = 380f) }

/**
 * Artwork that flies between screens: a thumbnail in a list becomes the player's poster.
 * `key` names the same artwork on both sides ("art/<origin>/<item key>"). With `onExit` off, it only
 * flies in: leaving the screen, it goes with the screen instead.
 */
@Composable
fun Modifier.sharedArtwork(key: String, corner: Int = 14, onExit: Boolean = true): Modifier {
    val shared = LocalSharedScope.current ?: return this
    val scope = LocalNavScope.current ?: return this
    // Leaving without flying back: the artwork stays with its screen (the player shrinks into the mini player).
    if (!onExit && scope.transition.targetState == EnterExitState.PostExit) return this
    return with(shared) {
        this@sharedArtwork.sharedElement(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = scope,
            boundsTransform = artworkBounds,
            clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(corner.dp)),
        )
    }
}

/** An avatar or title that moves with its artwork (bounds only, content cross-fades). */
@Composable
fun Modifier.sharedBoundsOf(key: String): Modifier {
    val shared = LocalSharedScope.current ?: return this
    val scope = LocalNavScope.current ?: return this
    return with(shared) {
        this@sharedBoundsOf.sharedBounds(rememberSharedContentState(key), scope, boundsTransform = artworkBounds)
    }
}
