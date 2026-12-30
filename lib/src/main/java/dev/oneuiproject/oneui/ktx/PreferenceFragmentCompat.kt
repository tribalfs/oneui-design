@file:Suppress("NOTHING_TO_INLINE")

package dev.oneuiproject.oneui.ktx

import android.util.Log
import androidx.appcompat.util.SeslRoundedCorner.ROUNDED_CORNER_BOTTOM_LEFT
import androidx.appcompat.util.SeslRoundedCorner.ROUNDED_CORNER_BOTTOM_RIGHT
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceGroup
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.preference.BottomDummyPreferenceCategory
import dev.oneuiproject.oneui.preference.InsetPreferenceCategory
import dev.oneuiproject.oneui.preference.LayoutPreference
import dev.oneuiproject.oneui.widget.RelativeLink
import dev.oneuiproject.oneui.widget.RelativeLinksCard

/**
 * Create and add a [RelativeLinksCard] to this preference screen.
 *
 * **Important: This should be called in [PreferenceFragmentCompat.onViewCreated] or later.**
 *
 * @param relativeLinks Optional [RelativeLink]s to be added initially to the card.
 * @return the [RelativeLinksCard] created.
 */
fun PreferenceFragmentCompat.addRelativeLinksCard(
    vararg relativeLinks: RelativeLink
): RelativeLinksCard {
    preferenceScreen!!.apply{
        getRelativeLinksCard()?.apply {
            Log.w(this::class.simpleName,
                "addRelativeLinksCard,  RelativeLinksCard already exist. Reusing it instead.")
            clearLinks()
            relativeLinks.forEach { addLink(it.title, it.onClick) }
            return@addRelativeLinksCard this
        }

        assert(listView != null){
            "Preference list is not initialized. Ensure to call `initRelativeLinksCard` in" +
                    " PreferenceFragmentCompat.onViewCreated() or later."
        }
        listView!!.seslSetLastRoundedCorner(false)

        val relativeLinksCard = RelativeLinksCard(requireContext()).apply {
            relativeLinks.forEach { addLink(it.title, it.onClick) }
        }

        var bottomDummyIndex = -1
        for (i in 0 until preferenceCount) {
            if (getPreference(i) is BottomDummyPreferenceCategory) { bottomDummyIndex = i; break }
        }

        val anchorIndex = if (bottomDummyIndex >= 0) bottomDummyIndex else preferenceCount

        val addTopInset = if (anchorIndex - 1 > 0) {
            getPreference(anchorIndex - 1) !is InsetPreferenceCategory
        } else true

        if (bottomDummyIndex >= 0) {
            val bottomDummy = getPreference(bottomDummyIndex) as BottomDummyPreferenceCategory

            // Preferences are inserted by binary search on order; derive orders that place
            // the card between the content and the bottom dummy without tie collisions.
            val gapNeeded = if (addTopInset) 2 else 1
            val firstOrder = if (anchorIndex > 0) {
                getPreference(anchorIndex - 1).order + 1
            } else bottomDummy.order - gapNeeded
            val cardOrder = firstOrder + gapNeeded - 1

            if (bottomDummy.order <= cardOrder) {
                bottomDummy.order = cardOrder + 1
            }

            if (addTopInset) {
                addPreference(
                    InsetPreferenceCategory(context).apply {
                        order = firstOrder
                        seslSetSubheaderRoundedBackground(ROUNDED_CORNER_BOTTOM_LEFT or ROUNDED_CORNER_BOTTOM_RIGHT)
                    }
                )
            }

            addPreference(
                LayoutPreference(context, relativeLinksCard).apply {
                    setViewId(R.id.relative_links_card_preference)
                    order = cardOrder
                }
            )
        } else {
            if (addTopInset) {
                addPreference(
                    InsetPreferenceCategory(context).apply {
                        seslSetSubheaderRoundedBackground(ROUNDED_CORNER_BOTTOM_LEFT or ROUNDED_CORNER_BOTTOM_RIGHT)
                    }
                )
            }

            addPreference(
                LayoutPreference(context, relativeLinksCard).apply {
                    setViewId(R.id.relative_links_card_preference)
                }
            )
        }
        return relativeLinksCard
    }
}


/**
 * Returns the [RelativeLinksCard] added to this fragment's preference screen, or null if there is none.
 *
 * Searches the screen and its direct preference groups, starting from the bottom.
 */
fun PreferenceFragmentCompat.getRelativeLinksCard(): RelativeLinksCard? {
    preferenceScreen?.apply {
        if (preferenceCount < 1) return null
        for (i in preferenceCount - 1 downTo 0) {
            when (val pref = getPreference(i)) {
                is LayoutPreference -> {
                    (pref.getView() as? RelativeLinksCard)?.let { return it }
                }
                is PreferenceGroup -> {
                    if (pref.preferenceCount < 1) continue
                    for (j in pref.preferenceCount - 1 downTo 0) {
                        when (val p = pref.getPreference(j)) {
                            is LayoutPreference -> {
                                (p.getView() as? RelativeLinksCard)?.let { return it }
                            }
                        }
                    }
                }
            }
        }
    }
    return null
}

/**
 * Removes the [RelativeLinksCard] from this fragment's preference screen, if present.
 *
 * @param removeTopInset Also remove the [InsetPreferenceCategory] directly above the card.
 */
@JvmOverloads
fun PreferenceFragmentCompat.removeRelativeLinksCard(removeTopInset: Boolean = false) {
    fun removeRecursively(group: PreferenceGroup) {
        for (i in group.preferenceCount - 1 downTo 0) {
            val pref = group.getPreference(i)
            when {
                pref is LayoutPreference && pref.getView() is RelativeLinksCard -> {
                    group.removePreference(pref)
                    if (removeTopInset && i > 0) {
                        val previousPref = group.getPreference(i - 1)
                        if (previousPref is InsetPreferenceCategory) {
                            group.removePreference(previousPref)
                        }
                    }
                    return
                }
                pref is PreferenceGroup -> {
                    removeRecursively(pref)
                }
            }
        }
    }
    preferenceScreen?.let { removeRecursively(it) }
    listView!!.seslSetLastRoundedCorner(true)
}
