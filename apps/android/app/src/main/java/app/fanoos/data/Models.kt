package app.fanoos.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/*
 * The Fanoos core API's JSON, mirroring packages/shared/src/index.ts. Every field a server might
 * leave out has a default, and unknown fields are ignored, so newer servers keep working.
 */

val FanoosJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    coerceInputValues = true
    isLenient = true
    encodeDefaults = false
}

@Serializable
data class Profile(
    val id: String,
    val name: String = "",
    val email: String = "",
    val hasPassword: Boolean = false,
    val passkeys: Int = 0,
    val owner: Boolean = false,
)

@Serializable
data class BackendNouns(
    val channel: String = "channel",
    val channels: String = "channels",
    val video: String = "video",
    val videos: String = "videos",
    val follow: String = "Follow",
    val following: String = "Following",
)

@Serializable
data class BackendUrls(val video: String = "", val channel: String = "")

@Serializable
data class BackendInfo(
    val kind: String = "",
    val name: String = "",
    val color: String = "",
    val nouns: BackendNouns = BackendNouns(),
    val features: List<String> = emptyList(),
    val linkHosts: List<String> = emptyList(),
    val urls: BackendUrls = BackendUrls(),
    val private: Boolean = true,
)

@Serializable
data class Backend(
    val id: String,
    val slug: String,
    val kind: String = "",
    val label: String = "",
    val info: BackendInfo? = null,
) {
    val name: String get() = info?.name?.takeIf { it.isNotBlank() } ?: slug.replaceFirstChar { it.uppercase() }
    fun can(feature: String) = info?.features?.contains(feature) == true
}

@Serializable
data class LinkedAccount(
    val id: String,
    val backendId: String,
    val provider: String = "",
    val label: String = "",
    val name: String = "",
    val email: String = "",
    val avatar: String? = null,
    val inFeed: Boolean = true,
    val needsRelink: Boolean = false,
    val canWrite: Boolean = false,
    val plan: String? = null,
)

@Serializable
data class Me(
    val profile: Profile,
    val backends: List<Backend> = emptyList(),
    val accounts: List<LinkedAccount> = emptyList(),
    val defaultAccountId: String? = null,
) {
    fun backend(slug: String?) = backends.firstOrNull { it.slug == (slug ?: "youtube") }
    val inFeed: List<LinkedAccount> get() = accounts.filter { it.inFeed && !it.needsRelink }
    /** Backends with at least one account in the feed, in display order. */
    val feedBackends: List<Backend> get() = backends.filter { b -> inFeed.any { it.backendId == b.id } }

    /** Usable accounts on one backend, the default account first. */
    fun accountsOn(slug: String?): List<LinkedAccount> {
        val backend = backend(slug) ?: return emptyList()
        val list = accounts.filter { it.backendId == backend.id && !it.needsRelink }
        return list.sortedByDescending { it.id == defaultAccountId }
    }
}

@Serializable
data class AuthConfig(val oidc: Oidc? = null) {
    @Serializable
    data class Oidc(val name: String = "single sign-on")
}

@Serializable
data class Segment(val start: Double, val end: Double, val category: String)

@Serializable
data class Chapter(val start: Double, val title: String)

@Serializable
data class EpisodeVersion(val audio: String, val id: String, val original: Boolean = false)

@Serializable
data class EpisodeInfo(
    val seriesId: String = "",
    val seriesTitle: String = "",
    val seasonId: String? = null,
    val seasonTitle: String? = null,
    val season: Int? = null,
    val number: String? = null,
    val audio: String? = null,
    val versions: List<EpisodeVersion> = emptyList(),
    val subtitles: List<String> = emptyList(),
    val nextId: String? = null,
) {
    /** "S2 E5", or null when the service doesn't number it. */
    val label: String?
        get() = listOfNotNull(season?.let { "S$it" }, number?.let { "E$it" }).joinToString(" ").ifBlank { null }
}

@Serializable
data class Video(
    val id: String,
    val kind: String? = null,
    val year: Int? = null,
    val poster: String? = null,
    val libraryId: String? = null,
    val provider: String = "",
    val title: String = "",
    val altTitle: String? = null,
    val channelId: String = "",
    val channelName: String = "",
    val channelAvatar: String? = null,
    val channelVerified: Boolean = false,
    val duration: Double = 0.0,
    val views: Double = 0.0,
    val viewsApprox: Boolean = false,
    val published: String = "",
    val description: String = "",
    val thumbnail: String = "",
    val live: Boolean = false,
    val upcoming: Boolean = false,
    val category: String? = null,
    val progress: Double? = null,
    val episode: EpisodeInfo? = null,
    val premium: Boolean = false,
    val rating: String? = null,
    val likes: Double? = null,
    val dislikes: Double? = null,
    val chapters: List<Chapter> = emptyList(),
    val segments: List<Segment> = emptyList(),
    val commentCount: Double? = null,
    val via: List<String> = emptyList(),
    val backend: String? = null,
) {
    val slug: String get() = backend ?: "youtube"
    /** "<backend>/<id>": how progress, history and Watch later name an item. */
    val key: String get() = "$slug/$id"
    val channelKey: String get() = "$slug/$channelId"
    fun displayTitle(dearrow: Boolean) = if (dearrow && !altTitle.isNullOrBlank()) altTitle else title
}

