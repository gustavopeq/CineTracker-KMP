package database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import database.model.ContentEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ContentEntityDao {
    @Query("SELECT * FROM content_entity WHERE listId = :listId ORDER BY sortOrder DESC, contentEntityDbId ASC")
    fun getAllItems(listId: Int): Flow<List<ContentEntity>>

    @Query("SELECT * FROM content_entity WHERE listId = :listId ORDER BY sortOrder DESC, contentEntityDbId ASC")
    suspend fun getListSnapshot(listId: Int): List<ContentEntity>

    @Query("UPDATE content_entity SET sortOrder = :sortOrder WHERE contentEntityDbId = :contentEntityDbId")
    suspend fun updateSortOrder(contentEntityDbId: Int, sortOrder: Long)

    /**
     * Stores the list in [order], given as content id and media type. Titles added since [order] was read
     * stay on top. The values start at [now], so a later move always has higher ones than an earlier move.
     */
    @Transaction
    suspend fun reorder(listId: Int, order: List<Pair<Int, String>>, now: Long) {
        val current = getListSnapshot(listId)
        val byKey = current.associateBy { it.contentId to it.mediaType }
        val ordered = order.mapNotNull { byKey[it] }
        val items = current - ordered.toSet() + ordered
        val top = maxOf(now, (current.maxOfOrNull { it.sortOrder } ?: 0L) + items.size)
        items.forEachIndexed { index, item -> updateSortOrder(item.contentEntityDbId, top - index) }
    }

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(contentEntity: ContentEntity)

    @Query(
        "DELETE FROM content_entity " +
            "WHERE contentId=:contentId AND mediaType = :mediaType AND listId = :listId"
    )
    suspend fun delete(contentId: Int, mediaType: String, listId: Int)

    @Query(
        "SELECT * FROM content_entity WHERE contentId = :contentId AND mediaType = :mediaType"
    )
    fun searchItems(contentId: Int, mediaType: String): Flow<List<ContentEntity>>

    @Query(
        "SELECT * FROM content_entity WHERE " +
            "contentId = :contentId AND mediaType = :mediaType AND listId = :listId"
    )
    suspend fun getItem(contentId: Int, mediaType: String, listId: Int): ContentEntity?

    @Query("DELETE FROM content_entity WHERE listId = :listId")
    suspend fun deleteAllByListId(listId: Int)

    @Query("SELECT * FROM content_entity")
    suspend fun getAllSnapshot(): List<ContentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<ContentEntity>)

    @Query("SELECT * FROM content_entity WHERE posterPath IS NULL")
    suspend fun getEntitiesWithMissingCachedFields(): List<ContentEntity>

    @Query(
        "UPDATE content_entity SET title = :title, posterPath = :posterPath, voteAverage = :voteAverage " +
            "WHERE contentId = :contentId AND mediaType = :mediaType"
    )
    suspend fun updateCachedFields(
        contentId: Int,
        mediaType: String,
        title: String,
        posterPath: String?,
        voteAverage: Float
    )
}
