package com.axeci.smoothplayer;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.AudioManager;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.net.Uri;
import android.opengl.GLSurfaceView;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.*;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
    private boolean orientApplied = false;
    private long lastSeekMs = 0;
    private TextView btnRotate;
    private int rotState = 0;
    private GLSurfaceView glView;
    private VideoRenderer renderer;
    private ExoEngine engine;
    private VideoGallery gallery;
    private YouTubeBrowser ytBrowser;
    private WebSnifferBrowser webSniffer;
    private HomeDashboard homeDashboard;
    private RelativeLayout hud;
    private SeekBar seekBar;
        private TextView txtGesture;
    private int seekAccum = 0;
    private long lastTapTime = 0;
    private boolean lastTapRight = false;
    private final Runnable hideGesture = new Runnable() { public void run() { seekAccum = 0; if (txtGesture != null) txtGesture.setVisibility(View.GONE); } };
    private TextView txtTime, txtFps, txtSubs, btnPlay, btnRew, btnFwd, btnYt, btnMode, btnTracks, btnQuality;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean visible = true, showStats = false, isLand = false, dragging = false, autoResume = false, ytFromPlayer = false;
    private boolean stFps = true, stDrop = true, stRes = true, stCodec = true, stBitrate = false, stMode = false;
    private final float[] fpsHistory = new float[22];
    private int fpsHistIdx = 0;
    private int scaleMode = 0, curMode = 0, curQuality = 0;
    private List<String> qLabels = new ArrayList<>(), qVideo = new ArrayList<>();

        private void applyOrientationPrefs() {
        android.content.SharedPreferences sp = LiquidGlass.prefs(this);
        boolean autoRot = sp.getBoolean("player_auto_rot", false);
        int defRot = sp.getInt("player_def_rot", 0);
        if (autoRot) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR);
        } else if (defRot == 1) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
            if (glView != null) glView.postDelayed(new Runnable() { public void run() { applyScreenScale(1); } }, 150);
        } else if (defRot == 2) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE);
            if (glView != null) glView.postDelayed(new Runnable() { public void run() { applyScreenScale(1); } }, 150);
        } else if (defRot == 3) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
            if (glView != null) glView.postDelayed(new Runnable() { public void run() { applyScreenScale(0); } }, 150);
        } else {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_USER);
        }
    }

    private void applySavedPreferences() {
        android.content.SharedPreferences sp = LiquidGlass.prefs(this);
        curMode = Math.min(2, sp.getInt("def_fg", 0));
        renderer.setMode(curMode);
        renderer.setLsfgMult(sp.getInt("def_gen_mult", 2));
        renderer.setReconMode(Math.min(2, sp.getInt("def_nedi", 0)));
        renderer.setColorParams(sp.getFloat("col_c", 1.0f), sp.getFloat("col_s", 1.0f), sp.getFloat("col_sh", 0.0f));
        
        showStats = sp.getBoolean("def_fps", false);
        stFps = sp.getBoolean("st_fps", true);
        stDrop = sp.getBoolean("st_drop", true);
        stRes = sp.getBoolean("st_res", true);
        stCodec = sp.getBoolean("st_codec", true);
        stBitrate = sp.getBoolean("st_bitrate", false);
        stMode = sp.getBoolean("st_mode", false);
        int tf = sp.getInt("memc_target_fps", 120); renderer.setMemcTargetFps(tf); if (curMode == 4) applyDisplayRefreshRate(tf);
        if (txtFps != null) txtFps.setVisibility(showStats ? View.VISIBLE : View.GONE);
        int txtCol = LiquidGlass.getTextColor(this);
        if (btnYt != null) { btnYt.setBackground(LiquidGlass.panelBg(22, this)); btnYt.setTextColor(txtCol); }
        if (btnMode != null) { btnMode.setBackground(LiquidGlass.panelBg(22, this)); btnMode.setTextColor(txtCol); }
        if (btnQuality != null) { btnQuality.setBackground(LiquidGlass.panelBg(22, this)); btnQuality.setTextColor(txtCol); }
        if (btnTracks != null) { btnTracks.setBackground(LiquidGlass.panelBg(22, this)); btnTracks.setTextColor(txtCol); }
    }
    private GradientDrawable pillBgDynamic() {
        GradientDrawable g = new GradientDrawable();
        g.setColor(LiquidGlass.isLightMode(this) ? 0xCCFFFFFF : 0x99161922);
        g.setCornerRadius(dp(16));
        g.setStroke(dp(1), 0x33FFFFFF);
        return g;
    }
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingIntent(intent);
    }

    private void handleIncomingIntent(Intent intent) {
        if (intent == null) return;
        Uri data = intent.getData();
        if (data == null && intent.hasExtra(Intent.EXTRA_STREAM)) {
            Object st = intent.getExtras().get(Intent.EXTRA_STREAM);
            if (st instanceof Uri) data = (Uri) st;
            else if (st instanceof String) data = Uri.parse((String) st);
        }
        if (data == null && intent.hasExtra(Intent.EXTRA_TEXT)) {
            String txt = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (txt != null && txt.trim().startsWith("http")) data = Uri.parse(txt.trim());
        }
        if (data == null) return;

        if (homeDashboard != null) homeDashboard.setVisibility(View.GONE);
        if (ytBrowser != null) ytBrowser.setVisibility(View.GONE);
        if (webSniffer != null) webSniffer.setVisibility(View.GONE);
        if (gallery != null) gallery.setVisibility(View.GONE);
        if (txtSubs != null) txtSubs.setVisibility(View.GONE);
        boolean isTv = getPackageManager().hasSystemFeature("android.software.leanback");
        if (!isTv) 
        visible = true;
        if (hud != null) hud.setVisibility(View.VISIBLE);
        resetHudTimer();
        qLabels.clear();
        if (btnQuality != null) btnQuality.setVisibility(View.GONE);

        List<Uri> extSubs = new ArrayList<>();
        try {
            String[] keys = {"subs", "subtitles", "subtitles_location", "subtitle"};
            for (String k : keys) {
                if (!intent.hasExtra(k)) continue;
                Object val = intent.getExtras().get(k);
                if (val instanceof Uri) extSubs.add((Uri) val);
                else if (val instanceof String && !((String) val).isEmpty()) extSubs.add(Uri.parse((String) val));
                else if (val instanceof Uri[]) {
                    for (Uri u : (Uri[]) val) if (u != null) extSubs.add(u);
                } else if (val instanceof ArrayList) {
                    for (Object o : (ArrayList<?>) val) {
                        if (o instanceof Uri) extSubs.add((Uri) o);
                        else if (o instanceof String && !((String) o).isEmpty()) extSubs.add(Uri.parse((String) o));
                    }
                }
            }
        } catch (Throwable ignored) {}

        String ref = intent.getStringExtra("referer");
        if (ref == null) ref = intent.getStringExtra("Referer");
        autoResume = true;
        applyOrientationPrefs(); LogHelper.log(MainActivity.this, "Play nuevo: engine.playUrlWithHeadersAndSubs"); if (glView != null) { glView.setVisibility(View.VISIBLE); glView.setFocusable(true); } if (renderer != null) renderer.resetVideo(); engine.playUrlWithHeadersAndSubs(data, ref, extSubs);
        if (btnPlay != null) btnPlay.setText("❚❚");
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == 901 && res == RESULT_OK && data != null && data.getData() != null) {
            android.net.Uri u = data.getData();
            String mime = getContentResolver().getType(u);
            boolean isVid = (mime != null && mime.startsWith("video/")) || u.toString().toLowerCase().matches(".*\\.(mp4|mkv|webm|mov|avi).*");
            String finalPath = u.toString();
            try {
                java.io.InputStream in = getContentResolver().openInputStream(u);
                if (in != null) {
                    java.io.File dst = new java.io.File(getFilesDir(), isVid ? "home_wall.mp4" : "home_wall.jpg");
                    java.io.FileOutputStream out = new java.io.FileOutputStream(dst);
                    byte[] buf = new byte[16384]; int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    out.close(); in.close();
                    finalPath = android.net.Uri.fromFile(dst).toString();
                }
            } catch (Throwable ignored) {}
            LiquidGlass.prefs(this).edit().putString("home_wallpaper", finalPath).putBoolean("home_wall_is_video", isVid).apply();
            if (homeDashboard != null) { homeDashboard.refreshUI(); homeDashboard.showSettingsDialog(); }
        }
    }

    private int dp(int v) { return (int)(v * getResources().getDisplayMetrics().density); }

    private android.graphics.drawable.Drawable circleBg() {
        return LiquidGlass.panelBg(32, this);
    }

    private TextView pillBtn(String t) {
        TextView b = new TextView(this);
        b.setText(t);
        b.setTextSize(12f);
        LiquidGlass.styleGlassText(b, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(14), 0, dp(14), 0);
        android.graphics.drawable.Drawable bg = LiquidGlass.panelBg(22, this);
        b.setBackground(bg);
        LiquidGlass.applyTvFocus(b, bg, 22);
        return b;
    }

    private void styleWhiteSeekBar(SeekBar sb) {
        GradientDrawable bg = new GradientDrawable(); bg.setColor(0x44FFFFFF); bg.setCornerRadius(dp(2));
        GradientDrawable fg = new GradientDrawable(); fg.setColor(0xFFFFFFFF); fg.setCornerRadius(dp(2));
        ClipDrawable clip = new ClipDrawable(fg, Gravity.LEFT, ClipDrawable.HORIZONTAL);
        LayerDrawable ld = new LayerDrawable(new Drawable[]{bg, clip});
        ld.setId(0, android.R.id.background); ld.setId(1, android.R.id.progress);
        
        GradientDrawable thumb = new GradientDrawable(); thumb.setShape(GradientDrawable.OVAL);
        thumb.setColor(Color.WHITE); thumb.setSize(dp(14), dp(14));
         sb.setSplitTrack(false); if (Build.VERSION.SDK_INT >= 29) { sb.setMaxHeight(dp(2)); sb.setMinHeight(dp(2)); }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LogHelper.init(this);  String initStPerm = Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_VIDEO : Manifest.permission.READ_EXTERNAL_STORAGE; if (checkSelfPermission(initStPerm) != PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{initStPerm}, 10);
        LogHelper.log(this, "App iniciada (SDK=" + android.os.Build.VERSION.SDK_INT + ")");
        if (android.os.Build.VERSION.SDK_INT >= 23 && getWindow() != null) {
            try {
                android.view.Display d = getWindowManager().getDefaultDisplay();
                android.view.Display.Mode[] modes = d.getSupportedModes();
                android.view.Display.Mode best = d.getMode();
                for (android.view.Display.Mode m : modes) {
                    if (m.getPhysicalWidth() == best.getPhysicalWidth() && m.getPhysicalHeight() == best.getPhysicalHeight() && m.getRefreshRate() > best.getRefreshRate()) best = m;
                }
                android.view.WindowManager.LayoutParams lp = getWindow().getAttributes();
                lp.preferredDisplayModeId = best.getModeId();
                getWindow().setAttributes(lp);
            } catch (Throwable ignored) {}
        }
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler(){ public void uncaughtException(Thread t, Throwable e){ try { java.io.PrintWriter pw = new java.io.PrintWriter(new java.io.FileWriter("/sdcard/Download/SmoothPlayer_log.txt", true)); pw.println(new java.util.Date() + ": " + android.util.Log.getStackTraceString(e)); pw.close(); } catch (Throwable ignored) {} } });
        Lang.init(this);
        boolean isTv = getPackageManager().hasSystemFeature("android.software.leanback");
        
        if (Build.VERSION.SDK_INT >= 23) { WindowManager.LayoutParams lp = getWindow().getAttributes(); lp.preferredRefreshRate = 60f; getWindow().setAttributes(lp); }
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28) {
            getWindow().getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        }
        FrameLayout root = new FrameLayout(this); root.setBackgroundColor(Color.BLACK);
        glView = new GLSurfaceView(this);
        glView.setEGLContextClientVersion(2);
        renderer = new VideoRenderer(new VideoRenderer.SurfaceReadyListener() {
            public void onSurfaceReady(final Surface s) { handler.post(new Runnable(){public void run(){if(engine!=null)engine.setSurface(s);}}); }
        });
        glView.setRenderer(renderer); renderer.attachView(glView);
        glView.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
        root.addView(glView, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));

        hud = new RelativeLayout(this); hud.setBackgroundColor(0);
        btnYt = pillBtn("YouTube");
        btnMode = pillBtn(Lang.t("menu_btn"));
        btnTracks = pillBtn("🔊💬");
        btnQuality = pillBtn(Lang.t("auto_b4ccea3d"));
        btnQuality.setVisibility(View.GONE);

        btnRotate = pillBtn("⛶");
        btnRotate.setPadding(0, 0, 0, 0);
        btnRotate.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                rotState = (rotState + 1) % 3;
                if (rotState == 1) {
                    setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
                    glView.postDelayed(new Runnable() { public void run() { applyScreenScale(1); } }, 150);
                } else if (rotState == 2) {
                    setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE);
                    glView.postDelayed(new Runnable() { public void run() { applyScreenScale(1); } }, 150);
                } else {
                    setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
                    glView.postDelayed(new Runnable() { public void run() { applyScreenScale(0); } }, 150);
                }
            }
        });
        btnRotate.setVisibility(View.GONE);

        txtFps = new TextView(this); txtFps.setTextColor(0xFFE2E8F0); txtFps.setTextSize(11f); txtFps.setVisibility(View.GONE);
        txtFps.setPadding(dp(12), dp(6), dp(12), dp(6)); txtFps.setBackground(LiquidGlass.panelBg(14, this));
        FrameLayout.LayoutParams fpLp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
        fpLp.setMargins(dp(18), dp(20), 0, 0);
        root.addView(txtFps, fpLp);

        LinearLayout cRow = new LinearLayout(this); cRow.setOrientation(LinearLayout.HORIZONTAL); cRow.setGravity(Gravity.CENTER);
        btnRew = new TextView(this); btnRew.setText("- 10"); btnRew.setTextColor(Color.WHITE); btnRew.setTextSize(11.5f); btnRew.setTypeface(Typeface.DEFAULT_BOLD); btnRew.setGravity(Gravity.CENTER); btnRew.setBackground(circleBg());
        btnRew.setVisibility(View.GONE); cRow.addView(btnRew, new LinearLayout.LayoutParams(dp(46), dp(46)));
        btnPlay = new TextView(this); btnPlay.setText("▶"); btnPlay.setTextColor(Color.WHITE); btnPlay.setTextSize(18f); btnPlay.setGravity(Gravity.CENTER); android.graphics.drawable.Drawable cBg = circleBg(); btnPlay.setBackground(cBg); LiquidGlass.applyTvFocus(btnPlay, cBg, 30);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(dp(64), dp(64)); pLp.setMargins(dp(44),0,dp(44),0); cRow.addView(btnPlay, pLp);
        btnFwd = new TextView(this); btnFwd.setText("10 +"); btnFwd.setTextColor(Color.WHITE); btnFwd.setTextSize(11.5f); btnFwd.setTypeface(Typeface.DEFAULT_BOLD); btnFwd.setGravity(Gravity.CENTER); btnFwd.setBackground(circleBg());
        btnFwd.setVisibility(View.GONE); cRow.addView(btnFwd, new LinearLayout.LayoutParams(dp(46), dp(46)));
        RelativeLayout.LayoutParams cLp = new RelativeLayout.LayoutParams(-2, -2); cLp.addRule(13); hud.addView(cRow, cLp);

        LinearLayout bot = new LinearLayout(this); bot.setOrientation(LinearLayout.VERTICAL);
        bot.setPadding(dp(18), dp(8), dp(18), dp(18));

        RelativeLayout timeRow = new RelativeLayout(this);
        txtTime = new TextView(this); txtTime.setText("00:00 / 00:00"); txtTime.setTextColor(Color.WHITE); txtTime.setTextSize(12f);
        txtTime.setTypeface(Typeface.DEFAULT_BOLD); txtTime.setPadding(dp(6), 0, 0, dp(2));
        RelativeLayout.LayoutParams tmLp = new RelativeLayout.LayoutParams(-2, -2);
        tmLp.addRule(RelativeLayout.ALIGN_PARENT_LEFT);
        tmLp.addRule(RelativeLayout.CENTER_VERTICAL);
        timeRow.addView(txtTime, tmLp);
        bot.addView(timeRow, new LinearLayout.LayoutParams(-1, -2));

        seekBar = new SeekBar(this); seekBar.setMax(1000);
        LiquidGlass.styleYoutubeSlider(seekBar, this);
        bot.addView(seekBar, new LinearLayout.LayoutParams(-1, dp(28)));

        RelativeLayout bottomActions = new RelativeLayout(this);
        LinearLayout leftBtns = new LinearLayout(this); leftBtns.setOrientation(LinearLayout.HORIZONTAL); leftBtns.setGravity(Gravity.CENTER_VERTICAL);
        leftBtns.addView(btnYt, new LinearLayout.LayoutParams(-2, dp(32)));
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(-2, dp(32)); mLp.setMargins(dp(8), 0, 0, 0);
        leftBtns.addView(btnMode, mLp);
        LinearLayout.LayoutParams tkLp = new LinearLayout.LayoutParams(-2, dp(32)); tkLp.setMargins(dp(8), 0, 0, 0);
        leftBtns.addView(btnTracks, tkLp);
        LinearLayout.LayoutParams qLp = new LinearLayout.LayoutParams(-2, dp(32)); qLp.setMargins(dp(8), 0, 0, 0);
        leftBtns.addView(btnQuality, qLp);
        RelativeLayout.LayoutParams lbLp = new RelativeLayout.LayoutParams(-2, -2);
        lbLp.addRule(RelativeLayout.ALIGN_PARENT_LEFT);
        lbLp.addRule(RelativeLayout.CENTER_VERTICAL);
        bottomActions.addView(leftBtns, lbLp);

        RelativeLayout.LayoutParams rotLp = new RelativeLayout.LayoutParams(dp(36), dp(32));
        rotLp.addRule(RelativeLayout.ALIGN_PARENT_RIGHT);
        rotLp.addRule(RelativeLayout.CENTER_VERTICAL);
        bottomActions.addView(btnRotate, rotLp);

        LinearLayout.LayoutParams baLp = new LinearLayout.LayoutParams(-1, -2);
        baLp.setMargins(0, dp(4), 0, 0);
        bot.addView(bottomActions, baLp);

        RelativeLayout.LayoutParams bLp = new RelativeLayout.LayoutParams(-1, -2); bLp.addRule(12); hud.addView(bot, bLp);
        root.addView(hud, new FrameLayout.LayoutParams(-1, -1));
        txtGesture = new TextView(this); txtGesture.setTextColor(Color.WHITE); txtGesture.setTextSize(15f);
        txtGesture.setTypeface(Typeface.DEFAULT_BOLD); txtGesture.setGravity(Gravity.CENTER);
        txtGesture.setPadding(dp(20), dp(10), dp(20), dp(10));
        GradientDrawable gBg = new GradientDrawable(); gBg.setColor(0x44141820); gBg.setCornerRadius(dp(20)); gBg.setStroke(dp(1), 0x28FFFFFF);
        txtGesture.setBackground(gBg);
        txtGesture.setVisibility(View.GONE);
        FrameLayout.LayoutParams gLp = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
        gLp.setMargins(0, 0, 0, dp(90));
        root.addView(txtGesture, gLp);

        engine = new ExoEngine(this, new ExoEngine.Listener() {
            public void onVideoSize(int w, int h) {
                renderer.setVideoSize(w, h);
                int defZ = LiquidGlass.prefs(MainActivity.this).getInt("def_zoom", 0);
                boolean isWide = renderer.getAspectRatio() >= 1.70f;
                if (defZ > 0) {
                    final int fixedScale = defZ - 1;
                    if (isWide || fixedScale == 2) 
                    glView.postDelayed(new Runnable(){public void run(){applyScreenScale(fixedScale);}}, 140);
                } else if (isWide) {
                    
                    glView.postDelayed(new Runnable(){public void run(){applyScreenScale(2);}}, 140);
                } else {
                    applyScreenScale(0);
                }
            }
            public void onReady() { if (autoResume && engine != null) { autoResume = false; engine.play(); if (btnPlay != null) btnPlay.setText("❚❚"); } btnPlay.setText(engine.isPlaying() ? "❚❚" : "▶"); resetHudTimer(); }
            public void onVideoEnded() {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (ytBrowser != null) {
                            boolean isTv = getPackageManager().hasSystemFeature("android.software.leanback");
                            
                            ytBrowser.setVisibility(View.VISIBLE);
                            ytFromPlayer = true;
                            ytBrowser.bringToFront();
                            if (btnPlay != null) btnPlay.setText("▶");
                        }
                    }
                });
            }
            public void onCueText(final String text) {
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (txtSubs == null) return;
                        if (text == null || text.isEmpty()) {
                            txtSubs.setVisibility(View.GONE);
                        } else {
                            txtSubs.setText(text);
                            txtSubs.setVisibility(View.VISIBLE);
                        }
                    }
                });
            }

            public void onError(String msg) {
                if (qVideo.size() > 1) {
                    for (int k = 0; k < qVideo.size(); k++) {
                        if (k != curQuality && !qVideo.get(k).contains("|||")) {
                            curQuality = k; playStreamUrl(qVideo.get(k)); return;
                        }
                    }
                    if (curQuality + 1 < qVideo.size()) { curQuality++; playStreamUrl(qVideo.get(curQuality)); return; }
                }
                Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show();
            }
        });

        gallery = new VideoGallery(this, new VideoGallery.OnVideoSelected() {
            public void onSelect(Uri uri) { if (homeDashboard != null) homeDashboard.setVisibility(View.GONE); gallery.setVisibility(View.GONE); qLabels.clear(); btnQuality.setVisibility(View.GONE); engine.playLocalOrUrl(uri); }
            public void onClose() { gallery.setVisibility(View.GONE); }
        });
        gallery.setVisibility(View.GONE); root.addView(gallery, new FrameLayout.LayoutParams(-1, -1));

        ytBrowser = new YouTubeBrowser(this, new YouTubeBrowser.OnStreamCaptured() {
            public void onStream(String url, String title, List<String> labels, List<String> urls) {
                if ("LOADING".equals(url)) { Toast.makeText(MainActivity.this, Lang.t("auto_c48d52de"), Toast.LENGTH_SHORT).show(); return; }
                if (homeDashboard != null) homeDashboard.setVisibility(View.GONE); ytBrowser.clearFocus(); ytBrowser.setVisibility(View.GONE); if (NativeEngine.isTvProfile() && hud != null) { hud.setVisibility(View.VISIBLE); if (btnYt != null) btnYt.requestFocus(); } qLabels = labels; qVideo = urls;
                int idx = urls.indexOf(url); curQuality = idx >= 0 ? idx : 0;
                btnQuality.setText(shortQuality(labels.get(curQuality))); btnQuality.setVisibility(labels.size() > 0 ? View.VISIBLE : View.GONE);
                playStreamUrl(url);
            }
            public void onClose() { ytBrowser.setVisibility(View.GONE); }
        });
        ytBrowser.setVisibility(View.GONE); root.addView(ytBrowser, new FrameLayout.LayoutParams(-1, -1));
                webSniffer = new WebSnifferBrowser(this, new WebSnifferBrowser.OnVideoPicked() {
            public void onPick(String url, String referer) {
                if (homeDashboard != null) homeDashboard.setVisibility(View.GONE); webSniffer.setVisibility(View.GONE);
                qLabels.clear(); btnQuality.setVisibility(View.GONE);
                applyOrientationPrefs(); LogHelper.log(MainActivity.this, "Play nuevo: engine.playUrlWithHeaders"); if (glView != null) { glView.setVisibility(View.VISIBLE); glView.setFocusable(true); } if (renderer != null) renderer.resetVideo(); engine.playUrlWithHeaders(Uri.parse(url), referer);
            }
            public void onClose() { webSniffer.setVisibility(View.GONE); }
        });
        webSniffer.setVisibility(View.GONE); root.addView(webSniffer, new FrameLayout.LayoutParams(-1, -1));

                homeDashboard = new HomeDashboard(this, new HomeDashboard.HomeActions() {
            public void onOpenPlayer() {
                applyOrientationPrefs(); if (homeDashboard != null) homeDashboard.setVisibility(View.GONE); if (glView != null) { glView.setVisibility(View.VISIBLE); glView.setFocusable(true); glView.requestRender(); } if (hud != null) hud.setVisibility(View.VISIBLE);
                for (TextView pb : new TextView[]{btnYt, btnMode, btnTracks, btnQuality, btnRotate}) {
            if (pb != null) {
                android.graphics.drawable.Drawable nb = LiquidGlass.panelBg(22, MainActivity.this);
                pb.setBackground(nb);
                LiquidGlass.applyTvFocus(pb, nb, 22);
            }
        } }
            public void onOpenYoutube() {
                homeDashboard.setVisibility(View.GONE);
                 
                ytBrowser.setVisibility(View.VISIBLE); ytBrowser.bringToFront(); ytBrowser.openHome(); ytBrowser.requestFocus();
            }
            public void onOpenLocalVideos() {
                homeDashboard.setVisibility(View.GONE);
                 
                gallery.reload(MainActivity.this); gallery.setVisibility(View.VISIBLE); gallery.reload(MainActivity.this);
            }
            public void onOpenLinkSniffer() {
                homeDashboard.setVisibility(View.GONE);
                webSniffer.setVisibility(View.VISIBLE); webSniffer.openUrl("");
            }
            public void onPickWallpaper() {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("image/*");
                startActivityForResult(i, 901);
            }
            public void onThemeOrDefaultsChanged() { applySavedPreferences(); }
        });
        root.addView(homeDashboard, new FrameLayout.LayoutParams(-1, -1));
        applySavedPreferences();

        txtSubs = new TextView(this);
        txtSubs.setTextColor(Color.WHITE);
        txtSubs.setTextSize(17f);
        txtSubs.setTypeface(Typeface.DEFAULT_BOLD);
        txtSubs.setGravity(Gravity.CENTER);
        txtSubs.setPadding(dp(14), dp(6), dp(14), dp(6));
        txtSubs.setBackgroundColor(Color.TRANSPARENT);
        txtSubs.setShadowLayer(6f, 0f, 2f, Color.BLACK);
        txtSubs.setVisibility(View.GONE);
        FrameLayout.LayoutParams subLp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        subLp.setMargins(dp(24), 0, dp(24), dp(54));
        root.addView(txtSubs, root.indexOfChild(hud), subLp);

        setContentView(root);
        if (glView != null) { glView.setFocusable(false); glView.setVisibility(View.VISIBLE); }
        hud.setVisibility(View.GONE);
        homeDashboard.bringToFront();
        homeDashboard.focusDefaultTile();
        handleIncomingIntent(getIntent());
        getWindow().getDecorView().setSystemUiVisibility(5894);

                final AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        final GestureDetector gd = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            public boolean onSingleTapConfirmed(MotionEvent e) {
                visible = (hud.getVisibility() != View.VISIBLE);
                hud.setVisibility(visible ? View.VISIBLE : View.GONE);
                resetHudTimer();
                return true;
            }
            public boolean onDoubleTap(MotionEvent e) {
                int w = root.getWidth();
                boolean right = e.getX() > w * 0.5f;
                long now = System.currentTimeMillis();
                if (now - lastTapTime < 950 && right == lastTapRight) seekAccum += 10;
                else seekAccum = 10;
                lastTapTime = now; lastTapRight = right;
                long delta = (right ? 10000L : -10000L);
                LogHelper.log(MainActivity.this, "SeekTo"); engine.seekTo(Math.max(0, Math.min(engine.getDuration(), engine.getCurrentPosition() + delta)));
                txtGesture.setText(right ? ("+" + seekAccum + "s  ↻") : ("↺  -" + seekAccum + "s"));
                txtGesture.setVisibility(View.VISIBLE);
                handler.removeCallbacks(hideGesture);
                handler.postDelayed(hideGesture, 950);
                return true;
            }
        });
        root.setOnTouchListener(new View.OnTouchListener() {
            float startX = 0, startY = 0, startBright = 0.5f;
            int startVol = 0, maxVol = 15, edgeMode = 0;
            long downTime = 0;
            public boolean onTouch(View v, MotionEvent ev) {
                if (ytBrowser.getVisibility() == View.VISIBLE || gallery.getVisibility() == View.VISIBLE) return false;
                gd.onTouchEvent(ev);
                int w = root.getWidth(), h = root.getHeight();
                boolean isLandNow = w > h;
                if (ev.getAction() == MotionEvent.ACTION_DOWN) {
                    startX = ev.getX(); startY = ev.getY(); edgeMode = 0; downTime = System.currentTimeMillis();
                    if (isLandNow && startY > h * 0.14f && startX < w * 0.14f) {
                        edgeMode = 1;
                        float curB = getWindow().getAttributes().screenBrightness;
                        startBright = curB < 0 ? 0.5f : curB;
                    } else if (isLandNow && startY > h * 0.14f && startX > w * 0.86f) {
                        edgeMode = 2;
                        maxVol = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
                        startVol = am.getStreamVolume(AudioManager.STREAM_MUSIC);
                    }
                } else if (ev.getAction() == MotionEvent.ACTION_MOVE && edgeMode != 0 && (System.currentTimeMillis() - downTime >= 180)) {
                    float dy = startY - ev.getY();
                    if (Math.abs(dy) > dp(10)) {
                        float pctDelta = dy / (h * 0.65f);
                        if (edgeMode == 1) {
                            float nb = Math.max(0.02f, Math.min(1.0f, startBright + pctDelta));
                            WindowManager.LayoutParams lp = getWindow().getAttributes();
                            lp.screenBrightness = nb; getWindow().setAttributes(lp);
                            txtGesture.setText(Lang.t("auto_e52743ac") + Math.round(nb * 100) + "%");
                            txtGesture.setVisibility(View.VISIBLE);
                        } else if (edgeMode == 2) {
                            int nv = Math.max(0, Math.min(maxVol, Math.round(startVol + pctDelta * maxVol)));
                            am.setStreamVolume(AudioManager.STREAM_MUSIC, nv, 0);
                            txtGesture.setText(Lang.t("auto_98ff138d") + Math.round((nv * 100f) / maxVol) + "%");
                            txtGesture.setVisibility(View.VISIBLE);
                        }
                        handler.removeCallbacks(hideGesture);
                        handler.postDelayed(hideGesture, 800);
                    }
                }
                return true;
            }
        });
        btnPlay.setOnClickListener(new View.OnClickListener(){public void onClick(View v){if(engine.isPlaying()){engine.pause();btnPlay.setText("▶");}else{engine.play();btnPlay.setText("❚❚");}}});
        btnRew.setOnClickListener(new View.OnClickListener(){public void onClick(View v){LogHelper.log(MainActivity.this, "SeekTo"); engine.seekTo(Math.max(0, engine.getCurrentPosition() - 10000)); engine.play();}});
        btnFwd.setOnClickListener(new View.OnClickListener(){public void onClick(View v){long dur = engine.getDuration(); long nxt = engine.getCurrentPosition() + 10000; LogHelper.log(MainActivity.this, "SeekTo"); engine.seekTo(dur > 0 ? Math.min(dur - 500, nxt) : nxt); engine.play();}});
        btnYt.setOnClickListener(new View.OnClickListener(){public void onClick(View v){boolean isTv = getPackageManager().hasSystemFeature("android.software.leanback");
        ytFromPlayer = true; ytBrowser.setVisibility(View.VISIBLE); ytBrowser.bringToFront(); ytBrowser.openHome();}});
        btnMode.setOnClickListener(new View.OnClickListener(){public void onClick(View v){showMainMenu();}});
        btnTracks.setOnClickListener(new View.OnClickListener(){public void onClick(View v){showTracksHubMenu();}});
        btnQuality.setOnClickListener(new View.OnClickListener(){public void onClick(View v){showQualityMenu();}});

        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar sb, int p, boolean u){ if(u && engine.getDuration()>0){ lastSeekMs = System.currentTimeMillis(); engine.seekTo((engine.getDuration()*p)/1000); } }
            public void onStartTrackingTouch(SeekBar sb){dragging=true;}
            public void onStopTrackingTouch(SeekBar sb){dragging=false; if(engine.getDuration()>0){ lastSeekMs = System.currentTimeMillis(); engine.seekTo((engine.getDuration()*sb.getProgress())/1000); }}
        });

                new OrientationEventListener(this) {
            private int lastDir = 0, pendingDir = 0;
            private long pendingSince = 0;
            public void onOrientationChanged(int deg) {
                if (deg == ORIENTATION_UNKNOWN || ytBrowser.getVisibility() == View.VISIBLE || gallery.getVisibility() == View.VISIBLE || webSniffer.getVisibility() == View.VISIBLE || (homeDashboard != null && homeDashboard.getVisibility() == View.VISIBLE)) return;
                if (deg >= 145 && deg <= 215) return;
                int dir = lastDir;
                if (deg >= 78 && deg <= 102) dir = 1;
                else if (deg >= 258 && deg <= 282) dir = 2;
                else if (deg <= 14 || deg >= 346) dir = 0;
                if (dir != lastDir) {
                    if (dir != pendingDir) { pendingDir = dir; pendingSince = System.currentTimeMillis(); return; }
                    if (System.currentTimeMillis() - pendingSince < 450) return;
                } else { pendingDir = dir; }
                if (dir != lastDir) {
                    lastDir = dir;
                    if (!LiquidGlass.prefs(MainActivity.this).getBoolean("player_auto_rot", false)) return;
                        setRequestedOrientation(dir == 2 ? ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE : (dir == 1 ? ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT));
                        final boolean toLand = (dir == 1 || dir == 2);
                    
                    glView.postDelayed(new Runnable(){public void run(){
                        boolean isWide = renderer.getAspectRatio() >= 1.70f;
                        applyScreenScale((toLand && isWide) ? 2 : 0);
                    }}, 140);
                }
            }
        }.enable();
        applyScreenScale(0);
        
        handler.post(tick);
    }

        private final Runnable hideHudTask = new Runnable() {
        public void run() { visible = false; if (hud != null) hud.setVisibility(View.GONE); }
    };
    private void resetHudTimer() {
        handler.removeCallbacks(hideHudTask);
        if (visible) handler.postDelayed(hideHudTask, 3000);
    }

    private final Runnable tick = new Runnable() {
        public void run() {
            if (engine != null) {
                long pos = engine.getCurrentPosition(), dur = engine.getDuration();
                txtTime.setText(fmt(pos) + " / " + fmt(dur));
                if (ytCustomSubsActive && engine != null && txtSubs != null) {
                long nowMs = engine.getCurrentPosition();
                String found = null;
                for (int ci = 0; ci < ytCueTimes.size(); ci++) {
                    long[] r = ytCueTimes.get(ci);
                    if (nowMs >= r[0] && nowMs <= r[1]) { found = ytCueTexts.get(ci); break; }
                }
                if (found != null && !found.isEmpty()) {
                    txtSubs.setText(found);
                    txtSubs.setVisibility(View.VISIBLE);
                } else {
                    txtSubs.setVisibility(View.GONE);
                }
            }
            if (!dragging && dur > 0) seekBar.setProgress((int)((pos * 1000L) / dur));
                if (showStats) txtFps.setText(buildStatsOverlay());
            }
            handler.postDelayed(this, 300);
        }
    };

        private void playStreamUrl(String url) {
        if (url == null || url.isEmpty() || "LOADING".equals(url)) return;
        if (url.contains("|||")) {
            String[] p = url.split("\\|\\|\\|");
            engine.playMerged(p[0], p.length > 1 ? p[1] : "");
        } else {
            engine.playLocalOrUrl(Uri.parse(url));
        }
    }

        private String shortQuality(String raw) {
        if (raw == null) return "HD";
        String q = raw.replace(" (HQ)", "").trim().toLowerCase();
        boolean is60 = q.contains("60");
        if (q.startsWith("2160p")) return is60 ? "4K 60" : "4K";
        if (q.startsWith("1440p")) return is60 ? "2K 60" : "2K";
        if (q.startsWith("1080p")) return is60 ? "FHD 60" : "FHD";
        if (q.startsWith("720p")) return is60 ? "HD 60" : "HD";
        if (q.startsWith("480p")) return "SD";
        if (q.startsWith("360p")) return "LD";
        return raw.replace(" (HQ)", "").trim();
    }

    private String fmt(long ms) { long s = ms / 1000; return String.format(Locale.US, "%02d:%02d", s / 60, s % 60); }

    private void applyScreenScale(int mode) {
        scaleMode = mode;
        renderer.setScaleMode(mode);
        DisplayMetrics dm = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(dm);
        int sw = dm.widthPixels, sh = dm.heightPixels;
        int w = sw, h = sh;
        if (mode == 0) {
            float vR = renderer.getAspectRatio();
            if (sw > sh) { w = (int)(sh * vR); h = sh; if (w > sw) { w = sw; h = (int)(sw / vR); } }
            else { w = sw; h = (int)(sw / vR); if (h > sh) { h = sh; w = (int)(sh * vR); } }
        } else if (mode == 1) {
            w = (int)(sw * 1.25f); h = (int)(sh * 1.25f);
        }
        glView.setLayoutParams(new FrameLayout.LayoutParams(w, h, Gravity.CENTER));
        glView.requestLayout();
    }
    private void showMainMenu() {
        final android.app.Dialog d = new android.app.Dialog(this); d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        final LinearLayout card = new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(LiquidGlass.panelBg(22, this)); card.setPadding(dp(18), dp(14), dp(18), dp(14));
        final Runnable[] rebuild = new Runnable[1];
        rebuild[0] = new Runnable() {
            public void run() {
                card.removeAllViews();
                final String[] sNames = {Lang.t("fit_orig"), Lang.t("fit_zoom"), Lang.t("auto_9dfa2304")};
                final boolean isTvDev = NativeEngine.isTvProfile();
                final String profTag = isTvDev ? Lang.t("prof_tv") : Lang.t("prof_mob");
                final String[] fgOpts = new String[]{"Off", "2× (60 FPS)", "Auto" + profTag};
                card.addView(LiquidGlass.makeRow(MainActivity.this, "⚡", "Frame Generation", ((curMode == 5) ? "Off" : fgOpts[Math.min(curMode, 2)]) + " ›", new View.OnClickListener(){
                    public void onClick(View v){
                        showGlassSelect("Frame Generation" + profTag, fgOpts, (curMode == 5) ? 0 : Math.min(curMode, 2), new java.util.function.IntConsumer(){
                            public void accept(int i){ curMode = i; renderer.setMode(i); rebuild[0].run(); }
                        });
                    }
                }));
                if (!isTvDev) {
                    String fgCpuState = (curMode == 5) ? Lang.t("active_row") : "Off ›";
                    card.addView(LiquidGlass.makeRow(MainActivity.this, "⚡", "frameGen (SVP CPU)", fgCpuState, new View.OnClickListener(){
                        public void onClick(View v){
                            curMode = (curMode == 5) ? 0 : 5;
                            renderer.setMode(curMode);
                            rebuild[0].run();
                        }
                    }));
                }
                final String[] nediOpts = new String[]{"Off", Lang.t("nedi_norm") + profTag, Lang.t("nedi_high") + profTag};
                card.addView(LiquidGlass.makeRow(MainActivity.this, "✨", Lang.t("enhance_img"), nediOpts[Math.min(renderer.getReconMode(), 2)] + " ›", new View.OnClickListener(){
                    public void onClick(View v){
                        showGlassSelect(Lang.t("enhance_img") + profTag, nediOpts, Math.min(renderer.getReconMode(), 2), new java.util.function.IntConsumer(){
                            public void accept(int i){ renderer.setReconMode(i); rebuild[0].run(); }
                        });
                    }
                }));
                if (!qLabels.isEmpty()) {
                    card.addView(LiquidGlass.makeRow(MainActivity.this, "🎞", Lang.t("quality"), shortQuality(qLabels.get(curQuality)) + " ›", new View.OnClickListener(){public void onClick(View v){
                        d.dismiss(); showQualityMenu();
                    }}));
                }
                card.addView(LiquidGlass.makeRow(MainActivity.this, "⛶", Lang.t("screen_fit"), sNames[scaleMode] + " ›", new View.OnClickListener(){public void onClick(View v){
                    showGlassSelect(Lang.t("screen_fit"), sNames, scaleMode, new java.util.function.IntConsumer(){public void accept(int i){applyScreenScale(i); rebuild[0].run();}});
                }}));
                LinearLayout statsRow = LiquidGlass.makeRow(MainActivity.this, "📊", Lang.t("stats_fps"), (showStats ? Lang.t("on") : Lang.t("off")) + " " + Lang.t("hold"), new View.OnClickListener(){public void onClick(View v){
                    showStats = !showStats; txtFps.setVisibility(showStats ? View.VISIBLE : View.GONE); rebuild[0].run();
                }});
                statsRow.setOnLongClickListener(new View.OnLongClickListener(){public boolean onLongClick(View v){
                    d.dismiss(); showStatsConfigMenu(); return true;
                }});
                card.addView(statsRow);
                card.addView(LiquidGlass.makeRow(MainActivity.this, "📁", Lang.t("local_vids"), "›", new View.OnClickListener(){public void onClick(View v){d.dismiss();openGal();}}));
                card.addView(LiquidGlass.makeRow(MainActivity.this, "▶", "YouTube", "›", new View.OnClickListener(){public void onClick(View v){d.dismiss();boolean isTv = getPackageManager().hasSystemFeature("android.software.leanback");
                    ytBrowser.setVisibility(View.VISIBLE);ytBrowser.openHome();}}));
                card.addView(LiquidGlass.makeRow(MainActivity.this, "🔗", Lang.t("link"), "›", new View.OnClickListener(){public void onClick(View v){d.dismiss();openLinkDialog();}}));
            }
        };
        rebuild[0].run();
        d.setContentView(card, new ViewGroup.LayoutParams(dp(340), -2));
        if (d.getWindow()!=null) d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        d.show();
    }

    private void showGlassSelect(String title, String[] items, int sel, java.util.function.IntConsumer cb) {
        final android.app.Dialog d = new android.app.Dialog(this); d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(LiquidGlass.panelBg(22, this)); card.setPadding(dp(18), dp(14), dp(18), dp(14));
        TextView h = new TextView(this); h.setText(title); h.setTextColor(Color.WHITE); h.setTextSize(15); h.setTypeface(Typeface.DEFAULT_BOLD); h.setPadding(0,0,0,dp(10)); card.addView(h);
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            boolean isGen = Lang.t("auto_3571a788").equals(items[i]);
            boolean isMemc = "MEMC".equals(items[i]);
            String subTxt = isGen ? ("X" + renderer.getLsfgMult() + " " + Lang.t("hold")) : (isMemc ? (renderer.getMemcTargetFps() + " FPS " + Lang.t("hold")) : "");
            LinearLayout row = LiquidGlass.makeRow(this, i == sel ? "✓" : "  ", items[i], subTxt, new View.OnClickListener(){public void onClick(View v){cb.accept(idx);d.dismiss();}});
            if (isGen) {
                row.setOnLongClickListener(new View.OnLongClickListener(){public boolean onLongClick(View v){d.dismiss();showGenMultMenu();return true;}});
            } else if (isMemc) {
                row.setOnLongClickListener(new View.OnLongClickListener(){public boolean onLongClick(View v){d.dismiss();showMemcTargetMenu();return true;}});
            }
            card.addView(row);
        }
        d.setContentView(card, new ViewGroup.LayoutParams(dp(320), -2));
        if (d.getWindow()!=null) d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        d.show();
    }

    private String buildStatsOverlay() {
        StringBuilder sb = new StringBuilder();
        float src = renderer.getSourceFps(), out = renderer.getOutputFps();
        if (stFps) sb.append(Lang.t("st_src") + String.format(Locale.US, "%.1f FPS", src) + Lang.t("st_out") + String.format(Locale.US, "%.1f FPS", out));
        if (stDrop) { if (sb.length() > 0) sb.append("\n"); sb.append("CPU: " + getCpuUsagePct() + "%  |  GPU: " + getGpuUsagePct() + "%"); }
        if (stRes) {
            if (sb.length() > 0) sb.append("\n");
            String q = (!qLabels.isEmpty() && curQuality < qLabels.size()) ? (" (" + shortQuality(qLabels.get(curQuality)) + ")") : "";
            sb.append(Lang.t("auto_6d98e63c")).append(engine.getVideoResolution()).append(q);
        }
        if (stCodec) {
            if (sb.length() > 0) sb.append("\n");
            sb.append(Lang.t("auto_523768e6")).append(engine.getVideoCodec()).append(Lang.t("auto_4893b513")).append(engine.getAudioCodec());
        }
        if (stBitrate) {
            if (sb.length() > 0) sb.append("\n");
            int kbps = engine.getBitrateKbps();
            String br = kbps >= 1000 ? String.format(Locale.US, "%.1f Mbps", kbps / 1000f) : (kbps + " kbps");
            sb.append("Bitrate: ").append(br).append(Lang.t("auto_42a9f922")).append(engine.getBufferedPercent()).append("%");
        }
        if (stMode) {
            if (sb.length() > 0) sb.append("\n");
            final String[] mNames = {Lang.t("auto_a77cdd57"), Lang.t("interp"), Lang.t("interp120"), Lang.t("auto_3571a788"), "MEMC"};
            String mLbl = mNames[Math.min(curMode, mNames.length - 1)];
            if (curMode == 4) mLbl += " (" + renderer.getMemcTargetFps() + " FPS)";
            sb.append(Lang.t("auto_9c45fb62")).append(mLbl);
        }
        fpsHistory[fpsHistIdx % fpsHistory.length] = out;
        fpsHistIdx++;
        if (stFps) {
            final char[] bars = {'▁', '▂', '▃', '▄', '▅', '▆', '▇', '█'};
            float scaleMax = Math.max(60.0f, curMode == 4 ? (float) renderer.getMemcTargetFps() : 120.0f);
            float peak = 0f;
            StringBuilder g = new StringBuilder();
            for (int k = 0; k < fpsHistory.length; k++) {
                float v = fpsHistory[(fpsHistIdx + k) % fpsHistory.length];
                if (v > peak) peak = v;
                int bi = Math.max(0, Math.min(7, Math.round((v / scaleMax) * 7.0f)));
                g.append(bars[bi]);
            }
            if (sb.length() > 0) sb.append("\n");
            sb.append(Lang.t("st_gfx")).append(g).append(String.format(Locale.US, "  Máx %.0f", peak));
        }
        return sb.length() > 0 ? sb.toString() : Lang.t("auto_72a9718c");
    }

    private void showStatsConfigMenu() {
        final android.app.Dialog d = new android.app.Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(LiquidGlass.panelBg(22, this)); card.setPadding(dp(18), dp(14), dp(18), dp(14));
        TextView h = new TextView(this); h.setText(Lang.t("cfg_stats")); h.setTextColor(Color.WHITE);
        h.setTextSize(15f); h.setTypeface(Typeface.DEFAULT_BOLD); h.setPadding(0, 0, 0, dp(10));
        card.addView(h);
        final String[] opts = {Lang.t("auto_1782db23"), Lang.t("auto_7000f9e5"), Lang.t("auto_db05fe50"), "Uso de CPU y GPU"};
        final boolean[] vals = {stFps, stRes, stCodec, stDrop};
        final String[] keys = {"st_fps", "st_res", "st_codec", "st_drop"};
        for (int i = 0; i < opts.length; i++) {
            final int idx = i;
            card.addView(LiquidGlass.makeRow(this, vals[i] ? "✓" : "○", opts[i], vals[i] ? "ON" : "OFF", new View.OnClickListener(){public void onClick(View v){
                boolean nv = !vals[idx];
                if (idx == 0) stFps = nv; else if (idx == 1) stRes = nv; else if (idx == 2) stCodec = nv; else if (idx == 3) stDrop = nv;
                LiquidGlass.prefs(MainActivity.this).edit().putBoolean(keys[idx], nv).apply();
                showStats = true; txtFps.setVisibility(View.VISIBLE); txtFps.setText(buildStatsOverlay());
                d.dismiss(); showStatsConfigMenu();
            }}));
        }
        d.setContentView(card, new ViewGroup.LayoutParams(dp(340), -2));
        if (d.getWindow() != null) d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        d.show();
    }

    private void showTracksHubMenu() {
        final android.app.Dialog d = new android.app.Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(LiquidGlass.panelBg(22, this)); card.setPadding(dp(18), dp(14), dp(18), dp(14));
        if (qVideo.isEmpty()) card.addView(LiquidGlass.makeRow(this, "🔊", Lang.t("audio_trk"), "›", new View.OnClickListener(){public void onClick(View v){
            d.dismiss(); showTrackSelectorDialog(androidx.media3.common.C.TRACK_TYPE_AUDIO, Lang.t("audio_trk"));
        }}));
        card.addView(LiquidGlass.makeRow(this, "💬", Lang.t("sub_trk"), "›", new View.OnClickListener(){public void onClick(View v){
            d.dismiss(); showTrackSelectorDialog(androidx.media3.common.C.TRACK_TYPE_TEXT, Lang.t("sub_trk"));
        }}));
        d.setContentView(card, new ViewGroup.LayoutParams(dp(320), -2));
        if (d.getWindow() != null) d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        d.show();
    }

    private int selectedYtAudioIdx = 0;
    private int selectedYtSubIdx = -1;

    private final java.util.List<long[]> ytCueTimes = new java.util.ArrayList<>();
    private final java.util.List<String> ytCueTexts = new java.util.ArrayList<>();
    private volatile boolean ytCustomSubsActive = false;

    private void loadYtVttAsync(final String vttUrl) {
        ytCueTimes.clear();
        ytCueTexts.clear();
        ytCustomSubsActive = true;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(vttUrl).openConnection();
                    c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36");
                    c.setRequestProperty("Referer", "https://youtube.com");
                    try {
                        String ck = android.webkit.CookieManager.getInstance().getCookie("https://youtube.com");
                        if (ck != null && !ck.isEmpty()) c.setRequestProperty("Cookie", ck);
                    } catch (Throwable ignored) {}
                    c.setConnectTimeout(10000);
                    c.setReadTimeout(10000);
                    java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(c.getInputStream(), "UTF-8"));
                    String line;
                    long curStart = -1, curEnd = -1;
                    StringBuilder sb = new StringBuilder();
                    while ((line = br.readLine()) != null) {
                        line = line.trim();
                        if (line.contains("-->")) {
                            if (curStart >= 0 && sb.length() > 0) {
                                ytCueTimes.add(new long[]{curStart, curEnd});
                                ytCueTexts.add(android.text.Html.fromHtml(sb.toString()).toString().trim());
                            }
                            sb.setLength(0);
                            String[] parts = line.split("-->");
                            curStart = parseVttMs(parts[0].trim());
                            curEnd = parseVttMs(parts[1].trim().split(" ")[0]);
                        } else if (line.isEmpty()) {
                            if (curStart >= 0 && sb.length() > 0) {
                                ytCueTimes.add(new long[]{curStart, curEnd});
                                ytCueTexts.add(android.text.Html.fromHtml(sb.toString()).toString().trim());
                                sb.setLength(0);
                                curStart = -1;
                            }
                        } else if (curStart >= 0 && !line.matches("^\\d+$")) {
                            if (sb.length() > 0) sb.append("\n");
                            sb.append(line.replaceAll("<[^>]+>", ""));
                        }
                    }
                    if (curStart >= 0 && sb.length() > 0) {
                        ytCueTimes.add(new long[]{curStart, curEnd});
                        ytCueTexts.add(android.text.Html.fromHtml(sb.toString()).toString().trim());
                    }
                    br.close();
                    c.disconnect();
                } catch (Throwable t) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            android.widget.Toast.makeText(MainActivity.this, Lang.t("auto_aaa54ca0"), android.widget.Toast.LENGTH_SHORT).show();
                        }
                    });
                }
            }
        }).start();
    }

    private static long parseVttMs(String t) {
        try {
            t = t.replace(',', '.');
            String[] p = t.split(":");
            double sec = Double.parseDouble(p[p.length - 1]);
            long min = p.length >= 2 ? Long.parseLong(p[p.length - 2]) : 0;
            long hr = p.length >= 3 ? Long.parseLong(p[p.length - 3]) : 0;
            return (hr * 3600L + min * 60L) * 1000L + (long)(sec * 1000.0);
        } catch (Throwable e) { return 0; }
    }

    private void showTrackSelectorDialog(final int trackType, String title) {
        final boolean ytIsSub = (trackType == androidx.media3.common.C.TRACK_TYPE_TEXT);
        if (!ytIsSub && !RealYtExtractor.lastAudioLabels.isEmpty() && !qVideo.isEmpty()) {
            final android.app.Dialog d = new android.app.Dialog(this);
            d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
            LinearLayout card = new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(LiquidGlass.panelBg(22, this)); card.setPadding(dp(18), dp(14), dp(18), dp(14));
            for (int i = 0; i < RealYtExtractor.lastAudioLabels.size(); i++) {
                final int idx = i;
                String rawLbl = RealYtExtractor.lastAudioLabels.get(i);
                String lbl = (idx == selectedYtAudioIdx ? "✓ " : "    ") + rawLbl;
                card.addView(LiquidGlass.makeRow(this, idx == selectedYtAudioIdx ? "🔊" : "🔈", lbl, "", new View.OnClickListener() {
                    public void onClick(View v) {
                        d.dismiss();
                        selectedYtAudioIdx = idx;
                        long pos = engine.getCurrentPosition();
                        String vUrl = qVideo.get(Math.min(curQuality, qVideo.size() - 1));
                        String aUrl = RealYtExtractor.lastAudioUrls.get(idx);
                        String sUrl = (selectedYtSubIdx >= 0 && selectedYtSubIdx < RealYtExtractor.lastSubUrls.size()) ? RealYtExtractor.lastSubUrls.get(selectedYtSubIdx) : null;
        engine.playMergedFull(vUrl, aUrl, sUrl, pos);
                    }
                }));
            }
            d.setContentView(card, new ViewGroup.LayoutParams(dp(320), -2));
            if (d.getWindow() != null) d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            d.show();
            return;
        }
        if (ytIsSub && !RealYtExtractor.lastSubLabels.isEmpty() && !qVideo.isEmpty()) {
            final android.app.Dialog d = new android.app.Dialog(this);
            d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
            LinearLayout card = new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(LiquidGlass.panelBg(22, this)); card.setPadding(dp(18), dp(14), dp(18), dp(14));
            String offLbl = (selectedYtSubIdx == -1 ? "✓ " : "    ") + Lang.t("off");
            card.addView(LiquidGlass.makeRow(this, "🚫", offLbl, "", new View.OnClickListener() {
                public void onClick(View v) {
                    d.dismiss();
                    selectedYtSubIdx = -1;
                    ytCustomSubsActive = false;
                    ytCueTimes.clear();
                    ytCueTexts.clear();
                    if (txtSubs != null) txtSubs.setVisibility(View.GONE);
                }
            }));
            for (int i = 0; i < RealYtExtractor.lastSubLabels.size(); i++) {
                final int idx = i;
                String rawLbl = RealYtExtractor.lastSubLabels.get(i);
                String lbl = (idx == selectedYtSubIdx ? "✓ " : "    ") + rawLbl;
                card.addView(LiquidGlass.makeRow(this, "💬", lbl, "", new View.OnClickListener() {
                    public void onClick(View v) {
                        d.dismiss();
                        selectedYtSubIdx = idx;
                        loadYtVttAsync(RealYtExtractor.lastSubUrls.get(idx));
                    }
                }));
            }
            d.setContentView(card, new ViewGroup.LayoutParams(dp(320), -2));
            if (d.getWindow() != null) d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            d.show();
            return;
        }
        final List<ExoEngine.TrackInfoItem> tracks = engine.getTracksByType(trackType);
        boolean isSub = (trackType == androidx.media3.common.C.TRACK_TYPE_TEXT);
        if (tracks.isEmpty() && !isSub) {
            Toast.makeText(this, Lang.t("no_tracks"), Toast.LENGTH_SHORT).show();
            return;
        }
        List<String> labels = new ArrayList<>();
        int sel = 0;
        if (isSub) {
            labels.add(Lang.t("off"));
            sel = 0;
        }
        for (int i = 0; i < tracks.size(); i++) {
            ExoEngine.TrackInfoItem item = tracks.get(i);
            labels.add(item.label);
            if (item.selected) sel = isSub ? (i + 1) : i;
        }
        String[] arr = labels.toArray(new String[0]);
        showGlassSelect(title, arr, sel, new java.util.function.IntConsumer(){public void accept(int idx){
            if (isSub && idx == 0) {
                engine.selectTrack(trackType, null);
                if (txtSubs != null) txtSubs.setVisibility(View.GONE);
            } else {
                int realIdx = isSub ? (idx - 1) : idx;
                if (realIdx >= 0 && realIdx < tracks.size()) {
                    engine.selectTrack(trackType, tracks.get(realIdx));
                }
            }
        }});
    }

    private void showColorDialog() {
        final android.app.Dialog d = new android.app.Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(LiquidGlass.panelBg(22, this)); card.setPadding(dp(18), dp(14), dp(18), dp(14));
        TextView h = new TextView(this); h.setText(Lang.t("color")); h.setTextColor(Color.WHITE);
        h.setTextSize(15.5f); h.setTypeface(Typeface.DEFAULT_BOLD); h.setPadding(0, 0, 0, dp(10));
        card.addView(h);

        final float[] vals = {renderer.getContrast(), renderer.getSaturation(), renderer.getSharpness()};
        final String[] names = {Lang.t("contrast"), Lang.t("saturation"), Lang.t("sharpness")};
        final int[] mins = {50, 0, 0}, maxs = {150, 180, 100};
        final TextView[] lbls = new TextView[3];
        final SeekBar[] bars = new SeekBar[3];

        for (int i = 0; i < 3; i++) {
            final int idx = i;
            lbls[i] = new TextView(this);
            lbls[i].setText(names[i] + ": " + Math.round(vals[i] * 100) + "%");
            lbls[i].setTextColor(Color.WHITE); lbls[i].setTextSize(12.5f);
            card.addView(lbls[i]);
            bars[i] = new SeekBar(this); LiquidGlass.styleModernSlider(bars[i], this); LiquidGlass.styleModernSlider(bars[i], this);
            bars[i].setMax(maxs[i] - mins[i]);
            bars[i].setProgress(Math.max(0, Math.min(maxs[i] - mins[i], Math.round(vals[i] * 100) - mins[i])));
            bars[i].setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(SeekBar sb, int p, boolean u) {
                    if (!u) return;
                    vals[idx] = (mins[idx] + p) / 100f;
                    lbls[idx].setText(names[idx] + ": " + (mins[idx] + p) + "%");
                    renderer.setColorParams(vals[0], vals[1], vals[2]);
                    LiquidGlass.prefs(MainActivity.this).edit().putFloat("col_c", vals[0]).putFloat("col_s", vals[1]).putFloat("col_sh", vals[2]).apply();
                }
                public void onStartTrackingTouch(SeekBar sb) {}
                public void onStopTrackingTouch(SeekBar sb) {}
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.setMargins(0, dp(2), 0, dp(8));
            card.addView(bars[i], lp);
        }

        card.addView(LiquidGlass.makeRow(this, "↺", Lang.t("reset"), "", new View.OnClickListener(){public void onClick(View v){
            vals[0] = 1.0f; vals[1] = 1.0f; vals[2] = 0.0f;
            renderer.setColorParams(1.0f, 1.0f, 0.0f);
            LiquidGlass.prefs(MainActivity.this).edit().putFloat("col_c", 1.0f).putFloat("col_s", 1.0f).putFloat("col_sh", 0.0f).apply();
            d.dismiss(); showColorDialog();
        }}));

        d.setContentView(card, new ViewGroup.LayoutParams(dp(340), -2));
        if (d.getWindow() != null) d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        d.show();
    }

    private void applyDisplayRefreshRate(int targetFps) {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 23 && getWindow() != null) {
                android.view.Display disp = getWindowManager().getDefaultDisplay();
                android.view.Display.Mode[] modes = disp.getSupportedModes();
                android.view.Display.Mode best = null;
                float bestDiff = 9999f;
                for (android.view.Display.Mode m : modes) {
                    if (m.getPhysicalWidth() == disp.getMode().getPhysicalWidth() && m.getPhysicalHeight() == disp.getMode().getPhysicalHeight()) {
                        float diff = Math.abs(m.getRefreshRate() - targetFps);
                        if (best == null || (m.getRefreshRate() >= 60f && diff < bestDiff)) {
                            best = m; bestDiff = diff;
                        }
                    }
                }
                if (best != null) {
                    android.view.WindowManager.LayoutParams lp = getWindow().getAttributes();
                    lp.preferredDisplayModeId = best.getModeId();
                    getWindow().setAttributes(lp);
                }
            }
        } catch (Throwable ignored) {}
    }

    private void showMemcTargetMenu() {
        final int[] targets = {60, 72, 90, 100, 120, 144};
        final String[] labels = {Lang.t("auto_4ee5168e"), Lang.t("fps_72"), Lang.t("fps_90"), Lang.t("fps_100"), Lang.t("fps_120"), Lang.t("auto_fdcbc912")};
        int curT = renderer.getMemcTargetFps(), sel = 4;
        for (int i = 0; i < targets.length; i++) if (targets[i] == curT) sel = i;
        showGlassSelect(Lang.t("memc_goal"), labels, sel, new java.util.function.IntConsumer(){public void accept(int i){
            curMode = 4; renderer.setMode(4);
            renderer.setMemcTargetFps(targets[i]); applyDisplayRefreshRate(targets[i]);
            LiquidGlass.prefs(MainActivity.this).edit().putInt("memc_target_fps", targets[i]).apply();
        }});
    }

    private void showGenMultMenu() {
        final String[] mults = {"X2 (Fluido)", "X3 (Ultra)", Lang.t("auto_d55b6ad4")};
        int curM = Math.max(0, Math.min(2, renderer.getLsfgMult() - 2));
        showGlassSelect(Lang.t("auto_3feffc9e"), mults, curM, new java.util.function.IntConsumer(){public void accept(int i){
            curMode = 3; renderer.setMode(3); renderer.setLsfgMult(i + 2);
        }});
    }
    private void showQualityMenu() {
        if (qLabels.isEmpty()) return;
        showGlassSelect(Lang.t("auto_b4ccea3d"), qLabels.toArray(new String[0]), curQuality, new java.util.function.IntConsumer(){public void accept(int i){
            curQuality = i; btnQuality.setText(shortQuality(qLabels.get(i))); long pos = engine.getCurrentPosition();
            playStreamUrl(qVideo.get(i)); LogHelper.log(MainActivity.this, "SeekTo"); engine.seekTo(pos);
        }});
    }

    private void openLinkDialog() {
        webSniffer.setVisibility(View.VISIBLE);
        webSniffer.openUrl("");
    }

    private void openGal() {
        String p = Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_VIDEO : Manifest.permission.READ_EXTERNAL_STORAGE;
        if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) { requestPermissions(new String[]{p}, 10); return; }
        boolean isTv = getPackageManager().hasSystemFeature("android.software.leanback");
         gallery.reload(MainActivity.this); gallery.setVisibility(View.VISIBLE); gallery.reload(MainActivity.this);
    }

    private void handleIntent(Intent in) {
        if (in == null) return;
        if (Intent.ACTION_VIEW.equals(in.getAction()) && in.getData() != null) engine.playLocalOrUrl(in.getData());
        else if (Intent.ACTION_SEND.equals(in.getAction()) && in.getStringExtra(Intent.EXTRA_TEXT) != null) {
            ytBrowser.setVisibility(View.VISIBLE); ytBrowser.bringToFront(); ytBrowser.openHome(); ytBrowser.requestFocus();
        }
    }

        @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            int code = event.getKeyCode();
            boolean overlayOpen = (ytBrowser != null && ytBrowser.getVisibility() == View.VISIBLE) || (gallery != null && gallery.getVisibility() == View.VISIBLE) || (webSniffer != null && webSniffer.getVisibility() == View.VISIBLE) || (homeDashboard != null && homeDashboard.getVisibility() == View.VISIBLE);
            if (!overlayOpen) {
                if (visible) resetHudTimer();
                if (!visible && (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN || code == KeyEvent.KEYCODE_MENU)) {
                    visible = true; hud.setVisibility(View.VISIBLE); btnPlay.requestFocus(); resetHudTimer(); return true;
                }
                if (code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
                    btnPlay.performClick(); return true;
                }
                if (!visible && (code == KeyEvent.KEYCODE_DPAD_RIGHT || code == KeyEvent.KEYCODE_DPAD_LEFT)) {
                    boolean right = (code == KeyEvent.KEYCODE_DPAD_RIGHT);
                    long now = System.currentTimeMillis();
                    if (now - lastTapTime < 1100 && right == lastTapRight) seekAccum += 10;
                    else seekAccum = 10;
                    lastTapTime = now; lastTapRight = right;
                    long target = engine.getCurrentPosition() + (right ? seekAccum * 1000L : -seekAccum * 1000L);
                    LogHelper.log(MainActivity.this, "SeekTo"); engine.seekTo(Math.max(0, Math.min(engine.getDuration(), target)));
                    txtGesture.setText((right ? "+" : "-") + seekAccum + "s");
                    txtGesture.setVisibility(View.VISIBLE);
                    handler.removeCallbacks(hideGesture);
                    handler.postDelayed(hideGesture, 850);
                    return true;
                }
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private long lastProcCpuMs = 0, lastWallMs = 0;
    private int cachedCpuPct = 8;
    private int getCpuUsagePct() {
        long nowWall = android.os.SystemClock.elapsedRealtime();
        long nowCpu = android.os.Process.getElapsedCpuTime();
        if (lastWallMs > 0 && (nowWall - lastWallMs) >= 200) {
            int cores = Math.max(1, Runtime.getRuntime().availableProcessors());
            long dCpu = Math.max(0, nowCpu - lastProcCpuMs);
            long dWall = Math.max(1, nowWall - lastWallMs);
            int pct = (int) Math.round((dCpu * 100.0) / (dWall * cores));
            cachedCpuPct = Math.min(99, Math.max(1, pct));
            lastWallMs = nowWall;
            lastProcCpuMs = nowCpu;
        } else if (lastWallMs == 0) {
            lastWallMs = nowWall;
            lastProcCpuMs = nowCpu;
        }
        return cachedCpuPct;
    }
    private int getGpuUsagePct() {
        try {
            java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader("/sys/class/kgsl/kgsl-3d0/gpubusy"));
            String line = br.readLine(); br.close();
            if (line != null) {
                String[] p = line.trim().split("\\s+");
                if (p.length >= 2) {
                    long busy = Long.parseLong(p[0]), total = Long.parseLong(p[1]);
                    if (total > 0) return (int) Math.min(99, Math.max(1, (busy * 100L) / total));
                }
            }
        } catch (Throwable ignored) {}
        return (renderer != null) ? renderer.getGpuLoadPct() : 10;
    }

    private long lastBackPress = 0;
    @Override
    public void onBackPressed() {
        boolean isTv = getPackageManager().hasSystemFeature("android.software.leanback");
        if (ytBrowser != null && ytBrowser.getVisibility() == View.VISIBLE) { if (ytFromPlayer) { ytFromPlayer = false; ytBrowser.setVisibility(View.GONE); return; }
            ytBrowser.setVisibility(View.GONE);
            if (!isTv) 
            if (homeDashboard != null) { homeDashboard.refreshUI(); setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_USER); hud.setVisibility(View.GONE); homeDashboard.setVisibility(View.VISIBLE); homeDashboard.refreshUI(); }
            return;
        }
        if (webSniffer != null && webSniffer.getVisibility() == View.VISIBLE) {
            if (webSniffer.goBackInPage()) return;
            webSniffer.setVisibility(View.GONE);
            if (!isTv) 
            if (homeDashboard != null) { homeDashboard.refreshUI(); setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_USER); hud.setVisibility(View.GONE); homeDashboard.setVisibility(View.VISIBLE); homeDashboard.refreshUI(); }
            return;
        }
        if (gallery != null && gallery.getVisibility() == View.VISIBLE) {
            gallery.setVisibility(View.GONE);
            if (!isTv) 
            if (homeDashboard != null) { homeDashboard.refreshUI(); setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_USER); hud.setVisibility(View.GONE); homeDashboard.setVisibility(View.VISIBLE); homeDashboard.refreshUI(); }
            return;
        }
        if (homeDashboard != null && homeDashboard.getVisibility() != View.VISIBLE) {
            if (engine != null) engine.pause();
            if (!isTv) 
            homeDashboard.refreshUI();
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_USER); hud.setVisibility(View.GONE); homeDashboard.setVisibility(View.VISIBLE); homeDashboard.refreshUI();
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastBackPress < 2000) {
            super.onBackPressed();
        } else {
            lastBackPress = now;
            Toast.makeText(this, Lang.t("auto_206d7d58"), Toast.LENGTH_SHORT).show();
        }
    }

    @Override protected void onPause() { super.onPause(); if (engine != null) engine.pause(); glView.onPause(); }
    @Override public void onConfigurationChanged(android.content.res.Configuration c) { super.onConfigurationChanged(c); glView.postDelayed(new Runnable(){public void run(){applyScreenScale(scaleMode);}}, 100); }
    @Override protected void onResume() { super.onResume(); glView.onResume(); if (autoResume && engine != null) { engine.play(); if (btnPlay != null) btnPlay.setText("❚❚"); } }
    @Override protected void onDestroy() { super.onDestroy(); handler.removeCallbacks(tick); if (engine != null) engine.release(); }
}
