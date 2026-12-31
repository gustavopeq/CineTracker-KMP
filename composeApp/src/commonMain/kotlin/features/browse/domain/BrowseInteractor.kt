package features.browse.domain

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import common.domain.models.content.GenericContent
import common.domain.models.util.ContentListType
import common.domain.models.util.MediaType
import common.util.Constants.PAGE_SIZE
import features.browse.ui.paging.MediaContentPagingSource
import features.settings.domain.SettingsInteractor
import kotlinx.coroutines.flow.Flow
import network.repository.movie.MovieRepository
import network.repository.show.ShowRepository

class BrowseInteractor(
    private val movieRepository: MovieRepository,
    private val showRepository: ShowRepository,
    private val settingsInteractor: SettingsInteractor
) {
    fun getAppLanguage(): String = settingsInteractor.getAppLanguage()

    fun getMediaContentListPager(
        contentListType: ContentListType,
        mediaType: MediaType
    ): Flow<PagingData<GenericContent>> = Pager(PagingConfig(pageSize = PAGE_SIZE)) {
        MediaContentPagingSource(
            movieRepository,
            showRepository,
            contentListType,
            mediaType,
            language = settingsInteractor.getAppLanguage(),
            region = settingsInteractor.getAppRegion()
        )
    }.flow
}
