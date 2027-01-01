package features.review.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import common.ui.components.button.GenericButton
import common.ui.components.button.SimpleButton
import common.ui.theme.MainBarGreyColor
import common.ui.theme.PrimaryGreyColor
import common.ui.theme.PrimaryWhiteColor
import common.ui.theme.RoundCornerShapes
import common.util.UiConstants.DEFAULT_MARGIN
import common.util.UiConstants.DEFAULT_PADDING
import common.util.UiConstants.FORM_FIELD_HEIGHT
import common.util.UiConstants.LARGE_PADDING
import common.util.UiConstants.SECTION_PADDING
import common.util.UiConstants.SMALL_PADDING
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val DIALOG_MAX_WIDTH = 400
private const val DIALOG_WIDE_MAX_WIDTH = 600
private const val SCENE_HEIGHT = 184
private const val SCENE_COMPACT_HEIGHT = 120
private const val SCENE_WIDE_WIDTH = 240
private const val SHORT_WINDOW_HEIGHT = 500
private const val LANDSCAPE_WINDOW_HEIGHT = 480
private const val LANDSCAPE_WINDOW_WIDTH = 560
private const val LARGE_FONT_SCALE = 1.3f
private const val SCENE_MIN_HEIGHT_PER_FONT_SCALE = 400
private const val BORDER_ALPHA = 0.10f

/** [animate] false shows the final picture at once, with no flash and no [onClap]. */
@Composable
fun RateAppDialogContent(
    title: String,
    body: String,
    reviewLabel: String,
    notNowLabel: String,
    animate: Boolean,
    onWriteReview: () -> Unit,
    onNotNow: () -> Unit,
    modifier: Modifier = Modifier,
    onClap: () -> Unit = {}
) {
    val light = remember { Animatable(if (animate) 0f else 1f) }
    val angle = remember { Animatable(CLAPPER_REST_ANGLE) }
    val sweep = remember { Animatable(if (animate) 1f else 0f) }

    LaunchedEffect(Unit) {
        if (!animate) return@LaunchedEffect
        launch { sweep.animateTo(0f, tween(900, easing = FastOutSlowInEasing)) }
        light.animateTo(0.6f, tween(300))
        angle.animateTo(-28f, tween(160, easing = FastOutSlowInEasing))
        angle.animateTo(0f, tween(90, easing = FastOutLinearInEasing))
        onClap()
        launch {
            light.animateTo(1.5f, tween(70))
            light.animateTo(1f, tween(450))
        }
        delay(140)
        angle.animateTo(CLAPPER_REST_ANGLE, tween(360, easing = FastOutSlowInEasing))
    }

    val scene: @Composable (Modifier) -> Unit = { modifier ->
        RateAppScene({ light.value }, { angle.value }, { sweep.value }, modifier)
    }

    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val landscape = maxHeight < LANDSCAPE_WINDOW_HEIGHT.dp && maxWidth >= LANDSCAPE_WINDOW_WIDTH.dp
        val shortWindow = maxHeight < SHORT_WINDOW_HEIGHT.dp
        val fontScale = LocalDensity.current.fontScale
        val largeText = fontScale >= LARGE_FONT_SCALE
        val showScene = !largeText || maxHeight.value / fontScale >= SCENE_MIN_HEIGHT_PER_FONT_SCALE
        val sceneHeight = if (shortWindow || largeText) SCENE_COMPACT_HEIGHT else SCENE_HEIGHT
        val sidePadding = if (largeText) DEFAULT_MARGIN else SECTION_PADDING
        val card = Modifier
            .clip(RoundCornerShapes.large)
            .background(MainBarGreyColor)
            .border(1.dp, PrimaryWhiteColor.copy(alpha = BORDER_ALPHA), RoundCornerShapes.large)
            .semantics { paneTitle = title }

        if (landscape) {
            Row(modifier = Modifier.widthIn(max = DIALOG_WIDE_MAX_WIDTH.dp).then(card).height(IntrinsicSize.Min)) {
                if (showScene) scene(Modifier.width(SCENE_WIDE_WIDTH.dp).fillMaxHeight())
                Column(modifier = Modifier.weight(1f)) {
                    DialogText(title, body, sidePadding)
                    DialogActions(reviewLabel, notNowLabel, sidePadding, onWriteReview, onNotNow)
                }
            }
        } else {
            Column(modifier = Modifier.widthIn(max = DIALOG_MAX_WIDTH.dp).then(card)) {
                if (showScene) scene(Modifier.fillMaxWidth().height(sceneHeight.dp))
                DialogText(title, body, sidePadding)
                DialogActions(reviewLabel, notNowLabel, sidePadding, onWriteReview, onNotNow)
            }
        }
    }
}

/** Takes the space that is left and scrolls, so the two buttons always stay on screen. */
@Composable
private fun ColumnScope.DialogText(title: String, body: String, sidePadding: Int) {
    Column(
        modifier = Modifier
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = sidePadding.dp)
            .padding(top = DEFAULT_MARGIN.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
            color = PrimaryWhiteColor,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().semantics { heading() }
        )
        Spacer(modifier = Modifier.height(DEFAULT_PADDING.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = PrimaryGreyColor,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun DialogActions(
    reviewLabel: String,
    notNowLabel: String,
    sidePadding: Int,
    onWriteReview: () -> Unit,
    onNotNow: () -> Unit
) {
    val labelStyle = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center)
    val buttonModifier = Modifier.fillMaxWidth().heightIn(min = FORM_FIELD_HEIGHT.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = sidePadding.dp)
            .padding(top = SECTION_PADDING.dp, bottom = LARGE_PADDING.dp)
    ) {
        GenericButton(
            modifier = buttonModifier,
            buttonText = reviewLabel,
            textStyle = labelStyle,
            onClick = onWriteReview
        )
        Spacer(modifier = Modifier.height(SMALL_PADDING.dp))
        SimpleButton(
            modifier = buttonModifier,
            text = notNowLabel,
            textColor = PrimaryWhiteColor,
            textStyle = labelStyle,
            onClick = onNotNow
        )
    }
}
