package dev.oneuiproject.oneui.preference

import com.android.tools.lint.checks.infrastructure.LintDetectorTest
import com.android.tools.lint.detector.api.Detector
import com.android.tools.lint.detector.api.Issue

class PreferenceKeyDetectorTest : LintDetectorTest() {
    override fun getDetector(): Detector = PreferenceKeyDetector()
    override fun getIssues(): List<Issue> = listOf(
        PreferenceKeyDetector.ISSUE_KEY_NOT_FOUND,
        PreferenceKeyDetector.ISSUE_TYPE_MISMATCH
    )

    private val preference = java("""
        package androidx.preference;
        public class Preference {}
    """).indented()

    private val fragment = java("""
        package androidx.preference;
        public abstract class PreferenceFragmentCompat {
            public void onCreatePreferences(Object state, String root) {}
            public void addPreferencesFromResource(int resource) {}
            public void setPreferencesFromResource(int resource, String root) {}
            public <T> T findPreference(String key) { return null; }
        }
    """).indented()

    private val horizontalRadioPreference = java("""
        package dev.oneuiproject.oneui.preference;
        public class HorizontalRadioPreference extends androidx.preference.Preference {}
    """).indented()

    private val switchPreferenceCompat = java("""
        package androidx.preference;
        public class SwitchPreferenceCompat extends Preference {}
    """).indented()

    private val prefsXml = xml(
        "res/xml/app_preferences.xml",
        """
        <?xml version="1.0" encoding="utf-8"?>
        <PreferenceScreen xmlns:android="http://schemas.android.com/apk/res/android">
            <dev.oneuiproject.oneui.preference.HorizontalRadioPreference
                android:key="darkMode" />
            <SwitchPreferenceCompat
                android:key="darkModeAuto" />
        </PreferenceScreen>
        """
    ).indented()

    private val rClass = java("""
        package test;
        public final class R {
            public static final class xml {
                public static final int app_preferences = 0x7f010000;
            }
        }
    """).indented()

    private fun settings(
        keyExpr: String,
        keyValue: String = "darkMode",
        type: String = "HorizontalRadioPreference",
        extraImport: String? = null
    ) = kotlin(
        """
        package test
        import androidx.preference.PreferenceFragmentCompat
        import dev.oneuiproject.oneui.preference.HorizontalRadioPreference
        ${extraImport ?: ""}

        class PrefKey(val name: String)
        fun stringPreferencesKey(name: String): PrefKey = PrefKey(name)

        class SettingsRepo {
            companion object {
                private const val PREF_DARK_MODE = "$keyValue"
                val darkModePrefKey = stringPreferencesKey(PREF_DARK_MODE)
            }
        }

        class Settings : PreferenceFragmentCompat() {
            override fun onCreatePreferences(state: Any?, root: String?) {
                setPreferencesFromResource(R.xml.app_preferences, root)
                findPreference<$type>($keyExpr)?.let { }
            }
        }
        """
    ).indented()

    private val baseFiles = arrayOf(preference, fragment, horizontalRadioPreference, rClass, prefsXml)

    // Regression guard: literal keys keep resolving as before.
    fun testLiteralKeyFoundIsClean() {
        lint().files(*baseFiles, settings("\"darkMode\""))
            .allowMissingSdk()
            .run()
            .expectClean()
    }

    fun testLiteralKeyMissingIsReported() {
        lint().files(*baseFiles, settings("\"nope\""))
            .allowMissingSdk()
            .run()
            .expectErrorCount(1)
    }

    // Previously missed cases: findPreference<...>(darkModePrefKey.name) silently skipped.
    fun testMissingKeyBehindStaticImportedPreferencesKeyNameIsReported() {
        lint().files(
            *baseFiles,
            settings(
                "darkModePrefKey.name",
                keyValue = "doesNotExist",
                extraImport = "import test.SettingsRepo.Companion.darkModePrefKey"
            )
        )
            .allowMissingSdk()
            .run()
            .expectErrorCount(1)
    }

    fun testMissingKeyBehindQualifiedPreferencesKeyNameIsReported() {
        lint().files(*baseFiles, settings("SettingsRepo.darkModePrefKey.name", keyValue = "doesNotExist"))
            .allowMissingSdk()
            .run()
            .expectErrorCount(1)
    }

    fun testExistingKeyBehindPreferencesKeyNameIsClean() {
        lint().files(*baseFiles, settings("SettingsRepo.darkModePrefKey.name"))
            .allowMissingSdk()
            .run()
            .expectClean()
    }

