package dev.oneuiproject.oneui.dialog.internal

import dev.oneuiproject.oneui.dialog.internal.DialogAnchorCompat.Position
import dev.oneuiproject.oneui.ktx.AnchorType
import org.junit.Assert.assertEquals
import org.junit.Test

class DialogAnchorPositionTest {
    private fun position(
        anchorLeft: Int,
        anchorTop: Int = 50,
        anchorWidth: Int = 40,
        anchorHeight: Int = 40,
        dialogWidth: Int = 100,
        dialogHeight: Int = 0,
        anchorType: AnchorType = AnchorType.REGULAR,
        isRtl: Boolean = false
    ) = DialogAnchorCompat.computePosition(
        anchorLeft, anchorTop, anchorWidth, anchorHeight,
        containerWidth = 1000, containerHeight = 800,
        dialogWidth = dialogWidth, dialogHeight = dialogHeight,
        anchorType = anchorType, isRtl = isRtl,
        toolbarAnchorWidth = 46, marginTop = 8
    )

    @Test fun regularAnchorCentersBelow() {
        assertEquals(Position(400 + 20 - 50, 50 + 40 + 8), position(anchorLeft = 400))
    }

    @Test fun toolbarAnchorCentersOnEndOverflowWidth() {
        // Overflow area starts at 900 + 48 - 46 = 902; centered: 902 - (100 - 46) / 2.
        assertEquals(875, position(anchorLeft = 900, anchorWidth = 48, anchorType = AnchorType.TOOLBAR).x)
    }

    @Test fun toolbarAnchorInRtlCentersOnStartOverflowWidth() {
        val position = position(anchorLeft = 52, anchorWidth = 48, anchorType = AnchorType.TOOLBAR, isRtl = true)
        assertEquals(52 - (100 - 46) / 2, position.x)
    }

    @Test fun xIsClampedToTheContainer() {
        assertEquals(0, position(anchorLeft = 0).x)
        assertEquals(1000 - 100, position(anchorLeft = 990).x)
        assertEquals(0, position(anchorLeft = 400, dialogWidth = 1200).x)
    }

    @Test fun yIsClampedOnlyWhenTheDialogHeightIsKnown() {
        assertEquals(708, position(anchorLeft = 400, anchorTop = 660).y)
        assertEquals(800 - 300, position(anchorLeft = 400, anchorTop = 660, dialogHeight = 300).y)
        assertEquals(0, position(anchorLeft = 400, anchorTop = 660, dialogHeight = 900).y)
    }
}
