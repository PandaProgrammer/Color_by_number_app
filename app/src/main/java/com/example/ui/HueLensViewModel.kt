package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.ColorKeyAiParser
import com.example.cv.ColorByNumberCvEngine
import com.example.cv.SampleWorksheets
import com.example.model.AppScreen
import com.example.model.CaptureMode
import com.example.model.ColorSwatch
import com.example.model.CvParameters
import com.example.model.EditHistoryEntry
import com.example.model.HueLensUiState
import com.example.model.ProcessingStage
import com.example.model.ProjectResult
import com.example.model.StudioViewMode
import com.example.util.ImageUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "HueLensViewModel"

class HueLensViewModel(application: Application) : AndroidViewModel(application) {

    private val aiParser = ColorKeyAiParser()
    private val _uiState = MutableStateFlow(
        HueLensUiState(samples = SampleWorksheets.specs)
    )
    val uiState: StateFlow<HueLensUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null
    private var lastBaseAssignments: Map<Int, Int> = emptyMap()
    private var lastBasePalette: List<ColorSwatch> = emptyList()

    init {
        generateSampleThumbnails()
    }

    private fun generateSampleThumbnails() {
        viewModelScope.launch(Dispatchers.Default) {
            val thumbs = mutableMapOf<String, Bitmap>()
            for (spec in SampleWorksheets.specs) {
                try {
                    val sample = SampleWorksheets.build(spec.id, width = 360, height = 430)
                    val params = CvParameters(inkThresholdOffset = 0.14f, gapCloseRadius = 1)
                    val scene = ColorByNumberCvEngine.segment(sample.lineArtBitmap, params)
                    val assignments = ColorByNumberCvEngine.assignSeedsToRegions(
                        scene = scene,
                        seeds = sample.seeds,
                        palette = spec.palette
                    )
                    val painted = ColorByNumberCvEngine.renderPaintedPreview(
                        original = sample.lineArtBitmap,
                        scene = scene,
                        palette = spec.palette,
                        assignments = assignments,
                        params = params
                    )
                    thumbs[spec.id] = painted
                } catch (e: Exception) {
                    Log.e(TAG, "Failed generating sample thumbnail ${spec.id}", e)
                }
            }
            _uiState.update { it.copy(sampleThumbnails = thumbs) }
        }
    }

    fun setCaptureMode(mode: CaptureMode) {
        _uiState.update {
            it.copy(
                captureMode = mode,
                keyUri = if (mode == CaptureMode.SINGLE_SHEET) null else it.keyUri,
                keyPreviewBitmap = if (mode == CaptureMode.SINGLE_SHEET) null else it.keyPreviewBitmap
            )
        }
    }

