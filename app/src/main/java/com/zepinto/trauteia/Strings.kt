package com.zepinto.trauteia

import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

/** Languages the game is available in. The songs are the same in all of them. */
enum class Lang(val code: String, val flag: String, val label: String) {
    EN("en", "🇬🇧", "English"),
    PT("pt", "🇵🇹", "Português"),
    ES("es", "🇪🇸", "Español");

    val strings: Strings
        get() = when (this) {
            EN -> English
            PT -> Portuguese
            ES -> Spanish
        }

    companion object {
        fun fromCode(code: String?) = entries.firstOrNull { it.code == code }

        /** The phone's language if the game has it, English otherwise. */
        fun deviceDefault() = fromCode(Locale.getDefault().language) ?: EN
    }
}

val LocalStrings = staticCompositionLocalOf { English }

/** One block of the rules page: a heading and its lines. */
data class RulesSection(val emoji: String, val title: String, val lines: List<String>)

/** Every user-visible text. Adding a field forces all three languages to provide it. */
data class Strings(
    val tagline: String,
    val teamName: String,
    val add: String,
    val nameTaken: String,
    val maxTeams: (Int) -> String,
    val defaultTeam: (Int) -> String,
    val turnLength: String,
    val secondsOption: (Int) -> String,
    val rounds: String,
    val addAtLeast: (Int) -> String,
    val songsTitle: String,
    val songCount: (Int) -> String,
    val noSongs: String,
    val pop: String,
    val rock: String,
    val portuguese: String,
    val latin: String,
    val movies: String,
    val headphonesHint: String,
    val startGame: String,
    val leaveTitle: String,
    val leaveText: String,
    val leave: String,
    val stay: String,
    val roundOf: (Int, Int) -> String,
    val readyHint: String,
    val headphonesOn: String,
    val headphonesOff: String,
    val start: String,
    val songOnly: String,
    val songAndArtist: String,
    val skip: (Int) -> String,
    val pausedHint: String,
    val resume: String,
    val pause: String,
    val humThis: String,
    val loading: String,
    val playing: String,
    val listenAgain: String,
    val listen: String,
    val speakerWarning: String,
    val noPreview: String,
    val retry: String,
    val timeUp: String,
    val points: (Int) -> String,
    val fixHint: String,
    val nextTeam: (String) -> String,
    val seeResults: String,
    val wins: (String) -> String,
    val tie: String,
    val playAgain: String,
    val editTeams: String,
    val rulesButton: String,
    val musicButton: String,
    val rulesTitle: String,
    val back: String,
    val rulesSections: List<RulesSection>,
) {
    fun pack(pack: Pack) = when (pack) {
        Pack.POP -> pop
        Pack.ROCK -> rock
        Pack.PT -> portuguese
        Pack.LATIN -> latin
        Pack.MOVIES -> movies
    }
}

