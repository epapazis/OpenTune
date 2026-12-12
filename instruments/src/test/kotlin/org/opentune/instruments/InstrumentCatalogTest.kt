package org.opentune.instruments

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.opentune.tuner.NoteMath

class InstrumentCatalogTest {

    private fun strings(id: String) = InstrumentCatalog.byId(id)!!.strings.joinToString(" ")

    // ---- Every preset the specification asks for ------------------------------------------

    @Test
    fun guitarPresets() {
        assertEquals("E2 A2 D3 G3 B3 E4", strings("guitar_standard"))
        assertEquals("D2 A2 D3 G3 B3 E4", strings("guitar_drop_d"))
        assertEquals("C2 G2 C3 F3 A3 D4", strings("guitar_drop_c"))
        assertEquals("D2 G2 D3 G3 B3 D4", strings("guitar_open_g"))
        assertEquals("D2 A2 D3 F#3 A3 D4", strings("guitar_open_d"))
        assertEquals("E2 B2 E3 G#3 B3 E4", strings("guitar_open_e"))
        assertEquals("D2 A2 D3 G3 A3 D4", strings("guitar_dadgad"))
        assertEquals("D#2 G#2 C#3 F#3 A#3 D#4", strings("guitar_half_step_down"))
        assertEquals("D2 G2 C3 F3 A3 D4", strings("guitar_whole_step_down"))
    }

    @Test
    fun bassPresets() {
        assertEquals("E1 A1 D2 G2", strings("bass_standard_4"))
        assertEquals("B0 E1 A1 D2 G2", strings("bass_standard_5"))
        assertEquals("B0 E1 A1 D2 G2 C3", strings("bass_standard_6"))
        assertEquals("D1 A1 D2 G2", strings("bass_drop_d"))
        assertTrue("at least two drop tunings", InstrumentCatalog.forInstrument(InstrumentType.BASS).count { "Drop" in it.name } >= 2)
    }

    @Test
    fun orchestralStrings() {
        assertEquals("G3 D4 A4 E5", strings("violin_standard"))
        assertEquals("C3 G3 D4 A4", strings("viola_standard"))
        assertEquals("C2 G2 D3 A3", strings("cello_standard"))
    }

    @Test
    fun ukulelePresets() {
        assertEquals("G4 C4 E4 A4", strings("ukulele_standard"))
        assertEquals("G3 C4 E4 A4", strings("ukulele_low_g"))
        assertEquals("D3 G3 B3 E4", strings("ukulele_baritone"))
    }

    @Test
    fun additionalInstruments() {
        assertEquals("G3 D4 A4 E5", strings("mandolin_standard"))
        assertEquals("G4 D3 G3 B3 D4", strings("banjo_open_g"))
        assertTrue(InstrumentCatalog.byId("piano_chromatic")!!.isChromatic)
        assertTrue(InstrumentCatalog.byId("chromatic_all")!!.isChromatic)
    }

    @Test
    fun everyRequiredInstrumentHasAtLeastOnePreset() {
        for (type in InstrumentType.entries) {
            assertTrue("$type has no preset", InstrumentCatalog.forInstrument(type).isNotEmpty())
        }
        assertEquals(InstrumentType.entries.toList(), InstrumentCatalog.instruments)
    }

    // ---- Data integrity ---------------------------------------------------------------------

    @Test
    fun idsAreUniqueAndLookupWorks() {
        val ids = InstrumentCatalog.presets.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        for (p in InstrumentCatalog.presets) assertEquals(p, InstrumentCatalog.byId(p.id))
        assertNull(InstrumentCatalog.byId("does_not_exist"))
    }

    @Test
    fun presetIdsAreStableBecauseHistoryAndFavouritesStoreThem() {
        // Renaming one of these would orphan saved favourites; change deliberately, with a migration.
        for (id in listOf("guitar_standard", "bass_standard_4", "violin_standard", "ukulele_standard", "chromatic_all")) {
            assertNotNull(id, InstrumentCatalog.byId(id))
        }
    }

    @Test
    fun builtInPresetsAreMarkedBuiltIn() {
        assertTrue(InstrumentCatalog.presets.all { it.builtIn })
    }

