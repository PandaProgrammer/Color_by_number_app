package com.example.cv

import android.graphics.Bitmap
import android.graphics.Color
import com.example.model.ColorSwatch
import com.example.model.CvParameters
import com.example.model.CvRegion
import com.example.model.NumberSeed
import com.example.model.SegmentedScene
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * On-device computer vision pipeline for color-by-number sheets:
 * 1. Grayscale luminance extraction
 * 2. Bradley-Roth integral-image adaptive thresholding (handles uneven lighting/shadows)
 * 3. Morphological closing (dilation -> erosion) to seal small gaps in ink outlines
 * 4. Structural ink vs. interior printed-digit separation
 * 5. Iterative queue-based connected-component labeling of enclosed regions
 * 6. Seed-to-region majority voting & luminance-preserving gouache paint compositing
 */
object ColorByNumberCvEngine {

    private const val INK_PIXEL = -1
    private const val UNASSIGNED = 0
    private const val MIN_REGION_PIXELS = 24
    private const val SMALL_ISLAND_INK_MAX_FRACTION = 0.0022f

    fun segment(
        source: Bitmap,
        params: CvParameters
    ): SegmentedScene {
        val width = source.width
        val height = source.height
        val total = width * height
        val pixels = IntArray(total)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        // Step 1: Extract perceptual luminance (0..255)
        val luma = IntArray(total)
        for (i in 0 until total) {
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            luma[i] = (r * 77 + g * 150 + b * 29) shr 8
        }

        // Step 2: Integral image adaptive thresholding (Bradley-Roth)
        val allInk = adaptiveThreshold(
            luma = luma,
            width = width,
            height = height,
            thresholdOffset = params.inkThresholdOffset
        )

        // Step 3: Morphological closing to bridge broken printed lines
        val closedInk = if (params.gapCloseRadius > 0) {
            morphologicalClose(allInk, width, height, params.gapCloseRadius)
        } else {
            allInk.copyOf()
        }

        // Step 4: Separate structural outline ink from small isolated interior marks (digits)
        val structuralInk = separateStructuralInk(closedInk, width, height)

        // Step 5: Connected-component labeling on non-structural pixels
        // Using closedInk for barrier detection prevents leaking through thin gaps,
        // while keeping interior digit holes assignable cleanly to their enclosing region.
        val regionMap = IntArray(total)
        for (i in 0 until total) {
            if (structuralInk[i]) regionMap[i] = INK_PIXEL
        }

        val queue = IntArray(total)
        val regions = mutableListOf<CvRegion>()
        var nextRegionId = 1

        for (start in 0 until total) {
            if (regionMap[start] != UNASSIGNED) continue

            var head = 0
            var tail = 0
            queue[tail++] = start
            regionMap[start] = nextRegionId

            var sumX = 0L
            var sumY = 0L
            var count = 0
            var touchesBorder = false

            while (head < tail) {
                val idx = queue[head++]
                val x = idx % width
                val y = idx / width
                sumX += x
                sumY += y
                count++

                if (x == 0 || y == 0 || x == width - 1 || y == height - 1) {
                    touchesBorder = true
                }

                // 4-connected neighbors prevent diagonal bleed across 1px outlines
                if (x > 0) {
                    val n = idx - 1
                    if (regionMap[n] == UNASSIGNED) {
                        regionMap[n] = nextRegionId
                        queue[tail++] = n
                    }
                }
                if (x < width - 1) {
                    val n = idx + 1
                    if (regionMap[n] == UNASSIGNED) {
                        regionMap[n] = nextRegionId
                        queue[tail++] = n
                    }
                }
                if (y > 0) {
                    val n = idx - width
                    if (regionMap[n] == UNASSIGNED) {
                        regionMap[n] = nextRegionId
                        queue[tail++] = n
                    }
                }
                if (y < height - 1) {
                    val n = idx + width
                    if (regionMap[n] == UNASSIGNED) {
                        regionMap[n] = nextRegionId
                        queue[tail++] = n
                    }
                }
            }

            if (count >= MIN_REGION_PIXELS) {
                val cx = (sumX.toFloat() / count) / width.toFloat()
                val cy = (sumY.toFloat() / count) / height.toFloat()
                regions.add(
                    CvRegion(
                        id = nextRegionId,
                        assignedNumber = 0,
                        pixelCount = count,
                        centroidX = cx,
                        centroidY = cy,
                        areaPercent = (count.toFloat() / total.toFloat()) * 100f,
                        isBackground = touchesBorder && (count.toFloat() / total.toFloat()) > 0.14f
                    )
                )
                nextRegionId++
            } else {
                // Tiny speckles (like inside closed digit loops "6", "8", "0") revert to 0
                // so paint compositing blends them seamlessly with their parent region.
                for (q in 0 until tail) {
                    regionMap[queue[q]] = UNASSIGNED
                }
            }
        }

        return SegmentedScene(
            width = width,
            height = height,
            regionMap = regionMap,
            boundaryInkMask = structuralInk,
            allInkMask = allInk,
            regions = regions.sortedByDescending { it.pixelCount },
            grayscaleLuma = luma
        )
    }

