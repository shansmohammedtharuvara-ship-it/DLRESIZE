package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.processing.ImageIoUtil
import com.example.processing.ImageUtilityEngine
import com.example.processing.NormalizedCropRect
import com.example.processing.UtilityToolType
import com.example.ui.components.AmbientStudioHeader
import com.example.ui.components.FreeCropCanvas
import com.example.ui.components.StudioLabeledSwitchRow
import com.example.ui.components.StudioSliderCard
import com.example.ui.theme.LocalStudioTokens
import com.example.ui.theme.VerifiedGreen
import com.example.viewmodel.UtilityToolState
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun PdfUtilityToolScreen(
    state: UtilityToolState,
    onAddImages: (List<Uri>) -> Unit,
    onRemoveSourceImage: (Int) -> Unit,
    onQualityChange: (Int) -> Unit,
    onCompressToTargetKb: (Int) -> Unit,
    onApplyResize: (Int, Int) -> Unit,
    onToggleLockAspect: (Boolean) -> Unit,
    onToggleMergeVertical: (Boolean) -> Unit,
    onMergeSpacingChange: (Int) -> Unit,
    onCropRectChange: (NormalizedCropRect) -> Unit,
    onCropRectLiveChange: (NormalizedCropRect) -> Unit,
    onCropRectCommit: (NormalizedCropRect) -> Unit,
    onSetCropAspect: (Float?) -> Unit,
    onRotate90: () -> Unit,
    onFlipHorizontal: () -> Unit,
    onFlipVertical: () -> Unit,
    onResetCrop: () -> Unit,
    onRebuildPdf: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val tokens = LocalStudioTokens.current

    val multiPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onAddImages(uris)
    }
    val launchAddImages = { multiPicker.launch(arrayOf("image/*")) }

    val tool = state.tool
    val isCropTool = tool == UtilityToolType.CROP_IMAGE || tool == UtilityToolType.FREE_CROP
    val showMultiStrip = tool == UtilityToolType.JPG_TO_PDF || tool == UtilityToolType.MERGE_IMAGES
    var showFineTuneSliders by remember { mutableStateOf(false) }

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
                IconButton(onClick = onBack, modifier = Modifier.testTag("utility_back")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to PDF results",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tool.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${tool.subtitle} • Keeps PDF results intact",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (showMultiStrip) {
                    IconButton(onClick = launchAddImages, modifier = Modifier.testTag("utility_add_images")) {
                        Icon(
                            imageVector = Icons.Default.AddPhotoAlternate,
                            contentDescription = "Add images",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                } else if (isCropTool) {
                    OutlinedButton(
                        onClick = onResetCrop,
                        modifier = Modifier
                            .height(48.dp)
                            .padding(end = 6.dp)
                            .testTag("utility_crop_revert"),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Text("Revert", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (state.isProcessing && !isCropTool) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Processing ${tool.title}…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else if (isCropTool) {
                val srcBmp = state.sourceImages.firstOrNull()
                if (srcBmp != null) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .border(
                                1.5.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                                RoundedCornerShape(22.dp)
                            ),
                        shape = RoundedCornerShape(22.dp),
                        color = Color.Black
                    ) {
                        FreeCropCanvas(
                            bitmap = srcBmp,
                            cropRect = state.cropRect,
                            lockedAspectRatio = state.lockedCropAspect,
                            onCropRectLiveChange = onCropRectLiveChange,
                            onCropRectCommit = onCropRectCommit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 300.dp, max = 420.dp)
                        )
                    }
                }
            } else {
                // Live Preview Card for non-crop tools
                val previewBmp = state.previewBitmap ?: state.sourceImages.firstOrNull()
                if (previewBmp != null) {
                    val imgBitmap = remember(previewBmp) { previewBmp.asImageBitmap() }
                    val ratio = (previewBmp.width.toFloat() / previewBmp.height.coerceAtLeast(1).toFloat())
                        .coerceIn(0.55f, 1.85f)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .border(
                                1.5.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                                RoundedCornerShape(22.dp)
                            ),
                        shape = RoundedCornerShape(22.dp),
                        color = Color.White
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(ratio)
                                .padding(8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = imgBitmap,
                                contentDescription = "${tool.title} preview",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (tool == UtilityToolType.JPG_TO_PDF) {
                                Surface(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp),
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color.Black.copy(alpha = 0.78f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.PictureAsPdf,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "${state.sourceImages.size} page${if (state.sourceImages.size == 1) "" else "s"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Status / Output Metrics Card
            if (state.outputSizeBytes > 0) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = VerifiedGreen.copy(alpha = 0.16f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Output ready",
                            tint = VerifiedGreen,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = buildString {
                                    if (tool == UtilityToolType.JPG_TO_PDF) {
                                        append("PDF Ready • ${state.sourceImages.size} page${if (state.sourceImages.size == 1) "" else "s"}")
                                    } else if (isCropTool) {
                                        val srcBmp = state.sourceImages.firstOrNull()
                                        val liveW = ((state.cropRect.right - state.cropRect.left) * (srcBmp?.width ?: state.outputWidthPx)).roundToInt().coerceAtLeast(1)
                                        val liveH = ((state.cropRect.bottom - state.cropRect.top) * (srcBmp?.height ?: state.outputHeightPx)).roundToInt().coerceAtLeast(1)
                                        append("$liveW × $liveH px  •  ${ImageUtilityEngine.formatCropRatioLabel(liveW, liveH)}")
                                    } else {
                                        append("${state.outputWidthPx} × ${state.outputHeightPx} px")
                                    }
                                    append("  •  ${ImageIoUtil.formatBytesLong(state.outputSizeBytes.toLong())}")
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = VerifiedGreen
                            )
                            Text(
                                text = buildString {
                                    append("Format: ${if (isCropTool) "JPG" else tool.badge}")
                                    if (isCropTool) {
                                        append(if (state.lockedCropAspect == null) " • Free Crop (drag any corner/edge)" else " • Ratio locked")
                                    }
                                    if (state.originalSizeBytes > 0 && (tool == UtilityToolType.COMPRESS_JPG || tool == UtilityToolType.IMAGE_TO_PNG)) {
                                        val diffPct = ((state.originalSizeBytes - state.outputSizeBytes) * 100.0 / state.originalSizeBytes).roundToInt()
                                        if (diffPct > 0) append(" • Reduced by $diffPct% vs original JPG")
                                        else if (diffPct < 0) append(" • +${-diffPct}% vs JPG (lossless)")
                                    }
                                    if (tool == UtilityToolType.COMPRESS_JPG) append(" • Q${state.jpegQuality}")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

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

            // Multi-image strip for JPG to PDF and Merge Images
            if (showMultiStrip) {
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
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Included Images (${state.sourceImages.size})",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            OutlinedButton(
                                onClick = launchAddImages,
                                modifier = Modifier.height(48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add")
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            state.sourceImages.forEachIndexed { idx, bmp ->
                                val thumbImg = remember(bmp) { bmp.asImageBitmap() }
                                Box(
                                    modifier = Modifier
                                        .size(width = 72.dp, height = 88.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.White)
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                                ) {
                                    Image(
                                        bitmap = thumbImg,
                                        contentDescription = "Included image ${idx + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    if (state.sourceImages.size > 1) {
                                        IconButton(
                                            onClick = { onRemoveSourceImage(idx) },
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .size(48.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .background(Color.Black.copy(alpha = 0.78f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    Icons.Default.Close,
                                                    contentDescription = "Remove image ${idx + 1}",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(bottom = 4.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Color.Black.copy(alpha = 0.72f))
                                            .padding(horizontal = 6.dp, vertical = 1.dp)
                                    ) {
                                        Text("${idx + 1}", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Tool-specific Controls
            when (tool) {
                UtilityToolType.JPG_TO_PDF -> {
                    Button(
                        onClick = onRebuildPdf,
                        enabled = state.sourceImages.isNotEmpty() && !state.isProcessing,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Rebuild PDF (${state.sourceImages.size} pages)")
                    }
                }
                UtilityToolType.COMPRESS_JPG -> {
                    StudioSliderCard(
                        label = "JPEG Quality",
                        value = state.jpegQuality.toFloat(),
                        valueRange = 10f..100f,
                        formattedValue = "${state.jpegQuality}%",
                        onValueChange = { onQualityChange(it.roundToInt()) }
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(19 to "Under 19 KB", 50 to "Under 50 KB", 100 to "Under 100 KB").forEach { (kb, label) ->
                            FilterChip(
                                selected = false,
                                onClick = { onCompressToTargetKb(kb) },
                                label = { Text(label) }
                            )
                        }
                        FilterChip(
                            selected = state.jpegQuality == 85,
                            onClick = { onQualityChange(85) },
                            label = { Text("Q85") }
                        )
                    }
                }
                UtilityToolType.RESIZE_IMAGE -> {
                    val src = state.sourceImages.firstOrNull()
                    val aspect = (src?.width?.toFloat() ?: 4f) / (src?.height?.coerceAtLeast(1)?.toFloat() ?: 5f)
                    var widthText by remember(state.targetWidthPx) { mutableStateOf(state.targetWidthPx.toString()) }
                    var heightText by remember(state.targetHeightPx) { mutableStateOf(state.targetHeightPx.toString()) }

                    LaunchedEffect(state.targetWidthPx, state.targetHeightPx) {
                        widthText = state.targetWidthPx.toString()
                        heightText = state.targetHeightPx.toString()
                    }

                    StudioLabeledSwitchRow(
                        icon = Icons.Default.Check,
                        title = "Lock Aspect Ratio",
                        description = "Prevents stretching when changing dimensions",
                        checked = state.lockAspectRatio,
                        onCheckedChange = onToggleLockAspect
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = widthText,
                            onValueChange = { raw ->
                                val clean = raw.filter { it.isDigit() }.take(4)
                                widthText = clean
                                val w = clean.toIntOrNull()
                                if (w != null && state.lockAspectRatio) {
                                    heightText = (w / aspect).roundToInt().coerceIn(16, 4096).toString()
                                }
                            },
                            label = { Text("Width (px)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = heightText,
                            onValueChange = { raw ->
                                val clean = raw.filter { it.isDigit() }.take(4)
                                heightText = clean
                                val h = clean.toIntOrNull()
                                if (h != null && state.lockAspectRatio) {
                                    widthText = (h * aspect).roundToInt().coerceIn(16, 4096).toString()
                                }
                            },
                            label = { Text("Height (px)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            420 to 525,
                            800 to 1000,
                            1080 to 1350,
                            1200 to 1600
                        ).forEach { (pw, ph) ->
                            FilterChip(
                                selected = state.targetWidthPx == pw && state.targetHeightPx == ph,
                                onClick = { onApplyResize(pw, ph) },
                                label = { Text("${pw}×${ph}") }
                            )
                        }
                    }
                    Button(
                        onClick = {
                            val w = widthText.toIntOrNull() ?: state.targetWidthPx
                            val h = heightText.toIntOrNull() ?: state.targetHeightPx
                            onApplyResize(w.coerceIn(16, 4096), h.coerceIn(16, 4096))
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    ) {
                        Text("Apply Custom Size", fontWeight = FontWeight.SemiBold)
                    }
                }
                UtilityToolType.IMAGE_TO_PNG -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = tokens.cardSurface
                    ) {
                        Text(
                            text = "Lossless PNG encoding preserves razor-sharp document text and graphic edges with zero compression artifacts.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
                UtilityToolType.MERGE_IMAGES -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilterChip(
                            selected = state.mergeVertical,
                            onClick = { onToggleMergeVertical(true) },
                            label = { Text("Vertical Stack") },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = !state.mergeVertical,
                            onClick = { onToggleMergeVertical(false) },
                            label = { Text("Side by Side") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    StudioSliderCard(
                        label = "Gap Spacing",
                        value = state.mergeSpacingPx.toFloat(),
                        valueRange = 0f..80f,
                        formattedValue = "${state.mergeSpacingPx} px",
                        onValueChange = { onMergeSpacingChange(it.roundToInt()) }
                    )
                }
                UtilityToolType.CROP_IMAGE, UtilityToolType.FREE_CROP -> {
                    val c = state.cropRect
                    val presets = listOf(
                        null to "Free",
                        (5f / 7f) to "5:7",
                        (9f / 16f) to "9:16",
                        (4f / 5f) to "4:5",
                        (3f / 4f) to "3:4",
                        1f to "1:1",
                        (16f / 9f) to "16:9"
                    )
                    // Quick aspect ratio strip (default Free = unconstrained dragging like the video)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        presets.forEach { (ratio, label) ->
                            val isSelected = if (ratio == null) {
                                state.lockedCropAspect == null
                            } else {
                                state.lockedCropAspect != null && abs(state.lockedCropAspect - ratio) < 0.01f
                            }
                            FilterChip(
                                selected = isSelected,
                                onClick = { onSetCropAspect(ratio) },
                                label = { Text(label, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium) },
                                modifier = Modifier.testTag("free_crop_ratio_${label.replace(':', '_').lowercase()}")
                            )
                        }
                    }

                    // Transform toolbar (Rotate, Flip H, Flip V, Revert, Fine-tune)
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = tokens.cardSurface
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onRotate90,
                                modifier = Modifier.testTag("free_crop_rotate")
                            ) {
                                Icon(Icons.Default.RotateRight, contentDescription = "Rotate 90°", tint = MaterialTheme.colorScheme.onSurface)
                            }
                            IconButton(
                                onClick = onFlipHorizontal,
                                modifier = Modifier.testTag("free_crop_flip_h")
                            ) {
                                Icon(Icons.Default.Flip, contentDescription = "Flip horizontal", tint = MaterialTheme.colorScheme.onSurface)
                            }
                            IconButton(
                                onClick = onFlipVertical,
                                modifier = Modifier.testTag("free_crop_flip_v")
                            ) {
                                Icon(Icons.Default.SwapVert, contentDescription = "Flip vertical", tint = MaterialTheme.colorScheme.onSurface)
                            }
                            IconButton(
                                onClick = onResetCrop,
                                modifier = Modifier.testTag("free_crop_reset")
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "Reset crop and transforms", tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(
                                onClick = { showFineTuneSliders = !showFineTuneSliders },
                                modifier = Modifier.testTag("free_crop_toggle_sliders")
                            ) {
                                Icon(
                                    Icons.Default.Tune,
                                    contentDescription = "Toggle percentage sliders",
                                    tint = if (showFineTuneSliders) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Text(
                        text = "Drag any corner or edge to resize freely, or drag inside the box to move.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (showFineTuneSliders) {
                        StudioSliderCard(
                            label = "Left Edge",
                            value = c.left,
                            valueRange = 0f..0.85f,
                            formattedValue = "${(c.left * 100).roundToInt()}%",
                            onValueChange = { onCropRectChange(c.copy(left = it)) }
                        )
                        StudioSliderCard(
                            label = "Right Edge",
                            value = c.right,
                            valueRange = 0.15f..1f,
                            formattedValue = "${(c.right * 100).roundToInt()}%",
                            onValueChange = { onCropRectChange(c.copy(right = it)) }
                        )
                        StudioSliderCard(
                            label = "Top Edge",
                            value = c.top,
                            valueRange = 0f..0.85f,
                            formattedValue = "${(c.top * 100).roundToInt()}%",
                            onValueChange = { onCropRectChange(c.copy(top = it)) }
                        )
                        StudioSliderCard(
                            label = "Bottom Edge",
                            value = c.bottom,
                            valueRange = 0.15f..1f,
                            formattedValue = "${(c.bottom * 100).roundToInt()}%",
                            onValueChange = { onCropRectChange(c.copy(bottom = it)) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            val outputLabel = when (tool) {
                UtilityToolType.JPG_TO_PDF -> "PDF"
                UtilityToolType.IMAGE_TO_PNG -> "PNG"
                else -> "JPG"
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onDownload,
                    enabled = state.outputSizeBytes > 0 && !state.isProcessing,
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("utility_download"),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Download $outputLabel", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onShare,
                    enabled = state.outputFile != null && !state.isProcessing,
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("utility_share"),
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = "Share $outputLabel", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
