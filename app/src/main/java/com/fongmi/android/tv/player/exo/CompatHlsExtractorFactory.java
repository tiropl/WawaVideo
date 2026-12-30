package com.fongmi.android.tv.player.exo;

import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.util.TimestampAdjuster;
import androidx.media3.exoplayer.analytics.PlayerId;
import androidx.media3.exoplayer.hls.DefaultHlsExtractorFactory;
import androidx.media3.exoplayer.hls.HlsExtractorFactory;
import androidx.media3.exoplayer.hls.HlsMediaChunkExtractor;
import androidx.media3.extractor.ExtractorInput;
import androidx.media3.extractor.ExtractorOutput;
import androidx.media3.extractor.text.SubtitleParser;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class CompatHlsExtractorFactory implements HlsExtractorFactory {

    private static final int TS_PACKET_SIZE = 188;
    private static final byte TS_SYNC_BYTE = 0x47;
    private static final int REQUIRED_SYNC_PACKETS = 5;
    private static final int INITIAL_PEEK_BYTES = 1024;
    private static final int MAX_SCAN_BYTES = 128 * 1024;
    private static final Uri SYNTHETIC_TS_URI = Uri.parse("http://localhost/segment.ts");

    private final DefaultHlsExtractorFactory delegate = new DefaultHlsExtractorFactory();

    @NonNull
    @Override
    public HlsMediaChunkExtractor createExtractor(
            @NonNull Uri uri,
            @NonNull Format format,
            @Nullable List<Format> muxedCaptionFormats,
            @NonNull TimestampAdjuster timestampAdjuster,
            @NonNull Map<String, List<String>> responseHeaders,
            @NonNull ExtractorInput sniffingExtractorInput,
            @NonNull PlayerId playerId) throws IOException {
        boolean disguisedHint = isImageDisguisedUriOrHeaders(uri, responseHeaders);
        byte[] buffer = new byte[INITIAL_PEEK_BYTES];
        int totalRead = 0;
        int offset;
        try {
            totalRead = peekUpTo(sniffingExtractorInput, buffer, 0, INITIAL_PEEK_BYTES);
            offset = findDisguisedTsOffset(buffer, totalRead);
            boolean shouldScanFurther = offset < 0
                    && totalRead == INITIAL_PEEK_BYTES
                    && (disguisedHint || !isKnownStandardSegment(buffer, totalRead));
            if (shouldScanFurther) {
                byte[] expanded = new byte[MAX_SCAN_BYTES];
                System.arraycopy(buffer, 0, expanded, 0, totalRead);
                totalRead += peekUpTo(sniffingExtractorInput, expanded, totalRead, MAX_SCAN_BYTES - totalRead);
                buffer = expanded;
                offset = findDisguisedTsOffset(buffer, totalRead);
            }
        } finally {
            sniffingExtractorInput.resetPeekPosition();
        }
        if (offset > 0) {
            HlsMediaChunkExtractor extractor;
            try {
                extractor = delegate.createExtractor(
                        SYNTHETIC_TS_URI,
                        format,
                        muxedCaptionFormats,
                        timestampAdjuster,
                        Collections.emptyMap(),
                        new OffsetSniffExtractorInput(sniffingExtractorInput, offset),
                        playerId);
            } finally {
                sniffingExtractorInput.resetPeekPosition();
            }
            return new SkippingHlsMediaChunkExtractor(extractor, offset);
        }
        if (offset == 0 && disguisedHint) {
            return delegate.createExtractor(
                    SYNTHETIC_TS_URI,
                    format,
                    muxedCaptionFormats,
                    timestampAdjuster,
                    Collections.emptyMap(),
                    sniffingExtractorInput,
                    playerId);
        }
        return delegate.createExtractor(
                uri,
                format,
                muxedCaptionFormats,
                timestampAdjuster,
                responseHeaders,
                sniffingExtractorInput,
                playerId);
    }

    @NonNull
    @Override
    public HlsExtractorFactory setSubtitleParserFactory(@NonNull SubtitleParser.Factory subtitleParserFactory) {
        delegate.setSubtitleParserFactory(subtitleParserFactory);
        return this;
    }

    @NonNull
    @Override
    public HlsExtractorFactory experimentalParseSubtitlesDuringExtraction(boolean parseSubtitlesDuringExtraction) {
        delegate.experimentalParseSubtitlesDuringExtraction(parseSubtitlesDuringExtraction);
        return this;
    }

    @NonNull
    @Override
    public Format getOutputTextFormat(@NonNull Format sourceFormat) {
        return delegate.getOutputTextFormat(sourceFormat);
    }

    static int findDisguisedTsOffset(byte[] data, int length) {
        if (hasConsecutiveTsSync(data, length, 0)) return 0;
        if (isKnownStandardSegment(data, length)) return -1;
        int lastStart = length - (REQUIRED_SYNC_PACKETS - 1) * TS_PACKET_SIZE - 1;
        for (int i = 1; i <= lastStart; i++) {
            if (hasConsecutiveTsSync(data, length, i)) return i;
        }
        return -1;
    }

    static boolean isImageDisguisedUriOrHeaders(@Nullable Uri uri, @Nullable Map<String, List<String>> responseHeaders) {
        if (uri != null) {
            String path = uri.getPath();
            if (path != null) {
                String lower = path.toLowerCase(Locale.ROOT);
                if (lower.endsWith(".png")
                        || lower.endsWith(".jpg")
                        || lower.endsWith(".jpeg")
                        || lower.endsWith(".gif")
                        || lower.endsWith(".bmp")
                        || lower.endsWith(".webp")
                        || lower.endsWith(".ico")) {
                    return true;
                }
            }
        }
        if (responseHeaders == null || responseHeaders.isEmpty()) return false;
        for (Map.Entry<String, List<String>> entry : responseHeaders.entrySet()) {
            if (!"Content-Type".equalsIgnoreCase(entry.getKey())) continue;
            List<String> values = entry.getValue();
            if (values == null) continue;
            for (String value : values) {
                if (value != null && value.trim().toLowerCase(Locale.ROOT).startsWith("image/")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hasConsecutiveTsSync(byte[] data, int length, int start) {
        int neededEnd = start + (REQUIRED_SYNC_PACKETS - 1) * TS_PACKET_SIZE;
        if (start < 0 || neededEnd >= length) return false;
        for (int p = 0; p < REQUIRED_SYNC_PACKETS; p++) {
            if (data[start + p * TS_PACKET_SIZE] != TS_SYNC_BYTE) return false;
        }
        return true;
    }

    private static boolean isKnownStandardSegment(byte[] data, int length) {
        if (length >= 8) {
            // fMP4 box types at bytes 4..7: ftyp, styp, moof, sidx
            if (matchesAscii(data, 4, "ftyp")
                    || matchesAscii(data, 4, "styp")
                    || matchesAscii(data, 4, "moof")
                    || matchesAscii(data, 4, "sidx")) {
                return true;
            }
        }
        if (length >= 6 && matchesAscii(data, 0, "WEBVTT")) return true;
        if (length >= 3 && matchesAscii(data, 0, "ID3")) return true;
        if (length >= 2) {
            int b0 = data[0] & 0xFF;
            int b1 = data[1] & 0xFF;
            // ADTS AAC syncword (0xFFFx)
            if (b0 == 0xFF && (b1 & 0xF0) == 0xF0) return true;
            // AC3 syncword (0x0B77)
            if (b0 == 0x0B && b1 == 0x77) return true;
        }
        return false;
    }

    private static boolean matchesAscii(byte[] data, int offset, String ascii) {
        for (int i = 0; i < ascii.length(); i++) {
            if ((data[offset + i] & 0xFF) != ascii.charAt(i)) return false;
        }
        return true;
    }

    private static int peekUpTo(ExtractorInput input, byte[] target, int offset, int maxLength) throws IOException {
        int total = 0;
        while (total < maxLength) {
            int read = input.peek(target, offset + total, maxLength - total);
            if (read == C.RESULT_END_OF_INPUT) break;
            if (read > 0) total += read;
        }
        return total;
    }

    private static final class SkippingHlsMediaChunkExtractor implements HlsMediaChunkExtractor {

        private final HlsMediaChunkExtractor delegate;
        private final int skipBytes;
        private boolean skipped;

        SkippingHlsMediaChunkExtractor(HlsMediaChunkExtractor delegate, int skipBytes) {
            this.delegate = delegate;
            this.skipBytes = skipBytes;
        }

        @Override
        public void init(@NonNull ExtractorOutput extractorOutput) {
            delegate.init(extractorOutput);
        }

        @Override
        public boolean read(@NonNull ExtractorInput extractorInput) throws IOException {
            if (!skipped && extractorInput.getPosition() == 0) {
                extractorInput.skipFully(skipBytes);
                skipped = true;
            }
            return delegate.read(extractorInput);
        }

        @Override
        public boolean isPackedAudioExtractor() {
            return delegate.isPackedAudioExtractor();
        }

        @Override
        public boolean isReusable() {
            return false;
        }

        @NonNull
        @Override
        public HlsMediaChunkExtractor recreate() {
            return new SkippingHlsMediaChunkExtractor(delegate.recreate(), skipBytes);
        }

        @Override
        public void onTruncatedSegmentParsed() {
            delegate.onTruncatedSegmentParsed();
        }
    }

    private static final class OffsetSniffExtractorInput implements ExtractorInput {

        private final ExtractorInput delegate;
        private final int baseOffset;

        OffsetSniffExtractorInput(ExtractorInput delegate, int baseOffset) throws IOException {
            this.delegate = delegate;
            this.baseOffset = baseOffset;
            delegate.resetPeekPosition();
            delegate.advancePeekPosition(baseOffset);
        }

        @Override
        public int read(@NonNull byte[] buffer, int offset, int length) throws IOException {
            return delegate.read(buffer, offset, length);
        }

        @Override
        public boolean readFully(@NonNull byte[] target, int offset, int length, boolean allowEndOfInput) throws IOException {
            return delegate.readFully(target, offset, length, allowEndOfInput);
        }

        @Override
        public void readFully(@NonNull byte[] target, int offset, int length) throws IOException {
            delegate.readFully(target, offset, length);
        }

        @Override
        public int skip(int length) throws IOException {
            return delegate.skip(length);
        }

        @Override
        public boolean skipFully(int length, boolean allowEndOfInput) throws IOException {
            return delegate.skipFully(length, allowEndOfInput);
        }

        @Override
        public void skipFully(int length) throws IOException {
            delegate.skipFully(length);
        }

        @Override
        public int peek(@NonNull byte[] target, int offset, int length) throws IOException {
            return delegate.peek(target, offset, length);
        }

        @Override
        public boolean peekFully(@NonNull byte[] target, int offset, int length, boolean allowEndOfInput) throws IOException {
            return delegate.peekFully(target, offset, length, allowEndOfInput);
        }

        @Override
        public void peekFully(@NonNull byte[] target, int offset, int length) throws IOException {
            delegate.peekFully(target, offset, length);
        }

        @Override
        public boolean advancePeekPosition(int length, boolean allowEndOfInput) throws IOException {
            return delegate.advancePeekPosition(length, allowEndOfInput);
        }

        @Override
        public void advancePeekPosition(int length) throws IOException {
            delegate.advancePeekPosition(length);
        }

        @Override
        public void resetPeekPosition() {
            delegate.resetPeekPosition();
            try {
                delegate.advancePeekPosition(baseOffset);
            } catch (IOException ignored) {
            }
        }

        @Override
        public long getPeekPosition() {
            return Math.max(0, delegate.getPeekPosition() - baseOffset);
        }

        @Override
        public long getPosition() {
            return Math.max(0, delegate.getPosition() - baseOffset);
        }

        @Override
        public long getLength() {
            long length = delegate.getLength();
            return length == C.LENGTH_UNSET ? C.LENGTH_UNSET : Math.max(0, length - baseOffset);
        }

        @Override
        public <E extends Throwable> void setRetryPosition(long position, @NonNull E e) throws E {
            delegate.setRetryPosition(position + baseOffset, e);
        }
    }
}
