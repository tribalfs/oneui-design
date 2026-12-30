package dev.oneuiproject.oneuiexample.debugging

import android.annotation.SuppressLint
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.RecyclerView
import androidx.reflect.SeslBaseReflector

@SuppressLint("RestrictedApi")
fun NestedScrollView.setDebugDrawAvailRect(enable: Boolean) {
    SeslBaseReflector.getDeclaredField(NestedScrollView::class.java, "mDebugDrawAvailRect")
        ?.let { field ->
            SeslBaseReflector.set(this, field, enable)
        }
}


@SuppressLint("RestrictedApi")
internal fun RecyclerView.setDebugDrawAvailRect(enable: Boolean) {
    SeslBaseReflector.getDeclaredField(RecyclerView::class.java, "mDebugDrawAvailRect")
        ?.let { field ->
            SeslBaseReflector.set(this, field, enable)
        }
}