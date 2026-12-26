package com.axeci.smoothplayer;

import android.os.Handler; import android.os.Looper; import android.webkit.CookieManager;
import java.io.IOException; import java.util.*; import java.util.concurrent.TimeUnit;
import okhttp3.*;
import org.json.*;
import org.schabi.newpipe.extractor.*;
import org.schabi.newpipe.extractor.downloader.*;
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException;
import org.schabi.newpipe.extractor.localization.Localization;
import org.schabi.newpipe.extractor.stream.*;

public class RealYtExtractor {
    public static final List<String> lastAudioLabels = new ArrayList<>();
    public static final List<String> lastAudioUrls = new ArrayList<>();
    public static final List<String> lastSubLabels = new ArrayList<>();
    public static final List<String> lastSubUrls = new ArrayList<>();

    public interface Callback {
        void onExtracted(String title, List<String> labels, List<String> videoUrls, String audioUrl);
        void onError(String err);
    }

    private static boolean initialized = false;
        private static final OkHttpClient client = buildClient();
    private static OkHttpClient buildClient() {
        try {
            javax.net.ssl.TrustManager[] tm = new javax.net.ssl.TrustManager[]{ new javax.net.ssl.X509TrustManager() {
                public void checkClientTrusted(java.security.cert.X509Certificate[] c, String a) {}
                public void checkServerTrusted(java.security.cert.X509Certificate[] c, String a) {}
                public java.security.cert.X509Certificate[] getAcceptedIssuers() { return new java.security.cert.X509Certificate[0]; }
            }};
            javax.net.ssl.SSLContext sc = javax.net.ssl.SSLContext.getInstance("TLS");
            sc.init(null, tm, new java.security.SecureRandom());
            return new OkHttpClient.Builder()
                .sslSocketFactory(sc.getSocketFactory(), (javax.net.ssl.X509TrustManager) tm[0])
                .hostnameVerifier(new javax.net.ssl.HostnameVerifier() { public boolean verify(String h, javax.net.ssl.SSLSession s) { return true; } })
                .followRedirects(true).readTimeout(15, TimeUnit.SECONDS).connectTimeout(12, TimeUnit.SECONDS).build();
        } catch (Throwable e) {
            return new OkHttpClient.Builder().followRedirects(true).readTimeout(15, TimeUnit.SECONDS).connectTimeout(12, TimeUnit.SECONDS).build();
        }
    }

    public static synchronized void init() {
        if (initialized) return;
        NewPipe.init(new Downloader() {
            @Override
            public org.schabi.newpipe.extractor.downloader.Response execute(org.schabi.newpipe.extractor.downloader.Request request) throws IOException, ReCaptchaException {
                okhttp3.Request.Builder rb = new okhttp3.Request.Builder().url(request.url());
                rb.addHeader("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36");
                try {
                    String d = String.valueOf((char)46);
                    String ck = CookieManager.getInstance().getCookie("https://www" + d + "youtube" + d + "com");
                    if (ck != null && !ck.isEmpty()) rb.addHeader("Cookie", ck);
                } catch (Throwable e) { lastErr = e.getClass().getSimpleName() + ": " + e.getMessage(); }
                for (Map.Entry<String, List<String>> e : request.headers().entrySet()) {
                    for (String val : e.getValue()) rb.addHeader(e.getKey(), val);
                }
                if (request.dataToSend() != null) rb.method(request.httpMethod(), RequestBody.create(request.dataToSend()));
                else if ("POST".equalsIgnoreCase(request.httpMethod())) rb.post(RequestBody.create(new byte[0]));
                okhttp3.Response resp = client.newCall(rb.build()).execute();
                if (resp.code() == 429) throw new ReCaptchaException("reCaptcha", request.url());
                String body = resp.body() != null ? resp.body().string() : "";
                return new org.schabi.newpipe.extractor.downloader.Response(resp.code(), resp.message(), resp.headers().toMultimap(), body, resp.request().url().toString());
            }
        }, new Localization("es", "ES"));
        initialized = true;
    }

