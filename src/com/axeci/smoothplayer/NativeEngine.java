package com.axeci.smoothplayer;

import android.opengl.GLES20;
import java.nio.ByteBuffer;

public class NativeEngine {
    private static boolean loaded = false, tvProfile = false;
    static { try { System.loadLibrary("smooth_engine"); loaded = true; } catch (Throwable ignored) {} }

    public static native void nativeSetProfile(boolean isTv);
    public static native boolean nativeComputeMotionField(ByteBuffer prev, ByteBuffer curr, ByteBuffer vecOut, int w, int h);

    public static void setTvProfile(boolean isTv) {
        tvProfile = isTv;
        if (loaded) { try { nativeSetProfile(isTv); } catch (Throwable ignored) {} }
    }
    public static boolean isTvProfile() { return tvProfile; }

    public static boolean computeMotionField(ByteBuffer prev, ByteBuffer curr, ByteBuffer vecOut, int w, int h) {
        if (!loaded) return false;
        try { return nativeComputeMotionField(prev, curr, vecOut, w, h); } catch (Throwable ignored) { return false; }
    }

    private static final String VS =
        "attribute vec4 aPosition; attribute vec2 aTexCoord; varying vec2 vTexCoord;" +
        "void main() { gl_Position = aPosition; vTexCoord = aTexCoord; }";

    private static final String FS =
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
        "uniform int uIsTv;\n" +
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
        "            vec3 interp = mix(pW, cW, uAlpha);\n" +
        "            col = mix(col, interp, occ);\n" +
        "        }\n" +
        "    }\n" +
        "        if (uNediMode > 0 && uIsTv) {
        vec3 cTC = texture2D(uCurrTex, uv - vec2(0.0, uTexel.y)).rgb;
        vec3 cBC = texture2D(uCurrTex, uv + vec2(0.0, uTexel.y)).rgb;
        vec3 cML = texture2D(uCurrTex, uv - vec2(uTexel.x, 0.0)).rgb;
        vec3 cMR = texture2D(uCurrTex, uv + vec2(uTexel.x, 0.0)).rgb;
        float dH = abs(luma(cML) - luma(cMR)), dV = abs(luma(cTC) - luma(cBC));
        vec3 along = (dH <= dV) ? 0.5 * (cML + cMR) : 0.5 * (cTC + cBC);
        vec3 cross = (dH <= dV) ? 0.5 * (cTC + cBC) : 0.5 * (cML + cMR);
        vec3 edgeDir = mix(col, along, 0.5);
        float gain = (uNediMode == 2) ? 1.15 : 0.75;
        col = clamp(edgeDir + (edgeDir - cross) * gain, min(col, along) - 0.05, max(col, along) + 0.05);
    }
    if (uNediMode > 0 && uIsTv == 0) {\n" +
        "        vec2 dx = vec2(uTexel.x, 0.0);\n" +
        "        vec2 dy = vec2(0.0, uTexel.y);\n" +
        "        vec3 cTL = texture2D(uCurrTex, uv - dx - dy).rgb;\n" +
        "        vec3 cTC = texture2D(uCurrTex, uv - dy).rgb;\n" +
        "        vec3 cTR = texture2D(uCurrTex, uv + dx - dy).rgb;\n" +
        "        vec3 cML = texture2D(uCurrTex, uv - dx).rgb;\n" +
        "        vec3 cMR = texture2D(uCurrTex, uv + dx).rgb;\n" +
        "        vec3 cBL = texture2D(uCurrTex, uv - dx + dy).rgb;\n" +
        "        vec3 cBC = texture2D(uCurrTex, uv + dy).rgb;\n" +
        "        vec3 cBR = texture2D(uCurrTex, uv + dx + dy).rgb;\n" +
        "        float lTL = luma(cTL), lTC = luma(cTC), lTR = luma(cTR);\n" +
        "        float lML = luma(cML), lMR = luma(cMR);\n" +
        "        float lBL = luma(cBL), lBC = luma(cBC), lBR = luma(cBR);\n" +
        "        float dMain = abs(lTL - lBR), dAnti = abs(lTR - lBL);\n" +
        "        float dHorz = abs(lML - lMR), dVert = abs(lTC - lBC);\n" +
        "        vec3 along = (dMain <= dAnti && dMain <= dHorz && dMain <= dVert) ? 0.5 * (cTL + cBR) :\n" +
        "                     (dAnti <= dHorz && dAnti <= dVert) ? 0.5 * (cTR + cBL) :\n" +
        "                     (dHorz <= dVert) ? 0.5 * (cML + cMR) : 0.5 * (cTC + cBC);\n" +
        "        vec3 cross = (dMain <= dAnti && dMain <= dHorz && dMain <= dVert) ? 0.5 * (cTR + cBL) :\n" +
        "                     (dAnti <= dHorz && dAnti <= dVert) ? 0.5 * (cTL + cBR) :\n" +
        "                     (dHorz <= dVert) ? 0.5 * (cTC + cBC) : 0.5 * (cML + cMR);\n" +
        "        vec3 edgeDir = mix(col, along, 0.55);\n" +
        "        vec3 detail = edgeDir - cross;\n" +
        "        float gain = (uNediMode == 2) ? 1.55 : 0.95;\n" +
        "        vec3 mn = min(min(min(cTC, cBC), min(cML, cMR)), col) - vec3(0.07);\n" +
        "        vec3 mx = max(max(max(cTC, cBC), max(cML, cMR)), col) + vec3(0.07);\n" +
        "        col = clamp(edgeDir + detail * gain, mn, mx);\n" +
        "    }\n" +
        "    gl_FragColor = vec4(col, 1.0);\n" +
        "}\n";

    public static int initShader() {
        int vs = GLES20.glCreateShader(GLES20.GL_VERTEX_SHADER); GLES20.glShaderSource(vs, VS); GLES20.glCompileShader(vs);
        int fs = GLES20.glCreateShader(GLES20.GL_FRAGMENT_SHADER); GLES20.glShaderSource(fs, FS); GLES20.glCompileShader(fs);
        int p = GLES20.glCreateProgram(); GLES20.glAttachShader(p, vs); GLES20.glAttachShader(p, fs); GLES20.glLinkProgram(p);
        return p;
    }
}
