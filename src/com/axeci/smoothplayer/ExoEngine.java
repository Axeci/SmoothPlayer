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

    private static class DirectLocalHttpDataSource implements androidx.media3.datasource.DataSource {
        private java.net.Socket sock;
        private java.io.InputStream in;
        private Uri uri;
        private final java.util.Map<String, java.util.List<String>> respHeaders = new java.util.HashMap<>();

        @Override
        public void addTransferListener(androidx.media3.datasource.TransferListener l) {}

        @Override
        public long open(androidx.media3.datasource.DataSpec spec) throws java.io.IOException {
            close();
            this.uri = spec.uri;
            respHeaders.clear();
            String host = uri.getHost();
            int port = uri.getPort() > 0 ? uri.getPort() : 80;
            String path = uri.getEncodedPath();
            if (path == null || path.isEmpty()) path = "/";
            if (uri.getEncodedQuery() != null) path += "?" + uri.getEncodedQuery();

            sock = new java.net.Socket();
            sock.setTcpNoDelay(true);
            sock.setSoTimeout(45000);
            sock.connect(new java.net.InetSocketAddress(host, port), 10000);

            StringBuilder req = new StringBuilder();
            req.append("GET ").append(path).append(" HTTP/1.1\r\n");
            req.append("Host: ").append(host).append(":").append(port).append("\r\n");
            req.append("Connection: close\r\n");
            if (spec.position > 0 || spec.length != C.LENGTH_UNSET) {
                req.append("Range: bytes=").append(spec.position).append("-");
                if (spec.length != C.LENGTH_UNSET) req.append(spec.position + spec.length - 1);
                req.append("\r\n");
            }
            req.append("\r\n");

            java.io.OutputStream out = sock.getOutputStream();
            out.write(req.toString().getBytes("UTF-8"));
            out.flush();

            in = new java.io.BufferedInputStream(sock.getInputStream(), 65536);
            String statusLine = readLine(in);
            if (statusLine == null || (!statusLine.contains(" 200 ") && !statusLine.contains(" 206 "))) {
                close();
                throw new java.io.IOException("HTTP status: " + statusLine);
            }

            long contentLen = C.LENGTH_UNSET;
            String line;
            while ((line = readLine(in)) != null && !line.isEmpty()) {
                int idx = line.indexOf(':');
                if (idx > 0) {
                    String k = line.substring(0, idx).trim();
                    String v = line.substring(idx + 1).trim();
                    respHeaders.put(k, java.util.Collections.singletonList(v));
                    if (k.equalsIgnoreCase("Content-Length")) {
                        try { contentLen = Long.parseLong(v); } catch (Throwable ignored) {}
                    } else if (k.equalsIgnoreCase("Content-Range") && contentLen == C.LENGTH_UNSET) {
                        int slash = v.lastIndexOf('/');
                        if (slash > 0) {
                            try {
                                long tot = Long.parseLong(v.substring(slash + 1).trim());
                                contentLen = tot - spec.position;
                            } catch (Throwable ignored) {}
                        }
                    }
                }
            }
            return contentLen;
        }

        private static String readLine(java.io.InputStream is) throws java.io.IOException {
            java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
            int b;
            while ((b = is.read()) != -1) {
                if (b == '\n') break;
                if (b != '\r') baos.write(b);
            }
            if (b == -1 && baos.size() == 0) return null;
            return baos.toString("UTF-8");
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws java.io.IOException {
            if (in == null) return C.RESULT_END_OF_INPUT;
            int n = in.read(buffer, offset, length);
            return n == -1 ? C.RESULT_END_OF_INPUT : n;
        }

        @Override
        public Uri getUri() { return uri; }

        @Override
        public java.util.Map<String, java.util.List<String>> getResponseHeaders() { return respHeaders; }

        @Override
        public void close() {
            try { if (in != null) in.close(); } catch (Throwable ignored) {}
            try { if (sock != null) sock.close(); } catch (Throwable ignored) {}
            in = null;
            sock = null;
        }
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
            ;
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
    public void playUrlWithHeadersAndSubs(Uri uri, String referer, List<Uri> extSubs) {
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
                    if (lowU.contains("127.0.0.1") || lowU.contains("localhost")) {
                        return new DirectLocalHttpDataSource();
                    }
                    return hf.createDataSource();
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
        player.setMediaSource(src);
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
        player.seekTo(target);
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
