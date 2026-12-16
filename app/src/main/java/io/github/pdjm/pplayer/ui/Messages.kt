package io.github.pdjm.pplayer.ui

import androidx.annotation.StringRes
import io.github.pdjm.pplayer.R
import io.github.pdjm.pplayer.data.LoadError
import io.github.pdjm.pplayer.data.xtream.AccountInput
import io.github.pdjm.pplayer.player.PlaybackError

@StringRes
fun LoadError.message(): Int = when (this) {
    is LoadError.InvalidCredentials -> R.string.error_credentials
    is LoadError.Unreachable -> R.string.error_unreachable
    is LoadError.BadResponse -> R.string.error_bad_response
    is LoadError.Other -> R.string.error_other
}

@StringRes
fun AccountInput.Problem.message(): Int = when (this) {
    AccountInput.Problem.SERVER_EMPTY -> R.string.input_server_empty
    AccountInput.Problem.SERVER -> R.string.input_server
    AccountInput.Problem.USERNAME -> R.string.input_username
    AccountInput.Problem.PASSWORD -> R.string.input_password
}

/** What happened and what to try, under the [heading]. */
@StringRes
fun PlaybackError.description(): Int = when (this) {
    PlaybackError.NETWORK -> R.string.play_error_network
    PlaybackError.UNSUPPORTED_FORMAT -> R.string.play_error_format
    PlaybackError.UNKNOWN -> R.string.play_error_unknown
}

/** Short title of the playback error card; [description] explains it. */
@StringRes
fun PlaybackError.heading(): Int = when (this) {
    PlaybackError.NETWORK -> R.string.play_heading_network
    PlaybackError.UNSUPPORTED_FORMAT -> R.string.play_heading_format
    PlaybackError.UNKNOWN -> R.string.play_heading_unknown
}
