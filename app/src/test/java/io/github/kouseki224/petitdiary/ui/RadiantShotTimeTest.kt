package io.github.kouseki224.petitdiary.ui

import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class RadiantShotTimeTest {
    @Test
    fun parsesExifDateTimeFormats() {
        assertNotNull(RadiantShotTime.parseExifDateTime("2026:12:29 16:30:05"))
        assertNotNull(RadiantShotTime.parseExifDateTime("2026-12-29 16:30:05"))
    }

    @Test
    fun ignoresInvalidOrEmptyExifDateTime() {
        assertNull(RadiantShotTime.parseExifDateTime(null))
        assertNull(RadiantShotTime.parseExifDateTime(""))
        assertNull(RadiantShotTime.parseExifDateTime("0000:00:00 00:00:00"))
        assertNull(RadiantShotTime.parseExifDateTime("not a date"))
    }
}
