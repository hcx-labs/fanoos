package app.fanoos.data

import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

sealed interface SessionState {
    /** No server chosen yet: the connect screen. */
    data object NoServer : SessionState
    data object Loading : SessionState
    data class SignedOut(val auth: AuthConfig = AuthConfig()) : SessionState
    data class Unreachable(val message: String) : SessionState
    data class Ready(val me: Me) : SessionState
}

class SessionRepository(
    private val api: Api,
    private val server: Server,
    private val cookies: PersistentCookieJar,
    private val appData: AppDataStore,
) {
    private val _state = MutableStateFlow<SessionState>(if (server.baseUrl == null) SessionState.NoServer else SessionState.Loading)
    val state: StateFlow<SessionState> = _state.asStateFlow()
    private var dataFor: String? = null

    val me: Me? get() = (_state.value as? SessionState.Ready)?.me

    /**
     * Fetch the account and its services again without leaving the app (back in the foreground, or a
     * service that was restarting: its features and links arrive empty until it answers).
     */
    suspend fun refreshMe() {
        val current = _state.value as? SessionState.Ready ?: return
        val fresh = runCatching { api.me() }.getOrNull() ?: return
        if (fresh != current.me && _state.value is SessionState.Ready) _state.value = SessionState.Ready(fresh)
    }

    suspend fun refresh() {
        if (server.baseUrl == null) {
            _state.value = SessionState.NoServer
            return
        }
        try {
            val me = api.me()
            if (dataFor != me.profile.id) {
                appData.load()
                dataFor = me.profile.id
            }
            _state.value = SessionState.Ready(me)
        } catch (e: ApiException) {
            if (e.unauthenticated) {
                val auth = runCatching { api.probe(server.baseUrl!!) }.getOrDefault(AuthConfig())
                _state.value = SessionState.SignedOut(auth)
            } else {
                _state.value = SessionState.Unreachable(e.friendly())
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            _state.value = SessionState.Unreachable(e.friendly())
        }
    }

    /** Turn what someone typed into a server URL: https by default, no path. */
    fun parseAddress(input: String): HttpUrl? {
        val trimmed = input.trim().trimEnd('/')
        if (trimmed.isEmpty()) return null
        val withScheme = if ("://" in trimmed) trimmed else {
            val local = trimmed.startsWith("localhost") || trimmed.startsWith("10.") || trimmed.startsWith("192.168.") || trimmed.startsWith("127.") || trimmed.endsWith(".local") || Regex("""^[\d.]+(:\d+)?$""").matches(trimmed)
            "${if (local) "http" else "https"}://$trimmed"
        }
        return withScheme.toHttpUrlOrNull()?.newBuilder()?.encodedPath("/")?.query(null)?.fragment(null)?.build()
    }

    /** Connect to a server; signed in already if this device still has a session there. */
    suspend fun connect(url: HttpUrl) {
        val auth = api.probe(url)
        if (server.baseUrl != url) {
            cookies.clear(); api.clearCache()
            server.set(url)
        }
        _state.value = SessionState.SignedOut(auth)
        refresh()
    }

    suspend fun signIn(email: String, password: String) {
        api.login(email.trim(), password)
        refresh()
    }

    suspend fun register(name: String, email: String, password: String) {
        api.register(name.trim(), email.trim(), password)
        refresh()
    }

    /** The sign-in web view (single sign-on) finished: adopt its session cookie. */
    suspend fun adoptWebSession(cookieHeader: String) {
        server.baseUrl?.let { cookies.import(it, cookieHeader, SESSION_COOKIE) }
        refresh()
    }

    suspend fun signOut() {
        appData.flush()
        runCatching { api.logout() }
        cookies.clear(); api.clearCache()
        appData.clear()
        dataFor = null
        val auth = runCatching { api.probe(server.baseUrl!!) }.getOrDefault(AuthConfig())
        _state.value = SessionState.SignedOut(auth)
    }

    fun forgetServer() {
        cookies.clear(); api.clearCache()
        appData.clear()
        dataFor = null
        server.set(null)
        _state.value = SessionState.NoServer
    }

    companion object {
        const val SESSION_COOKIE = "tube_session"
    }
}

/** Per-device preferences (like the web app's theme, these don't sync). */
class DevicePrefs(private val prefs: SharedPreferences) {
    enum class ThemeMode { System, Light, Dark }

    val theme = MutableStateFlow(runCatching { ThemeMode.valueOf(prefs.getString("theme", "System")!!) }.getOrDefault(ThemeMode.System))
    val dynamicColor = MutableStateFlow(prefs.getBoolean("dynamicColor", false))

    fun setTheme(mode: ThemeMode) {
        theme.value = mode
        prefs.edit { putString("theme", mode.name) }
    }

    fun setDynamicColor(on: Boolean) {
        dynamicColor.value = on
        prefs.edit { putBoolean("dynamicColor", on) }
    }
}
