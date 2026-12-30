package dev.oneuiproject.oneui.dialog

import android.content.Intent
import android.text.Editable
import android.text.TextWatcher
import android.widget.TextView
import androidx.test.platform.app.InstrumentationRegistry
import dev.oneuiproject.oneui.qr.app.internal.QrImageLoaderTestActivity
import org.junit.Assert.*
import org.junit.Test

class ProgressDialogTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)
    private fun await(condition: () -> Boolean) {
        val end = android.os.SystemClock.uptimeMillis() + 5000
        var ready = false
        while (!ready && android.os.SystemClock.uptimeMillis() < end) {
            main { ready = condition() }
            if (!ready) Thread.sleep(10)
        }
        assertTrue(ready)
    }

    @Test fun burstUpdatesRenderLatestValueOnceAndDismissCancelsPendingWork() {
        val activity = instrumentation.startActivitySync(Intent(instrumentation.context,
            QrImageLoaderTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as QrImageLoaderTestActivity
        lateinit var dialog: ProgressDialog
        lateinit var number: TextView
        var updates = 0
        try {
            main {
                dialog = ProgressDialog(activity).apply {
                    setProgressStyle(ProgressDialog.ProgressStyle.HORIZONTAL)
                    max = 100
                    show()
                }
                number = ProgressDialog::class.java.getDeclaredField("progressNumberView")
                    .apply { isAccessible = true }.get(dialog) as TextView
            }
            await { number.text.toString() == "0/100" }
            main {
                number.addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { updates++ }
                    override fun afterTextChanged(s: Editable?) {}
                })
                for (value in 1..90) dialog.progress = value
                assertEquals(0, updates)
            }
            await { number.text.toString() == "90/100" }
            main {
                assertEquals(1, updates)
                repeat(20) { dialog.progress = 90 }
            }
            instrumentation.waitForIdleSync()
            main {
                assertEquals(1, updates)
                dialog.progress = 95
                dialog.dismiss()
                assertFalse(ProgressDialog::class.java.getDeclaredField("progressTextUpdatePending")
                    .apply { isAccessible = true }.getBoolean(dialog))
                dialog.progress = 99
                dialog.show()
            }
            await { number.text.toString() == "99/100" }
        } finally { main { dialog.dismiss(); activity.finish() } }
    }
}