    fun testTypeMismatchBehindPreferencesKeyNameIsReported() {
        lint().files(
            *baseFiles, switchPreferenceCompat,
            settings(
                "SettingsRepo.darkModePrefKey.name",
                type = "SwitchPreferenceCompat",
                extraImport = "import androidx.preference.SwitchPreferenceCompat"
            )
        )
            .allowMissingSdk()
            .run()
            .expectErrorCount(1)
    }

    // Mirrors the sample-app pattern where the key constant lives in a repository companion.
    fun testResolutionFollowsConstantIndirection() {
        lint().files(
            *baseFiles,
            settings("SettingsRepo.darkModePrefKey.name", keyValue = "darkMode")
        )
            .allowMissingSdk()
            .run()
            .expectClean()
    }
    private fun screen(body: String) = kotlin("""
        package test
        import androidx.preference.PreferenceFragmentCompat
        import androidx.preference.Preference
        import dev.oneuiproject.oneui.preference.HorizontalRadioPreference
        class Settings : PreferenceFragmentCompat() {
            override fun onCreatePreferences(state: Any?, root: String?) {
                $body
            }
        }
    """).indented()

    fun testMultipleXmlFiles() {
        val resources = java("""
            package test;
            public final class R { public static final class xml {
                public static final int app_preferences = 1;
                public static final int extra = 2;
            }}
        """).indented()
        val extra = xml("res/xml/extra.xml", """
            <PreferenceScreen xmlns:android="http://schemas.android.com/apk/res/android">
                <Preference android:key="extra" />
            </PreferenceScreen>
        """).indented()
        lint().files(preference, fragment, horizontalRadioPreference, resources, prefsXml, extra,
            screen("""
                setPreferencesFromResource(test.R.xml.app_preferences, root)
                addPreferencesFromResource(R.xml.extra)
                findPreference<Preference>("extra")
                findPreference<HorizontalRadioPreference>("darkMode")
            """))
            .allowMissingSdk().run().expectClean()
    }

    fun testCustomTypesAndKnownShortNameCollision() {
        val custom = java("""
            package custom;
            public class HorizontalRadioPreference extends androidx.preference.Preference {}
        """).indented()
        val customXml = xml("res/xml/app_preferences.xml", """
            <PreferenceScreen xmlns:android="http://schemas.android.com/apk/res/android">
                <custom.HorizontalRadioPreference android:key="custom" />
            </PreferenceScreen>
        """).indented()
        lint().files(preference, fragment, horizontalRadioPreference, custom, rClass, customXml,
            screen("""
                setPreferencesFromResource(R.xml.app_preferences, root)
                findPreference<custom.HorizontalRadioPreference>("custom")
                findPreference<Preference>("custom")
                findPreference<HorizontalRadioPreference>("custom")
            """))
            .allowMissingSdk().run().expectErrorCount(1)
    }

    fun testAppKeysAndStringResources() {
        val keys = xml("res/xml/app_preferences.xml", """
            <PreferenceScreen xmlns:android="http://schemas.android.com/apk/res/android"
                xmlns:app="http://schemas.android.com/apk/res-auto">
                <Preference app:key="appKey" />
                <Preference android:key="@string/preference_key" />
                <Preference app:key="takesPrecedence" android:key="ignored" />
            </PreferenceScreen>
        """).indented()
        val strings = xml("res/values/strings.xml", """
            <resources><string name="preference_key">resourceKey</string></resources>
        """).indented()
        lint().files(preference, fragment, horizontalRadioPreference, rClass, keys, strings,
            screen("""
                setPreferencesFromResource(R.xml.app_preferences, root)
                findPreference<Preference>("appKey")
                findPreference<Preference>("resourceKey")
                findPreference<Preference>("takesPrecedence")
                findPreference<Preference>("missing")
            """))
            .allowMissingSdk().run().expectErrorCount(1)
    }

    fun testUnresolvedXmlKeyDoesNotReportMissingKey() {
        val keys = xml("res/xml/app_preferences.xml", """
            <PreferenceScreen xmlns:android="http://schemas.android.com/apk/res/android">
                <Preference android:key="?attr/dynamicKey" />
            </PreferenceScreen>
        """).indented()
        lint().files(preference, fragment, horizontalRadioPreference, rClass, keys,
            screen("""
                setPreferencesFromResource(R.xml.app_preferences, root)
                findPreference<Preference>("possiblyDynamic")
            """))
            .allowMissingSdk().run().expectClean()
    }

}
