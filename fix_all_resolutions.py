p = "src/com/axeci/smoothplayer/RealYtExtractor.java"
s = open(p).read()

i1 = s.find("final List<String> labels = new ArrayList<>();")
i2 = s.find("final String t = info.getName()", i1)
new_block = """final List<String> labels = new ArrayList<>(), vUrls = new ArrayList<>();
            boolean hwAv1 = hasHardwareAv1();
            for (VideoStream vs : info.getVideoOnlyStreams()) {
                if (vs.getContent() == null || vs.getContent().isEmpty()) continue;
                String res = vs.getResolution();
                if (res == null || res.isEmpty()) continue;
                String suf = (vs.getFormat() != null) ? vs.getFormat().getSuffix() : "";
                String codec = (vs.getCodec() != null) ? vs.getCodec().toLowerCase() : "";
                if (!hwAv1 && codec.contains("av01")) continue;
                if ("mp4".equalsIgnoreCase(suf) || "webm".equalsIgnoreCase(suf)) {
                    String q = res + " (HQ)";
                    int idx = labels.indexOf(q);
                    if (idx == -1) { labels.add(q); vUrls.add(vs.getContent()); }
                    else if (codec.contains("avc1")) { vUrls.set(idx, vs.getContent()); }
                }
            }
            for (VideoStream vs : info.getVideoStreams()) {
                if (vs.getContent() == null || vs.getContent().isEmpty()) continue;
                String res = vs.getResolution();
                if (res != null && !res.isEmpty() && !labels.contains(res) && !labels.contains(res + " (HQ)")) {
                    labels.add(res); vUrls.add(vs.getContent());
                }
            }
            String bestAudio = "";
            for (AudioStream as : info.getAudioStreams()) {
                if (as.getContent() != null && !as.getContent().isEmpty()) {
                    bestAudio = as.getContent();
                    if (as.getFormat() != null && "m4a".equalsIgnoreCase(as.getFormat().getSuffix())) break;
                }
            }
            """
assert i1 != -1 and i2 != -1
open(p, "w").write(s[:i1] + new_block + s[i2:])
print("OK Todas las resoluciones capturadas")
