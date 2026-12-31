package com.fongmi.android.tv.ui.dialog;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class DialogImeLayoutTest {

    @Test
    public void calculatesMaxHeightWithImeGreaterThanNavBar() {
        int maxHeight = DialogImeLayout.calculateMaxHeight(2400, 100, 120, 900, 0.85f);
        assertEquals(1190, maxHeight);
    }

    @Test
    public void calculatesMaxHeightWhenImeClosedUsesSystemBottomBar() {
        int maxHeight = DialogImeLayout.calculateMaxHeight(2400, 100, 120, 0, 0.85f);
        assertEquals(1853, maxHeight);
    }

    @Test
    public void clampsNegativeAvailableHeightToZero() {
        int maxHeight = DialogImeLayout.calculateMaxHeight(500, 100, 50, 600, 0.85f);
        assertEquals(0, maxHeight);
    }

    @Test
    public void calculatesBottomPaddingWithoutDoubleCountingNavBar() {
        assertEquals(780, DialogImeLayout.calculateBottomPadding(120, 900));
        assertEquals(0, DialogImeLayout.calculateBottomPadding(120, 0));
        assertEquals(0, DialogImeLayout.calculateBottomPadding(120, 80));
    }

    @Test
    public void calculatesTopOffsetWithSystemBarAndMargin() {
        assertEquals(116, DialogImeLayout.calculateTopOffset(80, 36));
        assertEquals(36, DialogImeLayout.calculateTopOffset(0, 36));
        assertEquals(0, DialogImeLayout.calculateTopOffset(-10, -5));
    }

    @Test
    public void detectsImeVisibilityForLegacyScreens() {
        assertTrue(DialogImeLayout.isImeVisibleForLegacy(1000, 600));
        assertFalse(DialogImeLayout.isImeVisibleForLegacy(1000, 950));
        assertFalse(DialogImeLayout.isImeVisibleForLegacy(0, 0));
    }
}
