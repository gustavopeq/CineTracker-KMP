package features.home.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cinetracker_kmp.composeapp.generated.resources.Res
import cinetracker_kmp.composeapp.generated.resources.coming_soon_header
import cinetracker_kmp.composeapp.generated.resources.home_bottom_screen_message
import cinetracker_kmp.composeapp.generated.resources.home_discover_more_button
import common.domain.models.content.GenericContent
import common.domain.models.person.PersonDetails
import common.domain.models.util.DataLoadStatus
import common.domain.models.util.MediaType
import common.ui.MainViewModel
import common.ui.components.ClassicLoadingIndicator
import common.ui.components.bottomsheet.ManageListsBottomSheet
import common.ui.components.button.GenericButton
import common.util.Constants.BASE_ORIGINAL_IMAGE_URL
import common.util.UiConstants.DEFAULT_MARGIN
import common.util.UiConstants.HOME_BACKGROUND_HIDE_OFFSET
import common.util.UiConstants.HOME_BACKGROUND_OFFSET_PERCENT
import common.util.UiConstants.HOME_BOTTOM_END_MARGIN
import common.util.UiConstants.POSTER_ASPECT_RATIO_MULTIPLY
import common.util.platform.PlatformUtils
import common.util.platform.getScreenSizeInfo
import common.util.platform.rememberNotificationPermissionLauncher
import features.home.events.HomeEvent
import features.home.ui.components.NotificationPromptDialog
import features.home.ui.components.carousel.ComingSoonCarousel
import features.home.ui.components.carousel.TrendingCarousel
import features.home.ui.components.carousel.WatchlistCarousel
import features.home.ui.components.featured.FeaturedBackgroundImage
import features.home.ui.components.featured.FeaturedInfo
import features.home.ui.components.featured.PersonFeaturedInfo
import features.home.ui.components.featured.SecondaryFeaturedInfo
import features.review.domain.ReviewPrompt
import features.review.ui.ReviewPromptHost
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun Home(
    goToDetails: (Int, MediaType, String) -> Unit,
    goToWatchlist: () -> Unit,
    goToBrowse: () -> Unit,
    goToErrorScreen: () -> Unit
) {
    Home(
        viewModel = koinViewModel(),
        mainViewModel = koinViewModel(),
        goToDetails = goToDetails,
        goToWatchlist = goToWatchlist,
        goToBrowse = goToBrowse,
        goToErrorScreen = goToErrorScreen
    )
}

@Composable
private fun Home(
    viewModel: HomeViewModel,
    mainViewModel: MainViewModel,
    goToDetails: (Int, MediaType, String) -> Unit,
    goToWatchlist: () -> Unit,
    goToBrowse: () -> Unit,
    goToErrorScreen: () -> Unit
) {
    val loadState by viewModel.loadState.collectAsState()
    val trendingMultiList by viewModel.trendingMulti.collectAsState()
    val myWatchlist by viewModel.myWatchlist.collectAsState()
    val trendingPersonList by viewModel.trendingPerson.collectAsState()
    val moviesComingSoonList by viewModel.moviesComingSoon.collectAsState()
    val showListBottomSheet by viewModel.showListBottomSheet.collectAsState()
    val allLists by viewModel.allLists.collectAsState()
    val featuredContentInListStatus by viewModel.featuredContentInListStatus.collectAsState()
    val shouldShowNotificationDialog by mainViewModel.shouldShowNotificationDialog.collectAsState()
    val reviewPrompt: ReviewPrompt = koinInject()
    val isReviewDue by reviewPrompt.isDue.collectAsState()

    val requestNotificationPermission = rememberNotificationPermissionLauncher { granted ->
        if (granted) {
            mainViewModel.enableEngagementReminders()
        } else {
            mainViewModel.skipEngagementReminders()
        }
    }

    // Every time Home comes back: the view model skips the load when nothing changed.
    LaunchedEffect(Unit) { viewModel.onEvent(HomeEvent.LoadHome) }

    Box(modifier = Modifier.fillMaxSize()) {
        val posterWidth = getScreenSizeInfo().widthDp.value
        val posterHeight = posterWidth * POSTER_ASPECT_RATIO_MULTIPLY

        when (loadState) {
            is DataLoadStatus.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    ClassicLoadingIndicator()
                }
            }
            is DataLoadStatus.Failed -> {
                viewModel.onEvent(HomeEvent.OnError)
                goToErrorScreen()
            }
            else -> {
                if (trendingMultiList.isNotEmpty()) {
                    HomeBody(
                        posterHeight = posterHeight,
                        currentScreenWidth = posterWidth,
                        trendingMultiList = trendingMultiList,
                        myWatchlist = myWatchlist,
                        trendingPersonList = trendingPersonList,
                        moviesComingSoonList = moviesComingSoonList,
                        featuredContentInListStatus = featuredContentInListStatus,
                        goToDetails = goToDetails,
                        goToWatchlist = goToWatchlist,
                        goToBrowse = goToBrowse,
                        onMyListClick = { viewModel.onEvent(HomeEvent.OpenListBottomSheet) }
                    )
                }
            }
        }

        if (showListBottomSheet) {
            ManageListsBottomSheet(
                allLists = allLists,
                contentInListStatus = featuredContentInListStatus,
                onToggleList = { listId ->
                    viewModel.onEvent(HomeEvent.ToggleFeaturedFromList(listId))
                },
                onClosePanel = { viewModel.onEvent(HomeEvent.CloseListBottomSheet) },
                isOpen = !isReviewDue
            )
        }

        if (shouldShowNotificationDialog) {
            NotificationPromptDialog(
                onEnableReminders = { requestNotificationPermission() },
                onSkip = { mainViewModel.skipEngagementReminders() }
            )
        }

        ReviewPromptHost(
            isScreenFree = loadState is DataLoadStatus.Success &&
                !showListBottomSheet &&
                !shouldShowNotificationDialog
        )
    }
}

