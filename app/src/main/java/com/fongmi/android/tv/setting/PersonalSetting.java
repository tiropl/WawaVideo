package com.fongmi.android.tv.setting;

import com.fongmi.android.tv.R;
import com.github.catvod.utils.Prefers;

public class PersonalSetting {

    private static final String KEY_HOME_MENU = "personal_home_menu";
    private static final String KEY_PLAY_MENU = "personal_play_menu";
    private static final String KEY_MANUAL_CHANGE = "personal_manual_change";
    private static final String KEY_EXTERNAL_RESOURCE = "personal_external_resource";

    public static final int HOME_LIVE = 1 << 0;
    public static final int HOME_SEARCH = 1 << 1;
    public static final int HOME_KEEP = 1 << 2;
    public static final int HOME_HISTORY = 1 << 3;
    public static final int HOME_PUSH = 1 << 4;

    public static final int DEFAULT_HOME_MENU = HOME_LIVE | HOME_SEARCH | HOME_KEEP | HOME_HISTORY;

    public static final int PLAY_RESET = 1 << 0;
    public static final int PLAY_REPLAY = 1 << 1;
    public static final int PLAY_REPEAT = 1 << 2;
    public static final int PLAY_SPEED = 1 << 3;
    public static final int PLAY_SCALE = 1 << 4;
    public static final int PLAY_TEXT = 1 << 5;
    public static final int PLAY_AUDIO = 1 << 6;
    public static final int PLAY_VIDEO = 1 << 7;
    public static final int PLAY_OPENING = 1 << 8;
    public static final int PLAY_ENDING = 1 << 9;

    public static final int DEFAULT_PLAY_MENU = PLAY_RESET | PLAY_SPEED | PLAY_VIDEO;

    public static final int[] HOME_MENU_FLAGS_TV = {
            HOME_LIVE, HOME_SEARCH, HOME_KEEP, HOME_HISTORY, HOME_PUSH
    };

    public static final int[] HOME_MENU_FLAGS_MOBILE = {
            HOME_LIVE, HOME_SEARCH, HOME_KEEP, HOME_HISTORY
    };

    public static final int[] PLAY_MENU_FLAGS = {
            PLAY_RESET, PLAY_REPLAY, PLAY_REPEAT, PLAY_SPEED, PLAY_SCALE,
            PLAY_TEXT, PLAY_AUDIO, PLAY_VIDEO, PLAY_OPENING, PLAY_ENDING
    };

    public static int getHomeMenuMask() {
        return Prefers.getInt(KEY_HOME_MENU, DEFAULT_HOME_MENU);
    }

    public static void putHomeMenuMask(int mask) {
        Prefers.put(KEY_HOME_MENU, mask);
    }

    public static int mergeHomeMenuMask(int currentMask, int[] scopeFlags, boolean[] checked) {
        int mask = currentMask;
        for (int i = 0; i < scopeFlags.length; i++) {
            int flag = scopeFlags[i];
            if (checked[i]) mask |= flag;
            else mask &= ~flag;
        }
        return mask;
    }

    public static boolean isHomeMenuEnabled(int flag) {
        return (getHomeMenuMask() & flag) != 0;
    }

    public static boolean isHomeLiveEnabled() {
        return isHomeMenuEnabled(HOME_LIVE);
    }

    public static boolean isHomeSearchEnabled() {
        return isHomeMenuEnabled(HOME_SEARCH);
    }

    public static boolean isHomeKeepEnabled() {
        return isHomeMenuEnabled(HOME_KEEP);
    }

    public static boolean isHomeHistoryEnabled() {
        return isHomeMenuEnabled(HOME_HISTORY);
    }

    public static boolean isHomePushEnabled() {
        return isHomeMenuEnabled(HOME_PUSH);
    }

    public static int getPlayMenuMask() {
        return Prefers.getInt(KEY_PLAY_MENU, DEFAULT_PLAY_MENU);
    }

    public static void putPlayMenuMask(int mask) {
        Prefers.put(KEY_PLAY_MENU, mask);
    }

    public static boolean isPlayMenuEnabled(int flag) {
        return (getPlayMenuMask() & flag) != 0;
    }

    public static int getPlayMenuFlag(int viewId) {
        if (viewId == R.id.reset) return PLAY_RESET;
        if (viewId == R.id.replay) return PLAY_REPLAY;
        if (viewId == R.id.repeat) return PLAY_REPEAT;
        if (viewId == R.id.speed) return PLAY_SPEED;
        if (viewId == R.id.scale) return PLAY_SCALE;
        if (viewId == R.id.text) return PLAY_TEXT;
        if (viewId == R.id.audio) return PLAY_AUDIO;
        if (viewId == R.id.video) return PLAY_VIDEO;
        if (viewId == R.id.opening) return PLAY_OPENING;
        if (viewId == R.id.ending) return PLAY_ENDING;
        return 0;
    }

    public static boolean isPlayMenuAllowed(int viewId) {
        int flag = getPlayMenuFlag(viewId);
        return flag == 0 || isPlayMenuEnabled(flag);
    }

    public static boolean isManualChange() {
        return Prefers.getBoolean(KEY_MANUAL_CHANGE, false);
    }

    public static void putManualChange(boolean allow) {
        Prefers.put(KEY_MANUAL_CHANGE, allow);
    }

    public static boolean isExternalResource() {
        return Prefers.getBoolean(KEY_EXTERNAL_RESOURCE, false);
    }

    public static void putExternalResource(boolean allow) {
        Prefers.put(KEY_EXTERNAL_RESOURCE, allow);
    }
}
