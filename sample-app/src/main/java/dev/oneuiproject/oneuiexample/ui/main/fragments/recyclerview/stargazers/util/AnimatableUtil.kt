package dev.oneuiproject.oneuiexample.ui.main.fragments.recyclerview.stargazers.util

import android.graphics.drawable.Animatable
import android.graphics.drawable.Animatable2
import android.graphics.drawable.Drawable

fun Animatable.startAnimation() {
    stop()
    val animationCallback = object : Animatable2.AnimationCallback() {
        override fun onAnimationEnd(drawable: Drawable?) {
            this@startAnimation.start()
        }
    }

    if (this is Animatable2) {
        clearAnimationCallbacks()
        registerAnimationCallback(animationCallback)
    }
    start()
}


fun Animatable.stopAnimation() {
    if (this is Animatable2) { clearAnimationCallbacks() }
    stop()
}