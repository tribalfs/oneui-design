package dev.oneuiproject.oneui.ktx

import com.android.tools.lint.checks.infrastructure.LintDetectorTest
import com.android.tools.lint.detector.api.Detector
import com.android.tools.lint.detector.api.Issue

class ViewStubCastDetectorTest : LintDetectorTest() {
    override fun getDetector(): Detector = ViewStubCastDetector()
    override fun getIssues(): List<Issue> =
        listOf(ViewStubCastDetector.ISSUE, ViewStubCastDetector.ISSUE_USE_AS_INFLATED)

    private val view = java("""
        package android.view;
        public class View {}
    """).indented()

    private val viewStub = java("""
        package android.view;
        public class ViewStub extends View {
            public View inflate() { return null; }
        }
    """).indented()

    private val textView = java("""
        package android.widget;
        public class TextView extends android.view.View {}
    """).indented()

    private val button = java("""
        package android.widget;
        public class Button extends TextView {}
    """).indented()

    private val editText = java("""
        package android.widget;
        public class EditText extends TextView {}
    """).indented()

    private val viewBinding = java("""
        package androidx.viewbinding;
        public interface ViewBinding {
            android.view.View getRoot();
        }
    """).indented()

    private val asInflated = kotlin("""
        package dev.oneuiproject.oneui.ktx
        import android.view.View
        import android.view.ViewStub
        inline fun <T : View> ViewStub.asInflated(): T {
            @Suppress("UNCHECKED_CAST")
            return inflate() as T
        }
    """).indented()

    private val activityMainBinding = java("""
        package test;
        public final class ActivityMainBinding implements androidx.viewbinding.ViewBinding {
            public final android.view.ViewStub contentStub;
            private final android.view.View root;
            public ActivityMainBinding(android.view.View root, android.view.ViewStub contentStub) {
                this.root = root;
                this.contentStub = contentStub;
            }
            @Override public android.view.View getRoot() { return root; }
        }
    """).indented()

    private val stublessMainBinding = java("""
        package test;
        public final class ActivityStublessBinding implements androidx.viewbinding.ViewBinding {
            public final android.view.ViewStub lazyStub;
            private final android.view.View root;
            public ActivityStublessBinding(android.view.View root, android.view.ViewStub lazyStub) {
                this.root = root;
                this.lazyStub = lazyStub;
            }
            @Override public android.view.View getRoot() { return root; }
        }
    """).indented()

    private val rClass = java("""
        package test;
        public final class R {
            public static final class id {
                public static final int content_stub = 0x7f010000;
            }
        }
    """).indented()

    private val findViewBase = java("""
        package test;
        public class FindViewBase {
            public <T extends android.view.View> T findViewById(int id) { return null; }
        }
    """).indented()

    private val activityMain = xml("res/layout/activity_main.xml", """
        <?xml version="1.0" encoding="utf-8"?>
        <FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
            android:layout_width="match_parent" android:layout_height="match_parent">
            <ViewStub
                android:id="@+id/content_stub"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:layout="@layout/detail" />
        </FrameLayout>
    """).indented()

    private val detail = xml("res/layout/detail.xml", """
        <?xml version="1.0" encoding="utf-8"?>
        <Button xmlns:android="http://schemas.android.com/apk/res/android"
            android:layout_width="wrap_content" android:layout_height="wrap_content" />
    """).indented()

    private val activityStubless = xml("res/layout/activity_stubless.xml", """
        <?xml version="1.0" encoding="utf-8"?>
        <FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
            android:layout_width="match_parent" android:layout_height="match_parent">
            <ViewStub
                android:id="@+id/lazy_stub"
                android:layout_width="match_parent"
                android:layout_height="wrap_content" />
        </FrameLayout>
    """).indented()

    private val layouts = listOf(activityMain, detail)

    private fun bindingCall(castType: String) = kotlin("src/test/pkg/Stub.kt", """
        package test
        import dev.oneuiproject.oneui.ktx.asInflated
            import android.widget.*
        fun bind(binding: ActivityMainBinding) {
            val stub = binding.contentStub
            val view = stub.asInflated<$castType>()
        }
    """).indented()

    fun testMismatchedCastIsError() {
        lint().files(view, viewStub, textView, button, editText, viewBinding, asInflated,
            activityMainBinding, *layouts.toTypedArray(), bindingCall("EditText"))
            .allowMissingSdk().run()
            .expectErrorCount(1)
            .expectContains("android.widget.Button")
            .expectContains("asInflated<EditText>")
    }

    fun testExactMatchIsClean() {
        lint().files(view, viewStub, textView, button, editText, viewBinding, asInflated,
            activityMainBinding, *layouts.toTypedArray(), bindingCall("Button"))
            .allowMissingSdk().run().expectClean()
    }

