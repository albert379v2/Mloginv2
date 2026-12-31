package com.albert379v2.mlogin

import com.albert379v2.mlogin.ui.components.TimezoneCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class TimezoneCatalogTest {

    // 2026-12-27T21:00:00Z (winter in Northern Hemisphere: NY = -05:00 EST)
    private val winterMs = 1_798_405_200_000L

    // 2026-07-15T12:00:00Z (summer in Northern Hemisphere: NY = -04:00 EDT)
    private val summerMs = 1_784_116_800_000L

    @Test
    fun formatsOffsetsCorrectly() {
        assertEquals("-05:00", TimezoneCatalog.formatOffset(-300))
        assertEquals("+05:30", TimezoneCatalog.formatOffset(330))
        assertEquals("+09:00", TimezoneCatalog.formatOffset(540))
        assertEquals("+00:00", TimezoneCatalog.formatOffset(0))
    }

    @Test
    fun buildOptionsContainsCanonicalZonesSortedByOffset() {
        val options = TimezoneCatalog.buildOptions(winterMs)
        val ids = options.map { it.id }
        assertTrue("America/New_York" in ids)
        assertTrue("UTC" in ids)
        assertTrue("Asia/Tokyo" in ids)
        assertTrue("Asia/Kolkata" in ids)
        assertFalse(ids.any { it.startsWith("Etc/") || it.contains("SystemV") })

        val offsets = options.map { it.offsetMinutes }
        assertEquals(offsets.sorted(), offsets)
    }

    @Test
    fun filterMatchesCityRegionOffsetAndIanaId() {
        val options = TimezoneCatalog.buildOptions(winterMs)
        assertTrue(TimezoneCatalog.filter(options, "New York").any { it.id == "America/New_York" })
        assertTrue(TimezoneCatalog.filter(options, "America/New_York").any { it.id == "America/New_York" })
        assertTrue(TimezoneCatalog.filter(options, "-05:00").any { it.id == "America/New_York" })
        assertTrue(TimezoneCatalog.filter(options, "kolkata").any { it.id == "Asia/Kolkata" })
    }

    @Test
    fun formatSummaryReflectsSeasonAndEmptyOverride() {
        assertEquals("Sistema (sin override)", TimezoneCatalog.formatSummary("", winterMs))
        assertEquals(
            "-05:00 America, New York",
            TimezoneCatalog.formatSummary("America/New_York", winterMs)
        )
        assertEquals(
            "-04:00 America, New York",
            TimezoneCatalog.formatSummary("America/New_York", summerMs)
        )
        // Sanity check against JVM TimeZone calculation for Tokyo
        val expectedTokyoOffset = TimeZone.getTimeZone("Asia/Tokyo").getOffset(winterMs) / 60_000
        assertEquals(
            "${TimezoneCatalog.formatOffset(expectedTokyoOffset)} Asia, Tokyo",
            TimezoneCatalog.formatSummary("Asia/Tokyo", winterMs)
        )
    }
}
