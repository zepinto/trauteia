package com.zepinto.trauteia

import android.app.Application
import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.pow

enum class Stage {
    SETUP,
    /** A team is up: its card lies face down until the hummer starts the clock. */
    READY,
    /** The clock runs: the hummer listens to one song after another and hums it. */
    TURN,
    /** Time is up: the songs of the turn and the scores. */
    TURN_END,
    GAME_OVER,
}

data class UiState(
    val teams: List<String> = emptyList(),
    val turnSeconds: Int = Rules.DEFAULT_TURN_SECONDS,
    val rounds: Int = Rules.DEFAULT_ROUNDS,
    val lang: Lang = Lang.EN,
    val musicOn: Boolean = true,
    /** The styles and decades the songs are taken from, and how many songs that makes. */
    val packs: Set<Pack> = Pack.entries.toSet(),
    val decades: Set<Decade> = Decade.entries.toSet(),
    val songCount: Int = 0,
    /** The sound goes to headphones, so only the hummer hears the song. */
    val headphones: Boolean = false,
    val audio: Audio = Audio.IDLE,
    val stage: Stage = Stage.SETUP,
    /** Points per team, in the order of [teams]. */
    val scores: List<Int> = emptyList(),
    /** Turns played so far in this game; the team and the round follow from it. */
    val turn: Int = 0,
    /** The song on the card. */
    val word: Song? = null,
    /** Counts the cards of a turn, so each new song is a new card. */
    val wordNumber: Int = 0,
    /** The songs of the current turn that are done with, in order. */
    val played: List<Played> = emptyList(),
    val skipsLeft: Int = Rules.SKIPS_PER_TURN,
    val millisLeft: Long = 0,
    /** The clock is stopped and the card is face down (the app was left, or Back was pressed). */
    val paused: Boolean = false,
) {
    val team get() = if (teams.isEmpty()) 0 else Rules.teamOf(turn, teams.size)
    val teamName get() = teams.getOrElse(team) { "" }
    val round get() = if (teams.isEmpty()) 1 else Rules.roundOf(turn, teams.size)
    val lastTurn get() = Rules.isLastTurn(turn, teams.size, rounds)
    val nextTeamName get() = teams.getOrElse(Rules.teamOf(turn + 1, teams.size.coerceAtLeast(1))) { "" }
    val turnPoints get() = Rules.points(played)
    val secondsLeft get() = Rules.secondsShown(millisLeft)
    val cardUp get() = stage == Stage.TURN && !paused
}

