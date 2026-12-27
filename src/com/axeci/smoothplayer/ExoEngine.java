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
    private long pendingSeekMs = -1L;
    private volatile boolean userPaused = false;
    private final android.os.Handler mainHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    public interface Listener {
        void onVideoSize(int w, int h);
        void onReady();
        void onError(String msg);
        void onCueText(String text);
        void onVideoEnded();
    }

    private final ExoPlayer player;
    private final Context appCtx;
    private DefaultMediaSourceFactory mediaFactory;
    private Uri lastUri;
    private String lastMergedV, lastMergedA, lastMergedS;
    private String lastReferer;
    private boolean hadExtSubs = false;
    private int streamRetryCount = 0;
    private Surface currentSurface;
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
        DefaultDataSource.Factory dataFactory = new DefaultDataSource.Factory(appCtx, new YtChunkedDataSource.Factory(httpFactory));
        mediaFactory = new DefaultMediaSourceFactory(appCtx).setDataSourceFactory(dataFactory).setLoadErrorHandlingPolicy(new DefaultLoadErrorHandlingPolicy(6));

        DefaultLoadControl loadControl = new DefaultLoadControl.Builder()
            .setBufferDurationsMs(15000, 45000, 1500, 3000).setBackBuffer(20000, true).setPrioritizeTimeOverSizeThresholds(true)
            .build();

        player = new ExoPlayer.Builder(appCtx)
            .setMediaSourceFactory(mediaFactory)
            .setLoadControl(loadControl)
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
        LogHelper.log(appCtx, "Exo state=" + state + " pos=" + (player != null ? player.getCurrentPosition() : -1));
                if (state == Player.STATE_ENDED && listener != null) { listener.onVideoEnded(); }
                if (state == Player.STATE_READY) {
                    if (pendingSeekMs > 0) {
                        long s = pendingSeekMs;
                        pendingSeekMs = -1L;
                        player.seekTo(s);
                        player.setPlayWhenReady(true);
                        player.play();
                    }
                    streamRetryCount = 0;
                    if (!userPaused && !player.getPlayWhenReady()) {
                        player.setPlayWhenReady(true);
                        player.play();
                    }
                    if (listener != null) {
                        listener.onReady();
                    }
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
        if (streamRetryCount < 2 && lastUri != null && player != null) {
            streamRetryCount++;
            LogHelper.log(appCtx, "Reintento automatico stream #" + streamRetryCount);
            mainHandler.postDelayed(new Runnable() {
                public void run() { if (player != null) { player.prepare(); player.play(); } }
            }, 500);
            return;
        }

        LogHelper.log(appCtx, "Exo ERROR: " + error.getMessage());
                if (hadExtSubs && lastUri != null) {
                    hadExtSubs = false;
                    long pos = getCurrentPosition();
                    playUrlWithHeadersAndSubs(lastUri, lastReferer, null);
                    if (pos > 0) seekTo(pos);
                    return;
                }
                if (lastMergedV != null && streamRetryCount < 3) {
                    streamRetryCount++;
                    playMergedFull(lastMergedV, lastMergedA, lastMergedS, getCurrentPosition());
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
                    listener.onError(error.getMessage() != null ? error.getMessage() : Lang.t("auto_4f8f8b88"));
                }
            }
        });
    }

    public void setSurface(Surface s) {
        currentSurface = s;
        player.clearVideoSurface();
        if (s != null && s.isValid()) player.setVideoSurface(s);
    }

    public void playLocalOrUrl(Uri uri) { playUrlWithHeadersAndSubs(uri, null, null); }
    public void playUrlWithHeaders(Uri uri, String referer) { playUrlWithHeadersAndSubs(uri, referer, null); }
    
    public void playUrlWithHeadersAndSubs(Uri uri, String referer, List<Uri> extSubs) {
        if (uri == null) return;
        this.lastUri = uri;
        this.lastMergedV = null;
        this.lastReferer = referer;
        this.userPaused = false;
        this.streamRetryCount = 0;
        
        
        String u = uri.toString();
        boolean isStremio = u.contains("11470");
        player.setRepeatMode(isStremio ? Player.REPEAT_MODE_OFF : Player.REPEAT_MODE_ONE);
        
        player.clearMediaItems();
        if (!u.startsWith("http")) { mediaFactory = new DefaultMediaSourceFactory(appCtx); } else {
            Map<String, String> h = new HashMap<>();
            h.put("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36");
            if (!isStremio) {
                String ref = (referer != null && !referer.isEmpty()) ? referer : "https://youtube.com";
                h.put("Referer", ref);
                h.put("Origin", "https://youtube.com");
                try {
                    String ck = CookieManager.getInstance().getCookie("https://youtube.com");
                    if (ck != null && !ck.isEmpty()) h.put("Cookie", ck);
                } catch (Exception ignored) {}
            }
            DefaultHttpDataSource.Factory hf = new DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(12000)
                .setReadTimeoutMs(15000)
                .setDefaultRequestProperties(h);
            mediaFactory = new DefaultMediaSourceFactory(appCtx)
                .setDataSourceFactory(new DefaultDataSource.Factory(appCtx, new YtChunkedDataSource.Factory(hf)));
        }
        MediaItem.Builder mb = new MediaItem.Builder().setUri(uri);
        if (extSubs != null && !extSubs.isEmpty()) {
            List<MediaItem.SubtitleConfiguration> subs = new ArrayList<>();
            for (int i = 0; i < extSubs.size(); i++) {
                Uri su = extSubs.get(i);
                if (su == null) continue;
                String sLow = su.toString().toLowerCase();
                String mime = sLow.contains(".ass") || sLow.contains(".ssa") ? MimeTypes.TEXT_SSA
                            : sLow.contains(".srt") ? MimeTypes.APPLICATION_SUBRIP
                            : MimeTypes.TEXT_VTT;
                subs.add(new MediaItem.SubtitleConfiguration.Builder(su)
                    .setMimeType(mime)
                    .setLabel(Lang.t("sub_lbl") + " " + (i + 1))
                    .setSelectionFlags(i == 0 ? C.SELECTION_FLAG_DEFAULT : 0)
                    .build());
            }
            if (!subs.isEmpty()) mb.setSubtitleConfigurations(subs);
        }
        MediaSource src = mediaFactory.createMediaSource(mb.build());
        player.setMediaSource(src);
        player.prepare();
        player.play();
    }

    public void playMerged(String videoUrl, String audioUrl) {
        playMergedFull(videoUrl, audioUrl, null, 0L);
    }

        private static String uaForUrl(String url) {
        if (url == null) return RealYtExtractor.lastUserAgent;
        if (url.contains("c=IOS")) return "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)";
        if (url.contains("c=ANDROID_VR")) return "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; Quest 3 Build/SQ3A.220605.009.A1) gzip";
        if (url.contains("c=ANDROID")) return "com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip";
        if (url.contains("c=WEB") || url.contains("c=MWEB") || url.contains("c=TVHTML5")) return "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36";
        return RealYtExtractor.lastUserAgent;
    }

    public void playMergedFull(String videoUrl, String audioUrl, String subUrl, long startMs) {
        this.lastMergedV = videoUrl; this.lastMergedA = audioUrl; this.lastMergedS = subUrl;
        if (player != null) player.setRepeatMode(Player.REPEAT_MODE_OFF);
        
        player.clearMediaItems();
        player.setRepeatMode(Player.REPEAT_MODE_OFF);
        try {
            Map<String, String> h = new HashMap<>();
            h.put("User-Agent", uaForUrl(audioUrl != null && !audioUrl.isEmpty() ? audioUrl : videoUrl));
            h.put("Referer", "https://youtube.com");
            DefaultHttpDataSource.Factory hf = new DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(12000)
                .setReadTimeoutMs(15000)
                .setDefaultRequestProperties(h);
            mediaFactory = new DefaultMediaSourceFactory(appCtx)
                .setDataSourceFactory(new DefaultDataSource.Factory(appCtx, new YtChunkedDataSource.Factory(hf)))
                .setLoadErrorHandlingPolicy(new DefaultLoadErrorHandlingPolicy(2));

            MediaItem.Builder vBuilder = new MediaItem.Builder().setUri(Uri.parse(videoUrl));
            if (subUrl != null && !subUrl.isEmpty()) {
                MediaItem.SubtitleConfiguration sc = new MediaItem.SubtitleConfiguration.Builder(Uri.parse(subUrl))
                    .setMimeType(MimeTypes.TEXT_VTT)
                    .setLanguage("es")
                    .setLabel(Lang.t("auto_53eb54eb"))
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                    .build();
                vBuilder.setSubtitleConfigurations(java.util.Collections.singletonList(sc));
            }
            MediaSource vSrc = mediaFactory.createMediaSource(vBuilder.build());
            MediaSource finalSrc;
            if (audioUrl != null && !audioUrl.isEmpty()) {
                MediaSource aSrc = mediaFactory.createMediaSource(MediaItem.fromUri(Uri.parse(audioUrl)));
                finalSrc = new MergingMediaSource(true, true, vSrc, aSrc);
            } else {
                finalSrc = vSrc;
            }
            this.pendingSeekMs = -1L;
            if (currentSurface != null && currentSurface.isValid()) player.setVideoSurface(currentSurface);
            player.setMediaSource(finalSrc, Math.max(0L, startMs));
            player.prepare();
            player.setPlayWhenReady(true);
            player.play();
            
            mainHandler.removeCallbacksAndMessages(null);
        } catch (Throwable e) { LogHelper.log(appCtx, "playMergedFull err: " + e); }
    }

    public boolean isPlaying() { return player.getPlayWhenReady() && player.getPlaybackState() != Player.STATE_ENDED; }
    public void play() { player.setPlayWhenReady(true); player.play(); }
    public void pause() { player.setPlayWhenReady(false); player.pause(); }
    public long getCurrentPosition() { return Math.max(0, player.getCurrentPosition()); }
    public long getDuration() { return Math.max(0, player.getDuration()); }
    public void seekTo(long ms) {
        long target = Math.max(0, ms);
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
        } catch (Throwable e) { LogHelper.log(appCtx, "playMergedFull err: " + e); }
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
        } catch (Throwable e) { LogHelper.log(appCtx, "playMergedFull err: " + e); }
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
        } catch (Throwable e) { LogHelper.log(appCtx, "playMergedFull err: " + e); }
        return "N/A";
    }

    public int getDroppedFrames() {
        try {
            Object dc = player.getClass().getMethod("getVideoDecoderCounters").invoke(player);
            if (dc != null) return dc.getClass().getField("droppedBufferCount").getInt(dc);
        } catch (Throwable e) { LogHelper.log(appCtx, "playMergedFull err: " + e); }
        return 0;
    }

    public int getBitrateKbps() {
        try {
            Object f = player.getClass().getMethod("getVideoFormat").invoke(player);
            if (f != null) {
                int br = f.getClass().getField("bitrate").getInt(f);
                if (br > 0) return br / 1000;
            }
        } catch (Throwable e) { LogHelper.log(appCtx, "playMergedFull err: " + e); }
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
                    String lbl = (f.label != null && !f.label.isEmpty()) ? f.label : (!lang.isEmpty() ? lang : (Lang.t("auto_a9e81aa8") + count));
                    if (f.label != null && !f.label.isEmpty() && !lang.isEmpty() && !f.label.toLowerCase(Locale.US).contains(lang.toLowerCase(Locale.US))) {
                        lbl = lang + " • " + f.label;
                    }
                    out.add(new TrackInfoItem(lbl, g, i, g.isTrackSelected(i)));
                }
            }
        } catch (Throwable e) { LogHelper.log(appCtx, "playMergedFull err: " + e); }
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
        } catch (Throwable e) { LogHelper.log(appCtx, "playMergedFull err: " + e); }
    }

    public void release() { player.release(); }
}
