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

    public static boolean isLightMode(Context c) {
        return prefs(c).getBoolean("glass_light", false);
    }

    public static int getAccentColor(Context c) {
        int idx = prefs(c).getInt("glass_accent_idx", 0);
        return ACCENTS[Math.max(0, Math.min(ACCENTS.length - 1, idx))];
    }

    public static int getTextColor(Context c) {
        return isLightMode(c) ? 0xFF111827 : Color.WHITE;
    }

    public static int getSubTextColor(Context c) {
        return isLightMode(c) ? 0xFF374151 : 0xB0FFFFFF;
    }

    public static GradientDrawable panelBg(float rDp, Context c) {
        float d = c.getResources().getDisplayMetrics().density;
        boolean light = isLightMode(c);
        int acc = getAccentColor(c);
        int r = Color.red(acc), g = Color.green(acc), b = Color.blue(acc);
        int fill = light
            ? Color.argb(218, Math.min(255, 225 + r / 9), Math.min(255, 228 + g / 9), Math.min(255, 232 + b / 9))
            : Color.argb(190, 18 + r / 12, 20 + g / 12, 26 + b / 12);
        int stroke = light ? Color.argb(120, r, g, b) : Color.argb(95, Math.min(255, 160 + r / 3), Math.min(255, 160 + g / 3), Math.min(255, 160 + b / 3));
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fill);
        gd.setCornerRadius(rDp * d);
        gd.setStroke((int)(1.3f * d), stroke);
        return gd;
    }

    public static GradientDrawable pillBg(Context c, boolean active) {
        float d = c.getResources().getDisplayMetrics().density;
        boolean light = isLightMode(c);
        int acc = getAccentColor(c);
        GradientDrawable g = new GradientDrawable();
        if (active) {
            g.setColor(Color.argb(185, Color.red(acc), Color.green(acc), Color.blue(acc)));
            g.setStroke((int)(1.2f * d), Color.WHITE);
        } else {
            g.setColor(light ? 0x33000000 : 0x26FFFFFF);
            g.setStroke((int)(1f * d), light ? 0x44000000 : 0x30FFFFFF);
        }
        g.setCornerRadius(20 * d);
        return g;
    }

    public static void applyBlur(View v) {
        if (Build.VERSION.SDK_INT >= 31 && v != null) {
            v.setRenderEffect(RenderEffect.createBlurEffect(28f, 28f, Shader.TileMode.CLAMP));
        }
    }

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

}
