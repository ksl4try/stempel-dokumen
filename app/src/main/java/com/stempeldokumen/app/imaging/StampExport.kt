package com.stempeldokumen.app.imaging

import android.graphics.Bitmap
import android.net.Uri
import com.stempeldokumen.app.domain.SavedStamp
import com.stempeldokumen.app.domain.StampData
import com.stempeldokumen.app.storage.StampSaver
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** Classified export failures used by the UI to pick the right error message (F-08). */
sealed class ExportException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class Memory(cause: Throwable? = null) : ExportException("Out of memory while exporting stamp", cause)
    class Storage(cause: Throwable? = null) : ExportException("Storage failure while saving stamp", cause)
    class Unexpected(cause: Throwable? = null) : ExportException("Unexpected failure while exporting stamp", cause)
}

/** Export contract: decode source at export resolution, burn stamp, encode JPEG, persist. */
interface StampExport {
    suspend fun export(uri: Uri, data: StampData, baseName: String): SavedStamp
}

/**
 * Production exporter (T-302):
 *  - decode at <= 4096 px, render, encode JPEG quality 92 entirely in memory
 *  - on OutOfMemoryError, release everything and retry ONCE at 3072 px
 *  - never writes temporary files; only [StampSaver] writes the final JPEG
 */
class StampExporter(
    private val decode: (Uri, Int) -> Bitmap,
    private val renderer: StampRenderer,
    private val encoder: JpegEncoder = JpegEncoder.Default,
    private val saver: StampSaver,
    private val cpuDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : StampExport {

    override suspend fun export(uri: Uri, data: StampData, baseName: String): SavedStamp {
        val jpeg = try {
            withContext(cpuDispatcher) {
                renderToJpeg(uri, data, ImageSource.EXPORT_MAX_DIMENSION)
            }
        } catch (oom: OutOfMemoryError) {
            try {
                withContext(cpuDispatcher) {
                    renderToJpeg(uri, data, ImageSource.EXPORT_FALLBACK_MAX_DIMENSION)
                }
            } catch (fallbackOom: OutOfMemoryError) {
                throw ExportException.Memory(fallbackOom)
            } catch (e: ImageDecodeException) {
                throw ExportException.Unexpected(e)
            } catch (e: Exception) {
                throw ExportException.Unexpected(e)
            }
        } catch (e: ImageDecodeException) {
            throw ExportException.Unexpected(e)
        } catch (e: Exception) {
            throw ExportException.Unexpected(e)
        }

        return try {
            saver.save(jpeg, baseName)
        } catch (e: IOException) {
            throw ExportException.Storage(e)
        } catch (oom: OutOfMemoryError) {
            throw ExportException.Memory(oom)
        } catch (e: Exception) {
            throw ExportException.Unexpected(e)
        }
    }

    private fun renderToJpeg(uri: Uri, data: StampData, maxDimension: Int): ByteArray {
        var bitmap: Bitmap? = null
        try {
            bitmap = decode(uri, maxDimension)
            val stamped = renderer.render(bitmap, data)
            return encoder.encode(stamped, com.stempeldokumen.app.domain.FileNames.JPEG_QUALITY)
        } finally {
            bitmap?.let { if (!it.isRecycled) it.recycle() }
        }
    }
}
