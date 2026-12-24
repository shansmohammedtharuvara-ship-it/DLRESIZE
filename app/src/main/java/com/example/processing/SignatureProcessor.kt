package com.example.processing

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class SignatureDetectionResult(
    val cropRect: NormalizedCropRect,
    val inkDetectedRatio: Float,
    val message: String
)

object SignatureProcessor {

    /**
     * Automatically detects handwritten signature strokes against uneven paper lighting using
     * background-normalized luminance, percentile ink thresholding, and row/column density noise
     * rejection so surrounding blank space and speckles are cleanly cropped out.
     */
    suspend fun detectSignatureBounds(source: Bitmap): SignatureDetectionResult =
        withContext(Dispatchers.Default) {
            val maxEdge = 512
            val scale = if (max(source.width, source.height) > maxEdge) {
                maxEdge.toFloat() / max(source.width, source.height).toFloat()
            } else {
                1f
            }
            val w = (source.width * scale).roundToInt().coerceAtLeast(16)
            val h = (source.height * scale).roundToInt().coerceAtLeast(16)
            val work = if (scale < 1f) Bitmap.createScaledBitmap(source, w, h, true) else source

            val pixels = IntArray(w * h)
            work.getPixels(pixels, 0, w, 0, 0, w, h)
            if (work !== source) work.recycle()

            val lum = IntArray(w * h)
            val hist = IntArray(256)
            for (i in pixels.indices) {
                val c = pixels[i]
                val l = (0.299 * ((c shr 16) and 0xFF) +
                    0.587 * ((c shr 8) and 0xFF) +
                    0.114 * (c and 0xFF)).roundToInt().coerceIn(0, 255)
                lum[i] = l
                hist[l]++
            }

            // Estimate paper background luminance (80th percentile)
            val p80Target = (pixels.size * 0.80f).toInt()
            var running = 0
            var paperLum = 220
            for (v in 0..255) {
                running += hist[v]
                if (running >= p80Target) {
                    paperLum = v
                    break
                }
            }

            // Estimate ink threshold relative to paper brightness using Otsu-inspired dark separation
            val otsu = computeOtsuThreshold(hist, pixels.size)
            val inkThreshold = min(otsu, (paperLum - 32)).coerceIn(35, 200)

            // Ignore extreme 2% frame border shadows
            val borderX = (w * 0.02f).roundToInt()
            val borderY = (h * 0.02f).roundToInt()

            val rowCounts = IntArray(h)
            val colCounts = IntArray(w)
            val inkMask = BooleanArray(w * h)
            var totalInk = 0

            for (y in borderY until (h - borderY)) {
                val row = y * w
                for (x in borderX until (w - borderX)) {
                    val idx = row + x
                    if (lum[idx] < inkThreshold) {
                        inkMask[idx] = true
                    }
                }
            }

            // Filter isolated 1-pixel dust speckles using 3x3 neighbor check
            for (y in (borderY + 1) until (h - borderY - 1)) {
                val row = y * w
                for (x in (borderX + 1) until (w - borderX - 1)) {
                    if (!inkMask[row + x]) continue
                    var neighbors = 0
                    for (ny in -1..1) {
                        val nr = (y + ny) * w
                        for (nx in -1..1) {
                            if (nx == 0 && ny == 0) continue
                            if (inkMask[nr + x + nx]) neighbors++
                        }
                    }
                    if (neighbors >= 1) {
                        rowCounts[y]++
                        colCounts[x]++
                        totalInk++
                    }
                }
            }

            val ratio = totalInk.toFloat() / (w * h).toFloat()
            if (totalInk < 25) {
                return@withContext SignatureDetectionResult(
                    cropRect = NormalizedCropRect(0.08f, 0.25f, 0.92f, 0.75f),
                    inkDetectedRatio = ratio,
                    message = "Faint or no signature detected — adjust crop manually"
                )
            }

            val minRowInk = max(1, (w * 0.002f).roundToInt())
            val minColInk = max(1, (h * 0.002f).roundToInt())

            var top = -1
            var bottom = -1
            for (y in 0 until h) {
                if (rowCounts[y] >= minRowInk) {
                    if (top == -1) top = y
                    bottom = y
                }
            }
            var left = -1
            var right = -1
            for (x in 0 until w) {
                if (colCounts[x] >= minColInk) {
                    if (left == -1) left = x
                    right = x
                }
            }

            if (left == -1 || top == -1 || right <= left || bottom <= top) {
                return@withContext SignatureDetectionResult(
                    cropRect = NormalizedCropRect(0.08f, 0.25f, 0.92f, 0.75f),
                    inkDetectedRatio = ratio,
                    message = "Signature strokes unclear — adjust crop handles manually"
                )
            }

            // Add clean balanced padding margin around detected signature
            val sigW = (right - left).toFloat()
            val sigH = (bottom - top).toFloat()
            val padX = max(sigW * 0.06f, w * 0.025f)
            val padY = max(sigH * 0.14f, h * 0.035f)

            val normLeft = ((left - padX) / w).coerceIn(0f, 0.9f)
            val normTop = ((top - padY) / h).coerceIn(0f, 0.9f)
            val normRight = ((right + padX) / w).coerceIn(normLeft + 0.08f, 1f)
            val normBottom = ((bottom + padY) / h).coerceIn(normTop + 0.06f, 1f)

            SignatureDetectionResult(
                cropRect = NormalizedCropRect(normLeft, normTop, normRight, normBottom),
                inkDetectedRatio = ratio,
                message = "Signature detected & tightly framed"
            )
        }

