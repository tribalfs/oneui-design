package dev.oneuiproject.oneui.utils.internal

import android.animation.ValueAnimator
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.annotation.RestrictTo

/** Whether animators run, i.e. the animator duration scale is not turned off. */
@RestrictTo(RestrictTo.Scope.LIBRARY)
internal fun Context.areAnimatorsEnabledCompat(): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        ValueAnimator.areAnimatorsEnabled()
    } else {
        Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
    }
