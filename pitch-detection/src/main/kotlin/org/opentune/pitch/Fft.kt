package org.opentune.pitch

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * In-place iterative radix-2 complex FFT of a fixed power-of-two [size].
 *
 * Twiddle factors and the bit-reversal table are computed once, so repeated transforms
 * allocate nothing. Not thread-safe per instance (it only reads its tables, but callers
 * normally share the arrays they pass in).
 */
class Fft(val size: Int) {
    private val cosTable = DoubleArray(size / 2)
    private val sinTable = DoubleArray(size / 2)
    private val bitReverse = IntArray(size)

    init {
        require(size >= 2 && (size and (size - 1)) == 0) {
            "FFT size must be a power of two >= 2, was $size"
        }
        for (i in 0 until size / 2) {
            val angle = -2.0 * PI * i / size
            cosTable[i] = cos(angle)
            sinTable[i] = sin(angle)
        }
        val bits = Integer.numberOfTrailingZeros(size)
        for (i in 0 until size) {
            bitReverse[i] = Integer.reverse(i) ushr (32 - bits)
        }
    }

    /** Forward transform (e^{-i...}), unscaled. */
    fun forward(re: DoubleArray, im: DoubleArray) = transform(re, im, inverse = false)

    /** Inverse transform, scaled by 1/size so that inverse(forward(x)) == x. */
    fun inverse(re: DoubleArray, im: DoubleArray) = transform(re, im, inverse = true)

    private fun transform(re: DoubleArray, im: DoubleArray, inverse: Boolean) {
        require(re.size >= size && im.size >= size) { "arrays must hold at least $size elements" }

        for (i in 0 until size) {
            val j = bitReverse[i]
            if (j > i) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }

        var length = 2
        while (length <= size) {
            val half = length / 2
            val step = size / length
            var start = 0
            while (start < size) {
                var k = 0
                for (j in start until start + half) {
                    val wr = cosTable[k]
                    val wi = if (inverse) -sinTable[k] else sinTable[k]
                    val h = j + half
                    val xr = re[h] * wr - im[h] * wi
                    val xi = re[h] * wi + im[h] * wr
                    re[h] = re[j] - xr
                    im[h] = im[j] - xi
                    re[j] += xr
                    im[j] += xi
                    k += step
                }
                start += length
            }
            length = length shl 1
        }

        if (inverse) {
            val scale = 1.0 / size
            for (i in 0 until size) {
                re[i] *= scale
                im[i] *= scale
            }
        }
    }
}
