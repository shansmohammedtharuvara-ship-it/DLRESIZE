package com.example.processing

import android.graphics.Bitmap
import android.graphics.Color
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import kotlin.math.roundToInt

data class SegmentationResult(
    val compositedBitmap: Bitmap,
    val foregroundMask: FloatArray,
    val maskWidth: Int,
    val maskHeight: Int,
    val personCoverageRatio: Float
)

object BackgroundRemover {

    // Standard passport royal blue
    val STANDARD_ROYAL_BLUE: Int = Color.parseColor("#0047AB")
    val VIVID_ROYAL_BLUE: Int = Color.parseColor("#1D56C9")
    val LIGHT_BLUE_BG: Int = Color.parseColor("#4A90D9")
    val CLEAN_WHITE_BG: Int = Color.parseColor("#FFFFFF")

    private val segmenter by lazy {
        val options = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .build()
        Segmentation.getClient(options)
    }

    /**
     * Runs on-device ML Kit Selfie Segmentation to detect the person, feathers edges naturally,
     * applies subtle background-color spill decontamination near hair/shoulder borders, and
     * composites onto [backgroundColor] (default Standard Royal Blue #0047AB).
     */
    suspend fun removeAndReplaceBackground(
        source: Bitmap,
        backgroundColor: Int = STANDARD_ROYAL_BLUE,
        edgeFeatherStrength: Float = 0.72f
    ): SegmentationResult = withContext(Dispatchers.Default) {
        val inputImage = InputImage.fromBitmap(source, 0)
        val mask = segmenter.process(inputImage).await()

        val maskWidth = mask.width
        val maskHeight = mask.height
        val buffer: ByteBuffer = mask.buffer
        buffer.rewind()

        val rawConfidence = FloatArray(maskWidth * maskHeight)
        var foregroundHits = 0
        for (i in rawConfidence.indices) {
            val c = buffer.float.coerceIn(0f, 1f)
            rawConfidence[i] = c
            if (c > 0.5f) foregroundHits++
        }

        val smoothedMask = if (edgeFeatherStrength > 0.05f) {
            softBoxSmoothMask(rawConfidence, maskWidth, maskHeight)
        } else {
            rawConfidence
        }

        val composited = compositeWithMask(
            source = source,
            mask = smoothedMask,
            maskW = maskWidth,
            maskH = maskHeight,
            bgColor = backgroundColor,
            featherStrength = edgeFeatherStrength
        )

        SegmentationResult(
            compositedBitmap = composited,
            foregroundMask = smoothedMask,
            maskWidth = maskWidth,
            maskHeight = maskHeight,
            personCoverageRatio = foregroundHits.toFloat() / rawConfidence.size.coerceAtLeast(1)
        )
    }

    /**
     * Re-composites an already-segmented bitmap against a different background color without
     * re-running ML inference (instant UI updates!).
     */
    suspend fun recomposite(
        source: Bitmap,
        mask: FloatArray,
        maskW: Int,
        maskH: Int,
        bgColor: Int,
        featherStrength: Float = 0.72f
    ): Bitmap = withContext(Dispatchers.Default) {
        compositeWithMask(source, mask, maskW, maskH, bgColor, featherStrength)
    }

    private fun compositeWithMask(
        source: Bitmap,
        mask: FloatArray,
        maskW: Int,
        maskH: Int,
        bgColor: Int,
        featherStrength: Float
    ): Bitmap {
        val w = source.width
        val h = source.height
        val srcPixels = IntArray(w * h)
        val outPixels = IntArray(w * h)
        source.getPixels(srcPixels, 0, w, 0, 0, w, h)

        val bgR = Color.red(bgColor)
        val bgG = Color.green(bgColor)
        val bgB = Color.blue(bgColor)

        val lowThresh = 0.25f - (featherStrength * 0.12f)
        val highThresh = 0.72f + (featherStrength * 0.16f)
        val span = (highThresh - lowThresh).coerceAtLeast(0.05f)

        val sxScale = (maskW - 1).toFloat() / (w - 1).coerceAtLeast(1)
        val syScale = (maskH - 1).toFloat() / (h - 1).coerceAtLeast(1)

        for (y in 0 until h) {
            val fy = y * syScale
            val y0 = fy.toInt().coerceIn(0, maskH - 1)
            val y1 = (y0 + 1).coerceIn(0, maskH - 1)
            val ty = fy - y0
            val row0 = y0 * maskW
            val row1 = y1 * maskW
            val outRow = y * w

            for (x in 0 until w) {
                val fx = x * sxScale
                val x0 = fx.toInt().coerceIn(0, maskW - 1)
                val x1 = (x0 + 1).coerceIn(0, maskW - 1)
                val tx = fx - x0

                // Bilinear interpolation of segmentation mask for clean anti-aliased edges
                val m00 = mask[row0 + x0]
                val m10 = mask[row0 + x1]
                val m01 = mask[row1 + x0]
                val m11 = mask[row1 + x1]
                val top = m00 + (m10 - m00) * tx
                val bot = m01 + (m11 - m01) * tx
                val conf = top + (bot - top) * ty

                // Smoothstep curve for natural hair/shoulder edge transition
                val t = ((conf - lowThresh) / span).coerceIn(0f, 1f)
                val alpha = t * t * (3f - 2f * t)

                val p = srcPixels[outRow + x]
                val fgR = (p shr 16) and 0xFF
                val fgG = (p shr 8) and 0xFF
                val fgB = p and 0xFF

                if (alpha >= 0.995f) {
                    outPixels[outRow + x] = Color.rgb(fgR, fgG, fgB)
                } else if (alpha <= 0.005f) {
                    outPixels[outRow + x] = bgColor
                } else {
                    // Subtle edge blend with slight darkening suppression to prevent bright fringe halos
                    val edgeFactor = if (alpha < 0.7f) 0.95f else 1f
                    val r = ((fgR * edgeFactor) * alpha + bgR * (1f - alpha)).roundToInt().coerceIn(0, 255)
                    val g = ((fgG * edgeFactor) * alpha + bgG * (1f - alpha)).roundToInt().coerceIn(0, 255)
                    val b = ((fgB * edgeFactor) * alpha + bgB * (1f - alpha)).roundToInt().coerceIn(0, 255)
                    outPixels[outRow + x] = Color.rgb(r, g, b)
                }
            }
        }
        return Bitmap.createBitmap(outPixels, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun softBoxSmoothMask(mask: FloatArray, w: Int, h: Int): FloatArray {
        val out = FloatArray(mask.size)
        for (y in 0 until h) {
            val y0 = (y - 1).coerceAtLeast(0)
            val y1 = (y + 1).coerceAtMost(h - 1)
            for (x in 0 until w) {
                val x0 = (x - 1).coerceAtLeast(0)
                val x1 = (x + 1).coerceAtMost(w - 1)
                var sum = 0f
                var weight = 0f
                for (ny in y0..y1) {
                    val row = ny * w
                    for (nx in x0..x1) {
                        val wt = if (nx == x && ny == y) 2.5f else if (nx == x || ny == y) 1.2f else 0.7f
                        sum += mask[row + nx] * wt
                        weight += wt
                    }
                }
                out[y * w + x] = sum / weight
            }
        }
        return out
    }
}
