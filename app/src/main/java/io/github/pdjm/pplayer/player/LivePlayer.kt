package io.github.pdjm.pplayer.player

import android.content.Context
import android.util.Log
import android.view.SurfaceHolder
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.ui.SubtitleView
import io.github.pdjm.pplayer.data.Http
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * Media3 ExoPlayer for live channels (main thread only): MPEG-TS and HLS, the device's video
 * decoders, and FFmpeg for the audio the device cannot decode (AC-3, E-AC-3, MP2, DTS…).
 *
 * A pause closes the stream (no buffer kept, no provider slot held); going live opens it again.
 * Losing the sound to a call or another app, or unplugging headphones, pauses.
 */
@OptIn(UnstableApi::class)
class LivePlayer(context: Context) {

    data class State(
        /** A stream is requested (opening, playing or paused). */
        val active: Boolean = false,
        /** Stream opened (ready to play once) */
        val loaded: Boolean = false,
        val paused: Boolean = false,
        val buffering: Boolean = false,
        /** The provider ended the stream; the last frame stays */
        val endReached: Boolean = false,
        val tracks: List<Track> = emptyList(),
        val muted: Boolean = false,
        /** Picture size; like the sound, kept from one channel to the next */
        val resize: ResizeMode = ResizeMode.FIT,
        /** Width / height of the picture (0: not known yet); the surface takes this shape */
        val videoAspect: Float = 0f,
        /** Frames per second, stated by the stream or measured (null: not known yet) */
        val frameRate: Float? = null,
    ) {
        /** Opening or buffering, not paused: the spinner's case */
        val waiting: Boolean get() = active && !paused && (!loaded || buffering)
    }

    /**
     * Track languages the user prefers, chosen as the stream opens (`pt` also matches `por`).
     * Null: the stream's choice.
     */
    data class Languages(
        val audio: String? = null,
        val subtitles: String? = null,
        /** The user turned subtitles off: none is selected, whatever the stream offers */
        val subtitlesOff: Boolean = false,
    )

    /** Technical facts of the stream on screen (player information panel). Null: not known. */
    data class StreamInfo(
        val videoCodec: String?,
        val width: Int?,
        val height: Int?,
        val fps: Double?,
        /** Hardware decoder in use, null for software decoding */
        val hardwareDecoder: String?,
        val videoBitrate: Double?,
        val audioCodec: String?,
        val audioChannels: Int?,
        val sampleRate: Int?,
        val audioBitrate: Double?,
    )

    enum class ResizeMode { FIT, FILL }

    private val appContext = context.applicationContext

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    /**
     * Number of the last play, pause or stop. An error is reported with the number it belongs
     * to, and dropped when another request came meanwhile.
     */
    private var generation = 0

    /** Failures of the stream asked for last. The player only reports: PlaybackController stops it. */
    private val _errors = MutableSharedFlow<Pair<Int, PlaybackError>>(extraBufferCapacity = 8)
    val errors: Flow<PlaybackError> = _errors
        .filter { (number, _) -> number == generation }
        .map { (_, error) -> error }

    /** Built at the first playback, and again when hardware decoding is switched. */
    private var exo: ExoPlayer? = null
    private var builtWithHardware = true
    private var holder: SurfaceHolder? = null
    private var subtitles: SubtitleView? = null
    /** Tracks offered by the menu, by their [Track.id] */
    private var trackRefs = emptyMap<Int, Pair<TrackGroup, Int>>()
    private var videoDecoder: String? = null
    private val frameRateMeter = FrameRateMeter()

    // ---- Commands ---------------------------------------------------------------------

