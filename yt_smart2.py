p = "src/com/axeci/smoothplayer/RealYtExtractor.java"
s = open(p, encoding="utf-8").read()

# 1. Agregar header Authorization SAPISIDHASH en tryInnerTube
old_ck = 'if (ck != null && !ck.isEmpty()) rb.header("Cookie", ck);'
new_ck = 'if (ck != null && !ck.isEmpty()) { rb.header("Cookie", ck); String auth = buildSapisidAuth(ck, "https:" + s + s + "www" + d + "youtube" + d + "com"); if (!auth.isEmpty()) rb.header("Authorization", auth); }'
assert old_ck in s
s = s.replace(old_ck, new_ck, 1)

# 2. Capturar pistas de audio completas y registrar historial dentro de tryInnerTube
old_audio = '''                    if (!u.isEmpty() && m.startsWith("audio/")) {
                        int br = f.optInt("bitrate", 0);
                        if (m.contains("mp4a") && br >= bestBr) { bestAudio = u; bestBr = br; }
                        else if (bestAudio.isEmpty()) bestAudio = u;
                    }'''

new_audio = '''                    if (!u.isEmpty() && m.startsWith("audio/")) {
                        int br = f.optInt("bitrate", 0);
                        if (m.contains("mp4a") && br >= bestBr) { bestAudio = u; bestBr = br; }
                        else if (bestAudio.isEmpty()) bestAudio = u;
                        JSONObject at = f.optJSONObject("audioTrack");
                        String aName = at != null ? at.optString("displayName", "") : "";
                        if (aName.isEmpty()) aName = (m.contains("mp4a") ? "AAC " : "Opus ") + (br / 1000) + " kbps";
                        if (!lastAudioLabels.contains(aName)) { lastAudioLabels.add(aName); lastAudioUrls.add(u); }
                    }'''

assert old_audio in s
s = s.replace(old_audio, new_audio, 1)

s = s.replace(
    "final String fa = bestAudio;",
    "captureAndPingHistory(root);\n                    final String fa = bestAudio;",
    1
)

# 3. Ejecutar tryInnerTube PRIMERO en extractInternal antes que NewPipeExtractor
s = s.replace(
    "// Intento 1: NewPipeExtractor oficial",
    "if (tryInnerTube(vid, hasHardwareAv1(), main, cb, d, s)) return;\n                // Intento 2: NewPipeExtractor respaldo",
    1
)

open(p, "w", encoding="utf-8").write(s)
print("OK Bloque 2/3 aplicado")
