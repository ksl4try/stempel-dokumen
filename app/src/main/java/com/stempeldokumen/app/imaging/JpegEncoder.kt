package com.stempeldokumen.app.imaging

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import java.io.IOException

/** Encodes a stamped bitmap into a flat JPEG byte array (no EXIF/GPS/XMP metadata is added). */
fun interface JpegEncoder {
    fun encode(bitmap: Bitmap, quality: Int): ByteArray

    companion object {
        /** Default in-memory encoder used by production exports. */
        val Default = JpegEncoder { bitmap, quality ->
            val out = ByteArrayOutputStream(bitmap.byteCount / 4)
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)) {
                throw IOException("Bitmap.compress returned false")
            }
            out.toByteArray()
        }
    }
}
