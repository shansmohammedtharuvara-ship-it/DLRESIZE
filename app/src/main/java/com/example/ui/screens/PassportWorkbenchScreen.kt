package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Deblur
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.PhotoSizeSelectLarge
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.processing.BackgroundMatchParams
import com.example.processing.BackgroundRemover
import com.example.processing.EnhancementParams
import com.example.processing.ImageIoUtil
import com.example.processing.NormalizedCropRect
import com.example.processing.PdfConverter
import com.example.ui.components.AmbientStudioHeader
import com.example.ui.components.PassportGridOverlay
import com.example.ui.components.PickImageWorkspace
import com.example.ui.components.StudioLabeledSwitchRow
import com.example.ui.components.StudioSliderCard
import com.example.ui.components.VerificationBadge
import com.example.ui.theme.LocalStudioTokens
import com.example.ui.theme.StandardRoyalBlueColor
import com.example.ui.theme.VividRoyalBlueColor
import com.example.viewmodel.PassportWorkbenchState
import kotlin.math.roundToInt

@Composable
fun PassportWorkbenchScreen(
    isPassportMode: Boolean,
    state: PassportWorkbenchState,
    onPickUri: (android.net.Uri) -> Unit,
    onPickPdfDirect: ((android.net.Uri) -> Unit)? = null,
    onToggleBgRemoval: (Boolean) -> Unit,
    onSelectBgColor: (Int) -> Unit,
    onBgMatchChange: (BackgroundMatchParams) -> Unit,
    onCropChange: (zoom: Float?, offsetX: Float?, offsetY: Float?) -> Unit,
    onEdgeCropChange: (NormalizedCropRect) -> Unit,
    onResetCrop: () -> Unit,
    onAutoAlign: () -> Unit,
    onEnhancementChange: (EnhancementParams) -> Unit,
    onToggleGrid: () -> Unit,
    onToggleBeforeAfter: () -> Unit,
    onToggleStrict19Kb: (Boolean) -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onSendToResizer: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val tokens = LocalStudioTokens.current
    var activeTab by remember { mutableStateOf(0) } // 0 = BG & Crop, 1 = Enhance

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onPickUri(uri)
    }
    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            if (onPickPdfDirect != null) onPickPdfDirect(uri) else onPickUri(uri)
        }
    }
    val launchImagePicker = { imagePicker.launch(arrayOf("image/*")) }
    val launchPdfPicker = { pdfPicker.launch(arrayOf(PdfConverter.MIME_PDF)) }
    val launchCombinedPicker = { imagePicker.launch(PdfConverter.SUPPORTED_PICKER_MIMES) }

    val screenTitle = if (isPassportMode) "Passport Photo Editor" else "Photo Editing"
    val screenSubtitle = if (isPassportMode) {
        "BG removal • Royal blue • Auto alignment • 420×525 < 19 KB"
    } else {
        "Background removal to royal blue & passport-style cropping"
    }

    if (state.originalBitmap == null && !state.isProcessing) {
        PickImageWorkspace(
            title = screenTitle,
            subtitle = screenSubtitle,
            heroIcon = if (isPassportMode) Icons.Default.Badge else Icons.Default.AutoFixHigh,
            onBack = onBack,
            onPickImage = launchImagePicker,
            onPickPdf = launchPdfPicker,
            modifier = modifier
        )
        return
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
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("workbench_back")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = screenTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isPassportMode) "420 × 525 px • Royal Blue • < 19 KB" else "BG Removal, Crop & Enhancement",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onToggleGrid, modifier = Modifier.testTag("workbench_grid_toggle")) {
                    Icon(
                        imageVector = Icons.Default.GridOn,
                        contentDescription = "Toggle alignment grid",
                        tint = if (state.showGrid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onToggleBeforeAfter, modifier = Modifier.testTag("workbench_compare_toggle")) {
                    Icon(
                        imageVector = Icons.Default.Compare,
                        contentDescription = "Before and after preview",
                        tint = if (state.showBefore) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = launchCombinedPicker, modifier = Modifier.testTag("workbench_repick")) {
                    Icon(
                        imageVector = Icons.Default.AddPhotoAlternate,
                        contentDescription = "Pick another photo",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        if (state.isProcessing) {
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
                        text = state.detectionSummary.ifBlank { "Detecting person, face & shoulders on-device…" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            val previewPane: @Composable () -> Unit = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val shownBitmap = if (state.showBefore) {
                        state.originalBitmap
                    } else {
                        state.finalOutputBitmap ?: state.previewCroppedBitmap ?: state.originalBitmap
                    }

                if (shownBitmap != null) {
                    val imageBitmap = remember(shownBitmap) { shownBitmap.asImageBitmap() }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.74f)
                            .aspectRatio(420f / 525f)
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color(state.backgroundColor))
                            .border(
                                width = 1.5.dp,
                                color = if (state.showBefore) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(22.dp)
                            )
                            .pointerInput(state.zoom, state.offsetX, state.offsetY, state.showBefore) {
                                if (!state.showBefore) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        val dx = -dragAmount.x / (size.width.toFloat() * 1.4f * state.zoom)
                                        val dy = -dragAmount.y / (size.height.toFloat() * 1.4f * state.zoom)
                                        onCropChange(null, state.offsetX + dx, state.offsetY + dy)
                                    }
                                }
                            }
                    ) {
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = if (state.showBefore) "Original photograph" else "Edited passport photo preview",
                            contentScale = if (state.showBefore) ContentScale.Crop else ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (state.showGrid && !state.showBefore) {
                            PassportGridOverlay(modifier = Modifier.fillMaxSize())
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.Black.copy(alpha = 0.65f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (state.showBefore) "BEFORE" else "AFTER • DRAG TO PAN",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                }

                    if (state.detectionSummary.isNotEmpty()) {
                        Text(
                            text = state.detectionSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (state.finalOutputBytes != null) {
                        VerificationBadge(
                            widthPx = 420,
                            heightPx = 525,
                            sizeBytes = state.finalOutputBytes.size,
                            isUnderLimit = state.isUnderLimit,
                            quality = if (state.finalQuality > 0) state.finalQuality else null
                        )
                    }
                    if (state.exportFileName != null) {
                        Text(
                            text = "JPEG Export: ${state.exportFileName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            val controlsPane: @Composable () -> Unit = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {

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

                // Quick action row (Auto Align, Reset Crop, Before/After)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = false,
                        onClick = onAutoAlign,
                        label = { Text("Auto Align") },
                        leadingIcon = {
                            Icon(Icons.Default.CenterFocusStrong, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        modifier = Modifier.weight(1f).testTag("workbench_auto_align")
                    )
                    FilterChip(
                        selected = false,
                        onClick = onResetCrop,
                        label = { Text("Reset Crop") },
                        leadingIcon = {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        modifier = Modifier.weight(1f).testTag("workbench_reset_crop")
                    )
                }

                // Segmented editor tabs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(tokens.cardSurface)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("BG & Crop" to Icons.Default.Crop, "Enhance" to Icons.Default.AutoFixHigh)
                        .forEachIndexed { idx, (label, icon) ->
                            val selected = activeTab == idx
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { activeTab = idx },
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                }

                if (activeTab == 0) {
                    StudioLabeledSwitchRow(
                        icon = Icons.Default.AutoFixHigh,
                        title = "Remove Background",
                        description = "On-device person detection & royal blue replacement",
                        checked = state.removeBackground,
                        onCheckedChange = onToggleBgRemoval
                    )

                    if (state.removeBackground) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = tokens.cardSurface
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "Background Color",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.height(10.dp))
                                val bgOptions = listOf(
                                    Triple("Royal Blue", StandardRoyalBlueColor, BackgroundRemover.STANDARD_ROYAL_BLUE),
                                    Triple("Vivid Blue", VividRoyalBlueColor, BackgroundRemover.VIVID_ROYAL_BLUE),
                                    Triple("Sky Blue", Color(0xFF4A90D9), BackgroundRemover.LIGHT_BLUE_BG),
                                    Triple("White", Color.White, BackgroundRemover.CLEAN_WHITE_BG)
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    bgOptions.forEach { (name, color, argb) ->
                                        val selected = state.backgroundColor == argb
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(14.dp))
                                                .clickable { onSelectBgColor(argb) }
                                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .clip(CircleShape)
                                                    .background(color)
                                                    .border(
                                                        width = if (selected) 3.dp else 1.dp,
                                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                                        shape = CircleShape
                                                    )
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = name,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        val bg = state.bgMatch
                        StudioLabeledSwitchRow(
                            icon = Icons.Default.WbSunny,
                            title = "Auto-Match Person Lighting",
                            description = "Matches backdrop exposure & studio vignette to the subject",
                            checked = bg.autoMatchPersonLighting,
                            onCheckedChange = { onBgMatchChange(bg.copy(autoMatchPersonLighting = it)) }
                        )
                        StudioSliderCard(
                            label = "Edge Trim (Remove Halo)",
                            icon = Icons.Default.Crop,
                            value = bg.edgeTrim,
                            valueRange = 0f..1f,
                            formattedValue = "${(bg.edgeTrim * 100).roundToInt()}%",
                            onValueChange = { onBgMatchChange(bg.copy(edgeTrim = it)) }
                        )
                        StudioSliderCard(
                            label = "Edge Softness",
                            icon = Icons.Default.Deblur,
                            value = bg.edgeFeatherStrength,
                            valueRange = 0f..1f,
                            formattedValue = "${(bg.edgeFeatherStrength * 100).roundToInt()}%",
                            onValueChange = { onBgMatchChange(bg.copy(edgeFeatherStrength = it)) }
                        )
                        StudioSliderCard(
                            label = "BG Exposure",
                            icon = Icons.Default.Brightness6,
                            value = bg.bgExposure,
                            valueRange = -30f..30f,
                            formattedValue = bg.bgExposure.roundToInt().toString(),
                            onValueChange = { onBgMatchChange(bg.copy(bgExposure = it)) }
                        )
                        StudioSliderCard(
                            label = "BG Contrast",
                            icon = Icons.Default.Contrast,
                            value = bg.bgContrast,
                            valueRange = -30f..30f,
                            formattedValue = bg.bgContrast.roundToInt().toString(),
                            onValueChange = { onBgMatchChange(bg.copy(bgContrast = it)) }
                        )
                    }

                    val crop = state.activeCrop
                    if (crop != null) {
                        Text(
                            text = "Direct Crop Bounds",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        StudioSliderCard(
                            label = "Left Edge",
                            value = crop.left,
                            valueRange = 0f..0.85f,
                            formattedValue = "${(crop.left * 100).roundToInt()}%",
                            onValueChange = { onEdgeCropChange(crop.copy(left = it)) }
                        )
                        StudioSliderCard(
                            label = "Right Edge",
                            value = crop.right,
                            valueRange = 0.15f..1f,
                            formattedValue = "${(crop.right * 100).roundToInt()}%",
                            onValueChange = { onEdgeCropChange(crop.copy(right = it)) }
                        )
                        StudioSliderCard(
                            label = "Top Edge",
                            value = crop.top,
                            valueRange = 0f..0.85f,
                            formattedValue = "${(crop.top * 100).roundToInt()}%",
                            onValueChange = { onEdgeCropChange(crop.copy(top = it)) }
                        )
                        StudioSliderCard(
                            label = "Bottom Edge",
                            value = crop.bottom,
                            valueRange = 0.15f..1f,
                            formattedValue = "${(crop.bottom * 100).roundToInt()}%",
                            onValueChange = { onEdgeCropChange(crop.copy(bottom = it)) }
                        )
                    }

                    StudioSliderCard(
                        label = "Zoom",
                        icon = Icons.Default.ZoomIn,
                        value = state.zoom,
                        valueRange = 0.7f..2.2f,
                        formattedValue = String.format(java.util.Locale.US, "%.2fx", state.zoom),
                        onValueChange = { onCropChange(it, null, null) }
                    )
                    StudioSliderCard(
                        label = "Horizontal Position",
                        value = state.offsetX,
                        valueRange = -0.35f..0.35f,
                        formattedValue = "${(state.offsetX * 100).roundToInt()}%",
                        onValueChange = { onCropChange(null, it, null) }
                    )
                    StudioSliderCard(
                        label = "Vertical Position (Headroom)",
                        value = state.offsetY,
                        valueRange = -0.35f..0.35f,
                        formattedValue = "${(state.offsetY * 100).roundToInt()}%",
                        onValueChange = { onCropChange(null, null, it) }
                    )
                } else {
                    // Enhancement tab (preserves facial identity & natural appearance)
                    val enh = state.enhancement
                    StudioSliderCard(
                        label = "Exposure (EV)",
                        icon = Icons.Default.WbSunny,
                        value = enh.exposure,
                        valueRange = -1.5f..1.5f,
                        formattedValue = String.format(java.util.Locale.US, "%+.2f EV", enh.exposure),
                        onValueChange = { onEnhancementChange(enh.copy(exposure = it)) }
                    )
                    StudioSliderCard(
                        label = "Light Balance",
                        icon = Icons.Default.Tune,
                        value = enh.lightBalance,
                        valueRange = -40f..40f,
                        formattedValue = enh.lightBalance.roundToInt().toString(),
                        onValueChange = { onEnhancementChange(enh.copy(lightBalance = it)) }
                    )
                    StudioSliderCard(
                        label = "Brightness (Contrast-Safe)",
                        icon = Icons.Default.Brightness6,
                        value = enh.brightness,
                        valueRange = -40f..40f,
                        formattedValue = enh.brightness.roundToInt().toString(),
                        onValueChange = { onEnhancementChange(enh.copy(brightness = it)) }
                    )
                    StudioSliderCard(
                        label = "Contrast",
                        icon = Icons.Default.Contrast,
                        value = enh.contrast,
                        valueRange = -30f..45f,
                        formattedValue = enh.contrast.roundToInt().toString(),
                        onValueChange = { onEnhancementChange(enh.copy(contrast = it)) }
                    )
                    StudioSliderCard(
                        label = "Sharpness & Clarity",
                        icon = Icons.Default.Deblur,
                        value = enh.sharpness,
                        valueRange = 0f..1f,
                        formattedValue = "${(enh.sharpness * 100).roundToInt()}%",
                        onValueChange = { onEnhancementChange(enh.copy(sharpness = it)) }
                    )
                    StudioLabeledSwitchRow(
                        icon = Icons.Default.ColorLens,
                        title = "Natural Skin Tones",
                        description = "Subtle warmth without modifying facial features",
                        checked = enh.naturalSkinTone,
                        onCheckedChange = { onEnhancementChange(enh.copy(naturalSkinTone = it)) }
                    )
                    StudioLabeledSwitchRow(
                        icon = Icons.Default.WbSunny,
                        title = "Lighting Correction",
                        description = "Balances dark shadows and bright highlights",
                        checked = enh.lightingCorrection,
                        onCheckedChange = { onEnhancementChange(enh.copy(lightingCorrection = it)) }
                    )
                    StudioLabeledSwitchRow(
                        icon = Icons.Default.AutoFixHigh,
                        title = "Color Correction",
                        description = "Gentle neutral white-balance adjustment",
                        checked = enh.colorCorrection,
                        onCheckedChange = { onEnhancementChange(enh.copy(colorCorrection = it)) }
                    )
                    if (!isPassportMode) {
                        StudioLabeledSwitchRow(
                            icon = Icons.Default.Badge,
                            title = "Compress Strictly Below 19 KB",
                            description = "Optional on Photo Editing; always on in Passport Editor",
                            checked = state.enforceStrict19Kb,
                            onCheckedChange = onToggleStrict19Kb
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val canSave = state.finalOutputBytes != null &&
                        (!state.enforceStrict19Kb || state.isUnderLimit) &&
                        !state.isExporting
                    Button(
                        onClick = onSave,
                        enabled = canSave,
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("workbench_download"),
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isPassportMode) "Download Passport" else "Download Photo",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    OutlinedButton(
                        onClick = onShare,
                        enabled = state.finalOutputBytes != null,
                        modifier = Modifier.height(54.dp).testTag("workbench_share"),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Share JPEG", modifier = Modifier.size(18.dp))
                    }
                }

                FilledTonalButton(
                    onClick = onSendToResizer,
                    enabled = (state.previewCroppedBitmap ?: state.finalOutputBitmap) != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("workbench_send_to_resizer"),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Icon(
                        Icons.Default.PhotoSizeSelectLarge,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Send to Photo Resizer (420 × 525 px)",
                        fontWeight = FontWeight.SemiBold
                    )
                }
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize().weight(1f)) {
                if (maxWidth >= 720.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp)
                            .navigationBarsPadding(),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.weight(0.95f).verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            previewPane()
                        }
                        Column(
                            modifier = Modifier.weight(1.05f).verticalScroll(rememberScrollState())
                        ) {
                            controlsPane()
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp)
                            .navigationBarsPadding(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        previewPane()
                        controlsPane()
                    }
                }
            }
        }
    }
}
