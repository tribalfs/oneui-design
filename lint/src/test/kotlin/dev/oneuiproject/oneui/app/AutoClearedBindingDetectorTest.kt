package dev.oneuiproject.oneui.app

import com.android.tools.lint.checks.infrastructure.LintDetectorTest

class AutoClearedBindingDetectorTest : LintDetectorTest() {
    override fun getDetector() = AutoClearedBindingDetector()
    override fun getIssues() = listOf(AutoClearedBindingDetector.ISSUE)

    private val fragment = java("""
        package androidx.fragment.app;
        public class Fragment {
            public void onDestroyView() {}
            public void onStart() {}
        }
    """).indented()

    private val delegate = kotlin("""
        package dev.oneuiproject.oneui.ktx
        import androidx.fragment.app.Fragment
        import kotlin.properties.ReadOnlyProperty
        fun <T> Fragment.autoCleared(initializer: () -> T): ReadOnlyProperty<Fragment, T> =
            ReadOnlyProperty { _, _ -> initializer() }
    """).indented()

    private fun screen(body: String, imports: String = "import dev.oneuiproject.oneui.ktx.autoCleared") = kotlin("""
        package test
        import androidx.fragment.app.Fragment
        $imports
        open class BaseFragment : Fragment() {
            protected val binding by autoCleared { "view" }
        }
        class Screen : BaseFragment() {
            private val views by autoCleared { "view" }
            $body
        }
    """).indented()

    fun testAccessBeforeAndAfterSuperAndInLambda() {
        lint().files(fragment, delegate, screen("""
            override fun onDestroyView() {
                println(binding)
                super.onDestroyView()
                println(this.views)
                run { println(views) }
            }
        """)).allowMissingSdk().run().expectErrorCount(3)
    }

    fun testAliasedImport() {
        lint().files(fragment, delegate, kotlin("""
            package test
            import androidx.fragment.app.Fragment
            import dev.oneuiproject.oneui.ktx.autoCleared as cleared
            class Screen : Fragment() {
                private val binding by cleared { "view" }
                override fun onDestroyView() { println(binding) }
            }
        """).indented()).allowMissingSdk().run().expectErrorCount(1)
    }

    fun testOtherLifecycleAndShadowedLocalAreClean() {
        lint().files(fragment, delegate, screen("""
            override fun onStart() { println(binding); println(views) }
            override fun onDestroyView() {
                val binding = "local"
                println(binding)
                super.onDestroyView()
            }
        """)).allowMissingSdk().run().expectClean()
    }

    fun testOrdinaryPropertyAndUnrelatedDelegateAreClean() {
        lint().files(fragment, kotlin("""
            package test
            import androidx.fragment.app.Fragment
            import kotlin.properties.ReadOnlyProperty
            fun <T> Fragment.autoCleared(initializer: () -> T): ReadOnlyProperty<Fragment, T> =
                ReadOnlyProperty { _, _ -> initializer() }
            class Screen : Fragment() {
                private val binding = "view"
                private val views by autoCleared { "view" }
                override fun onDestroyView() { println(binding); println(views) }
            }
        """).indented()).allowMissingSdk().run().expectClean()
    }
}
