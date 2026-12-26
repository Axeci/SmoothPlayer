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
    private final ImageView sheetQr;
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
        sheetQr = new ImageView(ctx);
        sheetQr.setBackgroundColor(Color.WHITE);
        sheetQr.setPadding(dp(ctx, 8), dp(ctx, 8), dp(ctx, 8), dp(ctx, 8));
        LinearLayout.LayoutParams qrLp = new LinearLayout.LayoutParams(dp(ctx, 168), dp(ctx, 168));
        qrLp.gravity = Gravity.CENTER_HORIZONTAL;
        qrLp.setMargins(0, dp(ctx, 12), 0, dp(ctx, 4));
        accountSheet.addView(sheetQr, qrLp);

        sheetCode = new TextView(ctx); sheetCode.setTextColor(0xFF60A5FA);
        sheetCode.setTextSize(26f); sheetCode.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        sheetCode.setGravity(Gravity.CENTER); sheetCode.setPadding(0, dp(ctx, 10), 0, dp(ctx, 12));
        accountSheet.addView(sheetCode);
        btnSheetPrimary = makePill(ctx, "Vincular", false, false);
        btnSheetPrimary.setBackground(LiquidGlass.panelBgTinted(18, ctx, 0x4D1322));
        if (NativeEngine.isTvProfile()) LiquidGlass.enableTvFocus(btnSheetPrimary, ctx);
        accountSheet.addView(btnSheetPrimary, new LinearLayout.LayoutParams(-1, dp(ctx, 44)));
        Button btnConfirm = makePill(ctx, "Ya acepté en el navegador", false, false);
        btnConfirm.setBackground(LiquidGlass.panelBgTinted(18, ctx, 0x4D1322));
        if (NativeEngine.isTvProfile()) LiquidGlass.enableTvFocus(btnConfirm, ctx);
        btnConfirm.setOnClickListener(new OnClickListener() { public void onClick(View v) {
            sheetCode.setText("Verificando...");
            RealYtExtractor.checkPendingAuthNow(getContext());
        }});
        LinearLayout.LayoutParams cfLp = new LinearLayout.LayoutParams(-1, dp(ctx, 42)); cfLp.setMargins(0, dp(ctx, 10), 0, 0);
        accountSheet.addView(btnConfirm, cfLp);
        btnSheetCancel = makePill(ctx, "Cerrar", false, false);
        btnSheetCancel.setBackground(LiquidGlass.panelBgTinted(18, ctx, 0x4D1322));
        if (NativeEngine.isTvProfile()) LiquidGlass.enableTvFocus(btnSheetCancel, ctx);
        btnSheetCancel.setOnClickListener(new OnClickListener() { public void onClick(View v) { accountSheet.setVisibility(View.GONE); } });
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(-1, dp(ctx, 42)); cLp.setMargins(0, dp(ctx, 10), 0, 0);
        accountSheet.addView(btnSheetCancel, cLp);
        addView(accountSheet, new LinearLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (hasWindowFocus) RealYtExtractor.checkPendingAuthNow(getContext());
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
        RealYtExtractor.loadSavedAuth(getContext());
        new Thread(new Runnable() { public void run() { try { RealYtExtractor.getValidBearer(getContext()); } catch (Throwable e) {} } }).start();
        if (items.isEmpty()) loadSection("");
    }

    private void openAccountSheet() {
        accountSheet.setVisibility(View.VISIBLE);
        if (RealYtExtractor.isSignedIn(getContext())) {
            sheetTitle.setText("Cuenta vinculada correctamente");
            sheetQr.setVisibility(View.GONE);
            sheetCode.setVisibility(View.GONE);
            btnSheetPrimary.setText("Cerrar sesión");
            btnSheetPrimary.setOnClickListener(new OnClickListener() { public void onClick(View v) {
                RealYtExtractor.signOut(getContext());
                accountSheet.setVisibility(View.GONE);
                loadSection("");
            }});
        } else {
            sheetTitle.setText("Generando código QR...");
            sheetQr.setVisibility(View.VISIBLE);
            sheetQr.setImageBitmap(null);
            sheetCode.setVisibility(View.VISIBLE);
            sheetCode.setText("...");
            btnSheetPrimary.setText("Abrir en navegador");
            RealYtExtractor.startDeviceAuth(getContext(), new RealYtExtractor.DeviceCodeCallback() {
                public void onCode(final String userCode, final String verifyUrl, String deviceCode, int intervalSec) {
                    final String fullUrl = verifyUrl + (verifyUrl.contains("?") ? "&" : "?") + "user_code=" + userCode;
                    sheetTitle.setText("Escanea el QR o abre el navegador:");
                    sheetCode.setText(userCode);
                    btnSheetPrimary.setOnClickListener(new OnClickListener() { public void onClick(View v) {
                        try {
                            android.content.ClipboardManager cm = (android.content.ClipboardManager) getContext().getSystemService(Context.CLIPBOARD_SERVICE);
                            if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("code", userCode));
                            android.content.Intent it = new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(fullUrl));
                            it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
                            getContext().startActivity(it);
                        } catch (Throwable e) { Toast.makeText(getContext(), "Copiado: " + userCode, Toast.LENGTH_SHORT).show(); }
                    }});
                    imgPool.execute(new Runnable() { public void run() {
                        try {
                            String s = String.valueOf((char)47), d = String.valueOf((char)46);
                            String qrApi = "https:" + s + s + "api" + d + "qrserver" + d + "com" + s + "v1" + s + "create-qr-code" + s + "?size=320x320&data=" + java.net.URLEncoder.encode(fullUrl, "UTF-8");
                            final Bitmap b = fetchThumb(qrApi);
                            if (b != null) main.post(new Runnable() { public void run() { sheetQr.setImageBitmap(b); } });
                        } catch (Throwable ignored) {}
                    }});
                }
                public void onAuthorized() {
                    accountSheet.setVisibility(View.GONE);
                    Toast.makeText(getContext(), "Sesión iniciada", Toast.LENGTH_SHORT).show();
                    loadSection("");
                }
                public void onError(String err) { sheetCode.setText("Error: " + err); }
            });
        }
        if (NativeEngine.isTvProfile()) btnSheetCancel.requestFocus();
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
