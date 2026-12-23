package com.example.cv

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import com.example.model.ColorSwatch
import com.example.model.NumberSeed
import com.example.model.SampleWorksheetSpec

data class BuiltSampleWorksheet(
    val spec: SampleWorksheetSpec,
    val lineArtBitmap: Bitmap,
    val seeds: List<NumberSeed>
)

/**
 * Generates crisp, enclosed, high-resolution sample color-by-number sheets
 * so users can immediately test the computer vision engine and preview studio
 * even without a physical printed worksheet nearby.
 */
object SampleWorksheets {

    val specs = listOf(
        SampleWorksheetSpec(
            id = "alpine_sunrise",
            title = "Alpine Sunrise",
            subtitle = "7 colors • Mountain ridges & lake",
            difficultyLabel = "Easy",
            palette = listOf(
                ColorSwatch(1, "Sky Blue", "#5E9AD6"),
                ColorSwatch(2, "Peach Glow", "#F4AE72"),
                ColorSwatch(3, "Sun Gold", "#F5CB42"),
                ColorSwatch(4, "Peak Mist", "#9C92C4"),
                ColorSwatch(5, "Deep Pine", "#247B73"),
                ColorSwatch(6, "Meadow Sage", "#70AE77"),
                ColorSwatch(7, "Lake Indigo", "#2E547E")
            )
        ),
        SampleWorksheetSpec(
            id = "coastal_lighthouse",
            title = "Coastal Beacon",
            subtitle = "6 colors • Lighthouse cliffs & sea",
            difficultyLabel = "Classic",
            palette = listOf(
                ColorSwatch(1, "Horizon Sky", "#8FC1E3"),
                ColorSwatch(2, "Sun Amber", "#F4C244"),
                ColorSwatch(3, "Beacon Red", "#D84D3D"),
                ColorSwatch(4, "Tower Cream", "#EFE8DA"),
                ColorSwatch(5, "Cliff Ochre", "#C68B50"),
                ColorSwatch(6, "Ocean Deep", "#216180")
            )
        )
    )

    fun build(sampleId: String, width: Int = 720, height: Int = 860): BuiltSampleWorksheet {
        return when (sampleId) {
            "coastal_lighthouse" -> buildLighthouse(specs[1], width, height)
            else -> buildAlpineSunrise(specs[0], width, height)
        }
    }

    private fun newLinePaint(strokeWidth: Float = 6f): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(22, 26, 34)
        style = Paint.Style.STROKE
        this.strokeWidth = strokeWidth
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private fun newTextPaint(size: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(42, 46, 56)
        textSize = size
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }

    private fun drawLabel(canvas: Canvas, text: String, nx: Float, ny: Float, w: Float, h: Float, paint: Paint) {
        val cx = nx * w
        val cy = ny * h - (paint.descent() + paint.ascent()) / 2f
        canvas.drawText(text, cx, cy, paint)
    }

    private fun buildAlpineSunrise(spec: SampleWorksheetSpec, w: Int, h: Int): BuiltSampleWorksheet {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(252, 250, 245))

        val line = newLinePaint(6f)
        val num = newTextPaint(w * 0.045f)
        val wf = w.toFloat()
        val hf = h.toFloat()

        // Outer neat frame
        val pad = 28f
        c.drawRect(pad, pad, wf - pad, hf - pad, line)

        // Upper warm glow band
        val skyBand = Path().apply {
            moveTo(pad, hf * 0.34f)
            quadTo(wf * 0.5f, hf * 0.24f, wf - pad, hf * 0.35f)
        }
        c.drawPath(skyBand, line)

