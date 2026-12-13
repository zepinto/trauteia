package com.zepinto.trauteia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class GameTest {
    private val songs = parseSongs(File("src/main/assets/songs.txt").readText())
    private fun song(id: Long, pack: Pack = Pack.POP, year: Int = 1985) = Song(id, "Song $id", "Artist", pack, year)

    @Test
    fun parsesSongs() {
        val parsed = parseSongs("pop|1982|123|Billie Jean|Michael Jackson\n\n# a comment\nnonsense|1990|1|x|y\nrock|year|2|x|y\nrock|1991| 45 | Creep | Radiohead \nbroken line\n")
        assertEquals(listOf(Song(123, "Billie Jean", "Michael Jackson", Pack.POP, 1982), Song(45, "Creep", "Radiohead", Pack.ROCK, 1991)), parsed)
    }

    @Test
    fun theSongListIsUsable() {
        assertTrue("at least 300 songs", songs.size >= 300)
        Pack.entries.forEach { p -> assertTrue("$p has songs", songs.count { it.pack == p } >= 30) }
        Decade.entries.forEach { d -> assertTrue("$d has songs", songs.count { it.decade == d } >= 8) }
        Pack.entries.forEach { p -> assertEquals("no song twice in $p", songs.count { it.pack == p }, songs.filter { it.pack == p }.map { it.id }.toSet().size) }
        songs.forEach {
            assertTrue("'${it.title}' fits the card", it.title.length <= 40)
            assertTrue("'${it.title}' has a plausible year", it.year in 1930..2026)
        }
    }

    @Test
    fun decades() {
        assertEquals(Decade.D60, Decade.of(1939))
        assertEquals(Decade.D60, Decade.of(1969))
        assertEquals(Decade.D70, Decade.of(1970))
        assertEquals(Decade.D80, Decade.of(1989))
        assertEquals(Decade.D00, Decade.of(2000))
        assertEquals(Decade.D20, Decade.of(2024))
    }

    @Test
    fun choosingStylesAndDecades() {
        val list = listOf(song(1, Pack.POP, 1985), song(2, Pack.ROCK, 1985), song(3, Pack.POP, 1999))
        assertEquals(listOf(1L), list.chosen(setOf(Pack.POP), setOf(Decade.D80)).map { it.id })
        assertEquals(listOf(1L, 3L), list.chosen(setOf(Pack.POP), Decade.entries.toSet()).map { it.id })
        assertTrue(list.chosen(emptySet(), Decade.entries.toSet()).isEmpty())
    }

    @Test
    fun theDeckDoesNotRepeatUntilAllSongsWereUsed() {
        val list = (1L..20L).map { song(it) }
        val deck = SongDeck(list, rng = Random(7))
        val first = List(20) { deck.next().id }
        assertEquals(20, first.toSet().size)
        val second = List(20) { deck.next().id }
        assertEquals(20, second.toSet().size)
    }

    @Test
    fun songsHeardInAnEarlierGameComeLast() {
        val list = (1L..10L).map { song(it) }
        val heard = mutableSetOf(1L, 2L, 3L)
        val deck = SongDeck(list, heard, Random(3))
        val order = List(10) { deck.next().id }
        assertEquals(setOf(1L, 2L, 3L), order.takeLast(3).toSet())
    }

    @Test
    fun turnsGoRoundTheTeams() {
        assertEquals(6, Rules.totalTurns(3, 2))
        assertEquals(listOf(0, 1, 2, 0, 1, 2), (0 until 6).map { Rules.teamOf(it, 3) })
        assertEquals(listOf(1, 1, 1, 2, 2, 2), (0 until 6).map { Rules.roundOf(it, 3) })
        assertTrue(Rules.isLastTurn(5, 3, 2))
        assertTrue(!Rules.isLastTurn(4, 3, 2))
    }

    @Test
    fun points() {
        val s = song(1)
        assertEquals(3, Rules.points(listOf(Played(s, 2), Played(s, 0), Played(s, 1))))
        assertEquals(listOf(1, 2, 0), listOf(0, 1, 2).map(Rules::nextPoints))
    }

    @Test
    fun winnersAndPlaces() {
        assertEquals(listOf(1), Rules.winners(listOf(3, 7, 5)))
        assertEquals(listOf(0, 2), Rules.winners(listOf(7, 3, 7)))
        assertEquals(listOf(1, 2, 0), Rules.ranking(listOf(3, 7, 5)))
        assertEquals(listOf(1, 2, 1), listOf(0, 1, 2).map { Rules.place(listOf(7, 3, 7), it) })
    }

    @Test
    fun theClockShowsWholeSeconds() {
        assertEquals(90, Rules.secondsShown(90_000))
        assertEquals(1, Rules.secondsShown(1))
        assertEquals(0, Rules.secondsShown(0))
    }
}