    fun testSupertypeCastIsClean() {
        lint().files(view, viewStub, textView, button, editText, viewBinding, asInflated,
            activityMainBinding, *layouts.toTypedArray(), bindingCall("TextView"))
            .allowMissingSdk().run().expectClean()
    }

    fun testViewCastIsClean() {
        lint().files(view, viewStub, textView, button, editText, viewBinding, asInflated,
            activityMainBinding, *layouts.toTypedArray(), bindingCall("android.view.View"))
            .allowMissingSdk().run().expectClean()
    }

    fun testLocalVariableReceiverIsResolved() {
        lint().files(view, viewStub, textView, button, editText, viewBinding, asInflated,
            activityMainBinding, *layouts.toTypedArray(), bindingCall("EditText"))
            .allowMissingSdk().run().expectErrorCount(1)
    }

    fun testFindViewByIdMismatchIsError() {
        val source = kotlin("""
            package test
            import dev.oneuiproject.oneui.ktx.asInflated
            import android.widget.*
            class Main : FindViewBase() {
                fun inflateStub() = findViewById<android.view.ViewStub>(R.id.content_stub)!!
                    .asInflated<EditText>()
            }
        """).indented()
        lint().files(view, viewStub, textView, button, editText, asInflated, rClass, findViewBase,
            *layouts.toTypedArray(), source)
            .allowMissingSdk().run()
            .expectErrorCount(1)
            .expectContains("android.widget.Button")
    }

    fun testFindViewByIdMatchIsClean() {
        val source = kotlin("""
            package test
            import dev.oneuiproject.oneui.ktx.asInflated
            import android.widget.*
            class Main : FindViewBase() {
                fun inflateStub() = findViewById<android.view.ViewStub>(R.id.content_stub)!!
                    .asInflated<Button>()
            }
        """).indented()
        lint().files(view, viewStub, textView, button, editText, asInflated, rClass, findViewBase,
            *layouts.toTypedArray(), source)
            .allowMissingSdk().run().expectClean()
    }

    fun testProgrammaticLayoutResourceIsSkipped() {
        val source = kotlin("""
            package test
            import dev.oneuiproject.oneui.ktx.asInflated
            import android.widget.*
            fun bind(binding: ActivityStublessBinding) {
                binding.lazyStub.asInflated<EditText>()
            }
        """).indented()
        lint().files(view, viewStub, textView, button, editText, viewBinding, asInflated,
            stublessMainBinding, activityStubless, source)
            .allowMissingSdk().run().expectClean()
    }

    fun testSuppressionIsRespected() {
        val source = kotlin("""
            package test
            import dev.oneuiproject.oneui.ktx.asInflated
            import android.widget.*
            @Suppress("ViewStubCastTypeMismatch")
            fun bind(binding: ActivityMainBinding) {
                binding.contentStub.asInflated<EditText>()
            }
        """).indented()
        lint().files(view, viewStub, textView, button, editText, viewBinding, asInflated,
            activityMainBinding, *layouts.toTypedArray(), source)
            .allowMissingSdk().run().expectClean()
    }

    fun testJavaCallSiteMismatchIsError() {
        val source = java("""
            package test;
            import android.view.ViewStub;
            public class Caller {
                public void bind(ActivityMainBinding binding) {
                    android.widget.EditText v = dev.oneuiproject.oneui.ktx.ViewStubKt.<android.widget.EditText>asInflated(binding.contentStub);
                }
            }
        """).indented()
        lint().files(view, viewStub, textView, button, editText, viewBinding, asInflated,
            activityMainBinding, *layouts.toTypedArray(), source)
            .allowMissingSdk().run()
            .expectErrorCount(1)
    }

    fun testUnknownRootTagIsSkipped() {
        val customDetail = xml("res/layout/detail.xml", """
            <?xml version="1.0" encoding="utf-8"?>
            <UnknownView xmlns:android="http://schemas.android.com/apk/res/android"
                android:layout_width="wrap_content" android:layout_height="wrap_content" />
        """).indented()
        lint().files(view, viewStub, textView, button, editText, viewBinding, asInflated,
            activityMainBinding, activityMain, customDetail, bindingCall("EditText"))
            .allowMissingSdk().run().expectClean()
    }

    fun testCustomQualifiedRootTagIsChecked() {
        val customView = java("""
            package com.example;
            public class Special extends android.widget.TextView {}
        """).indented()
        val customDetail = xml("res/layout/detail.xml", """
            <?xml version="1.0" encoding="utf-8"?>
            <com.example.Special xmlns:android="http://schemas.android.com/apk/res/android"
                android:layout_width="wrap_content" android:layout_height="wrap_content" />
        """).indented()
        lint().files(view, viewStub, textView, button, editText, customView, viewBinding, asInflated,
            activityMainBinding, activityMain, customDetail, bindingCall("EditText"))
            .allowMissingSdk().run()
            .expectErrorCount(1)
            .expectContains("com.example.Special")
    }

