package org.opentune.pitch

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class FftTest {

    @Test
    fun matchesANaiveDft() {
        val n = 32
        val rng = Random(3)
        val re = DoubleArray(n) { rng.nextDouble() - 0.5 }
        val im = DoubleArray(n) { rng.nextDouble() - 0.5 }
        val expectedRe = DoubleArray(n)
        val expectedIm = DoubleArray(n)
        for (k in 0 until n) {
            for (t in 0 until n) {
                val a = -2.0 * PI * k * t / n
                expectedRe[k] += re[t] * cos(a) - im[t] * sin(a)
                expectedIm[k] += re[t] * sin(a) + im[t] * cos(a)
            }
        }
        Fft(n).forward(re, im)
        for (k in 0 until n) {
            assertEquals(expectedRe[k], re[k], 1e-9)
            assertEquals(expectedIm[k], im[k], 1e-9)
        }
    }

    @Test
    fun inverseUndoesForward() {
        val n = 4096
        val rng = Random(11)
        val original = DoubleArray(n) { rng.nextDouble() * 2 - 1 }
        val re = original.copyOf()
        val im = DoubleArray(n)
        val fft = Fft(n)
        fft.forward(re, im)
        fft.inverse(re, im)
        for (i in 0 until n) {
            assertEquals(original[i], re[i], 1e-10)
            assertEquals(0.0, im[i], 1e-10)
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonPowerOfTwoSizes() {
        Fft(100)
    }
}
