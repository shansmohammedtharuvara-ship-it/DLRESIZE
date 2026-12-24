package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.PhotoSizeSelectLarge
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.example.processing.ImageIoUtil
import com.example.processing.PdfConverter
import com.example.processing.UtilityToolType
import com.example.ui.components.AmbientStudioHeader
import com.example.ui.components.PickImageWorkspace
import com.example.ui.theme.LocalStudioTokens
import com.example.ui.theme.VerifiedGreen
import com.example.viewmodel.PdfPageItemState
import com.example.viewmodel.PdfPageStatus
import com.example.viewmodel.PdfRenderPreset
import com.example.viewmodel.PdfToJpgState

@Composable
fun PdfToJpgScreen(
    state: PdfToJpgState,
    onPickPdfUri: (Uri) -> Unit,
    onTogglePageSelected: (Int) -> Unit,
    onSetAllSelected: (Boolean) -> Unit,
    onSelectPreset: (PdfRenderPreset) -> Unit,
    onConvertSelected: () -> Unit,
    onConvertAll: () -> Unit,
    onDownloadPage: (Int) -> Unit,
    onDownloadAll: () -> Unit,
    onSharePage: (Int) -> Unit,
    onOpenPreview: (Int?) -> Unit,
    onSendToPhotoEditing: (Int) -> Unit,
    onSendToPhotoResizer: (Int) -> Unit,
    onSendToSignatureCrop: (Int) -> Unit,
    onOpenUtilityTool: (UtilityToolType) -> Unit,
    onReset: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val tokens = LocalStudioTokens.current

    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onPickPdfUri(uri)
    }
    val launchPdfPicker = {
        pdfPicker.launch(arrayOf(PdfConverter.MIME_PDF))
    }

    if (state.pages.isEmpty() && !state.isLoadingDocument) {
        Column(modifier = modifier.fillMaxSize()) {
            if (state.errorMessage != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            PickImageWorkspace(
                title = "PDF to JPG",
                subtitle = "Photo Editing sub-option • Select pages or convert all to readable JPEG",
                heroIcon = Icons.Default.PictureAsPdf,
                onBack = onBack,
                onPickImage = launchPdfPicker,
                primaryButtonLabel = "Select PDF File",
                cardPromptText = "Pick a PDF document",
                modifier = Modifier.weight(1f)
            )
        }
        return
    }

    val selectedCount = state.pages.count { it.selected }
    val convertedCount = state.pages.count { it.status == PdfPageStatus.READY }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        AmbientStudioHeader {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("pdf_to_jpg_back")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "PDF to JPG",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (state.sourceFileName.isNotBlank()) {
                            "${state.sourceFileName} • ${state.pageCount} page${if (state.pageCount == 1) "" else "s"}"
                        } else {
                            "Photo Editing → PDF to JPG"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = launchPdfPicker, modifier = Modifier.testTag("pdf_to_jpg_repick")) {
                    Icon(
                        imageVector = Icons.Default.PictureAsPdf,
                        contentDescription = "Pick another PDF",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onReset, modifier = Modifier.testTag("pdf_to_jpg_reset")) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Reset",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (state.isLoadingDocument) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = state.statusMessage.ifBlank { "Reading PDF pages…" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 165.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Controls Header spanning full width
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (state.errorMessage != null) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.errorContainer
                            ) {
                                Text(
                                    text = state.errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        // Readability resolution selector
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = tokens.cardSurface
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Rendering Resolution (Text Readability)",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    PdfRenderPreset.entries.forEach { preset ->
                                        FilterChip(
                                            selected = state.renderPreset == preset,
                                            onClick = { onSelectPreset(preset) },
                                            label = { Text(preset.shortLabel) },
                                            modifier = Modifier.weight(1f),
                                            enabled = !state.isConverting
                                        )
                                    }
                                }
                                Text(
                                    text = "${state.renderPreset.label} • Preserves portrait & landscape proportions",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Selection & Convert action bar
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = tokens.cardSurface
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "$selectedCount of ${state.pageCount} pages selected",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        FilterChip(
                                            selected = selectedCount == state.pageCount,
                                            onClick = { onSetAllSelected(true) },
                                            label = { Text("All") },
                                            enabled = !state.isConverting
                                        )
                                        FilterChip(
                                            selected = selectedCount == 0,
                                            onClick = { onSetAllSelected(false) },
                                            label = { Text("Clear") },
                                            enabled = !state.isConverting
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = onConvertSelected,
                                        enabled = selectedCount > 0 && !state.isConverting,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("pdf_convert_selected"),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Text(
                                            text = "Convert ($selectedCount)",
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                    FilledTonalButton(
                                        onClick = onConvertAll,
                                        enabled = state.pageCount > 0 && !state.isConverting,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("pdf_convert_all"),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Text(
                                            text = "Convert All",
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                }

                                if (state.isConverting) {
                                    val progress = if (state.conversionTotalCount > 0) {
                                        state.conversionCompletedCount.toFloat() / state.conversionTotalCount.toFloat()
                                    } else 0f
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(999.dp))
                                    )
                                }

                                if (state.statusMessage.isNotBlank()) {
                                    Text(
                                        text = state.statusMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (state.isLoadingPreviews || state.isConverting) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Individual page cards with readable previews, numbers & per-page controls
                items(state.pages, key = { it.pageIndex }) { page ->
                    PdfPageCard(
                        page = page,
                        enabled = !state.isConverting,
                        onToggleSelect = { onTogglePageSelected(page.pageIndex) },
                        onPreview = { onOpenPreview(page.pageIndex) },
                        onDownload = { onDownloadPage(page.pageIndex) },
                        onShare = { onSharePage(page.pageIndex) },
                        onEditPhoto = { onSendToPhotoEditing(page.pageIndex) },
                        onResizePhoto = { onSendToPhotoResizer(page.pageIndex) },
                        onCropSig = { onSendToSignatureCrop(page.pageIndex) }
                    )
                }

                // New feature section placed strictly on the PDF to JPG result screen after successful conversion
                if (convertedCount > 0) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        PdfResultMoreToolsSection(
                            convertedCount = convertedCount,
                            onOpenTool = onOpenUtilityTool
                        )
                    }
                }
            }

            if (convertedCount > 0) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = tokens.cardSurfaceElevated,
                    tonalElevation = 4.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Button(
                            onClick = onDownloadAll,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("pdf_download_all"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Download All Converted Pages ($convertedCount JPG)",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "Saved under Export → Photo Editing → PDF to JPG",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
                    }
                }
            }
        }
    }

    val previewIdx = state.previewPageIndex
    val previewPage = previewIdx?.let { idx -> state.pages.firstOrNull { it.pageIndex == idx } }
    if (previewPage != null) {
        PdfPageFullPreviewDialog(
            page = previewPage,
            sourceFileName = state.sourceFileName,
            onDismiss = { onOpenPreview(null) },
            onDownload = { onDownloadPage(previewPage.pageIndex) },
            onShare = { onSharePage(previewPage.pageIndex) },
            onEditPhoto = {
                onOpenPreview(null)
                onSendToPhotoEditing(previewPage.pageIndex)
            },
            onResizePhoto = {
                onOpenPreview(null)
                onSendToPhotoResizer(previewPage.pageIndex)
            },
            onCropSig = {
                onOpenPreview(null)
                onSendToSignatureCrop(previewPage.pageIndex)
            }
        )
    }
}

