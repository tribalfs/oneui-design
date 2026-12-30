package dev.oneuiproject.oneui.ktx

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.widget.EditText
import android.view.inputmethod.InputMethodManager
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.oneuiproject.oneui.layout.ToolbarLayoutTestActivity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ActivityHideSoftInputTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)

    private fun await(message: String, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        var met = false
        while (!met && SystemClock.uptimeMillis() < deadline) {
            main { met = condition() }
            if (!met) SystemClock.sleep(16)
        }
        assertTrue(message, met)
    }

    // Reported IME insets are not visible here, as for a non-resizing window before API 30.
    @Test fun clearsFocusOfActiveEditorWhenInsetsDoNotReportTheKeyboard() {
        instrumentation.setInTouchMode(true)
        val activity = instrumentation.startActivitySync(
            Intent(instrumentation.context, ToolbarLayoutTestActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ) as ToolbarLayoutTestActivity
        try {
            lateinit var editor: EditText
            main {
                editor = EditText(activity)
                activity.toolbarLayout.addView(editor, ToolbarLayout.ToolbarLayoutParams(-1, -2))
                editor.requestFocus()
            }
            val imm = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            await("Editor did not become the active input target") {
                editor.hasWindowFocus() && imm.isActive(editor) && imm.isAcceptingText
            }
            main { ViewCompat.getWindowInsetsController(editor)?.hide(WindowInsetsCompat.Type.ime()) }
            await("Keyboard did not hide") {
                ViewCompat.getRootWindowInsets(editor)?.isVisible(WindowInsetsCompat.Type.ime()) == false
            }
            main {
                assertTrue(editor.isFocused)
                activity.hideSoftInput()
                assertFalse("Requested clearFocus was skipped", editor.isFocused)
            }
        } finally {
            main { activity.finish() }
            instrumentation.waitForIdleSync()
        }
    }
}
