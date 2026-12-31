package database.dao

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import database.AppDatabase
import database.model.ContentEntity
import database.model.ListEntity
import database.model.PersonalRatingEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LibraryDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var dao: LibraryDao

    private val saved = LibraryRows(
        lists = listOf(ListEntity(listId = 1, listName = "watchlist", isDefault = true)),
        content = listOf(ContentEntity(contentId = 10, mediaType = "MOVIE", listId = 1, createdAt = 1L)),
        ratings = listOf(PersonalRatingEntity(contentId = 10, mediaType = "MOVIE", rating = 8f))
    )

    @Before
    fun setUp() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        dao = database.libraryDao()
        dao.replace(saved)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun replace_swapsEverything() = runBlocking {
        val next =
            LibraryRows(
                listOf(ListEntity(listId = 2, listName = "watched", isDefault = true)),
                emptyList(),
                emptyList()
            )

        dao.replace(next)

        assertEquals(next, dao.read())
    }

    @Test
    fun replace_keepsTheOldLibraryWhenAnInsertFails() = runBlocking {
        val before = dao.read()
        // No list 99: the foreign key fails after the tables were already emptied.
        val broken = saved.copy(content = listOf(ContentEntity(contentId = 11, mediaType = "MOVIE", listId = 99)))

        val result = runCatching { dao.replace(broken) }

        assertTrue(result.isFailure)
        assertEquals(before, dao.read())
    }

    @Test
    fun update_writesWhatTheTransformReturns() = runBlocking {
        dao.update { it.copy(ratings = emptyList()) }

        assertTrue(dao.ratings().isEmpty())
        assertEquals(1, dao.content().size)
    }

    @Test
    fun update_leavesTheRowsUntouchedForTheSameInstance() = runBlocking {
        val before = dao.read()
        lateinit var seen: LibraryRows

        val result = dao.update { it.also { rows -> seen = rows } }

        assertSame(seen, result)
        assertEquals(before, dao.read())
    }

    @Test
    fun update_rollsBackWhenTheTransformThrows() = runBlocking {
        val before = dao.read()

        val result = runCatching { dao.update { error("could not save the lists aside") } }

        assertTrue(result.isFailure)
        assertEquals(before, dao.read())
    }
}
