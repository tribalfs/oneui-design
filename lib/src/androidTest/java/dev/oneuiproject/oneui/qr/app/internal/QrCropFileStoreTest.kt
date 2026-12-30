package dev.oneuiproject.oneui.qr.app.internal

import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.CopyOnWriteArrayList

class QrCropFileStoreTest {
    private fun await(condition: () -> Boolean) {
        val end = android.os.SystemClock.uptimeMillis() + 5000
        while (!condition() && android.os.SystemClock.uptimeMillis() < end) Thread.sleep(10)
        assertTrue(condition())
    }

    @Test fun supersededWritesDoNotCompressQueuedBitmapsOrPublishPartialFiles() {
        val directory = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir,
            "crop-store-test-${System.nanoTime()}").apply { mkdirs() }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val writes = CopyOnWriteArrayList<String>()
        val first = File(directory, "cropped_qr_first.png")
        val middle = File(directory, "cropped_qr_middle.png")
        val latest = File(directory, "cropped_qr_latest.png")
        val old = File(directory, "cropped_qr_old.png").apply {
            writeText("old"); setLastModified(System.currentTimeMillis() - 48 * 60 * 60 * 1000L)
        }
        val unrelated = File(directory, "unrelated.png").apply { writeText("keep"); setLastModified(1) }
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val store = QrCropFileStore(scope) { _, _, file ->
            writes.add(file.name)
            file.writeText("partial")
            if (file.name.contains("first")) {
                started.countDown(); check(release.await(5, TimeUnit.SECONDS))
            }
            file.writeText("complete")
        }
        try {
            store.save("session", bitmap, Bitmap.CompressFormat.PNG, first)
            assertTrue(started.await(5, TimeUnit.SECONDS))
            assertFalse(first.exists())
            store.save("session", bitmap, Bitmap.CompressFormat.PNG, middle)
            store.save("session", bitmap, Bitmap.CompressFormat.PNG, latest)
            release.countDown()
            await { latest.exists() }
            assertEquals("complete", latest.readText())
            assertFalse(first.exists()); assertFalse(middle.exists())
            assertFalse(writes.any { it.contains("middle") })
            assertFalse(old.exists()); assertTrue(unrelated.exists())
            assertFalse(bitmap.isRecycled)
            store.release("session")
            await { !latest.exists() }
        } finally {
            release.countDown(); scope.cancel(); bitmap.recycle(); directory.deleteRecursively()
        }
    }
}
