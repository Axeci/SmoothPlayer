package com.axeci.smoothplayer;
import android.content.Context;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileWriter;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class LogHelper {
    private static volatile boolean watcherStarted = false;

    public static void init(final Context ctx) {
        if (ctx == null || watcherStarted) return;
        watcherStarted = true;
        final Context appCtx = ctx.getApplicationContext();
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                StringWriter sw = new StringWriter();
                e.printStackTrace(new PrintWriter(sw));
                log(appCtx, "CRASH [" + t.getName() + "]: " + sw.toString());
                if (prev != null) prev.uncaughtException(t, e);
            }
        });
        Thread th = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    int pid = android.os.Process.myPid();
                    Process p = Runtime.getRuntime().exec(new String[]{"logcat", "-v", "time", "--pid=" + pid});
                    BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
                    String line;
                    while ((line = br.readLine()) != null) {
                        if (!LiquidGlass.prefs(appCtx).getBoolean("dev_log_enabled", false)) {
                            Thread.sleep(1000);
                            continue;
                        }
                        if (line.contains("ExoPlayer") || line.contains("MediaCodec") || line.contains("AudioTrack")
                                || line.contains("Http") || line.contains("Buffer") || line.contains("Surface")
                                || line.contains("SmoothPlayer") || line.contains(" E ") || line.contains(" W ")) {
                            writeRaw(appCtx, "[SYS] " + line + "\n");
                        }
                    }
                } catch (Throwable ignored) {}
            }
        }, "SmoothLogWatcher");
        th.setDaemon(true);
        th.start();
    }

    public static synchronized void log(Context ctx, String msg) {
        if (ctx != null && !LiquidGlass.prefs(ctx).getBoolean("dev_log_enabled", false)) return;
        if (ctx == null) return;
        String line = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(new Date()) + " | " + msg + "\n";
        writeRaw(ctx, line);
    }

    private static synchronized void writeRaw(Context ctx, String text) {
        try {
            File f1 = new File("/sdcard/Download/SmoothPlayer_log.txt");
            if (f1.exists() && f1.length() > 2 * 1024 * 1024) f1.delete();
            FileWriter fw1 = new FileWriter(f1, true); fw1.write(text); fw1.close();
        } catch (Throwable ignored) {}
        try {
            File dir = ctx.getExternalFilesDir(null);
            if (dir != null) {
                File f2 = new File(dir, "SmoothPlayer_log.txt");
                if (f2.exists() && f2.length() > 2 * 1024 * 1024) f2.delete();
                FileWriter fw2 = new FileWriter(f2, true); fw2.write(text); fw2.close();
            }
        } catch (Throwable ignored) {}
    }
}
