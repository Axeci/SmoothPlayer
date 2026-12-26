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
                    String u = request.url();
                    if (!u.contains("youtubei/v1/player")) {
                        String ck = getYtCookies();
                        if (!ck.isEmpty()) {
                            rb.addHeader("Cookie", ck);
                            String auth = buildSapisidAuth();
                            if (!auth.isEmpty()) rb.addHeader("Authorization", auth);
                        }
                    }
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
                if (ck != null && !ck.isEmpty() && c[0].contains("WEB")) { rb.header("Cookie", ck); String a = buildSapisidAuth(); if (!a.isEmpty()) rb.header("Authorization", a); }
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

        public static String getYtCookies() {
        try {
            String yt = "https:" + String.valueOf((char)47) + String.valueOf((char)47) + "www" + String.valueOf((char)46) + "youtube" + String.valueOf((char)46) + "com";
            String c = CookieManager.getInstance().getCookie(yt);
            return c != null ? c : "";
        } catch (Throwable e) { return ""; }
    }

    public static boolean isSignedIn(android.content.Context ctx) {
        String c = getYtCookies();
        return c.contains("SAPISID=") || c.contains("__Secure-3PAPISID=");
    }

    public static void signOut(android.content.Context ctx) {
        try {
            CookieManager.getInstance().removeAllCookies(null);
            CookieManager.getInstance().flush();
        } catch (Throwable ignored) {}
    }

    public static String buildSapisidAuth() {
        try {
            String ck = getYtCookies();
            String sapi = "";
            for (String part : ck.split(";")) {
                String t = part.trim();
                if (t.startsWith("__Secure-3PAPISID=")) sapi = t.substring(18);
                else if (sapi.isEmpty() && t.startsWith("SAPISID=")) sapi = t.substring(8);
            }
            if (sapi.isEmpty()) return "";
            long ts = System.currentTimeMillis() / 1000L;
            String origin = "https:" + String.valueOf((char)47) + String.valueOf((char)47) + "www" + String.valueOf((char)46) + "youtube" + String.valueOf((char)46) + "com";
            String raw = ts + " " + sapi + " " + origin;
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-1");
            byte[] dig = md.digest(raw.getBytes("UTF-8"));
            StringBuilder hex = new StringBuilder();
            for (byte b : dig) hex.append(String.format("%02x", b));
            return "SAPISIDHASH " + ts + "_" + hex.toString();
        } catch (Throwable e) { return ""; }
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
                    boolean signed = isSignedIn(null);
                    if (signed) {
                        cl.put("clientName", "WEB");
                        cl.put("clientVersion", "2.20250101.00.00");
                    } else {
                        cl.put("clientName", "ANDROID");
                        cl.put("clientVersion", "19.09.37");
                        cl.put("androidSdkVersion", 30);
                    }
                    cl.put("hl", "es");
                    cl.put("gl", "CO");
                    JSONObject ctx = new JSONObject();
                    ctx.put("client", cl);
                    JSONObject body = new JSONObject();
                    body.put("context", ctx);
                    if (cont != null && !cont.isEmpty()) body.put("continuation", cont);
                    else if (browseId != null) body.put("browseId", isSignedIn(null) ? "FEwhat_to_watch" : "FEtrending");
                    else if (query != null) body.put("query", query);
                    String auth = buildSapisidAuth();
                    String origin = "https:" + s + s + "www" + d + "youtube" + d + "com";
                    okhttp3.Request.Builder rb = new okhttp3.Request.Builder().url(url).header("Origin", origin).header("X-Origin", origin);
                    if (!auth.isEmpty()) rb.header("Authorization", auth)
                        .header("User-Agent", signed ? "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36" : "com.google.android.youtube/19.09.37 (Linux; U; Android 11) gzip").header("X-YouTube-Client-Name", signed ? "1" : "3").header("X-YouTube-Client-Version", signed ? "2.20250101.00.00" : "19.09.37")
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
            if (obj.has("lockupViewModel")) {
                JSONObject lv = obj.optJSONObject("lockupViewModel");
                if (lv != null) {
                    String vid = lv.optString("contentId", "");
                    if (vid.length() == 11 && !seen.contains(vid)) {
                        JSONObject meta = lv.optJSONObject("metadata");
                        JSONObject lmv = meta != null ? meta.optJSONObject("lockupMetadataViewModel") : null;
                        JSONObject ttl = lmv != null ? lmv.optJSONObject("title") : null;
                        String title = ttl != null ? ttl.optString("content", "").trim() : "";
                        if (!title.isEmpty()) {
                            seen.add(vid);
                            FeedItem it = new FeedItem();
                            it.id = vid; it.title = title; it.channel = "YouTube";
                            String s2 = String.valueOf((char)47), d2 = String.valueOf((char)46);
                            it.thumb = "https:" + s2 + s2 + "i" + d2 + "ytimg" + d2 + "com" + s2 + "vi" + s2 + vid + s2 + "hqdefault" + d2 + "jpg";
                            out.add(it);
                        }
                    }
                }
            }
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

    private static boolean tryWebRemixAuth(String vid, Handler main, Callback cb) {
        try {
            String ck = getYtCookies(), auth = buildSapisidAuth();
            if (ck.isEmpty() || auth.isEmpty()) return false;
            String origin = "https:" + String.valueOf((char)47) + String.valueOf((char)47) + "music" + String.valueOf((char)46) + "youtube" + String.valueOf((char)46) + "com";
            String api = origin + String.valueOf((char)47) + "youtubei" + String.valueOf((char)47) + "v1" + String.valueOf((char)47) + "player?prettyPrint=false";
            JSONObject cl = new JSONObject();
            cl.put("clientName", "WEB_REMIX"); cl.put("clientVersion", "1.20260101.01.00");
            cl.put("hl", "es"); cl.put("gl", "CO");
            JSONObject ctx = new JSONObject(); ctx.put("client", cl);
            JSONObject pay = new JSONObject(); pay.put("videoId", vid); pay.put("context", ctx);
            okhttp3.Request req = new okhttp3.Request.Builder().url(api)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .header("X-YouTube-Client-Name", "67").header("X-YouTube-Client-Version", "1.20260101.01.00")
                .header("Origin", origin).header("Referer", origin + String.valueOf((char)47))
                .header("Cookie", ck).header("Authorization", auth)
                .post(okhttp3.RequestBody.create(pay.toString(), okhttp3.MediaType.parse("application/json"))).build();
            okhttp3.Response r = client.newCall(req).execute();
            if (!r.isSuccessful() || r.body() == null) return false;
            JSONObject root = new JSONObject(r.body().string());
            JSONObject sd = root.optJSONObject("streamingData");
            if (sd == null) return false;
            JSONObject vd = root.optJSONObject("videoDetails");
            final String title = vd != null ? vd.optString("title", "YouTube") : "YouTube";
            JSONArray af = sd.optJSONArray("adaptiveFormats");
            if (af == null) return false;
            String bestAudio = ""; int bestBr = -1;
            lastAudioLabels.clear(); lastAudioUrls.clear();
            final List<String> labels = new ArrayList<>(), urls = new ArrayList<>();
            for (int i = 0; i < af.length(); i++) {
                JSONObject f = af.optJSONObject(i);
                if (f == null) continue;
                String u = f.optString("url", ""), mime = f.optString("mimeType", "");
                if (u.isEmpty()) continue;
                int br = f.optInt("bitrate", 0);
                if (mime.startsWith("audio/")) {
                    lastAudioLabels.add("Audio " + (br / 1000) + "kbps"); lastAudioUrls.add(u);
                    if (br > bestBr) { bestBr = br; bestAudio = u; }
                } else if (mime.startsWith("video/")) {
                    String q = f.optString("qualityLabel", f.optInt("height", 720) + "p") + " (HQ)";
                    if (!labels.contains(q)) { labels.add(q); urls.add(u); }
                }
            }
            if (!urls.isEmpty() && !bestAudio.isEmpty()) {
                final String fa = bestAudio;
                main.post(new Runnable() { public void run() { cb.onExtracted(title, labels, urls, fa); } });
                return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    public static void extract(final String videoIdOrUrl, final Callback cb) {
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() { public void run() {
            try {
                if (!initialized) init();
                String s = String.valueOf((char)47), d = String.valueOf((char)46);
                String url = videoIdOrUrl.startsWith("http") ? videoIdOrUrl : ("https:" + s + s + "www" + d + "youtube" + d + "com" + s + "watch?v=" + videoIdOrUrl);
                StreamInfo info = StreamInfo.getInfo(ServiceList.YouTube, url);
                final String title = info.getName() != null ? info.getName() : "YouTube";

                lastAudioLabels.clear(); lastAudioUrls.clear();
                String bestAudio = "";
                int bestBitrate = -1;
                List<AudioStream> audios = info.getAudioStreams();
                if (audios != null) {
                    for (AudioStream a : audios) {
                        String u = a.getContent();
                        if (u == null || u.isEmpty()) continue;
                        int br = a.getAverageBitrate();
                        String lbl = (a.getFormat() != null ? a.getFormat().getName() : "Audio") + (br > 0 ? (" " + (br / 1000) + "kbps") : "");
                        lastAudioLabels.add(lbl); lastAudioUrls.add(u);
                        if (br > bestBitrate) { bestBitrate = br; bestAudio = u; }
                    }
                }

                lastSubLabels.clear(); lastSubUrls.clear();
                try {
                    List<SubtitlesStream> subs = info.getSubtitles();
                    if (subs != null) {
                        for (SubtitlesStream sub : subs) {
                            String su = sub.getContent();
                            if (su == null || su.isEmpty()) continue;
                            String sl = sub.getDisplayLanguageName() != null ? sub.getDisplayLanguageName() : sub.getLanguageTag();
                            if (!lastSubLabels.contains(sl)) { lastSubLabels.add(sl); lastSubUrls.add(su); }
                        }
                    }
                } catch (Throwable ignored) {}

                final List<String> labels = new ArrayList<>(), videoUrls = new ArrayList<>();
                List<VideoStream> muxed = info.getVideoStreams();
                if (muxed != null) {
                    for (VideoStream v : muxed) {
                        String u = v.getContent();
                        if (u == null || u.isEmpty()) continue;
                        String res = v.getResolution() != null ? v.getResolution() : "720p";
                        if (!labels.contains(res)) { labels.add(res); videoUrls.add(u); }
                    }
                }
                List<VideoStream> videoOnly = info.getVideoOnlyStreams();
                if (videoOnly != null) {
                    for (VideoStream v : videoOnly) {
                        String u = v.getContent();
                        if (u == null || u.isEmpty()) continue;
                        String res = (v.getResolution() != null ? v.getResolution() : "1080p") + " (HQ)";
                        if (!labels.contains(res)) { labels.add(res); videoUrls.add(u); }
                    }
                }
                if (videoUrls.isEmpty()) throw new IOException("Sin streams disponibles");
                final String fAudio = bestAudio;
                main.post(new Runnable() { public void run() { cb.onExtracted(title, labels, videoUrls, fAudio); } });
            } catch (final Throwable e) {
                String vid = videoIdOrUrl.contains("v=") ? videoIdOrUrl.split("v=")[1].substring(0, 11) : videoIdOrUrl;
                if (tryWebRemixAuth(vid, main, cb)) return;
                final String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                main.post(new Runnable() { public void run() { cb.onError("Error: " + msg); } });
            }
        }}).start();
    }
}
