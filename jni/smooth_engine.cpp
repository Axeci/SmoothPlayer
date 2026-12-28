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


struct CpuGenJob {
    const uint8_t* prev;
    const uint8_t* curr;
    uint8_t* out;
    int w, h, gx, gy, ys, ye;
    float alpha, scaleX, scaleY;
    bool sceneCut;
};

static bool g_cpuSceneCut = false;

static void* cpuGenWorker(void* arg) {
    CpuGenJob* j = (CpuGenJob*)arg;
    float a = j->alpha, ia = 1.0f - a;
    int w = j->w, h = j->h, gx = j->gx, gy = j->gy;
    uint8_t pA[4], cA[4], pB[4], cB[4];
    for (int y = j->ys; y < j->ye; y++) {
        int by = (int)((y / j->scaleY) * 0.125f);
        if (by >= gy) by = gy - 1;
        for (int x = 0; x < w; x++) {
            int idx = (y * w + x) * 4;
            if (j->sceneCut || a >= 0.98f) {
                j->out[idx] = j->curr[idx]; j->out[idx+1] = j->curr[idx+1];
                j->out[idx+2] = j->curr[idx+2]; j->out[idx+3] = 255;
                continue;
            }
            int bx = (int)((x / j->scaleX) * 0.125f);
            if (bx >= gx) bx = gx - 1;
            int bi = by * gx + bx;
            float cx0 = g_mvX[bi], cy0 = g_mvY[bi];
            float sx = cx0 * 4.0f, sy = cy0 * 4.0f, ws = 4.0f;
            float varSum = 0.0f;
            int validN = 0;
            for (int dy = -1; dy <= 1; dy++) {
                int ny = by + dy; if (ny < 0 || ny >= gy) continue;
                for (int dx = -1; dx <= 1; dx++) {
                    int nx = bx + dx; if (nx < 0 || nx >= gx || (dx == 0 && dy == 0)) continue;
                    int ni = ny * gx + nx;
                    if (g_conf[ni] >= 35) {
                        sx += g_mvX[ni]; sy += g_mvY[ni]; ws += 1.0f;
                        varSum += fabsf(g_mvX[ni] - cx0) + fabsf(g_mvY[ni] - cy0);
                        validN++;
                    }
                }
            }
            if (g_conf[bi] < 45 || validN < 5 || (varSum / validN) > 1.8f) {
                const uint8_t* s = (a < 0.5f) ? j->prev : j->curr;
                j->out[idx] = s[idx]; j->out[idx+1] = s[idx+1];
                j->out[idx+2] = s[idx+2]; j->out[idx+3] = 255;
                continue;
            }
            float vx = (sx / ws) * j->scaleX;
            float vy = (sy / ws) * j->scaleY;
            sampleBilinearRGBA(j->prev, w, h, (float)x + vx * a,  (float)y + vy * a,  pA);
            sampleBilinearRGBA(j->curr, w, h, (float)x - vx * ia, (float)y - vy * ia, cA);
            int errA = abs((int)pA[0]-(int)cA[0]) + abs((int)pA[1]-(int)cA[1]) + abs((int)pA[2]-(int)cA[2]);

            sampleBilinearRGBA(j->prev, w, h, (float)x - vx * a,  (float)y - vy * a,  pB);
            sampleBilinearRGBA(j->curr, w, h, (float)x + vx * ia, (float)y + vy * ia, cB);
            int errB = abs((int)pB[0]-(int)cB[0]) + abs((int)pB[1]-(int)cB[1]) + abs((int)pB[2]-(int)cB[2]);

            const uint8_t* bestP = (errA <= errB) ? pA : pB;
            const uint8_t* bestC = (errA <= errB) ? cA : cB;
            int minErr = (errA <= errB) ? errA : errB;

            if (minErr > 16) {
                const uint8_t* s = (a < 0.5f) ? bestP : bestC;
                j->out[idx] = s[0]; j->out[idx+1] = s[1];
                j->out[idx+2] = s[2]; j->out[idx+3] = 255;
            } else {
                j->out[idx]   = (uint8_t)(bestP[0] * ia + bestC[0] * a);
                j->out[idx+1] = (uint8_t)(bestP[1] * ia + bestC[1] * a);
                j->out[idx+2] = (uint8_t)(bestP[2] * ia + bestC[2] * a);
                j->out[idx+3] = 255;
            }
        }
    }
    return nullptr;
}

