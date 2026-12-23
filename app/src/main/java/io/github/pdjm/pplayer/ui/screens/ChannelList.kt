package io.github.pdjm.pplayer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.pdjm.pplayer.R
import io.github.pdjm.pplayer.data.db.ChannelEntity
import io.github.pdjm.pplayer.data.db.shownLogo
import io.github.pdjm.pplayer.ui.AppViewModel
import io.github.pdjm.pplayer.ui.HomeViewModel
import io.github.pdjm.pplayer.ui.NowNext
import io.github.pdjm.pplayer.ui.components.AppIcons
import io.github.pdjm.pplayer.ui.components.ChannelLogo
import io.github.pdjm.pplayer.ui.components.focusRing
import io.github.pdjm.pplayer.ui.components.EmptyState
import io.github.pdjm.pplayer.ui.components.ProgrammeBar
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Channel rows for a category and for the search results. */
@Composable
fun ChannelList(
    channels: List<ChannelEntity>,
    home: HomeViewModel,
    guideActive: Boolean,
    onPlay: (ChannelEntity) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    /** The channel playing: its row is marked, and the list scrolls to it on arrival */
    playingId: Long? = null,
) {
    val state = rememberLazyListState()
    val favorites by home.favoriteIds.collectAsStateWithLifecycle()
    // Followed by the same request: a new list (a favourite removed, a refresh) does not empty the rows
    val currentChannels by rememberUpdatedState(channels)
    val nowNext = if (guideActive) {
        val programmes = remember(home, state) {
            // Read by blocks of rows around the screen: the request changes every GUIDE_BLOCK rows,
            // not with each row scrolled past, and the rows just below or above are ready
            home.nowNext(snapshotFlow { state.firstVisibleItemIndex / GUIDE_BLOCK to currentChannels }
                .distinctUntilChanged()
                .map { (block, list) ->
                    val from = ((block - 1) * GUIDE_BLOCK).coerceAtLeast(0)
                    val to = ((block + 2) * GUIDE_BLOCK).coerceAtMost(list.size)
                    if (from >= to) emptySet()
                    else list.subList(from, to).mapNotNullTo(HashSet()) { it.guideId }
                })
        }
        programmes.collectAsStateWithLifecycle(initialValue = emptyMap()).value
    } else emptyMap()
    val playingIndex = remember(playingId, channels) { channels.indexOfFirst { it.id == playingId } }
    LazyColumn(state = state, modifier = modifier.fillMaxSize(), contentPadding = contentPadding) {
        items(channels, key = { it.id }) { channel ->
            ChannelRow(channel, channel.id in favorites, channel.id == playingId,
                guideActive && channel.guideId != null, channel.guideId?.let { nowNext[it] },
                { onPlay(channel) }, { home.toggleFavorite(channel.id) })
        }
    }
    // Restore on arrival (also when data arrives later), not when favourites move an index.
    LaunchedEffect(playingId, playingIndex >= 0) {
        val index = playingIndex
        if (index >= 0) {
            if (state.layoutInfo.visibleItemsInfo.none { it.index == index }) state.scrollToItem(index)
        }
    }
}

@Composable
private fun ChannelRow(channel: ChannelEntity, favorite: Boolean, playing: Boolean,
    /** The row keeps the programme lines' room from the start: no jump when they arrive */
    hasGuide: Boolean, nowNext: NowNext?,
    onPlay: () -> Unit, onToggleFavorite: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    // The star is beside the clickable part, not in it: the remote's arrows do not go inside a focusable element
    Row(Modifier.background(if (playing) colors.secondaryContainer else Color.Transparent), verticalAlignment = Alignment.CenterVertically) {
        ListItem(
            headlineContent = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    channel.number?.let { Text(it.toString(), color = colors.onSurfaceVariant, maxLines = 1) }
                    Text(channel.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            supportingContent = if (!hasGuide) null else {
                {
                    // Same lines whether the programmes are known yet or not (empty until then)
                    val now = nowNext?.now
                    val next = nowNext?.next
                    val none = nowNext != null && now == null && next == null
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            if (none) stringResource(R.string.guide_none) else now?.title.orEmpty(),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (now != null) ProgrammeBar(now, nowNext.at) else Spacer(Modifier.height(4.dp))
                        Text(
                            next?.let { stringResource(R.string.channel_up_next, it.title) }.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            },
            leadingContent = {
                ChannelLogo(channel.shownLogo, Modifier.size(48.dp).clip(MaterialTheme.shapes.small).background(colors.surfaceContainerHigh))
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.weight(1f).focusRing().clickable(onClick = onPlay),
        )
        IconButton(onClick = onToggleFavorite, modifier = Modifier.padding(end = 8.dp)) {
            Icon(
                if (favorite) AppIcons.Star else AppIcons.StarOutline,
                stringResource(if (favorite) R.string.favorite_remove else R.string.favorite_add),
                tint = if (favorite) colors.primary else colors.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** Search results: the same rows and favourite actions as the channel list. */
@Composable
fun SearchResults(app: AppViewModel, home: HomeViewModel, playingId: Long?) {
    val query by home.query.collectAsStateWithLifecycle()
    val page by home.searchResults.collectAsStateWithLifecycle()
    val results = page.channels
    val guideActive by home.guideActive.collectAsStateWithLifecycle()
    val keyboard = LocalSoftwareKeyboardController.current
    Column(Modifier.fillMaxSize()) {
        val count = when {
            query.isBlank() -> null
            page.more -> stringResource(R.string.search_count_more, HomeViewModel.SEARCH_LIMIT)
            else -> pluralStringResource(R.plurals.channels_count, results.size, results.size)
        }
        if (count != null) {
            Text(count, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            when {
                query.isBlank() -> EmptyState(AppIcons.Search, stringResource(R.string.search_start_title), stringResource(R.string.search_start_desc), Modifier.padding(16.dp))
                results.isEmpty() -> EmptyState(AppIcons.Tv, stringResource(R.string.search_empty_title), stringResource(R.string.search_empty_desc), Modifier.padding(16.dp))
                else -> ChannelList(
                    channels = results, home = home, guideActive = guideActive,
                    onPlay = {
                        keyboard?.hide()
                        app.play(it)
                    },
                    playingId = playingId,
                    contentPadding = PaddingValues(bottom = 16.dp),
                )
            }
        }
    }
}

/** Rows per block for reading programmes (three blocks around the screen are read). */
private const val GUIDE_BLOCK = 50
