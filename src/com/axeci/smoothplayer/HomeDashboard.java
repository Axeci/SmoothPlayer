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
        void onOpenPlayer();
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

    private android.view.TextureView bgVideo; private android.media.MediaPlayer bgPlayer; private String playingWallUri = ""; private void stopBgVideo() {
        playingWallUri = "";
        if (bgPlayer != null) {
            try { bgPlayer.stop(); bgPlayer.release(); } catch (Throwable ignored) {}
            bgPlayer = null;
        }
        if (bgVideo != null) bgVideo.setVisibility(GONE);
    }

    private void startBgVideo(final Context ctx, final String wallUri, float vis) {
        if (bgVideo == null && bgImage != null && bgImage.getParent() instanceof FrameLayout) {
            FrameLayout parent = (FrameLayout) bgImage.getParent();
            bgVideo = new android.view.TextureView(ctx);
            parent.addView(bgVideo, parent.indexOfChild(bgImage), new FrameLayout.LayoutParams(-1, -1));
        }
        if (bgVideo == null) return;
        bgVideo.setVisibility(VISIBLE);
        bgVideo.setAlpha(vis);
        if (wallUri.equals(playingWallUri) && bgPlayer != null) return;
        stopBgVideo();
        bgVideo.setVisibility(VISIBLE);
        bgVideo.setAlpha(vis);
        playingWallUri = wallUri;
        bgVideo.setSurfaceTextureListener(new android.view.TextureView.SurfaceTextureListener() {
            public void onSurfaceTextureAvailable(android.graphics.SurfaceTexture st, int w, int h) {
                try {
                    bgPlayer = new android.media.MediaPlayer();
                    bgPlayer.setSurface(new android.view.Surface(st));
                    bgPlayer.setDataSource(ctx, Uri.parse(wallUri));
                    bgPlayer.setLooping(true);
                    bgPlayer.setVolume(0f, 0f);
                    bgPlayer.setOnPreparedListener(new android.media.MediaPlayer.OnPreparedListener() {
                        public void onPrepared(android.media.MediaPlayer mp) { mp.setVolume(0f, 0f); mp.start(); }
                    });
                    bgPlayer.prepareAsync();
                } catch (Throwable ignored) {}
            }
            public void onSurfaceTextureSizeChanged(android.graphics.SurfaceTexture st, int w, int h) {}
            public boolean onSurfaceTextureDestroyed(android.graphics.SurfaceTexture st) { stopBgVideo(); return true; }
            public void onSurfaceTextureUpdated(android.graphics.SurfaceTexture st) {}
        });
        if (bgVideo.isAvailable() && bgVideo.getSurfaceTexture() != null) {
            bgVideo.getSurfaceTextureListener().onSurfaceTextureAvailable(bgVideo.getSurfaceTexture(), bgVideo.getWidth(), bgVideo.getHeight());
        }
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
        boolean isWallVid = sp.getBoolean("home_wall_is_video", false);
        float vis = sp.getInt("home_wall_alpha", 55) / 100f;
        if (!wallUri.isEmpty() && isWallVid) {
            bgImage.setImageDrawable(null);
            startBgVideo(ctx, wallUri, vis);
        } else if (!wallUri.isEmpty()) {
            stopBgVideo();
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
            stopBgVideo(); cachedWallUri = ""; cachedWallBmp = null;
            bgImage.setImageDrawable(null);
        }
        bgDimmer.setBackgroundColor(light ? Color.argb((int)((1f - vis) * 140), 245, 246, 250) : Color.argb((int)((1f - vis) * 180), 14, 14, 18));

        while (contentCol.getChildCount() > 2) contentCol.removeViewAt(2);

        // Tarjeta Principal Grande (Estilo Pixel Launcher) -> YouTube
        int heroColor = Color.argb(235, Color.red(acc), Color.green(acc), Color.blue(acc));
        ytCard = makeTile(ctx, "▶", "YouTube", Lang.t("yt_desc"), heroColor, Color.WHITE, 0xEEFFFFFF, true, new OnClickListener() {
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

        // Fila 3: Reproductor + Ajustes
        LinearLayout row3 = new LinearLayout(ctx);
        row3.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout playCard = makeTile(ctx, "📺", Lang.t("player_btn"), Lang.t("player_desc"), cardBg1, txt, sub, false, new OnClickListener() {
            public void onClick(View v) { if (actions != null) actions.onOpenPlayer(); }
        });
        LinearLayout.LayoutParams p1Lp = new LinearLayout.LayoutParams(0, dp(ctx, 132), 1f);
        p1Lp.setMargins(0, 0, dp(ctx, 6), 0);
        row3.addView(playCard, p1Lp);

        LinearLayout setCard = makeTile(ctx, "⚙", Lang.t("settings"), Lang.t("settings_desc"), cardBg2, txt, sub, false, new OnClickListener() {
            public void onClick(View v) { showSettingsDialog(); }
        });
        LinearLayout.LayoutParams p2Lp = new LinearLayout.LayoutParams(0, dp(ctx, 132), 1f);
        p2Lp.setMargins(dp(ctx, 6), 0, 0, 0);
        row3.addView(setCard, p2Lp);

        contentCol.addView(row3, new LinearLayout.LayoutParams(-1, -2));
        if (contentCol.getChildCount() > 2) contentCol.getChildAt(2).requestFocus();
    }

    private LinearLayout makeTile(Context c, String icon, String title, String sub, int bg, int titleCol, int subCol, boolean large, OnClickListener l) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.BOTTOM);
        card.setPadding(dp(c, 18), dp(c, 16), dp(c, 18), dp(c, 16));
        android.graphics.drawable.Drawable glassBg = large ? LiquidGlass.panelBgTinted(26, c, 0x4D1322) : LiquidGlass.panelBg(26, c);
        card.setBackground(glassBg);
        LiquidGlass.applyTvFocus(card, glassBg, 26);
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
        d.requestWindowFeature(Window.FEATURE_NO_TITLE); if (d.getWindow() != null) { d.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0)); d.getWindow().setDimAmount(0.12f); } if (d.getWindow() != null) { d.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0)); d.getWindow().setDimAmount(0.12f); }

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

        // 1. Personalizar Liquid Glass
        card.addView(LiquidGlass.makeRow(ctx, "💧", Lang.t("lg_edit"), ">", new View.OnClickListener() {
            public void onClick(View v) { d.dismiss(); showLiquidGlassEditorDialog(); }
        }));

        // Orientacion y giro automatico
        card.addView(LiquidGlass.makeRow(ctx, "🔄", Lang.t("rot_menu"), ">", new View.OnClickListener() {
            public void onClick(View v) { d.dismiss(); showOrientationDialog(); }
        }));

        // Modo Solido / Degradado
        card.addView(LiquidGlass.makeRow(ctx, "🎨", Lang.t("solid_mode"), LiquidGlass.isSolidMode(ctx) ? Lang.t("on") + " >" : Lang.t("off") + " >", new View.OnClickListener() {
            public void onClick(View v) { d.dismiss(); showSolidGradientDialog(); }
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

        SeekBar sbVis = new SeekBar(ctx); LiquidGlass.styleModernSlider(sbVis, ctx);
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

        final String[] fgDefs = {"Off", "2× (60 FPS)", "Auto (120Hz / 60Hz TV)"};
        final int cFg = Math.min(2, sp.getInt("def_fg", 0));
        card.addView(LiquidGlass.makeRow(ctx, "⚡", "Frame Generation por defecto", fgDefs[cFg] + " ›", new View.OnClickListener() {
            public void onClick(View v) { sp.edit().putInt("def_fg", (cFg + 1) % 3).apply(); d.dismiss(); if (actions != null) actions.onThemeOrDefaultsChanged(); showSettingsDialog(); }
        }));
        final String[] ndDefs = {"Off", "NEDI Normal", "NEDI Alto"};
        final int cNd = Math.min(2, sp.getInt("def_nedi", 0));
        card.addView(LiquidGlass.makeRow(ctx, "✨", "Mejorar Imagen por defecto", ndDefs[cNd] + " ›", new View.OnClickListener() {
            public void onClick(View v) { sp.edit().putInt("def_nedi", (cNd + 1) % 3).apply(); d.dismiss(); if (actions != null) actions.onThemeOrDefaultsChanged(); showSettingsDialog(); }
        }));
