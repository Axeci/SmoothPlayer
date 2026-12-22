p = "src/com/axeci/smoothplayer/RealYtExtractor.java"
s = open(p).read()

old_ret = """            final String t = info.getName(), a = bestAudio;
            main.post(new Runnable() { public void run() { cb.onExtracted(t, labels, vUrls, a); } });
            return;"""

new_ret = """            if (labels.size() >= 2) {
                final String t = info.getName(), a = bestAudio;
                main.post(new Runnable() { public void run() { cb.onExtracted(t, labels, vUrls, a); } });
                return;
            }"""

assert old_ret in s, "No se encontro bloque return"
open(p, "w").write(s.replace(old_ret, new_ret))
print("OK Multi-calidad activada")
