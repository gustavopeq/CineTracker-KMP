package features.details.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrain
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import cinetracker_kmp.composeapp.generated.resources.Res
import cinetracker_kmp.composeapp.generated.resources.add_to_list_sheet_title
import cinetracker_kmp.composeapp.generated.resources.snackbar_item_added_in_list
import cinetracker_kmp.composeapp.generated.resources.snackbar_item_removed_from_list
import common.domain.models.content.DetailedContent
import common.domain.models.content.GenericContent
import common.domain.models.util.DataLoadStatus
import common.domain.models.util.MediaType
import common.ui.components.NetworkImage
import common.ui.components.bottomsheet.ManageListsBottomSheet
import common.ui.components.popup.ClassicSnackbar
import common.ui.theme.RoundCornerShapes
import common.util.Constants.BASE_500_IMAGE_URL
import common.util.UiConstants.BACKGROUND_INDEX
import common.util.UiConstants.DEFAULT_MARGIN
import common.util.UiConstants.DELAY_TOGGLE_BOTTOM_SHEET_MS
import common.util.UiConstants.DETAILS_TITLE_IMAGE_OFFSET_PERCENT
import common.util.UiConstants.OVERLAY_BLUR_RADIUS
import common.util.UiConstants.POSTER_ASPECT_RATIO
import common.util.UiConstants.POSTER_ASPECT_RATIO_MULTIPLY
import common.util.UiConstants.SECTION_PADDING
import common.util.platform.AppHaptics
import common.util.platform.PlatformUtils
import common.util.platform.getScreenSizeInfo
import features.details.events.DetailsEvents
import features.details.ui.components.CastCarousel
import features.details.ui.components.DetailBodyPlaceholder
import features.details.ui.components.DetailsDescriptionBody
import features.details.ui.components.DetailsDescriptionHeader
import features.details.ui.components.DetailsOnboardingOverlay
import features.details.ui.components.DetailsTopBar
import features.details.ui.components.moreoptions.MoreOptionsTab
import features.details.ui.components.moreoptions.PersonMoreOptionsTab
import features.details.ui.components.showall.ShowAllContentList
import features.details.util.mapValueToRange
import features.review.domain.ReviewPrompt
import features.review.ui.ReviewPromptHost
import features.watchlist.ui.model.DefaultLists
import features.watchlist.ui.model.DefaultLists.Companion.getListLocalizedName
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun Details(
    contentId: Int,
    mediaType: String,
    posterPath: String = "",
    onBackPress: () -> Unit,
    goToDetails: (Int, MediaType) -> Unit,
    goToErrorScreen: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Details(
            viewModel = koinViewModel { parametersOf(contentId, MediaType.getType(mediaType)) },
            posterPath = posterPath,
            onBackPress = onBackPress,
            goToDetails = goToDetails,
            goToErrorScreen = goToErrorScreen
        )
    }
}

