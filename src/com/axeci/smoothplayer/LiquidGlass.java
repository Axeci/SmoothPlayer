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
    public static final String[] ACCENT_NAMES = new String[]{"Rosa Pixel", "Azul Cielo", "Verde Esmeralda", "Naranja Solar", "Morado Neón", "Blanco Cristal"};
    public static String accentName(int idx) { String n = ACCENT_NAMES[Math.max(0, Math.min(idx, ACCENT_NAMES.length - 1))]; return Lang.t("acc_" + Math.max(0, Math.min(idx, ACCENT_NAMES.length - 1))); }

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("smooth_prefs", Context.MODE_PRIVATE);
    }

    private static Bitmap cachedWallpaperBmp = null;
    public static void setBackdropBitmap(Bitmap bmp) { cachedWallpaperBmp = bmp; }
    public static int getGlassStyle(Context c) { return prefs(c).getInt("ios_glass_style", 1); }
    public static boolean isLiquidGlassEnabled(Context c) { return true; }
    public static boolean isLightMode(Context c) { return false; }
    public static int getAccentColor(Context c) { return 0xFFFFFFFF; }
    public static int getTextColor(Context c) { return Color.WHITE; }
    public static int getSubTextColor(Context c) { return 0xEBFFFFFF; }

    public static android.graphics.drawable.Drawable panelBg(final float rDp, final Context c) {
        final float d = c.getResources().getDisplayMetrics().density;
        final int style = getGlassStyle(c);
        return new android.graphics.drawable.Drawable() {
            private Bitmap patch = null;
            private int lw = -1, lh = -1, ls = -1;
            @Override
            public void draw(Canvas canvas) {
                Rect b = getBounds();
                int bw = b.width(), bh = b.height();
                if (bw <= 0 || bh <= 0) return;
                float r = (style == 1) ? Math.min(Math.max(rDp * d, 30f * d), bh * 0.48f) : (rDp * d);
                RectF rect = new RectF(b.left + 0.5f, b.top + 0.5f, b.right - 0.5f, b.bottom - 0.5f);
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                Path clip = new Path();
                clip.addRoundRect(rect, r, r, Path.Direction.CW);
                if (cachedWallpaperBmp != null && !cachedWallpaperBmp.isRecycled()) {
                    if (patch == null || lw != bw || lh != bh || ls != style) {
                        lw = bw; lh = bh; ls = style;
                        try {
                            int sc = (style == 0) ? 14 : 5;
                            Bitmap sub = Bitmap.createScaledBitmap(cachedWallpaperBmp, Math.max(12, bw / sc), Math.max(12, bh / sc), true);
                            patch = Bitmap.createScaledBitmap(sub, Math.max(24, bw / 3), Math.max(24, bh / 3), true);
                        } catch (Throwable ignored) {}
                    }
                    if (patch != null) {
                        int save = canvas.save();
                        canvas.clipPath(clip);
                        if (style == 1) {
                            int MW = 10, MH = 10;
                            float[] v = new float[(MW + 1) * (MH + 1) * 2];
                            int idx = 0;
                            for (int y = 0; y <= MH; y++) {
                                float dy = ((float) y / MH - 0.5f) * 2f;
                                float wy = (float) Math.signum(dy) * (float) Math.pow(Math.abs(dy), 0.70) * 0.5f + 0.5f;
                                for (int x = 0; x <= MW; x++) {
                                    float dx = ((float) x / MW - 0.5f) * 2f;
                                    float wx = (float) Math.signum(dx) * (float) Math.pow(Math.abs(dx), 0.76) * 0.5f + 0.5f;
                                    v[idx++] = rect.left + wx * bw;
                                    v[idx++] = rect.top + wy * bh;
                                }
                            }
                            canvas.drawBitmapMesh(patch, MW, MH, v, 0, null, 0, p);
                        } else {
                            canvas.drawBitmap(patch, null, rect, p);
                        }
                        canvas.restoreToCount(save);
                    }
                }
                if (style == 1) {
                    p.setStyle(Paint.Style.FILL);
                    p.setShader(new LinearGradient(0, rect.top, 0, rect.bottom,
                        new int[]{0x55000000, 0x08FFFFFF, 0x05FFFFFF, 0x5C000000},
                        new float[]{0f, 0.22f, 0.78f, 1f}, Shader.TileMode.CLAMP));
                    canvas.drawRoundRect(rect, r, r, p);
                    RectF tg = new RectF(rect.left + 2 * d, rect.top + 1.5f * d, rect.right - 2 * d, rect.top + Math.min(bh * 0.44f, 28 * d));
                    p.setShader(new LinearGradient(0, tg.top, 0, tg.bottom,
                        new int[]{0xD4FFFFFF, 0x3DFFFFFF, 0x00FFFFFF}, new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP));
                    canvas.drawRoundRect(tg, r * 0.92f, r * 0.92f, p);
                    RectF bg = new RectF(rect.left + 3 * d, rect.bottom - Math.min(bh * 0.34f, 22 * d), rect.right - 3 * d, rect.bottom - 1.5f * d);
                    p.setShader(new LinearGradient(0, bg.top, 0, bg.bottom,
                        new int[]{0x00FFFFFF, 0x30FFFFFF, 0xA6FFFFFF}, new float[]{0f, 0.50f, 1f}, Shader.TileMode.CLAMP));
                    canvas.drawRoundRect(bg, r * 0.90f, r * 0.90f, p);
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(2.0f * d);
                    p.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                        new int[]{0xFFFFFFFF, 0x70FFFFFF, 0xEBFFFFFF}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
                    canvas.drawRoundRect(rect, r, r, p);
                } else {
                    p.setStyle(Paint.Style.FILL);
                    p.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                        new int[]{0x38FFFFFF, 0x2410151E, 0x2EFFFFFF}, new float[]{0f, 0.50f, 1f}, Shader.TileMode.CLAMP));
                    canvas.drawRoundRect(rect, r, r, p);
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(1.2f * d);
                    p.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                        new int[]{0xBDFFFFFF, 0x45FFFFFF, 0x8FFFFFFF}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
                    canvas.drawRoundRect(rect, r, r, p);
                }
            }
            @Override public void setAlpha(int a) {}
            @Override public void setColorFilter(ColorFilter cf) {}
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }

    public static android.graphics.drawable.Drawable pillBg(Context c, boolean active) { return panelBg(26f, c); }
    public static void applyBlur(View v) {}
    public static void applyTvFocus(final View v, final android.graphics.drawable.Drawable normalBg, final float rDp) {
        if (v == null) return;
        final Context c = v.getContext();
        final float d = c.getResources().getDisplayMetrics().density;
        v.setFocusable(true);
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

}
