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
        appTitle.setText("SmoothPlayer"); appTitle.setClickable(true); appTitle.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { long now = System.currentTimeMillis(); if (now - lastDevTapMs > 3000) devTapCount = 0; lastDevTapMs = now; devTapCount++; if (devTapCount >= 10) { devTapCount = 0; showDevUnlockDialog(); } } });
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
        if (devCard != null) devCard.setVisibility(LiquidGlass.prefs(getContext()).getBoolean("dev_unlocked", false) ? VISIBLE : GONE);
        if (devCard != null) devCard.setVisibility(LiquidGlass.prefs(getContext()).getBoolean("dev_unlocked", false) ? VISIBLE : GONE);
        Context ctx = getContext();
        SharedPreferences sp = LiquidGlass.prefs(ctx);
        boolean light = LiquidGlass.isLightMode(ctx);
        int acc = LiquidGlass.getAccentColor(ctx);
        int txt = LiquidGlass.getTextColor(ctx);
        int sub = LiquidGlass.getSubTextColor(ctx);

        setBackgroundColor(light ? 0xFFF3F4F6 : 0xFF121013);
        appTitle.setTextColor(txt);
        appSub.setVisibility(GONE);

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
        if (sp.getBoolean("dev_unlocked", false)) {
            int devBg = light ? 0xCCFFFFFF : 0xCC241F24;
            devCard = makeTile(ctx, "🛠️", "Dev", Lang.t("dev_desc"), devBg, txt, sub, false, new OnClickListener() {
                public void onClick(View v) { showDevSettingsDialog(); }
            });
            LinearLayout.LayoutParams devLp = new LinearLayout.LayoutParams(-1, dp(ctx, 86));
            devLp.setMargins(0, dp(ctx, 12), 0, 0);
            contentCol.addView(devCard, devLp);
        }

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

        private android.graphics.drawable.GradientDrawable settingsBg(Context ctx) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(LiquidGlass.isLightMode(ctx) ? 0xF2F4F6FA : 0xEE141821);
        g.setCornerRadius(dp(ctx, 24));
        g.setStroke(dp(ctx, 1), LiquidGlass.isLightMode(ctx) ? 0x33000000 : 0x38FFFFFF);
        return g;
    }

    public void showSettingsDialog() {
        final Context ctx = getContext();
        final SharedPreferences sp = LiquidGlass.prefs(ctx);
        final android.app.Dialog d = new android.app.Dialog(ctx);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE); if (d.getWindow() != null) { d.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0)); d.getWindow().setDimAmount(0.12f); } if (d.getWindow() != null) { d.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0)); d.getWindow().setDimAmount(0.12f); }

        ScrollView sv = new ScrollView(ctx);
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(settingsBg(ctx));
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


        final String[] lCodes = {"auto", "es", "en", "zh", "pt"};
        final String[] lNames = {"Auto", Lang.t("auto_de92bbe0"), "English", "中文", "Português"};
        String curL = sp.getString("app_lang", "auto");
        int lIdx = 0;
        for (int i = 0; i < lCodes.length; i++) if (lCodes[i].equals(curL)) lIdx = i;
        final int curLIdx = lIdx;
        card.addView(LiquidGlass.makeRow(ctx, "🌐", Lang.t("lang_lbl"), lNames[curLIdx] + " ›", new View.OnClickListener() {
            public void onClick(View v) {
                showSelectPopup(ctx, Lang.t("lang_lbl"), lNames, curLIdx, new java.util.function.IntConsumer() {
                    public void accept(int nx) {
                        Lang.setCode(ctx, lCodes[nx]);
                        if (ctx instanceof android.app.Activity) { ((android.app.Activity) ctx).recreate(); }
                        d.dismiss(); refreshUI(); showSettingsDialog();
                    }
                });
            }
        }));
        final String[] zooms = {Lang.t("auto_0f7b93eb"), Lang.t("fit_orig"), Lang.t("fit_stretch"), Lang.t("auto_9dfa2304")};
        final int defZoom = Math.min(3, Math.max(0, sp.getInt("def_zoom", 0)));
        card.addView(LiquidGlass.makeRow(ctx, "📐", Lang.t("def_zoom"), zooms[defZoom] + " ›", new View.OnClickListener() {
            public void onClick(View v) {
                showSelectPopup(ctx, Lang.t("def_zoom"), zooms, defZoom, new java.util.function.IntConsumer() {
                    public void accept(int nxt) {
                        sp.edit().putInt("def_zoom", nxt).apply();
                        d.dismiss(); if (actions != null) actions.onThemeOrDefaultsChanged(); showSettingsDialog();
                    }
                });
            }
        }));
        final String[] fgDefs = {"Off", "2× (60 FPS)", Lang.t("fg_auto_tv")};
        final int cFg = Math.min(2, Math.max(0, sp.getInt("def_fg", 0)));
        card.addView(LiquidGlass.makeRow(ctx, "⚡", Lang.t("def_fg_lbl"), fgDefs[cFg] + " ›", new View.OnClickListener() {
            public void onClick(View v) {
                showSelectPopup(ctx, Lang.t("def_fg_lbl"), fgDefs, cFg, new java.util.function.IntConsumer() {
                    public void accept(int nxt) {
                        sp.edit().putInt("def_fg", nxt).apply();
                        d.dismiss(); if (actions != null) actions.onThemeOrDefaultsChanged(); showSettingsDialog();
                    }
                });
            }
        }));
        final String[] ndDefs = {"Off", Lang.t("nedi_norm"), Lang.t("nedi_high")};
        final int cNd = Math.min(2, Math.max(0, sp.getInt("def_nedi", 0)));
        card.addView(LiquidGlass.makeRow(ctx, "✨", Lang.t("def_nedi_lbl"), ndDefs[cNd] + " ›", new View.OnClickListener() {
            public void onClick(View v) {
                showSelectPopup(ctx, Lang.t("def_nedi_lbl"), ndDefs, cNd, new java.util.function.IntConsumer() {
                    public void accept(int nxt) {
                        sp.edit().putInt("def_nedi", nxt).apply();
                        d.dismiss(); if (actions != null) actions.onThemeOrDefaultsChanged(); showSettingsDialog();
                    }
                });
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

    private void showLiquidGlassEditorDialog() {
        final Context ctx = getContext(); final SharedPreferences sp = LiquidGlass.prefs(ctx);
        final android.app.Dialog ed = new android.app.Dialog(ctx); ed.requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (ed.getWindow() != null) { ed.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0)); ed.getWindow().setDimAmount(0.10f); }
        ScrollView sv = new ScrollView(ctx); final LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL); card.setPadding(dp(ctx, 20), dp(ctx, 18), dp(ctx, 20), dp(ctx, 18)); card.setBackground(settingsBg(ctx));
        TextView hdr = new TextView(ctx); hdr.setText("💧  " + Lang.t("lg_edit")); hdr.setTextSize(17f); LiquidGlass.styleGlassText(hdr, true); hdr.setPadding(0, 0, 0, dp(ctx, 12)); card.addView(hdr);
        final String[] labels = new String[]{ Lang.t("lg_refract"), Lang.t("lg_blur"), Lang.t("lg_spec"), Lang.t("lg_tint"), Lang.t("lg_radius") };
        final String[] keys = new String[]{"lg_refract", "lg_blur", "lg_spec", "lg_tint", "lg_radius"};
        final int[] defs = new int[]{55, 60, 65, 35, 24}, maxs = new int[]{100, 100, 100, 100, 38};
        for (int i = 0; i < keys.length; i++) {
            final int idx = i; int curVal = sp.getInt(keys[idx], defs[idx]);
            final TextView lbl = new TextView(ctx); lbl.setText(labels[idx] + ": " + curVal + (idx == 4 ? " dp" : "%")); lbl.setTextSize(13f); LiquidGlass.styleGlassText(lbl, false); lbl.setPadding(0, dp(ctx, 6), 0, dp(ctx, 4)); card.addView(lbl);
            SeekBar sb = new SeekBar(ctx); LiquidGlass.styleModernSlider(sb, ctx); sb.setMax(maxs[idx]); sb.setProgress(curVal);
            sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(SeekBar s, int p, boolean u) { int val = (idx == 4) ? Math.max(6, p) : p; lbl.setText(labels[idx] + ": " + val + (idx == 4 ? " dp" : "%")); sp.edit().putInt(keys[idx], val).apply(); card.setBackground(settingsBg(ctx)); refreshUI(); }
                public void onStartTrackingTouch(SeekBar s) {}
                public void onStopTrackingTouch(SeekBar s) { if (actions != null) actions.onThemeOrDefaultsChanged(); }
            });
            card.addView(sb);
        }
        card.addView(LiquidGlass.makeRow(ctx, "↺", Lang.t("lg_reset"), "", new View.OnClickListener() {
            public void onClick(View v) { SharedPreferences.Editor e = sp.edit(); for (int i = 0; i < keys.length; i++) e.putInt(keys[i], defs[i]); e.apply(); ed.dismiss(); refreshUI(); if (actions != null) actions.onThemeOrDefaultsChanged(); showLiquidGlassEditorDialog(); }
        }));
        sv.addView(card); ed.setContentView(sv); ed.show();
    }


    private void showOrientationDialog() {
        final Context ctx = getContext(); final SharedPreferences sp = LiquidGlass.prefs(ctx);
        final android.app.Dialog od = new android.app.Dialog(ctx); od.requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (od.getWindow() != null) { od.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0)); od.getWindow().setDimAmount(0.12f); }
        final LinearLayout card = new LinearLayout(ctx); card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(ctx, 20), dp(ctx, 18), dp(ctx, 20), dp(ctx, 18)); card.setBackground(settingsBg(ctx));
        TextView hdr = new TextView(ctx); hdr.setText("🔄  " + Lang.t("rot_menu")); hdr.setTextSize(17f); LiquidGlass.styleGlassText(hdr, true); hdr.setPadding(0, 0, 0, dp(ctx, 12)); card.addView(hdr);
        boolean autoRot = sp.getBoolean("player_auto_rot", false);
        card.addView(LiquidGlass.makeRow(ctx, "🧭", Lang.t("rot_auto"), autoRot ? Lang.t("on") : Lang.t("off"), new View.OnClickListener() {
            public void onClick(View v) { sp.edit().putBoolean("player_auto_rot", !sp.getBoolean("player_auto_rot", false)).apply(); od.dismiss(); if (actions != null) actions.onThemeOrDefaultsChanged(); showOrientationDialog(); }
        }));
        od.setContentView(card); od.show();
    }


    private void showColorPickerDialog(final String prefKey, final int initialColor) {
        final Context ctx = getContext(); final SharedPreferences sp = LiquidGlass.prefs(ctx);
        final android.app.Dialog cd = new android.app.Dialog(ctx); cd.requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (cd.getWindow() != null) { cd.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0)); cd.getWindow().setDimAmount(0.12f); }
        final LinearLayout box = new LinearLayout(ctx); box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(ctx, 20), dp(ctx, 18), dp(ctx, 20), dp(ctx, 18)); box.setBackground(LiquidGlass.panelBg(24, ctx));

        final float[] hsv = new float[3]; Color.colorToHSV(initialColor, hsv);
        final int[] picked = new int[]{ initialColor };
        final EditText hexIn = new EditText(ctx); hexIn.setText(String.format("#%06X", (0xFFFFFF & picked[0]))); hexIn.setTextColor(Color.WHITE); hexIn.setTextSize(15f);

        final View svPad = new View(ctx) {
            @Override protected void onDraw(Canvas c) {
                float w = getWidth(), h = getHeight(), r = dp(ctx, 16);
                RectF rf = new RectF(0, 0, w, h); Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                int hueCol = Color.HSVToColor(new float[]{hsv[0], 1f, 1f});
                p.setShader(new ComposeShader(
                    new LinearGradient(0, 0, 0, h, Color.WHITE, Color.BLACK, Shader.TileMode.CLAMP),
                    new LinearGradient(0, 0, w, 0, Color.WHITE, hueCol, Shader.TileMode.CLAMP),
                    PorterDuff.Mode.MULTIPLY));
                c.drawRoundRect(rf, r, r, p);
                p.setShader(null); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(ctx, 3)); p.setColor(Color.WHITE);
                c.drawCircle(hsv[1] * w, (1f - hsv[2]) * h, dp(ctx, 10), p);
            }
        };

        final View hueBar = new View(ctx) {
            @Override protected void onDraw(Canvas c) {
                float w = getWidth(), h = getHeight(), r = h * 0.5f;
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                int[] cols = new int[]{0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF, 0xFF0000FF, 0xFFFF00FF, 0xFFFF0000};
                p.setShader(new LinearGradient(0, 0, w, 0, cols, null, Shader.TileMode.CLAMP));
                c.drawRoundRect(new RectF(0, 0, w, h), r, r, p);
                p.setShader(null); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(ctx, 3)); p.setColor(Color.WHITE);
                c.drawCircle((hsv[0] / 360f) * w, h * 0.5f, h * 0.44f, p);
            }
        };

        final Runnable applyLive = new Runnable() {
            public void run() {
                picked[0] = Color.HSVToColor(255, hsv);
                hexIn.setText(String.format("#%06X", (0xFFFFFF & picked[0])));
                sp.edit().putInt(prefKey, picked[0]).putBoolean("solid_mode_on", true).apply();
                box.setBackground(LiquidGlass.panelBg(24, ctx));
                refreshUI();
            }
        };

        svPad.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN || e.getAction() == MotionEvent.ACTION_MOVE) {
                    hsv[1] = Math.max(0f, Math.min(1f, e.getX() / Math.max(1f, v.getWidth())));
                    hsv[2] = Math.max(0f, Math.min(1f, 1f - (e.getY() / Math.max(1f, v.getHeight()))));
                    svPad.invalidate(); applyLive.run();
                } else if (e.getAction() == MotionEvent.ACTION_UP && actions != null) actions.onThemeOrDefaultsChanged();
                return true;
            }
        });

        hueBar.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN || e.getAction() == MotionEvent.ACTION_MOVE) {
                    hsv[0] = Math.max(0f, Math.min(360f, (e.getX() / Math.max(1f, v.getWidth())) * 360f));
                    hueBar.invalidate(); svPad.invalidate(); applyLive.run();
                } else if (e.getAction() == MotionEvent.ACTION_UP && actions != null) actions.onThemeOrDefaultsChanged();
                return true;
            }
        });

        if (NativeEngine.isTvProfile()) {
            svPad.setFocusable(true); LiquidGlass.applyTvFocus(svPad, new android.graphics.drawable.ColorDrawable(0), 14);
            svPad.setOnKeyListener(new View.OnKeyListener() { public boolean onKey(View v, int k, android.view.KeyEvent e) {
                if (e.getAction() != android.view.KeyEvent.ACTION_DOWN) return false;
                if (k == android.view.KeyEvent.KEYCODE_DPAD_LEFT) { hsv[1] = Math.max(0f, hsv[1] - 0.08f); svPad.invalidate(); applyLive.run(); return true; }
                if (k == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) { hsv[1] = Math.min(1f, hsv[1] + 0.08f); svPad.invalidate(); applyLive.run(); return true; }
                if (k == android.view.KeyEvent.KEYCODE_DPAD_UP && hsv[2] < 0.99f) { hsv[2] = Math.min(1f, hsv[2] + 0.08f); svPad.invalidate(); applyLive.run(); return true; }
                if (k == android.view.KeyEvent.KEYCODE_DPAD_DOWN && hsv[2] > 0.01f) { hsv[2] = Math.max(0f, hsv[2] - 0.08f); svPad.invalidate(); applyLive.run(); return true; }
                return false;
            }});
            hueBar.setFocusable(true); LiquidGlass.applyTvFocus(hueBar, new android.graphics.drawable.ColorDrawable(0), 13);
            hueBar.setOnKeyListener(new View.OnKeyListener() { public boolean onKey(View v, int k, android.view.KeyEvent e) {
                if (e.getAction() != android.view.KeyEvent.ACTION_DOWN) return false;
                if (k == android.view.KeyEvent.KEYCODE_DPAD_LEFT) { hsv[0] = Math.max(0f, hsv[0] - 12f); hueBar.invalidate(); svPad.invalidate(); applyLive.run(); return true; }
                if (k == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) { hsv[0] = Math.min(360f, hsv[0] + 12f); hueBar.invalidate(); svPad.invalidate(); applyLive.run(); return true; }
                return false;
            }});
        }
        box.addView(svPad, new LinearLayout.LayoutParams(-1, dp(ctx, 185)));
        LinearLayout.LayoutParams hbLp = new LinearLayout.LayoutParams(-1, dp(ctx, 26)); hbLp.setMargins(0, dp(ctx, 14), 0, dp(ctx, 10));
        box.addView(hueBar, hbLp);
        box.addView(hexIn);

        LinearLayout presets = new LinearLayout(ctx); presets.setOrientation(LinearLayout.HORIZONTAL); presets.setPadding(0, dp(ctx, 8), 0, dp(ctx, 10));
        for (final int pc : new int[]{0xFFD9534F, 0xFFC519E3, 0xFF3B111C, 0xFFF2ECEC, 0xFF141821, 0xFF2563EB, 0xFFF59E0B}) {
            View dot = new View(ctx); GradientDrawable dg = new GradientDrawable(); dg.setShape(GradientDrawable.OVAL); dg.setColor(pc); dot.setBackground(dg);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(ctx, 28), dp(ctx, 28)); dlp.setMargins(0, 0, dp(ctx, 8), 0);
            dot.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { Color.colorToHSV(pc, hsv); svPad.invalidate(); hueBar.invalidate(); applyLive.run(); if (actions != null) actions.onThemeOrDefaultsChanged(); } });
            if (NativeEngine.isTvProfile()) LiquidGlass.applyTvFocus(dot, dg, 14); presets.addView(dot, dlp);
        }
        box.addView(presets);

        box.addView(LiquidGlass.makeRow(ctx, "✓", "Seleccionar", "", new View.OnClickListener() {
            public void onClick(View v) {
                try { String tx = hexIn.getText().toString().trim(); if (!tx.startsWith("#")) tx = "#" + tx; picked[0] = Color.parseColor(tx); sp.edit().putInt(prefKey, picked[0]).putBoolean("solid_mode_on", true).apply(); } catch (Throwable ignored) {}
                cd.dismiss(); refreshUI(); if (actions != null) actions.onThemeOrDefaultsChanged(); showSolidGradientDialog();
            }
        }));
        cd.setContentView(box); cd.show();
    }

    private void showSolidGradientDialog() {
        final Context ctx = getContext(); final SharedPreferences sp = LiquidGlass.prefs(ctx);
        final android.app.Dialog sd = new android.app.Dialog(ctx); sd.requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (sd.getWindow() != null) { sd.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0)); sd.getWindow().setDimAmount(0.15f); }
        ScrollView sv = new ScrollView(ctx); final LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL); card.setPadding(dp(ctx, 20), dp(ctx, 18), dp(ctx, 20), dp(ctx, 18)); card.setBackground(settingsBg(ctx));
        TextView hdr = new TextView(ctx); hdr.setText("🎨  " + Lang.t("solid_mode")); hdr.setTextSize(17f); LiquidGlass.styleGlassText(hdr, true); hdr.setPadding(0, 0, 0, dp(ctx, 12)); card.addView(hdr);
        card.addView(LiquidGlass.makeRow(ctx, "🧱", Lang.t("solid_mode"), LiquidGlass.isSolidMode(ctx) ? Lang.t("on") : Lang.t("off"), new View.OnClickListener() {
            public void onClick(View v) { sp.edit().putBoolean("solid_mode_on", !LiquidGlass.isSolidMode(ctx)).apply(); sd.dismiss(); refreshUI(); if (actions != null) actions.onThemeOrDefaultsChanged(); showSolidGradientDialog(); }
        }));
        card.addView(LiquidGlass.makeRow(ctx, "🌈", Lang.t("grad_enable"), LiquidGlass.isGradientOn(ctx) ? Lang.t("on") : Lang.t("off"), new View.OnClickListener() {
            public void onClick(View v) { sp.edit().putBoolean("solid_grad_on", !LiquidGlass.isGradientOn(ctx)).apply(); sd.dismiss(); refreshUI(); if (actions != null) actions.onThemeOrDefaultsChanged(); showSolidGradientDialog(); }
        }));
        card.addView(LiquidGlass.makeRow(ctx, "⚪", Lang.t("grad_start"), String.format("#%06X", 0xFFFFFF & LiquidGlass.getGradStart(ctx)) + " >", new View.OnClickListener() {
            public void onClick(View v) { sd.dismiss(); showColorPickerDialog("solid_c1", LiquidGlass.getGradStart(ctx)); }
        }));
        card.addView(LiquidGlass.makeRow(ctx, "🟣", Lang.t("grad_end"), String.format("#%06X", 0xFFFFFF & LiquidGlass.getGradEnd(ctx)) + " >", new View.OnClickListener() {
            public void onClick(View v) { sd.dismiss(); showColorPickerDialog("solid_c2", LiquidGlass.getGradEnd(ctx)); }
        }));
        int curAng = LiquidGlass.getGradAngle(ctx);
        final TextView angLbl = new TextView(ctx); angLbl.setText(Lang.t("grad_angle") + ": " + curAng + "°"); angLbl.setTextSize(13f); LiquidGlass.styleGlassText(angLbl, false); card.addView(angLbl);
        SeekBar sbAng = new SeekBar(ctx); LiquidGlass.styleModernSlider(sbAng, ctx); sbAng.setMax(360); sbAng.setProgress(curAng);
        sbAng.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean u) { angLbl.setText(Lang.t("grad_angle") + ": " + p + "°"); sp.edit().putInt("solid_angle", p).apply(); card.setBackground(settingsBg(ctx)); refreshUI(); }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) { if (actions != null) actions.onThemeOrDefaultsChanged(); }
        });
        card.addView(sbAng);
        int curAl = LiquidGlass.getSolidAlpha(ctx);
        final TextView alLbl = new TextView(ctx); alLbl.setText(Lang.t("solid_alpha") + ": " + curAl + "%"); alLbl.setTextSize(13f); LiquidGlass.styleGlassText(alLbl, false); alLbl.setPadding(0, dp(ctx, 8), 0, dp(ctx, 4)); card.addView(alLbl);
        SeekBar sbAl = new SeekBar(ctx); LiquidGlass.styleModernSlider(sbAl, ctx); sbAl.setMax(100); sbAl.setProgress(curAl);
        sbAl.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean u) { alLbl.setText(Lang.t("solid_alpha") + ": " + p + "%"); sp.edit().putInt("solid_alpha", p).apply(); card.setBackground(settingsBg(ctx)); refreshUI(); }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) { if (actions != null) actions.onThemeOrDefaultsChanged(); }
        });
        card.addView(sbAl); sv.addView(card); sd.setContentView(sv); sd.show();
    }


    private LinearLayout ytCard;
    private LinearLayout devCard;
    private int devTapCount = 0;
    private long lastDevTapMs = 0;
 public void focusDefaultTile() { if (!NativeEngine.isTvProfile()) return;
        setDescendantFocusability(FOCUS_AFTER_DESCENDANTS);
        postDelayed(new Runnable(){
            public void run(){
                if (getVisibility()==VISIBLE && ytCard!=null){
                    ytCard.setFocusable(true);
                    ytCard.setFocusableInTouchMode(true);
                    ytCard.requestFocus();
                }
            }
        }, 120);
    }

    private void showDevUnlockDialog() {
        final Context ctx = getContext();
        final android.app.Dialog d = new android.app.Dialog(ctx, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen);
        FrameLayout root = new FrameLayout(ctx);
        root.setBackgroundColor(0x99000000);
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(ctx, 20), dp(ctx, 20), dp(ctx, 20), dp(ctx, 20));
        card.setBackground(new android.graphics.drawable.GradientDrawable(){{ setColor(0xEE181B24); setCornerRadius(dp(ctx, 22)); setStroke(1, 0x33FFFFFF); }});
        android.widget.TextView t = new android.widget.TextView(ctx);
        t.setText(Lang.t("dev_access")); t.setTextColor(0xFFFFFFFF); t.setTextSize(17); t.setTypeface(null, android.graphics.Typeface.BOLD);
        card.addView(t);
        final android.widget.EditText et = new android.widget.EditText(ctx);
        et.setHint(Lang.t("dev_code")); et.setTextColor(0xFFFFFFFF); et.setHintTextColor(0x88FFFFFF);
        et.setSingleLine(true); et.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        card.addView(et);
        android.widget.Button btn = new android.widget.Button(ctx);
        btn.setText(Lang.t("confirm_btn"));
        btn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if ("axeci".equals(et.getText().toString().trim())) {
                    LiquidGlass.prefs(ctx).edit().putBoolean("dev_unlocked", true).apply();
                    refreshUI();
                }
                d.dismiss();
            }
        });
        card.addView(btn);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(ctx, 300), -2, android.view.Gravity.CENTER);
        root.addView(card, lp);
        root.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { d.dismiss(); } });
        d.setContentView(root);
        d.show();
    }

    private void showDevSettingsDialog() {
        final Context ctx = getContext();
        final android.content.SharedPreferences sp = LiquidGlass.prefs(ctx);
        final android.app.Dialog d = new android.app.Dialog(ctx, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen);
        FrameLayout root = new FrameLayout(ctx);
        root.setBackgroundColor(0x99000000);
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(ctx, 18), dp(ctx, 18), dp(ctx, 18), dp(ctx, 18));
        card.setBackground(new android.graphics.drawable.GradientDrawable(){{ setColor(0xEE181B24); setCornerRadius(dp(ctx, 22)); setStroke(1, 0x33FFFFFF); }});
        boolean logOn = sp.getBoolean("dev_log_enabled", false);
        card.addView(LiquidGlass.makeRow(ctx, "📝", "Guardar Log de diagnóstico", (logOn ? "Activado" : "Desactivado") + " ›", new View.OnClickListener() {
            public void onClick(View v) {
                sp.edit().putBoolean("dev_log_enabled", !sp.getBoolean("dev_log_enabled", false)).apply();
                d.dismiss(); showDevSettingsDialog();
            }
        }));
        card.addView(LiquidGlass.makeRow(ctx, "🗑️", Lang.t("del_log"), Lang.t("clear_btn"), new View.OnClickListener() {
            public void onClick(View v) {
                try { new java.io.File("/sdcard/Download/SmoothPlayer_log.txt").delete(); } catch (Throwable ignored) {}
                try { java.io.File dir = ctx.getExternalFilesDir(null); if (dir != null) new java.io.File(dir, "SmoothPlayer_log.txt").delete(); } catch (Throwable ignored) {}
                d.dismiss(); showDevSettingsDialog();
            }
        }));
        card.addView(LiquidGlass.makeRow(ctx, "🔒", "Ocultar modo Desarrollador", "Salir ›", new View.OnClickListener() {
            public void onClick(View v) {
                sp.edit().putBoolean("dev_unlocked", false).apply();
                d.dismiss(); refreshUI();
            }
        }));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(ctx, 340), -2, android.view.Gravity.CENTER);
        root.addView(card, lp);
        root.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { d.dismiss(); } });
        d.setContentView(root);
        d.show();
    }


    private void showSelectPopup(Context c, String title, String[] items, int sel, final java.util.function.IntConsumer onPick) {
        final android.app.Dialog sub = new android.app.Dialog(c);
        sub.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(LiquidGlass.panelBg(20, c));
        box.setPadding(dp(c, 18), dp(c, 14), dp(c, 18), dp(c, 14));
        android.widget.TextView hdr = new android.widget.TextView(c);
        hdr.setText(title);
        hdr.setTextColor(0xFFFFFFFF);
        hdr.setTextSize(16);
        hdr.setTypeface(null, android.graphics.Typeface.BOLD);
        hdr.setPadding(dp(c, 6), dp(c, 4), dp(c, 6), dp(c, 10));
        box.addView(hdr);
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            String mark = (i == sel) ? "✓" : " ";
            box.addView(LiquidGlass.makeRow(c, mark, items[i], (i == sel) ? "●" : "", new View.OnClickListener() {
                public void onClick(View v) {
                    sub.dismiss();
                    onPick.accept(idx);
                }
            }));
        }
        sub.setContentView(box, new ViewGroup.LayoutParams(dp(c, 310), -2));
        if (sub.getWindow() != null) sub.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        sub.show();
    }
}
