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
import android.widget.*;
import java.io.InputStream;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

public class YouTubeBrowser extends FrameLayout {
    private ListView listView;
    public interface OnStreamCaptured {
        void onStream(String streamUrl, String title, List<String> labels, List<String> urls);
        void onClose();
    }
    private static class YtItem { String id, title, channel, thumb; }

    private final List<YtItem> items = new ArrayList<>();
    private final BaseAdapter adapter;
    private final Button tabHome, btnAcc;
    private final LinearLayout accountSheet;
    private final TextView sheetTitle, sheetCode;
    private final android.webkit.WebView loginWeb;
    private final LinearLayout loginContainer;
    private final Button btnSheetPrimary, btnSheetCancel;
    private final EditText searchInput;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final OnStreamCaptured callback;
    private final LruCache<String, Bitmap> thumbCache = new LruCache<>(80);
    private final ExecutorService imgPool = Executors.newFixedThreadPool(6);
    private Runnable searchTask;
    private volatile boolean isLoadingMore = false;
    private String currentQuery = "";
    private String nextContinuation = "";

    public YouTubeBrowser(final Context ctx, final OnStreamCaptured cb) {
        super(ctx); this.callback = cb; LiquidGlass.applyBackdrop(this);
        LinearLayout mainCol = new LinearLayout(ctx); mainCol.setOrientation(LinearLayout.VERTICAL);
        LiquidGlass.applyBackdrop(mainCol);

        LinearLayout topBar = new LinearLayout(ctx); topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 8));

        tabHome = makePill(ctx, Lang.t("auto_bf89f675"), true, false);
        tabHome.setOnClickListener(new OnClickListener() { public void onClick(View v) { searchInput.setText(""); loadSection(""); } });
        topBar.addView(tabHome, new LinearLayout.LayoutParams(-2, dp(ctx, 34)));

        searchInput = new EditText(ctx); searchInput.setHint(Lang.t("auto_da6f75b1"));
        searchInput.setHintTextColor(0xFF8E8E8E); searchInput.setTextColor(Color.WHITE);
        searchInput.setTextSize(13.5f); searchInput.setSingleLine(true);
        searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchInput.setPadding(dp(ctx, 14), 0, dp(ctx, 14), 0);
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(0, dp(ctx, 36), 1f);
        srLp.setMargins(dp(ctx, 8), 0, dp(ctx, 8), 0);
        topBar.addView(searchInput, srLp);

        btnAcc = makePill(ctx, "Cuenta", false, false);
        btnAcc.setOnClickListener(new OnClickListener() { public void onClick(View v) { openAccountSheet(); } });
        topBar.addView(btnAcc, new LinearLayout.LayoutParams(-2, dp(ctx, 34)));
        mainCol.addView(topBar, new LinearLayout.LayoutParams(-1, -2));

        tabHome.setBackground(LiquidGlass.panelBgTinted(22, getContext(), 0x4D1322));
        if (NativeEngine.isTvProfile()) LiquidGlass.enableTvFocus(tabHome, ctx);
        searchInput.setBackground(LiquidGlass.panelBgTinted(22, getContext(), 0x4D1322));
        if (NativeEngine.isTvProfile()) LiquidGlass.enableTvFocus(searchInput, ctx);
        btnAcc.setBackground(LiquidGlass.panelBgTinted(22, getContext(), 0x4D1322));
        if (NativeEngine.isTvProfile()) LiquidGlass.enableTvFocus(btnAcc, ctx);

        tabHome.setNextFocusRightId(searchInput.getId());
        searchInput.setNextFocusLeftId(tabHome.getId());
        searchInput.setNextFocusRightId(btnAcc.getId());
        btnAcc.setNextFocusLeftId(searchInput.getId());

        searchInput.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            public void onTextChanged(CharSequence s, int st, int b, int c) {
                if (searchTask != null) main.removeCallbacks(searchTask);
                final String q = s.toString().trim();
                searchTask = new Runnable() { public void run() { if (q.isEmpty()) loadSection(""); else searchYouTube(q); } };
                main.postDelayed(searchTask, 420);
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
        GradientDrawable sel = new GradientDrawable();
        sel.setColor(0x223B82F6); sel.setCornerRadius(dp(ctx, 12));
        if (NativeEngine.isTvProfile()) sel.setStroke(dp(ctx, 3), 0xFFFFFFFF);
        listView.setSelector(sel); listView.setDrawSelectorOnTop(true);
        listView.setPadding(0, dp(ctx, 4), 0, dp(ctx, 20)); listView.setClipToPadding(false);
        listView.setFocusable(true); listView.setItemsCanFocus(false);
        if (listView.getId() == View.NO_ID) listView.setId(View.generateViewId());
        listView.setNextFocusUpId(searchInput.getId());
        tabHome.setNextFocusDownId(listView.getId()); searchInput.setNextFocusDownId(listView.getId()); btnAcc.setNextFocusDownId(listView.getId());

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
                final ImageView th = new ImageView(ctx); th.setScaleType(ImageView.ScaleType.CENTER_CROP);
                th.setBackgroundColor(0x22FFFFFF); th.setTag(it.thumb);
                card.addView(th, isLand ? new LinearLayout.LayoutParams(dp(ctx, 224), dp(ctx, 126)) : new LinearLayout.LayoutParams(-1, dp(ctx, 198)));
                LinearLayout info = new LinearLayout(ctx); info.setOrientation(LinearLayout.VERTICAL);
                info.setBackground(LiquidGlass.panelBgTinted(0, ctx, 0x4D1322));
                info.setPadding(dp(ctx, 14), dp(ctx, 10), dp(ctx, 14), dp(ctx, 10));
                TextView tvT = new TextView(ctx); tvT.setText(it.title); LiquidGlass.styleGlassText(tvT, true);
                tvT.setTextSize(14.5f); tvT.setTypeface(null, Typeface.BOLD); tvT.setMaxLines(2); info.addView(tvT);
                TextView tvC = new TextView(ctx); tvC.setText(it.channel); LiquidGlass.styleGlassText(tvC, false);
                tvC.setTextColor(0xBFE6ECF5); tvC.setTextSize(12f); tvC.setMaxLines(1); info.addView(tvC);
                card.addView(info, new LinearLayout.LayoutParams(-1, -2));
                Bitmap cached = thumbCache.get(it.thumb);
                if (cached != null) th.setImageBitmap(cached);
                else imgPool.execute(new Runnable() { public void run() {
                    final Bitmap b = fetchThumb(it.thumb);
                    if (b != null) { thumbCache.put(it.thumb, b); main.post(new Runnable() { public void run() { if (it.thumb.equals(th.getTag())) th.setImageBitmap(b); } }); }
                }});
                return card;
            }
        };
        listView.setAdapter(adapter);
        listView.setOnScrollListener(new AbsListView.OnScrollListener() {
            public void onScrollStateChanged(AbsListView v, int state) {}
            public void onScroll(AbsListView v, int first, int visible, int total) {
                if (!isLoadingMore && total > 2 && (first + visible >= total - 2) && !nextContinuation.isEmpty()) fetchInnerTubePage(currentQuery, nextContinuation, true);
            }
        });
        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> a, View v, int p, long id) { YtItem it = items.get(p); playVideoById(it.id, it.title); }
        });
        mainCol.addView(listView, new LinearLayout.LayoutParams(-1, -1));
        addView(mainCol, new LinearLayout.LayoutParams(-1, -1));

        accountSheet = new LinearLayout(ctx); accountSheet.setOrientation(LinearLayout.VERTICAL);
        accountSheet.setBackground(LiquidGlass.panelBgTinted(22, ctx, 0xCC101828));
        accountSheet.setPadding(dp(ctx, 22), dp(ctx, 22), dp(ctx, 22), dp(ctx, 24));
        accountSheet.setVisibility(View.GONE);
        sheetTitle = new TextView(ctx); sheetTitle.setTextColor(Color.WHITE);
        sheetTitle.setTextSize(15f); sheetTitle.setTypeface(null, Typeface.BOLD);
        accountSheet.addView(sheetTitle);


        sheetCode = new TextView(ctx); sheetCode.setTextColor(0xFF60A5FA);
        sheetCode.setTextSize(26f); sheetCode.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        sheetCode.setGravity(Gravity.CENTER); sheetCode.setPadding(0, dp(ctx, 10), 0, dp(ctx, 12));
        accountSheet.addView(sheetCode);
        btnSheetPrimary = makePill(ctx, "Vincular", false, false);
        btnSheetPrimary.setBackground(LiquidGlass.panelBgTinted(18, ctx, 0x4D1322));
        if (NativeEngine.isTvProfile()) LiquidGlass.enableTvFocus(btnSheetPrimary, ctx);
        accountSheet.addView(btnSheetPrimary, new LinearLayout.LayoutParams(-1, dp(ctx, 44)));

        btnSheetCancel = makePill(ctx, "Cerrar", false, false);
        btnSheetCancel.setBackground(LiquidGlass.panelBgTinted(18, ctx, 0x4D1322));
        if (NativeEngine.isTvProfile()) LiquidGlass.enableTvFocus(btnSheetCancel, ctx);
        btnSheetCancel.setOnClickListener(new OnClickListener() { public void onClick(View v) { accountSheet.setVisibility(View.GONE); } });
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(-1, dp(ctx, 42)); cLp.setMargins(0, dp(ctx, 10), 0, 0);
        accountSheet.addView(btnSheetCancel, cLp);
        addView(accountSheet, new LinearLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        loginContainer = new LinearLayout(ctx); loginContainer.setOrientation(LinearLayout.VERTICAL);
        LiquidGlass.applyBackdrop(loginContainer); loginContainer.setVisibility(View.GONE);
        Button btnDone = makePill(ctx, "Cerrar inicio de sesión", true, false);
        btnDone.setBackground(LiquidGlass.panelBgTinted(18, ctx, 0x4D1322));
        btnDone.setOnClickListener(new OnClickListener() { public void onClick(View v) {
            loginContainer.setVisibility(View.GONE);
            if (RealYtExtractor.isSignedIn(getContext())) loadSection("");
        }});
        LinearLayout.LayoutParams dlLp = new LinearLayout.LayoutParams(-1, dp(ctx, 38)); dlLp.setMargins(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 8));
        loginContainer.addView(btnDone, dlLp);
        loginWeb = new android.webkit.WebView(ctx);
        loginWeb.getSettings().setJavaScriptEnabled(true);
        loginWeb.getSettings().setDomStorageEnabled(true);
        android.webkit.CookieManager.getInstance().setAcceptCookie(true);
        android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(loginWeb, true);
        loginWeb.setWebViewClient(new android.webkit.WebViewClient() {
            @Override public void onPageFinished(android.webkit.WebView view, String url) {
                android.webkit.CookieManager.getInstance().flush();
                if (RealYtExtractor.isSignedIn(getContext()) && loginContainer.getVisibility() == View.VISIBLE) {
                    loginContainer.setVisibility(View.GONE);
                    Toast.makeText(getContext(), "Sesión iniciada correctamente", Toast.LENGTH_SHORT).show();
                    loadSection("");
                }
            }
        });
        loginContainer.addView(loginWeb, new LinearLayout.LayoutParams(-1, -1));
        addView(loginContainer, new LinearLayout.LayoutParams(-1, -1));
    }

    @Override
    public void setVisibility(int visibility) {
        super.setVisibility(visibility);
        if (visibility == View.VISIBLE) {
            LiquidGlass.applyBackdrop(this);
            if (NativeEngine.isTvProfile()) post(new Runnable() { public void run() {
                if (listView != null && listView.getCount() > 0) { listView.requestFocus(); if (listView.getSelectedItemPosition() < 0) listView.setSelection(0); }
                else if (searchInput != null) searchInput.requestFocus();
            }});
        }
    }

    public void openHome() {
        if (items.isEmpty()) loadSection("");
    }

    private void openAccountSheet() {
        accountSheet.setVisibility(View.VISIBLE);
        sheetCode.setVisibility(View.GONE);
        if (RealYtExtractor.isSignedIn(getContext())) {
            sheetTitle.setText("Cuenta de Google conectada");
            btnSheetPrimary.setText("Cerrar sesión");
            btnSheetPrimary.setOnClickListener(new OnClickListener() { public void onClick(View v) {
                RealYtExtractor.signOut(getContext());
                accountSheet.setVisibility(View.GONE);
                Toast.makeText(getContext(), "Sesión cerrada", Toast.LENGTH_SHORT).show();
                loadSection("");
            }});
        } else {
            sheetTitle.setText("Inicia sesión para cargar tus suscripciones e inicio");
            btnSheetPrimary.setText("Iniciar sesión con Google");
            btnSheetPrimary.setOnClickListener(new OnClickListener() { public void onClick(View v) {
                accountSheet.setVisibility(View.GONE);
                loginContainer.setVisibility(View.VISIBLE);
                String s = String.valueOf((char)47), d = String.valueOf((char)46);
                String loginUrl = "https:" + s + s + "accounts" + d + "google" + d + "com" + s + "ServiceLogin?service=youtube&continue=https%3A%2F%2Fwww" + d + "youtube" + d + "com";
                loginWeb.loadUrl(loginUrl);
            }});
        }
        if (NativeEngine.isTvProfile()) btnSheetPrimary.requestFocus();
    }

    private void loadSection(String p) { currentQuery = ""; nextContinuation = ""; fetchInnerTubePage("", "", false); }
    private void searchYouTube(String q) { currentQuery = q; nextContinuation = ""; fetchInnerTubePage(q, "", false); }

    private void fetchInnerTubePage(final String query, final String cont, final boolean append) {
        if (isLoadingMore) return;
        isLoadingMore = true;
        RealYtExtractor.FeedCallback cb = new RealYtExtractor.FeedCallback() {
            public void onFeed(List<RealYtExtractor.FeedItem> list, String next) {
                isLoadingMore = false;
                if (!append) items.clear();
                Set<String> existing = new HashSet<>();
                for (YtItem ex : items) existing.add(ex.id);
                for (RealYtExtractor.FeedItem fi : list) {
                    if (!existing.contains(fi.id)) {
                        YtItem y = new YtItem(); y.id = fi.id; y.title = fi.title; y.channel = fi.channel; y.thumb = fi.thumb;
                        items.add(y); existing.add(fi.id);
                    }
                }
                nextContinuation = next != null ? next : "";
                adapter.notifyDataSetChanged();
                if (NativeEngine.isTvProfile() && !append && listView != null && !items.isEmpty() && !searchInput.hasFocus()) listView.requestFocus();
            }
            public void onError(String err) {
                isLoadingMore = false;
                if (!append) Toast.makeText(getContext(), "Error: " + err, Toast.LENGTH_SHORT).show();
            }
        };
        if (query == null || query.isEmpty()) RealYtExtractor.loadFeed(cont, cb);
        else RealYtExtractor.searchFeed(query, cont, cb);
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
                    else { int pPos = lb.indexOf('p'); if (pPos > 0) { try { int r = Integer.parseInt(lb.substring(0, pPos).trim()); if (r < 1080 && r > maxBelow) { maxBelow = r; idxMaxBelow = i; } } catch (Throwable ignored) {} } }
                }
                boolean isTvBox = NativeEngine.isTvProfile();
                int idxDirectTv = -1;
                for (int i = 0; i < labels.size(); i++) { if (!labels.get(i).contains("(HQ)") && !labels.get(i).contains("(HLS)")) { idxDirectTv = i; break; } }
                if (isTvBox && idxDirectTv != -1) defIdx = idxDirectTv;
                else if (isTvBox && idxMaxBelow != -1) defIdx = idxMaxBelow;
                else if (idx1080 != -1) defIdx = idx1080;
                else if (idx1080_60 != -1) defIdx = idx1080_60;
                else if (idxMaxBelow != -1) defIdx = idxMaxBelow;
                if (callback != null) callback.onStream(combinedUrls.get(defIdx), title, labels, combinedUrls);
            }
            public void onError(final String err) {
                setVisibility(View.VISIBLE);
                Toast.makeText(getContext(), err != null && !err.isEmpty() ? err : Lang.t("auto_4538a9cb"), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private Bitmap fetchThumb(String u) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
            c.setConnectTimeout(3500); c.setReadTimeout(3500);
            InputStream i = c.getInputStream();
            BitmapFactory.Options opt = new BitmapFactory.Options(); opt.inPreferredConfig = Bitmap.Config.RGB_565;
            Bitmap b = BitmapFactory.decodeStream(i, null, opt); i.close(); return b;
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
        b.setTextColor(a ? 0xFFFFFFFF : Color.WHITE); b.setBackground(ytBox(c, 18, a ? Color.WHITE : 0x22FFFFFF, 0));
        b.setPadding(dp(c, 14), 0, dp(c, 14), 0); b.setMinWidth(0); b.setMinimumWidth(0); b.setMinimumHeight(0);
        return b;
    }

    private int dp(Context c, int v) { return (int)(v * c.getResources().getDisplayMetrics().density); }
}