extern "C" JNIEXPORT void JNICALL
Java_com_axeci_smoothplayer_NativeEngine_nativeFrameGenAnalyze(
    JNIEnv* env, jclass clazz, jobject prevHiBuf, jobject currHiBuf, jint hiW, jint hiH) {
    if (g_isTv || !prevHiBuf || !currHiBuf || hiW < 64 || hiH < 64) return;
    const uint8_t* pPrevHi = (const uint8_t*)env->GetDirectBufferAddress(prevHiBuf);
    const uint8_t* pCurrHi = (const uint8_t*)env->GetDirectBufferAddress(currHiBuf);
    if (!pPrevHi || !pCurrHi) return;
    int fw = 320, fh = 180;
    ensureBuffers(fw, fh);
    int stepX = hiW / fw, stepY = hiH / fh;
    if (stepX < 1) stepX = 1; if (stepY < 1) stepY = 1;
    // Promedio de vecindad 2x2 al reducir luma (anti-aliasing SVPFlow para anime)
    for (int y = 0; y < fh; y++) {
        int sy0 = y * stepY; if (sy0 >= hiH) sy0 = hiH - 1;
        int sy1 = (sy0 + 1 < hiH) ? sy0 + 1 : sy0;
        const uint8_t* rC0 = pCurrHi + sy0 * hiW * 4;
        const uint8_t* rC1 = pCurrHi + sy1 * hiW * 4;
        const uint8_t* rP0 = pPrevHi + sy0 * hiW * 4;
        const uint8_t* rP1 = pPrevHi + sy1 * hiW * 4;
        uint8_t* dC = g_yCurr + y * fw;
        uint8_t* dP = g_yPrev + y * fw;
        for (int x = 0; x < fw; x++) {
            int sx0 = (x * stepX); if (sx0 >= hiW) sx0 = hiW - 1;
            int sx1 = (sx0 + 1 < hiW) ? sx0 + 1 : sx0;
            int i0 = sx0 * 4, i1 = sx1 * 4;
            int lC = ((rC0[i0]+rC0[i1]+rC1[i0]+rC1[i1])*77 + (rC0[i0+1]+rC0[i1+1]+rC1[i0+1]+rC1[i1+1])*150 + (rC0[i0+2]+rC0[i1+2]+rC1[i0+2]+rC1[i1+2])*29) >> 10;
            int lP = ((rP0[i0]+rP0[i1]+rP1[i0]+rP1[i1])*77 + (rP0[i0+1]+rP0[i1+1]+rP1[i0+1]+rP1[i1+1])*150 + (rP0[i0+2]+rP0[i1+2]+rP1[i0+2]+rP1[i1+2])*29) >> 10;
            dC[x] = (uint8_t)lC;
            dP[x] = (uint8_t)lP;
        }
    }
    for (int y = 0; y < fh/2; y++) {
        for (int x = 0; x < fw/2; x++) {
            int i = (y*2)*fw + (x*2);
            g_yHalfC[y*(fw/2)+x] = (uint8_t)((g_yCurr[i]+g_yCurr[i+1]+g_yCurr[i+fw]+g_yCurr[i+fw+1])>>2);
            g_yHalfP[y*(fw/2)+x] = (uint8_t)((g_yPrev[i]+g_yPrev[i+1]+g_yPrev[i+fw]+g_yPrev[i+fw+1])>>2);
        }
    }
    int gx = fw / 8, gy = fh / 8;
    const int NUM_T = 8;
    pthread_t th[8];
    FlowJob fJobs[8];
    int rpt = (gy + NUM_T - 1) / NUM_T, act = 0;
    for (int t = 0; t < NUM_T; t++) {
        int ys = t * rpt, ye = ys + rpt; if (ye > gy) ye = gy;
        if (ys >= ye) break;
        fJobs[t] = {fw, fh, gx, gy, ys, ye, false, 0};
        pthread_create(&th[t], nullptr, flowWorker, &fJobs[t]);
        act++;
    }
    long tSad = 0;
    for (int t = 0; t < act; t++) { pthread_join(th[t], nullptr); tSad += fJobs[t].sadSum; }
    g_cpuSceneCut = (gx * gy > 0) && ((tSad / (gx * gy)) > (64 * 36));
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_axeci_smoothplayer_NativeEngine_nativeFrameGenCpu(
    JNIEnv* env, jclass clazz, jobject prevHiBuf, jobject currHiBuf, jobject outHiBuf, jint hiW, jint hiH, jfloat alpha) {
    if (g_isTv || !prevHiBuf || !currHiBuf || !outHiBuf || hiW < 64 || hiH < 64) return JNI_FALSE;
    const uint8_t* pPrevHi = (const uint8_t*)env->GetDirectBufferAddress(prevHiBuf);
    const uint8_t* pCurrHi = (const uint8_t*)env->GetDirectBufferAddress(currHiBuf);
    uint8_t* pOutHi = (uint8_t*)env->GetDirectBufferAddress(outHiBuf);
    if (!pPrevHi || !pCurrHi || !pOutHi) return JNI_FALSE;
    int fw = 320, fh = 180, gx = fw / 8, gy = fh / 8;
    const int NUM_T = 8;
    pthread_t th[8];
    CpuGenJob cJobs[8];
    int ypt = (hiH + NUM_T - 1) / NUM_T, cAct = 0;
    for (int t = 0; t < NUM_T; t++) {
        int ys = t * ypt, ye = ys + ypt; if (ye > hiH) ye = hiH;
        if (ys >= ye) break;
        cJobs[t] = {pPrevHi, pCurrHi, pOutHi, hiW, hiH, gx, gy, ys, ye, alpha, (float)hiW / fw, (float)hiH / fh, g_cpuSceneCut};
        pthread_create(&th[t], nullptr, cpuGenWorker, &cJobs[t]);
        cAct++;
    }
    for (int t = 0; t < cAct; t++) pthread_join(th[t], nullptr);
    return JNI_TRUE;
}
