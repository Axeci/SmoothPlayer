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
                    cl.put("clientName", "WEB");
                    cl.put("clientVersion", "2.20250101.00.00");
                    cl.put("hl", "es");
                    cl.put("gl", "CO");
                    JSONObject ctx = new JSONObject();
                    ctx.put("client", cl);
                    JSONObject body = new JSONObject();
                    body.put("context", ctx);
                    if (cont != null && !cont.isEmpty()) body.put("continuation", cont);
                    else if (browseId != null) body.put("browseId", browseId);
                    else if (query != null) body.put("query", query);
                    okhttp3.Request.Builder rb = new okhttp3.Request.Builder().url(url)
                        .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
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

    public static void extract(final String videoIdOrUrl, final Callback cb) { extractInternal(videoIdOrUrl, cb, true); }
    private static void extractInternal(final String videoIdOrUrl, final Callback cb, final boolean canRetry) {
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            public void run() {
                client.connectionPool().evictAll();
                String d = String.valueOf((char)46);
                String s = String.valueOf((char)47);
                String vid = videoIdOrUrl.contains("v=") ? videoIdOrUrl.split("v=")[1].substring(0, 11) : videoIdOrUrl;
                String fullUrl = "https:" + s + s + "www" + d + "youtube" + d + "com" + s + "watch?v=" + vid;

                // Intento 1: NewPipeExtractor oficial
                try {
                    init();
                    StreamInfo info = StreamInfo.getInfo(ServiceList.YouTube, fullUrl);
                    lastAudioLabels.clear(); lastAudioUrls.clear(); lastSubLabels.clear(); lastSubUrls.clear();
                    try {
                        for (org.schabi.newpipe.extractor.stream.AudioStream as : info.getAudioStreams()) {
                            String au = as.getContent();
                            if (au == null || au.isEmpty()) continue;
                            String fmtName = as.getFormat() != null ? as.getFormat().getName().toLowerCase() : "";
                            if (fmtName.contains("webm") || fmtName.contains("opus")) continue;
                            String loc = "";
                            try { if (as.getAudioLocale() != null) loc = as.getAudioLocale().getDisplayLanguage(new java.util.Locale("es")); } catch (Throwable ignored) {}
                            if (loc == null || loc.isEmpty()) {
                                try { loc = as.getAudioTrackName(); } catch (Throwable ignored) {}
                            }
                            if (loc == null || loc.isEmpty()) {
                                loc = Lang.t("auto_26eb538a") + (as.getFormat() != null ? as.getFormat().getName() : "") + " (" + as.getAverageBitrate() + " kbps)";
                            } else {
                                loc = loc.substring(0, 1).toUpperCase() + loc.substring(1);
                            }
                            if (!lastAudioLabels.contains(loc)) {
                                lastAudioLabels.add(loc);
                                lastAudioUrls.add(au);
                            }
                        }
                        String firstSubUrl = "";
                        for (org.schabi.newpipe.extractor.stream.SubtitlesStream ss : info.getSubtitles()) {
                            String su = ss.getContent();
                            if (su == null || su.isEmpty()) continue;
                            if (su.contains("fmt=ttml")) su = su.replace("fmt=ttml", "fmt=vtt");
                            else if (!su.contains("fmt=")) su += (su.contains("?") ? "&" : "?") + "fmt=vtt";
                            if (firstSubUrl.isEmpty()) firstSubUrl = su;
                            String sName = "";
                            try { sName = ss.getDisplayLanguageName(); } catch (Throwable ignored) {}
                            if (sName == null || sName.isEmpty()) {
                                try { if (ss.getLocale() != null) sName = ss.getLocale().getDisplayLanguage(new java.util.Locale("es")); } catch (Throwable ignored) {}
                            }
                            if (sName == null || sName.isEmpty()) sName = Lang.t("auto_5d1ccbca") + (lastSubLabels.size() + 1);
                            if (ss.isAutoGenerated()) sName += " (Auto)";
                            if (!lastSubLabels.contains(sName)) {
                                lastSubLabels.add(sName);
                                lastSubUrls.add(su);
                            }
                        }
                        if (!firstSubUrl.isEmpty() && !lastSubLabels.contains(Lang.t("auto_e28176e2"))) {
                            String tr = firstSubUrl + (firstSubUrl.contains("?") ? "&" : "?") + "tlang=es";
                            lastSubLabels.add(0, Lang.t("auto_e28176e2"));
                            lastSubUrls.add(0, tr);
                        }
                    } catch (Throwable ignored) {}
                    final List<String> labels = new ArrayList<>(), vUrls = new ArrayList<>();
                    for (VideoStream vs : info.getVideoStreams()) {
                        if (vs.getContent() != null && !vs.getContent().isEmpty() && !labels.contains(vs.getResolution())) {
                            labels.add(vs.getResolution()); vUrls.add(vs.getContent());
                        }
                    }
                    String bestAudio = "";
                    for (AudioStream as : info.getAudioStreams()) {
                        if (as.getContent() != null && !as.getContent().isEmpty()) {
                            bestAudio = as.getContent();
                            if (as.getFormat() != null && "m4a".equalsIgnoreCase(as.getFormat().getSuffix())) break;
                        }
                    }
                    boolean hwAv1 = hasHardwareAv1();
            for (VideoStream vs : info.getVideoOnlyStreams()) {
                if (vs.getContent() != null && !vs.getContent().isEmpty()) {
                    String suf = (vs.getFormat() != null) ? vs.getFormat().getSuffix() : "";
                    String codec = (vs.getCodec() != null) ? vs.getCodec().toLowerCase() : "";
                    if (!hwAv1 && codec.contains("av01")) continue;
                    if (true) {
                        String q = vs.getResolution() + " (HQ)";
                        int idx = labels.indexOf(q);
                        if (idx == -1) { labels.add(q); vUrls.add(vs.getContent()); }
                        else if (codec.contains("avc1")) { vUrls.set(idx, vs.getContent()); }
                    }
                }
                    }
                    if (!vUrls.isEmpty()) {
                        final String t = info.getName(), a = bestAudio;
                        main.post(new Runnable() { public void run() { cb.onExtracted(t, labels, vUrls, a); } });
                        return;
                    }
                } catch (Throwable e) { lastErr = e.getClass().getSimpleName() + ": " + e.getMessage(); }

                // Intento 2 (Respaldo automatico): Invidious / Piped JSON API via OkHttp
                if (tryInnerTube(vid, hasHardwareAv1(), main, cb, d, s)) return;
                String[] apis = new String[]{
                    "https:" + s + s + "inv" + d + "nadeko" + d + "net" + s + "api" + s + "v1" + s + "videos" + s + vid,
                    "https:" + s + s + "invidious" + d + "nerdvpn" + d + "de" + s + "api" + s + "v1" + s + "videos" + s + vid,
                    "https:" + s + s + "pipedapi" + d + "adminforge" + d + "de" + s + "streams" + s + vid
                };

                for (String api : apis) {
                    try {
                        okhttp3.Request req = new okhttp3.Request.Builder().url(api)
                            .header("User-Agent", "Mozilla/5.0 (Android 13)").build();
                        okhttp3.Response r = client.newCall(req).execute();
                        if (!r.isSuccessful() || r.body() == null) continue;
                        JSONObject j = new JSONObject(r.body().string());
                        final String title = j.optString("title", Lang.t("auto_0c4158cf"));
                        final List<String> labels = new ArrayList<>(), vUrls = new ArrayList<>();

                        String hls = j.optString("hls", j.optString("hlsUrl", ""));
                        if (!hls.isEmpty()) { labels.add("Auto HD (HLS)"); vUrls.add(hls); }

                        String invAudio = "";
                            JSONArray aus = j.optJSONArray("audioStreams");
                            if (aus != null && aus.length() > 0) invAudio = aus.getJSONObject(0).optString("url", "");
                            boolean hwAv1 = hasHardwareAv1();
                            JSONArray fs = j.optJSONArray("formatStreams");
                            if (fs == null) fs = j.optJSONArray("videoStreams");
                            if (fs != null) {
                                for (int i = 0; i < fs.length(); i++) {
                                    JSONObject f = fs.getJSONObject(i);
                                    String u = f.optString("url", "");
                                    String codec = f.optString("codec", f.optString("type", "")).toLowerCase();
                                    if (u.isEmpty() || (!hwAv1 && codec.contains("av01"))) continue;
                                    String q = f.optString("qualityLabel", f.optString("quality", ""));
                                    if (!q.isEmpty()) {
                                        boolean vOnly = f.optBoolean("videoOnly", false);
                                        String ql = vOnly ? (q + " (HQ)") : q;
                                        if (!labels.contains(ql) && !labels.contains(q)) {
                                            labels.add(ql); vUrls.add(u);
                                        }
                                    }
                                }
                            }
                            JSONArray af = j.optJSONArray("adaptiveFormats");
                            if (af != null) {
                                for (int i = 0; i < af.length(); i++) {
                                    JSONObject f = af.getJSONObject(i);
                                    String type = f.optString("type", "").toLowerCase();
                                    String u = f.optString("url", "");
                                    if (u.isEmpty()) continue;
                                    if (type.startsWith("audio/") && invAudio.isEmpty()) invAudio = u;
                                    else if (type.startsWith("video/") && (hwAv1 || !type.contains("av01"))) {
                                        String q = f.optString("qualityLabel", "");
                                        if (!q.isEmpty()) {
                                            String ql = q + " (HQ)";
                                            if (!labels.contains(ql) && !labels.contains(q)) { labels.add(ql); vUrls.add(u); }
                                        }
                                    }
                                }
                            }
                            if (!vUrls.isEmpty()) {
                                final String fAudio = invAudio;
                                main.post(new Runnable() { public void run() { cb.onExtracted(title, labels, vUrls, fAudio); } });
                                return;
                            }
                        } catch (Throwable e) { lastErr = e.getClass().getSimpleName() + ": " + e.getMessage(); }
                }

                initialized = false; client.connectionPool().evictAll();
                if (canRetry) { extractInternal(videoIdOrUrl, cb, false); return; }
                main.post(new Runnable() { public void run() { cb.onError(Lang.t("auto_ad1768f8") + lastErr + ")"); } });
            }
        }).start();
    }
}
