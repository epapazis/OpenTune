package org.opentune.metronome

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MetronomeConfigTest {

    private fun rejects(block: () -> Any) {
        try {
            block()
            throw AssertionError("expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            // ok
        }
    }

    @Test
    fun bpmRangeIs30To300() {
        MetronomeConfig(bpm = 30)
        MetronomeConfig(bpm = 300)
        rejects { MetronomeConfig(bpm = 29) }
        rejects { MetronomeConfig(bpm = 301) }
        assertEquals(30, MetronomeConfig().withBpmClamped(5).bpm)
        assertEquals(300, MetronomeConfig().withBpmClamped(999).bpm)
        assertEquals(123, MetronomeConfig().withBpmClamped(123).bpm)
    }

    @Test
    fun accentCountMustMatchTheSignature() {
        rejects { MetronomeConfig(signature = TimeSignature.THREE_FOUR, accents = listOf(BeatAccent.STRONG)) }
        rejects { MetronomeConfig(volume = 1.2f) }
    }

    @Test
    fun changingSignatureResetsAccentsToTheDefaultPattern() {
        val cfg = MetronomeConfig().withAccentCycled(2).withSignature(TimeSignature.SIX_EIGHT)
        assertEquals(TimeSignature.SIX_EIGHT, cfg.signature)
        assertEquals(TimeSignature.SIX_EIGHT.defaultAccents(), cfg.accents)
        assertEquals(6, cfg.accents.size)
    }

    @Test
    fun tappingABeatCyclesItsAccent() {
        var cfg = MetronomeConfig()
        val seen = mutableListOf<BeatAccent>()
        repeat(4) {
            cfg = cfg.withAccentCycled(1)
            seen.add(cfg.accents[1])
        }
        // Beat 1 starts WEAK; each tap advances weak → muted → strong → medium → weak.
        assertEquals(listOf(BeatAccent.MUTED, BeatAccent.STRONG, BeatAccent.MEDIUM, BeatAccent.WEAK), seen)
        // The other beats are untouched.
        assertEquals(BeatAccent.STRONG, cfg.accents[0])
        assertEquals(BeatAccent.WEAK, cfg.accents[2])
    }

    @Test
    fun signatureValidation() {
        rejects { TimeSignature(0, 4) }
        rejects { TimeSignature(17, 4) }
        rejects { TimeSignature(4, 3) }
        assertEquals("6/8", TimeSignature.SIX_EIGHT.toString())
    }

    @Test
    fun defaultAccentPatterns() {
        assertEquals(
            listOf(BeatAccent.STRONG, BeatAccent.WEAK, BeatAccent.WEAK, BeatAccent.WEAK),
            TimeSignature.FOUR_FOUR.defaultAccents(),
        )
        assertTrue(TimeSignature.TWELVE_EIGHT.isCompound)
        assertEquals(
            listOf(0, 3, 6, 9),
            TimeSignature.TWELVE_EIGHT.defaultAccents().withIndex().filter { it.value != BeatAccent.WEAK }.map { it.index },
        )
        assertTrue(!TimeSignature.SEVEN_EIGHT.isCompound)
        assertTrue(!TimeSignature.THREE_EIGHT.isCompound)
    }

    @Test
    fun presetsAreAllConstructible() {
        for (sig in TimeSignature.PRESETS) assertEquals(sig.beats, MetronomeConfig().withSignature(sig).accents.size)
    }

    // ---- tap tempo ---------------------------------------------------------------------------

    @Test
    fun tapTempoNeedsTwoTaps() {
        val t = TapTempo()
        assertNull(t.tap(1000))
        assertEquals(120, t.tap(1500))
    }

    @Test
    fun tapTempoAveragesRecentIntervals() {
        val t = TapTempo()
        var bpm: Int? = null
        for (i in 0..6) bpm = t.tap(i * 600L)
        assertEquals(100, bpm)
    }

    @Test
    fun tapTempoToleratesSmallTimingJitter() {
        val t = TapTempo()
        val jitter = longArrayOf(0, 12, -9, 15, -14, 8, -6, 11)
        var bpm: Int? = null
        for (i in 0..7) bpm = t.tap(i * 500L + jitter[i])
        assertTrue("got $bpm", bpm in 118..122)
    }

    @Test
    fun tapTempoRestartsAfterAPause() {
        val t = TapTempo()
        t.tap(0); t.tap(500); t.tap(1000)
        assertNull("first tap after a 5 s pause is a fresh start", t.tap(6000))
        assertEquals(200, t.tap(6300))
    }

    @Test
    fun tapTempoOnlyRemembersTheLastEightTaps() {
        val t = TapTempo(maxTaps = 8)
        for (i in 0 until 10) t.tap(i * 1000L) // 60 BPM
        var bpm: Int? = null
        for (i in 0 until 8) bpm = t.tap(10_000L + (i + 1) * 400L) // 150 BPM
        assertTrue("old taps should have aged out, got $bpm", bpm in 148..152)
    }

    @Test
    fun tapTempoIsClampedToTheMetronomeRange() {
        val fast = TapTempo()
        fast.tap(0)
        assertEquals(300, fast.tap(50))
        val slow = TapTempo(resetAfterMs = 10_000)
        slow.tap(0)
        assertEquals(30, slow.tap(5000))
    }

    @Test
    fun tapTempoIgnoresDuplicateEvents() {
        val t = TapTempo()
        t.tap(0)
        t.tap(500)
        assertEquals(120, t.tap(500))
        assertEquals(120, t.tap(1000))
    }

    @Test
    fun tapTempoResetClearsHistory() {
        val t = TapTempo()
        t.tap(0); t.tap(500)
        t.reset()
        assertNull(t.tap(700))
    }
}
