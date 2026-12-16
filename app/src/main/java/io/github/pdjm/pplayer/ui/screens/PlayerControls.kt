package io.github.pdjm.pplayer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pdjm.pplayer.R
import io.github.pdjm.pplayer.player.LivePlayer
import io.github.pdjm.pplayer.player.Track
import io.github.pdjm.pplayer.ui.NowNext
import io.github.pdjm.pplayer.ui.components.AppIcons
import io.github.pdjm.pplayer.ui.components.Edge
import io.github.pdjm.pplayer.ui.components.ProgrammeBar
import io.github.pdjm.pplayer.ui.components.edgeLine
import io.github.pdjm.pplayer.ui.components.focusRing
import io.github.pdjm.pplayer.ui.components.formatTime
import io.github.pdjm.pplayer.ui.components.timeRange
import io.github.pdjm.pplayer.ui.theme.AppColors
import java.util.Locale
import kotlin.math.roundToLong
import kotlinx.coroutines.delay

// ---- PlayerControls ---------------------------------------------------------------------------

@Composable
internal fun PlayerControls(
    title: String,
    number: Int?,
    paused: Boolean,
    muted: Boolean,
    resize: LivePlayer.ResizeMode,
    tracksOpen: Boolean,
    tracks: List<Track>,
    infoOpen: Boolean,
    info: LivePlayer.StreamInfo?,
    moreOpen: Boolean,
    onClose: () -> Unit,
    onPause: () -> Unit,
    onMute: () -> Unit,
    onTracks: () -> Unit,
    onPickTrack: (Track?, Track.Type) -> Unit,
    onMore: () -> Unit,
    onResize: () -> Unit,
    onInfo: () -> Unit,
    /** Where the remote starts in the controls: pause */
    focus: FocusRequester,
) {
    val padX = 20.dp
    val padY = 16.dp
    // The picture goes under the camera; the controls stay clear of it, on the sides and on the
    // edge each bar touches (a tablet's camera is above the picture in landscape)
    val cutoutTop = WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
    val cutoutBottom = WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)

    val closeLabel = stringResource(R.string.player_exit_full_screen)
    val subtitles = tracks.any { it.type == Track.Type.SUBTITLE }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(AppColors.Scrim)
                    .windowInsetsPadding(cutoutTop)
                    .padding(start = padX, end = padX, top = padY, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier.weight(1f).padding(end = 32.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    number?.let {
                        Text(it.toString(), color = AppColors.Accent, fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 1,
                            modifier = Modifier.clip(RoundedCornerShape(4.dp))
                                .background(AppColors.Selection).padding(horizontal = 8.dp, vertical = 4.dp))
                    }
                    Text(
                        title,
                        color = AppColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                FilledTonalIconButton(onClick = onClose, modifier = Modifier.focusRing(CircleShape)) { Icon(AppIcons.FullScreenExit, closeLabel, Modifier.size(22.dp)) }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .background(AppColors.Scrim)
                    .windowInsetsPadding(cutoutBottom)
                    .padding(start = padX, end = padX, top = 24.dp, bottom = padY),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayerButton(
                        if (paused) AppIcons.Play else AppIcons.Pause,
                        stringResource(if (paused) R.string.player_play else R.string.player_pause),
                        onPause,
                        modifier = Modifier.focusRequester(focus),
                    )
                    PlayerButton(if (muted) AppIcons.VolumeMute else AppIcons.VolumeHigh, stringResource(if (muted) R.string.player_unmute else R.string.player_mute), onMute)
                }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    // Live streams rarely carry subtitles or a second language: shown only when there is a choice
                    if (hasTrackChoice(tracks)) {
                        PlayerButton(
                            AppIcons.AudioSub,
                            stringResource(if (subtitles) R.string.player_tracks else R.string.player_audio),
                            onTracks,
                            active = tracksOpen,
                        )
                    }
                    // "More": picture fit or fill, and the stream information; no further levels
                    Box {
                        PlayerButton(AppIcons.More, stringResource(R.string.player_more), onMore, active = moreOpen || infoOpen)
                        DropdownMenu(expanded = moreOpen, onDismissRequest = onMore) {
                            val fill = resize == LivePlayer.ResizeMode.FILL
                            DropdownMenuItem(
                                text = { Text(stringResource(if (fill) R.string.player_aspect_fit else R.string.player_aspect_fill)) },
                                leadingIcon = { Icon(if (fill) AppIcons.AspectFit else AppIcons.AspectFill, null, Modifier.size(20.dp)) },
                                onClick = onResize,
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.player_info)) },
                                leadingIcon = { Icon(AppIcons.Info, null, Modifier.size(20.dp)) },
                                onClick = onInfo,
                            )
                        }
                    }
                }
            }
        }
        // Over the picture, above the bar: the bar itself does not move
        if (tracksOpen) {
            TracksPopup(tracks, onPickTrack, Modifier.align(Alignment.BottomEnd).windowInsetsPadding(cutoutBottom).padding(end = padX, bottom = padY + 50.dp))
        }
        if (infoOpen) {
            InfoPopup(info, Modifier.align(Alignment.BottomEnd).windowInsetsPadding(cutoutBottom).padding(end = padX, bottom = padY + 50.dp))
        }
    }
}

