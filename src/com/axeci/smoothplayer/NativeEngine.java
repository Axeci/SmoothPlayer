package com.axeci.smoothplayer;
import android.opengl.GLES20;
import java.nio.ByteBuffer;

public class NativeEngine {
    private static boolean loaded = false, tvProfile = false;
    static { try { System.loadLibrary("smooth_engine"); loaded = true; } catch (Throwable ignored) {} }
    public static native void nativeSetProfile(boolean isTv);
    public static native boolean nativeComputeMotionField(ByteBuffer prev, ByteBuffer curr, ByteBuffer vecOut, int w, int h);
    public static void setTvProfile(boolean isTv) { tvProfile = isTv; if (loaded) { try { nativeSetProfile(isTv); } catch (Throwable ignored) {} } }
    public static boolean isTvProfile() { return tvProfile; }
    public static native void nativeFrameGenAnalyze(ByteBuffer prev, ByteBuffer curr, int w, int h);
    public static native boolean nativeFrameGenCpu(ByteBuffer prev, ByteBuffer curr, ByteBuffer out, int w, int h, float alpha);
    public static void frameGenAnalyze(ByteBuffer prev, ByteBuffer curr, int w, int h) {
        if (!loaded || tvProfile) return;
        try { nativeFrameGenAnalyze(prev, curr, w, h); } catch (Throwable ignored) {}
    }
    public static boolean frameGen(ByteBuffer prev, ByteBuffer curr, ByteBuffer out, int w, int h, float alpha) {
        if (!loaded || tvProfile) return false;
        try { return nativeFrameGenCpu(prev, curr, out, w, h, alpha); } catch (Throwable ignored) { return false; }
    }
    public static int initPlainShader() {
        String fs = "precision mediump float; varying vec2 vTexCoord; uniform sampler2D uTex; void main() { gl_FragColor = vec4(texture2D(uTex, vec2(vTexCoord.x, 1.0 - vTexCoord.y)).rgb, 1.0); }";
        int vs = GLES20.glCreateShader(GLES20.GL_VERTEX_SHADER); GLES20.glShaderSource(vs, VS); GLES20.glCompileShader(vs);
        int fsh = GLES20.glCreateShader(GLES20.GL_FRAGMENT_SHADER); GLES20.glShaderSource(fsh, fs); GLES20.glCompileShader(fsh);
        int p = GLES20.glCreateProgram(); GLES20.glAttachShader(p, vs); GLES20.glAttachShader(p, fsh); GLES20.glLinkProgram(p);
        return p;
    }
    public static boolean computeMotionField(ByteBuffer prev, ByteBuffer curr, ByteBuffer vecOut, int w, int h) {
        if (!loaded) return false;
        try { return nativeComputeMotionField(prev, curr, vecOut, w, h); } catch (Throwable ignored) { return false; }
    }
    private static final String VS = "attribute vec4 aPosition; attribute vec2 aTexCoord; varying vec2 vTexCoord; void main() { gl_Position = aPosition; vTexCoord = aTexCoord; }";

    private static final String FS_TV =
        "#extension GL_OES_EGL_image_external : require\n" +
        "precision lowp float;\n" +
        "varying vec2 vTexCoord;\n" +
        "uniform samplerExternalOES uCurrTex;\n" +
        "uniform sampler2D uPrevTex;\n" +
        "uniform sampler2D uVecTex;\n" +
        "uniform vec2 uTexel;\n" +
        "uniform vec2 uMaxShift;\n" +
        "uniform float uAlpha;\n" +
        "uniform int uFgMode;\n" +
        "uniform int uNediMode;\n" +
        "void main() {\n" +
        "    vec2 uv = vTexCoord;\n" +
        "    vec3 col = texture2D(uCurrTex, uv).rgb;\n" +
        "    if (uFgMode > 0 && uAlpha > 0.02 && uAlpha < 0.98) {\n" +
        "        vec4 mvData = texture2D(uVecTex, vec2(uv.x, 1.0 - uv.y));\n" +
        "        vec2 mv = (mvData.xy - vec2(0.5)) * 2.0 * uMaxShift;\n" +
        "        if (mvData.z > 0.15) {\n" +
        "            vec3 pW = texture2D(uPrevTex, clamp(uv + mv * uAlpha, 0.002, 0.998)).rgb;\n" +
        "            vec3 cW = texture2D(uCurrTex, clamp(uv - mv * (1.0 - uAlpha), 0.002, 0.998)).rgb;\n" +
        "            col = mix(col, mix(pW, cW, uAlpha), mvData.z);\n" +
        "        }\n" +
        "    }\n" +
        "    if (uNediMode > 0) {\n" +
        "        vec3 cR = texture2D(uCurrTex, uv + vec2(uTexel.x, 0.0)).rgb;\n" +
        "        vec3 cD = texture2D(uCurrTex, uv + vec2(0.0, uTexel.y)).rgb;\n" +
        "        vec3 avg = 0.5 * (cR + cD);\n" +
        "        float gain = (uNediMode == 2) ? 0.65 : 0.40;\n" +
        "        col = clamp(col + (col - avg) * gain, min(col, avg) - 0.04, max(col, avg) + 0.04);\n" +
        "    }\n" +
        "    gl_FragColor = vec4(col, 1.0);\n" +
        "}\n";

