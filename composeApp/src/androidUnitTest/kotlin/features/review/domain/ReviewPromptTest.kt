package features.review.domain

import common.domain.models.util.MediaType
import common.util.inMemorySettings
import database.repository.SettingsRepositoryImpl
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Test

class ReviewPromptTest {

    private val storage = inMemorySettings()
    private var time = 1_000_000L
    private var reviewPrompt = createPrompt()

    @Test
    fun `due after the fifth different title`() = runTest {
        add(1, 2, 3, 4)
        assertFalse(reviewPrompt.isDue.value)

        add(5)

        assertTrue(reviewPrompt.isDue.value)
    }

    @Test
    fun `the same title counts once`() = runTest {
        add(1, 1, 1, 1, 1)

        assertFalse(reviewPrompt.isDue.value)
        assertEquals(1, savedState().addedTitles.size)
    }

    @Test
    fun `a movie and a show with the same id count as two titles`() = runTest {
        reviewPrompt.onTitleAdded(1, MediaType.MOVIE)
        reviewPrompt.onTitleAdded(1, MediaType.SHOW)

        assertEquals(2, savedState().addedTitles.size)
    }

    @Test
    fun `the dialog is claimed once and the showing is recorded`() = runTest {
        add(1, 2, 3, 4, 5)

        assertTrue(reviewPrompt.claim())
        assertFalse(reviewPrompt.claim())

        assertFalse(reviewPrompt.isDue.value)
        assertEquals(1, savedState().timesShown)
        assertEquals(time, savedState().lastShownAt)
    }

    @Test
    fun `nothing can be claimed before it is due`() = runTest {
        add(1, 2, 3, 4)

        assertFalse(reviewPrompt.claim())

        assertEquals(0, savedState().timesShown)
    }

    @Test
    fun `quiet for 90 days after a showing`() = runTest {
        showOnce()

        time += QUIET_PERIOD - 1
        add(6)
        assertFalse(reviewPrompt.isDue.value)

        time += 1
        add(7)

        assertTrue(reviewPrompt.isDue.value)
    }

    @Test
    fun `the end of the quiet period alone does not make it due`() = runTest {
        showOnce()

        time += QUIET_PERIOD

        assertFalse(reviewPrompt.isDue.value)
        assertFalse(reviewPrompt.claim())
    }

    @Test
    fun `never due after three showings`() = runTest {
        showOnce()
        repeat(2) { index ->
            time += QUIET_PERIOD
            add(6 + index)
            assertTrue(reviewPrompt.claim())
        }

        time += QUIET_PERIOD
        add(10)

        assertFalse(reviewPrompt.isDue.value)
    }

    @Test
    fun `never due after accepting`() = runTest {
        showOnce()

        reviewPrompt.onAccepted()
        time += QUIET_PERIOD
        add(6)

        assertFalse(reviewPrompt.isDue.value)
    }

    @Test
    fun `the quiet period and acceptance survive a restart`() = runTest {
        showOnce()
        reviewPrompt = createPrompt()
        add(6)
        assertFalse(reviewPrompt.isDue.value)

        time += QUIET_PERIOD
        add(7)
        assertTrue(reviewPrompt.claim())
        reviewPrompt.onAccepted()
        reviewPrompt = createPrompt()
        time += QUIET_PERIOD
        add(8)

        assertFalse(reviewPrompt.isDue.value)
        assertEquals(2, savedState().timesShown)
    }

    @Test
    fun `a dialog never shown waits for the next new title after a restart`() = runTest {
        add(1, 2, 3, 4, 5)
        reviewPrompt = createPrompt()
        assertFalse(reviewPrompt.isDue.value)

        add(6)

        assertTrue(reviewPrompt.claim())
    }

    @Test
    fun `never due without a store page but titles are still counted`() = runTest {
        reviewPrompt = createPrompt(showsDialog = false)

        add(1, 2, 3, 4, 5, 6)

        assertFalse(reviewPrompt.isDue.value)
        assertEquals(5, savedState().addedTitles.size)
    }

    @Test
    fun `stays quiet when the clock moves back`() = runTest {
        showOnce()

        time -= QUIET_PERIOD
        add(6)

        assertFalse(reviewPrompt.isDue.value)
    }

    private fun createPrompt(showsDialog: Boolean = true) =
        ReviewPrompt(SettingsRepositoryImpl(storage), showsDialog) { time }

    private fun savedState() = SettingsRepositoryImpl(storage).getReviewPromptState()

    private suspend fun add(vararg contentIds: Int) {
        contentIds.forEach { reviewPrompt.onTitleAdded(it, MediaType.MOVIE) }
    }

    private suspend fun showOnce() {
        add(1, 2, 3, 4, 5)
        assertTrue(reviewPrompt.claim())
    }

    private companion object {
        const val QUIET_PERIOD = 90L * 24 * 60 * 60 * 1000
    }
}
