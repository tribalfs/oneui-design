package dev.oneuiproject.oneui.widget

import android.graphics.drawable.ColorDrawable
import android.os.Parcelable
import android.text.InputType
import android.util.SparseArray
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.design.test.R as TestR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InputCardItemViewTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = ContextThemeWrapper(instrumentation.targetContext, R.style.OneUITheme)
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)

    private fun newView() = InputCardItemView(context).apply { id = View.generateViewId() }

    @Test fun emptyInputHidesTitleAndShowsItAsHint() = main {
        val view = newView()
        view.title = "Device name"

        assertFalse(view.getTitleView().isVisible())
        assertEquals("Device name", view.getInputView().hint.toString())

        view.input = "Galaxy"
        assertTrue(view.getTitleView().isVisible())

        view.input = null
        assertFalse(view.getTitleView().isVisible())
        assertEquals("Device name", view.getInputView().hint.toString())
    }

    @Test fun longTitleKeepsAShortInputOneLineTall() = main {
        val width = (320 * context.resources.displayMetrics.density).toInt()
        fun inputHeight(title: String) = newView().run {
            this.title = title
            input = "₱261,407.98"
            measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
            getInputView().measuredHeight
        }
        val longTitle = "Needed per month to meet the target date, at the pace of the last few months"
        assertEquals(inputHeight("Target"), inputHeight(longTitle))

        val view = newView()
        view.title = longTitle
        view.input = "₱1"
        assertTrue(view.getInputView().hint.isNullOrEmpty())
        view.input = null
        assertEquals(longTitle, view.getInputView().hint.toString())
    }

    private fun InputCardItemView.layOut(widthDp: Int = 320) {
        val width = (widthDp * context.resources.displayMetrics.density).toInt()
        measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
        layout(0, 0, measuredWidth, measuredHeight)
    }

    /** The icon's centre in the row, as drawn. */
    private fun InputCardItemView.iconCenter(): Float {
        val frame = getIconImageView().parent as View
        return frame.top + frame.translationY + frame.height / 2f
    }

    private val wrapping = "A long memo that wraps onto a second line and then a third one, well past the width of the row"

    // Seen on a Z Fold5 (2026-11-30): a wrapped input pulled the icon down to the middle of the taller row.
    @Test fun wrappedInputKeepsTheIconWhereOneLinePutsIt() = main {
        val view = newView()
        view.icon = ColorDrawable(0xFF000000.toInt())
        view.title = "Memo"
        view.input = "Lunch"
        view.layOut()
        val oneLineHeight = view.height
        val oneLineCenter = view.iconCenter()
        assertEquals(0f, (view.getIconImageView().parent as View).translationY)

        view.input = wrapping
        view.layOut()
        assertTrue(view.getInputView().lineCount >= 3)
        assertTrue(view.height > oneLineHeight)
        assertEquals(oneLineCenter, view.iconCenter(), 1f)

        view.input = "Lunch"
        view.layOut()
        assertEquals(oneLineHeight, view.height)
        assertEquals(0f, (view.getIconImageView().parent as View).translationY)
    }

    @Test fun wrappedHintKeepsTheIconOnItsFirstLine() = main {
        fun hintOnly(title: String) = newView().apply {
            icon = ColorDrawable(0xFF000000.toInt())
            this.title = title
            layOut()
        }
        val short = hintOnly("Memo")
        val long = hintOnly(wrapping)
        assertTrue(long.height > short.height)
        // On the hint's first line: half a line below the input's top, as a one-line hint's icon is.
        val input = long.getInputView()
        val firstLineCenter = input.top + input.compoundPaddingTop + (short.getInputView().height -
            short.getInputView().compoundPaddingTop - short.getInputView().compoundPaddingBottom) / 2f
        assertEquals(firstLineCenter, long.iconCenter(), 1f)
    }

    @Test fun customHintOverridesTitle() = main {
        val view = newView()
        view.title = "Nickname"
        view.hint = "Tap to set"
        assertEquals("Tap to set", view.getInputView().hint.toString())

        view.title = "Alias"
        assertEquals("Tap to set", view.getInputView().hint.toString())

        view.hint = null
        assertEquals("Alias", view.getInputView().hint.toString())
    }

    @Test fun userUpdatableColorsTitleAndResetsToItsDefault() = main {
        val view = newView()
        val defaultColors = view.getTitleView().textColors

        view.isInputUserUpdatable = true
        assertNotSame(defaultColors, view.getTitleView().textColors)

        view.isInputUserUpdatable = false
        assertSame(defaultColors, view.getTitleView().textColors)
    }

    @Test fun inputListenerFiresOnlyOnChanges() = main {
        val view = newView()
        val values = mutableListOf<String?>()
        view.onInputChangedListener = { values += it?.toString() }

        view.input = "a"
        view.input = "a"
        view.input = null
        view.input = null

        assertEquals(listOf("a", ""), values)
    }

    @Test fun editableInputUpdatesTitleAndListener() = main {
        val view = newView()
        view.title = "Name"
        view.isInputEditable = true
        val values = mutableListOf<String?>()
        view.onInputChangedListener = { values += it?.toString() }

        val editText = view.getInputView() as EditText
        editText.text.append("J")
        assertTrue(view.getTitleView().isVisible())
        assertEquals("J", view.input.toString())

        editText.text.clear()
        assertFalse(view.getTitleView().isVisible())
        assertEquals("Name", editText.hint.toString())
        assertEquals(listOf("J", ""), values)
    }

    @Test fun togglingEditableKeepsTextAndConstraints() = main {
        val view = newView()
        view.icon = ColorDrawable()
        view.getEndImageView()
        view.input = "Value"
        val display = view.getInputView()
        val displayParams = display.layoutParams as ConstraintLayout.LayoutParams

        view.isInputEditable = true
        val editText = view.getInputView()
        assertTrue(editText is EditText)
        assertNotSame(display, editText)
        assertSame(editText, view.findViewById<View>(display.id))
        assertEquals("Value", editText.text.toString())
        val editParams = editText.layoutParams as ConstraintLayout.LayoutParams
        assertEquals(displayParams.startToEnd, editParams.startToEnd)
        assertEquals(displayParams.endToStart, editParams.endToStart)
        assertEquals(displayParams.topToBottom, editParams.topToBottom)
        assertEquals(0, editParams.width)

        (editText as EditText).setText("Edited")
        view.isInputEditable = false
        assertSame(display, view.getInputView())
        assertSame(display, view.findViewById<View>(display.id))
        assertEquals("Edited", display.text.toString())
        assertTrue(view.getTitleView().isVisible())
    }

    @Test fun rowClickFocusesEditableInputAndForwardsClick() = main {
        val view = newView()
        view.isInputEditable = true
        view.input = "abc"
        var clicked: View? = null
        view.setOnClickListener { clicked = it }

        view.findViewById<View>(R.id.inputcard_container).performClick()

        val editText = view.getInputView() as EditText
        assertTrue(editText.isFocused)
        assertEquals(3, editText.selectionStart)
        assertSame(view, clicked)
    }

    @Test fun xmlAttributesAreParsed() = main {
        val view = LayoutInflater.from(context)
            .inflate(TestR.layout.test_input_card_item_view, null) as InputCardItemView

        assertEquals("Title", view.title.toString())
        assertEquals("Hint", view.hint.toString())
        assertEquals("Input", view.input.toString())
        assertTrue(view.isInputEditable)
        assertFalse(view.showTopDivider)
        val editText = view.getInputView() as EditText
        assertEquals(InputType.TYPE_CLASS_NUMBER, editText.inputType)
        assertEquals(EditorInfo.IME_ACTION_NEXT, editText.imeOptions)
    }

    @Test fun editableInputStateDoesNotLeakAcrossInstances() = main {
        val first = newView().apply { isInputEditable = true; input = "first" }
        val second = newView().apply { isInputEditable = true; input = "second" }
        val container = SparseArray<Parcelable>()
        first.saveHierarchyState(container)
        second.saveHierarchyState(container)

        val restoredFirst = InputCardItemView(context).apply { id = first.id; isInputEditable = true }
        val restoredSecond = InputCardItemView(context).apply { id = second.id; isInputEditable = true }
        restoredFirst.restoreHierarchyState(container)
        restoredSecond.restoreHierarchyState(container)

        assertEquals("first", restoredFirst.input.toString())
        assertEquals("second", restoredSecond.input.toString())
    }

    private fun TextView.isVisible() = visibility == View.VISIBLE
}
