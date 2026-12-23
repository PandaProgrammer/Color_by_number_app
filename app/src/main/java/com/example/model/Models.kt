package com.example.model

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import kotlin.math.roundToInt

enum class CaptureMode {
    SINGLE_SHEET,
    SEPARATE_KEY
}

enum class StudioViewMode {
    SPLIT,
    PAINTED,
    ORIGINAL,
    INK_MASK
}

enum class ProcessingStage {
    PREPARING,
    READING_KEY,
    SEGMENTING_REGIONS,
    PAINTING_PREVIEW
}

data class ColorSwatch(
    val number: Int,
    val name: String,
    val hexColor: String
) {
    val argb: Int
        get() = parseSafeColor(hexColor)

    companion object {
        fun parseSafeColor(hex: String): Int {
            val cleaned = hex.trim().removePrefix("#")
            return try {
                when (cleaned.length) {
                    6 -> Color.parseColor("#$cleaned")
                    8 -> Color.parseColor("#$cleaned")
                    3 -> {
                        val expanded = cleaned.map { "$it$it" }.joinToString("")
                        Color.parseColor("#$expanded")
                    }
                    else -> Color.parseColor("#D9533F")
                }
            } catch (_: IllegalArgumentException) {
                Color.parseColor("#D9533F")
            }
        }

        fun formatHex(argb: Int): String {
            val r = Color.red(argb)
            val g = Color.green(argb)
            val b = Color.blue(argb)
            return String.format("#%02X%02X%02X", r, g, b)
        }
    }
}

data class NumberSeed(
    val number: Int,
    val normX: Float,
    val normY: Float,
    val regionLabel: String = ""
)

data class CvRegion(
    val id: Int,
    val assignedNumber: Int,
    val pixelCount: Int,
    val centroidX: Float,
    val centroidY: Float,
    val areaPercent: Float,
    val isBackground: Boolean
)

data class CvParameters(
    val inkThresholdOffset: Float = 0.14f,
    val gapCloseRadius: Int = 1,
    val preserveInkLines: Boolean = true,
    val hidePrintedNumbers: Boolean = true,
    val fillOpacity: Float = 0.94f,
    val showRegionPins: Boolean = false
)

data class AiParseOutput(
    val title: String,
    val palette: List<ColorSwatch>,
    val seeds: List<NumberSeed>,
    val keyFound: Boolean,
    val note: String
)

data class SegmentedScene(
    val width: Int,
    val height: Int,
    val regionMap: IntArray, // -1 = boundary ink, 0 = unassigned small noise, >=1 = region ID
    val boundaryInkMask: BooleanArray, // true if structural outline edge (not tiny isolated digit)
    val allInkMask: BooleanArray, // raw adaptive threshold dark pixels
    val regions: List<CvRegion>,
    val grayscaleLuma: IntArray
) {
    fun regionAtNormalized(nx: Float, ny: Float): Int {
        val x = (nx.coerceIn(0f, 1f) * (width - 1)).roundToInt()
        val y = (ny.coerceIn(0f, 1f) * (height - 1)).roundToInt()
        val direct = regionMap[y * width + x]
        if (direct >= 1) return direct
        // Search tiny neighborhood if user tapped directly on a line or printed number
        for (radius in 1..6) {
            for (dy in -radius..radius) {
                for (dx in -radius..radius) {
                    val xx = x + dx
                    val yy = y + dy
                    if (xx in 0 until width && yy in 0 until height) {
                        val id = regionMap[yy * width + xx]
                        if (id >= 1) return id
                    }
                }
            }
        }
        return -1
    }
}

data class ProjectResult(
    val id: String,
    val title: String,
    val isSample: Boolean,
    val originalBitmap: Bitmap,
    val paintedBitmap: Bitmap,
    val inkMaskBitmap: Bitmap,
    val palette: List<ColorSwatch>,
    val seeds: List<NumberSeed>,
    val scene: SegmentedScene,
    val regionAssignments: Map<Int, Int>, // regionId -> swatchNumber
    val cvParams: CvParameters,
    val aiNote: String = ""
)

data class SampleWorksheetSpec(
    val id: String,
    val title: String,
    val subtitle: String,
    val palette: List<ColorSwatch>,
    val difficultyLabel: String
)

data class EditHistoryEntry(
    val regionAssignments: Map<Int, Int>,
    val palette: List<ColorSwatch>
)

sealed interface AppScreen {
    data object Home : AppScreen
    data object Capture : AppScreen
    data object Processing : AppScreen
    data object Studio : AppScreen
}

data class HueLensUiState(
    val currentScreen: AppScreen = AppScreen.Home,
    val captureMode: CaptureMode = CaptureMode.SINGLE_SHEET,
    val canvasUri: Uri? = null,
    val keyUri: Uri? = null,
    val canvasPreviewBitmap: Bitmap? = null,
    val keyPreviewBitmap: Bitmap? = null,
    val processingStage: ProcessingStage = ProcessingStage.PREPARING,
    val processingProgress: Float = 0f,
    val isRecomputingCv: Boolean = false,
    val errorMessage: String? = null,
    val activeProject: ProjectResult? = null,
    val studioViewMode: StudioViewMode = StudioViewMode.SPLIT,
    val splitFraction: Float = 0.52f,
    val selectedSwatchNumber: Int? = null,
    val selectedRegionId: Int? = null,
    val paintOnTapEnabled: Boolean = true,
    val editHistory: List<EditHistoryEntry> = emptyList(),
    val editingSwatch: ColorSwatch? = null,
    val showCvSheet: Boolean = false,
    val samples: List<SampleWorksheetSpec> = emptyList(),
    val sampleThumbnails: Map<String, Bitmap> = emptyMap(),
    val infoBanner: String? = null
)