@Serializable
data class Channel(
    val id: String,
    val provider: String = "",
    val kind: String? = null,
    val libraryType: String? = null,
    val lastActivity: Long? = null,
    val year: Int? = null,
    val poster: String? = null,
    val name: String = "",
    val handle: String? = null,
    val avatar: String? = null,
    val banner: String? = null,
    val subscribers: Double? = null,
    val description: String? = null,
    val group: String? = null,
    val verified: Boolean = false,
    val unseen: Int = 0,
    val videoCount: Int? = null,
    val live: Boolean = false,
    val via: List<String> = emptyList(),
    val backend: String? = null,
) {
    val slug: String get() = backend ?: "youtube"
    val key: String get() = "$slug/$id"
    val isSeries: Boolean get() = kind == "series"
    val isLibrary: Boolean get() = kind == "library"
    val isChannel: Boolean get() = kind == null || kind == "channel"
}

@Serializable
data class Subtitle(
    val id: String? = null,
    val autoGenerated: Boolean = false,
    val locale: String = "",
    val label: String = "",
    val url: String = "",
    val format: String = "vtt",
    val render: String? = null,
) {
    val key: String get() = id ?: "$locale|$url"
}

@Serializable
data class PlaybackSession(val keepAlive: String? = null, val release: String? = null, val everySeconds: Int? = null)

@Serializable
data class SourceStream(val dash: String? = null, val progressive: String? = null, val session: PlaybackSession? = null)

@Serializable
data class PlaybackSource(
    val id: String,
    val label: String = "",
    val kind: String = "transcode",
    val description: String? = null,
    val height: Int? = null,
    val bitrate: Double? = null,
    val mimeType: String? = null,
    val stream: SourceStream = SourceStream(),
)

@Serializable
data class ProviderAudioTrack(
    val id: String,
    val label: String = "",
    val locale: String = "",
    val selected: Boolean = false,
    val mode: String? = null,
    val sources: List<PlaybackSource> = emptyList(),
)

@Serializable
data class Drm(val widevine: String? = null, val playready: String? = null)

@Serializable
data class Unavailable(val code: String = "unplayable", val reason: String = "This can't be played here.")

@Serializable
data class Stream(
    val sources: List<PlaybackSource> = emptyList(),
    val defaultSource: String? = null,
    val audioTracks: List<ProviderAudioTrack> = emptyList(),
    val dash: String? = null,
    val drm: Drm? = null,
    val subtitles: List<Subtitle> = emptyList(),
    val session: PlaybackSession? = null,
    val hls: String? = null,
    val progressive: String? = null,
    val unavailable: Unavailable? = null,
)

@Serializable
data class VideoDetail(val video: Video, val channel: Channel, val next: List<Video> = emptyList(), val stream: Stream = Stream())

@Serializable
data class ChannelSection(val id: String, val label: String = "", val count: Int? = null)

@Serializable
data class ChannelPage(
    val channel: Channel,
    val channels: List<Channel> = emptyList(),
    val videos: List<Video> = emptyList(),
    val next: String? = null,
    val sections: List<ChannelSection> = emptyList(),
    val section: String? = null,
)

@Serializable
data class Comment(
    val id: String,
    val author: String = "",
    val avatar: String? = null,
    val text: String = "",
    val likes: Double = 0.0,
    val publishedText: String = "",
    val pinned: Boolean = false,
    val hearted: Boolean = false,
    val byCreator: Boolean = false,
    val replyCount: Int = 0,
    val replies: String? = null,
)

@Serializable
data class CommentPage(val comments: List<Comment> = emptyList(), val count: Double? = null, val next: String? = null)

@Serializable
data class SearchSection(
    val backend: String,
    val channels: List<Channel> = emptyList(),
    val videos: List<Video> = emptyList(),
    val next: String? = null,
    val error: String? = null,
)

@Serializable
data class ResolvedLink(val type: String, val id: String, val start: Double? = null, val backend: String = "youtube")

@Serializable
data class RatingResponse(val rating: String = "none")

@Serializable
data class ApiErrorBody(val error: String = "", val code: String? = null)
