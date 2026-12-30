package auth.service

import auth.model.CloudContentUpload
import auth.model.CloudListUpload
import auth.model.CloudRatingUpload
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.junit.Test

class LibrarySnapshotTest {

    private fun title(id: Int, listId: Int, createdAt: Long = 1L, name: String = "", position: Long = createdAt) =
        CloudContentUpload(id, "MOVIE", listId, createdAt, sortOrder = position, title = name)

    private fun withList(name: String, vararg titles: Int, id: Int = 3) = defaultLibrary().let { library ->
        library.copy(
            lists = library.lists + CloudListUpload(id, name, false),
            content = titles.map { title(it, id) }
        )
    }

    private fun LibrarySnapshot.names() = customListNames().values.toList()

    private val favorites = CloudListUpload(3, "Favorites", false)

    @Test
    fun `custom lists match by name whatever their id or case`() {
        val local = defaultLibrary().let {
            it.copy(lists = it.lists + CloudListUpload(7, "favorites", false), content = listOf(title(1, 7)))
        }
        val cloud = defaultLibrary().let {
            it.copy(lists = it.lists + favorites, content = listOf(title(2, 3)))
        }

        val merged = mergeLibraries(local, cloud)

        assertEquals(3, merged.lists.size)
        assertEquals(setOf(1 to 3, 2 to 3), merged.content.map { it.contentId to it.localListId }.toSet())
    }

    @Test
    fun `a custom list whose id is taken gets a new one`() {
        val local = defaultLibrary().let {
            it.copy(lists = it.lists + CloudListUpload(3, "Horror", false), content = listOf(title(1, 3)))
        }
        val cloud = defaultLibrary().let { it.copy(lists = it.lists + favorites) }

        val merged = mergeLibraries(local, cloud)

        val horror = merged.lists.single { it.listName == "Horror" }
        assertNotEquals(3, horror.localListId)
        assertEquals(horror.localListId, merged.content.single().localListId)
        assertEquals(merged.lists.size, merged.lists.map { it.localListId }.toSet().size)
    }

    @Test
    fun `a title in both keeps the earliest date and fills blank details`() {
        val local = defaultLibrary().copy(content = listOf(title(1, 1, createdAt = 5L, name = "Alien")))
        val cloud = defaultLibrary().copy(content = listOf(title(1, 1, createdAt = 2L)))

        val merged = mergeLibraries(local, cloud).content.single()

        assertEquals(2L, merged.createdAt)
        assertEquals("Alien", merged.title)
    }

    @Test
    fun `the rating on the phone wins`() {
        val local = defaultLibrary().copy(ratings = listOf(CloudRatingUpload(1, "MOVIE", 9f)))
        val cloud = defaultLibrary().copy(ratings = listOf(CloudRatingUpload(1, "MOVIE", 3f)))

        assertEquals(9f, mergeLibraries(local, cloud).ratings.single().rating)
    }

    @Test
    fun `merging twice changes nothing`() {
        val local = defaultLibrary().let {
            it.copy(lists = it.lists + CloudListUpload(3, "Horror", false), content = listOf(title(1, 3)))
        }
        val cloud = defaultLibrary().let { it.copy(lists = it.lists + favorites) }
        val merged = mergeLibraries(local, cloud)

        assertTrue(mergeLibraries(merged, merged).sameRowsAs(merged))
    }

    @Test
    fun `the fingerprint ignores order and cached details`() {
        val first = defaultLibrary().copy(content = listOf(title(1, 1), title(2, 1)))
        val second = defaultLibrary().copy(content = listOf(title(2, 1, createdAt = 9L, name = "x"), title(1, 1)))

        assertEquals(first.contentHash(), second.contentHash())
        assertNotEquals(first.contentHash(), defaultLibrary().copy(content = listOf(title(1, 1))).contentHash())
    }

    @Test
    fun `merging keeps the newest move of each title`() {
        val local = defaultLibrary().copy(content = listOf(title(1, 1, position = 100L), title(2, 1)))
        val cloud = defaultLibrary().copy(content = listOf(title(1, 1, position = 50L), title(2, 1, position = 70L)))

        val merged = mergeLibraries(local, cloud).content.associate { it.contentId to it.sortOrder }

        assertEquals(mapOf<Int, Long?>(1 to 100L, 2 to 70L), merged)
    }

    @Test
    fun `only a newer move is taken and reported as missing`() {
        val mine = defaultLibrary().copy(content = listOf(title(1, 1, position = 100L)))
        val older = defaultLibrary().copy(content = listOf(title(1, 1, position = 50L)))
        val unmoved = defaultLibrary().copy(content = listOf(title(1, 1)))

        assertEquals(mine, mine.withNewerOrderOf(older))
        assertEquals(mine, older.withNewerOrderOf(mine))
        assertEquals(mine, mine.withNewerOrderOf(unmoved))
        assertTrue(mine.hasMovesMissingFrom(unmoved))
        assertFalse(mine.hasMovesMissingFrom(mine))
        assertFalse(unmoved.hasMovesMissingFrom(mine))
    }

    @Test
    fun `a renamed list takes the new name on the out-of-date side`() {
        val synced = mapOf(3 to "horror")

        val (mine, theirs) = alignRenamedLists(withList("horror", 1), withList("scary", 1), synced)
        assertEquals(listOf("scary"), mine.names())
        assertEquals(listOf("scary"), theirs.names())

        val (renamed, stale) = alignRenamedLists(withList("scary", 1), withList("horror", 1), synced)
        assertEquals(listOf("scary"), renamed.names())
        assertEquals(listOf("scary"), stale.names())
    }

    @Test
    fun `the phone wins when both sides renamed a list`() {
        val (mine, theirs) = alignRenamedLists(withList("scary", 1), withList("spooky", 1), mapOf(3 to "horror"))

        assertEquals(1, mergeLibraries(mine, theirs).names().size)
        assertEquals(listOf("scary"), mergeLibraries(mine, theirs).names())
    }

    @Test
    fun `two different lists with one id keep their names`() {
        val (mine, theirs) = alignRenamedLists(withList("horror", 1), withList("comedy", 2), mapOf(3 to "horror"))

        assertEquals(setOf("horror", "comedy"), mergeLibraries(mine, theirs).names().toSet())
    }

    @Test
    fun `the fingerprint ignores positions`() {
        val moved = defaultLibrary().copy(content = listOf(title(1, 1, position = 100L)))
        val unmoved = defaultLibrary().copy(content = listOf(title(1, 1)))

        assertEquals(unmoved.contentHash(), moved.contentHash())
    }

    @Test
    fun `a library saved before positions existed can still be read`() {
        val library = defaultLibrary().copy(content = listOf(title(1, 1, createdAt = 4L, name = "Alien")))
        val old = library.encode().replace(Regex(",\"sort_order\":\\d+"), "")

        val row = decodeLibrary(old).toRows().content.single()

        assertFalse("sort_order" in old)
        assertEquals(4L, row.sortOrder)
    }

    @Test
    fun `a saved library reads back as it was`() {
        val library = defaultLibrary().copy(
            content = listOf(title(1, 1)),
            ratings = listOf(CloudRatingUpload(1, "MOVIE", 7.5f))
        )

        assertEquals(library, decodeLibrary(library.encode()))
    }
}
