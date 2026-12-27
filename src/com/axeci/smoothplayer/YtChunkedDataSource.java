package com.axeci.smoothplayer;
import android.net.Uri;
import androidx.media3.common.C;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.TransferListener;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public class YtChunkedDataSource implements DataSource {
    private static final long CHUNK_SIZE = 512 * 1024L;
    private final DataSource upstream;
    private DataSpec baseSpec;
    private long nextOffset;
    private long remainingTotal;
    private long chunkRemaining;
    private boolean opened = false;

    public static class Factory implements DataSource.Factory {
        private final DataSource.Factory upstreamFactory;
        public Factory(DataSource.Factory upstreamFactory) { this.upstreamFactory = upstreamFactory; }
        @Override public DataSource createDataSource() { return new YtChunkedDataSource(upstreamFactory.createDataSource()); }
    }

    public YtChunkedDataSource(DataSource upstream) { this.upstream = upstream; }

    @Override public void addTransferListener(TransferListener tl) { upstream.addTransferListener(tl); }

    @Override
    public long open(DataSpec dataSpec) throws IOException {
        baseSpec = dataSpec;
        String host = dataSpec.uri.getHost();
        String uStr = dataSpec.uri.toString();
        String low = uStr.toLowerCase();
        boolean isAudio = low.contains("mime=audio") || low.contains("mime%3daudio") || low.contains("itag=140") || low.contains("itag=139") || low.contains("itag=251") || low.contains("itag=250") || low.contains("itag=249");
        boolean isYt = host != null && host.contains("googlevideo.com") && !isAudio && !low.contains("range=");
        if (!isYt || dataSpec.length != C.LENGTH_UNSET && dataSpec.length <= CHUNK_SIZE) {
            opened = false;
            return upstream.open(dataSpec);
        }
        opened = true;
        nextOffset = dataSpec.position;
        remainingTotal = dataSpec.length;
        long firstLen = (remainingTotal == C.LENGTH_UNSET) ? CHUNK_SIZE : Math.min(CHUNK_SIZE, remainingTotal);
        long resolved = upstream.open(dataSpec.buildUpon().setPosition(nextOffset).setLength(firstLen).build());
        chunkRemaining = (resolved == C.LENGTH_UNSET) ? firstLen : resolved;
        return remainingTotal;
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
        if (!opened) return upstream.read(buffer, offset, length);
        if (remainingTotal == 0) return C.RESULT_END_OF_INPUT;
        if (chunkRemaining == 0) {
            upstream.close();
            if (remainingTotal != C.LENGTH_UNSET && remainingTotal <= 0) return C.RESULT_END_OF_INPUT;
            long nextLen = (remainingTotal == C.LENGTH_UNSET) ? CHUNK_SIZE : Math.min(CHUNK_SIZE, remainingTotal);
            long resolved = upstream.open(baseSpec.buildUpon().setPosition(nextOffset).setLength(nextLen).build());
            if (resolved == 0) return C.RESULT_END_OF_INPUT;
            chunkRemaining = (resolved == C.LENGTH_UNSET) ? nextLen : resolved;
        }
        int toRead = (int) Math.min(length, chunkRemaining);
        int read = upstream.read(buffer, offset, toRead);
        if (read == C.RESULT_END_OF_INPUT) {
            chunkRemaining = 0;
            if (remainingTotal == C.LENGTH_UNSET) return C.RESULT_END_OF_INPUT;
            return read(buffer, offset, length);
        }
        if (read > 0) {
            nextOffset += read;
            chunkRemaining -= read;
            if (remainingTotal != C.LENGTH_UNSET) remainingTotal -= read;
        }
        return read;
    }

    @Override public Uri getUri() { return upstream.getUri(); }
    @Override public Map<String, List<String>> getResponseHeaders() { return upstream.getResponseHeaders() != null ? upstream.getResponseHeaders() : Collections.<String, List<String>>emptyMap(); }
    @Override public void close() throws IOException { opened = false; upstream.close(); }
}
