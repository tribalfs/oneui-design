package dev.oneuiproject.oneui.widget

import com.android.tools.lint.checks.infrastructure.LintDetectorTest
import com.android.tools.lint.checks.infrastructure.TestFile
import com.android.tools.lint.detector.api.Detector
import com.android.tools.lint.detector.api.Issue

class BottomTabLayoutTabsEnabledDetectorTest : LintDetectorTest() {
    override fun getDetector(): Detector = BottomTabLayoutTabsEnabledDetector()
    override fun getIssues(): List<Issue> = listOf(BottomTabLayoutTabsEnabledDetector.ISSUE)

    private val activity = java("""
        package android.app;
        public class Activity {
            public <T extends android.view.View> T findViewById(int id) { return null; }
        }
    """).indented()

    private val view = java("""
        package android.view;
        public class View {}
    """).indented()

    private val tabLayout = java("""
        package com.google.android.material.tabs;
        public class TabLayout extends android.view.View {}
    """).indented()

    private val widgets = kotlin("""
        package dev.oneuiproject.oneui.widget
        import com.google.android.material.tabs.TabLayout
        class BottomTabLayout : TabLayout() {
            fun setItemEnabled(itemId: Int, enabled: Boolean) {}
        }
        open class RoundedTabLayout : TabLayout()
    """).indented()

    private val ktx = kotlin("src/dev/oneuiproject/oneui/ktx/TabLayout.kt", """
        package dev.oneuiproject.oneui.ktx
        import com.google.android.material.tabs.TabLayout
        inline fun <T : TabLayout> T.setTabsEnabled(enabled: Boolean, vararg tabIndex: Int) {}
    """).indented()

    private fun runWith(vararg files: TestFile) =
        lint().files(activity, view, tabLayout, widgets, ktx, *files).allowMissingSdk().run()

    fun testKotlinCallsWithReceiverAreErrors() {
        runWith(kotlin("""
            package test.pkg
            import com.google.android.material.tabs.TabLayout
            import dev.oneuiproject.oneui.ktx.setTabsEnabled
            import dev.oneuiproject.oneui.widget.BottomTabLayout
            fun disable(tabs: BottomTabLayout, maybe: BottomTabLayout?, base: TabLayout) {
                tabs.setTabsEnabled(false)
                tabs.setTabsEnabled(true, 0, 2)
                maybe?.setTabsEnabled(false)
                maybe!!.setTabsEnabled(false)
                (base as BottomTabLayout).setTabsEnabled(false)
            }
        """).indented())
            .expectErrorCount(5)
            .expectContains("BottomTabLayoutSetTabsEnabled")
    }

    fun testKotlinCallsInScopeFunctionsAreErrors() {
        runWith(kotlin("""
            package test.pkg
            import dev.oneuiproject.oneui.ktx.setTabsEnabled
            import dev.oneuiproject.oneui.widget.BottomTabLayout
            fun disable(tabs: BottomTabLayout) {
                tabs.apply { setTabsEnabled(false) }
                with(tabs) { setTabsEnabled(false) }
                tabs.let { it.setTabsEnabled(false) }
            }
            fun BottomTabLayout.disableAll() = setTabsEnabled(false)
        """).indented())
            .expectErrorCount(4)
    }

    fun testFindViewByIdAndPropertiesAreErrors() {
        runWith(kotlin("""
            package test.pkg
            import android.app.Activity
            import dev.oneuiproject.oneui.ktx.setTabsEnabled
            import dev.oneuiproject.oneui.widget.BottomTabLayout
            class Binding { val bottomTab: BottomTabLayout = BottomTabLayout() }
            class Main : Activity() {
                private val binding by lazy { Binding() }
                private lateinit var tabs: BottomTabLayout
                fun disable() {
                    findViewById<BottomTabLayout>(1).setTabsEnabled(false)
                    val found = findViewById<BottomTabLayout>(1)
                    found.setTabsEnabled(false)
                    binding.bottomTab.setTabsEnabled(false)
                    tabs.setTabsEnabled(false)
                }
            }
        """).indented())
            .expectErrorCount(4)
    }

    fun testJavaCallsAreErrors() {
        runWith(java("""
            package test.pkg;
            import dev.oneuiproject.oneui.ktx.TabLayoutKt;
            import dev.oneuiproject.oneui.widget.BottomTabLayout;
            class Use {
                void disable(BottomTabLayout tabs) {
                    TabLayoutKt.setTabsEnabled(tabs, false);
                    TabLayoutKt.setTabsEnabled(tabs, false, 1, 2);
                }
            }
        """).indented())
            .expectErrorCount(2)
    }

    fun testOtherTabLayoutsAreClean() {
        runWith(
            kotlin("""
                package test.pkg
                import com.google.android.material.tabs.TabLayout
                import dev.oneuiproject.oneui.ktx.setTabsEnabled
                import dev.oneuiproject.oneui.widget.BottomTabLayout
                import dev.oneuiproject.oneui.widget.RoundedTabLayout
                fun disable(tabs: TabLayout, rounded: RoundedTabLayout, bottom: BottomTabLayout) {
                    tabs.setTabsEnabled(false)
                    bottom.apply { rounded.setTabsEnabled(false) }
                    bottom.apply { rounded.apply { setTabsEnabled(false) } }
                }
            """).indented(),
            java("""
                package test.pkg;
                import dev.oneuiproject.oneui.ktx.TabLayoutKt;
                import dev.oneuiproject.oneui.widget.RoundedTabLayout;
                class Use {
                    void disable(RoundedTabLayout tabs) { TabLayoutKt.setTabsEnabled(tabs, false); }
                }
            """).indented()
        ).expectClean()
    }

    fun testSetItemEnabledAndOtherFunctionsAreClean() {
        runWith(kotlin("""
            package test.pkg
            import dev.oneuiproject.oneui.widget.BottomTabLayout
            fun BottomTabLayout.setTabsEnabled(enabled: Boolean) = setItemEnabled(1, enabled)
            fun disable(tabs: BottomTabLayout) {
                tabs.setItemEnabled(1, false)
                tabs.setTabsEnabled(false)
            }
        """).indented())
            .expectClean()
    }
}
