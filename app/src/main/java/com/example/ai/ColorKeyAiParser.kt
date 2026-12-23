package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.model.AiParseOutput
import com.example.model.ColorSwatch
import com.example.model.NumberSeed
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "ColorKeyAiParser"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

/**
 * Multimodal Gemini parser powered by Firebase AI Logic.
 * Reads color-by-number keys (hex swatches + color names) and locates normalized
 * (x, y) seed coordinates for every printed number inside the canvas image.
 */
class ColorKeyAiParser {

    private val responseSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short 2-4 word title describing the drawing subject"),
            "keyFound" to Schema.boolean(description = "True if a color key/legend was clearly readable"),
            "note" to Schema.string(description = "One brief sentence noting scan clarity or any missing numbers"),
            "palette" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "number" to Schema.integer(description = "The integer number from the color key"),
                        "colorName" to Schema.string(description = "Short color name from the key"),
                        "hexColor" to Schema.string(description = "Best 6-digit hex color code like #3B82F6")
                    )
                ),
                description = "All number-to-color mappings found in the color key"
            ),
            "seeds" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "number" to Schema.integer(description = "The printed number inside the enclosed region"),
                        "x" to Schema.double(description = "Normalized horizontal position 0.0 (left) to 1.0 (right)"),
                        "y" to Schema.double(description = "Normalized vertical position 0.0 (top) to 1.0 (bottom)")
                    )
                ),
                description = "Normalized coordinates of visible printed numbers inside the canvas drawing"
            )
        ),
        optionalProperties = listOf("note")
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = this@ColorKeyAiParser.responseSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun analyzeWorksheet(
        canvasBitmap: Bitmap,
        separateKeyBitmap: Bitmap?
    ): AiParseOutput {
        val scaledCanvas = scaleForAi(canvasBitmap, 1024)
        val scaledKey = separateKeyBitmap?.let { scaleForAi(it, 1024) }

        val prompt = content {
            image(scaledCanvas)
            if (scaledKey != null) {
                image(scaledKey)
                text(
                    """
                    Image 1 is the color-by-number drawing canvas.
                    Image 2 is the separate color key legend.
                    Extract every number-to-color mapping from Image 2 as accurate hex colors.
                    Then locate as many visible printed number labels inside enclosed regions of Image 1 as possible (up to 60 seeds), returning normalized (x, y) coordinates from 0.0 to 1.0 relative to Image 1's dimensions.
                    Place each (x, y) directly on or immediately inside its region so a computer vision flood-fill starting at that coordinate fills the right enclosed shape.
                    """.trimIndent()
                )
            } else {
                text(
                    """
                    This photo shows a color-by-number worksheet along with its color key legend.
                    1. Extract every number-to-color mapping from the color key legend (use accurate hex colors matching the swatches or color names).
                    2. Locate as many visible printed number labels inside the enclosed drawing regions as possible (up to 60 seeds), NOT the numbers inside the color key itself.
                    Return normalized (x, y) coordinates from 0.0 (left/top) to 1.0 (right/bottom) relative to the full image dimensions so a computer vision flood-fill starting at (x, y) fills that exact region.
                    """.trimIndent()
                )
            }
        }

        val jsonText = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("Vision model returned an empty response.")
        }

        return parseJsonOutput(jsonText)
    }

    private fun parseJsonOutput(jsonString: String): AiParseOutput {
        val json = JSONObject(jsonString)
        val title = json.optString("title", "Scanned Painting").ifBlank { "Scanned Painting" }
        val keyFound = json.optBoolean("keyFound", true)
        val note = json.optString("note", "")

        val paletteArr = json.optJSONArray("palette")
        val palette = mutableListOf<ColorSwatch>()
        if (paletteArr != null) {
            for (i in 0 until paletteArr.length()) {
                val item = paletteArr.optJSONObject(i) ?: continue
                val num = item.optInt("number", -1)
                val name = item.optString("colorName", "Color $num").ifBlank { "Color $num" }
                val rawHex = item.optString("hexColor", "#D9533F")
                val hex = ColorSwatch.formatHex(ColorSwatch.parseSafeColor(rawHex))
                if (num >= 0 && palette.none { it.number == num }) {
                    palette.add(ColorSwatch(num, name, hex))
                }
            }
        }

        val seedsArr = json.optJSONArray("seeds")
        val seeds = mutableListOf<NumberSeed>()
        if (seedsArr != null) {
            for (i in 0 until seedsArr.length()) {
                val item = seedsArr.optJSONObject(i) ?: continue
                val num = item.optInt("number", -1)
                val x = item.optDouble("x", Double.NaN).toFloat()
                val y = item.optDouble("y", Double.NaN).toFloat()
                if (num >= 0 && x in 0f..1f && y in 0f..1f) {
                    seeds.add(NumberSeed(num, x, y))
                }
            }
        }

        if (palette.isEmpty()) {
            throw IllegalStateException("Could not detect a readable color key in the photo. Try shooting in brighter lighting or capture the key separately.")
        }

        return AiParseOutput(
            title = title,
            palette = palette.sortedBy { it.number },
            seeds = seeds,
            keyFound = keyFound,
            note = note
        )
    }

    private fun scaleForAi(src: Bitmap, maxDim: Int): Bitmap {
        val largest = maxOf(src.width, src.height)
        if (largest <= maxDim) return src
        val ratio = maxDim.toFloat() / largest.toFloat()
        val w = (src.width * ratio).toInt().coerceAtLeast(1)
        val h = (src.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, w, h, true)
    }
}
