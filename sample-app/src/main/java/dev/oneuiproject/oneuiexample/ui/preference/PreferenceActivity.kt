package dev.oneuiproject.oneuiexample.ui.preference

import android.os.Bundle
import androidx.core.widget.SeslScrollable
import com.sec.sesl.tester.databinding.ActivityPreferencesBinding
import dagger.hilt.android.AndroidEntryPoint
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.oneuiproject.oneui.app.AbsFloatingScrollActivity

@AndroidEntryPoint
class PreferenceActivity : AbsFloatingScrollActivity() {
    private lateinit var binding: ActivityPreferencesBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPreferencesBinding.inflate(layoutInflater).apply {
            toolbarLayout.setTitle("Preferences")
            toolbarLayout.showNavigationButtonAsBack = true
        }
        setContentView(binding.root)

        if (savedInstanceState == null) {
            supportFragmentManager
                .beginTransaction()
                .replace(binding.fragContainer.id,
                    PreferencesFragment()
                )
                .commitNow()
        }
    }

    override fun getScrollingView(): SeslScrollable? = null

    override fun getLayout(): ToolbarLayout = binding.toolbarLayout

}