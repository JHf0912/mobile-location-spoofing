package com.snake.mobilespoofing.core.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RunRecordDao {
    @Query("SELECT * FROM run_records ORDER BY started_at DESC, id DESC")
    fun observeAll(): Flow<List<RunRecordEntity>>

    @Query("SELECT * FROM run_records WHERE id = :id")
    suspend fun getById(id: Long): RunRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: RunRecordEntity): Long

    @Query("DELETE FROM run_records WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM run_records")
    suspend fun clearAll()
}
