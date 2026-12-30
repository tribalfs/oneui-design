package dev.oneuiproject.oneuiexample.ui.main.fragments.widgets

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
import androidx.appcompat.app.AlertDialog
import com.sec.sesl.tester.R
import com.sec.sesl.tester.databinding.FragmentCustomItemViewsBinding
import com.sec.sesl.tester.databinding.ViewInputDialogBinding
import dev.oneuiproject.oneui.ktx.autoCleared
import dev.oneuiproject.oneui.widget.InputCardItemView
import dev.oneuiproject.oneuiexample.ui.main.core.base.OneUiAppBaseFragment

class CustomItemViewsFragment : OneUiAppBaseFragment(R.layout.fragment_custom_item_views) {
    private val binding by autoCleared { FragmentCustomItemViewsBinding.bind(requireView()) }
    override fun getScrollingView() = binding.nsv
    override fun autoApplyBottomPadding() = true

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        listOf(
            binding.inputCardItemView,
            binding.inputCardItemViewHint,
            binding.inputCardItemViewIcon
        ).forEach { item ->
            item.setOnClickListener { showInputDialog(item) }
        }
    }

    private fun showInputDialog(item: InputCardItemView) {
        val builder = AlertDialog.Builder(requireContext())
        val dialogBinding = ViewInputDialogBinding.inflate(LayoutInflater.from(builder.context))
        val editText = dialogBinding.editText.apply {
            setText(item.input)
            setSelection(length())
        }
        val dialog = builder
            .setTitle(item.title)
            .setView(dialogBinding.root)
            .setPositiveButton(android.R.string.ok) { _, _ -> item.input = editText.text.toString() }
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        // Open with the keyboard: it only shows for a focused editor.
        dialog.window?.run { setSoftInputMode(attributes.softInputMode or SOFT_INPUT_STATE_VISIBLE) }
        dialog.show()
        editText.requestFocus()
    }
}