    /**
     * Maps AI-detected (number, normX, normY) seeds onto segmented CV region IDs
     * using nearest-region lookup and majority voting when multiple seeds land in one region.
     */
    fun assignSeedsToRegions(
        scene: SegmentedScene,
        seeds: List<NumberSeed>,
        palette: List<ColorSwatch>
    ): Map<Int, Int> {
        val validNumbers = palette.map { it.number }.toSet()
        val votes = mutableMapOf<Int, MutableMap<Int, Int>>()

        for (seed in seeds) {
            if (validNumbers.isNotEmpty() && seed.number !in validNumbers) continue
            val regionId = findNearestRegionId(
                scene = scene,
                normX = seed.normX,
                normY = seed.normY,
                maxSearchRadius = (min(scene.width, scene.height) * 0.035f).roundToInt().coerceIn(8, 28)
            )
            if (regionId >= 1) {
                val regionVotes = votes.getOrPut(regionId) { mutableMapOf() }
                regionVotes[seed.number] = (regionVotes[seed.number] ?: 0) + 1
            }
        }

        val assignments = mutableMapOf<Int, Int>()
        for ((regionId, countMap) in votes) {
            val winner = countMap.maxByOrNull { it.value }?.key
            if (winner != null) {
                assignments[regionId] = winner
            }
        }
        return assignments
    }

    fun renderPaintedPreview(
        original: Bitmap,
        scene: SegmentedScene,
        palette: List<ColorSwatch>,
        assignments: Map<Int, Int>,
        params: CvParameters
    ): Bitmap {
        val width = scene.width
        val height = scene.height
        val total = width * height
        val origPixels = IntArray(total)
        original.getPixels(origPixels, 0, width, 0, 0, width, height)

        val colorByNumber = palette.associate { it.number to it.argb }
        val outPixels = IntArray(total)
        val opacity = params.fillOpacity.coerceIn(0.25f, 1f)
        val invOpacity = 1f - opacity

        for (i in 0 until total) {
            val orig = origPixels[i]
            val luma = scene.grayscaleLuma[i]
            val isStructuralInk = scene.boundaryInkMask[i]
            val isAnyInk = scene.allInkMask[i]
            val regionId = scene.regionMap[i]

            val assignedNum = when {
                regionId >= 1 -> assignments[regionId]
                regionId == UNASSIGNED -> findDominantNeighborAssignment(
                    i, width, height, scene.regionMap, assignments
                )
                else -> null
            }

            if (isStructuralInk && params.preserveInkLines) {
                // Keep crisp dark structural outlines blended gently over canvas
                val inkShade = (luma * 0.45f).roundToInt().coerceIn(14, 72)
                outPixels[i] = Color.rgb(inkShade, inkShade, inkShade + 8)
                continue
            }

            if (assignedNum != null) {
                val targetArgb = colorByNumber[assignedNum]
                if (targetArgb != null) {
                    val tr = Color.red(targetArgb)
                    val tg = Color.green(targetArgb)
                    val tb = Color.blue(targetArgb)

                    val origR = Color.red(orig)
                    val origG = Color.green(orig)
                    val origB = Color.blue(orig)

                    // If hiding printed numbers, suppress interior digit ink using smooth pigment fill
                    if (isAnyInk && !isStructuralInk && params.hidePrintedNumbers) {
                        outPixels[i] = Color.rgb(tr, tg, tb)
                    } else if (isAnyInk && !isStructuralInk && !params.hidePrintedNumbers) {
                        // Show subtle ghost of the original number underneath
                        val mixR = (tr * 0.42f + origR * 0.58f).roundToInt().coerceIn(0, 255)
                        val mixG = (tg * 0.42f + origG * 0.58f).roundToInt().coerceIn(0, 255)
                        val mixB = (tb * 0.42f + origB * 0.58f).roundToInt().coerceIn(0, 255)
                        outPixels[i] = Color.rgb(mixR, mixG, mixB)
                    } else {
                        // Subtle paper-tooth luminance shading for an authentic painted gouache feel
                        val paperFactor = ((luma / 245f).coerceIn(0.84f, 1.04f))
                        val pr = (tr * paperFactor).roundToInt().coerceIn(0, 255)
                        val pg = (tg * paperFactor).roundToInt().coerceIn(0, 255)
                        val pb = (tb * paperFactor).roundToInt().coerceIn(0, 255)

                        val r = (pr * opacity + origR * invOpacity).roundToInt().coerceIn(0, 255)
                        val g = (pg * opacity + origG * invOpacity).roundToInt().coerceIn(0, 255)
                        val b = (pb * opacity + origB * invOpacity).roundToInt().coerceIn(0, 255)
                        outPixels[i] = Color.rgb(r, g, b)
                    }
                    continue
                }
            }

            // Unassigned regions retain original photo pixels softly dimmed for clarity
            outPixels[i] = orig
        }

        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        result.setPixels(outPixels, 0, width, 0, 0, width, height)
        return result
    }

