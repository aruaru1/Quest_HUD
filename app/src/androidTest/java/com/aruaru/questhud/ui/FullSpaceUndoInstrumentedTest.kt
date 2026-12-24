package com.aruaru.questhud.ui

import android.accessibilityservice.AccessibilityServiceInfo
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import com.aruaru.questhud.MainActivity
import com.aruaru.questhud.R
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * XR emulator only. Full Space hides everything outside the HUD panel, and Compose tests cannot see
 * into that panel, so this drives the real app through the accessibility tree.
 */
class FullSpaceUndoInstrumentedTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test(timeout = 90_000) fun completionNoticeAndUndoAreReachableInFullSpace() {
        assumeTrue("Needs an XR device", context.packageManager.hasSystemFeature("android.software.xr.api.spatial"))
        requirePersistenceTestEmulator()
        instrumentation.uiAutomation.apply {
            serviceInfo = serviceInfo.apply { flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS }
            // Granted up front: the system dialog would cover the HUD.
            grantRuntimePermission(context.packageName, "android.permission.HEAD_TRACKING")
        }
        awaitLocalSave(); localMutation { it.deleteAllLocal() }
        localMutation { it.quickAdd(TITLE) { error -> check(error == null) } }
        // ActivityScenario waits for an idle main thread, which the head-following HUD never reaches,
        // and a test process may not start an activity from the background.
        instrumentation.uiAutomation.executeShellCommand(
            "am start -n ${context.packageName}/${MainActivity::class.java.name}",
        ).close()
        click(context.getString(R.string.hud_complete_checkbox, TITLE))
        await(context.getString(R.string.hud_quest_complete))
        screenshot("full-space-undo")
        click(context.getString(R.string.hud_undo))
        // The cached panel tree can miss a row that was added back. Not cleared earlier: a full
        // reread is slow enough to outlast the notice.
        Thread.sleep(1_000)
        instrumentation.uiAutomation.clearCache()
        await(context.getString(R.string.hud_complete_checkbox, TITLE))
        awaitLocalSave()
        assertFalse(localWorkspace().localQuests.value.single().completed)
        localMutation { it.deleteAllLocal() }
    }

    private fun click(label: String) {
        var node: AccessibilityNodeInfo? = await(label)
        while (node != null && !node.isClickable) node = node.parent
        assertTrue("Cannot click $label", requireNotNull(node).performAction(AccessibilityNodeInfo.ACTION_CLICK))
    }

    private fun await(label: String): AccessibilityNodeInfo {
        val deadline = System.currentTimeMillis() + 20_000
        while (System.currentTimeMillis() < deadline) {
            val displays = instrumentation.uiAutomation.windowsOnAllDisplays
            (0 until displays.size()).flatMap { displays.valueAt(it) }
                .firstNotNullOfOrNull { it.root?.find(label) }?.let { return it }
            Thread.sleep(100)
        }
        screenshot("full-space-missing")
        throw AssertionError("Not on screen: $label")
    }

    private fun AccessibilityNodeInfo.find(label: String): AccessibilityNodeInfo? {
        if (packageName == context.packageName && (text?.toString() == label || contentDescription?.toString() == label)) return this
        return (0 until childCount).firstNotNullOfOrNull { getChild(it)?.find(label) }
    }

    private fun screenshot(name: String) {
        Thread.sleep(500)
        val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
        context.openFileOutput("$name.png", 0).use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    private companion object { const val TITLE = "Undo in Full Space" }
}
