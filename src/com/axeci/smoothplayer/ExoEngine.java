package com.axeci.smoothplayer;

import android.content.Context;
import android.net.Uri;
import android.view.Surface;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.Tracks;
import androidx.media3.common.VideoSize;
import androidx.media3.common.text.Cue;
import androidx.media3.common.text.CueGroup;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.TrackSelectionParameters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.SeekParameters;
import androidx.media3.extractor.DefaultExtractorsFactory;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.MergingMediaSource;
import java.util.HashMap;
import java.util.Map;
import android.webkit.CookieManager;

public class ExoEngine {

    private static class StremioWindowDataSource implements androidx.media3.datasource.DataSource {
        private static final long CHUNK = 16L * 1024L * 1024L;
        private final DefaultHttpDataSource base;
        private androidx.media3.datasource.DataSpec origSpec;
        private long pos;
        private long remaining;

        StremioWindowDataSource(DefaultHttpDataSource base) { this.base = base; }

        @Override
        public void addTransferListener(androidx.media3.datasource.TransferListener l) { base.addTransferListener(l); }

        private long totalEntityLength = C.LENGTH_UNSET;

        @Override
        public long open(androidx.media3.datasource.DataSpec spec) throws java.io.IOException {
            this.origSpec = spec;
            this.pos = spec.position;
            this.remaining = spec.length;
            long len = openChunk();
            if (spec.length != C.LENGTH_UNSET) return spec.length;
            if (totalEntityLength != C.LENGTH_UNSET) {
                long avail = totalEntityLength - pos;
                this.remaining = avail;
                return avail;
            }
            return len;
        }

        private long openChunk() throws java.io.IOException {
            try { base.close(); } catch (Throwable ignored) {}
            long reqLen = CHUNK;
            if (remaining != C.LENGTH_UNSET && remaining > 0 && remaining < CHUNK) {
                reqLen = remaining;
            }
            androidx.media3.datasource.DataSpec sub = origSpec.buildUpon().setPosition(pos).setLength(reqLen).build();
            long r = 0;
            for (int attempt = 0; attempt < 25; attempt++) {
                try {
                    r = base.open(sub);
                    break;
                } catch (java.io.IOException e) {
                    if (attempt == 24) throw e;
                    try { base.close(); } catch (Throwable ignored) {}
                    try { Thread.sleep(400); } catch (InterruptedException ie) { throw e; }
                }
            }
            java.util.List<String> cr = base.getResponseHeaders().get("Content-Range");
            if (cr == null) cr = base.getResponseHeaders().get("content-range");
            if (cr != null && !cr.isEmpty()) {
                String v = cr.get(0);
                int slash = v.lastIndexOf('/');
                if (slash > 0) {
                    try { totalEntityLength = Long.parseLong(v.substring(slash + 1).trim()); } catch (Throwable ignored) {}
                }
            }
            return r;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws java.io.IOException {
            if (remaining != C.LENGTH_UNSET && remaining <= 0) return C.RESULT_END_OF_INPUT;
            int n = base.read(buffer, offset, length);
            if (n == C.RESULT_END_OF_INPUT) {
                if (remaining != C.LENGTH_UNSET && remaining <= 0) return C.RESULT_END_OF_INPUT;
                openChunk();
                n = base.read(buffer, offset, length);
            }
            if (n > 0) {
                pos += n;
                if (remaining != C.LENGTH_UNSET) remaining -= n;
            }
            return n;
        }

        @Override
        public Uri getUri() { return base.getUri(); }

        @Override
        public java.util.Map<String, java.util.List<String>> getResponseHeaders() { return base.getResponseHeaders(); }

        @Override
        public void close() throws java.io.IOException { base.close(); }
    }

    private volatile boolean userPaused = false;
    public interface Listener {
        void onVideoSize(int w, int h);
        void onReady();
        void onError(String msg);
        void onCueText(String text);
    }