val English = Strings(
    tagline = "Listen. Hum. They guess.",
    teamName = "Team name",
    add = "Add",
    nameTaken = "That team is already on the list",
    maxTeams = { "That's the maximum of $it teams" },
    defaultTeam = { "Team $it" },
    turnLength = "Turn",
    secondsOption = { "$it s" },
    rounds = "Rounds",
    addAtLeast = { "Add at least $it teams to start" },
    songsTitle = "Songs",
    songCount = { if (it == 1) "1 song" else "$it songs" },
    noSongs = "Choose at least one style and one decade",
    pop = "Pop",
    rock = "Rock",
    portuguese = "Portuguese",
    latin = "Latin",
    movies = "Films & TV",
    headphonesHint = "You need headphones and an internet connection: only the hummer hears the song.",
    startGame = "Start the game",
    leaveTitle = "Leave this game?",
    leaveText = "The scores will be lost.",
    leave = "Leave",
    stay = "Stay",
    roundOf = { i, n -> "Round $i of $n" },
    readyHint = "Choose your hummer. Headphones on, then tap Start.",
    headphonesOn = "Headphones connected",
    headphonesOff = "No headphones: the song will not start by itself",
    start = "Start",
    songOnly = "Song",
    songAndArtist = "Song + artist",
    skip = { "Skip ($it)" },
    pausedHint = "Paused. The clock is stopped.",
    resume = "Resume",
    pause = "Pause",
    humThis = "HUM THIS",
    loading = "Loading…",
    playing = "Playing",
    listenAgain = "Listen again",
    listen = "Listen",
    speakerWarning = "No headphones. Hum it from memory, or play it for you alone.",
    noPreview = "No connection. Hum it from memory!",
    retry = "Try again",
    timeUp = "Time's up!",
    points = { if (it == 1) "1 point" else "$it points" },
    fixHint = "Tap a song to change its points.",
    nextTeam = { "Next: $it" },
    seeResults = "See the results",
    wins = { "$it wins!" },
    tie = "It's a tie!",
    playAgain = "Play again",
    editTeams = "Edit teams",
    rulesButton = "Rules",
    musicButton = "Music on or off",
    rulesTitle = "Rules",
    back = "Back",
    rulesSections = listOf(
        RulesSection("🎯", "The idea", listOf(
            "One player hears a song on headphones and hums it. Their team has to name the song and who sings it before the time runs out.",
            "The team with the most points at the end wins.",
        )),
        RulesSection("🎧", "What you need", listOf(
            "One phone, headphones (wired or wireless) and an internet connection: the app plays 30 seconds of each song, straight from Deezer.",
            "Without headphones the song does not start by itself, so that the team does not hear it.",
        )),
        RulesSection("👥", "Teams", listOf(
            "Make 2 to 6 teams of at least two players. Teams play in turns; inside a team, take turns humming.",
            "On the first screen choose the styles and the decades of the songs.",
        )),
        RulesSection("⏱️", "A turn", listOf(
            "The hummer puts the headphones on and taps Start. Nobody else may see the screen: it shows the name of the song.",
            "Song and artist guessed: 2 points. Only the song: 1 point. Too hard? Skip it: you have 3 skips per turn.",
            "A turn lasts 60, 90 or 120 seconds. The last 10 seconds tick in the hummer's ears.",
        )),
        RulesSection("🤐", "What the hummer may not do", listOf(
            "Hum, whistle or sing la-la-la: no words of the song, in any language.",
            "No saying the title or the artist, no spelling and no miming them.",
            "Dancing is allowed, and recommended.",
        )),
        RulesSection("✏️", "Fixing mistakes", listOf(
            "After each turn the app lists the songs. Tap one to change its points: 0, 1 or 2.",
        )),
        RulesSection("🏆", "Who wins", listOf(
            "After the last round, the team with the most points wins. Equal points means a shared win.",
        )),
    ),
)

