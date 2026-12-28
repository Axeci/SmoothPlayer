#include <algorithm>
#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <math.h>
#include <pthread.h>
#if defined(__ARM_NEON) || defined(__ARM_NEON__)
#include <arm_neon.h>
#define HAS_NEON 1
#else
#define HAS_NEON 0
#endif

static bool g_isTv = false;
static uint8_t* g_yPrev = nullptr;
static uint8_t* g_yCurr = nullptr;
static uint8_t* g_yHalfP = nullptr;
static uint8_t* g_yHalfC = nullptr;
static float* g_mvX = nullptr;
static float* g_mvY = nullptr;
static uint8_t* g_conf = nullptr;
static int g_allocW = 0, g_allocH = 0;

static void ensureBuffers(int w, int h) {
    if (w == g_allocW && h == g_allocH && g_yPrev) return;
    free(g_yPrev); free(g_yCurr); free(g_yHalfP); free(g_yHalfC);
    free(g_mvX); free(g_mvY); free(g_conf);
    int n = w * h, hn = (w / 2 + 2) * (h / 2 + 2), bn = (w / 8 + 4) * (h / 8 + 4);
    g_yPrev = (uint8_t*)malloc(n); g_yCurr = (uint8_t*)malloc(n);
    g_yHalfP = (uint8_t*)malloc(hn); g_yHalfC = (uint8_t*)malloc(hn);
    g_mvX = (float*)calloc(bn, sizeof(float)); g_mvY = (float*)calloc(bn, sizeof(float));
    g_conf = (uint8_t*)malloc(bn);
    g_allocW = w; g_allocH = h;
}

static void extractLumaAndPyr(const uint8_t* rgba, uint8_t* yOut, uint8_t* halfOut, int w, int h) {
    for (int i = 0; i < w * h; i++) {
        int idx = i * 4;
        yOut[i] = (uint8_t)((rgba[idx] * 77 + rgba[idx + 1] * 150 + rgba[idx + 2] * 29) >> 8);
    }
    int hw = w / 2, hh = h / 2;
    for (int y = 0; y < hh; y++) {
        const uint8_t* r0 = yOut + (y * 2) * w;
        const uint8_t* r1 = r0 + w;
        uint8_t* dst = halfOut + y * hw;
        for (int x = 0; x < hw; x++) {
            int x2 = x * 2;
            dst[x] = (uint8_t)((r0[x2] + r0[x2 + 1] + r1[x2] + r1[x2 + 1] + 2) >> 2);
        }
    }
}

static inline int blockSad8x8(const uint8_t* a, int strideA, const uint8_t* b, int strideB) {
#if HAS_NEON
    uint16x8_t acc = vdupq_n_u16(0);
    for (int y = 0; y < 8; y++) {
        uint8x8_t va = vld1_u8(a + y * strideA);
        uint8x8_t vb = vld1_u8(b + y * strideB);
        acc = vaddw_u8(acc, vabd_u8(va, vb));
    }
    uint32x4_t s4 = vpaddlq_u16(acc);
    uint64x2_t s2 = vpaddlq_u32(s4);
    return (int)(vgetq_lane_u64(s2, 0) + vgetq_lane_u64(s2, 1));
#else
    int sad = 0;
    for (int y = 0; y < 8; y++) {
        const uint8_t* pa = a + y * strideA, *pb = b + y * strideB;
        for (int x = 0; x < 8; x++) { int d = (int)pa[x] - (int)pb[x]; sad += (d < 0 ? -d : d); }
    }
    return sad;
#endif
}

struct FlowJob { int w, h, gx, gy, yStart, yEnd; bool tvProfile; long sadSum; };

