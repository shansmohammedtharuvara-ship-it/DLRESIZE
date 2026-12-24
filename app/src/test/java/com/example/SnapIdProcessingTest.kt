package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.example.processing.CompressionResult
import com.example.processing.EnhancementParams
import com.example.processing.ExactSizeCompressor
import com.example.processing.ImageEnhancer
import com.example.processing.ImageIoUtil
import com.example.processing.PassportFramingDetector
import com.example.processing.PdfConverter
import com.example.processing.SignatureProcessor
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SnapIdProcessingTest {

    @Test
    fun photoResizeAndCompression_producesGenuineJpeg420x525StrictlyUnder19Kb() {
        val src = Bitmap.createBitmap(1000, 1200, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(src)
        canvas.drawColor(Color.parseColor("#0047AB"))
        val paint = Paint().apply { color = Color.parseColor("#E0AC69") }
        canvas.drawCircle(500f, 480f, 200f, paint)

        val resized = ExactSizeCompressor.resizePhotoExact(src)
        assertEquals(420, resized.width)
        assertEquals(525, resized.height)

        val result = ExactSizeCompressor.compressStrictlyUnderLimit(resized)
        assertTrue("Expected Success compression result", result is CompressionResult.Success)
        val success = result as CompressionResult.Success
        assertEquals(420, success.widthPx)
        assertEquals(525, success.heightPx)
        assertEquals(19 * 1024, ExactSizeCompressor.STRICT_MAX_BYTES)
        assertTrue(
            "Output must be strictly < 19456 bytes, got ${success.sizeBytes}",
            success.sizeBytes < ExactSizeCompressor.STRICT_MAX_BYTES
        )
        assertTrue("Output must be genuine JPEG bytes", ImageIoUtil.isValidJpeg(success.bytes))
    }

    @Test
    fun signatureResizeAndCompression_producesGenuineJpeg512x128StrictlyUnder19Kb() {
        val src = Bitmap.createBitmap(600, 200, Bitmap.Config.ARGB_8888)
        src.eraseColor(Color.TRANSPARENT)
        for (x in 80..520) {
            src.setPixel(x, 100, Color.parseColor("#112255"))
            src.setPixel(x, 101, Color.parseColor("#112255"))
        }

        val opaque = ImageIoUtil.flattenToSolidBackground(src, Color.WHITE)
        val resized = ExactSizeCompressor.resizeSignatureExact(opaque)
        assertEquals(512, resized.width)
        assertEquals(128, resized.height)

        val result = ExactSizeCompressor.compressStrictlyUnderLimit(resized)
        assertTrue(result is CompressionResult.Success)
        val success = result as CompressionResult.Success
        assertEquals(512, success.widthPx)
        assertEquals(128, success.heightPx)
        assertTrue(success.sizeBytes < ExactSizeCompressor.STRICT_MAX_BYTES)
        assertTrue("Signature output must be genuine JPEG bytes", ImageIoUtil.isValidJpeg(success.bytes))
    }

    @Test
    fun signatureCrop_exportsGenuineJpegAfterFlatteningTransparency() = runTest {
        val src = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
        src.eraseColor(Color.WHITE)
        for (x in 120..280) {
            val y = 130 + ((x - 120) * 40) / 160
            for (dy in -2..2) {
                src.setPixel(x, (y + dy).coerceIn(0, 299), Color.BLACK)
            }
        }

        val detection = SignatureProcessor.detectSignatureBounds(src)
        assertTrue("Left margin should be cropped (got ${detection.cropRect.left})", detection.cropRect.left > 0.15f)
        assertTrue("Right margin should be cropped (got ${detection.cropRect.right})", detection.cropRect.right < 0.85f)
        assertTrue("Top margin should be cropped (got ${detection.cropRect.top})", detection.cropRect.top > 0.25f)
        assertTrue("Bottom margin should be cropped (got ${detection.cropRect.bottom})", detection.cropRect.bottom < 0.75f)

        val cropped = SignatureProcessor.cropSignature(src, detection.cropRect, cleanPaperBackground = false)
        val jpegBytes = ImageIoUtil.encodeGenuineJpeg(cropped, quality = 94, backgroundColor = Color.WHITE)
        assertTrue("Cropped signature must be valid JPEG", ImageIoUtil.isValidJpeg(jpegBytes))
    }

    @Test
    fun jpegValidator_rejectsFakeNonJpegBytes() {
        val fakeBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) // PNG header
        assertFalse("PNG header must not pass JPEG check", ImageIoUtil.isValidJpeg(fakeBytes))
    }

    @Test
    fun uniqueJpegFilename_alwaysEndsWithJpgAndAvoidsCollisions() {
        val a = ImageIoUtil.buildUniqueJpegFileName("DLResize_Photo_420x525")
        val b = ImageIoUtil.buildUniqueJpegFileName("DLResize_Photo_420x525")
        assertTrue(a.endsWith(".jpg"))
        assertTrue(b.endsWith(".jpg"))
        assertTrue("Filenames must be unique", a != b)
    }

    @Test
    fun passportManualAdjustment_staysWithinNormalizedBounds() {
        val base = PassportFramingDetector.defaultCenteredPassportCrop(1000, 1500)
        val adjusted = PassportFramingDetector.applyManualAdjustment(
            base = base,
            imgW = 1000,
            imgH = 1500,
            zoom = 1.5f,
            offsetXNorm = 0.9f,
            offsetYNorm = -0.9f
        )
        assertTrue(adjusted.left >= 0f && adjusted.right <= 1f)
        assertTrue(adjusted.top >= 0f && adjusted.bottom <= 1f)
        assertTrue(adjusted.width > 0f && adjusted.height > 0f)
    }

    @Test
    fun enhancement_brightnessAndLightBalancePreserveContrastAnchors() = runTest {
        val src = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888)
        for (y in 0 until 24) {
            for (x in 0 until 24) {
                val color = when {
                    x < 8 -> Color.BLACK
                    x < 16 -> Color.rgb(120, 120, 120)
                    else -> Color.WHITE
                }
                src.setPixel(x, y, color)
            }
        }

        val enhanced = ImageEnhancer.enhance(
            src,
            EnhancementParams(
                exposure = 0.2f,
                lightBalance = 18f,
                brightness = 28f,
                contrast = 0f,
                sharpness = 0f,
                naturalSkinTone = false,
                lightingCorrection = false,
                colorCorrection = false
            )
        )

        val darkLum = Color.red(enhanced.getPixel(4, 12))
        val midLum = Color.red(enhanced.getPixel(12, 12))
        val brightLum = Color.red(enhanced.getPixel(20, 12))

        assertTrue("Deep black anchor should stay dark (got $darkLum)", darkLum <= 12)
        assertTrue("Midtone should brighten significantly (got $midLum)", midLum > 140)
        assertTrue("Bright white anchor should stay crisp (got $brightLum)", brightLum >= 245)
    }

    @Test
    fun pdfMagicBytes_detectsPdfAndRejectsImages() {
        val pdfHeader = byteArrayOf(0x25, 0x50, 0x44, 0x46, 0x2D, 0x31, 0x2E, 0x37) // "%PDF-1.7"
        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val jpgHeader = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())

        assertTrue("Valid PDF header must be detected", PdfConverter.isPdfMagicBytes(pdfHeader))
        assertFalse("PNG header must not be detected as PDF", PdfConverter.isPdfMagicBytes(pngHeader))
        assertFalse("JPEG header must not be detected as PDF", PdfConverter.isPdfMagicBytes(jpgHeader))
    }

    @Test
    fun pdfRenderDimensions_upscaleA4CrisplyAndPreserveAspect() {
        // Standard A4 in points (72 DPI): 595 x 842
        val (w, h) = PdfConverter.computeRenderDimensions(595, 842, targetMaxDim = 1600)
        assertEquals(1600, h)
        assertTrue("Width should preserve A4 ratio ~1131 (got $w)", w in 1125..1136)

        val (capW, capH) = PdfConverter.computeRenderDimensions(10000, 5000, targetMaxDim = 8000)
        assertEquals(4096, capW)
        assertEquals(2048, capH)
    }
}
