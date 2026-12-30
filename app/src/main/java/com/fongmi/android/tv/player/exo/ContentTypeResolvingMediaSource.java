package com.fongmi.android.tv.player.exo;

import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Timeline;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSourceUtil;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.TransferListener;
import androidx.media3.exoplayer.source.CompositeMediaSource;
import androidx.media3.exoplayer.source.LoadEventInfo;
import androidx.media3.exoplayer.source.MediaLoadData;
import androidx.media3.exoplayer.source.MediaPeriod;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.upstream.Allocator;
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy;
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy.LoadErrorInfo;
import androidx.media3.exoplayer.upstream.Loader;

import com.fongmi.android.tv.utils.UrlUtil;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Map;

final class ContentTypeResolvingMediaSource extends CompositeMediaSource<Void>
        implements Loader.Callback<ContentTypeResolvingMediaSource.ProbeLoadable> {

    interface ChildSourceFactory {
        MediaSource create(MediaItem resolvedItem);
    }

    private static final int SNIFF_BUFFER_SIZE = 4096;
    private static final int MAX_MANIFEST_BYTES = 4 * 1024 * 1024;

    private final MediaItem mediaItem;
    private final DataSource.Factory probeDataSourceFactory;
    private final ResponseReuseDataSource.Store reuseStore;
    private final ChildSourceFactory childSourceFactory;
    private final LoadErrorHandlingPolicy loadErrorHandlingPolicy;

    @Nullable private MediaItem resolvedItem;
    @Nullable private Uri resolvedUri;
    @Nullable private MediaSource childSource;
    @Nullable private Loader loader;
    @Nullable private IOException probeError;
    private boolean released;

    ContentTypeResolvingMediaSource(
            MediaItem mediaItem,
            DataSource.Factory probeDataSourceFactory,
            ResponseReuseDataSource.Store reuseStore,
            ChildSourceFactory childSourceFactory,
            LoadErrorHandlingPolicy loadErrorHandlingPolicy) {
        this.mediaItem = mediaItem;
        this.probeDataSourceFactory = probeDataSourceFactory;
        this.reuseStore = reuseStore;
        this.childSourceFactory = childSourceFactory;
        this.loadErrorHandlingPolicy = loadErrorHandlingPolicy;
    }

    @NonNull
    @Override
    public MediaItem getMediaItem() {
        return mediaItem;
    }

    @Override
    protected void prepareSourceInternal(@Nullable TransferListener mediaTransferListener) {
        super.prepareSourceInternal(mediaTransferListener);
        released = false;
        probeError = null;
        Uri originalUri = mediaItem.localConfiguration.uri;
        resolvedUri = UrlUtil.resolveProxy(originalUri);
        resolvedItem = resolvedUri.equals(originalUri) ? mediaItem : mediaItem.buildUpon().setUri(resolvedUri).build();
        if (!ContentTypeSniffer.shouldProbe(resolvedUri, resolvedItem.localConfiguration.mimeType)) {
            prepareResolvedChild(resolvedItem);
            return;
        }
        loader = new Loader("ContentTypeProbe");
        loader.startLoading(
                new ProbeLoadable(resolvedUri, probeDataSourceFactory, reuseStore),
                this,
                loadErrorHandlingPolicy.getMinimumLoadableRetryCount(C.DATA_TYPE_MANIFEST));
    }

    @Override
    public void maybeThrowSourceInfoRefreshError() throws IOException {
        if (probeError != null) throw probeError;
        super.maybeThrowSourceInfoRefreshError();
    }

    @NonNull
    @Override
    public MediaPeriod createPeriod(@NonNull MediaPeriodId id, @NonNull Allocator allocator, long startPositionUs) {
        if (childSource == null) {
            throw new IllegalStateException("Child MediaSource has not been prepared");
        }
        return childSource.createPeriod(id, allocator, startPositionUs);
    }

    @Override
    public void releasePeriod(@NonNull MediaPeriod mediaPeriod) {
        if (childSource != null) {
            childSource.releasePeriod(mediaPeriod);
        }
    }

    @Override
    protected void onChildSourceInfoRefreshed(Void childSourceId, @NonNull MediaSource mediaSource, @NonNull Timeline newTimeline) {
        refreshSourceInfo(newTimeline);
    }

    @Override
    protected void releaseSourceInternal() {
        released = true;
        if (loader != null) {
            loader.release();
            loader = null;
        }
        reuseStore.release();
        childSource = null;
        resolvedItem = null;
        resolvedUri = null;
        probeError = null;
        super.releaseSourceInternal();
    }

    @Override
    public void onLoadCompleted(
            @NonNull ProbeLoadable loadable,
            long elapsedRealtimeMs,
            long loadDurationMs) {
        if (released || resolvedItem == null) {
            reuseStore.release();
            return;
        }
        MediaItem.Builder builder = resolvedItem.buildUpon();
        if (loadable.detectedMimeType != null) {
            builder.setMimeType(loadable.detectedMimeType);
            if (loadable.finalUri != null) {
                builder.setUri(loadable.finalUri);
            }
        }
        prepareResolvedChild(builder.build());
    }

    @Override
    public void onLoadCanceled(
            @NonNull ProbeLoadable loadable,
            long elapsedRealtimeMs,
            long loadDurationMs,
            boolean released) {
        reuseStore.release();
    }

    @NonNull
    @Override
    public Loader.LoadErrorAction onLoadError(
            @NonNull ProbeLoadable loadable,
            long elapsedRealtimeMs,
            long loadDurationMs,
            @NonNull IOException error,
            int errorCount) {
        LoadEventInfo loadEventInfo = new LoadEventInfo(
                LoadEventInfo.getNewId(),
                new DataSpec(resolvedUri != null ? resolvedUri : mediaItem.localConfiguration.uri),
                elapsedRealtimeMs);
        MediaLoadData mediaLoadData = new MediaLoadData(C.DATA_TYPE_MANIFEST);
        long retryDelayMs = loadErrorHandlingPolicy.getRetryDelayMsFor(new LoadErrorInfo(loadEventInfo, mediaLoadData, error, errorCount));
        if (retryDelayMs == C.TIME_UNSET) {
            probeError = error;
            return Loader.DONT_RETRY;
        }
        return Loader.createRetryAction(false, retryDelayMs);
    }

    private void prepareResolvedChild(MediaItem item) {
        childSource = childSourceFactory.create(item);
        prepareChildSource(null, childSource);
    }

    static final class ProbeLoadable implements Loader.Loadable {

        private final Uri requestUri;
        private final DataSource.Factory dataSourceFactory;
        private final ResponseReuseDataSource.Store reuseStore;

        private volatile boolean canceled;
        @Nullable String detectedMimeType;
        @Nullable Uri finalUri;

        ProbeLoadable(Uri requestUri, DataSource.Factory dataSourceFactory, ResponseReuseDataSource.Store reuseStore) {
            this.requestUri = requestUri;
            this.dataSourceFactory = dataSourceFactory;
            this.reuseStore = reuseStore;
        }

        @Override
        public void cancelLoad() {
            canceled = true;
        }

        @Override
        public void load() throws IOException {
            DataSource dataSource = dataSourceFactory.createDataSource();
            boolean handedOff = false;
            try {
                DataSpec spec = new DataSpec.Builder()
                        .setUri(requestUri)
                        .setPosition(0)
                        .setLength(C.LENGTH_UNSET)
                        .build();
                long openLength = dataSource.open(spec);
                if (canceled) return;
                Uri responseUri = dataSource.getUri() != null ? dataSource.getUri() : requestUri;
                Map<String, List<String>> headers = dataSource.getResponseHeaders();
                String mime = ContentTypeSniffer.inferFromUriOrHeaders(responseUri, headers);
                byte[] sniffBuffer = new byte[SNIFF_BUFFER_SIZE];
                int sniffLength = 0;
                if (mime == null) {
                    while (!canceled && sniffLength < SNIFF_BUFFER_SIZE) {
                        int read = dataSource.read(sniffBuffer, sniffLength, SNIFF_BUFFER_SIZE - sniffLength);
                        if (read == C.RESULT_END_OF_INPUT) break;
                        if (read > 0) {
                            sniffLength += read;
                            mime = ContentTypeSniffer.sniffFromPrefix(sniffBuffer, sniffLength);
                            if (mime != null || !ContentTypeSniffer.isPossibleManifestPrefix(sniffBuffer, sniffLength)) {
                                break;
                            }
                        }
                    }
                }
                if (canceled) return;
                detectedMimeType = mime;
                finalUri = responseUri;
                if (mime != null) {
                    byte[] manifestBytes = readManifestUpToLimit(dataSource, sniffBuffer, sniffLength);
                    if (manifestBytes != null && !canceled) {
                        reuseStore.putManifest(requestUri, responseUri, headers, manifestBytes);
                    }
                } else {
                    reuseStore.putOpenStream(requestUri, responseUri, headers, dataSource, sniffBuffer, sniffLength, openLength);
                    handedOff = true;
                }
            } finally {
                if (!handedOff) {
                    DataSourceUtil.closeQuietly(dataSource);
                }
            }
        }

        @Nullable
        private byte[] readManifestUpToLimit(DataSource dataSource, byte[] prefix, int prefixLength) throws IOException {
            ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(prefixLength, 1024));
            if (prefixLength > 0) {
                out.write(prefix, 0, prefixLength);
            }
            byte[] chunk = new byte[8192];
            int total = prefixLength;
            while (!canceled) {
                int read = dataSource.read(chunk, 0, chunk.length);
                if (read == C.RESULT_END_OF_INPUT) {
                    return out.toByteArray();
                }
                if (read > 0) {
                    total += read;
                    if (total > MAX_MANIFEST_BYTES) {
                        return null;
                    }
                    out.write(chunk, 0, read);
                }
            }
            return null;
        }
    }
}
