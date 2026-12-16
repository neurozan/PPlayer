package io.github.pdjm.pplayer.data.xtream

import io.github.pdjm.pplayer.data.db.CategoryEntity
import io.github.pdjm.pplayer.data.db.ChannelEntity

/** Everything an account provides in one load. */
data class Catalog(
    val categories: List<CategoryEntity>,
    /** With the provider's numbers (Xtream num) when it gives them. */
    val channels: List<ChannelEntity>,
    /** End of the subscription in epoch seconds, as the provider gave it with this load (null: unlimited or not said). */
    val expiresAt: Long? = null,
)

/** Category used for channels the provider did not file anywhere. */
const val UNCATEGORIZED_ID = ""
