package io.github.pdjm.pplayer.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import io.github.pdjm.pplayer.container
import io.github.pdjm.pplayer.data.Settings

/**
 * The settings screens: what they show (options, account, refresh and guide status) and what
 * they change. Changes that touch the catalog or the guide go through the SyncCoordinator.
 */
class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application.container
    private val repository = app.channels
    private val settings = app.settings
    private val sync = app.sync

    val values = settings.values
    val account = repository.account
    val accountExpiresAt = repository.expiresAt
    val refreshState = repository.refreshState
    val guideState = app.guide.state

    /** The refresh button. */
    fun refreshNow() = sync.refresh()

    /** The guide sync button. */
    fun syncGuideNow() = sync.syncGuideNow()

    /** Guide source picked: downloaded now, or erased when OFF. */
    fun setGuideSource(source: Settings.GuideSource) {
        changeGuideSetting { settings.setGuideSource(source) }
    }

    /** Own guide address saved ([use]: and picked as the source). Null removes it. */
    fun setGuideUrl(url: String?, use: Boolean = false) = changeGuideSetting {
        settings.setGuideUrl(url)
        if (use && url != null) settings.setGuideSource(Settings.GuideSource.CUSTOM)
    }

    /** Guide hours corrected: applied when the programmes are shown, no download. */
    fun setGuideShift(minutes: Int) = settings.setGuideShiftMinutes(minutes)

    /** Applies from the next opening of a channel. */
    fun setStreamFormat(format: Settings.StreamFormat) = settings.setStreamFormat(format)

    /** Applies from the next opening of a channel. */
    fun setHardwareDecoding(on: Boolean) = settings.setHardwareDecoding(on)
    fun setMatchFrameRate(on: Boolean) = settings.setMatchFrameRate(on)

    /**
     * Only a change of the address in use matters: the previous guide is erased at once and the
     * new one downloaded. Saving the same value, or an address not in use, downloads nothing.
     */
    private fun changeGuideSetting(change: () -> Unit) {
        val before = repository.guideUrl()
        change()
        if (repository.guideUrl() != before) sync.guideSourceChanged()
    }
}
