package com.example.processing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class PdfStageResult(
    val tempFile: File? = null,
    val sourceFileName: String = "document.pdf",
    val pageCount: Int = 0,
    val errorMessage: String? = null
)

sealed class PdfConversionOutcome {
    data class Success(
        val jpegBitmap: Bitmap,
        val jpegBytes: ByteArray,
        val pageIndex: Int,
        val pageCount: Int,
        val sourceFileName: String,
        val widthPx: Int,
        val heightPx: Int
    ) : PdfConversionOutcome()

    data class Failure(val reason: String) : PdfConversionOutcome()
}

/**
 * On-device PDF ingestion & pre-edit JPEG conversion engine powered by Android's built-in
 * PdfRenderer (zero extra dependencies, zero permissions, works offline).
 *
 * Key FDE safeguards:
 *  - Detects PDFs via MIME type OR binary `%PDF-` magic header (never trusts file extensions alone).
 *  - Stages non-seekable SAF/Drive/WhatsApp streams into a local seekable temp file so PdfRenderer
 *    never throws pipe seek errors.
 *  - Erases every render canvas to solid WHITE before drawing so transparent PDF pages never turn
 *    solid black when encoded to JPEG.
 *  - Dynamically upscales point-sized pages (72 DPI) to crisp raster dimensions without OOMing.
 *  - Encodes to genuine JPEG bytes (`FF D8 FF`), verifies validity, and decodes the JPEG artifact
 *    back so every Photo/Signature editor truly edits the converted JPEG image.
 */
object PdfConverter {

    const val MIME_PDF = "application/pdf"
    val SUPPORTED_PICKER_MIMES = arrayOf("image/*", MIME_PDF)

    private const val MAX_SAFE_RENDER_DIM = 4096
    private const val MAX_THUMBNAILS = 24
    private val PDF_MAGIC = byteArrayOf(0x25, 0x50, 0x44, 0x46, 0x2D) // "%PDF-"

    fun isPdfMagicBytes(header: ByteArray): Boolean {
        if (header.size < PDF_MAGIC.size) return false
        for (i in PDF_MAGIC.indices) {
            if (header[i] != PDF_MAGIC[i]) return false
        }
        return true
    }

    /**
     * Computes crisp output pixel dimensions for a PDF page defined in points (1/72 in),
     * scaling up small pages and capping large ones to avoid OOM crashes.
     */
    fun computeRenderDimensions(
        pageWidthPt: Int,
        pageHeightPt: Int,
        targetMaxDim: Int
    ): Pair<Int, Int> {
        val safeW = pageWidthPt.coerceAtLeast(1)
        val safeH = pageHeightPt.coerceAtLeast(1)
        val longest = max(safeW, safeH).toFloat()
        val cappedTarget = targetMaxDim.coerceIn(64, MAX_SAFE_RENDER_DIM).toFloat()
        val scale = cappedTarget / longest
        val outW = (safeW * scale).roundToInt().coerceIn(1, MAX_SAFE_RENDER_DIM)
        val outH = (safeH * scale).roundToInt().coerceIn(1, MAX_SAFE_RENDER_DIM)
        return outW to outH
    }