@Composable
private fun Details(
    viewModel: DetailsViewModel,
    posterPath: String,
    onBackPress: () -> Unit,
    goToDetails: (Int, MediaType) -> Unit,
    goToErrorScreen: () -> Unit
) {
    val contentDetails by viewModel.contentDetails.collectAsState()
    val contentInListStatus by viewModel.contentInListStatus.collectAsState()
    val loadState by viewModel.loadState.collectAsState()
    val detailsFailedLoading by viewModel.detailsFailedLoading
    val snackbarState by viewModel.snackbarState
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val posterWidth = getScreenSizeInfo().widthDp.value
    val posterHeight = posterWidth * POSTER_ASPECT_RATIO_MULTIPLY
    val personContentList by viewModel.personCredits.collectAsState()
    var showAllScreen by remember { mutableStateOf(false) }
    var showAllMediaType by remember { mutableStateOf(MediaType.MOVIE) }
    var showRatingSheet by remember { mutableStateOf(false) }

    var currentTitlePosY by rememberSaveable { mutableFloatStateOf(0f) }
    var initialTitlePosY by rememberSaveable { mutableStateOf<Float?>(null) }

    // Onboarding overlay
    val showDetailsOverlay by viewModel.showDetailsOverlay.collectAsState()
    val showAddToListAfterRating by viewModel.showAddToListAfterRating.collectAsState()
    var watchlistIconPosition by remember { mutableStateOf(Offset.Zero) }

    var showWatchlistMenu by remember { mutableStateOf(false) }

    val reviewPrompt: ReviewPrompt = koinInject()
    val isReviewDue by reviewPrompt.isDue.collectAsState()

    // Other Lists Panel
    var showOtherListsPanel by remember { mutableStateOf(false) }
    val updateShowOtherListsPanel: (Boolean) -> Unit = {
        showOtherListsPanel = it
    }

    val updateTitlePosition: (Float) -> Unit = { newPosition ->
        if (initialTitlePosY == null) {
            initialTitlePosY = newPosition
            currentTitlePosY = newPosition
        } else {
            currentTitlePosY = newPosition
        }
    }

    val onToggleWatchlist: (Int) -> Unit = { listId ->
        contentDetails?.let {
            AppHaptics.success()
            viewModel.onEvent(
                DetailsEvents.ToggleContentFromList(
                    listId = listId
                )
            )
        }
    }

    val updateShowAllFlag: (Boolean, MediaType) -> Unit = { flag, mediaType ->
        showAllMediaType = mediaType
        showAllScreen = flag
    }

    LaunchedEffect(Unit) {
        if (detailsFailedLoading) {
            viewModel.onEvent(
                DetailsEvents.FetchDetails
            )
        }
    }

    LaunchedEffect(snackbarState.displaySnackbar.value) {
        if (snackbarState.displaySnackbar.value && !showOtherListsPanel) {
            val itemAdded = snackbarState.addedItem
            val listName = DefaultLists.getListById(snackbarState.listId)
            listName?.let {
                val listLocalizedName = getString(getListLocalizedName(listName))
                val message = if (itemAdded) {
                    getString(
                        Res.string.snackbar_item_added_in_list,
                        listLocalizedName
                    )
                } else {
                    getString(
                        Res.string.snackbar_item_removed_from_list,
                        listLocalizedName
                    )
                }
                snackbarHostState.showSnackbar(message)
                viewModel.onEvent(DetailsEvents.OnSnackbarDismiss)
            }
        }
    }

    if (loadState is DataLoadStatus.Success && showAllScreen) {
        ShowAllContentList(
            showAllMediaType = showAllMediaType,
            contentList = personContentList,
            goToDetails = goToDetails,
            onBackBtnPress = { updateShowAllFlag(false, MediaType.UNKNOWN) }
        )
    } else {
        var overlayDismissing by remember { mutableStateOf(false) }
        val targetBlur = if (showDetailsOverlay == true && !overlayDismissing) OVERLAY_BLUR_RADIUS.dp else 0.dp
        val contentBlur by animateDpAsState(
            targetValue = targetBlur,
            animationSpec = if (targetBlur > 0.dp) snap() else tween(300)
        )

        val titleScreenHeight = posterHeight * DETAILS_TITLE_IMAGE_OFFSET_PERCENT
        val effectivePosterPath = posterPath.ifEmpty { contentDetails?.posterPath.orEmpty() }
        val contentPosterUrl = if (effectivePosterPath.isNotEmpty()) BASE_500_IMAGE_URL + effectivePosterPath else ""

        Box(modifier = Modifier.fillMaxSize().blur(contentBlur)) {
            DetailsTopBar(
                contentTitle = contentDetails?.name.orEmpty(),
                currentHeaderPosY = { currentTitlePosY },
                initialHeaderPosY = { initialTitlePosY },
                showWatchlistButton = contentDetails?.mediaType != MediaType.PERSON,
                watchlistButtonVisible = showDetailsOverlay == false,
                contentInWatchlistStatus = contentInListStatus,
                onBackBtnPress = onBackPress,
                toggleWatchlist = { listId ->
                    coroutineScope.launch {
                        delay(DELAY_TOGGLE_BOTTOM_SHEET_MS)
                        onToggleWatchlist(listId)
                    }
                },
                showOtherListsPanel = updateShowOtherListsPanel,
                showWatchlistMenu = showWatchlistMenu,
                onShowWatchlistMenu = { showWatchlistMenu = it },
                onWatchlistIconPositioned = { watchlistIconPosition = it }
            )

            ClassicSnackbar(
                snackbarHostState = snackbarHostState
            ) {
                BackgroundPoster(
                    posterHeight = posterHeight,
                    contentPosterUrl = contentPosterUrl,
                    titlePositionY = { currentTitlePosY },
                    initialTitlePosY = { initialTitlePosY }
                )
                when (loadState) {
                    is DataLoadStatus.Loading -> {
                        DetailBodyPlaceholder(titleScreenHeight)
                    }

                    is DataLoadStatus.Success -> {
                        DetailsBody(
                            posterHeight = posterHeight,
                            viewModel = viewModel,
                            contentDetails = contentDetails,
                            personContentList = personContentList,
                            showRatingSheet = showRatingSheet,
                            onShowRatingSheet = { showRatingSheet = it },
                            updateTitlePosition = updateTitlePosition,
                            goToDetails = goToDetails,
                            updateShowAllFlag = updateShowAllFlag
                        )
                    }

                    else -> {
                        viewModel.onEvent(DetailsEvents.OnError)
                        goToErrorScreen()
                    }
                }
            }

            if (showOtherListsPanel) {
                ManageListsBottomSheet(
                    allLists = viewModel.getAllLists(),
                    contentInListStatus = contentInListStatus,
                    onToggleList = onToggleWatchlist,
                    onClosePanel = {
                        updateShowOtherListsPanel(false)
                    },
                    isOpen = !isReviewDue
                )
            }

            if (showAddToListAfterRating) {
                ManageListsBottomSheet(
                    allLists = viewModel.getAllLists(),
                    contentInListStatus = contentInListStatus,
                    onToggleList = onToggleWatchlist,
                    onClosePanel = { viewModel.onEvent(DetailsEvents.DismissAddToListSheet) },
                    headerText = stringResource(Res.string.add_to_list_sheet_title),
                    isOpen = !isReviewDue
                )
            }
        }

        if (showDetailsOverlay == true) {
            DetailsOnboardingOverlay(
                targetIconPosition = watchlistIconPosition,
                mediaType = viewModel.mediaType,
                onDismissStarted = { overlayDismissing = true },
                onDismiss = { viewModel.onEvent(DetailsEvents.DismissDetailsOverlay) }
            )
        }

        ReviewPromptHost(
            isScreenFree = showDetailsOverlay == false &&
                !showWatchlistMenu &&
                !showOtherListsPanel &&
                !showAddToListAfterRating &&
                !showRatingSheet
        )
    }
}

