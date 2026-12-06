package app.fanoos.ui.nav

import androidx.compose.animation.AnimatedContent
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import app.fanoos.ui.player.MiniHandover
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import app.fanoos.ui.player.LocalPlayerHost
import app.fanoos.ui.player.MiniPlayer
import app.fanoos.ui.player.PlayerHost
import app.fanoos.ui.player.PlayerSurface
import app.fanoos.ui.player.WatchModel
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import app.fanoos.LocalMainActivity
import app.fanoos.container
import app.fanoos.data.Channel
import app.fanoos.data.Me
import app.fanoos.data.SessionState
import app.fanoos.data.Video
import app.fanoos.data.friendly
import app.fanoos.ui.screens.ChannelScreen
import app.fanoos.ui.screens.ConnectScreen
import app.fanoos.ui.screens.FollowingScreen
import app.fanoos.ui.screens.HomeScreen
import app.fanoos.ui.screens.LibraryScreen
import app.fanoos.ui.screens.LocalBottomPadding
import app.fanoos.ui.screens.SearchScreen
import app.fanoos.ui.screens.SettingsScreen
import app.fanoos.ui.screens.SignInScreen
import app.fanoos.ui.screens.SplashScreen
import app.fanoos.ui.screens.UnreachableScreen
import app.fanoos.ui.screens.WatchScreen
import kotlin.reflect.KClass
import kotlinx.coroutines.launch

/** Signed out, connecting, or the app: each crossfades into the next. */
@Composable
fun FanoosRoot() {
    val c = LocalContext.current.container
    val state by c.session.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { if (state is SessionState.Loading) c.session.refresh() }
    // Back in the foreground: pick up changes to the account and its services. While a service is
    // missing its details (it was restarting), keep asking, so its features (comments, sharing) appear.
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    androidx.lifecycle.compose.LifecycleStartEffect(Unit) {
        val job = scope.launch {
            c.session.refreshMe()
            repeat(30) {
                val me = (c.session.state.value as? SessionState.Ready)?.me ?: return@launch
                if (me.backends.none { it.info == null }) return@launch
                kotlinx.coroutines.delay(20_000)
                c.session.refreshMe()
            }
        }
        onStopOrDispose { job.cancel() }
    }
    AnimatedContent(
        targetState = state,
        contentKey = { it::class },
        transitionSpec = { (fadeIn(tween(420)) + scaleIn(tween(420), initialScale = 0.96f)) togetherWith fadeOut(tween(220)) },
        label = "session",
    ) { s ->
        when (s) {
            SessionState.NoServer -> ConnectScreen()
            SessionState.Loading -> SplashScreen()
            is SessionState.SignedOut -> SignInScreen(s.auth)
            is SessionState.Unreachable -> UnreachableScreen(s.message) { c.session.refresh() }
            is SessionState.Ready -> MainShell(s.me)
        }
    }
}

