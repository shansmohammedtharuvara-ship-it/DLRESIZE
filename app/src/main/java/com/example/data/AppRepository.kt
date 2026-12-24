package com.example.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class StorageStats(
    val databaseSizeBytes: Long = 0L,
    val tempCacheSizeBytes: Long = 0L,
    val tempFileCount: Int = 0,
    val exportFolderSizeBytes: Long = 0L,
    val exportFileCount: Int = 0
)

class AppRepository(
    private val context: Context,
    private val database: AppDatabase
) {
    private val jobDao = database.processingJobDao()
    private val logDao = database.appLogDao()
    private val prefsDao = database.themePreferencesDao()

    val allJobs: Flow<List<ProcessingJobEntity>> = jobDao.getAllJobs()
    val totalJobCount: Flow<Int> = jobDao.getTotalJobCount()
    val verifiedCount: Flow<Int> = jobDao.getVerifiedCount()
    val recentLogs: Flow<List<AppLogEntity>> = logDao.getRecentLogs()

    val latestSignatureCrop: Flow<ProcessingJobEntity?> =
        jobDao.getLatestJobForWorkflow(WorkflowType.SIGNATURE_CROP.name)

    val preferences: Flow<ThemePreferencesEntity> =
        prefsDao.observePreferences().map { it ?: ThemePreferencesEntity() }

    suspend fun recordJob(job: ProcessingJobEntity): Long = jobDao.insertJob(job)

    suspend fun deleteJob(id: Long) {
        val job = jobDao.getJobById(id)
        job?.previewPath?.let { path ->
            runCatching {
                val f = File(path)
                if (f.exists() && f.parentFile?.absolutePath == exportsDir().absolutePath) {
                    f.delete()
                }
            }
        }
        jobDao.deleteJobById(id)
        log("INFO", "DATABASE", "Deleted export record #$id")
    }

    suspend fun clearAllJobs() {
        withContext(Dispatchers.IO) {
            exportsDir().listFiles()?.forEach { if (it.isFile) it.delete() }
        }
        jobDao.clearAllJobs()
        log("INFO", "DATABASE", "Cleared all processing job records and exported files")
    }

    suspend fun savePreferences(prefs: ThemePreferencesEntity) {
        prefsDao.savePreferences(prefs.copy(id = 1, updatedAtMs = System.currentTimeMillis()))
    }

    suspend fun ensureDefaultPreferences() {
        if (prefsDao.getPreferencesOnce() == null) {
            prefsDao.savePreferences(ThemePreferencesEntity())
        }
    }

    suspend fun log(level: String, tag: String, message: String) {
        logDao.insertLog(
            AppLogEntity(
                level = level,
                tag = tag,
                message = message,
                timestampMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun clearLogs() {
        logDao.clearLogs()
    }

    fun tempDir(): File = File(context.cacheDir, "snapid_temp").apply { mkdirs() }
    fun exportsDir(): File = File(context.filesDir, "exports").apply { mkdirs() }
    fun logsDir(): File = File(context.cacheDir, "snapid_logs").apply { mkdirs() }

    suspend fun getStorageStats(): StorageStats = withContext(Dispatchers.IO) {
        val dbFile = context.getDatabasePath(AppDatabase.DB_NAME)
        val walFile = File(dbFile.path + "-wal")
        val shmFile = File(dbFile.path + "-shm")
        val dbBytes = (if (dbFile.exists()) dbFile.length() else 0L) +
            (if (walFile.exists()) walFile.length() else 0L) +
            (if (shmFile.exists()) shmFile.length() else 0L)

        val tempFiles = tempDir().listFiles()?.filter { it.isFile } ?: emptyList()
        val tempBytes = tempFiles.sumOf { it.length() }

        val exportFiles = exportsDir().listFiles()?.filter { it.isFile } ?: emptyList()
        val exportBytes = exportFiles.sumOf { it.length() }

        StorageStats(
            databaseSizeBytes = dbBytes,
            tempCacheSizeBytes = tempBytes,
            tempFileCount = tempFiles.size,
            exportFolderSizeBytes = exportBytes,
            exportFileCount = exportFiles.size
        )
    }

    suspend fun clearTempCache(): Int = withContext(Dispatchers.IO) {
        val files = tempDir().listFiles() ?: return@withContext 0
        var count = 0
        files.forEach { if (it.isFile && it.delete()) count++ }
        log("INFO", "STORAGE", "Cleared $count temporary cache files")
        count
    }

    suspend fun exportLogsFile(): File = withContext(Dispatchers.IO) {
        val snapshot = logDao.getLogsSnapshot()
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
        val outFile = File(logsDir(), "snapid_diagnostics.txt")
        val content = buildString {
            appendLine("DL Resize — Local Diagnostic Log")
            appendLine("Generated: ${sdf.format(Date())}")
            appendLine("Privacy: No personal photos or signature pixels are logged.")
            appendLine("Database: ${AppDatabase.DB_NAME} (on-device SQLite via Room)")
            appendLine("------------------------------------------------------------")
            if (snapshot.isEmpty()) {
                appendLine("(No diagnostic events recorded yet)")
            } else {
                snapshot.forEach { entry ->
                    appendLine("[${sdf.format(Date(entry.timestampMs))}] ${entry.level}/${entry.tag}: ${entry.message}")
                }
            }
        }
        outFile.writeText(content)
        outFile
    }
}
