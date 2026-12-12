package org.opentune.metronome

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.roundToLong

class MetronomeRendererTest {
    private val rate = 44100

    private class Capture(val pcm: ShortArray, val events: List<BeatEvent>)

    /** Renders [seconds] of audio, split into chunks of [chunk] frames. */
    private fun render(r: MetronomeRenderer, seconds: Double, chunk: Int = 1024): Capture {
        val total = (seconds * rate).toInt()
        val pcm = ShortArray(total)
        val events = mutableListOf<BeatEvent>()
        val buf = ShortArray(chunk)
        var done = 0
        while (done < total) {
            val n = minOf(chunk, total - done)
            r.render(buf, n, events)
            System.arraycopy(buf, 0, pcm, done, n)
            done += n
        }
        return Capture(pcm, events)
    }

    private fun peak(pcm: ShortArray, from: Int, to: Int): Int {
        var p = 0
        for (i in from until minOf(to, pcm.size)) p = maxOf(p, abs(pcm[i].toInt()))
        return p
    }

    @Test
    fun beatsAreSpacedExactlyOneBeatApartAtAnyTempo() {
        for (bpm in intArrayOf(30, 60, 90, 120, 187, 240, 300)) {
            val r = MetronomeRenderer(rate, MetronomeConfig(bpm = bpm))
            val events = render(r, 12.0).events
            val framesPerBeat = rate * 60.0 / bpm
            assertTrue("bpm $bpm produced ${events.size} beats", events.size >= 4)
            for ((n, e) in events.withIndex()) {
                assertEquals("bpm $bpm beat $n", (n * framesPerBeat).roundToLong(), e.frame)
            }
        }
    }

    @Test
    fun theFirstBeatSoundsImmediately() {
        val c = render(MetronomeRenderer(rate), 0.1)
        assertEquals(0L, c.events.first().frame)
        assertTrue(peak(c.pcm, 0, 400) > 5000)
    }

    @Test
    fun noDriftOverTenMinutes() {
        val r = MetronomeRenderer(rate, MetronomeConfig(bpm = 137))
        val events = mutableListOf<BeatEvent>()
        val buf = ShortArray(4096)
        repeat((10 * 60 * rate) / buf.size) { r.render(buf, buf.size, events) }
        val framesPerBeat = rate * 60.0 / 137
        val last = events.last()
        val index = events.size - 1
        // Rounding is per beat, not cumulative: the error stays within half a frame, i.e. ~11 microseconds.
        assertEquals(index * framesPerBeat, last.frame.toDouble(), 0.5)
        assertTrue("expected about 1370 beats, got ${events.size}", events.size in 1368..1372)
    }

    @Test
    fun accentPatternRepeatsEveryBar() {
        val r = MetronomeRenderer(rate, MetronomeConfig(bpm = 240, signature = TimeSignature.FOUR_FOUR))
        val events = render(r, 5.0).events
        val pattern = listOf(BeatAccent.STRONG, BeatAccent.WEAK, BeatAccent.WEAK, BeatAccent.WEAK)
        assertTrue(events.size >= 16)
        for ((n, e) in events.withIndex()) {
            assertEquals(n % 4, e.beatInBar)
            assertEquals(pattern[n % 4], e.accent)
        }
    }

    @Test
    fun compoundMeterGroupsInThrees() {
        val r = MetronomeRenderer(rate, MetronomeConfig(bpm = 300).withSignature(TimeSignature.SIX_EIGHT))
        val accents = render(r, 3.0).events.take(12).map { it.accent }
        val bar = listOf(BeatAccent.STRONG, BeatAccent.WEAK, BeatAccent.WEAK, BeatAccent.MEDIUM, BeatAccent.WEAK, BeatAccent.WEAK)
        assertEquals(bar + bar, accents)
    }

    @Test
    fun strongBeatsAreLouderThanMediumThanWeak() {
        val cfg = MetronomeConfig(bpm = 120, signature = TimeSignature.THREE_FOUR, accents = listOf(BeatAccent.STRONG, BeatAccent.MEDIUM, BeatAccent.WEAK), volume = 1f)
        val c = render(MetronomeRenderer(rate, cfg), 1.4)
        val peaks = c.events.take(3).map { peak(c.pcm, it.frame.toInt(), it.frame.toInt() + 2000) }
        assertTrue("peaks $peaks", peaks[0] > peaks[1] && peaks[1] > peaks[2] && peaks[2] > 3000)
    }