        // Sun circle
        val sunCx = wf * 0.50f
        val sunCy = hf * 0.42f
        val sunR = wf * 0.145f
        c.drawCircle(sunCx, sunCy, sunR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(252, 250, 245)
            style = Paint.Style.FILL
        })
        c.drawCircle(sunCx, sunCy, sunR, line)

        // Far mountain peak left
        val backMtn = Path().apply {
            moveTo(pad, hf * 0.62f)
            lineTo(wf * 0.24f, hf * 0.36f)
            lineTo(wf * 0.52f, hf * 0.58f)
            lineTo(wf * 0.77f, hf * 0.33f)
            lineTo(wf - pad, hf * 0.57f)
        }
        c.drawPath(backMtn, line)

        // White out sun overlap cleanly inside far mountains? No—re-draw mountain fill over sun bottom!
        val mtnMask = Path().apply {
            moveTo(pad, hf * 0.62f)
            lineTo(wf * 0.24f, hf * 0.36f)
            lineTo(wf * 0.52f, hf * 0.58f)
            lineTo(wf * 0.77f, hf * 0.33f)
            lineTo(wf - pad, hf * 0.57f)
            lineTo(wf - pad, hf - pad)
            lineTo(pad, hf - pad)
            close()
        }
        c.drawPath(mtnMask, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(252, 250, 245)
            style = Paint.Style.FILL
        })
        c.drawPath(backMtn, line)

        // Snow/ridge split on left & right peaks
        c.drawLine(wf * 0.24f, hf * 0.36f, wf * 0.28f, hf * 0.60f, line)
        c.drawLine(wf * 0.77f, hf * 0.33f, wf * 0.71f, hf * 0.59f, line)

        // Midground rolling pine hills
        val hillLine = Path().apply {
            moveTo(pad, hf * 0.65f)
            quadTo(wf * 0.28f, hf * 0.53f, wf * 0.52f, hf * 0.64f)
            quadTo(wf * 0.78f, hf * 0.54f, wf - pad, hf * 0.65f)
        }
        val hillFill = Path(hillLine).apply {
            lineTo(wf - pad, hf - pad)
            lineTo(pad, hf - pad)
            close()
        }
        c.drawPath(hillFill, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(252, 250, 245)
            style = Paint.Style.FILL
        })
        c.drawPath(hillLine, line)

        // Lake horizon
        val lakeTop = hf * 0.70f
        c.drawLine(pad, lakeTop, wf - pad, lakeTop, line)

        // Foreground meadow shore
        val shoreLine = Path().apply {
            moveTo(pad, hf * 0.85f)
            quadTo(wf * 0.34f, hf * 0.78f, wf * 0.62f, hf * 0.87f)
            quadTo(wf * 0.84f, hf * 0.81f, wf - pad, hf * 0.84f)
        }
        val shoreFill = Path(shoreLine).apply {
            lineTo(wf - pad, hf - pad)
            lineTo(pad, hf - pad)
            close()
        }
        c.drawPath(shoreFill, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(252, 250, 245)
            style = Paint.Style.FILL
        })
        c.drawPath(shoreLine, line)

        // Reflection stripe inside lake
        val reflection = Path().apply {
            moveTo(wf * 0.36f, lakeTop)
            lineTo(wf * 0.64f, lakeTop)
            lineTo(wf * 0.60f, hf * 0.85f)
            lineTo(wf * 0.40f, hf * 0.84f)
            close()
        }
        c.drawPath(reflection, line)

        // Redraw outer frame on top for crisp closure
        c.drawRect(pad, pad, wf - pad, hf - pad, line)

        val seeds = listOf(
            NumberSeed(1, 0.50f, 0.14f, "Upper Sky"),
            NumberSeed(2, 0.16f, 0.35f, "Horizon Left"),
            NumberSeed(2, 0.86f, 0.33f, "Horizon Right"),
            NumberSeed(3, 0.50f, 0.40f, "Sun"),
            NumberSeed(4, 0.18f, 0.52f, "Left Peak Light"),
            NumberSeed(5, 0.36f, 0.53f, "Left Peak Shadow"),
            NumberSeed(4, 0.66f, 0.48f, "Right Peak Light"),
            NumberSeed(5, 0.84f, 0.49f, "Right Peak Shadow"),
            NumberSeed(6, 0.25f, 0.64f, "Left Hill"),
            NumberSeed(5, 0.78f, 0.64f, "Right Hill"),
            NumberSeed(7, 0.20f, 0.76f, "Lake Left"),
            NumberSeed(3, 0.50f, 0.77f, "Sun Reflection"),
            NumberSeed(7, 0.82f, 0.76f, "Lake Right"),
            NumberSeed(6, 0.45f, 0.91f, "Meadow Shore")
        )

        seeds.forEach { seed ->
            drawLabel(c, seed.number.toString(), seed.normX, seed.normY, wf, hf, num)
        }

        return BuiltSampleWorksheet(spec, bmp, seeds)
    }

    private fun buildLighthouse(spec: SampleWorksheetSpec, w: Int, h: Int): BuiltSampleWorksheet {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(252, 250, 245))

        val line = newLinePaint(6f)
        val num = newTextPaint(w * 0.045f)
        val wf = w.toFloat()
        val hf = h.toFloat()
        val pad = 28f

        c.drawRect(pad, pad, wf - pad, hf - pad, line)

        // Sun in upper left sky
        val sunCx = wf * 0.25f
        val sunCy = hf * 0.23f
        c.drawCircle(sunCx, sunCy, wf * 0.11f, line)

        // Horizon ocean line
        val horizonY = hf * 0.62f
        c.drawLine(pad, horizonY, wf - pad, horizonY, line)

        // Wave curve
        val wave = Path().apply {
            moveTo(pad, hf * 0.78f)
            quadTo(wf * 0.25f, hf * 0.72f, wf * 0.50f, hf * 0.79f)
            quadTo(wf * 0.76f, hf * 0.85f, wf - pad, hf * 0.77f)
        }
        c.drawPath(wave, line)

        // Rocky cliff on right
        val cliff = Path().apply {
            moveTo(wf * 0.46f, hf - pad)
            lineTo(wf * 0.54f, hf * 0.60f)
            lineTo(wf - pad, hf * 0.57f)
            lineTo(wf - pad, hf - pad)
            close()
        }
        c.drawPath(cliff, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(252, 250, 245)
            style = Paint.Style.FILL
        })
        c.drawPath(cliff, line)

        // Lighthouse tower with 3 bold horizontal stripes
        val baseL = wf * 0.63f
        val baseR = wf * 0.85f
        val topL = wf * 0.67f
        val topR = wf * 0.81f
        val towerBottom = hf * 0.59f
        val towerTop = hf * 0.27f

        val tower = Path().apply {
            moveTo(baseL, towerBottom)
            lineTo(topL, towerTop)
            lineTo(topR, towerTop)
            lineTo(baseR, towerBottom)
            close()
        }
        c.drawPath(tower, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(252, 250, 245)
            style = Paint.Style.FILL
        })
        c.drawPath(tower, line)

        val stripe1Y = hf * 0.37f
        val stripe2Y = hf * 0.48f
        c.drawLine(wf * 0.658f, stripe1Y, wf * 0.822f, stripe1Y, line)
        c.drawLine(wf * 0.644f, stripe2Y, wf * 0.836f, stripe2Y, line)

        // Lantern room + red dome roof
        c.drawRect(wf * 0.665f, hf * 0.20f, wf * 0.815f, towerTop, line)
        val dome = Path().apply {
            moveTo(wf * 0.645f, hf * 0.20f)
            quadTo(wf * 0.74f, hf * 0.11f, wf * 0.835f, hf * 0.20f)
            close()
        }
        c.drawPath(dome, line)

        // Redraw outer frame
        c.drawRect(pad, pad, wf - pad, hf - pad, line)

        val seeds = listOf(
            NumberSeed(1, 0.45f, 0.38f, "Sky"),
            NumberSeed(2, 0.25f, 0.23f, "Sun"),
            NumberSeed(3, 0.74f, 0.165f, "Roof Dome"),
            NumberSeed(2, 0.74f, 0.235f, "Lantern Glass"),
            NumberSeed(3, 0.74f, 0.32f, "Top Stripe"),
            NumberSeed(4, 0.74f, 0.425f, "Middle Stripe"),
            NumberSeed(3, 0.74f, 0.535f, "Bottom Stripe"),
            NumberSeed(5, 0.74f, 0.77f, "Cliff Rock"),
            NumberSeed(6, 0.26f, 0.69f, "Upper Sea"),
            NumberSeed(6, 0.24f, 0.87f, "Lower Sea")
        )

        seeds.forEach { seed ->
            drawLabel(c, seed.number.toString(), seed.normX, seed.normY, wf, hf, num)
        }

        return BuiltSampleWorksheet(spec, bmp, seeds)
    }
}