static void* flowWorker(void* arg) {
    FlowJob* job = (FlowJob*)arg;
    int w = job->w, h = job->h, gx = job->gx, hw = w / 2, hh = h / 2;
    int maxR = job->tvProfile ? 16 : 32, step = job->tvProfile ? 2 : 1;
    long localSad = 0;
    for (int by = job->yStart; by < job->yEnd; by++) {
        for (int bx = 0; bx < gx; bx++) {
            int bi = by * gx + bx, x0 = bx * 8, y0 = by * 8, hx0 = bx * 4, hy0 = by * 4;
            int bestHalfSad = 1 << 30, hdx = 0, hdy = 0, hRange = maxR / 2;
            for (int dy = -hRange; dy <= hRange; dy += step) {
                int sy = hy0 + dy; if (sy < 0 || sy + 4 > hh) continue;
                for (int dx = -hRange; dx <= hRange; dx += step) {
                    int sx = hx0 + dx; if (sx < 0 || sx + 4 > hw) continue;
                    int sad = (abs(dx) + abs(dy)) * 3;
                    for (int y = 0; y < 4; y++) {
                        const uint8_t* pc = g_yHalfC + (hy0 + y) * hw + hx0, *pp = g_yHalfP + (sy + y) * hw + sx;
                        sad += abs((int)pc[0] - (int)pp[0]) + abs((int)pc[1] - (int)pp[1]) + abs((int)pc[2] - (int)pp[2]) + abs((int)pc[3] - (int)pp[3]);
                    }
                    if (sad < bestHalfSad) { bestHalfSad = sad; hdx = dx; hdy = dy; }
                }
            }
            int cx = hdx * 2, cy = hdy * 2, bestSad = 1 << 30, bdx = cx, bdy = cy, fineR = job->tvProfile ? 2 : 3;
            for (int dy = cy - fineR; dy <= cy + fineR; dy++) {
                if (dy < -maxR || dy > maxR) continue;
                int sy0 = y0 + dy; if (sy0 < 0 || sy0 + 8 > h) continue;
                for (int dx = cx - fineR; dx <= cx + fineR; dx++) {
                    if (dx < -maxR || dx > maxR) continue;
                    int sx0 = x0 + dx; if (sx0 < 0 || sx0 + 8 > w) continue;
                    int sad = blockSad8x8(g_yCurr + y0 * w + x0, w, g_yPrev + sy0 * w + sx0, w) + (abs(dx) + abs(dy)) * 2;
                    if (sad < bestSad) { bestSad = sad; bdx = dx; bdy = dy; }
                }
            }
            float fvx = (float)bdx, fvy = (float)bdy;
            if (!job->tvProfile && x0 + bdx > 1 && x0 + bdx + 9 < w && y0 + bdy > 1 && y0 + bdy + 9 < h) {
                int sL = blockSad8x8(g_yCurr + y0 * w + x0, w, g_yPrev + (y0 + bdy) * w + (x0 + bdx - 1), w);
                int sR = blockSad8x8(g_yCurr + y0 * w + x0, w, g_yPrev + (y0 + bdy) * w + (x0 + bdx + 1), w);
                int sU = blockSad8x8(g_yCurr + y0 * w + x0, w, g_yPrev + (y0 + bdy - 1) * w + (x0 + bdx), w);
                int sD = blockSad8x8(g_yCurr + y0 * w + x0, w, g_yPrev + (y0 + bdy + 1) * w + (x0 + bdx), w);
                float dX = (float)(sL + sR - 2 * bestSad), dY = (float)(sU + sD - 2 * bestSad);
                if (dX > 8.0f) fvx += 0.5f * (float)(sL - sR) / dX;
                if (dY > 8.0f) fvy += 0.5f * (float)(sU - sD) / dY;
            }
            g_mvX[bi] = fvx; g_mvY[bi] = fvy; localSad += bestSad;
            int c = 255 - (bestSad / 14); g_conf[bi] = (uint8_t)(c < 0 ? 0 : (c > 255 ? 255 : c));
        }
    }
    job->sadSum = localSad;
    return nullptr;
}
static inline void sampleBilinearRGBA(const uint8_t* img, int w, int h, float fx, float fy, uint8_t out[4]) {
    if (fx < 0.0f) fx = 0.0f; else if (fx > (float)(w - 1)) fx = (float)(w - 1);
    if (fy < 0.0f) fy = 0.0f; else if (fy > (float)(h - 1)) fy = (float)(h - 1);
    int x0 = (int)fx, y0 = (int)fy, x1 = (x0 + 1 < w) ? x0 + 1 : x0, y1 = (y0 + 1 < h) ? y0 + 1 : y0;
    int wx = (int)((fx - x0) * 256.0f), wy = (int)((fy - y0) * 256.0f), iwx = 256 - wx, iwy = 256 - wy;
    int w00 = (iwx * iwy) >> 8, w10 = (wx * iwy) >> 8, w01 = (iwx * wy) >> 8, w11 = (wx * wy) >> 8;
    const uint8_t* p00 = img + (y0 * w + x0) * 4, *p10 = img + (y0 * w + x1) * 4;
    const uint8_t* p01 = img + (y1 * w + x0) * 4, *p11 = img + (y1 * w + x1) * 4;
    for (int c = 0; c < 3; c++) out[c] = (uint8_t)((p00[c] * w00 + p10[c] * w10 + p01[c] * w01 + p11[c] * w11) >> 8);
    out[3] = 255;
}

