package common.domain.models.util

import kotlinx.serialization.Serializable

/** What this device remembers about asking for a store review. */
@Serializable
data class ReviewPromptState(
    val addedTitles: Set<String> = emptySet(),
    val timesShown: Int = 0,
    val lastShownAt: Long = 0,
    val accepted: Boolean = false
)
