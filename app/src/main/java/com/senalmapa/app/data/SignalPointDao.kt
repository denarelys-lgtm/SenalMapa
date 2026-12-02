package com.senalmapa.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SignalPointDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(point: SignalPointEntity): Long

    @Query("SELECT * FROM signal_points ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<SignalPointEntity>>

    @Query("SELECT * FROM signal_points ORDER BY timestamp DESC")
    suspend fun getAll(): List<SignalPointEntity>

    @Query("SELECT COUNT(*) FROM signal_points")
    fun observeCount(): Flow<Int>

    @Query("DELETE FROM signal_points")
    suspend fun deleteAll()
}
