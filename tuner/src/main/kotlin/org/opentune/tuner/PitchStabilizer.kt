package org.opentune.tuner

import kotlin.math.abs

/** One raw, per-frame detection, already matched to a target note. */
data class RawPitch(
    val note: Note,
    val frequencyHz: Double,
    /** Frequency of [note] under the current A4 reference. */
    val targetHz: Double,
    /** Deviation of [frequencyHz] from [targetHz], in cents. */
    val cents: Double,
    val confidence: Double,
)

/** A detection after stabilisation: what the user interface should show. */
data class StablePitch(
    val note: Note,
    val targetHz: Double,
    /** Smoothed frequency, consistent with [cents] and [targetHz]. */
    val frequencyHz: Double,
    /** Smoothed deviation from [targetHz], in cents. */
    val cents: Double,
    val confidence: Double,
)

/**
 * Tuning of the stabiliser. Larger values trade responsiveness for steadiness.
 *
 * @property lockFrames Consecutive frames that must agree on a note before it is shown.
 * @property switchFrames Consecutive frames that must agree on a *different* note, once locked,
 *   before the display moves to it.
 * @property releaseFrames Frames without any detection the last reading is held for, so a brief
 *   dropout between pluck and sustain does not flicker the display.
 * @property holdCents While locked, readings within this many cents of the locked note's target
 *   never trigger a note change, even when another note is nominally closer. This is the hysteresis
 *   that lets a very flat string show "-60 cents" instead of jumping to the neighbouring note.
 * @property medianWindow Number of recent readings in the median filter (rejects single-frame outliers).
 * @property smoothing Exponential smoothing factor on the median, 0 < x <= 1 (1 = none).
 */
data class StabilizerConfig(
    val lockFrames: Int = 3,
    val switchFrames: Int = 4,
    val releaseFrames: Int = 6,
    val holdCents: Double = 70.0,
    val medianWindow: Int = 5,
    val smoothing: Double = 0.4,
) {
    init {
        require(lockFrames >= 1 && switchFrames >= 1 && releaseFrames >= 0) { "frame counts must be positive" }
        require(medianWindow >= 1) { "medianWindow must be >= 1" }
        require(smoothing > 0.0 && smoothing <= 1.0) { "smoothing must be in (0, 1]" }
        require(holdCents >= 50.0) { "holdCents below 50 would make the hysteresis ineffective" }
    }

    companion object {
        /** No filtering at all: every frame is shown as detected. */
        val OFF = StabilizerConfig(1, 1, 0, 50.0, 1, 1.0)
        val LIGHT = StabilizerConfig(2, 3, 4, 60.0, 3, 0.6)
        val NORMAL = StabilizerConfig()
        val STRONG = StabilizerConfig(4, 6, 10, 80.0, 7, 0.25)
    }
}

/**
 * Turns the jittery per-frame stream of detections into a steady reading.
 *
 * Three mechanisms work together:
 *  - **Note locking with hysteresis** — the note shown only changes after several consecutive
 *    frames agree on a new one, and never while the pitch is still within [StabilizerConfig.holdCents]
 *    of the locked note.
 *  - **Median + exponential smoothing** of the cents value removes outliers and tames jitter.
 *  - **Hold on dropout** — the last reading persists for [StabilizerConfig.releaseFrames] frames.
 *
 * Not thread-safe; drive it from one thread.
 */
class PitchStabilizer(val config: StabilizerConfig = StabilizerConfig.NORMAL) {

    private var locked: Note? = null
    private var lockedTargetHz = 0.0
    private var candidate: Note? = null
    private var candidateCount = 0
    private var misses = 0
    private var smoothedCents = 0.0
    private var hasSmoothed = false
    private var lastConfidence = 0.0
    private val history = ArrayDeque<Double>()

    /**
     * Feeds one frame. Pass null for "no reliable pitch this frame".
     * @return the reading to display, or null when nothing should be shown.
     */
    fun update(raw: RawPitch?): StablePitch? {
        if (raw == null) return onMiss()
        misses = 0
        lastConfidence = raw.confidence

        val current = locked
        if (current == null) {
            if (candidate == raw.note) candidateCount++ else {
                candidate = raw.note
                candidateCount = 1
            }
            if (candidateCount < config.lockFrames) return null
            lockOn(raw.note, raw.targetHz)
            pushCents(raw.cents)
            return reading()
        }

        val centsToLocked = NoteMath.centsBetween(raw.frequencyHz, lockedTargetHz)
        if (raw.note == current || abs(centsToLocked) < config.holdCents) {
            candidate = null
            candidateCount = 0
            pushCents(centsToLocked)
            return reading()
        }

        // A different note, clearly away from the locked one: only switch if it persists.
        if (candidate == raw.note) candidateCount++ else {
            candidate = raw.note
            candidateCount = 1
        }
        if (candidateCount >= config.switchFrames) {
            lockOn(raw.note, raw.targetHz)
            pushCents(raw.cents)
        }
        return reading()
    }

    fun reset() {
        locked = null
        lockedTargetHz = 0.0
        candidate = null
        candidateCount = 0
        misses = 0
        hasSmoothed = false
        smoothedCents = 0.0
        history.clear()
    }

    private fun onMiss(): StablePitch? {
        candidate = null
        candidateCount = 0
        if (locked == null) return null
        misses++
        if (misses > config.releaseFrames) {
            reset()
            return null
        }
        return reading()
    }

    private fun lockOn(note: Note, targetHz: Double) {
        locked = note
        lockedTargetHz = targetHz
        candidate = null
        candidateCount = 0
        history.clear()
        hasSmoothed = false
    }

    private fun pushCents(cents: Double) {
        history.addLast(cents)
        while (history.size > config.medianWindow) history.removeFirst()
        val median = median(history)
        smoothedCents = if (hasSmoothed) smoothedCents + config.smoothing * (median - smoothedCents) else median
        hasSmoothed = true
    }

    private fun reading(): StablePitch? {
        val note = locked ?: return null
        return StablePitch(
            note = note,
            targetHz = lockedTargetHz,
            frequencyHz = NoteMath.shiftByCents(lockedTargetHz, smoothedCents),
            cents = smoothedCents,
            confidence = lastConfidence,
        )
    }

    private fun median(values: Collection<Double>): Double {
        val sorted = values.sorted()
        val n = sorted.size
        return if (n % 2 == 1) sorted[n / 2] else (sorted[n / 2 - 1] + sorted[n / 2]) / 2.0
    }
}
