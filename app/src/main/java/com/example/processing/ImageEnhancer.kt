package com.example.processing

import android.graphics.Bitmap
import android.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.pow
import kotlin.math.roundToInt

data class EnhancementParams(
    val exposure: Float = 0f,            // -1.5f .. +1.5f EV (highlight-protected curve)
    val lightBalance: Float = 0f,        // -40f .. +40f (shadow-lift / highlight recovery without flattening blacks)
    val brightness: Float = 0f,          // -40f .. +40f (midtone-weighted brightness keeping contrast anchor)
    val contrast: Float = 6f,            // -30f .. +45f
    val sharpness: Float = 0.25f,        // 0f .. 1f
    val naturalSkinTone: Boolean = true,
    val lightingCorrection: Boolean = true,
    val colorCorrection: Boolean = true
)

/**
 * Identity-preserving enhancement pipeline:
 *  - Exposure: photographic EV scaling with soft highlight roll-off so skin never clips
 *  - Light Balance: dual shadow-lift / highlight-recovery tone curve preserving black & white anchors
 *  - Brightness: midtone bell-curve shift (sin(pi * x)) so deep blacks and specular highlights retain crisp contrast!
 *  - Contrast: anchor-preserving S-curve contrast
 *  - Sharpness: real 3x3 unsharp mask
 *  - Natural skin tones & gentle white-balance correction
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

        // Step 1: Gentle auto white-balance statistics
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
            val strength = 0.20
            gainR = (1.0 + ((avgGray / avgR.coerceAtLeast(1.0)) - 1.0) * strength).toFloat().coerceIn(0.90f, 1.12f)
            gainG = (1.0 + ((avgGray / avgG.coerceAtLeast(1.0)) - 1.0) * strength).toFloat().coerceIn(0.92f, 1.10f)
            gainB = (1.0 + ((avgGray / avgB.coerceAtLeast(1.0)) - 1.0) * strength).toFloat().coerceIn(0.90f, 1.12f)
        }

        // Precompute contrast-preserving tone LUT
        val expGain = 2.0.pow(params.exposure.toDouble()).toFloat()
        val lbNorm = (params.lightBalance / 40f).coerceIn(-1f, 1f)
        val brNorm = (params.brightness / 40f).coerceIn(-1f, 1f)
        val contrastFactor = ((100f + params.contrast * 0.85f) / 100f).coerceIn(0.55f, 1.65f)

        val toneLut = IntArray(256) { v ->
            var n = v / 255f

            // 1. Auto lighting correction (subtle shadow lift protecting highlights)
            if (params.lightingCorrection) {
                n = (n.toDouble().pow(0.93).toFloat() * 0.94f + n * 0.06f)
            }

            // 2. Photographic Exposure with soft highlight shoulder roll-off
            if (params.exposure != 0f) {
                val exposed = n * expGain
                // Soft Reinhard-style highlight compression preserves bright skin detail
                n = if (params.exposure > 0f) {
                    (exposed / (1f + exposed * 0.35f)) * 1.35f
                } else {
                    exposed
                }.coerceIn(0f, 1f)
            }

            // 3. Light Balance: lifts/deepens shadows & gently recovers highlights while pinning 0 & 1
            if (lbNorm != 0f) {
                val shadowWeight = (1f - n) * (1f - n) * n * 4f
                val highlightWeight = n * n * (1f - n) * 4f
                n = (n + shadowWeight * (lbNorm * 0.14f) - highlightWeight * (lbNorm * 0.08f)).coerceIn(0f, 1f)
            }

            // 4. Contrast-preserving Brightness (parabolic midtone curve: 4*n*(1-n) keeps 0 black & 1 white!)
            if (brNorm != 0f) {
                val midtoneWeight = 4f * n * (1f - n)
                n = (n + midtoneWeight * (brNorm * 0.22f)).coerceIn(0f, 1f)
            }

            // 5. Contrast around neutral mid-gray anchor (0.5)
            val contrasted = ((n - 0.5f) * contrastFactor + 0.5f) * 255f
            contrasted.roundToInt().coerceIn(0, 255)
        }

        for (i in 0 until total) {
            val c = pixels[i]
            var r = ((c shr 16) and 0xFF) * gainR
            var g = ((c shr 8) and 0xFF) * gainG
            var b = (c and 0xFF) * gainB

            if (params.naturalSkinTone) {
                val ri = r.coerceIn(0f, 255f)
                val gi = g.coerceIn(0f, 255f)
                val bi = b.coerceIn(0f, 255f)
                if (ri > 85f && gi > 45f && bi > 25f && ri > gi && gi > bi && (ri - bi) > 20f) {
                    r *= 1.022f
                    g *= 1.007f
                    b *= 0.986f
                }
            }

            val finalR = toneLut[r.roundToInt().coerceIn(0, 255)]
            val finalG = toneLut[g.roundToInt().coerceIn(0, 255)]
            val finalB = toneLut[b.roundToInt().coerceIn(0, 255)]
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
