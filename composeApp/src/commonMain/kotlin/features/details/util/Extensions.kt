package features.details.util

import androidx.compose.runtime.Composable
import cinetracker_kmp.composeapp.generated.resources.Res
import cinetracker_kmp.composeapp.generated.resources.runtime_hours
import cinetracker_kmp.composeapp.generated.resources.runtime_hours_minutes
import cinetracker_kmp.composeapp.generated.resources.runtime_minutes
import common.util.platform.StringFormat.toFormattedCurrency
import org.jetbrains.compose.resources.stringResource

@Composable
fun Int.formatRuntime(): String {
    val hours = this / 60
    val minutes = this % 60

    return when {
        hours == 0 -> stringResource(Res.string.runtime_minutes, minutes)
        minutes == 0 -> stringResource(Res.string.runtime_hours, hours)
        else -> stringResource(Res.string.runtime_hours_minutes, hours, minutes)
    }
}

/**
 * Function to convert header position into a value between 0.0 and 1.0.
 * Used to define the background image alpha based on the header position.
 */
fun Float.mapValueToRange(initialHeaderPosY: Float): Float {
    val maxValue = 0f
    val mappedValue = (this - initialHeaderPosY) / (maxValue - initialHeaderPosY)
    return (1.0f - mappedValue).coerceIn(0f, 1f)
}

fun Long?.isValidValue(): Boolean = this != null && this > 0

fun Long.toFormattedCurrency(): String = this.toFormattedCurrency()
