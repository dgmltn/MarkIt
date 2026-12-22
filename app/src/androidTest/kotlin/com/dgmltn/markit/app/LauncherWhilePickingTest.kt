package com.dgmltn.markit.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dgmltn.markit.app.start.embeddedPickerAvailable
import com.dgmltn.markit.domain.ports.DocumentStore
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeFalse
import org.junit.Assume.assumeTrue
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext

/**
 * Runs the real photos, which a fresh start with nothing to restore shows: inside MarkIt where the
 * system can embed them, and in its full-screen picker elsewhere.
 */
@RunWith(AndroidJUnit4::class)
class LauncherWhilePickingTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val packageName = instrumentation.targetContext.packageName

    /** A stored edit would be restored instead of showing the photos. */
    @BeforeTest
    fun forgetTheStoredEdit() {
        runBlocking { GlobalContext.get().get<DocumentStore>().clear() }
    }

    @Test
    fun theLauncherIconWhileThePickerIsOpenKeepsTheAppAndItsPicker() {
        assumeFalse(embeddedPickerAvailable())
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        assertTrue(waitFor { activeWindowPackage().let { it != null && it != packageName } })
        val picker = activeWindowPackage()

        tapLauncherIcon()

        assertNotEquals(Lifecycle.State.DESTROYED, scenario.state)
        assertTrue(waitFor { activeWindowPackage() == picker }, "on top: ${activeWindowPackage()}")

        instrumentation.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        assertTrue(waitFor { scenario.state == Lifecycle.State.DESTROYED }, "Back left the app")
    }

    @Test
    fun theLauncherIconOverTheEmbeddedPhotosKeepsThem() {
        assumeTrue(embeddedPickerAvailable())
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        assertTrue(waitFor { showsEmbeddedPhotos() }, "The photos show")

        tapLauncherIcon()

        assertNotEquals(Lifecycle.State.DESTROYED, scenario.state)
        assertTrue(waitFor { showsEmbeddedPhotos() }, "The photos still show")
        scenario.close()
    }

    private fun tapLauncherIcon() {
        instrumentation.targetContext.startActivity(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setClassName(packageName, MainActivity::class.java.name)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED,
                ),
        )
        SystemClock.sleep(settle.inWholeMilliseconds)
    }

    /** MarkIt's own window is on top and holds something drawn by another package. */
    private fun showsEmbeddedPhotos(): Boolean {
        val root = instrumentation.uiAutomation.rootInActiveWindow ?: return false
        return root.packageName == packageName && root.holdsForeignNode()
    }

    private fun AccessibilityNodeInfo.holdsForeignNode(): Boolean =
        packageName != this@LauncherWhilePickingTest.packageName ||
            (0 until childCount).any { getChild(it)?.holdsForeignNode() == true }

    private fun activeWindowPackage(): String? =
        instrumentation.uiAutomation.rootInActiveWindow?.packageName?.toString()

    private fun waitFor(condition: () -> Boolean): Boolean {
        val deadline = SystemClock.uptimeMillis() + timeout.inWholeMilliseconds
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition()) return true
            SystemClock.sleep(poll.inWholeMilliseconds)
        }
        return condition()
    }

    private companion object {
        val timeout = 10.seconds
        val settle = 2.seconds
        val poll = 100.milliseconds
    }
}
