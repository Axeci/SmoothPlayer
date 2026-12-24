package com.axeci.smoothplayer;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import java.io.InputStream;

public class HomeDashboard extends FrameLayout {
    public interface HomeActions {
        void onOpenYoutube();
        void onOpenLocalVideos();
        void onOpenLinkSniffer();
        void onPickWallpaper();
        void onThemeOrDefaultsChanged();
    }

    private final ImageView bgImage;
    private final View bgDimmer;
    private final LinearLayout contentCol;
    private final TextView appTitle, appSub;
    private final HomeActions actions;
    private String cachedWallUri = "";
    private Bitmap cachedWallBmp = null;

    public HomeDashboard(final Context ctx, final HomeActions act) {
        super(ctx);
        Lang.init(ctx);
        this.actions = act;
        setBackgroundColor(0xFF121013);

        bgImage = new ImageView(ctx);
        bgImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
        addView(bgImage, new LayoutParams(-1, -1));

        bgDimmer = new View(ctx);
        addView(bgDimmer, new LayoutParams(-1, -1));

        ScrollView scroll = new ScrollView(ctx);
        scroll.setFillViewport(true);
        contentCol = new LinearLayout(ctx);
        contentCol.setOrientation(LinearLayout.VERTICAL);
        contentCol.setPadding(dp(ctx, 18), dp(ctx, 28), dp(ctx, 18), dp(ctx, 28));

        appTitle = new TextView(ctx);
        appTitle.setText("SmoothPlayer");
        appTitle.setTextSize(26f);
        appTitle.setTypeface(Typeface.DEFAULT_BOLD);
        contentCol.addView(appTitle);

        appSub = new TextView(ctx);
        appSub.setText(Lang.t("sub"));
        appSub.setTextSize(13f);
        appSub.setPadding(0, dp(ctx, 2), 0, dp(ctx, 18));
        contentCol.addView(appSub);

        scroll.addView(contentCol, new LayoutParams(-1, -2));
        addView(scroll, new LayoutParams(-1, -1));
        refreshUI();
    }

