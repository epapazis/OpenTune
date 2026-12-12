package org.opentune.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import org.opentune.data.db.CustomTuningEntity
import org.opentune.data.db.FavoriteEntity
import org.opentune.data.db.HistoryEntity
import org.opentune.data.db.OpenTuneDatabase
import org.opentune.instruments.CustomPresetIds
import org.opentune.instruments.InstrumentCatalog
import org.opentune.instruments.InstrumentType
import org.opentune.instruments.TuningParser
import org.opentune.instruments.TuningPreset
import org.opentune.tuner.Note

/** A finished tuning session, as shown on the history screen. */
data class HistoryEntry(
    val id: Long,
    val startedAtMillis: Long,
    val presetId: String,
    val presetName: String,
    val instrument: InstrumentType?,
    val tunedNotes: List<String>,
    val durationSeconds: Int,
)

/** All of the app's user-created, locally stored tuning data. */
class TuningRepository(private val db: OpenTuneDatabase) {

    private val customDao = db.customTunings()
    private val historyDao = db.history()
    private val favoriteDao = db.favorites()

    // ---- Presets -----------------------------------------------------------------------------

    val customPresets: Flow<List<TuningPreset>> =
        customDao.observeAll().map { rows -> rows.mapNotNull { it.toPreset() } }

    /** Built-in presets followed by the user's own. */
    val allPresets: Flow<List<TuningPreset>> =
        customPresets.map { InstrumentCatalog.presets + it }

    /**
     * Creates ([rowId] = null) or updates a custom tuning.
     * @return the preset id of the saved tuning.
     */
    suspend fun saveCustom(rowId: Long?, instrument: InstrumentType, name: String, strings: List<Note>): String {
        require(TuningParser.validateName(name) == null) { "invalid tuning name" }
        require(strings.isNotEmpty() && strings.size <= TuningParser.MAX_STRINGS) { "need 1..${TuningParser.MAX_STRINGS} strings" }
        val entity = CustomTuningEntity(
            id = rowId ?: 0,
            instrument = instrument.id,
            name = name.trim(),
            notes = TuningParser.format(strings),
        )
        val id = if (rowId == null) {
            customDao.insert(entity)
        } else {
            customDao.update(entity)
            rowId
        }
        return CustomPresetIds.forRow(id)
    }

    /** Deletes a custom tuning and its favourite flag in one transaction. */
    suspend fun deleteCustom(presetId: String) {
        val rowId = CustomPresetIds.rowIdOf(presetId) ?: return
        db.withTransaction {
            customDao.delete(rowId)
            favoriteDao.delete(presetId)
        }
    }

    // ---- Favourites --------------------------------------------------------------------------

    /** Preset ids the user starred, most recently starred first. */
    val favoriteIds: Flow<List<String>> = favoriteDao.observeIds()

    /** Favourite presets in star order. Ids that no longer resolve are skipped. */
    val favoritePresets: Flow<List<TuningPreset>> = combine(allPresets, favoriteIds) { presets, ids ->
        val byId = presets.associateBy { it.id }
        ids.mapNotNull { byId[it] }
    }

    suspend fun setFavorite(presetId: String, favorite: Boolean) {
        if (favorite) {
            favoriteDao.insert(FavoriteEntity(presetId, System.currentTimeMillis()))
        } else {
            favoriteDao.delete(presetId)
        }
    }

    // ---- History -----------------------------------------------------------------------------

    val history: Flow<List<HistoryEntry>> =
        historyDao.observe(MAX_HISTORY).map { rows -> rows.map { it.toEntry() } }

    suspend fun recordHistory(
        startedAtMillis: Long,
        preset: TuningPreset,
        tunedNotes: List<Note>,
        durationSeconds: Int,
    ) {
        historyDao.insert(
            HistoryEntity(
                startedAt = startedAtMillis,
                presetId = preset.id,
                presetName = preset.name,
                instrument = preset.instrument.id,
                tunedNotes = TuningParser.format(tunedNotes),
                durationSeconds = durationSeconds,
            ),
        )
        historyDao.trim(MAX_HISTORY)
    }

    suspend fun deleteHistory(id: Long) = historyDao.delete(id)

    suspend fun clearHistory() = historyDao.clear()

    private fun CustomTuningEntity.toPreset(): TuningPreset? {
        val type = InstrumentType.fromId(instrument) ?: return null
        val parsed = TuningParser.parse(notes) as? TuningParser.Result.Ok ?: return null
        return TuningPreset(CustomPresetIds.forRow(id), type, name, parsed.strings, builtIn = false)
    }

    private fun HistoryEntity.toEntry() = HistoryEntry(
        id = id,
        startedAtMillis = startedAt,
        presetId = presetId,
        presetName = presetName,
        instrument = InstrumentType.fromId(instrument),
        tunedNotes = tunedNotes.split(' ').filter { it.isNotEmpty() },
        durationSeconds = durationSeconds,
    )

    companion object {
        /** History is capped so it can never grow without bound. */
        const val MAX_HISTORY = 200
    }
}
