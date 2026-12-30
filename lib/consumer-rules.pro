# Keep SeslElasticInterpolator constructor only if CachedInterpolatorFactory is used
-if class dev.oneuiproject.oneui.utils.internal.CachedInterpolatorFactory
-keep class androidx.appcompat.animation.SeslElasticInterpolator {
    <init>(float, float);
}

# Keep mFirstTabGravity in TabLayout only if RoundedTabLayout is used
-if class dev.oneuiproject.oneui.widget.RoundedTabLayout
-keepclassmembers class com.google.android.material.tabs.TabLayout {
    int mFirstTabGravity;
}

# firebase-components 16.x ships a bare keep rule that, under R8 full mode,
# strips the reflective <init> of ComponentRegistrar implementations, so ML
# Kit's component discovery silently fails at runtime.
-if class dev.oneuiproject.oneui.qr.app.QrScanActivity
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    <init>();
}

-dontwarn com.samsung.android.widget.SemTipPopup
-dontwarn com.samsung.android.widget.SemTipPopup$OnDismissListener
-dontwarn com.samsung.android.widget.SemTipPopup$OnStateChangeListener

# These interfaces exist only in Samsung's device framework,
# Match the adapters by name: an implements-based rule cannot
# reliably match a missing interface. Preserve the framework callback names.
-keep class dev.oneuiproject.oneui.widget.internal.SemTipPopupDelegate$setOnDismissListener$* {
    public void onDismiss();
}
-keep class dev.oneuiproject.oneui.widget.internal.SemTipPopupDelegate$setOnStateChangeListener$* {
    public void onStateChanged(int);
}

# ML Kit and CameraX are optional. Apps using scanning supply them at runtime; the published
# fatal lint check validates that requirement. Let R8 remove unused scanner code
# in apps which do not opt in, despite its references to absent scanner types.
-dontwarn com.google.mlkit.vision.barcode.**
-dontwarn com.google.mlkit.vision.common.**
-dontwarn androidx.camera.core.**
-dontwarn androidx.camera.lifecycle.**
-dontwarn androidx.camera.view.**
