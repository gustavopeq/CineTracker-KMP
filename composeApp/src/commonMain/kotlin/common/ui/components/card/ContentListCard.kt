package common.ui.components.card

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import common.ui.components.ComponentPlaceholder
import common.ui.components.NetworkImage
import common.ui.components.RatingComponent
import common.ui.theme.MainBarGreyColor
import common.ui.theme.RoundCornerShapes
import common.util.Constants.BASE_500_IMAGE_URL
import common.util.UiConstants.BROWSE_CARD_DEFAULT_ELEVATION
import common.util.UiConstants.DEFAULT_MARGIN
import common.util.UiConstants.DEFAULT_PADDING
import common.util.UiConstants.POSTER_ASPECT_RATIO_MULTIPLY
import common.util.UiConstants.SMALL_PADDING
import common.util.UiConstants.WATCHLIST_IMAGE_WIDTH

/**
 * One-per-row version of a poster card, styled like the My Lists rows.
 * Used instead of a grid on screens where only one poster column fits.
 */
@Composable
fun ContentListCard(
    modifier: Modifier = Modifier,
    imageUrl: String?,
    title: String?,
    rating: Double? = null,
    showRating: Boolean = true,
    goToDetails: () -> Unit
) {
    val imageWidth = WATCHLIST_IMAGE_WIDTH.dp
    val imageHeight = imageWidth * POSTER_ASPECT_RATIO_MULTIPLY

    Card(
        modifier = modifier.fillMaxWidth(),
        onClick = goToDetails,
        colors = CardDefaults.cardColors(
            containerColor = MainBarGreyColor
        ),
        elevation = CardDefaults.elevatedCardElevation(
            defaultElevation = BROWSE_CARD_DEFAULT_ELEVATION.dp
        )
    ) {
        Row {
            NetworkImage(
                imageUrl = BASE_500_IMAGE_URL + imageUrl,
                widthDp = imageWidth,
                heightDp = imageHeight
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(all = DEFAULT_PADDING.dp)
            ) {
                Text(
                    text = title.orEmpty(),
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 2
                )
                if (showRating) {
                    Spacer(modifier = Modifier.height(SMALL_PADDING.dp))
                    RatingComponent(rating = rating)
                }
            }
        }
    }
}

@Composable
fun ContentListCardPlaceholder(modifier: Modifier = Modifier) {
    val imageWidth = WATCHLIST_IMAGE_WIDTH.dp
    val imageHeight = imageWidth * POSTER_ASPECT_RATIO_MULTIPLY

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MainBarGreyColor)
    ) {
        ComponentPlaceholder(
            modifier = Modifier
                .width(imageWidth)
                .height(imageHeight)
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(all = DEFAULT_PADDING.dp)
        ) {
            ComponentPlaceholder(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(DEFAULT_MARGIN.dp)
                    .clip(RoundCornerShapes.extraSmall)
            )
            Spacer(modifier = Modifier.height(DEFAULT_PADDING.dp))
            ComponentPlaceholder(
                modifier = Modifier
                    .width(48.dp)
                    .height(DEFAULT_MARGIN.dp)
                    .clip(RoundCornerShapes.extraSmall)
            )
        }
    }
}
