package io.github.muzammilawan.clipharbor.core

import io.github.muzammilawan.clipharbor.engine.BundledEngineStartup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

/** Slice P2-1: real yt-dlp output must map to the contract code in `fixtures/yt-dlp-output.txt`. */
class YtdlpOutputFixturesTest {
    private class Fixture(
        val name: String,
        val provenance: String,
        val stage: Stage,
        val expect: ErrorCode,
        val anchors: List<String>,
        val text: String,
    )

    private val fixtures: List<Fixture> by lazy { parse(resource("fixtures/yt-dlp-output.txt")) }

    private fun resource(path: String): String {
        val stream = checkNotNull(javaClass.classLoader?.getResourceAsStream(path)) { "missing test resource $path" }
        return stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    private fun parse(raw: String): List<Fixture> = raw.split(Regex("(?m)^### ")).drop(1).map { block ->
        val lines = block.lines()
        val header = lines.takeWhile { it != "text:" }
        fun field(key: String) = header.firstOrNull { it.startsWith("$key: ") }?.removePrefix("$key: ")
        Fixture(
            name = lines.first().trim(),
            provenance = checkNotNull(field("provenance")),
            stage = Stage.valueOf(checkNotNull(field("stage"))),
            expect = ErrorCode.valueOf(checkNotNull(field("expect"))),
            anchors = header.filter { it.startsWith("anchor: ") }.map { it.removePrefix("anchor: ") },
            text = lines.dropWhile { it != "text:" }.drop(1).joinToString("\n").trim(),
        )
    }

    @Test
    fun everyFixtureMapsToItsContractCode() {
        assertTrue("fixtures should not be empty", fixtures.size >= 15)
        val wrong = fixtures.mapNotNull { f ->
            val got = ErrorMapper.fromExit(f.stage, 1, f.text).code
            if (got == f.expect) null else "${f.name}: expected ${f.expect}, got $got"
        }
        assertEquals("fixtures mapped to the wrong code: $wrong", emptyList<String>(), wrong)
    }

    @Test
    fun sourceFixturesQuoteTheBundledYtdlp() {
        val sources = ZipFile(File("src/main/assets/" + BundledEngineStartup.ASSET)).use { zip ->
            zip.entries().asSequence()
                .filter { it.name.endsWith(".py") }
                .joinToString("\n") { zip.getInputStream(it).bufferedReader(Charsets.UTF_8).readText() }
        }
        val missing = fixtures.filter { it.provenance == "source" }.flatMap { f ->
            f.anchors.filterNot { sources.contains(it) }.map { "${f.name}: $it" }
        }
        assertEquals("anchor phrases not found in the bundled yt-dlp: $missing", emptyList<String>(), missing)
        assertTrue(fixtures.any { it.provenance == "source" && it.anchors.isNotEmpty() })
    }

    @Test
    fun everyFixtureHasAKnownProvenanceAndAnchorsOnlyWhereSourceBacked() {
        for (f in fixtures) {
            assertTrue("${f.name}: provenance ${f.provenance}", f.provenance in setOf("source", "composite", "web"))
            if (f.provenance != "source") assertTrue("${f.name}: anchors need provenance=source", f.anchors.isEmpty())
        }
    }
}
