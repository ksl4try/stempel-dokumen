package com.stempeldokumen.app.storage

import android.content.ContentValues
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream

/**
 * T-303: MediaStore saver bookkeeping tested through the injectable [StampFileStore] seam:
 * pending row -> write -> publish, collision suffixes, cleanup on every failure mode.
 * Real MediaStore integration on the emulator lives in MediaStoreStampSaverInstrumentedTest.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MediaStoreStampSaverTest {

    private val collectionUri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    private val insertedUri: Uri = Uri.parse("content://media/external/images/media/101")
    private val payload = byteArrayOf(9, 8, 7, 6, 5)

    private class FakeStore : StampFileStore {
        var existingNames: Set<String> = emptySet()
        var listError: Exception? = null
        var insertResult: Uri? = Uri.parse("content://media/external/images/media/101")
        var insertError: Exception? = null
        var outputStream: OutputStream? = ByteArrayOutputStream()
        var openError: Exception? = null
        var publishError: Exception? = null
        var deleteError: Exception? = null
        var failDelete: (() -> Unit)? = null

        val listCalls = mutableListOf<Pair<Uri, String>>()
        val insertCalls = mutableListOf<Pair<Uri, ContentValues>>()
        val publishCalls = mutableListOf<Pair<Uri, ContentValues>>()
        val deleteCalls = mutableListOf<Uri>()

        override fun listNames(collection: Uri, directoryWithSlash: String): Set<String> {
            listCalls += collection to directoryWithSlash
            listError?.let { throw it }
            return existingNames
        }

        override fun insert(collection: Uri, values: ContentValues): Uri? {
            insertCalls += collection to values
            insertError?.let { throw it }
            return insertResult
        }

        override fun openOutput(uri: Uri): OutputStream? {
            openError?.let { throw it }
            return outputStream
        }

        override fun publish(uri: Uri, values: ContentValues) {
            publishCalls += uri to values
            publishError?.let { throw it }
        }

        override fun delete(uri: Uri) {
            deleteCalls += uri
            failDelete?.invoke()
            deleteError?.let { throw it }
        }
    }

    private fun saver(store: FakeStore) = MediaStoreStampSaver(store, Dispatchers.Unconfined)

    @Test
    fun `save inserts a pending jpeg in Pictures StempelDokumen writes bytes then publishes`() = runBlocking {
        val store = FakeStore()
        val out = ByteArrayOutputStream()
        store.outputStream = out

        val saved = saver(store).save(payload, "Stempel_20261230_090507")

        assertEquals(collectionUri, store.listCalls.single().first)
        assertEquals("Pictures/StempelDokumen/", store.listCalls.single().second)

        val (insertedInto, insertValues) = store.insertCalls.single()
        assertEquals(collectionUri, insertedInto)
        assertEquals("Stempel_20261230_090507.jpg", insertValues.getAsString(MediaStore.MediaColumns.DISPLAY_NAME))
        assertEquals("image/jpeg", insertValues.getAsString(MediaStore.MediaColumns.MIME_TYPE))
        assertEquals("Pictures/StempelDokumen/", insertValues.getAsString(MediaStore.MediaColumns.RELATIVE_PATH))
        assertEquals(1, insertValues.getAsInteger(MediaStore.MediaColumns.IS_PENDING))

        assertEquals(payload.toList(), out.toByteArray().toList())

        val (publishedUri, publishValues) = store.publishCalls.single()
        assertEquals(insertedUri, publishedUri)
        assertEquals(0, publishValues.getAsInteger(MediaStore.MediaColumns.IS_PENDING))
        assertNull("publish must only flip IS_PENDING", publishValues.getAsString(MediaStore.MediaColumns.DISPLAY_NAME))
        assertTrue(store.deleteCalls.isEmpty())

        assertEquals(insertedUri, saved.uri)
        assertEquals("Stempel_20261230_090507.jpg", saved.displayName)
        assertEquals("Pictures/StempelDokumen", saved.relativePath)
    }

    @Test
    fun `collisions use _2 _3 suffixes and existing names are queried`() = runBlocking {
        val base = "Stempel_20261230_090507"
        val store = FakeStore()
        store.existingNames = setOf("other.jpg", "$base.jpg", "${base}_2.jpg")

        val saved = saver(store).save(payload, base)

        assertEquals("${base}_3.jpg", saved.displayName)
        assertEquals("${base}_3.jpg", store.insertCalls.single().second.getAsString(MediaStore.MediaColumns.DISPLAY_NAME))
    }

    @Test
    fun `name stays unsuffixed when the folder has no collision`() = runBlocking {
        val store = FakeStore()
        store.existingNames = setOf("Stempel_20261230_090506.jpg", "Stempel_20261230_090507_2.jpg")
        val saved = saver(store).save(payload, "Stempel_20261230_090507")
        assertEquals("Stempel_20261230_090507.jpg", saved.displayName)
    }

    @Test
    fun `failed insert returns null and leaves nothing to clean up`() = runBlocking {
        val store = FakeStore()
        store.insertResult = null
        try {
            saver(store).save(payload, "name")
            fail("expected IOException")
        } catch (e: IOException) {
            assertTrue(e.message!!.contains("null"))
        }
        assertTrue(store.publishCalls.isEmpty())
        assertTrue(store.deleteCalls.isEmpty())
    }

    @Test
    fun `insert throwing is wrapped in IOException`() = runBlocking {
        val store = FakeStore()
        store.insertError = SecurityException("denied")
        try {
            saver(store).save(payload, "name")
            fail("expected IOException")
        } catch (e: IOException) {
            assertTrue(e.cause is SecurityException)
        }
        assertTrue(store.deleteCalls.isEmpty())
    }

    @Test
    fun `null output stream deletes the pending row and throws IOException`() = runBlocking {
        val store = FakeStore()
        store.outputStream = null
        try {
            saver(store).save(payload, "name")
            fail("expected IOException")
        } catch (e: IOException) {
            // expected
        }
        assertEquals(listOf(insertedUri), store.deleteCalls)
        assertTrue("must not publish a half-written entry", store.publishCalls.isEmpty())
    }

    @Test
    fun `openOutputStream throwing deletes the pending row and rethrows IOException`() = runBlocking {
        val store = FakeStore()
        store.openError = IOException("no space")
        try {
            saver(store).save(payload, "name")
            fail("expected IOException")
        } catch (e: IOException) {
            assertEquals("no space", e.message)
        }
        assertEquals(listOf(insertedUri), store.deleteCalls)
        assertTrue(store.publishCalls.isEmpty())
    }

    @Test
    fun `write failure mid-stream deletes the pending row and never publishes`() = runBlocking {
        val store = FakeStore()
        store.outputStream = object : OutputStream() {
            override fun write(b: Int) {}
            override fun write(b: ByteArray, off: Int, len: Int) {
                throw IOException("disk full while writing")
            }
        }
        try {
            saver(store).save(payload, "name")
            fail("expected IOException")
        } catch (e: IOException) {
            assertEquals("disk full while writing", e.message)
        }
        assertEquals(listOf(insertedUri), store.deleteCalls)
        assertTrue(store.publishCalls.isEmpty())
    }

    @Test
    fun `publish failure deletes the pending row and wraps the error`() = runBlocking {
        val store = FakeStore()
        store.publishError = IllegalStateException("provider died")
        try {
            saver(store).save(payload, "name")
            fail("expected IOException")
        } catch (e: IOException) {
            assertTrue(e.cause is IllegalStateException)
        }
        assertEquals(listOf(insertedUri), store.deleteCalls)
    }

    @Test
    fun `out of memory while writing still deletes the pending row and rethrows`() = runBlocking {
        val store = FakeStore()
        store.outputStream = object : OutputStream() {
            override fun write(b: Int) {}
            override fun write(b: ByteArray, off: Int, len: Int) {
                throw OutOfMemoryError("no heap")
            }
        }
        try {
            saver(store).save(payload, "name")
            fail("expected OutOfMemoryError")
        } catch (e: OutOfMemoryError) {
            // expected
        }
        assertEquals(listOf(insertedUri), store.deleteCalls)
        assertTrue(store.publishCalls.isEmpty())
    }

    @Test
    fun `a failing cleanup delete does not mask the original write error`() = runBlocking {
        val store = FakeStore()
        store.openError = IOException("original failure")
        store.deleteError = IllegalStateException("delete failed too")
        try {
            saver(store).save(payload, "name")
            fail("expected IOException")
        } catch (e: IOException) {
            assertEquals("original failure", e.message)
        }
        assertEquals(listOf(insertedUri), store.deleteCalls)
    }

    @Test
    fun `query failure falls back to the unsuffixed name instead of blocking the save`() = runBlocking {
        val store = FakeStore()
        store.listError = RuntimeException("cursor window failure")
        val saved = saver(store).save(payload, "Stempel_20261230_090507")
        assertEquals("Stempel_20261230_090507.jpg", saved.displayName)
        assertFalse(store.publishCalls.isEmpty())
    }
}
