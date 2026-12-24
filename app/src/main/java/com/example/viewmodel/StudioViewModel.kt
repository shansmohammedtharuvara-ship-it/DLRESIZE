package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.AppLogEntity
import com.example.data.AppRepository
import com.example.data.JobStatus
import com.example.data.ProcessingJobEntity
import com.example.data.StorageStats
import com.example.data.ThemePreferencesEntity
import com.example.data.WorkflowType
import com.example.processing.BackgroundMatchParams
import com.example.processing.BackgroundRemover
import com.example.processing.CompressionResult
import com.example.processing.EnhancementParams
import com.example.processing.ExactSizeCompressor
import com.example.processing.ImageEnhancer
import com.example.processing.ImageIoUtil
import com.example.processing.ImageUtilityEngine
import com.example.processing.NormalizedCropRect
import com.example.processing.PassportFramingDetector
import com.example.processing.PdfConversionOutcome
import com.example.processing.PdfConverter
import com.example.processing.SignatureProcessor
import com.example.processing.UtilityToolType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class ImportTarget {
    PHOTO_RESIZER,
    PHOTO_EDITING,
    PASSPORT_EDITOR,
    SIGNATURE_CROP,
    SIGNATURE_RESIZER,
    PDF_TO_JPG
}

enum class PdfRenderPreset(val label: String, val shortLabel: String, val maxDim: Int, val jpegQuality: Int) {
    STANDARD("Standard (1440 px • Q92)", "1440 px", 1440, 92),
    READABLE("Readable HD (2048 px • Q95)", "2048 px", 2048, 95),
    HIGH_PRINT("High Print (2800 px • Q97)", "2800 px", 2800, 97)
}

enum class PdfPageStatus {
    PENDING,
    CONVERTING,
    READY,
    FAILED
}

data class PdfPageItemState(
    val pageIndex: Int,
    val selected: Boolean = true,
    val thumbnail: Bitmap? = null,
    val status: PdfPageStatus = PdfPageStatus.PENDING,
    val errorMessage: String? = null,
    val convertedBitmap: Bitmap? = null,
    val jpegBytes: ByteArray? = null,
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val exportFile: File? = null,
    val exportFileName: String? = null
)

data class PdfToJpgState(
    val tempPdfFile: File? = null,
    val sourceFileName: String = "",
    val pageCount: Int = 0,
    val pages: List<PdfPageItemState> = emptyList(),
    val renderPreset: PdfRenderPreset = PdfRenderPreset.READABLE,
    val isLoadingDocument: Boolean = false,
    val isLoadingPreviews: Boolean = false,
    val isConverting: Boolean = false,
    val conversionCompletedCount: Int = 0,
    val conversionTotalCount: Int = 0,
    val previewPageIndex: Int? = null,
    val statusMessage: String = "",
    val errorMessage: String? = null
)

data class PendingPdfSelection(
    val tempFile: File,
    val sourceFileName: String,
    val pageCount: Int,
    val target: ImportTarget,
    val thumbnails: List<Bitmap> = emptyList(),
    val isLoadingThumbnails: Boolean = true
)

data class SimpleResizeState(
    val sourceBitmap: Bitmap? = null,
    val outputBitmap: Bitmap? = null,
    val outputBytes: ByteArray? = null,
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val qualityUsed: Int = 0,
    val smoothingApplied: Boolean = false,
    val isUnderLimit: Boolean = false,
    val isProcessing: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
    val exportFile: File? = null,
    val exportFileName: String? = null,
    val savedUri: Uri? = null,
    val preserveAspectFit: Boolean = true
)

data class PassportWorkbenchState(
    val originalBitmap: Bitmap? = null,
    val compositedBitmap: Bitmap? = null,
    val maskData: FloatArray? = null,
    val maskWidth: Int = 0,
    val maskHeight: Int = 0,
    val baseAutoCrop: NormalizedCropRect? = null,
    val activeCrop: NormalizedCropRect? = null,
    val previewCroppedBitmap: Bitmap? = null,
    val finalOutputBitmap: Bitmap? = null,
    val finalOutputBytes: ByteArray? = null,
    val finalQuality: Int = 0,
    val isUnderLimit: Boolean = false,
    val backgroundColor: Int = BackgroundRemover.STANDARD_ROYAL_BLUE,
    val removeBackground: Boolean = true,
    val bgMatch: BackgroundMatchParams = BackgroundMatchParams(),
    val zoom: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val showGrid: Boolean = true,
    val showBefore: Boolean = false,
    val enhancement: EnhancementParams = EnhancementParams(),
    val enforceStrict19Kb: Boolean = true,
    val detectionSummary: String = "",
    val isProcessing: Boolean = false,
    val isExporting: Boolean = false,
    val errorMessage: String? = null,
    val exportFile: File? = null,
    val exportFileName: String? = null,
    val savedUri: Uri? = null
)

data class SignatureCropState(
    val originalBitmap: Bitmap? = null,
    val cropRect: NormalizedCropRect = NormalizedCropRect(0.05f, 0.2f, 0.95f, 0.8f),
    val croppedBitmap: Bitmap? = null,
    val croppedJpegBytes: ByteArray? = null,
    val cleanPaper: Boolean = true,
    val detectionSummary: String = "",
    val isProcessing: Boolean = false,
    val errorMessage: String? = null,
    val exportFile: File? = null,
    val exportFileName: String? = null,
    val savedUri: Uri? = null
)