    /**
     * Generates a visual computer-vision diagnostic map highlighting detected
     * structural ink boundaries and segmented enclosed regions.
     */
    fun renderInkMaskPreview(scene: SegmentedScene): Bitmap {
        val width = scene.width
        val height = scene.height
        val total = width * height
        val pixels = IntArray(total)

        val tintPalette = intArrayOf(
            Color.rgb(232, 240, 248),
            Color.rgb(249, 236, 224),
            Color.rgb(225, 242, 237),
            Color.rgb(244, 234, 246),
            Color.rgb(249, 244, 222),
            Color.rgb(226, 235, 246)
        )
        val inkColor = Color.rgb(28, 37, 65) // Drafting navy
        val digitColor = Color.rgb(217, 83, 63) // Coral highlight for isolated interior digits

        for (i in 0 until total) {
            val isStructural = scene.boundaryInkMask[i]
            val isAnyInk = scene.allInkMask[i]
            val regionId = scene.regionMap[i]

            pixels[i] = when {
                isStructural -> inkColor
                isAnyInk -> digitColor
                regionId >= 1 -> tintPalette[regionId % tintPalette.size]
                else -> Color.rgb(248, 245, 238)
            }
        }

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
        return bitmap
    }

    private fun adaptiveThreshold(
        luma: IntArray,
        width: Int,
        height: Int,
        thresholdOffset: Float
    ): BooleanArray {
        val total = width * height
        val integral = LongArray(total)

        for (y in 0 until height) {
            var rowSum = 0L
            val rowOff = y * width
            for (x in 0 until width) {
                rowSum += luma[rowOff + x]
                integral[rowOff + x] = if (y == 0) rowSum else integral[rowOff - width + x] + rowSum
            }
        }

        val radius = (min(width, height) / 26).coerceIn(8, 24)
        val inkMask = BooleanArray(total)
        val ratio = (1f - thresholdOffset.coerceIn(0.05f, 0.35f))

        for (y in 0 until height) {
            val y1 = max(0, y - radius)
            val y2 = min(height - 1, y + radius)
            val rowOff = y * width
            for (x in 0 until width) {
                val x1 = max(0, x - radius)
                val x2 = min(width - 1, x + radius)
                val area = (x2 - x1 + 1) * (y2 - y1 + 1)

                var sum = integral[y2 * width + x2]
                if (x1 > 0) sum -= integral[y2 * width + (x1 - 1)]
                if (y1 > 0) sum -= integral[(y1 - 1) * width + x2]
                if (x1 > 0 && y1 > 0) sum += integral[(y1 - 1) * width + (x1 - 1)]

                val localMean = sum.toFloat() / area.toFloat()
                val value = luma[rowOff + x].toFloat()
                // Ignore very bright flat paper noise while capturing dark outlines reliably
                inkMask[rowOff + x] = value < localMean * ratio && value < 210f
            }
        }
        return inkMask
    }

