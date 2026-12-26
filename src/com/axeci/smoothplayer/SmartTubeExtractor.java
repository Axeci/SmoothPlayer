package com.axeci.smoothplayer;

import android.os.Handler;
import android.os.Looper;
import android.webkit.CookieManager;
import org.json.JSONArray;
import org.json.JSONObject;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class SmartTubeExtractor {
    public interface Callback {
        void onExtracted(String title, List<String> labels, List<String> videoUrls, String audioUrl);
        void onError(String err);
    }

    public static final List<String> audioLabels = new ArrayList<>();
    public static final List<String> audioUrls = new ArrayList<>();
    public static final List<String> subLabels = new ArrayList<>();
    public static final List<String> subUrls = new ArrayList<>();
    public static volatile String activeUserAgent = "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; Quest 3 Build/SQ3A.220605.009.A1) gzip";

    private static final OkHttpClient client = new OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS).readTimeout(9, TimeUnit.SECONDS).build();

    private static String cachedVisitorData = "";
    private static String lastPlaybackUrl = "";
    private static String lastWatchtimeUrl = "";
    private static String lastCpn = "";
    private static long lastPingSec = -999L;

    private static String ytOrigin() {
        String d = String.valueOf((char) 46);
        return "https://www" + d + "youtube" + d + "com";
    }

    private static String makeCpn() {
        String c = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
        Random r = new Random();
        StringBuilder sb = new StringBuilder(16);
        for (int i = 0; i < 16; i++) sb.append(c.charAt(r.nextInt(c.length())));
        return sb.toString();
    }

    private static String buildSapisidAuth(String ck, String origin) {
        if (ck == null || ck.isEmpty()) return "";
        try {
            for (String part : ck.split(";")) {
                String p = part.trim();
                if (p.startsWith("SAPISID=") || p.startsWith("__Secure-3PAPISID=")) {
                    String sid = p.substring(p.indexOf('=') + 1);
                    long ts = System.currentTimeMillis() / 1000L;
                    MessageDigest md = MessageDigest.getInstance("SHA-1");
                    byte[] dig = md.digest((ts + " " + sid + " " + origin).getBytes("UTF-8"));
                    StringBuilder hex = new StringBuilder();
                    for (byte b : dig) hex.append(String.format("%02x", b));
                    return "SAPISIDHASH " + ts + "_" + hex.toString();
                }
            }
        } catch (Throwable ignored) {}
        return "";
    }

    public static void reportProgress(final long posMs, final long durMs) {
        if (lastWatchtimeUrl.isEmpty() || lastCpn.isEmpty()) return;
        final long sec = Math.max(0L, posMs / 1000L);
        if (Math.abs(sec - lastPingSec) < 15L) return;
        lastPingSec = sec;
        new Thread(new Runnable() {
            public void run() {
                try {
                    String origin = ytOrigin();
                    String ck = CookieManager.getInstance().getCookie(origin);
                    if (ck == null || ck.isEmpty()) return;
                    String auth = buildSapisidAuth(ck, origin);
                    float len = durMs > 0 ? (durMs / 1000f) : (sec + 60f);
                    String sep = lastWatchtimeUrl.contains("?") ? "&" : "?";
                    String u = lastWatchtimeUrl + sep + "ns=yt&el=detailpage&cpn=" + lastCpn + "&ver=2&cmt=" + sec + "&st=" + sec + "&et=" + sec + "&len=" + len + "&state=playing";
                    Request.Builder rb = new Request.Builder().url(u)
                        .header("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36")
                        .header("Origin", origin).header("Referer", origin + "/").header("Cookie", ck);
                    if (!auth.isEmpty()) rb.header("Authorization", auth);
                    Response r = client.newCall(rb.build()).execute();
                    r.close();
                } catch (Throwable ignored) {}
            }
        }).start();
    }

    private static void pingHistoryStart(JSONObject root) {
        try {
            lastPlaybackUrl = ""; lastWatchtimeUrl = ""; lastPingSec = -999L;
            JSONObject pt = root.optJSONObject("playbackTracking");
            if (pt == null) return;
            JSONObject pb = pt.optJSONObject("videostatsPlaybackUrl");
            JSONObject wt = pt.optJSONObject("videostatsWatchtimeUrl");
            if (pb != null) lastPlaybackUrl = pb.optString("baseUrl", "");
            if (wt != null) lastWatchtimeUrl = wt.optString("baseUrl", "");
            if (lastPlaybackUrl.isEmpty()) return;
            lastCpn = makeCpn();
            final String u = lastPlaybackUrl + (lastPlaybackUrl.contains("?") ? "&" : "?") + "ns=yt&el=detailpage&cpn=" + lastCpn + "&ver=2&cmt=0";
            new Thread(new Runnable() {
                public void run() {
                    try {
                        String origin = ytOrigin();
                        String ck = CookieManager.getInstance().getCookie(origin);
                        if (ck == null || ck.isEmpty()) return;
                        String auth = buildSapisidAuth(ck, origin);
                        Request.Builder rb = new Request.Builder().url(u)
                            .header("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36")
                            .header("Origin", origin).header("Referer", origin + "/").header("Cookie", ck);
                        if (!auth.isEmpty()) rb.header("Authorization", auth);
                        Response r = client.newCall(rb.build()).execute();
                        r.close();
                    } catch (Throwable ignored) {}
                }
            }).start();
        } catch (Throwable ignored) {}
    }
                            final String title = vdObj != null ? vdObj.optString("title", "YouTube") : "YouTube";
                            final String fa = bestAudio;
                            main.post(new Runnable() { public void run() { cb.onExtracted(title, labels, vUrls, fa); } });
                            return;
                        }
                    } catch (Throwable ignored) {}
                }
                main.post(new Runnable() { public void run() { cb.onError("No stream"); } });
            }
        }).start();
    }
}