    fun onCanvasSelected(uri: Uri) {
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) {
                ImageUtils.loadOrientedBitmap(getApplication(), uri, maxDimension = 920)
            }
            if (bmp == null) {
                _uiState.update {
                    it.copy(errorMessage = "Could not open the selected image. Please choose another photo.")
                }
                return@launch
            }
            _uiState.update {
                it.copy(
                    canvasUri = uri,
                    canvasPreviewBitmap = bmp,
                    errorMessage = null,
                    currentScreen = AppScreen.Capture
                )
            }
        }
    }

    fun onKeySelected(uri: Uri) {
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) {
                ImageUtils.loadOrientedBitmap(getApplication(), uri, maxDimension = 920)
            }
            if (bmp == null) {
                _uiState.update {
                    it.copy(errorMessage = "Could not open the color key photo. Please try again.")
                }
                return@launch
            }
            _uiState.update {
                it.copy(
                    keyUri = uri,
                    keyPreviewBitmap = bmp,
                    captureMode = CaptureMode.SEPARATE_KEY,
                    errorMessage = null,
                    currentScreen = AppScreen.Capture
                )
            }
        }
    }

    fun openCaptureScreen() {
        _uiState.update { it.copy(currentScreen = AppScreen.Capture, errorMessage = null) }
    }

    fun navigateBack() {
        val screen = _uiState.value.currentScreen
        when (screen) {
            AppScreen.Processing -> cancelAnalysis()
            AppScreen.Studio -> _uiState.update {
                it.copy(
                    currentScreen = AppScreen.Home,
                    selectedRegionId = null,
                    showCvSheet = false,
                    editingSwatch = null,
                    infoBanner = null
                )
            }
            AppScreen.Capture -> _uiState.update {
                it.copy(currentScreen = AppScreen.Home, errorMessage = null)
            }
            AppScreen.Home -> Unit
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun dismissInfoBanner() {
        _uiState.update { it.copy(infoBanner = null) }
    }

    fun cancelAnalysis() {
        activeJob?.cancel()
        activeJob = null
        _uiState.update {
            it.copy(
                currentScreen = if (it.canvasPreviewBitmap != null) AppScreen.Capture else AppScreen.Home,
                processingProgress = 0f,
                processingStage = ProcessingStage.PREPARING
            )
        }
    }

    fun openSampleWorksheet(sampleId: String) {
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    currentScreen = AppScreen.Processing,
                    processingStage = ProcessingStage.SEGMENTING_REGIONS,
                    processingProgress = 0.35f,
                    errorMessage = null
                )
            }
            try {
                val result = withContext(Dispatchers.Default) {
                    val sample = SampleWorksheets.build(sampleId, width = 760, height = 910)
                    val params = CvParameters()
                    val scene = ColorByNumberCvEngine.segment(sample.lineArtBitmap, params)
                    val assignments = ColorByNumberCvEngine.assignSeedsToRegions(
                        scene = scene,
                        seeds = sample.seeds,
                        palette = sample.spec.palette
                    )
                    val painted = ColorByNumberCvEngine.renderPaintedPreview(
                        original = sample.lineArtBitmap,
                        scene = scene,
                        palette = sample.spec.palette,
                        assignments = assignments,
                        params = params
                    )
                    val mask = ColorByNumberCvEngine.renderInkMaskPreview(scene)

                    ProjectResult(
                        id = sample.spec.id,
                        title = sample.spec.title,
                        isSample = true,
                        originalBitmap = sample.lineArtBitmap,
                        paintedBitmap = painted,
                        inkMaskBitmap = mask,
                        palette = sample.spec.palette,
                        seeds = sample.seeds,
                        scene = scene,
                        regionAssignments = assignments,
                        cvParams = params,
                        aiNote = "Built-in sample segmented live by the on-device CV engine."
                    )
                }

                lastBaseAssignments = result.regionAssignments
                lastBasePalette = result.palette

                _uiState.update {
                    it.copy(
                        currentScreen = AppScreen.Studio,
                        activeProject = result,
                        studioViewMode = StudioViewMode.SPLIT,
                        splitFraction = 0.50f,
                        selectedSwatchNumber = result.palette.firstOrNull()?.number,
                        selectedRegionId = null,
                        editHistory = emptyList(),
                        processingProgress = 1f,
                        infoBanner = "Drag the divider to compare, or switch to Painted and tap any shape to repaint."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Sample CV processing failed", e)
                _uiState.update {
                    it.copy(
                        currentScreen = AppScreen.Home,
                        errorMessage = e.localizedMessage ?: "Failed to process sample worksheet."
                    )
                }
            }
        }
    }

    fun startAnalysis() {
        val state = _uiState.value
        val canvasBmp = state.canvasPreviewBitmap
        if (canvasBmp == null) {
            _uiState.update { it.copy(errorMessage = "Please capture or pick your color-by-number photo first.") }
            return
        }
        val keyBmp = if (state.captureMode == CaptureMode.SEPARATE_KEY) state.keyPreviewBitmap else null
        if (state.captureMode == CaptureMode.SEPARATE_KEY && keyBmp == null) {
            _uiState.update { it.copy(errorMessage = "Please add the separate color key photo, or switch to Sheet & Key Together.") }
            return
        }

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    currentScreen = AppScreen.Processing,
                    processingStage = ProcessingStage.PREPARING,
                    processingProgress = 0.12f,
                    errorMessage = null
                )
            }
            try {
                // Stage 1: Parse Color Key & Number Coordinates via Firebase AI Logic
                _uiState.update {
                    it.copy(
                        processingStage = ProcessingStage.READING_KEY,
                        processingProgress = 0.30f
                    )
                }
                val aiOutput = aiParser.analyzeWorksheet(
                    canvasBitmap = canvasBmp,
                    separateKeyBitmap = keyBmp
                )

                // Stage 2: On-device Computer Vision segmentation
                _uiState.update {
                    it.copy(
                        processingStage = ProcessingStage.SEGMENTING_REGIONS,
                        processingProgress = 0.68f
                    )
                }
                val params = CvParameters()
                val project = withContext(Dispatchers.Default) {
                    val scene = ColorByNumberCvEngine.segment(canvasBmp, params)
                    val assignments = ColorByNumberCvEngine.assignSeedsToRegions(
                        scene = scene,
                        seeds = aiOutput.seeds,
                        palette = aiOutput.palette
                    )

                    _uiState.update {
                        it.copy(
                            processingStage = ProcessingStage.PAINTING_PREVIEW,
                            processingProgress = 0.88f
                        )
                    }

                    val painted = ColorByNumberCvEngine.renderPaintedPreview(
                        original = canvasBmp,
                        scene = scene,
                        palette = aiOutput.palette,
                        assignments = assignments,
                        params = params
                    )
                    val inkMask = ColorByNumberCvEngine.renderInkMaskPreview(scene)

                    ProjectResult(
                        id = "scan_${System.currentTimeMillis()}",
                        title = aiOutput.title,
                        isSample = false,
                        originalBitmap = canvasBmp,
                        paintedBitmap = painted,
                        inkMaskBitmap = inkMask,
                        palette = aiOutput.palette,
                        seeds = aiOutput.seeds,
                        scene = scene,
                        regionAssignments = assignments,
                        cvParams = params,
                        aiNote = aiOutput.note
                    )
                }

                lastBaseAssignments = project.regionAssignments
                lastBasePalette = project.palette

                val banner = when {
                    !aiOutput.keyFound -> "Some colors in the key looked faint. Tap any swatch below to fine-tune it."
                    project.regionAssignments.isEmpty() -> "No enclosed regions matched automatically. Try adjusting CV Ink threshold or tap regions to paint."
                    else -> "Found ${project.palette.size} colors and filled ${project.regionAssignments.size} regions."
                }

                _uiState.update {
                    it.copy(
                        currentScreen = AppScreen.Studio,
                        activeProject = project,
                        studioViewMode = StudioViewMode.SPLIT,
                        splitFraction = 0.50f,
                        selectedSwatchNumber = project.palette.firstOrNull()?.number,
                        selectedRegionId = null,
                        editHistory = emptyList(),
                        processingProgress = 1f,
                        infoBanner = banner
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Analysis timed out", e)
                _uiState.update {
                    it.copy(
                        currentScreen = AppScreen.Capture,
                        errorMessage = "Analysis timed out. Please check your connection and try again."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Worksheet analysis failed", e)
                _uiState.update {
                    it.copy(
                        currentScreen = AppScreen.Capture,
                        errorMessage = e.localizedMessage ?: "Failed to analyze color-by-number photo."
                    )
                }
            }
        }
    }

    fun setStudioViewMode(mode: StudioViewMode) {
        _uiState.update { it.copy(studioViewMode = mode) }
    }

    fun setSplitFraction(fraction: Float) {
        _uiState.update { it.copy(splitFraction = fraction.coerceIn(0.05f, 0.95f)) }
    }

    fun selectSwatch(number: Int) {
        _uiState.update { it.copy(selectedSwatchNumber = number) }
    }

    fun openSwatchEditor(swatch: ColorSwatch) {
        _uiState.update { it.copy(editingSwatch = swatch) }
    }

    fun closeSwatchEditor() {
        _uiState.update { it.copy(editingSwatch = null) }
    }

    fun setShowCvSheet(show: Boolean) {
        _uiState.update { it.copy(showCvSheet = show) }
    }

    fun onCanvasTap(normX: Float, normY: Float) {
        val state = _uiState.value
        val project = state.activeProject ?: return
        val regionId = project.scene.regionAtNormalized(normX, normY)
        if (regionId < 1) return

        val swatchNum = state.selectedSwatchNumber
        if (state.paintOnTapEnabled && swatchNum != null) {
            val previousNum = project.regionAssignments[regionId]
            if (previousNum == swatchNum) {
                _uiState.update { it.copy(selectedRegionId = regionId) }
                return
            }
            pushHistory(project)
            val updatedAssignments = project.regionAssignments.toMutableMap().apply {
                put(regionId, swatchNum)
            }
            rerenderProject(
                project = project,
                newAssignments = updatedAssignments,
                newPalette = project.palette,
                newParams = project.cvParams,
                resegment = false,
                selectedRegionId = regionId
            )
        } else {
            _uiState.update { it.copy(selectedRegionId = regionId) }
        }
    }

    fun applySwatchEdit(number: Int, newName: String, newHex: String) {
        val project = _uiState.value.activeProject ?: return
        val safeHex = ColorSwatch.formatHex(ColorSwatch.parseSafeColor(newHex))
        pushHistory(project)
        val updatedPalette = project.palette.map { swatch ->
            if (swatch.number == number) {
                swatch.copy(name = newName.trim().ifBlank { swatch.name }, hexColor = safeHex)
            } else {
                swatch
            }
        }
        _uiState.update { it.copy(editingSwatch = null) }
        rerenderProject(
            project = project,
            newAssignments = project.regionAssignments,
            newPalette = updatedPalette,
            newParams = project.cvParams,
            resegment = false,
            selectedRegionId = _uiState.value.selectedRegionId
        )
    }

    fun updateCvParameters(newParams: CvParameters, resegment: Boolean) {
        val project = _uiState.value.activeProject ?: return
        rerenderProject(
            project = project,
            newAssignments = project.regionAssignments,
            newPalette = project.palette,
            newParams = newParams,
            resegment = resegment,
            selectedRegionId = _uiState.value.selectedRegionId
        )
    }

    fun undoEdit() {
        val state = _uiState.value
        val project = state.activeProject ?: return
        val last = state.editHistory.lastOrNull() ?: return
        val remaining = state.editHistory.dropLast(1)
        _uiState.update { it.copy(editHistory = remaining) }
        rerenderProject(
            project = project,
            newAssignments = last.regionAssignments,
            newPalette = last.palette,
            newParams = project.cvParams,
            resegment = false,
            selectedRegionId = null
        )
    }

    fun resetEdits() {
        val project = _uiState.value.activeProject ?: return
        _uiState.update { it.copy(editHistory = emptyList(), selectedRegionId = null) }
        rerenderProject(
            project = project,
            newAssignments = lastBaseAssignments,
            newPalette = lastBasePalette,
            newParams = CvParameters(),
            resegment = true,
            selectedRegionId = null
        )
    }

    private fun pushHistory(project: ProjectResult) {
        _uiState.update { state ->
            val trimmed = (state.editHistory + EditHistoryEntry(project.regionAssignments, project.palette)).takeLast(20)
            state.copy(editHistory = trimmed)
        }
    }

    private fun rerenderProject(
        project: ProjectResult,
        newAssignments: Map<Int, Int>,
        newPalette: List<ColorSwatch>,
        newParams: CvParameters,
        resegment: Boolean,
        selectedRegionId: Int?
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isRecomputingCv = true) }
            try {
                val updated = withContext(Dispatchers.Default) {
                    val scene = if (resegment) {
                        ColorByNumberCvEngine.segment(project.originalBitmap, newParams)
                    } else {
                        project.scene
                    }
                    val assignments = if (resegment) {
                        ColorByNumberCvEngine.assignSeedsToRegions(scene, project.seeds, newPalette)
                    } else {
                        newAssignments
                    }
                    val painted = ColorByNumberCvEngine.renderPaintedPreview(
                        original = project.originalBitmap,
                        scene = scene,
                        palette = newPalette,
                        assignments = assignments,
                        params = newParams
                    )
                    val mask = if (resegment) {
                        ColorByNumberCvEngine.renderInkMaskPreview(scene)
                    } else {
                        project.inkMaskBitmap
                    }
                    project.copy(
                        scene = scene,
                        regionAssignments = assignments,
                        palette = newPalette,
                        cvParams = newParams,
                        paintedBitmap = painted,
                        inkMaskBitmap = mask
                    )
                }
                _uiState.update {
                    it.copy(
                        activeProject = updated,
                        isRecomputingCv = false,
                        selectedRegionId = selectedRegionId
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed recomputing CV preview", e)
                _uiState.update {
                    it.copy(
                        isRecomputingCv = false,
                        errorMessage = e.localizedMessage ?: "Failed to update preview."
                    )
                }
            }
        }
    }
}
