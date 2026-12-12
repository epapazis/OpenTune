package org.opentune.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomTuningDao {
    @Query("SELECT * FROM custom_tunings ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<CustomTuningEntity>>

    @Query("SELECT * FROM custom_tunings WHERE id = :id")
    suspend fun get(id: Long): CustomTuningEntity?

    @Insert
    suspend fun insert(entity: CustomTuningEntity): Long

    @Update
    suspend fun update(entity: CustomTuningEntity)

    @Query("DELETE FROM custom_tunings WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history ORDER BY startedAt DESC LIMIT :limit")
    fun observe(limit: Int): Flow<List<HistoryEntity>>

    @Insert
    suspend fun insert(entity: HistoryEntity): Long

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM history")
    suspend fun clear()

    /** Keeps only the newest [keep] rows, so the table cannot grow without bound. */
    @Query("DELETE FROM history WHERE id NOT IN (SELECT id FROM history ORDER BY startedAt DESC LIMIT :keep)")
    suspend fun trim(keep: Int)
}

@Dao
interface FavoriteDao {
    @Query("SELECT presetId FROM favorites ORDER BY addedAt DESC")
    fun observeIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE presetId = :presetId")
    suspend fun delete(presetId: String)
}
