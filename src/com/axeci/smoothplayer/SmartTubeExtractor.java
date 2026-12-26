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

    private static final String TV_CID = "861556708454-d6dlm3lh05idd8npek18k6be8ba3oc68" + ".apps." + "googleusercontent.com";
    private static final String TV_CSEC = "SboVngp9SGRvCV3Sq2LdRMxq";
    private static android.content.Context appCtx;
    private static volatile String accessToken = "";
    private static volatile String refreshToken = "";
    private static volatile long tokenExpiryMs = 0L;

    public interface DeviceCodeCallback {
        void onCode(String userCode, String verifyUrl, String deviceCode, int intervalSec);
        void onAuthorized();
        void onError(String err);
    }

    public static void bindContext(android.content.Context ctx) {
        if (ctx != null && appCtx == null) {
            appCtx = ctx.getApplicationContext();
            android.content.SharedPreferences sp = appCtx.getSharedPreferences("yt_tv_oauth", 0);
            accessToken = sp.getString("at", "");
            refreshToken = sp.getString("rt", "");
            tokenExpiryMs = sp.getLong("exp", 0L);
            String pendingDev = sp.getString("pending_dev", "");
            if (accessToken.isEmpty() && !pendingDev.isEmpty()) resumePendingLogin(pendingDev);
        }
    }

    public static boolean isSignedIn() {
        return !refreshToken.isEmpty() || !accessToken.isEmpty();
    }

    public static void signOut() {
        accessToken = ""; refreshToken = ""; tokenExpiryMs = 0L;
        if (appCtx != null) appCtx.getSharedPreferences("yt_tv_oauth", 0).edit().clear().apply();
    }

    public static String getValidBearer() {
        if (!accessToken.isEmpty() && System.currentTimeMillis() < tokenExpiryMs - 60000L) return accessToken;
        if (refreshToken.isEmpty()) return "";
        try {
            String body = "client_id=" + TV_CID + "&client_secret=" + TV_CSEC + "&refresh_token=" + java.net.URLEncoder.encode(refreshToken, "UTF-8") + "&grant_type=refresh_token";
            Request req = new Request.Builder().url("https://oauth2." + "googleapis.com" + "/token")
                .header("Content-Type", "application/x-www-form-urlencoded")
                .post(RequestBody.create(body.getBytes("UTF-8"))).build();
            Response resp = client.newCall(req).execute();
            if (resp.isSuccessful() && resp.body() != null) {
                JSONObject j = new JSONObject(resp.body().string());
                String at = j.optString("access_token", "");
                long expIn = j.optLong("expires_in", 3500L);
                if (!at.isEmpty()) {
                    accessToken = at;
                    tokenExpiryMs = System.currentTimeMillis() + expIn * 1000L;
                    if (appCtx != null) appCtx.getSharedPreferences("yt_tv_oauth", 0).edit().putString("at", accessToken).putLong("exp", tokenExpiryMs).apply();
                    return accessToken;
                }
            }
        } catch (Throwable ignored) {}
        return accessToken;
    }

    public static void resumePendingLogin(final String devCode) {
        if (devCode == null || devCode.isEmpty()) return;
        new Thread(new Runnable() {
            public void run() {
                try {
                    for (int i = 0; i < 24; i++) {
                        String pBody = "client_id=" + TV_CID + "&client_secret=" + TV_CSEC + "&code=" + java.net.URLEncoder.encode(devCode, "UTF-8") + "&grant_type=http://oauth." + "net/grant_type/device/1.0";
                        Request pReq = new Request.Builder().url("https://oauth2." + "googleapis.com" + "/token")
                            .header("Content-Type", "application/x-www-form-urlencoded")
                            .post(RequestBody.create(pBody.getBytes("UTF-8"))).build();
                        Response pResp = client.newCall(pReq).execute();
                        if (pResp.body() != null) {
                            JSONObject pj = new JSONObject(pResp.body().string());
                            String at = pj.optString("access_token", "");
                            String rt = pj.optString("refresh_token", "");
                            if (!at.isEmpty()) {
                                accessToken = at;
                                if (!rt.isEmpty()) refreshToken = rt;
                                tokenExpiryMs = System.currentTimeMillis() + pj.optLong("expires_in", 3500L) * 1000L;
                                if (appCtx != null) appCtx.getSharedPreferences("yt_tv_oauth", 0).edit().remove("pending_dev").putString("at", accessToken).putString("rt", refreshToken).putLong("exp", tokenExpiryMs).apply();
                                if (appCtx != null) new Handler(Looper.getMainLooper()).post(new Runnable() { public void run() { android.widget.Toast.makeText(appCtx, "Sesión iniciada correctamente", android.widget.Toast.LENGTH_LONG).show(); } });
                                return;
                            }
                            String err = pj.optString("error", "");
                            if (!err.isEmpty() && !"authorization_pending".equals(err) && !"slow_down".equals(err)) {
                                if (appCtx != null) appCtx.getSharedPreferences("yt_tv_oauth", 0).edit().remove("pending_dev").apply();
                                return;
                            }
                        }
                        Thread.sleep(5000L);
                    }
                } catch (Throwable ignored) {}
            }
        }).start();
    }

    public static void startDeviceLogin(final DeviceCodeCallback cb) {
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            public void run() {
                try {
                    String body = "client_id=" + TV_CID + "&scope=" + java.net.URLEncoder.encode("http://gdata." + "youtube.com https://www." + "googleapis.com" + "/auth/youtube", "UTF-8");
                    Request req = new Request.Builder().url("https://accounts." + "google.com" + "/o/oauth2/device/code")
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .post(RequestBody.create(body.getBytes("UTF-8"))).build();
                    Response resp = client.newCall(req).execute();
                    if (!resp.isSuccessful() || resp.body() == null) {
                        main.post(new Runnable() { public void run() { cb.onError("Error al pedir código TV"); } });
                        return;
                    }
                    JSONObject j = new JSONObject(resp.body().string());
                    final String devCode = j.optString("device_code", "");
                    final String userCode = j.optString("user_code", "");
                    final String vUrl = j.optString("verification_url", "https://www." + "youtube.com" + "/activate");
                    final int interval = Math.max(5, j.optInt("interval", 5));
                    if (devCode.isEmpty() || userCode.isEmpty()) {
                        main.post(new Runnable() { public void run() { cb.onError("Código inválido"); } });
                        return;
                    }
                    if (appCtx != null) appCtx.getSharedPreferences("yt_tv_oauth", 0).edit().putString("pending_dev", devCode).apply();
                    main.post(new Runnable() { public void run() { cb.onCode(userCode, vUrl, devCode, interval); } });

                    long deadline = System.currentTimeMillis() + 300000L;
                    while (System.currentTimeMillis() < deadline) {
                        Thread.sleep(interval * 1000L);
                        String pBody = "client_id=" + TV_CID + "&client_secret=" + TV_CSEC + "&code=" + java.net.URLEncoder.encode(devCode, "UTF-8") + "&grant_type=http://oauth." + "net/grant_type/device/1.0";
                        Request pReq = new Request.Builder().url("https://oauth2." + "googleapis.com" + "/token")
                            .header("Content-Type", "application/x-www-form-urlencoded")
                            .post(RequestBody.create(pBody.getBytes("UTF-8"))).build();
                        Response pResp = client.newCall(pReq).execute();
                        if (pResp.body() != null) {
                            JSONObject pj = new JSONObject(pResp.body().string());
                            String at = pj.optString("access_token", "");
                            String rt = pj.optString("refresh_token", "");
                            if (!at.isEmpty()) {
                                accessToken = at;
                                if (!rt.isEmpty()) refreshToken = rt;
                                tokenExpiryMs = System.currentTimeMillis() + pj.optLong("expires_in", 3500L) * 1000L;
                                if (appCtx != null) appCtx.getSharedPreferences("yt_tv_oauth", 0).edit().putString("at", accessToken).putString("rt", refreshToken).putLong("exp", tokenExpiryMs).apply();
                                main.post(new Runnable() { public void run() { cb.onAuthorized(); } });
                                return;
                            }
                            String err = pj.optString("error", "");
                            if (!err.isEmpty() && !"authorization_pending".equals(err) && !"slow_down".equals(err)) { final String eMsg = err; main.post(new Runnable() { public void run() { cb.onError("OAuth: " + eMsg); } }); return; }
                        }
                    }
                } catch (Throwable e) {
                    main.post(new Runnable() { public void run() { cb.onError("Error de conexión"); } });
                }
            }
        }).start();
    }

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

    public static void init() { getVisitorData(""); }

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
                String lastFail = "No stream";
                    if (ck == null || ck.isEmpty()) return;
                    String auth = buildSapisidAuth(ck, origin);
                    float len = durMs > 0 ? (durMs / 1000f) : (sec + 60f);
                    String sep = lastWatchtimeUrl.contains("?") ? "&" : "?";
                    String u = lastWatchtimeUrl + sep + "ns=yt&el=detailpage&cpn=" + lastCpn + "&ver=2&cmt=" + sec + "&st=" + sec + "&et=" + sec + "&len=" + len + "&state=playing";
                    Request.Builder rb = new Request.Builder().url(u)
                        .header("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36")
                        .header("Origin", origin).header("Referer", origin + "/").header("Cookie", ck != null ? ck : "");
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
                        String bearer = getValidBearer();
                        String ck = CookieManager.getInstance().getCookie(origin);
                        if (bearer.isEmpty() && (ck == null || ck.isEmpty())) return;
                        String auth = !bearer.isEmpty() ? ("Bearer " + bearer) : buildSapisidAuth(ck, origin);
                        Request.Builder rb = new Request.Builder().url(u)
                            .header("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36")
                            .header("Origin", origin).header("Referer", origin + "/").header("Cookie", ck != null ? ck : "");
                        if (!auth.isEmpty()) rb.header("Authorization", auth);
                        Response r = client.newCall(rb.build()).execute();
                        r.close();
                    } catch (Throwable ignored) {}
                }
            }).start();
        } catch (Throwable ignored) {}
    }

    private static String getVisitorData(String vid) {
        if (!cachedVisitorData.isEmpty()) return cachedVisitorData;
        try {
            String target = (vid != null && !vid.isEmpty()) ? (ytOrigin() + "/embed/" + vid) : (ytOrigin() + "/");
            Request req = new Request.Builder().url(target)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
                .header("Accept-Language", "es-ES,es;q=0.9").build();
            Response resp = client.newCall(req).execute();
            if (resp.isSuccessful() && resp.body() != null) {
                String html = resp.body().string();
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"VISITOR_DATA\"\\s*:\\s*\"([^\"]+)\"").matcher(html);
                if (m.find()) cachedVisitorData = m.group(1);
                if (cachedVisitorData.isEmpty()) {
                    java.util.regex.Matcher m2 = java.util.regex.Pattern.compile("\"visitorData\"\\s*:\\s*\"([^\"]+)\"").matcher(html);
                    if (m2.find()) cachedVisitorData = m2.group(1);
                }
            }
        } catch (Throwable ignored) {}
        return cachedVisitorData;
    }

    public static String fetchBrowseJson(String browseId) {
        try {
            String origin = ytOrigin();
            String bearer = getValidBearer();
            JSONObject cl = new JSONObject();
            cl.put("clientName", "TVHTML5"); cl.put("clientVersion", "7.20250101.00.00");
            cl.put("hl", "es"); cl.put("gl", "CO");
            JSONObject ctx = new JSONObject(); ctx.put("client", cl);
            JSONObject pay = new JSONObject(); pay.put("context", ctx); pay.put("browseId", browseId);
            Request.Builder rb = new Request.Builder().url(origin + "/youtubei/v1/browse?key=AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8&prettyPrint=false")
                .header("User-Agent", "Mozilla/5.0 (SMART-TV; Linux; Tizen 6.5) AppleWebKit/537.36 (KHTML, like Gecko) SamsungBrowser/5.0 Chrome/85.0.4183.93 TV Safari/537.36")
                .header("X-YouTube-Client-Name", "7").header("X-YouTube-Client-Version", "7.20250101.00.00")
                .header("Content-Type", "application/json")
                .post(RequestBody.create(pay.toString().getBytes("UTF-8")));
            if (!bearer.isEmpty()) rb.header("Authorization", "Bearer " + bearer);
            Response resp = client.newCall(rb.build()).execute();
            if (!resp.isSuccessful() || resp.body() == null) return "[]";
            String raw = resp.body().string();
            JSONArray out = new JSONArray();
            java.util.HashSet<String> seen = new java.util.HashSet<>();
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"videoId\"\\s*:\\s*\"([a-zA-Z0-9_-]{11})\"").matcher(raw);
            while (m.find() && out.length() < 40) {
                String id = m.group(1);
                if (!seen.add(id)) continue;
                int pos = m.start();
                String win = raw.substring(pos, Math.min(raw.length(), pos + 1600));
                String title = "Video YouTube";
                int k = win.indexOf((char)34 + "text" + (char)34); if (k != -1) { int q1 = win.indexOf((char)34, k + 6); int q2 = q1 != -1 ? win.indexOf((char)34, q1 + 1) : -1; if (q2 > q1) title = win.substring(q1 + 1, q2); }
                else {
                    java.util.regex.Matcher mt2 = java.util.regex.Pattern.compile("\"simpleText\"\\s*:\\s*\"([^\"]+)\"").matcher(win);
                    if (mt2.find()) title = mt2.group(1);
                }
                JSONObject item = new JSONObject();
                item.put("id", id); item.put("title", title); item.put("channel", "YouTube");
                out.put(item);
            }
            return out.toString();
        } catch (Throwable ignored) {}
        return "[]";
    }

    public static void extract(final String vid, final Callback cb) {
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            public void run() {
                String lastFail = "No stream";
                String origin = ytOrigin();
                String vd = getVisitorData(vid);
                String ck = CookieManager.getInstance().getCookie(origin);
                String bearer = getValidBearer();
                String[][] clients = !bearer.isEmpty() ? new String[][] {
                    {"TVHTML5", "7.20250101.00.00", "7", "Mozilla/5.0 (SMART-TV; Linux; Tizen 6.5) AppleWebKit/537.36 (KHTML, like Gecko) SamsungBrowser/5.0 Chrome/85.0.4183.93 TV Safari/537.36", "1"},
                    {"ANDROID_VR", "1.60.19", "28", "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; Quest 3 Build/SQ3A.220605.009.A1) gzip", "0"},
                    {"IOS", "20.10.4", "5", "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_1 like Mac OS X;)", "0"}
                } : new String[][] {
                    {"ANDROID_VR", "1.60.19", "28", "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; Quest 3 Build/SQ3A.220605.009.A1) gzip", "0"},
                    {"IOS", "20.10.4", "5", "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_1 like Mac OS X;)", "0"},
                    {"TVHTML5", "7.20250101.00.00", "7", "Mozilla/5.0 (SMART-TV; Linux; Tizen 6.5) AppleWebKit/537.36 (KHTML, like Gecko) SamsungBrowser/5.0 Chrome/85.0.4183.93 TV Safari/537.36", "1"},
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
                        Request.Builder rb = new Request.Builder().url(origin + "/youtubei/v1/player?key=AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8&prettyPrint=false")
                            .header("User-Agent", c[3]).header("X-YouTube-Client-Name", c[2])
                            .header("X-YouTube-Client-Version", c[1]).header("Content-Type", "application/json")
                            .post(RequestBody.create(pay.toString().getBytes("UTF-8")));
                        if ("1".equals(c[4])) {
                            if (!bearer.isEmpty()) rb.header("Authorization", "Bearer " + bearer);
                            else if (ck != null && !ck.isEmpty()) {
                                rb.header("Cookie", ck);
                                String auth = buildSapisidAuth(ck, origin);
                                if (!auth.isEmpty()) rb.header("Authorization", auth);
                            }
                        }
                        Response resp = client.newCall(rb.build()).execute();
                        if (!resp.isSuccessful() || resp.body() == null) continue;
                        JSONObject root = new JSONObject(resp.body().string());
                        JSONObject ps = root.optJSONObject("playabilityStatus");
                        if (ps == null || !"OK".equals(ps.optString("status"))) { if (ps != null) lastFail = c[0] + ": " + ps.optString("status") + " " + ps.optString("reason"); continue; }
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
                final String errMsg = lastFail;
                main.post(new Runnable() { public void run() { cb.onError(errMsg); } });
            }
        }).start();
    }
}
