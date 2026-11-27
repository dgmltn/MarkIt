package com.dgmltn.markit.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dgmltn.markit.domain.ports.DocumentStore
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext

/** Runs the real photo picker, which a fresh start with nothing to restore opens. */
@RunWith(AndroidJUnit4::class)
class LauncherWhilePickingTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val packageName = instrumentation.targetContext.packageName

    /** A stored edit would be restored instead of opening the picker. */
    @BeforeTest
    fun forgetTheStoredEdit() {
        runBlocking { GlobalContext.get().get<DocumentStore>().clear() }
    }

    @Test
    fun theLauncherIconWhileThePickerIsOpenKeepsTheAppAndItsPicker() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        assertTrue(waitFor { activeWindowPackage().let { it != null && it != packageName } })
        val picker = activeWindowPackage()

        instrumentation.targetContext.startActivity(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setClassName(packageName, MainActivity::class.java.name)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED,
                ),
        )
        SystemClock.sleep(settle.inWholeMilliseconds)

        assertNotEquals(Lifecycle.State.DESTROYED, scenario.state)
        assertTrue(waitFor { activeWindowPackage() == picker }, "on top: ${activeWindowPackage()}")

        instrumentation.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        assertTrue(waitFor { scenario.state == Lifecycle.State.DESTROYED }, "Back left the app")
    }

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
