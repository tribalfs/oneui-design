package dev.oneuiproject.oneui.preference.core

/**
 * Declares a string-set-typed [value] property.
 *
 * Used by [dev.oneuiproject.oneui.preference.app.DataStorePreferenceFragment] to
 * type-safely persist values observed from a DataStore into the matching
 * [androidx.preference.MultiSelectListPreference] type.
 */
interface StringSetSetter {
    /** The preference value. Setting it updates the preference. */
    var value: Set<String>
}