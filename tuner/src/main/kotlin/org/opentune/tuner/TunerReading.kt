package org.opentune.tuner

/** A stable, displayable tuning result. */
data class TunerReading(
    val note: Note,
    /** Smoothed measured frequency in Hz. */
    val frequencyHz: Double,
    /** Frequency the note *should* have under the current A4 reference. */
    val targetHz: Double,
    /** Signed deviation in cents; negative = flat, positive = sharp. */
    val cents: Double,
    val status: TuningStatus,
    /** Detector confidence in 0..1. */
    val confidence: Double,
)

/**
 * Result of one analysis step.
 *
 * @property level Input loudness for the microphone activity indicator, 0..1.
 * @property reading The reading to display, or null when there is no reliable pitch.
 */
data class TunerFrame(
    val level: Float,
    val reading: TunerReading?,
)