struct SynthNediJob { const uint8_t* prev; const uint8_t* curr; uint8_t* out; int w, h, gx, gy, yStart, yEnd; float alpha; bool doFg, sceneCut, tvProfile; int nediMode; };

static void* synthAndNediWorker(void* arg) {
    SynthNediJob* j = (SynthNediJob*)arg;
    int w = j->w, h = j->h, gx = j->gx, gy = j->gy, it = (int)(j->alpha * 256.0f), iit = 256 - it;
    for (int y = j->yStart; y < j->yEnd; y++) {
        int by = y / 8; if (by >= gy) by = gy - 1;
        for (int x = 0; x < w; x++) {
            int idx = (y * w + x) * 4; uint8_t pix[4];
            if (j->doFg && !j->sceneCut) {
                int bx = x / 8; if (bx >= gx) bx = gx - 1; int bi = by * gx + bx;
                float vx = g_mvX[bi], vy = g_mvY[bi]; int conf = g_conf[bi];
                if (conf > 65) {
                    uint8_t pW[4], cW[4];
                    sampleBilinearRGBA(j->prev, w, h, (float)x + vx * j->alpha, (float)y + vy * j->alpha, pW);
                    sampleBilinearRGBA(j->curr, w, h, (float)x - vx * (1.0f - j->alpha), (float)y - vy * (1.0f - j->alpha), cW);
                    int diff = abs((int)pW[0] - (int)cW[0]) + abs((int)pW[1] - (int)cW[1]) + abs((int)pW[2] - (int)cW[2]);
                    if (diff < 95) for (int c = 0; c < 3; c++) pix[c] = (uint8_t)((pW[c] * iit + cW[c] * it) >> 8);
                    else { const uint8_t* s = (j->alpha < 0.5f) ? (j->prev + idx) : (j->curr + idx); pix[0] = s[0]; pix[1] = s[1]; pix[2] = s[2]; }
                } else for (int c = 0; c < 3; c++) pix[c] = (uint8_t)((j->prev[idx + c] * iit + j->curr[idx + c] * it) >> 8);
                pix[3] = 255;
            } else { const uint8_t* s = j->curr + idx; pix[0] = s[0]; pix[1] = s[1]; pix[2] = s[2]; pix[3] = 255; }

            if (j->nediMode > 0 && x > 0 && x < w - 1 && y > 0 && y < h - 1) {
                int ym = (y - 1) * w, y0 = y * w, yp = (y + 1) * w;
                int lTL = g_yCurr[ym + x - 1], lTC = g_yCurr[ym + x], lTR = g_yCurr[ym + x + 1];
                int lML = g_yCurr[y0 + x - 1], lMR = g_yCurr[y0 + x + 1];
                int lBL = g_yCurr[yp + x - 1], lBC = g_yCurr[yp + x], lBR = g_yCurr[yp + x + 1];
                int edgeMag = abs((lTR + 2 * lMR + lBR) - (lTL + 2 * lML + lBL)) + abs((lBL + 2 * lBC + lBR) - (lTL + 2 * lTC + lTR));
                if (edgeMag > (j->tvProfile ? 42 : 22)) {
                    int dMain = abs(lTL - lBR), dAnti = abs(lTR - lBL), dHorz = abs(lML - lMR), dVert = abs(lTC - lBC);
                    int oA, oB;
                    if (dMain <= dAnti && dMain <= dHorz && dMain <= dVert) { oA = (ym + x - 1) * 4; oB = (yp + x + 1) * 4; }
                    else if (dAnti <= dHorz && dAnti <= dVert) { oA = (ym + x + 1) * 4; oB = (yp + x - 1) * 4; }
                    else if (dHorz <= dVert) { oA = (y0 + x - 1) * 4; oB = (y0 + x + 1) * 4; }
                    else { oA = (ym + x) * 4; oB = (yp + x) * 4; }
                    const uint8_t* pA = j->curr + oA, *pB = j->curr + oB;
                    // Puntos perpendiculares al borde para reconstruccion direccional real (sin halos)
                    int oP1 = (y0 + x - 1) * 4, oP2 = (y0 + x + 1) * 4;
                    if (oA == oP1) { oP1 = (ym + x) * 4; oP2 = (yp + x) * 4; }
                    const uint8_t* q1 = j->curr + oP1, *q2 = j->curr + oP2;
                    int gain = (j->nediMode == 2) ? 235 : 155;
                    for (int c = 0; c < 3; c++) {
                        int along = ((int)pA[c] + (int)pB[c] + 1) >> 1;
                        int cross = ((int)q1[c] + (int)q2[c] + 1) >> 1;
                        int base = (pix[c] + along + 1) >> 1;
                        int edgeDetail = base - cross;
                        int val = base + ((edgeDetail * gain) >> 8);
                        int mn = pA[c] < pB[c] ? pA[c] : pB[c], mx = pA[c] > pB[c] ? pA[c] : pB[c];
                        if (pix[c] < mn) mn = pix[c]; if (pix[c] > mx) mx = pix[c];
                        int pad = (j->nediMode == 2) ? 34 : 20;
                        mn -= pad; mx += pad;
                        if (mn < 0) mn = 0; if (mx > 255) mx = 255;
                        pix[c] = (uint8_t)(val < mn ? mn : (val > mx ? mx : val));
                    }
                }
            }
            j->out[idx] = pix[0]; j->out[idx + 1] = pix[1]; j->out[idx + 2] = pix[2]; j->out[idx + 3] = 255;
        }
    }
    return nullptr;
}

