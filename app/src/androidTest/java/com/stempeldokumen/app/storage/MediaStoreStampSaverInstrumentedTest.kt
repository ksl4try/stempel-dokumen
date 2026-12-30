package com.stempeldokumen.app.storage

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

/**
 * T-303 / T-502 on the real API 36.1 emulator: MediaStore insert with IS_PENDING 1 -> 0,
 * RELATIVE_PATH, collision suffixes, readable bytes, two saves never overwrite, and no new
 * permission is required for any of it.
 */
@RunWith(AndroidJUnit4::class)
class MediaStoreStampSaverInstrumentedTest {

    private lateinit var context: Context
    private lateinit var resolver: android.content.ContentResolver
    private lateinit var saver: MediaStoreStampSaver
    private val created = mutableListOf<Uri>()
    private lateinit var prefix: String

    @Before
    fun setUp() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        context = instrumentation.targetContext
        resolver = context.contentResolver
        saver = MediaStoreStampSaver(resolver)
        prefix = "UjiInstr_${System.currentTimeMillis()}"
    }

    @After
    fun tearDown() {
        for (uri in created) {
            try {
                resolver.delete(uri, null, null)
            } catch (_: Exception) {
            }
        }
        // Also clean up any orphan rows from a failed assertion.
        try {
            resolver.delete(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?",
                arrayOf("$prefix%"),
            )
        } catch (_: Exception) {
        }
    }

    private fun fakeJpeg(tag: Int, size: Int = 2048): ByteArray {
        val header = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        return header + ByteArray(size) { ((it * 31 + tag) and 0xFF).toByte() }
    }

    private fun row(uri: Uri): Map<String, String?> {
        val projection = arrayOf(
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.RELATIVE_PATH,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.IS_PENDING,
            MediaStore.MediaColumns.SIZE,
        )
        resolver.query(uri, projection, null, null, null)?.use { cursor ->
            assertTrue("row for $uri must exist", cursor.moveToFirst())
            return projection.associateWith { column ->
                val index = cursor.getColumnIndex(column)
                if (index < 0 || cursor.isNull(index)) null else cursor.getString(index)
            }
        }
        throw AssertionError("query returned null for $uri")
    }

    private fun findByName(name: String): List<Uri> {
        val ids = mutableListOf<Uri>()
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        resolver.query(
            collection,
            arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.RELATIVE_PATH),
            "${MediaStore.MediaColumns.DISPLAY_NAME} = ?",
            arrayOf(name),
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val path = cursor.getString(1)
                if (path == "Pictures/StempelDokumen/") {
                    ids += ContentUris.withAppendedId(collection, id)
                }
            }
        }
        return ids
    }

    private fun readAll(uri: Uri): ByteArray = resolver.openInputStream(uri)!!.use { it.readBytes() }

    @Test
    fun saveCreatesPublishedJpegInPicturesStempelDokumenWithExactBytes() = runBlocking {
        val bytes = fakeJpeg(1)
        val saved = saver.save(bytes, "${prefix}_A")
        created += saved.uri

        assertEquals("${prefix}_A.jpg", saved.displayName)
        assertEquals("Pictures/StempelDokumen", saved.relativePath)
        assertEquals("content", saved.uri.scheme)

        val meta = row(saved.uri)
        assertEquals("${prefix}_A.jpg", meta[MediaStore.MediaColumns.DISPLAY_NAME])
        assertEquals("Pictures/StempelDokumen/", meta[MediaStore.MediaColumns.RELATIVE_PATH])
        assertEquals("image/jpeg", meta[MediaStore.MediaColumns.MIME_TYPE])
        assertEquals("0", meta[MediaStore.MediaColumns.IS_PENDING])
        assertEquals(bytes.size.toString(), meta[MediaStore.MediaColumns.SIZE])

        assertArrayEquals(bytes, readAll(saved.uri))
        val found = findByName("${prefix}_A.jpg")
        assertEquals(listOf(saved.uri), found)
    }

    @Test
    fun twoSavesWithTheSameBaseNameNeverOverwriteEachOther() = runBlocking {
        val firstBytes = fakeJpeg(10, 1500)
        val secondBytes = fakeJpeg(20, 2600)
        val thirdBytes = fakeJpeg(30, 900)

        val first = saver.save(firstBytes, "${prefix}_B")
        created += first.uri
        val second = saver.save(secondBytes, "${prefix}_B")
        created += second.uri
        val third = saver.save(thirdBytes, "${prefix}_B")
        created += third.uri

        assertEquals("${prefix}_B.jpg", first.displayName)
        assertEquals("${prefix}_B_2.jpg", second.displayName)
        assertEquals("${prefix}_B_3.jpg", third.displayName)

        val uris = setOf(first.uri, second.uri, third.uri)
        assertEquals("each save must create a distinct MediaStore row", 3, uris.size)
        assertNotEquals(first.uri, second.uri)

        assertArrayEquals("first file must not be overwritten", firstBytes, readAll(first.uri))
        assertArrayEquals(secondBytes, readAll(second.uri))
        assertArrayEquals(thirdBytes, readAll(third.uri))

        assertEquals("0", row(first.uri)[MediaStore.MediaColumns.IS_PENDING])
        assertEquals("0", row(second.uri)[MediaStore.MediaColumns.IS_PENDING])
        assertEquals("0", row(third.uri)[MediaStore.MediaColumns.IS_PENDING])
        assertEquals(1, findByName("${prefix}_B.jpg").size)
        assertEquals(1, findByName("${prefix}_B_2.jpg").size)
        assertEquals(1, findByName("${prefix}_B_3.jpg").size)
    }

    @Test
    fun savingTheSameBaseNameTenTimesProducesTenUniqueReadableRows() = runBlocking {
        val names = mutableSetOf<String>()
        val payloads = mutableMapOf<String, ByteArray>()
        repeat(10) { index ->
            val bytes = fakeJpeg(index, 512 + index * 37)
            val saved = saver.save(bytes, "${prefix}_C")
            created += saved.uri
            assertTrue("duplicate name ${saved.displayName}", names.add(saved.displayName))
            payloads[saved.displayName] = bytes
        }
        assertEquals(10, names.size)
        assertTrue("${prefix}_C.jpg" in names)
        assertTrue("${prefix}_C_10.jpg" in names)
        for (saved in created) {
            assertArrayEquals(payloads[row(saved)[MediaStore.MediaColumns.DISPLAY_NAME]], readAll(saved))
        }
    }

    @Test
    fun saveTouchesOnlyTheStempelDokumenFolderAndNeedsNoStoragePermission() = runBlocking {
        val saved = saver.save(fakeJpeg(99), "${prefix}_D")
        created += saved.uri
        assertEquals("Pictures/StempelDokumen/", row(saved.uri)[MediaStore.MediaColumns.RELATIVE_PATH])

        // The app declares zero permissions, so there is nothing to grant here: the save worked anyway.
        val requested = context.packageManager.getPackageInfo(
            context.packageName,
            android.content.pm.PackageManager.GET_PERMISSIONS,
        ).requestedPermissions
        assertTrue("app must not request any permission", requested == null || requested.isEmpty())
    }

    @Test
    fun deletingTheReturnedUriRemovesTheRow() = runBlocking {
        val saved = saver.save(fakeJpeg(42), "${prefix}_E")
        created += saved.uri
        assertEquals(1, findByName("${prefix}_E.jpg").size)
        val deleted = resolver.delete(saved.uri, null, null)
        assertEquals(1, deleted)
        assertTrue(findByName("${prefix}_E.jpg").isEmpty())
        try {
            val bytes = readAll(saved.uri)
            // Some providers keep a cached stream briefly; if it still opens, it must not be reachable by name.
            assertNotNull(bytes)
        } catch (_: Exception) {
            // Expected: the file is gone.
        }
    }

    @Test
    fun realExporterWritesThroughMediaStoreAndProducesReadableJpeg() = runBlocking {
        // A minimal real JPEG (solid colour) encoded with the production encoder, then saved via the real saver.
        val bitmap = android.graphics.Bitmap.createBitmap(320, 240, android.graphics.Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.rgb(200, 220, 240))
        val jpeg = com.stempeldokumen.app.imaging.JpegEncoder.Default.encode(bitmap, 92)
        val saved = saver.save(jpeg, "${prefix}_F")
        created += saved.uri

        val bytes = readAll(saved.uri)
        assertArrayEquals(jpeg, bytes)
        assertFalse(bytes.isEmpty())
        val decoded = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        assertEquals(320, decoded.width)
        assertEquals(240, decoded.height)
    }
}
