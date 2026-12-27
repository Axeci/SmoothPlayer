package com.axeci.smoothplayer;

import android.content.*; import android.database.Cursor; import android.graphics.*;
import android.graphics.drawable.GradientDrawable; import android.net.Uri; import android.os.*;
import android.provider.MediaStore; import android.util.Size; import android.view.*;
import android.widget.*; import java.util.*;

public class VideoGallery extends LinearLayout {
    public interface OnVideoSelected { void onSelect(Uri uri); void onClose(); }
    private static class Item { Uri uri; String name; long dur, id; }
    private final List<Item> list = new ArrayList<>();
    private final BaseAdapter adapter; private GridView grid;
    private final Handler h = new Handler(Looper.getMainLooper());

    public VideoGallery(final Context c, final OnVideoSelected cb) {
        super(c); setOrientation(VERTICAL); applyHomeBackdrop(c);
        int p = dp(c, 14); setPadding(p, p, p, p);

        LinearLayout top = new LinearLayout(c); top.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = new TextView(c); t.setText(Lang.t("auto_a5194d4d")); t.setTextColor(0xFFFFFFFF);
        t.setTextSize(17f); t.setTypeface(null, Typeface.BOLD);
        top.addView(t, new LayoutParams(0, -2, 1f));

        Button close = new Button(c); close.setText(Lang.t("auto_92eb39a1")); close.setAllCaps(false);
        close.setTextColor(Color.WHITE); close.setTextSize(12f);
        android.graphics.drawable.Drawable cBg = LiquidGlass.panelBg(18, c);
        close.setBackground(cBg);
        LiquidGlass.styleGlassText(close, true);
        LiquidGlass.applyTvFocus(close, cBg, 18);
        close.setOnClickListener(new OnClickListener() { public void onClick(View v) { cb.onClose(); } });
        top.addView(close, new LayoutParams(-2, dp(c, 34)));
        addView(top, new LayoutParams(-1, -2));

        grid = new GridView(c); grid.setNumColumns(2);
        grid.setHorizontalSpacing(dp(c, 10)); grid.setVerticalSpacing(dp(c, 10));
        grid.setPadding(0, dp(c, 12), 0, 0);

        if (NativeEngine.isTvProfile()) {
            android.graphics.drawable.GradientDrawable sel = new android.graphics.drawable.GradientDrawable();
            sel.setColor(0x18FFFFFF); sel.setCornerRadius(dp(c, 18)); sel.setStroke(dp(c, 3), 0xFFFFFFFF);
            grid.setSelector(sel); grid.setDrawSelectorOnTop(true); grid.setFocusable(true);
        }
        adapter = new BaseAdapter() {
            public int getCount() { return list.size(); }
            public Object getItem(int i) { return list.get(i); }
            public long getItemId(int i) { return list.get(i).id; }
            public View getView(int i, View cv, ViewGroup vg) {
                final Item it = list.get(i);
                LinearLayout card = new LinearLayout(c); card.setOrientation(VERTICAL);
                android.graphics.drawable.Drawable cardBg = LiquidGlass.panelBg(18, c);
            card.setBackground(cardBg);
            card.setFocusable(false); card.setClickable(false); card.setPadding(dp(c, 6), dp(c, 6), dp(c, 6), dp(c, 8));

                final ImageView iv = new ImageView(c); iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setBackgroundColor(0x33000000); card.addView(iv, new LayoutParams(-1, dp(c, 95)));

                TextView tv = new TextView(c); tv.setText(it.name); LiquidGlass.styleGlassText(tv, true);
                tv.setTextSize(12f); tv.setMaxLines(1); tv.setPadding(dp(c, 4), dp(c, 6), dp(c, 4), 0);
                card.addView(tv);

                TextView td = new TextView(c); long s = it.dur / 1000;
                td.setText(String.format(Locale.US, "%02d:%02d", s / 60, s % 60));
                LiquidGlass.styleGlassText(td, false); td.setTextColor(0xBFE6ECF5); td.setTextSize(10f); td.setPadding(dp(c, 4), dp(c, 2), dp(c, 4), 0);
                card.addView(td);

                new Thread(new Runnable() { public void run() {
                    final Bitmap b = getThumb(c.getContentResolver(), it);
                    if (b != null) h.post(new Runnable() { public void run() { iv.setImageBitmap(b); } });
                }}).start();
                return card;
            }
        };
        grid.setAdapter(adapter);
        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> a, View v, int i, long id) { cb.onSelect(list.get(i).uri); }
        });
        addView(grid, new LayoutParams(-1, -1));
    }

    public void reload(final Context c) {
        new Thread(new Runnable() { public void run() {
            final List<Item> tmp = new ArrayList<>();
            String[] proj = { MediaStore.Video.Media._ID, MediaStore.Video.Media.DISPLAY_NAME, MediaStore.Video.Media.DURATION };
            try (Cursor cur = c.getContentResolver().query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, proj, null, null, MediaStore.Video.Media.DATE_ADDED + " DESC")) {
                if (cur != null) {
                    while (cur.moveToNext()) {
                        Item it = new Item();
                        it.id = cur.getLong(0); it.name = cur.getString(1); it.dur = cur.getLong(2);
                        it.uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, it.id);
                        tmp.add(it);
                    }
                }
            } catch (Exception ignored) {}
            h.post(new Runnable() { public void run() { applyHomeBackdrop(c); list.clear(); list.addAll(tmp); adapter.notifyDataSetChanged(); if (NativeEngine.isTvProfile() && !list.isEmpty()) { grid.requestFocus(); grid.setSelection(0); } } });
        }}).start();
    }

    private Bitmap getThumb(ContentResolver cr, Item it) {
        try {
            if (Build.VERSION.SDK_INT >= 29) return cr.loadThumbnail(it.uri, new Size(320, 180), null);
            return MediaStore.Video.Thumbnails.getThumbnail(cr, it.id, MediaStore.Video.Thumbnails.MINI_KIND, null);
        } catch (Exception e) { return null; }
    }
    private int dp(Context c, int v) { return (int)(v * c.getResources().getDisplayMetrics().density); }

    private void applyHomeBackdrop(final Context c) {
        final Bitmap bmp = LiquidGlass.getBackdropBitmap();
        final android.graphics.drawable.Drawable glassOverlay = LiquidGlass.panelBg(0, c);
        setBackground(new android.graphics.drawable.Drawable() {
            @Override
            public void draw(Canvas canvas) {
                Rect b = getBounds();
                if (b.width() <= 0 || b.height() <= 0) return;
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                p.setColor(0xFF0A0D14);
                canvas.drawRect(b, p);
                if (bmp != null && !bmp.isRecycled()) {
                    float scale = Math.max((float) b.width() / bmp.getWidth(), (float) b.height() / bmp.getHeight());
                    float dw = bmp.getWidth() * scale;
                    float dh = bmp.getHeight() * scale;
                    float dx = b.left + (b.width() - dw) * 0.5f;
                    float dy = b.top + (b.height() - dh) * 0.5f;
                    canvas.drawBitmap(bmp, null, new RectF(dx, dy, dx + dw, dy + dh), p);
                    p.setColor(0x66080B10);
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

}