    public void refreshUI() {
        Context ctx = getContext();
        SharedPreferences sp = LiquidGlass.prefs(ctx);
        boolean light = LiquidGlass.isLightMode(ctx);
        int acc = LiquidGlass.getAccentColor(ctx);
        int txt = LiquidGlass.getTextColor(ctx);
        int sub = LiquidGlass.getSubTextColor(ctx);

        setBackgroundColor(light ? 0xFFF3F4F6 : 0xFF121013);
        appTitle.setTextColor(txt);
        appSub.setTextColor(sub);

        String wallUri = sp.getString("home_wallpaper", "");
        float vis = sp.getInt("home_wall_alpha", 55) / 100f;
        if (!wallUri.isEmpty()) {
            if (!wallUri.equals(cachedWallUri) || cachedWallBmp == null) {
                try {
                    BitmapFactory.Options opts = new BitmapFactory.Options();
                    opts.inJustDecodeBounds = true;
                    InputStream is1 = ctx.getContentResolver().openInputStream(Uri.parse(wallUri));
                    BitmapFactory.decodeStream(is1, null, opts);
                    if (is1 != null) is1.close();
                    int sample = 1;
                    while ((opts.outWidth / sample) > 1080 || (opts.outHeight / sample) > 1080) sample *= 2;
                    BitmapFactory.Options opts2 = new BitmapFactory.Options();
                    opts2.inSampleSize = sample;
                    opts2.inPreferredConfig = Bitmap.Config.RGB_565;
                    InputStream is2 = ctx.getContentResolver().openInputStream(Uri.parse(wallUri));
                    cachedWallBmp = BitmapFactory.decodeStream(is2, null, opts2);
                    if (is2 != null) is2.close();
                    cachedWallUri = wallUri;
                } catch (Exception ignored) { cachedWallBmp = null; }
            }
            if (cachedWallBmp != null) { bgImage.setImageBitmap(cachedWallBmp); bgImage.setAlpha(vis); }
            else { bgImage.setImageDrawable(null); }
        } else {
            cachedWallUri = ""; cachedWallBmp = null;
            bgImage.setImageDrawable(null);
        }
        bgDimmer.setBackgroundColor(light ? Color.argb((int)((1f - vis) * 140), 245, 246, 250) : Color.argb((int)((1f - vis) * 180), 14, 14, 18));

        while (contentCol.getChildCount() > 2) contentCol.removeViewAt(2);

        // Tarjeta Principal Grande (Estilo Pixel Launcher) -> YouTube
        int heroColor = Color.argb(235, Color.red(acc), Color.green(acc), Color.blue(acc));
        LinearLayout ytCard = makeTile(ctx, "▶", "YouTube", Lang.t("yt_desc"), heroColor, Color.WHITE, 0xEEFFFFFF, true, new OnClickListener() {
            public void onClick(View v) { if (actions != null) actions.onOpenYoutube(); }
        });
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(-1, dp(ctx, 138));
        heroLp.setMargins(0, 0, 0, dp(ctx, 12));
        contentCol.addView(ytCard, heroLp);

        // Fila 2: Videos locales + Enlace URL
        LinearLayout row2 = new LinearLayout(ctx);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        int cardBg1 = light ? 0xCCFFFFFF : 0xCC241F24;
        int cardBg2 = light ? 0xCCFFFFFF : 0xCC2D1E26;

        LinearLayout locCard = makeTile(ctx, "🎬", Lang.t("videos"), Lang.t("videos_desc"), cardBg1, txt, sub, false, new OnClickListener() {
            public void onClick(View v) { if (actions != null) actions.onOpenLocalVideos(); }
        });
        LinearLayout.LayoutParams c1Lp = new LinearLayout.LayoutParams(0, dp(ctx, 132), 1f);
        c1Lp.setMargins(0, 0, dp(ctx, 6), 0);
        row2.addView(locCard, c1Lp);

        LinearLayout linkCard = makeTile(ctx, "🔗", Lang.t("link"), Lang.t("link_desc"), cardBg2, txt, sub, false, new OnClickListener() {
            public void onClick(View v) { if (actions != null) actions.onOpenLinkSniffer(); }
        });
        LinearLayout.LayoutParams c2Lp = new LinearLayout.LayoutParams(0, dp(ctx, 132), 1f);
        c2Lp.setMargins(dp(ctx, 6), 0, 0, 0);
        row2.addView(linkCard, c2Lp);

        LinearLayout.LayoutParams r2Lp = new LinearLayout.LayoutParams(-1, -2);
        r2Lp.setMargins(0, 0, 0, dp(ctx, 12));
        contentCol.addView(row2, r2Lp);

        // Fila 3: Tarjeta de Ajustes
        LinearLayout setCard = makeTile(ctx, "⚙", Lang.t("settings"), Lang.t("settings_desc"), cardBg1, txt, sub, false, new OnClickListener() {
            public void onClick(View v) { showSettingsDialog(); }
        });
        contentCol.addView(setCard, new LinearLayout.LayoutParams(-1, dp(ctx, 118)));
        if (contentCol.getChildCount() > 2) contentCol.getChildAt(2).requestFocus();
    }

