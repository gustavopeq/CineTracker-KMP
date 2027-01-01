package features.review.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import common.util.platform.PlatformUtils
import features.review.domain.ReviewPrompt
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * Shows a waiting review dialog as soon as the screen it sits on is free.
 * [isScreenFree] is false while anything else is open over the screen.
 */
@Composable
fun ReviewPromptHost(isScreenFree: Boolean) {
    val reviewPrompt: ReviewPrompt = koinInject()
    val isDue by reviewPrompt.isDue.collectAsState()
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    var isVisible by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val canShow = isDue && isScreenFree && lifecycleState == Lifecycle.State.RESUMED

    LaunchedEffect(canShow) {
        if (canShow && reviewPrompt.claim()) isVisible = true
    }

    if (isVisible) {
        ReviewPromptDialog(
            onAccept = {
                isVisible = false
                scope.launch {
                    reviewPrompt.onAccepted()
                    PlatformUtils.openStoreReview()
                }
            },
            onDismiss = { isVisible = false }
        )
    }
}
