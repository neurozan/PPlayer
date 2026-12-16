package io.github.pdjm.pplayer.data

/** Entry of the category list: favourites or a provider category. */
sealed interface CategoryKey {
    data object Favorites : CategoryKey
    data class Provider(val id: String) : CategoryKey

    fun encode(): String = when (this) {
        Favorites -> "fav"
        is Provider -> "cat:$id"
    }

    companion object {
        /** Null for an unknown value: the caller picks the entry then. */
        fun decode(text: String?): CategoryKey? = when {
            text == "fav" -> Favorites
            text?.startsWith("cat:") == true -> Provider(text.removePrefix("cat:"))
            else -> null
        }
    }
}
