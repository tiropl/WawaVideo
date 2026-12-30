package com.fongmi.android.tv.api.config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.Config;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.db.AppDatabase;
import com.github.catvod.utils.Prefers;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.lang.reflect.Field;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
public class BuiltinConfigTest {

    @Before
    public void setUp() throws Exception {
        AppDatabase.get().clearAllTables();
        Prefers.getPrefers().edit().clear().commit();
        VodConfig.get().clear();
        VodConfig.get().config(null);
        LiveConfig.get().clear();
        setField(LiveConfig.get(), "config", null);
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Class<?> type = target.getClass();
        while (type != null) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                field.set(target, value);
                return;
            } catch (NoSuchFieldException ignored) {
                type = type.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name);
    }

    @Test
    public void firstInstallInjectsDefaultUrlAndClearsStaleLive() {
        Config.find("https://old-live.example/live.json", "OldLive", BaseConfig.LIVE).update();
        Prefers.put("config_1", "https://old-live.example/live.json");

        BuiltinConfig.ensureVod("https://builtin.example/v1.json");

        assertEquals("https://builtin.example/v1.json", Config.vod().getUrl());
        assertEquals("https://builtin.example/v1.json", Prefers.getString(BuiltinConfig.KEY_BUILTIN_VOD_URL));
        assertTrue(Config.getAll(BaseConfig.LIVE).isEmpty());
        assertEquals("", Prefers.getString("config_1"));
    }

    @Test
    public void sameDefaultUrlWithExistingVodPreservesUserSelection() {
        String builtin = "https://builtin.example/v1.json";
        BuiltinConfig.ensureVod(builtin);
        Config selectedSub = Config.find("https://sub.example/repo2.json", "Repo 2", BaseConfig.VOD).update();
        selectedSub.setHome("site_2");
        selectedSub.save();

        BuiltinConfig.ensureVod(builtin);

        Config current = Config.vod();
        assertEquals("https://sub.example/repo2.json", current.getUrl());
        assertEquals("site_2", current.getHome());
        assertEquals(2, Config.getAll(BaseConfig.VOD).size());
    }

    @Test
    public void sameDefaultUrlWithEmptyDatabaseReinjectsBuiltin() {
        String builtin = "https://builtin.example/v1.json";
        Prefers.put(BuiltinConfig.KEY_BUILTIN_VOD_URL, builtin);
        assertTrue(Config.vod().isEmpty());

        BuiltinConfig.ensureVod(builtin);

        assertFalse(Config.vod().isEmpty());
        assertEquals(builtin, Config.vod().getUrl());
    }

    @Test
    public void upgradeWithChangedDefaultUrlReplacesOldVodAndLive() {
        BuiltinConfig.ensureVod("https://builtin.example/v1.json");
        Config.find("https://sub.example/user-repo.json", "User Repo", BaseConfig.VOD).update();
        Config.find("https://old-live.example/live.json", "Live", BaseConfig.LIVE).update();
        Prefers.put("config_1", "https://old-live.example/live.json");

        BuiltinConfig.ensureVod("https://builtin.example/v2.json");

        List<Config> vods = Config.getAll(BaseConfig.VOD);
        assertEquals(1, vods.size());
        assertEquals("https://builtin.example/v2.json", vods.get(0).getUrl());
        assertTrue(Config.getAll(BaseConfig.LIVE).isEmpty());
        assertEquals("", Prefers.getString("config_1"));
        assertEquals("https://builtin.example/v2.json", Prefers.getString(BuiltinConfig.KEY_BUILTIN_VOD_URL));
    }

    @Test
    public void getSafeNameFollowsPriorityAndNeverReturnsRawUrl() throws Exception {
        String secretUrl = "https://secret.example/private/source.json";
        Config named = Config.find(secretUrl, "My Source", BaseConfig.VOD).update();
        assertEquals("My Source", BuiltinConfig.getSafeName(named));

        Config unnamed = Config.find("https://secret.example/unnamed.json", BaseConfig.VOD).update();
        VodConfig.get().config(unnamed);
        Site home = new Site();
        home.setName("Home Site");
        setField(VodConfig.get(), "home", home);
        assertEquals("Home Site", BuiltinConfig.getSafeName(unnamed));
        assertEquals("Home Site", BuiltinConfig.getVodDisplayName());

        setField(VodConfig.get(), "home", new Site());
        assertEquals(App.get().getString(R.string.app_name), BuiltinConfig.getSafeName(unnamed));
        assertEquals(App.get().getString(R.string.app_name), BuiltinConfig.getVodDisplayName());
        assertFalse(BuiltinConfig.getSafeName(unnamed).contains("secret.example"));
    }
}
