package com.stempeldokumen.app.imaging

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import com.stempeldokumen.app.domain.StampData
import com.stempeldokumen.app.domain.StampLayout
import com.stempeldokumen.app.domain.StampLayoutEngine
import com.stempeldokumen.app.domain.TextMetrics
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Hardened visual stamp engine (FITUR §4, Poin 1):
 *  - Layer A (-30°) and Layer B (+30°) tiled grids with deterministic jitter
 *  - stroke-then-fill white glyphs with dark outline
 *  - clockwise frame ribbon on all four edges
 *
 * Draws directly into the mutable opaque source bitmap (in place) and returns it.
 * No I/O, no persistent state, deterministic for identical input.
 */
class WatermarkRenderer(private val typeface: Typeface) : StampRenderer {

    override fun render(source: Bitmap, data: StampData): Bitmap {
        require(!source.isRecycled) { "Source bitmap is recycled" }
        require(source.isMutable) { "Source bitmap must be mutable" }
        val width = source.width
        val height = source.height
        if (width <= 0 || height <= 0) return source

        val metrics = AndroidTextMetrics(typeface)
        val layout = StampLayoutEngine.layout(data, width, height, metrics)
        val scale = maxOf(width, height) / StampLayoutEngine.LONGEST_SIDE
        val canvas = Canvas(source)
        canvas.save()
        canvas.clipRect(0f, 0f, width.toFloat(), height.toFloat())
        drawLayer(canvas, layout, WatermarkStyle.LAYER_A, width, height, scale, metrics)
        drawLayer(canvas, layout, WatermarkStyle.LAYER_B, width, height, scale, metrics)
        drawRibbon(canvas, layout, data, scale, metrics)
        canvas.restore()
        return source
    }

    private fun drawLayer(
        canvas: Canvas,
        layout: StampLayout,
        layer: WatermarkStyle.LayerStyle,
        width: Int,
        height: Int,
        scale: Float,
        metrics: TextMetrics,
    ) {
        val font = layout.fontSize
        val pitchX = layout.width + layer.pitchXGapFactor * font
        val pitchY = layout.height + layer.pitchYGapFactor * font
        val diagonal = hypot(layout.logicalWidth, layout.logicalHeight)
        val reachX = diagonal / 2f + layout.width + pitchX
        val reachY = diagonal / 2f + layout.height + pitchY
        val maxCol = ceil(reachX / pitchX).toInt() + 2
        val maxRow = ceil(reachY / pitchY).toInt() + 2

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = this@WatermarkRenderer.typeface
            textSize = font
            style = Paint.Style.FILL
            color = WatermarkStyle.COLOR_FILL
            textAlign = Paint.Align.LEFT
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = this@WatermarkRenderer.typeface
            textSize = font
            style = Paint.Style.STROKE
            color = WatermarkStyle.COLOR_STROKE
            strokeWidth = layer.strokeWidthFactor * font
            strokeJoin = Paint.Join.ROUND
            textAlign = Paint.Align.LEFT
        }

        canvas.save()
        canvas.translate(width / 2f, height / 2f)
        canvas.rotate(layer.angleDeg)
        canvas.scale(scale, scale)

