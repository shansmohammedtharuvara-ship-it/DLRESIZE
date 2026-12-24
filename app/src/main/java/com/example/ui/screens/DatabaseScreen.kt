package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoSizeSelectLarge
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AppDatabase
import com.example.data.ProcessingJobEntity
import com.example.data.StorageStats
import com.example.data.WorkflowType
import com.example.processing.ImageIoUtil
import com.example.ui.components.AmbientStudioHeader
import com.example.ui.components.StudioIconBadge
import com.example.ui.theme.LocalStudioTokens
import com.example.ui.theme.VerifiedGreen
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DatabaseScreen(
    jobs: List<ProcessingJobEntity>,
    verifiedCount: Int,
    storageStats: StorageStats,
    onRefreshStats: () -> Unit,
    onDeleteJob: (Long) -> Unit,
    onClearAllJobs: () -> Unit,
    onClearTempCache: () -> Unit,
    onShareLogs: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(Unit) { onRefreshStats() }
    val context = LocalContext.current
    val tokens = LocalStudioTokens.current
    var filter by remember { mutableStateOf("ALL") }

    val filteredJobs = remember(jobs, filter) {
        when (filter) {
            "PHOTOS" -> jobs.filter {
                it.workflowType == WorkflowType.PHOTO_RESIZER.name ||
                    it.workflowType == WorkflowType.PHOTO_EDITING.name ||
                    it.workflowType == WorkflowType.PASSPORT_EDITOR.name
            }
            "SIGNATURES" -> jobs.filter {
                it.workflowType == WorkflowType.SIGNATURE_CROP.name ||
                    it.workflowType == WorkflowType.SIGNATURE_RESIZER.name
            }
            "VERIFIED" -> jobs.filter { it.isUnderLimit && it.status == "VERIFIED" }
            else -> jobs
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        AmbientStudioHeader {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Database & Exports",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "SQLite Room • ${AppDatabase.DB_NAME}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("db_settings_button")) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Settings",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().weight(1f),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatTile(
                        title = "Saved Jobs",
                        value = jobs.size.toString(),
                        icon = Icons.Default.History,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        title = "Verified <19KB",
                        value = verifiedCount.toString(),
                        icon = Icons.Default.Verified,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatTile(
                        title = "SQLite DB",
                        value = ImageIoUtil.formatBytesLong(storageStats.databaseSizeBytes),
                        icon = Icons.Default.Storage,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        title = "Temp Cache",
                        value = "${ImageIoUtil.formatBytesLong(storageStats.tempCacheSizeBytes)} (${storageStats.tempFileCount})",
                        icon = Icons.Default.CleaningServices,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Cleanup & logs buttons
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onClearTempCache,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("db_clear_cache"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Clear Cache", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onShareLogs,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("db_share_logs"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Export Logs", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onClearAllJobs,
                        enabled = jobs.isNotEmpty(),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("db_clear_jobs"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Clear DB", maxLines = 1)
                    }
                }
            }

            // On-device Engine & Privacy Card
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = tokens.cardSurface
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StudioIconBadge(
                            icon = Icons.Default.Lock,
                            contentDescription = null,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Local Privacy & Processing Stack",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "ML Kit Selfie Segmentation + Face Detection • Room SQLite persistence • Zero external image upload.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Filter Chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "ALL" to "All (${jobs.size})",
                        "PHOTOS" to "Photos",
                        "SIGNATURES" to "Signatures",
                        "VERIFIED" to "Verified < 19 KB"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = filter == key,
                            onClick = { filter = key },
                            label = { Text(label) }
                        )
                    }
                }
            }

            if (filteredJobs.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = tokens.cardSurface
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.Storage,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "No saved records yet",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Export a resized photo, cropped signature, or passport photo to track its verified dimensions and KB here.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredJobs, key = { it.id }) { job ->
                    JobHistoryCard(
                        job = job,
                        onShare = {
                            val file = job.previewPath?.let { File(it) }
                            if (file != null && file.exists()) {
                                val mime = if (job.outputFileName.endsWith(".png")) "image/png" else "image/jpeg"
                                ImageIoUtil.shareFile(context, file, mime, "Share ${job.outputFileName}")
                            }
                        },
                        onDelete = { onDeleteJob(job.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun StatTile(
    title: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    val tokens = LocalStudioTokens.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = tokens.cardSurface
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun JobHistoryCard(
    job: ProcessingJobEntity,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val tokens = LocalStudioTokens.current
    val sdf = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }
    val icon = when (job.workflowType) {
        WorkflowType.PASSPORT_EDITOR.name -> Icons.Default.Badge
        WorkflowType.SIGNATURE_CROP.name, WorkflowType.SIGNATURE_RESIZER.name -> Icons.Default.Draw
        else -> Icons.Default.PhotoSizeSelectLarge
    }
    val canShare = job.previewPath?.let { File(it).exists() } == true

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = tokens.cardSurface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StudioIconBadge(
                icon = icon,
                contentDescription = null,
                containerColor = if (job.isUnderLimit) VerifiedGreen.copy(alpha = 0.16f) else MaterialTheme.colorScheme.secondaryContainer,
                iconTint = if (job.isUnderLimit) VerifiedGreen else MaterialTheme.colorScheme.onSecondaryContainer,
                size = 42.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = job.workflowType.replace("_", " ").lowercase()
                        .replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${job.widthPx}×${job.heightPx} px • ${ImageIoUtil.formatKb(job.fileSizeBytes)} • ${sdf.format(Date(job.createdAtMs))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (job.notes.isNotEmpty()) {
                    Text(
                        text = job.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (canShare) {
                IconButton(onClick = onShare) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "Share exported file",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete record",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
