package com.fongmi.android.tv.player.exo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.net.Uri;

import androidx.media3.common.MimeTypes;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RunWith(RobolectricTestRunner.class)
public class ContentTypeSnifferTest {

    @Test
    public void shouldProbeExtensionlessAndProxyResolvedHttpUrls() {
        assertTrue(ContentTypeSniffer.shouldProbe(Uri.parse("http://127.0.0.1:9978/proxy?do=adblock&url=abc"), null));
        assertTrue(ContentTypeSniffer.shouldProbe(Uri.parse("https://example.com/api/play?id=123"), null));
        assertTrue(ContentTypeSniffer.shouldProbe(Uri.parse("https://example.com/video/token"), ""));
    }

    @Test
    public void shouldNotProbeKnownExtensionsExplicitMimeOrNonHttpSchemes() {
        assertFalse(ContentTypeSniffer.shouldProbe(Uri.parse("https://example.com/live/index.m3u8"), null));
        assertFalse(ContentTypeSniffer.shouldProbe(Uri.parse("https://example.com/dash/manifest.mpd"), null));
        assertFalse(ContentTypeSniffer.shouldProbe(Uri.parse("https://example.com/stream"), MimeTypes.APPLICATION_M3U8));
        assertFalse(ContentTypeSniffer.shouldProbe(Uri.parse("rtsp://example.com/live"), null));
        assertFalse(ContentTypeSniffer.shouldProbe(Uri.parse("rtmp://example.com/live"), null));
        assertFalse(ContentTypeSniffer.shouldProbe(Uri.parse("file:///sdcard/movie.mp4"), null));
        assertFalse(ContentTypeSniffer.shouldProbe(Uri.parse("smb://server/share/movie.mkv"), null));
        assertFalse(ContentTypeSniffer.shouldProbe(null, null));
    }

    @Test
    public void inferFromUriOrHeadersDetectsRedirectedUriAndContentType() {
        assertEquals(
                MimeTypes.APPLICATION_M3U8,
                ContentTypeSniffer.inferFromUriOrHeaders(Uri.parse("https://cdn.example.com/stream/index.m3u8?t=1"), Map.of()));
        assertEquals(
                MimeTypes.APPLICATION_MPD,
                ContentTypeSniffer.inferFromUriOrHeaders(Uri.parse("https://cdn.example.com/stream/manifest.mpd"), Map.of()));
        assertEquals(
                MimeTypes.APPLICATION_M3U8,
                ContentTypeSniffer.inferFromUriOrHeaders(
                        Uri.parse("https://cdn.example.com/play"),
                        Map.of("content-type", List.of("Application/VND.Apple.MPEGURL; charset=utf-8"))));
        assertEquals(
                MimeTypes.APPLICATION_M3U8,
                ContentTypeSniffer.inferFromUriOrHeaders(
                        Uri.parse("https://cdn.example.com/play"),
                        Map.of("Content-Type", List.of("application/x-mpegurl"))));
        assertEquals(
                MimeTypes.APPLICATION_MPD,
                ContentTypeSniffer.inferFromUriOrHeaders(
                        Uri.parse("https://cdn.example.com/play"),
                        Map.of("Content-Type", List.of("application/dash+xml"))));
        assertEquals(
                MimeTypes.APPLICATION_SS,
                ContentTypeSniffer.inferFromUriOrHeaders(
                        Uri.parse("https://cdn.example.com/play"),
                        Map.of("Content-Type", List.of("application/vnd.ms-sstr+xml"))));
        assertNull(ContentTypeSniffer.inferFromUriOrHeaders(
                Uri.parse("https://cdn.example.com/play"),
                Map.of("Content-Type", List.of("text/plain; charset=utf-8"))));
    }

    @Test
    public void sniffFromPrefixDetectsM3u8WithOptionalBomAndWhitespace() {
        byte[] plain = "#EXTM3U\n#EXT-X-VERSION:3\n".getBytes(StandardCharsets.UTF_8);
        assertTrue(ContentTypeSniffer.isPossibleManifestPrefix(plain, plain.length));
        assertEquals(MimeTypes.APPLICATION_M3U8, ContentTypeSniffer.sniffFromPrefix(plain, plain.length));

        byte[] bomAndSpaces = new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF, '\r', '\n', ' ', '#', 'E', 'X', 'T', 'M', '3', 'U', '\n'};
        assertTrue(ContentTypeSniffer.isPossibleManifestPrefix(bomAndSpaces, bomAndSpaces.length));
        assertEquals(MimeTypes.APPLICATION_M3U8, ContentTypeSniffer.sniffFromPrefix(bomAndSpaces, bomAndSpaces.length));
    }

    @Test
    public void sniffFromPrefixDetectsDashAndSmoothStreamingAndRejectsHtml() {
        byte[] mpd = "<?xml version=\"1.0\"?>\n<!-- comment -->\n<MPD type=\"static\">".getBytes(StandardCharsets.UTF_8);
        assertTrue(ContentTypeSniffer.isPossibleManifestPrefix(mpd, mpd.length));
        assertEquals(MimeTypes.APPLICATION_MPD, ContentTypeSniffer.sniffFromPrefix(mpd, mpd.length));

        byte[] ss = "<SmoothStreamingMedia MajorVersion=\"2\">".getBytes(StandardCharsets.UTF_8);
        assertTrue(ContentTypeSniffer.isPossibleManifestPrefix(ss, ss.length));
        assertEquals(MimeTypes.APPLICATION_SS, ContentTypeSniffer.sniffFromPrefix(ss, ss.length));

        byte[] htmlDoc = "<!DOCTYPE html><html><body>error</body></html>".getBytes(StandardCharsets.UTF_8);
        assertNull(ContentTypeSniffer.sniffFromPrefix(htmlDoc, htmlDoc.length));

        byte[] htmlRoot = "<html><body>404</body></html>".getBytes(StandardCharsets.UTF_8);
        assertNull(ContentTypeSniffer.sniffFromPrefix(htmlRoot, htmlRoot.length));
    }

    @Test
    public void binaryMediaHeadersStopManifestSniffImmediately() {
        byte[] mp4 = new byte[]{0x00, 0x00, 0x00, 0x18, 'f', 't', 'y', 'p', 'i', 's', 'o', 'm'};
        assertFalse(ContentTypeSniffer.isPossibleManifestPrefix(mp4, mp4.length));
        assertNull(ContentTypeSniffer.sniffFromPrefix(mp4, mp4.length));

        byte[] flv = new byte[]{'F', 'L', 'V', 0x01, 0x05};
        assertFalse(ContentTypeSniffer.isPossibleManifestPrefix(flv, flv.length));
        assertNull(ContentTypeSniffer.sniffFromPrefix(flv, flv.length));

        byte[] ts = new byte[]{0x47, 0x40, 0x00, 0x10};
        assertFalse(ContentTypeSniffer.isPossibleManifestPrefix(ts, ts.length));
        assertNull(ContentTypeSniffer.sniffFromPrefix(ts, ts.length));

        byte[] mkv = new byte[]{0x1A, 0x45, (byte) 0xDF, (byte) 0xA3};
        assertFalse(ContentTypeSniffer.isPossibleManifestPrefix(mkv, mkv.length));
        assertNull(ContentTypeSniffer.sniffFromPrefix(mkv, mkv.length));
    }
}
