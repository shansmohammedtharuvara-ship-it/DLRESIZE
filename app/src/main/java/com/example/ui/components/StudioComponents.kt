package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.IconShapeStyle
import com.example.ui.theme.LocalStudioTokens
import com.example.ui.theme.SparkleGold
import com.example.ui.theme.VerifiedGreen
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Custom smooth scalloped / flower-cookie shape matching the expressive swatches and
 * hero picker container across the reference screenshots.
 */
class ScallopedShape(
    private val lobes: Int = 12,
    private val amplitude: Float = 0.085f
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val path = Path()
        val cx = size.width / 2f
        val cy = size.height / 2f
        val baseRadius = min(cx, cy) * (1f - amplitude)
        val wave = min(cx, cy) * amplitude
        val steps = lobes * 12
        for (i in 0..steps) {
            val theta = (2.0 * PI * i) / steps
            val r = baseRadius + wave * cos(lobes * theta).toFloat()
            val x = cx + r * cos(theta).toFloat()
            val y = cy + r * sin(theta).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}

val HeroCookieShape: Shape = ScallopedShape(lobes = 4, amplitude = 0.08f)
val GearSwatchShape: Shape = ScallopedShape(lobes = 14, amplitude = 0.075f)

fun resolveIconShape(style: IconShapeStyle): Shape = when (style) {
    IconShapeStyle.SQUIRCLE -> RoundedCornerShape(14.dp)
    IconShapeStyle.COOKIE -> HeroCookieShape
    IconShapeStyle.CIRCLE -> CircleShape
    IconShapeStyle.ROUNDED_RECT -> RoundedCornerShape(8.dp)
}

@Composable
fun StudioIconBadge(
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    iconTint: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    shapeOverride: Shape? = null
) {
    val tokens = LocalStudioTokens.current
    val shape = shapeOverride ?: resolveIconShape(tokens.iconShape)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun AmbientStudioHeader(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val tokens = LocalStudioTokens.current
    val dotA = MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f)
    val dotB = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
    val dotC = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.18f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(tokens.headerSurface)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            drawCircle(dotA, radius = 4.dp.toPx(), center = Offset(w * 0.14f, h * 0.38f))
            drawCircle(dotB, radius = 3.dp.toPx(), center = Offset(w * 0.32f, h * 0.22f))
            drawCircle(dotA, radius = 6.dp.toPx(), center = Offset(w * 0.54f, h * 0.72f))
            drawCircle(dotC, radius = 3.5.dp.toPx(), center = Offset(w * 0.78f, h * 0.28f))
            drawCircle(dotB, radius = 5.dp.toPx(), center = Offset(w * 0.88f, h * 0.65f))
            drawCircle(dotA, radius = 2.5.dp.toPx(), center = Offset(w * 0.08f, h * 0.78f))
        }
        content()
    }
}

