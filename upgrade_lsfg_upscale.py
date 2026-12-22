p = "jni/smooth_engine.cpp"
s = open(p).read()
pos = s.find("} else if (uMode == 5)")
i1 = s.rfind('"', 0, pos)
i2 = s.find('extern "C" JNIEXPORT jint')
pro_shader = """    } else if (uMode == 5) {
        vec2 px = vec2(1.0 / 640.0, 1.0 / 360.0);
        vec3 W = vec3(0.299, 0.587, 0.114);
        float cL = dot(curr.rgb, W), pL = dot(prev.rgb, W);
        float diffC = abs(cL - pL);
        float staticMask = 1.0 - smoothstep(0.006, 0.028, diffC);
        vec2 v = vec2(0.0);
        float minSad = diffC * 1.1;
        for (int i = 0; i < 16; i++) {
            float a = float(i) * 0.392699;
            vec2 d = vec2(cos(a), sin(a)) * px * 22.0;
            float s0 = abs(dot(texture2D(uPrevTex, clamp(vTexCoord - d*0.5, 0.002, 0.998)).rgb, W) - dot(texture2D(uCurrTex, clamp(vTexCoord + d*0.5, 0.002, 0.998)).rgb, W));
            float s1 = abs(dot(texture2D(uPrevTex, clamp(vTexCoord + vec2(px.x*4.0,0.0) - d*0.5, 0.002, 0.998)).rgb, W) - dot(texture2D(uCurrTex, clamp(vTexCoord + vec2(px.x*4.0,0.0) + d*0.5, 0.002, 0.998)).rgb, W));
            float s2 = abs(dot(texture2D(uPrevTex, clamp(vTexCoord + vec2(0.0,px.y*4.0) - d*0.5, 0.002, 0.998)).rgb, W) - dot(texture2D(uCurrTex, clamp(vTexCoord + vec2(0.0,px.y*4.0) + d*0.5, 0.002, 0.998)).rgb, W));
            float sad = (s0 + s1 + s2) / 3.0 + 0.004;
            if (sad < minSad) { minSad = sad; v = d; }
        }
        for (int j = 0; j < 8; j++) {
            float a = float(j) * 0.785398;
            vec2 d = v + vec2(cos(a), sin(a)) * px * 6.0;
            float s0 = abs(dot(texture2D(uPrevTex, clamp(vTexCoord - d*0.5, 0.002, 0.998)).rgb, W) - dot(texture2D(uCurrTex, clamp(vTexCoord + d*0.5, 0.002, 0.998)).rgb, W));
            float s1 = abs(dot(texture2D(uPrevTex, clamp(vTexCoord - vec2(px.x*2.0,px.y*2.0) - d*0.5, 0.002, 0.998)).rgb, W) - dot(texture2D(uCurrTex, clamp(vTexCoord - vec2(px.x*2.0,px.y*2.0) + d*0.5, 0.002, 0.998)).rgb, W));
            float sad = (s0 + s1) * 0.5 + 0.002;
            if (sad < minSad) { minSad = sad; v = d; }
        }
        for (int k = 0; k < 4; k++) {
            vec2 d = v + ((k==0)?vec2(px.x*1.5,0.0):(k==1)?vec2(-px.x*1.5,0.0):(k==2)?vec2(0.0,px.y*1.5):vec2(0.0,-px.y*1.5));
            float sad = abs(dot(texture2D(uPrevTex, clamp(vTexCoord - d*0.5, 0.002, 0.998)).rgb, W) - dot(texture2D(uCurrTex, clamp(vTexCoord + d*0.5, 0.002, 0.998)).rgb, W)) + 0.001;
            if (sad < minSad) { minSad = sad; v = d; }
        }
        vec4 fW = texture2D(uPrevTex, clamp(vTexCoord - v * uBlendFactor, 0.001, 0.999));
        vec4 bW = texture2D(uCurrTex, clamp(vTexCoord + v * (1.0 - uBlendFactor), 0.001, 0.999));
        float occ = 1.0 - smoothstep(0.12, 0.34, length(fW.rgb - bW.rgb));
        float cut = 1.0 - smoothstep(0.42, 0.58, diffC);
        vec4 interp = mix(bW, mix(fW, bW, uBlendFactor), occ);
        gl_FragColor = mix(curr, interp, cut * (1.0 - staticMask));
    }
    if (uEnhance == 1) {
        vec2 t = max(uTexelSize, vec2(1.0 / 960.0, 1.0 / 540.0));
        vec3 c  = gl_FragColor.rgb;
        vec3 n  = texture2D(uCurrTex, clamp(vTexCoord + vec2( 0.0,-t.y),0.001,0.999)).rgb;
        vec3 su = texture2D(uCurrTex, clamp(vTexCoord + vec2( 0.0, t.y),0.001,0.999)).rgb;
        vec3 e  = texture2D(uCurrTex, clamp(vTexCoord + vec2( t.x, 0.0),0.001,0.999)).rgb;
        vec3 w  = texture2D(uCurrTex, clamp(vTexCoord + vec2(-t.x, 0.0),0.001,0.999)).rgb;
        vec3 nw = texture2D(uCurrTex, clamp(vTexCoord + vec2(-t.x,-t.y),0.001,0.999)).rgb;
        vec3 ne = texture2D(uCurrTex, clamp(vTexCoord + vec2( t.x,-t.y),0.001,0.999)).rgb;
        vec3 sw = texture2D(uCurrTex, clamp(vTexCoord + vec2(-t.x, t.y),0.001,0.999)).rgb;
        vec3 se = texture2D(uCurrTex, clamp(vTexCoord + vec2( t.x, t.y),0.001,0.999)).rgb;
        vec3 mn = min(c, min(min(n, su), min(e, w)));
        vec3 mx = max(c, max(max(n, su), max(e, w)));
        vec3 amp = clamp(min(mn, 1.0 - mx) / max(mx, vec3(0.001)), 0.0, 1.0);
        vec3 wCas = -1.0 / mix(vec3(8.0), vec3(4.2), sqrt(amp));
        vec3 cas = clamp((c + (n + su + e + w) * wCas) / (1.0 + 4.0 * wCas), 0.0, 1.0);
        vec3 diag = (nw + ne + sw + se) * 0.25;
        vec3 up = clamp(cas + (cas - diag) * 1.45, 0.0, 1.0);
        up = clamp((up - 0.5) * 1.16 + 0.5, 0.0, 1.0);
        float l = dot(up, vec3(0.299, 0.587, 0.114));
        gl_FragColor = vec4(clamp(mix(vec3(l), up, 1.18), 0.0, 1.0), 1.0);
    }
}"""
body = "\n".join('"' + l.rstrip() + '\\n"' for l in pro_shader.splitlines()) + ";\n\n"
assert pos != -1 and i1 != -1 and i2 != -1, "No se encontro bloque"
open(p, "w").write(s[:i1] + body + s[i2:])
print("OK LSFG 3 niveles y Escalador 1080p/2K")
