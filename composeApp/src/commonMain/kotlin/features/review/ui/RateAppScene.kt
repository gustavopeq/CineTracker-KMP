package features.review.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import common.ui.theme.MainBarGreyColor
import common.ui.theme.PrimaryBlackColor
import common.ui.theme.PrimaryYellowColor
import kotlin.math.abs

/** Clapper angle in the app logo, in degrees. 0 is closed. */
internal const val CLAPPER_REST_ANGLE = -18f

private val LogoHighlightColor = Color(0xFFFBC412)
private val LogoTealColor = Color(0xFF12323A)
private val BeamColor = Color(0xFFFFE9C4)
private val ClapperEdgeColor = Color(0xFFB0640A)

private const val SCENE_DESIGN_HEIGHT = 184f
private const val SCENE_DESIGN_WIDTH = 300f
private const val CLAPPER_WIDTH = 106f
private const val LOGO_BODY_WIDTH = 599f
private const val SEAT_WIDTH = 46f
private const val SEAT_GAP = 6f

private val dust = listOf(
    Triple(0.34f, 0.20f, 1.2f), Triple(0.41f, 0.09f, 0.8f), Triple(0.58f, 0.13f, 1.1f),
    Triple(0.66f, 0.30f, 0.9f), Triple(0.28f, 0.42f, 0.8f), Triple(0.73f, 0.50f, 1.3f),
    Triple(0.24f, 0.61f, 1.0f), Triple(0.62f, 0.05f, 0.7f), Triple(0.78f, 0.17f, 0.8f),
    Triple(0.20f, 0.24f, 0.9f), Triple(0.70f, 0.66f, 0.8f), Triple(0.31f, 0.70f, 1.1f)
)

/**
 * The clapper from the app logo on a lit stage, seen from the cinema seats. Decorative only.
 *
 * @param light brightness of the lamps: 0 is off, 1 is the resting state, up to 1.5 for the flash
 * @param clapperAngle angle of the top stick in degrees, 0 is closed
 * @param beamSweep how far the side beams still are from their final place: 1 is the start, 0 is the end
 */
@Composable
internal fun RateAppScene(light: () -> Float, clapperAngle: () -> Float, beamSweep: () -> Float, modifier: Modifier) {
    Canvas(modifier = modifier.clipToBounds()) {
        val unit = minOf(size.height / SCENE_DESIGN_HEIGHT, size.width / SCENE_DESIGN_WIDTH)
        val centerX = size.width / 2f
        val lift = (size.height / unit - SCENE_DESIGN_HEIGHT).coerceAtLeast(0f) * 0.3f
        val floorY = size.height - (40f + lift) * unit
        val glow = light()

        drawRect(PrimaryBlackColor)
        drawRect(
            brush = Brush.radialGradient(
                0f to Color.Transparent,
                0.55f to LogoTealColor,
                1f to PrimaryBlackColor,
                center = Offset(centerX, size.height * 0.5f),
                radius = 250f * unit
            ),
            alpha = (0.4f + 0.6f * glow).coerceIn(0f, 1f)
        )
        drawBeams(centerX, floorY, unit, glow, beamSweep())
        drawGlow(PrimaryYellowColor, Offset(centerX, floorY - 62f * unit), 130f * unit, 0.40f * glow)
        drawFloorLight(Offset(centerX, floorY), unit, glow)
        dust.forEach { (x, y, radius) ->
            drawCircle(
                color = LogoHighlightColor.copy(alpha = (0.55f * glow).coerceIn(0f, 1f)),
                radius = radius.dp.toPx(),
                center = Offset(size.width * x, size.height * y)
            )
        }
        drawClapper(centerX, floorY, CLAPPER_WIDTH * unit / LOGO_BODY_WIDTH, clapperAngle())
        drawSeats(centerX, floorY + 10f * unit, unit, glow)
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, MainBarGreyColor),
                startY = size.height - 20f * unit,
                endY = size.height
            )
        )
    }
}

private fun DrawScope.drawGlow(color: Color, center: Offset, radius: Float, alpha: Float) = drawCircle(
    brush = Brush.radialGradient(
        colors = listOf(color.copy(alpha = alpha.coerceIn(0f, 1f)), color.copy(alpha = 0f)),
        center = center,
        radius = radius
    ),
    radius = radius,
    center = center
)

private fun DrawScope.drawFloorLight(center: Offset, unit: Float, glow: Float) =
    scale(scaleX = 1f, scaleY = 0.16f, pivot = center) {
        drawGlow(PrimaryYellowColor, center, 140f * unit, 0.85f * glow)
    }

private fun DrawScope.drawBeams(centerX: Float, floorY: Float, unit: Float, glow: Float, sweep: Float) {
    drawBeam(
        source = Offset(centerX, -24f * unit),
        angle = 90f,
        spread = 31f,
        length = floorY + 71f * unit,
        alpha = 0.55f * glow
    )
    listOf(-1f, 1f).forEach { side ->
        drawBeam(
            source = Offset(centerX + side * 128f * unit, floorY + 40f * unit),
            angle = 270f - side * (34f - 22f * sweep),
            spread = 11f,
            length = 250f * unit,
            alpha = 0.80f * glow
        )
    }
}

/**
 * A light cone with soft sides that fades out with distance.
 *
 * @param angle direction in degrees: 90 points down, 270 points up
 * @param spread degrees from the middle of the cone to its side
 */