/** Codec, picture, sound and decoder of the stream on screen (to tell a broken stream from a decoder problem). */
@Composable
private fun InfoPopup(info: LivePlayer.StreamInfo?, modifier: Modifier) {
    val shape = RoundedCornerShape(8.dp)
    val unknown = stringResource(R.string.info_unknown)
    val video = info?.let {
        listOfNotNull(
            it.videoCodec,
            if (it.width != null && it.height != null) "${it.width}×${it.height}" else null,
            it.fps?.takeIf { fps -> fps > 0 }?.let { fps -> "${decimal(fps, 2)} fps" },
            bitrate(it.videoBitrate),
        ).joinToString(" · ")
    }
    val audio = info?.let {
        listOfNotNull(
            it.audioCodec,
            it.audioChannels?.let { n -> stringResource(R.string.info_channels, n) },
            it.sampleRate?.takeIf { rate -> rate > 0 }?.let { rate -> "${decimal(rate / 1000.0, 1)} kHz" },
            bitrate(it.audioBitrate),
        ).joinToString(" · ")
    }
    val decoding = info?.let {
        it.hardwareDecoder?.let { name -> stringResource(R.string.info_hardware, name) } ?: stringResource(R.string.info_software)
    }
    Column(
        modifier
            .widthIn(max = 416.dp)
            .fillMaxWidth(0.9f)
            .clip(shape)
            .background(AppColors.PlayerPanel)
            .border(1.dp, AppColors.BorderDefault, shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.player_info).uppercase(), color = AppColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        InfoLine(stringResource(R.string.info_video), video?.ifEmpty { null } ?: unknown)
        InfoLine(stringResource(R.string.info_audio), audio?.ifEmpty { null } ?: unknown)
        InfoLine(stringResource(R.string.info_decoding), decoding ?: unknown)
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, color = AppColors.TextMuted, fontSize = 13.sp, modifier = Modifier.widthIn(min = 112.dp))
        Text(value, color = AppColors.TextPrimary, fontSize = 13.sp)
    }
}

/** Bits per second as "4.2 Mb/s" / "128 kb/s"; null when the stream does not say. */
private fun bitrate(bits: Double?): String? = when {
    bits == null || bits <= 0 -> null
    bits >= 1_000_000 -> "${decimal(bits / 1_000_000, 1)} Mb/s"
    else -> "${(bits / 1_000).roundToLong()} kb/s"
}

/** "25", "29.97", "44.1" (in the device's number format). */
private fun decimal(value: Double, digits: Int): String =
    if (value % 1.0 == 0.0) value.toLong().toString()
    else String.format(Locale.getDefault(), "%.${digits}f", value).trimEnd('0').trimEnd('.', ',')

/** True when the stream has something to pick: a second audio language or subtitles. */
internal fun hasTrackChoice(tracks: List<Track>): Boolean =
    tracks.count { it.type == Track.Type.AUDIO } > 1 || tracks.any { it.type == Track.Type.SUBTITLE }

@Composable
private fun PlayerButton(icon: ImageVector, label: String, onClick: () -> Unit, active: Boolean = false, modifier: Modifier = Modifier) {
    IconButton(
        onClick = onClick,
        modifier = modifier.focusRing(CircleShape),
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
            contentColor = Color.White,
        ),
    ) { Icon(icon, label) }
}

