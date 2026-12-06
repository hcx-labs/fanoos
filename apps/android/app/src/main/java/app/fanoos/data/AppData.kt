package app.fanoos.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import kotlin.math.floor
import kotlin.math.min

/** What to do when playback reaches a SponsorBlock-style segment. */
enum class SegmentAction(val id: String, val label: String) {
    Skip("skip", "Skip"), Mute("mute", "Mute"), Show("show", "Show"), Off("off", "Off");

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id }
    }
}

val SegmentCategories = listOf(
    "sponsor" to "Sponsor",
    "selfpromo" to "Self promotion",
    "interaction" to "Interaction reminder",
    "intro" to "Intro",
    "outro" to "Credits",
    "preview" to "Preview or recap",
    "filler" to "Filler",
    "music_offtopic" to "Non-music section",
)

private val defaultSegments = mapOf(
    "sponsor" to SegmentAction.Skip, "selfpromo" to SegmentAction.Skip, "interaction" to SegmentAction.Skip,
    "intro" to SegmentAction.Show, "outro" to SegmentAction.Show, "preview" to SegmentAction.Show,
    "filler" to SegmentAction.Off, "music_offtopic" to SegmentAction.Skip,
)

data class Settings(
    val segments: Map<String, SegmentAction> = defaultSegments,
    val dislikes: Boolean = true,
    val dearrow: Boolean = true,
    val hideWatched: Boolean = false,
    val autoplayNext: Boolean = false,
    val speed: Float = 1f,
    val quality: String = "auto",
    val keepHistory: Boolean = true,
    val keepSearches: Boolean = true,
    val captions: Boolean = false,
    val ambient: Boolean = true,
)

data class HistoryEntry(val key: String, val at: String)

/** The profile's app data as the app reads it. */
data class AppState(
    val loaded: Boolean = false,
    val settings: Settings = Settings(),
    val watchLater: List<String> = emptyList(),
    /** Saved positions, oldest first (re-inserted on use, so order tracks recency). */
    val progress: Map<String, Double> = emptyMap(),
    val history: List<HistoryEntry> = emptyList(),
    val searches: List<String> = emptyList(),
    val muted: Set<String> = emptySet(),
    val languages: Map<String, String> = emptyMap(),
) {
    fun watched(key: String) = history.any { it.key == key } && key !in progress
}

/** Keep a useful resume point, without treating an entire short clip as end credits (progress.ts). */
fun resumePosition(seconds: Double, duration: Double): Double? {
    if (!seconds.isFinite() || seconds < 10) return null
    val tail = if (duration > 0) min(20.0, duration * 0.05) else 0.0
    return if (duration > 0 && seconds > duration - tail) null else floor(seconds)
}

/**
 * The app data document shared with the web and desktop apps (GET/PUT /api/me/data). The server
 * stores it whole, so this keeps the document exactly as loaded and edits only the fields it
 * changes: preferences only the web app knows about survive a save from the phone.
 */
class AppDataStore(private val api: Api, private val scope: CoroutineScope) {
    private var doc: JsonObject = JsonObject(emptyMap())
    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = _state.asStateFlow()
    private var saveJob: Job? = null
    private val saving = Mutex()

    suspend fun load() {
        doc = api.appData() ?: JsonObject(emptyMap())
        _state.value = parse(doc)
    }

    fun clear() {
        saveJob?.cancel()
        doc = JsonObject(emptyMap())
        _state.value = AppState()
    }

    /** Send a pending change now (the app is going to the background). */
    fun flush() {
        if (saveJob?.isActive != true) return
        saveJob?.cancel()
        saveJob = scope.launch { save() }
    }