    /** Opens [url] at the live point, replacing whatever plays. */
    fun play(url: String, languages: Languages = Languages(), hardwareDecoding: Boolean = true) {
        Log.i(LOG_TAG, "play ${formatOf(url)}")
        generation++
        _state.value = freshState(active = true)
        videoDecoder = null
        frameRateMeter.reset()
        val player = player(hardwareDecoding)
        // Chosen again for each channel: the menu's choice applies to this stream only
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverrides()
            .setPreferredAudioLanguage(languages.audio)
            .setPreferredTextLanguage(languages.subtitles)
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, languages.subtitlesOff)
            .build()
        player.setMediaItem(MediaItem.fromUri(url))
        player.prepare()
        player.playWhenReady = true
    }

    /** Closes the stream but keeps it chosen; PlaybackController opens it again to go live. */
    fun pause() {
        val s = _state.value
        if (!s.active || s.paused) return
        close()
        _state.value = freshState(active = true, paused = true)
    }

    fun stop() {
        close()
        _state.value = freshState(active = false)
    }

    private fun close() {
        generation++
        exo?.run {
            stop()
            clearMediaItems()
        }
    }

    /** A stream starts or ends: everything resets but the mute, the picture size and shape. */
    private fun freshState(active: Boolean, paused: Boolean = false) = _state.value.let {
        State(active = active, paused = paused, muted = it.muted, resize = it.resize, videoAspect = it.videoAspect)
    }

    /** Sound off or on; kept from one channel to the next. */
    fun setMuted(muted: Boolean) {
        exo?.volume = if (muted) 0f else 1f
        _state.update { it.copy(muted = muted) }
    }

    /** [id] 0: no track (subtitles off). The automatic choice is made when a stream loads. */
    fun selectTrack(type: Track.Type, id: Int) {
        val player = exo ?: return
        val trackType = if (type == Track.Type.AUDIO) C.TRACK_TYPE_AUDIO else C.TRACK_TYPE_TEXT
        val ref = trackRefs[id]
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().apply {
            if (ref == null) {
                setTrackTypeDisabled(trackType, true)
            } else {
                setTrackTypeDisabled(trackType, false)
                setOverrideForType(TrackSelectionOverride(ref.first, ref.second))
            }
        }.build()
    }

    /** The picture fits the screen or fills it (cropped); the surface is shaped by VideoLayer. */
    fun setResizeMode(mode: ResizeMode) {
        _state.update { it.copy(resize = mode) }
    }

    /** Read on demand by the information panel; null while nothing has opened. */
    fun streamInfo(): StreamInfo? {
        val player = exo?.takeIf { _state.value.loaded } ?: return null
        val video = player.videoFormat
        val audio = player.audioFormat
        return StreamInfo(
            videoCodec = video?.let(::codecName),
            width = video?.width?.known(),
            height = video?.height?.known(),
            fps = (video?.frameRate?.takeIf { it > 0f } ?: _state.value.frameRate)?.toDouble(),
            hardwareDecoder = videoDecoder?.takeIf(::isHardware),
            videoBitrate = video?.bitrate?.known()?.toDouble(),
            audioCodec = audio?.let(::codecName),
            audioChannels = audio?.channelCount?.known(),
            sampleRate = audio?.sampleRate?.known(),
            audioBitrate = audio?.bitrate?.known()?.toDouble(),
        )
    }

    /** Playback position in seconds, read by the watchdog; null while nothing has opened. */
    fun position(): Double? {
        val player = exo?.takeIf { _state.value.loaded } ?: return null
        return player.currentPosition / 1000.0
    }

    // ---- Surface and subtitles (VideoLayer) ----------------------------------------------

    /** Called by the app's one SurfaceView. The player follows the surface's life itself. */
    fun attach(surfaceHolder: SurfaceHolder) {
        holder = surfaceHolder
        exo?.setVideoSurfaceHolder(surfaceHolder)
    }

    fun detach(surfaceHolder: SurfaceHolder) {
        if (holder !== surfaceHolder) return
        exo?.clearVideoSurfaceHolder(surfaceHolder)
        holder = null
    }

    fun attachSubtitles(view: SubtitleView) {
        subtitles = view
        view.setCues(exo?.currentCues?.cues)
    }

    fun detachSubtitles(view: SubtitleView) {
        if (subtitles === view) subtitles = null
    }

    // ---- The engine -------------------------------------------------------------------

    private fun player(hardwareDecoding: Boolean): ExoPlayer {
        exo?.let { if (builtWithHardware == hardwareDecoding) return it else it.release() }
        return build(hardwareDecoding).also {
            exo = it
            builtWithHardware = hardwareDecoding
        }
    }

    private fun build(hardwareDecoding: Boolean): ExoPlayer {
        val renderers = DefaultRenderersFactory(appContext)
            // FFmpeg (sound only) for what the device cannot decode
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)
            .apply { if (!hardwareDecoding) setMediaCodecSelector(SOFTWARE_ONLY) }
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(Http.USER_AGENT)
            .setConnectTimeoutMs(TIMEOUT_MS)
            .setReadTimeoutMs(TIMEOUT_MS)
            // Xtream panels often send the stream to another server, http or https
            .setAllowCrossProtocolRedirects(true)
        // IPTV streams often lack IDR frames or access-unit markers
        val extractors = DefaultExtractorsFactory().setTsExtractorFlags(
            DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS,
        )
        // Live: playback starts after 1.5 s of stream (3 s after a stall); 15 to 30 s kept ahead
        val buffer = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 30_000, 1_500, 3_000)
            .build()
        val audio = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        return ExoPlayer.Builder(appContext, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(http, extractors))
            .setLoadControl(buffer)
            // Media3 asks for the sound and watches the headphones; losing either pauses (Events)
            .setAudioAttributes(audio, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .also { player ->
                // The screen is not asked for the video's rate: Android 14 TVs with QMS switched it on
                // every channel and the picture froze (Tiviate's reports). The setting does it instead.
                player.videoChangeFrameRateStrategy = C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF
                player.setVideoFrameMetadataListener { presentationTimeUs, _, format, _ ->
                    val fps = format.frameRate.takeIf { it > 0f } ?: frameRateMeter.onFrame(presentationTimeUs)
                    if (fps != null && _state.value.active && _state.value.frameRate != fps) {
                        _state.update { it.copy(frameRate = fps) }
                    }
                }
                player.volume = if (_state.value.muted) 0f else 1f
                holder?.let(player::setVideoSurfaceHolder)
                player.addListener(Events(player))
                player.addAnalyticsListener(Decoders())
            }
    }

    private inner class Events(private val player: ExoPlayer) : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (!_state.value.active || _state.value.paused) return
            _state.update {
                it.copy(
                    loaded = it.loaded || playbackState == Player.STATE_READY,
                    buffering = playbackState == Player.STATE_BUFFERING,
                    endReached = playbackState == Player.STATE_ENDED,
                )
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            // An HLS stream that fell behind the live window: back to the live point
            if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                player.seekToDefaultPosition()
                player.prepare()
                return
            }
            // The provider's answer tells most: 403 (account refused or at its limit), 404 (no such channel)
            val status = (error.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode
            Log.w(LOG_TAG, "playback failed: ${error.errorCodeName}" + (status?.let { " (HTTP $it)" } ?: ""))
            _errors.tryEmit(generation to PlaybackErrors.fromCode(error.errorCode))
        }

        override fun onTracksChanged(tracks: Tracks) = readTracks(tracks)

        // The sound taken by another app for good, or headphones unplugged: our pause (stream closed)
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady && (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS ||
                    reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY)
            ) pause()
        }

        // A call (the sound taken for a while): paused too, "Go live" opens it again
        override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
            if (playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS) pause()
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width <= 0 || videoSize.height <= 0) return
            val aspect = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
            _state.update { it.copy(videoAspect = aspect) }
        }

        override fun onCues(cueGroup: CueGroup) {
            subtitles?.setCues(cueGroup.cues)
        }
    }

    private inner class Decoders : AnalyticsListener {
        override fun onVideoDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long,
        ) {
            videoDecoder = decoderName
            Log.i(LOG_TAG, "video decoder: $decoderName")
        }

        override fun onAudioDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long,
        ) {
            Log.i(LOG_TAG, "audio decoder: $decoderName")
        }
    }

    private fun readTracks(tracks: Tracks) {
        // A video the device cannot decode: ExoPlayer would play the sound over a black picture
        val video = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
        if (video.isNotEmpty() && video.none { it.isSupported }) {
            Log.w(LOG_TAG, "no decoder for ${video.first().getTrackFormat(0).sampleMimeType}")
            _errors.tryEmit(generation to PlaybackError.UNSUPPORTED_FORMAT)
        }
        val list = ArrayList<Track>()
        val refs = HashMap<Int, Pair<TrackGroup, Int>>()
        for (group in tracks.groups) {
            val type = when (group.type) {
                C.TRACK_TYPE_AUDIO -> Track.Type.AUDIO
                C.TRACK_TYPE_TEXT -> Track.Type.SUBTITLE
                else -> continue
            }
            for (i in 0 until group.length) {
                if (!group.isTrackSupported(i)) continue
                val format = group.getTrackFormat(i)
                val id = list.size + 1
                refs[id] = group.mediaTrackGroup to i
                list += Track(
                    id = id,
                    type = type,
                    lang = format.language?.takeIf { it != C.LANGUAGE_UNDETERMINED },
                    title = format.label,
                    codec = codecName(format),
                    channels = format.channelCount.known(),
                    selected = group.isTrackSelected(i),
                )
            }
        }
        trackRefs = refs
        _state.update { it.copy(tracks = list) }
    }

    companion object {
        /**
         * Logcat tag of why a channel does not play: format, decoders, failures with the HTTP status
         * (`adb logcat -s PPlayerDiag`). Never an address: it holds the username and password.
         */
        private const val LOG_TAG = "PPlayerDiag"
        private const val TIMEOUT_MS = 30_000

        /** Hardware decoding off: the device's software decoders only (and FFmpeg). */
        private val SOFTWARE_ONLY = MediaCodecSelector { mimeType, secure, tunneling ->
            MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType, secure, tunneling).filter { it.softwareOnly }
        }

        /** What the diagnostics say of a stream: its format, never the address (it holds the credentials). */
        private fun formatOf(url: String) = url.substringAfterLast('.', "?")

        private fun Int.known(): Int? = takeIf { it != Format.NO_VALUE && it > 0 }

        /** A MediaCodec name of the device's hardware (not Android's or Google's software, not FFmpeg). */
        private fun isHardware(name: String) =
            (name.startsWith("c2.") || name.startsWith("OMX.")) &&
                !name.startsWith("c2.android.") && !name.startsWith("c2.google.") && !name.startsWith("OMX.google.")

        /** Short codec name as viewers know it ("h264", "aac", "ac3"…). */
        private fun codecName(format: Format): String? = when (val mime = format.sampleMimeType) {
            null -> null
            "video/avc" -> "h264"
            "video/mpeg2" -> "mpeg2"
            "audio/mp4a-latm" -> "aac"
            "audio/mpeg-L2" -> "mp2"
            "audio/mpeg" -> "mp3"
            "audio/vnd.dts" -> "dts"
            else -> mime.substringAfter('/')
        }
    }
}
