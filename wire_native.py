import os, re

SRC = "src/com/axeci/smoothplayer"

# 1. VideoRenderer.java: usar NativeEngine.processFrame (512x288 Movil / 320x180 TV)
vr_code = """package com.axeci.smoothplayer;

import android.content.Context;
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
    public interface SurfaceCallback { void onSurfaceReady(Surface s); }
    private final SurfaceCallback callback;
    private GLSurfaceView hostView;
    private int oesTexId, nativeTexId, fboId, mainProg, copyProg;
    private SurfaceTexture surfaceTexture;
    private volatile boolean frameAvailable = false;
    private long lastFrameNs = 0, frameIntervalNs = 16666666L;
    private int fgMode = 0, nediMode = 0, genMult = 2;
    private int procW = 512, procH = 288;
    private ByteBuffer prevBuf, currBuf, outBuf;
    private boolean hasPrev = false;

    private static final float[] QUAD = { -1f, -1f, 0f, 1f,  1f, -1f, 1f, 1f,  -1f, 1f, 0f, 0f,  1f, 1f, 1f, 0f };
    private final FloatBuffer quadBuf;

    private static final String COPY_VS = "attribute vec4 aPos; attribute vec2 aTex; varying vec2 vTex; void main(){ gl_Position=aPos; vTex=aTex; }";
    private static final String COPY_FS = "#extension GL_OES_EGL_image_external : require\\nprecision mediump float; varying vec2 vTex; uniform samplerExternalOES uTex; void main(){ gl_FragColor = texture2D(uTex, vTex); }";

    public VideoRenderer(Context ctx, SurfaceCallback cb) {
        this.callback = cb;
        quadBuf = ByteBuffer.allocateDirect(QUAD.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        quadBuf.put(QUAD).position(0);
        applyProfile(LiquidGlass.isTv(ctx));
    }

    public void attachView(GLSurfaceView v) { this.hostView = v; }
    public void applyProfile(boolean isTv) {
        NativeEngine.setTvProfile(isTv);
        int nw = isTv ? 320 : 512, nh = isTv ? 180 : 288;
        if (nw != procW || prevBuf == null) {
            procW = nw; procH = nh;
            int bytes = procW * procH * 4;
            prevBuf = ByteBuffer.allocateDirect(bytes);
            currBuf = ByteBuffer.allocateDirect(bytes);
            outBuf = ByteBuffer.allocateDirect(bytes);
            hasPrev = false;
        }
    }

    public void setMode(int m) { this.fgMode = m; }
    public int getMode() { return fgMode; }
    public void setGenMult(int m) { this.genMult = Math.max(2, Math.min(4, m)); }
    public int getGenMult() { return genMult; }
    public void setMemcTarget(int hz) { this.genMult = (hz >= 90) ? 2 : 2; }
    public int getMemcTarget() { return NativeEngine.isTvProfile() ? 60 : 120; }
    public void setReconMode(int r) { this.nediMode = r; }
    public int getReconMode() { return nediMode; }
    public void setContrast(float c) {}
    public void setSaturation(float s) {}
    public void setSharpness(float s) {}

    @Override public void onFrameAvailable(SurfaceTexture st) {
        frameAvailable = true;
        if (hostView != null) hostView.requestRender();
    }

    @Override public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        int[] tex = new int[2]; GLES20.glGenTextures(2, tex, 0);
        oesTexId = tex[0]; nativeTexId = tex[1];
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, nativeTexId);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, procW, procH, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);

        int[] fbo = new int[1]; GLES20.glGenFramebuffers(1, fbo, 0); fboId = fbo[0];
        mainProg = NativeEngine.initShader();
        int vs = GLES20.glCreateShader(GLES20.GL_VERTEX_SHADER); GLES20.glShaderSource(vs, COPY_VS); GLES20.glCompileShader(vs);
        int fs = GLES20.glCreateShader(GLES20.GL_FRAGMENT_SHADER); GLES20.glShaderSource(fs, COPY_FS); GLES20.glCompileShader(fs);
        copyProg = GLES20.glCreateProgram(); GLES20.glAttachShader(copyProg, vs); GLES20.glAttachShader(copyProg, fs); GLES20.glLinkProgram(copyProg);

        surfaceTexture = new SurfaceTexture(oesTexId);
        surfaceTexture.setOnFrameAvailableListener(this);
        if (callback != null) callback.onSurfaceReady(new Surface(surfaceTexture));
    }

    @Override public void onSurfaceChanged(GL10 gl, int w, int h) { GLES20.glViewport(0, 0, w, h); }

    private void drawQuad(int prog, String pName, String tName) {
        int ap = GLES20.glGetAttribLocation(prog, pName), at = GLES20.glGetAttribLocation(prog, tName);
        quadBuf.position(0); GLES20.glEnableVertexAttribArray(ap); GLES20.glVertexAttribPointer(ap, 2, GLES20.GL_FLOAT, false, 16, quadBuf);
        quadBuf.position(2); GLES20.glEnableVertexAttribArray(at); GLES20.glVertexAttribPointer(at, 2, GLES20.GL_FLOAT, false, 16, quadBuf);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
    }

    @Override public void onDrawFrame(GL10 gl) {
        long now = System.nanoTime();
        if (frameAvailable && surfaceTexture != null) {
            surfaceTexture.updateTexImage();
            frameAvailable = false;
            if (lastFrameNs > 0) {
                long dt = now - lastFrameNs;
                if (dt > 4000000L && dt < 100000000L) frameIntervalNs = (frameIntervalNs * 3 + dt) / 4;
            }
            lastFrameNs = now;
            if (fgMode > 0 || nediMode > 0) {
                if (hasPrev) { prevBuf.position(0); currBuf.position(0); prevBuf.put(currBuf); }
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboId);
                GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, nativeTexId, 0);
                GLES20.glViewport(0, 0, procW, procH);
                GLES20.glUseProgram(copyProg);
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
                GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId);
                GLES20.glUniform1i(GLES20.glGetUniformLocation(copyProg, "uTex"), 0);
                drawQuad(copyProg, "aPos", "aTex");
                currBuf.position(0);
                GLES20.glReadPixels(0, 0, procW, procH, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, currBuf);
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
                hasPrev = true;
            }
        }

        boolean useNative = (fgMode > 0 || nediMode > 0) && hasPrev;
        if (useNative) {
            float alpha = 1.0f;
            if (fgMode > 0 && frameIntervalNs > 0) {
                alpha = Math.min(1.0f, Math.max(0.0f, (float)(now - lastFrameNs) / (float)frameIntervalNs));
            }
            prevBuf.position(0); currBuf.position(0); outBuf.position(0);
            NativeEngine.processFrame(prevBuf, currBuf, outBuf, procW, procH, alpha, fgMode, nediMode);
            outBuf.position(0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, nativeTexId);
            GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, procW, procH, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, outBuf);
        }

        GLES20.glClearColor(0f, 0f, 0f, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        GLES20.glUseProgram(mainProg);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(mainProg, "uCurrTex"), 0);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, nativeTexId);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(mainProg, "uNativeTex"), 1);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(mainProg, "uUseNative"), useNative ? 1 : 0);
        drawQuad(mainProg, "aPosition", "aTexCoord");
        if (fgMode > 0 && hostView != null) hostView.requestRender();
    }
}
"""
open(os.path.join(SRC, "VideoRenderer.java"), "w", encoding="utf-8").write(vr_code)