extern "C" JNIEXPORT void JNICALL Java_com_axeci_smoothplayer_NativeEngine_nativeSetProfile(JNIEnv* env, jclass clazz, jboolean isTv) { g_isTv = (isTv == JNI_TRUE); }

extern "C" JNIEXPORT void JNICALL Java_com_axeci_smoothplayer_NativeEngine_nativeProcessFrame(
    JNIEnv* env, jclass clazz, jobject prevBuf, jobject currBuf, jobject outBuf, jint w, jint h, jfloat alpha, jint fgMode, jint nediMode) {
    if (!currBuf || !outBuf || w <= 16 || h <= 16) return;
    const uint8_t* pPrev = prevBuf ? (const uint8_t*)env->GetDirectBufferAddress(prevBuf) : nullptr;
    const uint8_t* pCurr = (const uint8_t*)env->GetDirectBufferAddress(currBuf);
    uint8_t* pOut = (uint8_t*)env->GetDirectBufferAddress(outBuf);
    if (!pCurr || !pOut) return;
    ensureBuffers(w, h); extractLumaAndPyr(pCurr, g_yCurr, g_yHalfC, w, h);
    if (pPrev) extractLumaAndPyr(pPrev, g_yPrev, g_yHalfP, w, h);
    bool doFg = (fgMode > 0 && pPrev != nullptr && alpha > 0.02f && alpha < 0.98f);
    int gx = w / 8, gy = h / 8; bool sceneCut = false;
    const int NUM_T = g_isTv ? 4 : 8; pthread_t threads[8];
    if (doFg) {
        FlowJob fJobs[NUM_T]; int rpt = (gy + NUM_T - 1) / NUM_T, act = 0;
        for (int t = 0; t < NUM_T; t++) { int ys = t * rpt, ye = ys + rpt; if (ye > gy) ye = gy; if (ys >= ye) break; fJobs[t] = {w, h, gx, gy, ys, ye, g_isTv, 0}; pthread_create(&threads[t], nullptr, flowWorker, &fJobs[t]); act++; }
        long tSad = 0; for (int t = 0; t < act; t++) { pthread_join(threads[t], nullptr); tSad += fJobs[t].sadSum; }
        sceneCut = (gx * gy > 0) && ((tSad / (gx * gy)) > (64 * 34));
    }
    SynthNediJob sJobs[NUM_T]; int pr = (h + NUM_T - 1) / NUM_T, actS = 0;
    for (int t = 0; t < NUM_T; t++) { int ys = t * pr, ye = ys + pr; if (ye > h) ye = h; if (ys >= ye) break; sJobs[t] = {pPrev ? pPrev : pCurr, pCurr, pOut, w, h, gx, gy, ys, ye, alpha, doFg, sceneCut, g_isTv, nediMode}; pthread_create(&threads[t], nullptr, synthAndNediWorker, &sJobs[t]); actS++; }
    for (int t = 0; t < actS; t++) pthread_join(threads[t], nullptr);
}


