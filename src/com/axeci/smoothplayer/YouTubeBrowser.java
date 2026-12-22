package com.axeci.smoothplayer;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.LruCache;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.webkit.*;
import android.widget.*;
import java.io.InputStream;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

public class YouTubeBrowser extends FrameLayout {
    public interface OnStreamCaptured {
        void onStream(String streamUrl, String title, List<String> labels, List<String> urls);
        void onClose();
    }
    private static class YtItem { String id, title, channel, thumb; }

    private final List<YtItem> items = new ArrayList<>();
    private final BaseAdapter adapter;
    private final WebView engineWeb, loginWeb;
    private final LinearLayout loginContainer, accountSheet;
    private final TextView sheetTitle;
    private final Button btnSheetPrimary, btnSheetSecondary, tabHome;
    private final EditText searchInput;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final OnStreamCaptured callback;
    private final LruCache<String, Bitmap> thumbCache = new LruCache<>(80);
    private final ExecutorService imgPool = Executors.newFixedThreadPool(6);
    private Runnable searchTask;
    private volatile boolean isPlayingTarget = false, isAppending = false;
    private String pendingTitle = "YouTube", capturedVideoUrl = "";

    public YouTubeBrowser(final Context ctx, final OnStreamCaptured cb) {
        super(ctx); this.callback = cb; setBackgroundColor(0xFF0F0F0F);
        LinearLayout mainCol = new LinearLayout(ctx); mainCol.setOrientation(LinearLayout.VERTICAL);
        mainCol.setBackgroundColor(0xFF0F0F0F);

        LinearLayout topBar = new LinearLayout(ctx); topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 8));

        tabHome = makePill(ctx, "Inicio", true, false);
        tabHome.setOnClickListener(new OnClickListener() { public void onClick(View v) { searchInput.setText(""); loadSection(""); } });
        topBar.addView(tabHome, new LinearLayout.LayoutParams(-2, dp(ctx, 34)));

        searchInput = new EditText(ctx); searchInput.setHint("Buscar en YouTube");
        searchInput.setHintTextColor(0xFF8E8E8E); searchInput.setTextColor(Color.WHITE);
        searchInput.setTextSize(13.5f); searchInput.setSingleLine(true);
        searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchInput.setPadding(dp(ctx, 14), 0, dp(ctx, 14), 0);
        searchInput.setBackground(ytBox(ctx, 18, 0xFF222222, 0x33FFFFFF));
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(0, dp(ctx, 36), 1f);
        srLp.setMargins(dp(ctx, 8), 0, dp(ctx, 8), 0);
        topBar.addView(searchInput, srLp);

        Button btnAcc = makePill(ctx, "Cuenta", false, false);
        btnAcc.setOnClickListener(new OnClickListener() { public void onClick(View v) { openAccountSheet(); } });
        topBar.addView(btnAcc, new LinearLayout.LayoutParams(-2, dp(ctx, 34)));
        mainCol.addView(topBar, new LinearLayout.LayoutParams(-1, -2));

        searchInput.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            public void onTextChanged(CharSequence s, int st, int b, int c) {
                if (searchTask != null) main.removeCallbacks(searchTask);
                final String q = s.toString().trim();
                searchTask = new Runnable() {
                    public void run() {
                        if (q.isEmpty()) loadSection("");
                        else searchYouTube(q);
                    }
                };
                main.postDelayed(searchTask, 380);
            }
            public void afterTextChanged(Editable s) {}
        });
        searchInput.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int id, KeyEvent ev) {
                String q = searchInput.getText().toString().trim();
                if (!q.isEmpty()) searchYouTube(q);
                return true;
            }
        });

        ListView listView = new ListView(ctx); listView.setDivider(null);
        android.graphics.drawable.GradientDrawable sel = new android.graphics.drawable.GradientDrawable();
        sel.setColor(0x223B82F6);
        sel.setCornerRadius(dp(ctx, 12));
        sel.setStroke(dp(ctx, 3), 0xFFFFFFFF);
        listView.setSelector(sel);
        listView.setDrawSelectorOnTop(true); listView.setDividerHeight(dp(ctx, 14));
        listView.setPadding(0, dp(ctx, 4), 0, dp(ctx, 20)); listView.setClipToPadding(false);
        adapter = new BaseAdapter() {
            public int getCount() { return items.size(); }
            public Object getItem(int p) { return items.get(p); }
            public long getItemId(int p) { return p; }
            public View getView(int p, View cv, ViewGroup vg) {
                final YtItem it = items.get(p);
                boolean isLand = ctx.getResources().getDisplayMetrics().widthPixels > ctx.getResources().getDisplayMetrics().heightPixels;
                LinearLayout card = new LinearLayout(ctx);
                card.setOrientation(isLand ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
                card.setGravity(Gravity.CENTER_VERTICAL);
                card.setPadding(isLand ? dp(ctx, 14) : 0, isLand ? dp(ctx, 8) : 0, isLand ? dp(ctx, 14) : 0, isLand ? dp(ctx, 8) : 0);
                card.setBackgroundColor(0xFF0F0F0F);

                final ImageView th = new ImageView(ctx);
                th.setScaleType(ImageView.ScaleType.CENTER_CROP);
                th.setBackgroundColor(0xFF1C1C1C);
                th.setTag(it.thumb);
                LinearLayout.LayoutParams thLp = isLand
                    ? new LinearLayout.LayoutParams(dp(ctx, 224), dp(ctx, 126))
                    : new LinearLayout.LayoutParams(-1, dp(ctx, 198));
                card.addView(th, thLp);

                LinearLayout info = new LinearLayout(ctx); info.setOrientation(LinearLayout.VERTICAL);
                info.setPadding(dp(ctx, 14), dp(ctx, 10), dp(ctx, 14), dp(ctx, 4));
                TextView tvT = new TextView(ctx); tvT.setText(it.title); tvT.setTextColor(Color.WHITE);
                tvT.setTextSize(14.5f); tvT.setTypeface(null, Typeface.BOLD); tvT.setMaxLines(2);
                info.addView(tvT);

                TextView tvC = new TextView(ctx); tvC.setText(it.channel); tvC.setTextColor(0xFFAAAAAA);
                tvC.setTextSize(12f); tvC.setMaxLines(1); tvC.setPadding(0, dp(ctx, 3), 0, 0);
                info.addView(tvC);
                card.addView(info);

                Bitmap cached = thumbCache.get(it.thumb);
                if (cached != null) {
                    th.setImageBitmap(cached);
                } else {
                    imgPool.execute(new Runnable() {
                        public void run() {
                            final Bitmap b = fetchThumb(it.thumb);
                            if (b != null) {
                                thumbCache.put(it.thumb, b);
                                main.post(new Runnable() {
                                    public void run() {
                                        if (it.thumb.equals(th.getTag())) th.setImageBitmap(b);
                                    }
                                });
                            }
                        }
                    });
                }
                return card;
            }
        };
        listView.setAdapter(adapter);
        listView.setOnScrollListener(new AbsListView.OnScrollListener() {
            private long lastLoad = 0;
            public void onScrollStateChanged(AbsListView v, int state) {}
            public void onScroll(AbsListView v, int first, int visible, int total) {
                if (total > 2 && (first + visible >= total - 1) && (System.currentTimeMillis() - lastLoad > 1000)) {
                    lastLoad = System.currentTimeMillis();
                    isAppending = true;
                    String jsScroll = "(function(){window.scrollTo(0,document.documentElement.scrollHeight||document.body.scrollHeight);window.dispatchEvent(new Event('scroll'));var b=document.querySelector('.continuations-spinner,ytm-continuation-item-renderer button,button[aria-label*=Más],button[aria-label*=More]');if(b)b.click();})();";
                    engineWeb.evaluateJavascript(jsScroll, null);
                    main.postDelayed(new Runnable() { public void run() { scrapeFeedJs(); } }, 500);
                }
            }
        });
        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> a, View v, int p, long id) {
                YtItem it = items.get(p);
                playVideoById(it.id, it.title);
            }
        });
        mainCol.addView(listView, new LinearLayout.LayoutParams(-1, -1));

        engineWeb = new WebView(ctx);
        try { android.webkit.CookieManager.getInstance().setAcceptCookie(true); android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(engineWeb, true); } catch (Throwable ignored) {}
        WebSettings ws = engineWeb.getSettings();
        ws.setJavaScriptEnabled(true); ws.setDomStorageEnabled(true);
        ws.setBlockNetworkImage(true); ws.setLoadsImagesAutomatically(false);
        ws.setUserAgentString("Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36");
        engineWeb.addJavascriptInterface(new Object() {
            @JavascriptInterface
            public void onParsedItems(final String jsonStr) {
                main.post(new Runnable() {
                    public void run() {
                        try {
                            JSONArray arr = new JSONArray(jsonStr);
                            if (arr.length() > 0 && !isAppending) items.clear();
                            Set<String> existing = new HashSet<>();
                            for (YtItem ex : items) existing.add(ex.id);
                            String dot = String.valueOf((char)46);
                            for (int i = 0; i < arr.length(); i++) {
                                JSONObject o = arr.getJSONObject(i);
                                String vid = o.optString("id");
                                if (!vid.isEmpty() && !existing.contains(vid)) {
                                    YtItem item = new YtItem();
                                    item.id = vid;
                                    item.title = o.optString("title");
                                    item.channel = o.optString("channel");
                                    item.thumb = "https://i" + dot + "ytimg" + dot + "com/vi/" + vid + "/hqdefault.jpg";
                                    if (!item.title.isEmpty()) { items.add(item); existing.add(vid); }
                                }
                            }
                            adapter.notifyDataSetChanged(); if (listView.getVisibility() == View.VISIBLE && !listView.hasFocus() && !searchInput.hasFocus()) listView.requestFocus();
                        } catch (Throwable ignored) {}
                    }
                });
            }
        }, "AndroidBridge");

        engineWeb.setWebViewClient(new WebViewClient() {
            public void onPageFinished(WebView view, String url) {
                scrapeFeedJs();
                main.postDelayed(new Runnable() { public void run() { scrapeFeedJs(); } }, 450);
                main.postDelayed(new Runnable() { public void run() { scrapeFeedJs(); } }, 1100);
            }
        });

        engineWeb.setAlpha(0.01f);
        addView(engineWeb, new LayoutParams(-1, -1));
        addView(mainCol, new LayoutParams(-1, -1));

        accountSheet = new LinearLayout(ctx); accountSheet.setOrientation(LinearLayout.VERTICAL);
        accountSheet.setBackground(ytBox(ctx, 20, 0xFF1F1F1F, 0x33FFFFFF));
        accountSheet.setPadding(dp(ctx, 20), dp(ctx, 22), dp(ctx, 20), dp(ctx, 26)); accountSheet.setVisibility(8);
        sheetTitle = new TextView(ctx); sheetTitle.setText("Cuenta de YouTube"); sheetTitle.setTextColor(Color.WHITE);
        sheetTitle.setTextSize(16f); sheetTitle.setTypeface(null, Typeface.BOLD); sheetTitle.setPadding(0, 0, 0, dp(ctx, 16));
        accountSheet.addView(sheetTitle);
        btnSheetPrimary = makeSheetBtn(ctx, "Iniciar sesión ahora", Color.WHITE);
        accountSheet.addView(btnSheetPrimary, new LinearLayout.LayoutParams(-1, dp(ctx, 46)));
        btnSheetSecondary = makeSheetBtn(ctx, "Cambiar cuenta de Google", 0xFFFF5252);
        LinearLayout.LayoutParams secLp = new LinearLayout.LayoutParams(-1, dp(ctx, 46)); secLp.setMargins(0, dp(ctx, 10), 0, 0);
        btnSheetSecondary.setVisibility(8); accountSheet.addView(btnSheetSecondary, secLp);
        Button btnCancel = makeSheetBtn(ctx, "Cerrar", 0xFFAAAAAA);
        LinearLayout.LayoutParams canLp = new LinearLayout.LayoutParams(-1, dp(ctx, 42)); canLp.setMargins(0, dp(ctx, 10), 0, 0);
        btnCancel.setOnClickListener(new OnClickListener() { public void onClick(View v) { accountSheet.setVisibility(8); } });
        accountSheet.addView(btnCancel, canLp);
        addView(accountSheet, new LayoutParams(-1, -2, Gravity.BOTTOM));

        loginContainer = new LinearLayout(ctx); loginContainer.setOrientation(LinearLayout.VERTICAL);
        loginContainer.setBackgroundColor(0xFF0F0F0F); loginContainer.setVisibility(8);
        Button btnDone = makePill(ctx, "Listo • Volver a YouTube", true, false);
        btnDone.setOnClickListener(new OnClickListener() { public void onClick(View v) { loginContainer.setVisibility(8); loadSection(""); } });
        LinearLayout.LayoutParams dlLp = new LinearLayout.LayoutParams(-1, dp(ctx, 38)); dlLp.setMargins(dp(ctx, 14), dp(ctx, 10), dp(ctx, 14), dp(ctx, 10));
        loginContainer.addView(btnDone, dlLp);
        loginWeb = new WebView(ctx); loginWeb.getSettings().setJavaScriptEnabled(true); loginWeb.getSettings().setDomStorageEnabled(true);
        loginWeb.setWebViewClient(new WebViewClient());
        loginContainer.addView(loginWeb, new LayoutParams(-1, -1)); addView(loginContainer, new LayoutParams(-1, -1));
    }

    public void openHome() {
        new Thread(new Runnable() { public void run() { try { RealYtExtractor.init(); } catch (Throwable e) {} } }).start();
        if (items.isEmpty()) loadSection("");
    }
    private String ytBase() { String d = String.valueOf((char)46); return "https://m" + d + "youtube" + d + "com"; }
    private void loadSection(String p) { isPlayingTarget = false; isAppending = false; engineWeb.loadUrl(ytBase() + p); }
    private void searchYouTube(String q) {
        try { isPlayingTarget = false; isAppending = false; engineWeb.loadUrl(ytBase() + "/results?search_query=" + URLEncoder.encode(q, "UTF-8")); }
        catch (Throwable e) {}
    }
    private void playVideoById(String id, final String t) {
        setVisibility(View.GONE);
        if (callback != null) callback.onStream("LOADING", t, Arrays.asList("720p"), Arrays.asList(""));
        RealYtExtractor.extract(id, new RealYtExtractor.Callback() {
            public void onExtracted(String title, List<String> labels, List<String> videoUrls, String audioUrl) {
                List<String> combinedUrls = new ArrayList<>();
                for (int i = 0; i < videoUrls.size(); i++) {
                    String q = labels.get(i), v = videoUrls.get(i);
                    combinedUrls.add(q.contains("(HQ)") && !audioUrl.isEmpty() ? (v + "|||" + audioUrl) : v);
                }
                int defIdx = 0, idx1080 = -1, idx1080_60 = -1, idxMaxBelow = -1, maxBelow = 0;
                for (int i = 0; i < labels.size(); i++) {
                    String lb = labels.get(i).toLowerCase();
                    if (lb.startsWith("1080p60")) idx1080_60 = i;
                    else if (lb.startsWith("1080p")) idx1080 = i;
                    else {
                        int pPos = lb.indexOf('p');
                        if (pPos > 0) {
                            try {
                                int r = Integer.parseInt(lb.substring(0, pPos).trim());
                                if (r < 1080 && r > maxBelow) { maxBelow = r; idxMaxBelow = i; }
                            } catch (Throwable ignored) {}
                        }
                    }
                }
                boolean isTvBox = getContext().getPackageManager().hasSystemFeature("android.software.leanback");
                int idxDirectTv = -1;
                for (int i = 0; i < labels.size(); i++) { if (!labels.get(i).contains("(HQ)")) { idxDirectTv = i; break; } }
                if (isTvBox && idxDirectTv != -1) defIdx = idxDirectTv;
                else if (isTvBox && idxMaxBelow != -1) defIdx = idxMaxBelow;
                else if (idx1080 != -1) defIdx = idx1080;
                else if (idx1080_60 != -1) defIdx = idx1080_60;
                else if (idxMaxBelow != -1) defIdx = idxMaxBelow;
                if (callback != null) callback.onStream(combinedUrls.get(defIdx), title, labels, combinedUrls);
            }
            public void onError(final String err) {
                        engineWeb.onResume();
                        engineWeb.resumeTimers();
                        engineWeb.loadUrl(ytBase() + "/watch?v=" + id);
                        final int[] tries = {0};
                        final Runnable pollVideo = new Runnable() {
                            public void run() {
                                tries[0]++;
                                engineWeb.evaluateJavascript("(function(){var v=document.querySelector('video');if(v){v.muted=true;v.play();return v.currentSrc||v.src||'';}return '';})();", new android.webkit.ValueCallback<String>() {
                                    public void onReceiveValue(String val) {
                                        String u = val == null ? "" : val.replace("\"", "").trim();
                                        if (u.startsWith("http") && callback != null) {
                                            engineWeb.stopLoading();
                                            engineWeb.onPause();
                                            callback.onStream(u, t, Arrays.asList("Auto (TV)"), Arrays.asList(u));
                                        } else if (tries[0] < 4) {
                                            main.postDelayed(pollVideo, 1300);
                                        } else {
                                            setVisibility(View.VISIBLE);
                                            Toast.makeText(getContext(), "No se pudo cargar este video", Toast.LENGTH_SHORT).show();
                                        }
                                    }
                                });
                            }
                        };
                        main.postDelayed(pollVideo, 1500);
                    }
                });oothplayer;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.LruCache;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.webkit.*;
import android.widget.*;
import java.io.InputStream;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

public class YouTubeBrowser extends FrameLayout {
    public interface OnStreamCaptured {
        void onStream(String streamUrl, String title, List<String> labels, List<String> urls);
        void onClose();
    }
    private static class YtItem { String id, title, channel, thumb; }

    private final List<YtItem> items = new ArrayList<>();
    private final BaseAdapter adapter;
    private final WebView engineWeb, loginWeb;
    private final LinearLayout loginContainer, accountSheet;
    private final TextView sheetTitle;
    private final Button btnSheetPrimary, btnSheetSecondary, tabHome;
    private final EditText searchInput;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final OnStreamCaptured callback;
    private final LruCache<String, Bitmap> thumbCache = new LruCache<>(80);
    private final ExecutorService imgPool = Executors.newFixedThreadPool(6);
    private Runnable searchTask;
    private volatile boolean isPlayingTarget = false, isAppending = false;
    private String pendingTitle = "YouTube", capturedVideoUrl = "";

    public YouTubeBrowser(final Context ctx, final OnStreamCaptured cb) {
        super(ctx); this.callback = cb; setBackgroundColor(0xFF0F0F0F);
        LinearLayout mainCol = new LinearLayout(ctx); mainCol.setOrientation(LinearLayout.VERTICAL);
        mainCol.setBackgroundColor(0xFF0F0F0F);

        LinearLayout topBar = new LinearLayout(ctx); topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 8));

        tabHome = makePill(ctx, "Inicio", true, false);
        tabHome.setOnClickListener(new OnClickListener() { public void onClick(View v) { searchInput.setText(""); loadSection(""); } });
        topBar.addView(tabHome, new LinearLayout.LayoutParams(-2, dp(ctx, 34)));

        searchInput = new EditText(ctx); searchInput.setHint("Buscar en YouTube");
        searchInput.setHintTextColor(0xFF8E8E8E); searchInput.setTextColor(Color.WHITE);
        searchInput.setTextSize(13.5f); searchInput.setSingleLine(true);
        searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchInput.setPadding(dp(ctx, 14), 0, dp(ctx, 14), 0);
        searchInput.setBackground(ytBox(ctx, 18, 0xFF222222, 0x33FFFFFF));
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(0, dp(ctx, 36), 1f);
        srLp.setMargins(dp(ctx, 8), 0, dp(ctx, 8), 0);
        topBar.addView(searchInput, srLp);

        Button btnAcc = makePill(ctx, "Cuenta", false, false);
        btnAcc.setOnClickListener(new OnClickListener() { public void onClick(View v) { openAccountSheet(); } });
        topBar.addView(btnAcc, new LinearLayout.LayoutParams(-2, dp(ctx, 34)));
        mainCol.addView(topBar, new LinearLayout.LayoutParams(-1, -2));

        searchInput.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            public void onTextChanged(CharSequence s, int st, int b, int c) {
                if (searchTask != null) main.removeCallbacks(searchTask);
                final String q = s.toString().trim();
                searchTask = new Runnable() {
                    public void run() {
                        if (q.isEmpty()) loadSection("");
                        else searchYouTube(q);
                    }
                };
                main.postDelayed(searchTask, 380);
            }
            public void afterTextChanged(Editable s) {}
        });
        searchInput.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int id, KeyEvent ev) {
                String q = searchInput.getText().toString().trim();
                if (!q.isEmpty()) searchYouTube(q);
                return true;
            }
        });

        ListView listView = new ListView(ctx); listView.setDivider(null);
        android.graphics.drawable.GradientDrawable sel = new android.graphics.drawable.GradientDrawable();
        sel.setColor(0x223B82F6);
        sel.setCornerRadius(dp(ctx, 12));
        sel.setStroke(dp(ctx, 3), 0xFFFFFFFF);
        listView.setSelector(sel);
        listView.setDrawSelectorOnTop(true); listView.setDividerHeight(dp(ctx, 14));
        listView.setPadding(0, dp(ctx, 4), 0, dp(ctx, 20)); listView.setClipToPadding(false);
        adapter = new BaseAdapter() {
            public int getCount() { return items.size(); }
            public Object getItem(int p) { return items.get(p); }
            public long getItemId(int p) { return p; }
            public View getView(int p, View cv, ViewGroup vg) {
                final YtItem it = items.get(p);
                boolean isLand = ctx.getResources().getDisplayMetrics().widthPixels > ctx.getResources().getDisplayMetrics().heightPixels;
                LinearLayout card = new LinearLayout(ctx);
                card.setOrientation(isLand ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
                card.setGravity(Gravity.CENTER_VERTICAL);
                card.setPadding(isLand ? dp(ctx, 14) : 0, isLand ? dp(ctx, 8) : 0, isLand ? dp(ctx, 14) : 0, isLand ? dp(ctx, 8) : 0);
                card.setBackgroundColor(0xFF0F0F0F);

                final ImageView th = new ImageView(ctx);
                th.setScaleType(ImageView.ScaleType.CENTER_CROP);
                th.setBackgroundColor(0xFF1C1C1C);
                th.setTag(it.thumb);
                LinearLayout.LayoutParams thLp = isLand
                    ? new LinearLayout.LayoutParams(dp(ctx, 224), dp(ctx, 126))
                    : new LinearLayout.LayoutParams(-1, dp(ctx, 198));
                card.addView(th, thLp);

                LinearLayout info = new LinearLayout(ctx); info.setOrientation(LinearLayout.VERTICAL);
                info.setPadding(dp(ctx, 14), dp(ctx, 10), dp(ctx, 14), dp(ctx, 4));
                TextView tvT = new TextView(ctx); tvT.setText(it.title); tvT.setTextColor(Color.WHITE);
                tvT.setTextSize(14.5f); tvT.setTypeface(null, Typeface.BOLD); tvT.setMaxLines(2);
                info.addView(tvT);

                TextView tvC = new TextView(ctx); tvC.setText(it.channel); tvC.setTextColor(0xFFAAAAAA);
                tvC.setTextSize(12f); tvC.setMaxLines(1); tvC.setPadding(0, dp(ctx, 3), 0, 0);
                info.addView(tvC);
                card.addView(info);

                Bitmap cached = thumbCache.get(it.thumb);
                if (cached != null) {
                    th.setImageBitmap(cached);
                } else {
                    imgPool.execute(new Runnable() {
                        public void run() {
                            final Bitmap b = fetchThumb(it.thumb);
                            if (b != null) {
                                thumbCache.put(it.thumb, b);
                                main.post(new Runnable() {
                                    public void run() {
                                        if (it.thumb.equals(th.getTag())) th.setImageBitmap(b);
                                    }
                                });
                            }
                        }
                    });
                }
                return card;
            }
        };
        listView.setAdapter(adapter);
        listView.setOnScrollListener(new AbsListView.OnScrollListener() {
            private long lastLoad = 0;
            public void onScrollStateChanged(AbsListView v, int state) {}
            public void onScroll(AbsListView v, int first, int visible, int total) {
                if (total > 2 && (first + visible >= total - 1) && (System.currentTimeMillis() - lastLoad > 1000)) {
                    lastLoad = System.currentTimeMillis();
                    isAppending = true;
                    String jsScroll = "(function(){window.scrollTo(0,document.documentElement.scrollHeight||document.body.scrollHeight);window.dispatchEvent(new Event('scroll'));var b=document.querySelector('.continuations-spinner,ytm-continuation-item-renderer button,button[aria-label*=Más],button[aria-label*=More]');if(b)b.click();})();";
                    engineWeb.evaluateJavascript(jsScroll, null);
                    main.postDelayed(new Runnable() { public void run() { scrapeFeedJs(); } }, 500);
                }
            }
        });
        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> a, View v, int p, long id) {
                YtItem it = items.get(p);
                playVideoById(it.id, it.title);
            }
        });
        mainCol.addView(listView, new LinearLayout.LayoutParams(-1, -1));

        engineWeb = new WebView(ctx);
        try { android.webkit.CookieManager.getInstance().setAcceptCookie(true); android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(engineWeb, true); } catch (Throwable ignored) {}
        WebSettings ws = engineWeb.getSettings();
        ws.setJavaScriptEnabled(true); ws.setDomStorageEnabled(true);
        ws.setBlockNetworkImage(true); ws.setLoadsImagesAutomatically(false);
        ws.setUserAgentString("Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36");
        engineWeb.addJavascriptInterface(new Object() {
            @JavascriptInterface
            public void onParsedItems(final String jsonStr) {
                main.post(new Runnable() {
                    public void run() {
                        try {
                            JSONArray arr = new JSONArray(jsonStr);
                            if (arr.length() > 0 && !isAppending) items.clear();
                            Set<String> existing = new HashSet<>();
                            for (YtItem ex : items) existing.add(ex.id);
                            String dot = String.valueOf((char)46);
                            for (int i = 0; i < arr.length(); i++) {
                                JSONObject o = arr.getJSONObject(i);
                                String vid = o.optString("id");
                                if (!vid.isEmpty() && !existing.contains(vid)) {
                                    YtItem item = new YtItem();
                                    item.id = vid;
                                    item.title = o.optString("title");
                                    item.channel = o.optString("channel");
                                    item.thumb = "https://i" + dot + "ytimg" + dot + "com/vi/" + vid + "/hqdefault.jpg";
                                    if (!item.title.isEmpty()) { items.add(item); existing.add(vid); }
                                }
                            }
                            adapter.notifyDataSetChanged(); if (listView.getVisibility() == View.VISIBLE && !listView.hasFocus() && !searchInput.hasFocus()) listView.requestFocus();
                        } catch (Throwable ignored) {}
                    }
                });
            }
        }, "AndroidBridge");

        engineWeb.setWebViewClient(new WebViewClient() {
            public void onPageFinished(WebView view, String url) {
                scrapeFeedJs();
                main.postDelayed(new Runnable() { public void run() { scrapeFeedJs(); } }, 450);
                main.postDelayed(new Runnable() { public void run() { scrapeFeedJs(); } }, 1100);
            }
        });

        engineWeb.setAlpha(0.01f);
        addView(engineWeb, new LayoutParams(-1, -1));
        addView(mainCol, new LayoutParams(-1, -1));

        accountSheet = new LinearLayout(ctx); accountSheet.setOrientation(LinearLayout.VERTICAL);
        accountSheet.setBackground(ytBox(ctx, 20, 0xFF1F1F1F, 0x33FFFFFF));
        accountSheet.setPadding(dp(ctx, 20), dp(ctx, 22), dp(ctx, 20), dp(ctx, 26)); accountSheet.setVisibility(8);
        sheetTitle = new TextView(ctx); sheetTitle.setText("Cuenta de YouTube"); sheetTitle.setTextColor(Color.WHITE);
        sheetTitle.setTextSize(16f); sheetTitle.setTypeface(null, Typeface.BOLD); sheetTitle.setPadding(0, 0, 0, dp(ctx, 16));
        accountSheet.addView(sheetTitle);
        btnSheetPrimary = makeSheetBtn(ctx, "Iniciar sesión ahora", Color.WHITE);
        accountSheet.addView(btnSheetPrimary, new LinearLayout.LayoutParams(-1, dp(ctx, 46)));
        btnSheetSecondary = makeSheetBtn(ctx, "Cambiar cuenta de Google", 0xFFFF5252);
        LinearLayout.LayoutParams secLp = new LinearLayout.LayoutParams(-1, dp(ctx, 46)); secLp.setMargins(0, dp(ctx, 10), 0, 0);
        btnSheetSecondary.setVisibility(8); accountSheet.addView(btnSheetSecondary, secLp);
        Button btnCancel = makeSheetBtn(ctx, "Cerrar", 0xFFAAAAAA);
        LinearLayout.LayoutParams canLp = new LinearLayout.LayoutParams(-1, dp(ctx, 42)); canLp.setMargins(0, dp(ctx, 10), 0, 0);
        btnCancel.setOnClickListener(new OnClickListener() { public void onClick(View v) { accountSheet.setVisibility(8); } });
        accountSheet.addView(btnCancel, canLp);
        addView(accountSheet, new LayoutParams(-1, -2, Gravity.BOTTOM));

        loginContainer = new LinearLayout(ctx); loginContainer.setOrientation(LinearLayout.VERTICAL);
        loginContainer.setBackgroundColor(0xFF0F0F0F); loginContainer.setVisibility(8);
        Button btnDone = makePill(ctx, "Listo • Volver a YouTube", true, false);
        btnDone.setOnClickListener(new OnClickListener() { public void onClick(View v) { loginContainer.setVisibility(8); loadSection(""); } });
        LinearLayout.LayoutParams dlLp = new LinearLayout.LayoutParams(-1, dp(ctx, 38)); dlLp.setMargins(dp(ctx, 14), dp(ctx, 10), dp(ctx, 14), dp(ctx, 10));
        loginContainer.addView(btnDone, dlLp);
        loginWeb = new WebView(ctx); loginWeb.getSettings().setJavaScriptEnabled(true); loginWeb.getSettings().setDomStorageEnabled(true);
        loginWeb.setWebViewClient(new WebViewClient());
        loginContainer.addView(loginWeb, new LayoutParams(-1, -1)); addView(loginContainer, new LayoutParams(-1, -1));
    }

    public void openHome() {
        new Thread(new Runnable() { public void run() { try { RealYtExtractor.init(); } catch (Throwable e) {} } }).start();
        if (items.isEmpty()) loadSection("");
    }
    private String ytBase() { String d = String.valueOf((char)46); return "https://m" + d + "youtube" + d + "com"; }
    private void loadSection(String p) { isPlayingTarget = false; isAppending = false; engineWeb.loadUrl(ytBase() + p); }
    private void searchYouTube(String q) {
        try { isPlayingTarget = false; isAppending = false; engineWeb.loadUrl(ytBase() + "/results?search_query=" + URLEncoder.encode(q, "UTF-8")); }
        catch (Throwable e) {}
    }
    private void playVideoById(String id, final String t) {
        setVisibility(View.GONE);
        if (callback != null) callback.onStream("LOADING", t, Arrays.asList("720p"), Arrays.asList(""));
        RealYtExtractor.extract(id, new RealYtExtractor.Callback() {
            public void onExtracted(String title, List<String> labels, List<String> videoUrls, String audioUrl) {
                List<String> combinedUrls = new ArrayList<>();
                for (int i = 0; i < videoUrls.size(); i++) {
                    String q = labels.get(i), v = videoUrls.get(i);
                    combinedUrls.add(q.contains("(HQ)") && !audioUrl.isEmpty() ? (v + "|||" + audioUrl) : v);
                }
                int defIdx = 0, idx1080 = -1, idx1080_60 = -1, idxMaxBelow = -1, maxBelow = 0;
                for (int i = 0; i < labels.size(); i++) {
                    String lb = labels.get(i).toLowerCase();
                    if (lb.startsWith("1080p60")) idx1080_60 = i;
                    else if (lb.startsWith("1080p")) idx1080 = i;
                    else {
                        int pPos = lb.indexOf('p');
                        if (pPos > 0) {
                            try {
                                int r = Integer.parseInt(lb.substring(0, pPos).trim());
                                if (r < 1080 && r > maxBelow) { maxBelow = r; idxMaxBelow = i; }
                            } catch (Throwable ignored) {}
                        }
                    }
                }
                boolean isTvBox = getContext().getPackageManager().hasSystemFeature("android.software.leanback");
                int idxDirectTv = -1;
                for (int i = 0; i < labels.size(); i++) { if (!labels.get(i).contains("(HQ)")) { idxDirectTv = i; break; } }
                if (isTvBox && idxDirectTv != -1) defIdx = idxDirectTv;
                else if (isTvBox && idxMaxBelow != -1) defIdx = idxMaxBelow;
                else if (idx1080 != -1) defIdx = idx1080;
                else if (idx1080_60 != -1) defIdx = idx1080_60;
                else if (idxMaxBelow != -1) defIdx = idxMaxBelow;
                if (callback != null) callback.onStream(combinedUrls.get(defIdx), title, labels, combinedUrls);
            }
            public void onError(final String err) {
                        engineWeb.loadUrl(ytBase() + "/watch?v=" + id);
                        main.postDelayed(new Runnable() {
                            public void run() {
                                engineWeb.evaluateJavascript("(function(){var v=document.querySelector('video');return v?(v.currentSrc||v.src):'';})();", new android.webkit.ValueCallback<String>() {
                                    public void onReceiveValue(String val) {
                                        String u = val == null ? "" : val.replace("\"", "").trim();
                                        if (u.startsWith("http") && callback != null) {
                                            callback.onStream(u, t, Arrays.asList("Auto (TV)"), Arrays.asList(u));
                                        } else {
                                            setVisibility(View.VISIBLE);
                                            Toast.makeText(getContext(), "No se pudo cargar este video", Toast.LENGTH_SHORT).show();
                                        }
                                    }
                                });
                            }
                        }, 2600);
                    }
        });
    }

    private void openAccountSheet() {
        String ck = android.webkit.CookieManager.getInstance().getCookie(ytBase());
        boolean ok = ck != null && (ck.contains("SID=") || ck.contains("LOGIN_INFO="));
        if (ok) {
            sheetTitle.setText("Cuenta de Google conectada"); btnSheetPrimary.setText("Actualizar recomendaciones");
            btnSheetPrimary.setOnClickListener(new OnClickListener() { public void onClick(View v) { accountSheet.setVisibility(8); loadSection(""); } });
            btnSheetSecondary.setVisibility(0);
            btnSheetSecondary.setOnClickListener(new OnClickListener() { public void onClick(View v) { accountSheet.setVisibility(8); android.webkit.CookieManager.getInstance().removeAllCookies(null); openLogin(); } });
        } else {
            sheetTitle.setText("Iniciar sesión en YouTube"); btnSheetPrimary.setText("Iniciar sesión ahora");
            btnSheetPrimary.setOnClickListener(new OnClickListener() { public void onClick(View v) { accountSheet.setVisibility(8); openLogin(); } });
            btnSheetSecondary.setVisibility(8);
        }
        accountSheet.setVisibility(0);
    }
    private void openLogin() {
        loginContainer.setVisibility(0); String d = String.valueOf((char)46);
        loginWeb.loadUrl("https://accounts" + d + "google" + d + "com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fm" + d + "youtube" + d + "com");
    }
    private void scrapeFeedJs() {
        String js = "(function(){var r=new Array(),s={},a=document.querySelectorAll('a[href*=\"/watch?v=\"]');for(var i=0;i<a.length;i++){var h=a[i].getAttribute('href')||'',m=h.match(/v=([a-zA-Z0-9_-]{11})/);if(m&&!s[m.at(1)]){var c=a[i].closest('ytm-video-with-context-renderer,ytm-compact-video-renderer,ytm-rich-item-renderer')||a[i].parentElement;var t=c?c.querySelector('h3,h4,.media-item-headline'):null;var ch=c?c.querySelector('.ytm-badge-and-byline-item-byline,.subhead'):null;var tt=t?t.innerText.trim():(a[i].innerText||'').trim();if(tt&&tt.length>2){s[m.at(1)]=1;r.push({id:m.at(1),title:tt,channel:ch?ch.innerText.trim():'YouTube'});}}}if(r.length>0)AndroidBridge.onParsedItems(JSON.stringify(r));})();";
        engineWeb.evaluateJavascript(js, null);
    }
    private Bitmap fetchThumb(String u) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
            c.setConnectTimeout(3500); c.setReadTimeout(3500);
            InputStream i = c.getInputStream();
            BitmapFactory.Options opt = new BitmapFactory.Options();
            opt.inPreferredConfig = Bitmap.Config.RGB_565;
            Bitmap b = BitmapFactory.decodeStream(i, null, opt);
            i.close(); return b;
        } catch (Throwable e) { return null; }
    }
    private GradientDrawable ytBox(Context c, int r, int bg, int st) {
        float d = c.getResources().getDisplayMetrics().density;
        GradientDrawable g = new GradientDrawable(); g.setCornerRadius(r * d); g.setColor(bg);
        if (st != 0) g.setStroke((int)(1f * d), st);
        return g;
    }
    private Button makePill(Context c, String t, boolean a, boolean dng) {
        Button b = new Button(c); b.setText(t); b.setAllCaps(false); b.setTextSize(12f);
        b.setTextColor(a ? 0xFF0F0F0F : Color.WHITE);
        b.setBackground(ytBox(c, 18, a ? Color.WHITE : 0xFF272727, 0));
        b.setPadding(dp(c, 14), 0, dp(c, 14), 0); b.setMinWidth(0); b.setMinimumWidth(0); b.setMinHeight(0); b.setMinimumHeight(0);
        return b;
    }
    private Button makeSheetBtn(Context c, String t, int col) {
        Button b = new Button(c); b.setText(t); b.setAllCaps(false); b.setTextSize(14f);
        b.setTextColor(col); b.setBackground(ytBox(c, 14, 0xFF2A2A2A, 0)); return b;
    }
    private int dp(Context c, int v) { return (int)(v * c.getResources().getDisplayMetrics().density); }
}
