import os, re, hashlib

try:
    from deep_translator import GoogleTranslator
except ImportError:
    os.system("pip install -q deep-translator")
    from deep_translator import GoogleTranslator

SRC_DIR = "src/com/axeci/smoothplayer"
LANG_FILE = os.path.join(SRC_DIR, "Lang.java")

with open(LANG_FILE, "r", encoding="utf-8") as f:
    lang_code = f.read()

cache = {}
def tr(text, target):
    k = (text, target)
    if k in cache:
        return cache[k]
    try:
        prefix = ""
        suffix = ""
        core = text
        m_pre = re.match(r'^([^\w\sáéíóúñÁÉÍÓÚÑ]+\s*)', core)
        if m_pre:
            prefix = m_pre.group(1)
            core = core[len(prefix):]
        for sfx in [" >", " ›", ": ", ":"]:
            if core.endswith(sfx):
                suffix = sfx
                core = core[:-len(sfx)]
                break
        res = GoogleTranslator(source="es", target=target).translate(core) if core.strip() else core
        if not res:
            res = core
        res = prefix + res + suffix
    except Exception:
        res = text
    res = res.replace("\\", "\\\\").replace('"', '\\"').replace("\n", "\\n")
    cache[k] = res
    return res

# 1. Traducir entradas existentes en Lang.java donde EN, ZH o PT quedaron iguales a ES
def fix_existing(m):
    key, es, en, zh, pt = m.group(1), m.group(2), m.group(3), m.group(4), m.group(5)
    if key.startswith("auto_") or en == es or zh == es or pt == es:
        if len(es.strip()) >= 2:
            en = tr(es, "en")
            zh = tr(es, "zh-CN")
            pt = tr(es, "pt")
    return f'D.put("{key}", new String[]{{"{es}", "{en}", "{zh}", "{pt}"}});'

lang_code = re.sub(
    r'D\.put\("([^"]+)",\s*new String\[\]\{"((?:\\.|[^"\\])*)",\s*"((?:\\.|[^"\\])*)",\s*"((?:\\.|[^"\\])*)",\s*"((?:\\.|[^"\\])*)"\}\);',
    fix_existing,
    lang_code
)

existing_es = {}
for m in re.finditer(r'D\.put\("([^"]+)",\s*new String\[\]\{"((?:\\.|[^"\\])*)"', lang_code):
    existing_es[m.group(2)] = m.group(1)

TECH_EXACT = {
    "auto", "es", "en", "zh", "pt", "on", "off", "ok", "id", "url", "uri", "GET", "POST", "HEAD",
    "UTF-8", "Range", "User-Agent", "Referer", "Cookie", "Accept", "Host", "Connection", "close",
    "keep-alive", "Android", "YouTube", "SmoothPlayer", "LiquidGlass", "ExoPlayer", "MediaCodec",
    "OpenGL", "MEMC", "FPS", "FHD", "HD", "4K", "SD", "AV1", "HEVC", "AVC", "AAC", "Opus", "VTT",
    "Original", "Zoom", "Dark", "Light", "Auto", "Reset", "X2", "X3", "X4", "ON", "OFF", "0", "1"
}

