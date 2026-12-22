#include <jni.h>
#include <stdint.h>
#include <stddef.h>
#include <dlfcn.h>

typedef unsigned int GLenum;
typedef unsigned int GLuint;
typedef int GLint;
typedef int GLsizei;
typedef char GLchar;

#define GL_FRAGMENT_SHADER 0x8B30
#define GL_VERTEX_SHADER   0x8B31

typedef GLuint (*PFN_glCreateShader)(GLenum);
typedef void (*PFN_glShaderSource)(GLuint, GLsizei, const GLchar *const*, const GLint *);
typedef void (*PFN_glCompileShader)(GLuint);
typedef GLuint (*PFN_glCreateProgram)(void);
typedef void (*PFN_glAttachShader)(GLuint, GLuint);
typedef void (*PFN_glLinkProgram)(GLuint);

static const char* VERTEX_SHADER =
"attribute vec4 aPosition;\n"
"attribute vec2 aTexCoord;\n"
"varying vec2 vTexCoord;\n"
"void main() {\n"
"    gl_Position = aPosition;\n"
"    vTexCoord = aTexCoord;\n"
"}\n";

static const char* FRAGMENT_SHADER =
"#extension GL_OES_EGL_image_external : require\n"
"precision mediump float;\n"
"varying vec2 vTexCoord;\n"
"uniform samplerExternalOES uCurrTex;\n"
"uniform sampler2D uPrevTex;\n"
"uniform sampler2D uMemcTex;\n"
"uniform sampler2D uMemcTex;\n"
"uniform float uBlendFactor;\n"
"uniform int uMode;\n"
"uniform int uEnhance;\n"
"uniform int uFsrMode;\n"
"uniform vec2 uTexelSize;\n"
"vec4 samplePrev(vec2 uv) {\n"
"    vec2 c = clamp(uv, 0.001, 0.999);\n"
"    return texture2D(uPrevTex, vec2(c.x, 1.0 - c.y));\n"
"}\n"
"void main() {\n"
"    vec4 curr = texture2D(uCurrTex, vTexCoord);\n"
"    gl_FragColor = curr;\n"
"    if (uMode != 0 && uBlendFactor > 0.01) {\n"
"        vec4 prev = samplePrev(vTexCoord);\n"
"        if (uMode == 1 || uMode == 2) {\n"
"            float th = (uMode == 2) ? 0.14 : 0.16;\n"
"            float mask = 1.0 - smoothstep(0.02, th, length(curr.rgb - prev.rgb));\n"
"            gl_FragColor = mix(curr, mix(prev, curr, uBlendFactor), mask);\n"
"        } else if (uMode == 3) {\n"
"            vec3 diffRgb = abs(curr.rgb - prev.rgb);\n"
"            float diff = max(diffRgb.r, max(diffRgb.g, diffRgb.b));\n"
"            float antiGhost = 1.0 - smoothstep(0.04, 0.16, diff);\n"
"            float p = (uGenMult >= 4) ? 0.80 : (uGenMult == 3 ? 0.90 : 1.0);\n"
"            float t = clamp(pow(max(0.001, uBlendFactor), p), 0.0, 1.0);\n"
"            float gain = (uGenMult >= 4) ? 0.95 : (uGenMult == 3 ? 0.85 : 0.72);\n"
"            gl_FragColor = mix(curr, mix(prev, curr, t), antiGhost * gain);\n"
"        } else if (uMode == 4) {\n"
"            vec4 mv = texture2D(uMemcTex, clamp(vTexCoord, 0.001, 0.999));\n"
"            vec2 vel = (mv.rg * 2.0 - 1.0) * vec2(6.0 / 128.0, 6.0 / 72.0);\n"
"            float conf = mv.b;\n"
"            float t = clamp(uBlendFactor, 0.0, 1.0);\n"
"            vec2 uvF = clamp(vTexCoord - vel * t, 0.001, 0.999);\n"
"            vec2 uvB = clamp(vTexCoord + vel * (1.0 - t), 0.001, 0.999);\n"
"            vec4 pWarp = samplePrev(uvF);\n"
"            vec4 cWarp = texture2D(uCurrTex, uvB);\n"
"            float sad = length(pWarp.rgb - cWarp.rgb);\n"
"            float w = conf * (1.0 - smoothstep(0.08, 0.35, sad));\n"
"            vec4 comp = mix(pWarp, cWarp, t);\n"
"            vec4 fallback = mix(curr, prev, (1.0 - t) * 0.25);\n"
"            gl_FragColor = mix(fallback, comp, w);\n"
"
"        } else if (uMode == 4) {\n"
"            vec4 mv = texture2D(uMemcTex, clamp(vTexCoord, 0.001, 0.999));\n"
"            vec2 vel = (mv.rg * 2.0 - 1.0) * vec2(6.0 / 128.0, 6.0 / 72.0);\n"
"            float conf = mv.b;\n"
"            float t = clamp(uBlendFactor, 0.0, 1.0);\n"
"            vec2 uvF = clamp(vTexCoord - vel * t, 0.001, 0.999);\n"
"            vec2 uvB = clamp(vTexCoord + vel * (1.0 - t), 0.001, 0.999);\n"
"            vec4 pWarp = samplePrev(uvF);\n"
"            vec4 cWarp = texture2D(uCurrTex, uvB);\n"
"            float sad = length(pWarp.rgb - cWarp.rgb);\n"
"            float w = conf * (1.0 - smoothstep(0.08, 0.35, sad));\n"
"            vec4 comp = mix(pWarp, cWarp, t);\n"
"            vec4 fallback = mix(curr, prev, (1.0 - t) * 0.25);\n"
"            gl_FragColor = mix(fallback, comp, w);\n"
"        }\n"
"    }\n"
"    int scaler = (uFsrMode > 0) ? uFsrMode : (uEnhance == 1 ? 1 : 0);\n"
"    if (scaler > 0) {\n"
"        vec2 t = vec2(1.0 / 1280.0, 1.0 / 720.0);\n"
"        vec3 c = gl_FragColor.rgb;\n"
"        vec3 n = texture2D(uCurrTex, clamp(vTexCoord + vec2(0.0, -t.y), 0.001, 0.999)).rgb;\n"
"        vec3 s = texture2D(uCurrTex, clamp(vTexCoord + vec2(0.0,  t.y), 0.001, 0.999)).rgb;\n"
"        vec3 e = texture2D(uCurrTex, clamp(vTexCoord + vec2( t.x, 0.0), 0.001, 0.999)).rgb;\n"
"        vec3 w = texture2D(uCurrTex, clamp(vTexCoord + vec2(-t.x, 0.0), 0.001, 0.999)).rgb;\n"
"        vec3 blur = (n + s + e + w) * 0.25;\n"
"        vec3 minN = min(c, min(min(n, s), min(e, w)));\n"
"        vec3 maxN = max(c, max(max(n, s), max(e, w)));\n"
"        vec3 outRgb = c;\n"
"        if (scaler == 1) {\n"
"            outRgb = clamp(c + (c - blur) * 1.15, minN, maxN);\n"
"            outRgb = clamp((outRgb - 0.5) * 1.08 + 0.5, 0.0, 1.0);\n"
"            float l = dot(outRgb, vec3(0.299, 0.587, 0.114));\n"
"            outRgb = clamp(mix(vec3(l), outRgb, 1.08), 0.0, 1.0);\n"
"        } else if (scaler == 2) {\n"
"            vec3 W = vec3(0.299, 0.587, 0.114);\n"
"            vec2 grad = vec2(dot(e - w, W), dot(s - n, W));\n"
"            float gLen = length(grad);\n"
"            vec2 dir = (gLen > 0.01) ? (vec2(-grad.y, grad.x) / gLen) * t * 0.85 : vec2(0.0);\n"
"            vec3 a1 = texture2D(uCurrTex, clamp(vTexCoord + dir, 0.001, 0.999)).rgb;\n"
"            vec3 a2 = texture2D(uCurrTex, clamp(vTexCoord - dir, 0.001, 0.999)).rgb;\n"
"            vec3 aa = (c * 0.50) + (a1 + a2) * 0.25;\n"
"            vec3 clean = mix(blur, aa, smoothstep(0.015, 0.07, gLen));\n"
"            outRgb = clamp(clean + (clean - blur) * 0.65, minN, maxN);\n"
"        } else if (scaler == 3) {\n"
"            outRgb = clamp(c + (c - blur) * 1.45, minN * 0.96, min(vec3(1.0), maxN * 1.04));\n"
"        } else if (scaler == 4) {\n"
"            outRgb = mix(blur, c, 0.72);\n"
"            outRgb = clamp(outRgb + (outRgb - blur) * 0.45, minN, maxN);\n"
"        }\n"
"        gl_FragColor = vec4(clamp(outRgb, 0.0, 1.0), 1.0);\n"
"    }\n"
"}\n";

