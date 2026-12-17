package com.example.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TransferHistoryDao {
    @Query("SELECT * FROM transfer_history ORDER BY timestampMs DESC")
    fun observeAll(): Flow<List<TransferHistoryEntity>>

    @Query("SELECT * FROM transfer_history ORDER BY timestampMs DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<TransferHistoryEntity>>

    @Query("SELECT * FROM transfer_history WHERE status = :status ORDER BY timestampMs DESC")
    fun observeByStatus(status: String): Flow<List<TransferHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TransferHistoryEntity)

    @Query("DELETE FROM transfer_history WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM transfer_history")
    suspend fun clearAll()
}
