package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProcessingJobDao {
    @Query("SELECT * FROM processing_jobs ORDER BY createdAtMs DESC")
    fun getAllJobs(): Flow<List<ProcessingJobEntity>>

    @Query("SELECT * FROM processing_jobs WHERE id = :id LIMIT 1")
    suspend fun getJobById(id: Long): ProcessingJobEntity?

    @Query("SELECT * FROM processing_jobs WHERE workflowType = :workflowType ORDER BY createdAtMs DESC LIMIT 1")
    fun getLatestJobForWorkflow(workflowType: String): Flow<ProcessingJobEntity?>

    @Query("SELECT COUNT(*) FROM processing_jobs")
    fun getTotalJobCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM processing_jobs WHERE isUnderLimit = 1 AND status = 'VERIFIED'")
    fun getVerifiedCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertJob(job: ProcessingJobEntity): Long

    @Query("DELETE FROM processing_jobs WHERE id = :id")
    suspend fun deleteJobById(id: Long)

    @Query("DELETE FROM processing_jobs")
    suspend fun clearAllJobs()
}

@Dao
interface AppLogDao {
    @Query("SELECT * FROM app_logs ORDER BY timestampMs DESC LIMIT 200")
    fun getRecentLogs(): Flow<List<AppLogEntity>>

    @Query("SELECT * FROM app_logs ORDER BY timestampMs DESC LIMIT 500")
    suspend fun getLogsSnapshot(): List<AppLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: AppLogEntity)

    @Query("DELETE FROM app_logs")
    suspend fun clearLogs()
}

@Dao
interface ThemePreferencesDao {
    @Query("SELECT * FROM theme_preferences WHERE id = 1")
    fun observePreferences(): Flow<ThemePreferencesEntity?>

    @Query("SELECT * FROM theme_preferences WHERE id = 1")
    suspend fun getPreferencesOnce(): ThemePreferencesEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun savePreferences(prefs: ThemePreferencesEntity)
}