val Portuguese = Strings(
    tagline = "Ouve. Trauteia. Eles adivinham.",
    teamName = "Nome da equipa",
    add = "Adicionar",
    nameTaken = "Essa equipa já está na lista",
    maxTeams = { "O máximo é $it equipas" },
    defaultTeam = { "Equipa $it" },
    turnLength = "Jogada",
    secondsOption = { "$it s" },
    rounds = "Rondas",
    addAtLeast = { "Adiciona pelo menos $it equipas para começar" },
    songsTitle = "Músicas",
    songCount = { if (it == 1) "1 música" else "$it músicas" },
    noSongs = "Escolhe pelo menos um estilo e uma década",
    pop = "Pop",
    rock = "Rock",
    portuguese = "Portuguesas",
    latin = "Latinas",
    movies = "Filmes e TV",
    headphonesHint = "São precisos auscultadores e internet: só quem trauteia ouve a música.",
    startGame = "Começar o jogo",
    leaveTitle = "Sair do jogo?",
    leaveText = "As pontuações serão perdidas.",
    leave = "Sair",
    stay = "Ficar",
    roundOf = { i, n -> "Ronda $i de $n" },
    readyHint = "Escolham quem trauteia. Põe os auscultadores e toca em Começar.",
    headphonesOn = "Auscultadores ligados",
    headphonesOff = "Sem auscultadores: a música não toca sozinha",
    start = "Começar",
    songOnly = "Música",
    songAndArtist = "Música + artista",
    skip = { "Passar ($it)" },
    pausedHint = "Em pausa. O relógio está parado.",
    resume = "Continuar",
    pause = "Pausa",
    humThis = "TRAUTEIA",
    loading = "A carregar…",
    playing = "A tocar",
    listenAgain = "Ouvir outra vez",
    listen = "Ouvir",
    speakerWarning = "Sem auscultadores. Trauteia de memória, ou ouve só tu.",
    noPreview = "Sem ligação. Trauteia de memória!",
    retry = "Tentar de novo",
    timeUp = "Acabou o tempo!",
    points = { if (it == 1) "1 ponto" else "$it pontos" },
    fixHint = "Toca numa música para mudar os pontos.",
    nextTeam = { "A seguir: $it" },
    seeResults = "Ver resultados",
    wins = { "$it ganha!" },
    tie = "Empate!",
    playAgain = "Jogar outra vez",
    editTeams = "Editar equipas",
    rulesButton = "Regras",
    musicButton = "Ligar ou desligar a música",
    rulesTitle = "Regras",
    back = "Voltar",
    rulesSections = listOf(
        RulesSection("🎯", "A ideia", listOf(
            "Um jogador ouve uma música nos auscultadores e trauteia-a. A sua equipa tem de dizer o nome da música e quem a canta antes de o tempo acabar.",
            "Ganha a equipa com mais pontos no fim.",
        )),
        RulesSection("🎧", "O que é preciso", listOf(
            "Um telemóvel, auscultadores (com ou sem fios) e internet: a aplicação toca 30 segundos de cada música, diretamente do Deezer.",
            "Sem auscultadores a música não começa sozinha, para a equipa não a ouvir.",
        )),
        RulesSection("👥", "Equipas", listOf(
            "Façam 2 a 6 equipas com pelo menos dois jogadores cada. As equipas jogam à vez; dentro da equipa, vão trocando quem trauteia.",
            "No primeiro ecrã escolham os estilos e as décadas das músicas.",
        )),
        RulesSection("⏱️", "Uma jogada", listOf(
            "Quem trauteia põe os auscultadores e toca em Começar. Mais ninguém pode ver o ecrã: mostra o nome da música.",
            "Adivinharam a música e o artista: 2 pontos. Só a música: 1 ponto. Difícil demais? Passa: tens 3 passagens por jogada.",
            "Uma jogada dura 60, 90 ou 120 segundos. Os últimos 10 segundos fazem tiquetaque nos ouvidos de quem trauteia.",
        )),
        RulesSection("🤐", "O que não se pode fazer", listOf(
            "Trautear, assobiar ou cantar lá-lá-lá: nenhuma palavra da letra, em língua nenhuma.",
            "Não se pode dizer o título nem o artista, nem soletrar, nem fazer mímica deles.",
            "Dançar é permitido, e recomendado.",
        )),
        RulesSection("✏️", "Corrigir enganos", listOf(
            "No fim de cada jogada a aplicação mostra as músicas. Toca numa para mudar os pontos: 0, 1 ou 2.",
        )),
        RulesSection("🏆", "Quem ganha", listOf(
            "Depois da última ronda ganha a equipa com mais pontos. Com os mesmos pontos, a vitória é partilhada.",
        )),
    ),
)

