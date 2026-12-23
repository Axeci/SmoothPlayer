package com.axeci.smoothplayer;

import android.opengl.GLES20;

public class NativeEngine {
    private static boolean loaded = false;
    static {
        try { System.loadLibrary("smooth_engine"); loaded = true; } catch (Throwable ignored) {}
    }
    public static native int nativeInitShader();
    public static native void nativeComputeMemc(java.nio.ByteBuffer prev, java.nio.ByteBuffer curr, java.nio.ByteBuffer outVec);
    public static void computeMemc(java.nio.ByteBuffer prev, java.nio.ByteBuffer curr, java.nio.ByteBuffer outVec) {
        if (loaded) { try { nativeComputeMemc(prev, curr, outVec); } catch (Throwable ignored) {} }
    }

    private static final String VS =
        "attribute vec4 aPosition;\n" +
        "attribute vec2 aTexCoord;\n" +
        "varying vec2 vTexCoord;\n" +
        "void main() { gl_Position = aPosition; vTexCoord = aTexCoord; }\n";

    private static final String FS =
        "#extension GL_OES_EGL_image_external : require\n" +
        "precision mediump float;\n" +
        "varying vec2 vTexCoord;\n" +
        "uniform samplerExternalOES uCurrTex;\n" +
        "uniform sampler2D uPrevTex;\n" +
"uniform sampler2D uMemcTex;\n" +
        "uniform float uBlendFactor;\n" +
        "uniform int uMode;\n" +
        "uniform int uGenMult;\n" +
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
        "            vec3 diffRgb = abs(curr.rgb - prev.rgb);\n" +
        "            float diff = max(diffRgb.r, max(diffRgb.g, diffRgb.b));\n" +
        "            float antiGhost = 1.0 - smoothstep(0.04, 0.16, diff);\n" +
        "            float p = (uGenMult >= 4) ? 0.80 : (uGenMult == 3 ? 0.90 : 1.0);\n" +
        "            float t = clamp(pow(max(0.001, uBlendFactor), p), 0.0, 1.0);\n" +
        "            float gain = (uGenMult >= 4) ? 0.95 : (uGenMult == 3 ? 0.85 : 0.72);\n" +
        "            gl_FragColor = mix(curr, mix(prev, curr, t), antiGhost * gain);\n" +
"        } else if (uMode == 4) {\n" +
"            vec4 mv = texture2D(uMemcTex, clamp(vTexCoord, 0.001, 0.999));\n" +
"            vec2 vel = (mv.rg * 2.0 - 1.0) * vec2(10.0 / 256.0, 10.0 / 144.0);\n" +
"            float conf = mv.b;\n" +
"            float t = clamp(uBlendFactor, 0.0, 1.0);\n" +
"            vec2 uvF = clamp(vTexCoord - vel * t, 0.001, 0.999);\n" +
"            vec2 uvB = clamp(vTexCoord + vel * (1.0 - t), 0.001, 0.999);\n" +
"            vec4 pWarp = samplePrev(uvF);\n" +
"            vec4 cWarp = texture2D(uCurrTex, uvB);\n" +
"            float sad = length(pWarp.rgb - cWarp.rgb);\n" +
"            float w = conf * (1.0 - smoothstep(0.08, 0.35, sad));\n" +
"            vec4 comp = mix(pWarp, cWarp, t);\n" +
"            vec4 fallback = mix(curr, prev, (1.0 - t) * 0.25);\n" +
"            gl_FragColor = mix(fallback, comp, w);\n" +
        "        }\n" +
"    }\n" +
                "    int scaler = (uFsrMode > 0) ? uFsrMode : (uEnhance == 1 ? 1 : 0);\n" +
        "    if (scaler > 0) {\n" +
        "        vec2 t = vec2(1.0 / 1280.0, 1.0 / 720.0);\n" +
        "        vec3 c = gl_FragColor.rgb;\n" +
        "        vec3 n = texture2D(uCurrTex, clamp(vTexCoord + vec2(0.0, -t.y), 0.001, 0.999)).rgb;\n" +
        "        vec3 s = texture2D(uCurrTex, clamp(vTexCoord + vec2(0.0,  t.y), 0.001, 0.999)).rgb;\n" +
        "        vec3 e = texture2D(uCurrTex, clamp(vTexCoord + vec2( t.x, 0.0), 0.001, 0.999)).rgb;\n" +
        "        vec3 w = texture2D(uCurrTex, clamp(vTexCoord + vec2(-t.x, 0.0), 0.001, 0.999)).rgb;\n" +
        "        vec3 blur = (n + s + e + w) * 0.25;\n" +
        "        vec3 minN = min(c, min(min(n, s), min(e, w)));\n" +
        "        vec3 maxN = max(c, max(max(n, s), max(e, w)));\n" +
        "        vec3 outRgb = c;\n" +
        "        if (scaler == 1) {\n" +
        "            outRgb = clamp(c + (c - blur) * 1.15, minN, maxN);\n" +
        "            outRgb = clamp((outRgb - 0.5) * 1.08 + 0.5, 0.0, 1.0);\n" +
        "            float l = dot(outRgb, vec3(0.299, 0.587, 0.114));\n" +
        "            outRgb = clamp(mix(vec3(l), outRgb, 1.08), 0.0, 1.0);\n" +
        "        } else if (scaler == 2) {\n" +
        "            vec3 W = vec3(0.299, 0.587, 0.114);\n" +
        "            vec2 grad = vec2(dot(e - w, W), dot(s - n, W));\n" +
        "            float gLen = length(grad);\n" +
        "            vec2 dir = (gLen > 0.01) ? (vec2(-grad.y, grad.x) / gLen) * t * 0.85 : vec2(0.0);\n" +
        "            vec3 a1 = texture2D(uCurrTex, clamp(vTexCoord + dir, 0.001, 0.999)).rgb;\n" +
        "            vec3 a2 = texture2D(uCurrTex, clamp(vTexCoord - dir, 0.001, 0.999)).rgb;\n" +
        "            vec3 aa = (c * 0.50) + (a1 + a2) * 0.25;\n" +
        "            vec3 clean = mix(blur, aa, smoothstep(0.015, 0.07, gLen));\n" +
        "            outRgb = clamp(clean + (clean - blur) * 0.65, minN, maxN);\n" +
        "        } else if (scaler == 3) {\n" +
        "            outRgb = clamp(c + (c - blur) * 1.45, minN * 0.96, min(vec3(1.0), maxN * 1.04));\n" +
        "        } else if (scaler == 4) {\n" +
        "            outRgb = mix(blur, c, 0.72);\n" +
        "            outRgb = clamp(outRgb + (outRgb - blur) * 0.45, minN, maxN);\n" +
        "        }\n" +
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
