package com.zepinto.trauteia

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp

private val CardShape = RoundedCornerShape(30.dp)

/** What the stage transition shows: the game as it was when that screen was last current. */
private data class Shown(val state: UiState, val rules: Boolean)

/** The face-down card and the running turn are one screen, so the card can flip in place. */
private fun screenKey(stage: Stage): String = if (stage == Stage.READY || stage == Stage.TURN) "play" else stage.name

@Composable
fun TrauteiaApp(vm: GameViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val t = state.lang.strings
    val owner = LocalLifecycleOwner.current
    var confirmLeave by remember { mutableStateOf(false) }
    var showRules by rememberSaveable { mutableStateOf(false) }
    val tilt = rememberTilt()
    val sfx: (Cue, Float) -> Unit = remember(vm) { { cue, rate -> vm.play(cue, rate) } }

    // The clock must not run, and the song must not stay on screen or in the ears, while the app is away.
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) vm.onPause()
            if (event == Lifecycle.Event.ON_RESUME) vm.onResume()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = state.stage != Stage.SETUP) {
        vm.pause()
        confirmLeave = true
    }
    // Declared after the leave handler so it wins: Back closes the rules page first.
    BackHandler(enabled = showRules) { showRules = false }

    CompositionLocalProvider(LocalStrings provides t, LocalSfx provides sfx, LocalTilt provides tilt) {
        if (confirmLeave) {
            PartyDialog(
                title = t.leaveTitle,
                text = t.leaveText,
                confirm = t.leave,
                dismiss = t.stay,
                onConfirm = { confirmLeave = false; vm.backToSetup() },
                onDismiss = { confirmLeave = false },
            )
        }
        Box(Modifier.fillMaxSize()) {
            Backdrop(Modifier.matchParentSize())
            // Each screen keeps the state it was last shown with while it animates out, so a screen that is leaving
            // never reads a game that has already moved on.
            AnimatedContent(
                targetState = Shown(state, showRules),
                contentKey = { if (it.rules) "rules" else screenKey(it.state.stage) },
                transitionSpec = {
                    (fadeIn(tween(260, delayMillis = 90)) + scaleIn(tween(340, delayMillis = 90), initialScale = 0.92f)) togetherWith
                        (fadeOut(tween(150)) + scaleOut(tween(220), targetScale = 1.06f))
                },
                label = "stage",
            ) { shown ->
                val s = shown.state
                if (shown.rules) {
                    RulesScreen(onBack = { showRules = false })
                } else when (s.stage) {
                    Stage.SETUP -> SetupScreen(
                        state = s,
                        onAdd = vm::addTeam,
                        onRemove = vm::removeTeam,
                        onSeconds = vm::setTurnSeconds,
                        onRounds = vm::adjustRounds,
                        onPack = vm::togglePack,
                        onDecade = vm::toggleDecade,
                        onLanguage = vm::setLanguage,
                        onStart = vm::startGame,
                        onRules = { showRules = true },
                        onMusic = { vm.setMusic(!s.musicOn) },
                    )
                    Stage.READY, Stage.TURN -> PlayScreen(
                        s,
                        onStart = vm::startTurn,
                        onGotIt = vm::gotIt,
                        onSkip = vm::skip,
                        onListen = vm::listen,
                        onPause = { vm.pause() },
                        onResume = vm::resume,
                    )
                    Stage.TURN_END -> TurnEndScreen(s, onToggle = vm::toggleGuessed, onNext = vm::nextTurn)
                    Stage.GAME_OVER -> GameOverScreen(s, onPlayAgain = vm::playAgain, onSetup = vm::backToSetup)
                }
            }
        }
    }
}

/** One of a few options side by side; the chosen one is lit. */
@Composable
private fun Choice(text: String, on: Boolean, onClick: () -> Unit) {
    val sfx = LocalSfx.current
    Box(
        Modifier
            .background(if (on) Palette.Aqua.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f), Pill)
            .border(2.dp, if (on) Palette.Aqua else Color.White.copy(alpha = 0.08f), Pill)
            .clip(Pill)
            .clickable { if (!on) sfx(Cue.SELECT, if (text.startsWith("3")) 1f else 1.25f); onClick() }
            .padding(horizontal = 18.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, fontSize = 16.sp, color = if (on) Color.White else Color.White.copy(alpha = 0.7f))
    }
}