@Composable
fun StudioToolCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    iconContainerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    iconTint: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    testTag: String = ""
) {
    val tokens = LocalStudioTokens.current
    val padV = if (tokens.compactLayout) 12.dp else 16.dp

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        color = tokens.cardSurface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = padV),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StudioIconBadge(
                icon = icon,
                contentDescription = null,
                containerColor = iconContainerColor,
                iconTint = iconTint,
                size = if (tokens.compactLayout) 40.dp else 46.dp,
                iconSize = if (tokens.compactLayout) 20.dp else 23.dp
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (badgeText != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1
                            )
                        }
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Spacious dark workspace empty state faithfully inspired by Reference 4 ("Resize and Convert").
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickImageWorkspace(
    title: String,
    subtitle: String? = null,
    heroIcon: ImageVector,
    onBack: () -> Unit,
    onPickImage: () -> Unit,
    modifier: Modifier = Modifier,
    onPickPdf: (() -> Unit)? = null,
    primaryButtonLabel: String = "Pick Image",
    cardPromptText: String = "Pick image to start",
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null
) {
    val tokens = LocalStudioTokens.current
    var showSourceSheet by remember { mutableStateOf(false) }
    val onTriggerPick: () -> Unit = {
        if (onPickPdf != null) {
            showSourceSheet = true
        } else {
            onPickImage()
        }
    }
    val confettiColors = listOf(
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.tertiary,
        Color(0xFFB69DF8),
        Color(0xFF4CC9F0),
        Color(0xFFE5C199)
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        AmbientStudioHeader {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("workspace_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = SparkleGold,
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .size(24.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 6.dp)
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f)
        ) {
            // Subtle bottom confetti accents behind CTA (inspired by Reference 4)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .align(Alignment.BottomCenter)
            ) {
                val positions = listOf(
                    Triple(0.08f, 0.75f, 0), Triple(0.14f, 0.88f, 1), Triple(0.22f, 0.56f, 2),
                    Triple(0.27f, 0.82f, 3), Triple(0.35f, 0.68f, 4), Triple(0.41f, 0.90f, 5),
                    Triple(0.62f, 0.76f, 0), Triple(0.69f, 0.52f, 1), Triple(0.75f, 0.84f, 2),
                    Triple(0.84f, 0.62f, 3), Triple(0.91f, 0.80f, 4), Triple(0.19f, 0.36f, 5),
                    Triple(0.79f, 0.30f, 0), Triple(0.50f, 0.44f, 4)
                )
                positions.forEachIndexed { idx, (fx, fy, cIdx) ->
                    val cx = size.width * fx
                    val cy = size.height * fy
                    val color = confettiColors[cIdx % confettiColors.size].copy(alpha = 0.55f)
                    if (idx % 3 == 0) {
                        drawCircle(color, radius = 4.dp.toPx(), center = Offset(cx, cy))
                    } else {
                        rotate(degrees = (idx * 37f) % 180f, pivot = Offset(cx, cy)) {
                            drawRect(
                                color = color,
                                topLeft = Offset(cx - 5.dp.toPx(), cy - 2.5.dp.toPx()),
                                size = Size(10.dp.toPx(), 5.dp.toPx())
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(top = 44.dp, start = 24.dp, end = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .size(width = 216.dp, height = 216.dp)
                        .testTag("pick_image_card")
                        .clip(RoundedCornerShape(26.dp))
                        .clickable(onClick = onTriggerPick),
                    shape = RoundedCornerShape(26.dp),
                    color = tokens.cardSurface
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(116.dp)
                                .clip(HeroCookieShape)
                                .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.9f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = heroIcon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.72f),
                                modifier = Modifier.size(52.dp)
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = cardPromptText,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        if (onPickPdf != null) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Includes PDF to JPG",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                if (secondaryActionLabel != null && onSecondaryAction != null) {
                    Surface(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("secondary_pick_action")
                            .clip(RoundedCornerShape(999.dp))
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(999.dp)
                            )
                            .clickable(onClick = onSecondaryAction),
                        shape = RoundedCornerShape(999.dp),
                        color = tokens.cardSurface
                    ) {
                        Text(
                            text = secondaryActionLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                        )
                    }
                }
            }

            // Bottom floating CTA pill ("Pick Image" — opens Image / PDF to JPG chooser when enabled)
            Button(
                onClick = onTriggerPick,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 28.dp)
                    .height(54.dp)
                    .testTag("pick_image_button"),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                ),
                contentPadding = PaddingValues(horizontal = 26.dp, vertical = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AddPhotoAlternate,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = primaryButtonLabel,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }

    if (showSourceSheet && onPickPdf != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSourceSheet = false },
            sheetState = sheetState,
            containerColor = tokens.cardSurface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Choose Source",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Pick an image directly or convert a readable PDF page to JPG first.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(2.dp))
                StudioToolCard(
                    title = "Pick Image",
                    subtitle = "Choose JPG, PNG, or WebP from your device",
                    icon = Icons.Default.AddPhotoAlternate,
                    iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                    onClick = {
                        showSourceSheet = false
                        onPickImage()
                    },
                    testTag = "source_sheet_pick_image"
                )
                StudioToolCard(
                    title = "PDF to JPG",
                    subtitle = "Read PDF clearly & convert to genuine JPEG before editing",
                    icon = Icons.Default.PictureAsPdf,
                    badgeText = "Convert",
                    iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                    onClick = {
                        showSourceSheet = false
                        onPickPdf()
                    },
                    testTag = "source_sheet_pdf_to_jpg"
                )
            }
        }
    }
}

