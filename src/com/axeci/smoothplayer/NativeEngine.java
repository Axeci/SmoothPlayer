package com.axeci.smoothplayer;

import android.opengl.GLES20;
import java.nio.ByteBuffer;

public class NativeEngine {
    private static boolean loaded = false;
    private static boolean tvProfile = false;
    static {
        try { System.loadLibrary("smooth_engine"); loaded = true; } catch (Throwable ignored) {}
    }

    public static native void nativeSetProfile(boolean isTv);
    public static native void nativeProcessFrame(ByteBuffer prev, ByteBuffer curr, ByteBuffer out, int w, int h, float alpha, int fgMode, int nediMode);

    public static void setTvProfile(boolean isTv) {
        tvProfile = isTv;
        if (loaded) { try { nativeSetProfile(isTv); } catch (Throwable ignored) {} }
    }

    public static boolean isTvProfile() { return tvProfile; }

    public static void processFrame(ByteBuffer prev, ByteBuffer curr, ByteBuffer out, int w, int h, float alpha, int fgMode, int nediMode) {
        if (loaded) { try { nativeProcessFrame(prev, curr, out, w, h, alpha, fgMode, nediMode); } catch (Throwable ignored) {} }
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
        "uniform sampler2D uNativeTex;\n" +
        "uniform int uUseNative;\n" +
        "void main() {\n" +
        "    if (uUseNative == 1) {\n" +
        "        gl_FragColor = texture2D(uNativeTex, vec2(vTexCoord.x, 1.0 - vTexCoord.y));\n" +
        "    } else {\n" +
        "        gl_FragColor = texture2D(uCurrTex, vTexCoord);\n" +
        "    }\n" +
        "}\n";

    public static int initShader() {
        int vs = GLES20.glCreateShader(GLES20.GL_VERTEX_SHADER);
        GLES20.glShaderSource(vs, VS); GLES20.glCompileShader(vs);
        int fs = GLES20.glCreateShader(GLES20.GL_FRAGMENT_SHADER);
        GLES20.glShaderSource(fs, FS); GLES20.glCompileShader(fs);
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, vs); GLES20.glAttachShader(p, fs); GLES20.glLinkProgram(p);
        return p;
    }
}