/** All calls come from the main thread (Compose), so no locking is needed. */
class GameViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("trauteia", Context.MODE_PRIVATE)
    private val songs: List<Song> = app.assets.open("songs.txt").bufferedReader().use { parseSongs(it.readText()) }
    /** Songs that came up since the app was opened: they wait until the others have had their turn. */
    private val heard = mutableSetOf<Long>()
    private var deck = SongDeck(songs, heard)
    private val player = SongPlayer(viewModelScope) { audio -> _state.update { it.copy(audio = audio) } }
    private val headphones = Headphones(app) { on -> _state.update { it.copy(headphones = on) } }
    private val sfx = Sfx(app)
    private val music = Music(app)
    private var timer: Job? = null
    /** When the turn ends, on the clock that keeps counting while the phone sleeps. */
    private var deadline = 0L

    private val _state: MutableStateFlow<UiState> = MutableStateFlow(
        run {
            val lang = Lang.fromCode(prefs.getString(KEY_LANG, null)) ?: Lang.deviceDefault()
            val saved = prefs.getString(KEY_TEAMS, null)?.split('\n')?.filter { it.isNotBlank() }?.distinctBy { it.lowercase() }
            val packs = prefs.getString(KEY_PACKS, null)?.split(',')?.mapNotNull(Pack::fromKey)?.toSet() ?: Pack.entries.toSet()
            val decades = prefs.getString(KEY_DECADES, null)?.split(',')?.mapNotNull(Decade::fromKey)?.toSet() ?: Decade.entries.toSet()
            UiState(
                packs = packs,
                decades = decades,
                songCount = songs.chosen(packs, decades).size,
                headphones = headphones.connected(),
                teams = saved ?: listOf(lang.strings.defaultTeam(1), lang.strings.defaultTeam(2)),
                turnSeconds = prefs.getInt(KEY_SECONDS, Rules.DEFAULT_TURN_SECONDS).takeIf { it in Rules.TURN_SECONDS } ?: Rules.DEFAULT_TURN_SECONDS,
                rounds = prefs.getInt(KEY_ROUNDS, Rules.DEFAULT_ROUNDS).coerceIn(Rules.MIN_ROUNDS, Rules.MAX_ROUNDS),
                lang = lang,
                musicOn = prefs.getBoolean(KEY_MUSIC, true),
            )
        }
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        music.setEnabled(_state.value.musicOn)
        // the music follows the game: the lobby tune between turns, silence during a turn (the hummer is listening
        // to the song), and a party tune once the winner's sting has played
        viewModelScope.launch {
            _state.map { trackFor(it) }.distinctUntilChanged().collectLatest {
                if (it == Music.Track.PARTY) {
                    music.play(null)
                    delay(WIN_STING_MS)
                }
                music.play(it)
            }
        }
    }

    /** A sound effect asked for by the screens (button taps and the like). */
    fun play(cue: Cue, rate: Float = 1f) = sfx.play(cue, rate)

    private fun trackFor(s: UiState): Music.Track? = when (s.stage) {
        Stage.SETUP, Stage.READY, Stage.TURN_END -> Music.Track.LOBBY
        Stage.TURN -> null
        Stage.GAME_OVER -> Music.Track.PARTY
    }

    fun setMusic(on: Boolean) {
        _state.update { it.copy(musicOn = on) }
        music.setEnabled(on)
        prefs.edit().putBoolean(KEY_MUSIC, on).apply()
    }

    /** The app left the foreground: the clock stops, the card goes face down and the music stops. */
    fun onPause() {
        pause(silent = true)
        player.pause()
        music.pause()
    }

    fun onResume() = music.resume()

    // ---- setup ----

    fun addTeam(raw: String): Boolean {
        val name = raw.trim().take(MAX_NAME_LENGTH)
        val s = _state.value
        if (name.isEmpty() || s.teams.size >= Rules.MAX_TEAMS || s.teams.any { it.equals(name, ignoreCase = true) }) return false
        _state.update { it.copy(teams = it.teams + name) }
        savePrefs()
        return true
    }

    fun removeTeam(index: Int) {
        _state.update { it.copy(teams = it.teams.filterIndexed { i, _ -> i != index }) }
        savePrefs()
    }

    fun setLanguage(lang: Lang) {
        _state.update { it.copy(lang = lang) }
        savePrefs()
    }

    fun setTurnSeconds(seconds: Int) {
        if (seconds !in Rules.TURN_SECONDS) return
        _state.update { it.copy(turnSeconds = seconds) }
        savePrefs()
    }

    /** Put a style in or out of the game. */
    fun togglePack(pack: Pack) {
        _state.update {
            val packs = if (pack in it.packs) it.packs - pack else it.packs + pack
            it.copy(packs = packs, songCount = songs.chosen(packs, it.decades).size)
        }
        savePrefs()
    }

    fun toggleDecade(decade: Decade) {
        _state.update {
            val decades = if (decade in it.decades) it.decades - decade else it.decades + decade
            it.copy(decades = decades, songCount = songs.chosen(it.packs, decades).size)
        }
        savePrefs()
    }

    fun adjustRounds(step: Int) {
        _state.update { it.copy(rounds = (it.rounds + step).coerceIn(Rules.MIN_ROUNDS, Rules.MAX_ROUNDS)) }
        savePrefs()
    }

    // ---- game ----

    fun startGame() {
        val s = _state.value
        val chosen = songs.chosen(s.packs, s.decades)
        if (s.teams.size < Rules.MIN_TEAMS || chosen.isEmpty()) return
        deck = SongDeck(chosen, heard)
        player.stop()
        timer?.cancel()
        sfx.play(Cue.DEAL)
        _state.update {
            it.copy(
                stage = Stage.READY,
                scores = List(s.teams.size) { 0 },
                turn = 0,
                word = null,
                wordNumber = it.wordNumber + 1,
                played = emptyList(),
                skipsLeft = Rules.SKIPS_PER_TURN,
                millisLeft = s.turnSeconds * 1000L,
                paused = false,
            )
        }
    }

    /** The hummer is ready: the card turns over, the song starts and the clock runs. */
    fun startTurn() {
        val s = _state.value
        if (s.stage != Stage.READY) return
        val total = s.turnSeconds * 1000L
        deadline = SystemClock.elapsedRealtime() + total
        sfx.play(Cue.GO)
        _state.update {
            it.copy(
                stage = Stage.TURN,
                word = deck.next(),
                played = emptyList(),
                skipsLeft = Rules.SKIPS_PER_TURN,
                millisLeft = total,
                paused = false,
                audio = Audio.IDLE,
            )
        }
        autoPlay()
        runClock(total)
    }

    private fun runClock(total: Long) {
        timer?.cancel()
        timer = viewModelScope.launch {
            var lastSecond = -1
            while (true) {
                delay(CLOCK_STEP_MS)
                val s = _state.value
                if (s.stage != Stage.TURN) break
                if (s.paused) continue
                val left = deadline - SystemClock.elapsedRealtime()
                if (left <= 0) {
                    endTurn()
                    break
                }
                val second = Rules.secondsShown(left)
                if (second != lastSecond) {
                    lastSecond = second
                    // the last seconds tick on a rising note
                    if (second <= Rules.TICKING_SECONDS) sfx.play(Cue.TICK, 1f + 0.07f * (Rules.TICKING_SECONDS - second))
                }
                _state.update { it.copy(millisLeft = left) }
            }
        }
    }

    /** The new song starts by itself, but only into headphones: over the speaker the team would hear it. */
    private fun autoPlay() {
        val s = _state.value
        val song = s.word ?: return
        if (s.headphones) player.play(song) else {
            player.stop()
            _state.update { it.copy(audio = Audio.IDLE) }
        }
    }

    /** The hummer asks for the song (again, or for the first time when there are no headphones). */
    fun listen() {
        val s = _state.value
        val song = s.word ?: return
        if (s.stage != Stage.TURN || s.paused) return
        player.play(song)
    }

    /** The team guessed: [points] is 1 for the song, 2 for the song and the artist. Then the next card. */
    fun gotIt(points: Int) {
        val s = _state.value
        val song = s.word ?: return
        if (s.stage != Stage.TURN || s.paused) return
        val won = points.coerceIn(Rules.POINTS_SONG, Rules.POINTS_SONG_AND_ARTIST)
        sfx.play(Cue.CORRECT, (if (won == 2) 1.12f else 0.9f) * 2f.pow(min(s.played.count { it.points > 0 }, 10) / 12f))
        _state.update {
            it.copy(
                played = it.played + Played(song, won),
                scores = it.scores.mapIndexed { i, p -> if (i == it.team) p + won else p },
                word = deck.next(),
                wordNumber = it.wordNumber + 1,
            )
        }
        autoPlay()
    }

    /** Give up on this song: no point, and the next card. Allowed a few times per turn. */
    fun skip() {
        val s = _state.value
        val song = s.word ?: return
        if (s.stage != Stage.TURN || s.paused || s.skipsLeft <= 0) return
        sfx.play(Cue.SLIDE)
        _state.update {
            it.copy(
                played = it.played + Played(song, 0),
                skipsLeft = it.skipsLeft - 1,
                word = deck.next(),
                wordNumber = it.wordNumber + 1,
            )
        }
        autoPlay()
    }

    /** Stop the clock and lay the card face down. */
    fun pause(silent: Boolean = false) {
        val s = _state.value
        if (s.stage != Stage.TURN || s.paused) return
        if (!silent) sfx.play(Cue.HIDE)
        player.pause()
        _state.update { it.copy(paused = true, millisLeft = (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(1)) }
    }

    fun resume() {
        val s = _state.value
        if (s.stage != Stage.TURN || !s.paused) return
        deadline = SystemClock.elapsedRealtime() + s.millisLeft
        sfx.play(Cue.FLIP)
        _state.update { it.copy(paused = false) }
    }

    /** Time is up. The song on the card was not guessed in time. */
    private fun endTurn() {
        player.stop()
        sfx.play(Cue.TIME_UP)
        _state.update {
            it.copy(
                stage = Stage.TURN_END,
                played = if (it.word != null) it.played + Played(it.word, 0) else it.played,
                millisLeft = 0,
                paused = false,
            )
        }
    }

    /** Correct a slip of the finger after the turn: each tap changes the points of a song, 0, 1, 2 and round again. */
    fun toggleGuessed(index: Int) {
        val s = _state.value
        val entry = s.played.getOrNull(index) ?: return
        if (s.stage != Stage.TURN_END) return
        val points = Rules.nextPoints(entry.points)
        _state.update {
            it.copy(
                played = it.played.mapIndexed { i, p -> if (i == index) p.copy(points = points) else p },
                scores = it.scores.mapIndexed { i, p -> if (i == it.team) p + points - entry.points else p },
            )
        }
    }

    /** On to the next team, or to the results after the last turn. */
    fun nextTurn() {
        val s = _state.value
        if (s.stage != Stage.TURN_END) return
        if (s.lastTurn) {
            sfx.play(Cue.WIN)
            _state.update { it.copy(stage = Stage.GAME_OVER, word = null) }
        } else {
            _state.update {
                it.copy(stage = Stage.READY, turn = it.turn + 1, word = null, wordNumber = it.wordNumber + 1, played = emptyList(), skipsLeft = Rules.SKIPS_PER_TURN, millisLeft = it.turnSeconds * 1000L)
            }
        }
    }

    fun playAgain() = startGame()

    fun backToSetup() {
        timer?.cancel()
        player.stop()
        _state.update { it.copy(stage = Stage.SETUP, word = null, played = emptyList(), paused = false, turn = 0, scores = emptyList()) }
    }

    private fun savePrefs() {
        val s = _state.value
        prefs.edit()
            .putString(KEY_TEAMS, s.teams.joinToString("\n"))
            .putInt(KEY_SECONDS, s.turnSeconds)
            .putInt(KEY_ROUNDS, s.rounds)
            .putString(KEY_LANG, s.lang.code)
            .putString(KEY_PACKS, s.packs.joinToString(",") { it.key })
            .putString(KEY_DECADES, s.decades.joinToString(",") { it.key })
            .apply()
    }

    override fun onCleared() {
        player.stop()
        headphones.release()
        sfx.release()
        music.release()
    }

    companion object {
        const val MAX_NAME_LENGTH = 16
        private const val CLOCK_STEP_MS = 100L
        /** How long the winner's sting plays before the party music comes in. */
        private const val WIN_STING_MS = 2800L
        private const val KEY_TEAMS = "teams"
        private const val KEY_SECONDS = "turn_seconds"
        private const val KEY_ROUNDS = "rounds"
        private const val KEY_LANG = "lang"
        private const val KEY_MUSIC = "music"
        private const val KEY_PACKS = "packs"
        private const val KEY_DECADES = "decades"
    }
}
