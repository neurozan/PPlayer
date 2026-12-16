package io.github.pdjm.pplayer.data

import io.github.pdjm.pplayer.data.epg.GuideRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Everything that changes the channels or the guide: the automatic refresh, the buttons, guide
 * downloads, and (through [alone]) connecting a source and erasing. One at a time: a new job
 * stops the one running. Call from the main thread.
 */
class SyncCoordinator(
    private val scope: CoroutineScope,
    private val repository: ChannelRepository,
    private val guide: GuideRepository,
    private val settings: Settings,
) {
    private val lock = Mutex()
    private var job: Job? = null

    /** Connect or erase: what runs is stopped, then [block] runs alone. */
    suspend fun alone(block: suspend () -> Unit) {
        job?.cancel()
        lock.withLock { block() }
    }

    /** App on screen, then every hour: channels older than 12 h, then the guide if it is due. */
    fun maintain() {
        // Something runs already: it is not stopped for a check
        if (job?.isActive == true) return
        exclusive {
            if (isOld(settings.lastRefreshAt)) repository.refresh()
            syncGuide()
        }
    }

    /** The refresh button: the channels, then the guide for them. */
    fun refresh() = exclusive {
        repository.refresh()
        syncGuide()
    }

    /** The guide sync button. */
    fun syncGuideNow() = exclusive { syncGuide(force = true) }

    /**
     * Another guide address in use, or none: the old guide goes, the new one is downloaded.
     * Marked at once: stopped before it runs (app left, another request), the next sync still
     * erases the old guide first.
     */
    fun guideSourceChanged() {
        settings.lastGuideSyncAt = 0L
        // A failure of the previous source does not delay the new one
        settings.lastGuideFailureAt = 0L
        exclusive { syncGuide(force = true) }
    }

    /** App out of sight: downloads stop; what is due runs when it comes back. */
    fun stopForBackground() {
        job?.cancel()
    }

    private fun exclusive(block: suspend () -> Unit) {
        job?.cancel()
        job = scope.launch { lock.withLock { block() } }
    }

    /**
     * Downloads the guide when [force]d, or when due: never downloaded, older than the channels
     * (new ones to pair) or older than 12 h. After a failure, automatic downloads wait an hour.
     */
    private suspend fun syncGuide(force: Boolean = false) {
        val last = settings.lastGuideSyncAt
        // Not downloaded from the current source: nothing of another one may stay (cheap when empty)
        if (last == 0L) guide.clear()
        val url = repository.guideUrl() ?: return
        val due = last == 0L || last < settings.lastRefreshAt || isOld(last)
        if (!force && (!due || !isOld(settings.lastGuideFailureAt, HOUR_MS))) return
        try {
            withContext(Dispatchers.IO) { guide.sync(url) }
            settings.lastGuideSyncAt = System.currentTimeMillis()
            settings.lastGuideFailureAt = 0L
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The reason is shown in the settings (GuideRepository.state)
            settings.lastGuideFailureAt = System.currentTimeMillis()
        }
    }

    /** Also a date in the future: the clock was set back, so it cannot be trusted. */
    private fun isOld(at: Long, interval: Long = INTERVAL_MS) = System.currentTimeMillis() - at !in 0 until interval

    companion object {
        const val HOUR_MS = 3_600_000L
        const val INTERVAL_MS = 12 * HOUR_MS
    }
}