    fun testFullyQualifiedStubTagIsMatched() {
        val fqnMain = xml("res/layout/activity_main.xml", """
            <?xml version="1.0" encoding="utf-8"?>
            <FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
                android:layout_width="match_parent" android:layout_height="match_parent">
                <android.view.ViewStub
                    android:id="@+id/content_stub"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:layout="@layout/detail" />
            </FrameLayout>
        """).indented()
        lint().files(view, viewStub, textView, button, editText, viewBinding, asInflated,
            activityMainBinding, fqnMain, detail, bindingCall("EditText"))
            .allowMissingSdk().run().expectErrorCount(1)
    }

    fun testQualifiedFindViewReceiverWithAlsoChain() {
        val container = java("""
            package android.view;
            public class ViewGroup extends View {
                public <T extends View> T findViewById(int id) { return null; }
            }
        """).indented()
        val source = kotlin("""
            package test
            import dev.oneuiproject.oneui.ktx.asInflated
            import android.widget.*
            class Host {
                private var container: android.view.ViewGroup? = null
                fun ensure(): TextView =
                    container!!.findViewById<android.view.ViewStub>(R.id.content_stub)
                        .asInflated<EditText>().also { v ->
                            v.setText("x")
                        }
            }
        """).indented()
        lint().files(view, viewStub, textView, button, editText, asInflated, rClass, container,
            *layouts.toTypedArray(), source)
            .allowMissingSdk().run()
            .expectErrorCount(1)
    }

    fun testBareInflateWarns() {
        val source = kotlin("src/test/pkg/Use.kt", """
            package test
            fun bind(binding: ActivityMainBinding) {
                val v = binding.contentStub.inflate()
            }
        """).indented()
        lint().files(view, viewStub, textView, button, editText, viewBinding, asInflated,
            activityMainBinding, *layouts.toTypedArray(), source)
            .allowMissingSdk().run()
            .expectWarningCount(1)
            .expectContains("type-safe")
    }

    fun testBareInflateQuickFixRewritesCall() {
        val source = kotlin("src/test/pkg/Use.kt", """
            package test
            import dev.oneuiproject.oneui.ktx.asInflated
            fun bind(binding: ActivityMainBinding) {
                val v = binding.contentStub.inflate()
            }
        """).indented()
        lint().files(view, viewStub, textView, button, editText, viewBinding, asInflated,
            activityMainBinding, *layouts.toTypedArray(), source)
            .allowMissingSdk().run()
            .expectFixDiffs("""
                Fix for src/test/pkg/Use.kt line 4: Use asInflated<Button>:
                @@ -4 +4 @@
                -    val v = binding.contentStub.inflate()
                +    val v = binding.contentStub.asInflated<Button>()
            """)
    }

    fun testInflateOnUnknownLayoutFallsBackToView() {
        val source = kotlin("""
            package test
            import dev.oneuiproject.oneui.ktx.asInflated
            fun bind(binding: ActivityStublessBinding) {
                binding.lazyStub.inflate()
            }
        """).indented()
        lint().files(view, viewStub, textView, button, editText, viewBinding, asInflated,
            stublessMainBinding, activityStubless, source)
            .allowMissingSdk().run()
            .expectWarningCount(1)
    }

    fun testNonViewStubInflateIsClean() {
        val holder = java("""
            package test;
            public class Holder {
                public android.view.View inflate() { return null; }
            }
        """).indented()
        val source = kotlin("""
            package test
            fun use(h: Holder) { h.inflate() }
        """).indented()
        lint().files(view, viewStub, holder, source)
            .allowMissingSdk().run().expectClean()
    }

    fun testCustomHelperCallingInflateStillWarns() {
        val source = kotlin("""
            package test
            import android.view.ViewStub
            fun inflateLater(stub: ViewStub) = stub.inflate()
        """).indented()
        lint().files(view, viewStub, source)
            .allowMissingSdk().run().expectWarningCount(1)
    }

    fun testInflateInsideAsInflatedIsClean() {
        lint().files(view, viewStub, asInflated).allowMissingSdk().run().expectClean()
    }

    fun testQuickfixRewritesTypeArgument() {
        lint().files(view, viewStub, textView, button, editText, viewBinding, asInflated,
            activityMainBinding, *layouts.toTypedArray(), bindingCall("EditText"))
            .allowMissingSdk().run()
            .expectFixDiffs("""
                Fix for src/test/pkg/Stub.kt line 6: Change cast to <Button>:
                @@ -6 +6 @@
                -    val view = stub.asInflated<EditText>()
                +    val view = stub.asInflated<Button>()
            """)
    }
}
