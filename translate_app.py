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

existing_es = {}
for m in re.finditer(r'D\.put\("([^"]+)",\s*new String\[\]\{"((?:\\.|[^"\\])*)"', lang_code):
    existing_es[m.group(2)] = m.group(1)

cache = {}
def tr(text, target):
    k = (text, target)
    if k in cache:
        return cache[k]
    try:
        res = GoogleTranslator(source="es", target=target).translate(text)
        if not res:
            res = text
    except Exception:
        res = text
    res = res.replace("\\", "\\\\").replace('"', '\\"').replace("\n", "\\n")
    cache[k] = res
    return res

def is_ui_spanish(s):
    if not s or len(s) < 2 or len(s) > 90:
        return False
    if any(x in s for x in ["http://", "https://", "android.", "com.", "video/", "audio/", "application/", "UTF-8", "Mozilla", "SELECT", "%", "{", "}", "()", "px", "dp", "0x", "v1.", "FPS", "MEMC", "FHD", "HD", "4K", "AUTO"]):
        return False
    if re.match(r'^[\d\s\W_]+$', s):
        return False
    letters = [c for c in s if c.isalpha()]
    if len(letters) < 2:
        return False
    spanish_markers = ["á", "é", "í", "ó", "ú", "ñ", "¿", "¡", " de ", " del ", " la ", " el ", " los ", " las ", " en ", " para ", " con ", " sin ", " por ", " al ", " un ", " una ", " vídeo", " video", "audio", "subt", "menú", "menu", "enlace", "abrir", "cerrar", "cancelar", "aceptar", "guardar", "buscar", "velocidad", "brillo", "volumen", "pantalla", "ajustes", "inicio", "reproduc", "cargando", "error", "historial", "favorit", "carpeta", "archivo", "calidad", "idioma", "tema", "oscuro", "claro", "fondo", "imagen", "restaurar", "aplicar", "seleccion", "elegir", "pista", "ningun", "siguiente", "anterior", "pausa", "continuar", "salir", "atrás", "todo", "reciente", "limpiar", "borrar", "eliminar", "copiar", "pegar", "compartir"]
    low = " " + s.lower() + " "
    return any(w in low for w in spanish_markers)

new_entries = []
patterns = [
    r'(\.setText\(\s*)"((?:\\.|[^"\\])*)"(\s*\))',
    r'(\.setHint\(\s*)"((?:\\.|[^"\\])*)"(\s*\))',
    r'(\.setTitle\(\s*)"((?:\\.|[^"\\])*)"(\s*\))',
    r'(\.setMessage\(\s*)"((?:\\.|[^"\\])*)"(\s*\))',
    r'(Toast\.makeText\([^,]+,\s*)"((?:\\.|[^"\\])*)"(\s*,)',
    r'(makeRow\([^,]+,\s*[^,]+,\s*)"((?:\\.|[^"\\])*)"(\s*,)',
    r'(makeRow\([^,]+,\s*[^,]+,\s*[^,]+,\s*)"((?:\\.|[^"\\])*)"(\s*,)',
]

for fn in sorted(os.listdir(SRC_DIR)):
    if not fn.endswith(".java") or fn == "Lang.java":
        continue
    fp = os.path.join(SRC_DIR, fn)
    with open(fp, "r", encoding="utf-8") as f:
        code = f.read()
    orig = code

    for pat in patterns:
        def repl(m):
            pre, txt, post = m.group(1), m.group(2), m.group(3)
            if not is_ui_spanish(txt):
                return m.group(0)
            if txt in existing_es:
                key = existing_es[txt]
            else:
                key = "auto_" + hashlib.md5(txt.encode("utf-8")).hexdigest()[:8]
                existing_es[txt] = key
                en = tr(txt, "en")
                zh = tr(txt, "zh-CN")
                pt = tr(txt, "pt")
                new_entries.append(f'        D.put("{key}", new String[]{{"{txt}", "{en}", "{zh}", "{pt}"}});')
            return f'{pre}Lang.t("{key}"){post}'
        code = re.sub(pat, repl, code)

    if code != orig:
        with open(fp, "w", encoding="utf-8") as f:
            f.write(code)
        print(f"Actualizado: {fn}")

if new_entries:
    marker = '        D.put("no_tracks",'
    idx = lang_code.find(marker)
    if idx != -1:
        lang_code = lang_code[:idx] + "\n".join(new_entries) + "\n" + lang_code[idx:]
        with open(LANG_FILE, "w", encoding="utf-8") as f:
            f.write(lang_code)
        print(f"Agregadas {len(new_entries)} traducciones nuevas a Lang.java")
else:
    print("No se encontraron textos nuevos sin traducir")
