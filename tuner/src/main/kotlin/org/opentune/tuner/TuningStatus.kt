package org.opentune.tuner

import kotlin.math.abs

/** Where a note sits relative to its target, given a tolerance. */
enum class TuningStatus {
    /** More than the tolerance below the target: tighten the string. */
    FLAT,

    /** Within the tolerance of the target. */
    IN_TUNE,

    /** More than the tolerance above the target: loosen the string. */
    SHARP;

    companion object {
        const val MIN_TOLERANCE_CENTS = 1.0
        const val MAX_TOLERANCE_CENTS = 25.0
        const val DEFAULT_TOLERANCE_CENTS = 5.0

        /** Classifies [cents] using an inclusive [toleranceCents] band around zero. */
        fun classify(cents: Double, toleranceCents: Double = DEFAULT_TOLERANCE_CENTS): TuningStatus = when {
            abs(cents) <= toleranceCents -> IN_TUNE
            cents < 0 -> FLAT
            else -> SHARP
        }
    }
}
