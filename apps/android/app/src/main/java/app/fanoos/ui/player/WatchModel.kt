package app.fanoos.ui.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.drm.DefaultDrmSessionManagerProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import app.fanoos.AppContainer
import app.fanoos.data.PlaybackSession
import app.fanoos.data.SegmentAction
import app.fanoos.data.Subtitle
import app.fanoos.data.VideoDetail
import app.fanoos.ui.screens.Load
import app.fanoos.ui.screens.Resource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.URLEncoder
import java.time.ZoneId
import java.util.Locale

/** A skippable stretch the viewer is inside right now. */
data class ActiveSegment(val category: String, val start: Double, val end: Double, val action: SegmentAction)

/** Something to tell the viewer briefly ("Skipped sponsor"), with an undo. */
data class PlayerNotice(val text: String, val undoTo: Long? = null, val id: Long = System.nanoTime())

data class QualityOption(val id: String, val label: String, val selected: Boolean)

/**
 * One item being watched: its details and the player playing it. Owned by [PlayerHost], not by the
 * watch screen, so it keeps playing in the mini player while the rest of the app is browsed. Reports what the web player reports: positions to the
 * account (resume, Continue watching), positions to services that track them, watch time beats
 * (Analytics), and keeps the service's playback session alive (stream limits).
 */