    private LinearLayout makeTile(Context c, String icon, String title, String sub, int bg, int titleCol, int subCol, boolean large, OnClickListener l) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.BOTTOM);
        card.setPadding(dp(c, 18), dp(c, 16), dp(c, 18), dp(c, 16));
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bg);
        gd.setCornerRadius(dp(c, 26));
        gd.setStroke(dp(c, 1), 0x26FFFFFF);
        card.setBackground(gd);
        LiquidGlass.applyTvFocus(card, gd, 26);
        card.setOnClickListener(l);

        TextView ic = new TextView(c);
        ic.setText(icon);
        ic.setTextSize(large ? 22f : 18f);
        ic.setTextColor(titleCol);
        ic.setGravity(Gravity.CENTER);
        GradientDrawable badge = new GradientDrawable();
        badge.setShape(GradientDrawable.OVAL);
        badge.setColor(0x26FFFFFF);
        ic.setBackground(badge);
        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(dp(c, large ? 42 : 36), dp(c, large ? 42 : 36));
        icLp.setMargins(0, 0, 0, dp(c, 10));
        card.addView(ic, icLp);

        TextView tv = new TextView(c);
        tv.setText(title);
        tv.setTextColor(titleCol);
        tv.setTextSize(large ? 21f : 16.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(tv);

        TextView sb = new TextView(c);
        sb.setText(sub);
        sb.setTextColor(subCol);
        sb.setTextSize(12f);
        sb.setMaxLines(2);
        card.addView(sb);
        return card;
    }

    public void showSettingsDialog() {
        final Context ctx = getContext();
        final SharedPreferences sp = LiquidGlass.prefs(ctx);
        final android.app.Dialog d = new android.app.Dialog(ctx);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        ScrollView sv = new ScrollView(ctx);
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(LiquidGlass.panelBg(24, ctx));
        card.setPadding(dp(ctx, 18), dp(ctx, 16), dp(ctx, 18), dp(ctx, 16));

        int txt = LiquidGlass.getTextColor(ctx);
        TextView h = new TextView(ctx);
        h.setText(Lang.t("st_title"));
        h.setTextColor(txt);
        h.setTextSize(16.5f);
        h.setTypeface(Typeface.DEFAULT_BOLD);
        h.setPadding(0, 0, 0, dp(ctx, 10));
        card.addView(h);

        // 1. Apariencia Liquid Glass
        boolean light = LiquidGlass.isLightMode(ctx);
        card.addView(LiquidGlass.makeRow(ctx, "☀", Lang.t("light_mode"), light ? Lang.t("on") : Lang.t("dark"), new OnClickListener() {
            public void onClick(View v) {
                sp.edit().putBoolean("glass_light", !LiquidGlass.isLightMode(ctx)).apply();
                d.dismiss(); refreshUI(); if (actions != null) actions.onThemeOrDefaultsChanged(); showSettingsDialog();
            }
        }));

        int accIdx = sp.getInt("glass_accent_idx", 0);
        card.addView(LiquidGlass.makeRow(ctx, "🎨", Lang.t("glass_col"), LiquidGlass.accentName(accIdx) + " ›", new OnClickListener() {
            public void onClick(View v) {
                int next = (sp.getInt("glass_accent_idx", 0) + 1) % LiquidGlass.ACCENTS.length;
                sp.edit().putInt("glass_accent_idx", next).apply();
                d.dismiss(); refreshUI(); if (actions != null) actions.onThemeOrDefaultsChanged(); showSettingsDialog();
            }
        }));

        // 2. Fondo personalizado + Opacidad
        card.addView(LiquidGlass.makeRow(ctx, "🖼", Lang.t("wall"), sp.getString("home_wallpaper", "").isEmpty() ? Lang.t("pick_img") : Lang.t("chg_img"), new OnClickListener() {
            public void onClick(View v) { d.dismiss(); if (actions != null) actions.onPickWallpaper(); }
        }));

        if (!sp.getString("home_wallpaper", "").isEmpty()) {
            card.addView(LiquidGlass.makeRow(ctx, "🗑", Lang.t("auto_1737042d"), Lang.t("reset"), new OnClickListener() {
                public void onClick(View v) { sp.edit().remove("home_wallpaper").apply(); d.dismiss(); refreshUI(); showSettingsDialog(); }
            }));
        }

        TextView lblVis = new TextView(ctx);
        lblVis.setText(Lang.t("auto_2aedfa03") + sp.getInt("home_wall_alpha", 55) + "%");
        lblVis.setTextColor(txt);
        lblVis.setTextSize(13f);
        lblVis.setPadding(dp(ctx, 16), dp(ctx, 6), dp(ctx, 16), dp(ctx, 4));
        card.addView(lblVis);

        SeekBar sbVis = new SeekBar(ctx) { { LiquidGlass.styleModernSlider(this, ctx); } }; LiquidGlass.styleModernSlider(sbVis, ctx);
        sbVis.setMax(100);
        sbVis.setProgress(sp.getInt("home_wall_alpha", 55));
        sbVis.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean u) {
                if (u) { sp.edit().putInt("home_wall_alpha", p).apply(); lblVis.setText(Lang.t("auto_2aedfa03") + p + "%"); refreshUI(); }
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(-1, -2);
        sbLp.setMargins(dp(ctx, 12), 0, dp(ctx, 12), dp(ctx, 10));
        card.addView(sbVis, sbLp);

        final String[] modes = {Lang.t("auto_a77cdd57"), Lang.t("interp"), Lang.t("interp120"), Lang.t("auto_3571a788")};
        int defMode = sp.getInt("def_mode", 0);
        card.addView(LiquidGlass.makeRow(ctx, "✦", Lang.t("def_eff"), modes[defMode] + " ›", new OnClickListener() {
            public void onClick(View v) {
                int nxt = (sp.getInt("def_mode", 0) + 1) % modes.length;
                sp.edit().putInt("def_mode", nxt).apply();
                d.dismiss(); if (actions != null) actions.onThemeOrDefaultsChanged(); showSettingsDialog();
            }
        }));

        int defMult = sp.getInt("def_gen_mult", 2);
        card.addView(LiquidGlass.makeRow(ctx, "⚡", Lang.t("auto_3feffc9e"), "X" + defMult + " ›", new OnClickListener() {
            public void onClick(View v) {
                int nxt = (sp.getInt("def_gen_mult", 2) >= 4) ? 2 : (sp.getInt("def_gen_mult", 2) + 1);
                sp.edit().putInt("def_gen_mult", nxt).apply();
                d.dismiss(); if (actions != null) actions.onThemeOrDefaultsChanged(); showSettingsDialog();
            }
        }));

        final String[] lCodes = {"auto", "es", "en", "zh", "pt"};
        final String[] lNames = {"Auto", Lang.t("auto_de92bbe0"), "English", "中文", "Português"};
        String curL = sp.getString("app_lang", "auto");
        int lIdx = 0;
        for (int i = 0; i < lCodes.length; i++) if (lCodes[i].equals(curL)) lIdx = i;
        card.addView(LiquidGlass.makeRow(ctx, "🌐", Lang.t("lang_lbl"), lNames[lIdx] + " ›", new OnClickListener() {
            public void onClick(View v) {
                int nx = 0;
                String c = sp.getString("app_lang", "auto");
                for (int i = 0; i < lCodes.length; i++) if (lCodes[i].equals(c)) nx = (i + 1) % lCodes.length;
                Lang.setCode(ctx, lCodes[nx]); if (ctx instanceof android.app.Activity) { ((android.app.Activity) ctx).recreate(); }
                d.dismiss(); refreshUI(); showSettingsDialog();
            }
        }));
        final String[] zooms = {Lang.t("auto_0f7b93eb"), Lang.t("fit_orig"), "Estirar", Lang.t("auto_9dfa2304")};
        int defZoom = sp.getInt("def_zoom", 0);
        card.addView(LiquidGlass.makeRow(ctx, "📐", Lang.t("def_zoom"), zooms[defZoom] + " ›", new OnClickListener() {
            public void onClick(View v) {
                int nxt = (sp.getInt("def_zoom", 0) + 1) % zooms.length;
                sp.edit().putInt("def_zoom", nxt).apply();
                d.dismiss(); if (actions != null) actions.onThemeOrDefaultsChanged(); showSettingsDialog();
            }
        }));

        final String[] recons = {Lang.t("recon_off"), Lang.t("recon_deblock"), Lang.t("recon_temp")};
        int defRec = sp.getInt("def_recon", 0) % recons.length;
        card.addView(LiquidGlass.makeRow(ctx, "✨", Lang.t("recon"), recons[defRec] + " ›", new OnClickListener() {
            public void onClick(View v) {
                int nx = (sp.getInt("def_recon", 0) + 1) % recons.length;
                sp.edit().putInt("def_recon", nx).apply();
                d.dismiss(); showSettingsDialog();
            }
        }));
        boolean defFps = sp.getBoolean("def_fps", false);
        card.addView(LiquidGlass.makeRow(ctx, "📊", Lang.t("def_fps"), defFps ? Lang.t("on") : Lang.t("off"), new OnClickListener() {
            public void onClick(View v) {
                sp.edit().putBoolean("def_fps", !sp.getBoolean("def_fps", false)).apply();
                d.dismiss(); if (actions != null) actions.onThemeOrDefaultsChanged(); showSettingsDialog();
            }
        }));

        sv.addView(card);
        d.setContentView(sv, new ViewGroup.LayoutParams(dp(ctx, 350), -2));
        if (d.getWindow() != null) d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        d.show();
    }

    private int dp(Context c, int v) { return (int)(v * c.getResources().getDisplayMetrics().density); }
}