        private static boolean hasHardwareAv1() {
        try {
            android.media.MediaCodecList list = new android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS);
            for (android.media.MediaCodecInfo info : list.getCodecInfos()) {
                if (info.isEncoder()) continue;
                String name = info.getName().toLowerCase();
                if (name.contains("c2.android") || name.contains("omx.google")) continue;
                for (String type : info.getSupportedTypes()) {
                    if ("video/av01".equalsIgnoreCase(type)) return true;
                }
            }
        } catch (Throwable e) { lastErr = e.getClass().getSimpleName() + ": " + e.getMessage(); }
        return false;
    }

    
    private static String lastErr = "";
    private static boolean tryInnerTube(String vid, boolean hwAv1, final Handler main, final Callback cb, String d, String s) {
        String apiUrl = "https:" + s + s + "www" + d + "youtube" + d + "com" + s + "youtubei" + s + "v1" + s + "player?prettyPrint=false";
        String ck = "";
        try { ck = CookieManager.getInstance().getCookie("https:" + s + s + "www" + d + "youtube" + d + "com"); } catch (Throwable ignored) {}
        String[][] clients = new String[][]{
            {"ANDROID_VR", "1.60.19", "28", "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; Quest 3 Build/SQ3A.220605.009.A1) gzip"},
            {"IOS", "20.10.4", "5", "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"},
            {"ANDROID", "20.10.38", "3", "com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip"},
            {"TVHTML5_SIMPLY_EMBEDDED_PLAYER", "2.0", "85", "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version"}
        };
        for (String[] c : clients) {
            try {
                JSONObject cl = new JSONObject();
                cl.put("clientName", c[0]); cl.put("clientVersion", c[1]); cl.put("hl", "es"); cl.put("gl", "CO");
                if ("ANDROID_VR".equals(c[0])) { cl.put("deviceMake", "Oculus"); cl.put("deviceModel", "Quest 3"); cl.put("androidSdkVersion", 32); cl.put("osName", "Android"); cl.put("osVersion", "12L"); }
                else if ("IOS".equals(c[0])) { cl.put("deviceMake", "Apple"); cl.put("deviceModel", "iPhone16,2"); cl.put("osName", "iPhone"); cl.put("osVersion", "18.3.2.22D82"); }
                else if ("ANDROID".equals(c[0])) { cl.put("androidSdkVersion", 34); cl.put("osName", "Android"); cl.put("osVersion", "14"); }
                JSONObject ctx = new JSONObject(); ctx.put("client", cl);
                if (c[0].contains("EMBEDDED")) {
                    JSONObject tp = new JSONObject(); tp.put("embedUrl", "https:" + s + s + "www" + d + "youtube" + d + "com" + s);
                    ctx.put("thirdParty", tp);
                }
                JSONObject pay = new JSONObject(); pay.put("videoId", vid); pay.put("context", ctx); pay.put("contentCheckOk", true); pay.put("racyCheckOk", true);
                okhttp3.Request.Builder rb = new okhttp3.Request.Builder().url(apiUrl)
                    .header("User-Agent", c[3])
                    .header("X-YouTube-Client-Name", c[2])
                    .header("X-YouTube-Client-Version", c[1])
                    .header("Origin", "https:" + s + s + "www" + d + "youtube" + d + "com")
                    .header("Referer", "https:" + s + s + "www" + d + "youtube" + d + "com" + s + "watch?v=" + vid)
                    .header("Content-Type", "application/json")
                    .post(RequestBody.create(pay.toString().getBytes("UTF-8")));
                if (ck != null && !ck.isEmpty()) rb.header("Cookie", ck);
                okhttp3.Response resp = client.newCall(rb.build()).execute();
                if (!resp.isSuccessful() || resp.body() == null) continue;
                JSONObject root = new JSONObject(resp.body().string());
                lastAudioLabels.clear(); lastAudioUrls.clear(); lastSubLabels.clear(); lastSubUrls.clear();
                    try {
                        org.json.JSONObject caps = root.optJSONObject("captions");
                        if (caps != null) {
                            org.json.JSONObject ptr = caps.optJSONObject("playerCaptionsTracklistRenderer");
                            org.json.JSONArray cts = ptr != null ? ptr.optJSONArray("captionTracks") : null;
                            if (cts != null && cts.length() > 0) {
                                String firstBase = "";
                                for (int ci = 0; ci < cts.length(); ci++) {
                                    org.json.JSONObject ct = cts.getJSONObject(ci);
                                    String bUrl = ct.optString("baseUrl", "");
                                    if (bUrl.isEmpty()) continue;
                                    if (firstBase.isEmpty()) firstBase = bUrl;
                                    org.json.JSONObject nm = ct.optJSONObject("name");
                                    String sLbl = nm != null ? nm.optString("simpleText", ct.optString("languageCode", "Sub")) : ct.optString("languageCode", "Sub");
                                    String vttUrl = bUrl.contains("fmt=") ? bUrl : (bUrl + "&fmt=vtt");
                                    if (!lastSubLabels.contains(sLbl)) {
                                        lastSubLabels.add(sLbl);
                                        lastSubUrls.add(vttUrl);
                                    }
                                }
                                if (!firstBase.isEmpty() && !lastSubLabels.contains(Lang.t("auto_e28176e2"))) {
                                    String trUrl = (firstBase.contains("fmt=") ? firstBase : (firstBase + "&fmt=vtt")) + "&tlang=es";
                                    lastSubLabels.add(0, Lang.t("auto_e28176e2"));
                                    lastSubUrls.add(0, trUrl);
                                }
                            }
                        }
                    } catch (Throwable ignored) {}
                    JSONObject sd = root.optJSONObject("streamingData");
                if (sd == null) continue;
                final String title = root.optJSONObject("videoDetails") != null ? root.getJSONObject("videoDetails").optString("title", Lang.t("auto_0c4158cf")) : Lang.t("auto_0c4158cf");
                final List<String> labels = new ArrayList<>(), vUrls = new ArrayList<>();
                String hls = sd.optString("hlsManifestUrl", "");
                String bestAudio = ""; int bestBr = 0;
                JSONArray ad = sd.optJSONArray("adaptiveFormats");
                if (ad != null) {
                    for (int i = 0; i < ad.length(); i++) {
                        JSONObject f = ad.getJSONObject(i); String u = f.optString("url", ""); String m = f.optString("mimeType", "").toLowerCase();
                        if (!u.isEmpty() && m.startsWith("audio/")) {
                            int br = f.optInt("bitrate", 0);
                            if (m.contains("mp4a") && br >= bestBr) { bestAudio = u; bestBr = br; }
                            else if (bestAudio.isEmpty()) bestAudio = u;
                        }
                    }
                    for (int i = 0; i < ad.length(); i++) {
                        JSONObject f = ad.getJSONObject(i); String u = f.optString("url", ""); String m = f.optString("mimeType", "").toLowerCase();
                        if (u.isEmpty() || !m.startsWith("video/") || (!hwAv1 && m.contains("av01"))) continue;
                        String q = f.optString("qualityLabel", ""); if (q.isEmpty()) { int h = f.optInt("height", 0); int fps = f.optInt("fps", 30); if (h > 0) q = h + "p" + (fps >= 50 ? fps : ""); } if (q.isEmpty()) continue;
                        String ql = q + " (HQ)"; int idx = labels.indexOf(ql);
                        if (idx == -1) { labels.add(ql); vUrls.add(u); } else if (m.contains("avc1")) vUrls.set(idx, u);
                    }
                }
                JSONArray fm = sd.optJSONArray("formats");
                if (fm != null) {
                    for (int i = 0; i < fm.length(); i++) {
                        JSONObject f = fm.getJSONObject(i); String u = f.optString("url", ""); String q = f.optString("qualityLabel", "");
                        if (!u.isEmpty() && !q.isEmpty() && !labels.contains(q)) { labels.add(q); vUrls.add(u); }
                    }
                }
                if (!hls.isEmpty()) { labels.add("Auto HD (HLS)"); vUrls.add(hls); }
                if (!vUrls.isEmpty()) {
                    final String fa = bestAudio;
                    main.post(new Runnable() { public void run() { cb.onExtracted(title, labels, vUrls, fa); } });
                    return true;
                }
            } catch (Throwable ignored) {}
        }
        return false;
    }

        private static String ytAccessToken = "", ytRefreshToken = "";
    private static long ytTokenExpiry = 0L;
    private static final String TV_CID = "861556708454-d6dlm3lh05idd8npek18k6be8ba3oc68" + String.valueOf((char)46) + "apps" + String.valueOf((char)46) + "googleusercontent" + String.valueOf((char)46) + "com";
    private static final String TV_CSEC = "SboVhoG9s0rNafixDdGGtahp";
    public interface DeviceCodeCallback { void onCode(String u, String v, String d, int i); void onAuthorized(); void onError(String e); }
    public static void loadSavedAuth(android.content.Context c) { android.content.SharedPreferences sp = c.getSharedPreferences("yt_oauth", 0); ytRefreshToken = sp.getString("rt", ""); ytAccessToken = sp.getString("at", ""); ytTokenExpiry = sp.getLong("exp", 0L); }
    public static boolean isSignedIn(android.content.Context c) { if (ytRefreshToken.isEmpty()) loadSavedAuth(c); return !ytRefreshToken.isEmpty(); }
    public static void signOut(android.content.Context c) { ytRefreshToken = ""; ytAccessToken = ""; ytTokenExpiry = 0L; c.getSharedPreferences("yt_oauth", 0).edit().clear().apply(); }
    public static String getValidBearer(android.content.Context c) {
        if (c != null && ytRefreshToken.isEmpty()) loadSavedAuth(c);
        if (ytRefreshToken.isEmpty()) return "";
        if (!ytAccessToken.isEmpty() && System.currentTimeMillis() < ytTokenExpiry - 60000L) return ytAccessToken;
        try {
            String u = "https:" + String.valueOf((char)47) + String.valueOf((char)47) + "oauth2" + String.valueOf((char)46) + "googleapis" + String.valueOf((char)46) + "com" + String.valueOf((char)47) + "token";
            String f = "client_id=" + TV_CID + "&client_secret=" + TV_CSEC + "&refresh_token=" + java.net.URLEncoder.encode(ytRefreshToken, "UTF-8") + "&grant_type=refresh_token";
            okhttp3.Response r = client.newCall(new okhttp3.Request.Builder().url(u).post(okhttp3.RequestBody.create(f, okhttp3.MediaType.parse("application/x-www-form-urlencoded"))).build()).execute();
            if (r.isSuccessful() && r.body() != null) {
                JSONObject j = new JSONObject(r.body().string());
                ytAccessToken = j.optString("access_token", ""); ytTokenExpiry = System.currentTimeMillis() + (j.optLong("expires_in", 3500L) * 1000L);
                if (c != null) c.getSharedPreferences("yt_oauth", 0).edit().putString("at", ytAccessToken).putLong("exp", ytTokenExpiry).apply();
            }
        } catch (Throwable ignored) {}
        return ytAccessToken;
    }

    private static String pendingDeviceCode = "";
    private static DeviceCodeCallback pendingAuthCb = null;

    public static void checkPendingAuthNow(final android.content.Context ctx) {
        if (pendingDeviceCode.isEmpty() || pendingAuthCb == null || !ytRefreshToken.isEmpty()) return;
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() { public void run() {
            try {
                String tokUrl = "https:" + String.valueOf((char)47) + String.valueOf((char)47) + "oauth2" + String.valueOf((char)46) + "googleapis" + String.valueOf((char)46) + "com" + String.valueOf((char)47) + "token";
                String[] grants = new String[]{
                    "http:" + String.valueOf((char)47) + String.valueOf((char)47) + "oauth" + String.valueOf((char)46) + "net" + String.valueOf((char)47) + "grant_type" + String.valueOf((char)47) + "device" + String.valueOf((char)47) + "1" + String.valueOf((char)46) + "0",
                    "urn:ietf:params:oauth:grant-type:device_code"
                };
                String lastJson = "";
                for (String gt : grants) {
                    String pForm = "client_id=" + TV_CID + "&client_secret=" + TV_CSEC + "&code=" + pendingDeviceCode + "&device_code=" + pendingDeviceCode + "&grant_type=" + java.net.URLEncoder.encode(gt, "UTF-8");
                    okhttp3.Response tr = client.newCall(new okhttp3.Request.Builder().url(tokUrl)
                        .post(okhttp3.RequestBody.create(pForm, okhttp3.MediaType.parse("application/x-www-form-urlencoded"))).build()).execute();
                    if (tr.body() != null) {
                        lastJson = tr.body().string();
                        JSONObject tj = new JSONObject(lastJson);
                        if (tj.has("refresh_token") || tj.has("access_token")) {
                            ytRefreshToken = tj.optString("refresh_token", "ok");
                            ytAccessToken = tj.optString("access_token", "");
                            ytTokenExpiry = System.currentTimeMillis() + (tj.optLong("expires_in", 3500L) * 1000L);
                            ctx.getSharedPreferences("yt_oauth", 0).edit().putString("rt", ytRefreshToken).putString("at", ytAccessToken).putLong("exp", ytTokenExpiry).apply();
                            pendingDeviceCode = "";
                            final DeviceCodeCallback cb = pendingAuthCb; pendingAuthCb = null;
                            if (cb != null) main.post(new Runnable() { public void run() { cb.onAuthorized(); } });
                            return;
                        }
                    }
                }
                final String show = lastJson.length() > 140 ? lastJson.substring(0, 140) : lastJson;
                final DeviceCodeCallback cb = pendingAuthCb;
                if (cb != null) main.post(new Runnable() { public void run() { cb.onError(show); } });
            } catch (final Throwable ex) {
                final DeviceCodeCallback cb = pendingAuthCb;
                if (cb != null) main.post(new Runnable() { public void run() { cb.onError("Ex: " + ex.getMessage()); } });
            }
        }}).start();
    }

    public static void startDeviceAuth(final android.content.Context ctx, final DeviceCodeCallback cb) {
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() { public void run() {
            try {
                String s = String.valueOf((char)47), d = String.valueOf((char)46);
                String u = "https:" + s + s + "oauth2" + d + "googleapis" + d + "com" + s + "device" + s + "code";
                String scope = java.net.URLEncoder.encode("https:" + s + s + "www" + d + "googleapis" + d + "com" + s + "auth" + s + "youtube", "UTF-8");
                String form = "client_id=" + TV_CID + "&scope=" + scope;
                okhttp3.Request req = new okhttp3.Request.Builder().url(u)
                    .post(okhttp3.RequestBody.create(form, okhttp3.MediaType.parse("application/x-www-form-urlencoded"))).build();
                okhttp3.Response r = client.newCall(req).execute();
                if (!r.isSuccessful() || r.body() == null) throw new IOException("HTTP " + r.code());
                JSONObject j = new JSONObject(r.body().string());
                final String userCode = j.optString("user_code", "");
                final String devCode = j.optString("device_code", ""); pendingDeviceCode = devCode; pendingAuthCb = cb;
                final String vUrl = j.optString("verification_url", "youtube" + d + "com" + s + "activate");
                final int iv = Math.max(5, j.optInt("interval", 5));
                main.post(new Runnable() { public void run() { cb.onCode(userCode, vUrl, devCode, iv); } });

                String tokUrl = "https:" + s + s + "oauth2" + d + "googleapis" + d + "com" + s + "token";
                for (int k = 0; k < 60; k++) {
                    Thread.sleep(iv * 1000L);
                    String pForm = "client_id=" + TV_CID + "&client_secret=" + TV_CSEC + "&device_code=" + devCode + "&grant_type=" + java.net.URLEncoder.encode("urn:ietf:params:oauth:grant-type:device_code", "UTF-8");
                    okhttp3.Response tr = client.newCall(new okhttp3.Request.Builder().url(tokUrl)
                        .post(okhttp3.RequestBody.create(pForm, okhttp3.MediaType.parse("application/x-www-form-urlencoded"))).build()).execute();
                    if (tr.body() != null) {
                        JSONObject tj = new JSONObject(tr.body().string());
                        if (tj.has("refresh_token") && ytRefreshToken.isEmpty()) { pendingDeviceCode = ""; pendingAuthCb = null;
                            ytRefreshToken = tj.optString("refresh_token", "");
                            ytAccessToken = tj.optString("access_token", "");
                            ytTokenExpiry = System.currentTimeMillis() + (tj.optLong("expires_in", 3500L) * 1000L);
                            ctx.getSharedPreferences("yt_oauth", 0).edit().putString("rt", ytRefreshToken).putString("at", ytAccessToken).putLong("exp", ytTokenExpiry).apply();
                            main.post(new Runnable() { public void run() { cb.onAuthorized(); } });
                            return;
                        }
                        String err = tj.optString("error", "");
                        if (!err.isEmpty() && !"authorization_pending".equals(err) && !"slow_down".equals(err)) break;
                    }
                }
            } catch (final Throwable e) {
                main.post(new Runnable() { public void run() { cb.onError(e.getMessage() != null ? e.getMessage() : "Error OAuth"); } });
            }
        }}).start();
    }

    public static class FeedItem {
        public String id, title, channel, thumb;
    }
    public interface FeedCallback {
        void onFeed(List<FeedItem> items, String nextContinuation);
        void onError(String err);
    }
    public static void loadFeed(String continuation, FeedCallback cb) {
        queryInnerTubeFeed("browse", "FEwhat_to_watch", null, continuation, cb);
    }
    public static void searchFeed(String query, String continuation, FeedCallback cb) {
        queryInnerTubeFeed("search", null, query, continuation, cb);
    }
    private static void queryInnerTubeFeed(final String ep, final String browseId, final String query, final String cont, final FeedCallback cb) {
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            public void run() {
                try {
                    String s = String.valueOf((char)47), d = String.valueOf((char)46); String url = "https:" + s + s + "www" + d + "youtube" + d + "com" + s + "youtubei" + s + "v1" + s + ep + "?prettyPrint=false";
                    JSONObject cl = new JSONObject();
                    cl.put("clientName", "ANDROID");
                    cl.put("clientVersion", "19.09.37");
                    cl.put("androidSdkVersion", 30);
                    cl.put("hl", "es");
                    cl.put("gl", "CO");
                    JSONObject ctx = new JSONObject();
                    ctx.put("client", cl);
                    JSONObject body = new JSONObject();
                    body.put("context", ctx);
                    if (cont != null && !cont.isEmpty()) body.put("continuation", cont);
                    else if (browseId != null) body.put("browseId", ytRefreshToken.isEmpty() ? "FEtrending" : "FEwhat_to_watch");
                    else if (query != null) body.put("query", query);
                    String tok = getValidBearer(null);
                    okhttp3.Request.Builder rb = new okhttp3.Request.Builder().url(url);
                    if (!tok.isEmpty()) rb.header("Authorization", "Bearer " + tok)
                        .header("User-Agent", "com.google.android.youtube/19.09.37 (Linux; U; Android 11) gzip").header("X-YouTube-Client-Name", "3").header("X-YouTube-Client-Version", "19.09.37")
                        .header("Content-Type", "application/json")
                        .post(RequestBody.create(body.toString(), MediaType.parse("application/json; charset=utf-8")));
                    try {
                        String ck = CookieManager.getInstance().getCookie("https://youtube.com");
                        if (ck != null && !ck.isEmpty()) rb.header("Cookie", ck);
                    } catch (Throwable ignored) {}
                    okhttp3.Response r = client.newCall(rb.build()).execute();
                    if (!r.isSuccessful() || r.body() == null) throw new IOException("HTTP " + r.code());
                    String raw = r.body().string();
                    final List<FeedItem> out = new ArrayList<>();
                    final String[] nextCont = new String[]{""};
                    parseVideoRenderers(new JSONObject(raw), out, nextCont, new HashSet<String>());
                    main.post(new Runnable() { public void run() { cb.onFeed(out, nextCont[0]); } });
                } catch (final Throwable e) {
                    main.post(new Runnable() { public void run() { cb.onError(e.getMessage() != null ? e.getMessage() : "Error InnerTube"); } });
                }
            }
        }).start();
    }
    private static void parseVideoRenderers(Object node, List<FeedItem> out, String[] nextCont, Set<String> seen) {
        if (node instanceof JSONObject) {
            JSONObject obj = (JSONObject) node;
            if (obj.has("videoRenderer")) {
                JSONObject vr = obj.optJSONObject("videoRenderer");
                if (vr != null) {
                    String vid = vr.optString("videoId", "");
                    if (!vid.isEmpty() && !seen.contains(vid)) {
                        seen.add(vid);
                        FeedItem it = new FeedItem();
                        it.id = vid;
                        it.title = readRuns(vr.optJSONObject("title"));
                        it.channel = readRuns(vr.optJSONObject("ownerText"));
                        if (it.channel.isEmpty()) it.channel = readRuns(vr.optJSONObject("longBylineText"));
                        if (it.channel.isEmpty()) it.channel = "YouTube";
                        String s2 = String.valueOf((char)47), d2 = String.valueOf((char)46); it.thumb = "https:" + s2 + s2 + "i" + d2 + "ytimg" + d2 + "com" + s2 + "vi" + s2 + vid + s2 + "hqdefault" + d2 + "jpg";
                        if (!it.title.isEmpty()) out.add(it);
                    }
                }
            }
            if (nextCont[0].isEmpty() && obj.has("continuationCommand")) {
                JSONObject cc = obj.optJSONObject("continuationCommand");
                if (cc != null) nextCont[0] = cc.optString("token", "");
            }
            Iterator<String> keys = obj.keys();
            while (keys.hasNext()) parseVideoRenderers(obj.opt(keys.next()), out, nextCont, seen);
        } else if (node instanceof JSONArray) {
            JSONArray arr = (JSONArray) node;
            for (int i = 0; i < arr.length(); i++) parseVideoRenderers(arr.opt(i), out, nextCont, seen);
        }
    }
    private static String readRuns(JSONObject o) {
        if (o == null) return "";
        if (o.has("simpleText")) return o.optString("simpleText", "").trim();
        JSONArray runs = o.optJSONArray("runs");
        if (runs == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < runs.length(); i++) {
            JSONObject r = runs.optJSONObject(i);
            if (r != null) sb.append(r.optString("text", ""));
        }
        return sb.toString().trim();
    }

    public static void extract(final String videoIdOrUrl, final Callback cb) {
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() { public void run() {
            client.connectionPool().evictAll();
            String s = String.valueOf((char)47), d = String.valueOf((char)46);
            String vid = videoIdOrUrl.contains("v=") ? videoIdOrUrl.split("v=")[1].substring(0, 11) : videoIdOrUrl;
            if (tryInnerTube(vid, hasHardwareAv1(), main, cb, d, s)) return;
            main.post(new Runnable() { public void run() { cb.onError("No se pudo extraer el video (" + lastErr + ")"); } });
        }}).start();
    }
}
