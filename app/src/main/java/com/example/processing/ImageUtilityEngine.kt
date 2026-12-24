package com.example.processing

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

enum class UtilityToolType(
    val title: String,
    val subtitle: String,
    val badge: String
) {
    JPG_TO_PDF("JPG to PDF", "Convert images back into PDF", "PDF"),
    COMPRESS_JPG("Compress JPG", "Reduce image file size", "KB"),
    RESIZE_IMAGE("Resize Image", "Set custom dimensions", "PX"),
    IMAGE_TO_PNG("Image to PNG", "Convert JPG into PNG", "PNG"),
    MERGE_IMAGES("Merge Images", "Combine multiple images", "JOIN"),
    CROP_IMAGE("Crop Image", "Crop converted images", "CROP"),
    FREE_CROP("Free Crop", "Drag corners, edges & move freely", "FREE")
}

data class PdfBuildResult(
    val file: File,
    val sizeBytes: Long,
    val pageCount: Int
)

/**
 * Pure on-device utility processing engine backing the 6 post-conversion tools on the
 * PDF to JPG Result Screen (no external uploads, zero extra dependencies).
 */
object ImageUtilityEngine {

    const val MIME_PNG = "image/png"
    const val MIME_PDF = "application/pdf"

    fun isValidPng(bytes: ByteArray): Boolean {
        if (bytes.size < 8) return false
        return (bytes[0].toInt() and 0xFF) == 0x89 &&
            (bytes[1].toInt() and 0xFF) == 0x50 &&
            (bytes[2].toInt() and 0xFF) == 0x4E &&
            (bytes[3].toInt() and 0xFF) == 0x47
    }

    fun compressJpeg(source: Bitmap, quality: Int): ByteArray {
        return ImageIoUtil.encodeGenuineJpeg(
            source = source,
            quality = quality.coerceIn(5, 100),
            backgroundColor = Color.WHITE
        )
    }

