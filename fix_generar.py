p = "jni/smooth_engine.cpp"
s = open(p).read()
i1 = s.find('"        } else if (uMode == 3) {')
if i1 == -1: i1 = s.find('        } else if (uMode == 3) {')
i2 = s.find('"        } else if (uMode == 5) {')
lines = [
    '        } else if (uMode == 3) {',
    '            float diff = length(curr.rgb - prev.rgb);',
    '            float cut = 1.0 - smoothstep(0.16, 0.34, diff);',
    '            vec2 ePx = vec2(1.0 / 960.0, 1.0 / 540.0);',
    '            float edge = length(texture2D(uCurrTex, clamp(vTexCoord + vec2(ePx.x, 0.0), 0.001, 0.999)).rgb - curr.rgb) +',
    '                         length(texture2D(uCurrTex, clamp(vTexCoord + vec2(0.0, ePx.y), 0.001, 0.999)).rgb - curr.rgb);',
    '            float edgeGuard = 1.0 - smoothstep(0.06, 0.22, edge);',
    '            float t = uBlendFactor * uBlendFactor * (3.0 - 2.0 * uBlendFactor);',
    '            float weight = cut * (0.28 + 0.72 * edgeGuard);',
    '            gl_FragColor = mix(curr, mix(prev, curr, t), weight);'
]
block = "".join('"' + l + '\\n"\n' for l in lines)
assert i1 != -1 and i2 != -1
open(p, "w").write(s[:i1] + block + s[i2:])
print("OK shader corregido")
