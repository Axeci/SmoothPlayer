package com.axeci.smoothplayer;
import android.app.UiModeManager;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.SurfaceTexture;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.view.Surface;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

public class VideoRenderer implements GLSurfaceView.Renderer, SurfaceTexture.OnFrameAvailableListener {
    public interface SurfaceReadyListener { void onSurfaceReady(Surface s); }
    private final SurfaceReadyListener listener;
    private GLSurfaceView hostView;
    private int oesTexId, prevTexId, capTexId, vecTexId, fboId, mainProg, copyProg;
    private SurfaceTexture surfaceTexture;
    private Surface outputSurface;
    private final java.util.concurrent.atomic.AtomicInteger pendingFrames = new java.util.concurrent.atomic.AtomicInteger(0);
    public volatile int decodedFramesCount = 0;
    private long lastFrameNs = 0, frameIntervalNs = 33333333L, lastDrawNs = 0;
    private int fgMode = 0, nediMode = 0, viewW = 1920, viewH = 1080, vidW = 1280, vidH = 720, prevW = 1280, prevH = 720;
    private static final int FLOW_W = 320, FLOW_H = 180, VEC_W = 40, VEC_H = 22;
    private float srcFps = 30f, outFps = 60f, gpuLoadPct = 12f;
    private final ByteBuffer prevSmall, currSmall, vecBuf;
    private boolean hasPrev = false;
    private int tvSkipCounter = 0;
    private static final float[] QUAD = { -1f, -1f, 0f, 1f,  1f, -1f, 1f, 1f,  -1f, 1f, 0f, 0f,  1f, 1f, 1f, 0f };
    private final FloatBuffer quadBuf;
    private static final String OES_VS = "attribute vec4 aPos; attribute vec2 aTex; varying vec2 vTex; void main(){ gl_Position=aPos; vTex=aTex; }";
    private static final String OES_FS = "#extension GL_OES_EGL_image_external : require\nprecision mediump float; varying vec2 vTex; uniform samplerExternalOES uTex; void main(){ gl_FragColor = texture2D(uTex, vTex); }";