extern "C" JNIEXPORT jint JNICALL Java_com_axeci_smoothplayer_NativeEngine_initShader(JNIEnv* env, jclass clazz) {
    PFN_glCreateShader pCreateShader = (PFN_glCreateShader)dlsym(RTLD_DEFAULT, "glCreateShader");
    PFN_glShaderSource pShaderSource = (PFN_glShaderSource)dlsym(RTLD_DEFAULT, "glShaderSource");
    PFN_glCompileShader pCompileShader = (PFN_glCompileShader)dlsym(RTLD_DEFAULT, "glCompileShader");
    PFN_glCreateProgram pCreateProgram = (PFN_glCreateProgram)dlsym(RTLD_DEFAULT, "glCreateProgram");
    PFN_glAttachShader pAttachShader = (PFN_glAttachShader)dlsym(RTLD_DEFAULT, "glAttachShader");
    PFN_glLinkProgram pLinkProgram = (PFN_glLinkProgram)dlsym(RTLD_DEFAULT, "glLinkProgram");
    if (!pCreateShader || !pCreateProgram) return 0;
    GLuint vs = pCreateShader(GL_VERTEX_SHADER); pShaderSource(vs, 1, &VERTEX_SHADER, NULL); pCompileShader(vs);
    GLuint fs = pCreateShader(GL_FRAGMENT_SHADER); pShaderSource(fs, 1, &FRAGMENT_SHADER, NULL); pCompileShader(fs);
    GLuint p = pCreateProgram(); pAttachShader(p, vs); pAttachShader(p, fs); pLinkProgram(p);
    return (jint)p;
}