    private final ExoPlayer player;
    private final Context appCtx;
    private DefaultMediaSourceFactory mediaFactory;
    private Uri lastUri;
    private String lastReferer;
    private boolean hadExtSubs = false;
    private int streamRetryCount = 0;
    public ExoEngine(Context ctx, final Listener listener) {
        this.appCtx = ctx;
        Map<String, String> headers = new HashMap<>();
        headers.put("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36");
        headers.put("Referer", "https://m." + "youtube" + ".com/");

        DefaultHttpDataSource.Factory httpFactory = new DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(12000)
            .setReadTimeoutMs(15000)
            .setDefaultRequestProperties(headers);

        // Soporta tanto archivos locales (content://, file://) como streams HTTP/HTTPS de YouTube
        DefaultDataSource.Factory dataFactory = new DefaultDataSource.Factory(appCtx, httpFactory);
        mediaFactory = new DefaultMediaSourceFactory(appCtx).setDataSourceFactory(dataFactory);

        DefaultLoadControl loadControl = new DefaultLoadControl.Builder()
            .setBufferDurationsMs(12000, 30000, 500, 1000)
                .setPrioritizeTimeOverSizeThresholds(true)
            .build();

        DefaultRenderersFactory rf = new DefaultRenderersFactory(appCtx)
            .setEnableDecoderFallback(true)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER);
        player = new ExoPlayer.Builder(appCtx, rf)
            .setMediaSourceFactory(mediaFactory)
            .setLoadControl(loadControl)
            .setSeekParameters(SeekParameters.CLOSEST_SYNC)
            .build();

        player.setRepeatMode(Player.REPEAT_MODE_ONE);
        player.addListener(new Player.Listener() {
            @Override
            public void onRenderedFirstFrame() {
                if (!userPaused && player != null && !player.getPlayWhenReady()) {
                    player.setPlayWhenReady(true);
                    player.play();
                }
            }
            @Override
            public void onPositionDiscontinuity(Player.PositionInfo oldPos, Player.PositionInfo newPos, int reason) {
                if (!userPaused && player != null) {
                    player.setPlayWhenReady(true);
                    player.play();
                }
            }
            @Override
            public void onVideoSizeChanged(VideoSize videoSize) {
                if (listener != null && videoSize.width > 0 && videoSize.height > 0) {
                    listener.onVideoSize(videoSize.width, videoSize.height);
                }
            }
                        @Override
            public void onIsPlayingChanged(boolean isPlaying) {
                if (isPlaying) userPaused = false;
            }
            @Override
            public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_READY) {
                    streamRetryCount = 0;
                    if (!userPaused && !player.getPlayWhenReady()) {
                        player.setPlayWhenReady(true);
                        player.play();
                    }
                }
                if (state == Player.STATE_READY && listener != null) {
                    listener.onReady();
                }
            }
            @Override
            public void onCues(CueGroup cueGroup) {
                if (listener == null) return;
                StringBuilder sb = new StringBuilder();
                if (cueGroup != null && cueGroup.cues != null) {
                    for (Cue c : cueGroup.cues) {
                        if (c.text != null && c.text.length() > 0) {
                            if (sb.length() > 0) sb.append("\n");
                            sb.append(c.text.toString());
                        }
                    }
                }
                listener.onCueText(sb.toString());
            }

