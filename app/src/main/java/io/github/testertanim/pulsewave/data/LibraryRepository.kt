package io.github.testertanim.pulsewave.data

import io.github.testertanim.pulsewave.core.model.MusicSource
import io.github.testertanim.pulsewave.core.model.Song
import java.text.Collator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The only way screens get at songs. */
class LibraryRepository(private val source: MusicSource) {

    /** All songs, ordered by title the way the device's language orders text. */
    suspend fun songs(): List<Song> {
        val songs = source.songs()
        return withContext(Dispatchers.Default) {
            val collator = Collator.getInstance()
            songs.sortedWith { a, b -> collator.compare(a.title, b.title) }
        }
    }
}
