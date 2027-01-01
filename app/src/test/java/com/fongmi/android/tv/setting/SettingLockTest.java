package com.fongmi.android.tv.setting;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.github.catvod.utils.Prefers;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

@RunWith(RobolectricTestRunner.class)
public class SettingLockTest {

    @Before
    public void setUp() {
        Prefers.getPrefers().edit().clear().commit();
    }

    @Test
    public void defaultsToDisabled() {
        assertFalse(SettingLock.isEnabled());
        assertEquals("", SettingLock.getPassword());
        assertFalse(SettingLock.verify("1234"));
    }

    @Test
    public void validatesDigitFormatAndLength() {
        assertFalse(SettingLock.isValidFormat(null));
        assertFalse(SettingLock.isValidFormat(""));
        assertFalse(SettingLock.isValidFormat("123"));
        assertFalse(SettingLock.isValidFormat("123456789"));
        assertFalse(SettingLock.isValidFormat("12a4"));
        assertFalse(SettingLock.isValidFormat("12 4"));
        assertFalse(SettingLock.isValidFormat("１２３４"));

        assertTrue(SettingLock.isValidFormat("0000"));
        assertTrue(SettingLock.isValidFormat("1234"));
        assertTrue(SettingLock.isValidFormat("12345678"));
    }

    @Test
    public void setVerifyAndClearLifecycle() {
        SettingLock.setPassword("1234");
        assertTrue(SettingLock.isEnabled());
        assertEquals("1234", SettingLock.getPassword());
        assertTrue(SettingLock.verify("1234"));
        assertFalse(SettingLock.verify("1235"));
        assertFalse(SettingLock.verify(null));

        SettingLock.clear();
        assertFalse(SettingLock.isEnabled());
        assertEquals("", SettingLock.getPassword());
        assertFalse(SettingLock.verify("1234"));
    }

    @Test
    public void validateSetupChecksLengthThenMismatch() {
        SettingLock.ValidationResult tooShort = SettingLock.validateSetup("12", "12");
        assertFalse(tooShort.isValid());
        assertTrue(tooShort.newLengthError);
        assertFalse(tooShort.confirmError);
        assertFalse(tooShort.oldError);

        SettingLock.ValidationResult nonDigit = SettingLock.validateSetup("12a4", "12a4");
        assertFalse(nonDigit.isValid());
        assertTrue(nonDigit.newLengthError);
        assertFalse(nonDigit.confirmError);

        SettingLock.ValidationResult mismatch = SettingLock.validateSetup("1234", "5678");
        assertFalse(mismatch.isValid());
        assertFalse(mismatch.newLengthError);
        assertTrue(mismatch.confirmError);

        SettingLock.ValidationResult valid = SettingLock.validateSetup("1234", "1234");
        assertTrue(valid.isValid());
    }

    @Test
    public void validateChangeReportsAllErrorsSimultaneously() {
        SettingLock.setPassword("1234");

        SettingLock.ValidationResult allWrong = SettingLock.validateChange("9999", "12", "34");
        assertFalse(allWrong.isValid());
        assertTrue(allWrong.oldError);
        assertTrue(allWrong.newLengthError);
        assertFalse(allWrong.confirmError);

        SettingLock.ValidationResult mismatch = SettingLock.validateChange("1234", "5678", "9012");
        assertFalse(mismatch.isValid());
        assertFalse(mismatch.oldError);
        assertFalse(mismatch.newLengthError);
        assertTrue(mismatch.confirmError);

        SettingLock.ValidationResult onlyOldWrong = SettingLock.validateChange("9999", "5678", "5678");
        assertFalse(onlyOldWrong.isValid());
        assertTrue(onlyOldWrong.oldError);
        assertFalse(onlyOldWrong.newLengthError);
        assertFalse(onlyOldWrong.confirmError);

        SettingLock.ValidationResult valid = SettingLock.validateChange("1234", "5678", "5678");
        assertTrue(valid.isValid());
    }
}
