package dev.oneuiproject.oneui.ktx

import android.os.LocaleList
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

/** Returns this list, or the result of [block] if this list is empty. */
@OptIn(ExperimentalContracts::class)
inline fun LocaleList.ifEmpty(block: () -> LocaleList): LocaleList {
    contract {
        callsInPlace(block, InvocationKind.AT_MOST_ONCE)
    }
    return if (isEmpty) block() else this
}