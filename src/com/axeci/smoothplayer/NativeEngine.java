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
        "uniform int uReconMode;\n" +
"uniform float uContrast;\n" +
"uniform float uSaturation;\n" +
"uniform float uSharpness;\n" +
        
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
"    vec3 rgb = gl_FragColor.rgb;\n" +
"    vec2 px = max(uTexelSize, vec2(1.0 / 1280.0, 1.0 / 720.0));\n" +
"    if (uReconMode > 0) {\n" +
"        vec3 n = texture2D(uCurrTex, clamp(vTexCoord + vec2(0.0, -px.y), 0.001, 0.999)).rgb;\n" +
"        vec3 s = texture2D(uCurrTex, clamp(vTexCoord + vec2(0.0, px.y), 0.001, 0.999)).rgb;\n" +
"        vec3 e = texture2D(uCurrTex, clamp(vTexCoord + vec2(px.x, 0.0), 0.001, 0.999)).rgb;\n" +
"        vec3 w = texture2D(uCurrTex, clamp(vTexCoord + vec2(-px.x, 0.0), 0.001, 0.999)).rgb;\n" +
"        float wn = exp(-dot(n - rgb, n - rgb) * 38.0);\n" +
"        float ws = exp(-dot(s - rgb, s - rgb) * 38.0);\n" +
"        float we = exp(-dot(e - rgb, e - rgb) * 38.0);\n" +
"        float ww = exp(-dot(w - rgb, w - rgb) * 38.0);\n" +
"        vec3 deblock = (rgb * 2.0 + n * wn + s * ws + e * we + w * ww) / (2.0 + wn + ws + we + ww);\n" +
"        vec3 hiFreq = rgb - (n + s + e + w) * 0.25;\n" +
"        vec3 minN = min(rgb, min(min(n, s), min(e, w)));\n" +
"        vec3 maxN = max(rgb, max(max(n, s), max(e, w)));\n" +
"        vec3 detail = clamp(deblock + hiFreq * 0.55, minN, maxN);\n" +
"        if (uReconMode == 2) {\n" +
"            vec4 mv = texture2D(uMemcTex, clamp(vTexCoord, 0.001, 0.999));\n" +
"            vec2 vel = (mv.rg * 2.0 - 1.0) * vec2(10.0 / 256.0, 10.0 / 144.0);\n" +
"            vec3 prevAligned = samplePrev(clamp(vTexCoord - vel, 0.001, 0.999)).rgb;\n" +
"            float tSim = 1.0 - smoothstep(0.03, 0.16, length(prevAligned - detail));\n" +
"            detail = mix(detail, prevAligned, mv.b * tSim * 0.35);\n" +
"        }\n" +
"        rgb = detail;\n" +
"    }\n" +
"    if (uSharpness > 0.01) {\n" +
"        vec3 n = texture2D(uCurrTex, clamp(vTexCoord + vec2(0.0, -px.y), 0.001, 0.999)).rgb;\n" +
"        vec3 s = texture2D(uCurrTex, clamp(vTexCoord + vec2(0.0, px.y), 0.001, 0.999)).rgb;\n" +
"        vec3 e = texture2D(uCurrTex, clamp(vTexCoord + vec2(px.x, 0.0), 0.001, 0.999)).rgb;\n" +
"        vec3 w = texture2D(uCurrTex, clamp(vTexCoord + vec2(-px.x, 0.0), 0.001, 0.999)).rgb;\n" +
"        vec3 minN = min(rgb, min(min(n, s), min(e, w)));\n" +
"        vec3 maxN = max(rgb, max(max(n, s), max(e, w)));\n" +
"        rgb = clamp(rgb + (rgb - (n + s + e + w) * 0.25) * (uSharpness * 1.6), minN, maxN);\n" +
"    }\n" +
"    rgb = (rgb - 0.5) * uContrast + 0.5;\n" +
"    float lum = dot(rgb, vec3(0.299, 0.587, 0.114));\n" +
"    rgb = mix(vec3(lum), rgb, uSaturation);\n" +
"    gl_FragColor = vec4(clamp(rgb, 0.0, 1.0), 1.0);\n" +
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
