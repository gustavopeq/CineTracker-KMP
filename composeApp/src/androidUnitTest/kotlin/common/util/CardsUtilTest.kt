package common.util

import androidx.compose.ui.unit.Density
import common.util.UiConstants.BROWSE_MIN_CARD_WIDTH
import common.util.UiConstants.SEARCH_CARDS_WIDTH
import kotlin.test.Test
import kotlin.test.assertEquals

/** Column counts decide between the poster grid and the one-per-row list. */
class CardsUtilTest {

    private fun columns(screenWidthPx: Int, density: Float, minCardPx: Int, spacingDp: Int): Int {
        val spacingPx = (spacingDp * density).toInt()
        return calculateCardsPerRow(screenWidthPx, minCardPx, spacingPx, Density(density)).first
    }

    @Test
    fun `browse fits one column on a 720px phone, so it uses the list`() {
        assertEquals(1, columns(720, 2f, BROWSE_MIN_CARD_WIDTH, 16))
    }

    @Test
    fun `browse keeps its grid column counts on wider phones`() {
        assertEquals(2, columns(1080, 2.625f, BROWSE_MIN_CARD_WIDTH, 16))
        assertEquals(3, columns(1440, 3.5f, BROWSE_MIN_CARD_WIDTH, 16))
    }

    @Test
    fun `search only needs the list on screens narrower than two posters`() {
        assertEquals(2, columns(720, 2f, SEARCH_CARDS_WIDTH, 8))
        assertEquals(1, columns(640, 2f, SEARCH_CARDS_WIDTH, 8))
    }
}
