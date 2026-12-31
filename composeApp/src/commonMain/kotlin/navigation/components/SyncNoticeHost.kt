package navigation.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import auth.service.SyncNotice
import cinetracker_kmp.composeapp.generated.resources.Res
import cinetracker_kmp.composeapp.generated.resources.auth_sign_in
import cinetracker_kmp.composeapp.generated.resources.sync_backup_failed
import cinetracker_kmp.composeapp.generated.resources.sync_sign_in_again
import cinetracker_kmp.composeapp.generated.resources.try_again_button
import common.ui.MainViewModel
import common.util.UiConstants.CARD_ROUND_CORNER
import common.util.UiConstants.DEFAULT_PADDING
import org.jetbrains.compose.resources.stringResource

/** Tells the user when their lists did not reach the cloud backup. */
@Composable
fun SyncNoticeHost(mainViewModel: MainViewModel, goToAuth: () -> Unit) {
    val hostState = remember { SnackbarHostState() }
    val notice by mainViewModel.syncNotice.collectAsState()
    val message = stringResource(
        if (notice == SyncNotice.SIGN_IN_AGAIN) Res.string.sync_sign_in_again else Res.string.sync_backup_failed
    )
    val action = stringResource(
        if (notice == SyncNotice.SIGN_IN_AGAIN) Res.string.auth_sign_in else Res.string.try_again_button
    )

    LaunchedEffect(notice) {
        val shown = notice ?: return@LaunchedEffect
        val result = hostState.showSnackbar(message, action, duration = SnackbarDuration.Long)
        mainViewModel.onSyncNoticeShown()
        if (result == SnackbarResult.ActionPerformed) {
            if (shown == SyncNotice.SIGN_IN_AGAIN) goToAuth() else mainViewModel.onRetryBackup()
        }
    }

    SnackbarHost(hostState) { data ->
        Snackbar(
            modifier = Modifier.padding(DEFAULT_PADDING.dp),
            containerColor = MaterialTheme.colorScheme.tertiary,
            shape = RoundedCornerShape(CARD_ROUND_CORNER.dp),
            action = {
                TextButton(onClick = { data.performAction() }) {
                    Text(
                        text = data.visuals.actionLabel.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        ) {
            Text(
                text = data.visuals.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