@Composable
private fun DetailsBody(
    posterHeight: Float,
    viewModel: DetailsViewModel,
    contentDetails: DetailedContent?,
    personContentList: List<GenericContent>,
    showRatingSheet: Boolean,
    onShowRatingSheet: (Boolean) -> Unit,
    updateTitlePosition: (Float) -> Unit,
    goToDetails: (Int, MediaType) -> Unit,
    updateShowAllFlag: (Boolean, MediaType) -> Unit
) {
    contentDetails?.let { details ->
        DetailsComponent(
            posterHeight = posterHeight,
            mediaInfo = details,
            viewModel = viewModel,
            personContentList = personContentList,
            showRatingSheet = showRatingSheet,
            onShowRatingSheet = onShowRatingSheet,
            updateTitlePosition = updateTitlePosition,
            goToDetails = goToDetails,
            updateShowAllFlag = updateShowAllFlag
        )
    }
}

@Composable
private fun DetailsComponent(
    posterHeight: Float,
    mediaInfo: DetailedContent,
    viewModel: DetailsViewModel,
    personContentList: List<GenericContent>,
    showRatingSheet: Boolean,
    onShowRatingSheet: (Boolean) -> Unit,
    updateTitlePosition: (Float) -> Unit,
    goToDetails: (Int, MediaType) -> Unit,
    updateShowAllFlag: (Boolean, MediaType) -> Unit
) {
    val contentCredits by viewModel.contentCredits.collectAsState()
    val videoList by viewModel.contentVideos.collectAsState()
    val contentSimilarList by viewModel.contentSimilar.collectAsState()
    val personImageList by viewModel.personImages.collectAsState()

    val titleScreenHeight = posterHeight * DETAILS_TITLE_IMAGE_OFFSET_PERCENT

    LazyColumn(
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(titleScreenHeight.dp)
            )
        }
        item {
            DetailsDescriptionHeader(
                contentDetails = mediaInfo,
                viewModel = viewModel,
                showRatingSheet = showRatingSheet,
                onShowRatingSheet = onShowRatingSheet,
                updateTitlePosition = updateTitlePosition
            )
        }
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = getScreenSizeInfo().heightDp.value.dp)
                    .background(color = MaterialTheme.colorScheme.primary)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = DEFAULT_MARGIN.dp, vertical = 0.dp)
                ) {
                    DetailsDescriptionBody(
                        contentDetails = mediaInfo
                    )
                    if (contentCredits.isNotEmpty()) {
                        CastCarousel(
                            contentCredits = contentCredits,
                            goToDetails = goToDetails
                        )
                        Spacer(modifier = Modifier.height(SECTION_PADDING.dp))
                    }

                    when (mediaInfo.mediaType) {
                        MediaType.MOVIE, MediaType.SHOW -> {
                            MoreOptionsTab(
                                videoList = videoList,
                                contentSimilarList = contentSimilarList,
                                goToDetails = goToDetails
                            )
                        }
                        MediaType.PERSON -> {
                            PersonMoreOptionsTab(
                                contentList = personContentList,
                                personImageList = personImageList,
                                goToDetails = goToDetails,
                                updateShowAllFlag = updateShowAllFlag
                            )
                        }
                        else -> {}
                    }
                }
            }
        }
    }
}

