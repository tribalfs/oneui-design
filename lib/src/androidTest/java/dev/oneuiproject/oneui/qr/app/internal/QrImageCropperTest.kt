package dev.oneuiproject.oneui.qr.app.internal

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.os.Looper
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class QrImageCropperTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)
    private fun await(condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (!condition() && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(10)
        assertTrue("Timed out waiting for crop state", condition())
    }

    @Test fun copiesRunOnWorkerAndBothRegionsArriveTogetherOnMain() {
        val source = Bitmap.createBitmap(100, 80, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
        val copies = AtomicInteger()
        val display = AtomicReference<Bitmap>()
        val detector = AtomicReference<Bitmap>()
        val cropper = QrImageCropper(copyRegion = { bitmap, rect ->
            assertNotEquals(Looper.getMainLooper(), Looper.myLooper())
            copies.incrementAndGet()
            Bitmap.createBitmap(bitmap, rect.left, rect.top, rect.width(), rect.height())
        })
        try {
            main { cropper.crop(source, Rect(20, 20, 60, 50), Rect(10, 10, 70, 60), { shown, scanned ->
                assertEquals(Looper.getMainLooper(), Looper.myLooper())
                assertEquals(40, shown.width); assertEquals(30, shown.height)
                assertEquals(60, scanned.width); assertEquals(50, scanned.height)
                assertEquals(Color.GREEN, shown.getPixel(0, 0))
                detector.set(scanned); display.set(shown)
            }, { throw AssertionError(it) }) }
            await { display.get() != null }
            assertEquals(2, copies.get())
            assertFalse(source.isRecycled)
        } finally { main { cropper.cancel() }; display.get()?.recycle(); detector.get()?.recycle(); source.recycle() }
    }

    @Test fun cancellationDuringSecondCopyRecyclesBothOutputsButNotSource() {
        val source = Bitmap.createBitmap(100, 80, Bitmap.Config.ARGB_8888)
        val secondStarted = CountDownLatch(1)
        val release = CountDownLatch(1)
        val outputs = ConcurrentLinkedQueue<Bitmap>()
        val calls = AtomicInteger()
        val published = AtomicInteger()
        val cropper = QrImageCropper(copyRegion = { bitmap, rect ->
            if (calls.incrementAndGet() == 2) {
                secondStarted.countDown()
                check(release.await(5, TimeUnit.SECONDS))
            }
            Bitmap.createBitmap(bitmap, rect.left, rect.top, rect.width(), rect.height()).also(outputs::add)
        })
        try {
            main { cropper.crop(source, Rect(20, 20, 60, 50), Rect(10, 10, 70, 60), { _, _ -> published.incrementAndGet() }, { throw AssertionError(it) }) }
            assertTrue(secondStarted.await(5, TimeUnit.SECONDS))
            main { cropper.cancel() }
            release.countDown()
            await { outputs.size == 2 && outputs.all { it.isRecycled } }
            assertEquals(0, published.get())
            assertFalse(source.isRecycled)
        } finally { release.countDown(); main { cropper.cancel() }; source.recycle() }
    }

    @Test fun newRequestSupersedesNonInterruptibleCopy() {
        val source = Bitmap.createBitmap(100, 80, Bitmap.Config.ARGB_8888)
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val obsolete = AtomicReference<Bitmap>()
        val latest = AtomicReference<Bitmap>()
        val calls = AtomicInteger()
        val published = AtomicInteger()
        val cropper = QrImageCropper(copyRegion = { bitmap, rect ->
            if (calls.incrementAndGet() == 1) {
                started.countDown(); check(release.await(5, TimeUnit.SECONDS))
                Bitmap.createBitmap(bitmap, rect.left, rect.top, rect.width(), rect.height()).also(obsolete::set)
            } else Bitmap.createBitmap(bitmap, rect.left, rect.top, rect.width(), rect.height())
        })
        try {
            main { cropper.crop(source, Rect(0, 0, 40, 30), Rect(0, 0, 40, 30), { _, _ -> published.incrementAndGet() }, { throw AssertionError(it) }) }
            assertTrue(started.await(5, TimeUnit.SECONDS))
            main { cropper.crop(source, Rect(0, 0, 20, 20), Rect(0, 0, 20, 20), { display, detector ->
                assertSame(display, detector); published.incrementAndGet(); latest.set(display)
            }, { throw AssertionError(it) }) }
            await { latest.get() != null }
            release.countDown()
            await { obsolete.get()?.isRecycled == true }
            assertEquals(1, published.get())
            assertEquals(20, latest.get().width)
        } finally { release.countDown(); main { cropper.cancel() }; latest.get()?.recycle(); source.recycle() }
    }

    @Test fun failedSecondCopyCleansFirstAndReportsErrorOnMain() {
        val source = Bitmap.createBitmap(100, 80, Bitmap.Config.ARGB_8888)
        val first = AtomicReference<Bitmap>()
        val reported = AtomicInteger()
        val calls = AtomicInteger()
        val cropper = QrImageCropper(copyRegion = { bitmap, rect ->
            if (calls.incrementAndGet() == 2) error("Second crop failed")
            Bitmap.createBitmap(bitmap, rect.left, rect.top, rect.width(), rect.height()).also(first::set)
        })
        try {
            main { cropper.crop(source, Rect(20, 20, 60, 50), Rect(10, 10, 70, 60), { _, _ -> fail("Failed crop must not publish") }, {
                assertEquals(Looper.getMainLooper(), Looper.myLooper()); reported.incrementAndGet()
            }) }
            await { reported.get() == 1 && first.get()?.isRecycled == true }
            assertFalse(source.isRecycled)
        } finally { main { cropper.cancel() }; source.recycle() }
    }

    @Test fun canceledFullImageAliasNeverRecyclesCallerBitmap() {
        val source = Bitmap.createBitmap(100, 80, Bitmap.Config.ARGB_8888)
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val returned = CountDownLatch(1)
        val callbacks = AtomicInteger()
        val cropper = QrImageCropper(copyRegion = { bitmap, _ ->
            started.countDown(); check(release.await(5, TimeUnit.SECONDS))
            returned.countDown(); bitmap
        })
        try {
            main { cropper.crop(source, Rect(0, 0, 100, 80), Rect(0, 0, 100, 80), { _, _ -> callbacks.incrementAndGet() }, { throw AssertionError(it) }) }
            assertTrue(started.await(5, TimeUnit.SECONDS))
            main { cropper.cancel() }
            release.countDown()
            assertTrue(returned.await(5, TimeUnit.SECONDS))
            instrumentation.waitForIdleSync()
            assertFalse(source.isRecycled)
            assertEquals(0, callbacks.get())
        } finally { release.countDown(); main { cropper.cancel() }; source.recycle() }
    }
}
