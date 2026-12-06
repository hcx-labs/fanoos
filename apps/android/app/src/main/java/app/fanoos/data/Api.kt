package app.fanoos.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import kotlinx.coroutines.async
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

class ApiException(val status: Int, message: String, val code: String? = null) : Exception(message) {
    val unauthenticated get() = status == 401
}

/** A readable message for anything a request can throw. */
fun Throwable.friendly(): String = when (this) {
    is ApiException -> message ?: "Something went wrong."
    is java.net.UnknownHostException -> "Can't find that server. Check the address."
    is java.net.ConnectException -> "Can't reach the server. Is it running?"
    is java.net.SocketTimeoutException -> "The server took too long to answer."
    is javax.net.ssl.SSLException -> "Couldn't make a secure connection to the server."
    is IOException -> "Network problem: ${message ?: "connection lost"}"
    else -> message ?: "Something went wrong."
}

/**
 * Coroutine context marker: requests made inside `withContext(FreshFetch)` skip the response cache
 * (pull to refresh, retry), and their answer replaces what was cached.
 */
object FreshFetch : kotlin.coroutines.AbstractCoroutineContextElement(Key) {
    object Key : kotlin.coroutines.CoroutineContext.Key<FreshFetch>
}

/** A typed client over Fanoos core's /api, the same routes the web app uses. */
class Api(val client: OkHttpClient, val server: Server) {
    // Response cache ------------------------------------------------------------------------
    // GET responses kept in memory for a while, per URL. A request already in flight is shared,
    // so a prefetch and the screen that needs the data make one call between them. Fetches run in
    // their own scope: leaving a screen doesn't throw away a response that's nearly here.

    private class Entry(val at: Long, val ttl: Long, val body: kotlinx.coroutines.Deferred<String>)

