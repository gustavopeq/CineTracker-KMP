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
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json

/** A whole library in the shape of the upload payload; the phone, the backup and the saved files all use it. */
typealias LibrarySnapshot = UploadSnapshotRequest

// Nulls left out, so a file saved before a nullable field existed can still be read.
@OptIn(ExperimentalSerializationApi::class)
private val snapshotJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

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
            sortOrder = it.position,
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
                sortOrder = row.sortOrder ?: row.createdAt,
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
        sortOrder = listOfNotNull(first.movedOrder(), second.movedOrder()).maxOrNull() ?: kept.createdAt,
        title = kept.title.ifEmpty { other.title },
        posterPath = kept.posterPath ?: other.posterPath,
        voteAverage = if (kept.voteAverage == 0f) other.voteAverage else kept.voteAverage
    )
}

private val CloudContentUpload.position: Long get() = sortOrder ?: createdAt

/** The position, if the user gave it one. A reorder writes the current time, so higher means newer. */
private fun CloudContentUpload.movedOrder(): Long? = position.takeIf { it != createdAt }

private fun CloudContentUpload.key() = Triple(contentId, mediaType, localListId)

/**
 * The same titles, taking a move from [other] where it is newer than what is here. This is how the order
 * is carried whichever side wins the rest, so an out-of-date phone cannot undo a later reorder.
 */
fun LibrarySnapshot.withNewerOrderOf(other: LibrarySnapshot): LibrarySnapshot {
    val moves = other.content.associate { it.key() to it.movedOrder() }
    return copy(
        content = content.map { item ->
            val move = moves[item.key()]
            if (move != null && move > item.position) item.copy(sortOrder = move) else item
        }
    )
}

/** True when a title was moved here and [other] does not know yet. */
fun LibrarySnapshot.hasMovesMissingFrom(other: LibrarySnapshot): Boolean {
    val theirs = other.content.associate { it.key() to it.movedOrder() }
    return content.any { item -> item.movedOrder().let { it != null && it != theirs[item.key()] } }
}

fun LibrarySnapshot.customListNames(): Map<Int, String> =
    lists.filterNot { it.isDefault }.associate { it.localListId to it.listName }

/**
 * Merging matches custom lists by name, so a renamed list would show up twice. This gives a list renamed
 * on one side the new name on the other too. [syncedNames] are the names at the last backup, by list id:
 * the side that still has that name is the out-of-date one. If both sides renamed it, [local] wins.
 */
fun alignRenamedLists(
    local: LibrarySnapshot,
    cloud: LibrarySnapshot,
    syncedNames: Map<Int, String>
): Pair<LibrarySnapshot, LibrarySnapshot> {
    var mine = local
    var theirs = cloud
    syncedNames.forEach { (id, syncedName) ->
        val myName = mine.customListNames()[id] ?: return@forEach
        val theirName = theirs.customListNames()[id] ?: return@forEach
        if (myName.equals(theirName, ignoreCase = true) || !isSameList(mine, theirs, id)) return@forEach
        if (myName.equals(syncedName, ignoreCase = true)) {
            mine = mine.withListName(id, theirName)
        } else {
            theirs = theirs.withListName(id, myName)
        }
    }
    return mine to theirs
}

/** Two phones can give one id to different lists. Lists that both have titles must share one of them. */
private fun isSameList(first: LibrarySnapshot, second: LibrarySnapshot, listId: Int): Boolean {
    fun titles(library: LibrarySnapshot) = library.content
        .filter { it.localListId == listId }
        .map { Triple(it.contentId, it.mediaType, it.createdAt) }
        .toSet()
    val mine = titles(first)
    val theirs = titles(second)
    return mine.isEmpty() || theirs.isEmpty() || mine.any { it in theirs }
}

/** Unchanged if another list already has [name]. */
private fun LibrarySnapshot.withListName(listId: Int, name: String): LibrarySnapshot {
    if (lists.any { it.localListId != listId && it.listName.equals(name, ignoreCase = true) }) return this
    return copy(lists = lists.map { if (it.localListId == listId) it.copy(listName = name) else it })
}

/** Same rows, in any order. */
fun LibrarySnapshot.sameRowsAs(other: LibrarySnapshot): Boolean = lists.toSet() == other.lists.toSet() &&
    content.toSet() == other.content.toSet() &&
    ratings.toSet() == other.ratings.toSet()

/**
 * Fingerprint of what the user chose: lists, which titles are in them, and ratings. Titles, posters and
 * scores are cached display data, so they do not count as a change. The order is not included either,
 * see [hasMovesMissingFrom]: libraries nobody reordered keep the fingerprint they had before.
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