extern "C" JNIEXPORT jboolean JNICALL Java_com_axeci_smoothplayer_NativeEngine_nativeComputeMotionField(
    JNIEnv* env, jclass clazz, jobject prevBuf, jobject currBuf, jobject vecOutBuf, jint w, jint h) {
    if (!prevBuf || !currBuf || !vecOutBuf || w < 32 || h < 32) return JNI_FALSE;
    const uint8_t* pPrev = (const uint8_t*)env->GetDirectBufferAddress(prevBuf);
    const uint8_t* pCurr = (const uint8_t*)env->GetDirectBufferAddress(currBuf);
    uint8_t* pVec = (uint8_t*)env->GetDirectBufferAddress(vecOutBuf);
    if (!pPrev || !pCurr || !pVec) return JNI_FALSE;

    ensureBuffers(w, h);
    extractLumaAndPyr(pCurr, g_yCurr, g_yHalfC, w, h);
    extractLumaAndPyr(pPrev, g_yPrev, g_yHalfP, w, h);

    int gx = w / 8, gy = h / 8;
    const int NUM_T = g_isTv ? 4 : 8;
    pthread_t threads[8];
    FlowJob fJobs[8];
    int rpt = (gy + NUM_T - 1) / NUM_T, act = 0;
    for (int t = 0; t < NUM_T; t++) {
        int ys = t * rpt, ye = ys + rpt; if (ye > gy) ye = gy;
        if (ys >= ye) break;
        fJobs[t] = {w, h, gx, gy, ys, ye, g_isTv, 0};
        pthread_create(&threads[t], nullptr, flowWorker, &fJobs[t]);
        act++;
    }
    long tSad = 0;
    for (int t = 0; t < act; t++) { pthread_join(threads[t], nullptr); tSad += fJobs[t].sadSum; }
    bool sceneCut = (gx * gy > 0) && ((tSad / (gx * gy)) > (64 * 34));

    int maxR = g_isTv ? 16 : 32;
    for (int by = 0; by < gy; by++) {
        for (int bx = 0; bx < gx; bx++) {
            int i = by * gx + bx, o = i * 4;
            if (sceneCut || g_conf[i] < 28) {
                pVec[o] = 128; pVec[o + 1] = 128; pVec[o + 2] = 0; pVec[o + 3] = 255;
            } else {
                // Suavizado espacial 3x3 ponderado para movimiento sedoso continuo tipo SVP
                float sx = g_mvX[i] * 4.0f, sy = g_mvY[i] * 4.0f, wSum = 4.0f;
                for (int dy = -1; dy <= 1; dy++) {
                    int ny = by + dy; if (ny < 0 || ny >= gy) continue;
                    for (int dx = -1; dx <= 1; dx++) {
                        int nx = bx + dx; if (nx < 0 || nx >= gx || (dx == 0 && dy == 0)) continue;
                        int ni = ny * gx + nx;
                        if (g_conf[ni] >= 28) { sx += g_mvX[ni]; sy += g_mvY[ni]; wSum += 1.0f; }
                    }
                }
                int vx = (int)roundf(((sx / wSum) / (float)maxR) * 127.0f) + 128;
                int vy = (int)roundf(((sy / wSum) / (float)maxR) * 127.0f) + 128;
                pVec[o] = (uint8_t)(vx < 0 ? 0 : (vx > 255 ? 255 : vx));
                pVec[o + 1] = (uint8_t)(vy < 0 ? 0 : (vy > 255 ? 255 : vy));
                pVec[o + 2] = (uint8_t)std::min(255, (int)g_conf[i] + 45);
                pVec[o + 3] = 255;
            }
        }
    }
    return sceneCut ? JNI_FALSE : JNI_TRUE;
}


