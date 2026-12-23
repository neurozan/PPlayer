package io.github.pdjm.pplayer.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.pdjm.pplayer.R
import io.github.pdjm.pplayer.data.Names
import io.github.pdjm.pplayer.data.db.CategoryItem
import io.github.pdjm.pplayer.data.db.ChannelEntity
import io.github.pdjm.pplayer.data.db.shownLogo
import io.github.pdjm.pplayer.data.xtream.UNCATEGORIZED_ID
import io.github.pdjm.pplayer.ui.AppViewModel
import io.github.pdjm.pplayer.data.CategoryKey
import io.github.pdjm.pplayer.ui.HomeViewModel
import io.github.pdjm.pplayer.ui.components.AppIcons
import io.github.pdjm.pplayer.ui.components.ChannelLogo
import io.github.pdjm.pplayer.ui.components.focusRing
import io.github.pdjm.pplayer.ui.components.EmptyState
import io.github.pdjm.pplayer.ui.components.SearchField

/** Channel count and list (or the empty state) of the selected category. */
@Composable
internal fun ColumnScope.ChannelsContent(
    app: AppViewModel,
    home: HomeViewModel,
    playingId: Long?,
    categories: List<CategoryItem>,
    selected: CategoryKey,
) {
    val guideActive by home.guideActive.collectAsStateWithLifecycle()
    val channels by home.channels.collectAsStateWithLifecycle()
    // Favourites only, with two or more: an explicit mode to put them in order
    var reordering by rememberSaveable(selected) { mutableStateOf(false) }
    val canReorder = selected == CategoryKey.Favorites && channels.size >= 2
    if (reordering && canReorder) {
        FavoriteOrderEditor(channels, onSave = { home.saveFavoriteOrder(it); reordering = false }, onCancel = { reordering = false })
        return
    }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp).heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            pluralStringResource(R.plurals.channels_count, channels.size, channels.size),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (canReorder) {
            TextButton(onClick = { reordering = true }) {
                Icon(AppIcons.Reorder, null, Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.favorites_reorder))
            }
        }
    }
    Box(Modifier.weight(1f)) {
        if (channels.isEmpty()) {
            EmptyChannels(selected, categories, home, Modifier.padding(16.dp))
        } else {
            ChannelList(
                channels = channels,
                home = home,
                guideActive = guideActive,
                onPlay = app::play,
                playingId = playingId,
                contentPadding = PaddingValues(bottom = 16.dp),
            )
        }
    }
}

/**
 * Favourites in order: moved with the up and down buttons (no dragging needed), kept with Save;
 * Back or Cancel drops the changes. Favourites added meanwhile join at the end.
 */
