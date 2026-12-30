package com.stempeldokumen.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class FileNamesTest {

    @Test
    fun `base name uses local timestamp pattern`() {
        assertEquals("Stempel_20261230_090507", FileNames.baseName(LocalDateTime.of(2026, 12, 30, 9, 5, 7)))
        assertEquals("Stempel_20260101_000000", FileNames.baseName(LocalDateTime.of(2026, 1, 1, 0, 0, 0)))
        assertEquals("Stempel_20271231_235959", FileNames.baseName(LocalDateTime.of(2027, 12, 31, 23, 59, 59)))
    }

    @Test
    fun `extension attempts add suffix before jpg`() {
        assertEquals("Stempel_20261230_090507.jpg", FileNames.withExtension("Stempel_20261230_090507", 1))
        assertEquals("Stempel_20261230_090507_2.jpg", FileNames.withExtension("Stempel_20261230_090507", 2))
        assertEquals("Stempel_20261230_090507_10.jpg", FileNames.withExtension("Stempel_20261230_090507", 10))
        assertEquals("jpg", FileNames.EXTENSION.removePrefix("."))
    }

    @Test
    fun `unique name resolves collisions with incrementing suffix`() {
        val base = "Stempel_20261230_090507"
        assertEquals("$base.jpg", FileNames.resolveUniqueName(base, emptyList()))
        assertEquals("${base}_2.jpg", FileNames.resolveUniqueName(base, listOf("$base.jpg")))
        assertEquals("$base.jpg", FileNames.resolveUniqueName(base, listOf("other.jpg", "${base}_2.jpg")))
        assertEquals(
            "${base}_3.jpg",
            FileNames.resolveUniqueName(base, listOf("$base.jpg", "${base}_2.jpg")),
        )
    }

    @Test
    fun `collision detection is case insensitive and never returns a taken name`() {
        val base = "Stempel_20261230_090507"
        val existing = listOf("$base.JPG", "${base}_2.JPG", "stempel_20261230_090507_3.jpg")
        val resolved = FileNames.resolveUniqueName(base, existing)
        assertEquals("${base}_4.jpg", resolved)
        assertFalse(existing.any { it.equals(resolved, ignoreCase = true) })
        assertTrue(resolved.endsWith(".jpg"))
    }

    @Test
    fun `constants match the storage contract`() {
        assertEquals("Pictures/StempelDokumen", FileNames.RELATIVE_PATH)
        assertEquals("image/jpeg", FileNames.MIME_TYPE)
        assertEquals(92, FileNames.JPEG_QUALITY)
    }
}