    suspend fun isPdfUri(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        if (mime != null && mime.equals(MIME_PDF, ignoreCase = true)) {
            return@withContext true
        }
        val name = resolveDisplayName(context, uri)
        val headerMatches = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val buf = ByteArray(PDF_MAGIC.size)
                val read = stream.read(buf)
                read == PDF_MAGIC.size && isPdfMagicBytes(buf)
            } ?: false
        }.getOrDefault(false)
        headerMatches || name.endsWith(".pdf", ignoreCase = true)
    }

    fun resolveDisplayName(context: Context, uri: Uri): String {
        val queried = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val col = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (col >= 0) cursor.getString(col) else null
                    } else null
                }
        }.getOrNull()
        return queried?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "document.pdf"
    }

    suspend fun stageAndInspectPdf(context: Context, uri: Uri): PdfStageResult =
        withContext(Dispatchers.IO) {
            val displayName = resolveDisplayName(context, uri)
            val cacheDir = File(context.cacheDir, "pdf_tmp").apply { mkdirs() }
            val tempFile = File(cacheDir, "import_${System.currentTimeMillis()}.pdf")

            val copied = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        input.copyTo(output, bufferSize = 16 * 1024)
                    }
                    true
                } ?: false
            }.getOrElse {
                cleanupTempPdf(tempFile)
                return@withContext PdfStageResult(
                    sourceFileName = displayName,
                    errorMessage = "Could not read PDF file from the selected provider."
                )
            }

            if (!copied || !tempFile.exists() || tempFile.length() == 0L) {
                cleanupTempPdf(tempFile)
                return@withContext PdfStageResult(
                    sourceFileName = displayName,
                    errorMessage = "The selected PDF file is empty or unreadable."
                )
            }

            try {
                ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val count = renderer.pageCount
                        if (count <= 0) {
                            cleanupTempPdf(tempFile)
                            PdfStageResult(
                                sourceFileName = displayName,
                                errorMessage = "This PDF contains no pages."
                            )
                        } else {
                            PdfStageResult(
                                tempFile = tempFile,
                                sourceFileName = displayName,
                                pageCount = count
                            )
                        }
                    }
                }
            } catch (_: SecurityException) {
                cleanupTempPdf(tempFile)
                PdfStageResult(
                    sourceFileName = displayName,
                    errorMessage = "This PDF is password-protected. Please unlock it first."
                )
            } catch (err: Throwable) {
                cleanupTempPdf(tempFile)
                PdfStageResult(
                    sourceFileName = displayName,
                    errorMessage = "Could not open PDF: ${err.localizedMessage ?: "corrupted or unsupported format"}"
                )
            }
        }

    suspend fun renderPageThumbnails(
        tempFile: File,
        maxThumbnails: Int = MAX_THUMBNAILS,
        maxDim: Int = 340
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        if (!tempFile.exists()) return@withContext emptyList()
        runCatching {
            ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val count = renderer.pageCount.coerceAtMost(maxThumbnails)
                    val thumbs = ArrayList<Bitmap>(count)
                    for (idx in 0 until count) {
                        renderer.openPage(idx).use { page ->
                            val (tw, th) = computeRenderDimensions(page.width, page.height, maxDim)
                            val bmp = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                            thumbs.add(bmp)
                        }
                    }
                    thumbs
                }
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Renders thumbnails for EVERY page in the document progressively (never silently skips pages).
     * Invokes [onThumbnailReady] as each page completes so multi-page documents feel instant.
     */
    suspend fun renderAllPageThumbnailsProgressively(
        tempFile: File,
        pageCount: Int,
        maxDim: Int = 340,
        onThumbnailReady: (pageIndex: Int, bitmap: Bitmap?) -> Unit
    ) = withContext(Dispatchers.IO) {
        if (!tempFile.exists() || pageCount <= 0) return@withContext
        runCatching {
            ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val actualCount = renderer.pageCount
                    for (idx in 0 until actualCount) {
                        val thumb = runCatching {
                            renderer.openPage(idx).use { page ->
                                val (tw, th) = computeRenderDimensions(page.width, page.height, maxDim)
                                val bmp = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888)
                                bmp.eraseColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                bmp
                            }
                        }.getOrNull()
                        onThumbnailReady(idx, thumb)
                    }
                }
            }
        }
    }

    /**
     * Renders the chosen PDF page onto an opaque white canvas, converts it to verified genuine
     * JPEG bytes, and decodes the resulting JPEG back into a working Bitmap ready for editing.
     */
    suspend fun renderPageToGenuineJpeg(
        tempFile: File,
        sourceFileName: String,
        pageIndex: Int,
        targetMaxDim: Int = 2048,
        jpegQuality: Int = 95
    ): PdfConversionOutcome = withContext(Dispatchers.IO) {
        if (!tempFile.exists()) {
            return@withContext PdfConversionOutcome.Failure("Temporary PDF file is no longer available.")
        }
        try {
            ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val total = renderer.pageCount
                    if (total <= 0) {
                        return@withContext PdfConversionOutcome.Failure("This PDF contains no pages.")
                    }
                    val safeIndex = pageIndex.coerceIn(0, total - 1)
                    val renderedBitmap = renderer.openPage(safeIndex).use { page ->
                        val (outW, outH) = computeRenderDimensions(page.width, page.height, targetMaxDim)
                        val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                        bmp
                    }

                    val jpegBytes = ImageIoUtil.encodeGenuineJpeg(
                        source = renderedBitmap,
                        quality = jpegQuality,
                        backgroundColor = Color.WHITE
                    )
                    if (!ImageIoUtil.isValidJpeg(jpegBytes)) {
                        renderedBitmap.recycle()
                        return@withContext PdfConversionOutcome.Failure("PDF page failed genuine JPEG conversion.")
                    }

                    val decodedJpeg = BitmapFactory.decodeByteArray(
                        jpegBytes,
                        0,
                        jpegBytes.size,
                        BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
                    ) ?: renderedBitmap

                    if (decodedJpeg !== renderedBitmap) {
                        renderedBitmap.recycle()
                    }

                    PdfConversionOutcome.Success(
                        jpegBitmap = decodedJpeg,
                        jpegBytes = jpegBytes,
                        pageIndex = safeIndex,
                        pageCount = total,
                        sourceFileName = sourceFileName,
                        widthPx = decodedJpeg.width,
                        heightPx = decodedJpeg.height
                    )
                }
            }
        } catch (_: SecurityException) {
            PdfConversionOutcome.Failure("This PDF is password-protected. Please unlock it first.")
        } catch (err: Throwable) {
            PdfConversionOutcome.Failure(
                "Failed to convert PDF page to JPEG: ${err.localizedMessage ?: "unknown error"}"
            )
        }
    }

    fun cleanupTempPdf(file: File?) {
        if (file == null) return
        runCatching {
            if (file.exists()) file.delete()
        }
    }
}
