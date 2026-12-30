package dev.oneuiproject.oneui.ktx

import android.content.Intent
import android.graphics.LinearGradient
import android.widget.TextView
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.oneuiproject.oneui.layout.ToolbarLayoutTestActivity
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TextViewAiTextGradientTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)

    private fun withTextView(block: (TextView) -> Unit) {
        val activity = instrumentation.startActivitySync(
            Intent(instrumentation.context, ToolbarLayoutTestActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ) as ToolbarLayoutTestActivity
        try {
            lateinit var textView: TextView
            main {
                textView = TextView(activity).apply { hint = "Hint" }
                activity.toolbarLayout.addView(textView, ToolbarLayout.ToolbarLayoutParams(-2, -2))
            }
            instrumentation.waitForIdleSync()
            block(textView)
        } finally {
            main { activity.finish() }
            instrumentation.waitForIdleSync()
        }
    }

    @Test fun colorsTextAndFollowsTextChanges() = withTextView { textView ->
        main {
            textView.text = "Galaxy AI"
            textView.applyAiTextGradient()
        }
        instrumentation.waitForIdleSync()
        main { assertTrue("No gradient on the text", textView.paint.shader is LinearGradient) }

        // The hint shares the paint, so it keeps its own color.
        main {
            textView.text = ""
            assertNull("Gradient left on the hint", textView.paint.shader)
        }

        // A wider text re-lays out the wrap_content view before the gradient comes back.
        main { textView.text = "Ask Galaxy AI anything" }
        instrumentation.waitForIdleSync()
        main { assertTrue("No gradient on the new text", textView.paint.shader is LinearGradient) }
    }

    @Test fun clearStopsColoringEvenAfterRepeatedApply() = withTextView { textView ->
        main {
            textView.text = "Galaxy AI"
            textView.applyAiTextGradient()
            textView.applyAiTextGradient()
        }
        instrumentation.waitForIdleSync()
        main {
            assertTrue("No gradient on the text", textView.paint.shader is LinearGradient)
            textView.clearAiTextGradient()
            assertNull("Gradient left after clear", textView.paint.shader)
            textView.text = "Ask Galaxy AI anything"
        }
        instrumentation.waitForIdleSync()
        main { assertNull("A listener survived clear", textView.paint.shader) }

        main { textView.applyAiTextGradient() }
        instrumentation.waitForIdleSync()
        main { assertTrue("Gradient not reapplied after clear", textView.paint.shader is LinearGradient) }
    }
}
