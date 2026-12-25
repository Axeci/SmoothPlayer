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
    private int oesTexId, capTexId, outTexId, fboId, tex2dProg, oesProg;
    private SurfaceTexture surfaceTexture;
    private volatile boolean frameAvailable = false;
    private long lastFrameNs = 0, frameIntervalNs = 16666666L;
    private int fgMode = 0, nediMode = 0, procW = 512, procH = 288, viewW = 1920, viewH = 1080, vidW = 16, vidH = 9;
    private float srcFps = 30f, outFps = 60f;
    private ByteBuffer prevBuf, currBuf, outBuf;
    private boolean hasPrev = false, validPixels = false;
    private static final float[] QUAD = { -1f, -1f, 0f, 1f,  1f, -1f, 1f, 1f,  -1f, 1f, 0f, 0f,  1f, 1f, 1f, 0f };
    private final FloatBuffer quadBuf;
    private static final String OES_VS = "attribute vec4 aPos; attribute vec2 aTex; varying vec2 vTex; void main(){ gl_Position=aPos; vTex=aTex; }";
    private static final String OES_FS = "#extension GL_OES_EGL_image_external : require\nprecision mediump float; varying vec2 vTex; uniform samplerExternalOES uTex; void main(){ gl_FragColor = texture2D(uTex, vTex); }";

    public VideoRenderer(SurfaceReadyListener l) {
        this.listener = l;
        quadBuf = ByteBuffer.allocateDirect(QUAD.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        quadBuf.put(QUAD).position(0); allocBuffers(512, 288);
    }
    public void attachView(GLSurfaceView v) {
        this.hostView = v;
        if (v != null && v.getContext() != null) {
            UiModeManager um = (UiModeManager) v.getContext().getSystemService(Context.UI_MODE_SERVICE);
            boolean isTv = (um != null && um.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION);
            NativeEngine.setTvProfile(isTv); allocBuffers(isTv ? 320 : 512, isTv ? 180 : 288);
        }
    }
    private void allocBuffers(int nw, int nh) {
        if (nw == procW && prevBuf != null) return;
        procW = nw; procH = nh; int bytes = procW * procH * 4;
        prevBuf = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder());
        currBuf = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder());
        outBuf = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder());
        hasPrev = false; validPixels = false;
    }
    public void setVideoSize(int w, int h) { if (w > 0 && h > 0) { vidW = w; vidH = h; } }
    public float getAspectRatio() { return (vidH > 0) ? ((float) vidW / (float) vidH) : (16f / 9f); }
    public void setScaleMode(int m) {}
    public float getSourceFps() { return srcFps; }
    public float getOutputFps() { return outFps; }
    public void setMode(int m) { fgMode = m; }
    public int getMode() { return fgMode; }
    public void setReconMode(int r) { nediMode = r; }
    public int getReconMode() { return nediMode; }
    public void setLsfgMult(int m) {}
    public int getLsfgMult() { return 2; }
    public void setMemcTargetFps(int hz) {}
    public int getMemcTargetFps() { return (fgMode == 1 || NativeEngine.isTvProfile()) ? 60 : 120; }
    public void setColorParams(float c, float s, float sh) {}
    public float getContrast() { return 1f; }
    public float getSaturation() { return 1f; }
    public float getSharpness() { return 0f; }

    @Override public void onFrameAvailable(SurfaceTexture st) { frameAvailable = true; if (hostView != null) hostView.requestRender(); }
    @Override public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        int[] tex = new int[3]; GLES20.glGenTextures(3, tex, 0); oesTexId = tex[0]; capTexId = tex[1]; outTexId = tex[2];
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        for (int tId : new int[]{capTexId, outTexId}) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tId);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, procW, procH, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
        }
        int[] fbo = new int[1]; GLES20.glGenFramebuffers(1, fbo, 0); fboId = fbo[0]; tex2dProg = NativeEngine.initShader();
        int vs = GLES20.glCreateShader(GLES20.GL_VERTEX_SHADER); GLES20.glShaderSource(vs, OES_VS); GLES20.glCompileShader(vs);
        int fs = GLES20.glCreateShader(GLES20.GL_FRAGMENT_SHADER); GLES20.glShaderSource(fs, OES_FS); GLES20.glCompileShader(fs);
        oesProg = GLES20.glCreateProgram(); GLES20.glAttachShader(oesProg, vs); GLES20.glAttachShader(oesProg, fs); GLES20.glLinkProgram(oesProg);
        surfaceTexture = new SurfaceTexture(oesTexId); surfaceTexture.setOnFrameAvailableListener(this);
        if (listener != null) listener.onSurfaceReady(new Surface(surfaceTexture));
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
        if (frameAvailable && surfaceTexture != null) {
            surfaceTexture.updateTexImage(); frameAvailable = false;
            if (lastFrameNs > 0) { long dt = now - lastFrameNs; if (dt > 4000000L && dt < 100000000L) { frameIntervalNs = (frameIntervalNs * 3 + dt) / 4; srcFps = 1000000000f / frameIntervalNs; } }
            lastFrameNs = now;
            if (fgMode > 0 || nediMode > 0) {
                if (hasPrev && validPixels) { prevBuf.position(0); currBuf.position(0); prevBuf.put(currBuf); }
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboId);
                GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, capTexId, 0);
                GLES20.glViewport(0, 0, procW, procH); GLES20.glUseProgram(oesProg);
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId);
                GLES20.glUniform1i(GLES20.glGetUniformLocation(oesProg, "uTex"), 0);
                drawQuad(oesProg, "aPos", "aTex"); GLES20.glFinish(); currBuf.position(0);
                GLES20.glReadPixels(0, 0, procW, procH, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, currBuf);
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
                int nonZero = 0;
                for (int k = 0; k < procW * procH * 4; k += 256) { if ((currBuf.get(k) & 0xFF) != 0) nonZero++; }
                validPixels = (nonZero > 4);
                if (validPixels) hasPrev = true;
            }
        }
        GLES20.glViewport(0, 0, viewW, viewH); GLES20.glClearColor(0f, 0f, 0f, 1f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        boolean useNative = (fgMode > 0 || nediMode > 0) && hasPrev && validPixels;
        if (useNative) {
            float raw = (fgMode > 0 && frameIntervalNs > 0) ? Math.min(1.0f, Math.max(0.0f, (float)(now - lastFrameNs) / (float)frameIntervalNs)) : 1.0f;
            float alpha = (fgMode == 1 || NativeEngine.isTvProfile()) ? (raw < 0.5f ? 0.5f : 1.0f) : raw;
            prevBuf.position(0); currBuf.position(0); outBuf.position(0);
            NativeEngine.processFrame(prevBuf, currBuf, outBuf, procW, procH, alpha, fgMode, nediMode);
            outBuf.position(0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, outTexId);
            GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, procW, procH, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, outBuf);
            GLES20.glUseProgram(tex2dProg); GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, outTexId);
            GLES20.glUniform1i(GLES20.glGetUniformLocation(tex2dProg, "uNativeTex"), 0); drawQuad(tex2dProg, "aPosition", "aTexCoord");
            outFps = (fgMode > 0) ? ((fgMode == 1 || NativeEngine.isTvProfile()) ? 60f : 120f) : srcFps;
        } else {
            GLES20.glUseProgram(oesProg); GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId);
            GLES20.glUniform1i(GLES20.glGetUniformLocation(oesProg, "uTex"), 0); drawQuad(oesProg, "aPos", "aTex"); outFps = srcFps;
        }
        if (fgMode > 0 && hostView != null) hostView.requestRender();
    }
}
    @Override public void onFrameAvailable(SurfaceTexture st) { frameAvailable = true; if (hostView != null) hostView.requestRender(); }
    @Override public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        hasPrev = false; validPixels = false;
        int[] tex = new int[3]; GLES20.glGenTextures(3, tex, 0); oesTexId = tex[0]; capTexId = tex[1]; outTexId = tex[2];
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        for (int tId : new int[]{capTexId, outTexId}) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tId);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, procW, procH, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
        }
        int[] fbo = new int[1]; GLES20.glGenFramebuffers(1, fbo, 0); fboId = fbo[0]; tex2dProg = NativeEngine.initShader();
        int vs = GLES20.glCreateShader(GLES20.GL_VERTEX_SHADER); GLES20.glShaderSource(vs, OES_VS); GLES20.glCompileShader(vs);
        int fs = GLES20.glCreateShader(GLES20.GL_FRAGMENT_SHADER); GLES20.glShaderSource(fs, OES_FS); GLES20.glCompileShader(fs);
        oesProg = GLES20.glCreateProgram(); GLES20.glAttachShader(oesProg, vs); GLES20.glAttachShader(oesProg, fs); GLES20.glLinkProgram(oesProg);
        surfaceTexture = new SurfaceTexture(oesTexId); surfaceTexture.setOnFrameAvailableListener(this);
        if (listener != null) listener.onSurfaceReady(new Surface(surfaceTexture));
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
        if (frameAvailable && surfaceTexture != null) {
            surfaceTexture.updateTexImage(); frameAvailable = false;
            if (lastFrameNs > 0) { long dt = now - lastFrameNs; if (dt > 4000000L && dt < 100000000L) { frameIntervalNs = (frameIntervalNs * 3 + dt) / 4; srcFps = 1000000000f / frameIntervalNs; } }
            lastFrameNs = now;
            if (fgMode > 0 || nediMode > 0) {
                if (hasPrev && validPixels) { prevBuf.position(0); currBuf.position(0); prevBuf.put(currBuf); }
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboId);
                GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, capTexId, 0);
                GLES20.glViewport(0, 0, procW, procH); GLES20.glUseProgram(oesProg);
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId);
                GLES20.glUniform1i(GLES20.glGetUniformLocation(oesProg, "uTex"), 0);
                drawQuad(oesProg, "aPos", "aTex"); GLES20.glFinish(); currBuf.position(0);
                GLES20.glReadPixels(0, 0, procW, procH, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, currBuf);
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
                long lumaSum = 0;
                for (int k = 0; k < procW * procH * 4; k += 64) { lumaSum += (currBuf.get(k) & 0xFF) + (currBuf.get(k+1) & 0xFF) + (currBuf.get(k+2) & 0xFF); }
                validPixels = (lumaSum > 2000L);
                if (validPixels) hasPrev = true;
                if (!loggedDiag) {
                    loggedDiag = true;
                    try { java.io.FileWriter fw = new java.io.FileWriter("/sdcard/Download/SmoothPlayer_log.txt", true); fw.write("FBO lumaSum=" + lumaSum + " valid=" + validPixels + "\n"); fw.close(); } catch (Throwable ignored) {}
                }
            }
        }
        GLES20.glViewport(0, 0, viewW, viewH); GLES20.glClearColor(0f, 0f, 0f, 1f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        // Capa base siempre visible para evitar pantalla negra
        GLES20.glUseProgram(oesProg); GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(oesProg, "uTex"), 0); drawQuad(oesProg, "aPos", "aTex");
        boolean useNative = (fgMode > 0 || nediMode > 0) && hasPrev && validPixels;
        if (useNative) {
            float raw = (fgMode > 0 && frameIntervalNs > 0) ? Math.min(1.0f, Math.max(0.0f, (float)(now - lastFrameNs) / (float)frameIntervalNs)) : 1.0f;
            float alpha = (fgMode == 1 || NativeEngine.isTvProfile()) ? (raw < 0.5f ? 0.5f : 1.0f) : raw;
            prevBuf.position(0); currBuf.position(0); outBuf.position(0);
            NativeEngine.processFrame(prevBuf, currBuf, outBuf, procW, procH, alpha, fgMode, nediMode);
            outBuf.position(0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, outTexId);
            GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, procW, procH, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, outBuf);
            GLES20.glUseProgram(tex2dProg); GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, outTexId);
            GLES20.glUniform1i(GLES20.glGetUniformLocation(tex2dProg, "uNativeTex"), 0); drawQuad(tex2dProg, "aPosition", "aTexCoord");
            outFps = (fgMode > 0) ? ((fgMode == 1 || NativeEngine.isTvProfile()) ? 60f : 120f) : srcFps;
        } else { outFps = srcFps; }
    }
}
