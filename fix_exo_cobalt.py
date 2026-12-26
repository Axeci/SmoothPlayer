p = "src/com/axeci/smoothplayer/ExoEngine.java"
s = open(p, encoding="utf-8").read()

old_merged = '''                            Map<String, String> h = new HashMap<>();
                            h.put("User-Agent", "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version");
                            h.put("Referer", "https://youtube.com");'''

new_merged = '''                            Map<String, String> h = new HashMap<>();
                            h.put("User-Agent", SmartTubeExtractor.activeUserAgent);'''

assert old_merged in s
s = s.replace(old_merged, new_merged, 1)

s = s.replace(
    'h.put("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36");',
    'h.put("User-Agent", u.contains("googlevideo") ? SmartTubeExtractor.activeUserAgent : "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36");',
    1
)
s = s.replace('if (!isStremio) {', 'if (!isStremio && !u.contains("googlevideo")) {', 1)

open(p, "w", encoding="utf-8").write(s)
print("OK ExoEngine sincronizado en playMergedFull y playUrlWithHeadersAndSubs")