    private val cache = object : LinkedHashMap<String, Entry>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>) = size > 300
    }
    private val fetchScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

    private suspend fun cachedGet(url: HttpUrl, ttlMs: Long): String {
        val key = url.toString()
        val fresh = kotlin.coroutines.coroutineContext[FreshFetch.Key] != null
        val entry = synchronized(cache) {
            val now = System.currentTimeMillis()
            cache[key]?.takeIf { !fresh && now - it.at < it.ttl && !(it.body.isCompleted && it.body.getCompletionExceptionOrNull() != null) }
                ?: Entry(now, ttlMs, fetchScope.async { raw("GET", url) }).also { cache[key] = it }
        }
        return try {
            entry.body.await()
        } catch (e: ApiException) {
            synchronized(cache) { if (cache[key] === entry) cache.remove(key) }
            throw e
        } catch (e: IOException) {
            synchronized(cache) { if (cache[key] === entry) cache.remove(key) }
            throw e
        }
    }

    /** Drop cached responses whose path starts with one of these (after a change on the server). */
    fun invalidate(vararg paths: String) = synchronized(cache) {
        cache.keys.removeAll { key -> paths.any { p -> key.toHttpUrlOrNull()?.encodedPath?.startsWith("/api$p") == true } }
    }

    /** Forget everything (signing out, another server). */
    fun clearCache() = synchronized(cache) { cache.clear() }

    private suspend inline fun <reified T> cached(ttl: Long, path: String, query: Map<String, String?> = emptyMap()): T =
        FanoosJson.decodeFromString(cachedGet(url(path, query), ttl))

    private val jsonType = "application/json".toMediaType()
    private val badOrigin = Regex("""Open the app at (\S+) \(""")

    private fun url(path: String, query: Map<String, String?> = emptyMap()): HttpUrl {
        val base = server.baseUrl ?: throw ApiException(0, "Choose a server first.")
        val builder = base.resolve("/api$path")!!.newBuilder()
        query.forEach { (k, v) -> if (!v.isNullOrEmpty()) builder.addQueryParameter(k, v) }
        return builder.build()
    }

    suspend fun raw(method: String, url: HttpUrl, body: JsonElement? = null, retried: Boolean = false): String {
        val request = Request.Builder().url(url).method(
            method,
            when {
                body != null -> body.toString().toRequestBody(jsonType)
                method == "GET" || method == "HEAD" -> null
                else -> "{}".toRequestBody(jsonType)
            },
        ).build()
        val (code, text) = client.newCall(request).await().use { res ->
            res.code to withContext(Dispatchers.IO) { res.body.string() }
        }
        if (code in 200..299) return text
        val error = runCatching { FanoosJson.decodeFromString<ApiErrorBody>(text) }.getOrNull()
        // The server's public origin differs from the address typed in: remember it and retry once.
        if (code == 403 && error?.code == "bad_origin" && !retried) {
            badOrigin.find(error.error)?.groupValues?.get(1)?.let { origin ->
                server.origin = origin.trimEnd('.', ')')
                return raw(method, url, body, retried = true)
            }
        }
        throw ApiException(code, error?.error?.ifBlank { null } ?: "The server answered $code.", error?.code)
    }

    private suspend inline fun <reified T> get(path: String, query: Map<String, String?> = emptyMap()): T =
        FanoosJson.decodeFromString(raw("GET", url(path, query)))

    private suspend inline fun <reified T> send(method: String, path: String, body: JsonElement): T =
        FanoosJson.decodeFromString(raw(method, url(path), body))

    private suspend fun post(path: String, body: JsonElement = JsonObject(emptyMap())) {
        raw("POST", url(path), body)
    }

    // Connecting and signing in.

    /** Check that an address is a Fanoos server; returns how it signs people in. */
    suspend fun probe(base: HttpUrl): AuthConfig {
        val health = Request.Builder().url(base.resolve("/api/health")!!).build()
        client.newCall(health).await().use { res ->
            val text = withContext(Dispatchers.IO) { res.body.string() }
            if (!res.isSuccessful || !text.contains("\"ok\"")) throw ApiException(res.code, "That address doesn't look like a Fanoos server.")
        }
        val config = Request.Builder().url(base.resolve("/api/auth/config")!!).build()
        return client.newCall(config).await().use { res ->
            val text = withContext(Dispatchers.IO) { res.body.string() }
            runCatching { FanoosJson.decodeFromString<AuthConfig>(text) }.getOrDefault(AuthConfig())
        }
    }

    suspend fun me(): Me = get("/auth/me")
    suspend fun login(email: String, password: String) = post("/auth/login", buildJsonObject { put("email", email); put("password", password) })
    suspend fun register(name: String, email: String, password: String) =
        post("/auth/register", buildJsonObject { put("name", name); put("email", email); put("password", password) })
    suspend fun logout() = post("/auth/logout")

    // App data (preferences, progress, history, Watch later), one JSON document per profile.

    suspend fun appData(): JsonObject? {
        val doc = FanoosJson.parseToJsonElement(raw("GET", url("/me/data"))) as? JsonObject
        return doc?.get("data") as? JsonObject
    }

    suspend fun saveAppData(data: JsonObject) {
        raw("PUT", url("/me/data"), JsonObject(mapOf("data" to data)))
    }

    suspend fun watchBeat(beat: JsonObject) = post("/me/watch", beat)

    // Content.

    suspend fun following(): List<Channel> = cached(5 * MINUTE, "/following")
    suspend fun feed(backend: String? = null): List<Video> = cached(2 * MINUTE, "/feed", mapOf("backend" to backend))
    suspend fun continueWatching(): List<Video> = cached(MINUTE, "/continue")
    suspend fun search(q: String, type: String = "all", sort: String = "relevance", backend: String? = null): List<SearchSection> =
        cached(10 * MINUTE, "/search", mapOf("q" to q, "type" to type, "sort" to sort, "duration" to "any", "uploaded" to "any", "backend" to backend))

    suspend fun resolve(link: String): ResolvedLink = cached(60 * MINUTE, "/resolve", mapOf("url" to link))

    /**
     * An item with its stream. Kept briefly for reopening, except streams tied to a playback
     * session (Crunchyroll, Plex transcodes): the session ends when the player closes.
     */
    suspend fun video(backend: String, id: String): VideoDetail {
        val detail = cached<VideoDetail>(10 * MINUTE, "/v/$backend/videos/$id")
        val s = detail.stream
        if (s.session != null || s.sources.any { it.stream.session != null } || s.unavailable != null) invalidate("/v/$backend/videos/$id")
        return detail
    }

    /** Several items by key ("youtube/abc"), fetched per backend, in the order given. */
    suspend fun videos(keys: List<String>): List<Video> {
        if (keys.isEmpty()) return emptyList()
        val byBackend = keys.mapNotNull { k -> k.indexOf('/').takeIf { it > 0 }?.let { k.substring(0, it) to k.substring(it + 1) } }
            .groupBy({ it.first }, { it.second })
        val found = byBackend.flatMap { (backend, ids) ->
            ids.chunked(50).flatMap { chunk ->
                runCatching { cached<List<Video>>(5 * MINUTE, "/v/$backend/videos", mapOf("ids" to chunk.joinToString(","))) }
                    .getOrDefault(emptyList()).map { if (it.backend == null) it.copy(backend = backend) else it }
            }
        }.associateBy { it.key }
        return keys.mapNotNull { found[it] }
    }

    suspend fun comments(backend: String, id: String, sort: String, next: String?): CommentPage =
        cached(15 * MINUTE, "/v/$backend/videos/$id/comments", mapOf("sort" to sort, "next" to next))

    suspend fun replies(backend: String, token: String): CommentPage = cached(15 * MINUTE, "/v/$backend/comments/replies", mapOf("token" to token))

    suspend fun channel(backend: String, id: String, section: String? = null, next: String? = null): ChannelPage =
        cached(10 * MINUTE, "/v/$backend/channels/$id", mapOf("section" to section, "next" to next))

    suspend fun followers(backend: String, id: String): List<String> = cached(10 * MINUTE, "/v/$backend/channels/$id/followers")

    // Acting as a linked account.

    suspend fun follow(accountId: String, channelId: String, on: Boolean) {
        try {
            post("/actions/follow", buildJsonObject { put("accountId", accountId); put("channelId", channelId); put("on", on) })
        } finally {
            invalidate("/following", "/feed", "/v/")
        }
    }

    suspend fun rating(accountId: String, videoId: String): String =
        cached<RatingResponse>(10 * MINUTE, "/actions/rating", mapOf("accountId" to accountId, "videoId" to videoId)).rating

    suspend fun rate(accountId: String, videoId: String, rating: String) {
        try {
            post("/actions/rating", buildJsonObject { put("accountId", accountId); put("videoId", videoId); put("rating", rating) })
        } finally {
            invalidate("/actions/rating")
        }
    }

    suspend fun progress(backend: String, videoId: String, position: Double) {
        runCatching {
            post("/actions/progress", buildJsonObject { put("backend", backend); put("videoId", videoId); put("position", position) })
        }
    }

    /** POST to a URL the server handed out (playback session keep-alive and release). */
    suspend fun ping(pathOrUrl: String) {
        val absolute = server.resolve(pathOrUrl) ?: return
        runCatching { raw("POST", absolute.toHttpUrl()) }
    }
}

private const val MINUTE = 60_000L
