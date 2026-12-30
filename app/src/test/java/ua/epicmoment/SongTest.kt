package ua.epicmoment

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SongTest {
    private val query = "Phil Collins In the Air Tonight"

    @Test fun recognisesTheSong() {
        assertTrue(Song.matches("In the Air Tonight", query))
        assertTrue(Song.matches("In The Air Tonight (2015 Remastered)", query))
        assertTrue(Song.matches("Phil Collins - In the Air Tonight [Official Video]", query))
        assertTrue(Song.matches("Обійми", "Океан Ельзи Обійми"))
    }

    @Test fun rejectsOtherSongs() {
        assertFalse(Song.matches("Another Day in Paradise", query))
        assertFalse(Song.matches("In the Air Tonight Live at Montreux", query))
        assertFalse(Song.matches("Night", query))
        assertFalse(Song.matches(null, query))
        assertFalse(Song.matches("(Live)", query))
    }

    @Test fun knowsLinks() {
        assertTrue(Song.isLink("https://music.youtube.com/watch?v=abc&si=1"))
        assertTrue(Song.isLink("https://youtu.be/abc"))
        assertFalse(Song.isLink("https://example.com/youtu.be/abc"))
        assertFalse(Song.isLink(query))
    }
}
