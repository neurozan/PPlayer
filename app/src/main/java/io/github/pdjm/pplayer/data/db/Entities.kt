package io.github.pdjm.pplayer.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

// The provider's list: replaced as a whole at each refresh.

@Entity(tableName = "channels", indices = [Index("categoryId", "position")])
data class ChannelEntity(
    /** The provider's stream id: also what the stream address is built from */
    @PrimaryKey val id: Long,
    val name: String,
    val logo: String?,
    val categoryId: String,
    /** Guide id given by the provider (epg_channel_id) */
    val epgId: String?,
    /** Guide channel this channel is paired with (by id, else by name); null: no guide */
    val guideId: String?,
    /** Order in the provider's list */
    val position: Int,
    /** Name in lower case without accents, for the search */
    val searchName: String,
    /** The provider's channel number, when it gives one */
    val number: Int? = null,
    /** Logo of the guide channel it is paired with, when the guide gives one */
    val guideLogo: String? = null,
)

/** The logo shown: the guide's for a paired channel (it names the channel), else the provider's. */
val ChannelEntity.shownLogo: String? get() = guideLogo ?: logo

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    /** Order in the provider's list */
    val position: Int,
)

// The user's choices: kept across refreshes of the same provider.

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val channelId: Long,
    /** Order of the favourites: 1, 2, 3… */
    val position: Long,
)

/** A row: the category is pinned to the top of the list. */
@Entity(tableName = "pinned_categories")
data class PinnedCategoryEntity(
    @PrimaryKey val categoryId: String,
)

// The guide: only the programmes of paired guide channels, replaced as a whole at each download.

@Entity(tableName = "programs", indices = [Index("guideId", "stop")])
data class ProgramEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val guideId: String,
    /** Epoch seconds */
    val start: Long,
    val stop: Long,
    val title: String,
)
