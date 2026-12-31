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
class Migration9To10Test {

    companion object {
        private const val TEST_DB = "migration-test"
    }

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java
    )

    @Test
    fun migrate9To10_startsTheOrderFromTheDateAdded() {
        helper.createDatabase(TEST_DB, 9).apply {
            execSQL("INSERT INTO list_entity (listId, listName, isDefault) VALUES (1, 'watchlist', 1)")
            // pk, contentId, createdAt
            listOf("1, 100, 1700000000000", "2, 200, 0").forEach { row ->
                val (pk, contentId, createdAt) = row.split(", ")
                execSQL(
                    "INSERT INTO content_entity " +
                        "(contentEntityDbId, contentId, mediaType, listId, createdAt, title, voteAverage) " +
                        "VALUES ($pk, $contentId, 'MOVIE', 1, $createdAt, '', 0)"
                )
            }
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 10, true, MIGRATION_9_10)

        val cursor = db.query("SELECT sortOrder FROM content_entity ORDER BY contentEntityDbId")
        val positions = buildList { while (cursor.moveToNext()) add(cursor.getLong(0)) }
        assertEquals(listOf(1_700_000_000_000L, 0L), positions)
        cursor.close()
        db.close()
    }
}