            @Override
            public void onPlayerError(PlaybackException error) {
                if (hadExtSubs && lastUri != null) {
                    hadExtSubs = false;
                    long pos = getCurrentPosition();
                    playUrlWithHeadersAndSubs(lastUri, lastReferer, null);
                    if (pos > 0) seekTo(pos);
                    return;
                }
                if (lastUri != null && streamRetryCount < 3) {
                    streamRetryCount++;
                    long pos = getCurrentPosition();
                    playUrlWithHeadersAndSubs(lastUri, lastReferer, null);
                    if (pos > 0) seekTo(pos);
                    return;
                }
                if (listener != null) {
                    listener.onError(error.getMessage() != null ? error.getMessage() : "Error ExoPlayer");
                }
            }
        });
    }

    public void setSurface(Surface s) {
        player.setVideoSurface(s);
    }

    public void playLocalOrUrl(Uri uri) { playUrlWithHeadersAndSubs(uri, null, null); }
    public void playUrlWithHeaders(Uri uri, String referer) { playUrlWithHeadersAndSubs(uri, referer, null); }
    public void playUrlWithHeadersAndSubs(Uri uri, String referer, List<Uri> extSubs) { playUrlAtPosition(uri, referer, extSubs, 0); }
    public void playUrlAtPosition(Uri uri, String referer, List<Uri> extSubs, long startMs) {
        this.lastUri = uri;
        this.lastReferer = referer;
        this.hadExtSubs = (extSubs != null && !extSubs.isEmpty());
        String u = uri.toString();
        if (u.startsWith("http")) {
            String lowU = u.toLowerCase(Locale.US);
            boolean isYt = lowU.contains("googlevideo.com") || lowU.contains("youtube.com") || lowU.contains("youtu.be");
            String ref = (referer != null && referer.startsWith("http")) ? referer : (isYt ? "https://youtube.com" : null);
            Map<String, String> h = new HashMap<>();
            h.put("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36");
            if (lowU.contains("127.0.0.1") || lowU.contains("localhost")) { h.put("Connection", "keep-alive"); }
            if (ref != null) {
                String orig = ref;
                try { Uri ru = Uri.parse(ref); orig = ru.getScheme() + "://" + ru.getHost(); } catch (Exception ignored) {}
                h.put("Referer", ref);
                h.put("Origin", orig);
                try {
                    String ck = CookieManager.getInstance().getCookie(ref);
                    if (ck != null && !ck.isEmpty()) h.put("Cookie", ck);
                } catch (Exception ignored) {}
            }
            DefaultHttpDataSource.Factory hf = new DefaultHttpDataSource.Factory()
                    .setAllowCrossProtocolRedirects(true)
                    .setConnectTimeoutMs(20000)
                    .setReadTimeoutMs((lowU.contains("127.0.0.1") || lowU.contains("localhost")) ? 45000 : 25000)
                    .setDefaultRequestProperties(h);
            DefaultExtractorsFactory ef = new DefaultExtractorsFactory();
            mediaFactory = new DefaultMediaSourceFactory(appCtx, ef)
                .setDataSourceFactory(new DefaultDataSource.Factory(appCtx, new androidx.media3.datasource.DataSource.Factory() {
                @Override
                public androidx.media3.datasource.DataSource createDataSource() {
                    DefaultHttpDataSource d = hf.createDataSource();
                    if (lowU.contains("127.0.0.1") || lowU.contains("localhost")) {
                        return new StremioWindowDataSource(d);
                    }
                    return d;
                }
            }))
                .setLoadErrorHandlingPolicy(new DefaultLoadErrorHandlingPolicy(30));
        }
        MediaItem.Builder mb = new MediaItem.Builder().setUri(uri);
        if (extSubs != null && !extSubs.isEmpty()) {
            List<MediaItem.SubtitleConfiguration> subCfgs = new ArrayList<>();
            for (int i = 0; i < extSubs.size(); i++) {
                Uri su = extSubs.get(i);
                String sLow = su.toString().toLowerCase(Locale.US);
                String mime = sLow.contains(".srt") ? MimeTypes.APPLICATION_SUBRIP : ((sLow.contains(".ass") || sLow.contains(".ssa")) ? MimeTypes.TEXT_SSA : MimeTypes.TEXT_VTT);
                subCfgs.add(new MediaItem.SubtitleConfiguration.Builder(su)
                    .setMimeType(mime)
                    .setLanguage("es")
                    .setLabel("Stremio Sub #" + (i + 1))
                    .setSelectionFlags(i == 0 ? C.SELECTION_FLAG_DEFAULT : 0)
                    .build());
            }
            mb.setSubtitleConfigurations(subCfgs);
        }
        MediaSource src = mediaFactory.createMediaSource(mb.build());
        if (startMs > 0) player.setMediaSource(src, startMs); else player.setMediaSource(src);
        player.prepare();
        player.play();
    }

    public void playMerged(String videoUrl, String audioUrl) {
        try {
            Map<String, String> h = new HashMap<>();
            h.put("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36");
            h.put("Referer", "https://youtube.com");
            DefaultHttpDataSource.Factory hf = new DefaultHttpDataSource.Factory()
                    .setAllowCrossProtocolRedirects(true)
                    .setConnectTimeoutMs(12000)
                    .setReadTimeoutMs(15000)
                    .setDefaultRequestProperties(h);
            mediaFactory = new DefaultMediaSourceFactory(appCtx).setDataSourceFactory(new DefaultDataSource.Factory(appCtx, hf)).setLoadErrorHandlingPolicy(new DefaultLoadErrorHandlingPolicy(10));
            MediaSource vSrc = mediaFactory.createMediaSource(MediaItem.fromUri(Uri.parse(videoUrl)));
            if (audioUrl != null && !audioUrl.isEmpty()) {
                MediaSource aSrc = mediaFactory.createMediaSource(MediaItem.fromUri(Uri.parse(audioUrl)));
                player.setMediaSource(new MergingMediaSource(true, vSrc, aSrc));
            } else {
                player.setMediaSource(vSrc);
            }
            player.prepare();
            player.play();
        } catch (Throwable ignored) {}
    }

    public boolean isPlaying() { return player.getPlayWhenReady() && player.getPlaybackState() != Player.STATE_ENDED; }
    public void play() { player.setPlayWhenReady(true); player.play(); }
    public void pause() { player.setPlayWhenReady(false); player.pause(); }
    public long getCurrentPosition() { return Math.max(0, player.getCurrentPosition()); }
    public long getDuration() { return Math.max(0, player.getDuration()); }
    public void seekTo(long ms) {
        long target = Math.max(0, ms);
        long dur = getDuration();
        if (dur > 0 && target > dur - 500) target = dur - 500;
        boolean isHttp = lastUri != null && lastUri.toString().startsWith("http");
        long buf = player.getBufferedPosition();
        long cur = getCurrentPosition();
        if (isHttp && (target > buf + 5000 || target < cur - 15000)) {
            playUrlAtPosition(lastUri, lastReferer, null, target);
        } else {
            player.seekTo(target);
        }
        if (!userPaused) {
            player.setPlayWhenReady(true);
            player.play();
        }
    }
    public String getVideoResolution() {
        try {
            Object f = player.getClass().getMethod("getVideoFormat").invoke(player);
            if (f != null) {
                int w = f.getClass().getField("width").getInt(f);
                int h = f.getClass().getField("height").getInt(f);
                if (w > 0 && h > 0) return w + "x" + h;
            }
        } catch (Throwable ignored) {}
        return "N/A";
    }

    public String getVideoCodec() {
        try {
            Object f = player.getClass().getMethod("getVideoFormat").invoke(player);
            if (f != null) {
                Object sm = f.getClass().getField("sampleMimeType").get(f);
                Object cd = f.getClass().getField("codecs").get(f);
                String m = sm != null ? sm.toString() : (cd != null ? cd.toString() : "");
                if (m.contains("avc") || m.contains("h264")) return "H.264 (AVC)";
                if (m.contains("hevc") || m.contains("h265")) return "H.265 (HEVC)";
                if (m.contains("vp9") || m.contains("vp09")) return "VP9";
                if (m.contains("av01") || m.contains("av1")) return "AV1";
                if (!m.isEmpty()) return m.replace("video/", "").toUpperCase(java.util.Locale.US);
            }
        } catch (Throwable ignored) {}
        return "N/A";
    }

    public String getAudioCodec() {
        try {
            Object f = player.getClass().getMethod("getAudioFormat").invoke(player);
            if (f != null) {
                Object sm = f.getClass().getField("sampleMimeType").get(f);
                Object cd = f.getClass().getField("codecs").get(f);
                String m = sm != null ? sm.toString() : (cd != null ? cd.toString() : "");
                if (m.contains("mp4a") || m.contains("aac")) return "AAC";
                if (m.contains("opus")) return "Opus";
                if (m.contains("vorbis")) return "Vorbis";
                if (m.contains("ac3")) return "AC3";
                if (!m.isEmpty()) return m.replace("audio/", "").toUpperCase(java.util.Locale.US);
            }
        } catch (Throwable ignored) {}
        return "N/A";
    }

    public int getDroppedFrames() {
        try {
            Object dc = player.getClass().getMethod("getVideoDecoderCounters").invoke(player);
            if (dc != null) return dc.getClass().getField("droppedBufferCount").getInt(dc);
        } catch (Throwable ignored) {}
        return 0;
    }

    public int getBitrateKbps() {
        try {
            Object f = player.getClass().getMethod("getVideoFormat").invoke(player);
            if (f != null) {
                int br = f.getClass().getField("bitrate").getInt(f);
                if (br > 0) return br / 1000;
            }
        } catch (Throwable ignored) {}
        return 0;
    }

    public int getBufferedPercent() {
        try { return player.getBufferedPercentage(); } catch (Throwable ignored) { return 0; }
    }

    public static class TrackInfoItem {
        public String label;
        public Tracks.Group group;
        public int trackIndex;
        public boolean selected;
        public TrackInfoItem(String l, Tracks.Group g, int idx, boolean sel) {
            label = l; group = g; trackIndex = idx; selected = sel;
        }
    }

    public List<TrackInfoItem> getTracksByType(int trackType) {
        List<TrackInfoItem> out = new ArrayList<>();
        try {
            Tracks tracks = player.getCurrentTracks();
            int count = 0;
            for (Tracks.Group g : tracks.getGroups()) {
                if (g.getType() != trackType) continue;
                for (int i = 0; i < g.length; i++) {
                    if (!g.isTrackSupported(i)) continue;
                    count++;
                    Format f = g.getTrackFormat(i);
                    String lang = (f.language != null && !f.language.isEmpty() && !"und".equals(f.language)) ? new Locale(f.language).getDisplayLanguage() : "";
                    if (!lang.isEmpty()) lang = lang.substring(0, 1).toUpperCase(Locale.US) + lang.substring(1);
                    String lbl = (f.label != null && !f.label.isEmpty()) ? f.label : (!lang.isEmpty() ? lang : ("Pista #" + count));
                    if (f.label != null && !f.label.isEmpty() && !lang.isEmpty() && !f.label.toLowerCase(Locale.US).contains(lang.toLowerCase(Locale.US))) {
                        lbl = lang + " • " + f.label;
                    }
                    out.add(new TrackInfoItem(lbl, g, i, g.isTrackSelected(i)));
                }
            }
        } catch (Throwable ignored) {}
        return out;
    }

    public void selectTrack(int trackType, TrackInfoItem chosen) {
        try {
            TrackSelectionParameters.Builder b = player.getTrackSelectionParameters().buildUpon();
            b.clearOverridesOfType(trackType);
            if (chosen == null) {
                b.setTrackTypeDisabled(trackType, true);
            } else {
                b.setTrackTypeDisabled(trackType, false);
                b.addOverride(new TrackSelectionOverride(chosen.group.getMediaTrackGroup(), chosen.trackIndex));
            }
            player.setTrackSelectionParameters(b.build());
        } catch (Throwable ignored) {}
    }

    public void release() { player.release(); }
}
