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

    public static void init() { getVisitorData(); }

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

    private static String getVisitorData() {
        if (!cachedVisitorData.isEmpty()) return cachedVisitorData;
        try {
            JSONObject cl = new JSONObject();
            cl.put("clientName", "ANDROID_VR"); cl.put("clientVersion", "1.60.19");
            JSONObject ctx = new JSONObject(); ctx.put("client", cl);
            JSONObject pay = new JSONObject(); pay.put("context", ctx);
            Request req = new Request.Builder().url(ytOrigin() + "/youtubei/v1/visitor_id?prettyPrint=false")
                .header("User-Agent", activeUserAgent).header("X-YouTube-Client-Name", "28")
                .header("X-YouTube-Client-Version", "1.60.19").header("Content-Type", "application/json")
                .post(RequestBody.create(pay.toString().getBytes("UTF-8"))).build();
            Response resp = client.newCall(req).execute();
            if (resp.isSuccessful() && resp.body() != null) {
                JSONObject rc = new JSONObject(resp.body().string()).optJSONObject("responseContext");
                if (rc != null) cachedVisitorData = rc.optString("visitorData", "");
            }
        } catch (Throwable ignored) {}
        return cachedVisitorData;
    }

    public static void extract(final String vid, final Callback cb) {
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            public void run() {
                String origin = ytOrigin();
                String vd = getVisitorData();
                String ck = CookieManager.getInstance().getCookie(origin);
                String[][] clients = {
                    {"ANDROID_VR", "1.60.19", "28", "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; Quest 3 Build/SQ3A.220605.009.A1) gzip", "0"},
                    {"IOS", "20.10.4", "5", "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_1 like Mac OS X;)", "0"},
                    {"TVHTML5_SIMPLY_EMBEDDED_PLAYER", "2.0", "85", "Mozilla/5.0 (SMART-TV; Linux; Tizen 6.5) AppleWebKit/537.36 (KHTML, like Gecko) SamsungBrowser/5.0 Chrome/85.0.4183.93 TV Safari/537.36", "1"},
                    {"WEB_EMBEDDED_PLAYER", "1.20241201.00.00", "56", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36", "1"},
                    {"ANDROID", "20.10.38", "3", "com.google.android.youtube/20.10.38 (Linux; U; Android 14; en_US) gzip", "0"}
                };
                for (String[] c : clients) {
                    try {
                        JSONObject cl = new JSONObject();
                        cl.put("clientName", c[0]); cl.put("clientVersion", c[1]);
                        cl.put("hl", "es"); cl.put("gl", "CO");
                        if (!vd.isEmpty()) cl.put("visitorData", vd);
                        if ("ANDROID_VR".equals(c[0])) { cl.put("deviceMake", "Oculus"); cl.put("deviceModel", "Quest 3"); cl.put("osName", "Android"); cl.put("osVersion", "12L"); }
                        else if ("IOS".equals(c[0])) { cl.put("deviceMake", "Apple"); cl.put("deviceModel", "iPhone16,2"); cl.put("osName", "iOS"); cl.put("osVersion", "18.3.1"); }
                        JSONObject ctx = new JSONObject(); ctx.put("client", cl);
                        if ("1".equals(c[4])) {
                            JSONObject tp = new JSONObject(); tp.put("embedUrl", origin + "/watch?v=" + vid);
                            ctx.put("thirdParty", tp);
                        }
                        JSONObject pay = new JSONObject();
                        pay.put("videoId", vid); pay.put("context", ctx);
                        pay.put("contentCheckOk", true); pay.put("racyCheckOk", true);
                        Request.Builder rb = new Request.Builder().url(origin + "/youtubei/v1/player?prettyPrint=false")
                            .header("User-Agent", c[3]).header("X-YouTube-Client-Name", c[2])
                            .header("X-YouTube-Client-Version", c[1]).header("Content-Type", "application/json")
                            .post(RequestBody.create(pay.toString().getBytes("UTF-8")));
                        if ("1".equals(c[4]) && ck != null && !ck.isEmpty()) {
                            rb.header("Cookie", ck);
                            String auth = buildSapisidAuth(ck, origin);
                            if (!auth.isEmpty()) rb.header("Authorization", auth);
                        }
                        Response resp = client.newCall(rb.build()).execute();
                        if (!resp.isSuccessful() || resp.body() == null) continue;
                        JSONObject root = new JSONObject(resp.body().string());
                        JSONObject ps = root.optJSONObject("playabilityStatus");
                        if (ps == null || !"OK".equals(ps.optString("status"))) continue;
                        JSONObject sd = root.optJSONObject("streamingData");
                        if (sd == null) continue;
                        final List<String> labels = new ArrayList<>();
                        final List<String> vUrls = new ArrayList<>();
                        audioLabels.clear(); audioUrls.clear();
                        subLabels.clear(); subUrls.clear();
                        JSONObject cap = root.optJSONObject("captions");
                        if (cap != null) {
                            JSONObject tr = cap.optJSONObject("playerCaptionsTracklistRenderer");
                            JSONArray ct = tr != null ? tr.optJSONArray("captionTracks") : null;
                            String firstSub = "";
                            if (ct != null) {
                                for (int i = 0; i < ct.length(); i++) {
                                    JSONObject t = ct.getJSONObject(i);
                                    String bu = t.optString("baseUrl", "");
                                    if (!bu.isEmpty()) {
                                        String vtt = bu.contains("fmt=") ? bu : (bu + (bu.contains("?") ? "&" : "?") + "fmt=vtt");
                                        if (firstSub.isEmpty()) firstSub = vtt;
                                        JSONObject nm = t.optJSONObject("name");
                                        String sName = nm != null ? nm.optString("simpleText", "") : "";
                                        if (sName.isEmpty() && nm != null && nm.optJSONArray("runs") != null) sName = nm.optJSONArray("runs").getJSONObject(0).optString("text", "");
                                        if (sName.isEmpty()) sName = t.optString("languageCode", "Sub " + (i + 1));
                                        if (!subLabels.contains(sName)) { subLabels.add(sName); subUrls.add(vtt); }
                                    }
                                }
                            }
                            if (!firstSub.isEmpty()) { subLabels.add(0, "Español (Auto)"); subUrls.add(0, firstSub + "&tlang=es"); }
                        }
                        String bestAudio = ""; int bestBr = -1;
                        JSONArray ad = sd.optJSONArray("adaptiveFormats");
                        if (ad != null) {
                            for (int i = 0; i < ad.length(); i++) {
                                JSONObject f = ad.getJSONObject(i);
                                String u = f.optString("url", "");
                                String m = f.optString("mimeType", "");
                                if (u.isEmpty()) continue;
                                if (m.startsWith("audio/")) {
                                    int br = f.optInt("bitrate", 0);
                                    if (m.contains("mp4a") && br >= bestBr) { bestAudio = u; bestBr = br; }
                                    else if (bestAudio.isEmpty()) bestAudio = u;
                                    JSONObject at = f.optJSONObject("audioTrack");
                                    String aName = at != null ? at.optString("displayName", "") : "";
                                    if (aName.isEmpty()) aName = (m.contains("mp4a") ? "AAC " : "Opus ") + (br / 1000) + " kbps";
                                    if (!audioLabels.contains(aName)) { audioLabels.add(aName); audioUrls.add(u); }
                                } else if (m.startsWith("video/")) {
                                    int h = f.optInt("height", 0);
                                    int fps = f.optInt("fps", 30);
                                    if (h <= 0) continue;
                                    String ql = h + "p" + (fps > 30 ? fps : "") + " (HQ)";
                                    int idx = labels.indexOf(ql);
                                    if (idx == -1) { labels.add(ql); vUrls.add(u); }
                                    else if (m.contains("avc1")) { vUrls.set(idx, u); }
                                }
                            }
                        }
                        JSONArray fm = sd.optJSONArray("formats");
                        if (fm != null) {
                            for (int i = 0; i < fm.length(); i++) {
                                JSONObject f = fm.getJSONObject(i);
                                String u = f.optString("url", "");
                                int h = f.optInt("height", 0);
                                if (!u.isEmpty() && h > 0) {
                                    String ql = h + "p";
                                    if (!labels.contains(ql)) { labels.add(ql); vUrls.add(u); }
                                }
                            }
                        }
                        if (!vUrls.isEmpty()) {
                            activeUserAgent = c[3];
                            pingHistoryStart(root);
                            JSONObject vdObj = root.optJSONObject("videoDetails");
                            final String title = vdObj != null ? vdObj.optString("title", "YouTube") : "YouTube";
                            final String fa = bestAudio;
                            main.post(new Runnable() { public void run() { cb.onExtracted(title, labels, vUrls, fa); } });
                            return;
                        }
                    } catch (Throwable ignored) {}
                }
                RealYtExtractor.extract(vid, new RealYtExtractor.Callback() {
                    public void onExtracted(String t, List<String> l, List<String> v, String a) {
                        if (audioLabels.isEmpty()) { audioLabels.addAll(RealYtExtractor.lastAudioLabels); audioUrls.addAll(RealYtExtractor.lastAudioUrls); }
                        if (subLabels.isEmpty()) { subLabels.addAll(RealYtExtractor.lastSubLabels); subUrls.addAll(RealYtExtractor.lastSubUrls); }
                        cb.onExtracted(t, l, v, a);
                    }
                    public void onError(String err) { cb.onError(err); }
                });
            }
        }).start();
    }
}
