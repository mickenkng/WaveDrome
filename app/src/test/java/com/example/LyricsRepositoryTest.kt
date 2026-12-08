package com.example

import com.example.data.remote.LyricsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsRepositoryTest {

    @Test
    fun cleanTrackTitle_stripsRemasterAndFeaturingTags() {
        assertEquals("Bohemian Rhapsody", LyricsRepository.cleanTrackTitle("Bohemian Rhapsody (Remastered 2011)"))
        assertEquals("Midnight City", LyricsRepository.cleanTrackTitle("Midnight City [Deluxe Edition]"))
        assertEquals("Starboy", LyricsRepository.cleanTrackTitle("Starboy (feat. Daft Punk)"))
        assertEquals("Lose Yourself", LyricsRepository.cleanTrackTitle("Lose Yourself feat. Someone"))
    }

    @Test
    fun primaryArtist_splitsMultiArtistStrings() {
        assertEquals("Daft Punk", LyricsRepository.primaryArtist("Daft Punk, Pharrell Williams"))
        assertEquals("Queen", LyricsRepository.primaryArtist("Queen & David Bowie"))
        assertEquals("Linkin Park", LyricsRepository.primaryArtist("Linkin Park feat. Jay-Z"))
    }

    @Test
    fun parsePlainOrLrc_parsesSyncedTimestamps() {
        val raw = """
            [00:12.50]First line here
            [00:15.100]Second line here
        """.trimIndent()
        val (lines, synced) = LyricsRepository.parsePlainOrLrc(raw)
        assertTrue(synced)
        assertEquals(2, lines.size)
        assertEquals(12_500L, lines[0].startMs)
        assertEquals("First line here", lines[0].text)
        assertEquals(15_100L, lines[1].startMs)
        assertEquals("Second line here", lines[1].text)
    }

    @Test
    fun parsePlainOrLrc_parsesPlainLyrics() {
        val (lines, synced) = LyricsRepository.parsePlainOrLrc("Line 1\n\nLine 2")
        assertFalse(synced)
        assertEquals(2, lines.size)
        assertNull(lines[0].startMs)
        assertEquals("Line 2", lines[1].text)
    }

    @Test
    fun extractGeniusLyricsFromHtml_extractsMultipleContainersAndDecodesEntities() {
        val html = """
            <html><body>
            <div class="Lyrics__Container" data-lyrics-container="true">
                <div data-exclude-from-selection="true">Contributors &amp; Translations</div>
                [Verse 1]<br/>I&#x27;m just a poor boy<br>Rock &amp; Roll
            </div>
            <div data-lyrics-container="true">
                <span>[Chorus]</span><br/>Don&apos;t stop me now &quot;tonight&quot;
            </div>
            </body></html>
        """.trimIndent()

        val lines = LyricsRepository.extractGeniusLyricsFromHtml(html)
        assertEquals(
            listOf(
                "[Verse 1]",
                "I'm just a poor boy",
                "Rock & Roll",
                "[Chorus]",
                "Don't stop me now \"tonight\""
            ),
            lines
        )
    }
}
