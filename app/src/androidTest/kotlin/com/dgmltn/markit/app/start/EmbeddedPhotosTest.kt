package com.dgmltn.markit.app.start

import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dgmltn.markit.app.theme.MarkItTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EmbeddedPhotosTest {
    @get:Rule val rule = createComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val packageName = instrumentation.targetContext.packageName

    @SuppressLint("NewApi")
    @Test
    fun theEmbeddedPickerOpensASession() {
        assumeTrue(embeddedPickerAvailable())
        var failures = 0
        rule.setContent {
            MarkItTheme {
                EmbeddedPhotos(
                    onPick = {},
                    onFail = { failures++ },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        rule.waitUntil(timeout.inWholeMilliseconds) {
            instrumentation.uiAutomation.rootInActiveWindow?.hasForeignNode() == true
        }

        assertEquals(0, failures)
    }

    @Test
    fun itAsksForNoPermission() {
        assumeTrue(embeddedPickerAvailable())

        val requested =
            instrumentation.targetContext.packageManager
                .getPackageInfo(packageName, PackageManager.GET_PERMISSIONS)
                .requestedPermissions
                .orEmpty()

        assertEquals(emptyList(), requested.filter { it in photoPermissions })
    }

    private fun AccessibilityNodeInfo.hasForeignNode(): Boolean =
        packageName?.toString() != this@EmbeddedPhotosTest.packageName ||
            (0 until childCount).any { getChild(it)?.hasForeignNode() == true }

    private companion object {
        val timeout = 10.seconds
        val photoPermissions =
            setOf(
                "android.permission.READ_MEDIA_IMAGES",
                "android.permission.READ_EXTERNAL_STORAGE",
            )
    }
}
