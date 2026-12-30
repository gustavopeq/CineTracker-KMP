package auth.service

import auth.model.CloudContentDownload
import auth.model.CloudContentUpload
import auth.model.CloudListDownload
import auth.model.CloudListUpload
import auth.model.CloudRatingDownload
import auth.model.CloudRatingUpload
import auth.model.UploadSnapshotRequest
import auth.model.toCloudContentUpload
import auth.model.toCloudListUpload
import auth.model.toCloudRatingUpload
import database.dao.LibraryRows
import database.model.ContentEntity
import database.model.ListEntity
import database.model.PersonalRatingEntity
import features.watchlist.ui.model.DefaultLists
import kotlin.math.roundToInt
import kotlinx.serialization.json.Json

/** A whole library in the shape of the upload payload; the phone, the backup and the saved files all use it. */
typealias LibrarySnapshot = UploadSnapshotRequest

private val snapshotJson = Json { ignoreUnknownKeys = true }

fun LibrarySnapshot.encode(): String = snapshotJson.encodeToString(LibrarySnapshot.serializer(), this)

fun decodeLibrary(json: String): LibrarySnapshot = snapshotJson.decodeFromString(LibrarySnapshot.serializer(), json)

fun defaultLibrary(): LibrarySnapshot = LibrarySnapshot(
    lists = listOf(DefaultLists.WATCHLIST, DefaultLists.WATCHED).map {
        CloudListUpload(localListId = it.listId, listName = it.name.lowercase(), isDefault = true)
    },
    content = emptyList(),
    ratings = emptyList()
)

/** True when there is nothing a user would miss: no titles, no ratings and no list of their own. */
fun LibrarySnapshot.hasNoUserData(): Boolean = content.isEmpty() && ratings.isEmpty() && lists.all { it.isDefault }

fun LibraryRows.toSnapshot(): LibrarySnapshot = LibrarySnapshot(
    lists = lists.map { it.toCloudListUpload() },
    content = content.map { it.toCloudContentUpload() },
    ratings = ratings.map { it.toCloudRatingUpload() }
)

fun LibrarySnapshot.toRows(): LibraryRows = LibraryRows(
    lists = lists.map { ListEntity(listId = it.localListId, listName = it.listName, isDefault = it.isDefault) },
    content = content.map {
        ContentEntity(
            contentId = it.contentId,
            mediaType = it.mediaType,
            listId = it.localListId,
            createdAt = it.createdAt,
            title = it.title,
            posterPath = it.posterPath,
            voteAverage = it.voteAverage
        )
    },
    ratings = ratings.map { PersonalRatingEntity(it.contentId, it.mediaType, it.rating) }
)

/**
 * The downloaded backup as a library, or null if the rows do not fit together, which means another
 * device replaced the backup between the requests.
 */
fun backupLibrary(
    lists: List<CloudListDownload>,
    content: List<CloudContentDownload>,
    ratings: List<CloudRatingDownload>
): LibrarySnapshot? {
    val listIds = lists.associate { it.id to it.localListId }
    if (content.any { it.listId != null && it.listId !in listIds }) return null
    return LibrarySnapshot(
        lists = lists.map { CloudListUpload(it.localListId, it.listName, it.isDefault) }
            .distinctBy { it.localListId },
        // Rows without a list cannot be shown or restored.
        content = content.mapNotNull { row ->
            val listId = listIds[row.listId] ?: return@mapNotNull null
            CloudContentUpload(
                contentId = row.contentId,
                mediaType = row.mediaType,
                localListId = listId,
                createdAt = row.createdAt,
                title = row.title,
                posterPath = row.posterPath,
                voteAverage = row.voteAverage
            )
        }.distinctBy { Triple(it.contentId, it.mediaType, it.localListId) },
        ratings = ratings.map { CloudRatingUpload(it.contentId, it.mediaType, it.rating) }
            .distinctBy { it.contentId }
    )
}

/**
 * Union of both libraries; nothing is removed. Default lists match by id and custom lists by name.
 * A rating present in both keeps the [local] value.
 */
fun mergeLibraries(local: LibrarySnapshot, cloud: LibrarySnapshot): LibrarySnapshot {
    val lists = cloud.lists.toMutableList()
    var highestId = (local.lists + cloud.lists).maxOfOrNull { it.localListId } ?: 0
    val mergedIds = local.lists.associate { mine ->
        val match = lists.find {
            if (mine.isDefault) {
                it.isDefault && it.localListId == mine.localListId
            } else {
                !it.isDefault && it.listName.equals(mine.listName, ignoreCase = true)
            }
        }
        val id = match?.localListId ?: run {
            val free = lists.none { it.localListId == mine.localListId }
            val newId = if (free) mine.localListId else ++highestId
            lists += mine.copy(localListId = newId)
            newId
        }
        mine.localListId to id
    }

    val content = LinkedHashMap<Triple<Int, String, Int>, CloudContentUpload>()
    val localContent = local.content.mapNotNull { item ->
        mergedIds[item.localListId]?.let { item.copy(localListId = it) }
    }
    (cloud.content + localContent).forEach { item ->
        val key = Triple(item.contentId, item.mediaType, item.localListId)
        content[key] = content[key]?.let { earliest(it, item) } ?: item
    }

    return LibrarySnapshot(
        lists = lists,
        content = content.values.toList(),
        ratings = (cloud.ratings + local.ratings).associateBy { it.contentId }.values.toList()
    )
}

private fun earliest(first: CloudContentUpload, second: CloudContentUpload): CloudContentUpload {
    val kept = if (first.createdAt <= second.createdAt) first else second
    val other = if (kept === first) second else first
    return kept.copy(
        title = kept.title.ifEmpty { other.title },
        posterPath = kept.posterPath ?: other.posterPath,
        voteAverage = if (kept.voteAverage == 0f) other.voteAverage else kept.voteAverage
    )
}

/** Same rows, in any order. */
fun LibrarySnapshot.sameRowsAs(other: LibrarySnapshot): Boolean = lists.toSet() == other.lists.toSet() &&
    content.toSet() == other.content.toSet() &&
    ratings.toSet() == other.ratings.toSet()

/**
 * Fingerprint of what the user chose: lists, which titles are in them, and ratings. Titles, posters and
 * scores are cached display data, so they do not count as a change.
 */
fun LibrarySnapshot.contentHash(): String {
    val rows = lists.map { "L|${it.localListId}|${it.listName}|${it.isDefault}" } +
        content.map { "C|${it.localListId}|${it.contentId}|${it.mediaType}" } +
        ratings.map { "R|${it.contentId}|${it.mediaType}|${(it.rating * 10).roundToInt()}" }
    // FNV-1a, 64 bit: a change detector, not a security measure.
    var hash = -0x340d631b7bdddcdbL
    rows.sorted().joinToString("\n").encodeToByteArray().forEach { byte ->
        hash = (hash xor byte.toLong()) * 0x100000001b3L
    }
    return hash.toULong().toString(16)
}
