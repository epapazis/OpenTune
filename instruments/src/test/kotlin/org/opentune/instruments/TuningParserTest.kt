package org.opentune.instruments

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.opentune.tuner.Note

class TuningParserTest {

    private fun ok(text: String): List<Note> = (TuningParser.parse(text) as TuningParser.Result.Ok).strings

    private fun error(text: String): String = (TuningParser.parse(text) as TuningParser.Result.Error).message

    @Test
    fun parsesSpaceCommaAndSemicolonSeparatedNotes() {
        val expected = listOf(40, 45, 50, 55, 59, 64)
        assertEquals(expected, ok("E2 A2 D3 G3 B3 E4").map { it.midi })
        assertEquals(expected, ok("E2, A2, D3, G3, B3, E4").map { it.midi })
        assertEquals(expected, ok("E2;A2;D3;G3;B3;E4").map { it.midi })
        assertEquals(expected, ok("  E2   A2\tD3\nG3 ,B3  E4  ").map { it.midi })
    }

    @Test
    fun acceptsSharpsAndFlats() {
        assertEquals(listOf(38, 45, 50, 54, 57, 62), ok("D2 A2 D3 F#3 A3 D4").map { it.midi })
        assertEquals(listOf(46, 51), ok("Bb2 Eb3").map { it.midi })
        assertEquals(listOf(54), ok("F♯3").map { it.midi })
    }

    @Test
    fun rejectsEmptyInput() {
        assertTrue(error("").contains("at least one"))
        assertTrue(error("   ,; ").contains("at least one"))
    }

    @Test
    fun namesTheOffendingToken() {
        assertTrue(error("E2 A2 H3").contains("H3"))
        assertTrue(error("E2 A").contains("\"A\""))
        assertTrue(error("E2 C##4").contains("C##4"))
    }

    @Test
    fun limitsTheNumberOfStrings() {
        assertEquals(12, ok(List(12) { "E2" }.joinToString(" ")).size)
        assertTrue(error(List(13) { "E2" }.joinToString(" ")).contains("12"))
    }

    @Test
    fun formatIsTheInverseOfParse() {
        val text = "D2 A2 D3 F#3 A3 D4"
        assertEquals(text, TuningParser.format(ok(text)))
        // Flats normalise to sharps.
        assertEquals("A#2 D#3", TuningParser.format(ok("Bb2 Eb3")))
        for (p in InstrumentCatalog.presets.filterNot { it.isChromatic }) {
            assertEquals(p.strings, ok(TuningParser.format(p.strings)))
        }
    }

    @Test
    fun validatesNames() {
        assertNull(TuningParser.validateName("My tuning"))
        assertNull(TuningParser.validateName("x".repeat(40)))
        assertNotNull(TuningParser.validateName(""))
        assertNotNull(TuningParser.validateName("   "))
        assertNotNull(TuningParser.validateName("x".repeat(41)))
    }
}

class CustomPresetIdsTest {
    @Test
    fun roundTripsRowIds() {
        for (row in longArrayOf(1, 42, 9_000_000_000L)) {
            assertEquals(row, CustomPresetIds.rowIdOf(CustomPresetIds.forRow(row)))
        }
    }

    @Test
    fun builtInIdsAreNeverMistakenForCustomOnes() {
        for (p in InstrumentCatalog.presets) {
            assertNull(p.id, CustomPresetIds.rowIdOf(p.id))
            assertEquals(false, CustomPresetIds.isCustom(p.id))
        }
        assertNull(CustomPresetIds.rowIdOf("custom_"))
        assertNull(CustomPresetIds.rowIdOf("custom_abc"))
        assertEquals(true, CustomPresetIds.isCustom("custom_7"))
    }
}
