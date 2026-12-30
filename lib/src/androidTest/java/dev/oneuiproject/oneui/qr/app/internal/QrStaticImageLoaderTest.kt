package dev.oneuiproject.oneui.qr.app.internal

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.media.ExifInterface
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class QrImageLoaderTestActivity : AppCompatActivity() {
    internal val loader by lazy { QrStaticImageLoader(lifecycleScope) }
    val published = mutableListOf<Bitmap>()
    val errors = mutableListOf<Exception>()
    lateinit var imageView: ImageView
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
            android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
            android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        imageView = ImageView(this)
        setContentView(imageView)
    }
    fun load(decode: () -> Bitmap) = loader.load(decode, { bitmap ->
        check(Looper.myLooper() == Looper.getMainLooper())
        published += bitmap
        imageView.setImageBitmap(bitmap)
    }, { error ->
        check(Looper.myLooper() == Looper.getMainLooper())
        errors += error
    })
}

@RunWith(AndroidJUnit4::class)
class QrStaticImageLoaderTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.context

    private fun startActivity(): QrImageLoaderTestActivity = instrumentation.startActivitySync(
        Intent(context, QrImageLoaderTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    ) as QrImageLoaderTestActivity

    private fun await(condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition()) return
            SystemClock.sleep(10)
        }
        fail("Timed out waiting for image load")
    }

    private fun awaitMain(condition: () -> Boolean) = await {
        var done = false
        instrumentation.runOnMainSync { done = condition() }
        done
    }

    private fun finish(activity: QrImageLoaderTestActivity) {
        instrumentation.runOnMainSync { activity.finish() }
        awaitMain { activity.isDestroyed }
        instrumentation.runOnMainSync { activity.published.forEach { it.recycle() } }
    }

    @Test fun workerDecodesAndMainThreadDisplays() {
        val activity = startActivity()
        try {
            instrumentation.runOnMainSync {
                activity.load {
                    check(Looper.myLooper() != Looper.getMainLooper())
                    Bitmap.createBitmap(80, 40, Bitmap.Config.ARGB_8888)
                }
            }
            awaitMain { activity.published.size == 1 }
            instrumentation.runOnMainSync {
                assertEquals(80, activity.published.single().width)
                assertTrue(activity.errors.isEmpty())
            }
        } finally { finish(activity) }
    }

    @Test fun newSelectionDiscardsAndRecyclesOldNonInterruptibleDecode() {
        val activity = startActivity()
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val stale = AtomicReference<Bitmap>()
        try {
            instrumentation.runOnMainSync {
                activity.load {
                    started.countDown()
                    check(release.await(5, TimeUnit.SECONDS))
                    Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888).also { stale.set(it) }
                }
            }
            assertTrue(started.await(5, TimeUnit.SECONDS))
            instrumentation.runOnMainSync {
                activity.load { Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888) }
            }
            awaitMain { activity.published.size == 1 }
            release.countDown()
            await { stale.get()?.isRecycled == true }
            instrumentation.runOnMainSync {
                assertEquals(20, activity.published.single().width)
                assertTrue(activity.errors.isEmpty())
            }
        } finally { release.countDown(); finish(activity) }
    }

    @Test fun destructionDiscardsPendingResult() {
        val activity = startActivity()
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val discarded = AtomicReference<Bitmap>()
        try {
            instrumentation.runOnMainSync {
                activity.load {
                    started.countDown()
                    check(release.await(5, TimeUnit.SECONDS))
                    Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888).also { discarded.set(it) }
                }
            }
            assertTrue(started.await(5, TimeUnit.SECONDS))
            finish(activity)
            release.countDown()
            await { discarded.get()?.isRecycled == true }
            instrumentation.runOnMainSync {
                assertTrue(activity.published.isEmpty())
                assertTrue(activity.errors.isEmpty())
            }
        } finally { release.countDown(); if (!activity.isDestroyed) finish(activity) }
    }

    @Test fun failureAllowsNextSelectionAndInvalidatesOverlayToken() {
        val activity = startActivity()
        try {
            var oldToken = 0L
            instrumentation.runOnMainSync {
                activity.load { throw IllegalArgumentException("bad image") }
                oldToken = activity.loader.currentToken
            }
            awaitMain { activity.errors.size == 1 }
            instrumentation.runOnMainSync {
                activity.load { Bitmap.createBitmap(30, 30, Bitmap.Config.ARGB_8888) }
                assertFalse(activity.loader.isCurrent(oldToken))
            }
            awaitMain { activity.published.size == 1 }
        } finally { finish(activity) }
    }

    @Test fun savedPhotoRetainsFullResolution() {
        val file = File(context.cacheDir, "loader-full-size.png")
        val source = Bitmap.createBitmap(4000, 3000, Bitmap.Config.ARGB_8888)
        try {
            file.outputStream().use { assertTrue(source.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally { source.recycle() }
        try {
            val loaded = loadSavedQrBitmap(file.absolutePath)
            try { assertEquals(4000, loaded.width); assertEquals(3000, loaded.height) }
            finally { loaded.recycle() }
        } finally { file.delete() }
    }

    @Test fun galleryExifOrientationIsPreserved() {
        val file = File(context.cacheDir, "loader-oriented.jpg")
        val source = Bitmap.createBitmap(80, 40, Bitmap.Config.ARGB_8888)
        try {
            file.outputStream().use { assertTrue(source.compress(Bitmap.CompressFormat.JPEG, 100, it)) }
        } finally { source.recycle() }
        try {
            ExifInterface(file.absolutePath).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
                saveAttributes()
            }
            val loaded = loadPickedQrBitmap(context, Uri.fromFile(file))
            try { assertEquals(40, loaded.width); assertEquals(80, loaded.height) }
            finally { loaded.recycle() }
        } finally { file.delete() }
    }

    @Test fun loadedGalleryImageStillDecodesQrContent() {
        val content = "oneui-image-loader-regression"
        val matrix = MultiFormatWriter().encode(content, BarcodeFormat.QR_CODE, 512, 512)
        val source = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(512 * 512) { i -> if (matrix[i % 512, i / 512]) Color.BLACK else Color.WHITE }
        source.setPixels(pixels, 0, 512, 0, 0, 512, 512)
        val file = File(context.cacheDir, "loader-qr.png")
        try { file.outputStream().use { source.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        finally { source.recycle() }
        try {
            val loaded = loadPickedQrBitmap(context, Uri.fromFile(file))
            val scanner = BarcodeScanning.getClient()
            try {
                val results = Tasks.await(scanner.process(InputImage.fromBitmap(loaded, 0)), 20, TimeUnit.SECONDS)
                assertEquals(content, results.single().rawValue)
            } finally { scanner.close(); loaded.recycle() }
        } finally { file.delete() }
    }
}
