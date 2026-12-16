package io.github.pdjm.pplayer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pdjm.pplayer.R
import io.github.pdjm.pplayer.ui.theme.AppColors

/** Failure card over the picture: what happened, whether it tries again, close or try now. */
@Composable
internal fun PlaybackErrorOverlay(
    heading: String,
    body: String,
    retrying: Boolean,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    /** In the picture above the list: the heading and the buttons only */
    compact: Boolean = false,
    /** The remote starts on "Try now" */
    retryFocus: FocusRequester? = null,
) {
    Box(Modifier.fillMaxSize().background(AppColors.PlayerScrim).padding((if (compact) 8 else 16).dp), contentAlignment = Alignment.Center) {
        val shape = RoundedCornerShape(12.dp)
        Column(
            Modifier
                .widthIn(max = 512.dp)
                .fillMaxWidth()
                .clip(shape)
                .background(AppColors.PlayerPanel)
                .border(1.dp, AppColors.BorderOverlay, shape)
                .padding(
                    start = 24.dp, end = 24.dp,
                    top = (if (compact) 12 else 24).dp, bottom = (if (compact) 8 else 16).dp,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(heading, color = AppColors.TextPrimary, fontSize = if (compact) 16.sp else 20.sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            if (!compact) {
                Spacer(Modifier.height(12.dp))
                Text(body, color = AppColors.TextSecondary, fontSize = 16.sp, lineHeight = 24.sp, textAlign = TextAlign.Center)
            }
            if (retrying) {
                Spacer(Modifier.height((if (compact) 4 else 12).dp))
                Text(stringResource(R.string.play_retrying), color = AppColors.Accent, fontSize = if (compact) 13.sp else 16.sp)
            }
            Spacer(Modifier.height((if (compact) 8 else 16).dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onClose) { Text(stringResource(R.string.player_close)) }
                Button(onClick = onRetry, modifier = retryFocus?.let { Modifier.focusRequester(it) } ?: Modifier) {
                    Text(stringResource(R.string.play_retry_now))
                }
            }
        }
    }
}
