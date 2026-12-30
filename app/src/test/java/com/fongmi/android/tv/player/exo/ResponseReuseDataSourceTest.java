package com.fongmi.android.tv.player.exo;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.net.Uri;

import androidx.media3.common.C;
import androidx.media3.common.MimeTypes;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.okhttp.OkHttpDataSource;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;

@RunWith(RobolectricTestRunner.class)
public class ResponseReuseDataSourceTest {

    private MockWebServer server;
    private DataSource.Factory httpFactory;

    @Before
    public void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        OkHttpClient client = new OkHttpClient.Builder().followRedirects(true).build();
        httpFactory = new OkHttpDataSource.Factory(client);
    }

    @After
    public void tearDown() throws IOException {
        server.shutdown();
    }

    @Test
    public void manifestProbeReusesSingleRequestAndPreservesFinalRedirectUri() throws Exception {
        String playlist = "#EXTM3U\n#EXT-X-VERSION:3\n#EXTINF:5.0,\nseg0.ts\n#EXT-X-ENDLIST\n";
        server.enqueue(new MockResponse()
                .setResponseCode(302)
                .setHeader("Location", server.url("/cdn/real/playlist.m3u8").toString()));
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/plain")
                .setBody(playlist));
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/vnd.apple.mpegurl")
                .setBody(playlist));

        Uri requestUri = Uri.parse(server.url("/proxy?do=adblock").toString());
        ResponseReuseDataSource.Store store = new ResponseReuseDataSource.Store();
        ContentTypeResolvingMediaSource.ProbeLoadable probe =
                new ContentTypeResolvingMediaSource.ProbeLoadable(requestUri, httpFactory, store);
        probe.load();

        assertEquals(MimeTypes.APPLICATION_M3U8, probe.detectedMimeType);
        assertEquals(server.url("/cdn/real/playlist.m3u8").toString(), probe.finalUri.toString());
        assertEquals(2, server.getRequestCount()); // 1 redirect + 1 target, zero duplicate fetch

        DataSource.Factory reusableFactory = ResponseReuseDataSource.wrap(httpFactory, store);
        DataSource first = reusableFactory.createDataSource();
        long opened = first.open(new DataSpec(probe.finalUri));
        byte[] firstBytes = readAll(first);
        first.close();

        assertEquals(playlist.getBytes(StandardCharsets.UTF_8).length, opened);
        assertEquals(playlist, new String(firstBytes, StandardCharsets.UTF_8));
        assertEquals(server.url("/cdn/real/playlist.m3u8").toString(), probe.finalUri.toString());
        assertEquals(2, server.getRequestCount()); // Still 2: served from memory!

        // Second open must go upstream (one-shot cache consumed)
        DataSource second = reusableFactory.createDataSource();
        second.open(new DataSpec(probe.finalUri));
        byte[] secondBytes = readAll(second);
        second.close();

        assertEquals(playlist, new String(secondBytes, StandardCharsets.UTF_8));
        assertEquals(3, server.getRequestCount());
    }

    @Test
    public void progressiveProbeHandsOffOpenStreamWithoutDuplicateRequest() throws Exception {
        byte[] payload = new byte[12 * 1024];
        payload[0] = 0x00;
        payload[1] = 0x00;
        payload[2] = 0x00;
        payload[3] = 0x18;
        payload[4] = 'f';
        payload[5] = 't';
        payload[6] = 'y';
        payload[7] = 'p';
        for (int i = 8; i < payload.length; i++) {
            payload[i] = (byte) (i * 31);
        }

        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/octet-stream")
                .setBody(new okio.Buffer().write(payload)));

        Uri requestUri = Uri.parse(server.url("/video/dynamic").toString());
        ResponseReuseDataSource.Store store = new ResponseReuseDataSource.Store();
        ContentTypeResolvingMediaSource.ProbeLoadable probe =
                new ContentTypeResolvingMediaSource.ProbeLoadable(requestUri, httpFactory, store);
        probe.load();

        assertNull(probe.detectedMimeType);
        assertEquals(1, server.getRequestCount());

        DataSource reusable = ResponseReuseDataSource.wrap(httpFactory, store).createDataSource();
        long length = reusable.open(new DataSpec(requestUri));
        byte[] received = readAll(reusable);
        reusable.close();

        assertEquals(payload.length, length);
        assertArrayEquals(payload, received);
        assertEquals(1, server.getRequestCount());
    }

    @Test
    public void nonZeroSeekClosesHandedOffStreamAndBypassesIt() throws Exception {
        byte[] payload = "0123456789ABCDEF".getBytes(StandardCharsets.UTF_8);
        AtomicBoolean closed = new AtomicBoolean(false);
        DataSource fakeOpen = new DataSource() {
            @Override
            public void addTransferListener(androidx.media3.datasource.TransferListener transferListener) {
            }

            @Override
            public long open(DataSpec dataSpec) {
                return payload.length;
            }

            @Override
            public int read(byte[] buffer, int offset, int length) {
                return C.RESULT_END_OF_INPUT;
            }

            @Override
            public Uri getUri() {
                return Uri.parse(server.url("/seek.mp4").toString());
            }

            @Override
            public void close() {
                closed.set(true);
            }
        };

        server.enqueue(new MockResponse().setResponseCode(206).setBody("89ABCDEF"));
        Uri uri = Uri.parse(server.url("/seek.mp4").toString());
        ResponseReuseDataSource.Store store = new ResponseReuseDataSource.Store();
        store.putOpenStream(uri, uri, java.util.Map.of(), fakeOpen, payload, 4, payload.length);

        DataSource reusable = ResponseReuseDataSource.wrap(httpFactory, store).createDataSource();
        reusable.open(new DataSpec.Builder().setUri(uri).setPosition(8).build());
        byte[] tail = readAll(reusable);
        reusable.close();

        assertTrue(closed.get());
        assertEquals("89ABCDEF", new String(tail, StandardCharsets.UTF_8));
    }

    @Test
    public void storeReleaseClosesUnconsumedOpenStream() {
        AtomicBoolean closed = new AtomicBoolean(false);
        DataSource fakeOpen = new DataSource() {
            @Override
            public void addTransferListener(androidx.media3.datasource.TransferListener transferListener) {
            }

            @Override
            public long open(DataSpec dataSpec) {
                return 0;
            }

            @Override
            public int read(byte[] buffer, int offset, int length) {
                return C.RESULT_END_OF_INPUT;
            }

            @Override
            public Uri getUri() {
                return null;
            }

            @Override
            public void close() {
                closed.set(true);
            }
        };

        Uri uri = Uri.parse("https://example.com/file");
        ResponseReuseDataSource.Store store = new ResponseReuseDataSource.Store();
        store.putOpenStream(uri, uri, java.util.Map.of(), fakeOpen, new byte[4], 4, 100);
        store.release();

        assertTrue(closed.get());
    }

    private static byte[] readAll(DataSource dataSource) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[1024];
        int read;
        while ((read = dataSource.read(buffer, 0, buffer.length)) != C.RESULT_END_OF_INPUT) {
            if (read > 0) out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }
}
