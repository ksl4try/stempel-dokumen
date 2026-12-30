package com.stempeldokumen.app.testing

import android.content.Context
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.security.MessageDigest

/** Copies synthetic samples bundled as androidTest assets into the test cache and returns URIs. */
object SampleAssets {
    const val KTP = "ktp_contoh.jpg"
    const val KK = "kk_contoh.jpg"
    const val DARK = "dokumen_gelap.jpg"
    const val WHITE = "dokumen_putih.jpg"
    const val CAMERA = "kamera_tegak.jpg"
    const val EXIF_90 = "exif_rot90.jpg"
    const val EXIF_180 = "exif_rot180.jpg"
    const val EXIF_270 = "exif_rot270.jpg"
    const val PNG_TRANSPARENT = "transparan.png"
    const val WEBP_TRANSPARENT = "transparan.webp"
    const val SMALL_800 = "kecil_800x600.jpg"
    const val SQUARE_1000 = "kotak_1000x1000.jpg"
    const val LARGE_8000 = "besar_8000x6000.jpg"
    const val WIDE_3_1 = "lebar_3000x1000.jpg"
    const val TALL_1_3 = "tinggi_1000x3000.jpg"
    const val TINY_64 = "mini_64x64.png"
    const val GIF = "animasi.gif"
    const val CORRUPT = "rusak.jpg"

    fun all(): List<String> = listOf(
        KTP, KK, DARK, WHITE, CAMERA, EXIF_90, EXIF_180, EXIF_270, PNG_TRANSPARENT, WEBP_TRANSPARENT,
        SMALL_800, SQUARE_1000, LARGE_8000, WIDE_3_1, TALL_1_3, TINY_64, GIF, CORRUPT,
    )

    fun copyToCache(context: Context, name: String): File {
        val dir = File(context.cacheDir, "test-samples").apply { mkdirs() }
        val out = File(dir, name)
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        assets.open(name).use { input -> out.outputStream().use { input.copyTo(it) } }
        return out
    }

    fun uri(context: Context, name: String): Uri = Uri.fromFile(copyToCache(context, name))

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
