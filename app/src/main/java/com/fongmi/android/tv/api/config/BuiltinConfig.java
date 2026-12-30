package com.fongmi.android.tv.api.config;

import android.text.TextUtils;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.BuildConfig;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.Config;
import com.fongmi.android.tv.db.AppDatabase;
import com.github.catvod.utils.Prefers;

public final class BuiltinConfig {

    static final String KEY_BUILTIN_VOD_URL = "builtin_url_0";

    private BuiltinConfig() {
    }

    public static void ensureVod() {
        ensureVod(BuildConfig.DEFAULT_URL);
    }

    static void ensureVod(String rawDefaultUrl) {
        String defaultUrl = rawDefaultUrl == null ? "" : rawDefaultUrl.trim();
        if (TextUtils.isEmpty(defaultUrl)) return;
        String appliedUrl = Prefers.getString(KEY_BUILTIN_VOD_URL);
        if (defaultUrl.equals(appliedUrl) && !Config.vod().isEmpty()) return;
        AppDatabase.get().getConfigDao().deleteByType(BaseConfig.VOD);
        AppDatabase.get().getConfigDao().deleteByType(BaseConfig.LIVE);
        Prefers.remove("config_1");
        Config.find(defaultUrl, BaseConfig.VOD).update();
        Prefers.put(KEY_BUILTIN_VOD_URL, defaultUrl);
    }

    public static String getVodDisplayName() {
        return getSafeName(VodConfig.get().getConfig());
    }

    public static String getSafeName(Config item) {
        if (item != null && !TextUtils.isEmpty(item.getName())) return item.getName();
        if (item != null && item.getType() == BaseConfig.VOD && item.equals(VodConfig.get().getConfig())) {
            String homeName = VodConfig.get().getHome().getName();
            if (!TextUtils.isEmpty(homeName)) return homeName;
        } else if (item != null && item.getType() == BaseConfig.LIVE && item.equals(LiveConfig.get().getConfig())) {
            String homeName = LiveConfig.get().getHome().getName();
            if (!TextUtils.isEmpty(homeName)) return homeName;
        }
        return App.get().getString(R.string.app_name);
    }
}
