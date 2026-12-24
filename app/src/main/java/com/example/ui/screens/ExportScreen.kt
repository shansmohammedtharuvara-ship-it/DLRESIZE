package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.SaveAs
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ProcessingJobEntity
import com.example.data.StorageStats
import com.example.data.WorkflowType
import com.example.processing.ImageIoUtil
import com.example.ui.components.AmbientStudioHeader
import com.example.ui.theme.LocalStudioTokens
import com.example.ui.theme.VerifiedGreen
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ExportScreen(
    jobs: List<ProcessingJobEntity>,
    storageStats: StorageStats,
    onDownloadAgain: (ProcessingJobEntity) -> Unit,
    onSaveToCustomUri: (ProcessingJobEntity, Uri) -> Unit,
    onShareJob: (ProcessingJobEntity) -> Unit,
    onDeleteJob: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalStudioTokens.current
    var selectedCategory by remember { mutableStateOf("ALL") }
    var previewJob by remember { mutableStateOf<ProcessingJobEntity?>(null) }
    var pendingSaveJob by remember { mutableStateOf<ProcessingJobEntity?>(null) }

    val saveDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ImageIoUtil.MIME_JPEG)
    ) { uri ->
        val job = pendingSaveJob
        pendingSaveJob = null
        if (uri != null && job != null) {
            onSaveToCustomUri(job, uri)
        }
    }

    // Only show real persisted JPEG files (not failed attempts)
    val exportedJobs = remember(jobs) {
        jobs.filter { job ->
            val path = job.previewPath
            job.status != "FAILED" && path != null && File(path).exists()
        }
    }

    val filteredJobs = remember(exportedJobs, selectedCategory) {
        when (selectedCategory) {
            "ALL" -> exportedJobs
            "PHOTO_EDITING_PDF" -> exportedJobs.filter {
                it.workflowType == WorkflowType.PHOTO_EDITING.name &&
                    it.outputFileName.startsWith("DLResize_PDFtoJPG")
            }
            else -> exportedJobs.filter { it.workflowType == selectedCategory }
        }
    }

    val categories = listOf(
        "ALL" to "All (${exportedJobs.size})",
        WorkflowType.PHOTO_RESIZER.name to "Photo Resizer",
        WorkflowType.PHOTO_EDITING.name to "Photo Editing",
        "PHOTO_EDITING_PDF" to "Photo Editing → PDF to JPG",
        WorkflowType.SIGNATURE_CROP.name to "Signature Crop",
        WorkflowType.SIGNATURE_RESIZER.name to "Signature Resizer",
        WorkflowType.PASSPORT_EDITOR.name to "Passport Photo Editor"
    )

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
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Export Folder",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "JPEG",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Text(
                        text = "${storageStats.exportFileCount} files • ${ImageIoUtil.formatBytesLong(storageStats.exportFolderSizeBytes)} • Original quality preserved",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("export_settings_button")) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Settings",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Category Filter Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categories.forEach { (key, label) ->
                FilterChip(
                    selected = selectedCategory == key,
                    onClick = { selectedCategory = key },
                    label = { Text(label, maxLines = 1) },
                    modifier = Modifier.testTag("export_filter_$key")
                )
            }
        }

        if (filteredJobs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = tokens.cardSurface,
                    modifier = Modifier.widthIn(max = 420.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "No exported JPEGs here yet",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Every photo and signature you process is automatically saved here as a verified .jpg file with its original quality preserved.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f)
            ) {
                val columns = when {
                    maxWidth >= 1040.dp -> 3
                    maxWidth >= 680.dp -> 2
                    else -> 1
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredJobs, key = { it.id }) { job ->
                        ExportItemCard(
                            job = job,
                            onPreview = { previewJob = job },
                            onDownloadAgain = { onDownloadAgain(job) },
                            onSaveAs = {
                                pendingSaveJob = job
                                saveDocumentLauncher.launch(job.outputFileName)
                            },
                            onShare = { onShareJob(job) },
                            onDelete = { onDeleteJob(job.id) }
                        )
                    }
                }
            }
        }
    }

    // Full Preview Modal Dialog
    val activePreview = previewJob
    if (activePreview != null) {
        ExportPreviewDialog(
            job = activePreview,
            onDismiss = { previewJob = null },
            onDownloadAgain = { onDownloadAgain(activePreview) },
            onSaveAs = {
                pendingSaveJob = activePreview
                saveDocumentLauncher.launch(activePreview.outputFileName)
            },
            onShare = { onShareJob(activePreview) },
            onDelete = {
                onDeleteJob(activePreview.id)
                previewJob = null
            }
        )
    }
}

