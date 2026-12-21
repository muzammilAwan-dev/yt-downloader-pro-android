package io.github.muzammilawan.clipharbor.core

/**
 * Minimum acceptable yt-dlp version (slice P2-2). Below it, Diagnostics and the log header say so.
 * Dates are yt-dlp release versions: `YYYY.MM.DD`, optionally with a `.N` build suffix.
 */
object EngineFloor {
    /** Newest yt-dlp security-fix release known on 2026-12-19 (docs/PLAN-v2.md section 6). Raise it when a newer fix ships. */
    const val MIN_YTDLP = "2026.08.19"

    enum class Status { OK, BELOW_FLOOR, UNKNOWN }

    fun status(ytdlpVersion: String?, floor: String = MIN_YTDLP): Status {
        val have = parse(ytdlpVersion) ?: return Status.UNKNOWN
        val min = checkNotNull(parse(floor)) { "bad floor $floor" }
        return if (compare(have, min) >= 0) Status.OK else Status.BELOW_FLOOR
    }

    /** `2026.10.26`, `stable@2026.10.26`, `2026.10.26.123456` -> (2026, 10, 26, build). Anything else -> null. */
    internal fun parse(raw: String?): List<Int>? {
        val match = VERSION.find(raw?.trim().orEmpty()) ?: return null
        val (year, month, day, build) = match.destructured
        return listOf(year.toInt(), month.toInt(), day.toInt(), build.ifEmpty { "0" }.toInt())
    }

    private fun compare(a: List<Int>, b: List<Int>): Int {
        for (i in a.indices) if (a[i] != b[i]) return a[i].compareTo(b[i])
        return 0
    }

    private val VERSION = Regex("""(?:^|@)(\d{4})\.(\d{2})\.(\d{2})(?:\.(\d+))?$""")
}
