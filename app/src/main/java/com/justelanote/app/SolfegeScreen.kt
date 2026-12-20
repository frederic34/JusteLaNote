// Copyright (C) 2026 Frédéric France
// SPDX-License-Identifier: GPL-3.0-or-later

package com.justelanote.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

private val okGreen = Color(0xFF4CAF50)

private enum class SolfegeMode(val label: String, val track: String) {
    LECTURE("Lecture", "lecture"),
    CHANT("Chant", "chant")
}

private enum class Phase { MENU, PLAYING, RESULTS }

/** Bilan d'une manche. */
private data class RoundResult(
    val mode: SolfegeMode,
    val correct: Int,
    val total: Int,
    val bestStreak: Int,
    val unlockedLevel: Int?
) {
    val accuracy: Double get() = if (total == 0) 0.0 else correct.toDouble() / total
}

private const val LECTURE_SECONDS = 60
private const val CHANT_NOTES = 10
private const val CHANT_TOLERANCE_CENTS = 40.0
private const val CHANT_HOLD_MS = 700L

/**
 * Module solfege pour choristes : lecture de notes chronometree dans la cle
 * de son pupitre, et chant de notes lues (valide au micro par YIN, octave
 * ignoree comme dans l'entrainement).
 */
@Composable
fun SolfegeScreen(
    notePlayer: NotePlayer,
    hasPermission: () -> Boolean,
    requestPermission: (callback: (Boolean) -> Unit) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val progress = remember { SolfegeProgress(context) }
    var pupitre by remember { mutableStateOf(progress.lastPupitre) }
    var mode by remember { mutableStateOf(SolfegeMode.LECTURE) }
    var phase by remember { mutableStateOf(Phase.MENU) }
    var result by remember { mutableStateOf<RoundResult?>(null) }
    var round by remember { mutableIntStateOf(0) } // relance les effets a chaque manche

    BackHandler(enabled = phase != Phase.MENU) { phase = Phase.MENU }

    fun finish(r: RoundResult) {
        result = r
        phase = Phase.RESULTS
    }

    Surface(modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize()) {
            when (phase) {
                Phase.MENU -> SolfegeMenu(
                    pupitre = pupitre,
                    level = progress.level(pupitre),
                    mode = mode,
                    onPupitre = { pupitre = it; progress.lastPupitre = it },
                    onMode = { mode = it },
                    onStart = { round++; phase = Phase.PLAYING }
                )

                Phase.PLAYING -> key(round) {
                    when (mode) {
                        SolfegeMode.LECTURE -> ReadingGame(
                            pupitre, progress, notePlayer, onDone = ::finish
                        )
                        SolfegeMode.CHANT -> SingingGame(
                            pupitre, progress, notePlayer, hasPermission, requestPermission,
                            onDone = ::finish
                        )
                    }
                }

                Phase.RESULTS -> result?.let { r ->
                    ResultsView(
                        r, pupitre, progress,
                        onReplay = { round++; phase = Phase.PLAYING },
                        onMenu = { phase = Phase.MENU }
                    )
                }
            }

            IconButton(
                onClick = { if (phase == Phase.MENU) onBack() else phase = Phase.MENU },
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_back),
                    contentDescription = if (phase == Phase.MENU) "Retour" else "Menu solfege"
                )
            }
        }
    }
}

@Composable
private fun SolfegeMenu(
    pupitre: Pupitre,
    level: Int,
    mode: SolfegeMode,
    onPupitre: (Pupitre) -> Unit,
    onMode: (SolfegeMode) -> Unit,
    onStart: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Spacer(Modifier.height(32.dp))
        Text("Solfege", style = MaterialTheme.typography.headlineMedium)
        Text("Lecture de notes pour choristes", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(24.dp))

        Text("Pupitre", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pupitre.entries.forEach { p ->
                FilterChip(selected = p == pupitre, onClick = { onPupitre(p) }, label = { Text(p.label) })
            }
        }
        Spacer(Modifier.height(8.dp))
        Staff(pupitre.clef, step = null, modifier = Modifier.fillMaxWidth(0.7f).height(90.dp))
        Text(pupitre.clef.label, style = MaterialTheme.typography.bodySmall)

        Spacer(Modifier.height(20.dp))
        Text("Exercice", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SolfegeMode.entries.forEach { m ->
                FilterChip(selected = m == mode, onClick = { onMode(m) }, label = { Text(m.label) })
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            when (mode) {
                SolfegeMode.LECTURE ->
                    "Nommez un maximum de notes en $LECTURE_SECONDS s.\nNiveau $level / ${SolfegeLevels.max} : " +
                        levelDescription(level)
                SolfegeMode.CHANT ->
                    "Chantez $CHANT_NOTES notes lues sur la portee, dans votre tessiture.\n" +
                        "Tenez la note juste un instant pour valider."
            },
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onStart) { Text("Commencer") }
    }
}

private fun levelDescription(level: Int) = when (level) {
    1 -> "notes dans la portee"
    2 -> "+ 1 ligne supplementaire"
    3 -> "+ 2 lignes supplementaires"
    else -> "+ 3 lignes supplementaires"
}