@Composable
private fun ExportItemCard(
    job: ProcessingJobEntity,
    onPreview: () -> Unit,
    onDownloadAgain: () -> Unit,
    onSaveAs: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val tokens = LocalStudioTokens.current
    val sdf = remember { SimpleDateFormat("MMM d, yyyy • HH:mm", Locale.US) }
    val thumb by produceState<Bitmap?>(initialValue = null, key1 = job.previewPath) {
        value = job.previewPath?.let { ImageIoUtil.decodeThumbnailFromPath(it, maxSize = 260) }
    }
    val categoryLabel = when (job.workflowType) {
        WorkflowType.PHOTO_RESIZER.name -> "Photo Resizer"
        WorkflowType.PHOTO_EDITING.name -> if (job.outputFileName.startsWith("DLResize_PDFtoJPG")) {
            "Photo Editing → PDF to JPG"
        } else {
            "Photo Editing"
        }
        WorkflowType.SIGNATURE_CROP.name -> "Signature Crop"
        WorkflowType.SIGNATURE_RESIZER.name -> "Signature Resizer"
        WorkflowType.PASSPORT_EDITOR.name -> "Passport Photo Editor"
        else -> job.workflowType
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onPreview)
            .testTag("export_card_${job.id}"),
        shape = RoundedCornerShape(22.dp),
        color = tokens.cardSurface
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (job.workflowType.contains("SIGNATURE")) Color.White
                            else tokens.cardSurfaceElevated
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = thumb
                    if (bmp != null) {
                        Image(
                            bitmap = remember(bmp) { bmp.asImageBitmap() },
                            contentDescription = "Thumbnail for ${job.outputFileName}",
                            contentScale = if (job.workflowType.contains("SIGNATURE")) ContentScale.Fit else ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().padding(if (job.workflowType.contains("SIGNATURE")) 4.dp else 0.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Image,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = categoryLabel,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (job.isUnderLimit) VerifiedGreen.copy(alpha = 0.16f)
                                    else MaterialTheme.colorScheme.secondaryContainer
                                )
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "JPG",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (job.isUnderLimit) VerifiedGreen else MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = job.outputFileName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "${job.widthPx} × ${job.heightPx} px  •  ${ImageIoUtil.formatKb(job.fileSizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = sdf.format(Date(job.createdAtMs)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onSaveAs, modifier = Modifier.testTag("export_saveas_${job.id}")) {
                    Icon(
                        imageVector = Icons.Default.SaveAs,
                        contentDescription = "Save copy to folder",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onDownloadAgain, modifier = Modifier.testTag("export_download_${job.id}")) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = "Download JPEG again",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onShare, modifier = Modifier.testTag("export_share_${job.id}")) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "Share JPEG file",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.testTag("export_delete_${job.id}")) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete exported JPEG",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ExportPreviewDialog(
    job: ProcessingJobEntity,
    onDismiss: () -> Unit,
    onDownloadAgain: () -> Unit,
    onSaveAs: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val fullBmp by produceState<Bitmap?>(initialValue = null, key1 = job.previewPath) {
        value = job.previewPath?.let { ImageIoUtil.decodeBitmapFromPath(it) }
    }
    val sdf = remember { SimpleDateFormat("MMM d, yyyy • HH:mm:ss", Locale.US) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .widthIn(max = 560.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Export Preview",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close preview",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(
                            if (job.workflowType == WorkflowType.SIGNATURE_RESIZER.name) 4f / 1f
                            else (job.widthPx.toFloat() / job.heightPx.coerceAtLeast(1)).coerceIn(0.6f, 3.2f)
                        )
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (job.workflowType.contains("SIGNATURE")) Color.White else MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = fullBmp
                    if (bmp != null) {
                        Image(
                            bitmap = remember(bmp) { bmp.asImageBitmap() },
                            contentDescription = "Full exported JPEG preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = job.outputFileName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "JPEG (image/jpeg) • ${job.widthPx} × ${job.heightPx} px • ${ImageIoUtil.formatKb(job.fileSizeBytes)} (${job.fileSizeBytes} bytes)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Processed ${sdf.format(Date(job.createdAtMs))} • Quality Q${job.jpegQuality}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onDownloadAgain,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Download")
                    }
                    OutlinedButton(
                        onClick = onShare,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onSaveAs,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.SaveAs, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save to Folder")
                    }
                    OutlinedButton(
                        onClick = onDelete,
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Delete",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
