package com.stempeldokumen.app.storage

import android.content.ContentResolver
import android.content.ContentValues
import android.net.Uri
import android.provider.MediaStore
import com.stempeldokumen.app.domain.FileNames
import com.stempeldokumen.app.domain.SavedStamp
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.OutputStream

/**
 * Thin seam over the MediaStore calls used by [MediaStoreStampSaver]. Production uses
 * [ContentResolverStampFileStore]; tests inject fakes to simulate insert, write, publish and
 * cleanup failures deterministically.
 */
interface StampFileStore {
    fun listNames(collection: Uri, directoryWithSlash: String): Set<String>
    fun insert(collection: Uri, values: ContentValues): Uri?
    fun openOutput(uri: Uri): OutputStream?
    fun publish(uri: Uri, values: ContentValues)
    fun delete(uri: Uri)
}

/** Real MediaStore implementation backed by a [ContentResolver]. */
class ContentResolverStampFileStore(private val resolver: ContentResolver) : StampFileStore {

    override fun listNames(collection: Uri, directoryWithSlash: String): Set<String> {
        val names = HashSet<String>()
        val projection = arrayOf(MediaStore.MediaColumns.DISPLAY_NAME)
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} = ?"
        try {
            resolver.query(
                collection,
                projection,
                selection,
                arrayOf(directoryWithSlash),
                null,
            )?.use { cursor ->
                val index = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                if (index >= 0) {
                    while (cursor.moveToNext()) {
                        cursor.getString(index)?.let { names.add(it) }
                    }
                }
            }
        } catch (_: Exception) {
            // If the provider refuses the query, MediaStore still cannot overwrite because every
            // insert creates a new row; a missing collision list only risks a suffixed-name retry.
        }
        return names
    }

    override fun insert(collection: Uri, values: ContentValues): Uri? = resolver.insert(collection, values)

    override fun openOutput(uri: Uri): OutputStream? = resolver.openOutputStream(uri)

    override fun publish(uri: Uri, values: ContentValues) {
        resolver.update(uri, values, null, null)
    }

    override fun delete(uri: Uri) {
        resolver.delete(uri, null, null)
    }
}

/**
 * Writes stamp output to `Pictures/StempelDokumen` through MediaStore (F-07, T-303).
 * Uses IS_PENDING 1 -> 0, resolves name collisions with _2, _3, ..., deletes the pending entry
 * when anything fails, and needs no storage permission on API 29+.
 */
class MediaStoreStampSaver(
    private val store: StampFileStore,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : StampSaver {

    constructor(
        contentResolver: ContentResolver,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    ) : this(ContentResolverStampFileStore(contentResolver), ioDispatcher)

    override suspend fun save(jpegBytes: ByteArray, baseName: String): SavedStamp = withContext(ioDispatcher) {
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val relativePath = FileNames.RELATIVE_PATH
        val directoryWithSlash = "$relativePath/"

        val existing = try {
            store.listNames(collection, directoryWithSlash)
        } catch (_: Exception) {
            emptySet()
        }
        val displayName = FileNames.resolveUniqueName(baseName, existing)

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, FileNames.MIME_TYPE)
            put(MediaStore.MediaColumns.RELATIVE_PATH, directoryWithSlash)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val uri: Uri = try {
            store.insert(collection, values)
        } catch (e: Exception) {
            throw IOException("MediaStore insert failed", e)
        } ?: throw IOException("MediaStore insert returned null")

        try {
            val stream = store.openOutput(uri)
                ?: throw IOException("MediaStore openOutputStream returned null")
            stream.use { out ->
                out.write(jpegBytes)
                out.flush()
            }
            val publish = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            store.publish(uri, publish)
            SavedStamp(uri = uri, displayName = displayName, relativePath = relativePath)
        } catch (oom: OutOfMemoryError) {
            deleteQuietly(uri)
            throw oom
        } catch (e: Exception) {
            deleteQuietly(uri)
            if (e is IOException) throw e else throw IOException("Failed to write stamp image", e)
        }
    }

    private fun deleteQuietly(uri: Uri) {
        try {
            store.delete(uri)
        } catch (_: Exception) {
            // Best-effort cleanup of the pending row; the original failure is rethrown by the caller.
        }
    }
}