    @Test
    fun mutedBeatsKeepTheirPlaceButMakeNoSound() {
        val cfg = MetronomeConfig(bpm = 120, signature = TimeSignature.FOUR_FOUR, accents = listOf(BeatAccent.STRONG, BeatAccent.MUTED, BeatAccent.WEAK, BeatAccent.MUTED))
        val c = render(MetronomeRenderer(rate, cfg), 2.1)
        val e = c.events.take(4)
        assertEquals(listOf(BeatAccent.STRONG, BeatAccent.MUTED, BeatAccent.WEAK, BeatAccent.MUTED), e.map { it.accent })
        assertTrue(peak(c.pcm, e[0].frame.toInt(), e[0].frame.toInt() + 2000) > 3000)
        assertEquals(0, peak(c.pcm, e[1].frame.toInt(), e[1].frame.toInt() + 20000))
        assertTrue(peak(c.pcm, e[2].frame.toInt(), e[2].frame.toInt() + 2000) > 3000)
        assertEquals(0, peak(c.pcm, e[3].frame.toInt(), e[3].frame.toInt() + 20000))
    }

    @Test
    fun theClickDiesAwayBetweenBeats() {
        val c = render(MetronomeRenderer(rate, MetronomeConfig(bpm = 60)), 1.9)
        // Clicks last ~40 ms; the second half of the beat must be digital silence.
        assertEquals(0, peak(c.pcm, 3000, rate - 100))
    }

    @Test
    fun soundOffStillReportsBeatsButOutputsSilence() {
        val c = render(MetronomeRenderer(rate, MetronomeConfig(bpm = 120, soundEnabled = false)), 2.1)
        assertEquals(5, c.events.size)
        assertEquals(0, peak(c.pcm, 0, c.pcm.size))
    }

    @Test
    fun volumeScalesTheOutput() {
        val loud = render(MetronomeRenderer(rate, MetronomeConfig(volume = 1f)), 0.1)
        val quiet = render(MetronomeRenderer(rate, MetronomeConfig(volume = 0.25f)), 0.1)
        val ratio = peak(quiet.pcm, 0, 2000).toDouble() / peak(loud.pcm, 0, 2000)
        assertEquals(0.25, ratio, 0.01)
    }

    @Test
    fun outputNeverClipsAtFullVolume() {
        val c = render(MetronomeRenderer(rate, MetronomeConfig(volume = 1f)), 1.0)
        assertTrue(peak(c.pcm, 0, c.pcm.size) < 32767)
    }

    @Test
    fun outputIsIndependentOfBufferSize() {
        val cfg = MetronomeConfig(bpm = 173, signature = TimeSignature.FIVE_FOUR)
        val reference = render(MetronomeRenderer(rate, cfg), 4.0, chunk = 4410)
        for (chunk in intArrayOf(1, 7, 333, 512, 1000, 4096)) {
            val other = render(MetronomeRenderer(rate, cfg), 4.0, chunk = chunk)
            assertEquals("events, chunk $chunk", reference.events, other.events)
            assertTrue("pcm differs for chunk $chunk", reference.pcm.contentEquals(other.pcm))
        }
    }

    @Test
    fun aTempoChangeTakesEffectAtTheNextBeatWithoutCuttingTheCurrentOne() {
        val r = MetronomeRenderer(rate, MetronomeConfig(bpm = 60))
        val events = mutableListOf<BeatEvent>()
        val buf = ShortArray(rate / 2)
        r.render(buf, buf.size, events) // beat 0 at frame 0, next due at frame 44100
        r.config = r.config.copy(bpm = 120)
        repeat(8) { r.render(buf, buf.size, events) }
        // Beat 1 was already scheduled at the old tempo; later beats use the new one (22050 apart).
        assertEquals(0L, events[0].frame)
        assertEquals(44100L, events[1].frame)
        assertEquals(44100L + 22050L, events[2].frame)
        assertEquals(44100L + 2 * 22050L, events[3].frame)
    }

    @Test
    fun changingTheSignatureMidBarIsSafe() {
        val r = MetronomeRenderer(rate, MetronomeConfig(bpm = 300, signature = TimeSignature(7, 8)))
        val events = mutableListOf<BeatEvent>()
        val buf = ShortArray(rate / 2)
        r.render(buf, buf.size, events)
        r.config = MetronomeConfig(bpm = 300, signature = TimeSignature.TWO_FOUR)
        repeat(4) { r.render(buf, buf.size, events) }
        assertTrue(events.all { it.beatInBar in 0 until 7 })
        val after = events.filter { it.frame > rate / 2 + 14000 }
        assertTrue(after.isNotEmpty() && after.all { it.beatInBar in 0..1 })
    }

    @Test
    fun resetRestartsTheBar() {
        val r = MetronomeRenderer(rate, MetronomeConfig(bpm = 120))
        render(r, 1.2)
        r.reset()
        val events = mutableListOf<BeatEvent>()
        r.render(ShortArray(100), 100, events)
        assertEquals(listOf(BeatEvent(0, BeatAccent.STRONG, 0)), events)
    }
}
