// Copyright (C) 2026 Frédéric France
// SPDX-License-Identifier: GPL-3.0-or-later

package com.justelanote.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SolfegeTest {

    @Test
    fun diatonic_roundTrip() {
        assertEquals(28, Diatonic.fromMidi(60)) // Do4
        assertEquals(60, Diatonic.toMidi(28))
        assertEquals(69, Diatonic.toMidi(Diatonic.fromMidi(69)!!)) // La4
        assertNull(Diatonic.fromMidi(61)) // Do#4 : pas une note naturelle
        for (midi in 23..96) {
            Diatonic.fromMidi(midi)?.let { assertEquals(midi, Diatonic.toMidi(it)) }
        }
        assertEquals("Sol", Diatonic.name(Diatonic.fromMidi(67)!!))
    }

    @Test
    fun clefs_placeExpectedNotesOnLines() {
        // Cle de sol : Mi4 sur la 1re ligne, Sol4 sur la 2e, Fa5 sur la 5e.
        assertEquals(0, Clef.TREBLE.positionOf(Diatonic.fromMidi(64)!!))
        assertEquals(2, Clef.TREBLE.positionOf(Diatonic.fromMidi(67)!!))
        assertEquals(8, Clef.TREBLE.positionOf(Diatonic.fromMidi(77)!!))
        // Cle de fa : Sol2 sur la 1re ligne, Fa3 sur la 4e, Do4 = 1re ligne sup. au-dessus.
        assertEquals(0, Clef.BASS.positionOf(Diatonic.fromMidi(43)!!))
        assertEquals(6, Clef.BASS.positionOf(Diatonic.fromMidi(53)!!))
        assertEquals(10, Clef.BASS.positionOf(Diatonic.fromMidi(60)!!))
    }

    @Test
    fun tenorClef_soundsOctaveLower() {
        val do3 = Diatonic.fromMidi(48)!!
        val written = Clef.TREBLE_8VB.writtenStep(do3)
        // Do3 chante s'ecrit comme un Do4 en cle de sol (1 ligne sup. en dessous)
        assertEquals(-2, Clef.TREBLE_8VB.positionOf(written))
        assertEquals(48, Clef.TREBLE_8VB.soundingMidi(written))
    }

    @Test
    fun pupitres_rangesAreNaturalNotesOnly() {
        Pupitre.entries.forEach { p ->
            assertTrue(p.steps.isNotEmpty())
            p.steps.forEach { assertTrue(Diatonic.toMidi(it) in p.range) }
        }
    }

    @Test
    fun levels_growOutward() {
        val l1 = SolfegeLevels.steps(Clef.TREBLE, 1)
        val l4 = SolfegeLevels.steps(Clef.TREBLE, 4)
        assertEquals(9, l1.size)
        assertTrue(l4.containsAll(l1))
    }

    @Test
    fun weightedPick_favoursHeavyItems() {
        val rnd = Random(42)
        val counts = IntArray(2)
        repeat(10_000) {
            val i = weightedPick(listOf(0, 1), rnd) { if (it == 0) 1.0 else 3.0 }
            counts[i]++
        }
        assertTrue(counts[1] > counts[0] * 2)
    }

    @Test
    fun noteStat_unseenNoteIsFiftyPercent() {
        assertEquals(0.5, NoteStat(0, 0).errorRate, 1e-9)
        assertTrue(NoteStat(0, 5).errorRate > NoteStat(5, 0).errorRate)
    }

    @Test
    fun positionLabels() {
        assertEquals("1re ligne", positionLabel(0))
        assertEquals("2e ligne", positionLabel(2))
        assertEquals("1er interligne", positionLabel(1))
        assertEquals("4e interligne", positionLabel(7))
    }
}