@Composable
private fun PdfResultMoreToolsSection(
    convertedCount: Int,
    onOpenTool: (UtilityToolType) -> Unit
) {
    val tokens = LocalStudioTokens.current
    val tools = remember {
        listOf(
            UtilityToolType.JPG_TO_PDF to Icons.Default.PictureAsPdf,
            UtilityToolType.COMPRESS_JPG to Icons.Default.Compress,
            UtilityToolType.RESIZE_IMAGE to Icons.Default.PhotoSizeSelectLarge,
            UtilityToolType.IMAGE_TO_PNG to Icons.Default.Image,
            UtilityToolType.MERGE_IMAGES to Icons.Default.MergeType,
            UtilityToolType.CROP_IMAGE to Icons.Default.Crop
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "More Image & PDF Tools",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Use your $convertedCount converted JPG page${if (convertedCount == 1) "" else "s"} without losing results",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "7 Tools",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        tools.chunked(2).forEach { rowTools ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                rowTools.forEach { (tool, icon) ->
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(20.dp))
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                                shape = RoundedCornerShape(20.dp)
                            )
                            .clickable { onOpenTool(tool) }
                            .testTag("pdf_result_tool_${tool.name.lowercase()}"),
                        shape = RoundedCornerShape(20.dp),
                        color = tokens.cardSurface
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = tool.title,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(tokens.cardSurfaceElevated)
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = tool.badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = tool.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = tool.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Featured Free Crop card (touch-drag corners, edges & move freely — exact video workflow)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .border(
                    width = 1.5.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(20.dp)
                )
                .clickable { onOpenTool(UtilityToolType.FREE_CROP) }
                .testTag("pdf_result_tool_free_crop"),
            shape = RoundedCornerShape(20.dp),
            color = tokens.cardSurface
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CropFree,
                        contentDescription = "Free Crop",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = UtilityToolType.FREE_CROP.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Touch-drag corners, edges & move freely with live ratio",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "FREE",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun PdfPageCard(
    page: PdfPageItemState,
    enabled: Boolean,
    onToggleSelect: () -> Unit,
    onPreview: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit,
    onEditPhoto: () -> Unit,
    onResizePhoto: () -> Unit,
    onCropSig: () -> Unit
) {
    val tokens = LocalStudioTokens.current
    val shownBmp = page.convertedBitmap ?: page.thumbnail
    val imgBitmap = remember(shownBmp) { shownBmp?.asImageBitmap() }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pdf_page_card_${page.pageIndex}"),
        shape = RoundedCornerShape(18.dp),
        color = tokens.cardSurface
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = page.selected,
                        onCheckedChange = { onToggleSelect() },
                        enabled = enabled
                    )
                    Text(
                        text = "Page ${page.pageIndex + 1}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                when (page.status) {
                    PdfPageStatus.READY -> Icon(
                        Icons.Default.Check,
                        contentDescription = "Converted to JPEG",
                        tint = VerifiedGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    PdfPageStatus.CONVERTING -> CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    PdfPageStatus.FAILED -> Icon(
                        Icons.Default.ErrorOutline,
                        contentDescription = "Conversion failed",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    PdfPageStatus.PENDING -> {}
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.78f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                    .clickable(enabled = imgBitmap != null, onClick = onPreview),
                contentAlignment = Alignment.Center
            ) {
                if (imgBitmap != null) {
                    Image(
                        bitmap = imgBitmap,
                        contentDescription = "Preview of PDF page ${page.pageIndex + 1}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp)
                    )
                } else {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            when (page.status) {
                PdfPageStatus.READY -> {
                    val bytes = page.jpegBytes
                    if (bytes != null) {
                        Text(
                            text = "${page.widthPx}×${page.heightPx} • ${ImageIoUtil.formatKb(bytes.size)} • JPG",
                            style = MaterialTheme.typography.labelSmall,
                            color = VerifiedGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = onDownload,
                            modifier = Modifier.weight(1f).height(48.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = "Download page ${page.pageIndex + 1}", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("JPG", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = onShare,
                            modifier = Modifier.height(48.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Share page ${page.pageIndex + 1}", modifier = Modifier.size(16.dp))
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onEditPhoto,
                            modifier = Modifier.weight(1f).height(48.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.AutoFixHigh, contentDescription = "Edit in Photo Editing", modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Edit", style = MaterialTheme.typography.labelSmall)
                        }
                        FilledTonalButton(
                            onClick = onCropSig,
                            modifier = Modifier.weight(1f).height(48.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Crop, contentDescription = "Open in Signature Crop", modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Sign", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    FilledTonalButton(
                        onClick = onResizePhoto,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pdf_page_resize_${page.pageIndex}"),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.PhotoSizeSelectLarge, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Resize (420 × 525)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                    }
                }
                PdfPageStatus.FAILED -> {
                    Text(
                        text = page.errorMessage ?: "Conversion failed",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                PdfPageStatus.CONVERTING -> {
                    Text(
                        text = "Converting to JPG…",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                PdfPageStatus.PENDING -> {
                    Text(
                        text = "Tap preview to inspect",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun PdfPageFullPreviewDialog(
    page: PdfPageItemState,
    sourceFileName: String,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit,
    onEditPhoto: () -> Unit,
    onResizePhoto: () -> Unit,
    onCropSig: () -> Unit
) {
    val tokens = LocalStudioTokens.current
    val bmp = page.convertedBitmap ?: page.thumbnail ?: return
    val imgBitmap = remember(bmp) { bmp.asImageBitmap() }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp),
            shape = RoundedCornerShape(24.dp),
            color = tokens.cardSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Page ${page.pageIndex + 1} Preview",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val info = if (page.jpegBytes != null) {
                            "${page.widthPx} × ${page.heightPx} px • ${ImageIoUtil.formatKb(page.jpegBytes.size)} • Genuine JPG"
                        } else {
                            "$sourceFileName • Preview"
                        }
                        Text(
                            text = info,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close preview")
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(min = 220.dp, max = 420.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .padding(6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = imgBitmap,
                        contentDescription = "Full readable preview of page ${page.pageIndex + 1}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                if (page.status == PdfPageStatus.READY && page.jpegBytes != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onDownload,
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Download JPG")
                        }
                        OutlinedButton(
                            onClick = onShare,
                            modifier = Modifier.height(48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Share JPG", modifier = Modifier.size(16.dp))
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onEditPhoto,
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Photo Editing")
                        }
                        FilledTonalButton(
                            onClick = onCropSig,
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Crop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Signature Crop")
                        }
                    }
                    FilledTonalButton(
                        onClick = onResizePhoto,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pdf_preview_send_to_resizer"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.PhotoSizeSelectLarge, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Send to Photo Resizer (420 × 525 px)", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