static inline int sad4x4Fast(const uint8_t* a, int sa, const uint8_t* b, int sb) {
    int sum = 0;
    for (int y = 0; y < 4; y++) {
        const uint8_t* ra = a + y * sa;
        const uint8_t* rb = b + y * sb;
        for (int x = 0; x < 4; x++) {
            int d = (int)ra[x] - (int)rb[x];
            sum += (d < 0) ? -d : d;
        }
    }
    return sum;
}

static float g_svpX[8192], g_svpY[8192];
static uint8_t g_svpConf[8192];

struct SvpJob4 {
    int w, h, gx, gy, ys, ye;
    long sadSum;
};

static void* svpMotionWorker4(void* arg) {
    SvpJob4* j = (SvpJob4*)arg;
    int w = j->w, h = j->h, gx = j->gx, gy = j->gy;
    int hw = w >> 1, hh = h >> 1;
    long localSad = 0;

    for (int by = j->ys; by < j->ye; by++) {
        int y0 = by * 4;
        for (int bx = 0; bx < gx; bx++) {
            int x0 = bx * 4;
            int bi = by * gx + bx;

            // Nivel 1: Piramide 1/2 con radio ultra amplio (+-26 px = +-52 px reales)
            int hx0 = x0 >> 1, hy0 = y0 >> 1;
            int bestHx = 0, bestHy = 0, bestHSad = 1 << 28;
            for (int dy = -26; dy <= 26; dy += 2) {
                int sy = hy0 + dy;
                if (sy < 0 || sy + 2 > hh) continue;
                for (int dx = -26; dx <= 26; dx += 2) {
                    int sx = hx0 + dx;
                    if (sx < 0 || sx + 2 > hw) continue;
                    const uint8_t* p1a = g_yHalfC + hy0 * hw + hx0;
                    const uint8_t* p1b = p1a + hw;
                    const uint8_t* p2a = g_yHalfP + sy * hw + sx;
                    const uint8_t* p2b = p2a + hw;
                    int s = abs((int)p1a[0]-(int)p2a[0]) + abs((int)p1a[1]-(int)p2a[1]) +
                            abs((int)p1b[0]-(int)p2b[0]) + abs((int)p1b[1]-(int)p2b[1]);
                    int pen = (abs(dx) + abs(dy));
                    if (s + pen < bestHSad) { bestHSad = s + pen; bestHx = dx; bestHy = dy; }
                }
            }

            // Nivel 2: Refinamiento fino 4x4 en resolucion completa (+-4 px)
            int cx = bestHx * 2, cy = bestHy * 2;
            int bestSad = sad4x4Fast(g_yCurr + y0 * w + x0, w, g_yPrev + y0 * w + x0, w);
            int bestDx = 0, bestDy = 0;

            for (int dy = cy - 4; dy <= cy + 4; dy++) {
                int sy = y0 + dy;
                if (sy < 0 || sy + 4 > h) continue;
                for (int dx = cx - 4; dx <= cx + 4; dx++) {
                    int sx = x0 + dx;
                    if (sx < 0 || sx + 4 > w) continue;
                    int s = sad4x4Fast(g_yCurr + y0 * w + x0, w, g_yPrev + sy * w + sx, w);
                    int pen = (abs(dx) + abs(dy));
                    if (s + pen < bestSad) { bestSad = s + pen; bestDx = dx; bestDy = dy; }
                }
            }

            // Nivel 3: Refinamiento subpixel parabolico SVPFlow
            float subX = (float)bestDx, subY = (float)bestDy;
            if (x0 + bestDx - 1 >= 0 && x0 + bestDx + 5 <= w && y0 + bestDy - 1 >= 0 && y0 + bestDy + 5 <= h) {
                int sL = sad4x4Fast(g_yCurr + y0 * w + x0, w, g_yPrev + (y0 + bestDy) * w + (x0 + bestDx - 1), w);
                int sR = sad4x4Fast(g_yCurr + y0 * w + x0, w, g_yPrev + (y0 + bestDy) * w + (x0 + bestDx + 1), w);
                int denomX = (sL + sR - 2 * bestSad);
                if (denomX > 1) {
                    float offX = 0.5f * (float)(sL - sR) / (float)denomX;
                    if (offX > -0.5f && offX < 0.5f) subX += offX;
                }
                int sU = sad4x4Fast(g_yCurr + y0 * w + x0, w, g_yPrev + (y0 + bestDy - 1) * w + (x0 + bestDx), w);
                int sD = sad4x4Fast(g_yCurr + y0 * w + x0, w, g_yPrev + (y0 + bestDy + 1) * w + (x0 + bestDx), w);
                int denomY = (sU + sD - 2 * bestSad);
                if (denomY > 1) {
                    float offY = 0.5f * (float)(sU - sD) / (float)denomY;
                    if (offY > -0.5f && offY < 0.5f) subY += offY;
                }
            }

            localSad += bestSad;
            g_svpX[bi] = subX;
            g_svpY[bi] = subY;
            int conf = 255 - (bestSad >> 2);
            g_svpConf[bi] = (uint8_t)(conf < 20 ? 20 : (conf > 255 ? 255 : conf));
        }
    }
    j->sadSum = localSad;
    return nullptr;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_axeci_smoothplayer_NativeEngine_nativeFrameGenSvp(
    JNIEnv* env, jclass clazz, jobject prevBuf, jobject currBuf, jobject vecOutBuf, jint w, jint h) {
    if (g_isTv || !prevBuf || !currBuf || !vecOutBuf || w < 32 || h < 32) return JNI_FALSE;
    const uint8_t* pPrev = (const uint8_t*)env->GetDirectBufferAddress(prevBuf);
    const uint8_t* pCurr = (const uint8_t*)env->GetDirectBufferAddress(currBuf);
    uint8_t* pOut = (uint8_t*)env->GetDirectBufferAddress(vecOutBuf);
    if (!pPrev || !pCurr || !pOut) return JNI_FALSE;

    ensureBuffers(w, h);
    extractLumaAndPyr(pCurr, g_yCurr, g_yHalfC, w, h);
    extractLumaAndPyr(pPrev, g_yPrev, g_yHalfP, w, h);

    int gx = w / 4, gy = h / 4;
    const int NUM_T = 8;
    pthread_t th[8];
    SvpJob4 jobs[8];
    int rpt = (gy + NUM_T - 1) / NUM_T, act = 0;
    for (int t = 0; t < NUM_T; t++) {
        int ys = t * rpt, ye = ys + rpt; if (ye > gy) ye = gy;
        if (ys >= ye) break;
        jobs[t] = {w, h, gx, gy, ys, ye, 0};
        pthread_create(&th[t], nullptr, svpMotionWorker4, &jobs[t]);
        act++;
    }
    long totalSad = 0;
    for (int t = 0; t < act; t++) { pthread_join(th[t], nullptr); totalSad += jobs[t].sadSum; }

    int outW = w / 8, outH = h / 8;
    bool sceneCut = (gx * gy > 0) && ((totalSad / (gx * gy)) > (16 * 42));
    const float maxRange = 54.0f;

    float globSumX = 0.0f, globSumY = 0.0f, globW = 0.0f;
    for (int i = 0; i < gx * gy; i++) {
        if (g_svpConf[i] > 110 && (fabsf(g_svpX[i]) > 0.25f || fabsf(g_svpY[i]) > 0.25f)) {
            float wg = (float)g_svpConf[i];
            globSumX += g_svpX[i] * wg;
            globSumY += g_svpY[i] * wg;
            globW += wg;
        }
    }
    float globVx = (globW > 1500.0f) ? (globSumX / globW) : 0.0f;
    float globVy = (globW > 1500.0f) ? (globSumY / globW) : 0.0f;

    // Reduccion inteligente 2x2 desde malla 4x4 (3,600 bloques) hacia 40x22 sin fantasmas
    for (int oy = 0; oy < outH; oy++) {
        for (int ox = 0; ox < outW; ox++) {
            int oi = (oy * outW + ox) * 4;
            if (sceneCut) {
                pOut[oi] = 128; pOut[oi+1] = 128; pOut[oi+2] = 0; pOut[oi+3] = 255;
                continue;
            }
            int bx0 = ox * 2, by0 = oy * 2;
            float sumX = globVx * 25.0f, sumY = globVy * 25.0f, wSum = 25.0f;
            int maxConf = 0;
            for (int dy = -1; dy <= 2; dy++) {
                int ny = by0 + dy; if (ny < 0 || ny >= gy) continue;
                for (int dx = -1; dx <= 2; dx++) {
                    int nx = bx0 + dx; if (nx < 0 || nx >= gx) continue;
                    int ni = ny * gx + nx;
                    int c = g_svpConf[ni];
                    if (c > maxConf) maxConf = c;
                    float distW = (dx >= 0 && dx <= 1 && dy >= 0 && dy <= 1) ? 3.0f : 1.0f;
                    float wgt = distW * (float)c;
                    sumX += g_svpX[ni] * wgt;
                    sumY += g_svpY[ni] * wgt;
                    wSum += wgt;
                }
            }
            float fx = (wSum > 0.0f) ? (sumX / wSum) : globVx;
            float fy = (wSum > 0.0f) ? (sumY / wSum) : globVy;
            float nx = (fx / maxRange) * 0.5f + 0.5f;
            float ny = (fy / maxRange) * 0.5f + 0.5f;
            nx = nx < 0.0f ? 0.0f : (nx > 1.0f ? 1.0f : nx);
            ny = ny < 0.0f ? 0.0f : (ny > 1.0f ? 1.0f : ny);
            pOut[oi]   = (uint8_t)(nx * 255.0f);
            pOut[oi+1] = (uint8_t)(ny * 255.0f);
            pOut[oi+2] = (uint8_t)(maxConf > 255 ? 255 : maxConf);
            pOut[oi+3] = 255;
        }
    }
    return JNI_TRUE;
}
