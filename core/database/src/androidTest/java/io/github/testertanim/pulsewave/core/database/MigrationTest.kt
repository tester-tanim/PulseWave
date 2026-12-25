package io.github.testertanim.pulsewave.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        PulseWaveDatabase::class.java,
    )

    @Test
    fun version2KeepsTheSongsAndAddsPlayHistory() {
        helper.createDatabase(NAME, 1).use {
            it.execSQL(
                """
                INSERT INTO song (id, source, sourceId, stamp, title, durationMs, uri, dateAdded,
                    available, folder, fileName, sizeBytes)
                VALUES ('local:1', 'local', '1', 'v1', 'Kept', 1000, 'content://1', 5, 1,
                    '/music', 'kept.mp3', 100)
                """,
            )
        }

        // Also checks that the tables are exactly what version 2 declares.
        helper.runMigrationsAndValidate(NAME, 2, true).use { database ->
            database.query("SELECT title FROM song").use {
                it.moveToFirst()
                assertEquals("Kept", it.getString(0))
            }
            database.execSQL("INSERT INTO play_history VALUES ('local:1', 10, 500)")
            database.query("SELECT COUNT(*) FROM play_history").use {
                it.moveToFirst()
                assertEquals(1, it.getInt(0))
            }
        }
    }

    @Test
    fun version3KeepsTheHistoryAndAddsTheLists() {
        helper.createDatabase(NAME, 2).use {
            it.execSQL("INSERT INTO play_history VALUES ('local:1', 10, 500)")
        }

        helper.runMigrationsAndValidate(NAME, 3, true).use { database ->
            database.query("SELECT COUNT(*) FROM play_history").use {
                it.moveToFirst()
                assertEquals(1, it.getInt(0))
            }
            database.execSQL("INSERT INTO playlist (name, createdAt) VALUES ('Mine', 1)")
            database.execSQL("INSERT INTO playlist_song VALUES (1, 'local:1', 0)")
            database.execSQL("INSERT INTO favourite VALUES ('local:1', 1)")
            database.execSQL("INSERT INTO queue_item VALUES (0, 'local:1', 1, 250, NULL)")
            database.execSQL("INSERT INTO queue_modes VALUES (0, 1, 'All')")
        }
    }

    @Test
    fun version4KeepsThePlaylistsAndAddsLyrics() {
        helper.createDatabase(NAME, 3).use {
            it.execSQL("INSERT INTO playlist (name, createdAt) VALUES ('Mine', 1)")
        }

        helper.runMigrationsAndValidate(NAME, 4, true).use { database ->
            database.query("SELECT name FROM playlist").use {
                it.moveToFirst()
                assertEquals("Mine", it.getString(0))
            }
            database.execSQL("INSERT INTO lyrics VALUES ('local:1', '[00:01.00]x', NULL, 250, 'lrclib')")
            database.execSQL("INSERT INTO scrobble VALUES (1, 'Title', 'Artist', NULL, 60000)")
        }
    }

    private companion object {
        const val NAME = "migration-test.db"
    }
}
