import os

SRC = "src/com/axeci/smoothplayer"

# 1. VideoRenderer.java: en Perfil TV ejecutar FBO + glReadPixels solo 1 de cada 3 frames para alcanzar 55-60 FPS reales
pv = os.path.join(SRC, "VideoRenderer.java")
vc = open(pv, encoding="utf-8").read()

vc = vc.replace(
    "boolean runFlowNow = !NativeEngine.isTvProfile() || ((tvSkipCounter++ & 1) == 0);\n                if (hasPrev && runFlowNow) {",
    "if (hasPrev) {"
)
vc = vc.replace(
    "if (fgMode > 0) {\n                if (hasPrev) {",
    "boolean runFlowNow = !NativeEngine.isTvProfile() || ((tvSkipCounter++ % 3) == 0);\n            if (fgMode > 0 && runFlowNow) {\n                if (hasPrev) {"
)

open(pv, "w", encoding="utf-8").write(vc)

# 2. MainActivity.java: copiar la imagen de fondo elegida a getFilesDir()/custom_bg.jpg para que sobreviva a actualizaciones
pm = os.path.join(SRC, "MainActivity.java")
mc = open(pm, encoding="utf-8").read()

old_bg_save = 'LiquidGlass.prefs(this).edit().putString("custom_bg_uri", uri.toString()).apply();'
new_bg_save = '''String savedUri = uri.toString();
                try {
                    java.io.InputStream in = getContentResolver().openInputStream(uri);
                    if (in != null) {
                        java.io.File dst = new java.io.File(getFilesDir(), "custom_bg.jpg");
                        java.io.FileOutputStream out = new java.io.FileOutputStream(dst);
                        byte[] buf = new byte[8192]; int n;
                        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                        out.close(); in.close();
                        savedUri = android.net.Uri.fromFile(dst).toString();
                    }
                } catch (Throwable ignored) {}
                LiquidGlass.prefs(this).edit().putString("custom_bg_uri", savedUri).apply();'''

assert old_bg_save in mc, "No se encontro old_bg_save"
mc = mc.replace(old_bg_save, new_bg_save, 1)

open(pm, "w", encoding="utf-8").write(mc)
print("OK Perfil TV 60 FPS (glReadPixels 1/3) + Fondo persistente en getFilesDir()")