    private fun edit(change: (MutableMap<String, JsonElement>) -> Unit) {
        if (!_state.value.loaded) return
        val map = LinkedHashMap(doc)
        change(map)
        doc = JsonObject(map)
        _state.value = parse(doc)
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(1000)
            save()
        }
    }

    private suspend fun save() {
        saving.withLock {
            var attempt = 0
            while (true) {
                try {
                    api.saveAppData(doc)
                    return
                } catch (e: ApiException) {
                    // Too large: drop the older half of positions and history, then try again.
                    if (e.code == "too_large" && trimOldest()) continue
                    if (e.status in 400..499 && e.status != 408 && e.status != 429) return
                } catch (_: java.io.IOException) {
                }
                if (++attempt > 5) return
                delay(10_000)
            }
        }
    }

    private fun trimOldest(): Boolean {
        val progress = (doc["progress"] as? JsonObject).orEmpty()
        val history = (doc["history"] as? JsonArray).orEmpty()
        if (progress.size < 2 && history.size < 2) return false
        val map = LinkedHashMap(doc)
        map["progress"] = JsonObject(progress.entries.drop(progress.size / 2).associate { it.key to it.value })
        map["history"] = JsonArray(history.take((history.size + 1) / 2))
        doc = JsonObject(map)
        _state.value = parse(doc)
        return true
    }

    private fun settingsObject(map: Map<String, JsonElement>) = LinkedHashMap((map["settings"] as? JsonObject).orEmpty())

    fun setSetting(key: String, value: JsonElement) = edit { map ->
        map["settings"] = JsonObject(settingsObject(map).also { it[key] = value })
    }

    fun setSetting(key: String, value: Boolean) = setSetting(key, JsonPrimitive(value))

    fun setSegment(category: String, action: SegmentAction) = edit { map ->
        val settings = settingsObject(map)
        val segments = LinkedHashMap((settings["segments"] as? JsonObject).orEmpty())
        segments[category] = JsonPrimitive(action.id)
        settings["segments"] = JsonObject(segments)
        map["settings"] = JsonObject(settings)
    }

    fun toggleWatchLater(key: String) = edit { map ->
        val list = strings(map["watchLater"])
        map["watchLater"] = JsonArray((if (key in list) list - key else listOf(key) + list).map(::JsonPrimitive))
    }

    fun toggleMute(channelKey: String) = edit { map ->
        val list = strings(map["muted"])
        map["muted"] = JsonArray((if (channelKey in list) list - channelKey else list + channelKey).map(::JsonPrimitive))
    }

    fun watched(key: String) = edit { map ->
        if (!_state.value.settings.keepHistory) return@edit
        val rest = (map["history"] as? JsonArray).orEmpty().filter { (it as? JsonObject)?.get("id")?.jsonPrimitive?.contentOrNull != key }
        val entry = JsonObject(mapOf("id" to JsonPrimitive(key), "at" to JsonPrimitive(Instant.now().toString())))
        map["history"] = JsonArray((listOf(entry) + rest).take(200))
    }

    fun saveProgress(key: String, seconds: Double, duration: Double) = edit { map ->
        if (!_state.value.settings.keepHistory) return@edit
        val progress = LinkedHashMap((map["progress"] as? JsonObject).orEmpty())
        progress.remove(key)
        resumePosition(seconds, duration)?.let { progress[key] = JsonPrimitive(it.toLong()) }
        while (progress.size > 300) progress.remove(progress.keys.first())
        map["progress"] = JsonObject(progress)
    }

    fun forgetProgress(key: String) = edit { map ->
        map["progress"] = JsonObject(LinkedHashMap((map["progress"] as? JsonObject).orEmpty()).also { it.remove(key) })
    }

    fun forgetHistory(key: String) = edit { map ->
        map["history"] = JsonArray((map["history"] as? JsonArray).orEmpty().filter { (it as? JsonObject)?.get("id")?.jsonPrimitive?.contentOrNull != key })
    }

    fun clearHistory() = edit { map ->
        map["history"] = JsonArray(emptyList())
        map["progress"] = JsonObject(emptyMap())
    }

    fun searched(query: String) = edit { map ->
        val q = query.trim()
        if (q.isEmpty() || !_state.value.settings.keepSearches) return@edit
        map["searches"] = JsonArray((listOf(q) + strings(map["searches"]).filter { it != q }).take(8).map(::JsonPrimitive))
    }

    fun forgetSearch(query: String) = edit { map ->
        map["searches"] = JsonArray(strings(map["searches"]).filter { it != query }.map(::JsonPrimitive))
    }

    fun clearSearches() = edit { it["searches"] = JsonArray(emptyList()) }

    /** Remember an audio or subtitle language as the fallback for new shows and channels. */
    fun language(field: String, locale: String) = edit { map ->
        map["languages"] = JsonObject(LinkedHashMap((map["languages"] as? JsonObject).orEmpty()).also { it[field] = JsonPrimitive(locale) })
    }

    private companion object {
        fun strings(element: JsonElement?): List<String> =
            (element as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }

        /** Items saved before backends had names are YouTube ones. */
        fun keyed(key: String) = if ('/' in key) key else "youtube/$key"

        fun bool(o: JsonObject, key: String, fallback: Boolean) = (o[key] as? JsonPrimitive)?.booleanOrNull ?: fallback

        fun parse(doc: JsonObject): AppState {
            val s = (doc["settings"] as? JsonObject).orEmpty().let(::JsonObject)
            val segments = (s["segments"] as? JsonObject).orEmpty()
            val d = Settings()
            return AppState(
                loaded = true,
                settings = Settings(
                    segments = defaultSegments + segments.mapNotNull { (k, v) -> SegmentAction.of((v as? JsonPrimitive)?.contentOrNull)?.let { k to it } },
                    dislikes = bool(s, "dislikes", d.dislikes),
                    dearrow = bool(s, "dearrow", d.dearrow),
                    hideWatched = bool(s, "hideWatched", d.hideWatched),
                    autoplayNext = bool(s, "autoplayNext", d.autoplayNext),
                    speed = ((s["speed"] as? JsonPrimitive)?.doubleOrNull ?: 1.0).toFloat(),
                    quality = (s["quality"] as? JsonPrimitive)?.contentOrNull ?: "auto",
                    keepHistory = bool(s, "keepHistory", d.keepHistory),
                    keepSearches = bool(s, "keepSearches", d.keepSearches),
                    captions = bool(s, "captions", d.captions),
                    ambient = bool(s, "ambient", d.ambient),
                ),
                watchLater = strings(doc["watchLater"]).map(::keyed),
                progress = (doc["progress"] as? JsonObject).orEmpty().entries
                    .mapNotNull { (k, v) -> (v as? JsonPrimitive)?.doubleOrNull?.let { keyed(k) to it } }
                    .toMap(LinkedHashMap()),
                history = (doc["history"] as? JsonArray).orEmpty().mapNotNull { e ->
                    val o = e as? JsonObject ?: return@mapNotNull null
                    val id = (o["id"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
                    HistoryEntry(keyed(id), (o["at"] as? JsonPrimitive)?.contentOrNull ?: "")
                },
                searches = strings(doc["searches"]),
                muted = strings(doc["muted"]).map(::keyed).toSet(),
                languages = (doc["languages"] as? JsonObject).orEmpty().mapNotNull { (k, v) -> (v as? JsonPrimitive)?.contentOrNull?.let { k to it } }.toMap(),
            )
        }
    }
}

private fun JsonObject?.orEmpty(): Map<String, JsonElement> = this ?: emptyMap()
private fun JsonArray?.orEmpty(): List<JsonElement> = this ?: emptyList()
