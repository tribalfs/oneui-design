package dev.oneuiproject.oneui.qr.app.internal

import android.graphics.Bitmap
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageProxy
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Engine responsible for scanning QR codes from CameraX frames or single images.
 *
 * **Important:** the consuming app must declare a compatible ML Kit runtime dependency,
 * for example `implementation("com.google.mlkit:barcode-scanning:17.3.0")`.
 * Version `17.3.0` is an example, not an exact version requirement.
 * Also declare compatible CameraX `camera-core`, `camera-camera2`, `camera-lifecycle`,
 * and `camera-view` dependencies with `implementation`. Keep CameraX modules on
 * the same version. See [dev.oneuiproject.oneui.qr.app.QrScanActivity] for an example.
 * The design library's compile-only dependency does not bundle the ML Kit runtime.
 */
internal class QrCodeScanEngine(
    private val listener: Listener,
    private val scannerFactory: () -> BarcodeScanner = {
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
        )
    },
    private val frameBitmapFactory: (ImageProxy) -> Bitmap = { it.toFrameBitmap() }
) {

    /**
     * Callbacks for QR scan events.
     */
    interface Listener {

        /** Return true to temporarily pause analysis (e.g. UI is animating or dialog is open). */
        fun isAnalysisPaused(): Boolean

        /**
         * Called when a QR code is successfully detected.
         *
         * @param qrContent Decoded textual content of the QR code.
         * @param frameBitmap Bitmap of the frame used for detection (already oriented).
         * @param barcode Raw ML Kit barcode object.
         */
        fun onQrDetected(
            qrContent: String,
            frameBitmap: Bitmap,
            barcode: Barcode,
            isCameraInput: Boolean
        )

        /** Called when processing the image fails or no valid QR is found in a one-shot image. */
        fun onInputImageError(cause: Exception? = null)
    }

    private val pauseAnalysis = AtomicBoolean(false)
    private val uiAnalysisPaused = AtomicBoolean(false)
    private val isProcessing = AtomicBoolean(false)

    private val scannerLock = Any()
    private var scanner: BarcodeScanner? = null
    private val generation = AtomicLong()
    // Release invalidates callbacks instead of interrupting conversion while it reads a frame.
    // Each in-flight result finishes its cleanup; the scope can also serve a reattached view.
    private val resultScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private fun process(image: InputImage, token: Long): Task<List<Barcode>>? =
        synchronized(scannerLock) {
            if (token != generation.get()) return@synchronized null
            val client = scanner ?: scannerFactory().also { scanner = it }
            client.process(image)
        }

    fun setUiAnalysisPaused(paused: Boolean) { uiAnalysisPaused.set(paused) }

    /**
     * Analyze a CameraX frame. Always closes [imageProxy].
     */
    @OptIn(ExperimentalGetImage::class)
    fun analyze(imageProxy: ImageProxy) {
        // The analyzer runs on CameraX's executor; only read thread-safe engine state here.
        // UI pause state is published by the view on main; the listener rechecks before delivery.
        if (pauseAnalysis.get() || uiAnalysisPaused.get() || !isProcessing.compareAndSet(false, true)) {
            imageProxy.close()
            return
        }

        val token = generation.get()
        fun finishFrame() {
            try {
                imageProxy.close()
            } finally {
                isProcessing.set(false)
            }
        }

        try {
            val mediaImage = imageProxy.image
            if (mediaImage == null) {
                finishFrame()
                return
            }
            // Preserve direct YUV input and ML Kit's rotation handling.
            val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
            val scanTask = process(inputImage, token)
            if (scanTask == null) {
                finishFrame()
                return
            }
            // Most frames have no code: release them on the detector thread instead of
            // queueing a main-thread hop per frame.
            scanTask.addOnCompleteListener(Runnable::run) { task ->
                val barcode = if (task.isSuccessful) {
                    task.result.firstOrNull { !it.rawValue.isNullOrEmpty() }
                } else null
                if (barcode == null || token != generation.get() || pauseAnalysis.get() ||
                    uiAnalysisPaused.get()) {
                    finishFrame()
                    return@addOnCompleteListener
                }
                resultScope.launch {
                    var frameBitmap: Bitmap? = null
                    var delivered = false
                    try {
                        if (token != generation.get() || pauseAnalysis.get() || uiAnalysisPaused.get() ||
                            listener.isAnalysisPaused()) return@launch
                        // Keep the proxy open until conversion finishes. Callbacks still run on main.
                        withContext(Dispatchers.Default) {
                            frameBitmap = frameBitmapFactory(imageProxy)
                        }
                        if (token != generation.get() || pauseAnalysis.get() || uiAnalysisPaused.get() ||
                            listener.isAnalysisPaused()) return@launch
                        pauseAnalysis.set(true)
                        delivered = true
                        listener.onQrDetected(
                            barcode.rawValue!!, checkNotNull(frameBitmap), barcode, true
                        )
                    } catch (_: Exception) {
                        // Live scanning retries on the next frame when processing fails.
                    } finally {
                        if (!delivered) frameBitmap?.recycle()
                        finishFrame()
                    }
                }
            }
        } catch (_: Exception) {
            // Includes synchronous failures during input construction or scanner submission.
            finishFrame()
        }
    }

    /**
     * Process a single [InputImage] + its original [Bitmap] (e.g. from gallery or file).
     *
     * The bitmap must match the orientation used to build the [InputImage].
     */
    fun processSingleImage(image: InputImage, originalBitmap: Bitmap) {
        val token = generation.get()
        try {
            process(image, token)?.handleResult(
                onSuccess = { barcodes ->
                    if (token != generation.get()) return@handleResult
                    val barcode = barcodes.firstOrNull { !it.rawValue.isNullOrEmpty() }
                    val result = barcode?.rawValue

                    if (!result.isNullOrEmpty()) {
                        listener.onQrDetected(
                            qrContent = result,
                            frameBitmap = originalBitmap,
                            barcode = barcode,
                            isCameraInput = false
                        )
                    } else {
                        listener.onInputImageError()
                    }
                },
                onError = { e ->
                    if (token == generation.get()) listener.onInputImageError(e)
                }
            )
        } catch (error: Exception) {
            if (token == generation.get()) listener.onInputImageError(error)
        }
    }

    /** Allow the engine to resume emitting detections. */
    fun resumeAnalysis() {
        pauseAnalysis.set(false)
    }

    /** Pause detections until [resumeAnalysis] is called. */
    fun pauseAnalysis() {
        pauseAnalysis.set(true)
    }

    /**
     * Release resources used by the engine.
     *
     * The engine remains usable: a new scanner client is created on next use.
     */
    fun release() {
        synchronized(scannerLock) {
            generation.incrementAndGet()
            val releasedScanner = scanner
            scanner = null
            releasedScanner?.close()
        }
    }

    /**
     * Small extension to reduce boilerplate on ML Kit tasks and guarantee "finally" behavior.
     */
    private inline fun <T> Task<T>.handleResult(
        crossinline onSuccess: (T) -> Unit,
        crossinline onError: (Exception) -> Unit = {},
        crossinline onFinally: () -> Unit = {}
    ) {
        addOnCompleteListener { task ->
            try {
                when {
                    task.isSuccessful -> onSuccess(task.result)
                    task.isCanceled -> onError(java.util.concurrent.CancellationException("QR scan canceled"))
                    else -> onError(checkNotNull(task.exception))
                }
            } catch (e: Exception) {
                onError(e)
            } finally {
                onFinally()
            }
        }
    }
}
