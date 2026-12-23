package com.axeci.smoothplayer;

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
    public interface SurfaceReadyListener { void onSurfaceReady(Surface surface); }

    private final SurfaceReadyListener listener;
    private int program, copyProgram, oesTexId, prevTexId, fboId, memcFboId, memcCurrTexId, memcVecTexId;
    private final ByteBuffer memcPrevBuf = ByteBuffer.allocateDirect(256 * 144 * 4).order(ByteOrder.nativeOrder());
    private final ByteBuffer memcCurrBuf = ByteBuffer.allocateDirect(256 * 144 * 4).order(ByteOrder.nativeOrder());
    private final ByteBuffer memcVecBuf = ByteBuffer.allocateDirect(32 * 18 * 4).order(ByteOrder.nativeOrder());
    private SurfaceTexture surfaceTexture;
    private volatile boolean frameAvailable = false;
    private long lastFrameTimeNs = 0, frameIntervalNs = 41666666L, lastFpsCalcTime = 0;
    private int viewWidth = 1280, viewHeight = 720, videoWidth = 16, videoHeight = 9;
    private int mode = 0, frameCounter = 0, srcCounter = 0;
    private long lastSrcCalcTime = 0, lastPtsNs = 0;
    private int scaleMode = 0;
    private int reconMode = 0;
    private float contrast = 1.0f, saturation = 1.0f, sharpness = 0.0f;
    private volatile float sourceFps = 24.0f, outputFps = 60.0f;

    private final FloatBuffer quadBuffer;
    private final FloatBuffer fullBuffer = ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder()).asFloatBuffer();
    private static final String COPY_VS = "attribute vec4 aPos; attribute vec2 aTex; varying vec2 vTex; void main(){ gl_Position = aPos; vTex = aTex; }";
    private static final String COPY_FS = "#extension GL_OES_EGL_image_external : require\nprecision mediump float; varying vec2 vTex; uniform samplerExternalOES uTex; void main(){ gl_FragColor = texture2D(uTex, vTex); }";

    public VideoRenderer(SurfaceReadyListener listener) {
        this.listener = listener;
        quadBuffer = ByteBuffer.allocateDirect(16 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        updateQuad();
    }

    public void setMode(int m) { this.mode = m; }
    public void setReconMode(int r) { this.reconMode = r; }
    public int getReconMode() { return reconMode; }
    public void setColorParams(float c, float s, float sh) { this.contrast = c; this.saturation = s; this.sharpness = sh; }
    public float getContrast() { return contrast; } public float getSaturation() { return saturation; } public float getSharpness() { return sharpness; }
    public int getMode() { return mode; }
    public float getSourceFps() { return sourceFps; }
    public float getOutputFps() { return outputFps; }

    public void setVideoSize(int w, int h) {
        if (w > 0 && h > 0) { videoWidth = w; videoHeight = h; updateQuad(); }
    }
    public void setScaleMode(int m) { this.scaleMode = m; updateQuad(); }
    public int getScaleMode() { return this.scaleMode; }
    private int lsfgMult = 2, lsfgScaleType = 0, fsrMode = 0, memcTargetFps = 120;
    private float memcFracAccum = 0.0f;
    private int memcFboSubId, memcSubTexId;
    public void setMemcTargetFps(int fps) { this.memcTargetFps = fps; }
    public int getMemcTargetFps() { return memcTargetFps; }
    public void setFsrMode(int f) { this.fsrMode = f; }
    public int getFsrMode() { return this.fsrMode; }
    private float flowScale = 0.75f;
    public void setLsfgMult(int m) { this.lsfgMult = m; }
    public int getLsfgMult() { return this.lsfgMult; }
    public void setFlowScale(float f) { this.flowScale = f; }
    public float getFlowScale() { return this.flowScale; }
    public void setLsfgScaleType(int t) { this.lsfgScaleType = t; }
    public int getLsfgScaleType() { return this.lsfgScaleType; }

    public float getAspectRatio() { return (videoWidth > 16 && videoHeight > 9) ? ((float)videoWidth / videoHeight) : (16f / 9f); }
    public void setFillScreen(boolean fill) { updateQuad(); }
    public boolean isFillScreen() { return scaleMode != 0; }

    private void updateQuad() {
        synchronized (quadBuffer) {
            float[] q = {-1f,-1f,0f,1f, 1f,-1f,1f,1f, -1f,1f,0f,0f, 1f,1f,1f,0f};
            quadBuffer.clear(); quadBuffer.put(q).position(0);
        }
    }
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        program = NativeEngine.initShader();
        copyProgram = buildSimpleProgram(COPY_VS, COPY_FS);
        int[] tex = new int[5]; GLES20.glGenTextures(5, tex, 0);
        oesTexId = tex[0]; prevTexId = tex[1]; memcCurrTexId = tex[2]; memcVecTexId = tex[3]; memcSubTexId = tex[4];
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        int[] fbo = new int[3]; GLES20.glGenFramebuffers(3, fbo, 0); fboId = fbo[0]; memcFboId = fbo[1]; memcFboSubId = fbo[2];
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, memcSubTexId);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, 640, 360, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, memcCurrTexId);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, 256, 144, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, memcVecTexId);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, 32, 18, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        surfaceTexture = new SurfaceTexture(oesTexId);
        surfaceTexture.setOnFrameAvailableListener(this);
        if (listener != null) listener.onSurfaceReady(new Surface(surfaceTexture));
    }

    public void onSurfaceChanged(GL10 gl, int width, int height) {
        viewWidth = width; viewHeight = height; updateQuad();
        GLES20.glViewport(0, 0, width, height);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, prevTexId);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, 256, 144, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
    }

    public synchronized void onFrameAvailable(SurfaceTexture st) {
        frameAvailable = true;
        long now = System.nanoTime();

        srcCounter++;
        if (lastSrcCalcTime == 0) lastSrcCalcTime = now;
        else if (now - lastSrcCalcTime >= 500000000L) {
            sourceFps = (srcCounter * 1000000000.0f) / (now - lastSrcCalcTime);
            srcCounter = 0; lastSrcCalcTime = now;
        }
    }

    public void onDrawFrame(GL10 gl) {
        updateQuad();
        long now = System.nanoTime();
        
        boolean newFrame = false;
        synchronized (this) {
            if (frameAvailable) {
                if (lastFrameTimeNs > 0) {
                    long delta = now - lastFrameTimeNs;
                    if (delta > 10000000L && delta < 250000000L) {
                        frameIntervalNs = (frameIntervalNs * 7 + delta) / 8;
                        sourceFps = 1000000000.0f / frameIntervalNs;
                    }
                }
                lastFrameTimeNs = now;
                saveCurrentToPrevFBO();
                surfaceTexture.updateTexImage();
                if (mode == 4) updateMemcVectors();
                frameAvailable = false;
                newFrame = true;
            }
        }
        float blend = 1.0f;
        if (!newFrame && lastFrameTimeNs > 0) {
            float t = Math.max(0f, Math.min(1.15f, (float)(now - lastFrameTimeNs) / (float)frameIntervalNs));
            blend = (mode == 4) ? Math.min(1.12f, 0.28f + t * 0.84f) : Math.min(1f, t);
        } else if (newFrame) {
            blend = (mode == 4) ? 0.28f : 0.0f;
        }

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        GLES20.glViewport(0, 0, viewWidth, viewHeight);
        GLES20.glClearColor(0f, 0f, 0f, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        GLES20.glUseProgram(program);

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uCurrTex"), 0);
        

        GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, prevTexId);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uPrevTex"), 1);

                GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uMode"), mode);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uGenMult"), lsfgMult);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uFlowScale"), flowScale);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uLsfgScaleType"), lsfgScaleType);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uReconMode"), reconMode);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uContrast"), contrast);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uSaturation"), saturation);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uSharpness"), sharpness);
        
        GLES20.glUniform2f(GLES20.glGetUniformLocation(program, "uTexelSize"), 1.0f / Math.max(1, videoWidth), 1.0f / Math.max(1, videoHeight));
        GLES20.glActiveTexture(GLES20.GL_TEXTURE2);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, memcVecTexId);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uMemcTex"), 2);
        int subPasses = 1;
        if (mode == 4 && memcTargetFps > 60) {
            float ratio = memcTargetFps / 60.0f;
            int base = (int) Math.floor(ratio);
            memcFracAccum += (ratio - base);
            int extra = (int) Math.floor(memcFracAccum + 0.001f);
            if (extra > 0) memcFracAccum -= extra;
            subPasses = Math.max(1, Math.min(5, base + extra));
        }
        if (subPasses > 1) {
            float dt = (1.0f / Math.max(24.0f, sourceFps)) / (float) subPasses;
            for (int p = 0; p < subPasses - 1; p++) {
                float subBlend = Math.max(0.0f, Math.min(1.0f, blend - (subPasses - 1 - p) * (dt * sourceFps)));
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, memcFboSubId);
                GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, memcSubTexId, 0);
                GLES20.glViewport(0, 0, 640, 360);
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uBlendFactor"), subBlend);
                drawQuad(program, "aPosition", "aTexCoord", false);
                frameCounter++;
            }
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
            GLES20.glViewport(0, 0, viewWidth, viewHeight);
        }
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uBlendFactor"), blend);
        drawQuad(program, "aPosition", "aTexCoord", true);
        frameCounter++;
        if (now - lastFpsCalcTime >= 500000000L) {
            if (lastFpsCalcTime > 0) {
                float raw = (frameCounter * 1000000000.0f) / (now - lastFpsCalcTime);
                outputFps = (mode == 0) ? sourceFps : raw;
            }
            frameCounter = 0; lastFpsCalcTime = now;
        }
    }

    private void updateMemcVectors() {
        memcPrevBuf.position(0); memcPrevBuf.put(memcCurrBuf); memcPrevBuf.position(0);
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, memcFboId);
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, memcCurrTexId, 0);
        GLES20.glViewport(0, 0, 256, 144);
        GLES20.glUseProgram(copyProgram);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(copyProgram, "uTex"), 0);
        drawQuad(copyProgram, "aPos", "aTex", false);
        memcCurrBuf.position(0);
        GLES20.glReadPixels(0, 0, 256, 144, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, memcCurrBuf);
        memcCurrBuf.position(0); memcVecBuf.position(0);
        NativeEngine.computeMemc(memcPrevBuf, memcCurrBuf, memcVecBuf);
        memcVecBuf.position(0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, memcVecTexId);
        GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, 32, 18, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, memcVecBuf);
    }

    private void saveCurrentToPrevFBO() {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboId);
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, prevTexId, 0);
        GLES20.glViewport(0, 0, 256, 144);
        GLES20.glUseProgram(copyProgram);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(copyProgram, "uTex"), 0);
        drawQuad(copyProgram, "aPos", "aTex", false);
    }

    private void drawQuad(int prog, String posName, String texName, boolean useAspect) {
        int posLoc = GLES20.glGetAttribLocation(prog, posName);
        int texLoc = GLES20.glGetAttribLocation(prog, texName);
        if (useAspect) {
            synchronized (quadBuffer) {
                quadBuffer.position(0);
                GLES20.glEnableVertexAttribArray(posLoc);
                GLES20.glVertexAttribPointer(posLoc, 2, GLES20.GL_FLOAT, false, 16, quadBuffer);
                quadBuffer.position(2);
                GLES20.glEnableVertexAttribArray(texLoc);
                GLES20.glVertexAttribPointer(texLoc, 2, GLES20.GL_FLOAT, false, 16, quadBuffer);
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
            }
        } else {
            FloatBuffer full = fullBuffer;
            full.clear(); full.put(new float[]{-1f,-1f,0f,1f, 1f,-1f,1f,1f, -1f,1f,0f,0f, 1f,1f,1f,0f}).position(0);
            GLES20.glEnableVertexAttribArray(posLoc);
            GLES20.glVertexAttribPointer(posLoc, 2, GLES20.GL_FLOAT, false, 16, full);
            full.position(2);
            GLES20.glEnableVertexAttribArray(texLoc);
            GLES20.glVertexAttribPointer(texLoc, 2, GLES20.GL_FLOAT, false, 16, full);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        }
    }

    private int buildSimpleProgram(String vsCode, String fsCode) {
        int vs = GLES20.glCreateShader(GLES20.GL_VERTEX_SHADER); GLES20.glShaderSource(vs, vsCode); GLES20.glCompileShader(vs);
        int fs = GLES20.glCreateShader(GLES20.GL_FRAGMENT_SHADER); GLES20.glShaderSource(fs, fsCode); GLES20.glCompileShader(fs);
        int p = GLES20.glCreateProgram(); GLES20.glAttachShader(p, vs); GLES20.glAttachShader(p, fs); GLES20.glLinkProgram(p);
        return p;
    }
}
