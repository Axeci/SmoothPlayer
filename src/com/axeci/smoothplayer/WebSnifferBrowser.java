package com.axeci.smoothplayer;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadataRetriever;
import android.os.Handler;
import android.os.Looper;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.webkit.*;
import android.widget.*;
import android.content.SharedPreferences;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.Base64;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.security.MessageDigest;
import java.util.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.concurrent.*;

public class WebSnifferBrowser extends FrameLayout {
    public interface OnVideoPicked {
        void onPick(String url, String referer);
        void onClose();
    }

    private final WebView webView;
    private final EditText urlInput;
    private final TextView btnDetected, emptyHint;
    private static class SniffedItem { String url, referer, durationText; long durationMs, timestamp; }
    private final List<SniffedItem> pageItems = new ArrayList<>();
    private final List<SniffedItem> historyItems = new ArrayList<>();
    private final Map<String, Bitmap> thumbMap = new ConcurrentHashMap<>();
    private final ExecutorService thumbPool = Executors.newFixedThreadPool(3);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final OnVideoPicked callback;
    private String currentPageUrl = "";

    public WebSnifferBrowser(final Context ctx, final OnVideoPicked cb) {
        super(ctx);
        this.callback = cb;
        setBackgroundColor(0xFF0F0F0F);

        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);

        LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(ctx, 10), dp(ctx, 10), dp(ctx, 10), dp(ctx, 8));
        top.setBackgroundColor(0xFF161821);

        TextView btnBack = makeBtn(ctx, "←", 0xFF272A36);
        btnBack.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                if (webView.canGoBack()) webView.goBack();
                else if (callback != null) callback.onClose();
            }
        });
        top.addView(btnBack, new LinearLayout.LayoutParams(dp(ctx, 36), dp(ctx, 36)));

        urlInput = new EditText(ctx);
        urlInput.setHint(Lang.t("auto_d2b7578f"));
        urlInput.setHintTextColor(0xFF8E95A5);
        urlInput.setTextColor(Color.WHITE);
        urlInput.setTextSize(13f);
        urlInput.setSingleLine(true);
        urlInput.setImeOptions(EditorInfo.IME_ACTION_GO);
        urlInput.setPadding(dp(ctx, 12), 0, dp(ctx, 12), 0);
        urlInput.setBackground(boxBg(ctx, 18, 0xFF232734, 0x33FFFFFF));
        LinearLayout.LayoutParams uLp = new LinearLayout.LayoutParams(0, dp(ctx, 36), 1f);
        uLp.setMargins(dp(ctx, 8), 0, dp(ctx, 6), 0);
        top.addView(urlInput, uLp);

        TextView btnGo = makeBtn(ctx, "🔍", 0xFF2563EB);
        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(dp(ctx, 38), dp(ctx, 36));
        gLp.setMargins(0, 0, dp(ctx, 6), 0);
        btnGo.setOnClickListener(new OnClickListener() {
            public void onClick(View v) { loadAddress(urlInput.getText().toString().trim()); }
        });
        top.addView(btnGo, gLp);

        btnDetected = makeBtn(ctx, "🎬 0", 0xFF272A36);
        btnDetected.setOnClickListener(new OnClickListener() {
            public void onClick(View v) { showDetectedDialog(ctx); }
        });
                top.addView(btnDetected, new LinearLayout.LayoutParams(-2, dp(ctx, 36)));
        btnBack.setBackground(LiquidGlass.panelBg(22, ctx)); LiquidGlass.enableTvFocus(btnBack, ctx);
        urlInput.setBackground(LiquidGlass.panelBg(22, ctx)); LiquidGlass.enableTvFocus(urlInput, ctx);
        btnGo.setBackground(LiquidGlass.panelBg(22, ctx)); LiquidGlass.enableTvFocus(btnGo, ctx);
        btnDetected.setBackground(LiquidGlass.panelBg(22, ctx)); LiquidGlass.enableTvFocus(btnDetected, ctx);
        btnBack.setNextFocusRightId(urlInput.getId());
        urlInput.setNextFocusLeftId(btnBack.getId());
        urlInput.setNextFocusRightId(btnGo.getId());
        btnGo.setNextFocusLeftId(urlInput.getId());
        btnGo.setNextFocusRightId(btnDetected.getId());
        btnDetected.setNextFocusLeftId(btnGo.getId());

        TextView btnClose = makeBtn(ctx, "✕", 0xFF272A36);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(dp(ctx, 36), dp(ctx, 36));
        cLp.setMargins(dp(ctx, 6), 0, 0, 0);
        btnClose.setOnClickListener(new OnClickListener() {
            public void onClick(View v) { if (callback != null) callback.onClose(); }
        });
        top.addView(btnClose, cLp);
        col.addView(top, new LinearLayout.LayoutParams(-1, -2));

        urlInput.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int id, KeyEvent ev) {
                loadAddress(urlInput.getText().toString().trim());
                return true;
            }
        });

        FrameLayout body = new FrameLayout(ctx);
        webView = new WebView(ctx);
        webView.setBackgroundColor(0xFF0F0F0F);
        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setSupportMultipleWindows(false);
        ws.setJavaScriptCanOpenWindowsAutomatically(false);
        ws.setUserAgentString("Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36");
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, android.os.Message resultMsg) {
                return false;
            }
        });

        webView.addJavascriptInterface(new Object() {
            @JavascriptInterface
            public void onDomVideo(final String src) { addStream(src, 0L, null); }
            @JavascriptInterface
            public void onDomVideoMeta(final String src, final double durSec, final String img) { addStream(src, (durSec > 0 && !Double.isNaN(durSec) && !Double.isInfinite(durSec)) ? (long)(durSec * 1000.0) : 0L, img); }
        }, "VideoSniffer");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, Bitmap fav) {
                if ("about:blank".equals(url)) return;
                emptyHint.setVisibility(View.GONE);
                webView.setVisibility(View.VISIBLE);
                currentPageUrl = url;
                urlInput.setText(url);
                pageItems.clear();
                updateBadge();
            }

            @Override
            public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
                super.doUpdateVisitedHistory(view, url, isReload);
                if (url != null && !"about:blank".equals(url) && !url.equals(currentPageUrl)) {
                    currentPageUrl = url;
                    urlInput.setText(url);
                    pageItems.clear();
                    
                                        updateBadge();
                    injectSnifferJs(view);
                }
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                if ("about:blank".equals(url)) return;
                injectSnifferJs(view);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                String u = req.getUrl().toString();
                String low = u.toLowerCase();
                if (!low.startsWith("http://") && !low.startsWith("https://")) return true;
                if (isAdUrl(low)) {
                    Toast.makeText(getContext(), "🛡️ Anuncio bloqueado", Toast.LENGTH_SHORT).show();
                    return true;
                }
                if (req.isForMainFrame() && !currentPageUrl.isEmpty() && !isYtUrl(low) && !isSameBaseDomain(currentPageUrl, u)) {
                    Toast.makeText(getContext(), Lang.t("auto_7b788fb3"), Toast.LENGTH_SHORT).show();
                    return true;
                }
                return false;
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
                String u = req.getUrl().toString();
                String low = u.toLowerCase();
                if (isAdUrl(low)) {
                    return new WebResourceResponse("text/plain", "UTF-8", new ByteArrayInputStream(new byte[0]));
                }
                if (low.contains(".m3u8") || low.contains(".mp4") || low.contains(".mpd") || low.contains(".webm") || low.contains(".ts?") || low.contains(Lang.t("auto_1bbf98d8")) || low.contains("videoplayback") || low.contains("/hls/") || low.contains("/playlist")) {
                    addStream(u, 0L, null);
                }
                return super.shouldInterceptRequest(view, req);
            }
        });

        emptyHint = new TextView(ctx);
        emptyHint.setText(Lang.t("sniffer_empty"));
        emptyHint.setTextColor(0xFF64748B);
        emptyHint.setTextSize(13.5f);
        emptyHint.setGravity(Gravity.CENTER);

        body.addView(webView, new LayoutParams(-1, -1));
        body.addView(emptyHint, new LayoutParams(-1, -1));
        col.addView(body, new LinearLayout.LayoutParams(-1, -1));
        addView(col, new LayoutParams(-1, -1));
        loadHistory();
        updateBadge();
    }

    private void injectSnifferJs(WebView view) {
        String js = "(function(){" +
            "function chk(u){if(typeof u==='string'&&u.startsWith('http')&&(u.indexOf('.m3u8')!==-1||u.indexOf('.mp4')!==-1||u.indexOf('.mpd')!==-1||u.indexOf('.webm')!==-1||u.indexOf('mime=video')!==-1||u.indexOf('/hls/')!==-1||u.indexOf('/playlist')!==-1))VideoSniffer.onDomVideo(u);}" +
            "function grabF(v){try{if(v.videoWidth>0&&v.videoHeight>0){var c=document.createElement('canvas');c.width=220;c.height=124;c.getContext('2d').drawImage(v,0,0,220,124);return c.toDataURL('image/jpeg',0.72);}}catch(e){}return v.poster||'';}" + "function repV(v){try{var s=v.currentSrc||v.src;if(!s){var so=v.querySelector('source');if(so)s=so.src;}if(s&&s.startsWith('http')){var d=(v.duration&&isFinite(v.duration))?v.duration:0;VideoSniffer.onDomVideoMeta(s,d,grabF(v));}}catch(e){}}" + "function scan(d){if(!d)return;var v=d.querySelectorAll('video');for(var i=0;i<v.length;i++){repV(v[i]);if(!v[i]._spH){v[i]._spH=true;v[i].addEventListener('loadedmetadata',function(){repV(this);});v[i].addEventListener('timeupdate',function(){if(!this._spT&&this.currentTime>0.5){this._spT=true;repV(this);}});}}var so=d.querySelectorAll('source');for(var k=0;k<so.length;k++){if(so[k].src&&so[k].src.startsWith('http'))VideoSniffer.onDomVideo(so[k].src);}var f=d.querySelectorAll('iframe');for(var j=0;j<f.length;j++){try{scan(f[j].contentDocument);}catch(e){}}}" +
            "scan(document);" +
            "if(!window._snifferHooked){window._snifferHooked=true;" +
            "var oFetch=window.fetch;window.fetch=function(){try{var a=arguments[0];chk(typeof a==='string'?a:(a&&a.url));}catch(e){}return oFetch.apply(this,arguments);};" +
            "var oOpen=XMLHttpRequest.prototype.open;XMLHttpRequest.prototype.open=function(m,u){try{chk(u);}catch(e){}return oOpen.apply(this,arguments);};" +
            "try{new MutationObserver(function(){scan(document);}).observe(document.documentElement||document.body,{childList:true,subtree:true,attributes:true,attributeFilter:['src']});}catch(e){}" +
            "window.open=function(){return null;};" +
            "function cleanAds(){try{" +
            "var sel='[id*=\"ad-\"],[id^=\"ad_\"],[class*=\"ad-\"],[class*=\"ads-\"],[class*=\"popup\"],[class*=\"popunder\"],[class*=\"overlay-ad\"],ins.adsbygoogle,iframe[src*=\"doubleclick\"],iframe[src*=\"exoclick\"],iframe[src*=\"adsterra\"],iframe[src*=\"popads\"]';" +
            "document.querySelectorAll(sel).forEach(function(e){if(!e.querySelector('video,iframe[src*=\"embed\"],iframe[src*=\"player\"]'))e.remove();});" +
            "document.querySelectorAll('div,a,section').forEach(function(e){var s=getComputedStyle(e);var z=parseInt(s.zIndex)||0;if((s.position==='fixed'||s.position==='absolute')&&z>=999&&e.offsetWidth>=window.innerWidth*0.65&&e.offsetHeight>=window.innerHeight*0.5&&!e.querySelector('video,iframe,input')){e.style.pointerEvents='none';e.style.display='none';}});" +
            "}catch(err){}}" +
            "cleanAds();" +
            "setInterval(function(){scan(document);cleanAds();},1200);}" +
            "})();";
        view.evaluateJavascript(js, null);
    }

    public void openUrl(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            urlInput.setText("");
            pageItems.clear();
            
                        updateBadge();
            webView.loadUrl("about:blank");
            webView.clearHistory();
            webView.setVisibility(View.INVISIBLE);
            emptyHint.setVisibility(View.VISIBLE);
            urlInput.requestFocus();
        } else {
            loadAddress(raw.trim());
        }
    }

    private void loadAddress(String input) {
        if (input.isEmpty()) return;
        if (!input.startsWith("http://") && !input.startsWith("https://")) {
            input = "https://" + input;
        }
        currentPageUrl = input;
        emptyHint.setVisibility(View.GONE);
        webView.setVisibility(View.VISIBLE);
        webView.loadUrl(input);
    }

    private void addStream(final String url, final long durationMs, final String previewHint) {
        String lchk = url == null ? "" : url.toLowerCase();
        if (url == null || !url.startsWith("http") || lchk.contains(".html") || lchk.contains(".js") || lchk.contains(".css") || (url.contains("googlevideo.com") && !lchk.contains(Lang.t("auto_1bbf98d8")))) return;
        final String refNow = currentPageUrl;
        main.post(new Runnable() {
            public void run() {
                SniffedItem item = findByUrl(historyItems, url);
                boolean isNew = (item == null);
                if (isNew) {
                    item = new SniffedItem(); item.url = url; item.referer = refNow;
                    item.durationMs = durationMs; item.durationText = durationMs > 0 ? formatDuration(durationMs) : "00:00";
                    item.timestamp = System.currentTimeMillis(); historyItems.add(0, item);
                    if (historyItems.size() > 40) historyItems.remove(historyItems.size() - 1);
                } else {
                    if (refNow != null && !refNow.isEmpty()) item.referer = refNow;
                    if (durationMs > 0 && item.durationMs <= 0) { item.durationMs = durationMs; item.durationText = formatDuration(durationMs); }
                    historyItems.remove(item); historyItems.add(0, item);
                }
                if (findByUrl(pageItems, url) == null) pageItems.add(0, item);
                if (!thumbMap.containsKey(url)) thumbMap.put(url, buildFallbackThumb(item));
                saveHistory(); updateBadge();
                if (isNew || (previewHint != null && !previewHint.isEmpty())) extractPreviewFrame(item, previewHint);
            }
        });
    }

    private SniffedItem findByUrl(List<SniffedItem> list, String url) {
        for (SniffedItem it : list) if (it.url.equals(url)) return it;
        return null;
    }

    private String formatDuration(long ms) {
        long sec = ms / 1000L, h = sec / 3600L, m = (sec % 3600L) / 60L, s = sec % 60L;
        return h > 0 ? String.format(Locale.US, "%d:%02d:%02d", h, m, s) : String.format(Locale.US, "%02d:%02d", m, s);
    }

    private Bitmap buildFallbackThumb(SniffedItem item) {
        Bitmap bmp = Bitmap.createBitmap(220, 124, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp); c.drawColor(0xFF1A2234);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(0xFF2563EB); c.drawCircle(110f, 54f, 22f, p);
        p.setColor(Color.WHITE); android.graphics.Path tri = new android.graphics.Path();
        tri.moveTo(104f, 44f); tri.lineTo(121f, 54f); tri.lineTo(104f, 64f); tri.close(); c.drawPath(tri, p);
        p.setTextSize(15f); p.setTextAlign(Paint.Align.CENTER); p.setTypeface(Typeface.DEFAULT_BOLD);
        c.drawText(item.durationText != null ? item.durationText : Lang.t("auto_e60ae31f"), 110f, 102f, p);
        return bmp;
    }

    private File thumbFile(String url) {
        try {
            byte[] dig = MessageDigest.getInstance("MD5").digest(url.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : dig) sb.append(String.format("%02x", b));
            File d = new File(getContext().getCacheDir(), "sniffer_thumbs");
            if (!d.exists()) d.mkdirs();
            return new File(d, sb.toString() + ".jpg");
        } catch (Exception e) { return null; }
    }
    private void extractPreviewFrame(final SniffedItem item, final String hint) {
        thumbPool.execute(new Runnable() {
            public void run() {
                Bitmap got = null;
                if (hint != null && hint.startsWith("data:image")) {
                    try {
                        int cm = hint.indexOf(',');
                        if (cm > 0) {
                            byte[] raw = Base64.decode(hint.substring(cm + 1), Base64.DEFAULT);
                            Bitmap dec = BitmapFactory.decodeByteArray(raw, 0, raw.length);
                            if (dec != null) got = Bitmap.createScaledBitmap(dec, 220, 124, true);
                        }
                    } catch (Exception ignored) {}
                } else if (hint != null && hint.startsWith("http")) {
                    try {
                        java.net.HttpURLConnection cn = (java.net.HttpURLConnection) new java.net.URL(hint).openConnection();
                        cn.setConnectTimeout(4000); cn.setReadTimeout(4000);
                        Bitmap dec = BitmapFactory.decodeStream(cn.getInputStream());
                        if (dec != null) got = Bitmap.createScaledBitmap(dec, 220, 124, true);
                    } catch (Exception ignored) {}
                }
                MediaMetadataRetriever mmr = new MediaMetadataRetriever();
                try {
                    Map<String, String> h = new HashMap<>();
                    h.put("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36");
                    if (item.referer != null && !item.referer.isEmpty()) h.put("Referer", item.referer);
                    mmr.setDataSource(item.url, h);
                    String ds = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                    if (ds != null) {
                        long dMs = Long.parseLong(ds);
                        if (dMs > 0) { item.durationMs = dMs; item.durationText = formatDuration(dMs); main.post(new Runnable() { public void run() { saveHistory(); } }); }
                    }
                    if (got == null) {
                        Bitmap bmp = mmr.getFrameAtTime(2000000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                        if (bmp == null) bmp = mmr.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                        if (bmp != null) got = Bitmap.createScaledBitmap(bmp, 220, 124, true);
                    }
                } catch (Exception ignored) {} finally { try { mmr.release(); } catch (Exception ignored) {} }
                if (got == null) got = buildFallbackThumb(item);
                final Bitmap fb = got;
                try { File f = thumbFile(item.url); if (f != null) { FileOutputStream out = new FileOutputStream(f); fb.compress(Bitmap.CompressFormat.JPEG, 80, out); out.close(); } } catch (Exception ignored) {}
                main.post(new Runnable() { public void run() { thumbMap.put(item.url, fb); } });
            }
        });
    }

    private void saveHistory() {
        try {
            JSONArray arr = new JSONArray();
            for (SniffedItem it : historyItems) {
                JSONObject o = new JSONObject();
                o.put("url", it.url); o.put("referer", it.referer == null ? "" : it.referer);
                o.put("durationMs", it.durationMs); o.put("durationText", it.durationText == null ? "00:00" : it.durationText);
                o.put("timestamp", it.timestamp); arr.put(o);
            }
            getContext().getSharedPreferences("sniffer_history_prefs", Context.MODE_PRIVATE).edit().putString("items", arr.toString()).apply();
        } catch (Exception ignored) {}
    }

    private void loadHistory() {
        try {
            JSONArray arr = new JSONArray(getContext().getSharedPreferences("sniffer_history_prefs", Context.MODE_PRIVATE).getString("items", ""));
            historyItems.clear();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                SniffedItem it = new SniffedItem();
                it.url = o.getString("url"); it.referer = o.optString("referer", "");
                it.durationMs = o.optLong("durationMs", 0L); it.durationText = o.optString("durationText", "00:00");
                it.timestamp = o.optLong("timestamp", 0L); historyItems.add(it);
                File f = thumbFile(it.url);
                Bitmap disk = (f != null && f.exists()) ? BitmapFactory.decodeFile(f.getAbsolutePath()) : null;
                thumbMap.put(it.url, disk != null ? disk : buildFallbackThumb(it));
            }
        } catch (Exception ignored) {}
    }
    private void updateBadge() {
        int c = pageItems.isEmpty() ? historyItems.size() : pageItems.size();
        btnDetected.setText("🎬 " + c);
        btnDetected.setBackground(boxBg(getContext(), 18, !pageItems.isEmpty() ? 0xFF2563EB : (!historyItems.isEmpty() ? 0xFF334155 : 0xFF272A36), 0));
    }

    private void showDetectedDialog(final Context ctx) {
        if (historyItems.isEmpty() && pageItems.isEmpty()) { Toast.makeText(ctx, Lang.t("auto_f4e62ee1"), Toast.LENGTH_SHORT).show(); return; }
        final android.app.Dialog d = new android.app.Dialog(ctx); d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(ctx); card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(LiquidGlass.panelBg(22, ctx)); card.setPadding(dp(ctx, 16), dp(ctx, 14), dp(ctx, 16), dp(ctx, 14));
        LinearLayout hr = new LinearLayout(ctx); hr.setOrientation(LinearLayout.HORIZONTAL); hr.setGravity(Gravity.CENTER_VERTICAL); hr.setPadding(0, 0, 0, dp(ctx, 10));
        TextView h = new TextView(ctx); h.setText(Lang.t("auto_41e9880d") + historyItems.size() + ")"); h.setTextColor(Color.WHITE); h.setTextSize(14.5f); h.setTypeface(Typeface.DEFAULT_BOLD);
        hr.addView(h, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView btnCl = makeBtn(ctx, Lang.t("auto_a96f30f0"), 0x33EF4444); btnCl.setTextSize(11f);
        btnCl.setOnClickListener(new OnClickListener() { public void onClick(View v) { pageItems.clear(); historyItems.clear(); thumbMap.clear(); saveHistory(); updateBadge(); d.dismiss(); } });
        LiquidGlass.enableTvFocus(btnCl, ctx);
        hr.addView(btnCl, new LinearLayout.LayoutParams(-2, dp(ctx, 28))); card.addView(hr);
        ScrollView sv = new ScrollView(ctx); LinearLayout lb = new LinearLayout(ctx); lb.setOrientation(LinearLayout.VERTICAL);
        for (final SniffedItem item : historyItems) {
            boolean cur = findByUrl(pageItems, item.url) != null;
            LinearLayout row = new LinearLayout(ctx); row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(ctx, 8), dp(ctx, 8), dp(ctx, 8), dp(ctx, 8));
            row.setBackground(boxBg(ctx, 14, cur ? 0x332563EB : 0x22FFFFFF, cur ? 0x663B82F6 : 0x22FFFFFF));
            FrameLayout tb = new FrameLayout(ctx);
            ImageView pv = new ImageView(ctx); pv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            Bitmap fr = thumbMap.get(item.url); if (fr == null) { fr = buildFallbackThumb(item); thumbMap.put(item.url, fr); }
            pv.setImageBitmap(fr); tb.addView(pv, new FrameLayout.LayoutParams(-1, -1));
            TextView db = new TextView(ctx); db.setText(item.durationText != null ? item.durationText : "00:00"); db.setTextColor(Color.WHITE); db.setTextSize(10f); db.setTypeface(Typeface.DEFAULT_BOLD);
            db.setPadding(dp(ctx, 5), dp(ctx, 2), dp(ctx, 5), dp(ctx, 2)); db.setBackground(boxBg(ctx, 6, 0xCC000000, 0));
            FrameLayout.LayoutParams bLp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END); bLp.setMargins(0, 0, dp(ctx, 4), dp(ctx, 4));
            tb.addView(db, bLp); row.addView(tb, new LinearLayout.LayoutParams(dp(ctx, 112), dp(ctx, 63)));
            String low = item.url.toLowerCase(), fmt = low.contains(".m3u8") ? "HLS" : low.contains(".mpd") ? "DASH" : "MP4";
            String su = item.url.length() > 36 ? item.url.substring(0, 36) + "..." : item.url;
            TextView info = new TextView(ctx); info.setText(fmt + " • ⏱ " + (item.durationText != null ? item.durationText : "00:00") + (cur ? " • ACTUAL" : Lang.t("auto_3512274f")) + "\\n" + su);
            info.setTextColor(Color.WHITE); info.setTextSize(11.5f); info.setMaxLines(3);
            LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(0, -2, 1f); iLp.setMargins(dp(ctx, 10), 0, 0, 0); row.addView(info, iLp);
            row.setOnClickListener(new OnClickListener() { public void onClick(View v) { d.dismiss(); if (callback != null) callback.onPick(item.url, item.referer != null && !item.referer.isEmpty() ? item.referer : currentPageUrl); } });
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(-1, -2); rLp.setMargins(0, 0, 0, dp(ctx, 8)); LiquidGlass.enableTvFocus(row, ctx);
            lb.addView(row, rLp);
        }
        sv.addView(lb); card.addView(sv, new LinearLayout.LayoutParams(-1, dp(ctx, 320)));
        d.setContentView(card, new ViewGroup.LayoutParams(dp(ctx, 355), -2));
        if (d.getWindow() != null) d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        d.show();
        if (lb.getChildCount() > 0) lb.getChildAt(0).requestFocus(); else btnCl.requestFocus();
    }
    private GradientDrawable boxBg(Context c, int r, int bg, int st) {
        float d = c.getResources().getDisplayMetrics().density;
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(r * d);
        g.setColor(bg);
        if (st != 0) g.setStroke((int) d, st);
        return g;
    }

    private TextView makeBtn(Context c, String t, int bg) {
        TextView b = new TextView(c);
        b.setText(t);
        b.setTextColor(Color.WHITE);
        b.setTextSize(12.5f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(c, 12), 0, dp(c, 12), 0);
        b.setBackground(boxBg(c, 18, bg, 0));
        return b;
    }

    private static final String[] AD_PATTERNS = {
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google",
        "popads.net", "popcash.net", "propellerads.com", "exoclick.com", "exosrv.com",
        "juicyads.com", "trafficjunky.com", "adsterra.com", "highperformanceformat.com",
        "hilltopads.net", "clickadu.com", "admaven.com", "monetag.com", "mgid.com",
        "outbrain.com", "taboola.com", "pubmatic.com", "criteo.com", "rubiconproject.com",
        "openx.net", "adnxs.com", "amazon-adsystem.com", "bidswitch.net", "smartadserver.com",
        "revcontent.com", "zedo.com", "ero-advertising.com", "plugrush.com", "realsrv.com",
        "tsyndicate.com", "acscdn.com", "onclkds.com", "dolohen.com", "pushame.com",
        "notifpush.com", "adtng.com", "bidgear.com", "cpmstar.com", "adskeeper.com",
        "/popunder", "/popads", "/ads/", "/adserver", "pagead/js/adsbygoogle"
    };

    private boolean isYtUrl(String lowUrl) {
        return lowUrl != null && (lowUrl.contains("youtube.com") || lowUrl.contains("youtu.be") || lowUrl.contains("ytimg.com") || lowUrl.contains("googlevideo.com") || lowUrl.contains("youtube-nocookie.com"));
    }

    private boolean isAdUrl(String lowUrl) {
        if (lowUrl == null || isYtUrl(lowUrl)) return false;
        for (String p : AD_PATTERNS) {
            if (lowUrl.contains(p)) return true;
        }
        return false;
    }

    private boolean isSameBaseDomain(String u1, String u2) {
        try {
            String h1 = android.net.Uri.parse(u1).getHost();
            String h2 = android.net.Uri.parse(u2).getHost();
            if (h1 == null || h2 == null) return true;
            if (h1.equalsIgnoreCase(h2)) return true;
            String[] p1 = h1.toLowerCase().split("\\.");
            String[] p2 = h2.toLowerCase().split("\\.");
            if (p1.length >= 2 && p2.length >= 2) {
                return p1[p1.length - 2].equals(p2[p2.length - 2]) && p1[p1.length - 1].equals(p2[p2.length - 1]);
            }
        } catch (Exception ignored) {}
        return true;
    }

    public boolean goBackInPage() {
        if (webView.getVisibility() == View.VISIBLE && webView.canGoBack()) {
            webView.goBack();
            return true;
        }
        return false;
    }

    private int dp(Context c, int v) { return (int) (v * c.getResources().getDisplayMetrics().density); }

    @Override
    public void setVisibility(int visibility) {
        super.setVisibility(visibility);
        if (visibility == View.VISIBLE) {
            post(new Runnable() {
                @Override
                public void run() {
                    if (urlInput != null) urlInput.requestFocus();
                }
            });
        }
    }

}
