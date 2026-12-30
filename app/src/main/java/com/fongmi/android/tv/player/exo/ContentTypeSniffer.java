package com.fongmi.android.tv.player.exo;

import android.net.Uri;

import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.util.Util;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class ContentTypeSniffer {

    private ContentTypeSniffer() {
    }

    static boolean shouldProbe(@Nullable Uri resolvedUri, @Nullable String explicitMimeType) {
        if (resolvedUri == null) return false;
        String scheme = resolvedUri.getScheme();
        if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) return false;
        return Util.inferContentTypeForUriAndMimeType(resolvedUri, explicitMimeType) == C.CONTENT_TYPE_OTHER;
    }

    @Nullable
    static String inferFromUriOrHeaders(@Nullable Uri finalUri, @Nullable Map<String, List<String>> responseHeaders) {
        if (finalUri != null) {
            String fromUri = mimeTypeForContentType(Util.inferContentTypeForUriAndMimeType(finalUri, null));
            if (fromUri != null) return fromUri;
        }
        if (responseHeaders == null || responseHeaders.isEmpty()) return null;
        for (Map.Entry<String, List<String>> entry : responseHeaders.entrySet()) {
            if (!"Content-Type".equalsIgnoreCase(entry.getKey())) continue;
            List<String> values = entry.getValue();
            if (values == null) continue;
            for (String value : values) {
                String mime = mimeTypeFromHeader(value);
                if (mime != null) return mime;
            }
        }
        return null;
    }

    static boolean isPossibleManifestPrefix(byte[] data, int length) {
        int start = skipBomAndWhitespace(data, length);
        if (start >= length) return true;
        byte first = data[start];
        return first == '#' || first == '<';
    }

    @Nullable
    static String sniffFromPrefix(byte[] data, int length) {
        int start = skipBomAndWhitespace(data, length);
        if (start >= length) return null;
        byte first = data[start];
        if (first != '#' && first != '<') return null;
        String text = new String(data, start, length - start, StandardCharsets.UTF_8);
        if (first == '#') {
            return text.startsWith("#EXTM3U") ? MimeTypes.APPLICATION_M3U8 : null;
        }
        if (containsXmlRootTag(text, "MPD")) return MimeTypes.APPLICATION_MPD;
        if (containsXmlRootTag(text, "SmoothStreamingMedia")) return MimeTypes.APPLICATION_SS;
        return null;
    }

    @Nullable
    private static String mimeTypeForContentType(@C.ContentType int contentType) {
        return switch (contentType) {
            case C.CONTENT_TYPE_HLS -> MimeTypes.APPLICATION_M3U8;
            case C.CONTENT_TYPE_DASH -> MimeTypes.APPLICATION_MPD;
            case C.CONTENT_TYPE_SS -> MimeTypes.APPLICATION_SS;
            default -> null;
        };
    }

    @Nullable
    private static String mimeTypeFromHeader(@Nullable String rawValue) {
        if (rawValue == null) return null;
        int semicolon = rawValue.indexOf(';');
        String base = (semicolon >= 0 ? rawValue.substring(0, semicolon) : rawValue).trim().toLowerCase(Locale.ROOT);
        return switch (base) {
            case "application/vnd.apple.mpegurl",
                 "application/x-mpegurl",
                 "audio/mpegurl",
                 "audio/x-mpegurl",
                 "vnd.apple.mpegurl" -> MimeTypes.APPLICATION_M3U8;
            case "application/dash+xml" -> MimeTypes.APPLICATION_MPD;
            case "application/vnd.ms-sstr+xml" -> MimeTypes.APPLICATION_SS;
            default -> null;
        };
    }

    private static int skipBomAndWhitespace(byte[] data, int length) {
        int index = 0;
        if (length >= 3 && (data[0] & 0xFF) == 0xEF && (data[1] & 0xFF) == 0xBB && (data[2] & 0xFF) == 0xBF) {
            index = 3;
        }
        while (index < length) {
            byte b = data[index];
            if (b == ' ' || b == '\t' || b == '\r' || b == '\n') {
                index++;
            } else {
                break;
            }
        }
        return index;
    }

    private static boolean containsXmlRootTag(String text, String tagName) {
        int index = 0;
        int len = text.length();
        while (index < len) {
            while (index < len && isAsciiWhitespace(text.charAt(index))) index++;
            if (index >= len || text.charAt(index) != '<') return false;
            if (text.startsWith("<?", index)) {
                int end = text.indexOf("?>", index + 2);
                if (end < 0) return false;
                index = end + 2;
            } else if (text.startsWith("<!--", index)) {
                int end = text.indexOf("-->", index + 4);
                if (end < 0) return false;
                index = end + 3;
            } else if (regionMatchesIgnoreCase(text, index, "<!DOCTYPE")) {
                return false;
            } else {
                int nameStart = index + 1;
                if (nameStart + tagName.length() > len) return false;
                if (!text.regionMatches(nameStart, tagName, 0, tagName.length())) return false;
                if (nameStart + tagName.length() == len) return false;
                char next = text.charAt(nameStart + tagName.length());
                return isAsciiWhitespace(next) || next == '>' || next == '/';
            }
        }
        return false;
    }

    private static boolean isAsciiWhitespace(char c) {
        return c == ' ' || c == '\t' || c == '\r' || c == '\n';
    }

    private static boolean regionMatchesIgnoreCase(String text, int offset, String prefix) {
        return text.regionMatches(true, offset, prefix, 0, prefix.length());
    }
}