    @Test
    fun presetNamesAreNonBlankAndUniqueWithinAnInstrument() {
        for (type in InstrumentType.entries) {
            val names = InstrumentCatalog.forInstrument(type).map { it.name }
            assertTrue(names.all { it.isNotBlank() })
            assertEquals("duplicate names in $type", names.size, names.toSet().size)
        }
    }

    @Test
    fun noPresetRepeatsAnotherPresetOfTheSameInstrument() {
        for (type in InstrumentType.entries) {
            val sigs = InstrumentCatalog.forInstrument(type).map { it.strings }
            assertEquals("identical tunings in $type", sigs.size, sigs.toSet().size)
        }
    }

    // ---- Musical sanity ---------------------------------------------------------------------

    @Test
    fun standardGuitarFrequenciesMatchTheReferenceValues() {
        val expected = doubleArrayOf(82.41, 110.00, 146.83, 196.00, 246.94, 329.63)
        val actual = InstrumentCatalog.STANDARD_GUITAR.strings.map { NoteMath.frequencyOf(it) }
        for (i in expected.indices) assertEquals(expected[i], actual[i], 0.01)
    }

    @Test
    fun violinStringsAreTunedInPerfectFifths() {
        for (id in listOf("violin_standard", "viola_standard", "cello_standard", "mandolin_standard")) {
            val s = InstrumentCatalog.byId(id)!!.strings
            for (i in 1 until s.size) assertEquals("$id interval $i", 7, s[i].midi - s[i - 1].midi)
        }
    }

    @Test
    fun standardBassIsGuitarsLowestFourStringsAnOctaveDown() {
        val bass = InstrumentCatalog.byId("bass_standard_4")!!.strings
        val guitar = InstrumentCatalog.STANDARD_GUITAR.strings.take(4)
        for (i in 0 until 4) assertEquals(guitar[i].midi - 12, bass[i].midi)
    }

    @Test
    fun steppedDownGuitarTuningsAreStandardShiftedUniformly() {
        val std = InstrumentCatalog.STANDARD_GUITAR.strings
        val half = InstrumentCatalog.byId("guitar_half_step_down")!!.strings
        val whole = InstrumentCatalog.byId("guitar_whole_step_down")!!.strings
        for (i in std.indices) {
            assertEquals(std[i].midi - 1, half[i].midi)
            assertEquals(std[i].midi - 2, whole[i].midi)
        }
    }

    @Test
    fun dropTuningsLowerOnlyTheLowestString() {
        val std = InstrumentCatalog.STANDARD_GUITAR.strings
        val dropD = InstrumentCatalog.byId("guitar_drop_d")!!.strings
        assertEquals(std[0].midi - 2, dropD[0].midi)
        for (i in 1 until 6) assertEquals(std[i], dropD[i])
    }

    @Test
    fun standardUkuleleIsReentrant() {
        val s = InstrumentCatalog.byId("ukulele_standard")!!.strings
        assertTrue("G4 should be higher than C4", s[0].midi > s[1].midi)
        val lowG = InstrumentCatalog.byId("ukulele_low_g")!!.strings
        assertEquals(s[0].midi - 12, lowG[0].midi)
    }

    @Test
    fun allPresetNotesAreWithinTheDetectableRange() {
        for (p in InstrumentCatalog.presets) for (n in p.strings) {
            val f = NoteMath.frequencyOf(n)
            assertTrue("${p.id} $n = $f Hz is out of range", f in 25.0..5000.0)
        }
    }

    @Test
    fun summaryListsTheStrings() {
        assertEquals("E2 A2 D3 G3 B3 E4", InstrumentCatalog.STANDARD_GUITAR.summary)
        assertEquals("All notes", InstrumentCatalog.DEFAULT.summary)
        assertFalse(InstrumentCatalog.DEFAULT.summary.isEmpty())
    }

    @Test
    fun instrumentTypeLookupById() {
        for (t in InstrumentType.entries) assertEquals(t, InstrumentType.fromId(t.id))
        assertNull(InstrumentType.fromId("theremin"))
    }

    @Test
    fun customTuningsAreOfferedForTheInstrumentsTheSpecNames() {
        val custom = InstrumentType.entries.filter { it.supportsCustom }
        assertEquals(setOf(InstrumentType.GUITAR, InstrumentType.BASS, InstrumentType.UKULELE), custom.toSet())
    }
}
