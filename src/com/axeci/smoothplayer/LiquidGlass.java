package com.axeci.smoothplayer;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.*;
import android.widget.*;

public class LiquidGlass {
    public static GradientDrawable panelBg(float rDp, Context c) {
        float d = c.getResources().getDisplayMetrics().density;
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.parseColor("#B814171D"));
        g.setCornerRadius(rDp * d);
        g.setStroke((int)(1.2f * d), Color.parseColor("#38FFFFFF"));
        return g;
    }
    public static GradientDrawable pillBg(Context c, boolean active) {
        float d = c.getResources().getDisplayMetrics().density;
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.parseColor(active ? "#45FFFFFF" : "#22FFFFFF"));
        g.setCornerRadius(20 * d);
        g.setStroke((int)(1 * d), Color.parseColor(active ? "#75FFFFFF" : "#28FFFFFF"));
        return g;
    }
    public static void applyBlur(View v) {
        if (Build.VERSION.SDK_INT >= 31 && v != null) {
            v.setRenderEffect(RenderEffect.createBlurEffect(28f, 28f, Shader.TileMode.CLAMP));
        }
    }
    public static LinearLayout makeRow(Context c, String icon, String title, String val, View.OnClickListener l) {
        float d = c.getResources().getDisplayMetrics().density;
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding((int)(18*d), (int)(13*d), (int)(18*d), (int)(13*d));
        row.setOnClickListener(l);
        TextView ic = new TextView(c); ic.setText(icon); ic.setTextSize(17);
        ic.setTextColor(Color.WHITE); ic.setPadding(0, 0, (int)(14*d), 0);
        TextView tv = new TextView(c); tv.setText(title); tv.setTextSize(15);
        tv.setTextColor(Color.WHITE); tv.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        TextView vl = new TextView(c); vl.setText(val); vl.setTextSize(14);
        vl.setTextColor(Color.parseColor("#B0FFFFFF"));
        row.addView(ic); row.addView(tv, lp); row.addView(vl);
        return row;
    }
}