@Composable
private fun HomeBody(
    posterHeight: Float,
    currentScreenWidth: Float,
    trendingMultiList: List<GenericContent>,
    myWatchlist: List<GenericContent>,
    trendingPersonList: List<PersonDetails>,
    moviesComingSoonList: List<GenericContent>,
    featuredContentInListStatus: Map<Int, Boolean>,
    goToDetails: (Int, MediaType, String) -> Unit,
    goToWatchlist: () -> Unit,
    goToBrowse: () -> Unit,
    onMyListClick: () -> Unit
) {
    val homePosterUrl = BASE_ORIGINAL_IMAGE_URL + trendingMultiList[0].posterPath
    val featuredItem = trendingMultiList.firstOrNull()
    val secondaryTrendingItems = remember(trendingMultiList) { trendingMultiList.drop(1) }
    val secondaryFeaturedItem = trendingMultiList.firstOrNull {
        val expectedMediaType = when (featuredItem?.mediaType) {
            MediaType.MOVIE -> it.mediaType == MediaType.SHOW
            else -> it.mediaType == MediaType.MOVIE
        }
        expectedMediaType && it.backdropPath.isNotEmpty()
    }
    val trendingPerson = trendingPersonList.firstOrNull {
        it.knownForDepartment?.isNotEmpty() == true && it.knownFor.size >= 3
    }
    val bgOffset = posterHeight * HOME_BACKGROUND_OFFSET_PERCENT
    val isInAnyList = featuredContentInListStatus.values.any { it }

    val scrollState = rememberLazyListState()
    val showBackgroundImage by remember {
        derivedStateOf {
            !PlatformUtils.isIOS || scrollState.firstVisibleItemScrollOffset < HOME_BACKGROUND_HIDE_OFFSET
        }
    }

    val goToDetailsNoTag: (Int, MediaType) -> Unit = { id, mt -> goToDetails(id, mt, "") }

    Box {
        FeaturedBackgroundImage(
            imageUrl = homePosterUrl,
            posterHeight = posterHeight,
            showBackgroundImage = showBackgroundImage
        )

        LazyColumn(
            state = scrollState
        ) {
            item {
                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(bgOffset.dp)
                )
            }
            item {
                FeaturedInfo(
                    featuredContent = featuredItem,
                    isInAnyList = isInAnyList,
                    goToDetails = goToDetailsNoTag,
                    onMyListClick = onMyListClick
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primary)
                ) {
                    TrendingCarousel(
                        trendingItems = secondaryTrendingItems,
                        currentScreenWidth = currentScreenWidth,
                        goToDetails = goToDetails
                    )
                    WatchlistCarousel(
                        watchlist = myWatchlist,
                        currentScreenWidth = currentScreenWidth,
                        goToDetails = goToDetails,
                        goToWatchlist = goToWatchlist
                    )
                    SecondaryFeaturedInfo(
                        featuredItem = secondaryFeaturedItem,
                        goToDetails = goToDetailsNoTag
                    )
                    ComingSoonCarousel(
                        carouselHeaderRes = Res.string.coming_soon_header,
                        comingSoonList = moviesComingSoonList,
                        currentScreenWidth = currentScreenWidth,
                        goToDetails = goToDetails
                    )
                    PersonFeaturedInfo(
                        trendingPerson = trendingPerson,
                        goToDetails = goToDetailsNoTag
                    )
                    HomeBrowseButton(
                        goToBrowse = goToBrowse
                    )
                    Spacer(modifier = Modifier.height(HOME_BOTTOM_END_MARGIN.dp))
                }
            }
        }
    }
}

@Composable
fun HomeBrowseButton(goToBrowse: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = DEFAULT_MARGIN.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(DEFAULT_MARGIN.dp))
        Text(
            text = stringResource(resource = Res.string.home_bottom_screen_message),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(DEFAULT_MARGIN.dp))
        GenericButton(
            buttonText = stringResource(resource = Res.string.home_discover_more_button),
            onClick = goToBrowse
        )
    }
}