/** Lecture chronometree : une ronde s'affiche, on tape son nom. */
@Composable
private fun ReadingGame(
    pupitre: Pupitre,
    progress: SolfegeProgress,
    notePlayer: NotePlayer,
    onDone: (RoundResult) -> Unit
) {
    val clef = pupitre.clef
    val level = remember { progress.level(pupitre) }
    val steps = remember { SolfegeLevels.steps(clef, level) }
    val track = SolfegeMode.LECTURE.track

    var current by remember { mutableIntStateOf(progress.pick(track, clef, steps, null)) }
    var timeLeft by remember { mutableIntStateOf(LECTURE_SECONDS) }
    var correct by remember { mutableIntStateOf(0) }
    var total by remember { mutableIntStateOf(0) }
    var streak by remember { mutableIntStateOf(0) }
    var bestStreak by remember { mutableIntStateOf(0) }
    // null = en attente de reponse ; true/false = retour affiche
    var feedback by remember { mutableStateOf<Boolean?>(null) }
    var answerCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        while (timeLeft > 0) {
            delay(1000)
            timeLeft--
        }
        val unlocked = if (
            total >= SolfegeLevels.UNLOCK_MIN_ANSWERS &&
            correct.toDouble() / total >= SolfegeLevels.UNLOCK_ACCURACY &&
            level < SolfegeLevels.max
        ) {
            progress.setLevel(pupitre, level + 1); level + 1
        } else null
        onDone(RoundResult(SolfegeMode.LECTURE, correct, total, bestStreak, unlocked))
    }

    // Apres chaque reponse : petite pause pour voir le retour, puis note suivante.
    LaunchedEffect(answerCount) {
        val fb = feedback ?: return@LaunchedEffect
        delay(if (fb) 450 else 1300)
        current = progress.pick(track, clef, steps, current)
        feedback = null
    }

    fun answer(index: Int) {
        if (feedback != null || timeLeft == 0) return
        val ok = index == Diatonic.index(current)
        progress.record(track, clef, current, ok)
        NoteLibrary.noteForMidi(clef.soundingMidi(current))?.let {
            notePlayer.playNote(it, Instruments.piano, 700)
        }
        total++
        if (ok) {
            correct++; streak++; bestStreak = maxOf(bestStreak, streak)
        } else streak = 0
        feedback = ok
        answerCount++
    }

    val noteColor by animateColorAsState(
        when (feedback) {
            true -> okGreen
            false -> MaterialTheme.colorScheme.error
            null -> MaterialTheme.colorScheme.onSurface
        },
        label = "noteColor"
    )

    Column(
        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("$timeLeft s", style = MaterialTheme.typography.titleLarge)
            Text("Score $correct", style = MaterialTheme.typography.titleLarge)
            Text("Serie $streak", style = MaterialTheme.typography.titleLarge)
        }
        LinearProgressIndicator(
            progress = { timeLeft / LECTURE_SECONDS.toFloat() },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        )
        Spacer(Modifier.height(16.dp))
        Staff(clef, current, Modifier.fillMaxWidth().height(200.dp), noteColor = noteColor)
        Box(Modifier.height(32.dp), contentAlignment = Alignment.Center) {
            if (feedback == false) {
                Text(
                    "C'etait ${Diatonic.name(current)} (${positionLabel(clef.positionOf(current))})",
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
        Spacer(Modifier.weight(1f))
        NoteNameButtons(enabled = feedback == null, onAnswer = ::answer)
    }
}

/** Do Re Mi Fa / Sol La Si, en gros boutons faciles a taper vite. */
@Composable
private fun NoteNameButtons(enabled: Boolean, onAnswer: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(0..3, 4..6).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { i ->
                    Button(
                        onClick = { onAnswer(i) },
                        enabled = enabled,
                        modifier = Modifier.weight(1f).height(64.dp)
                    ) { Text(Diatonic.names[i], style = MaterialTheme.typography.titleLarge) }
                }
            }
        }
    }
}

