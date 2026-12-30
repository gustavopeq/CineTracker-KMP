package database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import database.model.ContentEntity
import database.model.ListEntity
import database.model.PersonalRatingEntity

/** Everything the user saved: what the cloud backup holds. */
data class LibraryRows(
    val lists: List<ListEntity>,
    val content: List<ContentEntity>,
    val ratings: List<PersonalRatingEntity>
)

@Dao
interface LibraryDao {
    @Query("SELECT * FROM list_entity")
    suspend fun lists(): List<ListEntity>

    @Query("SELECT * FROM content_entity")
    suspend fun content(): List<ContentEntity>

    @Query("SELECT * FROM personal_ratings")
    suspend fun ratings(): List<PersonalRatingEntity>

    @Query("DELETE FROM list_entity")
    suspend fun deleteLists()

    @Query("DELETE FROM content_entity")
    suspend fun deleteContent()

    @Query("DELETE FROM personal_ratings")
    suspend fun deleteRatings()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLists(lists: List<ListEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertContent(content: List<ContentEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRatings(ratings: List<PersonalRatingEntity>)

    @Transaction
    suspend fun read(): LibraryRows = LibraryRows(lists(), content(), ratings())

    @Transaction
    suspend fun replace(rows: LibraryRows) {
        deleteContent()
        deleteLists()
        deleteRatings()
        insertLists(rows.lists)
        insertContent(rows.content)
        insertRatings(rows.ratings)
    }

    /**
     * Reads and rewrites in one transaction, so no edit can land in between and be lost.
     * Return the same instance from [transform] to leave the database untouched.
     */
    @Transaction
    suspend fun update(transform: (LibraryRows) -> LibraryRows): LibraryRows {
        val current = read()
        val next = transform(current)
        if (next !== current) replace(next)
        return next
    }
}
