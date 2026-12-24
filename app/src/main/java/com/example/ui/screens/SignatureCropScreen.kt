package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.processing.ImageIoUtil
import com.example.processing.NormalizedCropRect
import com.example.ui.components.AmbientStudioHeader
import com.example.ui.components.PickImageWorkspace
import com.example.processing.PdfConverter
import com.example.ui.components.StudioLabeledSwitchRow
import com.example.ui.components.StudioSliderCard
import com.example.ui.theme.LocalStudioTokens
import com.example.viewmodel.SignatureCropState
import kotlin.math.roundToInt

@Composable
fun SignatureCropScreen(
    state: SignatureCropState,
    onPickUri: (android.net.Uri) -> Unit,
    onAutoDetect: () -> Unit,
    onUpdateCropRect: (NormalizedCropRect) -> Unit,
    onToggleCleanPaper: (Boolean) -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onSendToResizer: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val tokens = LocalStudioTokens.current

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onPickUri(uri)
    }
    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onPickUri(uri)
    }
    val launchImagePicker = { imagePicker.launch(arrayOf("image/*")) }
    val launchPdfPicker = { pdfPicker.launch(arrayOf(PdfConverter.MIME_PDF)) }
    val launchCombinedPicker = { imagePicker.launch(PdfConverter.SUPPORTED_PICKER_MIMES) }

    if (state.originalBitmap == null && !state.isProcessing) {
        PickImageWorkspace(
            title = "Signature Crop",
            subtitle = "Auto-detect & remove blank space • Exports genuine JPEG",
            heroIcon = Icons.Default.Crop,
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
                IconButton(onClick = onBack, modifier = Modifier.testTag("sig_crop_back")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Signature Crop",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Step 1 • JPEG Crop only (independent of resizing)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onAutoDetect, modifier = Modifier.testTag("sig_crop_autodetect")) {
                    Icon(
                        imageVector = Icons.Default.CenterFocusStrong,
                        contentDescription = "Auto detect signature",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = launchCombinedPicker, modifier = Modifier.testTag("sig_crop_repick")) {
                    Icon(
                        imageVector = Icons.Default.AddPhotoAlternate,
                        contentDescription = "Pick another signature",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        if (state.isProcessing) {
            Box(
                modifier = Modifier.fillMaxSize().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else {
            val previewPane: @Composable () -> Unit = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val orig = state.originalBitmap
                    if (orig != null) {
                        val img = remember(orig) { orig.asImageBitmap() }
                        val aspect = (orig.width.toFloat() / orig.height.toFloat()).coerceIn(0.6f, 3.2f)
                        val accent = MaterialTheme.colorScheme.primary
                        val crop = state.cropRect

                        Text(
                            text = "Detected Region (${state.detectionSummary})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color.White,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(modifier = Modifier.fillMaxWidth().aspectRatio(aspect)) {
                                Image(
                                    bitmap = img,
                                    contentDescription = "Original signature image with crop overlay",
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val w = size.width
                                    val h = size.height
                                    val l = crop.left * w
                                    val t = crop.top * h
                                    val r = crop.right * w
                                    val b = crop.bottom * h
                                    val dim = Color.Black.copy(alpha = 0.45f)

                                    drawRect(dim, Offset(0f, 0f), Size(w, t))
                                    drawRect(dim, Offset(0f, b), Size(w, h - b))
                                    drawRect(dim, Offset(0f, t), Size(l, b - t))
                                    drawRect(dim, Offset(r, t), Size(w - r, b - t))

                                    drawRect(
                                        color = accent,
                                        topLeft = Offset(l, t),
                                        size = Size(r - l, b - t),
                                        style = Stroke(
                                            width = 2.5.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                                        )
                                    )
                                }
                            }
                        }
                    }

                    val cropped = state.croppedBitmap
                    if (cropped != null) {
                        val cropImg = remember(cropped) { cropped.asImageBitmap() }
                        val sizeText = state.croppedJpegBytes?.let { ImageIoUtil.formatKb(it.size) } ?: ""
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = tokens.cardSurface
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Cropped JPEG Preview",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${cropped.width} × ${cropped.height} px • $sizeText",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(110.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color.White)
                                        .padding(10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Image(
                                        bitmap = cropImg,
                                        contentDescription = "Cropped JPEG signature preview",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val controlsPane: @Composable () -> Unit = {
                val rect = state.cropRect
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    StudioLabeledSwitchRow(
                        icon = Icons.Default.AutoAwesome,
                        title = "Clean Paper Background",
                        description = "Flattens background to solid white & sharpens ink for JPEG",
                        checked = state.cleanPaper,
                        onCheckedChange = onToggleCleanPaper
                    )
                    StudioSliderCard(
                        label = "Left Edge",
                        value = rect.left,
                        valueRange = 0f..0.85f,
                        formattedValue = "${(rect.left * 100).roundToInt()}%",
                        onValueChange = { onUpdateCropRect(rect.copy(left = it)) }
                    )
                    StudioSliderCard(
                        label = "Right Edge",
                        value = rect.right,
                        valueRange = 0.15f..1f,
                        formattedValue = "${(rect.right * 100).roundToInt()}%",
                        onValueChange = { onUpdateCropRect(rect.copy(right = it)) }
                    )
                    StudioSliderCard(
                        label = "Top Edge",
                        value = rect.top,
                        valueRange = 0f..0.85f,
                        formattedValue = "${(rect.top * 100).roundToInt()}%",
                        onValueChange = { onUpdateCropRect(rect.copy(top = it)) }
                    )
                    StudioSliderCard(
                        label = "Bottom Edge",
                        value = rect.bottom,
                        valueRange = 0.15f..1f,
                        formattedValue = "${(rect.bottom * 100).roundToInt()}%",
                        onValueChange = { onUpdateCropRect(rect.copy(bottom = it)) }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = onSave,
                            enabled = state.croppedJpegBytes != null,
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("sig_crop_download"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Download JPG", fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = onShare,
                            enabled = state.exportFile != null,
                            modifier = Modifier.weight(1f).height(52.dp).testTag("sig_crop_share"),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Share")
                        }
                    }
                    FilledTonalButton(
                        onClick = onSendToResizer,
                        enabled = state.croppedBitmap != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("sig_crop_send_to_resizer"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Default.Draw, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Send to Signature Resizer (512 × 128 px)")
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
                        horizontalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1.1f).verticalScroll(rememberScrollState())
                        ) { previewPane() }
                        Column(
                            modifier = Modifier.weight(0.9f).verticalScroll(rememberScrollState())
                        ) { controlsPane() }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp)
                            .navigationBarsPadding(),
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
