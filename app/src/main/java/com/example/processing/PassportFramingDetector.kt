package com.example.processing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Normalized crop rectangle in [0f..1f] relative to the source bitmap.
 */
data class NormalizedCropRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0.01f)
    val height: Float get() = (bottom - top).coerceAtLeast(0.01f)
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f

    fun toPixelRect(imgW: Int, imgH: Int): Rect {
        val l = (left * imgW).roundToInt().coerceIn(0, imgW - 1)
        val t = (top * imgH).roundToInt().coerceIn(0, imgH - 1)
        val r = (right * imgW).roundToInt().coerceIn(l + 1, imgW)
        val b = (bottom * imgH).roundToInt().coerceIn(t + 1, imgH)
        return Rect(l, t, r, b)
    }
}

data class PassportFramingResult(
    val cropRect: NormalizedCropRect,
    val faceDetected: Boolean,
    val shouldersDetected: Boolean,
    val headTiltDegrees: Float,
    val summary: String
)

object PassportFramingDetector {
    const val PASSPORT_ASPECT = 420f / 525f // 0.8f (4:5)

    private val faceDetector by lazy {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
            .build()
        FaceDetection.getClient(options)
    }

    /**
     * Detects the face via ML Kit Face Detection and combines it with the person segmentation mask
     * to locate both shoulders and upper chest, producing a biometric 4:5 passport crop rect with:
     *  - Head horizontally centered on vertical center grid line
     *  - Small, consistent headroom gap above the head (~10-12% of crop height)
     *  - Both shoulders and upper chest included
     */
    suspend fun detectPassportCrop(
        source: Bitmap,
        foregroundMask: FloatArray? = null,
        maskWidth: Int = 0,
        maskHeight: Int = 0
    ): PassportFramingResult = withContext(Dispatchers.Default) {
        val imgW = source.width.toFloat()
        val imgH = source.height.toFloat()

        val faces = runCatching {
            val input = InputImage.fromBitmap(source, 0)
            faceDetector.process(input).await()
        }.getOrDefault(emptyList())

        val primaryFace = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }

        if (primaryFace != null) {
            val box = primaryFace.boundingBox
            val faceCenterX = box.exactCenterX()
            val faceTop = box.top.toFloat().coerceAtLeast(0f)
            val faceBottom = box.bottom.toFloat().coerceAtMost(imgH)
            val faceH = (faceBottom - faceTop).coerceAtLeast(imgH * 0.1f)
            val faceW = box.width().toFloat().coerceAtLeast(imgW * 0.08f)

            // Estimate top of hair / crown
            var headTopY = (faceTop - faceH * 0.36f).coerceAtLeast(0f)
            var shoulderLeftX = (faceCenterX - faceW * 1.48f).coerceAtLeast(0f)
            var shoulderRightX = (faceCenterX + faceW * 1.48f).coerceAtMost(imgW)
            var shouldersDetected = false

            // Refine head top and shoulders using real segmentation mask if provided
            if (foregroundMask != null && maskWidth > 0 && maskHeight > 0) {
                val maskHeadTop = findMaskTopNearX(
                    foregroundMask, maskWidth, maskHeight,
                    centerNormX = faceCenterX / imgW,
                    maxNormY = (faceBottom / imgH).coerceIn(0.1f, 0.9f)
                )
                if (maskHeadTop != null) {
                    val maskHeadTopPx = maskHeadTop * imgH
                    // Blend conservatively so a stray raised hand/background speck won't skew headroom
                    if (maskHeadTopPx < faceTop && maskHeadTopPx > faceTop - faceH * 0.72f) {
                        headTopY = maskHeadTopPx
                    }
                }

                val shoulderScanY = ((faceBottom + faceH * 0.65f) / imgH).coerceIn(0.2f, 0.95f)
                val shoulderScanY2 = ((faceBottom + faceH * 0.95f) / imgH).coerceIn(0.2f, 0.98f)
                val span1 = findHorizontalMaskSpan(foregroundMask, maskWidth, maskHeight, shoulderScanY)
                val span2 = findHorizontalMaskSpan(foregroundMask, maskWidth, maskHeight, shoulderScanY2)
                val bestSpan = listOfNotNull(span1, span2).maxByOrNull { it.second - it.first }
                if (bestSpan != null && (bestSpan.second - bestSpan.first) * imgW > faceW * 1.25f) {
                    // Add slight symmetric breathing room beyond shoulders
                    val halfSpanPx = max(
                        abs(faceCenterX - bestSpan.first * imgW),
                        abs(bestSpan.second * imgW - faceCenterX)
                    ) * 1.07f
                    shoulderLeftX = (faceCenterX - halfSpanPx).coerceAtLeast(0f)
                    shoulderRightX = (faceCenterX + halfSpanPx).coerceAtMost(imgW)
                    shouldersDetected = true
                }
            }

            val headHeightEstimate = (faceBottom - headTopY).coerceAtLeast(faceH * 1.2f)

            // Passport rule: head occupies ~56-62% of crop height, headroom ~10-12%, shoulders + chest below
            var desiredCropH = headHeightEstimate / 0.56f
            var desiredCropW = desiredCropH * PASSPORT_ASPECT

            // Ensure both shoulders fit inside the crop width
            val shoulderSpanW = (shoulderRightX - shoulderLeftX)
            if (desiredCropW < shoulderSpanW) {
                desiredCropW = shoulderSpanW
                desiredCropH = desiredCropW / PASSPORT_ASPECT
            }

            // Clamp crop dimensions to fit inside source image preserving exact 4:5 aspect ratio
            if (desiredCropW > imgW) {
                desiredCropW = imgW
                desiredCropH = desiredCropW / PASSPORT_ASPECT
            }
            if (desiredCropH > imgH) {
                desiredCropH = imgH
                desiredCropW = desiredCropH * PASSPORT_ASPECT
            }

            // Small, consistent headroom gap above head (~10.5% of crop height)
            val headroomPx = desiredCropH * 0.105f
            val cropTop = (headTopY - headroomPx).coerceIn(0f, (imgH - desiredCropH).coerceAtLeast(0f))
            val cropLeft = (faceCenterX - desiredCropW / 2f).coerceIn(0f, (imgW - desiredCropW).coerceAtLeast(0f))

            val rect = NormalizedCropRect(
                left = cropLeft / imgW,
                top = cropTop / imgH,
                right = (cropLeft + desiredCropW) / imgW,
                bottom = (cropTop + desiredCropH) / imgH
            )
            val tilt = primaryFace.headEulerAngleZ
            val statusMsg = buildString {
                append("Face detected & centered")
                if (shouldersDetected) append(" • Both shoulders framed")
                if (abs(tilt) > 4f) append(" • Slight tilt (${tilt.roundToInt()}°)")
            }
            return@withContext PassportFramingResult(
                cropRect = rect,
                faceDetected = true,
                shouldersDetected = shouldersDetected,
                headTiltDegrees = tilt,
                summary = statusMsg
            )
        }

        // Fallback if no face detected: use person segmentation mask bounds if present
        if (foregroundMask != null && maskWidth > 0 && maskHeight > 0) {
            val maskBounds = findOverallMaskBounds(foregroundMask, maskWidth, maskHeight)
            if (maskBounds != null) {
                val centerX = (maskBounds.left + maskBounds.right) / 2f * imgW
                val topY = maskBounds.top * imgH
                val personW = (maskBounds.right - maskBounds.left) * imgW
                var cropW = max(personW * 1.08f, imgW * 0.55f)
                var cropH = cropW / PASSPORT_ASPECT
                if (cropH > imgH) {
                    cropH = imgH
                    cropW = cropH * PASSPORT_ASPECT
                }
                if (cropW > imgW) {
                    cropW = imgW
                    cropH = cropW / PASSPORT_ASPECT
                }
                val left = (centerX - cropW / 2f).coerceIn(0f, (imgW - cropW).coerceAtLeast(0f))
                val top = (topY - cropH * 0.08f).coerceIn(0f, (imgH - cropH).coerceAtLeast(0f))
                return@withContext PassportFramingResult(
                    cropRect = NormalizedCropRect(left / imgW, top / imgH, (left + cropW) / imgW, (top + cropH) / imgH),
                    faceDetected = false,
                    shouldersDetected = true,
                    headTiltDegrees = 0f,
                    summary = "Person mask detected (no face landmark) — verify alignment manually"
                )
            }
        }

