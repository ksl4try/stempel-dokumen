package com.stempeldokumen.app.imaging

import android.graphics.Bitmap
import android.net.Uri
import com.stempeldokumen.app.domain.DateTimeProvider
import com.stempeldokumen.app.domain.IndonesianDate
import com.stempeldokumen.app.domain.StampData
import com.stempeldokumen.app.domain.StampFields
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface PreviewRenderState {
    data object Idle : PreviewRenderState

    /** A render is queued/running. [previous] is the last delivered preview, kept visible until replaced. */
    data class Rendering(val previous: Bitmap? = null, val previousData: StampData? = null) : PreviewRenderState

    data class Ready(val bitmap: Bitmap, val data: StampData) : PreviewRenderState
    data object Error : PreviewRenderState
}

/**
 * Debounced preview rendering (F-05, T-304):
 *  - 150 ms debounce; rapid updates cancel/coalesce earlier work
 *  - decode (<=1600 px) + stamp render run on [workDispatcher]
 *  - the previous delivered preview stays visible while a new one renders
 *  - published bitmaps are retired through [bitmapReclaimer] when they are replaced or cleared;
 *    they are recycled once the UI has applied the state that no longer shows them (never before,
 *    because a frame may still draw the previous composition)
 *  - the date is read from [dateTimeProvider] at render time so the newest date is always used
 */
class PreviewRenderController(
    private val scope: CoroutineScope,
    private val decodePreview: (Uri) -> Bitmap,
    private val stampRenderer: StampRenderer,
    private val dateTimeProvider: DateTimeProvider,
    private val onStateChange: (PreviewRenderState) -> Unit,
    private val bitmapReclaimer: BitmapReclaimer,
    private val workDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val debounceMs: Long = DEFAULT_DEBOUNCE_MS,
) {
    private var renderJob: Job? = null
    private var delivered: Bitmap? = null
    private var deliveredData: StampData? = null
    private var token: Long = 0L

    fun submit(uri: Uri, fields: StampFields) {
        renderJob?.cancel()
        val myToken = ++token
        onStateChange(PreviewRenderState.Rendering(previous = delivered, previousData = deliveredData))
        renderJob = scope.launch {
            try {
                delay(debounceMs)
                val data = StampData(fields, IndonesianDate.format(dateTimeProvider.today()))
                val stamped = renderBlocking(uri, data)
                if (myToken != token) {
                    stamped.recycle()
                    return@launch
                }
                val previous = delivered
                delivered = stamped
                deliveredData = data
                onStateChange(PreviewRenderState.Ready(stamped, data))
                previous?.let { bitmapReclaimer.retire(it) }
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                // OutOfMemoryError and decode failures both surface as a retryable preview error.
                if (myToken == token) {
                    releaseDelivered()
                    onStateChange(PreviewRenderState.Error)
                }
            }
        }
    }

    private suspend fun renderBlocking(uri: Uri, data: StampData): Bitmap {
        var decoded: Bitmap? = null
        try {
            return withContext(workDispatcher) {
                val source = decodePreview(uri)
                decoded = source
                stampRenderer.render(source, data)
            }
        } catch (t: Throwable) {
            decoded?.let { if (!it.isRecycled) it.recycle() }
            throw t
        }
    }

    /** Cancel in-flight work and retire the delivered preview; emits [PreviewRenderState.Idle]. */
    fun clear() {
        token++
        renderJob?.cancel()
        renderJob = null
        releaseDelivered()
        onStateChange(PreviewRenderState.Idle)
    }

    /**
     * Cancel in-flight work and retire resources without emitting any state (ViewModel.onCleared).
     * The caller must reclaim retired bitmaps because no further recomposition will flush them.
     */
    fun release() {
        token++
        renderJob?.cancel()
        renderJob = null
        releaseDelivered()
    }

    private fun releaseDelivered() {
        delivered?.let { bitmapReclaimer.retire(it) }
        delivered = null
        deliveredData = null
    }

    companion object {
        const val DEFAULT_DEBOUNCE_MS = 150L
    }
}
