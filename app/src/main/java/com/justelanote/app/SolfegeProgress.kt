// Copyright (C) 2026 Frédéric France
// SPDX-License-Identifier: GPL-3.0-or-later

package com.justelanote.app

import android.content.Context
import kotlin.random.Random

/**
 * Niveaux de lecture : etendue de la portee utilisee (positions, 0 = 1re ligne).
 * On commence dans la portee puis on ajoute les lignes supplementaires.
 */
object SolfegeLevels {
    val ranges = listOf(
        0..8,    // 1 : dans la portee
        -2..10,  // 2 : + 1 ligne supplementaire
        -4..12,  // 3 : + 2 lignes supplementaires
        -6..14   // 4 : + 3 lignes supplementaires
    )
    val max get() = ranges.size

    fun steps(clef: Clef, level: Int): List<Int> =
        ranges[(level - 1).coerceIn(0, ranges.lastIndex)].map { clef.stepAt(it) }

    /** Seuils de deblocage du niveau suivant a la fin d'une manche. */
    const val UNLOCK_MIN_ANSWERS = 15
    const val UNLOCK_ACCURACY = 0.85
}

/** Reussites / erreurs cumulees pour une note. */
data class NoteStat(val correct: Int, val wrong: Int) {
    /** Taux d'erreur lisse (a priori 50 %) : une note jamais vue sort souvent. */
    val errorRate: Double get() = (wrong + 1.0) / (correct + wrong + 2.0)
}

/**
 * Progression persistante (SharedPreferences) : niveau atteint par pupitre et
 * statistiques par note. Sert a choisir la note suivante en privilegiant
 * celles qu'on confond (repetition espacee simplifiee).
 */
class SolfegeProgress(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("solfege", Context.MODE_PRIVATE)

    fun level(pupitre: Pupitre): Int = prefs.getInt("level_${pupitre.name}", 1)

    fun setLevel(pupitre: Pupitre, level: Int) {
        prefs.edit().putInt("level_${pupitre.name}", level.coerceIn(1, SolfegeLevels.max)).apply()
    }

    var lastPupitre: Pupitre
        get() = runCatching { Pupitre.valueOf(prefs.getString("pupitre", null)!!) }.getOrDefault(Pupitre.SOPRANO)
        set(value) = prefs.edit().putString("pupitre", value.name).apply()

    /** [track] separe les statistiques de lecture et de chant. */
    private fun key(track: String, clef: Clef, step: Int) = "stat_${track}_${clef.name}_$step"

    fun stat(track: String, clef: Clef, step: Int): NoteStat {
        val raw = prefs.getString(key(track, clef, step), null)?.split(',')
        return NoteStat(
            raw?.getOrNull(0)?.toIntOrNull() ?: 0,
            raw?.getOrNull(1)?.toIntOrNull() ?: 0
        )
    }

    fun record(track: String, clef: Clef, step: Int, correct: Boolean) {
        val s = stat(track, clef, step)
        val updated = if (correct) s.copy(correct = s.correct + 1) else s.copy(wrong = s.wrong + 1)
        prefs.edit().putString(key(track, clef, step), "${updated.correct},${updated.wrong}").apply()
    }

    /** Les notes les plus souvent ratees (au moins une erreur), pour le bilan. */
    fun weakest(track: String, clef: Clef, steps: List<Int>, count: Int = 3): List<Int> =
        steps.map { it to stat(track, clef, it) }
            .filter { it.second.wrong > 0 }
            .sortedByDescending { it.second.errorRate }
            .take(count)
            .map { it.first }

    /**
     * Tire la note suivante parmi [steps], ponderee par le taux d'erreur, en
     * evitant de redonner [previous].
     */
    fun pick(track: String, clef: Clef, steps: List<Int>, previous: Int?, random: Random = Random): Int =
        weightedPick(steps.filter { it != previous }.ifEmpty { steps }, random) {
            0.5 + 3.0 * stat(track, clef, it).errorRate
        }
}

/** Tirage pondere (poids > 0). */
fun <T> weightedPick(items: List<T>, random: Random = Random, weight: (T) -> Double): T {
    val weights = items.map(weight)
    var r = random.nextDouble() * weights.sum()
    for (i in items.indices) {
        r -= weights[i]
        if (r <= 0) return items[i]
    }
    return items.last()
}
