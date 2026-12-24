package com.example.processing

import android.graphics.Bitmap
import android.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.pow
import kotlin.math.roundToInt

data class EnhancementParams(
    val brightness: Float = 0f,          // -50f .. +50f
    val contrast: Float = 8f,            // -50f .. +50f
    val sharpness: Float = 0.25f,        // 0f .. 1f
    val naturalSkinTone: Boolean = true,
    val lightingCorrection: Boolean = true,
    val colorCorrection: Boolean = true
)

/**
 * Identity-preserving enhancement pipeline: adjusts brightness, contrast, sharpness (unsharp mask),
 * natural skin tone warmth, shadow/highlight lighting balance, and subtle color correction without
 * altering facial structure or identity.
 */
object ImageEnhancer {

    suspend fun enhance(
        source: Bitmap,
        params: EnhancementParams
    ): Bitmap = withContext(Dispatchers.Default) {
        val w = source.width
        val h = source.height
        val total = w * h
        val pixels = IntArray(total)
        val outPixels = IntArray(total)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        // Step 1: Compute gentle auto white-balance & luminance statistics (sampled)
        var sumR = 0.0
        var sumG = 0.0
        var sumB = 0.0
        var samples = 0
        val step = maxOf(1, total / 20_000)
        var idx = 0
        while (idx < total) {
            val c = pixels[idx]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val lum = 0.299 * r + 0.587 * g + 0.114 * b
            if (lum > 35 && lum < 235) {
                sumR += r
                sumG += g
                sumB += b
                samples++
            }
            idx += step
        }

        var gainR = 1f
        var gainG = 1f
        var gainB = 1f
        if (params.colorCorrection && samples > 200) {
            val avgR = sumR / samples
            val avgG = sumG / samples
            val avgB = sumB / samples
            val avgGray = (avgR + avgG + avgB) / 3.0
            // Very gentle 22% blend toward neutral white balance so royal blue & clothing stay faithful
            val strength = 0.22
            gainR = (1.0 + ((avgGray / avgR.coerceAtLeast(1.0)) - 1.0) * strength).toFloat().coerceIn(0.90f, 1.12f)
            gainG = (1.0 + ((avgGray / avgG.coerceAtLeast(1.0)) - 1.0) * strength).toFloat().coerceIn(0.92f, 1.10f)
            gainB = (1.0 + ((avgGray / avgB.coerceAtLeast(1.0)) - 1.0) * strength).toFloat().coerceIn(0.90f, 1.12f)
        }

        val brightnessShift = params.brightness * 1.4f
        val contrastFactor = ((100f + params.contrast * 0.85f) / 100f).coerceIn(0.5f, 1.6f)

        // Precompute shadow-lift/highlight-recovery LUT for lighting correction
        val lightingLut = IntArray(256) { v ->
            val n = v / 255f
            val lifted = if (params.lightingCorrection) {
                // Soft gamma lift for dark shadows while keeping highlights crisp
                (n.toDouble().pow(0.92).toFloat() * 0.96f + n * 0.04f)
            } else {
                n
            }
            val contrasted = ((lifted - 0.5f) * contrastFactor + 0.5f) * 255f + brightnessShift
            contrasted.roundToInt().coerceIn(0, 255)
        }

        for (i in 0 until total) {
            val c = pixels[i]
            var r = ((c shr 16) and 0xFF) * gainR
            var g = ((c shr 8) and 0xFF) * gainG
            var b = (c and 0xFF) * gainB

            if (params.naturalSkinTone) {
                // Gentle natural warmth only inside skin-like hue region (R > G > B)
                val ri = r.coerceIn(0f, 255f)
                val gi = g.coerceIn(0f, 255f)
                val bi = b.coerceIn(0f, 255f)
                if (ri > 85f && gi > 45f && bi > 25f && ri > gi && gi > bi && (ri - bi) > 20f) {
                    r *= 1.025f
                    g *= 1.008f
                    b *= 0.985f
                }
            }

            val finalR = lightingLut[r.roundToInt().coerceIn(0, 255)]
            val finalG = lightingLut[g.roundToInt().coerceIn(0, 255)]
            val finalB = lightingLut[b.roundToInt().coerceIn(0, 255)]
            outPixels[i] = Color.rgb(finalR, finalG, finalB)
        }

        // Step 2: Real 3x3 Unsharp Mask for sharpness & clarity
        val sharpAmount = (params.sharpness * 0.9f).coerceIn(0f, 1.0f)
        if (sharpAmount > 0.02f) {
            val sharpPixels = IntArray(total)
            for (y in 0 until h) {
                val yUp = (y - 1).coerceAtLeast(0) * w
                val yMid = y * w
                val yDn = (y + 1).coerceAtMost(h - 1) * w
                for (x in 0 until w) {
                    val xLt = (x - 1).coerceAtLeast(0)
                    val xRt = (x + 1).coerceAtMost(w - 1)

                    val center = outPixels[yMid + x]
                    val top = outPixels[yUp + x]
                    val bot = outPixels[yDn + x]
                    val lft = outPixels[yMid + xLt]
                    val rgt = outPixels[yMid + xRt]

                    val cR = (center shr 16) and 0xFF
                    val cG = (center shr 8) and 0xFF
                    val cB = center and 0xFF

                    val blurR = (((top shr 16) and 0xFF) + ((bot shr 16) and 0xFF) +
                        ((lft shr 16) and 0xFF) + ((rgt shr 16) and 0xFF)) / 4
                    val blurG = (((top shr 8) and 0xFF) + ((bot shr 8) and 0xFF) +
                        ((lft shr 8) and 0xFF) + ((rgt shr 8) and 0xFF)) / 4
                    val blurB = ((top and 0xFF) + (bot and 0xFF) + (lft and 0xFF) + (rgt and 0xFF)) / 4

                    val sR = (cR + (cR - blurR) * sharpAmount).roundToInt().coerceIn(0, 255)
                    val sG = (cG + (cG - blurG) * sharpAmount).roundToInt().coerceIn(0, 255)
                    val sB = (cB + (cB - blurB) * sharpAmount).roundToInt().coerceIn(0, 255)
                    sharpPixels[yMid + x] = Color.rgb(sR, sG, sB)
                }
            }
            Bitmap.createBitmap(sharpPixels, w, h, Bitmap.Config.ARGB_8888)
        } else {
            Bitmap.createBitmap(outPixels, w, h, Bitmap.Config.ARGB_8888)
        }
    }
}
