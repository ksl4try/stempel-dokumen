package com.stempeldokumen.app.domain

import kotlin.math.max
import kotlin.math.min

/** Text measurement in logical canvas units (longest side = 1000). */
interface TextMetrics {
    fun measureText(text: String, fontSize: Float): Float
    fun ascent(fontSize: Float): Float
    fun descent(fontSize: Float): Float
}

data class LayoutLine(
    val text: String,
    val width: Float,
    val baselineFromBlockTop: Float,
    val groupIndex: Int,
)

data class StampLayout(
    val lines: List<LayoutLine>,
    val width: Float,
    val height: Float,
    val fontSize: Float,
    val logicalWidth: Float,
    val logicalHeight: Float,
    val shortestSide: Float,
    val linesPerGroup: List<Int>,
)

/**
 * Logical layout engine for the stamp block (FITUR §4.2).
 *
 * Pure Kotlin: all measurements are taken on a logical canvas whose longest side is
 * [LONGEST_SIDE] units, so preview and export share identical wrapping and geometry.
 */
object StampLayoutEngine {
    const val LONGEST_SIDE = 1000f
    const val FONT_START_FACTOR = 0.030f
    const val FONT_MIN_FACTOR = 0.022f
    const val FONT_STEP_FACTOR = 0.001f
    const val MAX_WIDTH_FACTOR = 0.64f
    const val MAX_LINES_PER_GROUP = 3
    const val LINE_HEIGHT_FACTOR = 1.20f
    const val GROUP_GAP_FACTOR = 0.25f
    const val LABEL_PURPOSE = "HANYA UNTUK:"
    const val LABEL_RECIPIENT = "KEPADA:"

    /** Logical dimensions (Lw x Lh) with the longest side fixed to [LONGEST_SIDE]. */
    fun logicalDimensions(imageWidth: Float, imageHeight: Float): Pair<Float, Float> {
        val w = max(imageWidth, 1f)
        val h = max(imageHeight, 1f)
        return if (w >= h) {
            LONGEST_SIDE to LONGEST_SIDE * h / w
        } else {
            LONGEST_SIDE * w / h to LONGEST_SIDE
        }
    }

    fun groupTexts(data: StampData): List<String> = listOf(
        "$LABEL_PURPOSE ${data.fields.purpose}",
        "$LABEL_RECIPIENT ${data.fields.recipient}",
        data.dateText,
    )

    fun layout(data: StampData, imageWidth: Int, imageHeight: Int, metrics: TextMetrics): StampLayout {
        val (lw, lh) = logicalDimensions(imageWidth.toFloat(), imageHeight.toFloat())
        return layoutLogical(data, lw, lh, metrics)
    }

    fun layoutLogical(
        data: StampData,
        logicalWidth: Float,
        logicalHeight: Float,
        metrics: TextMetrics,
    ): StampLayout {
        val lw = logicalWidth
        val lh = logicalHeight
        val s = min(lw, lh)
        val maxWidth = MAX_WIDTH_FACTOR * lw
        val texts = groupTexts(data)

        val startFont = FONT_START_FACTOR * s
        val minFont = FONT_MIN_FACTOR * s
        val step = FONT_STEP_FACTOR * s
        val stepCount = ((startFont - minFont) / step + 0.0001f).toInt().coerceAtLeast(0)

        var chosenFont = minFont
        var chosenGroups: List<List<String>> = emptyList()
        for (stepIndex in 0..stepCount) {
            val font = max(minFont, startFont - stepIndex * step)
            val groups = listOf(
                wrapText(texts[0], font, maxWidth, metrics),
                wrapText(texts[1], font, maxWidth, metrics),
                listOf(texts[2]),
            )
            chosenFont = font
            chosenGroups = groups
            val fits = groups[0].size <= MAX_LINES_PER_GROUP && groups[1].size <= MAX_LINES_PER_GROUP
            if (fits) break
        }

        val linePitch = LINE_HEIGHT_FACTOR * chosenFont
        val ascent = metrics.ascent(chosenFont)
        val descent = metrics.descent(chosenFont)
        val baselineOffset = (linePitch - (ascent + descent)) / 2f + ascent

        val lines = mutableListOf<LayoutLine>()
        var cursorY = 0f
        chosenGroups.forEachIndexed { groupIndex, groupLines ->
            if (groupIndex > 0) cursorY += GROUP_GAP_FACTOR * chosenFont
            for (text in groupLines) {
                val width = metrics.measureText(text, chosenFont)
                lines += LayoutLine(
                    text = text,
                    width = width,
                    baselineFromBlockTop = cursorY + baselineOffset,
                    groupIndex = groupIndex,
                )
                cursorY += linePitch
            }
        }

        return StampLayout(
            lines = lines,
            width = lines.maxOfOrNull { it.width } ?: 0f,
            height = cursorY,
            fontSize = chosenFont,
            logicalWidth = lw,
            logicalHeight = lh,
            shortestSide = s,
            linesPerGroup = chosenGroups.map { it.size },
        )
    }

    /** Word-boundary wrapping; a single word wider than [maxWidth] is split per character. */
    private fun wrapText(text: String, fontSize: Float, maxWidth: Float, metrics: TextMetrics): List<String> {
        val words = text.split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return listOf(text)

        val lines = mutableListOf<String>()
        var current = ""
        fun flush() {
            if (current.isNotEmpty()) {
                lines += current
                current = ""
            }
        }

        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (metrics.measureText(candidate, fontSize) <= maxWidth) {
                current = candidate
                continue
            }
            flush()
            if (metrics.measureText(word, fontSize) <= maxWidth) {
                current = word
                continue
            }
            var chunk = ""
            for (ch in word) {
                val next = chunk + ch
                if (chunk.isNotEmpty() && metrics.measureText(next, fontSize) > maxWidth) {
                    lines += chunk
                    chunk = ch.toString()
                } else {
                    chunk = next
                }
            }
            current = chunk
        }
        flush()
        return lines
    }
}
