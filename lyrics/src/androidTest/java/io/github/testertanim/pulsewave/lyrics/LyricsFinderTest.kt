package io.github.testertanim.pulsewave.lyrics

import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** Reads real files on the device, so that Media3's handling of each format is checked. */
class LyricsFinderTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val folder = File(context.cacheDir, "lyrics")
    private val finder = LyricsFinder(context)

    private val synced = "[00:01.00]first\n[00:02.00]আমার সোনার বাংলা"
    private val syncedLines =
        Lyrics.Synced(listOf(LyricLine(1_000, "first"), LyricLine(2_000, "আমার সোনার বাংলা")))

    @Before
    fun emptyFolder() {
        folder.deleteRecursively()
        folder.mkdirs()
    }

    @After
    fun tidyUp() {
        folder.deleteRecursively()
    }

    @Test
    fun readsWordsFromAnMp3Tag() = runBlocking {
        val song = write("tagged.mp3", mp3(words = "one\ntwo"))

        assertEquals(Lyrics.Plain("one\ntwo"), find(song))
    }

    @Test
    fun readsTimedWordsFromAFlacComment() = runBlocking {
        val song = write("tagged.flac", flac("LYRICS=$synced"))

        assertEquals(syncedLines, find(song))
    }

    @Test
    fun anLrcFileWinsOverTheTag() = runBlocking {
        val song = write("both.mp3", mp3(words = "from the tag"))
        write("both.lrc", synced.toByteArray())

        assertEquals(syncedLines, find(song))
    }

    @Test
    fun aSongWithoutWordsGivesNothing() = runBlocking {
        val song = write("quiet.mp3", mp3(words = null))

        assertNull(find(song))
    }

    private fun write(name: String, bytes: ByteArray) = File(folder, name).apply { writeBytes(bytes) }

    private suspend fun find(song: File) =
        finder.find(Uri.fromFile(song).toString(), song.parent.orEmpty(), song.name)

    /** A short silent MP3, with an ID3 `USLT` frame if [words] is given. */
    private fun mp3(words: String?): ByteArray {
        val tag = ByteArrayOutputStream()
        if (words != null) {
            // Encoding 3 (UTF-8), language, an empty description, the words.
            val body = byteArrayOf(3) + "eng".toByteArray() + byteArrayOf(0) + words.toByteArray()
            tag.write("USLT".toByteArray())
            tag.write(ByteBuffer.allocate(4).putInt(body.size).array())
            tag.write(byteArrayOf(0, 0))
            tag.write(body)
        }
        val size = tag.size()
        val header = "ID3".toByteArray() + byteArrayOf(3, 0, 0) +
            ByteArray(4) { ((size shr (21 - 7 * it)) and 0x7F).toByte() }
        val silence = byteArrayOf(-1, -5, -112, 100) + ByteArray(413)
        return header + tag.toByteArray() + ByteArray(silence.size * 40) { silence[it % silence.size] }
    }

    /** A short silent FLAC with one Vorbis comment. */
    private fun flac(comment: String): ByteArray {
        val block = 4096
        val frames = 10
        val info = ByteBuffer.allocate(34)
        info.putShort(block.toShort()).putShort(block.toShort())
        // Past the frame sizes: 44.1 kHz, one channel, 16 bits, then the number of samples.
        info.putLong(10, (44_100L shl 44) or (15L shl 36) or (frames * block).toLong())
        val item = comment.toByteArray()
        val comments = ByteBuffer.allocate(16 + item.size).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(4).put("test".toByteArray()).putInt(1).putInt(item.size).put(item)
        val out = ByteArrayOutputStream()
        out.write("fLaC".toByteArray())
        out.write(byteArrayOf(0, 0, 0, 34))
        out.write(info.array())
        out.write(byteArrayOf(-124, 0, 0, comments.capacity().toByte()))
        out.write(comments.array())
        repeat(frames) { number ->
            val header = byteArrayOf(-1, -8, -55, 8, number.toByte())
            // One constant value for the whole block: silence.
            val frame = header + crc(header, 0x07, 8).toByte() + byteArrayOf(0, 0, 0)
            val check = crc(frame, 0x8005, 16)
            out.write(frame)
            out.write(byteArrayOf((check shr 8).toByte(), check.toByte()))
        }
        return out.toByteArray()
    }

    private fun crc(data: ByteArray, polynomial: Int, width: Int): Int {
        val top = 1 shl (width - 1)
        val mask = (1 shl width) - 1
        var value = 0
        data.forEach { byte ->
            value = value xor ((byte.toInt() and 0xFF) shl (width - 8))
            repeat(8) {
                value = (if (value and top != 0) (value shl 1) xor polynomial else value shl 1) and mask
            }
        }
        return value
    }
}
