package app.fanoos

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.fanoos.data.DevicePrefs
import app.fanoos.ui.nav.FanoosRoot
import app.fanoos.ui.theme.FanoosTheme

val LocalMainActivity = staticCompositionLocalOf<MainActivity?> { null }

class MainActivity : ComponentActivity() {
    /** In picture-in-picture: the watch screen shows only the video. */
    var inPip by mutableStateOf(false)
        private set

    /** A link shared to the app ("Share → Fanoos"), waiting to be opened. */
    var sharedLink by mutableStateOf<String?>(null)

    private var pipAllowed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        readShared(intent)
        val c = container
        setContent {
            val theme by c.devicePrefs.theme.collectAsStateWithLifecycle()
            val dynamic by c.devicePrefs.dynamicColor.collectAsStateWithLifecycle()
            val dark = when (theme) {
                DevicePrefs.ThemeMode.Dark -> true
                DevicePrefs.ThemeMode.Light -> false
                DevicePrefs.ThemeMode.System -> isSystemInDarkTheme()
            }
            FanoosTheme(dark = dark, dynamicColor = dynamic) {
                CompositionLocalProvider(LocalMainActivity provides this) { FanoosRoot() }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readShared(intent)
    }

    private fun readShared(intent: Intent?) {
        val text = when (intent?.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_VIEW -> intent.dataString
            else -> null
        } ?: return
        Regex("""https?://\S+""").find(text)?.value?.let { sharedLink = it }
    }

    fun setPipAllowed(allowed: Boolean) {
        pipAllowed = allowed
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { setPictureInPictureParams(pipParams().setAutoEnterEnabled(allowed).setSeamlessResizeEnabled(true).build()) }
        }
    }

    private fun pipParams() = PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9))

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (pipAllowed && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) runCatching { enterPictureInPictureMode(pipParams().build()) }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
    }

    override fun onStop() {
        super.onStop()
        container.appData.flush()
    }
}