@OptIn(UnstableApi::class)
class WatchModel(context: Context, private val c: AppContainer, val backend: String, val id: String, private val startAt: Long) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val detail = Resource(scope) {
        c.api.video(backend, id).also {
            // Warm the comments (the sheet's first page) so opening them is instant; the cache shares it.
            scope.launch { runCatching { c.api.comments(backend, id, "top", null) } }
        }
    }
    val player: ExoPlayer
    private val session: MediaSession

    val playing = MutableStateFlow(false)
    val buffering = MutableStateFlow(true)
    val ended = MutableStateFlow(false)
    val firstFrame = MutableStateFlow(false)
    /** A tiny copy of the current frame for the ambient glow (null: none yet, or protected video). */
    val ambientFrame = MutableStateFlow<androidx.compose.ui.graphics.ImageBitmap?>(null)
    val error = MutableStateFlow<String?>(null)
    val tracks = MutableStateFlow(Tracks.EMPTY)
    val segment = MutableStateFlow<ActiveSegment?>(null)
    val notice = MutableStateFlow<PlayerNotice?>(null)
    val speed = MutableStateFlow(c.appData.state.value.settings.speed)
    val subtitle = MutableStateFlow<String?>(null)
    val source = MutableStateFlow<String?>(null)
    val providerAudio = MutableStateFlow<String?>(null)
    val videoHeight = MutableStateFlow<Int?>(null)

    private var prepared: VideoDetail? = null
    private var playbackSession: PlaybackSession? = null
    private var serverSubtitle: String? = null
    private val skipped = HashSet<Double>()
    private var watchedSeconds = 0.0
    private var mediaSeconds = 0.0
    private var skippedSeconds = 0.0
    private var finishedSent = false
    private var markedWatched = false
    private var subtitleApplied = false
    private var codecFallback = false
    private var decoderRetries = 0
    private val badDecoders = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    init {
        val http = OkHttpDataSource.Factory(c.http)
        val drm = DefaultDrmSessionManagerProvider().apply { setDrmHttpDataSourceFactory(http) }
        // Decoders that failed mid-stream are skipped from then on, so a retry lands on the next one.
        val selector = androidx.media3.exoplayer.mediacodec.MediaCodecSelector { mime, secure, tunneling ->
            androidx.media3.exoplayer.mediacodec.MediaCodecUtil.getDecoderInfos(mime, secure, tunneling).filter { it.name !in badDecoders }
        }
        val renderers = androidx.media3.exoplayer.DefaultRenderersFactory(context).setEnableDecoderFallback(true).setMediaCodecSelector(selector)
        player = ExoPlayer.Builder(context, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(http).setDrmSessionManagerProvider(drm))
            .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(15_000, 60_000, 1_500, 3_000).build())
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()
        session = MediaSession.Builder(context, player).setId("fanoos-$backend-$id-${System.nanoTime()}").build()
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing.value = isPlaying
                if (!isPlaying) saveProgress()
            }

            override fun onPlaybackStateChanged(state: Int) {
                buffering.value = state == Player.STATE_BUFFERING || state == Player.STATE_IDLE && error.value == null && prepared == null
                ended.value = state == Player.STATE_ENDED
                if (state == Player.STATE_ENDED) finish()
            }

            override fun onRenderedFirstFrame() {
                firstFrame.value = true
            }

            override fun onTracksChanged(t: Tracks) {
                tracks.value = t
                // Side-loaded subtitles become tracks only once prepared: apply the choice then.
                if (!subtitleApplied && t.groups.any { it.type == C.TRACK_TYPE_TEXT }) {
                    subtitleApplied = true
                    applySubtitle()
                }
            }

            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                if (videoSize.height > 0) videoHeight.value = videoSize.height
            }

            override fun onPlayerError(e: PlaybackException) {
                // A decoder that chokes: retry on the next decoder, then once more preferring H.264.
                if (e.errorCode in DECODER_ERRORS && decoderRetries < 4) {
                    decoderRetries++
                    var cause: Throwable? = e
                    while (cause != null && cause !is androidx.media3.exoplayer.mediacodec.MediaCodecDecoderException) cause = cause.cause
                    val failed = (cause as? androidx.media3.exoplayer.mediacodec.MediaCodecDecoderException)?.codecInfo?.name
                    if (failed != null && badDecoders.add(failed)) android.util.Log.w("Fanoos", "Decoder $failed failed; trying the next one")
                    else if (!codecFallback) {
                        codecFallback = true
                        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setPreferredVideoMimeTypes(MimeTypes.VIDEO_H264).build()
                    } else { c.api.invalidate("/v/$backend/videos/$id"); error.value = describe(e); return }
                    val at = player.currentPosition
                    player.prepare()
                    player.seekTo(at)
                    return
                }
                error.value = describe(e)
            }
        })
        scope.launch {
            detail.state.collect { load -> (load as? Load.Ready)?.data?.let { if (prepared == null) prepare(it) } }
        }
        scope.launch { meter() }
        scope.launch { segments() }
    }

    private fun describe(e: PlaybackException): String {
        val cause = e.cause
        return when {
            cause is HttpDataSource.InvalidResponseCodeException && cause.responseCode == 403 ->
                "The service refused the stream (403). Try again in a moment, or ask the server's owner to check the streaming companion."
            e.errorCode in PlaybackException.ERROR_CODE_DRM_UNSPECIFIED..PlaybackException.ERROR_CODE_DRM_DEVICE_REVOKED ->
                "This device couldn't play protected video. Check that your account can play it here."
            e.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED -> "Lost the connection to the server."
            e.errorCode in DECODER_ERRORS -> "This device couldn't decode this video. Try another quality, or try again."
            e.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "The server took too long to send the video."
            e.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
                (cause as? HttpDataSource.InvalidResponseCodeException).let { bad ->
                    // The server's own reason, such as "Media unavailable (403)." from the YouTube companion.
                    val reason = bad?.responseBody?.takeIf { it.isNotEmpty() }?.let { body ->
                        runCatching { app.fanoos.data.FanoosJson.decodeFromString<app.fanoos.data.ApiErrorBody>(String(body)).error }.getOrNull()?.ifBlank { null }
                    }
                    "The server couldn't send the video (${bad?.responseCode ?: "error"})" + (reason?.let { ": ${it.trimEnd('.')}." } ?: ".")
                }
            else -> "Playback failed (${e.errorCodeName.removePrefix("ERROR_CODE_").lowercase().replace('_', ' ')})."
        }
    }

    // Loading ---------------------------------------------------------------------------------

    private fun prepare(d: VideoDetail, position: Long = startAt * 1000) {
        prepared = d
        if (d.stream.unavailable != null) {
            buffering.value = false
            return
        }
        val app = c.appData.state.value
        if (source.value == null) source.value = d.stream.defaultSource
        if (subtitle.value == null) subtitle.value = initialSubtitle(d, app.settings.captions, app.languages["subtitles"])
        serverSubtitle = d.stream.subtitles.firstOrNull { it.key == subtitle.value && it.render == "server" }?.key
        val item = mediaItem(d) ?: run { error.value = "There's nothing this device can play for this item."; return }
        val resume = when {
            position > 0 -> position
            else -> ((app.progress[d.video.key] ?: d.video.progress ?: 0.0) * 1000).toLong()
        }
        error.value = null
        subtitleApplied = false
        player.setMediaItem(item, resume)
        player.playbackParameters = player.playbackParameters.withSpeed(speed.value)
        applyQualityPreference(app.settings.quality)
        player.prepare()
        player.playWhenReady = true
        applySubtitle()
    }

    /** Pick the stream as the web player does: the chosen source, the provider's default, then transcodes. */
    private fun mediaItem(d: VideoDetail): MediaItem? {
        val s = d.stream
        val track = s.audioTracks.firstOrNull { it.id == providerAudio.value }
        val sources = (track?.sources?.takeIf { it.isNotEmpty() } ?: s.sources).filter { serverSubtitle == null || it.kind == "transcode" }
        val chosen = sources.firstOrNull { it.id == source.value } ?: sources.firstOrNull { it.id == s.defaultSource }
            ?: sources.firstOrNull { it.id == "transcode-auto" } ?: sources.firstOrNull { it.id == "transcode-1080" } ?: sources.firstOrNull()
        var dash = if (chosen != null) chosen.stream.dash else s.dash
        val progressive = if (chosen != null) chosen.stream.progressive else s.progressive
        var sessionInfo = if (chosen != null) chosen.stream.session else s.session
        serverSubtitle?.let { sub ->
            fun add(url: String?) = url?.let { "$it${if ('?' in it) '&' else '?'}subtitle=${URLEncoder.encode(sub, "UTF-8")}" }
            dash = add(dash)
            sessionInfo = sessionInfo?.copy(keepAlive = add(sessionInfo.keepAlive), release = add(sessionInfo.release))
        }
        releaseSession()
        playbackSession = sessionInfo
        val (uri, mime) = when {
            dash != null -> dash to MimeTypes.APPLICATION_MPD
            s.hls != null -> s.hls to MimeTypes.APPLICATION_M3U8
            progressive != null -> progressive to null
            else -> return null
        }
        val builder = MediaItem.Builder()
            .setUri(c.server.resolve(uri))
            .setMediaId(d.video.key)
            .setMediaMetadata(
                MediaMetadata.Builder().setTitle(d.video.displayTitle(c.appData.state.value.settings.dearrow))
                    .setArtist(d.video.episode?.seriesTitle?.ifBlank { null } ?: d.video.channelName)
                    .setArtworkUri(c.server.resolve(d.video.thumbnail)?.let(Uri::parse)).build(),
            )
            .setSubtitleConfigurations(
                s.subtitles.filter { it.render != "server" && it.url.isNotBlank() }.mapNotNull { sub ->
                    val url = c.server.resolve(sub.url) ?: return@mapNotNull null
                    MediaItem.SubtitleConfiguration.Builder(Uri.parse(url))
                        .setId(sub.key)
                        .setMimeType(if (sub.format == "ass") MimeTypes.TEXT_SSA else MimeTypes.TEXT_VTT)
                        .setLanguage(sub.locale)
                        .setLabel(sub.label)
                        .build()
                },
            )
        mime?.let(builder::setMimeType)
        s.drm?.widevine?.let { license ->
            builder.setDrmConfiguration(MediaItem.DrmConfiguration.Builder(C.WIDEVINE_UUID).setLicenseUri(c.server.resolve(license)).setMultiSession(true).build())
        }
        return builder.build()
    }

    /** Off, the remembered language, or (captions on / foreign audio) the device's language; never auto captions first. */
    private fun initialSubtitle(d: VideoDetail, captions: Boolean, remembered: String?): String {
        val subs = d.stream.subtitles
        if (subs.isEmpty() || remembered == "") return ""
        fun match(lang: String) = subs.filter { it.locale.equals(lang, true) || it.locale.substringBefore('-').equals(lang.substringBefore('-'), true) }
            .sortedBy { it.autoGenerated }.firstOrNull()
        remembered?.let { r -> match(r)?.let { return it.key } }
        val device = Locale.getDefault().toLanguageTag()
        val foreignAudio = d.video.episode?.audio?.let { !it.substringBefore('-').equals(device.substringBefore('-'), true) } == true
        return if (captions || foreignAudio) match(device)?.key ?: "" else ""
    }

    // Choices from the tracks sheet -----------------------------------------------------------

    fun setSpeed(value: Float) {
        speed.value = value
        player.playbackParameters = player.playbackParameters.withSpeed(value)
    }

    fun chooseSubtitle(key: String) {
        val d = prepared ?: return
        val sub = d.stream.subtitles.firstOrNull { it.key == key }
        subtitle.value = key
        c.appData.language("subtitles", sub?.locale ?: "")
        val wantsServer = sub?.render == "server"
        if (wantsServer || serverSubtitle != null) {
            serverSubtitle = if (wantsServer) key else null
            reload()
        } else applySubtitle()
    }

    private fun applySubtitle() {
        val key = subtitle.value ?: ""
        val params = player.trackSelectionParameters.buildUpon()
        if (key.isEmpty() || serverSubtitle != null) {
            params.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            params.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).clearOverridesOfType(C.TRACK_TYPE_TEXT)
            val group = player.currentTracks.groups.firstOrNull { g -> g.type == C.TRACK_TYPE_TEXT && (0 until g.length).any { g.getTrackFormat(it).id?.endsWith(key) == true } }
            if (group != null) params.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, 0))
            else prepared?.stream?.subtitles?.firstOrNull { it.key == key }?.let { params.setPreferredTextLanguage(it.locale) }
        }
        player.trackSelectionParameters = params.build()
    }

    fun chooseSource(id: String) {
        source.value = id
        reload()
    }

    fun chooseProviderAudio(id: String) {
        providerAudio.value = id
        prepared?.stream?.audioTracks?.firstOrNull { it.id == id }?.let { c.appData.language("audio", it.locale) }
        reload()
    }

    /** In-stream audio languages (DASH adaptation sets) switch in place. */
    fun chooseStreamAudio(group: Tracks.Group) {
        val format = group.getTrackFormat(0)
        format.language?.let { c.appData.language("audio", it) }
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, 0)).build()
    }

    /** Adaptive quality: a height cap, or "auto". */
    fun chooseHeight(height: Int?) {
        val params = player.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        if (height == null) params.clearVideoSizeConstraints()
        else {
            val group = player.currentTracks.groups.firstOrNull { it.type == C.TRACK_TYPE_VIDEO }
            val indices = group?.let { g -> (0 until g.length).filter { g.getTrackFormat(it).height == height && g.isTrackSupported(it) } }.orEmpty()
            if (group != null && indices.isNotEmpty()) params.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, indices))
            else params.setMaxVideoSize(Int.MAX_VALUE, height)
        }
        player.trackSelectionParameters = params.build()
    }

    private fun applyQualityPreference(quality: String) {
        val height = quality.removeSuffix("p").toIntOrNull()
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().apply {
            if (height != null) setMaxVideoSize(Int.MAX_VALUE, height) else clearVideoSizeConstraints()
        }.build()
    }

    /** Try again with a fresh stream from the server (its links may have gone stale or failed). */
    fun retry() {
        error.value = null
        val at = player.currentPosition.coerceAtLeast(1)
        firstFrame.value = false
        buffering.value = true
        scope.launch {
            val fresh = runCatching { withContext(app.fanoos.data.FreshFetch) { c.api.video(backend, id) } }.getOrNull()
            if (fresh != null) { detail.update { fresh }; prepare(fresh, at) } else reload()
        }
    }

    private fun reload() {
        val d = prepared ?: return
        val at = player.currentPosition
        firstFrame.value = false
        prepare(d, at.coerceAtLeast(1))
    }

    fun seekTo(ms: Long) {
        player.seekTo(ms.coerceIn(0, player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE))
        ended.value = false
    }

    fun togglePlay() {
        if (player.playbackState == Player.STATE_ENDED) seekTo(0)
        if (player.isPlaying) player.pause() else player.play()
    }

    fun skipSegment() {
        val s = segment.value ?: return
        val from = player.currentPosition
        skippedSeconds += s.end - from / 1000.0
        skipped += s.start
        player.seekTo((s.end * 1000).toLong())
        notice.value = PlayerNotice("Skipped ${categoryName(s.category)}", undoTo = from)
    }

    fun undoSkip(to: Long) {
        player.seekTo(to)
        notice.value = null
    }

    // Reporting -------------------------------------------------------------------------------

    private val durationSeconds get() = (player.duration.takeIf { it > 0 }?.div(1000.0)) ?: prepared?.video?.duration ?: 0.0

    private fun saveProgress() {
        val d = prepared ?: return
        val pos = player.currentPosition / 1000.0
        if (pos > 0) c.appData.saveProgress(d.video.key, pos, durationSeconds)
    }

    /** Once a second: count real watching time; save positions and send beats as the web player does. */
    private suspend fun meter() {
        var lastPos = -1L
        var tick = 0
        while (scope.isActive) {
            delay(1000)
            val d = prepared ?: continue
            if (!player.isPlaying) { lastPos = player.currentPosition; continue }
            if (!markedWatched) { markedWatched = true; c.appData.watched(d.video.key) }
            watchedSeconds += 1
            val pos = player.currentPosition
            if (lastPos >= 0) mediaSeconds += ((pos - lastPos) / 1000.0).coerceIn(0.0, 4.0)
            lastPos = pos
            tick++
            if (tick % 10 == 0) saveProgress()
            if (tick % 30 == 0) {
                sendBeat(false)
                if (has("progress")) c.api.progress(backend, id, pos / 1000.0)
            }
            playbackSession?.keepAlive?.let { url ->
                if (tick % (playbackSession?.everySeconds ?: 240) == 0) c.api.ping("$url${if ('?' in url) '&' else '?'}position=${pos / 1000}")
            }
        }
    }

    private fun has(feature: String) = c.session.me?.backend(backend)?.can(feature) == true

    private fun sendBeat(finished: Boolean) {
        val d = prepared ?: return
        if (!c.appData.state.value.settings.keepHistory) return
        if (watchedSeconds <= 0 && skippedSeconds <= 0 && !finished) return
        val v = d.video
        val beat = buildJsonObject {
            put("key", v.key)
            put("title", v.displayTitle(false))
            put("kind", if (v.episode != null) "episode" else "video")
            put("channelId", v.episode?.seriesId?.ifBlank { null } ?: v.channelId)
            put("channelName", v.episode?.seriesTitle?.ifBlank { null } ?: v.channelName)
            v.category?.let { put("category", it) }
            if (v.thumbnail.startsWith("/api/")) put("thumbnail", v.thumbnail)
            put("duration", durationSeconds)
            put("seconds", watchedSeconds)
            put("media", mediaSeconds)
            put("skipped", skippedSeconds)
            if (finished) put("finished", true)
            put("tz", ZoneId.systemDefault().id)
        }
        watchedSeconds = 0.0; mediaSeconds = 0.0; skippedSeconds = 0.0
        c.scope.launch { runCatching { c.api.watchBeat(beat) } }
    }

    private fun finish() {
        val d = prepared ?: return
        c.appData.forgetProgress(d.video.key)
        if (!finishedSent) { finishedSent = true; sendBeat(true) }
    }

    // Segments --------------------------------------------------------------------------------

    private fun categoryName(category: String) = app.fanoos.data.SegmentCategories.firstOrNull { it.first == category }?.second?.lowercase() ?: category

    /** Skip, mute or offer to skip segments, per the account's settings. */
    private suspend fun segments() {
        var muted = false
        while (scope.isActive) {
            delay(250)
            val d = prepared ?: continue
            val pos = player.currentPosition / 1000.0
            val settings = c.appData.state.value.settings.segments
            val inside = d.video.segments.firstOrNull { pos >= it.start && pos < it.end - 0.5 }
            val action = inside?.let { settings[it.category] ?: SegmentAction.Show }?.takeIf { it != SegmentAction.Off }
            segment.value = if (inside != null && action != null) ActiveSegment(inside.category, inside.start, inside.end, action) else null
            if (inside != null && action == SegmentAction.Skip && inside.start !in skipped && player.isPlaying) skipSegment()
            val shouldMute = inside != null && action == SegmentAction.Mute
            if (shouldMute != muted) { player.volume = if (shouldMute) 0f else 1f; muted = shouldMute }
        }
    }

    // Lifecycle -------------------------------------------------------------------------------

    private fun releaseSession() {
        playbackSession?.release?.let { url -> c.scope.launch { c.api.ping(url) } }
        playbackSession = null
    }

    /** Worth keeping in the mini player: something is loaded and can still play. */
    val resumable get() = prepared?.stream?.unavailable == null && prepared != null && error.value == null && !ended.value

    /** Stop for good: report where playback got to, free the service's stream slot and the player. */
    fun release() {
        val d = prepared
        if (d != null && player.playbackState != Player.STATE_ENDED) {
            saveProgress()
            val pos = player.currentPosition / 1000.0
            if (has("progress") && pos > 0) c.scope.launch { c.api.progress(backend, id, pos) }
        }
        sendBeat(false)
        releaseSession()
        session.release()
        player.release()
        scope.cancel()
    }

    companion object {
        private val DECODER_ERRORS = setOf(
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED, PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED, PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        )
        fun subtitleLabel(s: Subtitle) = s.label.ifBlank { app.fanoos.ui.components.Format.language(s.locale) } + if (s.autoGenerated) " (auto)" else ""
    }
}