@Composable
private fun ColumnScope.FavoriteOrderEditor(channels: List<ChannelEntity>, onSave: (List<Long>) -> Unit, onCancel: () -> Unit) {
    var draft by rememberSaveable { mutableStateOf(channels.map { it.id }) }
    val byId = channels.associateBy { it.id }
    val order = draft.filter { it in byId } + channels.map { it.id }.filterNot { it in draft }
    BackHandler(onBack = onCancel)
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
        TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
        Button(onClick = { onSave(order) }) { Text(stringResource(R.string.action_save)) }
    }
    fun move(index: Int, to: Int) {
        draft = order.toMutableList().apply { add(to, removeAt(index)) }
    }
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
        itemsIndexed(order, key = { _, id -> id }) { index, id ->
            val channel = byId.getValue(id)
            ListItem(
                headlineContent = { Text(channel.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingContent = {
                    ChannelLogo(channel.shownLogo, Modifier.size(40.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerHigh))
                },
                trailingContent = {
                    Row {
                        IconButton(onClick = { move(index, index - 1) }, enabled = index > 0) {
                            Icon(AppIcons.MoveUp, stringResource(R.string.favorites_move_up))
                        }
                        IconButton(onClick = { move(index, index + 1) }, enabled = index < order.lastIndex) {
                            Icon(AppIcons.MoveDown, stringResource(R.string.favorites_move_down))
                        }
                    }
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }
    }
}

/** The category list of the sheet, always shown beside the channels on wide screens. */
@Composable
internal fun CategoryPane(
    categories: List<CategoryItem>,
    selected: CategoryKey?,
    home: HomeViewModel,
    onSelect: (CategoryKey) -> Unit,
    modifier: Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    Column(modifier.padding(horizontal = 12.dp)) {
        SearchField(query, { query = it }, stringResource(R.string.category_search_placeholder), Modifier.padding(bottom = 12.dp))
        CategoryList(categories, selected, query, onSelect, home::togglePinned, Modifier.weight(1f))
    }
}

/** Width from which the categories get their own column. */
internal const val WIDE_DP = 840

/** Category label. */
@Composable
fun categoryName(key: CategoryKey, categories: List<CategoryItem>): String = when (key) {
    CategoryKey.Favorites -> stringResource(R.string.category_favorites)
    is CategoryKey.Provider -> categories.firstOrNull { it.id == key.id }?.label() ?: stringResource(R.string.channels_title)
}

/** Category name; channels the provider filed under no category share a local one. */
@Composable
fun CategoryItem.label(): String = if (id == UNCATEGORIZED_ID) stringResource(R.string.category_uncategorised) else name

@Composable
private fun EmptyChannels(selected: CategoryKey, categories: List<CategoryItem>, home: HomeViewModel, modifier: Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val first = categories.firstOrNull()
        if (selected == CategoryKey.Favorites && first != null) {
            EmptyState(
                icon = AppIcons.StarOutline,
                title = stringResource(R.string.empty_favorites_title),
                description = stringResource(R.string.empty_favorites_desc),
                action = { Button(onClick = { home.select(CategoryKey.Provider(first.id)) }) { Text(stringResource(R.string.browse_channels)) } },
            )
        } else {
            EmptyState(AppIcons.Tv, stringResource(R.string.empty_category_title), stringResource(R.string.empty_category_desc))
        }
    }
}

/** Phones, top of the screen: the category picker, search and settings. */
@Composable
internal fun ChannelToolbar(
    categories: List<CategoryItem>,
    selected: CategoryKey,
    home: HomeViewModel,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    Row(modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        CategoryPicker(categoryName(selected, categories), onClick = { open = true }, modifier = Modifier.weight(1f))
        IconButton(onClick = onSearch) { Icon(AppIcons.Search, stringResource(R.string.action_search), Modifier.size(22.dp)) }
        IconButton(onClick = onSettings) { Icon(AppIcons.Settings, stringResource(R.string.action_settings), Modifier.size(22.dp)) }
    }
    if (open) {
        CategorySheet(
            categories = categories,
            selected = selected,
            onSelect = {
                home.select(it)
                open = false
            },
            onTogglePin = home::togglePinned,
            onDismiss = { open = false },
        )
    }
}

/** Button with the current category and a chevron; opens the category list. */
@Composable
fun CategoryPicker(name: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(onClick = onClick, modifier = modifier) {
        Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Icon(AppIcons.ChevronDown, null, Modifier.size(ButtonDefaults.IconSize))
    }
}

/** Full category list in a bottom sheet, with a search field. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategorySheet(
    categories: List<CategoryItem>,
    selected: CategoryKey,
    onSelect: (CategoryKey) -> Unit,
    onTogglePin: (CategoryItem) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxHeight(0.85f).padding(horizontal = 16.dp)) {
            SearchField(query, { query = it }, stringResource(R.string.category_search_placeholder), Modifier.padding(bottom = 12.dp))
            CategoryList(categories, selected, query, onSelect, onTogglePin, Modifier.weight(1f))
        }
    }
}

/** Favourites first, then matching categories, with pinned categories at the top. */
@Composable
fun CategoryList(
    categories: List<CategoryItem>,
    selected: CategoryKey?,
    query: String,
    onSelect: (CategoryKey) -> Unit,
    onTogglePin: (CategoryItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val needle = query.trim()
    val filtered = remember(categories, needle) {
        val key = Names.searchKey(needle)
        categories.filter { Names.searchKey(it.name).contains(key) }
            .sortedBy { !it.pinned }
    }
    val favorites = stringResource(R.string.category_favorites)
    LazyColumn(modifier) {
        if (Names.searchKey(favorites).contains(Names.searchKey(needle))) item(key = "favorites") {
            CategoryRow(favorites, selected == CategoryKey.Favorites, onClick = { onSelect(CategoryKey.Favorites) })
        }
        items(filtered, key = { "category:" + it.id }) { category ->
            CategoryRow(
                category.label(),
                selected == CategoryKey.Provider(category.id),
                onClick = { onSelect(CategoryKey.Provider(category.id)) },
                pinned = category.pinned,
                onTogglePin = { onTogglePin(category) },
            )
        }
    }
}

@Composable
private fun CategoryRow(
    name: String,
    active: Boolean,
    onClick: () -> Unit,
    pinned: Boolean = false,
    onTogglePin: (() -> Unit)? = null,
) {
    // The pin is beside the clickable part, not in it: the remote's arrows do not go inside a focusable element
    Row(verticalAlignment = Alignment.CenterVertically) {
        NavigationDrawerItem(
            label = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            selected = active,
            onClick = onClick,
            modifier = Modifier.weight(1f).focusRing(RoundedCornerShape(50)),
        )
        if (onTogglePin != null) {
            IconButton(onClick = onTogglePin) {
                Icon(
                    AppIcons.Pin,
                    stringResource(if (pinned) R.string.categories_unpin else R.string.categories_pin),
                    tint = if (pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
