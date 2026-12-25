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
    private ListView listView;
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
        super(ctx); this.callback = cb; LiquidGlass.applyBackdrop(this);
        LinearLayout mainCol = new LinearLayout(ctx); mainCol.setOrientation(LinearLayout.VERTICAL);
        LiquidGlass.applyBackdrop(mainCol);

        LinearLayout topBar = new LinearLayout(ctx); topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 8));

        tabHome = makePill(ctx, Lang.t("auto_bf89f675"), true, false);
        tabHome.setOnClickListener(new OnClickListener() { public void onClick(View v) { searchInput.setText(""); loadSection(""); postDelayed(new Runnable(){ public void run(){ if (listView != null && listView.getCount() > 0) { listView.requestFocus(); listView.setSelection(0); } } }, 350); } });
        topBar.addView(tabHome, new LinearLayout.LayoutParams(-2, dp(ctx, 34)));

        searchInput = new EditText(ctx); searchInput.setHint(Lang.t("auto_da6f75b1"));
        searchInput.setHintTextColor(0xFF8E8E8E); searchInput.setTextColor(Color.WHITE);
        searchInput.setTextSize(13.5f); searchInput.setSingleLine(true);
        searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchInput.setPadding(dp(ctx, 14), 0, dp(ctx, 14), 0);
        searchInput.setBackground(ytBox(ctx, 18, 0x22FFFFFF, 0x33FFFFFF));
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(0, dp(ctx, 36), 1f);
        srLp.setMargins(dp(ctx, 8), 0, dp(ctx, 8), 0);
        topBar.addView(searchInput, srLp);

        btnAcc = makePill(ctx, Lang.t("auto_d1ef184f"), false, false);
        btnAcc.setOnClickListener(new OnClickListener() { public void onClick(View v) { openAccountSheet(); } });
        topBar.addView(btnAcc, new LinearLayout.LayoutParams(-2, dp(ctx, 34)));
                mainCol.addView(topBar, new LinearLayout.LayoutParams(-1, -2));
        tabHome.setBackground(LiquidGlass.panelBgTinted(22, getContext(), 0x4D1322)); LiquidGlass.enableTvFocus(tabHome, ctx);
        searchInput.setBackground(LiquidGlass.panelBgTinted(22, getContext(), 0x4D1322)); LiquidGlass.enableTvFocus(searchInput, ctx);
        btnAcc.setBackground(LiquidGlass.panelBgTinted(22, getContext(), 0x4D1322)); LiquidGlass.enableTvFocus(btnAcc, ctx);
        tabHome.setNextFocusRightId(searchInput.getId());
        searchInput.setNextFocusLeftId(tabHome.getId());
        searchInput.setNextFocusRightId(btnAcc.getId());
        btnAcc.setNextFocusLeftId(searchInput.getId());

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

        listView = new ListView(ctx); listView.setDivider(null);
        android.graphics.drawable.GradientDrawable sel = new android.graphics.drawable.GradientDrawable();
        sel.setColor(0x223B82F6);
        sel.setCornerRadius(dp(ctx, 12));
        sel.setStroke(dp(ctx, 3), 0xFFFFFFFF);
        listView.setSelector(sel);
        listView.setDrawSelectorOnTop(true); listView.setDividerHeight(0);
        listView.setPadding(0, dp(ctx, 4), 0, dp(ctx, 20)); listView.setClipToPadding(false);
        listView.setFocusable(true);
        listView.setItemsCanFocus(false);
        if (listView.getId() == View.NO_ID) listView.setId(View.generateViewId());
        listView.setNextFocusUpId(searchInput.getId());
        tabHome.setNextFocusDownId(listView.getId());
        searchInput.setNextFocusDownId(listView.getId());
        btnAcc.setNextFocusDownId(listView.getId());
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
                card.setPadding(isLand ? dp(ctx, 14) : 0, isLand ? dp(ctx, 6) : 0, isLand ? dp(ctx, 14) : 0, isLand ? dp(ctx, 6) : 0);
                card.setBackgroundColor(0);

                final ImageView th = new ImageView(ctx);
                th.setScaleType(ImageView.ScaleType.CENTER_CROP);
                th.setBackgroundColor(0x22FFFFFF);
                th.setTag(it.thumb);
                LinearLayout.LayoutParams thLp = isLand
                    ? new LinearLayout.LayoutParams(dp(ctx, 224), dp(ctx, 126))
                    : new LinearLayout.LayoutParams(-1, dp(ctx, 198));
                card.addView(th, thLp);

                LinearLayout info = new LinearLayout(ctx); info.setOrientation(LinearLayout.VERTICAL);
                info.setBackground(LiquidGlass.panelBgTinted(0, ctx, 0x4D1322));
                LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(-1, -2);
                infoLp.setMargins(0, 0, 0, 0);
                info.setLayoutParams(infoLp);
                info.setPadding(dp(ctx, 14), dp(ctx, 10), dp(ctx, 14), dp(ctx, 10));
                TextView tvT = new TextView(ctx); tvT.setText(it.title); LiquidGlass.styleGlassText(tvT, true);
                tvT.setTextSize(14.5f); tvT.setTypeface(null, Typeface.BOLD); tvT.setMaxLines(2);
                info.addView(tvT);

                TextView tvC = new TextView(ctx); tvC.setText(it.channel); LiquidGlass.styleGlassText(tvC, false); tvC.setTextColor(0xBFE6ECF5);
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
        ws.setJavaScriptEnabled(true); ws.setDomStorageEnabled(true); ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setBlockNetworkImage(true); ws.setLoadsImagesAutomatically(false);
        ws.setUserAgentString("Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36");
        engineWeb.addJavascriptInterface(new Object() {
            @JavascriptInterface
            public void onAccountAvatar(final String avUrl) { loadAvatarIcon(avUrl); }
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
        accountSheet.setBackground(ytBox(ctx, 24, 0xF6131620, 0x33FFFFFF));
        accountSheet.setElevation(28f);
        accountSheet.setPadding(dp(ctx, 20), dp(ctx, 22), dp(ctx, 20), dp(ctx, 24));
        sheetTitle = new TextView(ctx); sheetTitle.setText(Lang.t("auto_374079ed")); sheetTitle.setTextColor(Color.WHITE);
        sheetTitle.setTextSize(17f); sheetTitle.setTypeface(null, Typeface.BOLD); sheetTitle.setPadding(0, 0, 0, dp(ctx, 14));
        accountSheet.addView(sheetTitle);

        Button btnHist = makeSheetBtn(ctx, "📜  Historial", Color.WHITE);
        btnHist.setOnClickListener(new OnClickListener() { public void onClick(View v) { accountSheet.setVisibility(8); if (listView != null) { listView.setFocusable(true); listView.requestFocus(); } loadSection("/feed/history"); } });
        accountSheet.addView(btnHist, new LinearLayout.LayoutParams(-1, dp(ctx, 44)));

        Button btnPlayL = makeSheetBtn(ctx, "📁  Playlists", Color.WHITE);
        btnPlayL.setOnClickListener(new OnClickListener() { public void onClick(View v) { accountSheet.setVisibility(8); if (listView != null) { listView.setFocusable(true); listView.requestFocus(); } loadSection("/feed/playlists"); } });
        LinearLayout.LayoutParams plLp = new LinearLayout.LayoutParams(-1, dp(ctx, 44)); plLp.setMargins(0, dp(ctx, 8), 0, 0);
        accountSheet.addView(btnPlayL, plLp);

        Button btnMus = makeSheetBtn(ctx, "🎵  Música", Color.WHITE);
        btnMus.setOnClickListener(new OnClickListener() { public void onClick(View v) { accountSheet.setVisibility(8); if (listView != null) { listView.setFocusable(true); listView.requestFocus(); } loadSection("/results?search_query=music"); } });
        LinearLayout.LayoutParams musLp = new LinearLayout.LayoutParams(-1, dp(ctx, 44)); musLp.setMargins(0, dp(ctx, 8), 0, 0);
        accountSheet.addView(btnMus, musLp);

        btnSheetPrimary = makeSheetBtn(ctx, Lang.t("auto_12772fc"), Color.WHITE);
        LinearLayout.LayoutParams priLp = new LinearLayout.LayoutParams(-1, dp(ctx, 44)); priLp.setMargins(0, dp(ctx, 8), 0, 0);
        accountSheet.addView(btnSheetPrimary, priLp);
        btnSheetSecondary = makeSheetBtn(ctx, Lang.t("auto_0f395b82"), 0xFFFF5252);
        LinearLayout.LayoutParams secLp = new LinearLayout.LayoutParams(-1, dp(ctx, 44)); secLp.setMargins(0, dp(ctx, 8), 0, 0);
        btnSheetSecondary.setVisibility(8); accountSheet.addView(btnSheetSecondary, secLp);
        Button btnCancel = makeSheetBtn(ctx, Lang.t("auto_92eb39a1"), 0xFFAAAAAA);
        LinearLayout.LayoutParams canLp = new LinearLayout.LayoutParams(-1, dp(ctx, 40)); canLp.setMargins(0, dp(ctx, 8), 0, 0);
        btnCancel.setOnClickListener(new OnClickListener() { public void onClick(View v) { accountSheet.setVisibility(8); if (listView != null) { listView.setFocusable(true); listView.requestFocus(); } } });
        accountSheet.addView(btnCancel, canLp);
        accountSheet.setVisibility(View.GONE);
        addView(accountSheet, new LayoutParams(-1, -2, Gravity.BOTTOM));

        loginContainer = new LinearLayout(ctx); loginContainer.setOrientation(LinearLayout.VERTICAL);
        LiquidGlass.applyBackdrop(loginContainer); loginContainer.setVisibility(8);
        Button btnDone = makePill(ctx, "Listo • Volver a YouTube", true, false);
        btnDone.setOnClickListener(new OnClickListener() { public void onClick(View v) { loginContainer.setVisibility(8); loadSection(""); } });
        LinearLayout.LayoutParams dlLp = new LinearLayout.LayoutParams(-1, dp(ctx, 38)); dlLp.setMargins(dp(ctx, 14), dp(ctx, 10), dp(ctx, 14), dp(ctx, 10));
        loginContainer.addView(btnDone, dlLp);
        loginWeb = new WebView(ctx); loginWeb.getSettings().setJavaScriptEnabled(true); loginWeb.getSettings().setDomStorageEnabled(true);
        loginWeb.setWebViewClient(new WebViewClient());
        loginContainer.addView(loginWeb, new LayoutParams(-1, -1)); addView(loginContainer, new LayoutParams(-1, -1));
    }

    @Override
    public void setVisibility(int visibility) {
        super.setVisibility(visibility);
        if (visibility == View.VISIBLE) {
            LiquidGlass.applyBackdrop(this);
            post(new Runnable() {
                @Override
                public void run() {
                    if (listView != null && listView.getCount() > 0) {
                        listView.requestFocus();
                        if (listView.getSelectedItemPosition() < 0) listView.setSelection(0);
                    } else if (searchInput != null) {
                        searchInput.requestFocus();
                    }
                }
            });
        }
    }


    private void searchYoutube(String q) {
        isPlayingTarget = false;
        isAppending = false;
        fetchBrowseDirect("", q);
    }

    private void fetchBrowseDirect(final String browseId, final String query) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    String d = String.valueOf((char) 46);
                    String ep = (query != null && !query.isEmpty()) ? "search" : "browse";
                    java.net.URL url = new java.net.URL("https://www" + d + "youtube" + d + "com/youtubei/v1/" + ep + "?prettyPrint=false");
                    java.net.HttpURLConnection conn = (java.net.HttpURLConnection) url.openConnection();
                    conn.setRequestMethod("POST");
                    conn.setConnectTimeout(6000);
                    conn.setReadTimeout(7000);
                    conn.setDoOutput(true);
                    conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                    conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36");
                    conn.setRequestProperty("X-YouTube-Client-Name", "2");
                    conn.setRequestProperty("X-YouTube-Client-Version", "2.20240501.01.00");
                    String ck = android.webkit.CookieManager.getInstance().getCookie("https://www" + d + "youtube" + d + "com");
                    if (ck != null && !ck.isEmpty()) {
                        conn.setRequestProperty("Cookie", ck);
                        for (String part : ck.split(";")) {
                            String pr = part.trim();
                            if (pr.startsWith("SAPISID=") || pr.startsWith("__Secure-3PAPISID=")) {
                                String sid = pr.substring(pr.indexOf('=') + 1);
                                long ts = System.currentTimeMillis() / 1000L;
                                String origin = "https://www" + d + "youtube" + d + "com";
                                java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-1");
                                byte[] dig = md.digest((ts + " " + sid + " " + origin).getBytes("UTF-8"));
                                StringBuilder hex = new StringBuilder();
                                for (byte b : dig) hex.append(String.format("%02x", b));
                                conn.setRequestProperty("Authorization", "SAPISIDHASH " + ts + "_" + hex.toString());
                                conn.setRequestProperty("Origin", origin);
                                break;
                            }
                        }
                    }
                    org.json.JSONObject clObj = new org.json.JSONObject();
                    clObj.put("clientName", "MWEB");
                    clObj.put("clientVersion", "2.20240501.01.00");
                    clObj.put("hl", "es");
                    clObj.put("gl", "CO");
                    org.json.JSONObject ctxObj = new org.json.JSONObject();
                    ctxObj.put("client", clObj);
                    org.json.JSONObject body = new org.json.JSONObject();
                    body.put("context", ctxObj);
                    if (query != null && !query.isEmpty()) body.put("query", query);
                    else body.put("browseId", (browseId == null || browseId.isEmpty()) ? "FEwhat_to_watch" : browseId);
                    java.io.OutputStream os = conn.getOutputStream();
                    os.write(body.toString().getBytes("UTF-8"));
                    os.close();
                    java.io.InputStream is = (conn.getResponseCode() < 400) ? conn.getInputStream() : conn.getErrorStream();
                    java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(is, "UTF-8"));
                    StringBuilder sb = new StringBuilder();
                    String ln;
                    while ((ln = br.readLine()) != null) sb.append(ln);
                    br.close();
                    conn.disconnect();
                    String raw = sb.toString();
                    java.util.regex.Matcher avM = java.util.regex.Pattern.compile("https://yt3\\.ggpht\\.com/[a-zA-Z0-9_\\-=/]+").matcher(raw);
                    if (avM.find()) loadAvatarIcon(avM.group(0));
                    org.json.JSONObject root = new org.json.JSONObject(raw);
                    final org.json.JSONArray out = new org.json.JSONArray();
                    extractVideosJson(root, out, new java.util.HashSet<String>());
                    if (out.length() > 0) {
                        main.post(new Runnable() {
                            public void run() {
                                try {
                                    if (!isAppending) items.clear();
                                    String dot = String.valueOf((char) 46);
                                    for (int i = 0; i < out.length(); i++) {
                                        org.json.JSONObject o = out.getJSONObject(i);
                                        String vid = o.optString("id");
                                        if (!vid.isEmpty()) items.add(new YtItem(vid, o.optString("title"), o.optString("channel", "YouTube"), "https://i" + dot + "ytimg" + dot + "com/vi/" + vid + "/hqdefault" + dot + "jpg"));
                                    }
                                    if (adapter != null) adapter.notifyDataSetChanged();
                                } catch (Throwable ignored) {}
                            }
                        });
                    }
                } catch (Throwable ignored) {}
            }
        }).start();
    }

    public void openHome() {
        new Thread(new Runnable() { public void run() { try { RealYtExtractor.init(); } catch (Throwable e) {} } }).start();
        if (items.isEmpty()) loadSection("");
    }
    private String ytBase() { String d = String.valueOf((char)46); return "https://m" + d + "youtube" + d + "com"; }
    private void loadSection(String p) {
        isPlayingTarget = false;
        isAppending = false;
        if (p == null || p.isEmpty()) fetchBrowseDirect("FEwhat_to_watch", "");
        else if (p.contains("history")) fetchBrowseDirect("FEhistory", "");
        else if (p.contains("playlist")) fetchBrowseDirect("FEplaylist_aggregation", "");
        else if (p.contains("search_query=")) fetchBrowseDirect("", p.substring(p.indexOf("search_query=") + 13).replace("+", " "));
        else fetchBrowseDirect("FEwhat_to_watch", "");
    }
    private void searchYoutube(String q) { isPlayingTarget = false; isAppending = false; fetchBrowseDirect("", q); }
    private void extractVideosJson(Object node, org.json.JSONArray out, java.util.HashSet<String> seen) {
        if (node == null || out.length() >= 40) return;
        if (node instanceof org.json.JSONObject) {
            org.json.JSONObject obj = (org.json.JSONObject) node;
            String vid = obj.optString("videoId", "");
            if (vid.length() == 11 && !seen.contains(vid)) {
                String title = "";
                org.json.JSONObject tObj = obj.optJSONObject("title");
                if (tObj == null) tObj = obj.optJSONObject("headline");
                if (tObj != null) {
                    title = tObj.optString("simpleText", "");
                    if (title.isEmpty()) {
                        org.json.JSONArray runs = tObj.optJSONArray("runs");
                        if (runs != null && runs.length() > 0) title = runs.getJSONObject(0).optString("text", "");
                    }
                }
                String ch = "YouTube";
                org.json.JSONObject cObj = obj.optJSONObject("longBylineText");
                if (cObj == null) cObj = obj.optJSONObject("shortBylineText");
                if (cObj == null) cObj = obj.optJSONObject("ownerText");
                if (cObj != null) {
                    org.json.JSONArray runs = cObj.optJSONArray("runs");
                    if (runs != null && runs.length() > 0) ch = runs.getJSONObject(0).optString("text", "YouTube");
                }
                if (!title.isEmpty()) {
                    seen.add(vid);
                    try {
                        org.json.JSONObject item = new org.json.JSONObject();
                        item.put("id", vid);
                        item.put("title", title);
                        item.put("channel", ch);
                        out.put(item);
                    } catch (Throwable ignored) {}
                }
            }
            java.util.Iterator<String> keys = obj.keys();
            while (keys.hasNext()) extractVideosJson(obj.opt(keys.next()), out, seen);
        } else if (node instanceof org.json.JSONArray) {
            org.json.JSONArray arr = (org.json.JSONArray) node;
            for (int i = 0; i < arr.length(); i++) extractVideosJson(arr.opt(i), out, seen);
        }
    }
    private android.graphics.Bitmap fetchBmp(String u) {
        try {
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(u).openConnection();
            c.setConnectTimeout(4000); c.setReadTimeout(4000);
            java.io.InputStream i = c.getInputStream();
            android.graphics.Bitmap b = android.graphics.BitmapFactory.decodeStream(i);
            i.close(); return b;
        } catch (Throwable e) { return null; }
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
                for (int i = 0; i < labels.size(); i++) { if (!labels.get(i).contains("(HQ)") && !labels.get(i).contains("HLS")) { idxDirectTv = i; break; } }
                if (isTvBox && idxDirectTv != -1) defIdx = idxDirectTv;
                else if (isTvBox && idxMaxBelow != -1) defIdx = idxMaxBelow;
                else if (idx1080 != -1) defIdx = idx1080;
                else if (idx1080_60 != -1) defIdx = idx1080_60;
                else if (idxMaxBelow != -1) defIdx = idxMaxBelow;
                if (callback != null) callback.onStream(combinedUrls.get(defIdx), title, labels, combinedUrls);
            }
            public void onError(final String err) {
                        engineWeb.loadUrl(ytBase() + "/embed/" + id + "?autoplay=1&playsinline=1");
                        main.postDelayed(new Runnable() {
                            public void run() {
                                engineWeb.evaluateJavascript("(function(){var b=document.querySelector('.ytp-large-play-button');if(b)b.click();var v=document.querySelector('video');if(v){v.muted=true;v.pause();}if(v){v.muted=true;v.play().catch(function(){});return v.currentSrc||v.src||'';}return '';})();", new android.webkit.ValueCallback<String>() {
                                    public void onReceiveValue(String val) {
                                        String u = val == null ? "" : val.replace("\"", "").trim();
                                        if (u.startsWith("http") && callback != null) {
                                            callback.onStream(u, t, Arrays.asList("Auto (TV)"), Arrays.asList(u));
                                        } else {
                                            main.postDelayed(new Runnable() {
                                                public void run() {
                                                    engineWeb.evaluateJavascript("(function(){var v=document.querySelector('video');if(v){v.muted=true;v.pause();}return v?(v.currentSrc||v.src):'';})();", new android.webkit.ValueCallback<String>() {
                                                        public void onReceiveValue(String v2) {
                                                            String u2 = v2 == null ? "" : v2.replace("\"", "").trim();
                                                            if (u2.startsWith("http") && callback != null) {
                                                                callback.onStream(u2, t, Arrays.asList("Auto (TV)"), Arrays.asList(u2));
                                                            } else {
                                                                setVisibility(View.VISIBLE);
                                                                Toast.makeText(getContext(), err != null && !err.isEmpty() ? err : Lang.t("auto_4538a9cb"), Toast.LENGTH_SHORT).show();
                                                            }
                                                        }
                                                    });
                                                }
                                            }, 4200);
                                        }
                                    }
                                });
                            }
                        }, 4200);
                    }
                });
            }

    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        if (event.getAction() == android.view.KeyEvent.ACTION_UP && event.getKeyCode() == android.view.KeyEvent.KEYCODE_BACK) {
            if (loginContainer != null && loginContainer.getVisibility() == View.VISIBLE) {
                loginContainer.setVisibility(View.GONE);
                if (listView != null) { listView.setFocusable(true); listView.requestFocus(); }
                return true;
            }
            if (accountSheet != null && accountSheet.getVisibility() == View.VISIBLE) {
                accountSheet.setVisibility(View.GONE);
                if (listView != null) { listView.setFocusable(true); listView.requestFocus(); }
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private Button btnAcc; private String loadedAvatarUrl = ""; private android.graphics.Bitmap avatarBmp = null; private void loadAvatarIcon(final String url) {
        if (url == null || url.isEmpty() || url.equals(loadedAvatarUrl) || !url.startsWith("http")) return;
        loadedAvatarUrl = url;
        new Thread(new Runnable() {
            public void run() {
                try {
                    java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
                    c.setConnectTimeout(4000); c.setReadTimeout(4000);
                    android.graphics.Bitmap raw = android.graphics.BitmapFactory.decodeStream(c.getInputStream());
                    c.disconnect();
                    if (raw != null) {
                        int sz = dp(getContext(), 34);
                        final android.graphics.Bitmap circ = android.graphics.Bitmap.createBitmap(sz, sz, android.graphics.Bitmap.Config.ARGB_8888);
                        android.graphics.Canvas cv = new android.graphics.Canvas(circ);
                        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                        cv.drawCircle(sz / 2f, sz / 2f, sz / 2f, p);
                        p.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN));
                        cv.drawBitmap(raw, null, new android.graphics.Rect(0, 0, sz, sz), p);
                        main.post(new Runnable() {
                            public void run() {
                                if (btnAcc != null) {
                                    btnAcc.setText("");
                                    btnAcc.setPadding(0, 0, 0, 0);
                                    avatarBmp = circ;
                                    btnAcc.setOnFocusChangeListener(null);
                                    btnAcc.setBackground(new android.graphics.drawable.BitmapDrawable(getResources(), circ));
                                    android.view.ViewGroup.LayoutParams lp = btnAcc.getLayoutParams();
                                    if (lp != null) { lp.width = sz; lp.height = sz; btnAcc.setLayoutParams(lp); }
                                }
                            }
                        });
                    }
                } catch (Throwable ignored) {}
            }
        }).start();
    }

    private void openAccountSheet() {
        String ck = android.webkit.CookieManager.getInstance().getCookie(ytBase());
        boolean ok = ck != null && (ck.contains("SID=") || ck.contains("LOGIN_INFO="));
        if (ok) {
            sheetTitle.setText(Lang.t("auto_5de04fbe")); btnSheetPrimary.setText("Actualizar recomendaciones");
            btnSheetPrimary.setOnClickListener(new OnClickListener() { public void onClick(View v) { accountSheet.setVisibility(8); if (listView != null) { listView.setFocusable(true); listView.requestFocus(); } loadSection(""); } });
            btnSheetSecondary.setVisibility(0);
            btnSheetSecondary.setOnClickListener(new OnClickListener() { public void onClick(View v) { accountSheet.setVisibility(8); if (listView != null) { listView.setFocusable(true); listView.requestFocus(); } android.webkit.CookieManager.getInstance().removeAllCookies(null); openLogin(); } });
        } else {
            sheetTitle.setText(Lang.t("auto_b4e4adaf")); btnSheetPrimary.setText(Lang.t("auto_12772fcc"));
            btnSheetPrimary.setOnClickListener(new OnClickListener() { public void onClick(View v) { accountSheet.setVisibility(8); if (listView != null) { listView.setFocusable(true); listView.requestFocus(); } openLogin(); } });
            btnSheetSecondary.setVisibility(8);
        }
        accountSheet.setVisibility(0);
        if (listView != null) listView.setFocusable(false);
        btnSheetPrimary.setBackground(LiquidGlass.panelBgTinted(22, getContext(), 0x4D1322)); if (NativeEngine.isTvProfile()) LiquidGlass.enableTvFocus(btnSheetPrimary, getContext());
        btnSheetSecondary.setBackground(LiquidGlass.panelBgTinted(22, getContext(), 0x4D1322)); if (NativeEngine.isTvProfile()) LiquidGlass.enableTvFocus(btnSheetSecondary, getContext());
        if (btnSheetSecondary.getVisibility() == View.VISIBLE) {
            btnSheetPrimary.setNextFocusDownId(btnSheetSecondary.getId());
            btnSheetSecondary.setNextFocusUpId(btnSheetPrimary.getId());
        }
        btnSheetPrimary.post(new Runnable() {
            @Override
            public void run() {
                if (NativeEngine.isTvProfile()) btnSheetPrimary.requestFocus();
            }
        });
    }
    private void openLogin() {
        loginContainer.setVisibility(0); String d = String.valueOf((char)46);
        loginWeb.loadUrl("https://accounts" + d + "google" + d + "com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fm" + d + "youtube" + d + "com");
    }
    private void scrapeFeedJs() {
        String js = "(function(){"
            + "try{var av=document.querySelector('img[src*=\"ggpht.com\"],img[src*=\"googleusercontent.com\"]');"
            + "if(av&&av.src&&window.AndroidBridge&&AndroidBridge.onAccountAvatar)AndroidBridge.onAccountAvatar(av.src);}catch(e){}"
            + "var r=[],s={};"
            + "function walk(o){if(!o||typeof o!=='object'||r.length>=40)return;"
            + "if(o.videoId&&typeof o.videoId==='string'&&o.videoId.length===11&&!s[o.videoId]){"
            + "var tt='';if(o.title){if(o.title.runs&&o.title.runs[0])tt=o.title.runs[0].text;else if(o.title.simpleText)tt=o.title.simpleText;else if(typeof o.title==='string')tt=o.title;}"
            + "else if(o.headline){if(o.headline.runs&&o.headline.runs[0])tt=o.headline.runs[0].text;else if(o.headline.simpleText)tt=o.headline.simpleText;}"
            + "var ch='YouTube';if(o.longBylineText&&o.longBylineText.runs&&o.longBylineText.runs[0])ch=o.longBylineText.runs[0].text;"
            + "else if(o.shortBylineText&&o.shortBylineText.runs&&o.shortBylineText.runs[0])ch=o.shortBylineText.runs[0].text;"
            + "else if(o.ownerText&&o.ownerText.runs&&o.ownerText.runs[0])ch=o.ownerText.runs[0].text;"
            + "if(tt&&tt.length>1){s[o.videoId]=1;r.push({id:o.videoId,title:tt,channel:ch});}"
            + "}"
            + "if(Array.isArray(o)){for(var i=0;i<o.length;i++)walk(o[i]);}"
            + "else{for(var k in o){if(o.hasOwnProperty(k))walk(o[k]);}}"
            + "}"
            + "try{if(window.ytInitialData)walk(window.ytInitialData);}catch(e){}"
            + "if(r.length===0){"
            + "var a=document.querySelectorAll('a[href*=\"/watch?v=\"],a[href*=\"/shorts/\"]');"
            + "for(var i=0;i<a.length;i++){"
            + "var h=a[i].getAttribute('href')||'',idx=h.indexOf('v='),vid=idx!==-1?h.substr(idx+2,11):(h.indexOf('/shorts/')!==-1?h.substr(h.indexOf('/shorts/')+8,11):'');if(vid.length===11&&!s[vid]){var m=[0,vid];"
            + "var c=a[i].closest('ytm-media-item,ytm-video-with-context-renderer,ytm-compact-video-renderer,ytm-rich-item-renderer,ytm-playlist-video-renderer,yt-lockup-view-model')||a[i].parentElement;"
            + "var t=c?c.querySelector('h3,h4,.media-item-headline,.yt-core-attributed-string'):null;"
            + "var tt=t?t.innerText.trim():(a[i].getAttribute('aria-label')||a[i].innerText||'').trim();"
            + "if(tt&&tt.length>2){s[m[1]]=1;r.push({id:m[1],title:tt,channel:'YouTube'});}"
            + "}}}"
            + "if(r.length>0&&window.AndroidBridge)AndroidBridge.onParsedItems(JSON.stringify(r));"
            + "})();";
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
        b.setTextColor(a ? 0xFFFFFFFF : Color.WHITE);
        b.setBackground(ytBox(c, 18, a ? Color.WHITE : 0x22FFFFFF, 0));
        b.setPadding(dp(c, 14), 0, dp(c, 14), 0); b.setMinWidth(0); b.setMinimumWidth(0); b.setMinHeight(0); b.setMinimumHeight(0);
        return b;
    }
    private Button makeSheetBtn(Context c, String t, int col) {
        Button b = new Button(c); b.setText(t); b.setAllCaps(false); b.setTextSize(14f);
        b.setTextColor(col); b.setBackground(ytBox(c, 14, 0x22FFFFFF, 0)); return b;
    }
    private int dp(Context c, int v) { return (int)(v * c.getResources().getDisplayMetrics().density); }
}
