package database.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import common.util.platform.DateUtils

@Entity(
    tableName = "content_entity",
    foreignKeys = [
        ForeignKey(
            entity = ListEntity::class,
            parentColumns = ["listId"],
            childColumns = ["listId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["contentId", "mediaType", "listId"], unique = true)]
)
data class ContentEntity(
    @PrimaryKey(autoGenerate = true) val contentEntityDbId: Int = 0,
    val contentId: Int,
    val mediaType: String,
    val listId: Int,
    val createdAt: Long = DateUtils.getCurrentTimeMillis(),
    val title: String = "",
    val posterPath: String? = null,
    val voteAverage: Float = 0f,
    /** Place in its list, highest first. Equal to [createdAt] until the user reorders the list. */
    @ColumnInfo(defaultValue = "0") val sortOrder: Long = createdAt
)
