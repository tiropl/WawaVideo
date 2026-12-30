package com.fongmi.android.tv.player.exo;

import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSourceUtil;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.TransferListener;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

final class ResponseReuseDataSource implements DataSource {

    static final class Store {

        private final AtomicReference<Entry> pending = new AtomicReference<>();

        void putManifest(Uri requestUri, Uri finalUri, Map<String, List<String>> headers, byte[] body) {
            replace(new BufferedManifest(requestUri, finalUri, headers, body));
        }

        void putOpenStream(
                Uri requestUri,
                Uri finalUri,
                Map<String, List<String>> headers,
                DataSource upstream,
                byte[] prefix,
                int prefixLength,
                long totalLength) {
            replace(new OpenStream(requestUri, finalUri, headers, upstream, prefix, prefixLength, totalLength));
        }

        @Nullable
        Entry takeForOpen(DataSpec spec) {
            Entry entry = pending.getAndSet(null);
            if (entry == null) return null;
            if (spec.position == 0
                    && entry.matches(spec.uri)
                    && (spec.length == C.LENGTH_UNSET || entry instanceof BufferedManifest)) {
                return entry;
            }
            if (entry instanceof OpenStream) {
                entry.closeQuietly();
                return null;
            }
            if (!pending.compareAndSet(null, entry)) {
                entry.closeQuietly();
            }
            return null;
        }

        void release() {
            Entry entry = pending.getAndSet(null);
            if (entry != null) entry.closeQuietly();
        }

        private void replace(Entry next) {
            Entry previous = pending.getAndSet(next);
            if (previous != null) previous.closeQuietly();
        }
    }

    abstract static class Entry {
        final Uri requestUri;
        final Uri finalUri;
        final Map<String, List<String>> headers;

        Entry(Uri requestUri, Uri finalUri, Map<String, List<String>> headers) {
            this.requestUri = requestUri;
            this.finalUri = finalUri;
            this.headers = headers == null ? Map.of() : headers;
        }

        boolean matches(Uri uri) {
            return uri.equals(requestUri) || uri.equals(finalUri);
        }

        void closeQuietly() {
        }
    }

    static final class BufferedManifest extends Entry {
        final byte[] body;

        BufferedManifest(Uri requestUri, Uri finalUri, Map<String, List<String>> headers, byte[] body) {
            super(requestUri, finalUri, headers);
            this.body = body;
        }
    }

    static final class OpenStream extends Entry {
        final DataSource upstream;
        final byte[] prefix;
        final int prefixLength;
        final long totalLength;

        OpenStream(
                Uri requestUri,
                Uri finalUri,
                Map<String, List<String>> headers,
                DataSource upstream,
                byte[] prefix,
                int prefixLength,
                long totalLength) {
            super(requestUri, finalUri, headers);
            this.upstream = upstream;
            this.prefix = prefix;
            this.prefixLength = prefixLength;
            this.totalLength = totalLength;
        }

        @Override
        void closeQuietly() {
            DataSourceUtil.closeQuietly(upstream);
        }
    }

    static DataSource.Factory wrap(DataSource.Factory upstreamFactory, Store store) {
        return () -> new ResponseReuseDataSource(upstreamFactory.createDataSource(), store);
    }

    private final DataSource upstream;
    private final Store store;
    private final List<TransferListener> listeners = new ArrayList<>(1);

    @Nullable private BufferedManifest activeManifest;
    @Nullable private OpenStream activeStream;
    @Nullable private DataSpec activeSpec;
    private boolean delegatingUpstream;

    private int readOffset;
    private long remaining;
    @Nullable private Uri activeUri;
    private Map<String, List<String>> activeHeaders = Map.of();

    private ResponseReuseDataSource(DataSource upstream, Store store) {
        this.upstream = upstream;
        this.store = store;
    }

    @Override
    public void addTransferListener(@NonNull TransferListener transferListener) {
        listeners.add(transferListener);
        upstream.addTransferListener(transferListener);
    }

