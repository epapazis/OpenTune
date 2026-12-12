package org.opentune.instruments

import org.opentune.tuner.Note

/** Validation and text conversion for user-defined tunings. */
object TuningParser {
    const val MAX_STRINGS = 12
    const val MAX_NAME_LENGTH = 40

    sealed interface Result {
        data class Ok(val strings: List<Note>) : Result
        data class Error(val message: String) : Result
    }

    /**
     * Parses a list of notes separated by spaces, commas or semicolons: `"D2 A2 D3 F#3 A3 D4"`.
     * Accepts sharps (`F#3`, `F♯3`) and flats (`Bb2`).
     */
    fun parse(text: String): Result {
        val tokens = text.split(Regex("[\\s,;]+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return Result.Error("Enter at least one note, for example E2 A2 D3.")
        if (tokens.size > MAX_STRINGS) return Result.Error("At most $MAX_STRINGS strings are supported.")
        val notes = ArrayList<Note>(tokens.size)
        for (token in tokens) {
            val note = Note.parse(token) ?: return Result.Error("\"$token\" is not a valid note. Use names like E2, F#3 or Bb2.")
            notes.add(note)
        }
        return Result.Ok(notes)
    }

    /** Inverse of [parse]: `"E2 A2 D3"`. Always uses sharps. */
    fun format(strings: List<Note>): String = strings.joinToString(" ") { it.toString() }

    /** Returns an error message for an unusable tuning name, or null if the name is fine. */
    fun validateName(name: String): String? = when {
        name.isBlank() -> "Give the tuning a name."
        name.trim().length > MAX_NAME_LENGTH -> "Keep the name under $MAX_NAME_LENGTH characters."
        else -> null
    }
}

/** Maps between database row ids of user-created tunings and the string ids used everywhere else. */
object CustomPresetIds {
    private const val PREFIX = "custom_"

    fun forRow(rowId: Long): String = "$PREFIX$rowId"

    /** The row id behind [presetId], or null if it is not a user-created preset id. */
    fun rowIdOf(presetId: String): Long? =
        if (presetId.startsWith(PREFIX)) presetId.removePrefix(PREFIX).toLongOrNull() else null

    fun isCustom(presetId: String): Boolean = rowIdOf(presetId) != null
}