private data class Tab(val route: Any, val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

private val tabs = listOf(
    Tab(HomeRoute, "Home", Icons.Outlined.Home, Icons.Rounded.Home),
    Tab(FollowingRoute, "Following", Icons.Outlined.Subscriptions, Icons.Rounded.Subscriptions),
    Tab(SearchRoute, "Search", Icons.Outlined.Search, Icons.Rounded.Search),
    Tab(LibraryRoute, "Library", Icons.Outlined.VideoLibrary, Icons.Rounded.VideoLibrary),
)

private class AppNavigator(private val nav: NavHostController, private val player: PlayerHost) : Navigator {
    override fun watch(video: Video, origin: String, start: Long) = open(WatchRoute(video.slug, video.id, start, origin, video.thumbnail.ifBlank { null }))
    override fun watch(backend: String, id: String, start: Long) = open(WatchRoute(backend, id, start))
    override fun channel(channel: Channel, origin: String) = nav.navigate(ChannelRoute(channel.slug, channel.id, origin)) { leaveWatch() }
    override fun channel(backend: String, id: String) = nav.navigate(ChannelRoute(backend, id)) { leaveWatch() }
    override fun search() = tab(SearchRoute)
    override fun settings() = nav.navigate(SettingsRoute) { leaveWatch() }
    override fun back() { nav.popBackStack() }

    private fun open(route: WatchRoute) {
        // Whatever was playing stops now, not when the new screen arrives.
        player.open(route.backend, route.id, route.start)
        nav.navigate(route) { leaveWatch() }
    }

    /**
     * The watch screen is only ever the top of the back stack: going anywhere from it takes it off,
     * and its video carries on in the mini player. So there's one watch screen at most, and back
     * from it always lands on what was being browsed.
     */
    private fun NavOptionsBuilder.leaveWatch() {
        val top = nav.currentBackStackEntry?.destination ?: return
        if (top.hasRoute(WatchRoute::class)) popUpTo(top.id) { inclusive = true }
    }

    fun tab(route: Any) = nav.navigate(route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private val tabRoutes: List<KClass<*>> = listOf(HomeRoute::class, FollowingRoute::class, SearchRoute::class, LibraryRoute::class)

// Motion: tabs fade through; details rise from below; the watch screen shrinks into the mini player
// (and grows back out of it), following the back gesture.
private fun AnimatedContentTransitionScope<NavBackStackEntry>.isTabSwitch() =
    tabRoutes.any { initialState.destination.hasRoute(it) } && tabRoutes.any { targetState.destination.hasRoute(it) }

private fun NavBackStackEntry.isWatch() = destination.hasRoute(WatchRoute::class)

/** Where the mini player's picture sits, as a share of the screen. */
private val MiniOrigin = TransformOrigin(0.12f, 0.9f)

private val enter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
    when {
        isTabSwitch() -> fadeIn(tween(220, delayMillis = 70)) + scaleIn(tween(220, delayMillis = 70), initialScale = 0.96f)
        // Opened from the mini player (no thumbnail to fly in from): grow out of it.
        targetState.isWatch() && !initialState.isWatch() && targetState.toRoute<WatchRoute>().origin.isEmpty() ->
            fadeIn(tween(220)) + scaleIn(tween(320), initialScale = 0.3f, transformOrigin = MiniOrigin)
        else -> fadeIn(tween(300)) + slideInVertically(tween(380)) { it / 14 }
    }
}
private val toMini = fadeOut(tween(MiniHandover, easing = FastOutLinearInEasing)) + scaleOut(tween(MiniHandover), targetScale = 0.3f, transformOrigin = MiniOrigin)
private val exit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
    when {
        isTabSwitch() -> fadeOut(tween(90))
        initialState.isWatch() && !targetState.isWatch() -> toMini
        else -> fadeOut(tween(220)) + scaleOut(tween(300), targetScale = 0.97f)
    }
}
// Back mirrors opening: screens rise in from just below, so going back they sink a little and fade
// while the one behind settles in. Every part runs for the same fixed time.
private const val BackMillis = 300
private val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
    fadeIn(tween(BackMillis)) + scaleIn(tween(BackMillis), initialScale = 0.97f)
}
private val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
    if (initialState.isWatch()) toMini
    else fadeOut(tween(220, easing = FastOutLinearInEasing)) + slideOutVertically(tween(BackMillis)) { it / 12 }
}

