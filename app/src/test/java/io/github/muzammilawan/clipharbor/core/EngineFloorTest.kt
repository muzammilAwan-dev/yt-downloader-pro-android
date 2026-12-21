package io.github.muzammilawan.clipharbor.core

import io.github.muzammilawan.clipharbor.engine.BundledEngineStartup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineFloorTest {
    private fun status(version: String?, floor: String = "2026.08.19") = EngineFloor.status(version, floor)

    @Test
    fun floorItselfAndNewerPass() {
        assertEquals(EngineFloor.Status.OK, status("2026.08.19"))
        assertEquals(EngineFloor.Status.OK, status("2026.10.26"))
        assertEquals(EngineFloor.Status.OK, status("2027.01.02"))
    }

    @Test
    fun olderDaysMonthsAndYearsAreBelow() {
        assertEquals(EngineFloor.Status.BELOW_FLOOR, status("2026.08.18"))
        assertEquals(EngineFloor.Status.BELOW_FLOOR, status("2025.11.12"))
        assertEquals(EngineFloor.Status.BELOW_FLOOR, status("2025.12.31", floor = "2026.01.01"))
    }

    @Test
    fun buildSuffixOnlyBreaksTiesOnTheSameDay() {
        assertEquals(EngineFloor.Status.OK, status("2026.08.19.123456"))
        assertEquals(EngineFloor.Status.BELOW_FLOOR, status("2026.08.19", floor = "2026.08.19.5"))
        assertEquals(EngineFloor.Status.OK, status("2026.08.20", floor = "2026.08.19.999999"))
    }

    @Test
    fun channelPrefixIsAccepted() {
        assertEquals(EngineFloor.Status.OK, status("stable@2026.10.26"))
        assertEquals(EngineFloor.Status.BELOW_FLOOR, status("nightly@2025.01.01.000001"))
    }

    @Test
    fun missingOrUnparseableVersionIsUnknownNotOutdated() {
        assertEquals(EngineFloor.Status.UNKNOWN, status(null))
        assertEquals(EngineFloor.Status.UNKNOWN, status(""))
        assertEquals(EngineFloor.Status.UNKNOWN, status("unknown"))
        assertEquals(EngineFloor.Status.UNKNOWN, status("26.10.26"))
        assertNull(EngineFloor.parse("2026.10"))
    }

    @Test
    fun bundledEngineClearsTheFloor() {
        assertEquals(EngineFloor.Status.OK, EngineFloor.status(BundledEngineStartup.VERSION))
    }

    @Test
    fun headerLineAndDiagnosticsTextShowTheFloor() {
        assertTrue(EngineInfo(ytdlpVersion = "2026.10.26").headerLine().endsWith(" floor=ok"))
        val old = EngineInfo(ytdlpVersion = "2025.11.12")
        assertEquals("BELOW_MIN(${EngineFloor.MIN_YTDLP})", old.floorText())
        assertTrue(old.headerLine().contains("ytdlp=2025.11.12") && old.headerLine().contains("floor=BELOW_MIN("))
        assertTrue(EngineInfo().headerLine().endsWith(" floor=unknown"))
    }
}
