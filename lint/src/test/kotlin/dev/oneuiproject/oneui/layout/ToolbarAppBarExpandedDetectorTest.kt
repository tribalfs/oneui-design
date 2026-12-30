package dev.oneuiproject.oneui.layout

import com.android.tools.lint.checks.infrastructure.LintDetectorTest
import com.android.tools.lint.detector.api.Detector
import com.android.tools.lint.detector.api.Issue

class ToolbarAppBarExpandedDetectorTest : LintDetectorTest() {
    override fun getDetector(): Detector = ToolbarAppBarExpandedDetector()
    override fun getIssues(): List<Issue> = listOf(ToolbarAppBarExpandedDetector.ISSUE)

    private val appBarLayout = java("""
        package com.google.android.material.appbar;
        public class AppBarLayout {
            public void setExpanded(boolean expanded) {}
            public void setExpanded(boolean expanded, boolean animate) {}
        }
    """).indented()

    private val toolbarLayout = kotlin("""
        package dev.oneuiproject.oneui.layout
        import com.google.android.material.appbar.AppBarLayout
        open class ToolbarLayout {
            val appBarLayout: AppBarLayout = AppBarLayout()
            var isExpanded: Boolean = true
            fun setExpanded(expanded: Boolean, animate: Boolean) {}
        }
        open class DrawerLayout : ToolbarLayout()
    """).indented()

    private fun runWith(vararg files: com.android.tools.lint.checks.infrastructure.TestFile) =
        lint().files(appBarLayout, toolbarLayout, *files).allowMissingSdk().run()

    fun testKotlinCallOnToolbarAppBarIsFlaggedAndFixed() {
        runWith(kotlin("""
            package test.pkg
            import dev.oneuiproject.oneui.layout.DrawerLayout
            fun collapse(layout: DrawerLayout) {
                layout.appBarLayout.setExpanded(false, false)
                layout.appBarLayout.setExpanded(true)
            }
        """).indented())
            .expectWarningCount(2)
            .expectContains("UseToolbarLayoutSetExpanded")
            .expectFixDiffs("""
                Autofix for src/test/pkg/test.kt line 4: Call setExpanded on the ToolbarLayout:
                @@ -4 +4 @@
                -    layout.appBarLayout.setExpanded(false, false)
                +    layout.setExpanded(false, false)
                Autofix for src/test/pkg/test.kt line 5: Call setExpanded on the ToolbarLayout:
                @@ -5 +5 @@
                -    layout.appBarLayout.setExpanded(true)
                +    layout.isExpanded = true
            """)
    }

    fun testJavaGetterCallIsFlaggedAndFixed() {
        runWith(java("""
            package test.pkg;
            import dev.oneuiproject.oneui.layout.ToolbarLayout;
            class Use {
                void collapse(ToolbarLayout layout) {
                    layout.getAppBarLayout().setExpanded(false, true);
                }
            }
        """).indented())
            .expectWarningCount(1)
            .expectFixDiffs("""
                Autofix for src/test/pkg/Use.java line 5: Call setExpanded on the ToolbarLayout:
                @@ -5 +5 @@
                -        layout.getAppBarLayout().setExpanded(false, true);
                +        layout.setExpanded(false, true);
            """)
    }

    fun testAppBarHeldInLocalIsFlaggedWithoutFix() {
        runWith(kotlin("""
            package test.pkg
            import dev.oneuiproject.oneui.layout.ToolbarLayout
            fun collapse(layout: ToolbarLayout) {
                val appBar = layout.appBarLayout
                appBar.setExpanded(false, false)
            }
        """).indented())
            .expectWarningCount(1)
            .expectFixDiffs("")
    }

    fun testToolbarLayoutApiAndUnrelatedAppBarAreClean() {
        runWith(kotlin("""
            package test.pkg
            import com.google.android.material.appbar.AppBarLayout
            import dev.oneuiproject.oneui.layout.ToolbarLayout
            fun collapse(layout: ToolbarLayout, standalone: AppBarLayout) {
                layout.setExpanded(false, true)
                layout.isExpanded = false
                standalone.setExpanded(false, false)
            }
        """).indented())
            .expectClean()
    }

    fun testLibraryInternalsAreNotFlagged() {
        runWith(kotlin("""
            package dev.oneuiproject.oneui.layout.internal.controller
            import dev.oneuiproject.oneui.layout.ToolbarLayout
            fun restore(layout: ToolbarLayout) {
                layout.appBarLayout.setExpanded(false, false)
            }
        """).indented())
            .expectClean()
    }
}
