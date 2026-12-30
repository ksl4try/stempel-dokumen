package com.stempeldokumen.app.imaging

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import kotlin.math.roundToInt

/** Abstraction over image decoding so export/preview logic can be tested with fakes. */
interface ImageSource {
    /** Upright, opaque (white-backed) ARGB_8888 bitmap with longest side <= 1600 px (no upscaling). */
    fun decodeForPreview(uri: Uri): Bitmap

    /** Upright, opaque (white-backed) ARGB_8888 bitmap with longest side <= [maxDimension] (no upscaling). */
    fun decodeForExport(uri: Uri, maxDimension: Int = EXPORT_MAX_DIMENSION): Bitmap

    companion object {
        const val PREVIEW_MAX_DIMENSION = 1600
        const val EXPORT_MAX_DIMENSION = 4096
        const val EXPORT_FALLBACK_MAX_DIMENSION = 3072
    }
}

/** Classified decode failure (corrupt file, unsupported format, unreadable URI). */
class ImageDecodeException(cause: Throwable) : Exception(cause)

/**
 * Image pipeline (F-11): ImageDecoder applies EXIF orientation and handles animated images as a
 * static first frame. Every decoded image is flattened onto a white opaque ARGB_8888 bitmap so
 * transparent pixels become white and the result is mutable for stamping. Never upscales.
 */
class ImagePipeline(private val contentResolver: ContentResolver) : ImageSource {

    override fun decodeForPreview(uri: Uri): Bitmap = decode(uri, ImageSource.PREVIEW_MAX_DIMENSION)

    override fun decodeForExport(uri: Uri, maxDimension: Int): Bitmap = decode(uri, maxDimension)

    private fun decode(uri: Uri, maxDimension: Int): Bitmap {
        val decoded: Bitmap = try {
            val source = ImageDecoder.createSource(contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val width = info.size.width
                val height = info.size.height
                val longest = maxOf(width, height)
                if (longest > maxDimension && longest > 0) {
                    val scale = maxDimension.toFloat() / longest
                    decoder.setTargetSize(
                        maxOf(1, (width * scale).roundToInt()),
                        maxOf(1, (height * scale).roundToInt()),
                    )
                }
            }
        } catch (oom: OutOfMemoryError) {
            throw oom
        } catch (e: Exception) {
            throw ImageDecodeException(e)
        }

        return try {
            flattenToOpaqueArgb(decoded)
        } catch (oom: OutOfMemoryError) {
            decoded.recycle()
            throw oom
        } catch (e: Exception) {
            decoded.recycle()
            throw ImageDecodeException(e)
        }
    }

    private fun flattenToOpaqueArgb(source: Bitmap): Bitmap {
        val output = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(output)
            canvas.drawColor(Color.WHITE)
            canvas.drawBitmap(source, 0f, 0f, null)
        } catch (t: Throwable) {
            output.recycle()
            throw t
        } finally {
            if (source !== output && !source.isRecycled) source.recycle()
        }
        return output
    }
}