    public VideoRenderer(SurfaceReadyListener l) {
        this.listener = l;
        quadBuf = ByteBuffer.allocateDirect(QUAD.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        quadBuf.put(QUAD).position(0);
        prevSmall = ByteBuffer.allocateDirect(FLOW_W * FLOW_H * 4).order(ByteOrder.nativeOrder());
        currSmall = ByteBuffer.allocateDirect(FLOW_W * FLOW_H * 4).order(ByteOrder.nativeOrder());
        vecBuf = ByteBuffer.allocateDirect(VEC_W * VEC_H * 4).order(ByteOrder.nativeOrder());
        prevHi = ByteBuffer.allocateDirect(640 * 360 * 4).order(ByteOrder.nativeOrder());
        currHi = ByteBuffer.allocateDirect(640 * 360 * 4).order(ByteOrder.nativeOrder());
        genOutBuf = ByteBuffer.allocateDirect(640 * 360 * 4).order(ByteOrder.nativeOrder());
    }
    private ByteBuffer prevHi, currHi, genOutBuf;
    private int plainProg = 0, cpuGenTexId = 0, cpuCapTexId = 0;
    private long cpuVidFrameNs = 0, cpuVidIntervalNs = 33333333L, lastCpuDecCount = -1;
    private boolean hasCpuPrev = false;
    {
    }
    public void attachView(GLSurfaceView v) {
        this.hostView = v;
        if (v != null && v.getContext() != null) {
            UiModeManager um = (UiModeManager) v.getContext().getSystemService(Context.UI_MODE_SERVICE);
            NativeEngine.setTvProfile(um != null && um.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION);
        }
    }
    public void resetVideo() { decodedFramesCount = 0; hasPrev = false; lastFrameNs = 0; pendingFrames.set(1); if (hostView != null) hostView.requestRender(); }
    public void setVideoSize(int w, int h) { if (w > 0 && h > 0) { vidW = w; vidH = h; hasPrev = false; lastFrameNs = 0; } }
    public float getAspectRatio() { return (vidH > 0) ? ((float) vidW / (float) vidH) : (16f / 9f); }
    public void setScaleMode(int m) {}
    public float getSourceFps() { return srcFps; }
    public float getOutputFps() { return outFps; }
    public int getGpuLoadPct() { return Math.min(99, Math.max(4, Math.round(gpuLoadPct))); }
    public void updateDisplayFrameRate() {
        if (hostView == null) return;
        try {
            if (android.os.Build.VERSION.SDK_INT >= 31 && hostView.getHolder() != null && hostView.getHolder().getSurface() != null && hostView.getHolder().getSurface().isValid()) {
                float targetHz = ((fgMode == 2 || fgMode == 5) && !NativeEngine.isTvProfile()) ? 120f : ((fgMode > 0) ? 60f : 0f);
                hostView.getHolder().getSurface().setFrameRate(targetHz, android.view.Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE, android.view.Surface.CHANGE_FRAME_RATE_ALWAYS);
                LogHelper.log(hostView.getContext(), "Surface.setFrameRate -> " + targetHz + " Hz (fgMode=" + fgMode + ", nediMode=" + nediMode + ")");
            }
        } catch (Throwable t) {
            LogHelper.log(hostView.getContext(), "setFrameRate err: " + t.getMessage());
        }
    }

    public void setMode(int m) {
        if (m == 5 && NativeEngine.isTvProfile()) m = 0;
        fgMode = m; updateDisplayFrameRate();
        if (hostView != null) {
            hostView.setRenderMode((fgMode > 0) ? GLSurfaceView.RENDERMODE_CONTINUOUSLY : GLSurfaceView.RENDERMODE_WHEN_DIRTY);
            hostView.requestRender();
        }
    }
    public int getMode() { return fgMode; }
    public void setReconMode(int r) {
        nediMode = r; updateDisplayFrameRate();
        if (hostView != null) {
            hostView.setRenderMode((fgMode > 0) ? GLSurfaceView.RENDERMODE_CONTINUOUSLY : GLSurfaceView.RENDERMODE_WHEN_DIRTY);
            hostView.requestRender();
        }
    }
    public int getReconMode() { return nediMode; }
    public void setLsfgMult(int m) {}
    public int getLsfgMult() { return 2; }
    public void setMemcTargetFps(int hz) {}
    public int getMemcTargetFps() { return (fgMode == 1 || NativeEngine.isTvProfile()) ? 60 : 120; }
    public void setColorParams(float c, float s, float sh) {}
    public float getContrast() { return 1f; }
    public float getSaturation() { return 1f; }
    public float getSharpness() { return 0f; }
    @Override public void onFrameAvailable(SurfaceTexture st) { pendingFrames.incrementAndGet(); decodedFramesCount++; if (hostView != null) hostView.requestRender(); }
    @Override public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        hasPrev = false;
        int[] tex = new int[4]; GLES20.glGenTextures(4, tex, 0);
        oesTexId = tex[0]; prevTexId = tex[1]; capTexId = tex[2]; vecTexId = tex[3];
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, prevTexId);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, prevW, prevH, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, capTexId);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, FLOW_W, FLOW_H, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, vecTexId);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, VEC_W, VEC_H, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
        int[] fbo = new int[1]; GLES20.glGenFramebuffers(1, fbo, 0); fboId = fbo[0];
        mainProg = NativeEngine.initShader();
        plainProg = NativeEngine.initPlainShader();
        int[] ct = new int[1]; GLES20.glGenTextures(1, ct, 0); cpuGenTexId = ct[0];
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, cpuGenTexId);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, 640, 360, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
        int[] capT = new int[1]; GLES20.glGenTextures(1, capT, 0); cpuCapTexId = capT[0];
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, cpuCapTexId);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, 640, 360, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        int vs = GLES20.glCreateShader(GLES20.GL_VERTEX_SHADER); GLES20.glShaderSource(vs, OES_VS); GLES20.glCompileShader(vs);
        int fs = GLES20.glCreateShader(GLES20.GL_FRAGMENT_SHADER); GLES20.glShaderSource(fs, OES_FS); GLES20.glCompileShader(fs);
        copyProg = GLES20.glCreateProgram(); GLES20.glAttachShader(copyProg, vs); GLES20.glAttachShader(copyProg, fs); GLES20.glLinkProgram(copyProg);
        surfaceTexture = new SurfaceTexture(oesTexId); surfaceTexture.setOnFrameAvailableListener(this);
        if (outputSurface != null) { try { outputSurface.release(); } catch (Throwable ignored) {} }
        outputSurface = (outputSurface = new Surface(surfaceTexture));
        if (listener != null) listener.onSurfaceReady(outputSurface);
    }
    @Override public void onSurfaceChanged(GL10 gl, int w, int h) { viewW = Math.max(1, w); viewH = Math.max(1, h); GLES20.glViewport(0, 0, viewW, viewH); }
    private void drawQuad(int prog, String pName, String tName) {
        int ap = GLES20.glGetAttribLocation(prog, pName), at = GLES20.glGetAttribLocation(prog, tName);
        quadBuf.position(0); GLES20.glEnableVertexAttribArray(ap); GLES20.glVertexAttribPointer(ap, 2, GLES20.GL_FLOAT, false, 16, quadBuf);
        quadBuf.position(2); GLES20.glEnableVertexAttribArray(at); GLES20.glVertexAttribPointer(at, 2, GLES20.GL_FLOAT, false, 16, quadBuf);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
    }
    @Override public void onDrawFrame(GL10 gl) {
        long now = System.nanoTime();
        if (lastDrawNs > 0) { long dDraw = now - lastDrawNs; if (dDraw > 2000000L && dDraw < 100000000L) outFps = (outFps * 7f + (1000000000f / dDraw)) / 8f; }
        lastDrawNs = now;
        boolean hasPending = pendingFrames.get() > 0;
        if (hasPending && surfaceTexture != null) {
            surfaceTexture.updateTexImage(); if (pendingFrames.decrementAndGet() > 0 && hostView != null) hostView.requestRender();
            if (lastFrameNs > 0) { long dt = now - lastFrameNs; if (dt > 4000000L && dt < 100000000L) { frameIntervalNs = (frameIntervalNs * 3 + dt) / 4; srcFps = 1000000000f / frameIntervalNs; } }
            lastFrameNs = now;
            boolean runFlowNow = !NativeEngine.isTvProfile() || ((tvSkipCounter++ % 3) == 0);
            if (fgMode > 0 && fgMode != 5 && runFlowNow) {
                if (hasPrev) { prevSmall.position(0); currSmall.position(0); prevSmall.put(currSmall); }
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboId);
                GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, capTexId, 0);
                GLES20.glViewport(0, 0, FLOW_W, FLOW_H); GLES20.glUseProgram(copyProg);
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId);
                GLES20.glUniform1i(GLES20.glGetUniformLocation(copyProg, "uTex"), 0);
                drawQuad(copyProg, "aPos", "aTex"); currSmall.position(0);
                GLES20.glReadPixels(0, 0, FLOW_W, FLOW_H, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, currSmall);
                if (hasPrev) {
                    prevSmall.position(0); currSmall.position(0); vecBuf.position(0);
                    NativeEngine.computeMotionField(prevSmall, currSmall, vecBuf, FLOW_W, FLOW_H);
                    vecBuf.position(0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, vecTexId);
                    GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, VEC_W, VEC_H, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, vecBuf);
                }
                int maxCapW = NativeEngine.isTvProfile() ? 960 : 1920, maxCapH = NativeEngine.isTvProfile() ? 540 : 1080;
                int targetW = Math.min(maxCapW, Math.max(480, vidW)), targetH = Math.min(maxCapH, Math.max(270, vidH));
                if (targetW != prevW || targetH != prevH) {
                    prevW = targetW; prevH = targetH;
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, prevTexId);
                    GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, prevW, prevH, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
                }
                GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, prevTexId, 0);
                GLES20.glViewport(0, 0, prevW, prevH); drawQuad(copyProg, "aPos", "aTex");
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
                hasPrev = true;
            }
        }
        GLES20.glViewport(0, 0, viewW, viewH); GLES20.glClearColor(0f, 0f, 0f, 1f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT); if (decodedFramesCount <= 0) return;
        if (decodedFramesCount <= 0) return;
        float alpha = (fgMode > 0 && hasPrev && frameIntervalNs > 0) ? Math.min(1.0f, Math.max(0.0f, (float)(now - lastFrameNs) / (float)frameIntervalNs)) : 1.0f;
        float maxShiftX = (NativeEngine.isTvProfile() ? 16f : 32f) / (float)FLOW_W;
        float maxShiftY = (NativeEngine.isTvProfile() ? 16f : 32f) / (float)FLOW_H;
        if (fgMode == 5 && !NativeEngine.isTvProfile() && plainProg != 0) {
            boolean gotNew = (decodedFramesCount != lastCpuDecCount);
            if (gotNew) {
                if (cpuVidFrameNs > 0) {
                    long dt = now - cpuVidFrameNs;
                    if (dt > 8000000L && dt < 100000000L) cpuVidIntervalNs = (cpuVidIntervalNs * 3 + dt) / 4;
                }
                lastCpuDecCount = decodedFramesCount;
                cpuVidFrameNs = now;
                if (hasCpuPrev) { prevHi.position(0); currHi.position(0); prevHi.put(currHi); }
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboId);
                GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, cpuCapTexId, 0);
                GLES20.glViewport(0, 0, 640, 360);
                GLES20.glUseProgram(copyProg);
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
                GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId);
                GLES20.glUniform1i(GLES20.glGetUniformLocation(copyProg, "uTex"), 0);
                drawQuad(copyProg, "aPos", "aTex");
                currHi.position(0);
                GLES20.glReadPixels(0, 0, 640, 360, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, currHi);
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
                if (hasCpuPrev) {
                    prevHi.position(0); currHi.position(0);
                    NativeEngine.frameGenAnalyze(prevHi, currHi, 640, 360);
                }
                hasCpuPrev = true;
            }
            if (hasCpuPrev) {
                float cpuAlpha = Math.min(1.0f, Math.max(0.0f, (float)(now - cpuVidFrameNs) / (float)Math.max(8000000L, cpuVidIntervalNs)));
                prevHi.position(0); currHi.position(0); genOutBuf.position(0);
                if (NativeEngine.frameGen(prevHi, currHi, genOutBuf, 640, 360, cpuAlpha)) {
                    genOutBuf.position(0);
                    GLES20.glViewport(0, 0, viewW, viewH);
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, cpuGenTexId);
                    GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, 640, 360, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, genOutBuf);
                    GLES20.glUseProgram(plainProg);
                    GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, cpuGenTexId);
                    GLES20.glUniform1i(GLES20.glGetUniformLocation(plainProg, "uTex"), 0);
                    drawQuad(plainProg, "aPosition", "aTexCoord");
                    long frameWorkNs = System.nanoTime() - now;
                    float instantGpu = Math.min(99f, Math.max(5f, (frameWorkNs / 8333333f) * 100f));
                    gpuLoadPct = (gpuLoadPct * 5f + instantGpu) / 6f;
                    return;
                }
            }
        }
        GLES20.glUseProgram(mainProg);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(mainProg, "uCurrTex"), 0);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, prevTexId);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(mainProg, "uPrevTex"), 1);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE2); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, vecTexId);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(mainProg, "uVecTex"), 2);
        GLES20.glUniform2f(GLES20.glGetUniformLocation(mainProg, "uTexel"), 1.0f / Math.max(640, vidW), 1.0f / Math.max(360, vidH));
        GLES20.glUniform2f(GLES20.glGetUniformLocation(mainProg, "uMaxShift"), maxShiftX, maxShiftY);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(mainProg, "uAlpha"), alpha);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(mainProg, "uFgMode"), (fgMode > 0 && hasPrev) ? fgMode : 0);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(mainProg, "uNediMode"), nediMode);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(mainProg, "uIsTv"), NativeEngine.isTvProfile() ? 1 : 0);
        drawQuad(mainProg, "aPosition", "aTexCoord");
        if (fgMode == 0 && nediMode == 0) outFps = srcFps;
        long frameWorkNs = System.nanoTime() - now;
        float budgetNs = (fgMode == 2 && !NativeEngine.isTvProfile()) ? 8333333f : 16666666f;
        float instantGpu = Math.min(99f, Math.max(5f, (frameWorkNs / budgetNs) * 100f + (nediMode > 0 ? 14f : 0f) + (fgMode > 0 ? 18f : 0f)));
        gpuLoadPct = (gpuLoadPct * 5f + instantGpu) / 6f;
    }
}
