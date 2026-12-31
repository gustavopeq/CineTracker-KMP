package features.watchlist.ui.reorder

import features.watchlist.domain.WatchlistInteractor
import features.watchlist.ui.components.WatchlistTabItem
import features.watchlist.util.fakeGenericContent
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReorderViewModelTest {

    private val interactor: WatchlistInteractor = mockk()
    private val testDispatcher = StandardTestDispatcher()
    private val first = fakeGenericContent(id = 1)
    private val second = fakeGenericContent(id = 2)
    private val custom = WatchlistTabItem.CustomTab(tabName = "HORROR", listId = 3)
    private val lists = MutableStateFlow(listOf(WatchlistTabItem.WatchlistTab, custom))

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        every { interactor.getListContentWithRatings(3) } returns flowOf(listOf(first, second))
        every { interactor.getAllLists() } returns lists
        coEvery { interactor.reorderList(any(), any()) } returns Unit
        coEvery { interactor.deleteList(any()) } returns Unit
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `shows the list and saves a new order at once`() = runTest(testDispatcher) {
        val viewModel = ReorderViewModel(3, interactor)
        advanceUntilIdle()
        assertEquals(listOf(first, second), viewModel.items.value)

        viewModel.save(listOf(second, first))
        assertEquals(listOf(second, first), viewModel.items.value)
        advanceUntilIdle()

        coVerify { interactor.reorderList(3, listOf(second, first)) }
    }

    @Test
    fun `tells an empty list from one still loading`() = runTest(testDispatcher) {
        every { interactor.getListContentWithRatings(3) } returns flowOf(emptyList())
        val viewModel = ReorderViewModel(3, interactor)
        assertNull(viewModel.items.value)

        advanceUntilIdle()
        assertEquals(emptyList(), viewModel.items.value)
    }

    @Test
    fun `shows the edited list and follows a rename`() = runTest(testDispatcher) {
        val viewModel = ReorderViewModel(3, interactor)
        advanceUntilIdle()
        assertEquals(custom, viewModel.list.value)

        val renamed = custom.copy(tabName = "SLASHERS")
        lists.value = listOf(WatchlistTabItem.WatchlistTab, renamed)
        advanceUntilIdle()

        assertEquals(renamed, viewModel.list.value)
        assertFalse(viewModel.isDeleted.value)
    }

    @Test
    fun `keeps showing the titles while the list is being deleted`() = runTest(testDispatcher) {
        val content = MutableStateFlow(listOf(first, second))
        every { interactor.getListContentWithRatings(3) } returns content
        val viewModel = ReorderViewModel(3, interactor)
        advanceUntilIdle()

        viewModel.delete()
        content.value = emptyList()
        advanceUntilIdle()

        assertEquals(listOf(first, second), viewModel.items.value)
    }

    @Test
    fun `delete removes the list and reports it gone once it is`() = runTest(testDispatcher) {
        val viewModel = ReorderViewModel(3, interactor)
        advanceUntilIdle()

        viewModel.delete()
        advanceUntilIdle()
        coVerify { interactor.deleteList(3) }
        lists.value = listOf(WatchlistTabItem.WatchlistTab)
        advanceUntilIdle()

        assertTrue(viewModel.isDeleted.value)
        assertEquals(custom, viewModel.list.value)
    }
}