val Spanish = Strings(
    tagline = "Escucha. Tararea. Ellos adivinan.",
    teamName = "Nombre del equipo",
    add = "Añadir",
    nameTaken = "Ese equipo ya está en la lista",
    maxTeams = { "El máximo es $it equipos" },
    defaultTeam = { "Equipo $it" },
    turnLength = "Turno",
    secondsOption = { "$it s" },
    rounds = "Rondas",
    addAtLeast = { "Añade al menos $it equipos para empezar" },
    songsTitle = "Canciones",
    songCount = { if (it == 1) "1 canción" else "$it canciones" },
    noSongs = "Elige al menos un estilo y una década",
    pop = "Pop",
    rock = "Rock",
    portuguese = "Portuguesas",
    latin = "Latinas",
    movies = "Cine y TV",
    headphonesHint = "Hacen falta auriculares e internet: solo quien tararea oye la canción.",
    startGame = "Empezar el juego",
    leaveTitle = "¿Salir del juego?",
    leaveText = "Se perderán las puntuaciones.",
    leave = "Salir",
    stay = "Quedarse",
    roundOf = { i, n -> "Ronda $i de $n" },
    readyHint = "Elegid quién tararea. Ponte los auriculares y toca Empezar.",
    headphonesOn = "Auriculares conectados",
    headphonesOff = "Sin auriculares: la canción no suena sola",
    start = "Empezar",
    songOnly = "Canción",
    songAndArtist = "Canción + artista",
    skip = { "Pasar ($it)" },
    pausedHint = "En pausa. El reloj está parado.",
    resume = "Continuar",
    pause = "Pausa",
    humThis = "TARAREA",
    loading = "Cargando…",
    playing = "Sonando",
    listenAgain = "Escuchar otra vez",
    listen = "Escuchar",
    speakerWarning = "Sin auriculares. Tararea de memoria, o escúchala solo tú.",
    noPreview = "Sin conexión. ¡Tararea de memoria!",
    retry = "Reintentar",
    timeUp = "¡Se acabó el tiempo!",
    points = { if (it == 1) "1 punto" else "$it puntos" },
    fixHint = "Toca una canción para cambiar sus puntos.",
    nextTeam = { "Siguiente: $it" },
    seeResults = "Ver resultados",
    wins = { "¡$it gana!" },
    tie = "¡Empate!",
    playAgain = "Jugar otra vez",
    editTeams = "Editar equipos",
    rulesButton = "Reglas",
    musicButton = "Activar o desactivar la música",
    rulesTitle = "Reglas",
    back = "Volver",
    rulesSections = listOf(
        RulesSection("🎯", "La idea", listOf(
            "Un jugador oye una canción con auriculares y la tararea. Su equipo tiene que decir el nombre de la canción y quién la canta antes de que se acabe el tiempo.",
            "Gana el equipo con más puntos al final.",
        )),
        RulesSection("🎧", "Qué hace falta", listOf(
            "Un teléfono, auriculares (con o sin cable) e internet: la aplicación reproduce 30 segundos de cada canción, directamente de Deezer.",
            "Sin auriculares la canción no empieza sola, para que el equipo no la oiga.",
        )),
        RulesSection("👥", "Equipos", listOf(
            "Haced de 2 a 6 equipos de al menos dos jugadores. Los equipos juegan por turnos; dentro del equipo, id cambiando quién tararea.",
            "En la primera pantalla elegid los estilos y las décadas de las canciones.",
        )),
        RulesSection("⏱️", "Un turno", listOf(
            "Quien tararea se pone los auriculares y toca Empezar. Nadie más puede ver la pantalla: muestra el nombre de la canción.",
            "Canción y artista adivinados: 2 puntos. Solo la canción: 1 punto. ¿Demasiado difícil? Pasa: tienes 3 pases por turno.",
            "Un turno dura 60, 90 o 120 segundos. Los últimos 10 segundos hacen tictac en los oídos de quien tararea.",
        )),
        RulesSection("🤐", "Lo que no se puede hacer", listOf(
            "Tararear, silbar o cantar la-la-la: ninguna palabra de la letra, en ningún idioma.",
            "No se puede decir el título ni el artista, ni deletrearlos, ni hacer mímica.",
            "Bailar está permitido, y recomendado.",
        )),
        RulesSection("✏️", "Corregir errores", listOf(
            "Al final de cada turno la aplicación muestra las canciones. Toca una para cambiar sus puntos: 0, 1 o 2.",
        )),
        RulesSection("🏆", "Quién gana", listOf(
            "Después de la última ronda gana el equipo con más puntos. Con los mismos puntos, la victoria es compartida.",
        )),
    ),
)
