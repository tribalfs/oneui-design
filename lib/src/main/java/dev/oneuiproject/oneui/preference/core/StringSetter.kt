package dev.oneuiproject.oneui.preference.core

/**
 * Declares a string-typed [value] property.
 *
 * Used by [dev.oneuiproject.oneui.preference.app.DataStorePreferenceFragment] to
 * type-safely persist values observed from a DataStore into the matching
 * [androidx.preference.Preference] type.
 */
interface StringSetter {
    /** The preference value. Setting it updates the preference. */
    var value: String
}