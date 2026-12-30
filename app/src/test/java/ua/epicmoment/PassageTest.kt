package ua.epicmoment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PassageTest {
    private val song = 336_000 // 5:36

    @Test fun formatsTime() {
        assertEquals("0:00,0", Passage.format(0))
        assertEquals("3:40,4", Passage.format(220_499))
        assertEquals("10:05,0", Passage.format(605_000))
    }

    @Test fun guessesNearTheDrumsInLongSong() {
        assertEquals(Passage(220_000, 236_000, song), Passage.guess(song))
    }

    @Test fun guessesFromTheTopInShortFile() {
        assertEquals(Passage(0, 16_000, 60_000), Passage.guess(60_000))
        assertEquals(Passage(0, 5_000, 5_000), Passage.guess(5_000))
    }

    @Test fun movingStartKeepsEnd() {
        assertEquals(Passage(221_000, 236_000, song), Passage.guess(song).withStart(221_000))
    }

    @Test fun startPastEndCarriesEndAlong() {
        assertEquals(Passage(300_000, 316_000, song), Passage.guess(song).withStart(300_000))
    }

    @Test fun endBeforeStartCarriesStartAlong() {
        assertEquals(Passage(84_000, 100_000, song), Passage.guess(song).withEnd(100_000))
    }

    @Test fun staysInsideTheSongWhateverIsAsked() {
        for (duration in listOf(500, 700, 5_000, song)) {
            for (at in listOf(-1_000, 0, 100, 499, 500, 4_800, duration, duration + 9_000)) {
                for (p in listOf(Passage.guess(duration).withStart(at), Passage.guess(duration).withEnd(at))) {
                    assertTrue("$p", p.start >= 0 && p.end <= duration && p.length >= Passage.MIN)
                }
            }
        }
    }
}
