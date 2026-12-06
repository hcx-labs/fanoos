package app.fanoos.data

import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resumeWithException

/**
 * The Fanoos server this device talks to. `origin` is the server's public origin (PUBLIC_URL):
 * core refuses state-changing requests whose Origin isn't it, so the app sends it on every request.
 * It usually equals the address typed in, but a server behind a proxy may name another; the first
 * refusal says which, and the app remembers it (see Api).
 */
class Server(private val prefs: SharedPreferences) {
    var baseUrl: HttpUrl? = prefs.getString(KEY_URL, null)?.toHttpUrlOrNull()
        private set
    var origin: String? = prefs.getString(KEY_ORIGIN, null)
        set(value) {
            field = value
            prefs.edit { putString(KEY_ORIGIN, value) }
        }

    fun set(url: HttpUrl?) {
        baseUrl = url
        origin = null
        prefs.edit { if (url == null) remove(KEY_URL) else putString(KEY_URL, url.toString()) }
    }

    /** The origin to send: the remembered public origin, or the server's own. */
    val sendOrigin: String?
        get() = origin ?: baseUrl?.let { originOf(it) }

    /** Absolute URL for a path the server returned ("/api/b/youtube/public/…"), or the URL itself. */
    fun resolve(pathOrUrl: String?): String? {
        if (pathOrUrl.isNullOrBlank()) return null
        if (pathOrUrl.startsWith("http://") || pathOrUrl.startsWith("https://")) return pathOrUrl
        return baseUrl?.resolve(pathOrUrl)?.toString()
    }

    val host: String get() = baseUrl?.let { if (it.port == HttpUrl.defaultPort(it.scheme)) it.host else "${it.host}:${it.port}" } ?: ""

    companion object {
        private const val KEY_URL = "server.url"
        private const val KEY_ORIGIN = "server.origin"
        fun originOf(url: HttpUrl): String =
            if (url.port == HttpUrl.defaultPort(url.scheme)) "${url.scheme}://${url.host}" else "${url.scheme}://${url.host}:${url.port}"
    }
}

/** Session cookies kept across launches, like a browser's. */
class PersistentCookieJar(private val prefs: SharedPreferences) : CookieJar {
    private val cookies = mutableListOf<Cookie>()

    init {
        prefs.getStringSet(KEY, emptySet())!!.forEach { entry ->
            val split = entry.indexOf('\n')
            if (split > 0) {
                val url = entry.substring(0, split).toHttpUrlOrNull() ?: return@forEach
                Cookie.parse(url, entry.substring(split + 1))?.let(cookies::add)
            }
        }
    }

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        for (cookie in cookies) {
            this.cookies.removeAll { it.name == cookie.name && it.domain == cookie.domain && it.path == cookie.path }
            if (cookie.expiresAt > System.currentTimeMillis()) this.cookies.add(cookie)
        }
        persist()
    }

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        return cookies.filter { it.expiresAt > now && it.matches(url) }
    }

    /** Adopt a session cookie from the sign-in web view ("name=value; other=value"). */
    @Synchronized
    fun import(url: HttpUrl, header: String, onlyName: String) {
        header.split(';').map { it.trim() }.forEach { pair ->
            val eq = pair.indexOf('=')
            if (eq <= 0 || pair.substring(0, eq) != onlyName) return@forEach
            val cookie = Cookie.Builder()
                .name(onlyName)
                .value(pair.substring(eq + 1))
                .hostOnlyDomain(url.host)
                .path("/")
                .httpOnly()
                .apply { if (url.isHttps) secure() }
                .expiresAt(System.currentTimeMillis() + 30L * 86_400_000)
                .build()
            cookies.removeAll { it.name == cookie.name && it.domain == cookie.domain }
            cookies.add(cookie)
        }
        persist()
    }

    @Synchronized
    fun clear() {
        cookies.clear()
        persist()
    }

    private fun persist() {
        val set = cookies.filter { it.persistent }.map { c ->
            val scheme = if (c.secure) "https" else "http"
            "$scheme://${c.domain}${c.path}\n$c"
        }.toSet()
        prefs.edit { putStringSet(KEY, set) }
    }

    private companion object {
        const val KEY = "cookies"
    }
}

/** Every request names the app's origin and identifies the client. */
class FanoosHeaders(private val server: Server, private val userAgent: String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val builder = request.newBuilder().header("User-Agent", userAgent)
        val base = server.baseUrl
        if (base != null && request.url.host == base.host && request.method !in setOf("GET", "HEAD", "OPTIONS")) {
            server.sendOrigin?.let { builder.header("Origin", it) }
        }
        return chain.proceed(builder.build())
    }
}

/** Await an OkHttp call, cancelling it with the coroutine. */
suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { runCatching { cancel() } }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (!continuation.isCancelled) continuation.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            continuation.resume(response) { _, _, _ -> response.close() }
        }
    })
}
