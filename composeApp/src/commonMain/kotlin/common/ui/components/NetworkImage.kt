package common.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter

/**
 * [alpha] is read while drawing, so that a value that follows the scroll does not recompose the image.
 */
@Composable
fun NetworkImage(
    modifier: Modifier = Modifier,
    imageUrl: String,
    widthDp: Dp = Dp.Unspecified,
    heightDp: Dp = Dp.Unspecified,
    contentScale: ContentScale = ContentScale.Crop,
    alpha: (() -> Float)? = null
) {
    val sizedModifier = modifier.size(widthDp, heightDp)
    var isLoading by remember { mutableStateOf(false) }

    Box {
        AsyncImage(
            modifier = if (alpha != null) sizedModifier.graphicsLayer { this.alpha = alpha() } else sizedModifier,
            model = imageUrl,
            contentDescription = null,
            contentScale = contentScale,
            onState = { isLoading = it is AsyncImagePainter.State.Loading }
        )
        if (isLoading) {
            ComponentPlaceholder(modifier = sizedModifier)
        }
    }
}
