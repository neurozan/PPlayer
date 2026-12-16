package io.github.pdjm.pplayer.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.pdjm.pplayer.R
import io.github.pdjm.pplayer.data.db.ChannelEntity
import io.github.pdjm.pplayer.data.db.shownLogo
import io.github.pdjm.pplayer.player.PlaybackController
import io.github.pdjm.pplayer.ui.AppViewModel
import io.github.pdjm.pplayer.ui.HomeViewModel
import io.github.pdjm.pplayer.ui.LocalVideoSlot
import io.github.pdjm.pplayer.ui.NowNext
import io.github.pdjm.pplayer.ui.components.AppIcons
import io.github.pdjm.pplayer.ui.components.ChannelLogo
import io.github.pdjm.pplayer.ui.components.ProgrammeBar
import io.github.pdjm.pplayer.ui.components.focusRing
import io.github.pdjm.pplayer.ui.components.timeRange
import io.github.pdjm.pplayer.ui.description
import io.github.pdjm.pplayer.ui.heading
import io.github.pdjm.pplayer.ui.theme.AppColors
import io.github.pdjm.pplayer.ui.videoSlot

/**
 * The channel playing, above the list: pause, sound, previous channel and full screen.
 * A tap shows or hides the buttons; they hide after 5 s, except while paused.
 * What plays is the PlaybackController's; this only shows it and passes the taps on.
 */
@Composable
fun PlayerPreview(app: AppViewModel, playback: PlaybackController, modifier: Modifier = Modifier) {
    val session by playback.ui.collectAsStateWithLifecycle()
    val state by playback.playerState.collectAsStateWithLifecycle()
    val previous by playback.previous.collectAsStateWithLifecycle()
    var controls by remember { mutableStateOf(true) }
    var touched by remember { mutableIntStateOf(0) }

    fun showControls() {
        controls = true
        touched++
    }

    HideControlsLater(controls, touched, hold = session.error != null || state.paused) { controls = false }
    // The remote (TV): OK on the picture opens the full screen, where its controls are
    val keys = LocalInputModeManager.current.inputMode == InputMode.Keyboard

    // The picture itself is drawn beneath, at this place (VideoLayer)
    Box(
        modifier
            .videoSlot(LocalVideoSlot.current)
            .focusRing(RoundedCornerShape(4.dp))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                when {
                    keys -> app.fullScreen(true)
                    controls -> controls = false
                    else -> showControls()
                }
            },
    ) {
        if (state.waiting && session.error == null) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(36.dp))
        }

        AnimatedVisibility(
            visible = (controls || state.paused) && session.error == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, AppColors.Scrim)))
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PreviewButton(
                    if (state.paused) AppIcons.Play else AppIcons.Pause,
                    stringResource(if (state.paused) R.string.player_play else R.string.player_pause),
                ) {
                    playback.togglePause()
                    showControls()
                }
                PreviewButton(
                    if (state.muted) AppIcons.VolumeMute else AppIcons.VolumeHigh,
                    stringResource(if (state.muted) R.string.player_unmute else R.string.player_mute),
                ) {
                    playback.setMuted(!state.muted)
                    showControls()
                }
                if (previous != null) {
                    PreviewButton(AppIcons.PreviousChannel, stringResource(R.string.player_previous_channel)) {
                        playback.playPrevious()
                        showControls()
                    }
                }
                Spacer(Modifier.weight(1f))
                PreviewButton(AppIcons.FullScreen, stringResource(R.string.player_full_screen)) { app.fullScreen(true) }
            }
        }

        session.error?.let { error ->
            PlaybackErrorOverlay(
                heading = stringResource(error.heading()),
                body = stringResource(error.description()),
                retrying = session.retrying,
                onRetry = playback::retryNow,
                onClose = app::stopWatching,
                compact = true,
            )
        }
    }
}

@Composable
private fun PreviewButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(24.dp))
    }
}

/** Under the picture (phones, narrow wide-screen columns): the logo, number and name of the channel playing. */
@Composable
fun NowPlayingStrip(channel: ChannelEntity, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .background(colors.surfaceContainer)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ChannelLogo(channel.shownLogo, Modifier.size(44.dp).clip(MaterialTheme.shapes.small).background(colors.surfaceContainerHigh))
        channel.number?.let { NumberBadge(it) }
        Text(
            channel.name,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * Beside the picture on wide screens: the channel, and its programme now and next when the
 * programme information is on.
 */
@Composable
fun NowNextPanel(channel: ChannelEntity, home: HomeViewModel, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val guideActive by home.guideActive.collectAsStateWithLifecycle()
    val nowNext = if (guideActive) rememberNowNext(channel, home) else null
    // Scrolls when the column is too short for two long titles
    Column(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .background(colors.surfaceContainer)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ChannelLogo(channel.shownLogo, Modifier.size(40.dp).clip(MaterialTheme.shapes.small).background(colors.surfaceContainerHigh))
            channel.number?.let { NumberBadge(it) }
            Text(channel.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (nowNext != null) {
            nowNext.now?.let { now ->
                Spacer(Modifier.height(12.dp))
                PanelLabel(stringResource(R.string.guide_now))
                Text(now.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(timeRange(now), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                ProgrammeBar(now, nowNext.at, Modifier.padding(top = 4.dp))
            }
            nowNext.next?.let { next ->
                Spacer(Modifier.height(12.dp))
                PanelLabel(stringResource(R.string.guide_next))
                Text(next.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(timeRange(next), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun PanelLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun NumberBadge(number: Int) {
    Text(
        number.toString(),
        color = AppColors.Accent,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(AppColors.Selection)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

/**
 * Programme on now and next of [channel], null until read. Keyed by channel: empty for each new
 * one, not the previous channel's programme until the new reading arrives.
 */
@Composable
internal fun rememberNowNext(channel: ChannelEntity, home: HomeViewModel): NowNext? = key(channel.id) {
    remember(home) { home.nowNextOf(channel.id) }.collectAsStateWithLifecycle(initialValue = null).value
}