    fun resizeCustom(source: Bitmap, targetWidth: Int, targetHeight: Int): Bitmap {
        val w = targetWidth.coerceIn(16, 4096)
        val h = targetHeight.coerceIn(16, 4096)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, null, Rect(0, 0, w, h), paint)
        return out
    }

    fun encodePng(source: Bitmap): ByteArray {
        val out = ByteArrayOutputStream()
        source.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }

    fun mergeBitmaps(
        sources: List<Bitmap>,
        vertical: Boolean = true,
        spacingPx: Int = 16,
        maxLongSide: Int = 2400
    ): Bitmap {
        require(sources.isNotEmpty()) { "At least one image is required to merge." }
        if (sources.size == 1) return sources.first().copy(Bitmap.Config.ARGB_8888, false)

        val safeSpacing = spacingPx.coerceIn(0, 120)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val rawW: Int
        val rawH: Int
        if (vertical) {
            rawW = sources.maxOf { it.width }
            rawH = sources.sumOf {
                ((it.height.toFloat() / it.width.coerceAtLeast(1)) * rawW).roundToInt()
            } + safeSpacing * (sources.size - 1)
        } else {
            rawH = sources.maxOf { it.height }
            rawW = sources.sumOf {
                ((it.width.toFloat() / it.height.coerceAtLeast(1)) * rawH).roundToInt()
            } + safeSpacing * (sources.size - 1)
        }

        val scale = (maxLongSide.toFloat() / max(rawW, rawH).coerceAtLeast(1)).coerceAtMost(1f)
        val outW = (rawW * scale).roundToInt().coerceAtLeast(1)
        val outH = (rawH * scale).roundToInt().coerceAtLeast(1)
        val outSpacing = (safeSpacing * scale).roundToInt()

        val result = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawColor(Color.WHITE)

        var cursor = 0
        sources.forEach { bmp ->
            if (vertical) {
                val drawH = ((bmp.height.toFloat() / bmp.width.coerceAtLeast(1)) * outW)
                    .roundToInt()
                    .coerceAtLeast(1)
                canvas.drawBitmap(bmp, null, Rect(0, cursor, outW, (cursor + drawH).coerceAtMost(outH)), paint)
                cursor += drawH + outSpacing
            } else {
                val drawW = ((bmp.width.toFloat() / bmp.height.coerceAtLeast(1)) * outH)
                    .roundToInt()
                    .coerceAtLeast(1)
                canvas.drawBitmap(bmp, null, Rect(cursor, 0, (cursor + drawW).coerceAtMost(outW), outH), paint)
                cursor += drawW + outSpacing
            }
        }
        return result
    }

    fun cropNormalized(source: Bitmap, rect: NormalizedCropRect): Bitmap {
        val left = (rect.left.coerceIn(0f, 0.92f) * source.width).roundToInt().coerceIn(0, source.width - 1)
        val top = (rect.top.coerceIn(0f, 0.92f) * source.height).roundToInt().coerceIn(0, source.height - 1)
        val right = (rect.right.coerceIn(rect.left + 0.06f, 1f) * source.width).roundToInt()
            .coerceIn(left + 1, source.width)
        val bottom = (rect.bottom.coerceIn(rect.top + 0.06f, 1f) * source.height).roundToInt()
            .coerceIn(top + 1, source.height)
        return Bitmap.createBitmap(source, left, top, right - left, bottom - top)
    }

    fun rotateBitmap90(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val srcPixels = IntArray(w * h)
        val dstPixels = IntArray(w * h)
        source.getPixels(srcPixels, 0, w, 0, 0, w, h)
        for (y in 0 until h) {
            val rowOff = y * w
            val dstX = h - 1 - y
            for (x in 0 until w) {
                dstPixels[x * h + dstX] = srcPixels[rowOff + x]
            }
        }
        return Bitmap.createBitmap(dstPixels, h, w, Bitmap.Config.ARGB_8888)
    }

    fun flipBitmapHorizontal(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val srcPixels = IntArray(w * h)
        val dstPixels = IntArray(w * h)
        source.getPixels(srcPixels, 0, w, 0, 0, w, h)
        for (y in 0 until h) {
            val rowOff = y * w
            for (x in 0 until w) {
                dstPixels[rowOff + (w - 1 - x)] = srcPixels[rowOff + x]
            }
        }
        return Bitmap.createBitmap(dstPixels, w, h, Bitmap.Config.ARGB_8888)
    }

    fun flipBitmapVertical(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val srcPixels = IntArray(w * h)
        val dstPixels = IntArray(w * h)
        source.getPixels(srcPixels, 0, w, 0, 0, w, h)
        for (y in 0 until h) {
            val srcOff = y * w
            val dstOff = (h - 1 - y) * w
            System.arraycopy(srcPixels, srcOff, dstPixels, dstOff, w)
        }
        return Bitmap.createBitmap(dstPixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Formats the live crop box ratio label shown on the interactive Free Crop overlay
     * (snapping cleanly to standard ratios like 5:7, 9:16, 4:5, 1:1 just like native gallery editors).
     */
    fun formatCropRatioLabel(widthPx: Int, heightPx: Int): String {
        if (widthPx <= 0 || heightPx <= 0) return "Free"
        val r = widthPx.toFloat() / heightPx.toFloat()
        val presets = listOf(
            1f / 1f to "1:1",
            4f / 5f to "4:5",
            5f / 4f to "5:4",
            5f / 7f to "5:7",
            7f / 5f to "7:5",
            3f / 4f to "3:4",
            4f / 3f to "4:3",
            2f / 3f to "2:3",
            3f / 2f to "3:2",
            9f / 16f to "9:16",
            16f / 9f to "16:9",
            10f / 16f to "10:16",
            16f / 10f to "16:10"
        )
        for ((presetVal, label) in presets) {
            if (kotlin.math.abs(r - presetVal) / presetVal <= 0.03f) {
                return label
            }
        }
        return "${widthPx}×${heightPx}"
    }

    /**
     * Fits a centered normalized crop rectangle inside the image matching [targetRatio] (w / h).
     */
    fun fitAspectCropRect(imgWidth: Int, imgHeight: Int, targetRatio: Float): NormalizedCropRect {
        if (imgWidth <= 0 || imgHeight <= 0 || targetRatio <= 0f) {
            return NormalizedCropRect(0f, 0f, 1f, 1f)
        }
        val imgRatio = imgWidth.toFloat() / imgHeight.toFloat()
        return if (imgRatio > targetRatio) {
            val normW = (targetRatio / imgRatio).coerceIn(0.12f, 1f)
            val left = (1f - normW) / 2f
            NormalizedCropRect(left = left, top = 0f, right = left + normW, bottom = 1f)
        } else {
            val normH = (imgRatio / targetRatio).coerceIn(0.12f, 1f)
            val top = (1f - normH) / 2f
            NormalizedCropRect(left = 0f, top = top, right = 1f, bottom = top + normH)
        }
    }

    /**
     * Generates a genuine multi-page PDF document from one or more bitmaps using Android's
     * built-in PdfDocument API, preserving every image's natural aspect ratio on white pages.
     */
    suspend fun buildPdfFromBitmaps(
        sources: List<Bitmap>,
        outputFile: File
    ): PdfBuildResult = withContext(Dispatchers.IO) {
        require(sources.isNotEmpty()) { "At least one image is required to create a PDF." }
        outputFile.parentFile?.mkdirs()
        val pdfDoc = PdfDocument()
        try {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            sources.forEachIndexed { idx, bmp ->
                val pageW = bmp.width.coerceIn(200, 2400)
                val pageH = bmp.height.coerceIn(200, 2400)
                val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, idx + 1).create()
                val page = pdfDoc.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                val scale = minOf(pageW.toFloat() / bmp.width, pageH.toFloat() / bmp.height)
                val dw = (bmp.width * scale).roundToInt()
                val dh = (bmp.height * scale).roundToInt()
                val left = (pageW - dw) / 2
                val top = (pageH - dh) / 2
                canvas.drawBitmap(bmp, null, Rect(left, top, left + dw, top + dh), paint)
                pdfDoc.finishPage(page)
            }
            FileOutputStream(outputFile).use { fos ->
                pdfDoc.writeTo(fos)
                fos.flush()
            }
        } finally {
            pdfDoc.close()
        }
        PdfBuildResult(
            file = outputFile,
            sizeBytes = outputFile.length(),
            pageCount = sources.size
        )
    }

    /**
     * Saves PNG or PDF bytes cleanly via zero-permission MediaStore (Downloads/DL Resize on API 29+).
     */
    suspend fun saveDocumentToDevice(
        context: Context,
        bytes: ByteArray,
        fileName: String,
        mimeType: String
    ): Uri? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/DL Resize")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext null
                resolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: return@withContext null
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri
            } else {
                val exportDir = File(context.filesDir, "exports").apply { mkdirs() }
                val file = File(exportDir, fileName)
                file.writeBytes(bytes)
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
        }.getOrNull()
    }
}
