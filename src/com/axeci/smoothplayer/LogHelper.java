package com.axeci.smoothplayer;
import android.content.Context;
import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class LogHelper {
    public static synchronized void log(Context ctx, String msg) {
        if (ctx != null && !LiquidGlass.prefs(ctx).getBoolean("dev_log_enabled", false)) return;
        if (ctx == null) return;
        String line = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(new Date()) + " | " + msg + "\n";
        try {
            File f1 = new File("/sdcard/Download/SmoothPlayer_log.txt");
            FileWriter fw1 = new FileWriter(f1, true); fw1.write(line); fw1.close();
        } catch (Throwable ignored) {}
        try {
            File dir = ctx.getExternalFilesDir(null);
            if (dir != null) {
                FileWriter fw2 = new FileWriter(new File(dir, "SmoothPlayer_log.txt"), true);
                fw2.write(line); fw2.close();
            }
        } catch (Throwable ignored) {}
    }
}
