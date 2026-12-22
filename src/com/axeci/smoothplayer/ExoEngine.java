package com.axeci.smoothplayer;

import android.content.Context;
import android.net.Uri;
import android.view.Surface;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.MergingMediaSource;
import java.util.HashMap;
import java.util.Map;
import android.webkit.CookieManager;

public class ExoEngine {
    public interface Listener {
        void onVideoSize(int w, int h);
        void onReady();
        void onError(String msg);
    }

    private final ExoPlayer player;
    private final Context appCtx;
    private DefaultMediaSourceFactory mediaFactory;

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
            .setBufferDurationsMs(25000, 60000, 1200, 2000)
            .build();

        player = new ExoPlayer.Builder(appCtx)
            .setMediaSourceFactory(mediaFactory)
            .setLoadControl(loadControl)
            .build();

        player.setRepeatMode(Player.REPEAT_MODE_ONE);
        player.addListener(new Player.Listener() {
            @Override
            public void onVideoSizeChanged(VideoSize videoSize) {
                if (listener != null && videoSize.width > 0 && videoSize.height > 0) {
                    listener.onVideoSize(videoSize.width, videoSize.height);
                }
            }
            @Override
            public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_READY && listener != null) {
                    listener.onReady();
                }
            }
            @Override
            public void onPlayerError(PlaybackException error) {
                if (listener != null) {
                    listener.onError(error.getMessage() != null ? error.getMessage() : "Error ExoPlayer");
                }
            }
        });
    }

    public void setSurface(Surface s) {
        player.setVideoSurface(s);
    }

    public void playLocalOrUrl(Uri uri) { playUrlWithHeaders(uri, null); }
    public void playUrlWithHeaders(Uri uri, String referer) {
        String u = uri.toString();
        if (u.startsWith("http")) {
            String ref = (referer != null && referer.startsWith("http")) ? referer : "https://youtube.com";
            String orig = ref;
            try { Uri ru = Uri.parse(ref); orig = ru.getScheme() + "://" + ru.getHost(); } catch (Exception ignored) {}
            Map<String, String> h = new HashMap<>();
            h.put("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36");
            h.put("Referer", ref);
            h.put("Origin", orig);
            try {
                String ck = CookieManager.getInstance().getCookie(ref);
                if (ck != null && !ck.isEmpty()) h.put("Cookie", ck);
            } catch (Exception ignored) {}
            DefaultHttpDataSource.Factory hf = new DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(12000)
                .setReadTimeoutMs(15000)
                .setDefaultRequestProperties(h);
            mediaFactory = new DefaultMediaSourceFactory(appCtx).setDataSourceFactory(new DefaultDataSource.Factory(appCtx, hf));
        }
        MediaSource src = mediaFactory.createMediaSource(MediaItem.fromUri(uri));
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
            mediaFactory = new DefaultMediaSourceFactory(appCtx).setDataSourceFactory(new DefaultDataSource.Factory(appCtx, hf));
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

    public boolean isPlaying() { return player.isPlaying(); }
    public void play() { player.play(); }
    public void pause() { player.pause(); }
    public long getCurrentPosition() { return Math.max(0, player.getCurrentPosition()); }
    public long getDuration() { return Math.max(0, player.getDuration()); }
    public void seekTo(long ms) { player.seekTo(Math.max(0, ms)); }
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

    public void release() { player.release(); }
}
