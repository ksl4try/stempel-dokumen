package com.stempeldokumen.app.storage

import com.stempeldokumen.app.domain.SavedStamp

/**
 * Persists a finished JPEG. Implementations own MediaStore bookkeeping (IS_PENDING, unique name,
 * cleanup on failure). Storage failures must surface as [java.io.IOException] so the exporter can
 * map them to [com.stempeldokumen.app.imaging.ExportException.Storage].
 */
interface StampSaver {
    suspend fun save(jpegBytes: ByteArray, baseName: String): SavedStamp
}
