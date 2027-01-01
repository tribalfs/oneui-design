package dev.oneuiproject.oneui

import com.android.tools.lint.client.api.IssueRegistry
import com.android.tools.lint.client.api.Vendor
import com.android.tools.lint.detector.api.CURRENT_API
import com.android.tools.lint.detector.api.Issue
import dev.oneuiproject.oneui.preference.DataStorePreferenceMigrationDetector
import dev.oneuiproject.oneui.preference.PreferenceKeyDetector
import dev.oneuiproject.oneui.app.FloatingScrollExtensionDetector
import dev.oneuiproject.oneui.app.AutoClearedBindingDetector
import dev.oneuiproject.oneui.qr.MissingQrScannerDependencyDetector
import dev.oneuiproject.oneui.app.SemBottomSheetExtensionDetector
import dev.oneuiproject.oneui.preference.PreferenceChangeListenerDetector
import dev.oneuiproject.oneui.preference.PreferenceSummaryProviderDetector
import dev.oneuiproject.oneui.widget.BottomTabLayoutTabsEnabledDetector
import dev.oneuiproject.oneui.widget.InlineVectorInSelectorDetector
import dev.oneuiproject.oneui.widget.NavDrawerActivityDetector
import dev.oneuiproject.oneui.common.ManifestActivityConfigDetector
import dev.oneuiproject.oneui.ktx.ViewStubCastDetector
import dev.oneuiproject.oneui.layout.ToolbarAppBarExpandedDetector
import dev.oneuiproject.oneui.preference.PreferenceClickListenerDetector
import dev.oneuiproject.oneui.widget.SLLTargetImageDetector
import dev.oneuiproject.oneui.widget.TabItemIdDetector
import dev.oneuiproject.oneui.widget.TabPagerMediatorDetector

class OneUIDesignIssueRegistry : IssueRegistry() {
    override val minApi = 10
    override val api: Int get() = CURRENT_API
    override val issues: List<Issue>
        get() = listOf(
            MissingQrScannerDependencyDetector.ISSUE,
            AutoClearedBindingDetector.ISSUE,
            ManifestActivityConfigDetector.DUMMY_ISSUE_12345,
            DataStorePreferenceMigrationDetector.ISSUE,
            TabItemIdDetector.ISSUE,
            TabPagerMediatorDetector.ISSUE,
            SLLTargetImageDetector.ISSUE,
            InlineVectorInSelectorDetector.ISSUE,
            PreferenceKeyDetector.ISSUE_KEY_NOT_FOUND,
            PreferenceKeyDetector.ISSUE_TYPE_MISMATCH,
            PreferenceChangeListenerDetector.ISSUE_USE_ON_NEW_VALUE_KTX,
            PreferenceChangeListenerDetector.ISSUE_USE_ON_NEW_VALUE_UNSAFE_KTX,
            PreferenceSummaryProviderDetector.ISSUE_PROVIDE_SUMMARY_KTX,
            PreferenceClickListenerDetector.ISSUE_ON_CLICK_KTX,
            SemBottomSheetExtensionDetector.ISSUE_EXTEND_SEM_BOTTOM_SHEET,
            NavDrawerActivityDetector.ISSUE_ADAPT_NAV_DRAWER_LAYOUT,
            FloatingScrollExtensionDetector.ISSUE_EXTEND_ABS_FLOATING_SCROLL_ACTIVITY,
            FloatingScrollExtensionDetector.ISSUE_EXTEND_ABS_FLOATING_SCROLL_FRAGMENT,
            ViewStubCastDetector.ISSUE,
            ViewStubCastDetector.ISSUE_USE_AS_INFLATED,
            ToolbarAppBarExpandedDetector.ISSUE,
            BottomTabLayoutTabsEnabledDetector.ISSUE
        )
    override val vendor = Vendor(
        identifier = "dev.oneuiproject.oneui",
        vendorName = "Tribalfs",
        feedbackUrl = "https://github.com/tribalfs/oneui-design/discussions"
    )
}
