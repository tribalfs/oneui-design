@file:Suppress("NOTHING_TO_INLINE")

package dev.oneuiproject.oneui.utils

import android.graphics.Typeface
import android.os.Build

/** Returns the OneUI bold (700) typeface; uses the Samsung `sec` family on API 34+. */
fun getBoldFont(): Typeface {
    if (Build.VERSION.SDK_INT >= 34){
        val family = Typeface.create("sec", Typeface.NORMAL)
        return Typeface.create(family, 700, false)
    }else {
        return Typeface.create("roboto", Typeface.BOLD)
    }
}

/** Returns the OneUI semi-bold (600) typeface; uses the Samsung `sec` family on API 34+. */
fun getSemiBoldFont(): Typeface {
    if (Build.VERSION.SDK_INT >= 34){
        val family = Typeface.create("sec", Typeface.NORMAL)
        return Typeface.create(family, 600, false)
    }else {
        //Medium
        return Typeface.create("sec-roboto-light", Typeface.BOLD)
    }
}

@Deprecated("Use getRegularFont instead", ReplaceWith("getRegularFont()"))
inline fun getNormalFont() = getRegularFont()

/** Returns the OneUI regular (400) typeface; uses the Samsung `sec` family on API 34+. */
fun getRegularFont(): Typeface {
    if (Build.VERSION.SDK_INT >= 34){
        val family = Typeface.create("sec", Typeface.NORMAL)
        return Typeface.create(family, 400, false)
    }else {
        return Typeface.create("sec-roboto-light", Typeface.NORMAL)
    }
}

/** Returns the OneUI light (300) typeface; uses the Samsung `sec` family on API 34+. */
fun getLightFont(): Typeface {
    if (Build.VERSION.SDK_INT >= 34){
        val family = Typeface.create("sec", Typeface.NORMAL)
        return Typeface.create(family, 300, false)
    }else {
        return Typeface.create("sans-serif-light", Typeface.NORMAL)
    }
}