    @Override
    public long open(@NonNull DataSpec spec) throws IOException {
        Entry entry = store.takeForOpen(spec);
        if (entry instanceof BufferedManifest manifest) {
            activeSpec = spec;
            notifyTransferInitializing(spec);
            activeManifest = manifest;
            readOffset = 0;
            remaining = spec.length == C.LENGTH_UNSET ? manifest.body.length : Math.min(manifest.body.length, spec.length);
            activeUri = manifest.finalUri;
            activeHeaders = manifest.headers;
            notifyTransferStarted(spec);
            return remaining;
        }
        if (entry instanceof OpenStream stream) {
            activeSpec = spec;
            notifyTransferInitializing(spec);
            activeStream = stream;
            readOffset = 0;
            activeUri = stream.finalUri;
            activeHeaders = stream.headers;
            notifyTransferStarted(spec);
            return stream.totalLength;
        }
        delegatingUpstream = true;
        return upstream.open(spec);
    }

    @Override
    public int read(@NonNull byte[] buffer, int offset, int length) throws IOException {
        if (length == 0) return 0;
        if (activeManifest != null) {
            if (remaining == 0) return C.RESULT_END_OF_INPUT;
            int count = (int) Math.min(remaining, length);
            System.arraycopy(activeManifest.body, readOffset, buffer, offset, count);
            readOffset += count;
            remaining -= count;
            notifyBytesTransferred(count);
            return count;
        }
        if (activeStream != null) {
            if (readOffset < activeStream.prefixLength) {
                int count = Math.min(length, activeStream.prefixLength - readOffset);
                System.arraycopy(activeStream.prefix, readOffset, buffer, offset, count);
                readOffset += count;
                notifyBytesTransferred(count);
                return count;
            }
            int count = activeStream.upstream.read(buffer, offset, length);
            if (count > 0) notifyBytesTransferred(count);
            return count;
        }
        return upstream.read(buffer, offset, length);
    }

    @Nullable
    @Override
    public Uri getUri() {
        if (activeManifest != null || activeStream != null) return activeUri;
        return upstream.getUri();
    }

    @NonNull
    @Override
    public Map<String, List<String>> getResponseHeaders() {
        if (activeManifest != null || activeStream != null) return activeHeaders;
        return upstream.getResponseHeaders();
    }

    @Override
    public void close() throws IOException {
        if (activeManifest != null) {
            activeManifest = null;
            activeUri = null;
            activeHeaders = Map.of();
            readOffset = 0;
            remaining = 0;
            notifyTransferEnded();
            return;
        }
        if (activeStream != null) {
            OpenStream stream = activeStream;
            activeStream = null;
            activeUri = null;
            activeHeaders = Map.of();
            readOffset = 0;
            try {
                stream.upstream.close();
            } finally {
                notifyTransferEnded();
            }
            return;
        }
        if (delegatingUpstream) {
            delegatingUpstream = false;
            upstream.close();
        }
    }

    private void notifyTransferInitializing(DataSpec spec) {
        for (int i = 0; i < listeners.size(); i++) {
            listeners.get(i).onTransferInitializing(this, spec, true);
        }
    }

    private void notifyTransferStarted(DataSpec spec) {
        for (int i = 0; i < listeners.size(); i++) {
            listeners.get(i).onTransferStart(this, spec, true);
        }
    }

    private void notifyBytesTransferred(int count) {
        DataSpec spec = activeSpec;
        if (spec == null) return;
        for (int i = 0; i < listeners.size(); i++) {
            listeners.get(i).onBytesTransferred(this, spec, true, count);
        }
    }

    private void notifyTransferEnded() {
        DataSpec spec = activeSpec;
        activeSpec = null;
        if (spec == null) return;
        for (int i = 0; i < listeners.size(); i++) {
            listeners.get(i).onTransferEnd(this, spec, true);
        }
    }
}
