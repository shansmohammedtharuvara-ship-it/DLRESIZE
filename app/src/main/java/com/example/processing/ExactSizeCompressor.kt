package com.example.processing

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import java.io.ByteArrayOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

sealed class CompressionResult {
    data class Success(
        val bytes: ByteArray,
        val previewBitmap: Bitmap,
        val widthPx: Int,
        val heightPx: Int,
        val qualityUsed: Int,
        val smoothingApplied: Boolean
    ) : CompressionResult() {
        val sizeBytes: Int get() = bytes.size
        val isStrictlyUnderLimit: Boolean get() = bytes.size < ExactSizeCompressor.STRICT_MAX_BYTES
    }

    data class Failure(
        val reason: String,
        val smallestAttemptBytes: Int
    ) : CompressionResult()
}

object ExactSizeCompressor {
    const val STRICT_MAX_BYTES = 20 * 1024 // 20,480 bytes — output MUST be strictly < 20480
    const val PHOTO_WIDTH = 420
    const val PHOTO_HEIGHT = 525
    const val SIGNATURE_WIDTH = 512
    const val SIGNATURE_HEIGHT = 128

    /**
     * Scales a photo to exactly [targetWidth] x [targetHeight] using center-crop (cover)
     * so aspect ratio is preserved cleanly without stretching or distortion.
     */
    fun resizePhotoExact(
        source: Bitmap,
        targetWidth: Int = PHOTO_WIDTH,
        targetHeight: Int = PHOTO_HEIGHT
    ): Bitmap {
        val out = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)

        val srcAspect = source.width.toFloat() / source.height.toFloat()
        val dstAspect = targetWidth.toFloat() / targetHeight.toFloat()

        val srcRect = if (srcAspect > dstAspect) {
            val cropW = (source.height * dstAspect).roundToInt()
            val left = (source.width - cropW) / 2
            Rect(left, 0, left + cropW, source.height)
        } else {
            val cropH = (source.width / dstAspect).roundToInt()
            val top = (source.height - cropH) / 2
            Rect(0, top, source.width, top + cropH)
        }

