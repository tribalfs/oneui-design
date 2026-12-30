package dev.oneuiproject.oneui.widget

import com.android.tools.lint.detector.api.Category
import com.android.tools.lint.detector.api.Implementation
import com.android.tools.lint.detector.api.Issue
import com.android.tools.lint.detector.api.ResourceXmlDetector
import com.android.tools.lint.detector.api.Scope
import com.android.tools.lint.detector.api.Severity
import com.android.tools.lint.detector.api.XmlContext
import org.w3c.dom.Element
import org.w3c.dom.Node

class InlineVectorInSelectorDetector : ResourceXmlDetector() {

    companion object {
        private val SELECTOR_TAGS = setOf(
            "selector",
            "animated-selector",
            "level-list",
            "layer-list",
            "ripple"
        )

        val ISSUE: Issue = Issue.create(
            id = "InlineVectorInSelector",
            briefDescription = "Inline <vector> inside <selector> causes rendering bugs on API < 26",
            explanation = """
                Embedding `<vector>` drawables directly inside `<selector>` or state list `<item>` tags causes \
                rendering and inflation bugs on Android API levels prior to 26 (Android 8.0). Unselected states \
                or state transitions can render completely blank on API 24/25.
                
                To fix this, extract the `<vector>` drawable into its own separate XML file in `res/drawable/` \
                and reference it using `android:drawable="@drawable/your_vector_name"` inside the `<selector>`.
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 7,
            severity = Severity.WARNING,
            implementation = Implementation(
                InlineVectorInSelectorDetector::class.java,
                Scope.RESOURCE_FILE_SCOPE
            )
        )
    }

    override fun getApplicableElements(): Collection<String> = listOf("vector", "selector", "animated-selector", "level-list", "layer-list", "ripple")

    override fun visitElement(context: XmlContext, element: Element) {
        if (element.tagName == "vector") {
            var current: Node? = element.parentNode
            var isInsideItem = false
            while (current is Element) {
                if (current.tagName == "item") {
                    isInsideItem = true
                } else if (isInsideItem && SELECTOR_TAGS.contains(current.tagName)) {
                    val selectorTag = current.tagName
                    context.report(
                        ISSUE,
                        element,
                        context.getLocation(element),
                        "Inline `<vector>` inside `<$selectorTag>` causes rendering and inflation bugs on API levels prior to 26 (Android 8.0). Extract the `<vector>` to its own XML file and reference it using `android:drawable`."
                    )
                    return
                }
                current = current.parentNode
            }
        }
    }
}
