package com.stempeldokumen.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class StampLayoutTest {

    private class FakeMetrics(
        val widthPerChar: Float = 0.6f,
        val ascentFactor: Float = 0.9f,
        val descentFactor: Float = 0.2f,
    ) : TextMetrics {
        override fun measureText(text: String, fontSize: Float): Float = text.length * fontSize * widthPerChar
        override fun ascent(fontSize: Float): Float = ascentFactor * fontSize
        override fun descent(fontSize: Float): Float = descentFactor * fontSize
    }

    private val metrics = FakeMetrics()
    private val normalData = StampData(
        fields = StampFields("Persyaratan pembukaan rekening", "PT Bank Contoh"),
        dateText = "30 Desember 2026",
    )

    @Test
    fun `logical dimensions keep longest side at 1000`() {
        assertEquals(1000f to 750f, StampLayoutEngine.logicalDimensions(4000f, 3000f))
        assertEquals(750f to 1000f, StampLayoutEngine.logicalDimensions(3000f, 4000f))
        assertEquals(1000f to 1000f, StampLayoutEngine.logicalDimensions(1000f, 1000f))
        val (lw, lh) = StampLayoutEngine.logicalDimensions(3000f, 1000f)
        assertEquals(1000f, lw, 0.001f)
        assertEquals(333.333f, lh, 0.01f)
    }

    @Test
    fun `group texts use uppercase labels and canonical values`() {
        assertEquals(
            listOf(
                "HANYA UNTUK: Persyaratan pembukaan rekening",
                "KEPADA: PT Bank Contoh",
                "30 Desember 2026",
            ),
            StampLayoutEngine.groupTexts(normalData),
        )
    }

    @Test
    fun `normal text lays out three groups in reading order with date on one line`() {
        // Landscape 1440x1080 -> logical 1000x750, S=750, Wmax=640: both fields fit on one line.
        val layout = StampLayoutEngine.layout(normalData, 1440, 1080, metrics)

        assertEquals(listOf(1, 1, 1), layout.linesPerGroup)
        assertEquals(3, layout.lines.size)
        assertEquals(listOf(0, 1, 2), layout.lines.map { it.groupIndex })
        assertEquals(
            listOf(
                "HANYA UNTUK: Persyaratan pembukaan rekening",
                "KEPADA: PT Bank Contoh",
                "30 Desember 2026",
            ),
            layout.lines.map { it.text },
        )
        assertEquals(0.030f * 750f, layout.fontSize, 0.001f)
        assertEquals(1000f, layout.logicalWidth, 0.001f)
        assertEquals(750f, layout.logicalHeight, 0.001f)
        assertEquals(750f, layout.shortestSide, 0.001f)
        assertEquals(layout.lines.maxOf { it.width }, layout.width, 0.001f)
        assertTrue(layout.width <= StampLayoutEngine.MAX_WIDTH_FACTOR * layout.logicalWidth + 0.001f)
    }

    @Test
    fun `portrait wraps long group at word boundaries within three lines`() {
        val layout = StampLayoutEngine.layout(normalData, 1080, 1440, metrics)
        assertEquals(listOf(2, 1, 1), layout.linesPerGroup)
        assertEquals(listOf(0, 0, 1, 2), layout.lines.map { it.groupIndex })
        assertEquals(
            listOf("HANYA UNTUK: Persyaratan pembukaan", "rekening", "KEPADA: PT Bank Contoh", "30 Desember 2026"),
            layout.lines.map { it.text },
        )
        assertEquals(0.030f * 750f, layout.fontSize, 0.001f)
        assertTrue(layout.lines.all { it.width <= StampLayoutEngine.MAX_WIDTH_FACTOR * 750f + 0.01f })
    }

    @Test
    fun `line height is 1_20F and group gap is 0_25F`() {
        val data = StampData(
            fields = StampFields("Keperluan ".repeat(5).trim(), "Penerima ".repeat(5).trim()),
            dateText = "30 Desember 2026",
        )
        // Narrow logical width forces multi-line groups.
        val layout = StampLayoutEngine.layoutLogical(data, 360f, 1000f, metrics)
        val font = layout.fontSize
        val pitch = StampLayoutEngine.LINE_HEIGHT_FACTOR * font
        val gap = StampLayoutEngine.GROUP_GAP_FACTOR * font
        val lines = layout.lines
        for (i in 1 until lines.size) {
            val delta = lines[i].baselineFromBlockTop - lines[i - 1].baselineFromBlockTop
            if (lines[i].groupIndex == lines[i - 1].groupIndex) {
                assertEquals(pitch, delta, 0.01f)
            } else {
                assertEquals(pitch + gap, delta, 0.01f)
            }
        }
        val expectedHeight = lines.size * pitch + 2 * gap
        assertEquals(expectedHeight, layout.height, 0.01f)
        assertTrue(layout.linesPerGroup[0] in 2..3)
        assertTrue(layout.linesPerGroup[1] in 2..3)
        assertEquals(1, layout.linesPerGroup[2])
    }

    @Test
    fun `baseline offset centers the font box inside its line box`() {
        val layout = StampLayoutEngine.layout(normalData, 1080, 1440, metrics)
        val font = layout.fontSize
        val ascent = metrics.ascent(font)
        val descent = metrics.descent(font)
        val expectedBaseline = (1.20f * font - (ascent + descent)) / 2f + ascent
        assertEquals(expectedBaseline, layout.lines.first().baselineFromBlockTop, 0.001f)
    }

    @Test
    fun `wraps at word boundaries and never drops text`() {
        val layout = StampLayoutEngine.layout(normalData, 1080, 1440, metrics)
        val group0 = layout.lines.filter { it.groupIndex == 0 }.joinToString(" ") { it.text }
        val group1 = layout.lines.filter { it.groupIndex == 1 }.joinToString(" ") { it.text }
        assertEquals("HANYA UNTUK: Persyaratan pembukaan rekening", group0)
        assertEquals("KEPADA: PT Bank Contoh", group1)
        for (line in layout.lines) {
            assertFalse(line.text.contains("…"))
            assertFalse(line.text.contains("..."))
            assertTrue(line.width <= StampLayoutEngine.MAX_WIDTH_FACTOR * layout.logicalWidth + 0.01f)
        }
    }

    @Test
    fun `mixed punctuation is preserved`() {
        val data = StampData(
            fields = StampFields("he said \"hi\", (a+b)/c & d's - e: f", "PT. Contoh & Rekan (Cabang)"),
            dateText = "1 Januari 2027",
        )
        val layout = StampLayoutEngine.layout(data, 1600, 900, metrics)
        val texts = StampLayoutEngine.groupTexts(data)
        for (group in 0..1) {
            val joined = layout.lines.filter { it.groupIndex == group }.joinToString(" ") { it.text }
            assertEquals(texts[group], joined)
        }
        assertEquals(listOf("1 Januari 2027"), layout.lines.filter { it.groupIndex == 2 }.map { it.text })
        layout.lines.forEach { assertFalse(it.text.contains("…")) }
    }

    @Test
    fun `sixty W in both fields shrinks font and keeps every character`() {
        val wide = FakeMetrics(widthPerChar = 0.95f)
        val data = StampData(StampFields("W".repeat(60), "W".repeat(60)), "30 Desember 2026")
        val layout = StampLayoutEngine.layout(data, 1000, 1000, wide)

        val s = 1000f
        val f0 = StampLayoutEngine.FONT_START_FACTOR * s
        val fmin = StampLayoutEngine.FONT_MIN_FACTOR * s
        assertTrue("font should shrink below F0", layout.fontSize < f0)
        assertTrue("font must stay within floor/ceiling", layout.fontSize in fmin..f0)
        // Shrink steps are multiples of 0.001*S.
        val steps = (f0 - layout.fontSize) / (StampLayoutEngine.FONT_STEP_FACTOR * s)
        assertEquals(steps.toInt().toFloat(), steps, 0.001f)

        assertTrue(layout.linesPerGroup[0] <= 3)
        assertTrue(layout.linesPerGroup[1] <= 3)
        assertEquals(1, layout.linesPerGroup[2])

        val group0 = layout.lines.filter { it.groupIndex == 0 }
        val group1 = layout.lines.filter { it.groupIndex == 1 }
        assertEquals("HANYA UNTUK:", group0.first().text)
        assertEquals("KEPADA:", group1.first().text)
        val purposeWs = group0.drop(1).joinToString("") { it.text }
        val recipientWs = group1.drop(1).joinToString("") { it.text }
        assertEquals("W".repeat(60), purposeWs)
        assertEquals("W".repeat(60), recipientWs)
        for (line in layout.lines) {
            assertTrue(line.width <= StampLayoutEngine.MAX_WIDTH_FACTOR * 1000f + 0.01f)
            assertFalse(line.text.contains("…"))
        }
    }

    @Test
    fun `landscape shrink is gradual over font steps`() {
        val wide = FakeMetrics(widthPerChar = 0.95f)
        val data = StampData(StampFields("W".repeat(60), "W".repeat(60)), "30 Desember 2026")
        val layout = StampLayoutEngine.layout(data, 1440, 1080, wide)
        val f0 = StampLayoutEngine.FONT_START_FACTOR * 750f
        assertTrue(layout.fontSize < f0)
        assertTrue(layout.fontSize >= StampLayoutEngine.FONT_MIN_FACTOR * 750f)
        assertTrue(layout.linesPerGroup.all { it <= 3 })
        assertEquals("W".repeat(60), layout.lines.filter { it.groupIndex == 0 }.drop(1).joinToString("") { it.text })
    }

    @Test
    fun `at font floor extra lines are allowed rather than truncating`() {
        val huge = FakeMetrics(widthPerChar = 4f)
        val data = StampData(StampFields("W".repeat(60), "W".repeat(60)), "30 Desember 2026")
        val layout = StampLayoutEngine.layoutLogical(data, 1000f, 1000f, huge)

        assertEquals(StampLayoutEngine.FONT_MIN_FACTOR * 1000f, layout.fontSize, 0.001f)
        assertTrue("overflow must be allowed at Fmin", layout.linesPerGroup[0] > 3 || layout.linesPerGroup[1] > 3)
        val purposeText = layout.lines.filter { it.groupIndex == 0 }.joinToString(" ") { it.text }
        val recipientText = layout.lines.filter { it.groupIndex == 1 }.joinToString(" ") { it.text }
        assertTrue(purposeText.replace(" ", "").endsWith("W".repeat(60)))
        assertTrue(recipientText.replace(" ", "").endsWith("W".repeat(60)))
        assertEquals(60, purposeText.count { it == 'W' })
        assertEquals(60, recipientText.count { it == 'W' })
        assertFalse(purposeText.contains("…"))
        assertFalse(recipientText.contains("…"))
    }

    @Test
    fun `single very long word is split by character`() {
        val data = StampData(StampFields("A".repeat(60), "B".repeat(60)), "30 Desember 2026")
        val layout = StampLayoutEngine.layoutLogical(data, 360f, 1000f, metrics)
        val group0 = layout.lines.filter { it.groupIndex == 0 }
        val group1 = layout.lines.filter { it.groupIndex == 1 }
        assertEquals("HANYA UNTUK:", group0.first().text)
        assertEquals("KEPADA:", group1.first().text)
        // Label letters include two A's, so inspect only the split value lines.
        val purposeValue = group0.drop(1).joinToString("") { it.text }
        val recipientValue = group1.drop(1).joinToString("") { it.text }
        assertEquals("A".repeat(60), purposeValue)
        assertEquals("B".repeat(60), recipientValue)
        assertEquals(3, group0.size)
        assertTrue(group0.drop(1).all { it.text.all { ch -> ch == 'A' } })
        group0.forEach { assertTrue(it.width <= StampLayoutEngine.MAX_WIDTH_FACTOR * 360f + 0.01f) }
    }

    @Test
    fun `extreme aspect ratios lay out without crash`() {
        val shapes = listOf(3000 to 1000, 1000 to 3000, 8000 to 6000, 64 to 64, 800 to 600)
        for ((w, h) in shapes) {
            val layout = StampLayoutEngine.layout(normalData, w, h, metrics)
            assertEquals(1000f, maxOf(layout.logicalWidth, layout.logicalHeight), 0.01f)
            assertEquals(1, layout.linesPerGroup[2])
            assertEquals(1, layout.lines.count { it.groupIndex == 2 })
            assertTrue(layout.fontSize >= StampLayoutEngine.FONT_MIN_FACTOR * layout.shortestSide - 0.001f)
            assertTrue(layout.fontSize <= StampLayoutEngine.FONT_START_FACTOR * layout.shortestSide + 0.001f)
        }
        val wide = StampLayoutEngine.layout(normalData, 3000, 1000, metrics)
        assertEquals(1000f, wide.logicalWidth, 0.01f)
        assertEquals(333.333f, wide.logicalHeight, 0.01f)
        val tall = StampLayoutEngine.layout(normalData, 1000, 3000, metrics)
        assertEquals(333.333f, tall.logicalWidth, 0.01f)
        assertEquals(1000f, tall.logicalHeight, 0.01f)
    }

    @Test
    fun `layout is deterministic for identical input`() {
        val first = StampLayoutEngine.layout(normalData, 1080, 1440, metrics)
        val second = StampLayoutEngine.layout(normalData, 1080, 1440, metrics)
        assertEquals(first, second)
        val wide = FakeMetrics(widthPerChar = 0.95f)
        val data = StampData(StampFields("W".repeat(60), "W".repeat(60)), "30 Desember 2026")
        assertEquals(
            StampLayoutEngine.layout(data, 1000, 1000, wide),
            StampLayoutEngine.layout(data, 1000, 1000, wide),
        )
    }

    @Test
    fun `font never exceeds initial size for short text`() {
        val layout = StampLayoutEngine.layoutLogical(
            StampData(StampFields("A", "B"), "30 Desember 2026"),
            1000f,
            1000f,
            metrics,
        )
        assertEquals(StampLayoutEngine.FONT_START_FACTOR * 1000f, layout.fontSize, 0.001f)
        assertTrue(abs(layout.linesPerGroup.sum() - 3) == 0)
    }
}
