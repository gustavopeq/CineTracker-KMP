package features.review.domain

import common.domain.models.util.MediaType
import common.domain.models.util.ReviewPromptState
import database.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * When to ask for a store review: after the fifth different title added on this device, then after a quiet
 * period, a few times at most and never again once accepted.
 */
class ReviewPrompt(
    private val settings: SettingsRepository,
    private val showsDialog: Boolean,
    private val now: () -> Long
) {
    private val lock = Mutex()
    private val _isDue = MutableStateFlow(false)

    /** A dialog is waiting for a free screen. Kept in memory only. */
    val isDue: StateFlow<Boolean> = _isDue.asStateFlow()

    suspend fun onTitleAdded(contentId: Int, mediaType: MediaType) = lock.withLock {
        val saved = settings.getReviewPromptState()
        val key = "${mediaType.name}:$contentId"
        if (key in saved.addedTitles) return@withLock

        val state = if (saved.addedTitles.size < TITLES_BEFORE_ASKING) {
            saved.copy(addedTitles = saved.addedTitles + key).also(settings::setReviewPromptState)
        } else {
            saved
        }
        if (canAsk(state)) _isDue.value = true
    }

    /** True for the one caller that must show the dialog now. The showing is recorded at once. */
    suspend fun claim(): Boolean = lock.withLock {
        val state = settings.getReviewPromptState()
        val claimed = _isDue.value && canAsk(state)
        _isDue.value = false
        if (claimed) {
            settings.setReviewPromptState(state.copy(timesShown = state.timesShown + 1, lastShownAt = now()))
        }
        claimed
    }

    suspend fun onAccepted() = lock.withLock {
        settings.setReviewPromptState(settings.getReviewPromptState().copy(accepted = true))
    }

    private fun canAsk(state: ReviewPromptState): Boolean = showsDialog &&
        !state.accepted &&
        state.addedTitles.size >= TITLES_BEFORE_ASKING &&
        state.timesShown < MAX_TIMES_SHOWN &&
        (state.timesShown == 0 || now() - state.lastShownAt >= QUIET_PERIOD_MS)

    companion object {
        private const val TITLES_BEFORE_ASKING = 5
        private const val MAX_TIMES_SHOWN = 3
        private const val QUIET_PERIOD_MS = 90L * 24 * 60 * 60 * 1000
    }
}
