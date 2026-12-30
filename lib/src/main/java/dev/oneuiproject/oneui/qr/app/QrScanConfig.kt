package dev.oneuiproject.oneui.qr.app

/**
 * Configuration for launching [QrScanActivity].
 *
 * **Important:** the app launching the scanner must declare a compatible ML Kit
 * runtime dependency, for example `implementation("com.google.mlkit:barcode-scanning:17.3.0")`.
 * Version `17.3.0` is an example, not an exact version requirement.
 * Also declare compatible CameraX `camera-core`, `camera-camera2`, `camera-lifecycle`,
 * and `camera-view` dependencies with `implementation`. Keep CameraX modules on
 * the same version. See [dev.oneuiproject.oneui.qr.app.QrScanActivity] for an example.
 * OneUI Design does not bundle the ML Kit runtime. See [QrScanActivity] for details.
 *
 * @param title          Optional title shown in the scanner UI.
 * @param requiredPrefix Optional required prefix for the scanned content (e.g. "WIFI:", "https://").
 * @param regex          Optional regex pattern the scanned content must match.
 */
data class QrScanConfig(
    val title: String? = null,
    val requiredPrefix: String? = null,
    val regex: String? = null
)
