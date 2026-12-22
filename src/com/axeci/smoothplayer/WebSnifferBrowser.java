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
import java.io.ByteArrayInputStream;
import java.util.*;
import java.util.concurrent.*;

public class WebSnifferBrowser extends FrameLayout {
    public interface OnVideoPicked {
        void onPick(String url, String referer);
        void onClose();
    }

    private final WebView webView;
    private final EditText urlInput;
    private final TextView btnDetected, emptyHint;
    private final List<String> detectedUrls = new ArrayList<>();
    private final List<String> detectedLabels = new ArrayList<>();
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
        urlInput.setHint("Pega o escribe el enlace web...");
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
            public void onDomVideo(final String src) { addStream(src); }
        }, "VideoSniffer");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, Bitmap fav) {
                if ("about:blank".equals(url)) return;
                emptyHint.setVisibility(View.GONE);
                webView.setVisibility(View.VISIBLE);
                currentPageUrl = url;
                urlInput.setText(url);
                detectedUrls.clear();
                detectedLabels.clear();
                thumbMap.clear();
                updateBadge();
            }

            @Override
            public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
                super.doUpdateVisitedHistory(view, url, isReload);
                if (url != null && !"about:blank".equals(url) && !url.equals(currentPageUrl)) {
                    currentPageUrl = url;
                    urlInput.setText(url);
                    detectedUrls.clear();
                    detectedLabels.clear();
                    thumbMap.clear();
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
                if (req.isForMainFrame() && !currentPageUrl.isEmpty() && !isSameBaseDomain(currentPageUrl, u)) {
                    Toast.makeText(getContext(), "🛡️ Redirección bloqueada", Toast.LENGTH_SHORT).show();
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
                if (low.contains(".m3u8") || low.contains(".mp4") || low.contains(".mpd") || low.contains(".webm") || low.contains(".ts?") || low.contains("mime=video") || low.contains("videoplayback") || low.contains("/hls/") || low.contains("/playlist")) {
                    addStream(u);
                }
                return super.shouldInterceptRequest(view, req);
            }
        });

        emptyHint = new TextView(ctx);
        emptyHint.setText("Pega un enlace web en la barra superior\ny reproduce el video para detectarlo");
        emptyHint.setTextColor(0xFF64748B);
        emptyHint.setTextSize(13.5f);
        emptyHint.setGravity(Gravity.CENTER);

        body.addView(webView, new LayoutParams(-1, -1));
        body.addView(emptyHint, new LayoutParams(-1, -1));
        col.addView(body, new LinearLayout.LayoutParams(-1, -1));
        addView(col, new LayoutParams(-1, -1));
    }

    private void injectSnifferJs(WebView view) {
        String js = "(function(){" +
            "function chk(u){if(typeof u==='string'&&u.startsWith('http')&&(u.indexOf('.m3u8')!==-1||u.indexOf('.mp4')!==-1||u.indexOf('.mpd')!==-1||u.indexOf('.webm')!==-1||u.indexOf('mime=video')!==-1||u.indexOf('/hls/')!==-1||u.indexOf('/playlist')!==-1))VideoSniffer.onDomVideo(u);}" +
            "function scan(d){if(!d)return;var v=d.querySelectorAll('video,source');for(var i=0;i<v.length;i++){var s=v[i].currentSrc||v[i].src;if(s&&s.startsWith('http'))VideoSniffer.onDomVideo(s);}var f=d.querySelectorAll('iframe');for(var j=0;j<f.length;j++){try{scan(f[j].contentDocument);}catch(e){}}}" +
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
            detectedUrls.clear();
            detectedLabels.clear();
            thumbMap.clear();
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

    private void addStream(final String url) {
        String lchk = url == null ? "" : url.toLowerCase();
        if (url == null || !url.startsWith("http") || url.contains("googlevideo.com") || lchk.contains(".html") || lchk.contains(".js") || lchk.contains(".css")) return;
        main.post(new Runnable() {
            public void run() {
                if (detectedUrls.contains(url)) return;
                String low = url.toLowerCase();
                String tag = low.contains(".m3u8") ? "HLS • M3U8" : low.contains(".mpd") ? "DASH • MPD" : "MP4 • Video";
                String shortName = url.length() > 38 ? url.substring(0, 38) + "..." : url;
                detectedUrls.add(0, url);
                detectedLabels.add(0, tag + "\n" + shortName);
                updateBadge();
                extractPreviewFrame(url);
            }
        });
    }

    private void extractPreviewFrame(final String url) {
        thumbPool.execute(new Runnable() {
            public void run() {
                MediaMetadataRetriever mmr = new MediaMetadataRetriever();
                try {
                    Map<String, String> headers = new HashMap<>();
                    headers.put("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36");
                    if (!currentPageUrl.isEmpty()) headers.put("Referer", currentPageUrl);
                    mmr.setDataSource(url, headers);
                    Bitmap bmp = mmr.getFrameAtTime(2000000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                    if (bmp != null) {
                        Bitmap scaled = Bitmap.createScaledBitmap(bmp, 220, 124, true);
                        thumbMap.put(url, scaled);
                    }
                } catch (Exception ignored) {
                } finally {
                    try { mmr.release(); } catch (Exception ignored) {}
                }
            }
        });
    }

    private void updateBadge() {
        btnDetected.setText("🎬 " + detectedUrls.size());
        btnDetected.setBackground(boxBg(getContext(), 18, detectedUrls.isEmpty() ? 0xFF272A36 : 0xFF2563EB, 0));
    }

    private void showDetectedDialog(Context ctx) {
        if (detectedUrls.isEmpty()) {
            Toast.makeText(ctx, "Reproduce el video en la web para detectarlo", Toast.LENGTH_SHORT).show();
            return;
        }
        final android.app.Dialog d = new android.app.Dialog(ctx);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(LiquidGlass.panelBg(22, ctx));
        card.setPadding(dp(ctx, 16), dp(ctx, 14), dp(ctx, 16), dp(ctx, 14));

        TextView h = new TextView(ctx);
        h.setText("Videos detectados (" + detectedUrls.size() + ")");
        h.setTextColor(Color.WHITE);
        h.setTextSize(15f);
        h.setTypeface(Typeface.DEFAULT_BOLD);
        h.setPadding(0, 0, 0, dp(ctx, 10));
        card.addView(h);

        for (int i = 0; i < detectedUrls.size(); i++) {
            final String chosen = detectedUrls.get(i);
            LinearLayout itemRow = new LinearLayout(ctx);
            itemRow.setOrientation(LinearLayout.HORIZONTAL);
            itemRow.setGravity(Gravity.CENTER_VERTICAL);
            itemRow.setPadding(dp(ctx, 8), dp(ctx, 8), dp(ctx, 8), dp(ctx, 8));
            itemRow.setBackground(boxBg(ctx, 14, 0x22FFFFFF, 0x22FFFFFF));

            ImageView preview = new ImageView(ctx);
            preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
            preview.setBackgroundColor(0xFF1E222D);
            Bitmap frame = thumbMap.get(chosen);
            if (frame != null) preview.setImageBitmap(frame);
            itemRow.addView(preview, new LinearLayout.LayoutParams(dp(ctx, 106), dp(ctx, 60)));

            TextView info = new TextView(ctx);
            info.setText(detectedLabels.get(i));
            info.setTextColor(Color.WHITE);
            info.setTextSize(12f);
            info.setMaxLines(3);
            LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(0, -2, 1f);
            iLp.setMargins(dp(ctx, 10), 0, 0, 0);
            itemRow.addView(info, iLp);

            itemRow.setOnClickListener(new OnClickListener() {
                public void onClick(View v) {
                    d.dismiss();
                    if (callback != null) callback.onPick(chosen, currentPageUrl);
                }
            });
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(-1, -2);
            rLp.setMargins(0, 0, 0, dp(ctx, 8));
            card.addView(itemRow, rLp);
        }
        d.setContentView(card, new ViewGroup.LayoutParams(dp(ctx, 345), -2));
        if (d.getWindow() != null) d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        d.show();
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

    private boolean isAdUrl(String lowUrl) {
        if (lowUrl == null) return false;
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
}
