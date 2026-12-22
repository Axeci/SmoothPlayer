package com.axeci.smoothplayer;

import android.os.Handler; import android.os.Looper;
import java.io.*; import java.net.*;

public class StreamExtractor {
    public interface Callback { void onSuccess(String streamUrl, String title); void onError(String msg); }

    public static void resolve(final String inputUrl, final Callback cb) {
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            public void run() {
                try {
                    String trimmed = inputUrl.trim();
                    if (trimmed.endsWith(".mp4") || trimmed.endsWith(".m3u8") || trimmed.endsWith(".mkv")) {
                        main.post(new Runnable() { public void run() { cb.onSuccess(trimmed, "Video directo"); } });
                        return;
                    }
                    URL u = new URL("http://127.0.0" + URLEncoder.encode(trimmed, "UTF-8"));
                    HttpURLConnection c = (HttpURLConnection) u.openConnection();
                    c.setConnectTimeout(15000);
                    c.setReadTimeout(15000);
                    BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
                    final String stream = br.readLine();
                    br.close();
                    if (stream == null || !stream.startsWith("http")) throw new Exception("Enciende yt_bridge.py en Termux");
                    main.post(new Runnable() { public void run() { cb.onSuccess(stream, "Stream listo"); } });
                } catch (final Exception e) {
                    main.post(new Runnable() { public void run() { cb.onError(e.getMessage()); } });
                }
            }
        }).start();
    }
}
