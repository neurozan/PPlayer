package io.github.pdjm.livetv.player

import android.os.SystemClock
import io.github.pdjm.livetv.data.ChannelRepository
import io.github.pdjm.livetv.data.Settings
import io.github.pdjm.livetv.data.db.ChannelEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * Everything about what plays, for the life of the app (main thread): the channel chosen and the
 * one before, pause, the settings setting the video aside, and recovery (a few spaced
 * retries, a watchdog for a stream that stops moving). The screens show its state.
 */
class PlaybackController(
    val player: LivePlayer,
    private val channels: ChannelRepository,
    private val settings: Settings,
    foreground: StateFlow<Boolean>,
    private val scope: CoroutineScope,
) {
    data class UiState(
        val channel: ChannelEntity? = null,
        val error: PlaybackError? = null,
        /** An automatic retry is planned. */
        val retrying: Boolean = false,
    )

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    val playerState: StateFlow<LivePlayer.State> = player.state

    // ---- The choice ---------------------------------------------------------------------

    private val _chosen = MutableStateFlow<ChannelEntity?>(null)
    val chosen: StateFlow<ChannelEntity?> = _chosen.asStateFlow()

    /** The channel chosen before the current one: the previous-channel key. */
    private val _previous = MutableStateFlow<ChannelEntity?>(null)
    val previous: StateFlow<ChannelEntity?> = _previous.asStateFlow()

    /** The video is on screen (channel list or full screen); elsewhere (settings, setup) it is set aside. */
    private var shown = false

    fun choose(channel: ChannelEntity) = setChosen(channel)

    /** Back to the channel watched before; pressing again returns. */
    fun playPrevious() {
        _previous.value?.let(::setChosen)
    }

    /** The picture closes; the previous channel is kept. */
    fun close() {
        _chosen.value?.let { _previous.value = it }
        _chosen.value = null
        stop()
    }

    /** Another account, or none: nothing of the previous one stays. */
    fun reset() {
        close()
        _previous.value = null
    }

    /** The video comes on screen (true) or is set aside for the settings or the setup (false). */
    fun setShown(on: Boolean) {
        if (shown == on) return
        shown = on
        follow()
    }

    private fun setChosen(next: ChannelEntity) {
        val before = _chosen.value
        if (before != null && before.id != next.id) _previous.value = before
        _chosen.value = next
        follow()
    }

    /** The session follows the choice: the channel chosen plays while shown, waits while not. */
    private fun follow() {
        val channel = _chosen.value
        when {
            channel == null -> stop()
            shown -> watch(channel)
            else -> putAside()
        }
    }

    // ---- The session ----------------------------------------------------------------------

    private var attempt = 0
    /** When the provider's end of stream last reopened the channel (elapsedRealtime) */
    private var reopenedAt = 0L
    private var retryJob: Job? = null
    private var watchdog: Job? = null

    init {
        scope.launch { player.errors.collect(::onError) }
        // The first value is the app before any screen: nothing to close
        scope.launch { foreground.drop(1).collect { if (it) onForeground() else onBackground() } }
    }

    /** Plays [channel] at the live point (also back from the settings). */
    private fun watch(channel: ChannelEntity) {
        if (_ui.value.channel?.id == channel.id && _ui.value.error == null && player.state.value.active) return
        attempt = 0
        // Another channel: the provider's end of stream reopens it at once again
        reopenedAt = 0L
        player.setResizeMode(if (settings.fillScreen) LivePlayer.ResizeMode.FILL else LivePlayer.ResizeMode.FIT)
        start(channel)
    }

    /** The settings open over the channel: the stream closes; the sound setting stays. */
    private fun putAside() {
        cancelJobs()
        player.stop()
        _ui.value = UiState()
    }

    /** Nothing chosen any more: the next session starts with sound. */
    private fun stop() {
        putAside()
        player.setMuted(false)
    }

    /** Pause closes the stream; "Go live" opens the channel again at the live point. */
    fun togglePause() {
        val channel = _ui.value.channel ?: return
        if (player.state.value.paused) start(channel) else player.pause()
    }

    /** Fit or Fill, kept between channels and launches; no reconnection. */
    fun toggleFill() {
        val fill = player.state.value.resize != LivePlayer.ResizeMode.FILL
        settings.fillScreen = fill
        player.setResizeMode(if (fill) LivePlayer.ResizeMode.FILL else LivePlayer.ResizeMode.FIT)
    }

    fun setMuted(muted: Boolean) = player.setMuted(muted)

    /**
     * The app left the screen (the picture-in-picture window does not count): the stream closes
     * (no sound without picture, no provider slot held); a planned retry waits for the return.
     */
    private fun onBackground() {
        cancelJobs()
        if (!player.state.value.paused) player.stop()
    }

    /** Back on screen: the channel opens again, unless the user had paused it. */
    private fun onForeground() {
        val channel = _ui.value.channel ?: return
        if (!player.state.value.paused) start(channel)
    }

    /** Opens [channel]; the address is built from the current account. */
    private fun start(channel: ChannelEntity) {
        cancelJobs()
        // A late error of the previous stream must not count as this channel's
        player.stop()
        _ui.value = UiState(channel = channel)
        // No account: nothing to open (only between an erase and the setup)
        val url = channels.streamUrl(channel) ?: return
        player.play(url, preferredLanguages(), hardwareDecoding = settings.values.value.hardwareDecoding)
        startWatchdog()
    }

    /** "Try now" on the error screen. */
    fun retryNow() {
        _ui.value.channel?.let(::start)
    }

    fun selectTrack(track: Track?, type: Track.Type) {
        player.selectTrack(type, track?.id ?: 0)
        // Remembered for the next channels
        if (type == Track.Type.AUDIO) settings.preferredAudioLang = track?.lang
        // A subtitle track without a language is no reason to turn subtitles off next time
        else settings.preferredSubtitleLang = if (track == null) OFF else track.lang
    }

    /** Languages chosen last in the track menu, picked as the next channel opens. */
    private fun preferredLanguages(): LivePlayer.Languages {
        val subtitles = settings.preferredSubtitleLang
        return LivePlayer.Languages(
            audio = settings.preferredAudioLang,
            subtitles = subtitles.takeIf { it != OFF },
            subtitlesOff = subtitles == OFF,
        )
    }

    // ---- Failures and recovery ------------------------------------------------------

    private fun onError(error: PlaybackError) {
        val channel = _ui.value.channel ?: return
        cancelJobs()
        player.stop()
        val retry = error == PlaybackError.NETWORK && attempt < PlaybackErrors.MAX_RETRIES
        _ui.value = UiState(channel = channel, error = error, retrying = retry)
        if (!retry) return
        attempt++
        retryJob = scope.launch {
            delay(PlaybackErrors.RETRY_DELAY_MS)
            start(channel)
        }
    }

    /**
     * Watches the open stream: a picture that does not move for [PlaybackErrors.OPEN_TIMEOUT_MS]
     * while opening, or [PlaybackErrors.STUCK_TIMEOUT_MS] once it played, is a network failure.
     * A stream the provider ends reopens at once (many close live streams now and then), at most
     * once a minute. The first real movement (a second position, not just a first picture) makes
     * it the last channel watched and resets the retries: a stream that freezes on its first
     * picture uses them up.
     */
    private fun startWatchdog() {
        watchdog = scope.launch {
            var lastPosition: Double? = null
            var playing = false
            var movedAt = SystemClock.elapsedRealtime()
            var endedSince = 0L
            while (true) {
                delay(1000)
                val s = player.state.value
                val now = SystemClock.elapsedRealtime()
                if (!s.active) return@launch
                // Paused: the stream is closed on purpose; the clock starts again
                if (s.paused) {
                    lastPosition = null
                    playing = false
                    movedAt = now
                    endedSince = 0L
                    continue
                }
                endedSince = if (s.endReached) (endedSince.takeIf { it != 0L } ?: now) else 0L
                if (endedSince != 0L && now - endedSince > PlaybackErrors.LIVE_END_CONFIRM_MS) {
                    val channel = _ui.value.channel
                    if (channel != null && now - reopenedAt > PlaybackErrors.REOPEN_INTERVAL_MS) {
                        reopenedAt = now
                        start(channel)
                    } else {
                        onError(PlaybackError.NETWORK)
                    }
                    return@launch
                }
                val position = if (s.loaded && !s.buffering && !s.endReached) player.position() else null
                if (position != null && position != lastPosition) {
                    if (lastPosition != null && !playing) {
                        playing = true
                        onPlaying()
                    }
                    lastPosition = position
                    movedAt = now
                }
                val limit = if (lastPosition == null) PlaybackErrors.OPEN_TIMEOUT_MS else PlaybackErrors.STUCK_TIMEOUT_MS
                if (now - movedAt > limit) {
                    onError(PlaybackError.NETWORK)
                    return@launch
                }
            }
        }
    }

    /** The picture moves: the channel is the one to open at the next start. */
    private fun onPlaying() {
        attempt = 0
        _ui.value.channel?.let { settings.lastChannelId = it.id }
    }

    private fun cancelJobs() {
        retryJob?.cancel()
        watchdog?.cancel()
    }

    private companion object {
        const val OFF = "off"
    }
}
