package features.review.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cinetracker_kmp.composeapp.generated.resources.Res
import cinetracker_kmp.composeapp.generated.resources.review_dialog_body
import cinetracker_kmp.composeapp.generated.resources.review_dialog_confirm
import cinetracker_kmp.composeapp.generated.resources.review_dialog_skip
import cinetracker_kmp.composeapp.generated.resources.review_dialog_title
import common.util.UiConstants.SECTION_PADDING
import common.util.platform.AppHaptics
import common.util.platform.PlatformUtils
import org.jetbrains.compose.resources.stringResource

/**
 * Back and a tap outside count as [onDismiss]. The dialog fills the screen and handles the outside tap itself,
 * because a dialog sized to its card keeps its old height after a rotation.
 */
@Composable
fun ReviewPromptDialog(onAccept: () -> Unit, onDismiss: () -> Unit) {
    var hasPlayed by rememberSaveable { mutableStateOf(false) }
    val animate = remember { !hasPlayed && !PlatformUtils.isReduceMotionEnabled() }
    LaunchedEffect(Unit) { hasPlayed = true }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            modifier = Modifier.fillMaxSize().pointerInput(onDismiss) { detectTapGestures { onDismiss() } },
            contentAlignment = Alignment.Center
        ) {
            RateAppDialogContent(
                title = stringResource(Res.string.review_dialog_title),
                body = stringResource(Res.string.review_dialog_body),
                reviewLabel = stringResource(Res.string.review_dialog_confirm),
                notNowLabel = stringResource(Res.string.review_dialog_skip),
                animate = animate,
                onWriteReview = onAccept,
                onNotNow = onDismiss,
                modifier = Modifier.padding(SECTION_PADDING.dp).pointerInput(Unit) { detectTapGestures() },
                onClap = AppHaptics::light
            )
        }
    }
}