def is_translatable_spanish(s):
    if not s or len(s.strip()) < 2 or len(s) > 140:
        return False
    st = s.strip()
    if st in TECH_EXACT:
        return False
    if any(x in s for x in ["http://", "https://", "://", "android.", "androidx.", "com.", "org.", "java.", "javax.",
                            "video/", "audio/", "text/", "image/", "application/", "UTF-8", "Mozilla/", "Chrome/",
                            "Cobalt/", "SELECT ", "FROM ", "WHERE ", "javascript:", "document.", "window.",
                            "function(", "var ", "const ", "let ", "<div>", "<span>", "-->", "fmt=", "tlang=",
                            "app_", "pref_", "smooth_", "youtube.com", "youtu.be", "googlevideo", "127.0.0.1",
                            "localhost", "intent.", "action.", "extra.", "permission.", "feature.", "leanback",
                            "%.1f", "%.0f", "%d", "%s", "\\n", "\\r", "\\t", "\\d", "\\s", "\\w", "[TICK]"]):
        return False
    if re.match(r'^[\d\s\W_]+$', s) or re.match(r'^[a-z0-9_.-]+$', s) or re.match(r'^#[0-9A-Fa-f]{6,8}$', st):
        return False
    if len([c for c in s if c.isalpha()]) < 3:
        return False
    low = " " + re.sub(r'[^\w\sáéíóúñÁÉÍÓÚÑ]', ' ', s.lower()) + " "
    es_words = [
        "á", "é", "í", "ó", "ú", "ñ", "¿", "¡",
        " de ", " del ", " la ", " el ", " los ", " las ", " en ", " para ", " con ", " sin ", " por ", " al ",
        " un ", " una ", " que ", " o ", " y ", " se ", " no ", " sí ", " más ", " menos ",
        " video ", " videos ", " vídeo ", " vídeos ", " audio ", " audios ", " subtítulo ", " subtitulos ", " subtítulos ",
        " menú ", " menu ", " enlace ", " abrir ", " cerrar ", " cancelar ", " aceptar ", " guardar ", " buscar ",
        " velocidad ", " brillo ", " volumen ", " pantalla ", " completa ", " ajustes ", " inicio ", " cuenta ",
        " reproducir ", " reproducción ", " cargando ", " error ", " historial ", " favoritos ", " carpeta ", " carpetas ",
        " archivo ", " archivos ", " calidad ", " idioma ", " idiomas ", " tema ", " oscuro ", " claro ", " fondo ",
        " imagen ", " imágenes ", " restaurar ", " aplicar ", " seleccionar ", " elegir ", " pista ", " pistas ",
        " ninguna ", " ninguno ", " siguiente ", " anterior ", " pausa ", " pausar ", " continuar ", " salir ",
        " atrás ", " todo ", " todos ", " todas ", " reciente ", " recientes ", " limpiar ", " borrar ", " eliminar ",
        " copiar ", " pegar ", " compartir ", " fuente ", " salida ", " pérdida ", " caídos ", " códec ", " búfer ",
        " motor ", " activo ", " nativo ", " multiplicador ", " generar ", " automático ", " visibilidad ", " quitar ",
        " personalizado ", " rosa ", " escribe ", " pega ", " barra ", " superior ", " detectarlo ", " mis ", " mi "
    ]
    return any(w in low for w in es_words)

new_entries = []
for fn in sorted(os.listdir(SRC_DIR)):
    if not fn.endswith(".java") or fn == "Lang.java":
        continue
    fp = os.path.join(SRC_DIR, fn)
    with open(fp, "r", encoding="utf-8") as f:
        code = f.read()
    orig = code
    out = []
    pos = 0
    for m in re.finditer(r'"((?:\\.|[^"\\])*)"', code):
        start, end = m.span()
        txt = m.group(1)
        before = code[max(0, start - 25):start]
        if ("Lang.t(" in before or "case " in before or "@" in before
                or "getString(" in before or "putString(" in before
                or "getInt(" in before or "putInt(" in before
                or "getBoolean(" in before or "putBoolean(" in before
                or "getFloat(" in before or "putFloat(" in before
                or "hasSystemFeature(" in before or "getPackageManager" in before):
            out.append(code[pos:end])
            pos = end
            continue
        if is_translatable_spanish(txt):
            if txt in existing_es:
                key = existing_es[txt]
            else:
                key = "auto_" + hashlib.md5(txt.encode("utf-8")).hexdigest()[:8]
                existing_es[txt] = key
                new_entries.append(f'        D.put("{key}", new String[]{{"{txt}", "{tr(txt, "en")}", "{tr(txt, "zh-CN")}", "{tr(txt, "pt")}"}});')
            out.append(code[pos:start] + f'Lang.t("{key}")')
            pos = end
        else:
            out.append(code[pos:end])
            pos = end
    out.append(code[pos:])
    code = "".join(out)
    if code != orig:
        with open(fp, "w", encoding="utf-8") as f:
            f.write(code)

if new_entries:
    marker = '        D.put("no_tracks",'
    idx = lang_code.find(marker)
    if idx != -1:
        lang_code = lang_code[:idx] + "\n".join(new_entries) + "\n" + lang_code[idx:]

with open(LANG_FILE, "w", encoding="utf-8") as f:
    f.write(lang_code)
print("OK translate_app.py actualizado (traduce entradas auto_ pendientes en GitHub Actions)")
