package dev.oneuiproject.oneui.ktx


import android.app.Dialog
import android.app.SemDialog
import android.view.View
import androidx.reflect.DeviceInfo.isOneUI
import dev.oneuiproject.oneui.dialog.internal.DialogAnchorCompat
import dev.rikka.tools.refine.Refine

/**
 * Type of anchor passed to [semSetAnchor].
 *
 * Entry order matters: the ordinal is passed to `SemDialog` as the anchor type.
 */
enum class AnchorType {
    /** Any anchor view that is not in the top toolbar. */
    REGULAR,

    /** The top toolbar itself, or one of its action or overflow buttons. */
    TOOLBAR
}

/**
 * Anchors this dialog to [anchor] on large screens (smallest width of 600dp or more), so that it
 * is shown just below the anchor view and horizontally centered on it, instead of at its default
 * position. On smaller screens the dialog keeps its default position.
 *
 * On One UI this uses Samsung's `SemDialog` API, which also anchors dialogs shown in pop-over
 * windows. On other devices, the same placement is applied to the dialog's window attributes.
 *
 * Call this before [Dialog.show]. While the dialog is showing, it is re-aligned to [anchor] after
 * configuration changes such as rotation or folding, but it does not follow [anchor] when it
 * otherwise moves. On One UI, calling this again on the same dialog only takes effect after such a
 * configuration change.
 *
 * @param anchor The view to anchor this dialog to.
 * @param anchorType [AnchorType.TOOLBAR] when [anchor] is the top toolbar or one of its
 * action or overflow buttons, otherwise [AnchorType.REGULAR] (default).
 */
@JvmOverloads
fun Dialog.semSetAnchor(anchor: View, anchorType: AnchorType = AnchorType.REGULAR) {
    if (isOneUI()) {
        try {
            Refine.unsafeCast<SemDialog>(this).semSetAnchor(anchor, anchorType.ordinal)
            return
        } catch (_: Throwable) {}
    }
    DialogAnchorCompat.setAnchor(this, anchor, anchorType)
}
