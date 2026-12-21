package io.github.muzammilawan.clipharbor.core

import org.junit.Assert.assertEquals
import org.junit.Test

class ExtractionHealthTest {
    private val now = 10_000_000_000L
    private val minute = 60_000L

    private fun ok(minutesAgo: Long) = ExtractionOutcome(now - minutesAgo * minute, true)
    private fun fail(minutesAgo: Long, code: ErrorCode = ErrorCode.ENGINE_OUTDATED): ExtractionOutcome {
        val at = now - minutesAgo * minute
        return ExtractionOutcome(at, false, code)
    }

    private fun status(vararg outcomes: ExtractionOutcome) = ExtractionHealth.evaluate(outcomes.toList(), now)

    @Test
    fun tooFewSamplesNeverRaisesTheBanner() {
        assertEquals(HealthStatus.OK, status())
        assertEquals(HealthStatus.OK, status(fail(1), fail(2), fail(3), fail(4)))
    }

    @Test
    fun repeatedEngineSideFailuresRaiseIt() {
        val failures = listOf(ErrorCode.ENGINE_OUTDATED, ErrorCode.JS_RUNTIME_MISSING, ErrorCode.FORMATS_WITHHELD)
        val rows = (1L..5L).map { fail(it, failures[(it % 3).toInt()]) }
        assertEquals(HealthStatus.DEGRADED, ExtractionHealth.evaluate(rows, now))
    }

    @Test
    fun aRecentSuccessClearsItAtOnce() {
        assertEquals(HealthStatus.OK, status(ok(1), fail(2), fail(3), fail(4), fail(5), fail(6)))
    }

    @Test
    fun aMostlyHealthyHistoryStaysOk() {
        assertEquals(HealthStatus.OK, status(fail(1), ok(2), ok(3), ok(4), ok(5), ok(6), ok(7)))
    }

    @Test
    fun thresholdIsSeventyPercentOfTheLastTen() {
        val seven = (1L..7L).map { fail(it) } + (8L..10L).map { ok(it) }
        assertEquals(HealthStatus.DEGRADED, ExtractionHealth.evaluate(seven, now))
        val six = (1L..6L).map { fail(it) } + (7L..10L).map { ok(it) }
        assertEquals(HealthStatus.OK, ExtractionHealth.evaluate(six, now))
    }

    @Test
    fun userSideFailuresAreNotEvidenceAgainstTheEngine() {
        val noise = listOf(
            ErrorCode.NETWORK_OFFLINE,
            ErrorCode.UNAVAILABLE,
            ErrorCode.GEO_BLOCKED,
            ErrorCode.NO_SPACE,
            ErrorCode.AGE_OR_BOT_GATE,
            ErrorCode.RESOLVE_TIMEOUT,
            ErrorCode.CANCELED,
        )
        assertEquals(HealthStatus.OK, ExtractionHealth.evaluate(noise.mapIndexed { i, c -> fail(i + 1L, c) }, now))
        // Noise between real failures does not hide them: five engine failures still count.
        val mixed = (1L..5L).flatMap { listOf(fail(it * 2), fail(it * 2 + 1, ErrorCode.NETWORK_OFFLINE)) }
        assertEquals(HealthStatus.DEGRADED, ExtractionHealth.evaluate(mixed, now))
    }

    @Test
    fun outcomesOlderThanAWeekAreIgnored() {
        val week = 7L * 24 * 60
        val old = (1L..6L).map { fail(week + it) }
        assertEquals(HealthStatus.OK, ExtractionHealth.evaluate(old, now))
    }

    @Test
    fun futureTimestampsFromAClockJumpAreIgnored() {
        assertEquals(HealthStatus.OK, ExtractionHealth.evaluate((1L..6L).map { fail(-it) }, now))
    }
}
