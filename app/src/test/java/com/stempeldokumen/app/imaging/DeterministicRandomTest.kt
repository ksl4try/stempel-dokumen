package com.stempeldokumen.app.imaging

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeterministicRandomTest {

    @Test
    fun `tile seed depends only on layer row and column`() {
        assertEquals(tileSeed(1, 0, 0), tileSeed(1, 0, 0))
        assertEquals(tileSeed(2, 3, -4), tileSeed(2, 3, -4))
        assertNotEquals(tileSeed(1, 0, 0), tileSeed(2, 0, 0))
        assertNotEquals(tileSeed(1, 0, 0), tileSeed(1, 1, 0))
        assertNotEquals(tileSeed(1, 0, 0), tileSeed(1, 0, 1))
        assertNotEquals(tileSeed(1, 5, 7), tileSeed(1, 7, 5))
    }

    @Test
    fun `jitter stream is deterministic and reproducible across instances`() {
        val a = DeterministicRandom(tileSeed(1, 2, -3))
        val b = DeterministicRandom(tileSeed(1, 2, -3))
        val first = List(20) { a.nextFloat() }
        val second = List(20) { b.nextFloat() }
        assertEquals(first, second)
        assertTrue(first.all { it >= 0f && it < 1f })
    }

    @Test
    fun `jitter values stay inside spec ranges`() {
        // Jitter transforms from WatermarkStyle: angle ±1.2°, shift ±2% pitch, alpha ×0.92–1.08.
        for (layer in listOf(WatermarkStyle.LAYER_A, WatermarkStyle.LAYER_B)) {
            for (row in -8..8) {
                for (col in -8..8) {
                    val rng = DeterministicRandom(tileSeed(layer.id, row, col))
                    val angleJitter = (rng.nextFloat() * 2f - 1f) * layer.jitterAngleDeg
                    val shiftX = (rng.nextFloat() * 2f - 1f) * layer.jitterShiftFactor
                    val shiftY = (rng.nextFloat() * 2f - 1f) * layer.jitterShiftFactor
                    val alphaFactor = layer.jitterAlphaMin + rng.nextFloat() * (layer.jitterAlphaMax - layer.jitterAlphaMin)
                    assertTrue(angleJitter in -1.5f..1.5f)
                    assertTrue(shiftX in -0.03f..0.03f)
                    assertTrue(shiftY in -0.03f..0.03f)
                    assertTrue(alphaFactor in 0.90f..1.10f)
                    // Alpha after jitter must stay inside the calibration ranges from FITUR §4.3.
                    val fill = layer.fillAlpha * alphaFactor
                    if (layer.id == 1) {
                        assertTrue("Layer A alpha $fill out of 0.24–0.32", fill in 0.24f..0.32f)
                    } else {
                        assertTrue("Layer B alpha $fill out of 0.10–0.16", fill in 0.10f..0.16f)
                    }
                }
            }
        }
    }

    @Test
    fun `different tiles get decorrelated first values`() {
        val values = HashSet<Float>()
        for (row in 0 until 10) {
            for (col in 0 until 10) {
                values += DeterministicRandom(tileSeed(1, row, col)).nextFloat()
            }
        }
        assertTrue("expected varied jitter, got ${values.size}", values.size > 90)
    }
}
