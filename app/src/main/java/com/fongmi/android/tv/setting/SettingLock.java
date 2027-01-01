package com.fongmi.android.tv.setting;

import com.github.catvod.utils.Prefers;

import java.util.Objects;

public class SettingLock {

    public static final int MIN_LENGTH = 4;
    public static final int MAX_LENGTH = 8;
    private static final String KEY_PASSWORD = "setting_lock_password";

    public static final class ValidationResult {
        public final boolean oldError;
        public final boolean newLengthError;
        public final boolean confirmError;

        public ValidationResult(boolean oldError, boolean newLengthError, boolean confirmError) {
            this.oldError = oldError;
            this.newLengthError = newLengthError;
            this.confirmError = confirmError;
        }

        public boolean isValid() {
            return !oldError && !newLengthError && !confirmError;
        }
    }

    public static boolean isEnabled() {
        return !getPassword().isEmpty();
    }

    public static String getPassword() {
        String value = Prefers.getString(KEY_PASSWORD, "");
        return value == null ? "" : value;
    }

    public static void setPassword(String password) {
        if (!isValidFormat(password)) {
            throw new IllegalArgumentException("Password must be 4-8 ASCII digits");
        }
        Prefers.put(KEY_PASSWORD, password);
    }

    public static void clear() {
        Prefers.put(KEY_PASSWORD, "");
    }

    public static boolean verify(String input) {
        String saved = getPassword();
        if (saved.isEmpty() || input == null) return false;
        return saved.equals(input);
    }

    public static boolean isValidFormat(String password) {
        if (password == null) return false;
        int length = password.length();
        if (length < MIN_LENGTH || length > MAX_LENGTH) return false;
        for (int i = 0; i < length; i++) {
            char c = password.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }

    public static ValidationResult validateSetup(String newPass, String confirmPass) {
        boolean newLengthError = !isValidFormat(newPass);
        boolean confirmError = !newLengthError && !Objects.equals(newPass, confirmPass);
        return new ValidationResult(false, newLengthError, confirmError);
    }

    public static ValidationResult validateChange(String oldPass, String newPass, String confirmPass) {
        boolean oldError = !verify(oldPass);
        boolean newLengthError = !isValidFormat(newPass);
        boolean confirmError = !newLengthError && !Objects.equals(newPass, confirmPass);
        return new ValidationResult(oldError, newLengthError, confirmError);
    }
}
