package dev.oneuiproject.oneui.qr.app.internal

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Owns decoded bitmaps until a current request hands one to the UI on the scope dispatcher. */
internal class QrStaticImageLoader(
    private val scope: CoroutineScope,
    private val workerDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private var job: Job? = null
    private var generation = 0L

    fun isCurrent(token: Long): Boolean = generation == token
    val currentToken: Long get() = generation

    fun cancel() {
        generation++
        job?.cancel()
        job = null
    }

    fun load(
        decode: () -> Bitmap,
        onLoaded: (Bitmap) -> Unit,
        onError: (Exception) -> Unit,
        onFinished: () -> Unit = {}
    ) {
        cancel()
        val token = generation
        job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            var bitmap: Bitmap? = null
            var handedToUi = false
            try {
                // Store the result inside the worker block: withContext can discard its return
                // value on cancellation even after a non-interruptible decoder has finished.
                withContext(workerDispatcher) { bitmap = decode() }
                ensureActive()
                if (isCurrent(token)) {
                    handedToUi = true
                    onLoaded(checkNotNull(bitmap))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (isCurrent(token)) onError(error)
            } finally {
                if (!handedToUi) bitmap?.recycle()
                onFinished()
            }
        }
    }
}

/** Uses the existing ML Kit decoding behavior and applies orientation before UI publication. */
internal fun loadPickedQrBitmap(context: Context, uri: Uri): Bitmap {
    val image = InputImage.fromFilePath(context, uri)
    val source = checkNotNull(image.bitmapInternal) { "Unable to load the selected image" }
    try {
        val upright = if (image.rotationDegrees % 360 == 0) source else Bitmap.createBitmap(
            source, 0, 0, source.width, source.height,
            Matrix().apply { postRotate(image.rotationDegrees.toFloat()) }, true
        )
        if (upright !== source) source.recycle()
        return upright
    } catch (error: Exception) {
        source.recycle()
        throw error
    }
}

internal fun loadSavedQrBitmap(path: String): Bitmap =
    checkNotNull(BitmapFactory.decodeFile(path)) { "Unable to load the cropped image" }