data class UtilityToolState(
    val tool: UtilityToolType = UtilityToolType.COMPRESS_JPG,
    val sourceImages: List<Bitmap> = emptyList(),
    val previewBitmap: Bitmap? = null,
    val outputBytes: ByteArray? = null,
    val outputFile: File? = null,
    val outputFileName: String? = null,
    val outputMimeType: String = ImageIoUtil.MIME_JPEG,
    val outputWidthPx: Int = 0,
    val outputHeightPx: Int = 0,
    val outputSizeBytes: Int = 0,
    val originalSizeBytes: Int = 0,
    val jpegQuality: Int = 82,
    val targetWidthPx: Int = 420,
    val targetHeightPx: Int = 525,
    val lockAspectRatio: Boolean = true,
    val mergeVertical: Boolean = true,
    val mergeSpacingPx: Int = 16,
    val cropRect: NormalizedCropRect = NormalizedCropRect(0f, 0f, 1f, 1f),
    val lockedCropAspect: Float? = null,
    val originalCropBaseBitmap: Bitmap? = null,
    val isProcessing: Boolean = false,
    val errorMessage: String? = null
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getInstance(application)
    val repository = AppRepository(application, database)

    val preferences: StateFlow<ThemePreferencesEntity> = repository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemePreferencesEntity())

    val allJobs: StateFlow<List<ProcessingJobEntity>> = repository.allJobs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totalJobCount: StateFlow<Int> = repository.totalJobCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val verifiedCount: StateFlow<Int> = repository.verifiedCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val recentLogs: StateFlow<List<AppLogEntity>> = repository.recentLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val latestSignatureCrop: StateFlow<ProcessingJobEntity?> = repository.latestSignatureCrop
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _storageStats = MutableStateFlow(StorageStats())
    val storageStats: StateFlow<StorageStats> = _storageStats.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _pendingPdf = MutableStateFlow<PendingPdfSelection?>(null)
    val pendingPdf: StateFlow<PendingPdfSelection?> = _pendingPdf.asStateFlow()

    // Independent state for all 5 image workflows
    private val _photoResizer = MutableStateFlow(SimpleResizeState())
    val photoResizer: StateFlow<SimpleResizeState> = _photoResizer.asStateFlow()

    private val _photoEditing = MutableStateFlow(PassportWorkbenchState(enforceStrict19Kb = false))
    val photoEditing: StateFlow<PassportWorkbenchState> = _photoEditing.asStateFlow()

    private val _signatureCrop = MutableStateFlow(SignatureCropState())
    val signatureCrop: StateFlow<SignatureCropState> = _signatureCrop.asStateFlow()

    private val _signatureResizer = MutableStateFlow(SimpleResizeState())
    val signatureResizer: StateFlow<SimpleResizeState> = _signatureResizer.asStateFlow()

    private val _passportEditor = MutableStateFlow(PassportWorkbenchState(enforceStrict19Kb = true))
    val passportEditor: StateFlow<PassportWorkbenchState> = _passportEditor.asStateFlow()

    private val _pdfToJpg = MutableStateFlow(PdfToJpgState())
    val pdfToJpg: StateFlow<PdfToJpgState> = _pdfToJpg.asStateFlow()

    private val _utilityTool = MutableStateFlow(UtilityToolState())
    val utilityTool: StateFlow<UtilityToolState> = _utilityTool.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureDefaultPreferences()
            val prefs = preferences.value
            _photoEditing.update { it.copy(showGrid = prefs.showGridByDefault) }
            _passportEditor.update { it.copy(showGrid = prefs.showGridByDefault) }
            refreshStorageStats()
            repository.log("INFO", "APP", "DL Resize initialized (local-only JPEG export mode)")
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun postMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun refreshStorageStats() {
        viewModelScope.launch {
            _storageStats.value = repository.getStorageStats()
        }
    }

    private suspend fun persistExportRecord(
        workflowType: WorkflowType,
        prefix: String,
        bytes: ByteArray,
        widthPx: Int,
        heightPx: Int,
        quality: Int,
        isUnderLimit: Boolean,
        status: JobStatus,
        notes: String
    ): File {
        val fileName = ImageIoUtil.buildUniqueJpegFileName(prefix)
        val file = withContext(Dispatchers.IO) {
            ImageIoUtil.savePersistentExport(repository.exportsDir(), fileName, bytes)
        }
        repository.recordJob(
            ProcessingJobEntity(
                workflowType = workflowType.name,
                outputFileName = file.name,
                widthPx = widthPx,
                heightPx = heightPx,
                fileSizeBytes = bytes.size,
                jpegQuality = quality,
                isUnderLimit = isUnderLimit,
                previewPath = file.absolutePath,
                status = status.name,
                notes = notes
            )
        )
        refreshStorageStats()
        return file
    }

    // ------------------------------------------------------------------
    // Preferences & Theme Customization (Persisted in Room SQLite)
    // ------------------------------------------------------------------
    fun updatePreferences(transform: (ThemePreferencesEntity) -> ThemePreferencesEntity) {
        viewModelScope.launch {
            val next = transform(preferences.value)
            repository.savePreferences(next)
        }
    }

    fun resetThemePreferences() {
        viewModelScope.launch {
            repository.savePreferences(ThemePreferencesEntity())
            repository.log("INFO", "SETTINGS", "Reset color scheme and theme preferences to default")
            postMessage("Theme reset to default Lime Leaf palette")
        }
    }

    // ------------------------------------------------------------------
    // Workflow 1: Photo Resizer (420 × 525 px, JPEG strictly < 19 KB)
    // ------------------------------------------------------------------
    // ------------------------------------------------------------------
    // Unified Image & PDF Import (PDFs auto-convert to genuine JPEG first!)
    // ------------------------------------------------------------------
    fun importUriForTarget(uri: Uri, target: ImportTarget) {
        viewModelScope.launch {
            val isPdf = PdfConverter.isPdfUri(getApplication(), uri)
            if (!isPdf) {
                when (target) {
                    ImportTarget.PHOTO_RESIZER -> loadPhotoForResizer(uri)
                    ImportTarget.PHOTO_EDITING -> loadImageForWorkbench(uri, isPassportMode = false)
                    ImportTarget.PASSPORT_EDITOR -> loadImageForWorkbench(uri, isPassportMode = true)
                    ImportTarget.SIGNATURE_CROP -> loadSignatureForCrop(uri)
                    ImportTarget.SIGNATURE_RESIZER -> loadSignatureForResizer(uri)
                    ImportTarget.PDF_TO_JPG -> {
                        val msg = "Please select a PDF file for PDF to JPG conversion."
                        setTargetError(target, msg)
                        postMessage(msg)
                    }
                }
                return@launch
            }

            setTargetProcessing(target, true, "Reading PDF file…")
            val staged = PdfConverter.stageAndInspectPdf(getApplication(), uri)
            val tempFile = staged.tempFile
            if (staged.errorMessage != null || tempFile == null || staged.pageCount <= 0) {
                val msg = staged.errorMessage ?: "Could not open PDF file."
                setTargetError(target, msg)
                repository.log("WARN", "PDF_IMPORT", msg)
                postMessage(msg)
                return@launch
            }

            if (target == ImportTarget.PDF_TO_JPG) {
                loadDocumentIntoPdfToJpg(tempFile, staged.sourceFileName, staged.pageCount)
                return@launch
            }

            if (staged.pageCount == 1) {
                convertAndDispatchPdfPage(
                    tempFile = tempFile,
                    sourceFileName = staged.sourceFileName,
                    pageIndex = 0,
                    target = target
                )
            } else {
                setTargetProcessing(target, false, "")
                _pendingPdf.value = PendingPdfSelection(
                    tempFile = tempFile,
                    sourceFileName = staged.sourceFileName,
                    pageCount = staged.pageCount,
                    target = target,
                    isLoadingThumbnails = true
                )
                val thumbs = PdfConverter.renderPageThumbnails(tempFile)
                _pendingPdf.update { current ->
                    if (current?.tempFile == tempFile) {
                        current.copy(thumbnails = thumbs, isLoadingThumbnails = false)
                    } else {
                        current
                    }
                }
            }
        }
    }

    fun confirmPdfPageSelection(pageIndex: Int) {
        val pending = _pendingPdf.value ?: return
        _pendingPdf.value = null
        viewModelScope.launch {
            convertAndDispatchPdfPage(
                tempFile = pending.tempFile,
                sourceFileName = pending.sourceFileName,
                pageIndex = pageIndex,
                target = pending.target
            )
        }
    }

    fun dismissPendingPdf() {
        val pending = _pendingPdf.value ?: return
        _pendingPdf.value = null
        PdfConverter.cleanupTempPdf(pending.tempFile)
    }

    private suspend fun convertAndDispatchPdfPage(
        tempFile: File,
        sourceFileName: String,
        pageIndex: Int,
        target: ImportTarget
    ) {
        setTargetProcessing(target, true, "Converting PDF page ${pageIndex + 1} to genuine JPEG…")
        val targetMaxDim = when (target) {
            ImportTarget.PDF_TO_JPG -> 2048
            ImportTarget.SIGNATURE_CROP, ImportTarget.SIGNATURE_RESIZER -> 1600
            ImportTarget.PHOTO_EDITING, ImportTarget.PASSPORT_EDITOR -> 1440
            ImportTarget.PHOTO_RESIZER -> ImageIoUtil.MAX_WORKING_DIMENSION
        }
        val outcome = try {
            PdfConverter.renderPageToGenuineJpeg(
                tempFile = tempFile,
                sourceFileName = sourceFileName,
                pageIndex = pageIndex,
                targetMaxDim = targetMaxDim,
                jpegQuality = 95
            )
        } finally {
            PdfConverter.cleanupTempPdf(tempFile)
        }

        when (outcome) {
            is PdfConversionOutcome.Failure -> {
                setTargetError(target, outcome.reason)
                repository.log("ERROR", "PDF_IMPORT", outcome.reason)
                postMessage(outcome.reason)
            }
            is PdfConversionOutcome.Success -> {
                withContext(Dispatchers.IO) {
                    ImageIoUtil.saveTempBytes(
                        repository.tempDir(),
                        "pdf_converted_source_${System.currentTimeMillis()}.jpg",
                        outcome.jpegBytes
                    )
                }
                val pageNote = if (outcome.pageCount > 1) " (page ${outcome.pageIndex + 1}/${outcome.pageCount})" else ""
                repository.log(
                    "INFO",
                    "PDF_IMPORT",
                    "Converted ${outcome.sourceFileName}$pageNote to JPEG ${outcome.widthPx}×${outcome.heightPx} (${outcome.jpegBytes.size} B)"
                )
                postMessage("Converted PDF$pageNote to JPEG before editing")
                when (target) {
                    ImportTarget.PHOTO_RESIZER -> processPhotoResize(outcome.jpegBitmap)
                    ImportTarget.PHOTO_EDITING -> processDecodedForWorkbench(outcome.jpegBitmap, isPassportMode = false)
                    ImportTarget.PASSPORT_EDITOR -> processDecodedForWorkbench(outcome.jpegBitmap, isPassportMode = true)
                    ImportTarget.SIGNATURE_CROP -> processDecodedForSignatureCrop(outcome.jpegBitmap)
                    ImportTarget.SIGNATURE_RESIZER -> processSignatureResize(outcome.jpegBitmap, preserveFit = true)
                    ImportTarget.PDF_TO_JPG -> {
                        loadDocumentIntoPdfToJpg(tempFile, sourceFileName, outcome.pageCount)
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Photo Editing Sub-option: Multi-page PDF to JPG Studio
    // ------------------------------------------------------------------
    fun loadPdfIntoConverter(uri: Uri) {
        viewModelScope.launch {
            PdfConverter.cleanupTempPdf(_pdfToJpg.value.tempPdfFile)
            _pdfToJpg.value = PdfToJpgState(
                isLoadingDocument = true,
                renderPreset = _pdfToJpg.value.renderPreset,
                statusMessage = "Reading PDF structure & verifying pages…"
            )
            if (!PdfConverter.isPdfUri(getApplication(), uri)) {
                val msg = "Selected file is not a valid PDF document. Please choose a .pdf file."
                _pdfToJpg.value = PdfToJpgState(errorMessage = msg)
                postMessage(msg)
                return@launch
            }
            val staged = PdfConverter.stageAndInspectPdf(getApplication(), uri)
            val tempFile = staged.tempFile
            if (staged.errorMessage != null || tempFile == null || staged.pageCount <= 0) {
                val msg = staged.errorMessage ?: "Could not open PDF document."
                _pdfToJpg.value = PdfToJpgState(errorMessage = msg)
                repository.log("WARN", "PDF_TO_JPG", msg)
                postMessage(msg)
                return@launch
            }
            loadDocumentIntoPdfToJpg(tempFile, staged.sourceFileName, staged.pageCount)
        }
    }

    private suspend fun loadDocumentIntoPdfToJpg(
        tempFile: File,
        sourceFileName: String,
        pageCount: Int
    ) {
        val prevPreset = _pdfToJpg.value.renderPreset
        val initialPages = (0 until pageCount).map { idx ->
            PdfPageItemState(pageIndex = idx, selected = true, status = PdfPageStatus.PENDING)
        }
        _pdfToJpg.value = PdfToJpgState(
            tempPdfFile = tempFile,
            sourceFileName = sourceFileName,
            pageCount = pageCount,
            pages = initialPages,
            renderPreset = prevPreset,
            isLoadingDocument = false,
            isLoadingPreviews = true,
            statusMessage = "Loaded $pageCount page${if (pageCount == 1) "" else "s"} — rendering readable previews…"
        )
        repository.log("INFO", "PDF_TO_JPG", "Loaded $sourceFileName ($pageCount pages)")

        PdfConverter.renderAllPageThumbnailsProgressively(
            tempFile = tempFile,
            pageCount = pageCount,
            maxDim = 340
        ) { idx, bmp ->
            _pdfToJpg.update { current ->
                if (current.tempPdfFile != tempFile) return@update current
                val updated = current.pages.map { page ->
                    if (page.pageIndex == idx) page.copy(thumbnail = bmp) else page
                }
                current.copy(pages = updated)
            }
        }

        _pdfToJpg.update { current ->
            if (current.tempPdfFile != tempFile) return@update current
            current.copy(
                isLoadingPreviews = false,
                statusMessage = "Select pages or convert all ${current.pageCount} pages to readable JPG."
            )
        }
    }

    fun togglePdfPageSelected(pageIndex: Int) {
        _pdfToJpg.update { st ->
            st.copy(
                pages = st.pages.map { page ->
                    if (page.pageIndex == pageIndex) page.copy(selected = !page.selected) else page
                }
            )
        }
    }

    fun setAllPdfPagesSelected(selected: Boolean) {
        _pdfToJpg.update { st ->
            st.copy(pages = st.pages.map { it.copy(selected = selected) })
        }
    }

    fun setPdfRenderPreset(preset: PdfRenderPreset) {
        _pdfToJpg.update { it.copy(renderPreset = preset) }
    }

    fun openPdfPagePreview(pageIndex: Int?) {
        _pdfToJpg.update { it.copy(previewPageIndex = pageIndex) }
    }

    fun convertSelectedPdfPages() {
        val st = _pdfToJpg.value
        val targets = st.pages.filter { it.selected }.map { it.pageIndex }
        if (targets.isEmpty()) {
            postMessage("Select at least one PDF page to convert.")
            return
        }
        convertPdfPageIndices(targets)
    }

    fun convertAllPdfPages() {
        val st = _pdfToJpg.value
        val targets = st.pages.map { it.pageIndex }
        if (targets.isEmpty()) return
        _pdfToJpg.update { cur -> cur.copy(pages = cur.pages.map { it.copy(selected = true) }) }
        convertPdfPageIndices(targets)
    }

    private fun convertPdfPageIndices(indices: List<Int>) {
        val initial = _pdfToJpg.value
        val tempFile = initial.tempPdfFile ?: run {
            postMessage("No PDF loaded. Please select a PDF file first.")
            return
        }
        if (!tempFile.exists()) {
            postMessage("Temporary PDF file is no longer available. Please re-select the PDF.")
            return
        }
        if (initial.isConverting) return

        val preset = initial.renderPreset
        val sourceName = initial.sourceFileName

        viewModelScope.launch {
            _pdfToJpg.update {
                it.copy(
                    isConverting = true,
                    conversionCompletedCount = 0,
                    conversionTotalCount = indices.size,
                    errorMessage = null,
                    statusMessage = "Converting ${indices.size} page${if (indices.size == 1) "" else "s"} to readable JPEG…"
                )
            }

            var successCount = 0
            var failCount = 0

            indices.forEachIndexed { stepIdx, pageIdx ->
                _pdfToJpg.update { cur ->
                    cur.copy(
                        statusMessage = "Converting page ${pageIdx + 1} (${stepIdx + 1} of ${indices.size})…",
                        pages = cur.pages.map { p ->
                            if (p.pageIndex == pageIdx) {
                                p.copy(status = PdfPageStatus.CONVERTING, errorMessage = null)
                            } else p
                        }
                    )
                }

                val outcome = PdfConverter.renderPageToGenuineJpeg(
                    tempFile = tempFile,
                    sourceFileName = sourceName,
                    pageIndex = pageIdx,
                    targetMaxDim = preset.maxDim,
                    jpegQuality = preset.jpegQuality
                )

                when (outcome) {
                    is PdfConversionOutcome.Success -> {
                        val exportedFile = persistExportRecord(
                            workflowType = WorkflowType.PHOTO_EDITING,
                            prefix = "DLResize_PDFtoJPG_p${pageIdx + 1}",
                            bytes = outcome.jpegBytes,
                            widthPx = outcome.widthPx,
                            heightPx = outcome.heightPx,
                            quality = preset.jpegQuality,
                            isUnderLimit = outcome.jpegBytes.size < ExactSizeCompressor.STRICT_MAX_BYTES,
                            status = JobStatus.VERIFIED,
                            notes = "PDF to JPG • $sourceName (Page ${pageIdx + 1}/${initial.pageCount} • ${preset.shortLabel} Q${preset.jpegQuality})"
                        )
                        successCount++
                        _pdfToJpg.update { cur ->
                            cur.copy(
                                conversionCompletedCount = stepIdx + 1,
                                pages = cur.pages.map { p ->
                                    if (p.pageIndex == pageIdx) {
                                        p.copy(
                                            status = PdfPageStatus.READY,
                                            errorMessage = null,
                                            convertedBitmap = outcome.jpegBitmap,
                                            jpegBytes = outcome.jpegBytes,
                                            widthPx = outcome.widthPx,
                                            heightPx = outcome.heightPx,
                                            exportFile = exportedFile,
                                            exportFileName = exportedFile.name
                                        )
                                    } else p
                                }
                            )
                        }
                    }
                    is PdfConversionOutcome.Failure -> {
                        failCount++
                        repository.log("ERROR", "PDF_TO_JPG", "Page ${pageIdx + 1} failed: ${outcome.reason}")
                        _pdfToJpg.update { cur ->
                            cur.copy(
                                conversionCompletedCount = stepIdx + 1,
                                pages = cur.pages.map { p ->
                                    if (p.pageIndex == pageIdx) {
                                        p.copy(status = PdfPageStatus.FAILED, errorMessage = outcome.reason)
                                    } else p
                                }
                            )
                        }
                    }
                }
            }

            val summary = buildString {
                append("Converted $successCount of ${indices.size} page${if (indices.size == 1) "" else "s"} to JPEG")
                if (failCount > 0) append(" ($failCount failed — see page badges)")
            }
            _pdfToJpg.update {
                it.copy(
                    isConverting = false,
                    statusMessage = summary
                )
            }
            postMessage(if (failCount == 0) "$summary • Saved under Photo Editing → PDF to JPG" else summary)
        }
    }

    fun downloadConvertedPdfPage(pageIndex: Int) {
        val page = _pdfToJpg.value.pages.firstOrNull { it.pageIndex == pageIndex } ?: return
        val bytes = page.jpegBytes ?: return
        if (!ImageIoUtil.isValidJpeg(bytes)) {
            postMessage("Cannot save: invalid JPEG output on page ${pageIndex + 1}.")
            return
        }
        viewModelScope.launch {
            val fileName = page.exportFileName ?: ImageIoUtil.buildUniqueJpegFileName("DLResize_PDFtoJPG_p${pageIndex + 1}")
            val uri = ImageIoUtil.saveToGallery(getApplication(), bytes, fileName, ImageIoUtil.MIME_JPEG)
            if (uri != null) {
                repository.log("INFO", "DOWNLOAD", "Downloaded $fileName (${bytes.size} B)")
                postMessage("Saved Page ${pageIndex + 1} JPG to Pictures/DL Resize (${ImageIoUtil.formatKb(bytes.size)})")
            } else {
                postMessage("Failed to save Page ${pageIndex + 1} JPG.")
            }
        }
    }

    fun downloadAllConvertedPdfPages() {
        val ready = _pdfToJpg.value.pages.filter { it.status == PdfPageStatus.READY && it.jpegBytes != null }
        if (ready.isEmpty()) {
            postMessage("Convert at least one page before downloading.")
            return
        }
        viewModelScope.launch {
            var saved = 0
            ready.forEach { page ->
                val bytes = page.jpegBytes ?: return@forEach
                if (!ImageIoUtil.isValidJpeg(bytes)) return@forEach
                val fileName = page.exportFileName
                    ?: ImageIoUtil.buildUniqueJpegFileName("DLResize_PDFtoJPG_p${page.pageIndex + 1}")
                val uri = ImageIoUtil.saveToGallery(getApplication(), bytes, fileName, ImageIoUtil.MIME_JPEG)
                if (uri != null) saved++
            }
            postMessage("Downloaded $saved of ${ready.size} JPG page${if (ready.size == 1) "" else "s"} to Pictures/DL Resize")
        }
    }

    fun shareConvertedPdfPage(pageIndex: Int) {
        val page = _pdfToJpg.value.pages.firstOrNull { it.pageIndex == pageIndex } ?: return
        val file = page.exportFile ?: run {
            postMessage("Convert page ${pageIndex + 1} first before sharing.")
            return
        }
        shareFileWithFeedback(file, "Share PDF Page ${pageIndex + 1} (JPEG)")
    }

    fun sendPdfPageToPhotoEditing(pageIndex: Int): Boolean {
        val bmp = _pdfToJpg.value.pages.firstOrNull { it.pageIndex == pageIndex }?.convertedBitmap ?: return false
        viewModelScope.launch {
            processDecodedForWorkbench(bmp, isPassportMode = false)
        }
        return true
    }

    fun sendPdfPageToPhotoResizer(pageIndex: Int): Boolean {
        val bmp = _pdfToJpg.value.pages.firstOrNull { it.pageIndex == pageIndex }?.convertedBitmap ?: return false
        viewModelScope.launch {
            _photoResizer.value = SimpleResizeState(
                isProcessing = true,
                statusMessage = "Resizing PDF page ${pageIndex + 1} to 420 × 525 px (< 19 KB)…"
            )
            processPhotoResize(bmp)
        }
        return true
    }

    fun sendPdfPageToSignatureCrop(pageIndex: Int): Boolean {
        val bmp = _pdfToJpg.value.pages.firstOrNull { it.pageIndex == pageIndex }?.convertedBitmap ?: return false
        viewModelScope.launch {
            _signatureCrop.value = SignatureCropState(isProcessing = true, detectionSummary = "Detecting signature…")
            processDecodedForSignatureCrop(bmp)
        }
        return true
    }

    fun resetPdfToJpg() {
        PdfConverter.cleanupTempPdf(_pdfToJpg.value.tempPdfFile)
        _pdfToJpg.value = PdfToJpgState(renderPreset = _pdfToJpg.value.renderPreset)
    }

    override fun onCleared() {
        super.onCleared()
        PdfConverter.cleanupTempPdf(_pdfToJpg.value.tempPdfFile)
        PdfConverter.cleanupTempPdf(_pendingPdf.value?.tempFile)
    }

    private fun setTargetProcessing(target: ImportTarget, processing: Boolean, message: String) {
        when (target) {
            ImportTarget.PHOTO_RESIZER -> _photoResizer.update {
                it.copy(isProcessing = processing, statusMessage = message.ifEmpty { it.statusMessage }, errorMessage = null)
            }
            ImportTarget.PHOTO_EDITING -> _photoEditing.update {
                it.copy(isProcessing = processing, detectionSummary = message.ifEmpty { it.detectionSummary }, errorMessage = null)
            }
            ImportTarget.PASSPORT_EDITOR -> _passportEditor.update {
                it.copy(isProcessing = processing, detectionSummary = message.ifEmpty { it.detectionSummary }, errorMessage = null)
            }
            ImportTarget.SIGNATURE_CROP -> _signatureCrop.update {
                it.copy(isProcessing = processing, detectionSummary = message.ifEmpty { it.detectionSummary }, errorMessage = null)
            }
            ImportTarget.SIGNATURE_RESIZER -> _signatureResizer.update {
                it.copy(isProcessing = processing, statusMessage = message.ifEmpty { it.statusMessage }, errorMessage = null)
            }
            ImportTarget.PDF_TO_JPG -> _pdfToJpg.update {
                it.copy(isLoadingDocument = processing, statusMessage = message.ifEmpty { it.statusMessage }, errorMessage = null)
            }
        }
    }

    private fun setTargetError(target: ImportTarget, message: String) {
        when (target) {
            ImportTarget.PHOTO_RESIZER -> _photoResizer.update { it.copy(isProcessing = false, errorMessage = message) }
            ImportTarget.PHOTO_EDITING -> _photoEditing.update { it.copy(isProcessing = false, errorMessage = message) }
            ImportTarget.PASSPORT_EDITOR -> _passportEditor.update { it.copy(isProcessing = false, errorMessage = message) }
            ImportTarget.SIGNATURE_CROP -> _signatureCrop.update { it.copy(isProcessing = false, errorMessage = message) }
            ImportTarget.SIGNATURE_RESIZER -> _signatureResizer.update { it.copy(isProcessing = false, errorMessage = message) }
            ImportTarget.PDF_TO_JPG -> _pdfToJpg.update { it.copy(isLoadingDocument = false, isConverting = false, errorMessage = message) }
        }
    }

    fun loadPhotoForResizer(uri: Uri) {
        viewModelScope.launch {
            _photoResizer.value = SimpleResizeState(isProcessing = true, statusMessage = "Decoding image…")
            val decoded = ImageIoUtil.decodeBitmapFromUri(getApplication(), uri)
            if (decoded == null) {
                _photoResizer.value = SimpleResizeState(errorMessage = "Could not decode the selected image.")
                repository.log("ERROR", "PHOTO_RESIZER", "Failed to decode source URI")
                return@launch
            }
            processPhotoResize(decoded)
        }
    }

    private suspend fun processPhotoResize(source: Bitmap) {
        val outcome = withContext(Dispatchers.Default) {
            val opaque = ImageIoUtil.flattenToSolidBackground(source, Color.WHITE)
            val resized = ExactSizeCompressor.resizePhotoExact(
                opaque,
                ExactSizeCompressor.PHOTO_WIDTH,
                ExactSizeCompressor.PHOTO_HEIGHT
            )
            if (opaque !== source) opaque.recycle()
            ExactSizeCompressor.compressStrictlyUnderLimit(resized)
        }
        when (outcome) {
            is CompressionResult.Success -> {
                val exportedFile = persistExportRecord(
                    workflowType = WorkflowType.PHOTO_RESIZER,
                    prefix = "DLResize_Photo_420x525",
                    bytes = outcome.bytes,
                    widthPx = outcome.widthPx,
                    heightPx = outcome.heightPx,
                    quality = outcome.qualityUsed,
                    isUnderLimit = outcome.isStrictlyUnderLimit,
                    status = JobStatus.VERIFIED,
                    notes = if (outcome.smoothingApplied) "JPEG • Adaptive smoothing" else "JPEG • Auto-added to Export"
                )
                _photoResizer.value = SimpleResizeState(
                    sourceBitmap = source,
                    outputBitmap = outcome.previewBitmap,
                    outputBytes = outcome.bytes,
                    widthPx = outcome.widthPx,
                    heightPx = outcome.heightPx,
                    qualityUsed = outcome.qualityUsed,
                    smoothingApplied = outcome.smoothingApplied,
                    isUnderLimit = outcome.isStrictlyUnderLimit,
                    exportFile = exportedFile,
                    exportFileName = exportedFile.name,
                    statusMessage = "Ready — JPEG ${outcome.widthPx}×${outcome.heightPx} px, ${ImageIoUtil.formatKb(outcome.sizeBytes)}"
                )
                repository.log(
                    "INFO",
                    "PHOTO_RESIZER",
                    "Verified JPEG ${outcome.widthPx}×${outcome.heightPx} (${outcome.sizeBytes} bytes, Q${outcome.qualityUsed})"
                )
                postMessage("Added ${exportedFile.name} to Export folder")
            }
            is CompressionResult.Failure -> {
                _photoResizer.value = SimpleResizeState(
                    sourceBitmap = source,
                    errorMessage = outcome.reason
                )
                repository.log("WARN", "PHOTO_RESIZER", outcome.reason)
                repository.recordJob(
                    ProcessingJobEntity(
                        workflowType = WorkflowType.PHOTO_RESIZER.name,
                        outputFileName = "failed_photo_resize.jpg",
                        widthPx = ExactSizeCompressor.PHOTO_WIDTH,
                        heightPx = ExactSizeCompressor.PHOTO_HEIGHT,
                        fileSizeBytes = outcome.smallestAttemptBytes,
                        jpegQuality = 0,
                        isUnderLimit = false,
                        status = JobStatus.FAILED.name,
                        notes = outcome.reason
                    )
                )
            }
        }
        refreshStorageStats()
    }

    fun savePhotoResizerExport() {
        val state = _photoResizer.value
        val bytes = state.outputBytes ?: return
        if (bytes.size >= ExactSizeCompressor.STRICT_MAX_BYTES || !ImageIoUtil.isValidJpeg(bytes)) {
            postMessage("Cannot save: file must be a genuine JPEG strictly below 19 KB.")
            return
        }
        viewModelScope.launch {
            val fileName = state.exportFileName ?: ImageIoUtil.buildUniqueJpegFileName("DLResize_Photo_420x525")
            val uri = ImageIoUtil.saveToGallery(getApplication(), bytes, fileName, ImageIoUtil.MIME_JPEG)
            if (uri != null) {
                _photoResizer.update { it.copy(savedUri = uri) }
                repository.log("INFO", "DOWNLOAD", "Downloaded $fileName (${bytes.size} bytes)")
                postMessage("Saved to Pictures/DL Resize (${ImageIoUtil.formatKb(bytes.size)})")
            } else {
                postMessage("Failed to save JPEG to gallery.")
            }
        }
    }

    fun shareCurrentPhotoResizer() {
        val file = _photoResizer.value.exportFile ?: run {
            postMessage("Process an image first before sharing.")
            return
        }
        shareFileWithFeedback(file, "Share Resized Photo (JPEG)")
    }

    fun sendCurrentPhotoToPhotoEditing(): Boolean {
        val bmp = _photoResizer.value.sourceBitmap ?: _photoResizer.value.outputBitmap ?: return false
        viewModelScope.launch {
            processDecodedForWorkbench(bmp, isPassportMode = false)
        }
        return true
    }

    fun resetPhotoResizer() {
        _photoResizer.value = SimpleResizeState()
    }

    // ------------------------------------------------------------------
    // Workflow 2 (Photo Editing) & Workflow 5 (Passport Photo Editor)
    // Kept as completely independent state flows!
    // ------------------------------------------------------------------
    private fun workbenchFlow(isPassportMode: Boolean): MutableStateFlow<PassportWorkbenchState> =
        if (isPassportMode) _passportEditor else _photoEditing

    fun loadImageForWorkbench(uri: Uri, isPassportMode: Boolean) {
        val flow = workbenchFlow(isPassportMode)
        val tag = if (isPassportMode) "PASSPORT_EDITOR" else "PHOTO_EDITING"

        viewModelScope.launch {
            val bgColor = runCatching {
                Color.parseColor(preferences.value.defaultBackgroundHex)
            }.getOrDefault(BackgroundRemover.STANDARD_ROYAL_BLUE)
            val initialBgMatch = BackgroundMatchParams(bgColor = bgColor)

            flow.value = PassportWorkbenchState(
                isProcessing = true,
                showGrid = preferences.value.showGridByDefault,
                backgroundColor = bgColor,
                bgMatch = initialBgMatch,
                enforceStrict19Kb = isPassportMode,
                detectionSummary = "Detecting person, face & shoulders on-device…"
            )
            val decoded = ImageIoUtil.decodeBitmapFromUri(getApplication(), uri, maxDimension = 1280)
            if (decoded == null) {
                flow.value = PassportWorkbenchState(
                    enforceStrict19Kb = isPassportMode,
                    errorMessage = "Could not load selected photograph."
                )
                repository.log("ERROR", tag, "Failed to decode source URI")
                return@launch
            }
            processDecodedForWorkbench(decoded, isPassportMode)
        }
    }

    private suspend fun processDecodedForWorkbench(decoded: Bitmap, isPassportMode: Boolean) {
        val flow = workbenchFlow(isPassportMode)
        val tag = if (isPassportMode) "PASSPORT_EDITOR" else "PHOTO_EDITING"
        val wfType = if (isPassportMode) WorkflowType.PASSPORT_EDITOR else WorkflowType.PHOTO_EDITING
        val prefix = if (isPassportMode) "DLResize_Passport_420x525" else "DLResize_Edited_420x525"
        val bgColor = runCatching {
            Color.parseColor(preferences.value.defaultBackgroundHex)
        }.getOrDefault(BackgroundRemover.STANDARD_ROYAL_BLUE)
        val initialBgMatch = BackgroundMatchParams(bgColor = bgColor)

        flow.value = PassportWorkbenchState(
            isProcessing = true,
            showGrid = preferences.value.showGridByDefault,
            backgroundColor = bgColor,
            bgMatch = initialBgMatch,
            enforceStrict19Kb = isPassportMode,
            detectionSummary = "Detecting person, face & shoulders on-device…"
        )
        runCatching {
                val seg = BackgroundRemover.removeAndReplaceBackground(
                    source = decoded,
                    params = initialBgMatch
                )
                val framing = PassportFramingDetector.detectPassportCrop(
                    source = decoded,
                    foregroundMask = seg.foregroundMask,
                    maskWidth = seg.maskWidth,
                    maskHeight = seg.maskHeight
                )
                val enhancement = EnhancementParams()
                val rawCropped = PassportFramingDetector.renderCroppedPassport(
                    source = seg.compositedBitmap,
                    cropRect = framing.cropRect,
                    backgroundFill = bgColor
                )
                val enhanced = ImageEnhancer.enhance(rawCropped, enhancement)

                val finalPreview: Bitmap
                val finalBytes: ByteArray?
                val qualityUsed: Int
                val underLimit: Boolean
                val errorMsg: String?

                if (isPassportMode) {
                    when (val comp = ExactSizeCompressor.compressStrictlyUnderLimit(enhanced)) {
                        is CompressionResult.Success -> {
                            finalPreview = comp.previewBitmap
                            finalBytes = comp.bytes
                            qualityUsed = comp.qualityUsed
                            underLimit = comp.isStrictlyUnderLimit
                            errorMsg = null
                        }
                        is CompressionResult.Failure -> {
                            finalPreview = enhanced
                            finalBytes = null
                            qualityUsed = 0
                            underLimit = false
                            errorMsg = comp.reason
                        }
                    }
                } else {
                    val jpegBytes = ImageIoUtil.encodeGenuineJpeg(enhanced, quality = 92, backgroundColor = bgColor)
                    finalPreview = enhanced
                    finalBytes = if (ImageIoUtil.isValidJpeg(jpegBytes)) jpegBytes else null
                    qualityUsed = 92
                    underLimit = jpegBytes.size < ExactSizeCompressor.STRICT_MAX_BYTES
                    errorMsg = null
                }

                // Auto-add every valid processed JPEG directly to persistent Export folder
                val exportedFile = if (finalBytes != null && (!isPassportMode || underLimit)) {
                    persistExportRecord(
                        workflowType = wfType,
                        prefix = prefix,
                        bytes = finalBytes,
                        widthPx = ExactSizeCompressor.PHOTO_WIDTH,
                        heightPx = ExactSizeCompressor.PHOTO_HEIGHT,
                        quality = qualityUsed,
                        isUnderLimit = underLimit,
                        status = JobStatus.VERIFIED,
                        notes = "JPEG • Royal blue BG + auto alignment"
                    )
                } else {
                    null
                }

                flow.value = PassportWorkbenchState(
                    originalBitmap = decoded,
                    compositedBitmap = seg.compositedBitmap,
                    maskData = seg.foregroundMask,
                    maskWidth = seg.maskWidth,
                    maskHeight = seg.maskHeight,
                    baseAutoCrop = framing.cropRect,
                    activeCrop = framing.cropRect,
                    previewCroppedBitmap = enhanced,
                    finalOutputBitmap = finalPreview,
                    finalOutputBytes = finalBytes,
                    finalQuality = qualityUsed,
                    isUnderLimit = underLimit,
                    backgroundColor = bgColor,
                    removeBackground = true,
                    bgMatch = initialBgMatch,
                    zoom = 1f,
                    offsetX = 0f,
                    offsetY = 0f,
                    showGrid = preferences.value.showGridByDefault,
                    enhancement = enhancement,
                    enforceStrict19Kb = isPassportMode,
                    detectionSummary = framing.summary,
                    isProcessing = false,
                    exportFile = exportedFile,
                    exportFileName = exportedFile?.name,
                    errorMessage = errorMsg
                )
                repository.log("INFO", tag, "Segmentation & framing complete: ${framing.summary}")
                if (exportedFile != null) {
                    postMessage("Added ${exportedFile.name} to Export folder")
                }
            }.onFailure { err ->
                val fallbackCrop = PassportFramingDetector.defaultCenteredPassportCrop(decoded.width, decoded.height)
                val fallbackCropped = PassportFramingDetector.renderCroppedPassport(
                    source = decoded,
                    cropRect = fallbackCrop,
                    backgroundFill = bgColor
                )
                val jpegBytes = ImageIoUtil.encodeGenuineJpeg(fallbackCropped, quality = 90, backgroundColor = bgColor)
                flow.value = PassportWorkbenchState(
                    originalBitmap = decoded,
                    compositedBitmap = decoded,
                    baseAutoCrop = fallbackCrop,
                    activeCrop = fallbackCrop,
                    previewCroppedBitmap = fallbackCropped,
                    finalOutputBitmap = fallbackCropped,
                    finalOutputBytes = jpegBytes,
                    finalQuality = 90,
                    isUnderLimit = jpegBytes.size < ExactSizeCompressor.STRICT_MAX_BYTES,
                    removeBackground = false,
                    backgroundColor = bgColor,
                    enforceStrict19Kb = isPassportMode,
                    detectionSummary = "On-device ML model unavailable — manual crop ready",
                    errorMessage = "Background segmentation error: ${err.localizedMessage ?: "unknown"}",
                    isProcessing = false
                )
                repository.log("ERROR", tag, "ML Kit error: ${err.message}")
            }
    }

    fun updateWorkbenchToggleBgRemoval(isPassportMode: Boolean, removeBg: Boolean) {
        workbenchFlow(isPassportMode).update { it.copy(removeBackground = removeBg) }
        recomputeWorkbenchOutput(isPassportMode)
    }

    fun updateWorkbenchBackgroundColor(isPassportMode: Boolean, colorInt: Int) {
        val st = workbenchFlow(isPassportMode).value
        updateWorkbenchBgMatch(
            isPassportMode = isPassportMode,
            params = st.bgMatch.copy(bgColor = colorInt),
            enableBgRemoval = true
        )
    }

    fun updateWorkbenchBgMatch(
        isPassportMode: Boolean,
        params: BackgroundMatchParams,
        enableBgRemoval: Boolean? = null
    ) {
        val flow = workbenchFlow(isPassportMode)
        val st = flow.value
        val src = st.originalBitmap ?: return
        val mask = st.maskData ?: return
        viewModelScope.launch {
            flow.update {
                it.copy(
                    backgroundColor = params.bgColor,
                    bgMatch = params,
                    removeBackground = enableBgRemoval ?: it.removeBackground
                )
            }
            val recomposited = BackgroundRemover.recomposite(
                source = src,
                mask = mask,
                maskW = st.maskWidth,
                maskH = st.maskHeight,
                params = params
            )
            flow.update { it.copy(compositedBitmap = recomposited) }
            recomputeWorkbenchOutput(isPassportMode)
        }
    }

    fun updateWorkbenchEdgeCrop(isPassportMode: Boolean, rect: NormalizedCropRect) {
        val flow = workbenchFlow(isPassportMode)
        val safeLeft = rect.left.coerceIn(0f, 0.90f)
        val safeTop = rect.top.coerceIn(0f, 0.90f)
        val safeRight = rect.right.coerceIn((safeLeft + 0.08f).coerceAtMost(1f), 1f)
        val safeBottom = rect.bottom.coerceIn((safeTop + 0.08f).coerceAtMost(1f), 1f)
        val safeRect = NormalizedCropRect(
            left = safeLeft,
            top = safeTop,
            right = safeRight,
            bottom = safeBottom
        )
        flow.update { it.copy(activeCrop = safeRect) }
        recomputeWorkbenchOutput(isPassportMode)
    }

    fun sendEditedPhotoToResizer(isPassportMode: Boolean): Boolean {
        val st = workbenchFlow(isPassportMode).value
        val editedBitmap = st.previewCroppedBitmap ?: st.finalOutputBitmap ?: return false
        viewModelScope.launch {
            _photoResizer.value = SimpleResizeState(
                isProcessing = true,
                statusMessage = "Resizing edited photo to 420 × 525 px (< 19 KB)…"
            )
            processPhotoResize(editedBitmap)
        }
        return true
    }

    fun updateWorkbenchCrop(
        isPassportMode: Boolean,
        zoom: Float? = null,
        offsetX: Float? = null,
        offsetY: Float? = null
    ) {
        val flow = workbenchFlow(isPassportMode)
        val st = flow.value
        val base = st.baseAutoCrop ?: return
        val src = st.originalBitmap ?: return
        val nz = zoom ?: st.zoom
        val nx = offsetX ?: st.offsetX
        val ny = offsetY ?: st.offsetY
        val updatedCrop = PassportFramingDetector.applyManualAdjustment(
            base = base,
            imgW = src.width,
            imgH = src.height,
            zoom = nz,
            offsetXNorm = nx,
            offsetYNorm = ny
        )
        flow.update { it.copy(zoom = nz, offsetX = nx, offsetY = ny, activeCrop = updatedCrop) }
        recomputeWorkbenchOutput(isPassportMode)
    }

    fun resetWorkbenchCrop(isPassportMode: Boolean) {
        val flow = workbenchFlow(isPassportMode)
        val st = flow.value
        val base = st.baseAutoCrop ?: return
        flow.update { it.copy(zoom = 1f, offsetX = 0f, offsetY = 0f, activeCrop = base) }
        recomputeWorkbenchOutput(isPassportMode)
        postMessage("Crop reset to automatic passport alignment")
    }

    fun autoAlignWorkbench(isPassportMode: Boolean) {
        val flow = workbenchFlow(isPassportMode)
        val st = flow.value
        val src = st.originalBitmap ?: return
        viewModelScope.launch {
            flow.update { it.copy(isProcessing = true) }
            val framing = PassportFramingDetector.detectPassportCrop(
                source = src,
                foregroundMask = st.maskData,
                maskWidth = st.maskWidth,
                maskHeight = st.maskHeight
            )
            flow.update {
                it.copy(
                    baseAutoCrop = framing.cropRect,
                    activeCrop = framing.cropRect,
                    zoom = 1f,
                    offsetX = 0f,
                    offsetY = 0f,
                    detectionSummary = framing.summary,
                    isProcessing = false
                )
            }
            recomputeWorkbenchOutput(isPassportMode)
        }
    }

    fun updateWorkbenchEnhancement(isPassportMode: Boolean, params: EnhancementParams) {
        workbenchFlow(isPassportMode).update { it.copy(enhancement = params) }
        recomputeWorkbenchOutput(isPassportMode)
    }

    fun toggleWorkbenchGrid(isPassportMode: Boolean) {
        workbenchFlow(isPassportMode).update { it.copy(showGrid = !it.showGrid) }
    }

    fun toggleWorkbenchBeforeAfter(isPassportMode: Boolean) {
        workbenchFlow(isPassportMode).update { it.copy(showBefore = !it.showBefore) }
    }

    fun toggleWorkbenchStrict19Kb(isPassportMode: Boolean, enabled: Boolean) {
        workbenchFlow(isPassportMode).update { it.copy(enforceStrict19Kb = enabled) }
        recomputeWorkbenchOutput(isPassportMode)
    }

    private fun recomputeWorkbenchOutput(isPassportMode: Boolean) {
        val flow = workbenchFlow(isPassportMode)
        val st = flow.value
        val baseSrc = if (st.removeBackground && st.compositedBitmap != null) {
            st.compositedBitmap
        } else {
            st.originalBitmap
        } ?: return
        val crop = st.activeCrop ?: return

        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                val cropped = PassportFramingDetector.renderCroppedPassport(
                    source = baseSrc,
                    cropRect = crop,
                    backgroundFill = st.backgroundColor
                )
                val enhanced = ImageEnhancer.enhance(cropped, st.enhancement)
                if (st.enforceStrict19Kb) {
                    val comp = ExactSizeCompressor.compressStrictlyUnderLimit(enhanced)
                    Triple(enhanced, comp, null)
                } else {
                    val jpegBytes = ImageIoUtil.encodeGenuineJpeg(
                        enhanced,
                        quality = 92,
                        backgroundColor = st.backgroundColor
                    )
                    Triple(enhanced, null, jpegBytes)
                }
            }

            val enhanced = result.first
            val comp = result.second
            val uncompBytes = result.third

            when (comp) {
                is CompressionResult.Success -> {
                    val tempFile = withContext(Dispatchers.IO) {
                        ImageIoUtil.saveTempBytes(
                            repository.tempDir(),
                            "live_${if (isPassportMode) "passport" else "edit"}.jpg",
                            comp.bytes
                        )
                    }
                    flow.update {
                        it.copy(
                            previewCroppedBitmap = enhanced,
                            finalOutputBitmap = comp.previewBitmap,
                            finalOutputBytes = comp.bytes,
                            finalQuality = comp.qualityUsed,
                            isUnderLimit = comp.isStrictlyUnderLimit,
                            exportFile = tempFile,
                            errorMessage = null
                        )
                    }
                }
                is CompressionResult.Failure -> {
                    flow.update {
                        it.copy(
                            previewCroppedBitmap = enhanced,
                            finalOutputBitmap = enhanced,
                            finalOutputBytes = null,
                            finalQuality = 0,
                            isUnderLimit = false,
                            errorMessage = comp.reason
                        )
                    }
                }
                null -> {
                    val tempFile = uncompBytes?.let { bytes ->
                        withContext(Dispatchers.IO) {
                            ImageIoUtil.saveTempBytes(
                                repository.tempDir(),
                                "live_photo_edit.jpg",
                                bytes
                            )
                        }
                    }
                    flow.update {
                        it.copy(
                            previewCroppedBitmap = enhanced,
                            finalOutputBitmap = enhanced,
                            finalOutputBytes = uncompBytes,
                            finalQuality = 92,
                            isUnderLimit = (uncompBytes?.size ?: Int.MAX_VALUE) < ExactSizeCompressor.STRICT_MAX_BYTES,
                            exportFile = tempFile,
                            errorMessage = null
                        )
                    }
                }
            }
        }
    }

    fun saveWorkbenchExport(isPassportMode: Boolean) {
        val flow = workbenchFlow(isPassportMode)
        val st = flow.value
        val bytes = st.finalOutputBytes ?: return
        if (!ImageIoUtil.isValidJpeg(bytes)) {
            postMessage("Cannot save: invalid JPEG output.")
            return
        }
        if (st.enforceStrict19Kb && bytes.size >= ExactSizeCompressor.STRICT_MAX_BYTES) {
            postMessage("Cannot save: passport photo must be strictly below 19 KB.")
            return
        }
        val wfType = if (isPassportMode) WorkflowType.PASSPORT_EDITOR else WorkflowType.PHOTO_EDITING
        val prefix = if (isPassportMode) "DLResize_Passport_420x525" else "DLResize_Edited_420x525"

        viewModelScope.launch {
            flow.update { it.copy(isExporting = true) }
            val exportedFile = persistExportRecord(
                workflowType = wfType,
                prefix = prefix,
                bytes = bytes,
                widthPx = ExactSizeCompressor.PHOTO_WIDTH,
                heightPx = ExactSizeCompressor.PHOTO_HEIGHT,
                quality = st.finalQuality,
                isUnderLimit = bytes.size < ExactSizeCompressor.STRICT_MAX_BYTES,
                status = JobStatus.VERIFIED,
                notes = if (st.removeBackground) "JPEG • Royal blue BG + enhanced" else "JPEG • Cropped + enhanced"
            )
            val uri = ImageIoUtil.saveToGallery(getApplication(), bytes, exportedFile.name, ImageIoUtil.MIME_JPEG)
            flow.update {
                it.copy(
                    savedUri = uri,
                    exportFile = exportedFile,
                    exportFileName = exportedFile.name,
                    isExporting = false
                )
            }
            if (uri != null) {
                repository.log("INFO", wfType.code, "Saved ${exportedFile.name} (${bytes.size} bytes, Q${st.finalQuality})")
                postMessage("Saved JPEG to Pictures/DL Resize & Export folder (${ImageIoUtil.formatKb(bytes.size)})")
            } else {
                postMessage("Added to Export folder (gallery save unavailable)")
            }
        }
    }

    fun shareCurrentWorkbench(isPassportMode: Boolean) {
        val st = workbenchFlow(isPassportMode).value
        val bytes = st.finalOutputBytes
        val existingFile = st.exportFile
        viewModelScope.launch {
            val fileToShare = when {
                existingFile != null && existingFile.exists() -> existingFile
                bytes != null && ImageIoUtil.isValidJpeg(bytes) -> withContext(Dispatchers.IO) {
                    ImageIoUtil.saveTempBytes(
                        repository.tempDir(),
                        ImageIoUtil.buildUniqueJpegFileName(if (isPassportMode) "DLResize_Passport" else "DLResize_Edited"),
                        bytes
                    )
                }
                else -> null
            }
            if (fileToShare == null) {
                postMessage("No processed JPEG ready to share yet.")
                return@launch
            }
            shareFileWithFeedback(
                fileToShare,
                if (isPassportMode) "Share Passport Photo (JPEG)" else "Share Edited Photo (JPEG)"
            )
        }
    }

    fun resetWorkbench(isPassportMode: Boolean) {
        workbenchFlow(isPassportMode).value = PassportWorkbenchState(
            showGrid = preferences.value.showGridByDefault,
            enforceStrict19Kb = isPassportMode
        )
    }

    // ------------------------------------------------------------------
    // Workflow 3: Signature Crop (Independent — JPEG output, NOT resized!)
    // ------------------------------------------------------------------
    fun loadSignatureForCrop(uri: Uri) {
        viewModelScope.launch {
            _signatureCrop.value = SignatureCropState(isProcessing = true)
            val decoded = ImageIoUtil.decodeBitmapFromUri(getApplication(), uri, maxDimension = 1400)
            if (decoded == null) {
                _signatureCrop.value = SignatureCropState(errorMessage = "Could not decode signature image.")
                return@launch
            }
            processDecodedForSignatureCrop(decoded)
        }
    }

    private suspend fun processDecodedForSignatureCrop(decoded: Bitmap) {
        val detected = SignatureProcessor.detectSignatureBounds(decoded)
        val cropped = SignatureProcessor.cropSignature(decoded, detected.cropRect, cleanPaperBackground = true)
        val jpegBytes = withContext(Dispatchers.Default) {
            ImageIoUtil.encodeGenuineJpeg(cropped, quality = 94, backgroundColor = Color.WHITE)
        }
        val exportedFile = if (ImageIoUtil.isValidJpeg(jpegBytes)) {
            persistExportRecord(
                workflowType = WorkflowType.SIGNATURE_CROP,
                prefix = "DLResize_Signature_Crop",
                bytes = jpegBytes,
                widthPx = cropped.width,
                heightPx = cropped.height,
                quality = 94,
                isUnderLimit = jpegBytes.size < ExactSizeCompressor.STRICT_MAX_BYTES,
                status = JobStatus.CROPPED,
                notes = "JPEG • Independent crop (not resized)"
            )
        } else null

        _signatureCrop.value = SignatureCropState(
            originalBitmap = decoded,
            cropRect = detected.cropRect,
            croppedBitmap = cropped,
            croppedJpegBytes = jpegBytes,
            cleanPaper = true,
            detectionSummary = detected.message,
            exportFile = exportedFile,
            exportFileName = exportedFile?.name,
            isProcessing = false
        )
        repository.log("INFO", "SIGNATURE_CROP", "${detected.message} (${cropped.width}×${cropped.height} JPEG)")
        if (exportedFile != null) {
            postMessage("Added ${exportedFile.name} to Export folder")
        }
    }

    fun autoDetectSignatureCrop() {
        val src = _signatureCrop.value.originalBitmap ?: return
        viewModelScope.launch {
            _signatureCrop.update { it.copy(isProcessing = true) }
            val detected = SignatureProcessor.detectSignatureBounds(src)
            val cropped = SignatureProcessor.cropSignature(src, detected.cropRect, _signatureCrop.value.cleanPaper)
            val jpegBytes = withContext(Dispatchers.Default) {
                ImageIoUtil.encodeGenuineJpeg(cropped, quality = 94, backgroundColor = Color.WHITE)
            }
            val tempFile = withContext(Dispatchers.IO) {
                ImageIoUtil.saveTempBytes(repository.tempDir(), "live_sig_crop.jpg", jpegBytes)
            }
            _signatureCrop.update {
                it.copy(
                    cropRect = detected.cropRect,
                    croppedBitmap = cropped,
                    croppedJpegBytes = jpegBytes,
                    exportFile = tempFile,
                    detectionSummary = detected.message,
                    isProcessing = false
                )
            }
        }
    }

    fun updateSignatureCropRect(rect: NormalizedCropRect) {
        val st = _signatureCrop.value
        val src = st.originalBitmap ?: return
        val safeRect = NormalizedCropRect(
            left = rect.left.coerceIn(0f, 0.90f),
            top = rect.top.coerceIn(0f, 0.90f),
            right = rect.right.coerceIn((rect.left + 0.08f).coerceAtMost(1f), 1f),
            bottom = rect.bottom.coerceIn((rect.top + 0.06f).coerceAtMost(1f), 1f)
        )
        _signatureCrop.update { it.copy(cropRect = safeRect) }
        viewModelScope.launch {
            val cropped = SignatureProcessor.cropSignature(src, safeRect, st.cleanPaper)
            val jpegBytes = withContext(Dispatchers.Default) {
                ImageIoUtil.encodeGenuineJpeg(cropped, quality = 94, backgroundColor = Color.WHITE)
            }
            val tempFile = withContext(Dispatchers.IO) {
                ImageIoUtil.saveTempBytes(repository.tempDir(), "live_sig_crop.jpg", jpegBytes)
            }
            _signatureCrop.update {
                it.copy(croppedBitmap = cropped, croppedJpegBytes = jpegBytes, exportFile = tempFile)
            }
        }
    }

    fun toggleSignatureCleanPaper(enabled: Boolean) {
        val st = _signatureCrop.value
        val src = st.originalBitmap ?: return
        _signatureCrop.update { it.copy(cleanPaper = enabled) }
        viewModelScope.launch {
            val cropped = SignatureProcessor.cropSignature(src, st.cropRect, enabled)
            val jpegBytes = withContext(Dispatchers.Default) {
                ImageIoUtil.encodeGenuineJpeg(cropped, quality = 94, backgroundColor = Color.WHITE)
            }
            val tempFile = withContext(Dispatchers.IO) {
                ImageIoUtil.saveTempBytes(repository.tempDir(), "live_sig_crop.jpg", jpegBytes)
            }
            _signatureCrop.update {
                it.copy(croppedBitmap = cropped, croppedJpegBytes = jpegBytes, exportFile = tempFile)
            }
        }
    }

    fun saveCroppedSignatureExport() {
        val st = _signatureCrop.value
        val cropped = st.croppedBitmap ?: return
        val bytes = st.croppedJpegBytes ?: return
        if (!ImageIoUtil.isValidJpeg(bytes)) {
            postMessage("Cannot save: invalid JPEG signature crop.")
            return
        }
        viewModelScope.launch {
            val exportedFile = persistExportRecord(
                workflowType = WorkflowType.SIGNATURE_CROP,
                prefix = "DLResize_Signature_Crop",
                bytes = bytes,
                widthPx = cropped.width,
                heightPx = cropped.height,
                quality = 94,
                isUnderLimit = bytes.size < ExactSizeCompressor.STRICT_MAX_BYTES,
                status = JobStatus.CROPPED,
                notes = "JPEG • Independent signature crop"
            )
            val uri = ImageIoUtil.saveToGallery(getApplication(), bytes, exportedFile.name, ImageIoUtil.MIME_JPEG)
            if (uri != null) {
                _signatureCrop.update {
                    it.copy(savedUri = uri, exportFile = exportedFile, exportFileName = exportedFile.name)
                }
                repository.log("INFO", "SIGNATURE_CROP", "Saved JPEG crop ${cropped.width}×${cropped.height} px")
                postMessage("Saved JPEG crop to Pictures/DL Resize & Export folder (${ImageIoUtil.formatKb(bytes.size)})")
            } else {
                postMessage("Added to Export folder (gallery save unavailable)")
            }
        }
    }

    fun shareCurrentSignatureCrop() {
        val file = _signatureCrop.value.exportFile ?: run {
            postMessage("Crop a signature first before sharing.")
            return
        }
        shareFileWithFeedback(file, "Share Cropped Signature (JPEG)")
    }

    fun resetSignatureCrop() {
        _signatureCrop.value = SignatureCropState()
    }

    // ------------------------------------------------------------------
    // Workflow 4: Signature Resizer (512 × 128 px, JPEG strictly < 19 KB)
    // ------------------------------------------------------------------
    fun loadSignatureForResizer(uri: Uri) {
        viewModelScope.launch {
            _signatureResizer.value = SimpleResizeState(isProcessing = true)
            val decoded = ImageIoUtil.decodeBitmapFromUri(getApplication(), uri, maxDimension = 1400)
            if (decoded == null) {
                _signatureResizer.value = SimpleResizeState(errorMessage = "Could not decode signature image.")
                return@launch
            }
            processSignatureResize(decoded, preserveFit = true)
        }
    }

    fun sendCurrentCropToSignatureResizer(): Boolean {
        val cropped = _signatureCrop.value.croppedBitmap ?: return false
        viewModelScope.launch {
            _signatureResizer.value = SimpleResizeState(isProcessing = true)
            processSignatureResize(cropped, preserveFit = true)
        }
        return true
    }

    fun useLastSavedSignatureCrop() {
        val lastPath = latestSignatureCrop.value?.previewPath ?: run {
            postMessage("No previous signature crop found.")
            return
        }
        viewModelScope.launch {
            _signatureResizer.value = SimpleResizeState(isProcessing = true)
            val decoded = ImageIoUtil.decodeBitmapFromPath(lastPath)
            if (decoded == null) {
                _signatureResizer.value = SimpleResizeState(errorMessage = "Saved signature crop file no longer exists. Pick an image instead.")
                return@launch
            }
            processSignatureResize(decoded, preserveFit = true)
        }
    }

    fun toggleSignatureFillMode(preserveAspectFit: Boolean) {
        val src = _signatureResizer.value.sourceBitmap ?: return
        viewModelScope.launch {
            _signatureResizer.update { it.copy(isProcessing = true, preserveAspectFit = preserveAspectFit) }
            processSignatureResize(src, preserveFit = preserveAspectFit)
        }
    }

    private suspend fun processSignatureResize(source: Bitmap, preserveFit: Boolean) {
        val outcome = withContext(Dispatchers.Default) {
            val opaque = ImageIoUtil.flattenToSolidBackground(source, Color.WHITE)
            val resized = ExactSizeCompressor.resizeSignatureExact(
                source = opaque,
                targetWidth = ExactSizeCompressor.SIGNATURE_WIDTH,
                targetHeight = ExactSizeCompressor.SIGNATURE_HEIGHT,
                fillMode = !preserveFit
            )
            if (opaque !== source) opaque.recycle()
            ExactSizeCompressor.compressStrictlyUnderLimit(resized)
        }
        when (outcome) {
            is CompressionResult.Success -> {
                val exportedFile = persistExportRecord(
                    workflowType = WorkflowType.SIGNATURE_RESIZER,
                    prefix = "DLResize_Signature_512x128",
                    bytes = outcome.bytes,
                    widthPx = outcome.widthPx,
                    heightPx = outcome.heightPx,
                    quality = outcome.qualityUsed,
                    isUnderLimit = outcome.isStrictlyUnderLimit,
                    status = JobStatus.VERIFIED,
                    notes = if (preserveFit) "JPEG • Aspect-preserved on white" else "JPEG • Filled 512×128 canvas"
                )
                _signatureResizer.value = SimpleResizeState(
                    sourceBitmap = source,
                    outputBitmap = outcome.previewBitmap,
                    outputBytes = outcome.bytes,
                    widthPx = outcome.widthPx,
                    heightPx = outcome.heightPx,
                    qualityUsed = outcome.qualityUsed,
                    smoothingApplied = outcome.smoothingApplied,
                    isUnderLimit = outcome.isStrictlyUnderLimit,
                    exportFile = exportedFile,
                    exportFileName = exportedFile.name,
                    preserveAspectFit = preserveFit,
                    statusMessage = "Ready — JPEG 512×128 px, ${ImageIoUtil.formatKb(outcome.sizeBytes)}"
                )
                repository.log(
                    "INFO",
                    "SIGNATURE_RESIZER",
                    "Verified JPEG 512×128 (${outcome.sizeBytes} bytes, Q${outcome.qualityUsed})"
                )
                postMessage("Added ${exportedFile.name} to Export folder")
            }
            is CompressionResult.Failure -> {
                _signatureResizer.value = SimpleResizeState(
                    sourceBitmap = source,
                    preserveAspectFit = preserveFit,
                    errorMessage = outcome.reason
                )
                repository.log("WARN", "SIGNATURE_RESIZER", outcome.reason)
            }
        }
        refreshStorageStats()
    }

    fun saveSignatureResizerExport() {
        val st = _signatureResizer.value
        val bytes = st.outputBytes ?: return
        if (bytes.size >= ExactSizeCompressor.STRICT_MAX_BYTES || !ImageIoUtil.isValidJpeg(bytes)) {
            postMessage("Cannot save: signature must be a genuine JPEG strictly below 19 KB.")
            return
        }
        viewModelScope.launch {
            val fileName = st.exportFileName ?: ImageIoUtil.buildUniqueJpegFileName("DLResize_Signature_512x128")
            val uri = ImageIoUtil.saveToGallery(getApplication(), bytes, fileName, ImageIoUtil.MIME_JPEG)
            if (uri != null) {
                _signatureResizer.update { it.copy(savedUri = uri) }
                repository.log("INFO", "DOWNLOAD", "Downloaded $fileName (${bytes.size} bytes)")
                postMessage("Saved JPEG signature to Pictures/DL Resize (${ImageIoUtil.formatKb(bytes.size)})")
            } else {
                postMessage("Failed to save resized signature.")
            }
        }
    }

    fun shareCurrentSignatureResizer() {
        val file = _signatureResizer.value.exportFile ?: run {
            postMessage("Resize a signature first before sharing.")
            return
        }
        shareFileWithFeedback(file, "Share Resized Signature (JPEG)")
    }

    fun resetSignatureResizer() {
        _signatureResizer.value = SimpleResizeState()
    }

    // ------------------------------------------------------------------
    // Export Folder Operations (Preserves original untouched JPEG bytes!)
    // ------------------------------------------------------------------
    fun downloadExportAgain(job: ProcessingJobEntity) {
        viewModelScope.launch {
            val path = job.previewPath
            val file = path?.let { File(it) }
            if (file == null || !file.exists()) {
                postMessage("Exported file not found on device.")
                return@launch
            }
            val bytes = withContext(Dispatchers.IO) { file.readBytes() }
            if (!ImageIoUtil.isValidJpeg(bytes)) {
                postMessage("Exported file failed JPEG verification.")
                return@launch
            }
            val uri = ImageIoUtil.saveToGallery(getApplication(), bytes, job.outputFileName, ImageIoUtil.MIME_JPEG)
            if (uri != null) {
                repository.log("INFO", "EXPORT_FOLDER", "Re-downloaded original JPEG ${job.outputFileName}")
                postMessage("Downloaded ${job.outputFileName} (${ImageIoUtil.formatKb(bytes.size)})")
            } else {
                postMessage("Failed to copy JPEG to gallery.")
            }
        }
    }

    fun saveExportToCustomUri(job: ProcessingJobEntity, uri: Uri) {
        viewModelScope.launch {
            val file = job.previewPath?.let { File(it) }
            if (file == null || !file.exists()) {
                postMessage("Exported file not found on device.")
                return@launch
            }
            val bytes = withContext(Dispatchers.IO) { file.readBytes() }
            val ok = ImageIoUtil.copyBytesToUri(getApplication(), uri, bytes)
            if (ok) {
                postMessage("Saved copy of ${job.outputFileName} to chosen folder")
            } else {
                postMessage("Could not write file to selected destination.")
            }
        }
    }

    fun shareExportedJob(job: ProcessingJobEntity) {
        val file = job.previewPath?.let { File(it) }
        if (file == null || !file.exists()) {
            postMessage("Exported JPEG file no longer exists on device.")
            return
        }
        shareFileWithFeedback(file, "Share ${job.outputFileName}")
    }

    private fun shareFileWithFeedback(file: File, title: String) {
        val ok = ImageIoUtil.shareFile(getApplication(), file, ImageIoUtil.MIME_JPEG, title)
        if (!ok) {
            postMessage("Native sharing unavailable on this device. Use Download instead.")
        }
    }

    // ------------------------------------------------------------------
    // Database & Diagnostics Actions
    // ------------------------------------------------------------------
    fun deleteJob(id: Long) {
        viewModelScope.launch {
            repository.deleteJob(id)
            refreshStorageStats()
            postMessage("Deleted exported JPEG")
        }
    }

    fun clearAllJobs() {
        viewModelScope.launch {
            repository.clearAllJobs()
            refreshStorageStats()
            postMessage("Cleared all history records and exported files")
        }
    }

    fun clearTempCache() {
        viewModelScope.launch {
            val removed = repository.clearTempCache()
            refreshStorageStats()
            postMessage("Removed $removed temporary files")
        }
    }

    fun clearLogs() {
        viewModelScope.launch {
            repository.clearLogs()
            postMessage("Cleared diagnostic logs")
        }
    }

    fun shareDiagnosticLogs() {
        viewModelScope.launch {
            val file = repository.exportLogsFile()
            val ok = ImageIoUtil.shareFile(
                context = getApplication(),
                file = file,
                mimeType = "text/plain",
                title = "Share DL Resize Diagnostic Logs"
            )
            if (!ok) {
                postMessage("Sharing logs is unavailable on this device.")
            }
        }
    }

    // ------------------------------------------------------------------
    // PDF to JPG Result Screen: 6 On-Device Utility Tools
    // Reads converted pages without modifying _pdfToJpg state.
    // ------------------------------------------------------------------
    fun openUtilityToolFromPdfResults(tool: UtilityToolType): Boolean {
        val readyPages = _pdfToJpg.value.pages.filter {
            it.status == PdfPageStatus.READY && it.convertedBitmap != null
        }
        if (readyPages.isEmpty()) {
            postMessage("Convert at least one PDF page to JPG first.")
            return false
        }
        val bitmaps = when (tool) {
            UtilityToolType.JPG_TO_PDF, UtilityToolType.MERGE_IMAGES ->
                readyPages.mapNotNull { it.convertedBitmap }
            else ->
                listOfNotNull(readyPages.first().convertedBitmap)
        }
        if (bitmaps.isEmpty()) {
            postMessage("No converted JPG image available.")
            return false
        }
        val firstPage = readyPages.first()
        val firstBmp = bitmaps.first()
        val origSize = firstPage.jpegBytes?.size ?: 0
        _utilityTool.value = UtilityToolState(
            tool = tool,
            sourceImages = bitmaps,
            previewBitmap = firstBmp,
            originalSizeBytes = origSize,
            jpegQuality = 80,
            targetWidthPx = firstBmp.width.coerceIn(16, 4096),
            targetHeightPx = firstBmp.height.coerceIn(16, 4096),
            lockAspectRatio = true,
            mergeVertical = true,
            mergeSpacingPx = 16,
            cropRect = NormalizedCropRect(0f, 0f, 1f, 1f),
            lockedCropAspect = null,
            originalCropBaseBitmap = firstBmp,
            isProcessing = true
        )
        recomputeUtilityOutput()
        return true
    }

    fun addImagesToUtilityTool(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _utilityTool.update { it.copy(isProcessing = true, errorMessage = null) }
            val decodedList = mutableListOf<Bitmap>()
            for (uri in uris) {
                val bmp = ImageIoUtil.decodeBitmapFromUri(getApplication(), uri, maxDimension = 1800)
                if (bmp != null) decodedList.add(bmp)
            }
            if (decodedList.isEmpty()) {
                _utilityTool.update {
                    it.copy(isProcessing = false, errorMessage = "Could not decode selected image(s).")
                }
                return@launch
            }
            _utilityTool.update { st ->
                st.copy(sourceImages = st.sourceImages + decodedList)
            }
            recomputeUtilityOutput()
        }
    }

    fun removeUtilitySourceImage(index: Int) {
        val current = _utilityTool.value.sourceImages
        if (current.size <= 1 || index !in current.indices) {
            postMessage("At least one image must remain.")
            return
        }
        _utilityTool.update { st ->
            st.copy(
                sourceImages = st.sourceImages.filterIndexed { i, _ -> i != index },
                isProcessing = true,
                errorMessage = null
            )
        }
        recomputeUtilityOutput()
    }

    fun updateUtilityQuality(quality: Int) {
        val clamped = quality.coerceIn(10, 100)
        _utilityTool.update { it.copy(jpegQuality = clamped, isProcessing = true, errorMessage = null) }
        recomputeUtilityOutput()
    }

    fun compressUtilityToTargetKb(targetKb: Int) {
        val src = _utilityTool.value.sourceImages.firstOrNull() ?: return
        val maxBytes = (targetKb.coerceAtLeast(10)) * 1024
        viewModelScope.launch {
            _utilityTool.update { it.copy(isProcessing = true, errorMessage = null) }
            val outcome = withContext(Dispatchers.Default) {
                ExactSizeCompressor.compressStrictlyUnderLimit(
                    bitmap = ImageIoUtil.flattenToSolidBackground(src, Color.WHITE),
                    maxBytesExclusive = maxBytes,
                    minQuality = 5,
                    maxQuality = 95
                )
            }
            when (outcome) {
                is CompressionResult.Success -> {
                    val fileName = ImageIoUtil.buildUniqueJpegFileName("DLResize_Compressed_${targetKb}KB")
                    val tempFile = withContext(Dispatchers.IO) {
                        ImageIoUtil.saveTempBytes(repository.tempDir(), fileName, outcome.bytes)
                    }
                    _utilityTool.update {
                        it.copy(
                            previewBitmap = outcome.previewBitmap,
                            outputBytes = outcome.bytes,
                            outputFile = tempFile,
                            outputFileName = fileName,
                            outputMimeType = ImageIoUtil.MIME_JPEG,
                            outputWidthPx = outcome.widthPx,
                            outputHeightPx = outcome.heightPx,
                            outputSizeBytes = outcome.sizeBytes,
                            jpegQuality = outcome.qualityUsed,
                            isProcessing = false,
                            errorMessage = null
                        )
                    }
                    postMessage("Compressed to ${ImageIoUtil.formatKb(outcome.sizeBytes)} (Q${outcome.qualityUsed})")
                }
                is CompressionResult.Failure -> {
                    _utilityTool.update {
                        it.copy(
                            isProcessing = false,
                            errorMessage = "Could not compress below $targetKb KB without losing readability. Try a higher limit or Resize Image first."
                        )
                    }
                }
            }
        }
    }

    fun applyUtilityResize(widthPx: Int, heightPx: Int) {
        val w = widthPx.coerceIn(16, 4096)
        val h = heightPx.coerceIn(16, 4096)
        _utilityTool.update {
            it.copy(targetWidthPx = w, targetHeightPx = h, isProcessing = true, errorMessage = null)
        }
        recomputeUtilityOutput()
    }

    fun toggleUtilityLockAspect(locked: Boolean) {
        _utilityTool.update { it.copy(lockAspectRatio = locked) }
    }

    fun toggleUtilityMergeVertical(vertical: Boolean) {
        _utilityTool.update { it.copy(mergeVertical = vertical, isProcessing = true, errorMessage = null) }
        recomputeUtilityOutput()
    }

    fun updateUtilityMergeSpacing(spacingPx: Int) {
        _utilityTool.update {
            it.copy(mergeSpacingPx = spacingPx.coerceIn(0, 120), isProcessing = true, errorMessage = null)
        }
        recomputeUtilityOutput()
    }

    fun updateUtilityCropRect(rect: NormalizedCropRect) {
        val safeLeft = rect.left.coerceIn(0f, 0.90f)
        val safeTop = rect.top.coerceIn(0f, 0.90f)
        val safeRect = NormalizedCropRect(
            left = safeLeft,
            top = safeTop,
            right = rect.right.coerceIn((safeLeft + 0.08f).coerceAtMost(1f), 1f),
            bottom = rect.bottom.coerceIn((safeTop + 0.08f).coerceAtMost(1f), 1f)
        )
        _utilityTool.update { it.copy(cropRect = safeRect, errorMessage = null) }
        recomputeUtilityOutput()
    }

    /** Zero-flicker update while user drags corners/edges/inside box on FreeCropCanvas. */
    fun updateUtilityCropRectLive(rect: NormalizedCropRect) {
        val safeLeft = rect.left.coerceIn(0f, 0.90f)
        val safeTop = rect.top.coerceIn(0f, 0.90f)
        val safeRect = NormalizedCropRect(
            left = safeLeft,
            top = safeTop,
            right = rect.right.coerceIn((safeLeft + 0.08f).coerceAtMost(1f), 1f),
            bottom = rect.bottom.coerceIn((safeTop + 0.08f).coerceAtMost(1f), 1f)
        )
        _utilityTool.update { it.copy(cropRect = safeRect, isProcessing = false, errorMessage = null) }
    }

    fun commitUtilityCrop(rect: NormalizedCropRect) {
        updateUtilityCropRectLive(rect)
        recomputeUtilityOutput()
    }

    fun setUtilityCropAspect(ratio: Float?) {
        val src = _utilityTool.value.sourceImages.firstOrNull() ?: return
        val nextRect = if (ratio == null) {
            _utilityTool.value.cropRect
        } else {
            ImageUtilityEngine.fitAspectCropRect(src.width, src.height, ratio)
        }
        _utilityTool.update {
            it.copy(lockedCropAspect = ratio, cropRect = nextRect, isProcessing = false, errorMessage = null)
        }
        recomputeUtilityOutput()
    }

    fun rotateUtility90() {
        val src = _utilityTool.value.sourceImages.firstOrNull() ?: return
        viewModelScope.launch {
            val rotated = withContext(Dispatchers.Default) {
                ImageUtilityEngine.rotateBitmap90(src)
            }
            _utilityTool.update {
                it.copy(
                    sourceImages = listOf(rotated) + it.sourceImages.drop(1),
                    cropRect = NormalizedCropRect(0f, 0f, 1f, 1f),
                    lockedCropAspect = null,
                    errorMessage = null
                )
            }
            recomputeUtilityOutput()
        }
    }

    fun flipUtilityHorizontal() {
        val src = _utilityTool.value.sourceImages.firstOrNull() ?: return
        viewModelScope.launch {
            val flipped = withContext(Dispatchers.Default) {
                ImageUtilityEngine.flipBitmapHorizontal(src)
            }
            _utilityTool.update {
                it.copy(
                    sourceImages = listOf(flipped) + it.sourceImages.drop(1),
                    errorMessage = null
                )
            }
            recomputeUtilityOutput()
        }
    }

    fun flipUtilityVertical() {
        val src = _utilityTool.value.sourceImages.firstOrNull() ?: return
        viewModelScope.launch {
            val flipped = withContext(Dispatchers.Default) {
                ImageUtilityEngine.flipBitmapVertical(src)
            }
            _utilityTool.update {
                it.copy(
                    sourceImages = listOf(flipped) + it.sourceImages.drop(1),
                    errorMessage = null
                )
            }
            recomputeUtilityOutput()
        }
    }

    fun resetUtilityCrop() {
        val base = _utilityTool.value.originalCropBaseBitmap
        _utilityTool.update {
            it.copy(
                sourceImages = if (base != null) listOf(base) + it.sourceImages.drop(1) else it.sourceImages,
                cropRect = NormalizedCropRect(0f, 0f, 1f, 1f),
                lockedCropAspect = null,
                errorMessage = null
            )
        }
        recomputeUtilityOutput()
    }

    fun rebuildUtilityPdf() {
        _utilityTool.update { it.copy(isProcessing = true, errorMessage = null) }
        recomputeUtilityOutput()
    }

    private fun recomputeUtilityOutput() {
        val st = _utilityTool.value
        val sources = st.sourceImages
        if (sources.isEmpty()) {
            _utilityTool.update { it.copy(isProcessing = false, errorMessage = "No source image available.") }
            return
        }
        viewModelScope.launch {
            runCatching {
                when (st.tool) {
                    UtilityToolType.JPG_TO_PDF -> {
                        val fileName = ImageIoUtil.buildUniqueJpegFileName("DLResize_PDF")
                            .removeSuffix(".jpg") + ".pdf"
                        val outFile = File(repository.tempDir(), fileName)
                        val result = ImageUtilityEngine.buildPdfFromBitmaps(sources, outFile)
                        val bytes = withContext(Dispatchers.IO) { outFile.readBytes() }
                        _utilityTool.update {
                            it.copy(
                                previewBitmap = sources.first(),
                                outputBytes = bytes,
                                outputFile = result.file,
                                outputFileName = fileName,
                                outputMimeType = ImageUtilityEngine.MIME_PDF,
                                outputWidthPx = sources.first().width,
                                outputHeightPx = sources.first().height,
                                outputSizeBytes = bytes.size,
                                isProcessing = false,
                                errorMessage = null
                            )
                        }
                    }

                    UtilityToolType.COMPRESS_JPG -> {
                        val src = sources.first()
                        val bytes = withContext(Dispatchers.Default) {
                            ImageUtilityEngine.compressJpeg(src, st.jpegQuality)
                        }
                        val fileName = ImageIoUtil.buildUniqueJpegFileName("DLResize_Compressed_Q${st.jpegQuality}")
                        val outFile = withContext(Dispatchers.IO) {
                            ImageIoUtil.saveTempBytes(repository.tempDir(), fileName, bytes)
                        }
                        _utilityTool.update {
                            it.copy(
                                previewBitmap = src,
                                outputBytes = bytes,
                                outputFile = outFile,
                                outputFileName = fileName,
                                outputMimeType = ImageIoUtil.MIME_JPEG,
                                outputWidthPx = src.width,
                                outputHeightPx = src.height,
                                outputSizeBytes = bytes.size,
                                isProcessing = false,
                                errorMessage = null
                            )
                        }
                    }

                    UtilityToolType.RESIZE_IMAGE -> {
                        val src = sources.first()
                        val resized = withContext(Dispatchers.Default) {
                            ImageUtilityEngine.resizeCustom(src, st.targetWidthPx, st.targetHeightPx)
                        }
                        val bytes = withContext(Dispatchers.Default) {
                            ImageUtilityEngine.compressJpeg(resized, 92)
                        }
                        val fileName = ImageIoUtil.buildUniqueJpegFileName(
                            "DLResize_Resized_${resized.width}x${resized.height}"
                        )
                        val outFile = withContext(Dispatchers.IO) {
                            ImageIoUtil.saveTempBytes(repository.tempDir(), fileName, bytes)
                        }
                        _utilityTool.update {
                            it.copy(
                                previewBitmap = resized,
                                outputBytes = bytes,
                                outputFile = outFile,
                                outputFileName = fileName,
                                outputMimeType = ImageIoUtil.MIME_JPEG,
                                outputWidthPx = resized.width,
                                outputHeightPx = resized.height,
                                outputSizeBytes = bytes.size,
                                isProcessing = false,
                                errorMessage = null
                            )
                        }
                    }

                    UtilityToolType.IMAGE_TO_PNG -> {
                        val src = sources.first()
                        val bytes = withContext(Dispatchers.Default) {
                            ImageUtilityEngine.encodePng(src)
                        }
                        val fileName = ImageIoUtil.buildUniqueJpegFileName("DLResize_Converted")
                            .removeSuffix(".jpg") + ".png"
                        val outFile = withContext(Dispatchers.IO) {
                            ImageIoUtil.saveTempBytes(repository.tempDir(), fileName, bytes)
                        }
                        _utilityTool.update {
                            it.copy(
                                previewBitmap = src,
                                outputBytes = bytes,
                                outputFile = outFile,
                                outputFileName = fileName,
                                outputMimeType = ImageUtilityEngine.MIME_PNG,
                                outputWidthPx = src.width,
                                outputHeightPx = src.height,
                                outputSizeBytes = bytes.size,
                                isProcessing = false,
                                errorMessage = null
                            )
                        }
                    }

                    UtilityToolType.MERGE_IMAGES -> {
                        val merged = withContext(Dispatchers.Default) {
                            ImageUtilityEngine.mergeBitmaps(
                                sources = sources,
                                vertical = st.mergeVertical,
                                spacingPx = st.mergeSpacingPx
                            )
                        }
                        val bytes = withContext(Dispatchers.Default) {
                            ImageUtilityEngine.compressJpeg(merged, 92)
                        }
                        val fileName = ImageIoUtil.buildUniqueJpegFileName(
                            "DLResize_Merged_${sources.size}p"
                        )
                        val outFile = withContext(Dispatchers.IO) {
                            ImageIoUtil.saveTempBytes(repository.tempDir(), fileName, bytes)
                        }
                        _utilityTool.update {
                            it.copy(
                                previewBitmap = merged,
                                outputBytes = bytes,
                                outputFile = outFile,
                                outputFileName = fileName,
                                outputMimeType = ImageIoUtil.MIME_JPEG,
                                outputWidthPx = merged.width,
                                outputHeightPx = merged.height,
                                outputSizeBytes = bytes.size,
                                isProcessing = false,
                                errorMessage = null
                            )
                        }
                    }

                    UtilityToolType.CROP_IMAGE, UtilityToolType.FREE_CROP -> {
                        val src = sources.first()
                        val cropped = withContext(Dispatchers.Default) {
                            ImageUtilityEngine.cropNormalized(src, st.cropRect)
                        }
                        val bytes = withContext(Dispatchers.Default) {
                            ImageUtilityEngine.compressJpeg(cropped, 92)
                        }
                        val fileName = ImageIoUtil.buildUniqueJpegFileName(
                            "DLResize_Cropped_${cropped.width}x${cropped.height}"
                        )
                        val outFile = withContext(Dispatchers.IO) {
                            ImageIoUtil.saveTempBytes(repository.tempDir(), fileName, bytes)
                        }
                        _utilityTool.update {
                            it.copy(
                                previewBitmap = cropped,
                                outputBytes = bytes,
                                outputFile = outFile,
                                outputFileName = fileName,
                                outputMimeType = ImageIoUtil.MIME_JPEG,
                                outputWidthPx = cropped.width,
                                outputHeightPx = cropped.height,
                                outputSizeBytes = bytes.size,
                                isProcessing = false,
                                errorMessage = null
                            )
                        }
                    }
                }
            }.onFailure { err ->
                _utilityTool.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = err.message ?: "Failed to process image."
                    )
                }
            }
        }
    }

    fun saveUtilityOutput() {
        val st = _utilityTool.value
        val bytes = st.outputBytes ?: run {
            postMessage("Nothing ready to download yet.")
            return
        }
        val fileName = st.outputFileName ?: return
        viewModelScope.launch {
            if (st.outputMimeType == ImageIoUtil.MIME_JPEG) {
                val uri = ImageIoUtil.saveToGallery(getApplication(), bytes, fileName, ImageIoUtil.MIME_JPEG)
                if (uri != null) {
                    repository.log("INFO", "UTILITY_${st.tool.name}", "Saved $fileName (${bytes.size} bytes)")
                    postMessage("Saved $fileName to Pictures/DL Resize (${ImageIoUtil.formatKb(bytes.size)})")
                } else {
                    postMessage("Failed to save JPEG to gallery.")
                }
            } else {
                val uri = ImageUtilityEngine.saveDocumentToDevice(
                    context = getApplication(),
                    bytes = bytes,
                    fileName = fileName,
                    mimeType = st.outputMimeType
                )
                if (uri != null) {
                    repository.log("INFO", "UTILITY_${st.tool.name}", "Saved $fileName (${bytes.size} bytes)")
                    postMessage("Saved $fileName to Downloads/DL Resize (${ImageIoUtil.formatKb(bytes.size)})")
                } else {
                    postMessage("Failed to save file to Downloads.")
                }
            }
        }
    }

    fun shareUtilityOutput() {
        val st = _utilityTool.value
        val file = st.outputFile ?: run {
            postMessage("Output file not ready to share yet.")
            return
        }
        val ok = ImageIoUtil.shareFile(
            context = getApplication(),
            file = file,
            mimeType = st.outputMimeType,
            title = "Share ${st.tool.title}"
        )
        if (!ok) {
            postMessage("Native sharing unavailable on this device. Use Download instead.")
        }
    }
}
