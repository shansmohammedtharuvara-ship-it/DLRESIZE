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
import com.example.processing.BackgroundRemover
import com.example.processing.CompressionResult
import com.example.processing.EnhancementParams
import com.example.processing.ExactSizeCompressor
import com.example.processing.ImageEnhancer
import com.example.processing.ImageIoUtil
import com.example.processing.NormalizedCropRect
import com.example.processing.PassportFramingDetector
import com.example.processing.SignatureProcessor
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
    val edgeFeather: Float = 0.72f,
    val zoom: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val showGrid: Boolean = true,
    val showBefore: Boolean = false,
    val enhancement: EnhancementParams = EnhancementParams(),
    val enforceStrict20Kb: Boolean = true,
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

    // Independent state for all 5 image workflows
    private val _photoResizer = MutableStateFlow(SimpleResizeState())
    val photoResizer: StateFlow<SimpleResizeState> = _photoResizer.asStateFlow()

    private val _photoEditing = MutableStateFlow(PassportWorkbenchState(enforceStrict20Kb = false))
    val photoEditing: StateFlow<PassportWorkbenchState> = _photoEditing.asStateFlow()

    private val _signatureCrop = MutableStateFlow(SignatureCropState())
    val signatureCrop: StateFlow<SignatureCropState> = _signatureCrop.asStateFlow()

    private val _signatureResizer = MutableStateFlow(SimpleResizeState())
    val signatureResizer: StateFlow<SimpleResizeState> = _signatureResizer.asStateFlow()

    private val _passportEditor = MutableStateFlow(PassportWorkbenchState(enforceStrict20Kb = true))
    val passportEditor: StateFlow<PassportWorkbenchState> = _passportEditor.asStateFlow()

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
    // Workflow 1: Photo Resizer (420 × 525 px, JPEG strictly < 20 KB)
    // ------------------------------------------------------------------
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
            postMessage("Cannot save: file must be a genuine JPEG strictly below 20 KB.")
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
        val wfType = if (isPassportMode) WorkflowType.PASSPORT_EDITOR else WorkflowType.PHOTO_EDITING
        val prefix = if (isPassportMode) "DLResize_Passport_420x525" else "DLResize_Edited_420x525"

        viewModelScope.launch {
            val bgColor = runCatching {
                Color.parseColor(preferences.value.defaultBackgroundHex)
            }.getOrDefault(BackgroundRemover.STANDARD_ROYAL_BLUE)

            flow.value = PassportWorkbenchState(
                isProcessing = true,
                showGrid = preferences.value.showGridByDefault,
                backgroundColor = bgColor,
                enforceStrict20Kb = isPassportMode,
                detectionSummary = "Detecting person, face & shoulders on-device…"
            )
            val decoded = ImageIoUtil.decodeBitmapFromUri(getApplication(), uri, maxDimension = 1280)
            if (decoded == null) {
                flow.value = PassportWorkbenchState(
                    enforceStrict20Kb = isPassportMode,
                    errorMessage = "Could not load selected photograph."
                )
                repository.log("ERROR", tag, "Failed to decode source URI")
                return@launch
            }

            runCatching {
                val seg = BackgroundRemover.removeAndReplaceBackground(
                    source = decoded,
                    backgroundColor = bgColor,
                    edgeFeatherStrength = 0.72f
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
                    edgeFeather = 0.72f,
                    zoom = 1f,
                    offsetX = 0f,
                    offsetY = 0f,
                    showGrid = preferences.value.showGridByDefault,
                    enhancement = enhancement,
                    enforceStrict20Kb = isPassportMode,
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
                    enforceStrict20Kb = isPassportMode,
                    detectionSummary = "On-device ML model unavailable — manual crop ready",
                    errorMessage = "Background segmentation error: ${err.localizedMessage ?: "unknown"}",
                    isProcessing = false
                )
                repository.log("ERROR", tag, "ML Kit error: ${err.message}")
            }
        }
    }

    fun updateWorkbenchToggleBgRemoval(isPassportMode: Boolean, removeBg: Boolean) {
        workbenchFlow(isPassportMode).update { it.copy(removeBackground = removeBg) }
        recomputeWorkbenchOutput(isPassportMode)
    }

    fun updateWorkbenchBackgroundColor(isPassportMode: Boolean, colorInt: Int) {
        val flow = workbenchFlow(isPassportMode)
        val st = flow.value
        val src = st.originalBitmap ?: return
        val mask = st.maskData ?: return
        viewModelScope.launch {
            flow.update { it.copy(backgroundColor = colorInt, removeBackground = true) }
            val recomposited = BackgroundRemover.recomposite(
                source = src,
                mask = mask,
                maskW = st.maskWidth,
                maskH = st.maskHeight,
                bgColor = colorInt,
                featherStrength = st.edgeFeather
            )
            flow.update { it.copy(compositedBitmap = recomposited) }
            recomputeWorkbenchOutput(isPassportMode)
        }
    }

    fun updateWorkbenchEdgeFeather(isPassportMode: Boolean, feather: Float) {
        val flow = workbenchFlow(isPassportMode)
        val st = flow.value
        val src = st.originalBitmap ?: return
        val mask = st.maskData ?: return
        viewModelScope.launch {
            flow.update { it.copy(edgeFeather = feather) }
            val recomposited = BackgroundRemover.recomposite(
                source = src,
                mask = mask,
                maskW = st.maskWidth,
                maskH = st.maskHeight,
                bgColor = st.backgroundColor,
                featherStrength = feather
            )
            flow.update { it.copy(compositedBitmap = recomposited) }
            recomputeWorkbenchOutput(isPassportMode)
        }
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

    fun toggleWorkbenchStrict20Kb(isPassportMode: Boolean, enabled: Boolean) {
        workbenchFlow(isPassportMode).update { it.copy(enforceStrict20Kb = enabled) }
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
                if (st.enforceStrict20Kb) {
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
        if (st.enforceStrict20Kb && bytes.size >= ExactSizeCompressor.STRICT_MAX_BYTES) {
            postMessage("Cannot save: passport photo must be strictly below 20 KB.")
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
            enforceStrict20Kb = isPassportMode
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
    // Workflow 4: Signature Resizer (512 × 128 px, JPEG strictly < 20 KB)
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
            postMessage("Cannot save: signature must be a genuine JPEG strictly below 20 KB.")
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
}