@Composable
private fun SetupScreen(
    state: UiState,
    onAdd: (String) -> Boolean,
    onRemove: (Int) -> Unit,
    onSeconds: (Int) -> Unit,
    onRounds: (Int) -> Unit,
    onPack: (Pack) -> Unit,
    onDecade: (Decade) -> Unit,
    onLanguage: (Lang) -> Unit,
    onStart: () -> Unit,
    onRules: () -> Unit,
    onMusic: () -> Unit,
) {
    val t = LocalStrings.current
    val sfx = LocalSfx.current
    var name by remember { mutableStateOf("") }
    var nameError by remember { mutableStateOf<String?>(null) }
    val submit = {
        if (onAdd(name)) {
            sfx(Cue.POP, scaleRate(state.teams.size))
            name = ""
            nameError = null
        } else if (name.isNotBlank()) {
            sfx(Cue.ERROR, 1f)
            nameError = if (state.teams.size >= Rules.MAX_TEAMS) t.maxTeams(Rules.MAX_TEAMS) else t.nameTaken
        }
    }
    val enoughTeams = state.teams.size >= Rules.MIN_TEAMS
    val canStart = enoughTeams && state.songCount > 0

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
      Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Hummer(Modifier.size(100.dp))
            Spacer(Modifier.width(4.dp))
            Column(Modifier.weight(1f)) {
                Headline("Trauteia", size = 36.sp, align = TextAlign.Start)
                Text(t.tagline, color = Palette.Lilac, fontSize = 14.sp, lineHeight = 17.sp)
            }
            Spacer(Modifier.width(6.dp))
            RoundButton(
                if (state.musicOn) "🎵" else "🔇", onMusic,
                Modifier.semantics { contentDescription = t.musicButton },
                color = if (state.musicOn) Palette.Aqua else Color(0xFF5A4E8C),
            )
            Spacer(Modifier.width(8.dp))
            RoundButton("?", onRules, Modifier.semantics { contentDescription = t.rulesButton }, color = Palette.Sun)
        }
        Spacer(Modifier.height(8.dp))
        LanguagePicker(state.lang, onLanguage)
        Spacer(Modifier.height(12.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; nameError = null },
                isError = nameError != null,
                placeholder = { Text(t.teamName, color = Color.White.copy(alpha = 0.5f)) },
                singleLine = true,
                shape = Pill,
                colors = fieldColors(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            PillButton(t.add, submit, enabled = name.isNotBlank(), color = Palette.Aqua, content = Palette.Ink, cue = null)
        }
        nameError?.let { Text(it, color = Palette.Pink, fontSize = 13.sp, modifier = Modifier.padding(start = 16.dp, top = 4.dp)) }
        Spacer(Modifier.height(10.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.teams.chunked(2).forEachIndexed { row, pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEachIndexed { col, team ->
                        val i = row * 2 + col
                        key(team) {
                            // a new team pops into place
                            val pop = remember { Animatable(0.5f) }
                            LaunchedEffect(Unit) { pop.animateTo(1f, spring(0.45f, 420f)) }
                            Panel(
                                Modifier
                                    .weight(1f)
                                    .graphicsLayer { scaleX = pop.value; scaleY = pop.value },
                                tint = Palette.avatar(i),
                            ) {
                                Row(Modifier.padding(start = 8.dp, top = 7.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Token(team, i, 38.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text(team, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Box(
                                        Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .clickable { sfx(Cue.REMOVE, 1f); onRemove(i) },
                                        contentAlignment = Alignment.Center,
                                    ) { Text("✕", color = Color.White.copy(alpha = 0.55f), fontSize = 15.sp) }
                                }
                            }
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        SongsPanel(state, onPack, onDecade)
        Spacer(Modifier.height(8.dp))
        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("⏱️", fontSize = 22.sp)
                    Spacer(Modifier.width(10.dp))
                    Text(t.turnLength, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Rules.TURN_SECONDS.forEach { seconds ->
                        Spacer(Modifier.width(8.dp))
                        Choice(t.secondsOption(seconds), seconds == state.turnSeconds) { onSeconds(seconds) }
                    }
                }
                Stepper(
                    emoji = "🔁",
                    label = t.rounds,
                    value = state.rounds,
                    canDecrease = state.rounds > Rules.MIN_ROUNDS,
                    canIncrease = state.rounds < Rules.MAX_ROUNDS,
                    onChange = onRounds,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("🎧 ${t.headphonesHint}", fontSize = 12.sp, color = Color.White.copy(alpha = 0.6f))
        Spacer(Modifier.height(8.dp))
      }
        if (!canStart) {
            Text(
                if (!enoughTeams) t.addAtLeast(Rules.MIN_TEAMS) else t.noSongs,
                fontSize = 15.sp,
                color = Palette.Lilac,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        PillButton("🎶  ${t.startGame}", onStart, Modifier.fillMaxWidth(), enabled = canStart, cue = null, fontSize = 21.sp)
    }
}

/** Which songs are in the game: the styles and the decades, and how many songs that leaves. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SongsPanel(state: UiState, onPack: (Pack) -> Unit, onDecade: (Decade) -> Unit) {
    val t = LocalStrings.current
    Panel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🎵", fontSize = 22.sp)
                Spacer(Modifier.width(10.dp))
                Text(t.songsTitle, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(t.songCount(state.songCount), color = if (state.songCount > 0) Palette.Mint else Palette.Pink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Pack.entries.forEach { pack -> Toggle("${pack.emoji} ${t.pack(pack)}", pack in state.packs, Palette.Aqua) { onPack(pack) } }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Decade.entries.forEach { decade -> Toggle(decade.label, decade in state.decades, Palette.Sun) { onDecade(decade) } }
            }
        }
    }
}

/** A chip that is in or out: lit when in. */
@Composable
private fun Toggle(text: String, on: Boolean, color: Color, onClick: () -> Unit) {
    val sfx = LocalSfx.current
    Box(
        Modifier
            .background(if (on) color.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.06f), Pill)
            .border(2.dp, if (on) color else Color.White.copy(alpha = 0.08f), Pill)
            .clip(Pill)
            .clickable { sfx(Cue.SELECT, if (on) 0.85f else 1.25f); onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, fontSize = 14.sp, color = if (on) Color.White else Color.White.copy(alpha = 0.5f))
    }
}

/** A team's points in a small pill; the number hops when it changes. */
@Composable
private fun ScorePill(score: Int, color: Color, modifier: Modifier = Modifier) {
    val hop = remember { Animatable(1f) }
    LaunchedEffect(score) {
        hop.snapTo(1.4f)
        hop.animateTo(1f, spring(0.4f, 500f))
    }
    Box(
        modifier
            .graphicsLayer { scaleX = hop.value; scaleY = hop.value }
            .background(color.copy(alpha = 0.2f), Pill)
            .border(2.dp, color, Pill)
            .padding(horizontal = 14.dp, vertical = 4.dp),
    ) { Text("$score", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
}

/**
 * The clock: a ring that empties and goes from aqua through yellow to pink, around the seconds left. In the last
 * seconds the number jumps with every tick.
 */
@Composable
private fun TimerRing(millisLeft: Long, totalSeconds: Int, modifier: Modifier = Modifier) {
    val fraction = (millisLeft / (totalSeconds * 1000f)).coerceIn(0f, 1f)
    val seconds = Rules.secondsShown(millisLeft)
    val color = if (fraction > 0.5f) lerp(Palette.Sun, Palette.Aqua, (fraction - 0.5f) * 2f) else lerp(Palette.Pink, Palette.Sun, fraction * 2f)
    val urgent = seconds <= Rules.TICKING_SECONDS && fraction < 1f
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val w = 9.dp.toPx()
            val inset = Offset(w / 2f, w / 2f)
            val arc = Size(size.width - w, size.height - w)
            drawArc(Color.White.copy(alpha = 0.12f), 0f, 360f, false, inset, arc, style = Stroke(w))
            drawArc(color, -90f, 360f * fraction, false, inset, arc, style = Stroke(w, cap = StrokeCap.Round))
        }
        Text(
            "$seconds",
            fontSize = 38.sp,
            fontWeight = FontWeight.Bold,
            color = if (urgent) Palette.Pink.lighten(0.25f) else Color.White,
            modifier = Modifier.graphicsLayer {
                val beat = if (urgent) (millisLeft % 1000) / 1000f else 0f
                val s = 1f + 0.28f * beat * beat
                scaleX = s; scaleY = s
            },
        )
    }
}

/**
 * A team's turn. The card lies face down until the hummer taps Start; then the clock runs, the song plays in the
 * headphones, and every guess or skip brings the next card.
 */
@Composable
private fun PlayScreen(state: UiState, onStart: () -> Unit, onGotIt: (Int) -> Unit, onSkip: () -> Unit, onListen: () -> Unit, onPause: () -> Unit, onResume: () -> Unit) {
    val t = LocalStrings.current
    val color = Palette.avatar(state.team)
    val running = state.stage == Stage.TURN
    val cardSize = Modifier
        .padding(top = 10.dp, bottom = 24.dp)
        .aspectRatio(0.74f, matchHeightConstraintsFirst = true)

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Token(state.teamName, state.team, 46.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(state.teamName, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(t.roundOf(state.round, state.rounds), color = Palette.Sun, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
            Spacer(Modifier.width(8.dp))
            ScorePill(state.scores.getOrElse(state.team) { 0 }, color)
            if (running && !state.paused) {
                Spacer(Modifier.width(10.dp))
                RoundButton("⏸", onPause, Modifier.semantics { contentDescription = t.pause }, color = Color(0xFF5A4E8C), content = Color.White, size = 40.dp)
            }
        }
        Spacer(Modifier.height(10.dp))
        TimerRing(state.millisLeft, state.turnSeconds, Modifier.size(104.dp))

        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            // A new composition per card, so every song arrives on its own card.
            AnimatedContent(
                targetState = state.wordNumber,
                transitionSpec = {
                    (slideInHorizontally(spring(0.8f, 300f)) { it } + fadeIn(tween(120))) togetherWith
                        (slideOutHorizontally(tween(220)) { -it } + fadeOut(tween(200))) using SizeTransform(clip = false)
                },
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize(),
                label = "card",
            ) { number ->
                val current = number == state.wordNumber
                // a card that is sliding away keeps the song it had
                val kept = remember { arrayOfNulls<Song>(1) }
                if (current) kept[0] = state.word
                val word = kept[0]
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    FlipCard(
                        up = if (current) state.cardUp else word != null,
                        nudge = current && state.stage == Stage.READY,
                        onTap = { if (current && state.stage == Stage.READY) onStart() },
                        modifier = cardSize,
                        back = { CardBackFace(color) },
                        front = { if (word != null) SongFace(word, color, if (current) state.audio else Audio.ENDED, state.headphones, current, onListen) },
                    )
                }
            }
        }

        if (!running) {
            Text(
                if (state.headphones) "🎧 ${t.headphonesOn}" else "⚠️ ${t.headphonesOff}",
                color = if (state.headphones) Palette.Mint else Palette.Pink.lighten(0.2f),
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
        }
        Text(
            when {
                !running -> t.readyHint
                state.paused -> t.pausedHint
                else -> "✓ ${t.points(state.turnPoints)}"
            },
            color = if (running && !state.paused) Palette.Mint else Palette.Lilac,
            fontWeight = if (running && !state.paused) FontWeight.SemiBold else FontWeight.Normal,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(72.dp), contentAlignment = Alignment.Center) {
            when {
                !running -> PillButton("▶  ${t.start}", onStart, Modifier.fillMaxWidth(), cue = null, fontSize = 22.sp)
                state.paused -> PillButton("▶  ${t.resume}", onResume, Modifier.fillMaxWidth(), color = Palette.Aqua, content = Palette.Ink, cue = null)
                else -> Row(verticalAlignment = Alignment.CenterVertically) {
                    GuessButton(t.skip(state.skipsLeft), null, onSkip, Modifier.weight(1f), enabled = state.skipsLeft > 0, color = Color(0xFF6A5BA8), content = Color.White)
                    Spacer(Modifier.width(8.dp))
                    GuessButton(t.songOnly, "+1", { onGotIt(Rules.POINTS_SONG) }, Modifier.weight(1f), color = Palette.Aqua)
                    Spacer(Modifier.width(8.dp))
                    GuessButton(t.songAndArtist, "+2", { onGotIt(Rules.POINTS_SONG_AND_ARTIST) }, Modifier.weight(1.35f), color = Palette.Mint)
                }
            }
        }
    }
}

@Composable
private fun CardBackFace(color: Color) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(listOf(Palette.Grape, Palette.Ink)))
            .drawBehind {
                // a lattice of little diamonds, and a dashed frame like a playing card's
                val step = 30.dp.toPx()
                val d = 4.dp.toPx()
                var row = 0
                var y = step / 2f
                while (y < size.height) {
                    var x = if (row % 2 == 0) step / 2f else step
                    while (x < size.width) {
                        rotate(45f, Offset(x, y)) { drawRect(Color.White.copy(alpha = 0.055f), Offset(x - d, y - d), Size(d * 2, d * 2)) }
                        x += step
                    }
                    y += step / 2f
                    row++
                }
                val inset = 13.dp.toPx()
                drawRoundRect(
                    color.copy(alpha = 0.45f),
                    Offset(inset, inset),
                    Size(size.width - inset * 2, size.height - inset * 2),
                    CornerRadius(19.dp.toPx()),
                    style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 6.dp.toPx()))),
                )
            }
            .border(3.dp, color, CardShape),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Hummer(Modifier.fillMaxWidth(0.66f), hat = color)
            Text("?", fontSize = 54.sp, fontWeight = FontWeight.Bold, color = color)
        }
        Text(
            "TRAUTEIA",
            color = color.copy(alpha = 0.6f),
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            letterSpacing = 4.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
        )
    }
}

/** One of the three answers under the card: a label and, for a guess, the points it is worth. */
@Composable
private fun GuessButton(label: String, points: String?, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color, content: Color = Palette.Ink) {
    Press3D(onClick, modifier.height(68.dp), enabled, color, cue = null, padding = PaddingValues(horizontal = 6.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (points != null) Text(points, fontSize = 20.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, color = if (enabled) content else Color.White.copy(alpha = 0.4f))
            Text(
                label,
                fontSize = if (points != null) 12.sp else 15.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) content else Color.White.copy(alpha = 0.4f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The song to hum: what it is, what the headphones are doing, and a button to hear it (again). */
@Composable
private fun SongFace(song: Song, color: Color, audio: Audio, headphones: Boolean, live: Boolean, onListen: () -> Unit) {
    val t = LocalStrings.current
    val time = rememberTime()
    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(listOf(Palette.Grape, color.darken(0.35f))))
            .drawBehind {
                val inset = 13.dp.toPx()
                drawRoundRect(
                    Color.White.copy(alpha = 0.3f),
                    Offset(inset, inset),
                    Size(size.width - inset * 2, size.height - inset * 2),
                    CornerRadius(19.dp.toPx()),
                    style = Stroke(1.5.dp.toPx()),
                )
            }
            .padding(22.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // the level bars dance while the song plays
        Canvas(Modifier.size(width = 96.dp, height = 44.dp)) {
            val bars = 7
            val w = size.width / (bars * 2 - 1)
            for (i in 0 until bars) {
                val level = if (audio == Audio.PLAYING) 0.25f + 0.75f * (0.5f + 0.5f * sin(time.value * (5.5f + i * 1.3f) + i * 1.7f)) else 0.14f
                val h = size.height * level
                drawRoundRect(
                    if (audio == Audio.PLAYING) Color.White else Color.White.copy(alpha = 0.4f),
                    Offset(i * 2 * w, size.height - h),
                    Size(w, h),
                    CornerRadius(w / 2f),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            when (audio) {
                Audio.LOADING -> t.loading
                Audio.PLAYING -> "${if (headphones) "🎧" else "🔈"} ${t.playing}"
                Audio.FAILED -> "📵 ${t.noPreview}"
                else -> if (headphones) "" else "⚠️ ${t.speakerWarning}"
            },
            color = if (audio == Audio.FAILED || (!headphones && audio != Audio.PLAYING && audio != Audio.LOADING)) Palette.Sun else Color.White.copy(alpha = 0.75f),
            fontSize = 13.sp,
            lineHeight = 16.sp,
            textAlign = TextAlign.Center,
            minLines = 2,
        )
        Spacer(Modifier.height(10.dp))
        Chip("${song.pack.emoji} ${t.pack(song.pack)} · ${song.year}", Color.White)
        Spacer(Modifier.height(14.dp))
        Text(t.humThis, color = Color.White.copy(alpha = 0.7f), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, letterSpacing = 3.sp)
        Spacer(Modifier.height(6.dp))
        Text(
            song.title,
            color = Color.White,
            fontSize = when {
                song.title.length > 26 -> 22.sp
                song.title.length > 18 -> 26.sp
                song.title.length > 11 -> 30.sp
                else -> 38.sp
            },
            lineHeight = 38.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(song.artist, color = Palette.Sun, fontSize = 19.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(18.dp))
        PillButton(
            when (audio) {
                Audio.FAILED -> "↻  ${t.retry}"
                Audio.IDLE -> "▶  ${t.listen}"
                else -> "↺  ${t.listenAgain}"
            },
            { if (live) onListen() },
            enabled = audio != Audio.LOADING,
            color = Color.White,
            content = Palette.Ink,
            fontSize = 16.sp,
        )
    }
}

/** Every team's points, in playing order; [highlight] is the team that just played. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Scoreboard(state: UiState, highlight: Int) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        state.teams.forEachIndexed { i, team ->
            val color = Palette.avatar(i)
            Row(
                Modifier
                    .background(color.copy(alpha = if (i == highlight) 0.28f else 0.12f), Pill)
                    .border(if (i == highlight) 2.dp else 1.dp, color.copy(alpha = if (i == highlight) 1f else 0.4f), Pill)
                    .padding(start = 5.dp, end = 14.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Token(team, i, 28.dp)
                Spacer(Modifier.width(8.dp))
                Text(team, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 110.dp))
                Spacer(Modifier.width(10.dp))
                Text("${state.scores.getOrElse(i) { 0 }}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = color.lighten(0.3f))
            }
        }
    }
}

/** Time is up: the songs of the turn (tap one to change its points) and the scores. */
@Composable
private fun TurnEndScreen(state: UiState, onToggle: (Int) -> Unit, onNext: () -> Unit) {
    val t = LocalStrings.current
    val sfx = LocalSfx.current
    val time = rememberTime()
    val color = Palette.avatar(state.team)
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "⏰", fontSize = 54.sp,
            modifier = Modifier.graphicsLayer { rotationZ = 14f * sin(time.value * 22f) * (1f - (time.value / 1.6f).coerceIn(0f, 1f)) },
        )
        Headline(t.timeUp, size = 32.sp)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Token(state.teamName, state.team, 36.dp)
            Spacer(Modifier.width(10.dp))
            Text(state.teamName, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(12.dp))
            val hop = remember { Animatable(0.4f) }
            LaunchedEffect(state.turnPoints) {
                hop.snapTo(1.5f)
                hop.animateTo(1f, spring(0.35f, 380f))
            }
            Text(
                "+${state.turnPoints}",
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                color = Palette.Mint,
                modifier = Modifier.graphicsLayer { scaleX = hop.value; scaleY = hop.value },
            )
        }
        Spacer(Modifier.height(10.dp))
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            state.played.forEachIndexed { i, played ->
                val tint = when (played.points) { 2 -> Palette.Mint; 1 -> Palette.Aqua; else -> Color.White }
                Panel(Modifier.fillMaxWidth().clip(Soft).clickable { sfx(Cue.SELECT, 0.8f + 0.22f * Rules.nextPoints(played.points)); onToggle(i) }, tint = tint) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(played.song.pack.emoji, fontSize = 20.sp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                played.song.title,
                                fontSize = 16.sp,
                                lineHeight = 19.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (played.points > 0) Color.White else Color.White.copy(alpha = 0.55f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(played.song.artist, fontSize = 13.sp, lineHeight = 16.sp, color = Color.White.copy(alpha = if (played.points > 0) 0.7f else 0.4f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(if (played.points > 0) "+${played.points}" else "✕", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = if (played.points > 0) tint else Palette.Pink)
                    }
                }
            }
            Text(t.fixHint, fontSize = 12.sp, color = Color.White.copy(alpha = 0.6f))
        }
        Spacer(Modifier.height(12.dp))
        Scoreboard(state, state.team)
        Spacer(Modifier.height(14.dp))
        PillButton(
            if (state.lastTurn) "🏆  ${t.seeResults}" else t.nextTeam(state.nextTeamName),
            onNext,
            Modifier.fillMaxWidth(),
            color = if (state.lastTurn) Palette.Pink else Palette.avatar(Rules.teamOf(state.turn + 1, state.teams.size.coerceAtLeast(1))),
            content = if (state.lastTurn) Color.White else Palette.Ink,
        )
    }
}

@Composable
private fun GameOverScreen(state: UiState, onPlayAgain: () -> Unit, onSetup: () -> Unit) {
    val t = LocalStrings.current
    val sfx = LocalSfx.current
    val winners = Rules.winners(state.scores)
    val ranking = Rules.ranking(state.scores)
    val champion = winners.firstOrNull() ?: 0
    // the ranking appears from the last place up, each line on a higher note
    var shown by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        if (shown < ranking.size) delay(900)
        while (shown < ranking.size) {
            shown++
            sfx(Cue.TICK, scaleRate(shown * 2))
            delay(420)
        }
    }
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Hummer(Modifier.size(150.dp), hat = Palette.avatar(champion), mood = 1f)
            Headline(if (winners.size > 1) t.tie else t.wins(state.teams.getOrElse(champion) { "" }), size = 34.sp)
            if (winners.size > 1) {
                Spacer(Modifier.height(4.dp))
                Text(winners.joinToString("  ·  ") { state.teams.getOrElse(it) { "" } }, color = Palette.Lilac, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(18.dp))
            ranking.forEachIndexed { k, team ->
                val place = Rules.place(state.scores, team)
                val color = Palette.avatar(team)
                val turn = animateFloatAsState(if (ranking.size - 1 - k < shown) 1f else 0f, spring(0.6f, 260f), label = "rank")
                Panel(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                        .graphicsLayer {
                            alpha = turn.value.coerceIn(0f, 1f)
                            rotationX = (1f - turn.value) * 80f
                            cameraDistance = 12f * density
                            val s = if (place == 1) 1.03f else 1f
                            scaleX = s; scaleY = s
                        },
                    tint = color,
                ) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = if (place == 1) 14.dp else 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (place == 1) "🏆" else "$place", fontSize = if (place == 1) 26.sp else 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.width(36.dp))
                        Spacer(Modifier.width(6.dp))
                        Token(state.teams.getOrElse(team) { "" }, team, 40.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(state.teams.getOrElse(team) { "" }, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Chip(t.points(state.scores.getOrElse(team) { 0 }), color)
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
            PillButton("🎶  ${t.playAgain}", onPlayAgain, Modifier.fillMaxWidth(), cue = null)
            TextButton(onClick = onSetup) { Text(t.editTeams, color = Palette.Aqua, fontWeight = FontWeight.SemiBold) }
        }
        Confetti(Modifier.matchParentSize(), colors = winners.map { Palette.avatar(it) } + listOf(Palette.Sun, Color.White))
    }
}

/** A note of a rising scale: the n-th sound of a run is a semitone higher than the one before. */
private fun scaleRate(n: Int) = 0.8f * 2f.pow(min(n, 14) / 12f)

/** A screen title: big, bold, standing on a hard coloured shadow. */
@Composable
private fun Headline(text: String, modifier: Modifier = Modifier, size: TextUnit = 30.sp, align: TextAlign = TextAlign.Center) {
    val drop = with(LocalDensity.current) { 3.dp.toPx() }
    Text(
        text,
        modifier = modifier,
        fontSize = size,
        lineHeight = size * 1.15f,
        fontWeight = FontWeight.Bold,
        textAlign = align,
        style = LocalTextStyle.current.copy(shadow = Shadow(Palette.Grape.lighten(0.12f), Offset(0f, drop), 0f)),
    )
}

@Composable
private fun Chip(text: String, color: Color) {
    Box(Modifier.background(color.copy(alpha = 0.18f), Pill).border(1.dp, color.copy(alpha = 0.35f), Pill)) {
        Text(
            text,
            color = color,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun PartyDialog(title: String, text: String, confirm: String, dismiss: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF2B1C63),
        titleContentColor = Color.White,
        textContentColor = Color.White.copy(alpha = 0.8f),
        shape = RoundedCornerShape(28.dp),
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm, color = Palette.Pink, fontWeight = FontWeight.Bold, fontSize = 17.sp) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismiss, color = Palette.Aqua, fontWeight = FontWeight.Bold, fontSize = 17.sp) } },
    )
}

@Composable
private fun LanguagePicker(selected: Lang, onSelect: (Lang) -> Unit) {
    val sfx = LocalSfx.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Lang.entries.forEach { lang ->
            val on = lang == selected
            Row(
                Modifier
                    .weight(1f)
                    .background(if (on) Palette.Aqua.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f), Pill)
                    .border(2.dp, if (on) Palette.Aqua else Color.White.copy(alpha = 0.08f), Pill)
                    .clip(Pill)
                    .clickable { if (!on) sfx(Cue.TAP, 1.15f); onSelect(lang) }
                    .padding(horizontal = 8.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(lang.flag, fontSize = 17.sp)
                Spacer(Modifier.width(6.dp))
                Text(lang.label, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, fontSize = 13.sp, maxLines = 1)
            }
        }
    }
}

/** A label with a minus button, the current number and a plus button. */
@Composable
private fun Stepper(
    emoji: String,
    label: String,
    value: Int,
    canDecrease: Boolean,
    canIncrease: Boolean,
    onChange: (Int) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(emoji, fontSize = 22.sp)
        Spacer(Modifier.width(10.dp))
        Text(label, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        RoundButton("−", { onChange(-1) }, enabled = canDecrease, size = 38.dp, rate = 0.85f)
        // the number hops when it changes
        val hop = remember { Animatable(1f) }
        LaunchedEffect(value) {
            hop.snapTo(1.35f)
            hop.animateTo(1f, spring(0.4f, 500f))
        }
        Text(
            "$value",
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(42.dp).graphicsLayer { scaleX = hop.value; scaleY = hop.value },
        )
        RoundButton("+", { onChange(1) }, enabled = canIncrease, size = 38.dp, rate = 1.2f)
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Palette.Aqua,
    unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
    focusedContainerColor = Color.White.copy(alpha = 0.07f),
    unfocusedContainerColor = Color.White.copy(alpha = 0.07f),
    errorContainerColor = Color.White.copy(alpha = 0.07f),
    errorBorderColor = Palette.Pink,
    cursorColor = Palette.Aqua,
)

/**
 * A card that flips around its vertical axis in perspective. It leans with the phone, lifts off the table while it
 * turns, and a sheen runs over it. The front is only composed once the card has turned past its edge.
 *
 * [nudge] makes a card that nobody has looked at yet sway a little; [shake] makes it tremble (the drum roll).
 */
@Composable
private fun FlipCard(
    up: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    nudge: Boolean = false,
    shake: Boolean = false,
    back: @Composable () -> Unit,
    front: @Composable () -> Unit,
) {
    val rotation = animateFloatAsState(
        targetValue = if (up) 180f else 0f,
        animationSpec = spring(0.62f, 170f),
        label = "flip",
    )
    val pastEdge by remember { derivedStateOf { rotation.value > 90f } }
    val tilt = LocalTilt.current
    val time = rememberTime()
    Box(modifier) {
        // the shadow the card leaves on the table: smaller and fainter while the card is lifted
        Box(
            Modifier.matchParentSize().drawBehind {
                val lift = sin(rotation.value.coerceIn(0f, 180f) / 180f * PI.toFloat())
                val w = size.width * (0.9f - 0.2f * lift)
                val centre = Offset(size.width / 2f, size.height * 1.02f)
                drawOval(
                    Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.45f - 0.2f * lift), Color.Transparent), centre, w / 2f),
                    Offset(centre.x - w / 2f, centre.y - size.height * 0.035f),
                    Size(w, size.height * 0.07f),
                )
            }
        )
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer {
                    val lift = sin(rotation.value.coerceIn(0f, 180f) / 180f * PI.toFloat())
                    val lean = tilt.value
                    rotationY = rotation.value + lean.x * 9f
                    rotationX = -lean.y * 7f
                    rotationZ = when {
                        shake -> 2.4f * sin(time.value * 41f)
                        nudge -> 1.3f * sin(time.value * 1.8f)
                        else -> 0f
                    }
                    val s = 1f + 0.05f * lift + if (shake) 0.03f * sin(time.value * 9f) else 0f
                    scaleX = s
                    scaleY = s
                    translationY = -10.dp.toPx() * lift
                    cameraDistance = 14f * density
                    shape = CardShape
                    clip = true
                }
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onTap),
        ) {
            // Gate on `up` too: hiding must be instant, not after the spring has swung past the edge.
            // Past the edge the face is turned round once more, so it never shows mirrored.
            Box(Modifier.fillMaxSize().graphicsLayer { rotationY = if (pastEdge) 180f else 0f }) {
                if (up && pastEdge) front() else back()
            }
            Box(
                Modifier.matchParentSize().drawBehind {
                    val sweep = (time.value * 0.16f + rotation.value / 180f + tilt.value.x * 0.4f).mod(1.5f)
                    val x = size.width * (-0.5f + 2f * sweep)
                    drawRect(
                        Brush.linearGradient(
                            0f to Color.Transparent, 0.5f to Color.White.copy(alpha = 0.16f), 1f to Color.Transparent,
                            start = Offset(x - size.width * 0.28f, 0f),
                            end = Offset(x + size.width * 0.28f, size.height * 0.45f),
                        )
                    )
                }
            )
        }
    }
}

/** The rules of the game, in the chosen language. Opened from the setup and discussion screens. */
@Composable
private fun RulesScreen(onBack: () -> Unit) {
    val t = LocalStrings.current
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundButton("←", onBack, Modifier.semantics { contentDescription = t.back })
            Spacer(Modifier.width(14.dp))
            Headline("📖 ${t.rulesTitle}", size = 32.sp, align = TextAlign.Start)
        }
        Spacer(Modifier.height(14.dp))
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            t.rulesSections.forEach { section ->
                Panel(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${section.emoji}  ${section.title}", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Palette.Sun)
                        section.lines.forEach { line ->
                            Row {
                                Text("•", color = Palette.Lilac, modifier = Modifier.width(18.dp))
                                Text(line, color = Color.White.copy(alpha = 0.9f))
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