# 2. MainActivity.java: agregar las 2 opciones limpias en showMainMenu (Frame Generation + Mejorar Imagen NEDI con Perfil Movil/TV)
pm = os.path.join(SRC, "MainActivity.java")
mc = open(pm, encoding="utf-8").read()

menu_rows = """        final boolean isTvDev = LiquidGlass.isTv(this);
        final String profTag = isTvDev ? " (Perfil TV 60Hz)" : " (Perfil Móvil 120Hz)";
        final String[] fgOpts = new String[]{"Off", "Auto" + profTag};
        card.addView(LiquidGlass.makeRow(this, "⚡", "Frame Generation", fgOpts[Math.min(curMode, 1)] + " ›", new View.OnClickListener(){
            public void onClick(View v){
                d.dismiss();
                showGlassSelect("Frame Generation" + profTag, fgOpts, Math.min(curMode, 1), new java.util.function.IntConsumer(){
                    public void accept(int i){ curMode = i; renderer.setMode(i); }
                });
            }
        }));
        final String[] nediOpts = new String[]{"Off", "NEDI Normal" + profTag, "NEDI Alto" + profTag};
cd ~/SmoothPlayer && rm -f wire_native.py && cat << 'EOF' > src/com/axeci/smoothplayer/VideoRenderer.java
package com.axeci.smoothplayer;

import android.content.Context;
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
    public interface SurfaceCallback { void onSurfaceReady(Surface s); }
    private final SurfaceCallback callback;
    private GLSurfaceView hostView;
    private int oesTexId, nativeTexId, fboId, mainProg, copyProg;
    private SurfaceTexture surfaceTexture;
    private volatile boolean frameAvailable = false;
    private long lastFrameNs = 0, frameIntervalNs = 16666666L;
    private int fgMode = 0, nediMode = 0, genMult = 2, procW = 512, procH = 288;
    private ByteBuffer prevBuf, currBuf, outBuf;
    private boolean hasPrev = false;
    private static final float[] QUAD = { -1f, -1f, 0f, 1f,  1f, -1f, 1f, 1f,  -1f, 1f, 0f, 0f,  1f, 1f, 1f, 0f };
    private final FloatBuffer quadBuf;
    private static final String COPY_VS = "attribute vec4 aPos; attribute vec2 aTex; varying vec2 vTex; void main(){ gl_Position=aPos; vTex=aTex; }";
    private static final String COPY_FS = "#extension GL_OES_EGL_image_external : require\nprecision mediump float; varying vec2 vTex; uniform samplerExternalOES uTex; void main(){ gl_FragColor = texture2D(uTex, vTex); }";

    public VideoRenderer(Context ctx, SurfaceCallback cb) {
        this.callback = cb;
        quadBuf = ByteBuffer.allocateDirect(QUAD.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        quadBuf.put(QUAD).position(0);
        applyProfile(LiquidGlass.isTv(ctx));
    }

    public void attachView(GLSurfaceView v) { this.hostView = v; }
    public void applyProfile(boolean isTv) {
        NativeEngine.setTvProfile(isTv);
        int nw = isTv ? 320 : 512, nh = isTv ? 180 : 288;
        if (nw != procW || prevBuf == null) {
            procW = nw; procH = nh; int bytes = procW * procH * 4;
            prevBuf = ByteBuffer.allocateDirect(bytes); currBuf = ByteBuffer.allocateDirect(bytes); outBuf = ByteBuffer.allocateDirect(bytes); hasPrev = false;
        }
    }

    public void setMode(int m) { this.fgMode = m; }
    public int getMode() { return fgMode; }
    public void setGenMult(int m) { this.genMult = m; }
    public int getGenMult() { return genMult; }
    public void setMemcTarget(int hz) {}
    public int getMemcTarget() { return NativeEngine.isTvProfile() ? 60 : 120; }
    public void setReconMode(int r) { this.nediMode = r; }
    public int getReconMode() { return nediMode; }
    public void setContrast(float c) {}
    public void setSaturation(float s) {}
    public void setSharpness(float s) {}

    @Override public void onFrameAvailable(SurfaceTexture st) { frameAvailable = true; if (hostView != null) hostView.requestRender(); }

    @Override public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        int[] tex = new int[2]; GLES20.glGenTextures(2, tex, 0); oesTexId = tex[0]; nativeTexId = tex[1];
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, nativeTexId);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, procW, procH, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
        int[] fbo = new int[1]; GLES20.glGenFramebuffers(1, fbo, 0); fboId = fbo[0];
        mainProg = NativeEngine.initShader();
        int vs = GLES20.glCreateShader(GLES20.GL_VERTEX_SHADER); GLES20.glShaderSource(vs, COPY_VS); GLES20.glCompileShader(vs);
        int fs = GLES20.glCreateShader(GLES20.GL_FRAGMENT_SHADER); GLES20.glShaderSource(fs, COPY_FS); GLES20.glCompileShader(fs);
        copyProg = GLES20.glCreateProgram(); GLES20.glAttachShader(copyProg, vs); GLES20.glAttachShader(copyProg, fs); GLES20.glLinkProgram(copyProg);
        surfaceTexture = new SurfaceTexture(oesTexId); surfaceTexture.setOnFrameAvailableListener(this);
        if (callback != null) callback.onSurfaceReady(new Surface(surfaceTexture));
    }

    @Override public void onSurfaceChanged(GL10 gl, int w, int h) { GLES20.glViewport(0, 0, w, h); }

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
            if (lastFrameNs > 0) { long dt = now - lastFrameNs; if (dt > 4000000L && dt < 100000000L) frameIntervalNs = (frameIntervalNs * 3 + dt) / 4; }
            lastFrameNs = now;
            if (fgMode > 0 || nediMode > 0) {
                if (hasPrev) { prevBuf.position(0); currBuf.position(0); prevBuf.put(currBuf); }
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboId);
                GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, nativeTexId, 0);
                GLES20.glViewport(0, 0, procW, procH); GLES20.glUseProgram(copyProg);
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId);
                GLES20.glUniform1i(GLES20.glGetUniformLocation(copyProg, "uTex"), 0);
                drawQuad(copyProg, "aPos", "aTex"); currBuf.position(0);
                GLES20.glReadPixels(0, 0, procW, procH, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, currBuf);
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0); hasPrev = true;
            }
        }
        boolean useNative = (fgMode > 0 || nediMode > 0) && hasPrev;
        if (useNative) {
            float alpha = (fgMode > 0 && frameIntervalNs > 0) ? Math.min(1.0f, Math.max(0.0f, (float)(now - lastFrameNs) / (float)frameIntervalNs)) : 1.0f;
            prevBuf.position(0); currBuf.position(0); outBuf.position(0);
            NativeEngine.processFrame(prevBuf, currBuf, outBuf, procW, procH, alpha, fgMode, nediMode);
            outBuf.position(0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, nativeTexId);
            GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, procW, procH, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, outBuf);
        }
        GLES20.glClearColor(0f, 0f, 0f, 1f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        GLES20.glUseProgram(mainProg);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(mainProg, "uCurrTex"), 0);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, nativeTexId);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(mainProg, "uNativeTex"), 1);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(mainProg, "uUseNative"), useNative ? 1 : 0);
        drawQuad(mainProg, "aPosition", "aTexCoord");
        if (fgMode > 0 && hostView != null) hostView.requestRender();
    }
}
