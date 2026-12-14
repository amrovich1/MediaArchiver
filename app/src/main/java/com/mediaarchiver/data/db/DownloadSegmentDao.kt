package com.mediaarchiver.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface DownloadSegmentDao {

    @Query("SELECT * FROM download_segments WHERE taskId = :taskId ORDER BY segmentIndex ASC")
    suspend fun getByTaskId(taskId: Long): List<DownloadSegmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(segments: List<DownloadSegmentEntity>): List<Long>

    @Query("UPDATE download_segments SET currentOffset = :currentOffset, completed = :completed WHERE id = :id")
    suspend fun updateProgress(id: Long, currentOffset: Long, completed: Boolean)

    @Query("DELETE FROM download_segments WHERE taskId = :taskId")
    suspend fun deleteByTaskId(taskId: Long)
}
