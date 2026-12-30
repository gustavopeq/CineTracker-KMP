package features.watchlist.domain

import common.domain.models.content.GenericContent
import common.domain.models.util.MediaType
import common.util.Constants
import database.model.ContentEntity
import database.repository.DatabaseRepository
import database.repository.PersonalRatingRepository
import features.watchlist.ui.components.WatchlistTabItem
import features.watchlist.ui.model.DefaultLists
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class WatchlistInteractor(
    private val databaseRepository: DatabaseRepository,
    private val personalRatingRepository: PersonalRatingRepository
) {

    private var lastRemovedItems: List<ContentEntity> = emptyList()
    private var lastMovedListId: Int? = null

    fun getListContentWithRatings(listId: Int): Flow<List<GenericContent>> = combine(
        databaseRepository.getAllItemsByListId(listId),
        personalRatingRepository.getAllRatings()
    ) { entities, ratingsMap ->
        mapEntitiesToGenericContent(entities, ratingsMap)
    }

    fun mapEntitiesToGenericContent(
        entities: List<ContentEntity>,
        ratingsMap: Map<Int, Float> = emptyMap()
    ): List<GenericContent> = entities.map { entity ->
        GenericContent(
            id = entity.contentId,
            name = entity.title,
            rating = entity.voteAverage.toDouble(),
            overview = "",
            posterPath = entity.posterPath.orEmpty(),
            backdropPath = "",
            mediaType = MediaType.getType(entity.mediaType),
            personalRating = ratingsMap[entity.contentId],
            addedAt = entity.createdAt
        )
    }

    /** Returns false when the title was not in the list, for example on a double tap. */
    suspend fun removeContentFromDatabase(
        contentId: Int,
        mediaType: MediaType,
        listId: Int,
        addToUndo: Boolean = false
    ): Boolean {
        val removedItem = databaseRepository.deleteItem(
            contentId = contentId,
            mediaType = mediaType,
            listId = listId
        ) ?: return false
        lastRemovedItems = if (addToUndo) lastRemovedItems + removedItem else listOf(removedItem)
        return true
    }

    suspend fun moveItemToList(contentId: Int, mediaType: MediaType, currentListId: Int, newListId: Int) {
        val wasInTargetList = databaseRepository.searchItems(contentId, mediaType).first()
            .any { it.listId == newListId }
        lastRemovedItems = listOfNotNull(
            databaseRepository.moveItemToList(
                contentId = contentId,
                mediaType = mediaType,
                currentListId = currentListId,
                newListId = newListId
            )
        )
        // Undo must not delete a title the target list already had.
        lastMovedListId = newListId.takeUnless { wasInTargetList }
    }

    suspend fun undoItemRemoved() {
        lastRemovedItems.forEach { databaseRepository.reinsertItem(it) }
        lastRemovedItems = emptyList()
    }

    suspend fun undoMovedItem() {
        lastRemovedItems.lastOrNull()?.let { contentEntity ->
            databaseRepository.reinsertItem(contentEntity)
            lastMovedListId?.let {
                databaseRepository.deleteItem(
                    contentId = contentEntity.contentId,
                    mediaType = MediaType.getType(contentEntity.mediaType),
                    listId = it
                )
            }
        }
    }

    fun getAllLists(): Flow<List<WatchlistTabItem>> = databaseRepository.getAllLists().map { allListsEntity ->
        val allWatchlistTabs = mutableListOf<WatchlistTabItem>()

        allListsEntity.forEach { listEntity ->
            when (listEntity.listId) {
                DefaultLists.WATCHLIST.listId -> allWatchlistTabs.add(WatchlistTabItem.WatchlistTab)
                DefaultLists.WATCHED.listId -> allWatchlistTabs.add(WatchlistTabItem.WatchedTab)
                else -> {
                    val customTab = WatchlistTabItem.CustomTab(
                        tabName = listEntity.listName,
                        listId = listEntity.listId
                    )
                    allWatchlistTabs.add(customTab)
                }
            }
        }
        if (allListsEntity.size < Constants.MAX_WATCHLIST_LIST_NUMBER) {
            allWatchlistTabs.add(WatchlistTabItem.AddNewTab)
        }

        allWatchlistTabs.forEachIndexed { index, tabItem ->
            tabItem.tabIndex = index
        }
        allWatchlistTabs
    }

    suspend fun reorderList(listId: Int, order: List<GenericContent>) {
        databaseRepository.reorderList(listId, order.map { it.id to it.mediaType })
    }

    suspend fun deleteList(listId: Int) {
        databaseRepository.deleteList(listId)
    }
}
