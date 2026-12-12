package org.opentune.tuner

import org.junit.Assert.assertEquals
import org.junit.Test

class TuningStatusTest {

    @Test
    fun classifiesAgainstTheTolerance() {
        assertEquals(TuningStatus.IN_TUNE, TuningStatus.classify(0.0, 5.0))
        assertEquals(TuningStatus.IN_TUNE, TuningStatus.classify(4.99, 5.0))
        assertEquals(TuningStatus.IN_TUNE, TuningStatus.classify(-4.99, 5.0))
        assertEquals(TuningStatus.IN_TUNE, TuningStatus.classify(5.0, 5.0)) // inclusive band
        assertEquals(TuningStatus.SHARP, TuningStatus.classify(5.01, 5.0))
        assertEquals(TuningStatus.FLAT, TuningStatus.classify(-5.01, 5.0))
        assertEquals(TuningStatus.SHARP, TuningStatus.classify(45.0, 5.0))
        assertEquals(TuningStatus.FLAT, TuningStatus.classify(-45.0, 5.0))
    }

    @Test
    fun toleranceIsConfigurable() {
        assertEquals(TuningStatus.SHARP, TuningStatus.classify(3.0, 1.0))
        assertEquals(TuningStatus.IN_TUNE, TuningStatus.classify(3.0, 10.0))
        assertEquals(TuningStatus.IN_TUNE, TuningStatus.classify(-20.0, 25.0))
    }

    @Test
    fun defaultToleranceIsFiveCents() {
        assertEquals(5.0, TuningStatus.DEFAULT_TOLERANCE_CENTS, 0.0)
        assertEquals(TuningStatus.IN_TUNE, TuningStatus.classify(4.0))
        assertEquals(TuningStatus.FLAT, TuningStatus.classify(-6.0))
    }
}
