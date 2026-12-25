package io.github.testertanim.pulsewave.data

import android.util.Log
import io.github.testertanim.pulsewave.core.database.LibraryDao
import io.github.testertanim.pulsewave.core.database.LyricsDao
import io.github.testertanim.pulsewave.core.database.LyricsEntity
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.lyrics.LrcLib
import io.github.testertanim.pulsewave.lyrics.Lyrics
import io.github.testertanim.pulsewave.lyrics.LyricsFinder
import io.github.testertanim.pulsewave.lyrics.OnlineFailure
import io.github.testertanim.pulsewave.lyrics.OnlineLyrics
import io.github.testertanim.pulsewave.lyrics.OnlineProblem
import io.github.testertanim.pulsewave.lyrics.parseLyrics
import io.github.testertanim.pulsewave.lyrics.rankedFor
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.transformLatest

private const val PROVIDER = "lrclib"
private const val LOCAL = "local"

/** Skipping through songs must not send a question for each. */
private const val SETTLE_MS = 700L

sealed interface LyricsAnswer {
    data class Found(
        val lyrics: Lyrics,
        /** How much sooner than written the lines are shown. Negative is later. */
        val offsetMs: Long = 0,
        /** True for a copy from the internet that is kept in the app. */
        val saved: Boolean = false,
    ) : LyricsAnswer

    /** [problem] says why an online search gave nothing, if there was one and it failed. */
    data class Missing(val problem: OnlineProblem? = null) : LyricsAnswer
}

/** The song to search for. */
data class LyricsQuery(val title: String, val artist: String)

interface LyricsRepository {
    /**
     * The words of a song, again each time they change: a saved copy, else those that come
     * with the file, else, if the listener wants that, those found online, which are saved.
     * Fails if a file cannot be read.
     */
    fun lyrics(id: SongId): Flow<LyricsAnswer>

    /** What the library knows of the song, to start a search with. */
    suspend fun queryFor(id: SongId): LyricsQuery

    /** The likeliest first. Throws [OnlineFailure]. */
    suspend fun search(id: SongId, query: LyricsQuery): List<OnlineLyrics>

    /** Keeps a copy for this song, which then works without a connection. */
    suspend fun save(id: SongId, lyrics: OnlineLyrics)

    suspend fun setOffset(id: SongId, offsetMs: Long)

    /** Goes back to the words that come with the file, if any. */
    suspend fun removeSaved(id: SongId)
}

@Singleton
class DefaultLyricsRepository @Inject constructor(
    private val library: LibraryDao,
    private val dao: LyricsDao,
    private val finder: LyricsFinder,
    private val lrcLib: LrcLib,
    private val settings: AppSettings,
) : LyricsRepository {

    /** Songs not to look up by themselves again until the app is restarted. */
    private val settled: MutableSet<SongId> = ConcurrentHashMap.newKeySet()

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun lyrics(id: SongId): Flow<LyricsAnswer> = flow {
        var looked = false
        var fromFile: Lyrics? = null
        val changes = combine(
            dao.saved(id.value),
            settings.onlineLyrics.distinctUntilChanged(),
            ::Pair,
        )
        emitAll(
            changes.transformLatest { (row, online) ->
                val offset = row?.offsetMs ?: 0
                row?.words()?.let {
                    emit(LyricsAnswer.Found(it, offset, saved = true))
                    return@transformLatest
                }
                if (!looked) {
                    // Only a file on the phone can have lyrics in it or beside it.
                    fromFile = library.fileOf(id.value)
                        ?.takeIf { id.source == LOCAL }
                        ?.let { finder.find(it.uri, it.folder, it.fileName) }
                    looked = true
                }
                fromFile?.let {
                    emit(LyricsAnswer.Found(it, offset))
                    return@transformLatest
                }
                // What is found gets saved, which brings the flow back here with a row.
                if (!online || id in settled) {
                    emit(LyricsAnswer.Missing())
                } else {
                    val problem = lookUp(id)
                    if (problem != null || id in settled) emit(LyricsAnswer.Missing(problem))
                }
            },
        )
    }

    /** Saves the lyrics of exactly this song if there are any. */
    private suspend fun lookUp(id: SongId): OnlineProblem? {
        val song = dao.describe(id.value)
        val artist = song?.artist
        if (song == null || artist == null) {
            settled += id
            return null
        }
        delay(SETTLE_MS)
        return try {
            val found = lrcLib.findAnywhere(song.title, artist, song.albumTitle, song.durationMs)
            if (found == null) settled += id else save(id, found)
            null
        } catch (error: OnlineFailure) {
            Log.w("PulseWave", "Could not look for lyrics online", error)
            error.problem
        }
    }

    override suspend fun queryFor(id: SongId): LyricsQuery {
        val song = dao.describe(id.value)
        return LyricsQuery(song?.title.orEmpty(), song?.artist.orEmpty())
    }

    override suspend fun search(id: SongId, query: LyricsQuery): List<OnlineLyrics> {
        val durationMs = dao.describe(id.value)?.durationMs ?: 0
        return lrcLib.search(query.title, query.artist).rankedFor(durationMs)
    }

    override suspend fun save(id: SongId, lyrics: OnlineLyrics) = dao.save(
        LyricsEntity(id.value, lyrics.synced, lyrics.plain, offsetMs = 0, provider = PROVIDER),
    )

    override suspend fun setOffset(id: SongId, offsetMs: Long) = dao.setOffset(id.value, offsetMs)

    override suspend fun removeSaved(id: SongId) {
        // Or it would come straight back.
        settled += id
        dao.remove(id.value)
    }

    private fun LyricsEntity.words(): Lyrics? =
        syncedText?.let(::parseLyrics) ?: plainText?.let(::parseLyrics)
}
