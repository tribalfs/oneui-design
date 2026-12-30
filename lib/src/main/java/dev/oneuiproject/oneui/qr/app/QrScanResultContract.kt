package dev.oneuiproject.oneui.qr.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContract

/**
 * ActivityResultContract for [QrScanActivity] that also returns a title suggested from the
 * scanned content.
 *
 * Same as [QrScanContract], including its ML Kit and CameraX runtime dependency requirements,
 * but returns a [QrScanResult] instead of the raw content.
 *
 * ```kotlin
 * val launcher = registerForActivityResult(QrScanResultContract()) { result ->
 *     if (result != null) {
 *         titleField.setText(result.suggestedTitle)
 *         contentField.setText(result.content)
 *     }
 * }
 * launcher.launch(QrScanConfig())
 * ```
 *
 * Input: [QrScanConfig] describing how the scanner should behave.
 * Output: [QrScanResult], or null if cancelled / failed.
 */
class QrScanResultContract : ActivityResultContract<QrScanConfig, QrScanResult?>() {

    override fun createIntent(context: Context, input: QrScanConfig): Intent {
        return QrScanActivity.createIntent(
            context = context,
            title = input.title,
            requiredPrefix = input.requiredPrefix,
            regex = input.regex
        )
    }

    override fun parseResult(resultCode: Int, intent: Intent?): QrScanResult? {
        if (resultCode != Activity.RESULT_OK || intent == null) return null
        val content = intent.getStringExtra(QrScanActivity.EXTRA_QR_SCANNER_RESULT) ?: return null
        return QrScanResult(
            content = content,
            suggestedTitle = intent.getStringExtra(QrScanActivity.EXTRA_QR_SCANNER_SUGGESTED_TITLE)
        )
    }
}
