package io.github.pdjm.pplayer.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import io.github.pdjm.pplayer.container
import io.github.pdjm.pplayer.data.CategoryKey
import io.github.pdjm.pplayer.data.Names
import io.github.pdjm.pplayer.data.db.CategoryItem
import io.github.pdjm.pplayer.data.db.ChannelEntity
import io.github.pdjm.pplayer.data.db.PinnedCategoryEntity
import io.github.pdjm.pplayer.data.db.ProgramEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * What a channel shows now and next, read at [at] (epoch seconds). [at] changes with every
 * reading, once a minute: rows are drawn again and the progress bar moves.
 */
data class NowNext(val now: ProgramEntity?, val next: ProgramEntity?, val at: Long)

/** Search results shown, and whether there were more than [HomeViewModel.SEARCH_LIMIT]. */
data class SearchPage(val channels: List<ChannelEntity>, val more: Boolean)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application.container
    private val db = app.database

    /** Null until Room has emitted the first list. */
    val categories: StateFlow<List<CategoryItem>?> = db.categories().list()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val favoriteIds: StateFlow<Set<Long>> = db.prefs().favoriteIds()
        .map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    private val _selected = MutableStateFlow(CategoryKey.decode(app.settings.lastCategoryKey) ?: CategoryKey.Favorites)
    val selected: StateFlow<CategoryKey> = _selected.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    /** Channels of the selected category. */
    val channels: StateFlow<List<ChannelEntity>> = _selected
        .flatMapLatest { key -> app.channels.channelsOf(key) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /**
     * Channels whose name contains the query (search page), 250 ms after the last key, older
     * searches dropped: at most [SEARCH_LIMIT], read with one more row so that exactly 300 results
     * and more than 300 can be told apart ([SearchPage.more]).
     */
    val searchResults: StateFlow<SearchPage> = _query.debounce(250)
        .flatMapLatest { text ->
            val search = Names.searchKey(text)
            if (search.isEmpty()) flowOf(emptyList()) else db.channels().search(search, SEARCH_LIMIT + 1)
        }
        .map { rows -> SearchPage(rows.take(SEARCH_LIMIT), rows.size > SEARCH_LIMIT) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), SearchPage(emptyList(), false))

    /**
     * The channel [step] places from [channel], round at the ends: in the list shown, else (opened
     * from the search or another category) in the channel's own category.
     */
    suspend fun nextChannel(channel: ChannelEntity, step: Int): ChannelEntity? {
        val list = channels.value.takeIf { list -> list.any { it.id == channel.id } }
            ?: app.channels.channelsOf(CategoryKey.Provider(channel.categoryId)).first()
        val at = list.indexOfFirst { it.id == channel.id }
        return if (at < 0) null else list[(at + step).mod(list.size)]
    }

    fun select(key: CategoryKey) {
        _selected.value = key
        app.settings.lastCategoryKey = key.encode()
    }

    fun setQuery(text: String) {
        _query.value = text
    }

    /** A guide source is selected: rows, the panel beside the picture and the player show the programmes. */
    val guideActive: StateFlow<Boolean> = app.settings.values
        .map { it.guideActive }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, app.settings.values.value.guideActive)

    // Read and write in one transaction: two quick taps are two toggles, not one
    fun toggleFavorite(channelId: Long) {
        viewModelScope.launch {
            db.withTransaction {
                val prefs = db.prefs()
                if (prefs.isFavorite(channelId)) {
                    prefs.removeFavorite(channelId)
                } else {
                    prefs.addFavorite(channelId)
                }
            }
        }
    }

    /** The favourites shown, in the order chosen; those unavailable now keep their order after them. */
    fun saveFavoriteOrder(shown: List<Long>) {
        viewModelScope.launch {
            db.withTransaction {
                val prefs = db.prefs()
                val shownSet = shown.toSet()
                val order = shown + prefs.favoriteOrder().filterNot { it in shownSet }
                order.forEachIndexed { index, id -> prefs.setFavoritePosition(id, index + 1L) }
            }
        }
    }

    fun togglePinned(category: CategoryItem) {
        viewModelScope.launch {
            db.withTransaction {
                val prefs = db.prefs()
                if (prefs.isPinned(category.id)) prefs.unpin(category.id) else prefs.pin(PinnedCategoryEntity(category.id))
            }
        }
    }

    // ---- Now / next, loaded for the rows on screen --------------------------------

    private val guideClock = app.foreground.flatMapLatest { onScreen ->
        flow {
            emit(onScreen)
            while (onScreen) {
                delay(60_000)
                emit(true)
            }
        }
    }

    /** The correction changes what is shown at once, without a download. */
    private val guideShift = app.settings.values.map { it.guideShiftMinutes * 60L }.distinctUntilChanged()

    fun nowNext(guideIds: Flow<Set<String>>): Flow<Map<String, NowNext>> = combine(
        guideIds.distinctUntilChanged(), app.guide.changes, guideClock, guideShift,
    ) { ids, _, onScreen, shift -> (if (onScreen) ids else emptySet()) to shift }
        .mapLatest { (ids, shift) -> loadNowNext(ids, shift) }

    /** Now and next of one channel, following its pairing (a guide synced while it plays). */
    fun nowNextOf(channelId: Long): Flow<NowNext?> =
        db.channels().guideIdOf(channelId).distinctUntilChanged().flatMapLatest { guideId ->
            if (guideId == null) flowOf(null) else nowNext(flowOf(setOf(guideId))).map { it[guideId] }
        }

    init {
        viewModelScope.launch {
            categories.collect { list -> if (list != null) fixSelection(list) }
        }
    }

    /** A new source opens on its first category (or the favourites); a category gone is replaced. */
    private suspend fun fixSelection(list: List<CategoryItem>) {
        // Everything erased: nothing to choose, and nothing to remember for the next source
        if (list.isEmpty()) return
        val key = _selected.value
        if (app.settings.lastCategoryKey == null) {
            // Nothing chosen on this source yet: the favourites, or the first category without them
            val noFavorites = db.channels().favorites().first().isEmpty()
            select(if (noFavorites) CategoryKey.Provider(list.first().id) else CategoryKey.Favorites)
        } else if (key is CategoryKey.Provider && list.none { it.id == key.id }) {
            select(CategoryKey.Provider(list.first().id))
        }
    }

    private suspend fun loadNowNext(ids: Set<String>, shiftSeconds: Long): Map<String, NowNext> {
        if (ids.isEmpty()) return emptyMap()
        val now = System.currentTimeMillis() / 1000
        val programmes = app.guide.programmes(ids, now, now + 12 * 3600, shiftSeconds)
        return ids.associateWith { id ->
            val list = programmes[id].orEmpty()
            val current = list.firstOrNull { it.start <= now && it.stop > now }
            val next = list.firstOrNull { it.start >= (current?.stop ?: now) }
            NowNext(current, next, now)
        }
    }

    companion object {
        /** Search results shown at most (the count says "300+" beyond) */
        const val SEARCH_LIMIT = 300
    }
}
