// Copyright (C) 2026 Frédéric France
// SPDX-License-Identifier: GPL-3.0-or-later

package com.justelanote.app

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer

/**
 * Notes "blanches" (sans alteration) reperees par leur degre diatonique :
 * step = octave * 7 + index (Do = 0 ... Si = 6). Do4 (MIDI 60) = 28.
 * Monter d'un degre = monter d'une demi-interligne sur la portee.
 */
object Diatonic {
    private val semitones = intArrayOf(0, 2, 4, 5, 7, 9, 11)
    val names = listOf("Do", "Re", "Mi", "Fa", "Sol", "La", "Si")

    fun toMidi(step: Int): Int = (step.floorDiv(7) + 1) * 12 + semitones[step.mod(7)]

    /** Degre d'une note MIDI naturelle, ou null pour une note alteree (touche noire). */
    fun fromMidi(midi: Int): Int? {
        val i = semitones.indexOf(midi.mod(12))
        return if (i < 0) null else (midi.floorDiv(12) - 1) * 7 + i
    }

    fun name(step: Int): String = names[step.mod(7)]
    fun index(step: Int): Int = step.mod(7)
}

/**
 * Cles. Les glyphes sont ceux de la police SMuFL Bravura (OFL) :
 * [glyphPosition] est la ligne sur laquelle la cle s'enroule (position 0 =
 * 1re ligne du bas, 2 = 2e ligne, ...). [bottomLineStep] est le degre
 * diatonique ecrit sur la 1re ligne.
 *
 * La cle de sol "ottava bassa" (petit 8 dessous) est celle des tenors :
 * elle se lit comme une cle de sol mais sonne une octave plus bas.
 */
enum class Clef(
    val label: String,
    val glyph: String,
    val glyphPosition: Int,
    val bottomLineStep: Int,
    val writtenOffset: Int = 0
) {
    TREBLE("Cle de sol", "\uE050", 2, 30),              // Mi4 sur la 1re ligne
    TREBLE_8VB("Cle de sol 8", "\uE052", 2, 30, 7),     // ecrit comme en sol, sonne 8ve en dessous
    BASS("Cle de fa", "\uE062", 6, 18);                 // Sol2 sur la 1re ligne

    /** Degre ecrit sur la portee pour un degre reellement chante/joue. */
    fun writtenStep(soundingStep: Int): Int = soundingStep + writtenOffset

    /** Hauteur reelle (MIDI) d'un degre ecrit. */
    fun soundingMidi(writtenStep: Int): Int = Diatonic.toMidi(writtenStep - writtenOffset)

    /** Position (degre ecrit) sur la portee (0 = 1re ligne, 1 = 1er interligne, 8 = 5e ligne). */
    fun positionOf(step: Int): Int = step - bottomLineStep
    fun stepAt(position: Int): Int = position + bottomLineStep
}

/** Pupitres de chorale : cle de lecture et tessiture confortable (MIDI, hauteur reelle). */
enum class Pupitre(val label: String, val clef: Clef, val range: IntRange) {
    SOPRANO("Soprano", Clef.TREBLE, 60..79),    // Do4 - Sol5
    ALTO("Alto", Clef.TREBLE, 55..72),          // Sol3 - Do5
    TENOR("Tenor", Clef.TREBLE_8VB, 48..67),    // Do3 - Sol4
    BASSE("Basse", Clef.BASS, 40..62);          // Mi2 - Re4

    /** Degres diatoniques reels (notes naturelles) de la tessiture. */
    val steps: List<Int> get() = range.mapNotNull { Diatonic.fromMidi(it) }.distinct()
}

private const val NOTEHEAD_WHOLE = "\uE0A2"
private const val NOTEHEAD_WIDTH = 1.688f // en interlignes (metadonnees Bravura)

/** Libelle de la position d'une note sur la portee ("2e ligne", "1er interligne"...). */
fun positionLabel(pos: Int): String = when {
    pos in 0..8 && pos % 2 == 0 -> if (pos == 0) "1re ligne" else "${pos / 2 + 1}e ligne"
    pos in 1..7 -> if (pos == 1) "1er interligne" else "${(pos + 1) / 2}e interligne"
    pos == -1 -> "sous la portee"
    pos == 9 -> "au-dessus de la portee"
    pos < -1 -> "${-pos / 2} ligne(s) sup. en dessous"
    else -> "${(pos - 8) / 2} ligne(s) sup. au-dessus"
}

/**
 * Portee a 5 lignes avec une cle et, eventuellement, une ronde au degre ecrit [step].
 * Hauteur conseillee : au moins 14 interlignes pour loger 3 lignes
 * supplementaires de part et d'autre.
 */
@Composable
fun Staff(
    clef: Clef,
    step: Int?,
    modifier: Modifier = Modifier,
    noteColor: Color = MaterialTheme.colorScheme.onSurface,
    lineColor: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    val measurer = rememberTextMeasurer()
    val bravura = remember { FontFamily(Font(R.font.bravura)) }

    Canvas(modifier) {
        val sp = size.height / 14f          // interligne
        val centerY = size.height / 2f      // 3e ligne = position 4
        fun y(pos: Int) = centerY + (4 - pos) * sp / 2f
        val left = sp * 0.5f
        val right = size.width - sp * 0.5f

        // 5 lignes
        for (p in 0..8 step 2) {
            drawLine(lineColor, Offset(left, y(p)), Offset(right, y(p)), strokeWidth = sp * 0.13f)
        }

        val style = TextStyle(fontFamily = bravura, fontSize = (4 * sp).toSp())
        drawGlyph(measurer, clef.glyph, style, left + sp * 0.6f, y(clef.glyphPosition), lineColor)

        if (step != null) {
            val pos = clef.positionOf(step)
            val noteX = size.width * 0.58f
            val headW = NOTEHEAD_WIDTH * sp
            // Lignes supplementaires
            val ledgers = when {
                pos <= -2 -> (-2 downTo pos).filter { it % 2 == 0 }
                pos >= 10 -> (10..pos).filter { it % 2 == 0 }
                else -> emptyList()
            }
            for (p in ledgers) {
                drawLine(
                    lineColor,
                    Offset(noteX - sp * 0.4f, y(p)),
                    Offset(noteX + headW + sp * 0.4f, y(p)),
                    strokeWidth = sp * 0.16f
                )
            }
            drawGlyph(measurer, NOTEHEAD_WHOLE, style, noteX, y(pos), noteColor)
        }
    }
}

/** Dessine un glyphe SMuFL avec son origine (ligne de base) en (x, baselineY). */
private fun DrawScope.drawGlyph(
    measurer: TextMeasurer,
    glyph: String,
    style: TextStyle,
    x: Float,
    baselineY: Float,
    color: Color
) {
    val layout = measurer.measure(glyph, style)
    drawText(layout, color = color, topLeft = Offset(x, baselineY - layout.firstBaseline))
}