    private fun morphologicalClose(
        mask: BooleanArray,
        width: Int,
        height: Int,
        radius: Int
    ): BooleanArray {
        val dilated = BooleanArray(mask.size)
        for (y in 0 until height) {
            val yStart = max(0, y - radius)
            val yEnd = min(height - 1, y + radius)
            for (x in 0 until width) {
                val xStart = max(0, x - radius)
                val xEnd = min(width - 1, x + radius)
                var hit = false
                outer@ for (yy in yStart..yEnd) {
                    val off = yy * width
                    for (xx in xStart..xEnd) {
                        if (mask[off + xx]) {
                            hit = true
                            break@outer
                        }
                    }
                }
                dilated[y * width + x] = hit
            }
        }

        val eroded = BooleanArray(mask.size)
        for (y in 0 until height) {
            val yStart = max(0, y - radius)
            val yEnd = min(height - 1, y + radius)
            for (x in 0 until width) {
                val xStart = max(0, x - radius)
                val xEnd = min(width - 1, x + radius)
                var allTrue = true
                outer@ for (yy in yStart..yEnd) {
                    val off = yy * width
                    for (xx in xStart..xEnd) {
                        if (!dilated[off + xx]) {
                            allTrue = false
                            break@outer
                        }
                    }
                }
                eroded[y * width + x] = allTrue
            }
        }
        return eroded
    }

    /**
     * Identifies connected ink strokes. Small isolated strokes inside regions
     * are likely printed numbers (1, 2, 3...) and are separated from long structural borders.
     */
    private fun separateStructuralInk(
        inkMask: BooleanArray,
        width: Int,
        height: Int
    ): BooleanArray {
        val total = width * height
        val visited = BooleanArray(total)
        val structural = BooleanArray(total)
        val queue = IntArray(total)
        val maxDigitPixels = max(120, (total * SMALL_ISLAND_INK_MAX_FRACTION).roundToInt())
        val maxDigitSpan = (min(width, height) * 0.085f).roundToInt().coerceIn(22, 72)

        for (start in 0 until total) {
            if (!inkMask[start] || visited[start]) continue

            var head = 0
            var tail = 0
            queue[tail++] = start
            visited[start] = true

            var minX = start % width
            var maxX = minX
            var minY = start / width
            var maxY = minY

            while (head < tail) {
                val idx = queue[head++]
                val x = idx % width
                val y = idx / width
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y

                // 8-connectivity groups curved digit strokes together
                val yStart = max(0, y - 1)
                val yEnd = min(height - 1, y + 1)
                val xStart = max(0, x - 1)
                val xEnd = min(width - 1, x + 1)
                for (yy in yStart..yEnd) {
                    val off = yy * width
                    for (xx in xStart..xEnd) {
                        val n = off + xx
                        if (inkMask[n] && !visited[n]) {
                            visited[n] = true
                            queue[tail++] = n
                        }
                    }
                }
            }

            val spanW = maxX - minX + 1
            val spanH = maxY - minY + 1
            val isLikelyDigitOrNoise = tail <= maxDigitPixels && spanW <= maxDigitSpan && spanH <= maxDigitSpan

            if (!isLikelyDigitOrNoise) {
                for (q in 0 until tail) {
                    structural[queue[q]] = true
                }
            }
        }
        return structural
    }

    private fun findNearestRegionId(
        scene: SegmentedScene,
        normX: Float,
        normY: Float,
        maxSearchRadius: Int
    ): Int {
        val cx = (normX.coerceIn(0f, 1f) * (scene.width - 1)).roundToInt()
        val cy = (normY.coerceIn(0f, 1f) * (scene.height - 1)).roundToInt()
        val direct = scene.regionMap[cy * scene.width + cx]
        if (direct >= 1) return direct

        for (r in 1..maxSearchRadius) {
            for (dy in -r..r) {
                val yy = cy + dy
                if (yy !in 0 until scene.height) continue
                for (dx in -r..r) {
                    if (dx != -r && dx != r && dy != -r && dy != r) continue
                    val xx = cx + dx
                    if (xx !in 0 until scene.width) continue
                    val id = scene.regionMap[yy * scene.width + xx]
                    if (id >= 1) return id
                }
            }
        }
        return -1
    }

    private fun findDominantNeighborAssignment(
        index: Int,
        width: Int,
        height: Int,
        regionMap: IntArray,
        assignments: Map<Int, Int>
    ): Int? {
        val x = index % width
        val y = index / width
        for (radius in 1..8 step 2) {
            for (dy in -radius..radius step radius) {
                val yy = y + dy
                if (yy !in 0 until height) continue
                for (dx in -radius..radius step radius) {
                    val xx = x + dx
                    if (xx !in 0 until width) continue
                    val rid = regionMap[yy * width + xx]
                    if (rid >= 1) {
                        val num = assignments[rid]
                        if (num != null) return num
                    }
                }
            }
        }
        return null
    }
}
