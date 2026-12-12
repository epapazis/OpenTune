package org.opentune.tuner

/**
 * Everything the user can adjust that affects detection. Immutable: to change a setting, build a
 * new instance (`config.copy(a4Hz = 432.0)`) and hand it to [TunerEngine.config].
 *
 * @property a4Hz Concert pitch, 400..480 Hz.
 * @property sensitivity 0..1. Higher picks up quieter sounds (lowers the noise gate).
 * @property toleranceCents Half-width of the "in tune" band, 1..25 cents.
 * @property minConfidence Minimum YIN periodicity (0..1) for a frame to count as a pitch.
 * @property stabilizer Steadiness of the displayed reading.
 * @property noiseFilter Band-limit the microphone signal before analysis.
 * @property targets Open-string notes of the selected tuning. Empty means chromatic: any note.
 *   With targets, the reading snaps to whichever target is closest.
 */
data class TunerConfig(
    val a4Hz: Double = NoteMath.DEFAULT_A4_HZ,
    val sensitivity: Double = DEFAULT_SENSITIVITY,
    val toleranceCents: Double = TuningStatus.DEFAULT_TOLERANCE_CENTS,
    val minConfidence: Double = DEFAULT_MIN_CONFIDENCE,
    val stabilizer: StabilizerConfig = StabilizerConfig.NORMAL,
    val noiseFilter: Boolean = true,
    val targets: List<Note> = emptyList(),
) {
    init {
        require(NoteMath.isValidA4(a4Hz)) { "a4Hz must be in ${NoteMath.MIN_A4_HZ}..${NoteMath.MAX_A4_HZ}, was $a4Hz" }
        require(sensitivity in 0.0..1.0) { "sensitivity must be in 0..1" }
        require(toleranceCents > 0.0) { "toleranceCents must be positive" }
        require(minConfidence in 0.0..1.0) { "minConfidence must be in 0..1" }
    }

    /**
     * Signal level (dBFS, RMS) below which audio is treated as silence/background.
     * Sensitivity 0 → -30 dBFS (only loud notes), 1 → -65 dBFS (very quiet notes).
     */
    val noiseGateDb: Double get() = GATE_LOUDEST_DB - (GATE_LOUDEST_DB - GATE_QUIETEST_DB) * sensitivity

    companion object {
        const val DEFAULT_SENSITIVITY = 0.5
        const val DEFAULT_MIN_CONFIDENCE = 0.80
        private const val GATE_LOUDEST_DB = -30.0
        private const val GATE_QUIETEST_DB = -65.0
    }
}
