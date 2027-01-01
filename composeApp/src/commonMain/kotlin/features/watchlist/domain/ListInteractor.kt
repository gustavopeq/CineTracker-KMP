package features.watchlist.domain

import common.domain.models.list.ListItem
import common.domain.models.list.toListItem
import common.domain.models.util.MediaType
import database.repository.DatabaseRepository
import features.review.domain.ReviewPrompt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class ListInteractor(private val databaseRepository: DatabaseRepository, private val reviewPrompt: ReviewPrompt) {

    fun getAllLists(): Flow<List<ListItem>> = databaseRepository.getAllLists().map { lists ->
        lists.map { it.toListItem() }
    }

    fun verifyContentInLists(contentId: Int, mediaType: MediaType): Flow<Map<Int, Boolean>> = combine(
        databaseRepository.getAllLists(),
        databaseRepository.searchItems(contentId, mediaType)
    ) { allLists, contentEntries ->
        val contentListIds = contentEntries.map { it.listId }.toSet()
        allLists.associate { list ->
            list.listId to (list.listId in contentListIds)
        }
    }

    suspend fun toggleWatchlist(
        currentStatus: Boolean,
        contentId: Int,
        mediaType: MediaType,
        listId: Int,
        title: String = "",
        posterPath: String? = null,
        voteAverage: Float = 0f
    ) {
        if (currentStatus) {
            databaseRepository.deleteItem(contentId, mediaType, listId)
        } else {
            val isNewTitle = databaseRepository.searchItems(contentId, mediaType).first().isEmpty()
            databaseRepository.insertItem(contentId, mediaType, listId, title, posterPath, voteAverage)
            if (isNewTitle) reviewPrompt.onTitleAdded(contentId, mediaType)
        }
    }
}
