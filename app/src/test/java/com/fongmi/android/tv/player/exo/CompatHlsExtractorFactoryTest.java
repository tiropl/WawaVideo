package com.fongmi.android.tv.player.exo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.net.Uri;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RunWith(RobolectricTestRunner.class)
public class CompatHlsExtractorFactoryTest {

    private static final int TS_PACKET_SIZE = 188;

    @Test
    public void normalTsAtOffsetZeroReturnsZero() {
        byte[] data = buildTsPackets(0, 6);
        assertEquals(0, CompatHlsExtractorFactory.findDisguisedTsOffset(data, data.length));
    }

    @Test
    public void disguisedPngWithFakeSyncByteFindsTrueTsOffset() {
        // \x89PNG\r\n\x1a\n -> byte 3 ('G') is 0x47, which must NOT trigger a false lock.
        byte[] pngHeader = new byte[]{(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
        int fakeBodySize = 2048;
        int expectedOffset = pngHeader.length + fakeBodySize;
        byte[] data = buildTsPackets(expectedOffset, 6);
        System.arraycopy(pngHeader, 0, data, 0, pngHeader.length);
        // Place decoy 0x47 bytes at non-periodic positions in fake PNG body
        data[pngHeader.length + TS_PACKET_SIZE] = 0x47;
        assertEquals(expectedOffset, CompatHlsExtractorFactory.findDisguisedTsOffset(data, data.length));
    }

    @Test
    public void disguisedGif89aFindsTrueTsOffset() {
        byte[] gifHeader = "GIF89a".getBytes(StandardCharsets.US_ASCII); // 'G' == 0x47 at index 0
        int expectedOffset = 512;
        byte[] data = buildTsPackets(expectedOffset, 6);
        System.arraycopy(gifHeader, 0, data, 0, gifHeader.length);
        assertEquals(expectedOffset, CompatHlsExtractorFactory.findDisguisedTsOffset(data, data.length));
    }

    @Test
    public void disguisedJpegFindsTrueTsOffset() {
        byte[] jpegHeader = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};
        int expectedOffset = 4096;
        byte[] data = buildTsPackets(expectedOffset, 6);
        System.arraycopy(jpegHeader, 0, data, 0, jpegHeader.length);
        assertEquals(expectedOffset, CompatHlsExtractorFactory.findDisguisedTsOffset(data, data.length));
    }

    @Test
    public void standardFmp4AndWebVttReturnMinusOne() {
        byte[] fmp4 = new byte[2048];
        fmp4[4] = 'f';
        fmp4[5] = 't';
        fmp4[6] = 'y';
        fmp4[7] = 'p';
        assertEquals(-1, CompatHlsExtractorFactory.findDisguisedTsOffset(fmp4, fmp4.length));

        byte[] vtt = "WEBVTT\n\n00:00.000 --> 00:05.000\nHello\n".getBytes(StandardCharsets.UTF_8);
        assertEquals(-1, CompatHlsExtractorFactory.findDisguisedTsOffset(vtt, vtt.length));
    }

    @Test
    public void detectsImageDisguisedUriAndHeaders() {
        assertTrue(CompatHlsExtractorFactory.isImageDisguisedUriOrHeaders(Uri.parse("https://cdn.example.com/seg001.png"), Map.of()));
        assertTrue(CompatHlsExtractorFactory.isImageDisguisedUriOrHeaders(Uri.parse("https://cdn.example.com/seg001.JPG?token=1"), Map.of()));
        assertTrue(CompatHlsExtractorFactory.isImageDisguisedUriOrHeaders(
                Uri.parse("https://cdn.example.com/seg001"),
                Map.of("Content-Type", List.of("image/png"))));
        assertFalse(CompatHlsExtractorFactory.isImageDisguisedUriOrHeaders(
                Uri.parse("https://cdn.example.com/seg001.ts"),
                Map.of("Content-Type", List.of("video/mp2t"))));
    }

    private static byte[] buildTsPackets(int leadingOffset, int packetCount) {
        byte[] data = new byte[leadingOffset + packetCount * TS_PACKET_SIZE];
        for (int p = 0; p < packetCount; p++) {
            data[leadingOffset + p * TS_PACKET_SIZE] = 0x47;
        }
        return data;
    }
}
