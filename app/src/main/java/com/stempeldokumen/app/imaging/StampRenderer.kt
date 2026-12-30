package com.stempeldokumen.app.imaging

import android.graphics.Bitmap
import com.stempeldokumen.app.domain.StampData

/**
 * Draws the hardened stamp into a mutable, opaque source bitmap and returns the same bitmap.
 * Implementations perform no I/O and keep no state between calls.
 */
fun interface StampRenderer {
    fun render(source: Bitmap, data: StampData): Bitmap
}
