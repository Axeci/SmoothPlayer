package com.axeci.smoothplayer;

import android.opengl.GLES20;

public class NativeEngine {
    private static boolean loaded = false;
    static {
        try { System.loadLibrary("smooth_engine"); loaded = true; } catch (Throwable ignored) {}
    }
    public static native int nativeInitShader();

    private static final String VS =
        "attribute vec4 aPosition;\n" +
        "attribute vec2 aTexCoord;\n" +
        "varying vec2 vTexCoord;\n" +
        "void main() { gl_Position = aPosition; vTexCoord = aTexCoord; }\n";

    private static final String FS =
        "#extension GL_OES_EGL_image_external : require\n" +
        "precision highp float;\n" +
        "varying vec2 vTexCoord;\n" +
        "uniform samplerExternalOES uCurrTex;\n" +
        "uniform sampler2D uPrevTex;\n" +
        "uniform float uBlendFactor;\n" +
        "uniform int uMode;\n" +
        "uniform int uEnhance;\n" +
        "uniform int uFsrMode;\n" +
        "uniform vec2 uTexelSize;\n" +
        "vec4 samplePrev(vec2 uv) { vec2 c = clamp(uv, 0.001, 0.999); return texture2D(uPrevTex, vec2(c.x, 1.0 - c.y)); }\n" +
        "void main() {\n" +
        "    vec4 curr = texture2D(uCurrTex, vTexCoord);\n" +
        "    gl_FragColor = curr;\n" +
        "    if (uMode != 0 && uBlendFactor > 0.01) {\n" +
        "        vec4 prev = samplePrev(vTexCoord);\n" +
        "        if (uMode == 1 || uMode == 2) {\n" +
        "            float th = (uMode == 2) ? 0.14 : 0.16;\n" +
        "            float mask = 1.0 - smoothstep(0.02, th, length(curr.rgb - prev.rgb));\n" +
        "            gl_FragColor = mix(curr, mix(prev, curr, uBlendFactor), mask);\n" +
                                        "        } else if (uMode == 3) {\n" +
        "            vec3 W = vec3(0.299, 0.587, 0.114);\n" +
        "            float dC = abs(dot(curr.rgb, W) - dot(prev.rgb, W));\n" +
        "            float sceneCut = 1.0 - smoothstep(0.30, 0.52, dC);\n" +
        "            vec2 px = vec2(1.0 / 320.0, 1.0 / 180.0) * 3.8;\n" +
        "            vec2 off = px * 0.65;\n" +
        "            vec2 mv = vec2(0.0);\n" +
        "            float best = dC * 0.96;\n" +
        "            for (int i = 0; i < 8; i++) {\n" +
        "                float a = float(i) * 0.785398;\n" +
        "                vec2 d = vec2(cos(a), sin(a)) * px;\n" +
        "                vec2 h = d * 0.5;\n" +
        "                float e0 = abs(dot(samplePrev(vTexCoord - h).rgb, W) - dot(texture2D(uCurrTex, clamp(vTexCoord + h, 0.002, 0.998)).rgb, W));\n" +
        "                float e1 = abs(dot(samplePrev(vTexCoord + off - h).rgb, W) - dot(texture2D(uCurrTex, clamp(vTexCoord + off + h, 0.002, 0.998)).rgb, W));\n" +
        "                float e2 = abs(dot(samplePrev(vTexCoord - off - h).rgb, W) - dot(texture2D(uCurrTex, clamp(vTexCoord - off + h, 0.002, 0.998)).rgb, W));\n" +
        "                float sad = (e0 + e1 + e2) * 0.3333 + 0.005;\n" +
        "                if (sad < best) { best = sad; mv = d; }\n" +
        "            }\n" +
        "            float t = clamp(pow(max(0.001, uBlendFactor), 0.88), 0.0, 1.0);\n" +
        "            vec4 fW = samplePrev(vTexCoord - mv * t);\n" +
        "            vec4 bW = texture2D(uCurrTex, clamp(vTexCoord + mv * (1.0 - t), 0.001, 0.999));\n" +
        "            float match = 1.0 - smoothstep(0.025, 0.11, length(fW.rgb - bW.rgb));\n" +
        "            vec4 warped = mix(fW, bW, t);\n" +
        "            vec4 linear = mix(prev, curr, t);\n" +
        "            gl_FragColor = mix(curr, mix(linear, warped, match), sceneCut);\n" +
        "        }\n" +
"    }\n" +
        "    int scaler = (uFsrMode > 0) ? uFsrMode : (uEnhance == 1 ? 1 : 0);\n" +
        "    if (scaler > 0) {\n" +
        "        vec2 t = vec2(1.0 / 1280.0, 1.0 / 720.0);\n" +
        "        vec3 c = gl_FragColor.rgb;\n" +
        "        vec3 n = texture2D(uCurrTex, clamp(vTexCoord + vec2(0.0,-t.y),0.001,0.999)).rgb;\n" +
        "        vec3 s = texture2D(uCurrTex, clamp(vTexCoord + vec2(0.0, t.y),0.001,0.999)).rgb;\n" +
        "        vec3 e = texture2D(uCurrTex, clamp(vTexCoord + vec2( t.x,0.0),0.001,0.999)).rgb;\n" +
        "        vec3 w = texture2D(uCurrTex, clamp(vTexCoord + vec2(-t.x,0.0),0.001,0.999)).rgb;\n" +
        "        vec3 minN = min(c, min(min(n, s), min(e, w)));\n" +
        "        vec3 maxN = max(c, max(max(n, s), max(e, w)));\n" +
        "        vec3 blur = (n + s + e + w) * 0.25;\n" +
        "        vec3 outRgb = c;\n" +
        "        if (scaler == 1) outRgb = clamp(c + (c - blur) * 0.95, minN, maxN);\n" +
        "        else if (scaler == 2) {\n" +
        "            vec3 W = vec3(0.299, 0.587, 0.114);\n" +
        "            float lC = dot(c, W);\n" +
        "            float lMin = min(lC, min(min(dot(n, W), dot(s, W)), min(dot(e, W), dot(w, W))));\n" +
        "            float lineDark = smoothstep(0.03, 0.18, lC - lMin);\n" +
        "            vec3 cleanFlat = mix(blur, c, smoothstep(0.015, 0.06, length(c - blur)));\n" +
        "            outRgb = mix(cleanFlat, minN, lineDark * 0.55);\n" +
        "        } else if (scaler == 3) outRgb = clamp(c + (c - blur) * 1.45, minN * 0.96, min(vec3(1.0), maxN * 1.04));\n" +
        "        else if (scaler == 4) { outRgb = mix(blur, c, 0.72); outRgb = clamp(outRgb + (outRgb - blur) * 0.45, minN, maxN); }\n" +
        "        gl_FragColor = vec4(clamp(outRgb, 0.0, 1.0), 1.0);\n" +
        "    }\n" +
        "}\n";

    public static int initShader() {
        if (loaded) {
            try { int p = nativeInitShader(); if (p > 0) return p; } catch (Throwable ignored) {}
        }
        int vs = GLES20.glCreateShader(GLES20.GL_VERTEX_SHADER);
        GLES20.glShaderSource(vs, VS); GLES20.glCompileShader(vs);
        int fs = GLES20.glCreateShader(GLES20.GL_FRAGMENT_SHADER);
        GLES20.glShaderSource(fs, FS); GLES20.glCompileShader(fs);
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, vs); GLES20.glAttachShader(p, fs); GLES20.glLinkProgram(p);
        return p;
    }
}
