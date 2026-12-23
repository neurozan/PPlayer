package io.github.pdjm.pplayer.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChannelDao {
    @Query("SELECT * FROM channels WHERE categoryId = :categoryId ORDER BY position")
    fun byCategory(categoryId: String): Flow<List<ChannelEntity>>

    @Query("SELECT c.* FROM channels c JOIN favorites f ON f.channelId = c.id ORDER BY f.position")
    fun favorites(): Flow<List<ChannelEntity>>

    /** [query] is normalized like `searchName` (Names.searchKey) and matched literally: `_` and `%` are plain characters. */
    @Query("SELECT * FROM channels WHERE instr(searchName, :query) > 0 ORDER BY position LIMIT :limit")
    fun search(query: String, limit: Int): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channels WHERE id = :id")
    suspend fun get(id: Long): ChannelEntity?

    @Query("SELECT COUNT(*) FROM channels")
    suspend fun count(): Int

    /** The guide channel [id] is paired with, followed as guide syncs and refreshes change it. */
    @Query("SELECT guideId FROM channels WHERE id = :id")
    fun guideIdOf(id: Long): Flow<String?>

    @Query("SELECT id, name, epgId FROM channels")
    suspend fun matchInfo(): List<ChannelMatchInfo>

    /** The paired channels, their guide channel and its logo, kept across a refresh of the same provider. */
    @Query("SELECT id, guideId, guideLogo FROM channels WHERE guideId IS NOT NULL")
    suspend fun pairing(): List<ChannelPairing>

    @Query("UPDATE channels SET guideId = NULL, guideLogo = NULL WHERE guideId IS NOT NULL")
    suspend fun clearPairing()

    @Query("UPDATE channels SET guideId = :guideId, guideLogo = :guideLogo WHERE id = :id")
    suspend fun setPairing(id: Long, guideId: String, guideLogo: String?)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(channels: List<ChannelEntity>)

    @Query("DELETE FROM channels")
    suspend fun deleteAll()
}

/** What pairs a channel with the guide (GuideMatcher). */
data class ChannelMatchInfo(val id: Long, val name: String, val epgId: String?)

data class ChannelPairing(val id: Long, val guideId: String, val guideLogo: String?)

@Dao
interface CategoryDao {
    /** Categories that hold channels, in the provider's order, with whether they are pinned. */
    @Query(
        "SELECT c.id, c.name, c.position, " +
            "EXISTS (SELECT 1 FROM pinned_categories p WHERE p.categoryId = c.id) AS pinned, " +
            "(SELECT COUNT(*) FROM channels ch WHERE ch.categoryId = c.id) AS channelCount " +
            "FROM categories c " +
            "WHERE EXISTS (SELECT 1 FROM channels ch WHERE ch.categoryId = c.id) " +
            "ORDER BY c.position"
    )
    fun list(): Flow<List<CategoryItem>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(categories: List<CategoryEntity>)

    @Query("DELETE FROM categories")
    suspend fun deleteAll()
}

/** A category as the lists show it. */
data class CategoryItem(
    val id: String,
    val name: String,
    val position: Int,
    val pinned: Boolean,
    val channelCount: Int,
)

@Dao
interface PrefsDao {
    @Query("SELECT channelId FROM favorites")
    fun favoriteIds(): Flow<List<Long>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE channelId = :channelId)")
    suspend fun isFavorite(channelId: Long): Boolean

    /** A new favourite goes last. */
    @Query("INSERT OR IGNORE INTO favorites (channelId, position) SELECT :channelId, COALESCE(MAX(position), 0) + 1 FROM favorites")
    suspend fun addFavorite(channelId: Long)

    @Query("DELETE FROM favorites WHERE channelId = :channelId")
    suspend fun removeFavorite(channelId: Long)

    /** Favourites in their order, including those whose channel is gone for now. */
    @Query("SELECT channelId FROM favorites ORDER BY position")
    suspend fun favoriteOrder(): List<Long>

    @Query("UPDATE favorites SET position = :position WHERE channelId = :channelId")
    suspend fun setFavoritePosition(channelId: Long, position: Long)

    @Query("SELECT EXISTS(SELECT 1 FROM pinned_categories WHERE categoryId = :categoryId)")
    suspend fun isPinned(categoryId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun pin(category: PinnedCategoryEntity)

    @Query("DELETE FROM pinned_categories WHERE categoryId = :categoryId")
    suspend fun unpin(categoryId: String)

    /** Another provider: its channel and category ids mean something else. */
    @Query("DELETE FROM favorites")
    suspend fun clearFavorites()

    @Query("DELETE FROM pinned_categories")
    suspend fun clearPinned()
}

@Dao
interface ProgramDao {
    /** Programmes overlapping [from, to) for the given guide channels. */
    @Query(
        "SELECT * FROM programs WHERE guideId IN (:guideIds) AND stop > :from AND start < :to ORDER BY guideId, start"
    )
    suspend fun between(guideIds: List<String>, from: Long, to: Long): List<ProgramEntity>

    /** Emits whenever the stored programmes change (a download published, an erase). */
    @Query("SELECT rowId FROM programs LIMIT 1")
    fun changes(): Flow<Long?>

    @Query("DELETE FROM programs")
    suspend fun deleteAll()

    @Insert
    suspend fun insertAll(programs: List<ProgramEntity>)
}
