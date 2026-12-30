package com.stempeldokumen.app.domain

import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime

/** Indonesian date formatter that never depends on the device locale (F-04). */
object IndonesianDate {
    private val MONTH_NAMES = listOf(
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember",
    )

    /** Format as `d MMMM yyyy`, e.g. `30 Desember 2026`. */
    fun format(date: LocalDate): String = "${date.dayOfMonth} ${MONTH_NAMES[date.monthValue - 1]} ${date.year}"
}

/** Injectable device clock so dates and file names can be tested deterministically. */
interface DateTimeProvider {
    fun today(): LocalDate
    fun now(): LocalDateTime
}

class SystemDateTimeProvider(private val clock: Clock = Clock.systemDefaultZone()) : DateTimeProvider {
    override fun today(): LocalDate = LocalDate.now(clock)
    override fun now(): LocalDateTime = LocalDateTime.now(clock)
}
