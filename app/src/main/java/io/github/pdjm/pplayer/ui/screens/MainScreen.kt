package io.github.pdjm.pplayer.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.VerticalDivider
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import io.github.pdjm.pplayer.data.db.CategoryItem
import io.github.pdjm.pplayer.data.db.ChannelEntity
import io.github.pdjm.pplayer.data.CategoryKey
import io.github.pdjm.pplayer.player.PlaybackController
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.pdjm.pplayer.R
import io.github.pdjm.pplayer.ui.AppViewModel
import io.github.pdjm.pplayer.ui.HomeViewModel
import io.github.pdjm.pplayer.ui.components.AppIcons

/**
 * Channels page. Phones: the category picker, search and settings on top, then the channel
 * playing (picture and its name), then the list. Wide screens: the categories in a column, the
 * picture with the programme beside it, the list below. While searching, the search field takes
 * the place of the top bar and the results replace the channels.
 */
@Composable
fun MainScreen(app: AppViewModel, home: HomeViewModel, playback: PlaybackController) {
    val searching by app.searching.collectAsStateWithLifecycle()
    val playing = playback.chosen.collectAsStateWithLifecycle().value
    val categoryList by home.categories.collectAsStateWithLifecycle()
    val categories = categoryList.orEmpty()
    val selected by home.selected.collectAsStateWithLifecycle()
    val windowWidth = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    if (windowWidth >= WIDE_DP.dp) {
        WideHome(app, home, playback, searching, playing, categories, selected)
    } else {
        PhoneHome(app, home, playback, searching, playing, categories, selected)
    }
}

@Composable
private fun PhoneHome(
    app: AppViewModel,
    home: HomeViewModel,
    playback: PlaybackController,
    searching: Boolean,
    playing: ChannelEntity?,
    categories: List<CategoryItem>,
    selected: CategoryKey,
) {
    // Transparent: the picture is drawn beneath the preview (VideoLayer)
    Scaffold(
        containerColor = Color.Transparent,
        // The camera too, not only the system bars (in landscape it is on a side); the keyboard as well
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            if (searching) {
                SearchBar(home, onClose = { app.setSearching(false) })
            } else {
                ChannelToolbar(
                    categories, selected, home,
                    onSearch = { app.setSearching(true) },
                    onSettings = { app.openSettings() },
                    modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            if (playing != null) {
                PlayerPreview(app, playback, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                NowPlayingStrip(playing)
            }
            HomeContent(app, home, searching, playing?.id, categories, selected)
        }
    }
}

@Composable
private fun WideHome(
    app: AppViewModel,
    home: HomeViewModel,
    playback: PlaybackController,
    searching: Boolean,
    playing: ChannelEntity?,
    categories: List<CategoryItem>,
    selected: CategoryKey,
) {
    Scaffold(containerColor = Color.Transparent, contentWindowInsets = WindowInsets.safeDrawing) { padding ->
        Row(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            Column(Modifier.width(320.dp).fillMaxHeight()) {
                if (searching) {
                    SearchBar(home, onClose = { app.setSearching(false) })
                } else {
                    Row(Modifier.fillMaxWidth().height(64.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.Live, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                        Text(
                            stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge,
                            maxLines = 1, modifier = Modifier.weight(1f).padding(start = 12.dp),
                        )
                        IconButton(onClick = { app.setSearching(true) }) { Icon(AppIcons.Search, stringResource(R.string.action_search), Modifier.size(22.dp)) }
                        IconButton(onClick = { app.openSettings() }) { Icon(AppIcons.Settings, stringResource(R.string.action_settings), Modifier.size(22.dp)) }
                    }
                }
                // Choosing a category while searching goes back to the channels
                CategoryPane(
                    categories, selected.takeUnless { searching }, home,
                    onSelect = {
                        home.select(it)
                        app.setSearching(false)
                    },
                    modifier = Modifier.weight(1f).padding(top = 8.dp),
                )
            }
            VerticalDivider()
            Column(Modifier.weight(1f).fillMaxHeight()) {
                if (playing != null) PlayingArea(app, home, playback, playing)
                Text(
                    if (searching) stringResource(R.string.action_search) else categoryName(selected, categories),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                )
                HomeContent(app, home, searching, playing?.id, categories, selected)
            }
        }
    }
}

/**
 * Wide screens: the picture with the channel and its programme beside it when 200 dp are left for
 * them (else the picture over the channel name). At most 45 % of the height, so the list keeps room.
 * The picture is not rounded: the video surface would not follow the corners.
 */
@Composable
private fun PlayingArea(app: AppViewModel, home: HomeViewModel, playback: PlaybackController, playing: ChannelEntity) {
    val screenHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
        val widest = screenHeight * 0.45f * 16f / 9f
        val besideWidth = minOf(maxWidth * 0.66f, widest)
        // The programme beside the picture whenever it has room (also a phone in landscape)
        val beside = maxWidth - besideWidth - 16.dp >= 200.dp
        val height = (if (beside) besideWidth else minOf(maxWidth, widest)) * 9f / 16f
        if (beside) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                PlayerPreview(app, playback, Modifier.width(height * 16f / 9f).height(height))
                NowNextPanel(playing, home, Modifier.weight(1f).height(height))
            }
        } else {
            Column {
                PlayerPreview(app, playback, Modifier.width(height * 16f / 9f).height(height))
                NowPlayingStrip(playing, Modifier.width(height * 16f / 9f))
            }
        }
    }
}

/** The search results, or the channels of the selected category, in the room left. */
@Composable
private fun ColumnScope.HomeContent(
    app: AppViewModel,
    home: HomeViewModel,
    searching: Boolean,
    playingId: Long?,
    categories: List<CategoryItem>,
    selected: CategoryKey,
) {
    Box(Modifier.weight(1f).fillMaxWidth()) {
        if (searching) {
            SearchResults(app, home, playingId)
        } else {
            Column(Modifier.fillMaxSize()) { ChannelsContent(app, home, playingId, categories, selected) }
        }
    }
}

/** Search field in place of the top bar: Back leaves the search, the cross clears it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchBar(home: HomeViewModel, onClose: () -> Unit) {
    val query by home.query.collectAsStateWithLifecycle()
    val field = remember { FocusRequester() }
    TopAppBar(
        navigationIcon = { IconButton(onClick = onClose) { Icon(AppIcons.Back, stringResource(R.string.action_back)) } },
        windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        title = {
            TextField(
                value = query,
                onValueChange = home::setQuery,
                placeholder = { Text(stringResource(R.string.search_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth().focusRequester(field),
            )
        },
        actions = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { home.setQuery("") }) { Icon(AppIcons.Close, stringResource(R.string.search_clear), Modifier.size(20.dp)) }
            }
        },
    )
    // Keyboard up for a new search, not over the results when coming back to them
    LaunchedEffect(Unit) { if (query.isBlank()) runCatching { field.requestFocus() } }
}
