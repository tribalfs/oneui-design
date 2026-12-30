package dev.oneuiproject.oneui.qr.app

import android.content.Intent
import androidx.activity.result.ActivityResultLauncher
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import dev.oneuiproject.oneui.qr.app.internal.QrImageLoaderTestActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Round-trips a detection through the real [QrScanActivity] result and [QrScanResultContract]. */
@RunWith(AndroidJUnit4::class)
class QrScanResultContractTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    private fun scan(detect: QrScanActivity.() -> Boolean): QrScanResult? {
        val host = instrumentation.startActivitySync(
            Intent(instrumentation.context, QrImageLoaderTestActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ) as QrImageLoaderTestActivity
        val monitor = instrumentation.addMonitor(QrScanActivity::class.java.name, null, false)
        val result = AtomicReference<QrScanResult?>()
        val delivered = CountDownLatch(1)
        lateinit var launcher: ActivityResultLauncher<QrScanConfig>
        try {
            instrumentation.runOnMainSync {
                launcher = host.activityResultRegistry.register("qr_scan", QrScanResultContract()) {
                    result.set(it)
                    delivered.countDown()
                }
                launcher.launch(QrScanConfig())
            }
            val scanner = instrumentation.waitForMonitorWithTimeout(monitor, 5_000) as QrScanActivity
            instrumentation.runOnMainSync { assertTrue("Content was rejected", scanner.detect()) }
            assertTrue("No scan result delivered", delivered.await(5, TimeUnit.SECONDS))
            return result.get()
        } finally {
            instrumentation.removeMonitor(monitor)
            instrumentation.runOnMainSync {
                launcher.unregister()
                host.finish()
            }
        }
    }

    @Test fun resultCarriesContentAndSuggestedTitle() {
        val content = "WIFI:S:HomeNet;T:WPA;P:secret;;"
        assertEquals(QrScanResult(content, "HomeNet"), scan { onQRDetected(content, "HomeNet") })
    }

    @Test fun detectionWithoutTitleReturnsNullTitle() {
        assertEquals(QrScanResult("plain text", null), scan { onQRDetected("plain text") })
    }
}
