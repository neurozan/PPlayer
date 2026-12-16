@file:OptIn(ExperimentalLayoutApi::class)

package io.github.pdjm.pplayer.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.pdjm.pplayer.BuildConfig
import io.github.pdjm.pplayer.R
import io.github.pdjm.pplayer.data.ChannelRepository
import io.github.pdjm.pplayer.data.Settings
import io.github.pdjm.pplayer.data.epg.GuideRepository
import io.github.pdjm.pplayer.ui.HomeViewModel
import io.github.pdjm.pplayer.ui.SettingsViewModel
import io.github.pdjm.pplayer.ui.components.AppIcons
import io.github.pdjm.pplayer.ui.message
import io.github.pdjm.pplayer.ui.rememberIsTv
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date

// ---- Building blocks of the sections ----------------------------------------------------

/** Card of a section with its title and optional header buttons. */
@Composable
private fun SettingsCard(
    title: String,
    icon: ImageVector?,
    actions: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        FlowRow(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.align(Alignment.CenterVertically), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (icon != null) Icon(icon, null, Modifier.size(20.dp))
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            if (actions != null) {
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
            }
        }
        Column(Modifier.padding(bottom = 8.dp), content = content)
    }
}

private val rowColors @Composable get() = ListItemDefaults.colors(containerColor = Color.Transparent)

