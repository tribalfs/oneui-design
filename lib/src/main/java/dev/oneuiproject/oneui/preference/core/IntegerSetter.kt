package dev.oneuiproject.oneui.preference.core

/**
 * Declares an int-typed [value] property.
 *
 * Used by [dev.oneuiproject.oneui.preference.app.DataStorePreferenceFragment] to
 * type-safely persist values observed from a DataStore into the matching
 * [androidx.preference.Preference] type.
 */
interface IntegerSetter {
    /** The preference value. Setting it updates the preference. */
    var value: Int
}