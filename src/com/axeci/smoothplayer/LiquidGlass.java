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

    public static int getGlassStyle(Context c) {
        return prefs(c).getInt("ios_glass_style", 0); // 0 = Esmerilado (Img 1), 1 = Lente 3D (Img 2)
    }

    public static boolean isLiquidGlassEnabled(Context c) {
        return true;
    }

    public static boolean isLightMode(Context c) {
        return false;
    }

    public static int getAccentColor(Context c) {
        return 0xFFFFFFFF;
    }

    public static int getTextColor(Context c) {
        return Color.WHITE;
    }

    public static int getSubTextColor(Context c) {
        return 0xD9FFFFFF;
    }

    public static android.graphics.drawable.Drawable panelBg(float rDp, Context c) {
        float d = c.getResources().getDisplayMetrics().density;
        int style = getGlassStyle(c);

        if (style == 1) {
            // ESTILO 2 (Imagen 2): Lente 3D transparente con bisel especular grueso curvo
            float r = Math.max(rDp, 26f) * d;

            // Sombra interna suave superior/inferior para volumen de lente gruesa
            GradientDrawable innerDepth = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x4D000000, 0x10FFFFFF, 0x12FFFFFF, 0x52000000}
            );
            innerDepth.setCornerRadius(r);

            // Reflejo especular brillante superior e inferior tipo gota de vidrio
            GradientDrawable specularHighlight = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x8CFFFFFF, 0x14FFFFFF, 0x05FFFFFF, 0x6EFFFFFF}
            );
            specularHighlight.setCornerRadius(r);

            // Borde exterior blanco luminoso nitido
            GradientDrawable outerRim = new GradientDrawable();
            outerRim.setColor(0x00000000);
            outerRim.setCornerRadius(r);
            outerRim.setStroke(Math.round(1.8f * d), 0xE6FFFFFF);

            android.graphics.drawable.LayerDrawable layer = new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{innerDepth, specularHighlight, outerRim}
            );
            int inset = Math.round(1.5f * d);
            layer.setLayerInset(1, inset, inset, inset, inset);
            return layer;
        } else {
            // ESTILO 1 (Imagen 1): Cristal esmerilado neutro translucido con borde fino y limpio
            float r = rDp * d;

            GradientDrawable frostedBody = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x38FFFFFF, 0x26FFFFFF, 0x2EFFFFFF}
            );
            frostedBody.setCornerRadius(r);

            GradientDrawable tintBase = new GradientDrawable();
            tintBase.setColor(0x3610151C);
            tintBase.setCornerRadius(r);
            tintBase.setStroke(Math.round(1.1f * d), 0x6EFFFFFF);

            android.graphics.drawable.LayerDrawable layer = new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{tintBase, frostedBody}
            );
            int inset = Math.round(1f * d);
            layer.setLayerInset(1, inset, inset, inset, inset);
            return layer;
        }
    }

    public static android.graphics.drawable.Drawable pillBg(Context c, boolean active) {
        float d = c.getResources().getDisplayMetrics().density;
        int style = getGlassStyle(c);
        float r = 24 * d;

        if (style == 1) {
            GradientDrawable base = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                active ? new int[]{0x7AFFFFFF, 0x26FFFFFF, 0x66FFFFFF} : new int[]{0x4DFFFFFF, 0x12FFFFFF, 0x3DFFFFFF}
            );
            base.setCornerRadius(r);
            base.setStroke(Math.round((active ? 1.8f : 1.3f) * d), active ? 0xF2FFFFFF : 0xB8FFFFFF);
            return base;
        } else {
            GradientDrawable g = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                active ? new int[]{0x52FFFFFF, 0x36FFFFFF} : new int[]{0x2CFFFFFF, 0x1EFFFFFF}
            );
            g.setCornerRadius(r);
            g.setStroke(Math.round(1.1f * d), active ? 0xB8FFFFFF : 0x5CFFFFFF);
            return g;
        }
    }

    public static void applyBlur(View v) {
        if (Build.VERSION.SDK_INT >= 31 && v != null) {
            int style = getGlassStyle(v.getContext());
            float radius = (style == 1) ? 14f : 32f;
            v.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP));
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
