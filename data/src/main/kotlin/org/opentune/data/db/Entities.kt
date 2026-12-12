package org.opentune.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A tuning the user created. [notes] is space-separated scientific pitch notation, e.g. "D2 A2 D3". */
@Entity(tableName = "custom_tunings")
data class CustomTuningEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val instrument: String,
    val name: String,
    val notes: String,
)

/** One finished tuning session. Contains no audio, only which notes were tuned and when. */
@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val presetId: String,
    val presetName: String,
    val instrument: String,
    /** Notes that reached "in tune" during the session, space-separated. */
    val tunedNotes: String,
    val durationSeconds: Int,
)

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val presetId: String,
    val addedAt: Long,
)
