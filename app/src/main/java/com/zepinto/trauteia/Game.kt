package com.zepinto.trauteia

import kotlin.random.Random

/** The style of a song. The players choose which styles are in the game. */
enum class Pack(val key: String, val emoji: String) {
    POP("pop", "🎤"),
    ROCK("rock", "🎸"),
    PT("pt", "🇵🇹"),
    LATIN("latin", "💃"),
    MOVIES("movies", "🎬");

    companion object {
        fun fromKey(key: String) = entries.firstOrNull { it.key == key }
    }
}

/** The decade a song first came out in. Everything before 1970 counts as one. */
enum class Decade(val key: String, val label: String, val from: Int) {
    D60("60", "≤60s", 0),
    D70("70", "70s", 1970),
    D80("80", "80s", 1980),
    D90("90", "90s", 1990),
    D00("00", "00s", 2000),
    D10("10", "10s", 2010),
    D20("20", "20s", 2020);

    companion object {
        fun fromKey(key: String) = entries.firstOrNull { it.key == key }
        fun of(year: Int): Decade = entries.last { year >= it.from }
    }
}

/** A song to hum. [id] is its track number on Deezer, where the 30 second preview comes from. */
data class Song(val id: Long, val title: String, val artist: String, val pack: Pack, val year: Int) {
    val decade get() = Decade.of(year)
}

/** One song of a turn. [points]: 2 for the song and the artist, 1 for the song only, 0 if skipped or not guessed. */
data class Played(val song: Song, val points: Int)

/** Lines of "pack|year|deezer id|title|artist"; anything else is ignored. */
fun parseSongs(text: String): List<Song> =
    text.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") }
        .mapNotNull { line ->
            val p = line.split('|').map { it.trim() }
            val pack = p.getOrNull(0)?.let(Pack::fromKey)
            val year = p.getOrNull(1)?.toIntOrNull()
            val id = p.getOrNull(2)?.toLongOrNull()
            if (p.size == 5 && pack != null && year != null && id != null && p[3].isNotEmpty() && p[4].isNotEmpty()) Song(id, p[3], p[4], pack, year) else null
        }
        .toList()

fun List<Song>.chosen(packs: Set<Pack>, decades: Set<Decade>) = filter { it.pack in packs && it.decade in decades }

/**
 * Hands out songs in random order. Songs already heard (in this game or an earlier one, [heard]) come last, and
 * none repeats until all have been used.
 */
class SongDeck(private val songs: List<Song>, private val heard: MutableSet<Long> = mutableSetOf(), private val rng: Random = Random.Default) {
    private val unused = ArrayDeque<Song>()

    fun next(): Song {
        require(songs.isNotEmpty()) { "no songs" }
        if (unused.isEmpty()) {
            val (old, fresh) = songs.shuffled(rng).partition { it.id in heard }
            if (fresh.isEmpty()) heard.removeAll(songs.map { it.id }.toSet())
            unused.addAll(fresh + old)
        }
        return unused.removeFirst().also { heard.add(it.id) }
    }
}

/** The rules of the game, kept free of Android so they can be unit tested. */
object Rules {
    const val MIN_TEAMS = 2
    const val MAX_TEAMS = 6
    /** The turn lengths on offer, in seconds. */
    val TURN_SECONDS = listOf(60, 90, 120)
    const val DEFAULT_TURN_SECONDS = 90
    const val MIN_ROUNDS = 1
    const val MAX_ROUNDS = 10
    const val DEFAULT_ROUNDS = 3
    /** Songs a team may skip in one turn. */
    const val SKIPS_PER_TURN = 3
    /** The clock is heard ticking for this many last seconds. */
    const val TICKING_SECONDS = 10
    /** Points for naming the song, and for naming the song and who sings it. */
    const val POINTS_SONG = 1
    const val POINTS_SONG_AND_ARTIST = 2

    /** Every team plays once per round, in order. */
    fun totalTurns(teams: Int, rounds: Int) = teams * rounds
    fun teamOf(turn: Int, teams: Int) = turn % teams
    fun roundOf(turn: Int, teams: Int) = turn / teams + 1
    fun isLastTurn(turn: Int, teams: Int, rounds: Int) = turn >= totalTurns(teams, rounds) - 1

    /** Points of a turn. Skipped songs cost nothing. */
    fun points(played: List<Played>) = played.sumOf { it.points }

    /** What a tap on a song of the finished turn changes its points to: 0, 1, 2 and round again. */
    fun nextPoints(points: Int) = (points + 1) % (POINTS_SONG_AND_ARTIST + 1)

    /** The teams with the highest score: more than one means a tie. */
    fun winners(scores: List<Int>): List<Int> {
        val best = scores.maxOrNull() ?: return emptyList()
        return scores.indices.filter { scores[it] == best }
    }

    /** Teams from the highest score to the lowest; equal scores keep the playing order. */
    fun ranking(scores: List<Int>): List<Int> = scores.indices.sortedByDescending { scores[it] }

    /** 1 for the leaders, 2 for the next score down, and so on: teams with the same score share a place. */
    fun place(scores: List<Int>, team: Int): Int = scores.distinct().count { it > scores[team] } + 1

    /** The seconds shown on the clock: 60 at the start, 1 during the last second, 0 only when the time is up. */
    fun secondsShown(millisLeft: Long): Int = ((millisLeft.coerceAtLeast(0) + 999) / 1000).toInt()
}