/** Chant : la note s'affiche, on la chante, le micro valide. */
@Composable
private fun SingingGame(
    pupitre: Pupitre,
    progress: SolfegeProgress,
    notePlayer: NotePlayer,
    hasPermission: () -> Boolean,
    requestPermission: (callback: (Boolean) -> Unit) -> Unit,
    onDone: (RoundResult) -> Unit
) {
    val clef = pupitre.clef
    val track = SolfegeMode.CHANT.track
    val written = remember { pupitre.steps.map { clef.writtenStep(it) } }

    var granted by remember { mutableStateOf(hasPermission()) }
    var current by remember { mutableIntStateOf(progress.pick(track, clef, written, null)) }
    var index by remember { mutableIntStateOf(0) }
    var correct by remember { mutableIntStateOf(0) }
    var streak by remember { mutableIntStateOf(0) }
    var bestStreak by remember { mutableIntStateOf(0) }
    var cents by remember { mutableStateOf<Double?>(null) }
    var success by remember { mutableStateOf(false) }
    var listening by remember { mutableStateOf(true) }
    val engine = remember { TunerEngine() }
    val target = NoteLibrary.noteForMidi(clef.soundingMidi(current))

    LaunchedEffect(Unit) { if (!granted) requestPermission { granted = it } }

    fun next(ok: Boolean) {
        progress.record(track, clef, current, ok)
        if (ok) {
            correct++; streak++; bestStreak = maxOf(bestStreak, streak)
        } else streak = 0
        if (index + 1 >= CHANT_NOTES) {
            onDone(RoundResult(SolfegeMode.CHANT, correct, CHANT_NOTES, bestStreak, null))
        } else {
            index++
            current = progress.pick(track, clef, written, current)
            cents = null
        }
    }

    // Ecoute continue ; relancee a chaque note. Coupee pendant la note de
    // reference pour ne pas se valider soi-meme avec le haut-parleur.
    LaunchedEffect(granted, current, listening) {
        if (!granted || !listening || target == null) return@LaunchedEffect
        var holdStart = 0L
        engine.run { freq, _ ->
            if (success) return@run
            val c = freq?.let { NoteLibrary.centsOffIgnoringOctave(it, target) }
            cents = c
            val now = System.currentTimeMillis()
            if (c != null && abs(c) <= CHANT_TOLERANCE_CENTS) {
                if (holdStart == 0L) holdStart = now
                if (now - holdStart >= CHANT_HOLD_MS) success = true
            } else holdStart = 0L
        }
    }

    LaunchedEffect(success) {
        if (!success) return@LaunchedEffect
        delay(600)
        success = false
        next(true)
    }

    LaunchedEffect(listening) {
        if (listening) return@LaunchedEffect
        delay(1600)
        listening = true
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Note ${index + 1} / $CHANT_NOTES", style = MaterialTheme.typography.titleLarge)
        Text("Serie $streak", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(16.dp))
        Staff(
            clef, current, Modifier.fillMaxWidth().height(200.dp),
            noteColor = if (success) okGreen else MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(16.dp))

        when {
            !granted -> Text(
                "Le micro est necessaire pour ce mode.",
                color = MaterialTheme.colorScheme.error
            )
            success -> Text(
                "Juste ! (${Diatonic.name(current)})",
                color = okGreen, style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            !listening -> Text("Ecoutez...", style = MaterialTheme.typography.headlineSmall)
            else -> PitchHint(cents)
        }

        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(
                onClick = {
                    target?.let { notePlayer.playNote(it, Instruments.piano, 1300) }
                    listening = false
                },
                enabled = listening && !success
            ) { Text("Ecouter la note") }
            OutlinedButton(onClick = { next(false) }, enabled = !success) { Text("Passer") }
        }
    }
}

/** Indication simple : trop bas / trop haut / juste, avec l'ecart en cents. */
@Composable
private fun PitchHint(cents: Double?) {
    val text = when {
        cents == null -> "Chantez la note..."
        abs(cents) <= CHANT_TOLERANCE_CENTS -> "Tenez..."
        cents < 0 -> "Trop bas (${cents.roundToInt()} cents)"
        else -> "Trop haut (+${cents.roundToInt()} cents)"
    }
    val color = when {
        cents == null -> MaterialTheme.colorScheme.onSurfaceVariant
        abs(cents) <= CHANT_TOLERANCE_CENTS -> okGreen
        else -> MaterialTheme.colorScheme.onSurface
    }
    Text(text, color = color, style = MaterialTheme.typography.headlineSmall)
}

@Composable
private fun ResultsView(
    r: RoundResult,
    pupitre: Pupitre,
    progress: SolfegeProgress,
    onReplay: () -> Unit,
    onMenu: () -> Unit
) {
    val clef = pupitre.clef
    val steps = when (r.mode) {
        SolfegeMode.LECTURE -> SolfegeLevels.steps(clef, progress.level(pupitre))
        SolfegeMode.CHANT -> pupitre.steps.map { clef.writtenStep(it) }
    }
    val weakest = remember { progress.weakest(r.mode.track, clef, steps) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Bilan", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))
        Text("${r.correct} / ${r.total} justes", style = MaterialTheme.typography.headlineSmall)
        Text("Precision ${(r.accuracy * 100).roundToInt()} %  -  meilleure serie ${r.bestStreak}")
        r.unlockedLevel?.let {
            Spacer(Modifier.height(12.dp))
            Text(
                "Niveau $it debloque : ${levelDescription(it)} !",
                color = okGreen, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
            )
        }
        if (r.mode == SolfegeMode.LECTURE && r.unlockedLevel == null && progress.level(pupitre) < SolfegeLevels.max) {
            Text(
                "Niveau suivant : ${SolfegeLevels.UNLOCK_MIN_ANSWERS} reponses et " +
                    "${(SolfegeLevels.UNLOCK_ACCURACY * 100).roundToInt()} % de precision",
                style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center
            )
        }
        if (weakest.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            Text("A retravailler", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                weakest.forEach { s ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Staff(clef, s, Modifier.width(96.dp).height(90.dp))
                        Text(Diatonic.name(s), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onReplay) { Text("Rejouer") }
            OutlinedButton(onClick = onMenu) { Text("Menu") }
        }
    }
}
