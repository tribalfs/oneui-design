package dev.oneuiproject.oneui.qr.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContract

/**
 * ActivityResultContract for [QrScanActivity].
 *
 * **Important: declare the ML Kit and CameraX runtime dependencies in the consuming app.**
 * OneUI Design uses ML Kit and CameraX as compile-only dependencies and does not bundle them.
 * Declare compatible versions in the app module's dependencies, for example:
 *
 * ```kotlin
 * implementation("com.google.mlkit:barcode-scanning:17.3.0")
 * val cameraXVersion = "1.6.2"
 * implementation("androidx.camera:camera-core:$cameraXVersion")
 * implementation("androidx.camera:camera-camera2:$cameraXVersion")
 * implementation("androidx.camera:camera-lifecycle:$cameraXVersion")
 * implementation("androidx.camera:camera-view:$cameraXVersion")
 * ```
 *
 * Versions `17.3.0` and `1.6.2` are examples, not exact version requirements.
 * Keep CameraX modules on the same compatible version. Use `implementation` so
 * CameraX types exposed by the scanner are also available at compile time.
 *
 * Declaring these as `compileOnly`, or adding only `barcode-scanning-common`, is
 * insufficient. Do not combine bundled and Play Services scanner implementations.
 * Missing these dependencies can cause runtime failures when scanning is used.
 *
 * Input: [QrScanConfig] describing how the scanner should behave.
 * Output: scanned QR content as String, or null if cancelled / failed.
 */
class QrScanContract : ActivityResultContract<QrScanConfig, String?>() {

    override fun createIntent(context: Context, input: QrScanConfig): Intent {
        return QrScanActivity.createIntent(
            context = context,
            title = input.title,
            requiredPrefix = input.requiredPrefix,
            regex = input.regex
        )
    }

    override fun parseResult(resultCode: Int, intent: Intent?): String? {
        if (resultCode != Activity.RESULT_OK || intent == null) return null
        return intent.getStringExtra(QrScanActivity.EXTRA_QR_SCANNER_RESULT)
    }
}
