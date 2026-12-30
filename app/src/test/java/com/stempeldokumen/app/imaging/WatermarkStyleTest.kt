package com.stempeldokumen.app.imaging

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Locks the calibrated stamp parameters to FITUR §4.3–§4.4 and docs/qa/kalibrasi-stempel.md. */
class WatermarkStyleTest {

    @Test
    fun `layer A stays inside calibration ranges`() {
        val a = WatermarkStyle.LAYER_A
        assertEquals(-30f, a.angleDeg, 0f)
        assertTrue(a.fillAlpha in 0.24f..0.32f)
        assertTrue(a.strokeAlpha in 0.24f..0.32f)
        assertTrue(a.strokeWidthFactor in 0.035f..0.060f)
        assertTrue(a.jitterAngleDeg in 0f..1.5f)
        assertTrue(a.jitterShiftFactor in 0f..0.03f)
        assertTrue(a.jitterAlphaMin in 0.90f..1.10f && a.jitterAlphaMax in 0.90f..1.10f)
    }

    @Test
    fun `layer B stays inside calibration ranges and is lighter than layer A`() {
        val a = WatermarkStyle.LAYER_A
        val b = WatermarkStyle.LAYER_B
        assertEquals(30f, b.angleDeg, 0f)
        assertTrue(b.fillAlpha in 0.10f..0.16f)
        assertTrue(b.strokeAlpha in 0.10f..0.16f)
        assertTrue(b.strokeWidthFactor in 0.025f..0.050f)
        assertTrue(b.fillAlpha < a.fillAlpha)
        assertTrue(b.strokeAlpha < a.strokeAlpha)
        assertTrue(b.jitterAngleDeg in 0f..1.5f)
        assertTrue(b.jitterShiftFactor in 0f..0.03f)
        assertTrue(b.jitterAlphaMin in 0.90f..1.10f && b.jitterAlphaMax in 0.90f..1.10f)
    }

    @Test
    fun `stagger and pitch factors match the locked spec`() {
        assertEquals(0.50f, WatermarkStyle.LAYER_A.staggerFactor, 0f)
        assertEquals(0.0f, WatermarkStyle.LAYER_A.staggerShiftFactor, 0f)
        assertEquals(0.50f, WatermarkStyle.LAYER_B.staggerFactor, 0f)
        assertEquals(0.25f, WatermarkStyle.LAYER_B.staggerShiftFactor, 0f)
        assertEquals(1.10f, WatermarkStyle.LAYER_A.pitchXGapFactor, 0f)
        assertEquals(2.20f, WatermarkStyle.LAYER_A.pitchYGapFactor, 0f)
        assertEquals(1.50f, WatermarkStyle.LAYER_B.pitchXGapFactor, 0f)
        assertEquals(3.00f, WatermarkStyle.LAYER_B.pitchYGapFactor, 0f)
        assertEquals(1, WatermarkStyle.LAYER_A.id)
        assertEquals(2, WatermarkStyle.LAYER_B.id)
    }

    @Test
    fun `ribbon parameters stay inside calibration ranges`() {
        assertTrue(WatermarkStyle.RIBBON_WIDTH_FACTOR in 0.050f..0.060f)
        assertTrue(WatermarkStyle.RIBBON_FILL_ALPHA in 0.34f..0.42f)
        assertTrue(WatermarkStyle.RIBBON_STROKE_ALPHA in 0.20f..0.28f)
        assertEquals(0.015f, WatermarkStyle.RIBBON_FONT_FACTOR, 0f)
        assertEquals(0.035f, WatermarkStyle.RIBBON_STROKE_WIDTH_FACTOR, 0f)
        assertEquals(" • ", WatermarkStyle.RIBBON_SEPARATOR)
    }
}