/** Option with a label and a description; the whole row toggles. */
@Composable
private fun ToggleOption(label: String, description: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        supportingContent = if (description == null) null else { { Text(description) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        colors = rowColors,
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
    )
}

@Composable
private fun OptionRow(
    label: String,
    description: String?,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    ListItem(
        headlineContent = { Text(label) },
        supportingContent = if (description == null) null else { { Text(description, maxLines = 3, overflow = TextOverflow.Ellipsis) } },
        trailingContent = trailing,
        colors = rowColors,
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
    )
}

/** One choice among a few (stream format, guide source): the label, then one row per choice. */
@Composable
private fun ChoiceOption(label: String, description: String?, choices: List<String>, selected: Int, onPick: (Int) -> Unit) {
    OptionRow(label, description)
    Column(Modifier.selectableGroup().padding(bottom = 8.dp)) {
        choices.forEachIndexed { index, choice ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .selectable(selected = index == selected, onClick = { onPick(index) }, role = Role.RadioButton)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                RadioButton(selected = index == selected, onClick = null)
                Text(choice, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun InfoItem(label: String, value: String) {
    ListItem(
        overlineContent = { Text(label) },
        headlineContent = { Text(value, maxLines = 3, overflow = TextOverflow.Ellipsis) },
        colors = rowColors,
    )
}

@Composable
private fun StatusText(text: String, color: Color, busy: Boolean = false) {
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        Text(text, style = MaterialTheme.typography.bodySmall, color = color)
    }
}

/** Button content: a leading icon and the label. */
@Composable
private fun IconLabel(icon: ImageVector, text: String) {
    Icon(icon, null, Modifier.size(ButtonDefaults.IconSize))
    Spacer(Modifier.size(ButtonDefaults.IconSpacing))
    Text(text)
}

// ---- Sections ---------------------------------------------------------------------------

@Composable
internal fun SourceSection(settings: SettingsViewModel, home: HomeViewModel, onEditSource: () -> Unit) {
    val values by settings.values.collectAsStateWithLifecycle()
    val account by settings.account.collectAsStateWithLifecycle()
    val expiresAt by settings.accountExpiresAt.collectAsStateWithLifecycle()
    val refresh by settings.refreshState.collectAsStateWithLifecycle()
    val categoryList by home.categories.collectAsStateWithLifecycle()
    val categories = categoryList.orEmpty()
    val refreshing = refresh == ChannelRepository.RefreshState.Running
    val colors = MaterialTheme.colorScheme

    SettingsCard(
        title = stringResource(R.string.settings_source_title),
        icon = AppIcons.Sources,
        actions = {
            FilledTonalButton(onClick = settings::refreshNow, enabled = !refreshing, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
                IconLabel(AppIcons.Refresh, stringResource(if (refreshing) R.string.settings_refreshing else R.string.settings_refresh))
            }
            OutlinedButton(onClick = onEditSource) { Text(stringResource(R.string.settings_edit)) }
        },
    ) {
        when (val s = account) {
            null -> InfoItem(stringResource(R.string.settings_source_title), "—")
            else -> {
                InfoItem(stringResource(R.string.setup_server), s.server)
                InfoItem(stringResource(R.string.setup_username), s.username)
                expiresAt?.let {
                    InfoItem(stringResource(R.string.settings_account_expires), formatDate(it * 1000))
                }
            }
        }
        // While it runs, the button says so
        (refresh as? ChannelRepository.RefreshState.Failed)?.let { StatusText(stringResource(it.error.message()), colors.error) }
        values.lastRefreshAt.takeIf { it > 0 }?.let {
            StatusText(stringResource(R.string.settings_last_update, formatDateTime(it)), colors.onSurfaceVariant)
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        // One under the other: side by side, large counts no longer fit a phone
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            BigStat(categories.sumOf { it.channelCount }, R.plurals.stat_channels)
            BigStat(categories.size, R.plurals.stat_categories)
        }
    }
}

/** Programme information: one choice of source (off, provider, own address), the correction and the sync. */
@Composable
internal fun GuideSection(settings: SettingsViewModel) {
    val values by settings.values.collectAsStateWithLifecycle()
    val guideState by settings.guideState.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    // The own address is asked before that source is picked; cancelling keeps the previous source
    var editing by rememberSaveable { mutableStateOf(false) }

    SettingsCard(stringResource(R.string.settings_guide), icon = null) {
        val sources = Settings.GuideSource.entries
        ChoiceOption(
            stringResource(R.string.settings_guide_source), stringResource(R.string.settings_guide_source_desc),
            listOf(
                stringResource(R.string.settings_guide_off),
                stringResource(R.string.settings_guide_source_provider),
                stringResource(R.string.settings_guide_source_custom),
            ),
            sources.indexOf(values.guideSource),
        ) { index ->
            val source = sources[index]
            if (source == Settings.GuideSource.CUSTOM && values.guideUrl == null) editing = true
            else {
                editing = false
                settings.setGuideSource(source)
            }
        }
        if (editing) {
            GuideUrlForm(
                current = values.guideUrl,
                onSave = { url ->
                    settings.setGuideUrl(url, use = true)
                    editing = false
                },
                onCancel = { editing = false },
            )
        } else if (values.guideSource == Settings.GuideSource.CUSTOM && values.guideUrl != null) {
            OptionRow(
                stringResource(R.string.settings_guide_url_edit),
                stringResource(R.string.settings_guide_url_set, shortAddress(values.guideUrl!!)),
                onClick = { editing = true },
            ) { Icon(AppIcons.ChevronRight, null, Modifier.size(20.dp)) }
        }
        if (values.guideActive) {
            GuideShiftOption(values.guideShiftMinutes, settings::setGuideShift)
            val syncing = guideState is GuideRepository.SyncState.Running
            FilledTonalButton(
                onClick = settings::syncGuideNow, enabled = !syncing,
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            ) { IconLabel(AppIcons.Refresh, stringResource(R.string.settings_guide_sync)) }
            val last = values.lastGuideSyncAt
            when (val g = guideState) {
                is GuideRepository.SyncState.Running -> StatusText(pluralStringResource(R.plurals.settings_guide_syncing, g.programmes, g.programmes), colors.primary, busy = true)
                else -> {
                    (g as? GuideRepository.SyncState.Failed)?.let { StatusText(stringResource(it.error.message()), colors.error) }
                    if (last > 0) {
                        StatusText(stringResource(R.string.settings_last_update, formatDateTime(last)), colors.onSurfaceVariant)
                    } else {
                        StatusText(stringResource(R.string.settings_guide_never), colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** Scheme and host only: the full address may carry a token. */
private fun shortAddress(url: String): String = url.toHttpUrlOrNull()?.let { "${it.scheme}://${it.host}" } ?: "—"

/** Own guide address, starting from the [current] one: http(s) with a host; empty removes it. */
@Composable
private fun GuideUrlForm(current: String?, onSave: (String?) -> Unit, onCancel: () -> Unit) {
    // Not kept in the state Android saves: the address may carry a token
    var text by remember { mutableStateOf(current.orEmpty()) }
    var invalid by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = {
                text = it
                invalid = false
            },
            label = { Text(stringResource(R.string.settings_guide_url)) },
            placeholder = { Text("https://…/epg.xml.gz") },
            supportingText = {
                Text(stringResource(if (invalid) R.string.input_guide_url else R.string.settings_guide_url_desc))
            },
            isError = invalid,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
            Button(onClick = {
                val url = text.trim()
                when {
                    url.isEmpty() -> onSave(null)
                    GuideRepository.guideAddress(url) == null -> invalid = true
                    else -> onSave(url)
                }
            }) { Text(stringResource(R.string.action_save)) }
        }
    }
}

/** Guide hours moved by whole hours, −12 to +12 (applied when shown; nothing is downloaded). */
@Composable
private fun GuideShiftOption(minutes: Int, onChange: (Int) -> Unit) {
    val hours = minutes / 60
    val label = if (hours > 0) "+$hours" else hours.toString()
    OptionRow(stringResource(R.string.settings_guide_shift), stringResource(R.string.settings_guide_shift_desc)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedIconButton(onClick = { onChange((hours - 1) * 60) }, enabled = hours > -12) { Text("−") }
            Text(
                stringResource(R.string.settings_guide_shift_value, label),
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(min = 48.dp),
            )
            OutlinedIconButton(onClick = { onChange((hours + 1) * 60) }, enabled = hours < 12) { Text("+") }
        }
    }
}

@Composable
private fun BigStat(value: Int, label: Int) {
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(NumberFormat.getIntegerInstance().format(value), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
        Text(pluralStringResource(label, value), style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 3.dp))
    }
}

/** Playback: stream format and hardware decoding (from the next channel opened); on TVs, the refresh rate. */
@Composable
internal fun PlaybackSection(settings: SettingsViewModel) {
    val values by settings.values.collectAsStateWithLifecycle()
    SettingsCard(stringResource(R.string.settings_playback_title), icon = null) {
        val formats = listOf(Settings.StreamFormat.TS, Settings.StreamFormat.HLS)
        ChoiceOption(
            stringResource(R.string.settings_stream_format), stringResource(R.string.settings_stream_format_desc),
            listOf("MPEG-TS", "HLS"), formats.indexOf(values.streamFormat),
        ) { settings.setStreamFormat(formats[it]) }
        ToggleOption(
            stringResource(R.string.settings_hardware_decoding),
            stringResource(R.string.settings_hardware_decoding_desc),
            values.hardwareDecoding,
            settings::setHardwareDecoding,
        )
        // Phones and tablets have no 50 Hz modes to switch to
        if (rememberIsTv()) {
            ToggleOption(
                stringResource(R.string.settings_match_frame_rate),
                stringResource(R.string.settings_match_frame_rate_desc),
                values.matchFrameRate,
                settings::setMatchFrameRate,
            )
        }
    }
}

@Composable
internal fun DataSection(onErase: () -> Unit) {
    SettingsCard(stringResource(R.string.settings_data_title), icon = null) {
        OptionRow(stringResource(R.string.settings_erase), stringResource(R.string.settings_erase_desc))
        Button(
            onClick = onErase,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        ) { Text(stringResource(R.string.settings_erase_button)) }
    }
}

@Composable
internal fun AboutSection() {
    SettingsCard(stringResource(R.string.settings_about), icon = AppIcons.About) {
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(AppIcons.Live, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(96.dp))
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
            Text(
                stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
            )
            Text(
                stringResource(R.string.about_text),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 480.dp),
            )
        }
    }
}

private fun formatDate(millis: Long): String = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(millis))

private fun formatDateTime(millis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(millis))
