package dev.oneuiproject.oneui.qr.app.internal

import android.graphics.Bitmap
import android.os.Looper
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class QrBitmapProcessorTest {
    private fun main(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)
    private fun await(condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (!condition() && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(10)
        assertTrue("Timed out waiting for bitmap processing", condition())
    }

    @Test fun workerTransformPublishesOnMainAndPreservesCallerSource() {
        val source = Bitmap.createBitmap(80, 60, Bitmap.Config.ARGB_8888)
        val result = AtomicReference<Bitmap>()
        val processor = QrBitmapProcessor()
        try {
            main { processor.process(source, transform = {
                assertNotEquals(Looper.getMainLooper(), Looper.myLooper())
                Bitmap.createBitmap(it, 0, 0, 40, 30)
            }, onLoaded = {
                assertEquals(Looper.getMainLooper(), Looper.myLooper())
                result.set(it)
            }, onError = { fail("Transform failed") }) }
            await { result.get() != null }
            assertEquals(40, result.get().width)
            assertFalse(source.isRecycled)
        } finally { main { processor.cancel() }; result.get()?.recycle(); source.recycle() }
    }

    @Test fun canceledTransformRecyclesOwnedFrameAndUnpublishedCrop() {
        val source = Bitmap.createBitmap(80, 60, Bitmap.Config.ARGB_8888)
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val output = AtomicReference<Bitmap>()
        val callbacks = AtomicInteger()
        val processor = QrBitmapProcessor()
        try {
            main { processor.process(source, ownsSource = true, transform = {
                started.countDown()
                check(release.await(5, TimeUnit.SECONDS))
                Bitmap.createBitmap(it, 0, 0, 40, 30).also(output::set)
            }, onLoaded = { callbacks.incrementAndGet() }, onError = { callbacks.incrementAndGet() }) }
            assertTrue(started.await(5, TimeUnit.SECONDS))
            main { processor.cancel() }
            assertFalse("Source must remain valid while the worker reads it", source.isRecycled)
            release.countDown()
            await { source.isRecycled && output.get()?.isRecycled == true }
            assertEquals(0, callbacks.get())
        } finally { release.countDown(); main { processor.cancel() } }
    }
}
