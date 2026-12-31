package database.migration

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import database.AppDatabase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Migration8To9Test {

    companion object {
        private const val TEST_DB = "migration-test"
    }

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java
    )

    @Test
    fun migrate8To9_removesDuplicatesAndKeepsNewestRow() {
        helper.createDatabase(TEST_DB, 8).apply {
            execSQL("INSERT INTO list_entity (listId, listName, isDefault) VALUES (1, 'watchlist', 1)")
            execSQL("INSERT INTO list_entity (listId, listName, isDefault) VALUES (2, 'watched', 1)")
            // pk, contentId, mediaType, listId: rows 1 and 2 are the duplicate
            listOf("1, 100, 'MOVIE', 1", "2, 100, 'MOVIE', 1", "3, 100, 'SHOW', 1", "4, 100, 'MOVIE', 2")
                .forEach { row ->
                    execSQL(
                        "INSERT INTO content_entity " +
                            "(contentEntityDbId, contentId, mediaType, listId, createdAt, title, voteAverage) " +
                            "VALUES ($row, 0, '', 0)"
                    )
                }
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 9, true, MIGRATION_8_9)

        val cursor = db.query("SELECT contentEntityDbId FROM content_entity ORDER BY contentEntityDbId")
        val keys = buildList { while (cursor.moveToNext()) add(cursor.getInt(0)) }
        assertEquals(listOf(2, 3, 4), keys)
        cursor.close()
        db.close()
    }
}