        for (row in -maxRow..maxRow) {
            val baseY = row * pitchY
            if (abs(baseY) > reachY) continue
            val staggerX = (if ((row and 1) != 0) layer.staggerFactor * pitchX else 0f) +
                layer.staggerShiftFactor * pitchX
            for (col in -maxCol..maxCol) {
                val baseX = col * pitchX + staggerX
                if (abs(baseX) > reachX) continue

                val rng = DeterministicRandom(tileSeed(layer.id, row, col))
                val angleJitter = (rng.nextFloat() * 2f - 1f) * layer.jitterAngleDeg
                val shiftX = (rng.nextFloat() * 2f - 1f) * layer.jitterShiftFactor * pitchX
                val shiftY = (rng.nextFloat() * 2f - 1f) * layer.jitterShiftFactor * pitchY
                val alphaFactor = layer.jitterAlphaMin +
                    rng.nextFloat() * (layer.jitterAlphaMax - layer.jitterAlphaMin)

                val alpha = ((layer.fillAlpha * alphaFactor) * 255f).roundToInt().coerceIn(0, 255)
                fillPaint.alpha = alpha
                strokePaint.alpha = ((layer.strokeAlpha * alphaFactor) * 255f).roundToInt().coerceIn(0, 255)

                canvas.save()
                canvas.translate(baseX + shiftX, baseY + shiftY)
                canvas.rotate(angleJitter)
                for (line in layout.lines) {
                    canvas.drawText(
                        line.text,
                        -line.width / 2f,
                        line.baselineFromBlockTop - layout.height / 2f,
                        strokePaint,
                    )
                }
                for (line in layout.lines) {
                    canvas.drawText(
                        line.text,
                        -line.width / 2f,
                        line.baselineFromBlockTop - layout.height / 2f,
                        fillPaint,
                    )
                }
                canvas.restore()
            }
        }
        canvas.restore()
    }

    private fun drawRibbon(
        canvas: Canvas,
        layout: StampLayout,
        data: StampData,
        scale: Float,
        metrics: TextMetrics,
    ) {
        val shortest = layout.shortestSide
        val band = WatermarkStyle.RIBBON_WIDTH_FACTOR * shortest
        val fontSize = WatermarkStyle.RIBBON_FONT_FACTOR * shortest
        val text = StampLayoutEngine.LABEL_PURPOSE + " " + data.fields.purpose +
            WatermarkStyle.RIBBON_SEPARATOR + StampLayoutEngine.LABEL_RECIPIENT + " " + data.fields.recipient +
            WatermarkStyle.RIBBON_SEPARATOR + data.dateText
        val textWidth = metrics.measureText(text, fontSize)
        val step = textWidth + WatermarkStyle.RIBBON_GAP_FACTOR * fontSize

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = this@WatermarkRenderer.typeface
            textSize = fontSize
            style = Paint.Style.FILL
            color = WatermarkStyle.COLOR_FILL
            alpha = (WatermarkStyle.RIBBON_FILL_ALPHA * 255f).roundToInt().coerceIn(0, 255)
            textAlign = Paint.Align.LEFT
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = this@WatermarkRenderer.typeface
            textSize = fontSize
            style = Paint.Style.STROKE
            color = WatermarkStyle.COLOR_STROKE
            alpha = (WatermarkStyle.RIBBON_STROKE_ALPHA * 255f).roundToInt().coerceIn(0, 255)
            strokeWidth = WatermarkStyle.RIBBON_STROKE_WIDTH_FACTOR * fontSize
            strokeJoin = Paint.Join.ROUND
            textAlign = Paint.Align.LEFT
        }

        val ascent = metrics.ascent(fontSize)
        val descent = metrics.descent(fontSize)
        val baseline = band / 2f - (ascent + descent) / 2f + ascent

        val lw = layout.logicalWidth
        val lh = layout.logicalHeight

        canvas.save()
        canvas.scale(scale, scale)
        // Clockwise: top (0°), right (+90°), bottom (180°), left (270°).
        drawRibbonSide(canvas, lw, band, baseline, step, text, fillPaint, strokePaint, 0f, 0f, 0f)
        drawRibbonSide(canvas, lh, band, baseline, step, text, fillPaint, strokePaint, lw, 0f, 90f)
        drawRibbonSide(canvas, lw, band, baseline, step, text, fillPaint, strokePaint, lw, lh, 180f)
        drawRibbonSide(canvas, lh, band, baseline, step, text, fillPaint, strokePaint, 0f, lh, 270f)
        canvas.restore()
    }

    private fun drawRibbonSide(
        canvas: Canvas,
        sideLength: Float,
        bandWidth: Float,
        baseline: Float,
        step: Float,
        text: String,
        fillPaint: Paint,
        strokePaint: Paint,
        originX: Float,
        originY: Float,
        rotationDeg: Float,
    ) {
        canvas.save()
        canvas.translate(originX, originY)
        canvas.rotate(rotationDeg)
        canvas.clipRect(0f, 0f, sideLength, bandWidth)
        var x = 0f
        while (x < sideLength) {
            canvas.drawText(text, x, baseline, strokePaint)
            canvas.drawText(text, x, baseline, fillPaint)
            x += step
        }
        canvas.restore()
    }
}
