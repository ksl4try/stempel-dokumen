package com.stempeldokumen.app.domain

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** MediaStore naming contract (FITUR §5.2). */
object FileNames {
    const val RELATIVE_PATH = "Pictures/StempelDokumen"
    const val MIME_TYPE = "image/jpeg"
    const val EXTENSION = ".jpg"
    const val JPEG_QUALITY = 92

    private val BASE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.ROOT)

    /** `Stempel_yyyyMMdd_HHmmss` (no extension). */
    fun baseName(dateTime: LocalDateTime): String = "Stempel_" + dateTime.format(BASE_FORMAT)

    /** Attempt 1 -> `base.jpg`, attempt 2 -> `base_2.jpg`, ... */
    fun withExtension(baseName: String, attempt: Int): String =
        if (attempt <= 1) "$baseName$EXTENSION" else "${baseName}_$attempt$EXTENSION"

    /** First non-colliding name; never overwrites an existing display name (case-insensitive). */
    fun resolveUniqueName(baseName: String, existingNames: Collection<String>): String {
        val taken = existingNames.mapTo(HashSet()) { it.lowercase(Locale.ROOT) }
        var attempt = 1
        while (true) {
            val candidate = withExtension(baseName, attempt)
            if (candidate.lowercase(Locale.ROOT) !in taken) return candidate
            attempt++
        }
    }
}
