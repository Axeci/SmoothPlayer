package com.axeci.smoothplayer;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.*;
import android.widget.*;

public class LiquidGlass {
    public static final int[] ACCENTS = {
        0xFF3B82F6, // Azul
        0xFFF472B6, // Rosa Pixel
        0xFFFB923C, // Naranja
        0xFF34D399, // Esmeralda
        0xFFA78BFA, // Violeta
        0xFF94A3B8  // Neutro
    };
    public static final String[] ACCENT_NAMES = new String[]{Lang.t("acc_0"), Lang.t("acc_1"), Lang.t("acc_2"), Lang.t("acc_3"), Lang.t("acc_4"), Lang.t("acc_5")};
    public static String accentName(int idx) { String n = ACCENT_NAMES[Math.max(0, Math.min(idx, ACCENT_NAMES.length - 1))]; return Lang.t("acc_" + Math.max(0, Math.min(idx, ACCENT_NAMES.length - 1))); }

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("smooth_prefs", Context.MODE_PRIVATE);
    }

    private static Bitmap cachedWallpaperBmp = null;
    public static void setBackdropBitmap(Bitmap bmp) { cachedWallpaperBmp = bmp; }
    public static Bitmap getBackdropBitmap() { return cachedWallpaperBmp; }
    public static boolean isLiquidGlassEnabled(Context c) { return true; }
    public static boolean isLightMode(Context c) { return false; }
    public static int getAccentColor(Context c) { return 0xFFFFFFFF; }
    public static int getTextColor(Context c) { return Color.WHITE; }
    public static int getSubTextColor(Context c) { return 0xEBFFFFFF; }
    public static int getRefraction(Context c) { return prefs(c).getInt("lg_refract", 55); }
    public static int getBlurAmt(Context c) { return prefs(c).getInt("lg_blur", 60); }
    public static int getSpecular(Context c) { return prefs(c).getInt("lg_spec", 65); }
    public static int getTintAmt(Context c) { return prefs(c).getInt("lg_tint", 35); }
    public static int getRadiusDp(Context c) { return prefs(c).getInt("lg_radius", 24); }
    public static android.graphics.drawable.Drawable panelBg(final float rDp, final Context c) {
        if (isSolidMode(c)) return solidGradBg(rDp, c);
        final float d = c.getResources().getDisplayMetrics().density;
        final int refract = getRefraction(c), blur = getBlurAmt(c), spec = getSpecular(c), tint = getTintAmt(c), customR = getRadiusDp(c);
        return new android.graphics.drawable.Drawable() {
            private Bitmap patch = null; private int lw = -1, lh = -1, lb = -1;
            @Override public void draw(Canvas canvas) {
                Rect b = getBounds(); int bw = b.width(), bh = b.height();
                if (bw <= 0 || bh <= 0) return;
                float r = Math.min(((rDp >= 20f) ? customR : Math.min(rDp, customR)) * d, Math.min(bw, bh) * 0.48f);
                RectF rect = new RectF(b.left + 0.5f, b.top + 0.5f, b.right - 0.5f, b.bottom - 0.5f);
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                Path clip = new Path(); clip.addRoundRect(rect, r, r, Path.Direction.CW);
                if (cachedWallpaperBmp != null && !cachedWallpaperBmp.isRecycled()) {
                    if (patch == null || lw != bw || lh != bh || lb != blur) {
                        lw = bw; lh = bh; lb = blur;
                        try {
                            int sc = Math.max(3, 3 + (blur * 16) / 100);
                            Bitmap sub = Bitmap.createScaledBitmap(cachedWallpaperBmp, Math.max(10, bw / sc), Math.max(10, bh / sc), true);
                            patch = Bitmap.createScaledBitmap(sub, Math.max(24, bw / 3), Math.max(24, bh / 3), true);
                        } catch (Throwable ignored) {}
                    }
                    if (patch != null) {
                        int save = canvas.save(); canvas.clipPath(clip);
                        if (refract > 5) {
                            int MW = 10, MH = 10; float[] v = new float[(MW + 1) * (MH + 1) * 2];
                            double eY = 1.0 - (refract / 100.0) * 0.38, eX = 1.0 - (refract / 100.0) * 0.30;
                            int idx = 0;
                            for (int y = 0; y <= MH; y++) {
                                float dy = ((float) y / MH - 0.5f) * 2f;
                                float wy = (float) Math.signum(dy) * (float) Math.pow(Math.abs(dy), eY) * 0.5f + 0.5f;
                                for (int x = 0; x <= MW; x++) {
                                    float dx = ((float) x / MW - 0.5f) * 2f;
                                    float wx = (float) Math.signum(dx) * (float) Math.pow(Math.abs(dx), eX) * 0.5f + 0.5f;
                                    v[idx++] = rect.left + wx * bw; v[idx++] = rect.top + wy * bh;
                                }
                            }
                            canvas.drawBitmapMesh(patch, MW, MH, v, 0, null, 0, p);
                        } else canvas.drawBitmap(patch, null, rect, p);
                        canvas.restoreToCount(save);
                    }
                }
                int aD = Math.min(210, (tint * 145) / 100), aL = Math.min(140, 18 + (tint * 55) / 100);
                p.setStyle(Paint.Style.FILL);
                p.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom, new int[]{(aL << 24) | 0xFFFFFF, (aD << 24) | 0x10151E, ((aL * 3 / 4) << 24) | 0xFFFFFF}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(rect, r, r, p);
                if (spec > 5) {
                    int tA = Math.min(235, (spec * 225) / 100), bA = Math.min(180, (spec * 160) / 100);
                    RectF tg = new RectF(rect.left + 2 * d, rect.top + 1.5f * d, rect.right - 2 * d, rect.top + Math.min(bh * 0.42f, 26 * d));
                    p.setShader(new LinearGradient(0, tg.top, 0, tg.bottom, new int[]{(tA << 24) | 0xFFFFFF, ((tA / 4) << 24) | 0xFFFFFF, 0x00FFFFFF}, new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
                    canvas.drawRoundRect(tg, r * 0.9f, r * 0.9f, p);
                    RectF bg = new RectF(rect.left + 3 * d, rect.bottom - Math.min(bh * 0.30f, 18 * d), rect.right - 3 * d, rect.bottom - 1.5f * d);
                    p.setShader(new LinearGradient(0, bg.top, 0, bg.bottom, new int[]{0x00FFFFFF, ((bA / 3) << 24) | 0xFFFFFF, (bA << 24) | 0xFFFFFF}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
                    canvas.drawRoundRect(bg, r * 0.9f, r * 0.9f, p);
                }
                int rT = Math.min(255, 70 + (spec * 185) / 100), rB = Math.min(240, 50 + (spec * 165) / 100);
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth((1.1f + (spec / 100f) * 0.9f) * d);
                p.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom, new int[]{(rT << 24) | 0xFFFFFF, 0x45FFFFFF, (rB << 24) | 0xFFFFFF}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(rect, r, r, p);
            }
            @Override public void setAlpha(int a) {}
            @Override public void setColorFilter(ColorFilter cf) {}
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }
    public static android.graphics.drawable.Drawable pillBg(Context c, boolean active) { return panelBg(24f, c); }
    public static void applyBlur(View v) {}
    public static void applyTvFocus(final View v, final android.graphics.drawable.Drawable normalBg, final float rDp) {
        if (v == null) return;
        final Context c = v.getContext();
        final float d = c.getResources().getDisplayMetrics().density;
        if (!NativeEngine.isTvProfile()) return; v.setFocusable(true);
        v.setFocusableInTouchMode(false);
        v.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            public void onFocusChange(View view, boolean hasFocus) {
                view.setScaleX(hasFocus ? 1.03f : 1.0f);
                view.setScaleY(hasFocus ? 1.03f : 1.0f);
                if (android.os.Build.VERSION.SDK_INT >= 23) {
                    if (hasFocus) {
                        GradientDrawable fg = new GradientDrawable();
                        fg.setColor(0x00000000);
                        fg.setCornerRadius(rDp * d);
                        fg.setStroke((int)(3f * d), 0xFFFFFFFF);
                        view.setForeground(fg);
                    } else {
                        view.setForeground(null);
                    }
                }
            }
        });
    }

    public static LinearLayout makeRow(Context c, String icon, String title, String val, View.OnClickListener l) {
        float d = c.getResources().getDisplayMetrics().density;
        int mainTxt = getTextColor(c);
        int subTxt = getSubTextColor(c);
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding((int)(16*d), (int)(12*d), (int)(16*d), (int)(12*d));
        applyTvFocus(row, null, 12);
        row.setOnClickListener(l);

        TextView ic = new TextView(c); ic.setText(icon); ic.setTextSize(16);
        ic.setTextColor(mainTxt); ic.setPadding(0, 0, (int)(12*d), 0);

        TextView tv = new TextView(c); tv.setText(title); tv.setTextSize(14.5f);
        tv.setTextColor(mainTxt); tv.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);

        TextView vl = new TextView(c); vl.setText(val); vl.setTextSize(13.5f);
        vl.setTextColor(subTxt);

        row.addView(ic); row.addView(tv, lp); row.addView(vl);
        return row;
    }

    public static void styleModernSlider(android.widget.SeekBar sb, android.content.Context ctx) {
        if (sb == null || ctx == null) return;
        float d = ctx.getResources().getDisplayMetrics().density;
        int trackH = Math.round(14 * d);
        int thumbW = Math.round(4 * d);
        int thumbH = Math.round(30 * d);
        int rTrack = Math.round(7 * d);

        // Fondo inactivo (capsula gris/translucida)
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(0x38FFFFFF);
        bg.setCornerRadius(rTrack);

        // Progreso activo (capsula blanca redondeada)
        android.graphics.drawable.GradientDrawable progShape = new android.graphics.drawable.GradientDrawable();
        progShape.setColor(0xFFFFFFFF);
        progShape.setCornerRadius(rTrack);
        android.graphics.drawable.ClipDrawable prog = new android.graphics.drawable.ClipDrawable(
            progShape, android.view.Gravity.START, android.graphics.drawable.ClipDrawable.HORIZONTAL
        );

        android.graphics.drawable.LayerDrawable layers = new android.graphics.drawable.LayerDrawable(
            new android.graphics.drawable.Drawable[]{bg, prog}
        );
        layers.setId(0, android.R.id.background);
        layers.setId(1, android.R.id.progress);

        // Pulgar vertical blanco tipo pildora (normal y ampliado con foco D-Pad)
        final android.graphics.drawable.GradientDrawable thumbNormal = new android.graphics.drawable.GradientDrawable();
        thumbNormal.setColor(0xFFFFFFFF);
        thumbNormal.setSize(thumbW, thumbH);
        thumbNormal.setCornerRadius(thumbW / 2f);

        final int focusW = Math.round(7 * d);
        final int focusH = Math.round(38 * d);
        final android.graphics.drawable.GradientDrawable thumbFocused = new android.graphics.drawable.GradientDrawable();
        thumbFocused.setColor(0xFFFFFFFF);
        thumbFocused.setStroke(Math.round(1.5f * d), 0x8838BDF8);
        thumbFocused.setSize(focusW, focusH);
        thumbFocused.setCornerRadius(focusW / 2f);

        sb.setProgressDrawable(layers);
        sb.setThumb(sb.hasFocus() ? thumbFocused : thumbNormal);
        sb.setOnFocusChangeListener(new android.view.View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(android.view.View v, boolean hasFocus) {
                sb.setThumb(hasFocus ? thumbFocused : thumbNormal);
                sb.invalidate();
            }
        });
        sb.setThumbOffset(Math.round(2 * d));
        sb.setSplitTrack(true);
        sb.setPadding(Math.round(6 * d), Math.round(8 * d), Math.round(6 * d), Math.round(8 * d));
        try {
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                sb.setMaxHeight(trackH);
                sb.setMinHeight(trackH);
            }
        } catch (Throwable ignored) {}
    }


    public static void enableTvFocus(final android.view.View v, final android.content.Context ctx) {
        if (v == null || ctx == null) return;
        v.setFocusable(true);
        v.setFocusableInTouchMode(true);
        if (v.getId() == android.view.View.NO_ID) {
            v.setId(android.view.View.generateViewId());
        }
        final android.graphics.drawable.Drawable origBg = v.getBackground();
        v.setOnFocusChangeListener(new android.view.View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(android.view.View view, boolean hasFocus) {
                view.animate().scaleX(hasFocus ? 1.07f : 1.0f).scaleY(hasFocus ? 1.07f : 1.0f).setDuration(110).start();
                if (hasFocus) {
                    float d = ctx.getResources().getDisplayMetrics().density;
                    android.graphics.drawable.GradientDrawable ring = new android.graphics.drawable.GradientDrawable();
                    ring.setColor(0x44FFFFFF);
                    ring.setCornerRadius(18 * d);
                    ring.setStroke(Math.round(2.5f * d), 0xFFFFFFFF);
                    view.setBackground(ring);
                } else {
                    view.setBackground(origBg);
                }
            }
        });
    }


    public static void styleGlassText(TextView tv, boolean isTitle) {
        if (tv == null) return;
        tv.setTypeface(android.graphics.Typeface.create("sans-serif-medium", isTitle ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL));
        tv.setTextColor(isTitle ? 0xF5FFFFFF : 0xE6F2F6FA);
        tv.setLetterSpacing(isTitle ? 0.01f : 0.015f);
        tv.setShadowLayer(3.5f, 0f, 1.5f, 0x55000000);
    }


    public static void applyBackdrop(final View v) {
        if (v == null) return;
        final Context c = v.getContext();
        final Bitmap bmp = getBackdropBitmap();
        final android.graphics.drawable.Drawable glassOverlay = panelBg(0, c);
        v.setBackground(new android.graphics.drawable.Drawable() {
            @Override
            public void draw(Canvas canvas) {
                Rect b = getBounds();
                if (b.width() <= 0 || b.height() <= 0) return;
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                p.setColor(0xFF0A0D14);
                canvas.drawRect(b, p);
                if (bmp != null && !bmp.isRecycled()) {
                    float scale = Math.max((float) b.width() / bmp.getWidth(), (float) b.height() / bmp.getHeight());
                    float dw = bmp.getWidth() * scale, dh = bmp.getHeight() * scale;
                    canvas.drawBitmap(bmp, null, new RectF(b.left + (b.width() - dw) * 0.5f, b.top + (b.height() - dh) * 0.5f, b.left + (b.width() + dw) * 0.5f, b.top + (b.height() + dh) * 0.5f), p);
                    p.setColor(0x55080B10);
                    canvas.drawRect(b, p);
                }
                glassOverlay.setBounds(b);
                glassOverlay.draw(canvas);
            }
            @Override public void setAlpha(int a) {}
            @Override public void setColorFilter(ColorFilter cf) {}
            @Override public int getOpacity() { return PixelFormat.OPAQUE; }
        });
    }


    public static android.graphics.drawable.Drawable panelBgTinted(final float rDp, final Context c, final int tintRgb) {
        final android.graphics.drawable.Drawable base = panelBg(rDp, c);
        final float d = c.getResources().getDisplayMetrics().density;
        final int customR = getRadiusDp(c);
        final int tint = getTintAmt(c);
        final int spec = getSpecular(c);
        return new android.graphics.drawable.Drawable() {
            @Override
            public void draw(Canvas canvas) {
                base.setBounds(getBounds());
                base.draw(canvas);
                Rect b = getBounds();
                if (b.width() <= 0 || b.height() <= 0) return;
                float baseR = (rDp >= 20f) ? customR : Math.min(rDp, customR);
                float r = Math.min(baseR * d, Math.min(b.width(), b.height()) * 0.48f);
                RectF rect = new RectF(b.left + 0.5f, b.top + 0.5f, b.right - 0.5f, b.bottom - 0.5f);
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                int aFill = Math.min(185, 55 + (tint * 95) / 100);
                p.setStyle(Paint.Style.FILL);
                p.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                    new int[]{(aFill << 24) | (tintRgb & 0x00FFFFFF), (Math.min(210, aFill + 25) << 24) | 0x240911, ((aFill * 3 / 4) << 24) | (tintRgb & 0x00FFFFFF)},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(rect, r, r, p);
                int aRim = Math.min(220, 75 + (spec * 120) / 100);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.3f * d);
                p.setColor((aRim << 24) | 0xFF7A96);
                canvas.drawRoundRect(rect, r, r, p);
            }
            @Override public void setAlpha(int a) {}
            @Override public void setColorFilter(ColorFilter cf) {}
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }


    public static boolean isSolidMode(Context c) { return prefs(c).getBoolean("solid_mode_on", false); }
    public static boolean isGradientOn(Context c) { return prefs(c).getBoolean("solid_grad_on", true); }
    public static int getGradStart(Context c) { return prefs(c).getInt("solid_c1", 0xFFF2ECEC); }
    public static int getGradEnd(Context c) { return prefs(c).getInt("solid_c2", 0xFFC519E3); }
    public static int getGradAngle(Context c) { return prefs(c).getInt("solid_angle", 129); }
    public static int getSolidAlpha(Context c) { return prefs(c).getInt("solid_alpha", 100); }

    public static android.graphics.drawable.Drawable solidGradBg(final float rDp, final Context c) {
        final float d = c.getResources().getDisplayMetrics().density;
        final int customR = getRadiusDp(c);
        final boolean grad = isGradientOn(c);
        final int c1 = getGradStart(c);
        final int c2 = getGradEnd(c);
        final int deg = getGradAngle(c);
        final int alphaPct = getSolidAlpha(c);
        return new android.graphics.drawable.Drawable() {
            @Override
            public void draw(Canvas canvas) {
                Rect b = getBounds();
                int bw = b.width(), bh = b.height();
                if (bw <= 0 || bh <= 0) return;
                float baseR = (rDp >= 20f) ? customR : Math.min(rDp, customR);
                float r = Math.min(baseR * d, Math.min(bw, bh) * 0.48f);
                RectF rect = new RectF(b.left, b.top, b.right, b.bottom);
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setStyle(Paint.Style.FILL);
                if (grad) {
                    double rad = Math.toRadians(deg);
                    float cx = rect.centerX(), cy = rect.centerY();
                    float len = (float) Math.hypot(bw, bh) * 0.5f;
                    float dx = (float) Math.cos(rad) * len;
                    float dy = (float) Math.sin(rad) * len;
                    int a = Math.round((alphaPct * 255f) / 100f);
                    int ac1 = (a << 24) | (c1 & 0x00FFFFFF);
                    int ac2 = (a << 24) | (c2 & 0x00FFFFFF);
                    p.setShader(new LinearGradient(cx - dx, cy - dy, cx + dx, cy + dy, ac1, ac2, Shader.TileMode.CLAMP));
                } else {
                    int a = Math.round((alphaPct * 255f) / 100f);
                    p.setColor((a << 24) | (c1 & 0x00FFFFFF));
                }
                canvas.drawRoundRect(rect, r, r, p);
                p.setShader(null);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1f * d);
                p.setColor(0x28FFFFFF);
                canvas.drawRoundRect(rect, r, r, p);
            }
            @Override public void setAlpha(int a) {}
            @Override public void setColorFilter(ColorFilter cf) {}
            @Override public int getOpacity() { return PixelFormat.OPAQUE; }
        };
    }


    public static void styleYoutubeSlider(android.widget.SeekBar sb, Context c) {
        float d = c.getResources().getDisplayMetrics().density;
        int h = Math.max(2, (int)(2.5f * d));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(0x4DFFFFFF);
        bg.setCornerRadius(h);
        android.graphics.drawable.GradientDrawable sec = new android.graphics.drawable.GradientDrawable();
        sec.setColor(0x77FFFFFF);
        sec.setCornerRadius(h);
        android.graphics.drawable.ClipDrawable secClip = new android.graphics.drawable.ClipDrawable(sec, android.view.Gravity.LEFT, android.graphics.drawable.ClipDrawable.HORIZONTAL);
        android.graphics.drawable.GradientDrawable prog = new android.graphics.drawable.GradientDrawable();
        prog.setColor(0xFFFF0033);
        prog.setCornerRadius(h);
        android.graphics.drawable.ClipDrawable progClip = new android.graphics.drawable.ClipDrawable(prog, android.view.Gravity.LEFT, android.graphics.drawable.ClipDrawable.HORIZONTAL);
        android.graphics.drawable.LayerDrawable ld = new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{bg, secClip, progClip});
        ld.setId(0, android.R.id.background);
        ld.setId(1, android.R.id.secondaryProgress);
        ld.setId(2, android.R.id.progress);
        sb.setProgressDrawable(ld);
        int sz = (int)(13 * d);
        android.graphics.drawable.GradientDrawable thumb = new android.graphics.drawable.GradientDrawable();
        thumb.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        thumb.setColor(0xFFFF0033);
        thumb.setSize(sz, sz);
        sb.setThumb(thumb);
        sb.setThumbOffset(sz / 2);
        sb.setPadding((int)(6 * d), (int)(8 * d), (int)(6 * d), (int)(8 * d));
        if (android.os.Build.VERSION.SDK_INT >= 21) sb.setSplitTrack(false);
        sb.setMaxHeight(h);
        if (android.os.Build.VERSION.SDK_INT >= 29) sb.setMinHeight(h);
    }
}
