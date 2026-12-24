package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.AmbientStudioHeader
import com.example.ui.components.PickImageWorkspace
import com.example.processing.PdfConverter
import com.example.ui.components.StudioLabeledSwitchRow
import com.example.ui.components.VerificationBadge
import com.example.ui.theme.LocalStudioTokens
import com.example.viewmodel.SimpleResizeState

@Composable
fun SignatureResizerScreen(
    state: SimpleResizeState,
    hasLastCrop: Boolean,
    onPickUri: (android.net.Uri) -> Unit,
    onUseLastCrop: () -> Unit,
    onToggleAspectFit: (Boolean) -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onReset: () -> Unit,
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

    if (state.sourceBitmap == null && !state.isProcessing) {
        PickImageWorkspace(
            title = "Signature Resizer",
            subtitle = "Step 2 • Exact 512 × 128 px • Genuine JPEG strictly < 19 KB",
            heroIcon = Icons.Default.Draw,
            onBack = onBack,
            onPickImage = launchImagePicker,
            onPickPdf = launchPdfPicker,
            secondaryActionLabel = if (hasLastCrop) "Use Last Signature Crop" else null,
            onSecondaryAction = if (hasLastCrop) onUseLastCrop else null,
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
                IconButton(onClick = onBack, modifier = Modifier.testTag("sig_resizer_back")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Signature Resizer",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Exact 512 × 128 px • JPEG strictly < 19 KB",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = launchCombinedPicker, modifier = Modifier.testTag("sig_resizer_repick")) {
                    Icon(
                        imageVector = Icons.Default.AddPhotoAlternate,
                        contentDescription = "Pick another signature",
                        tint = MaterialTheme.colorScheme.primary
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
                val preview = state.outputBitmap
                if (preview != null) {
                    val img = remember(preview) { preview.asImageBitmap() }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        color = tokens.cardSurface
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Output Preview (4:1 JPEG)",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(12.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(512f / 128f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    bitmap = img,
                                    contentDescription = "Resized 512 by 128 JPEG signature preview",
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }

            val controlsPane: @Composable () -> Unit = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (state.outputBytes != null) {
                        VerificationBadge(
                            widthPx = state.widthPx,
                            heightPx = state.heightPx,
                            sizeBytes = state.outputBytes.size,
                            isUnderLimit = state.isUnderLimit,
                            quality = state.qualityUsed
                        )
                    }
                    if (state.exportFileName != null) {
                        Text(
                            text = "Exported as ${state.exportFileName} (JPEG)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (state.errorMessage != null) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = state.errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                    StudioLabeledSwitchRow(
                        icon = Icons.Default.AspectRatio,
                        title = "Preserve Signature Proportions",
                        description = "Fits signature centered inside 512×128 without stretching",
                        checked = state.preserveAspectFit,
                        onCheckedChange = onToggleAspectFit
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = onSave,
                            enabled = state.outputBytes != null && state.isUnderLimit,
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("sig_resizer_download"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Download", fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = onShare,
                            enabled = state.exportFile != null && state.isUnderLimit,
                            modifier = Modifier.weight(1f).height(52.dp).testTag("sig_resizer_share"),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Share")
                        }
                    }
                    OutlinedButton(
                        onClick = onReset,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text("Choose Another Signature")
                    }
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize().weight(1f)) {
                if (maxWidth >= 720.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp)
                            .navigationBarsPadding(),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1.1f)) { previewPane() }
                        Column(modifier = Modifier.weight(0.9f).verticalScroll(rememberScrollState())) { controlsPane() }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp)
                            .navigationBarsPadding(),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        previewPane()
                        controlsPane()
                    }
                }
            }
        }
    }
}
