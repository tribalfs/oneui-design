package dev.oneuiproject.oneui.widget

import com.android.tools.lint.checks.infrastructure.LintDetectorTest

class TabPagerMediatorDetectorTest : LintDetectorTest() {
    override fun getDetector() = TabPagerMediatorDetector()
    override fun getIssues() = listOf(TabPagerMediatorDetector.ISSUE)

    private val tabs = java("""
        package com.google.android.material.tabs;
        public class TabLayout {}
    """).indented()

    private val pager = java("""
        package androidx.viewpager2.widget;
        public class ViewPager2 {}
    """).indented()

    private val materialMediator = java("""
        package com.google.android.material.tabs;
        import androidx.viewpager2.widget.ViewPager2;
        public class TabLayoutMediator {
            public interface TabConfigurationStrategy { void configureTab(Object tab, int position); }
            public TabLayoutMediator(TabLayout tabs, ViewPager2 pager, TabConfigurationStrategy strategy) {}
            public TabLayoutMediator(TabLayout tabs, ViewPager2 pager, boolean autoRefresh,
                boolean smoothScroll, TabConfigurationStrategy strategy) {}
            public void attach() {}
        }
    """).indented()

    private val baseFiles = arrayOf(tabs, pager, materialMediator)

    fun testKotlinConstructorOverloadsInSampleNamespace() {
        lint().files(*baseFiles, kotlin("""
            package dev.oneuiproject.oneuiexample
            import com.google.android.material.tabs.TabLayout
            import com.google.android.material.tabs.TabLayoutMediator
            import androidx.viewpager2.widget.ViewPager2
            fun connect(tabs: TabLayout, pager: ViewPager2) {
                TabLayoutMediator(tabs, pager) { _, _ -> }.attach()
                TabLayoutMediator(tabs, pager, true, false) { _, _ -> }.attach()
            }
        """).indented()).allowMissingSdk().run().expectWarningCount(2)
    }

    fun testAliasedKotlinConstructor() {
        lint().files(*baseFiles, kotlin("""
            package test
            import com.google.android.material.tabs.TabLayout
            import com.google.android.material.tabs.TabLayoutMediator as MaterialMediator
            import androidx.viewpager2.widget.ViewPager2
            fun connect(tabs: TabLayout, pager: ViewPager2) = MaterialMediator(tabs, pager) { _, _ -> }
        """).indented()).allowMissingSdk().run().expectWarningCount(1)
    }

    fun testFullyQualifiedJavaConstructor() {
        lint().files(*baseFiles, java("""
            package test;
            import com.google.android.material.tabs.TabLayout;
            import androidx.viewpager2.widget.ViewPager2;
            public class Screen {
                void connect(TabLayout tabs, ViewPager2 pager) {
                    new com.google.android.material.tabs.TabLayoutMediator(tabs, pager,
                        (tab, position) -> {}).attach();
                }
            }
        """).indented()).allowMissingSdk().run().expectWarningCount(1)
    }

    fun testOneUiMediatorIsClean() {
        val oneuiMediator = java("""
            package dev.oneuiproject.oneui.utils;
            import com.google.android.material.tabs.TabLayout;
            import com.google.android.material.tabs.TabLayoutMediator.TabConfigurationStrategy;
            import androidx.viewpager2.widget.ViewPager2;
            public class TabPagerMediator {
                public TabPagerMediator(Object owner, TabLayout tabs, ViewPager2 pager,
                    TabConfigurationStrategy strategy) {}
            }
        """).indented()
        lint().files(*baseFiles, oneuiMediator, kotlin("""
            package test
            import dev.oneuiproject.oneui.utils.TabPagerMediator
            import com.google.android.material.tabs.TabLayout
            import androidx.viewpager2.widget.ViewPager2
            fun connect(owner: Any, tabs: TabLayout, pager: ViewPager2) =
                TabPagerMediator(owner, tabs, pager) { _, _ -> }
        """).indented()).allowMissingSdk().run().expectClean()
    }

    fun testUnrelatedClassAndMaterialTypeReferencesAreClean() {
        lint().files(*baseFiles, kotlin("""
            package test
            class TabLayoutMediator
            val unrelated = TabLayoutMediator()
            fun existing(mediator: com.google.android.material.tabs.TabLayoutMediator) {
                mediator.attach()
            }
        """).indented()).allowMissingSdk().run().expectClean()
    }

    fun testOnlyLibraryWrapperImplementationIsExcluded() {
        lint().files(*baseFiles, kotlin("""
            package dev.oneuiproject.oneui.utils
            import com.google.android.material.tabs.TabLayout
            import com.google.android.material.tabs.TabLayoutMediator
            import androidx.viewpager2.widget.ViewPager2
            class TabPagerMediator(tabs: TabLayout, pager: ViewPager2) {
                private val delegate = TabLayoutMediator(tabs, pager) { _, _ -> }
                class Nested(tabs: TabLayout, pager: ViewPager2) {
                    private val delegate = TabLayoutMediator(tabs, pager) { _, _ -> }
                }
            }
            fun consumer(tabs: TabLayout, pager: ViewPager2) = TabLayoutMediator(tabs, pager) { _, _ -> }
        """).indented()).allowMissingSdk().run().expectWarningCount(1)
    }

    fun testWarningCanBeSuppressed() {
        lint().files(*baseFiles, kotlin("""
            package test
            import com.google.android.material.tabs.TabLayout
            import com.google.android.material.tabs.TabLayoutMediator
            import androidx.viewpager2.widget.ViewPager2
            @Suppress("UseTabPagerMediator")
            fun connect(tabs: TabLayout, pager: ViewPager2) = TabLayoutMediator(tabs, pager) { _, _ -> }
        """).indented()).allowMissingSdk().run().expectClean()
    }
}
