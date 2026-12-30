package com.stempeldokumen.app.imaging

import android.graphics.Bitmap

/**
 * Recycles bitmaps that have been published to the UI, but only after the UI has applied the state
 * that replaced them.
 *
 * Recycling synchronously at the moment new state is emitted is unsafe: the state collector and the
 * recomposer do not necessarily run before the next traversal, so a frame can still draw the previous
 * composition (and read its bitmaps). Calling [Bitmap.recycle] at that point crashes the frame with
 * "Canvas: trying to use a recycled bitmap". Instead, owners [retire] a bitmap when it leaves the
 * published state, and the root composable calls [reclaimAll] from a `SideEffect`, i.e. right after a
 * recomposition has been applied and before the frame is drawn. At that point retired bitmaps are no
 * longer reachable from the composition. [com.stempeldokumen.app.ui.StampViewModel.onCleared] also
 * calls [reclaimAll], because no UI is left to apply state.
 *
 * Bitmaps that were never published (for example a superseded render result) are recycled directly
 * by their owner and never pass through this class.
 */
class BitmapReclaimer {
    private val lock = Any()
    private val pending = ArrayDeque<Bitmap>()

    /** Queues [bitmap] for recycling at the next [reclaimAll]; never recycles by itself. */
    fun retire(bitmap: Bitmap) {
        synchronized(lock) {
            if (!bitmap.isRecycled && pending.none { it === bitmap }) pending.addLast(bitmap)
        }
    }

    /** Recycles every retired bitmap that is not recycled yet. Must be called on the main thread. */
    fun reclaimAll() {
        while (true) {
            val next = synchronized(lock) { pending.removeFirstOrNull() } ?: return
            if (!next.isRecycled) next.recycle()
        }
    }

    /** Number of bitmaps waiting for the next [reclaimAll]. */
    val pendingCount: Int
        get() = synchronized(lock) { pending.size }
}