@Composable
private fun BackgroundPoster(
    posterHeight: Float,
    contentPosterUrl: String,
    titlePositionY: () -> Float,
    initialTitlePosY: () -> Float?
) {
    // Scale modifier needed for iOS as the user is able to keep scrolling on top of the screen.
    val sizeModifier = if (PlatformUtils.isIOS) {
        val posterWidth = getScreenSizeInfo().widthDp
        Modifier.layout { measurable, constraints ->
            val overscroll = initialTitlePosY()?.let { titlePositionY() - it } ?: 0f
            val scale = 1f + overscroll.coerceAtLeast(0f) / 1000
            val placeable = measurable.measure(
                constraints.constrain(
                    Constraints.fixed((posterWidth * scale).roundToPx(), (posterHeight.dp * scale).roundToPx())
                )
            )
            layout(placeable.width, placeable.height) { placeable.place(0, 0) }
        }
    } else {
        Modifier
            .fillMaxWidth()
            .height(posterHeight.dp)
            .aspectRatio(POSTER_ASPECT_RATIO)
    }

    Box(modifier = sizeModifier.zIndex(BACKGROUND_INDEX).clip(RoundCornerShapes.small)) {
        NetworkImage(
            imageUrl = contentPosterUrl,
            modifier = Modifier.fillMaxSize(),
            alpha = { initialTitlePosY()?.let { titlePositionY().mapValueToRange(it) } ?: 1f }
        )
    }
}
