package io.github.pdjm.pplayer.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import coil3.compose.AsyncImage
import io.github.pdjm.pplayer.R
import io.github.pdjm.pplayer.data.db.ProgramEntity
import java.text.DateFormat
import java.util.Date

/** Channel logo fitted inside its box. Without an address, or if it fails to load, a faint TV symbol. */
@Composable
fun ChannelLogo(url: String?, modifier: Modifier = Modifier) {
    val reserve = painterResource(R.drawable.channel_placeholder)
    AsyncImage(
        model = url,
        contentDescription = null,
        error = reserve, // also used when there is no address (fallback defaults to error)
        contentScale = ContentScale.Fit,
        modifier = modifier,
    )
}

/** Progress of the programme on now, at [now] (epoch seconds). */
@Composable
fun ProgrammeBar(programme: ProgramEntity, now: Long, modifier: Modifier = Modifier) {
    val progress = ((now - programme.start).toFloat() / (programme.stop - programme.start).coerceAtLeast(1)).coerceIn(0f, 1f)
    LinearProgressIndicator(progress = { progress }, modifier = modifier.fillMaxWidth())
}

/** Local time of an epoch second, in the device's format ("20:30" or "8:30 PM"). */
fun formatTime(epochSeconds: Long): String =
    DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(epochSeconds * 1000))

fun timeRange(programme: ProgramEntity): String = "${formatTime(programme.start)} - ${formatTime(programme.stop)}"
