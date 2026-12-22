package com.axeci.smoothplayer;

import android.content.*; import android.database.Cursor; import android.graphics.*;
import android.graphics.drawable.GradientDrawable; import android.net.Uri; import android.os.*;
import android.provider.MediaStore; import android.util.Size; import android.view.*;
import android.widget.*; import java.util.*;

public class VideoGallery extends LinearLayout {
    public interface OnVideoSelected { void onSelect(Uri uri); void onClose(); }
    private static class Item { Uri uri; String name; long dur, id; }
    private final List<Item> list = new ArrayList<>();
    private final BaseAdapter adapter;
    private final Handler h = new Handler(Looper.getMainLooper());

    public VideoGallery(final Context c, final OnVideoSelected cb) {
        super(c); setOrientation(VERTICAL); setBackgroundColor(0xEE050B14);
        int p = dp(c, 14); setPadding(p, p, p, p);

        LinearLayout top = new LinearLayout(c); top.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = new TextView(c); t.setText("Mis Videos"); t.setTextColor(0xFFFFFFFF);
        t.setTextSize(17f); t.setTypeface(null, Typeface.BOLD);
        top.addView(t, new LayoutParams(0, -2, 1f));

        Button close = new Button(c); close.setText("Cerrar"); close.setAllCaps(false);
        close.setTextColor(Color.WHITE); close.setTextSize(12f);
        GradientDrawable g = new GradientDrawable(); g.setCornerRadius(dp(c, 16));
        g.setColor(0x331E90FF); g.setStroke(dp(c, 1), 0x7787CEFA); close.setBackground(g); LiquidGlass.applyTvFocus(close, g, 16);
        close.setOnClickListener(new OnClickListener() { public void onClick(View v) { cb.onClose(); } });
        top.addView(close, new LayoutParams(-2, dp(c, 34)));
        addView(top, new LayoutParams(-1, -2));

        GridView grid = new GridView(c); grid.setNumColumns(2); grid.setItemsCanFocus(true);
        grid.setHorizontalSpacing(dp(c, 10)); grid.setVerticalSpacing(dp(c, 10));
        grid.setPadding(0, dp(c, 12), 0, 0);

        adapter = new BaseAdapter() {
            public int getCount() { return list.size(); }
            public Object getItem(int i) { return list.get(i); }
            public long getItemId(int i) { return list.get(i).id; }
            public View getView(int i, View cv, ViewGroup vg) {
                final Item it = list.get(i);
                LinearLayout card = new LinearLayout(c); card.setOrientation(VERTICAL);
                GradientDrawable bg = new GradientDrawable(); bg.setCornerRadius(dp(c, 14));
                bg.setColor(0x281E90FF); bg.setStroke(dp(c, 1), 0x5587CEFA);
                card.setBackground(bg); LiquidGlass.applyTvFocus(card, bg, 14); card.setPadding(dp(c, 6), dp(c, 6), dp(c, 6), dp(c, 8));

                final ImageView iv = new ImageView(c); iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setBackgroundColor(0xFF0A192F); card.addView(iv, new LayoutParams(-1, dp(c, 95)));

                TextView tv = new TextView(c); tv.setText(it.name); tv.setTextColor(Color.WHITE);
                tv.setTextSize(12f); tv.setMaxLines(1); tv.setPadding(dp(c, 4), dp(c, 6), dp(c, 4), 0);
                card.addView(tv);

                TextView td = new TextView(c); long s = it.dur / 1000;
                td.setText(String.format(Locale.US, "%02d:%02d", s / 60, s % 60));
                td.setTextColor(0xFF80D8FF); td.setTextSize(10f); td.setPadding(dp(c, 4), dp(c, 2), dp(c, 4), 0);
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
            h.post(new Runnable() { public void run() { list.clear(); list.addAll(tmp); adapter.notifyDataSetChanged(); } });
        }}).start();
    }

    private Bitmap getThumb(ContentResolver cr, Item it) {
        try {
            if (Build.VERSION.SDK_INT >= 29) return cr.loadThumbnail(it.uri, new Size(320, 180), null);
            return MediaStore.Video.Thumbnails.getThumbnail(cr, it.id, MediaStore.Video.Thumbnails.MINI_KIND, null);
        } catch (Exception e) { return null; }
    }
    private int dp(Context c, int v) { return (int)(v * c.getResources().getDisplayMetrics().density); }
}
