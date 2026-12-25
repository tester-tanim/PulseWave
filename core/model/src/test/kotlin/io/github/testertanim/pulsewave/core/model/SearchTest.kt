package io.github.testertanim.pulsewave.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchTest {

    private data class Track(val title: String, val artist: String? = null, val album: String? = null)

    private fun find(query: String, vararg tracks: Track): List<String> =
        SearchIndex(tracks.toList(), Track::title) { listOf(it.artist, it.album) }
            .find(query)
            .map { it.title }

    @Test
    fun `ignores case and Latin accents`() {
        assertEquals(listOf("Café Déjà"), find("cafe deja", Track("Café Déjà")))
        assertEquals(listOf("Halo"), find("BEYONCE", Track("Halo", artist = "Beyoncé")))
    }

    @Test
    fun `finds Bangla by part of a word`() {
        val songs = arrayOf(Track("আমার সোনার বাংলা"), Track("নদীর গান"))

        assertEquals(listOf("আমার সোনার বাংলা"), find("সোনা", *songs))
        assertEquals(listOf("নদীর গান"), find("গান", *songs))
    }

    @Test
    fun `keeps Bangla vowel signs apart`() {
        // Removing the signs would make these two words the same.
        assertEquals(emptyList<String>(), find("দিন", Track("দান")))
    }

    @Test
    fun `treats both spellings of a Bangla letter as one`() {
        // "o" as one sign, and as the two signs it is made of.
        assertEquals(1, find("\u09B8\u09CB\u09A8\u09BE", Track("\u09B8\u09C7\u09BE\u09A8\u09BE")).size)
        // "ya" as one letter, and as a letter with a dot under it.
        assertEquals(1, find("\u09B8\u09AE\u09DF", Track("\u09B8\u09AE\u09AF\u09BC")).size)
    }

    @Test
    fun `ignores joining marks and knows the old khanda ta`() {
        assertEquals(1, find("র্যাব", Track("র\u200D্যাব")).size)
        assertEquals(1, find("হঠা\u09CE", Track("হঠা\u09A4\u09CD\u200D")).size)
    }

    @Test
    fun `every word has to be there, in any field`() {
        val song = Track("Low Tide", artist = "The Lanterns", album = "Night Ferry")

        assertEquals(listOf("Low Tide"), find("tide lanterns", song))
        assertEquals(listOf("Low Tide"), find("ferry low", song))
        assertEquals(emptyList<String>(), find("low morning", song))
    }

    @Test
    fun `puts matches in the name first`() {
        val found = find(
            "sun",
            Track("Evening", artist = "Sun Club"),
            Track("Unsung"),
            Track("Cold Sun"),
            Track("Sunrise"),
        )

        assertEquals(listOf("Sunrise", "Cold Sun", "Unsung", "Evening"), found)
    }

    @Test
    fun `an empty question finds nothing`() {
        assertEquals(emptyList<String>(), find("   ", Track("Anything")))
    }
}
