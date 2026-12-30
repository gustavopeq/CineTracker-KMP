package features.watchlist.ui.components

import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cinetracker_kmp.composeapp.generated.resources.Res
import cinetracker_kmp.composeapp.generated.resources.edit_list_description
import cinetracker_kmp.composeapp.generated.resources.ic_edit
import common.util.UiConstants.LARGE_PADDING
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** The pencil next to the list tabs, which opens "Edit list" for the selected one. */
@Composable
fun EditListButton(listName: String, onClick: () -> Unit) {
    // Tabs keep a space under their text; moved up by half of it, the pencil lines up with them.
    IconButton(onClick = onClick, modifier = Modifier.offset(y = -(LARGE_PADDING / 2).dp)) {
        Icon(
            painter = painterResource(Res.drawable.ic_edit),
            contentDescription = stringResource(Res.string.edit_list_description, listName),
            tint = MaterialTheme.colorScheme.onPrimary
        )
    }
}
