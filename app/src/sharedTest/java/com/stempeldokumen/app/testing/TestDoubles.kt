package com.stempeldokumen.app.testing

import android.graphics.Bitmap
import android.net.Uri
import com.stempeldokumen.app.domain.DateTimeProvider
import com.stempeldokumen.app.domain.SavedStamp
import com.stempeldokumen.app.domain.StampData
import com.stempeldokumen.app.imaging.ImageSource
import com.stempeldokumen.app.imaging.StampExport
import com.stempeldokumen.app.imaging.StampRenderer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import java.time.LocalDate
import java.time.LocalDateTime

/** Injectable clock for deterministic date/name tests. */
class FakeDateTimeProvider(
    var date: LocalDate = LocalDate.of(2026, 12, 30),
    var dateTime: LocalDateTime = LocalDateTime.of(2026, 12, 30, 9, 5, 7),
) : DateTimeProvider {
    override fun today(): LocalDate = date
    override fun now(): LocalDateTime = dateTime

    fun set(date: LocalDate, dateTime: LocalDateTime) {
        this.date = date
        this.dateTime = dateTime
    }
}

class FakeImageSource : ImageSource {
    val previewCalls = mutableListOf<Uri>()
    val exportCalls = mutableListOf<Pair<Uri, Int>>()

    var previewBehavior: (Uri) -> Bitmap = { Bitmap.createBitmap(16, 12, Bitmap.Config.ARGB_8888) }
    var exportBehavior: (Uri, Int) -> Bitmap = { _, _ -> Bitmap.createBitmap(32, 24, Bitmap.Config.ARGB_8888) }

    override fun decodeForPreview(uri: Uri): Bitmap {
        previewCalls += uri
        return previewBehavior(uri)
    }

    override fun decodeForExport(uri: Uri, maxDimension: Int): Bitmap {
        exportCalls += uri to maxDimension
        return exportBehavior(uri, maxDimension)
    }
}

data class ExportCall(val uri: Uri, val data: StampData, val baseName: String)

class FakeExporter : StampExport {
    val calls = mutableListOf<ExportCall>()
    var gate: CompletableDeferred<Unit>? = null
    var behavior: suspend (ExportCall) -> SavedStamp = { call ->
        SavedStamp(
            uri = Uri.parse("content://media/external/images/media/42"),
            displayName = call.baseName + ".jpg",
            relativePath = "Pictures/StempelDokumen",
        )
    }

    override suspend fun export(uri: Uri, data: StampData, baseName: String): SavedStamp {
        val call = ExportCall(uri, data, baseName)
        calls += call
        gate?.await()
        return behavior(call)
    }
}

/**
 * Fake stamp renderer that records every [StampData] and mutates/returns the source bitmap in
 * place, matching the real [com.stempeldokumen.app.imaging.WatermarkRenderer] contract.
 */
class RecordingRenderer : StampRenderer {
    val calls = mutableListOf<StampData>()
    val produced = mutableListOf<Bitmap>()
    var failWith: Throwable? = null

    override fun render(source: Bitmap, data: StampData): Bitmap {
        failWith?.let { throw it }
        calls += data
        produced += source
        return source
    }
}

/** Swaps Dispatchers.Main for a test dispatcher so viewModelScope works under JUnit. */
class MainDispatcherRule(
    val testDispatcher: TestDispatcher = StandardTestDispatcher(),
) : TestWatcher() {
    override fun starting(description: Description) {
        Dispatchers.setMain(testDispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}