@Composable
private fun MainShell(me: Me) {
    val context = LocalContext.current
    val c = context.container
    val activity = LocalMainActivity.current
    val nav = rememberNavController()
    val host: PlayerHost = viewModel { PlayerHost(context.applicationContext, c) }
    val navigator = remember(nav, host) { AppNavigator(nav, host) }
    val entry by nav.currentBackStackEntryAsState()
    val onTab = entry?.destination?.let { d -> tabRoutes.any { d.hasRoute(it) } } ?: true
    val onWatch = entry?.destination?.hasRoute(WatchRoute::class) == true
    val inPip = activity?.inPip == true
    val snackbar = remember { SnackbarHostState() }

    // Links shared to the app open what they point to.
    val shared = activity?.sharedLink
    LaunchedEffect(shared) {
        val link = shared ?: return@LaunchedEffect
        activity.sharedLink = null
        runCatching { c.api.resolve(link) }
            .onSuccess { if (it.type == "channel") navigator.channel(it.backend, it.id) else navigator.watch(it.backend, it.id, it.start?.toLong() ?: 0) }
            .onFailure { snackbar.showSnackbar(it.friendly()) }
    }

    // Leaving the watch screen keeps the video in the mini player, unless there's nothing left to play.
    LaunchedEffect(onWatch) { if (!onWatch && host.current?.resumable == false) host.close() }
    // Signing out ends playback with the rest of the session.
    DisposableEffect(host) { onDispose { if (activity?.isChangingConfigurations != true) host.close() } }
    PlaybackInBackground(host.current)

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            contentWindowInsets = WindowInsets(0),
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                Column {
                    // Not in picture-in-picture: the whole window is the video then.
                    val mini = host.current != null && !onWatch && !inPip
                    AnimatedVisibility(
                        mini,
                        enter = slideInVertically(tween(260)) { it } + fadeIn(tween(200)), exit = slideOutVertically(tween(200)) { it } + fadeOut(tween(160)),
                    ) {
                        // Keeps showing the item it had while it slides away after closing.
                        val model = remember { mutableStateOf(host.current) }.also { m -> host.current?.let { m.value = it } }.value
                        if (model != null) MiniPlayer(
                            model, shown = mini,
                            onExpand = { navigator.watch(model.backend, model.id) },
                            onClose = { host.close() },
                            modifier = if (onTab) Modifier else Modifier.navigationBarsPadding(),
                        )
                    }
                    AnimatedVisibility(onTab, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
                        ShortNavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                            tabs.forEach { tab ->
                                val selected = entry?.destination?.hasRoute(tab.route::class) == true
                                ShortNavigationBarItem(
                                    selected = selected,
                                    onClick = { navigator.tab(tab.route) },
                                    icon = { Icon(if (selected) tab.selectedIcon else tab.icon, null) },
                                    label = { Text(tab.label, maxLines = 1) },
                                    colors = ShortNavigationBarItemDefaults.colors(
                                        selectedIndicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                                        selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    ),
                                )
                            }
                        }
                    }
                }
            },
        ) { padding ->
            SharedTransitionLayout {
                CompositionLocalProvider(
                    LocalSharedScope provides this, LocalNavigator provides navigator, LocalPlayerHost provides host,
                    LocalBottomPadding provides padding.calculateBottomPadding(),
                ) {
                    NavHost(
                        nav, startDestination = HomeRoute, modifier = Modifier.fillMaxSize(),
                        enterTransition = enter, exitTransition = exit, popEnterTransition = popEnter, popExitTransition = popExit,
                    ) {
                        composable<HomeRoute> { Scoped(this) { HomeScreen(me) } }
                        composable<FollowingRoute> { Scoped(this) { FollowingScreen(me) } }
                        composable<SearchRoute> { Scoped(this) { SearchScreen(me) } }
                        composable<LibraryRoute> { Scoped(this) { LibraryScreen() } }
                        composable<SettingsRoute> { Scoped(this) { SettingsScreen(me) } }
                        composable<ChannelRoute> { e -> val r = e.toRoute<ChannelRoute>(); Scoped(this) { ChannelScreen(me, r.backend, r.id) } }
                        composable<WatchRoute> { e ->
                            val r = e.toRoute<WatchRoute>()
                            Scoped(this) { WatchScreen(me, r.backend, r.id, r.start, r.origin, r.poster) }
                        }
                    }
                }
            }
        }
        // Picture-in-picture away from the watch screen: the window shows the video, not a tiny app.
        if (inPip && !onWatch) host.current?.let { PlayerSurface(it, Modifier.fillMaxSize().background(Color.Black)) }
    }
}

/**
 * Leaving the app while something plays shrinks it to picture-in-picture, from the watch screen or
 * the mini player alike; when it can't (or once that window is closed), playback pauses.
 */
@Composable
private fun PlaybackInBackground(model: WatchModel?) {
    val activity = LocalMainActivity.current ?: return
    val playing = model?.playing?.collectAsStateWithLifecycle()?.value == true
    LaunchedEffect(playing) { activity.setPipAllowed(playing) }
    DisposableEffect(activity) { onDispose { activity.setPipAllowed(false) } }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, model) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP && !activity.inPip) model?.player?.pause() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
}

@Composable
private fun Scoped(scope: AnimatedVisibilityScope, content: @Composable () -> Unit) {
    // Each screen is an opaque card: during a back gesture the one leaving covers the one behind
    // (screens draw on the window background otherwise, and both would show at once). Its corners
    // round as it shrinks away, like the system's own back animation.
    val corner by scope.transition.animateDp({ tween(BackMillis) }, label = "corner") { if (it == EnterExitState.Visible) 0.dp else 28.dp }
    CompositionLocalProvider(LocalNavScope provides scope) {
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(corner)).background(MaterialTheme.colorScheme.background)) { content() }
    }
}

