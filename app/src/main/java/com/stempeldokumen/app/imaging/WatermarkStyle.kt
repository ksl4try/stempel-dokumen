package com.stempeldokumen.app.imaging

/**
 * Final locked stamp parameters (FITUR §4.3–§4.4, calibrated in docs/qa/kalibrasi-stempel.md).
 * All geometric values are factors of logical units (longest side = 1000) or of the font size F.
 */
object WatermarkStyle {
    data class LayerStyle(
        val id: Int,
        val angleDeg: Float,
        val fillAlpha: Float,
        val strokeAlpha: Float,
        val strokeWidthFactor: Float,
        val pitchXGapFactor: Float,
        val pitchYGapFactor: Float,
        val staggerFactor: Float,
        val staggerShiftFactor: Float,
        val jitterAngleDeg: Float,
        val jitterShiftFactor: Float,
        val jitterAlphaMin: Float,
        val jitterAlphaMax: Float,
    )

    /** Layer A (primary): -30°, alpha 0.28 (calibration 0.24–0.32). */
    val LAYER_A = LayerStyle(
        id = 1,
        angleDeg = -30f,
        fillAlpha = 0.28f,
        strokeAlpha = 0.28f,
        strokeWidthFactor = 0.045f,
        pitchXGapFactor = 1.10f,
        pitchYGapFactor = 2.20f,
        staggerFactor = 0.50f,
        staggerShiftFactor = 0.0f,
        jitterAngleDeg = 1.2f,
        jitterShiftFactor = 0.02f,
        jitterAlphaMin = 0.92f,
        jitterAlphaMax = 1.08f,
    )

    /** Layer B (secondary): +30°, alpha 0.14 (< A, calibration 0.10–0.16). */
    val LAYER_B = LayerStyle(
        id = 2,
        angleDeg = 30f,
        fillAlpha = 0.14f,
        strokeAlpha = 0.14f,
        strokeWidthFactor = 0.035f,
        pitchXGapFactor = 1.50f,
        pitchYGapFactor = 3.00f,
        staggerFactor = 0.50f,
        staggerShiftFactor = 0.25f,
        jitterAngleDeg = 1.2f,
        jitterShiftFactor = 0.02f,
        jitterAlphaMin = 0.92f,
        jitterAlphaMax = 1.08f,
    )

    // Frame ribbon (FITUR §4.4)
    const val RIBBON_WIDTH_FACTOR = 0.055f // calibration 0.050–0.060 * S
    const val RIBBON_FONT_FACTOR = 0.015f
    const val RIBBON_FILL_ALPHA = 0.38f // calibration 0.34–0.42
    const val RIBBON_STROKE_ALPHA = 0.24f // calibration 0.20–0.28
    const val RIBBON_STROKE_WIDTH_FACTOR = 0.035f
    const val RIBBON_GAP_FACTOR = 1.0f // gap between repeated ribbon copies, × ribbon font size
    const val RIBBON_SEPARATOR = " • "

    const val COLOR_FILL = 0xFFFFFFFF.toInt()
    const val COLOR_STROKE = 0xFF000000.toInt()
}