    /**
     * Crops the signature strictly to [cropRect] WITHOUT resizing to 512×128
     * (Signature Crop remains independent of Signature Resizer).
     * Optionally cleans uneven paper background to crisp white and sharpens ink strokes.
     */
    suspend fun cropSignature(
        source: Bitmap,
        cropRect: NormalizedCropRect,
        cleanPaperBackground: Boolean = false
    ): Bitmap = withContext(Dispatchers.Default) {
        val px = cropRect.toPixelRect(source.width, source.height)
        val cropped = Bitmap.createBitmap(
            source,
            px.left,
            px.top,
            px.width().coerceAtLeast(1),
            px.height().coerceAtLeast(1)
        )
        if (!cleanPaperBackground) {
            return@withContext ImageIoUtil.flattenToSolidBackground(cropped, Color.WHITE)
        }

        val w = cropped.width
        val h = cropped.height
        val pixels = IntArray(w * h)
        cropped.getPixels(pixels, 0, w, 0, 0, w, h)

        val hist = IntArray(256)
        for (c in pixels) {
            val l = (0.299 * ((c shr 16) and 0xFF) +
                0.587 * ((c shr 8) and 0xFF) +
                0.114 * (c and 0xFF)).roundToInt().coerceIn(0, 255)
            hist[l]++
        }
        val p75Target = (pixels.size * 0.75f).toInt()
        var running = 0
        var whitePoint = 220
        for (v in 0..255) {
            running += hist[v]
            if (running >= p75Target) {
                whitePoint = v
                break
            }
        }
        val cutoff = (whitePoint - 24).coerceIn(130, 235).toFloat()
        val out = IntArray(pixels.size)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val lum = 0.299f * r + 0.587f * g + 0.114f * b
            if (lum >= cutoff) {
                out[i] = Color.WHITE
            } else {
                // Darken ink smoothly while preserving natural pen color hue (blue/black ink)
                val factor = (lum / cutoff).coerceIn(0f, 1f)
                val gain = (factor * factor).coerceIn(0.15f, 1f)
                val nr = (r * gain).roundToInt().coerceIn(0, 255)
                val ng = (g * gain).roundToInt().coerceIn(0, 255)
                val nb = (b * gain).roundToInt().coerceIn(0, 255)
                out[i] = Color.rgb(nr, ng, nb)
            }
        }
        Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun computeOtsuThreshold(histogram: IntArray, total: Int): Int {
        var sum = 0.0
        for (t in 0..255) sum += t * histogram[t].toDouble()
        var sumB = 0.0
        var wB = 0
        var varMax = 0.0
        var threshold = 128

        for (t in 0..255) {
            wB += histogram[t]
            if (wB == 0) continue
            val wF = total - wB
            if (wF == 0) break
            sumB += t * histogram[t].toDouble()
            val mB = sumB / wB
            val mF = (sum - sumB) / wF
            val varBetween = wB.toDouble() * wF.toDouble() * (mB - mF) * (mB - mF)
            if (varBetween > varMax) {
                varMax = varBetween
                threshold = t
            }
        }
        return threshold
    }
}
