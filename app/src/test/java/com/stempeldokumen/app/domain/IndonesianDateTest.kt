package com.stempeldokumen.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class IndonesianDateTest {

    @Test
    fun `all twelve indonesian month names`() {
        val expected = listOf(
            "Januari", "Februari", "Maret", "April", "Mei", "Juni",
            "Juli", "Agustus", "September", "Oktober", "November", "Desember",
        )
        for ((index, monthName) in expected.withIndex()) {
            val month = index + 1
            val date = LocalDate.of(2026, month, 15)
            assertEquals("15 $monthName 2026", IndonesianDate.format(date))
        }
    }

    @Test
    fun `no leading zero and year is four digits`() {
        assertEquals("1 Januari 2026", IndonesianDate.format(LocalDate.of(2026, 1, 1)))
        assertEquals("9 Maret 2026", IndonesianDate.format(LocalDate.of(2026, 3, 9)))
        assertEquals("30 Desember 2026", IndonesianDate.format(LocalDate.of(2026, 12, 30)))
        assertEquals("31 Desember 2026", IndonesianDate.format(LocalDate.of(2026, 12, 31)))
    }

    @Test
    fun `leap day is formatted correctly`() {
        assertEquals("29 Februari 2024", IndonesianDate.format(LocalDate.of(2024, 2, 29)))
        assertEquals("28 Februari 2025", IndonesianDate.format(LocalDate.of(2025, 2, 28)))
    }

    @Test
    fun `midnight rollover changes the formatted date`() {
        val jakarta = ZoneId.of("Asia/Jakarta")
        // 16:59:59Z is 23:59:59 in Jakarta (UTC+7); one second later the local date rolls over.
        val beforeMidnight = Instant.parse("2026-12-31T16:59:59Z")
        val newYear = Instant.parse("2026-12-31T17:00:00Z")

        val beforeJakarta = SystemDateTimeProvider(Clock.fixed(beforeMidnight, jakarta))
        val afterJakarta = SystemDateTimeProvider(Clock.fixed(newYear, jakarta))
        assertEquals("31 Desember 2026", IndonesianDate.format(beforeJakarta.today()))
        assertEquals("1 Januari 2027", IndonesianDate.format(afterJakarta.today()))
        // now() keeps local wall-clock time for file names.
        assertEquals(23, beforeJakarta.now().hour)
        assertEquals(59, beforeJakarta.now().minute)
        assertEquals(0, afterJakarta.now().hour)
        assertEquals(0, afterJakarta.now().minute)
        // Sanity: the same instant is still 2026 in UTC (zone comes from the clock).
        val utcBefore = SystemDateTimeProvider(Clock.fixed(beforeMidnight, ZoneOffset.UTC))
        assertEquals("31 Desember 2026", IndonesianDate.format(utcBefore.today()))
    }

    @Test
    fun `year rollover across new year midnight`() {
        val zone = ZoneId.of("Asia/Jakarta")
        val dec31 = SystemDateTimeProvider(Clock.fixed(Instant.parse("2026-12-31T16:59:00Z"), zone))
        val jan01 = SystemDateTimeProvider(Clock.fixed(Instant.parse("2026-12-31T17:00:00Z"), zone))
        assertEquals("31 Desember 2026", IndonesianDate.format(dec31.today()))
        assertEquals("1 Januari 2027", IndonesianDate.format(jan01.today()))
    }
}
