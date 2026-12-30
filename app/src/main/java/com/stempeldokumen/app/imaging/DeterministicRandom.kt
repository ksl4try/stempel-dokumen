package com.stempeldokumen.app.imaging

/**
 * Stable xorshift64* generator: no wall-clock seed, identical output for identical tile keys.
 * Keeping jitter deterministic is what makes preview and export identical (F-06 §4.5).
 */
internal class DeterministicRandom(seed: Long) {
    private var state: Long = if (seed == 0L) -7046029254386353131L else seed

    fun nextFloat(): Float {
        var x = state
        x = x xor (x ushr 12)
        x = x xor (x shl 25)
        x = x xor (x ushr 27)
        state = x
        val value = x * 2685821657736338717L
        val bits = ((value ushr 40).toInt()) and 0xFFFFFF
        return bits / 16777216f
    }
}

/** Mix (layer, row, col) into a well-distributed 64-bit seed (SplitMix64 finalizer). */
internal fun tileSeed(layerId: Int, row: Int, col: Int): Long {
    var z = 0x243F6A8885A308D3L
    z = z xor (layerId.toLong() * -7046029254386353131L)
    z = z xor (row.toLong() * -4658895280553007687L)
    z = z xor (col.toLong() * -7723592293110705685L)
    z = (z xor (z ushr 30)) * -4658895280553007687L
    z = (z xor (z ushr 27)) * -7723592293110705685L
    return z xor (z ushr 31)
}
