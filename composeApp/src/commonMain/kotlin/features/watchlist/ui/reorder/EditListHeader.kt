package features.watchlist.ui.reorder

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cinetracker_kmp.composeapp.generated.resources.Res
import cinetracker_kmp.composeapp.generated.resources.back_arrow_description
import cinetracker_kmp.composeapp.generated.resources.delete_list_menu_item
import cinetracker_kmp.composeapp.generated.resources.drag_to_reorder
import cinetracker_kmp.composeapp.generated.resources.edit_list
import cinetracker_kmp.composeapp.generated.resources.ic_back_arrow
import cinetracker_kmp.composeapp.generated.resources.ic_delete
import cinetracker_kmp.composeapp.generated.resources.ic_drag_handle
import cinetracker_kmp.composeapp.generated.resources.ic_edit
import cinetracker_kmp.composeapp.generated.resources.movie_count
import cinetracker_kmp.composeapp.generated.resources.rename_list
import cinetracker_kmp.composeapp.generated.resources.show_count
import cinetracker_kmp.composeapp.generated.resources.title_count
import cinetracker_kmp.composeapp.generated.resources.watchlist_sort_my_order
import coil3.compose.AsyncImage
import common.domain.models.content.GenericContent
import common.domain.models.util.MediaType
import common.ui.theme.PrimaryBlackColor
import common.util.Constants.BASE_500_IMAGE_URL
import common.util.UiConstants.DEFAULT_MARGIN
import common.util.UiConstants.DEFAULT_PADDING
import common.util.UiConstants.RETURN_TOP_BAR_HEIGHT
import common.util.UiConstants.SMALL_PADDING
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val MAX_BACKDROP_POSTERS = 4
private const val BACKDROP_VISIBLE_HEIGHT = 72
private const val MIN_TOUCH_SIZE = 48
private const val PENCIL_SIZE = 20
private const val HINT_ICON_SIZE = 16

/**
 * The top of "Edit list": the first posters of the list behind the bar, its name and its counts.
 * [onRename] and [onDelete] are null for Watchlist and Watched.
 */
@Composable
internal fun EditListHeader(
    name: String,
    items: List<GenericContent>,
    onBack: () -> Unit,
    onRename: (() -> Unit)?,
    onDelete: (() -> Unit)?
) {
    val posters = items.filter { it.posterPath.isNotEmpty() }.take(MAX_BACKDROP_POSTERS)

    Box(modifier = Modifier.fillMaxWidth()) {
        if (posters.isNotEmpty()) PosterBackdrop(posters, Modifier.matchParentSize())
        Column {
            HeaderBar(onBack = onBack, onDelete = onDelete)
            if (posters.isNotEmpty()) Spacer(Modifier.height(BACKDROP_VISIBLE_HEIGHT.dp))
            ListName(name = name, onRename = onRename)
            // An empty list says so below.
            if (items.isNotEmpty()) {
                Text(
                    text = countText(items),
                    color = MaterialTheme.colorScheme.tertiary,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = DEFAULT_MARGIN.dp)
                )
            }
            Spacer(Modifier.height(DEFAULT_MARGIN.dp))
        }
    }
}

@Composable
private fun PosterBackdrop(posters: List<GenericContent>, modifier: Modifier) {
    Box(modifier = modifier.clipToBounds()) {
        Row(modifier = Modifier.matchParentSize()) {
            posters.forEach { item ->
                key(item.reorderKey) {
                    AsyncImage(
                        model = BASE_500_IMAGE_URL + item.posterPath,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }
        }
        // Dark behind the bar and the text, clear between them, black where the list starts.
        Box(
            modifier = Modifier.matchParentSize().background(
                Brush.verticalGradient(
                    0f to PrimaryBlackColor,
                    0.25f to PrimaryBlackColor.copy(alpha = 0.6f),
                    0.4f to PrimaryBlackColor.copy(alpha = 0.25f),
                    0.65f to PrimaryBlackColor.copy(alpha = 0.85f),
                    1f to PrimaryBlackColor
                )
            )
        )
    }
}

@Composable
private fun HeaderBar(onBack: () -> Unit, onDelete: (() -> Unit)?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(RETURN_TOP_BAR_HEIGHT.dp)
            .padding(horizontal = SMALL_PADDING.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(
                painter = painterResource(Res.drawable.ic_back_arrow),
                contentDescription = stringResource(Res.string.back_arrow_description),
                tint = MaterialTheme.colorScheme.onPrimary
            )
        }
        Text(
            text = stringResource(Res.string.edit_list),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = SMALL_PADDING.dp)
        )
        if (onDelete != null) {
            IconButton(onClick = onDelete) {
                Icon(
                    painter = painterResource(Res.drawable.ic_delete),
                    contentDescription = stringResource(Res.string.delete_list_menu_item),
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    }
}

/** The whole line renames the list, not only the pencil. */
@Composable
private fun ListName(name: String, onRename: (() -> Unit)?) {
    val click = if (onRename != null) {
        Modifier.clickable(onClickLabel = stringResource(Res.string.rename_list), onClick = onRename)
    } else {
        Modifier
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(click)
            .heightIn(min = MIN_TOUCH_SIZE.dp)
            .padding(horizontal = DEFAULT_MARGIN.dp),
        horizontalArrangement = Arrangement.spacedBy(DEFAULT_PADDING.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = name.uppercase(),
            color = MaterialTheme.colorScheme.onPrimary,
            style = MaterialTheme.typography.displaySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false).semantics { heading() }
        )
        if (onRename != null) {
            Icon(
                painter = painterResource(Res.drawable.ic_edit),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(PENCIL_SIZE.dp)
            )
        }
    }
}

/** "My order" and how to change it, above the rows. */
@Composable
internal fun OrderSectionHeader() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = DEFAULT_MARGIN.dp, vertical = SMALL_PADDING.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(Res.string.watchlist_sort_my_order),
            color = MaterialTheme.colorScheme.onPrimary,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f).semantics { heading() }
        )
        Icon(
            painter = painterResource(Res.drawable.ic_drag_handle),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.surface,
            modifier = Modifier.size(HINT_ICON_SIZE.dp)
        )
        Text(
            text = stringResource(Res.string.drag_to_reorder),
            color = MaterialTheme.colorScheme.surface,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(start = SMALL_PADDING.dp)
        )
    }
}

/** "5 titles · 3 movies · 2 shows", or only "3 movies" when there is one kind. */
@Composable
private fun countText(items: List<GenericContent>): String {
    val movies = items.count { it.mediaType == MediaType.MOVIE }
    val shows = items.count { it.mediaType == MediaType.SHOW }
    val movieText = pluralStringResource(Res.plurals.movie_count, movies, movies)
    val showText = pluralStringResource(Res.plurals.show_count, shows, shows)
    return when (items.size) {
        movies -> movieText
        shows -> showText
        else -> listOf(
            pluralStringResource(Res.plurals.title_count, items.size, items.size),
            movieText,
            showText
        ).joinToString(" · ")
    }
}
