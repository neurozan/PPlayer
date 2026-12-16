package io.github.pdjm.pplayer.player

/** An audio or subtitle track of the current stream; [id] is the player's number for it. */
data class Track(
    val id: Int,
    val type: Type,
    val lang: String?,
    val title: String?,
    val codec: String?,
    val channels: Int?,
    val selected: Boolean,
) {
    enum class Type { AUDIO, SUBTITLE }
}
