package com.fongmi.android.tv.setting;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.fongmi.android.tv.R;
import com.github.catvod.utils.Prefers;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

@RunWith(RobolectricTestRunner.class)
public class PersonalSettingTest {

    @Before
    public void setUp() {
        Prefers.getPrefers().edit().clear().commit();
    }

    @Test
    public void defaultsMatchRequirements() {
        assertTrue(PersonalSetting.isHomeLiveEnabled());
        assertTrue(PersonalSetting.isHomeSearchEnabled());
        assertTrue(PersonalSetting.isHomeKeepEnabled());
        assertTrue(PersonalSetting.isHomeHistoryEnabled());
        assertFalse(PersonalSetting.isHomePushEnabled());

        assertTrue(PersonalSetting.isPlayMenuAllowed(R.id.reset));
        assertTrue(PersonalSetting.isPlayMenuAllowed(R.id.video));
        assertFalse(PersonalSetting.isPlayMenuAllowed(R.id.replay));
        assertFalse(PersonalSetting.isPlayMenuAllowed(R.id.repeat));
        assertFalse(PersonalSetting.isPlayMenuAllowed(R.id.speed));
        assertFalse(PersonalSetting.isPlayMenuAllowed(R.id.scale));
        assertFalse(PersonalSetting.isPlayMenuAllowed(R.id.text));
        assertFalse(PersonalSetting.isPlayMenuAllowed(R.id.audio));
        assertFalse(PersonalSetting.isPlayMenuAllowed(R.id.opening));
        assertFalse(PersonalSetting.isPlayMenuAllowed(R.id.ending));

        assertTrue(PersonalSetting.isPlayMenuAllowed(R.id.parse));
        assertFalse(PersonalSetting.isManualChange());
        assertFalse(PersonalSetting.isExternalResource());
    }

    @Test
    public void mobileHomeMenuMergePreservesPushBit() {
        int current = PersonalSetting.DEFAULT_HOME_MENU | PersonalSetting.HOME_PUSH;
        boolean[] mobileChecked = {true, false, true, false};
        int merged = PersonalSetting.mergeHomeMenuMask(current, PersonalSetting.HOME_MENU_FLAGS_MOBILE, mobileChecked);

        assertEquals(PersonalSetting.HOME_LIVE | PersonalSetting.HOME_KEEP | PersonalSetting.HOME_PUSH, merged);
    }

    @Test
    public void playMenuUpdatesFilterIndividually() {
        int mask = PersonalSetting.PLAY_SPEED | PersonalSetting.PLAY_AUDIO | PersonalSetting.PLAY_ENDING;
        PersonalSetting.putPlayMenuMask(mask);

        assertFalse(PersonalSetting.isPlayMenuAllowed(R.id.reset));
        assertFalse(PersonalSetting.isPlayMenuAllowed(R.id.video));
        assertTrue(PersonalSetting.isPlayMenuAllowed(R.id.speed));
        assertTrue(PersonalSetting.isPlayMenuAllowed(R.id.audio));
        assertTrue(PersonalSetting.isPlayMenuAllowed(R.id.ending));
    }

    @Test
    public void switchesPersistIndependently() {
        PersonalSetting.putManualChange(true);
        assertTrue(PersonalSetting.isManualChange());
        assertFalse(PersonalSetting.isExternalResource());

        PersonalSetting.putExternalResource(true);
        assertTrue(PersonalSetting.isManualChange());
        assertTrue(PersonalSetting.isExternalResource());
    }
}
