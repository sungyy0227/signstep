package com.koreansignswipe.stability

import android.os.Bundle
import android.os.Debug
import android.os.Parcel
import android.util.Log
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.platform.app.InstrumentationRegistry
import com.koreansignswipe.bootstrap.MainActivity
import com.koreansignswipe.bootstrap.MainThreadDisk
import com.koreansignswipe.domain.model.LearningState
import com.koreansignswipe.domain.model.ReadLearningResult
import com.koreansignswipe.domain.port.LearningStore
import com.koreansignswipe.flow.passOnboarding
import com.koreansignswipe.flow.startVisibleCategory
import com.koreansignswipe.flow.waitForDescription
import com.koreansignswipe.flow.waitForHome
import com.koreansignswipe.flow.waitForText
import com.koreansignswipe.flow.waitForTextContaining
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * QLT-06, AUD-12, GST-12 on the real APK: long repetition of photos, cards and Korean audio keeps one
 * player, no growing memory and no duplicate saves; recreating while the photo is zoomed restores the
 * same learning without photo pixels in the saved state. The measured numbers are printed for
 * performance-baseline.md.
 */
@HiltAndroidTest
class RepeatedUsageTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    @Inject lateinit var learning: LearningStore

    @Before fun inject() = hilt.inject()

    private fun saved() = runBlocking { (learning.read() as ReadLearningResult.Loaded).learning }
    private fun state(): LearningState = saved().state
    private fun deckShown() = compose.waitUntil(10_000) { compose.onAllNodes(hasTestTag("deck-front")).fetchSemanticsNodes().isNotEmpty() }
    private fun viewerOpen() = compose.onAllNodes(hasTestTag("photo-viewer")).fetchSemanticsNodes().isNotEmpty()

    /** Java and native heap in use after collection; scene bitmaps live in the native heap. */
    private fun usedBytes(): Long {
        repeat(3) {
            Runtime.getRuntime().gc()
            System.runFinalization()
            Thread.sleep(100)
        }
        val runtime = Runtime.getRuntime()
        return runtime.totalMemory() - runtime.freeMemory() + Debug.getNativeHeapAllocatedSize()
    }

    private fun players() = Thread.getAllStackTraces().keys.count { it.isAlive && it.name.startsWith("ExoPlayer:Playback") }

    /** Read back from logcat (tag SignSwipePerf) into performance-baseline.md. */
    private fun report(name: String, value: Any) = Log.i("SignSwipePerf", "PERF $name=$value")

    @Test fun repeatPhotoVoiceCyclesReleaseResources() {
        compose.passOnboarding()
        compose.startVisibleCategory("Food & cafés")
        compose.waitForText("1 / 10")
        deckShown()

        fun photoCycle() {
            compose.onNodeWithContentDescription("Expand photo").performClick()
            compose.waitUntil(10_000) { viewerOpen() }
            compose.onNodeWithContentDescription("Zoom in").performClick()
            compose.onNodeWithContentDescription("Close photo").performClick()
            compose.waitUntil(10_000) { !viewerOpen() }
        }
        repeat(10) { photoCycle() }
        val photoBase = usedBytes()
        val photoStart = System.nanoTime()
        repeat(100) { photoCycle() }
        val photoMs = (System.nanoTime() - photoStart) / 1_000_000
        val photoGrowth = usedBytes() - photoBase
        report("photo_cycles_100_ms", photoMs)
        report("photo_growth_bytes", photoGrowth)
        assertTrue("100 photo openings grew memory by $photoGrowth bytes", photoGrowth < MAX_GROWTH)
        assertEquals("opening the photo never saves", 1L, saved().revision)

        // 100 judged cards: ten sessions of the Food set (known ones included) by swipe.
        val cardStart = System.nanoTime()
        var cardBase = 0L
        repeat(10) { session ->
            if (session > 0) {
                compose.onNodeWithContentDescription("All signs").performScrollTo().performClick()
                compose.waitForText("Set 1")
                compose.onNodeWithText("Start this set").performScrollTo().performClick()
                compose.waitForText("1 / 10")
            }
            repeat(10) { index ->
                compose.waitForText("${index + 1} / 10")
                deckShown()
                compose.onNodeWithTag("deck-front").performTouchInput {
                    down(center); moveBy(Offset(width * 0.3f, 0f)); moveBy(Offset(width * 0.3f, 0f)); up()
                }
            }
            compose.waitForTextContaining("Session complete")
            if (session == 0) cardBase = usedBytes()
            compose.onNodeWithText("Back to home").performClick() // the summary footer is fixed
            compose.waitForHome()
        }
        val cardMs = (System.nanoTime() - cardStart) / 1_000_000
        val cardGrowth = usedBytes() - cardBase
        report("cards_100_ms", cardMs)
        report("cards_growth_bytes", cardGrowth)
        assertTrue("90 more cards grew memory by $cardGrowth bytes", cardGrowth < MAX_GROWTH)
        // One start and 10 judgements per session, nothing more (no duplicate save in 100 swipes).
        assertEquals(10L * 11, saved().revision)
        assertEquals(100, state().history.size)

        // Play / Stop / Play: the Settings sample, 100 times on the one player.
        compose.onNodeWithText("Settings").performClick()
        compose.waitForText("Korean playback speed")
        fun voiceCycle() {
            compose.onNodeWithContentDescription("Listen to 커피").performScrollTo().performClick()
            compose.waitForDescription("Stop Korean audio")
            compose.onAllNodes(hasContentDescription("Stop Korean audio")).fetchSemanticsNodes().firstOrNull()?.let {
                runCatching { compose.onNodeWithContentDescription("Stop Korean audio").performClick() }
            }
            compose.waitForDescription("Listen to 커피")
        }
        repeat(10) { voiceCycle() }
        val voiceBase = usedBytes()
        val voiceStart = System.nanoTime()
        repeat(100) { voiceCycle() }
        val voiceMs = (System.nanoTime() - voiceStart) / 1_000_000
        val voiceGrowth = usedBytes() - voiceBase
        report("voice_cycles_100_ms", voiceMs)
        report("voice_growth_bytes", voiceGrowth)
        report("playback_threads", players())
        assertEquals("one player for every Listen", 1, players())
        assertTrue("100 Listen/Stop grew memory by $voiceGrowth bytes", voiceGrowth < MAX_GROWTH)
        assertEquals("listening never saves", 10L * 11, saved().revision)
    }

    @Test fun firstEntryAndSwipesKeepDiskOffTheMainThread() { // QLT-07
        assumeTrue("StrictMode records violations from API 28", MainThreadDisk.watching)
        compose.passOnboarding()
        compose.startVisibleCategory("Food & cafés")
        repeat(10) { index ->
            compose.waitForText("${index + 1} / 10")
            deckShown()
            if (index == 0) {
                compose.onNodeWithContentDescription("Expand photo").performClick()
                compose.waitUntil(10_000) { viewerOpen() }
                compose.onNodeWithContentDescription("Close photo").performClick()
                deckShown()
            }
            compose.onNodeWithTag("deck-front").performTouchInput {
                down(center); moveBy(Offset(-width * 0.3f, 0f)); moveBy(Offset(-width * 0.3f, 0f)); up()
            }
            compose.waitForText(if (index == 9) "See my results" else "Got it, next sign")
            compose.onNode(hasContentDescription("Listen to ", substring = true)).performClick() // decoding starts off the main thread
            compose.onNodeWithText(if (index == 9) "See my results" else "Got it, next sign").performClick()
        }
        compose.waitForTextContaining("Session complete")
        compose.onNodeWithText("Back to home").performClick()
        compose.waitForHome()
        compose.onNodeWithText("My words").performClick()
        compose.waitForText("All 10")
        report("main_thread_disk_violations", MainThreadDisk.violations.size)
        assertEquals("main-thread disk access: ${MainThreadDisk.violations.distinct()}", emptyList<String>(), MainThreadDisk.violations.distinct())
    }

    /** The photo drawn behind the card is ready when it comes to the front: no empty card between signs. */
    @Test fun nextPhotoIsShownInTheFirstFrame() {
        compose.passOnboarding()
        compose.startVisibleCategory("Food & cafés")
        compose.waitForText("1 / 10")
        deckShown()
        repeat(3) { index ->
            val ids = state().session!!.cardIds
            compose.waitUntil(10_000) { frontPhotoDrawn(ids[index].value) && compose.onAllNodes(hasTestTag("deck-preview")).fetchSemanticsNodes().size == 2 }
            Thread.sleep(500) // the previews behind have been decoded as well
            compose.mainClock.autoAdvance = false
            compose.onNodeWithContentDescription("I know it").performClick()
            // Frame by frame until the next sign arrives (the save itself runs on its own thread).
            val arrived = System.currentTimeMillis() + 10_000
            while (compose.onAllNodes(hasText("${index + 2} / 10")).fetchSemanticsNodes().isEmpty() && System.currentTimeMillis() < arrived) {
                compose.mainClock.advanceTimeByFrame()
                Thread.sleep(5)
            }
            val drawn = frontPhotoDrawn(ids[index + 1].value)
            compose.mainClock.autoAdvance = true
            assertTrue("sign ${index + 2} shows its own photo in the frame it arrives", drawn)
        }
    }

    /** The front card draws the picture of [photo] itself, not an empty box or the previous sign's picture. */
    private fun frontPhotoDrawn(photo: String) = compose.onAllNodes(
        hasTestTag("scene-image-$photo") and hasAnyAncestor(hasTestTag("deck-front")),
        useUnmergedTree = true,
    ).fetchSemanticsNodes().isNotEmpty()

    @Test fun zoomedPhotoSurvivesRecreationWithoutBitmapState() { // GST-12
        compose.passOnboarding()
        compose.startVisibleCategory("Food & cafés")
        compose.waitForText("1 / 10")
        deckShown()
        compose.onNodeWithContentDescription("I know it").performClick()
        compose.waitForText("2 / 10")
        deckShown()
        compose.onNodeWithContentDescription("Expand photo").performClick()
        compose.waitUntil(10_000) { viewerOpen() }
        compose.onNodeWithContentDescription("Zoom in").performClick()
        val before = saved()

        val savedState = Bundle()
        compose.activityRule.scenario.onActivity { activity ->
            InstrumentationRegistry.getInstrumentation().callActivityOnSaveInstanceState(activity, savedState)
        }
        val parcel = Parcel.obtain()
        val bytes = try {
            parcel.writeBundle(savedState)
            parcel.dataSize()
        } finally {
            parcel.recycle()
        }
        report("saved_state_bytes", bytes)
        assertTrue("the saved state holds no photo pixels ($bytes bytes)", bytes < MAX_SAVED_STATE)

        // A system memory trim, then recreation: the same card, nothing saved twice.
        compose.activityRule.scenario.onActivity { it.onTrimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) }
        compose.activityRule.scenario.recreate()
        compose.waitUntil(10_000) { viewerOpen() } // the photo stays open over the same card
        compose.onNodeWithText("150%").assertExists()
        compose.onNodeWithContentDescription("Close photo").performClick()
        compose.waitForText("2 / 10")
        assertEquals("recreation saves nothing", before, saved())
    }

    private companion object {
        /** One full-size scene is about 6 MB; growth beyond two of them over a run is a leak. */
        const val MAX_GROWTH = 12L * 1024 * 1024
        const val MAX_SAVED_STATE = 64 * 1024
    }
}