@Composable
fun VerificationBadge(
    widthPx: Int,
    heightPx: Int,
    sizeBytes: Int,
    isUnderLimit: Boolean,
    quality: Int? = null,
    modifier: Modifier = Modifier
) {
    val kbString = String.format(java.util.Locale.US, "%.2f KB", sizeBytes / 1024.0)
    val bgColor = if (isUnderLimit) {
        VerifiedGreen.copy(alpha = 0.16f)
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val contentColor = if (isUnderLimit) VerifiedGreen else MaterialTheme.colorScheme.onErrorContainer

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = bgColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (isUnderLimit) Icons.Default.Check else Icons.Default.ErrorOutline,
                contentDescription = if (isUnderLimit) "Verified under 19 KB" else "Over limit",
                tint = contentColor,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$widthPx × $heightPx px  •  $kbString ($sizeBytes B)",
                    style = MaterialTheme.typography.labelMedium,
                    color = contentColor
                )
                Text(
                    text = buildString {
                        append(if (isUnderLimit) "Verified strictly below 19 KB" else "Exceeds 19 KB limit")
                        if (quality != null) append(" • JPEG Q$quality")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Visible passport alignment grid overlay (vertical center axis, headroom band, eye line,
 * rule-of-thirds guides, and shoulder/chest horizontal framing marker).
 */
@Composable
fun PassportGridOverlay(
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val gridLine = Color.White.copy(alpha = 0.42f)
        val centerAxis = Color(0xFF9EE83B).copy(alpha = 0.78f)
        val guideDash = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)

        // Rule of thirds vertical
        drawLine(gridLine, Offset(w / 3f, 0f), Offset(w / 3f, h), strokeWidth = 1.dp.toPx())
        drawLine(gridLine, Offset(2f * w / 3f, 0f), Offset(2f * w / 3f, h), strokeWidth = 1.dp.toPx())

        // Rule of thirds horizontal
        drawLine(gridLine, Offset(0f, h / 3f), Offset(w, h / 3f), strokeWidth = 1.dp.toPx())
        drawLine(gridLine, Offset(0f, 2f * h / 3f), Offset(w, 2f * h / 3f), strokeWidth = 1.dp.toPx())

        // Vertical center axis for head centering
        drawLine(
            centerAxis,
            Offset(w / 2f, 0f),
            Offset(w / 2f, h),
            strokeWidth = 1.6.dp.toPx(),
            pathEffect = guideDash
        )

        // Headroom target zone (top 10.5% line)
        drawLine(
            Color(0xFFFFCE3B).copy(alpha = 0.72f),
            Offset(0f, h * 0.105f),
            Offset(w, h * 0.105f),
            strokeWidth = 1.2.dp.toPx(),
            pathEffect = guideDash
        )

        // Eye-level biometric band (~38% - 44%)
        drawLine(
            Color.Cyan.copy(alpha = 0.45f),
            Offset(w * 0.15f, h * 0.39f),
            Offset(w * 0.85f, h * 0.39f),
            strokeWidth = 1.dp.toPx(),
            pathEffect = guideDash
        )

        // Subtle oval head silhouette guide
        drawOval(
            color = Color.White.copy(alpha = 0.30f),
            topLeft = Offset(w * 0.27f, h * 0.11f),
            size = Size(w * 0.46f, h * 0.50f),
            style = Stroke(width = 1.2.dp.toPx(), pathEffect = guideDash)
        )

        // Border frame
        drawRect(
            color = Color.White.copy(alpha = 0.55f),
            style = Stroke(width = 1.2.dp.toPx())
        )
    }
}

@Composable
fun StudioLabeledSwitchRow(
    icon: ImageVector,
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    val tokens = LocalStudioTokens.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
            .clip(RoundedCornerShape(20.dp))
            .clickable { onCheckedChange(!checked) },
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
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                size = 40.dp,
                iconSize = 20.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(10.dp))
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    uncheckedTrackColor = tokens.cardSurfaceElevated,
                    uncheckedBorderColor = MaterialTheme.colorScheme.outline
                )
            )
        }
    }
}

@Composable
fun StudioSliderCard(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    formattedValue: String,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    onValueChangeFinished: (() -> Unit)? = null
) {
    val tokens = LocalStudioTokens.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = tokens.cardSurface
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (icon != null) {
                        StudioIconBadge(
                            icon = icon,
                            contentDescription = null,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                            size = 36.dp,
                            iconSize = 18.dp
                        )
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(tokens.cardSurfaceElevated)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = formattedValue,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = valueRange,
                onValueChangeFinished = onValueChangeFinished,
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.onSurface,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = tokens.cardSurfaceElevated
                )
            )
        }
    }
}

@Composable
fun ScallopPaletteSwatch(
    primaryColor: Color,
    secondaryColor: Color,
    tertiaryColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    showEditIcon: Boolean = false
) {
    val ringColor = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(size)
            .clip(GearSwatchShape)
            .background(ringColor)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.72f)) {
            val rect = Rect(0f, 0f, this.size.width, this.size.height)
            drawArc(primaryColor, startAngle = 180f, sweepAngle = 180f, useCenter = true, topLeft = rect.topLeft, size = rect.size)
            drawArc(secondaryColor, startAngle = 90f, sweepAngle = 90f, useCenter = true, topLeft = rect.topLeft, size = rect.size)
            drawArc(tertiaryColor, startAngle = 0f, sweepAngle = 90f, useCenter = true, topLeft = rect.topLeft, size = rect.size)
        }
        if (selected) {
            Box(
                modifier = Modifier
                    .size(size * 0.36f)
                    .clip(CircleShape)
                    .background(primaryColor.copy(alpha = 0.92f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Selected",
                    tint = Color(0xFF152202),
                    modifier = Modifier.size(size * 0.24f)
                )
            }
        } else if (showEditIcon) {
            Box(
                modifier = Modifier
                    .size(size * 0.38f)
                    .clip(CircleShape)
                    .background(primaryColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = "Edit color scheme",
                    tint = Color(0xFF152202),
                    modifier = Modifier.size(size * 0.20f)
                )
            }
        }
    }
}