        val dstRect = Rect(0, 0, targetWidth, targetHeight)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, srcRect, dstRect, paint)
        return out
    }

    /**
     * Fits a signature onto an exact 512 x 128 white canvas while preserving the signature's
     * natural proportions (fit-inside with subtle margin) so lettering is never distorted.
     */
    fun resizeSignatureExact(
        source: Bitmap,
        targetWidth: Int = SIGNATURE_WIDTH,
        targetHeight: Int = SIGNATURE_HEIGHT,
        fillMode: Boolean = false
    ): Bitmap {
        val out = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        if (fillMode) {
            canvas.drawBitmap(source, null, Rect(0, 0, targetWidth, targetHeight), paint)
            return out
        }

        val padX = (targetWidth * 0.03f)
        val padY = (targetHeight * 0.06f)
        val availW = targetWidth - padX * 2f
        val availH = targetHeight - padY * 2f
        val scale = min(availW / source.width.toFloat(), availH / source.height.toFloat())
        val drawW = source.width * scale
        val drawH = source.height * scale
        val left = (targetWidth - drawW) / 2f
        val top = (targetHeight - drawH) / 2f

        canvas.drawBitmap(source, null, RectF(left, top, left + drawW, top + drawH), paint)
        return out
    }

    /**
     * Binary-searches JPEG quality to produce the HIGHEST quality encoded image whose actual
     * binary byte length is strictly below [maxBytesExclusive] (default 20,480 bytes).
     * Never declares success if bytes.size >= maxBytesExclusive.
     */
    fun compressStrictlyUnderLimit(
        bitmap: Bitmap,
        maxBytesExclusive: Int = STRICT_MAX_BYTES,
        minQuality: Int = 10,
        maxQuality: Int = 96
    ): CompressionResult {
        var bestBytes: ByteArray? = null
        var bestQuality = -1
        var smallestSeen = Int.MAX_VALUE

        val searchResult = binarySearchJpeg(bitmap, maxBytesExclusive, minQuality, maxQuality)
        smallestSeen = min(smallestSeen, searchResult.smallestSeen)
        if (searchResult.bestBytes != null) {
            bestBytes = searchResult.bestBytes
            bestQuality = searchResult.bestQuality
        }

        var smoothingApplied = false
        if (bestBytes == null) {
            // Apply gentle high-frequency smoothing (reduces noisy entropy) and retry down to q=5
            val smoothed = applyGentleBoxBlur(bitmap)
            val retry = binarySearchJpeg(smoothed, maxBytesExclusive, 5, 65)
            smallestSeen = min(smallestSeen, retry.smallestSeen)
            if (retry.bestBytes != null) {
                bestBytes = retry.bestBytes
                bestQuality = retry.bestQuality
                smoothingApplied = true
            }
            if (smoothed !== bitmap) smoothed.recycle()
        }

        // Extra verification pass — verify genuine JPEG bytes AND strictly < maxBytesExclusive
        return if (bestBytes != null && bestBytes.size < maxBytesExclusive && ImageIoUtil.isValidJpeg(bestBytes)) {
            val decodedPreview = BitmapFactory.decodeByteArray(bestBytes, 0, bestBytes.size)
                ?: bitmap
            CompressionResult.Success(
                bytes = bestBytes,
                previewBitmap = decodedPreview,
                widthPx = decodedPreview.width,
                heightPx = decodedPreview.height,
                qualityUsed = bestQuality,
                smoothingApplied = smoothingApplied
            )
        } else {
            CompressionResult.Failure(
                reason = "Could not compress this image strictly below 20 KB without severe degradation. Smallest result was ${ImageIoUtil.formatKb(smallestSeen)}.",
                smallestAttemptBytes = if (smallestSeen == Int.MAX_VALUE) 0 else smallestSeen
            )
        }
    }

    private data class SearchOutcome(
        val bestBytes: ByteArray?,
        val bestQuality: Int,
        val smallestSeen: Int
    )

    private fun binarySearchJpeg(
        bitmap: Bitmap,
        maxBytesExclusive: Int,
        minQ: Int,
        maxQ: Int
    ): SearchOutcome {
        var low = minQ
        var high = maxQ
        var bestBytes: ByteArray? = null
        var bestQuality = -1
        var smallestSeen = Int.MAX_VALUE

        val stream = ByteArrayOutputStream()
        while (low <= high) {
            val mid = (low + high) / 2
            stream.reset()
            bitmap.compress(Bitmap.CompressFormat.JPEG, mid, stream)
            val len = stream.size()
            if (len < smallestSeen) smallestSeen = len

            if (len < maxBytesExclusive) {
                bestBytes = stream.toByteArray()
                bestQuality = mid
                low = mid + 1 // try higher quality
            } else {
                high = mid - 1 // need smaller file
            }
        }
        return SearchOutcome(bestBytes, bestQuality, smallestSeen)
    }

    private fun applyGentleBoxBlur(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        val outPixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        for (y in 0 until h) {
            val y0 = (y - 1).coerceAtLeast(0)
            val y1 = (y + 1).coerceAtMost(h - 1)
            for (x in 0 until w) {
                val x0 = (x - 1).coerceAtLeast(0)
                val x1 = (x + 1).coerceAtMost(w - 1)
                var r = 0
                var g = 0
                var b = 0
                var count = 0
                for (ny in y0..y1) {
                    val row = ny * w
                    for (nx in x0..x1) {
                        val c = pixels[row + nx]
                        r += (c shr 16) and 0xFF
                        g += (c shr 8) and 0xFF
                        b += c and 0xFF
                        count++
                    }
                }
                val orig = pixels[y * w + x]
                val origR = (orig shr 16) and 0xFF
                val origG = (orig shr 8) and 0xFF
                val origB = orig and 0xFF
                val nr = (origR * 0.45f + (r / count) * 0.55f).roundToInt().coerceIn(0, 255)
                val ng = (origG * 0.45f + (g / count) * 0.55f).roundToInt().coerceIn(0, 255)
                val nb = (origB * 0.45f + (b / count) * 0.55f).roundToInt().coerceIn(0, 255)
                outPixels[y * w + x] = Color.rgb(nr, ng, nb)
            }
        }
        return Bitmap.createBitmap(outPixels, w, h, Bitmap.Config.ARGB_8888)
    }
}
