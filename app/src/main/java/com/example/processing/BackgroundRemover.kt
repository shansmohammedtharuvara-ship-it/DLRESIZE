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
import java.util.ArrayDeque
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt

data class BackgroundMatchParams(
    val bgColor: Int = BackgroundRemover.STANDARD_ROYAL_BLUE,
    val edgeFeatherStrength: Float = 0.65f,     // 0f .. 1f — edge anti-aliasing smoothness
    val edgeTrim: Float = 0.35f,                // 0f .. 1f — pulls mask inward slightly to eliminate white halos
    val autoMatchPersonLighting: Boolean = true,
    val bgExposure: Float = 0f,                 // -30f .. +30f
    val bgContrast: Float = 0f                  // -30f .. +30f
)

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
     * Precision on-device person segmentation & matting pipeline:
     * 1. Runs ML Kit Selfie Segmentation.
     * 2. Cleans stray floating background blobs via connected-component filtering (keeps primary person).
     * 3. Fills small interior mask holes (prevents background punch-through on dark clothes/eyes).
     * 4. Applies morphological edge trim + color-guided joint refinement so the coarse ML mask snaps
     *    tightly onto actual hair/hijab/shoulder contours without white halos or jagged notches.
     * 5. Applies luminance-aware spill decontamination + exposure/contrast-matched royal blue backdrop.
     */
    suspend fun removeAndReplaceBackground(
        source: Bitmap,
        params: BackgroundMatchParams = BackgroundMatchParams()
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

        // Remove disconnected stray background islands (e.g., chair/wall patches near shoulders)
        val cleaned = keepLargestForegroundComponent(rawConfidence, maskWidth, maskHeight)

        // Fill tiny interior pinholes inside the subject silhouette
        val holeFilled = closeSmallHoles(cleaned, maskWidth, maskHeight)

        val composited = compositeWithGuidedRefinement(
            source = source,
            mask = holeFilled,
            maskW = maskWidth,
            maskH = maskHeight,
            params = params
        )

        SegmentationResult(
            compositedBitmap = composited,
            foregroundMask = holeFilled,
            maskWidth = maskWidth,
            maskHeight = maskHeight,
            personCoverageRatio = foregroundHits.toFloat() / rawConfidence.size.coerceAtLeast(1)
        )
    }

    /**
     * Re-composites cleanly from cached refined mask whenever user adjusts BG color,
     * edge trim, feathering, BG exposure, BG contrast, or auto lighting match.
     */
    suspend fun recomposite(
        source: Bitmap,
        mask: FloatArray,
        maskW: Int,
        maskH: Int,
        params: BackgroundMatchParams
    ): Bitmap = withContext(Dispatchers.Default) {
        compositeWithGuidedRefinement(source, mask, maskW, maskH, params)
    }

    private fun compositeWithGuidedRefinement(
        source: Bitmap,
        mask: FloatArray,
        maskW: Int,
        maskH: Int,
        params: BackgroundMatchParams
    ): Bitmap {
        val w = source.width
        val h = source.height
        val srcPixels = IntArray(w * h)
        val outPixels = IntArray(w * h)
        source.getPixels(srcPixels, 0, w, 0, 0, w, h)

        // Step A: Estimate mean foreground luminance for automatic lighting match
        val sxScale = (maskW - 1).toFloat() / (w - 1).coerceAtLeast(1)
        val syScale = (maskH - 1).toFloat() / (h - 1).coerceAtLeast(1)

        var fgLumSum = 0.0
        var fgCount = 0
        val step = maxOf(1, (w * h) / 16_000)
        var sIdx = 0
        while (sIdx < srcPixels.size) {
            val px = sIdx % w
            val py = sIdx / w
            val mx = (px * sxScale).roundToInt().coerceIn(0, maskW - 1)
            val my = (py * syScale).roundToInt().coerceIn(0, maskH - 1)
            if (mask[my * maskW + mx] > 0.85f) {
                val c = srcPixels[sIdx]
                val lum = 0.299 * ((c shr 16) and 0xFF) +
                    0.587 * ((c shr 8) and 0xFF) +
                    0.114 * (c and 0xFF)
                fgLumSum += lum
                fgCount++
            }
            sIdx += step
        }
        val personAvgLum = if (fgCount > 50) (fgLumSum / fgCount).toFloat() else 120f

        // Step B: Morphological trim on mask to strip coarse outer background fringe
        val trimmedMask = if (params.edgeTrim > 0.08f) {
            erodeSlightly(mask, maskW, maskH, params.edgeTrim)
        } else {
            mask
        }
        val smoothedMask = softGaussianSmoothMask(trimmedMask, maskW, maskH)

        // Step C: Build color-matched background RGB parameters
        val baseBgR = Color.red(params.bgColor).toFloat()
        val baseBgG = Color.green(params.bgColor).toFloat()
        val baseBgB = Color.blue(params.bgColor).toFloat()

        // Gentle auto exposure nudge from person luminance so backdrop matches portrait lighting
        val autoExposureNudge = if (params.autoMatchPersonLighting) {
            ((personAvgLum - 125f) / 125f).coerceIn(-0.18f, 0.16f)
        } else {
            0f
        }
        val exposureMul = (2.0.pow((params.bgExposure / 35f + autoExposureNudge).toDouble())).toFloat()
            .coerceIn(0.55f, 1.55f)
        val contrastFactor = ((100f + params.bgContrast * 1.1f) / 100f).coerceIn(0.5f, 1.6f)

        // Threshold window tightens as edgeTrim increases to kill speckled halos
        val trimShift = params.edgeTrim * 0.14f
        val featherSpan = (0.14f + params.edgeFeatherStrength * 0.30f).coerceAtLeast(0.10f)
        val lowThresh = (0.42f + trimShift - featherSpan * 0.5f).coerceIn(0.16f, 0.72f)
        val highThresh = (lowThresh + featherSpan).coerceIn(lowThresh + 0.08f, 0.96f)

        // Step D: Upsample alpha with Joint Color-Guided Bilateral refinement along edge pixels
        val alphaBuffer = FloatArray(w * h)
        for (y in 0 until h) {
            val fy = y * syScale
            val y0 = fy.toInt().coerceIn(0, maskH - 1)
            val y1 = (y0 + 1).coerceIn(0, maskH - 1)
            val ty = fy - y0
            val r0 = y0 * maskW
            val r1 = y1 * maskW
            val outRow = y * w
            for (x in 0 until w) {
                val fx = x * sxScale
                val x0 = fx.toInt().coerceIn(0, maskW - 1)
                val x1 = (x0 + 1).coerceIn(0, maskW - 1)
                val tx = fx - x0
                val top = smoothedMask[r0 + x0] + (smoothedMask[r0 + x1] - smoothedMask[r0 + x0]) * tx
                val bot = smoothedMask[r1 + x0] + (smoothedMask[r1 + x1] - smoothedMask[r1 + x0]) * tx
                alphaBuffer[outRow + x] = top + (bot - top) * ty
            }
        }

        // Fast color-guided snap strictly on uncertain edge pixels (0.04 .. 0.96)
        val refinedAlpha = refineBoundaryWithColorGuidance(alphaBuffer, srcPixels, w, h)

        val cx = w / 2f
        val cy = h * 0.44f
        val maxDist = hypot(w * 0.65f, h * 0.65f).coerceAtLeast(1f)

        // Estimate average background border color from top corners of ORIGINAL image
        // so we can suppress white/wall spill on edge pixels!
        var bgCornerR = 0f
        var bgCornerG = 0f
        var bgCornerB = 0f
        var bgSamples = 0
        for (sy in 0 until minOf(12, h)) {
            for (sx in 0 until minOf(12, w)) {
                val c1 = srcPixels[sy * w + sx]
                val c2 = srcPixels[sy * w + (w - 1 - sx)]
                bgCornerR += ((c1 shr 16) and 0xFF) + ((c2 shr 16) and 0xFF)
                bgCornerG += ((c1 shr 8) and 0xFF) + ((c2 shr 8) and 0xFF)
                bgCornerB += (c1 and 0xFF) + (c2 and 0xFF)
                bgSamples += 2
            }
        }
        if (bgSamples > 0) {
            bgCornerR /= bgSamples
            bgCornerG /= bgSamples
            bgCornerB /= bgSamples
        }

        // Step E: Composite foreground over studio-matched royal blue with halo suppression
        for (y in 0 until h) {
            val row = y * w
            val dy = (y - cy)
            for (x in 0 until w) {
                val idx = row + x
                val conf = refinedAlpha[idx]
                val t = ((conf - lowThresh) / (highThresh - lowThresh)).coerceIn(0f, 1f)
                val alpha = t * t * (3f - 2f * t)

                // Subtle studio lighting vignette when autoMatchPersonLighting is enabled
                val vignette = if (params.autoMatchPersonLighting) {
                    val d = hypot(x - cx, dy) / maxDist
                    (1.04f - d * 0.14f).coerceIn(0.86f, 1.04f)
                } else {
                    1f
                }

                val br = ((((baseBgR * exposureMul * vignette) - 128f) * contrastFactor) + 128f).roundToInt().coerceIn(0, 255)
                val bg = ((((baseBgG * exposureMul * vignette) - 128f) * contrastFactor) + 128f).roundToInt().coerceIn(0, 255)
                val bb = ((((baseBgB * exposureMul * vignette) - 128f) * contrastFactor) + 128f).roundToInt().coerceIn(0, 255)

                if (alpha <= 0.004f) {
                    outPixels[idx] = Color.rgb(br, bg, bb)
                    continue
                }

                val p = srcPixels[idx]
                var fgR = ((p shr 16) and 0xFF).toFloat()
                var fgG = ((p shr 8) and 0xFF).toFloat()
                var fgB = (p and 0xFF).toFloat()

                if (alpha >= 0.992f) {
                    outPixels[idx] = Color.rgb(fgR.roundToInt(), fgG.roundToInt(), fgB.roundToInt())
                } else {
                    // Spill decontamination: pull boundary pixels matching original corner BG color
                    // cleanly out of the fringe so white wall / bright halo specks disappear!
                    val distToCornerBg = (abs(fgR - bgCornerR) + abs(fgG - bgCornerG) + abs(fgB - bgCornerB)) / 3f
                    val adjustedAlpha = if (distToCornerBg < 48f && alpha < 0.78f) {
                        (alpha * (distToCornerBg / 48f)).coerceIn(0f, 1f)
                    } else {
                        alpha
                    }

                    // Slight foreground edge darkening clamp suppresses remaining white halo rim
                    if (adjustedAlpha < 0.65f && distToCornerBg < 85f) {
                        val suppress = 0.88f + 0.12f * adjustedAlpha
                        fgR *= suppress
                        fgG *= suppress
                        fgB *= suppress
                    }

                    val nr = (fgR * adjustedAlpha + br * (1f - adjustedAlpha)).roundToInt().coerceIn(0, 255)
                    val ng = (fgG * adjustedAlpha + bg * (1f - adjustedAlpha)).roundToInt().coerceIn(0, 255)
                    val nb = (fgB * adjustedAlpha + bb * (1f - adjustedAlpha)).roundToInt().coerceIn(0, 255)
                    outPixels[idx] = Color.rgb(nr, ng, nb)
                }
            }
        }
        return Bitmap.createBitmap(outPixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Joint bilateral color-guided refinement restricted strictly to edge band pixels so it runs
     * fast on-device while snapping ML Kit's coarse mask neatly onto real fabric/hair contours.
     */
    private fun refineBoundaryWithColorGuidance(
        alpha: FloatArray,
        rgb: IntArray,
        w: Int,
        h: Int
    ): FloatArray {
        val out = alpha.copyOf()
        val radius = 2
        val colorSigmaSq = 28f * 28f * 3f

        for (y in radius until h - radius) {
            val row = y * w
            for (x in radius until w - radius) {
                val idx = row + x
                val a = alpha[idx]
                // Skip pure background and solid interior for maximum speed
                if (a < 0.03f || a > 0.97f) continue

                val c = rgb[idx]
                val cr = (c shr 16) and 0xFF
                val cg = (c shr 8) and 0xFF
                val cb = c and 0xFF

                var sumW = 0f
                var sumA = 0f
                for (dy in -radius..radius) {
                    val nr = (y + dy) * w
                    for (dx in -radius..radius) {
                        val nIdx = nr + (x + dx)
                        val nc = rgb[nIdx]
                        val dr = ((nc shr 16) and 0xFF) - cr
                        val dg = ((nc shr 8) and 0xFF) - cg
                        val db = (nc and 0xFF) - cb
                        val colorDistSq = (dr * dr + dg * dg + db * db).toFloat()
                        val wt = kotlin.math.exp(-colorDistSq / colorSigmaSq)
                        sumW += wt
                        sumA += alpha[nIdx] * wt
                    }
                }
                if (sumW > 0.01f) {
                    out[idx] = sumA / sumW
                }
            }
        }
        return out
    }

    /**
     * Keeps only the largest connected foreground component (the person), discarding detached
     * background chunks or stray shoulder/wall artifacts.
     */
    private fun keepLargestForegroundComponent(mask: FloatArray, w: Int, h: Int): FloatArray {
        val visited = BooleanArray(w * h)
        val queue = ArrayDeque<Int>()
        val bestIndices = ArrayList<Int>()
        val current = ArrayList<Int>()
        val threshold = 0.45f

        for (i in mask.indices) {
            if (visited[i] || mask[i] < threshold) continue
            current.clear()
            visited[i] = true
            queue.add(i)
            while (queue.isNotEmpty()) {
                val p = queue.removeFirst()
                current.add(p)
                val x = p % w
                val y = p / w
                if (x > 0 && !visited[p - 1] && mask[p - 1] >= threshold) { visited[p - 1] = true; queue.add(p - 1) }
                if (x < w - 1 && !visited[p + 1] && mask[p + 1] >= threshold) { visited[p + 1] = true; queue.add(p + 1) }
                if (y > 0 && !visited[p - w] && mask[p - w] >= threshold) { visited[p - w] = true; queue.add(p - w) }
                if (y < h - 1 && !visited[p + w] && mask[p + w] >= threshold) { visited[p + w] = true; queue.add(p + w) }
            }
            if (current.size > bestIndices.size) {
                bestIndices.clear()
                bestIndices.addAll(current)
            }
        }

        if (bestIndices.isEmpty()) return mask
        val keep = BooleanArray(w * h)
        for (idx in bestIndices) keep[idx] = true

        val out = FloatArray(mask.size)
        for (i in mask.indices) {
            if (keep[i]) {
                out[i] = mask[i]
            } else {
                // Allow gentle falloff within 1px of kept silhouette only
                val x = i % w
                val y = i / w
                val nearKept = (x > 0 && keep[i - 1]) || (x < w - 1 && keep[i + 1]) ||
                    (y > 0 && keep[i - w]) || (y < h - 1 && keep[i + w])
                out[i] = if (nearKept) mask[i] * 0.55f else 0f
            }
        }
        return out
    }

    /**
     * Closes tiny pinholes inside the subject mask so dark clothing/shadows never let blue leak inside.
     */
    private fun closeSmallHoles(mask: FloatArray, w: Int, h: Int): FloatArray {
        val out = mask.copyOf()
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val i = row + x
                if (mask[i] < 0.45f) {
                    var solidNeighbors = 0
                    if (mask[i - 1] > 0.7f) solidNeighbors++
                    if (mask[i + 1] > 0.7f) solidNeighbors++
                    if (mask[i - w] > 0.7f) solidNeighbors++
                    if (mask[i + w] > 0.7f) solidNeighbors++
                    if (solidNeighbors >= 3) {
                        out[i] = 0.85f
                    }
                }
            }
        }
        return out
    }

    private fun erodeSlightly(mask: FloatArray, w: Int, h: Int, strength: Float): FloatArray {
        val out = FloatArray(mask.size)
        val blend = (strength * 0.75f).coerceIn(0f, 0.85f)
        for (y in 0 until h) {
            val y0 = (y - 1).coerceAtLeast(0)
            val y1 = (y + 1).coerceAtMost(h - 1)
            for (x in 0 until w) {
                val x0 = (x - 1).coerceAtLeast(0)
                val x1 = (x + 1).coerceAtMost(w - 1)
                var minVal = mask[y * w + x]
                for (ny in y0..y1) {
                    val nr = ny * w
                    for (nx in x0..x1) {
                        val v = mask[nr + nx]
                        if (v < minVal) minVal = v
                    }
                }
                val center = mask[y * w + x]
                out[y * w + x] = center * (1f - blend) + minVal * blend
            }
        }
        return out
    }

    private fun softGaussianSmoothMask(mask: FloatArray, w: Int, h: Int): FloatArray {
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
                        val wt = if (nx == x && ny == y) 4f else if (nx == x || ny == y) 2f else 1f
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
