package io.github.muzammilawan.clipharbor.feature.screens

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.muzammilawan.clipharbor.core.AudioChoice
import io.github.muzammilawan.clipharbor.core.QualityChoice
import io.github.muzammilawan.clipharbor.core.VideoQuality
import io.github.muzammilawan.clipharbor.download.NotificationAccess
import io.github.muzammilawan.clipharbor.download.TaskPhase
import io.github.muzammilawan.clipharbor.download.TaskRecord
import io.github.muzammilawan.clipharbor.feature.downloads.DownloadsScreen
import io.github.muzammilawan.clipharbor.feature.home.HomePhase
import io.github.muzammilawan.clipharbor.feature.home.HomeScreen
import io.github.muzammilawan.clipharbor.feature.home.HomeState
import io.github.muzammilawan.clipharbor.feature.home.YtdlpTheme
import io.github.muzammilawan.clipharbor.feature.library.LibraryScreen
import io.github.muzammilawan.clipharbor.publish.LibraryItem
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshot harness (slice P0-4). Renders Home, Downloads and Library with fixed fake data, in light, dark and 2x font scale.
 * PNGs go to `app/build/screens`; `./gradlew screenEvidence` copies them to `docs/evidence/screens/` for owner review.
 * These are host renders (Robolectric, SDK 35), not a phone: they show layout and theme, not device behaviour or TalkBack.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h1300dp-xhdpi")
abstract class ScreenshotBase(private val variant: String, private val fontScale: Float = 1f) {
    @get:Rule val compose = createComposeRule()

    private fun shoot(name: String, content: @Composable () -> Unit) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                YtdlpTheme {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
                }
            }
        }
        compose.onRoot().captureRoboImage("build/screens/$name-$variant.png")
    }

    @Test fun homeIdle() {
        shoot("home-idle") { home(HomeState(phase = HomePhase.READY, engineReady = true, status = "Ready when you are.")) }
        compose.onNodeWithText("A link. Your choice. A saved file.").assertIsDisplayed()
    }

    @Test fun homeExtractionFailing() {
        shoot("home-extraction-failing") {
            home(HomeState(phase = HomePhase.READY, engineReady = true, status = "Ready when you are."), degraded = true)
        }
        compose.onNodeWithText("Extraction is failing lately").assertIsDisplayed()
    }

    @Test fun homeChoosing() {
        val state = HomeState(
            phase = HomePhase.CHOOSING,
            engineReady = true,
            url = "https://example.com/video/1",
            title = "Sample clip title",
            qualities = listOf(
                QualityChoice(VideoQuality.P1080, 1920, 1080),
                QualityChoice(VideoQuality.P720, 1280, 720),
                QualityChoice(VideoQuality.P480, 854, 480),
            ),
            selectedQuality = VideoQuality.P1080,
            audioChoices = listOf(AudioChoice("140", "m4a", "mp4a.40.2", 3_400_000L)),
            status = "Choose video + audio or an original audio-only stream. Then confirm Download.",
        )
        shoot("home-choosing") { home(state) }
    }

    @Test fun homeDownloading() {
        val state = HomeState(
            phase = HomePhase.DOWNLOADING,
            engineReady = true,
            url = "https://example.com/video/1",
            title = "Sample clip title",
            progress = 42,
            status = "Downloading video and audio…",
        )
        shoot("home-downloading") { home(state) }
    }

    @Test fun downloadsEmpty() {
        shoot("downloads-empty") { downloads(emptyList()) }
        compose.onNodeWithText("Downloads").assertIsDisplayed()
    }

    @Test fun downloadsMixed() {
        val tasks = listOf(
            TaskRecord("t1", "https://example.com/video/1", "Sample clip title", TaskPhase.DOWNLOADING),
            TaskRecord("t2", "https://example.com/video/2", null, TaskPhase.STAGED),
            TaskRecord("t3", "https://example.com/video/3", "Interrupted clip", TaskPhase.PAUSED, reason = "FGS_TIMEOUT"),
            TaskRecord("t4", "https://example.com/video/4", "Failed clip", TaskPhase.FAILED, reason = "NETWORK"),
            TaskRecord(
                "t5",
                "https://example.com/video/5",
                "Saved clip",
                TaskPhase.DONE,
                savedUri = "content://media/external/video/media/1",
                savedName = "Saved clip.mp4",
                savedMime = "video/mp4",
            ),
        )
        shoot("downloads-mixed") { downloads(tasks) }
    }

    @Test fun libraryItems() {
        val items = listOf(
            LibraryItem("content://media/1", "Sample clip.mp4", "video/mp4", 52_428_800L, 1_766_000_000_000L, "Movies/YTDLP", 215_000L),
            LibraryItem("content://media/2", "Sample song.m4a", "audio/mp4", 3_400_000L, 1_765_900_000_000L, "Music/YTDLP", 187_000L),
        )
        shoot("library-items") { library(items) }
    }

    @Test fun libraryEmpty() {
        shoot("library-empty") { library(emptyList()) }
    }

    @Composable
    private fun home(state: HomeState, degraded: Boolean = false) = HomeScreen(
        extractionDegraded = degraded,
        state = state,
        externalBusy = false,
        notificationAccess = NotificationAccess.ENABLED,
        notificationRequestPending = false,
        onRequestNotifications = {},
        onUrlChange = {},
        onPaste = {},
        onOpenSite = {},
        onResolve = {},
        onSelectQuality = {},
        onSelectAudio = {},
        onDownload = {},
        onCancel = {},
        onRetryEngine = {},
        onPendingLink = {},
        onOpenFile = {},
        onDiagnostics = {},
    )

    @Composable
    private fun downloads(tasks: List<TaskRecord>) = DownloadsScreen(
        tasks = tasks,
        enabled = true,
        progress = 42,
        wifiOnly = true,
        fragments = 4,
        onWifiOnlyChange = {},
        onFragmentsChange = {},
        onCancelQueued = {},
        onClearFinished = {},
        onReview = { _, _ -> },
        onRemove = {},
        onOpen = {},
    )

    @Composable
    private fun library(items: List<LibraryItem>) = LibraryScreen(
        items = items,
        loading = false,
        error = null,
        query = "",
        kind = null,
        onQueryChange = {},
        onKindChange = {},
        onRefresh = {},
        onOpen = {},
        onShare = {},
        onDelete = {},
    )
}

class LightScreenshots : ScreenshotBase("light")

@Config(qualifiers = "+night")
class DarkScreenshots : ScreenshotBase("dark")

class LargeFontScreenshots : ScreenshotBase("font2x", fontScale = 2f)
