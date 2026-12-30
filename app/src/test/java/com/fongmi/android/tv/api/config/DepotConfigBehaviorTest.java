package com.fongmi.android.tv.api.config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.fongmi.android.tv.bean.Config;
import com.fongmi.android.tv.bean.Depot;
import com.fongmi.android.tv.db.AppDatabase;
import com.fongmi.android.tv.impl.Callback;
import com.github.catvod.utils.Prefers;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import android.os.Looper;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;

@RunWith(RobolectricTestRunner.class)
public class DepotConfigBehaviorTest {

    private MockWebServer server;

    @Before
    public void setUp() throws Exception {
        AppDatabase.get().clearAllTables();
        Prefers.getPrefers().edit().clear().commit();
        VodConfig.get().clear();
        VodConfig.get().config(null);
        LiveConfig.get().clear();
        setField(LiveConfig.get(), "config", null);
        server = new MockWebServer();
        server.start();
    }

    @After
    public void tearDown() throws Exception {
        server.shutdown();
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
    public void vodParseDepotPersistsFirstChildAndDeletesDifferentParent() throws Exception {
        String parentUrl = server.url("/depot.json").toString();
        String childUrl = server.url("/child1.json").toString();
        server.enqueue(new MockResponse().setBody("{\"notice\":\"child notice\",\"sites\":[]}"));

        Config parent = Config.find(parentUrl, "Parent", BaseConfig.VOD).update();
        List<Depot> items = Depot.arrayFrom("[{\"name\":\"Child 1\",\"url\":\"" + childUrl + "\"}]");

        Method parseDepot = VodConfig.class.getDeclaredMethod("parseDepot", Config.class, List.class);
        parseDepot.setAccessible(true);
        parseDepot.invoke(VodConfig.get(), parent, items);

        assertEquals(childUrl, VodConfig.get().getConfig().getUrl());
        assertEquals(childUrl, Prefers.getString("config_0"));
        assertEquals("child notice", VodConfig.get().getConfig().getNotice());
        assertTrue(AppDatabase.get().getConfigDao().find(parentUrl, BaseConfig.VOD) == null);
        assertFalse(AppDatabase.get().getConfigDao().find(childUrl, BaseConfig.VOD) == null);
    }

    @Test
    public void vodParseDepotKeepsRecordWhenParentEqualsFirstChild() throws Exception {
        String sameUrl = server.url("/same.json").toString();
        server.enqueue(new MockResponse().setBody("{\"sites\":[]}"));

        Config parent = Config.find(sameUrl, "Same", BaseConfig.VOD).update();
        List<Depot> items = Depot.arrayFrom("[{\"name\":\"Same Child\",\"url\":\"" + sameUrl + "\"}]");

        Method parseDepot = VodConfig.class.getDeclaredMethod("parseDepot", Config.class, List.class);
        parseDepot.setAccessible(true);
        parseDepot.invoke(VodConfig.get(), parent, items);

        assertFalse(AppDatabase.get().getConfigDao().find(sameUrl, BaseConfig.VOD) == null);
        assertEquals(sameUrl, Prefers.getString("config_0"));
    }

    @Test
    public void liveParseDepotPersistsFirstChildAndDeletesDifferentParent() throws Exception {
        String parentUrl = server.url("/live-depot.json").toString();
        String childUrl = server.url("/live-child.json").toString();
        server.enqueue(new MockResponse().setBody("{\"lives\":[]}"));

        Config parent = Config.find(parentUrl, "Live Parent", BaseConfig.LIVE).update();
        JsonObject depotObj = new JsonObject();
        JsonArray urls = new JsonArray();
        JsonObject item = new JsonObject();
        item.addProperty("name", "Live Child");
        item.addProperty("url", childUrl);
        urls.add(item);
        depotObj.add("urls", urls);

        Method parseDepot = LiveConfig.class.getDeclaredMethod("parseDepot", Config.class, JsonObject.class);
        parseDepot.setAccessible(true);
        parseDepot.invoke(LiveConfig.get(), parent, depotObj);

        assertEquals(childUrl, LiveConfig.get().getConfig().getUrl());
        assertEquals(childUrl, Prefers.getString("config_1"));
        assertTrue(AppDatabase.get().getConfigDao().find(parentUrl, BaseConfig.LIVE) == null);
        assertFalse(AppDatabase.get().getConfigDao().find(childUrl, BaseConfig.LIVE) == null);
    }

    @Test
    public void completeLoadPrefersCurrentConfigNoticeOverParent() throws Exception {
        Config parent = new Config().type(BaseConfig.VOD).url("https://parent.example/depot.json");
        parent.setNotice("parent notice");
        Config child = Config.find("https://child.example/site.json", "Child", BaseConfig.VOD).update();
        child.setNotice("child notice");

        VodConfig.get().config(child);
        AtomicBoolean succeeded = new AtomicBoolean(false);
        Method completeLoad = BaseConfig.class.getDeclaredMethod("completeLoad", int.class, Config.class, Callback.class);
        completeLoad.setAccessible(true);
        completeLoad.invoke(VodConfig.get(), 0, parent, new Callback() {
            @Override
            public void success() {
                succeeded.set(true);
            }
        });
        Shadows.shadowOf(Looper.getMainLooper()).idle();

        assertTrue(succeeded.get());
        assertEquals("child notice", VodConfig.get().getConfig().getNotice());
    }
}
