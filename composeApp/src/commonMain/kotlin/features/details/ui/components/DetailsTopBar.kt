package features.details.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import cinetracker_kmp.composeapp.generated.resources.Res
import cinetracker_kmp.composeapp.generated.resources.add_option_popup_menu
import cinetracker_kmp.composeapp.generated.resources.back_arrow_description
import cinetracker_kmp.composeapp.generated.resources.ic_back_arrow
import cinetracker_kmp.composeapp.generated.resources.ic_watchlist
import cinetracker_kmp.composeapp.generated.resources.manage_other_lists_popup_menu
import cinetracker_kmp.composeapp.generated.resources.remove_option_popup_menu
import cinetracker_kmp.composeapp.generated.resources.watched_tab
import cinetracker_kmp.composeapp.generated.resources.watchlist_tab
import common.ui.components.popup.GenericPopupMenu
import common.ui.components.popup.PopupMenuItem
import common.util.UiConstants
import common.util.UiConstants.RETURN_TOP_BAR_HEIGHT
import common.util.dpToPx
import features.details.util.mapValueToRange
import features.watchlist.ui.model.DefaultLists
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun DetailsTopBar(
    contentTitle: String,
    currentHeaderPosY: () -> Float,
    initialHeaderPosY: () -> Float?,
    showWatchlistButton: Boolean,
    watchlistButtonVisible: Boolean = true,
    contentInWatchlistStatus: Map<Int, Boolean>,
    onBackBtnPress: () -> Unit,
    toggleWatchlist: (Int) -> Unit,
    showOtherListsPanel: (Boolean) -> Unit,
    showWatchlistMenu: Boolean,
    onShowWatchlistMenu: (Boolean) -> Unit,
    onWatchlistIconPositioned: (Offset) -> Unit = {}
) {
    val barHeightFloat = dpToPx(RETURN_TOP_BAR_HEIGHT.dp, density = LocalDensity.current)

    val barColor = MaterialTheme.colorScheme.primary
    val showTitle by remember(currentHeaderPosY) { derivedStateOf { currentHeaderPosY() < 0 } }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(RETURN_TOP_BAR_HEIGHT.dp)
            .drawBehind {
                val alphaLevel = initialHeaderPosY()?.let {
                    currentHeaderPosY().mapValueToRange(it - barHeightFloat * 2)
                } ?: 1f
                val endColor = barColor.copy(alpha = (1f - (alphaLevel * 2)).coerceIn(0f, 1f))
                drawRect(Brush.verticalGradient(listOf(barColor, endColor)))
            }
            .zIndex(UiConstants.FOREGROUND_INDEX),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = { onBackBtnPress() }
        ) {
            Icon(
                painter = painterResource(resource = Res.drawable.ic_back_arrow),
                contentDescription = stringResource(resource = Res.string.back_arrow_description)
            )
        }

        Box(
            modifier = Modifier.weight(1f)
        ) {
            this@Row.AnimatedVisibility(
                visible = showTitle,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Text(
                    text = contentTitle,
                    style = MaterialTheme.typography.displaySmall,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 1
                )
            }
        }

        if (showWatchlistButton) {
            WatchlistButtonIcon(
                contentInWatchlistStatus = contentInWatchlistStatus,
                toggleWatchlist = toggleWatchlist,
                showOtherListsPanel = showOtherListsPanel,
                showPopupMenu = showWatchlistMenu,
                onShowPopupMenu = onShowWatchlistMenu,
                onIconPositioned = onWatchlistIconPositioned,
                visible = watchlistButtonVisible
            )
        }
    }
}

@Composable
private fun WatchlistButtonIcon(
    contentInWatchlistStatus: Map<Int, Boolean>,
    toggleWatchlist: (Int) -> Unit,
    showOtherListsPanel: (Boolean) -> Unit,
    showPopupMenu: Boolean,
    onShowPopupMenu: (Boolean) -> Unit,
    onIconPositioned: (Offset) -> Unit = {},
    visible: Boolean = true
) {
    val color = if (contentInWatchlistStatus.values.contains(true)) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.onPrimary
    }

    IconButton(
        modifier = Modifier
            .onGloballyPositioned { coordinates ->
                val position = coordinates.positionInWindow()
                val size = coordinates.size
                onIconPositioned(
                    Offset(
                        x = position.x + size.width / 2f,
                        y = position.y + size.height / 2f
                    )
                )
            }
            .alpha(if (visible) 1f else 0f),
        onClick = {
            if (visible) onShowPopupMenu(true)
        }
    ) {
        Icon(
            painter = painterResource(resource = Res.drawable.ic_watchlist),
            contentDescription = null,
            tint = color
        )
        WatchlistPopUpMenu(
            showMenu = showPopupMenu,
            contentInWatchlistStatus = contentInWatchlistStatus,
            onDismissRequest = {
                onShowPopupMenu(false)
            },
            toggleWatchlist = toggleWatchlist,
            showCustomLists = { showOtherListsPanel(true) }
        )
    }
}

@Composable
fun WatchlistPopUpMenu(
    showMenu: Boolean,
    contentInWatchlistStatus: Map<Int, Boolean>,
    onDismissRequest: () -> Unit,
    toggleWatchlist: (Int) -> Unit,
    showCustomLists: () -> Unit
) {
    val watchlist = stringResource(resource = Res.string.watchlist_tab)
    val watchlistMenuTitle = if (contentInWatchlistStatus[DefaultLists.WATCHLIST.listId] == true) {
        stringResource(resource = Res.string.remove_option_popup_menu, watchlist)
    } else {
        stringResource(resource = Res.string.add_option_popup_menu, watchlist)
    }

    val watched = stringResource(resource = Res.string.watched_tab)
    val watchedMenuTitle = if (contentInWatchlistStatus[DefaultLists.WATCHED.listId] == true) {
        stringResource(resource = Res.string.remove_option_popup_menu, watched)
    } else {
        stringResource(resource = Res.string.add_option_popup_menu, watched)
    }

    val menuItems = mutableListOf(
        PopupMenuItem(
            title = watchlistMenuTitle,
            onClick = {
                toggleWatchlist(DefaultLists.WATCHLIST.listId)
            }
        ),
        PopupMenuItem(
            title = watchedMenuTitle,
            onClick = {
                toggleWatchlist(DefaultLists.WATCHED.listId)
            }
        )
    )

    if (contentInWatchlistStatus.size > 2) {
        menuItems.add(
            PopupMenuItem(
                title = stringResource(resource = Res.string.manage_other_lists_popup_menu),
                onClick = {
                    showCustomLists()
                }
            )
        )
    }

    GenericPopupMenu(
        showMenu = showMenu,
        onDismissRequest = onDismissRequest,
        menuItems = menuItems
    )
}