        // Final safe centered 4:5 crop
        return@withContext PassportFramingResult(
            cropRect = defaultCenteredPassportCrop(source.width, source.height),
            faceDetected = false,
            shouldersDetected = false,
            headTiltDegrees = 0f,
            summary = "Auto face detection found no clear face — use manual crop & zoom"
        )
    }

    fun defaultCenteredPassportCrop(imgW: Int, imgH: Int): NormalizedCropRect {
        val w = imgW.toFloat()
        val h = imgH.toFloat()
        val srcAspect = w / h
        return if (srcAspect > PASSPORT_ASPECT) {
            val cropW = h * PASSPORT_ASPECT
            val left = (w - cropW) / 2f
            NormalizedCropRect(left / w, 0f, (left + cropW) / w, 1f)
        } else {
            val cropH = w / PASSPORT_ASPECT
            val top = (h - cropH) * 0.25f
            NormalizedCropRect(0f, top / h, 1f, (top + cropH) / h)
        }
    }

    /**
     * Applies manual pan/zoom offset on top of a base [NormalizedCropRect] while strictly
     * maintaining the 4:5 passport aspect ratio inside image bounds.
     */
    fun applyManualAdjustment(
        base: NormalizedCropRect,
        imgW: Int,
        imgH: Int,
        zoom: Float,
        offsetXNorm: Float,
        offsetYNorm: Float
    ): NormalizedCropRect {
        val safeZoom = zoom.coerceIn(0.65f, 2.5f)
        val newW = (base.width / safeZoom).coerceIn(0.18f, 1f)
        val targetAspectInNorm = PASSPORT_ASPECT * (imgH.toFloat() / imgW.toFloat())
        var newH = newW / targetAspectInNorm
        var adjW = newW
        if (newH > 1f) {
            newH = 1f
            adjW = newH * targetAspectInNorm
        }
        val cx = (base.centerX + offsetXNorm).coerceIn(adjW / 2f, 1f - adjW / 2f)
        val cy = (base.centerY + offsetYNorm).coerceIn(newH / 2f, 1f - newH / 2f)
        return NormalizedCropRect(
            left = cx - adjW / 2f,
            top = cy - newH / 2f,
            right = cx + adjW / 2f,
            bottom = cy + newH / 2f
        )
    }

    fun renderCroppedPassport(
        source: Bitmap,
        cropRect: NormalizedCropRect,
        backgroundFill: Int = BackgroundRemover.STANDARD_ROYAL_BLUE,
        targetW: Int = ExactSizeCompressor.PHOTO_WIDTH,
        targetH: Int = ExactSizeCompressor.PHOTO_HEIGHT
    ): Bitmap {
        val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(backgroundFill)
        val srcRect = cropRect.toPixelRect(source.width, source.height)
        val dstRect = Rect(0, 0, targetW, targetH)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, srcRect, dstRect, paint)
        return out
    }

    private fun findMaskTopNearX(
        mask: FloatArray,
        w: Int,
        h: Int,
        centerNormX: Float,
        maxNormY: Float
    ): Float? {
        val cx = (centerNormX * w).roundToInt().coerceIn(0, w - 1)
        val band = (w * 0.14f).roundToInt().coerceAtLeast(2)
        val x0 = (cx - band).coerceAtLeast(0)
        val x1 = (cx + band).coerceAtMost(w - 1)
        val maxY = (maxNormY * h).roundToInt().coerceIn(0, h - 1)

        for (y in 0..maxY) {
            var hits = 0
            val row = y * w
            for (x in x0..x1) {
                if (mask[row + x] > 0.55f) hits++
            }
            if (hits >= min(4, (x1 - x0 + 1) / 3)) {
                return y.toFloat() / h.toFloat()
            }
        }
        return null
    }

    private fun findHorizontalMaskSpan(
        mask: FloatArray,
        w: Int,
        h: Int,
        normY: Float
    ): Pair<Float, Float>? {
        val y = (normY * h).roundToInt().coerceIn(0, h - 1)
        val row = y * w
        var left = -1
        var right = -1
        for (x in 0 until w) {
            if (mask[row + x] > 0.55f) {
                if (left == -1) left = x
                right = x
            }
        }
        if (left == -1 || right - left < w * 0.08f) return null
        return Pair(left.toFloat() / w.toFloat(), right.toFloat() / w.toFloat())
    }

    private fun findOverallMaskBounds(mask: FloatArray, w: Int, h: Int): NormalizedCropRect? {
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                if (mask[row + x] > 0.55f) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX <= minX || maxY <= minY) return null
        return NormalizedCropRect(
            minX.toFloat() / w, minY.toFloat() / h,
            maxX.toFloat() / w, maxY.toFloat() / h
        )
    }
}
