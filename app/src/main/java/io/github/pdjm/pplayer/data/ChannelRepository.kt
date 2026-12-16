package io.github.pdjm.pplayer.data

import androidx.room.withTransaction
import io.github.pdjm.pplayer.data.db.AppDatabase
import io.github.pdjm.pplayer.data.db.ChannelEntity
import io.github.pdjm.pplayer.data.xtream.Catalog
import io.github.pdjm.pplayer.data.xtream.XtreamAccount
import io.github.pdjm.pplayer.data.xtream.XtreamClient
import io.github.pdjm.pplayer.data.xtream.XtreamUrls
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/** The account and its channels. Connect, refresh and erase run one at a time (SyncCoordinator). */
class ChannelRepository(
    private val db: AppDatabase,
    private val loader: XtreamClient,
    private val settings: Settings,
) {
    sealed interface RefreshState {
        data object Idle : RefreshState
        data object Running : RefreshState
        data class Failed(val error: LoadError) : RefreshState
    }

    private val _account = MutableStateFlow<XtreamAccount?>(null)
    val account: StateFlow<XtreamAccount?> = _account.asStateFlow()

    /** Subscription end of [account], read and written with it. */
    private val _expiresAt = MutableStateFlow<Long?>(null)
    val expiresAt: StateFlow<Long?> = _expiresAt.asStateFlow()

    private val _refresh = MutableStateFlow<RefreshState>(RefreshState.Idle)
    val refreshState: StateFlow<RefreshState> = _refresh.asStateFlow()

    /** Reads the saved account: true when there is one and its channels are stored. */
    suspend fun restore(): Boolean = withContext(Dispatchers.IO) {
        val json = settings.account
        _expiresAt.value = json?.let(XtreamAccount::expiresAtFromJson)
        _account.value = json?.let(XtreamAccount::fromJson)
        _account.value != null && db.channels().count() > 0
    }

    /** Loads [account] and, on success only, makes it the current account. */
    suspend fun connect(account: XtreamAccount): Unit = withContext(Dispatchers.IO) {
        val catalog = Http.cancellable { calls -> loader.load(account, calls) }
        save(account, catalog)
        // A failed refresh of the previous source no longer applies
        _refresh.value = RefreshState.Idle
    }

    /** Reloads the current account; the stored channels stay when it fails (the settings say why). */
    suspend fun refresh() {
        val account = _account.value ?: return
        _refresh.value = RefreshState.Running
        try {
            val catalog = Http.cancellable { calls -> loader.load(account, calls) }
            withContext(Dispatchers.IO) { save(account, catalog) }
            _refresh.value = RefreshState.Idle
        } catch (e: CancellationException) {
            _refresh.value = RefreshState.Idle
            throw e
        } catch (e: Exception) {
            _refresh.value = RefreshState.Failed(LoadError.from(e))
        }
    }

    private suspend fun save(account: XtreamAccount, catalog: Catalog) {
        currentCoroutineContext().ensureActive()
        // Once the commit has begun it finishes: the channels and the account change together
        withContext(NonCancellable) { publish(account, catalog) }
    }

    private suspend fun publish(account: XtreamAccount, catalog: Catalog) {
        val previous = _account.value
        val providerChanged = previous != null && !previous.sameProvider(account)
        // Before the new list appears: the list screen then opens it on its first category
        if (providerChanged) settings.lastCategoryKey = null
        db.withTransaction {
            // Same provider: each channel keeps its guide channel and logo (new ones are paired by the next download)
            val pairing = if (providerChanged) emptyMap() else db.channels().pairing().associateBy { it.id }
            db.channels().deleteAll()
            db.categories().deleteAll()
            db.categories().insertAll(catalog.categories)
            db.channels().insertAll(catalog.channels.map { c -> pairing[c.id]?.let { c.copy(guideId = it.guideId, guideLogo = it.guideLogo) } ?: c })
            if (providerChanged) {
                db.prefs().clearFavorites()
                db.prefs().clearPinned()
                db.programs().deleteAll()
            }
        }
        settings.account = XtreamAccount.toJson(account, catalog.expiresAt)
        _expiresAt.value = catalog.expiresAt
        _account.value = account
        if (providerChanged) {
            settings.lastChannelId = -1L
            settings.lastGuideSyncAt = 0L
            settings.lastGuideFailureAt = 0L
        }
        settings.lastRefreshAt = System.currentTimeMillis()
    }

    /** Address the player opens for [channel]: built from the account, never stored. */
    fun streamUrl(channel: ChannelEntity): String? = _account.value?.let {
        XtreamUrls.stream(it, channel.id, settings.values.value.streamFormat.extension)
    }

    /** Channels of a category entry, in the order the list shows them. */
    fun channelsOf(key: CategoryKey): Flow<List<ChannelEntity>> = when (key) {
        CategoryKey.Favorites -> db.channels().favorites()
        is CategoryKey.Provider -> db.channels().byCategory(key.id)
    }

    /** Address of the guide the user chose: the provider's or their own. Null: no guide is downloaded. */
    fun guideUrl(): String? {
        val values = settings.values.value
        return when (values.guideSource) {
            Settings.GuideSource.OFF -> null
            Settings.GuideSource.PROVIDER -> _account.value?.let(XtreamUrls::guide)
            Settings.GuideSource.CUSTOM -> values.guideUrl
        }
    }

    /** Erases what the app stored: account, channels, favourites, guide and settings. */
    suspend fun eraseAll() = withContext(Dispatchers.IO) {
        _account.value = null
        _expiresAt.value = null
        db.clearAllTables()
        settings.clearAll()
        _refresh.value = RefreshState.Idle
    }
}
