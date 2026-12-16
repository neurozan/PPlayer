package io.github.pdjm.pplayer.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** App settings, the account and some bookkeeping, in the app's private preferences. */
class Settings(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    data class Values(
        /** Where the guide comes from; OFF by default, nothing is downloaded until the user picks one */
        val guideSource: GuideSource,
        /** Own guide address, kept while another source is used */
        val guideUrl: String?,
        val streamFormat: StreamFormat,
        /** Correction added to the guide hours, in minutes (whole hours in the settings) */
        val guideShiftMinutes: Int,
        /** The device's video decoder; off: software decoding (broken picture on some channels) */
        val hardwareDecoding: Boolean,
        /** TVs: the refresh rate follows the channel's frame rate (50 Hz for 25 fps); off by default */
        val matchFrameRate: Boolean,
        /** When the channels were last loaded (0: never) */
        val lastRefreshAt: Long,
        /** When the guide was last downloaded (0: never, or another source) */
        val lastGuideSyncAt: Long,
    ) {
        /** A guide source with an address: programmes in channel rows and the player banner */
        val guideActive: Boolean
            get() = guideSource == GuideSource.PROVIDER || (guideSource == GuideSource.CUSTOM && guideUrl != null)
    }

    /** Guide: none, the provider's (Xtream xmltv.php) or an address the user wrote. */
    enum class GuideSource { OFF, PROVIDER, CUSTOM }

    enum class StreamFormat(val extension: String) { TS("ts"), HLS("m3u8") }

    private val _values = MutableStateFlow(read())
    val values: StateFlow<Values> = _values.asStateFlow()

    private fun read() = Values(
        guideSource = runCatching { GuideSource.valueOf(prefs.getString(GUIDE_SOURCE, "OFF")!!) }.getOrDefault(GuideSource.OFF),
        guideUrl = prefs.getString(GUIDE_URL, null),
        streamFormat = runCatching { StreamFormat.valueOf(prefs.getString(STREAM_FORMAT, "TS")!!) }.getOrDefault(StreamFormat.TS),
        guideShiftMinutes = prefs.getInt(GUIDE_SHIFT, 0),
        hardwareDecoding = prefs.getBoolean(HARDWARE_DECODING, true),
        matchFrameRate = prefs.getBoolean(MATCH_FRAME_RATE, false),
        lastRefreshAt = prefs.getLong(LAST_REFRESH, 0L),
        lastGuideSyncAt = prefs.getLong(LAST_GUIDE_SYNC, 0L),
    )

    private fun edit(block: SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(block).apply()
        _values.value = read()
    }

    fun setGuideSource(value: GuideSource) = edit { putString(GUIDE_SOURCE, value.name) }

    /** Saves the own address; null removes it (and turns the guide off if it was in use). */
    fun setGuideUrl(value: String?) = edit {
        putString(GUIDE_URL, value)
        if (value == null && _values.value.guideSource == GuideSource.CUSTOM) putString(GUIDE_SOURCE, GuideSource.OFF.name)
    }

    fun setStreamFormat(value: StreamFormat) = edit { putString(STREAM_FORMAT, value.name) }
    fun setGuideShiftMinutes(value: Int) = edit { putInt(GUIDE_SHIFT, value.coerceIn(-MAX_SHIFT_MINUTES, MAX_SHIFT_MINUTES)) }
    fun setHardwareDecoding(value: Boolean) = edit { putBoolean(HARDWARE_DECODING, value) }
    fun setMatchFrameRate(value: Boolean) = edit { putBoolean(MATCH_FRAME_RATE, value) }

    var lastRefreshAt: Long
        get() = _values.value.lastRefreshAt
        set(value) = edit { putLong(LAST_REFRESH, value) }

    var lastGuideSyncAt: Long
        get() = _values.value.lastGuideSyncAt
        set(value) = edit { putLong(LAST_GUIDE_SYNC, value) }

    /** A failed automatic guide download waits an hour before the next one. */
    var lastGuideFailureAt: Long
        get() = prefs.getLong(LAST_GUIDE_FAILURE, 0L)
        set(value) = prefs.edit().putLong(LAST_GUIDE_FAILURE, value).apply()

    /** The account as JSON (XtreamAccount.toJson), with its password: private to the app, never backed up. */
    var account: String?
        get() = prefs.getString(ACCOUNT, null)
        // On disk before the new channels are used: a stopped app must not reopen them with the old account
        @SuppressLint("ApplySharedPref")
        set(value) {
            prefs.edit().putString(ACCOUNT, value).commit()
        }

    var lastChannelId: Long
        get() = prefs.getLong(LAST_CHANNEL, -1L)
        set(value) = prefs.edit().putLong(LAST_CHANNEL, value).apply()

    var lastCategoryKey: String?
        get() = prefs.getString(LAST_CATEGORY, null)
        set(value) = prefs.edit().putString(LAST_CATEGORY, value).apply()

    /** Language of the audio track the user chose last (the track's language), applied to the next channels. */
    var preferredAudioLang: String?
        get() = prefs.getString(AUDIO_LANG, null)
        set(value) = prefs.edit().putString(AUDIO_LANG, value).apply()

    /** Subtitle language chosen last; "off" when the user turned subtitles off. */
    var preferredSubtitleLang: String?
        get() = prefs.getString(SUB_LANG, null)
        set(value) = prefs.edit().putString(SUB_LANG, value).apply()

    /** Player picture: false shows it whole (Fit, default), true fills the screen cropping the edges. */
    var fillScreen: Boolean
        get() = prefs.getBoolean(FILL_SCREEN, false)
        set(value) = prefs.edit().putBoolean(FILL_SCREEN, value).apply()

    /** On disk at once: an erase must not come back after the app stops. */
    @SuppressLint("ApplySharedPref")
    fun clearAll() {
        prefs.edit().clear().commit()
        _values.value = read()
    }

    companion object {
        /** Guide correction: up to 12 hours either way */
        const val MAX_SHIFT_MINUTES = 12 * 60

        private const val ACCOUNT = "account"
        private const val FILL_SCREEN = "fill_screen"
        // Stored under its first name
        private const val GUIDE_SOURCE = "guide_source"
        private const val GUIDE_URL = "guide_url"
        private const val STREAM_FORMAT = "stream_format"
        private const val LAST_REFRESH = "last_refresh"
        private const val LAST_GUIDE_SYNC = "last_guide_sync"
        private const val LAST_GUIDE_FAILURE = "last_guide_failure"
        private const val LAST_CHANNEL = "last_channel"
        private const val LAST_CATEGORY = "last_category"
        private const val AUDIO_LANG = "audio_lang"
        private const val SUB_LANG = "sub_lang"
        private const val GUIDE_SHIFT = "guide_shift"
        private const val HARDWARE_DECODING = "hardware_decoding"
        private const val MATCH_FRAME_RATE = "match_frame_rate"
    }
}
