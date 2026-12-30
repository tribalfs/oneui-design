package dev.oneuiproject.oneui.preference

import com.android.tools.lint.checks.infrastructure.LintDetectorTest
import com.android.tools.lint.detector.api.Detector
import com.android.tools.lint.detector.api.Issue

class DataStorePreferenceMigrationDetectorTest : LintDetectorTest() {
    override fun getDetector(): Detector = DataStorePreferenceMigrationDetector()
    override fun getIssues(): List<Issue> = listOf(DataStorePreferenceMigrationDetector.ISSUE)

    private val fragment = java("""
        package androidx.preference;
        public abstract class PreferenceFragmentCompat {
            public void onCreate(Object state) {}
            public void onViewCreated(Object view, Object state) {}
            public void onCreatePreferences(Object state, String root) {}
            public void setPreferencesFromResource(int resource, String root) {}
            public <T> T findPreference(String key) { return null; }
        }
    """).indented()
    // Keep the legacy callback overridable so lint can diagnose pre-migration source
    // without the compiler rejecting the fixture first.
    private val datastoreFragment = java("""
        package dev.oneuiproject.oneui.preference.app;
        public abstract class DataStorePreferenceFragment extends androidx.preference.PreferenceFragmentCompat {
            protected abstract void onCreatePreferencesLoaded(Object state, String root);
        }
    """).indented()

    fun testOldCallback() {
        lint().files(fragment, datastoreFragment, kotlin("""
            package test
            import dev.oneuiproject.oneui.preference.app.DataStorePreferenceFragment
            abstract class Settings : DataStorePreferenceFragment() {
                override fun onCreatePreferences(state: Any?, root: String?) {
                    super.onCreatePreferences(state, root)
                    setPreferencesFromResource(1, root)
                }
            }
        """).indented()).allowMissingSdk().run().expectErrorCount(1)
    }

    fun testEarlySetupThroughHelperAndIndirectSubclass() {
        lint().files(fragment, datastoreFragment, kotlin("""
            package test
            import dev.oneuiproject.oneui.preference.app.DataStorePreferenceFragment
            abstract class BaseSettings : DataStorePreferenceFragment()
            abstract class Settings : BaseSettings() {
                override fun onCreate(state: Any?) {
                    super.onCreate(state)
                    initPreferences()
                }
                private fun initPreferences() {
                    findPreference<Any>("theme")
                }
                override fun onViewCreated(view: Any?, state: Any?) {
                    setPreferencesFromResource(1, null)
                }
            }
        """).indented()).allowMissingSdk().run().expectErrorCount(2)
    }

    fun testMigratedAndUnrelatedFragments() {
        lint().files(fragment, datastoreFragment, kotlin("""
            package test
            import dev.oneuiproject.oneui.preference.app.DataStorePreferenceFragment
            class Settings : DataStorePreferenceFragment() {
                override fun onCreatePreferencesLoaded(state: Any?, root: String?) {
                    setPreferencesFromResource(1, root)
                    initPreferences()
                }
                private fun initPreferences() { findPreference<Any>("theme") }
                override fun onCreate(state: Any?) {
                    super.onCreate(state)
                    Other().findPreference<Any>("other")
                }
            }
            class Other : androidx.preference.PreferenceFragmentCompat() {
                override fun onCreatePreferences(state: Any?, root: String?) {
                    setPreferencesFromResource(1, root)
                }
            }
        """).indented()).allowMissingSdk().run().expectClean()
    }

    fun testSuppression() {
        lint().files(fragment, datastoreFragment, kotlin("""
            package test
            import dev.oneuiproject.oneui.preference.app.DataStorePreferenceFragment
            abstract class Settings : DataStorePreferenceFragment() {
                @Suppress("DataStorePreferenceMigration")
                override fun onCreate(state: Any?) { findPreference<Any>("theme") }
            }
        """).indented()).allowMissingSdk().run().expectClean()
    }

    fun testJavaConsumer() {
        lint().files(fragment, datastoreFragment, java("""
            package test;
            import dev.oneuiproject.oneui.preference.app.DataStorePreferenceFragment;
            public abstract class Settings extends DataStorePreferenceFragment {
                @Override public void onCreate(Object state) {
                    super.onCreate(state);
                    findPreference("theme");
                }
            }
        """).indented()).allowMissingSdk().run().expectErrorCount(1)
    }
}
