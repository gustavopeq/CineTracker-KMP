package features.watchlist.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cinetracker_kmp.composeapp.generated.resources.Res
import cinetracker_kmp.composeapp.generated.resources.ic_delete
import cinetracker_kmp.composeapp.generated.resources.ic_more_options
import cinetracker_kmp.composeapp.generated.resources.movie_tag
import cinetracker_kmp.composeapp.generated.resources.show_tag
import common.domain.models.util.MediaType
import common.ui.components.NetworkImage
import common.ui.components.PersonalRatingComponent
import common.ui.components.RatingComponent
import common.ui.theme.MainBarGreyColor
import common.ui.theme.PrimaryRedColor
import common.ui.theme.PrimaryYellowColor_90
import common.util.Constants.BASE_500_IMAGE_URL
import common.util.UiConstants.BROWSE_CARD_DEFAULT_ELEVATION
import common.util.UiConstants.DEFAULT_PADDING
import common.util.UiConstants.LARGE_MARGIN
import common.util.UiConstants.MEDIA_TYPE_TAG_CORNER_SIZE
import common.util.UiConstants.POSTER_ASPECT_RATIO_MULTIPLY
import common.util.UiConstants.SMALL_PADDING
import common.util.UiConstants.WATCHLIST_IMAGE_WIDTH
import common.util.platform.AppHaptics
import common.util.platform.StringFormat
import kotlin.math.abs
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private const val SWIPE_REMOVE_FRACTION = 0.5f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchlistCard(
    title: String,
    rating: Double,
    personalRating: Float?,
    posterUrl: String?,
    mediaType: MediaType,
    selectedList: Int,
    allLists: List<WatchlistTabItem>,
    onCardClick: () -> Unit,
    onRemoveClick: () -> Unit,
    onMoveItemToList: (Int) -> Unit
) {
    val fullImageUrl = BASE_500_IMAGE_URL + posterUrl
    val imageWidth = WATCHLIST_IMAGE_WIDTH.dp
    val imageHeight = imageWidth * POSTER_ASPECT_RATIO_MULTIPLY

    var showPopupMenu by remember { mutableStateOf(false) }
    val updatePopUpMenuVisibility: (Boolean) -> Unit = { isVisible ->
        showPopupMenu = isVisible
    }

    var cardWidthPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current

    // Material 3 dismisses on any fling >= 125 dp/s, whatever the distance, and that limit is not configurable.
    // confirmValueChange is the only hook that can veto it, so distance alone decides.
    @Suppress("DEPRECATION")
    val dismissState = remember(density) {
        lateinit var state: SwipeToDismissBoxState
        state = SwipeToDismissBoxState(
            initialValue = SwipeToDismissBoxValue.Settled,
            density = density,
            confirmValueChange = { target ->
                target != SwipeToDismissBoxValue.EndToStart ||
                    abs(state.requireOffset()) >= cardWidthPx * SWIPE_REMOVE_FRACTION
            },
            positionalThreshold = { totalDistance -> totalDistance * SWIPE_REMOVE_FRACTION }
        )
        state
    }
    val currentOnRemoveClick by rememberUpdatedState(onRemoveClick)

    LaunchedEffect(dismissState.settledValue) {
        if (dismissState.settledValue == SwipeToDismissBoxValue.EndToStart) {
            AppHaptics.medium()
            currentOnRemoveClick()
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        modifier = Modifier.onSizeChanged { cardWidthPx = it.width },
        backgroundContent = {
            val color = when (dismissState.targetValue) {
                SwipeToDismissBoxValue.EndToStart -> PrimaryRedColor
                else -> MainBarGreyColor
            }
            val alignment = when (dismissState.dismissDirection) {
                SwipeToDismissBoxValue.EndToStart -> Alignment.CenterEnd
                else -> Alignment.CenterStart
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(color),
                contentAlignment = alignment
            ) {
                Icon(
                    painter = painterResource(resource = Res.drawable.ic_delete),
                    contentDescription = null,
                    modifier = Modifier.padding(horizontal = LARGE_MARGIN.dp)
                )
            }
        },
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = true
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onCardClick),
            colors = CardDefaults.cardColors(
                containerColor = MainBarGreyColor
            ),
            elevation = CardDefaults.elevatedCardElevation(
                defaultElevation = BROWSE_CARD_DEFAULT_ELEVATION.dp
            )
        ) {
            Row(
                modifier = Modifier.height(imageHeight)
            ) {
                NetworkImage(
                    imageUrl = fullImageUrl,
                    widthDp = imageWidth,
                    heightDp = imageHeight
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(all = DEFAULT_PADDING.dp)
                ) {
                    Text(
                        text = title,
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        overflow = TextOverflow.Ellipsis,
                        maxLines = 2
                    )
                    Spacer(modifier = Modifier.height(SMALL_PADDING.dp))
                    Row(
                        modifier = Modifier.height(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RatingComponent(rating = rating)

                        if (personalRating != null) {
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = SMALL_PADDING.dp)
                                    .fillMaxHeight(0.6f)
                                    .width(1.dp)
                                    .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.5f))
                            )

                            PersonalRatingComponent(
                                rating = StringFormat.formatRating(personalRating.toDouble())
                            )
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    MediaTypeTag(
                        modifier = Modifier.clip(RoundedCornerShape(MEDIA_TYPE_TAG_CORNER_SIZE.dp)),
                        mediaType = mediaType
                    )
                }
                IconButton(
                    onClick = {
                        updatePopUpMenuVisibility(true)
                    }
                ) {
                    Icon(
                        painter = painterResource(resource = Res.drawable.ic_more_options),
                        contentDescription = "More Options"
                    )
                    CardOptionsPopUpMenu(
                        showMenu = showPopupMenu,
                        selectedListId = selectedList,
                        allLists = allLists,
                        onDismissRequest = { updatePopUpMenuVisibility(false) },
                        onRemoveClick = onRemoveClick,
                        onMoveItemToList = onMoveItemToList
                    )
                }
            }
        }
    }
}

@Composable
fun MediaTypeTag(modifier: Modifier = Modifier, mediaType: MediaType) {
    val mediaTypeTag = if (mediaType == MediaType.MOVIE) {
        stringResource(resource = Res.string.movie_tag)
    } else {
        stringResource(resource = Res.string.show_tag)
    }

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 50.dp)
            .background(color = PrimaryYellowColor_90),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = mediaTypeTag,
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
    }
}
