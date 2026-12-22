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
        "            vec3 W = vec3(0.299, 0.587, 0.114);\n" +
        "            float dC = abs(dot(curr.rgb, W) - dot(prev.rgb, W));\n" +
        "            float sceneCut = 1.0 - smoothstep(0.28, 0.50, dC);\n" +
        "            float multScale = (uGenMult >= 4) ? 2.0 : (uGenMult == 3 ? 1.5 : 1.0);\n" +
        "            vec2 px = vec2(1.0 / 640.0, 1.0 / 360.0) * (4.5 * multScale);\n" +
        "            vec2 mv = vec2(0.0);\n" +
        "            float best = dC * 0.94;\n" +
        "            for (int i = 0; i < 4; i++) {\n" +
        "                float a = float(i) * 1.570796;\n" +
        "                vec2 d = vec2(cos(a), sin(a)) * px;\n" +
        "                vec2 h = d * 0.5;\n" +
        "                float e = abs(dot(samplePrev(vTexCoord - h).rgb, W) - dot(texture2D(uCurrTex, clamp(vTexCoord + h, 0.002, 0.998)).rgb, W)) + 0.004;\n" +
        "                if (e < best) { best = e; mv = d; }\n" +
        "            }\n" +
        "            float t = uBlendFactor;\n" +
        "            vec4 fW = samplePrev(vTexCoord - mv * t);\n" +
        "            vec4 bW = texture2D(uCurrTex, clamp(vTexCoord + mv * (1.0 - t), 0.001, 0.999));\n" +
        "            float match = 1.0 - smoothstep(0.02, 0.09, length(fW.rgb - bW.rgb));\n" +
        "            vec4 linear = mix(prev, curr, t);\n" +
        "            gl_FragColor = mix(curr, mix(linear, mix(fW, bW, t), match), sceneCut);\n" +
        "        }\n" +
        "    }\n" +
        "    int scaler = (uFsrMode > 0) ? uFsrMode : (uEnhance == 1 ? 1 : 0);\n" +
        "    if (scaler > 0) {\n" +
        "        vec2 t = vec2(1.0 / 854.0, 1.0 / 480.0);\n" +
        "        vec3 c = gl_FragColor.rgb;\n" +
        "        vec3 d1 = texture2D(uCurrTex, clamp(vTexCoord + vec2(-t.x, -t.y), 0.001, 0.999)).rgb;\n" +
        "        vec3 d2 = texture2D(uCurrTex, clamp(vTexCoord + vec2( t.x,  t.y), 0.001, 0.999)).rgb;\n" +
        "        vec3 blur = (d1 + d2) * 0.5;\n" +
        "        vec3 minN = min(c, min(d1, d2));\n" +
        "        vec3 maxN = max(c, max(d1, d2));\n" +
        "        vec3 outRgb = c;\n" +
        "        if (scaler == 1) {\n" +
        "            outRgb = clamp(c + (c - blur) * 1.35, minN * 0.94, min(vec3(1.0), maxN * 1.06));\n" +
        "            outRgb = clamp((outRgb - 0.5) * 1.12 + 0.5, 0.0, 1.0);\n" +
        "            float l = dot(outRgb, vec3(0.299, 0.587, 0.114));\n" +
        "            outRgb = clamp(mix(vec3(l), outRgb, 1.12), 0.0, 1.0);\n" +
        "        } else if (scaler == 2) {\n" +
        "            vec3 W = vec3(0.299, 0.587, 0.114);\n" +
        "            float lC = dot(c, W);\n" +
        "            float lMin = min(lC, min(dot(d1, W), dot(d2, W)));\n" +
        "            float lineDark = smoothstep(0.02, 0.15, lC - lMin);\n" +
        "            vec3 cleanFlat = mix(blur, c, smoothstep(0.02, 0.08, length(c - blur)));\n" +
        "            outRgb = mix(cleanFlat, minN * 0.85, lineDark * 0.80);\n" +
        "        } else if (scaler == 3) {\n" +
        "            outRgb = clamp(c + (c - blur) * 1.85, minN * 0.92, min(vec3(1.0), maxN * 1.08));\n" +
        "        } else if (scaler == 4) {\n" +
        "            outRgb = mix(blur, c, 0.65);\n" +
        "            outRgb = clamp(outRgb + (outRgb - blur) * 0.60, minN, maxN);\n" +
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
