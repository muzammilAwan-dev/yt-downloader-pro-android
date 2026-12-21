package io.github.muzammilawan.clipharbor.core

/** One finished "find formats" attempt (slice P2-4). Holds no link, title or account data. */
data class ExtractionOutcome(val atMs: Long, val ok: Boolean, val code: ErrorCode? = null)

enum class HealthStatus { OK, DEGRADED }

/**
 * Local, offline signal that extraction keeps failing for reasons an app update may fix.
 * Only successes and engine-side failures count; offline, unavailable, geo and similar failures are not evidence about the engine.
 */
object ExtractionHealth {
    const val WINDOW = 10
    const val MIN_SAMPLES = 5
    const val FAILURE_PERCENT = 70
    private const val PERCENT = 100
    const val MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000

    val ENGINE_SIDE: Set<ErrorCode> = setOf(ErrorCode.ENGINE_OUTDATED, ErrorCode.JS_RUNTIME_MISSING, ErrorCode.FORMATS_WITHHELD)

    fun evaluate(outcomes: List<ExtractionOutcome>, nowMs: Long): HealthStatus {
        val counted = outcomes
            .filter { nowMs - it.atMs in 0..MAX_AGE_MS }
            .filter { it.ok || it.code in ENGINE_SIDE }
            .sortedByDescending { it.atMs }
            .take(WINDOW)
        if (counted.size < MIN_SAMPLES || counted.first().ok) return HealthStatus.OK
        val failures = counted.count { !it.ok }
        return if (failures * PERCENT >= FAILURE_PERCENT * counted.size) HealthStatus.DEGRADED else HealthStatus.OK
    }
}