#include <stdlib.h>
#include <string.h>

static uint8_t g_luma_prev[128 * 72];
static uint8_t g_luma_curr[128 * 72];
static float g_vx[16 * 9];
static float g_vy[16 * 9];
static float g_conf[16 * 9];

extern "C" JNIEXPORT void JNICALL Java_com_axeci_smoothplayer_NativeEngine_nativeComputeMemc(
    JNIEnv* env, jclass clazz, jobject prevBuf, jobject currBuf, jobject outVecBuf) {
    if (!prevBuf || !currBuf || !outVecBuf) return;
    const uint8_t* pPrev = (const uint8_t*)env->GetDirectBufferAddress(prevBuf);
    const uint8_t* pCurr = (const uint8_t*)env->GetDirectBufferAddress(currBuf);
    uint8_t* pOut = (uint8_t*)env->GetDirectBufferAddress(outVecBuf);
    if (!pPrev || !pCurr || !pOut) return;

    const int W = 128, H = 72;
    for (int i = 0; i < W * H; i++) {
        int idx = i * 4;
        g_luma_prev[i] = (uint8_t)((pPrev[idx] * 77 + pPrev[idx + 1] * 150 + pPrev[idx + 2] * 29) >> 8);
        g_luma_curr[i] = (uint8_t)((pCurr[idx] * 77 + pCurr[idx + 1] * 150 + pCurr[idx + 2] * 29) >> 8);
    }

    const int BW = 8, BH = 8, GX = 16, GY = 9, R = 6;
    long totalBestSad = 0;
    for (int by = 0; by < GY; by++) {
        for (int bx = 0; bx < GX; bx++) {
            int x0 = bx * BW, y0 = by * BH;
            int bestSad = 1 << 30, zeroSad = 0, bdx = 0, bdy = 0;
            for (int y = 0; y < BH; y++) {
                int row = (y0 + y) * W + x0;
                for (int x = 0; x < BW; x++) {
                    int d = (int)g_luma_curr[row + x] - (int)g_luma_prev[row + x];
                    zeroSad += (d < 0 ? -d : d);
                }
            }
            bestSad = zeroSad;
            for (int dy = -R; dy <= R; dy += 2) {
                int sy0 = y0 + dy;
                if (sy0 < 0 || sy0 + BH > H) continue;
                for (int dx = -R; dx <= R; dx += 2) {
                    if (dx == 0 && dy == 0) continue;
                    int sx0 = x0 + dx;
                    if (sx0 < 0 || sx0 + BW > W) continue;
                    int sad = (dx < 0 ? -dx : dx) + (dy < 0 ? -dy : dy);
                    for (int y = 0; y < BH; y++) {
                        int rC = (y0 + y) * W + x0;
                        int rP = (sy0 + y) * W + sx0;
                        for (int x = 0; x < BW; x++) {
                            int d = (int)g_luma_curr[rC + x] - (int)g_luma_prev[rP + x];
                            sad += (d < 0 ? -d : d);
                        }
                        if (sad >= bestSad) break;
                    }
                    if (sad < bestSad) { bestSad = sad; bdx = dx; bdy = dy; }
                }
            }
            for (int dy = bdy - 1; dy <= bdy + 1; dy++) {
                int sy0 = y0 + dy;
                if (sy0 < 0 || sy0 + BH > H) continue;
                for (int dx = bdx - 1; dx <= bdx + 1; dx++) {
                    int sx0 = x0 + dx;
                    if (sx0 < 0 || sx0 + BW > W) continue;
                    int sad = (dx < 0 ? -dx : dx) + (dy < 0 ? -dy : dy);
                    for (int y = 0; y < BH; y++) {
                        int rC = (y0 + y) * W + x0;
                        int rP = (sy0 + y) * W + sx0;
                        for (int x = 0; x < BW; x++) {
                            int d = (int)g_luma_curr[rC + x] - (int)g_luma_prev[rP + x];
                            sad += (d < 0 ? -d : d);
                        }
                        if (sad >= bestSad) break;
                    }
                    if (sad < bestSad) { bestSad = sad; bdx = dx; bdy = dy; }
                }
            }
            int bi = by * GX + bx;
            totalBestSad += bestSad;
            g_vx[bi] = (float)bdx / (float)R;
            g_vy[bi] = (float)bdy / (float)R;
            float errNorm = (float)bestSad / (64.0f * 28.0f);
            float c = 1.0f - errNorm;
            g_conf[bi] = c < 0.0f ? 0.0f : (c > 1.0f ? 1.0f : c);
        }
    }

    bool sceneCut = (totalBestSad / (GX * GY)) > (64 * 34);
    for (int by = 0; by < GY; by++) {
        for (int bx = 0; bx < GX; bx++) {
            int bi = by * GX + bx;
            float sx = 0.0f, sy = 0.0f, sw = 0.0f;
            if (!sceneCut) {
                for (int oy = -1; oy <= 1; oy++) {
                    int ny = by + oy;
                    if (ny < 0 || ny >= GY) continue;
                    for (int ox = -1; ox <= 1; ox++) {
                        int nx = bx + ox;
                        if (nx < 0 || nx >= GX) continue;
                        int ni = ny * GX + nx;
                        float w = (ox == 0 && oy == 0) ? 2.0f : 1.0f;
                        sx += g_vx[ni] * w; sy += g_vy[ni] * w; sw += w;
                    }
                }
            }
            float vx = (sw > 0.0f) ? (sx / sw) : 0.0f;
            float vy = (sw > 0.0f) ? (sy / sw) : 0.0f;
            float cf = sceneCut ? 0.0f : g_conf[bi];
            int o = bi * 4;
            int ivx = (int)((vx * 0.5f + 0.5f) * 255.0f);
            int ivy = (int)((vy * 0.5f + 0.5f) * 255.0f);
            int icf = (int)(cf * 255.0f);
            pOut[o] = (uint8_t)(ivx < 0 ? 0 : (ivx > 255 ? 255 : ivx));
            pOut[o + 1] = (uint8_t)(ivy < 0 ? 0 : (ivy > 255 ? 255 : ivy));
            pOut[o + 2] = (uint8_t)(icf < 0 ? 0 : (icf > 255 ? 255 : icf));
            pOut[o + 3] = 255;
        }
    }
}
