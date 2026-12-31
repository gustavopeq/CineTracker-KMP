package database.backfill

import co.touchlab.kermit.Logger
import common.domain.models.content.GenericContent
import common.domain.models.content.toGenericContent
import common.domain.models.util.MediaType
import database.model.ContentEntity
import database.repository.DatabaseRepository
import features.settings.domain.SettingsInteractor
import network.models.content.common.MovieResponse
import network.models.content.common.ShowResponse
import network.repository.movie.MovieRepository
import network.repository.show.ShowRepository
import network.util.Left

class CachedFieldsBackfill(
    private val databaseRepository: DatabaseRepository,
    private val movieRepository: MovieRepository,
    private val showRepository: ShowRepository,
    private val settingsInteractor: SettingsInteractor
) {
    companion object {
        private const val TAG = "CachedFieldsBackfill"
    }

    private var hasRun = false

    suspend fun backfillIfNeeded() {
        if (hasRun) return
        hasRun = true
        val staleEntities = databaseRepository.getEntitiesWithMissingCachedFields()
        if (staleEntities.isEmpty()) return

        Logger.i(TAG) { "Backfilling ${staleEntities.size} entities with missing cached fields" }

        val uniqueContent = staleEntities.distinctBy { it.contentId to it.mediaType }

        uniqueContent.forEach { refresh(it) }
    }

    /**
     * Saved titles are stored in the language they were added in: fetches them again when the app language
     * differs. The recorded language stays blank until the run finishes, so an interrupted or offline run is
     * redone, even after switching back. A title TMDB no longer has fails every time, so it does not count
     * as being offline.
     */
    suspend fun refreshSavedTitles() {
        val language = settingsInteractor.getAppLanguage()
        if (settingsInteractor.getSavedTitlesLanguage() == language) return
        settingsInteractor.setSavedTitlesLanguage("")

        val saved = databaseRepository.getAllItems().distinctBy { it.contentId to it.mediaType }
        val (refreshed, failed) = saved.partition { refresh(it) }
        val isOnline = failed.isEmpty() || refreshed.lastOrNull()?.let { refresh(it) } == true
        if (isOnline) settingsInteractor.setSavedTitlesLanguage(language)
    }

    private suspend fun refresh(entity: ContentEntity): Boolean {
        val mediaType = MediaType.getType(entity.mediaType)
        val details = fetchDetails(entity.contentId, mediaType) ?: return false
        databaseRepository.updateCachedFields(
            contentId = entity.contentId,
            mediaType = mediaType,
            title = details.name,
            posterPath = details.posterPath,
            voteAverage = details.rating.toFloat()
        )
        return true
    }

    private suspend fun fetchDetails(contentId: Int, mediaType: MediaType): GenericContent? {
        val language = settingsInteractor.getAppLanguage()
        val result = when (mediaType) {
            MediaType.MOVIE -> movieRepository.getMovieDetailsById(contentId, language = language)
            MediaType.SHOW -> showRepository.getShowDetailsById(contentId, language = language)
            else -> return null
        }

        var content: GenericContent? = null
        result.collect { response ->
            when (response) {
                is Left -> {
                    content = when (mediaType) {
                        MediaType.MOVIE -> (response.value as MovieResponse).toGenericContent()
                        MediaType.SHOW -> (response.value as ShowResponse).toGenericContent()
                        else -> null
                    }
                }
                else -> {
                    Logger.e(TAG) { "Failed to fetch details for contentId=$contentId" }
                }
            }
        }
        return content
    }
}
