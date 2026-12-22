import os, glob

out_dir = "/sdcard/Download/SmoothPlayer_Codigo_IA"
os.makedirs(out_dir, exist_ok=True)

def read_safe(path):
    if not os.path.exists(path):
        return f"[ARCHIVO NO ENCONTRADO: {path}]\n"
    with open(path, "r", encoding="utf-8", errors="replace") as f:
        return f.read()

readme = """====================================================================
PROYECTO: SmoothPlayer (com.axeci.smoothplayer.v2)
ENTORNO DE COMPILACION: Termux en Android 16 (Axion OS, arm64-v8a)
SIN ANDROID STUDIO NI GRADLE (Compilacion directa con aapt2, javac, d8, zipalign y apksigner)
====================================================================

1. OBJETIVO DE LA APLICACION:
- Reproductor de video para Android (compatible desde Android 9 hasta Android 16) con interfaz minimalista estilo Liquid Glass azul translucido.
- Motor grafico en C++ / OpenGL ES 2.0 (libsmooth_engine.so) con 4 modos en tiempo real:
  * Modo 0 (Nativo Off): Video original sin modificar.
  * Modo 1 (Interpolar): Interpolacion temporal suave a 60 FPS con mascara anti-ghosting.
  * Modo 2 (Interpolar 120fps): Interpolacion hasta 120 Hz desbloqueando Display.Mode maximo.
  * Modo 3 (Generar): Estimacion de movimiento por bloques coherentes (128x72) estilo SVPlayer.
- Gestor interno de videos locales con miniaturas reales (VideoGallery.java).
- Navegador nativo de YouTube integrado (YouTubeBrowser.java) con buscador, Inicio, Suscripciones, Historial, inicio de sesion con Google (cookies compartidas) y selector de calidad en el reproductor.

2. LO QUE ESTAMOS INTENTANDO SOLUCIONAR AHORA MISMO:
- Al tocar un video dentro de YouTubeBrowser.java, queremos que extraiga las URLs reales de video+audio (o HLS) con todas sus calidades (1080p, 720p, 480p, 360p) y lo abra DIRECTAMENTE en el reproductor OpenGL (MainActivity) en lugar de abrir el reproductor web de YouTube.
- FALLO ACTUAL EN COMPILACION:
  * Intentamos integrar NewPipeExtractor (RealYtExtractor.java) descargando los .jar en libs/, pero JitPack devolvio 0 KB para newpipe.jar (los demas jars: rhino.jar, okhttp.jar, okio.jar, kotlin.jar, nanojson.jar SI descargaron bien).
  * Ademas, en RealYtExtractor.java hubo conflicto de nombres entre okhttp3.Request/Response y org.schabi.newpipe.extractor.downloader.Request/Response.
  * IMPORTANTE PARA LA IA QUE LEA ESTO: En este entorno (Axion OS), las peticiones de red directas desde Java puro a veces sufren bloqueos DNS/firewall si no pasan por el WebView o si no tienen permisos de red activos, mientras que el WebView (engineWeb en YouTubeBrowser.java) SI tiene acceso total a Internet y cookies de sesion.

3. INDICE DE ARCHIVOS DE CODIGO EN ESTA CARPETA:
- 01_MANIFEST_Y_BUILD.txt -> AndroidManifest.xml, build.sh y estado de libs/
- 02_MOTOR_NATIVO_CPP_Y_OPENGL.txt -> jni/smooth_engine.cpp, NativeEngine.java, VideoRenderer.java
- 03_INTERFAZ_PRINCIPAL_Y_GALERIA.txt -> MainActivity.java, VideoGallery.java
- 04_YOUTUBE_Y_EXTRACTORES.txt -> YouTubeBrowser.java, RealYtExtractor.java, StreamExtractor.java
"""

with open(f"{out_dir}/00_LEEME_CONTEXTO_Y_PROBLEMAS.txt", "w", encoding="utf-8") as f:
    f.write(readme)

libs_info = "\n".join([f" - {os.path.basename(p)}: {os.path.getsize(p)//1024} KB" for p in sorted(glob.glob("libs/*"))])
doc1 = f"=== LIBRERIAS EN libs/ ===\n{libs_info}\n\n=== AndroidManifest.xml ===\n{read_safe('AndroidManifest.xml')}\n\n=== build.sh ===\n{read_safe('build.sh')}\n"
with open(f"{out_dir}/01_MANIFEST_Y_BUILD.txt", "w", encoding="utf-8") as f:
    f.write(doc1)

doc2 = f"=== jni/smooth_engine.cpp ===\n{read_safe('jni/smooth_engine.cpp')}\n\n=== NativeEngine.java ===\n{read_safe('src/com/axeci/smoothplayer/NativeEngine.java')}\n\n=== VideoRenderer.java ===\n{read_safe('src/com/axeci/smoothplayer/VideoRenderer.java')}\n"
with open(f"{out_dir}/02_MOTOR_NATIVO_CPP_Y_OPENGL.txt", "w", encoding="utf-8") as f:
    f.write(doc2)

doc3 = f"=== MainActivity.java ===\n{read_safe('src/com/axeci/smoothplayer/MainActivity.java')}\n\n=== VideoGallery.java ===\n{read_safe('src/com/axeci/smoothplayer/VideoGallery.java')}\n"
with open(f"{out_dir}/03_INTERFAZ_PRINCIPAL_Y_GALERIA.txt", "w", encoding="utf-8") as f:
    f.write(doc3)

doc4 = f"=== YouTubeBrowser.java ===\n{read_safe('src/com/axeci/smoothplayer/YouTubeBrowser.java')}\n\n=== RealYtExtractor.java ===\n{read_safe('src/com/axeci/smoothplayer/RealYtExtractor.java')}\n\n=== StreamExtractor.java ===\n{read_safe('src/com/axeci/smoothplayer/StreamExtractor.java')}\n"
with open(f"{out_dir}/04_YOUTUBE_Y_EXTRACTORES.txt", "w", encoding="utf-8") as f:
    f.write(doc4)

print("Documentacion exportada a:", out_dir)