    private static final String FS_MOBILE =
        "#extension GL_OES_EGL_image_external : require\n" +
        "precision mediump float;\n" +
        "varying vec2 vTexCoord;\n" +
        "uniform samplerExternalOES uCurrTex;\n" +
        "uniform sampler2D uPrevTex;\n" +
        "uniform sampler2D uVecTex;\n" +
        "uniform vec2 uTexel;\n" +
        "uniform vec2 uMaxShift;\n" +
        "uniform float uAlpha;\n" +
        "uniform int uFgMode;\n" +
        "uniform int uNediMode;\n" +
        "float luma(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }\n" +
        "void main() {\n" +
        "    vec2 uv = vTexCoord;\n" +
        "    vec3 col = texture2D(uCurrTex, uv).rgb;\n" +
        "    if (uFgMode > 0 && uAlpha > 0.01 && uAlpha < 0.99) {\n" +
        "        vec4 mvData = texture2D(uVecTex, vec2(uv.x, 1.0 - uv.y));\n" +
        "        vec2 mv = (mvData.xy - vec2(0.5)) * 2.0 * uMaxShift;\n" +
        "        float conf = mvData.z;\n" +
        "        if (conf > 0.12) {\n" +
        "            vec3 pW = texture2D(uPrevTex, clamp(uv + mv * uAlpha, 0.001, 0.999)).rgb;\n" +
        "            vec3 cW = texture2D(uCurrTex, clamp(uv - mv * (1.0 - uAlpha), 0.001, 0.999)).rgb;\n" +
        "            float occ = clamp(1.0 - length(pW - cW) * 1.15, 0.15, 1.0) * clamp(conf * 1.3, 0.0, 1.0);\n" +
        "            col = mix(col, mix(pW, cW, uAlpha), occ);\n" +
        "        }\n" +
        "    }\n" +
        "    if (uNediMode > 0) {\n" +
        "        vec2 dx = vec2(uTexel.x, 0.0), dy = vec2(0.0, uTexel.y);\n" +
        "        vec3 cTL = texture2D(uCurrTex, uv - dx - dy).rgb, cTC = texture2D(uCurrTex, uv - dy).rgb, cTR = texture2D(uCurrTex, uv + dx - dy).rgb;\n" +
        "        vec3 cML = texture2D(uCurrTex, uv - dx).rgb, cMR = texture2D(uCurrTex, uv + dx).rgb;\n" +
        "        vec3 cBL = texture2D(uCurrTex, uv - dx + dy).rgb, cBC = texture2D(uCurrTex, uv + dy).rgb, cBR = texture2D(uCurrTex, uv + dx + dy).rgb;\n" +
        "        float dMain = abs(luma(cTL) - luma(cBR)), dAnti = abs(luma(cTR) - luma(cBL)), dHorz = abs(luma(cML) - luma(cMR)), dVert = abs(luma(cTC) - luma(cBC));\n" +
        "        vec3 along = (dMain <= dAnti && dMain <= dHorz && dMain <= dVert) ? 0.5 * (cTL + cBR) : (dAnti <= dHorz && dAnti <= dVert) ? 0.5 * (cTR + cBL) : (dHorz <= dVert) ? 0.5 * (cML + cMR) : 0.5 * (cTC + cBC);\n" +
        "        vec3 cross = (dMain <= dAnti && dMain <= dHorz && dMain <= dVert) ? 0.5 * (cTR + cBL) : (dAnti <= dHorz && dAnti <= dVert) ? 0.5 * (cTL + cBR) : (dHorz <= dVert) ? 0.5 * (cTC + cBC) : 0.5 * (cML + cMR);\n" +
        "        vec3 edgeDir = mix(col, along, 0.55);\n" +
        "        float gain = (uNediMode == 2) ? 1.55 : 0.95;\n" +
        "        vec3 mn = min(min(min(cTC, cBC), min(cML, cMR)), col) - vec3(0.07);\n" +
        "        vec3 mx = max(max(max(cTC, cBC), max(cML, cMR)), col) + vec3(0.07);\n" +
        "        col = clamp(edgeDir + (edgeDir - cross) * gain, mn, mx);\n" +
        "    }\n" +
        "    gl_FragColor = vec4(col, 1.0);\n" +
        "}\n";

    public static int initShader() {
        int vs = GLES20.glCreateShader(GLES20.GL_VERTEX_SHADER); GLES20.glShaderSource(vs, VS); GLES20.glCompileShader(vs);
        int fs = GLES20.glCreateShader(GLES20.GL_FRAGMENT_SHADER); GLES20.glShaderSource(fs, tvProfile ? FS_TV : FS_MOBILE); GLES20.glCompileShader(fs);
        int p = GLES20.glCreateProgram(); GLES20.glAttachShader(p, vs); GLES20.glAttachShader(p, fs); GLES20.glLinkProgram(p);
        return p;
    }
}
