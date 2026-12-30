package com.samsung.android.widget;

import android.view.View;
import android.widget.PopupWindow;

/**
 * Stub for the OneUI framework class {@code com.samsung.android.widget.SemTipPopup}.
 * Compiled against only; at runtime this resolves to the real framework class
 * on OneUI devices.
 */
public class SemTipPopup {

    public static final int DIRECTION_DEFAULT = -1;
    public static final int DIRECTION_TOP_LEFT = 0;
    public static final int DIRECTION_TOP_RIGHT = 1;
    public static final int DIRECTION_BOTTOM_LEFT = 2;
    public static final int DIRECTION_BOTTOM_RIGHT = 3;

    public static final int MODE_NORMAL = 0;
    public static final int MODE_TRANSLUCENT = 1;

    public static final int STATE_DISMISSED = 0;
    public static final int STATE_HINT = 1;
    public static final int STATE_EXPANDED = 2;

    public interface OnDismissListener {
        void onDismiss();
    }

    public interface OnStateChangeListener {
        void onStateChanged(int i);
    }

    public SemTipPopup(View parentView) {
        throw new RuntimeException("Stub!");
    }

    public SemTipPopup(View parentView, int mode) {
        throw new RuntimeException("Stub!");
    }

    public void show(int direction) {
        throw new RuntimeException("Stub!");
    }

    public void setMessage(CharSequence message) {
        throw new RuntimeException("Stub!");
    }

    public void setAction(CharSequence actionText, View.OnClickListener listener) {
        throw new RuntimeException("Stub!");
    }

    public void semCallParentViewsOnClick(boolean needToCall) {
        throw new RuntimeException("Stub!");
    }

    public boolean isShowing() {
        throw new RuntimeException("Stub!");
    }

    public void dismiss(boolean withAnimation) {
        throw new RuntimeException("Stub!");
    }

    public void setExpanded(boolean expanded) {
        throw new RuntimeException("Stub!");
    }

    public void setTargetPosition(int x, int y) {
        throw new RuntimeException("Stub!");
    }

    public void setHintDescription(CharSequence hintDescription) {
        throw new RuntimeException("Stub!");
    }

    public void update() {
        throw new RuntimeException("Stub!");
    }

    public void update(int direction, boolean dismissOnTimeout) {
        throw new RuntimeException("Stub!");
    }

    public void setMessageTextColor(int color) {
        throw new RuntimeException("Stub!");
    }

    public void setActionTextColor(int color) {
        throw new RuntimeException("Stub!");
    }

    public void setBackgroundColor(int color) {
        throw new RuntimeException("Stub!");
    }

    public void setBackgroundColorWithAlpha(int color) {
        throw new RuntimeException("Stub!");
    }

    public void setBorderColor(int color) {
        throw new RuntimeException("Stub!");
    }

    public void setOutsideTouchEnabled(boolean enabled) {
        throw new RuntimeException("Stub!");
    }

    public void setPopupWindowClippingEnabled(boolean enabled) {
        throw new RuntimeException("Stub!");
    }

    public void setOnDismissListener(OnDismissListener listener) {
        throw new RuntimeException("Stub!");
    }

    public void setOnStateChangeListener(OnStateChangeListener listener) {
        throw new RuntimeException("Stub!");
    }

    public PopupWindow semGetBubblePopupWindow() {
        throw new RuntimeException("Stub!");
    }

    public PopupWindow semGetBalloonPopupWindow() {
        throw new RuntimeException("Stub!");
    }
}