/** Audio & Subtitles menu over the controls; the subtitles column only when there are some. */
@Composable
private fun TracksPopup(tracks: List<Track>, onPick: (Track?, Track.Type) -> Unit, modifier: Modifier) {
    val audio = tracks.filter { it.type == Track.Type.AUDIO }
    val subtitles = tracks.filter { it.type == Track.Type.SUBTITLE }
    val shape = RoundedCornerShape(8.dp)
    val twoColumns = subtitles.isNotEmpty()
    // Never taller than the space above the bar
    Row(
        modifier
            .widthIn(max = if (twoColumns) 600.dp else 320.dp)
            .fillMaxWidth(0.9f)
            .heightIn(max = 348.dp)
            .fillMaxHeight(0.6f)
            .clip(shape)
            .background(AppColors.PlayerPanel)
            .border(1.dp, AppColors.BorderDefault, shape),
    ) {
        TrackColumn(
            header = stringResource(R.string.tracks_audio_count, audio.size),
            modifier = Modifier.weight(1f).then(if (twoColumns) Modifier.edgeLine(Edge.END, 1.dp, AppColors.BorderDefault) else Modifier),
        ) {
            if (audio.isEmpty()) item { TrackItem(stringResource(R.string.tracks_none), selected = false, onClick = {}) }
            items(audio, key = { "a${it.id}" }) { track ->
                TrackItem(trackLabel(track), track.selected, { onPick(track, Track.Type.AUDIO) })
            }
        }
        if (twoColumns) {
            TrackColumn(header = stringResource(R.string.tracks_subtitles_count, subtitles.size), modifier = Modifier.weight(1f)) {
                item { TrackItem(stringResource(R.string.tracks_off), subtitles.none { it.selected }, { onPick(null, Track.Type.SUBTITLE) }) }
                items(subtitles, key = { "s${it.id}" }) { track ->
                    TrackItem(trackLabel(track), track.selected, { onPick(track, Track.Type.SUBTITLE) })
                }
            }
        }
    }
}

@Composable
private fun TrackColumn(header: String, modifier: Modifier, content: LazyListScope.() -> Unit) {
    Column(modifier.fillMaxHeight()) {
        Text(
            header.uppercase(),
            color = AppColors.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .fillMaxWidth()
                .background(AppColors.SurfaceSubtle)
                .edgeLine(Edge.BOTTOM, 1.dp, AppColors.BorderDefault)
                .padding(16.dp),
        )
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp), content = content)
    }
}

@Composable
private fun TrackItem(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .focusRing()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(16.dp)) {
            if (selected) Icon(AppIcons.Check, null, tint = AppColors.TextPrimary, modifier = Modifier.size(16.dp))
        }
        Text(
            label,
            color = if (selected) AppColors.TextPrimary else AppColors.TextSecondary,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun trackLabel(track: Track): String {
    val language = track.lang?.let { code ->
        Locale.forLanguageTag(code).displayLanguage.takeIf { it.isNotBlank() && it != code } ?: code
    }
    val parts = listOfNotNull(
        language ?: stringResource(R.string.tracks_unknown_language),
        track.title?.takeIf { it != track.lang },
        track.codec?.uppercase(),
        track.channels?.let { stringResource(R.string.tracks_channels, it) },
    )
    return parts.joinToString(" · ")
}

// ---- Programme banner ---------------------------------------------------------

@Composable
internal fun ProgrammeBanner(nowNext: NowNext) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier
            .widthIn(max = 384.dp)
            .fillMaxWidth(0.8f)
            .clip(shape)
            .background(AppColors.PlayerPanel)
            .border(1.dp, AppColors.BorderSubtle, shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        nowNext.now?.let { now ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(now.title, color = AppColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(timeRange(now), color = AppColors.TextMuted, fontSize = 12.sp)
            }
            ProgrammeBar(now, nowNext.at)
        }
        nowNext.next?.let { next ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.channel_up_next, next.title), color = AppColors.TextMuted,
                    fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(formatTime(next.start), color = AppColors.TextMuted, fontSize = 12.sp)
            }
        }
    }
}

/**
 * The controls hide 5 s after they were shown or last touched ([touches] goes up), unless
 * [hold] (paused, an error on screen). Shared by the picture above the list and the full screen.
 */
@Composable
internal fun HideControlsLater(shown: Boolean, touches: Int, hold: Boolean, hide: () -> Unit) {
    LaunchedEffect(shown, touches, hold) {
        if (shown && !hold) {
            delay(5_000)
            hide()
        }
    }
}
