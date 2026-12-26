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
        super(ctx);
        SmartTubeExtractor.bindContext(ctx); this.callback = cb; LiquidGlass.applyBackdrop(this);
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

        Button btnAcc = makePill(ctx, Lang.t("auto_d1ef184f"), false, false);
        btnAcc.setOnClickListener(new OnClickListener() { public void onClick(View v) { openAccountSheet(); } });
        topBar.addView(btnAcc, new LinearLayout.LayoutParams(-2, dp(ctx, 34)));
                mainCol.addView(topBar, new LinearLayout.LayoutParams(-1, -2));
        tabHome.setBackground(LiquidGlass.panelBgTinted(22, getContext(), 0x4D1322)); if (NativeEngine.isTvProfile()) LiquidGlass.enableTvFocus(tabHome, ctx);
        searchInput.setBackground(LiquidGlass.panelBgTinted(22, getContext(), 0x4D1322)); if (NativeEngine.isTvProfile()) LiquidGlass.enableTvFocus(searchInput, ctx);
        btnAcc.setBackground(LiquidGlass.panelBgTinted(22, getContext(), 0x4D1322)); if (NativeEngine.isTvProfile()) LiquidGlass.enableTvFocus(btnAcc, ctx);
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
        if (NativeEngine.isTvProfile()) sel.setStroke(dp(ctx, 3), 0xFFFFFFFF);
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
        accountSheet.setBackground(ytBox(ctx, 20, 0x22FFFFFF, 0x33FFFFFF));
        accountSheet.setPadding(dp(ctx, 20), dp(ctx, 22), dp(ctx, 20), dp(ctx, 26)); accountSheet.setVisibility(8); if (listView != null) { listView.setFocusable(true); listView.requestFocus(); }
        sheetTitle = new TextView(ctx); sheetTitle.setText(Lang.t("auto_374079ed")); sheetTitle.setTextColor(Color.WHITE);
        sheetTitle.setTextSize(16f); sheetTitle.setTypeface(null, Typeface.BOLD); sheetTitle.setPadding(0, 0, 0, dp(ctx, 16));
        accountSheet.addView(sheetTitle);
        btnSheetPrimary = makeSheetBtn(ctx, Lang.t("auto_12772fcc"), Color.WHITE);
        accountSheet.addView(btnSheetPrimary, new LinearLayout.LayoutParams(-1, dp(ctx, 46)));
        btnSheetSecondary = makeSheetBtn(ctx, Lang.t("auto_0f395b82"), 0xFFFF5252);
        LinearLayout.LayoutParams secLp = new LinearLayout.LayoutParams(-1, dp(ctx, 46)); secLp.setMargins(0, dp(ctx, 10), 0, 0);
        btnSheetSecondary.setVisibility(8); accountSheet.addView(btnSheetSecondary, secLp);
        Button btnCancel = makeSheetBtn(ctx, Lang.t("auto_92eb39a1"), 0xFFAAAAAA);
        LinearLayout.LayoutParams canLp = new LinearLayout.LayoutParams(-1, dp(ctx, 42)); canLp.setMargins(0, dp(ctx, 10), 0, 0);
        btnCancel.setOnClickListener(new OnClickListener() { public void onClick(View v) { accountSheet.setVisibility(8); if (listView != null) { listView.setFocusable(true); listView.requestFocus(); } } });
        accountSheet.addView(btnCancel, canLp);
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

    public void openHome() {
        new Thread(new Runnable() { public void run() { try { SmartTubeExtractor.init(); } catch (Throwable e) {} } }).start();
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
        SmartTubeExtractor.extract(id, new SmartTubeExtractor.Callback() {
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
                engineWeb.loadUrl("about:blank");
                setVisibility(View.VISIBLE);
                Toast.makeText(getContext(), err != null && !err.isEmpty() ? err : Lang.t("auto_4538a9cb"), Toast.LENGTH_SHORT).show();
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

    private void openAccountSheet() {
        SmartTubeExtractor.bindContext(getContext());
        boolean ok = SmartTubeExtractor.isSignedIn();
        if (ok) {
            sheetTitle.setText("Cuenta YouTube conectada");
            btnSheetPrimary.setText("Historial de reproducción");
            btnSheetPrimary.setOnClickListener(new OnClickListener() {
                public void onClick(View v) {
                    accountSheet.setVisibility(8);
                    if (listView != null) { listView.setFocusable(true); listView.requestFocus(); }
                    loadBrowseSection("FEhistory");
                }
            });
            btnSheetSecondary.setVisibility(0);
            btnSheetSecondary.setText("Playlists / Cerrar sesión");
            btnSheetSecondary.setOnClickListener(new OnClickListener() {
                public void onClick(View v) {
                    accountSheet.setVisibility(8);
                    if (listView != null) { listView.setFocusable(true); listView.requestFocus(); }
                    android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(getContext());
                    b.setTitle("Cuenta YouTube").setItems(new String[]{"Ver Playlists", "Actualizar inicio", "Cerrar sesión"}, new android.content.DialogInterface.OnClickListener() {
                        public void onClick(android.content.DialogInterface d, int w) {
                            if (w == 0) loadBrowseSection("FEplaylist_aggregation");
                            else if (w == 1) loadBrowseSection("FEwhat_to_watch");
                            else { SmartTubeExtractor.signOut(); Toast.makeText(getContext(), "Sesión cerrada", Toast.LENGTH_SHORT).show(); }
                        }
                    }).show();
                }
            });
        } else {
            sheetTitle.setText("Conectar cuenta YouTube");
            btnSheetPrimary.setText("Iniciar sesión");
            btnSheetPrimary.setOnClickListener(new OnClickListener() {
                public void onClick(View v) {
                    accountSheet.setVisibility(8);
                    if (listView != null) { listView.setFocusable(true); listView.requestFocus(); }
                    openLogin();
                }
            });
            btnSheetSecondary.setVisibility(8);
        }
        accountSheet.setVisibility(0);
        if (listView != null) listView.setFocusable(false);
        btnSheetPrimary.setBackground(LiquidGlass.panelBgTinted(22, getContext(), 0x4D1322));
        if (NativeEngine.isTvProfile()) LiquidGlass.enableTvFocus(btnSheetPrimary, getContext());
        btnSheetSecondary.setBackground(LiquidGlass.panelBgTinted(22, getContext(), 0x4D1322));
        if (NativeEngine.isTvProfile()) LiquidGlass.enableTvFocus(btnSheetSecondary, getContext());
        if (btnSheetSecondary.getVisibility() == View.VISIBLE) {
            btnSheetPrimary.setNextFocusDownId(btnSheetSecondary.getId());
            btnSheetSecondary.setNextFocusUpId(btnSheetPrimary.getId());
        }
        btnSheetPrimary.post(new Runnable() { public void run() { btnSheetPrimary.requestFocus(); } });
    }

    private void loadBrowseSection(final String browseId) {
        Toast.makeText(getContext(), "Cargando...", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            public void run() {
                final String json = SmartTubeExtractor.fetchBrowseJson(browseId);
                post(new Runnable() {
                    public void run() {
                        if (json != null && json.length() > 4) { try { org.json.JSONArray arr = new org.json.JSONArray(json); items.clear(); for (int i = 0; i < arr.length(); i++) { org.json.JSONObject o = arr.getJSONObject(i); YtItem it = new YtItem(); it.id = o.optString("id"); it.title = o.optString("title"); it.channel = o.optString("channel"); it.thumb = "https://i." + "https://ytimg.com" + it.id + "/hqdefault.jpg"; items.add(it); } adapter.notifyDataSetChanged(); } catch (Throwable ignored) {} }
                        else Toast.makeText(getContext(), "Sin elementos", Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }).start();
    }

    private void openLogin() {
        SmartTubeExtractor.bindContext(getContext());
        Toast.makeText(getContext(), "Generando código...", Toast.LENGTH_SHORT).show();
        final android.app.AlertDialog[] dlgRef = new android.app.AlertDialog[1];
        SmartTubeExtractor.startDeviceLogin(new SmartTubeExtractor.DeviceCodeCallback() {
            public void onCode(final String userCode, final String verifyUrl, String devCode, int intervalSec) {
                try {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager) getContext().getSystemService(android.content.Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("YouTube Code", userCode));
                } catch (Throwable ignored) {}
                final String fullUrl = verifyUrl + (verifyUrl.contains("?") ? "&" : "?") + "user_code=" + userCode;
                if (!NativeEngine.isTvProfile()) {
                    Toast.makeText(getContext(), "Código copiado: " + userCode, Toast.LENGTH_LONG).show();
                    try {
                        android.content.Intent it = new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(fullUrl));
                        it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
                        getContext().startActivity(it);
                    } catch (Throwable ignored) {}
                } else {
                    android.widget.LinearLayout box = new android.widget.LinearLayout(getContext());
                    box.setOrientation(android.widget.LinearLayout.VERTICAL);
                    box.setGravity(android.view.Gravity.CENTER);
                    int pad = dp(getContext(), 20);
                    box.setPadding(pad, pad, pad, pad);
                    android.widget.TextView tv = new android.widget.TextView(getContext());
                    tv.setText("Escanea el QR o entra a yt.be/activate\nCódigo: " + userCode);
                    tv.setTextColor(0xFFFFFFFF);
                    tv.setTextSize(18f);
                    tv.setGravity(android.view.Gravity.CENTER);
                    box.addView(tv);
                    final android.widget.ImageView qrImg = new android.widget.ImageView(getContext());
                    int sz = dp(getContext(), 210);
                    box.addView(qrImg, new android.widget.LinearLayout.LayoutParams(sz, sz));
                    new Thread(new Runnable() {
                        public void run() {
                            try {
                                String qrApi = "https://api." + "qrserver.com" + java.net.URLEncoder.encode(fullUrl, "UTF-8");
                                final Bitmap bmp = fetchThumb(qrApi);
                                if (bmp != null) post(new Runnable() { public void run() { qrImg.setImageBitmap(bmp); } });
                            } catch (Throwable ignored) {}
                        }
                    }).start();
                    dlgRef[0] = new android.app.AlertDialog.Builder(getContext()).setTitle("Iniciar sesión en TV").setView(box).setNegativeButton("Cancelar", null).show();
                }
            }
            public void onAuthorized() {
                if (dlgRef[0] != null && dlgRef[0].isShowing()) dlgRef[0].dismiss();
                Toast.makeText(getContext(), "Sesión iniciada correctamente", Toast.LENGTH_LONG).show();
                loadBrowseSection("FEwhat_to_watch");
            }
            public void onError(String err) {
                if (dlgRef[0] != null && dlgRef[0].isShowing()) dlgRef[0].dismiss();
                Toast.makeText(getContext(), err, Toast.LENGTH_SHORT).show();
            }
        });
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
