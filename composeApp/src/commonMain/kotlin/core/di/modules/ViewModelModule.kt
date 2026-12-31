package core.di.modules

import common.domain.models.util.MediaType
import common.ui.MainViewModel
import features.auth.ui.AuthViewModel
import features.auth.ui.NewPasswordViewModel
import features.browse.ui.BrowseViewModel
import features.details.ui.DetailsViewModel
import features.home.ui.HomeViewModel
import features.onboarding.ui.OnboardingViewModel
import features.search.ui.SearchViewModel
import features.settings.ui.SettingsViewModel
import features.watchlist.ui.WatchlistViewModel
import features.watchlist.ui.reorder.ReorderViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val viewModelModule = module {
    single { MainViewModel(get(), get(), get(), get(), get()) }
    viewModel { OnboardingViewModel(get()) }
    viewModel { HomeViewModel(get(), get(), get()) }
    viewModel { BrowseViewModel(get()) }
    viewModel { WatchlistViewModel(get()) }
    viewModel { (listId: Int) -> ReorderViewModel(listId, get()) }
    viewModel { SearchViewModel(get()) }
    viewModel { SettingsViewModel(get(), get()) }
    viewModel { AuthViewModel(get()) }
    viewModel { NewPasswordViewModel(get()) }
    viewModel { (contentId: Int, mediaType: MediaType) ->
        DetailsViewModel(contentId, mediaType, get(), get())
    }
}
