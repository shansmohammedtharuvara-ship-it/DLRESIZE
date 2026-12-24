package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.processing.ImageUtilityEngine
import com.example.processing.NormalizedCropRect
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

private enum class CropDragHandle {
    NONE,
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    LEFT,
    RIGHT,
    TOP,
    BOTTOM,
    MOVE
}

/**
 * Interactive native-gallery-style Free Crop overlay.
 *
 * Computes the exact rendered bitmap rectangle inside the container so crop edges never
 * drift away from the actual pixels, supports thumb-friendly corner/edge/pan touch dragging,
 * renders bold white L-shaped corner handles + 3x3 rule-of-thirds grid + dark outer scrim,
 * and shows a live floating aspect-ratio pill (e.g. 5:7, 9:16, 4:5, 1:1) centered above the box.
 */
@Composable
fun FreeCropCanvas(
    bitmap: Bitmap,
    cropRect: NormalizedCropRect,
    lockedAspectRatio: Float?,
    onCropRectLiveChange: (NormalizedCropRect) -> Unit,
    onCropRectCommit: (NormalizedCropRect) -> Unit,
    modifier: Modifier = Modifier
) {
    val imgBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    val density = LocalDensity.current
    val cornerHitPx = with(density) { 34.dp.toPx() }
    val edgeHitPx = with(density) { 26.dp.toPx() }
    val handleLenPx = with(density) { 22.dp.toPx() }
    val handleStrokePx = with(density) { 3.5.dp.toPx() }
    val edgeBarLenPx = with(density) { 22.dp.toPx() }
    val borderStrokePx = with(density) { 1.4.dp.toPx() }
    val gridStrokePx = with(density) { 0.8.dp.toPx() }
    val padPx = with(density) { 14.dp.toPx() }

    val latestCrop by rememberUpdatedState(cropRect)
    val latestLocked by rememberUpdatedState(lockedAspectRatio)
    val latestLive by rememberUpdatedState(onCropRectLiveChange)
    val latestCommit by rememberUpdatedState(onCropRectCommit)
    var activeHandle by remember { mutableStateOf(CropDragHandle.NONE) }

    val accentColor = MaterialTheme.colorScheme.primary

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black)
            .testTag("free_crop_canvas")
    ) {
        val boxW = with(density) { maxWidth.toPx() }
        val boxH = with(density) { maxHeight.toPx() }

        val availW = (boxW - padPx * 2f).coerceAtLeast(1f)
        val availH = (boxH - padPx * 2f).coerceAtLeast(1f)
        val scale = min(availW / bitmap.width.coerceAtLeast(1), availH / bitmap.height.coerceAtLeast(1))
        val drawW = bitmap.width * scale
        val drawH = bitmap.height * scale
        val imgLeft = (boxW - drawW) / 2f
        val imgTop = (boxH - drawH) / 2f
        val imgBounds = Rect(imgLeft, imgTop, imgLeft + drawW, imgTop + drawH)

        val l = imgBounds.left + imgBounds.width * cropRect.left
        val t = imgBounds.top + imgBounds.height * cropRect.top
        val r = imgBounds.left + imgBounds.width * cropRect.right
        val b = imgBounds.top + imgBounds.height * cropRect.bottom

        val cropPixelW = ((cropRect.right - cropRect.left) * bitmap.width).roundToInt().coerceAtLeast(1)
        val cropPixelH = ((cropRect.bottom - cropRect.top) * bitmap.height).roundToInt().coerceAtLeast(1)
        val ratioLabel = remember(cropPixelW, cropPixelH, lockedAspectRatio) {
            val snapped = ImageUtilityEngine.formatCropRatioLabel(cropPixelW, cropPixelH)
            if (lockedAspectRatio != null) snapped else snapped
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(bitmap.width, bitmap.height, boxW, boxH) {
                    var workingRect = latestCrop
                    detectDragGestures(
                        onDragStart = { start ->
                            workingRect = latestCrop
                            val cl = imgBounds.left + imgBounds.width * workingRect.left
                            val ct = imgBounds.top + imgBounds.height * workingRect.top
                            val cr = imgBounds.left + imgBounds.width * workingRect.right
                            val cb = imgBounds.top + imgBounds.height * workingRect.bottom

                            val nearTL = hypot(start.x - cl, start.y - ct) <= cornerHitPx
                            val nearTR = hypot(start.x - cr, start.y - ct) <= cornerHitPx
                            val nearBL = hypot(start.x - cl, start.y - cb) <= cornerHitPx
                            val nearBR = hypot(start.x - cr, start.y - cb) <= cornerHitPx

                            val inY = start.y in (ct - edgeHitPx)..(cb + edgeHitPx)
                            val inX = start.x in (cl - edgeHitPx)..(cr + edgeHitPx)

                            activeHandle = when {
                                nearTL -> CropDragHandle.TOP_LEFT
                                nearTR -> CropDragHandle.TOP_RIGHT
                                nearBL -> CropDragHandle.BOTTOM_LEFT
                                nearBR -> CropDragHandle.BOTTOM_RIGHT
                                inY && abs(start.x - cl) <= edgeHitPx -> CropDragHandle.LEFT
                                inY && abs(start.x - cr) <= edgeHitPx -> CropDragHandle.RIGHT
                                inX && abs(start.y - ct) <= edgeHitPx -> CropDragHandle.TOP
                                inX && abs(start.y - cb) <= edgeHitPx -> CropDragHandle.BOTTOM
                                start.x in cl..cr && start.y in ct..cb -> CropDragHandle.MOVE
                                else -> CropDragHandle.NONE
                            }
                        },
                        onDragEnd = {
                            if (activeHandle != CropDragHandle.NONE) {
                                latestCommit(workingRect)
                            }
                            activeHandle = CropDragHandle.NONE
                        },
                        onDragCancel = {
                            if (activeHandle != CropDragHandle.NONE) {
                                latestCommit(workingRect)
                            }
                            activeHandle = CropDragHandle.NONE
                        },
                        onDrag = { change, dragAmount ->
                            if (activeHandle == CropDragHandle.NONE) return@detectDragGestures
                            change.consume()

                            val dxNorm = dragAmount.x / imgBounds.width.coerceAtLeast(1f)
                            val dyNorm = dragAmount.y / imgBounds.height.coerceAtLeast(1f)
                            val minSize = 0.10f
                            val locked = latestLocked

                            var nl = workingRect.left
                            var nt = workingRect.top
                            var nr = workingRect.right
                            var nb = workingRect.bottom

                            when (activeHandle) {
                                CropDragHandle.MOVE -> {
                                    val w = nr - nl
                                    val h = nb - nt
                                    nl = (nl + dxNorm).coerceIn(0f, 1f - w)
                                    nt = (nt + dyNorm).coerceIn(0f, 1f - h)
                                    nr = nl + w
                                    nb = nt + h
                                }
                                CropDragHandle.LEFT -> {
                                    nl = (nl + dxNorm).coerceIn(0f, nr - minSize)
                                }
                                CropDragHandle.RIGHT -> {
                                    nr = (nr + dxNorm).coerceIn(nl + minSize, 1f)
                                }
                                CropDragHandle.TOP -> {
                                    nt = (nt + dyNorm).coerceIn(0f, nb - minSize)
                                }
                                CropDragHandle.BOTTOM -> {
                                    nb = (nb + dyNorm).coerceIn(nt + minSize, 1f)
                                }
                                CropDragHandle.TOP_LEFT -> {
                                    nl = (nl + dxNorm).coerceIn(0f, nr - minSize)
                                    nt = (nt + dyNorm).coerceIn(0f, nb - minSize)
                                }
                                CropDragHandle.TOP_RIGHT -> {
                                    nr = (nr + dxNorm).coerceIn(nl + minSize, 1f)
                                    nt = (nt + dyNorm).coerceIn(0f, nb - minSize)
                                }
                                CropDragHandle.BOTTOM_LEFT -> {
                                    nl = (nl + dxNorm).coerceIn(0f, nr - minSize)
                                    nb = (nb + dyNorm).coerceIn(nt + minSize, 1f)
                                }
                                CropDragHandle.BOTTOM_RIGHT -> {
                                    nr = (nr + dxNorm).coerceIn(nl + minSize, 1f)
                                    nb = (nb + dyNorm).coerceIn(nt + minSize, 1f)
                                }
                                CropDragHandle.NONE -> Unit
                            }

                            // Keep aspect locked smoothly when user selects a preset (e.g. 5:7, 9:16, 1:1)
                            if (locked != null && activeHandle != CropDragHandle.MOVE) {
                                val imgRatio = imgBounds.width / imgBounds.height.coerceAtLeast(1f)
                                val normRatio = locked / imgRatio // (nr - nl) / (nb - nt) must equal normRatio
                                val targetWFromH = ((nb - nt) * normRatio).coerceIn(minSize, 1f)
                                val targetHFromW = ((nr - nl) / normRatio).coerceIn(minSize, 1f)

                                when (activeHandle) {
                                    CropDragHandle.LEFT, CropDragHandle.TOP_LEFT -> {
                                        val h = targetHFromW
                                        if (nb - h >= 0f) {
                                            nt = nb - h
                                        } else {
                                            nt = 0f
                                            nl = (nr - nb * normRatio).coerceIn(0f, nr - minSize)
                                        }
                                    }
                                    CropDragHandle.RIGHT, CropDragHandle.TOP_RIGHT -> {
                                        val h = targetHFromW
                                        if (nb - h >= 0f) {
                                            nt = nb - h
                                        } else {
                                            nt = 0f
                                            nr = (nl + nb * normRatio).coerceIn(nl + minSize, 1f)
                                        }
                                    }
                                    CropDragHandle.BOTTOM_LEFT -> {
                                        val h = targetHFromW
                                        if (nt + h <= 1f) {
                                            nb = nt + h
                                        } else {
                                            nb = 1f
                                            nl = (nr - (1f - nt) * normRatio).coerceIn(0f, nr - minSize)
                                        }
                                    }
                                    CropDragHandle.BOTTOM_RIGHT -> {
                                        val h = targetHFromW
                                        if (nt + h <= 1f) {
                                            nb = nt + h
                                        } else {
                                            nb = 1f
                                            nr = (nl + (1f - nt) * normRatio).coerceIn(nl + minSize, 1f)
                                        }
                                    }
                                    CropDragHandle.TOP -> {
                                        val w = targetWFromH
                                        val cx = (nl + nr) / 2f
                                        nl = (cx - w / 2f).coerceIn(0f, 1f - w)
                                        nr = nl + w
                                    }
                                    CropDragHandle.BOTTOM -> {
                                        val w = targetWFromH
                                        val cx = (nl + nr) / 2f
                                        nl = (cx - w / 2f).coerceIn(0f, 1f - w)
                                        nr = nl + w
                                    }
                                    else -> Unit
                                }
                            }

                            workingRect = NormalizedCropRect(
                                left = nl.coerceIn(0f, 0.90f),
                                top = nt.coerceIn(0f, 0.90f),
                                right = nr.coerceIn((nl + minSize).coerceAtMost(1f), 1f),
                                bottom = nb.coerceIn((nt + minSize).coerceAtMost(1f), 1f)
                            )
                            latestLive(workingRect)
                        }
                    )
                }
        ) {
            Image(
                bitmap = imgBitmap,
                contentDescription = "Free crop image",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp)
            )

            Canvas(modifier = Modifier.fillMaxSize()) {
                val scrimColor = Color.Black.copy(alpha = 0.62f)
                // Dark scrim outside the active crop rectangle (aligned exactly to bitmap bounds)
                drawRect(scrimColor, Offset(0f, 0f), Size(size.width, t))
                drawRect(scrimColor, Offset(0f, b), Size(size.width, (size.height - b).coerceAtLeast(0f)))
                drawRect(scrimColor, Offset(0f, t), Size(l, (b - t).coerceAtLeast(0f)))
                drawRect(scrimColor, Offset(r, t), Size((size.width - r).coerceAtLeast(0f), (b - t).coerceAtLeast(0f)))

                val cropW = (r - l).coerceAtLeast(1f)
                val cropH = (b - t).coerceAtLeast(1f)

                // Rule-of-thirds 3x3 grid inside the crop frame (matching the video)
                val gridColor = Color.White.copy(alpha = if (activeHandle != CropDragHandle.NONE) 0.72f else 0.45f)
                for (i in 1..2) {
                    val gx = l + cropW * (i / 3f)
                    val gy = t + cropH * (i / 3f)
                    drawLine(gridColor, Offset(gx, t), Offset(gx, b), strokeWidth = gridStrokePx)
                    drawLine(gridColor, Offset(l, gy), Offset(r, gy), strokeWidth = gridStrokePx)
                }

                // Crisp white outer border
                drawRect(
                    color = if (activeHandle != CropDragHandle.NONE) accentColor else Color.White.copy(alpha = 0.92f),
                    topLeft = Offset(l, t),
                    size = Size(cropW, cropH),
                    style = Stroke(width = borderStrokePx)
                )

                // Bold white L-shaped corner handles (exact native gallery look from the video)
                val cColor = if (activeHandle != CropDragHandle.NONE) accentColor else Color.White
                val effLen = min(handleLenPx, min(cropW, cropH) * 0.35f)
                // Top-left
                drawLine(cColor, Offset(l, t), Offset(l + effLen, t), handleStrokePx, StrokeCap.Square)
                drawLine(cColor, Offset(l, t), Offset(l, t + effLen), handleStrokePx, StrokeCap.Square)
                // Top-right
                drawLine(cColor, Offset(r, t), Offset(r - effLen, t), handleStrokePx, StrokeCap.Square)
                drawLine(cColor, Offset(r, t), Offset(r, t + effLen), handleStrokePx, StrokeCap.Square)
                // Bottom-left
                drawLine(cColor, Offset(l, b), Offset(l + effLen, b), handleStrokePx, StrokeCap.Square)
                drawLine(cColor, Offset(l, b), Offset(l, b - effLen), handleStrokePx, StrokeCap.Square)
                // Bottom-right
                drawLine(cColor, Offset(r, b), Offset(r - effLen, b), handleStrokePx, StrokeCap.Square)
                drawLine(cColor, Offset(r, b), Offset(r, b - effLen), handleStrokePx, StrokeCap.Square)

                // Subtle centered edge grab bars for obvious single-edge free cropping
                val barW = min(edgeBarLenPx, cropW * 0.3f)
                val barH = min(edgeBarLenPx, cropH * 0.3f)
                val cx = (l + r) / 2f
                val cy = (t + b) / 2f
                drawLine(cColor, Offset(cx - barW / 2f, t), Offset(cx + barW / 2f, t), handleStrokePx * 0.85f, StrokeCap.Round)
                drawLine(cColor, Offset(cx - barW / 2f, b), Offset(cx + barW / 2f, b), handleStrokePx * 0.85f, StrokeCap.Round)
                drawLine(cColor, Offset(l, cy - barH / 2f), Offset(l, cy + barH / 2f), handleStrokePx * 0.85f, StrokeCap.Round)
                drawLine(cColor, Offset(r, cy - barH / 2f), Offset(r, cy + barH / 2f), handleStrokePx * 0.85f, StrokeCap.Round)
            }

            // Live aspect-ratio badge centered along the top edge (like "5:7" / "9:16" in the video)
            val badgeX = ((l + r) / 2f - with(density) { 36.dp.toPx() }).roundToInt()
                .coerceIn(8, (boxW - with(density) { 78.dp.toPx() }).roundToInt().coerceAtLeast(8))
            val badgeY = (t - with(density) { 28.dp.toPx() })
                .let { if (it < 4f) t + with(density) { 8.dp.toPx() } else it }
                .roundToInt()

            Surface(
                modifier = Modifier.offset { IntOffset(badgeX, badgeY) },
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.78f)
            ) {
                Text(
                    text = ratioLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (activeHandle != CropDragHandle.NONE) accentColor else Color.White,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }
    }
}