private fun DrawScope.drawBeam(source: Offset, angle: Float, spread: Float, length: Float, alpha: Float) {
    val half = spread / 360f
    val area = Rect(source, length)
    drawContext.canvas.saveLayer(area, Paint())
    rotate(degrees = angle - 180f, pivot = source) {
        drawRect(
            brush = Brush.sweepGradient(
                0.5f - half to BeamColor.copy(alpha = 0f),
                0.5f - half * 0.45f to BeamColor.copy(alpha = 0.6f),
                0.5f to BeamColor,
                0.5f + half * 0.45f to BeamColor.copy(alpha = 0.6f),
                0.5f + half to BeamColor.copy(alpha = 0f),
                center = source
            ),
            topLeft = area.topLeft,
            size = area.size
        )
    }
    drawRect(
        brush = Brush.radialGradient(
            0f to PrimaryBlackColor.copy(alpha = alpha.coerceIn(0f, 1f)),
            0.5f to PrimaryBlackColor.copy(alpha = (alpha * 0.35f).coerceIn(0f, 1f)),
            1f to Color.Transparent,
            center = source,
            radius = length * 0.96f
        ),
        topLeft = area.topLeft,
        size = area.size,
        blendMode = BlendMode.DstIn
    )
    drawContext.canvas.restore()
}

/** Drawn in the coordinates of the 1024 px logo, so it stays the same mark. */
private fun DrawScope.drawClapper(centerX: Float, floorY: Float, logoScale: Float, angle: Float) {
    translate(left = centerX - 506f * logoScale, top = floorY - 852f * logoScale) {
        scale(scale = logoScale, pivot = Offset.Zero) {
            val fill = Brush.linearGradient(
                colors = listOf(LogoHighlightColor, PrimaryYellowColor),
                start = Offset(207f, 250f),
                end = Offset(806f, 852f)
            )
            val edge = SolidColor(ClapperEdgeColor)
            translate(left = 16f, top = 12f) { drawClapperShapes(edge, angle) }
            drawClapperShapes(fill, angle)
            drawPath(windowPath, LogoTealColor)
            drawPath(playPath, fill)
        }
    }
}

private fun DrawScope.drawClapperShapes(brush: Brush, angle: Float) {
    drawPath(bodyPath, brush)
    teethPaths.forEach { drawPath(it, brush) }
    rotate(degrees = angle, pivot = Offset(222f, 380f)) {
        stickPaths.forEach { drawPath(it, brush) }
    }
}

private val bodyPath = Path().apply {
    moveTo(207f, 486f)
    lineTo(806f, 486f)
    lineTo(806f, 796f)
    quadraticTo(806f, 852f, 750f, 852f)
    lineTo(263f, 852f)
    quadraticTo(207f, 852f, 207f, 796f)
    close()
}

private val teethPaths = List(4) { index ->
    val x = index * 111.5f
    polygon(310f + x to 398f, 366f + x to 398f, 312f + x to 487f, 256f + x to 487f)
} + Path().apply {
    moveTo(757f, 398f)
    lineTo(782f, 398f)
    quadraticTo(806f, 398f, 806f, 422f)
    lineTo(806f, 487f)
    lineTo(701f, 487f)
    close()
}

private val stickPaths = listOf(
    Path().apply {
        moveTo(243f, 292f)
        lineTo(262f, 292f)
        lineTo(314f, 384f)
        lineTo(243f, 384f)
        quadraticTo(207f, 384f, 207f, 348f)
        lineTo(207f, 328f)
        quadraticTo(207f, 292f, 243f, 292f)
        close()
    }
) + List(3) { index ->
    val x = index * 108f
    polygon(316f + x to 292f, 368f + x to 292f, 420f + x to 384f, 368f + x to 384f)
} + Path().apply {
    moveTo(640f, 292f)
    lineTo(770f, 292f)
    quadraticTo(806f, 292f, 806f, 328f)
    lineTo(806f, 348f)
    quadraticTo(806f, 384f, 770f, 384f)
    lineTo(692f, 384f)
    close()
}

private val windowPath = Path().apply {
    moveTo(395f, 628f)
    quadraticTo(395f, 600f, 424f, 590f)
    lineTo(588f, 533f)
    quadraticTo(624f, 522f, 624f, 562f)
    lineTo(624f, 706f)
    quadraticTo(624f, 738f, 596f, 748f)
    lineTo(424f, 808f)
    quadraticTo(395f, 816f, 395f, 782f)
    close()
}

private val playPath = polygon(479f to 612f, 565f to 661f, 479f to 733f)

private fun polygon(vararg points: Pair<Float, Float>) = Path().apply {
    points.forEachIndexed { index, (x, y) -> if (index == 0) moveTo(x, y) else lineTo(x, y) }
    close()
}

private fun DrawScope.drawSeats(centerX: Float, top: Float, unit: Float, glow: Float) {
    val step = (SEAT_WIDTH + SEAT_GAP) * unit
    val seatsPerSide = (size.width / 2f / step).toInt() + 1
    val seatSize = Size(SEAT_WIDTH * unit, size.height - top + 20f * unit)
    val corner = CornerRadius(14f * unit)
    (-seatsPerSide..seatsPerSide).forEach { index ->
        val topLeft = Offset(centerX + index * step - seatSize.width / 2f, top)
        val edge = (0.75f - 0.17f * abs(index)).coerceAtLeast(0.08f) * glow
        drawRoundRect(
            color = PrimaryYellowColor.copy(alpha = edge.coerceIn(0f, 1f)),
            topLeft = topLeft,
            size = seatSize,
            cornerRadius = corner
        )
        drawRoundRect(
            color = PrimaryBlackColor,
            topLeft = topLeft + Offset(0f, 1.25f * unit),
            size = seatSize,
            cornerRadius = corner
        )
    }
}
