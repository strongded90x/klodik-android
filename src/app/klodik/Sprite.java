package app.klodik;

import android.graphics.Canvas;
import android.graphics.Paint;

/** Поза в «мелких» пикселях сетки 28×16 (каждый — P экранных пикселей). */
final class Pose {
    int eyeX, eyeY, eyeOpen = 4;
    boolean happy, blush, glint, lying;
    /** угол ручки в «своей» системе: 180 — наружу, 270 — вверх, 0 — внутрь */
    float armAngL = 165, armAngR = 165, armLenL = 4.2f, armLenR = 4.2f;
    int squash, bob, breath, prop;
    final float[] footX = new float[4], footY = new float[4];
}

/** Пиксельный Клодик и его вещи: ноутбук, кружка, домик. Тот же рисунок, что в версии для Windows. */
final class Sprite {
    static final int BODY = 0xFFD97757, EYE = 0xFF1E1916;

    static Paint paint(int c) {
        Paint p = new Paint();
        p.setColor(c);
        p.setAntiAlias(false);
        p.setStyle(Paint.Style.FILL);
        return p;
    }

    static final Paint pBody = paint(BODY), pLight = paint(0xFFEA9A7D), pShade = paint(0xFFB85C3F),
            pEye = paint(EYE), pGlint = paint(0xFFFFF4E8), pBlush = paint(0xFFF09A9A),
            pLapLid = paint(0xFF9A938B), pLapEdge = paint(0xFFCCC5BD), pLapSide = paint(0xFF7E7770),
            pLapBase = paint(0xFF77706A), pLapBase2 = paint(0xFF554F4A), pLogoHi = paint(0xFFF6B092),
            pMug = paint(0xFFF4EEE4), pMugSh = paint(0xFFC9BFB2), pCoffee = paint(0xFF6B412C),
            hRoof = paint(0xFFA84E3A), hRoofHi = paint(0xFFC86A50), hWall = paint(0xFFF1E4CF),
            hWallSh = paint(0xFFD8C7AD), hDoor = paint(0xFF6E4230), hDark = paint(0xFF241814),
            hGlass = paint(0xFF9CC7E0), hLit = paint(0xFFFFD27A), hBrick = paint(0xFF7A5A50),
            hGrass = paint(0xFF6CB05A);

    static void px(Canvas c, Paint p, int ox, int oy, int P, int x, int y, int w, int h) {
        if (w <= 0 || h <= 0) return;
        c.drawRect(ox + x * P, oy + y * P, ox + (x + w) * P, oy + (y + h) * P, p);
    }

    /** «Толстая» пиксельная линия: вдоль отрезка ставим блоки 2×2. */
    static void thick(Canvas c, Paint p, int ox, int oy, int P, float x0, float y0, float x1, float y1) {
        float dx = x1 - x0, dy = y1 - y0;
        int n = Math.max(1, (int) Math.ceil(Math.max(Math.abs(dx), Math.abs(dy)) * 2));
        int lx = Integer.MIN_VALUE, ly = Integer.MIN_VALUE;
        for (int i = 0; i <= n; i++) {
            float t = (float) i / n;
            int ix = Math.round(x0 + dx * t - 1), iy = Math.round(y0 + dy * t - 1);
            if (ix == lx && iy == ly) continue;
            lx = ix; ly = iy;
            px(c, p, ox, oy, P, ix, iy, 2, 2);
        }
    }

    static final float[] HIP_X = {6.5f, 10.5f, 17.5f, 21.5f};
    static final float[] SPLAY = {-1.5f, -0.5f, 0.5f, 1.5f};
    static final float[] BEND_K = {1f, 0.55f, 0.55f, 1f};
    static final float LEG_LEN = 5.8f;

    /** Ножка: бедро → колено → стопа. Колено находится само (двухзвенная IK) и сгибается наружу. */
    static void leg(Canvas c, int ox, int oy, int P, int i, float hipY, float fdx, float fdy) {
        boolean left = i < 2;
        float hx = HIP_X[i], hy = hipY;
        float fx = HIP_X[i] + SPLAY[i] + fdx, fy = 15f + fdy;
        float vx = fx - hx, vy = fy - hy;
        float d = (float) Math.sqrt(vx * vx + vy * vy);
        if (d < 0.01f) { vy = 1; d = 1; }
        if (d > LEG_LEN) { fx = hx + vx / d * LEG_LEN; fy = hy + vy / d * LEG_LEN; vx = fx - hx; vy = fy - hy; d = LEG_LEN; }
        float bend = (float) Math.sqrt(Math.max(0, LEG_LEN * LEG_LEN / 4 - d * d / 4)) * BEND_K[i];
        float nx = -vy / d, ny = vx / d, sgn = left ? 1 : -1;
        float kx = (hx + fx) / 2 + nx * bend * sgn, ky = (hy + fy) / 2 + ny * bend * sgn;
        thick(c, pBody, ox, oy, P, hx, hy, kx, ky);
        thick(c, pBody, ox, oy, P, kx, ky, fx, fy);
        int rfx = Math.round(fx - 1), rfy = Math.round(fy - 1) + 1;
        px(c, pShade, ox, oy, P, left ? rfx - 1 : rfx, rfy, 3, 1);
        px(c, pLight, ox, oy, P, Math.round(kx - 1) + (left ? 0 : 1), Math.round(ky - 1), 1, 1);
    }

    /** Центр клешни в мелких пикселях спрайта. */
    static float[] hand(Pose p, boolean right) {
        float top = p.bob + p.squash;
        double a = Math.toRadians(right ? p.armAngR : p.armAngL);
        float len = right ? p.armLenR : p.armLenL;
        float hx = 4.5f + (float) Math.cos(a) * len, hy = top + 5.5f + (float) Math.sin(a) * len;
        if (right) hx = 28 - hx;
        return new float[]{hx, hy};
    }

    /** Ручка: плечо → клешня 3×3 с «прорезью» по направлению руки. */
    static void arm(Canvas c, int ox, int oy, int P, Pose p, boolean right) {
        float top = p.bob + p.squash;
        double a = Math.toRadians(right ? p.armAngR : p.armAngL);
        float sx = right ? 28 - 4.5f : 4.5f, sy = top + 5.5f;
        float[] h = hand(p, right);
        thick(c, pBody, ox, oy, P, sx, sy, h[0], h[1]);
        float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
        if (right) dx = -dx;
        int cx = (int) Math.floor(h[0]), cy = (int) Math.floor(h[1]);
        int nx = Math.abs(dx) > 0.38f ? (int) Math.signum(dx) : 0, ny = Math.abs(dy) > 0.38f ? (int) Math.signum(dy) : 0;
        for (int y = -1; y <= 1; y++)
            for (int x = -1; x <= 1; x++) {
                if (x == nx && y == ny && (nx != 0 || ny != 0)) continue;
                px(c, (y == 1 && ny != 1) ? pShade : pBody, ox, oy, P, cx + x, cy + y, 1, 1);
            }
        if (!(nx == -1 && ny == -1)) px(c, pLight, ox, oy, P, cx - 1, cy - 1, 1, 1);
    }

    static void mug(Canvas c, int ox, int oy, int P, float[] h) {
        int x = (int) Math.floor(h[0]) - 2, y = (int) Math.floor(h[1]) - 4;
        px(c, pMug, ox, oy, P, x, y, 4, 5);
        px(c, pCoffee, ox, oy, P, x, y, 4, 1);
        px(c, pMugSh, ox, oy, P, x + 3, y + 1, 1, 4);
        px(c, pMug, ox, oy, P, x + 4, y + 1, 1, 1);
        px(c, pMug, ox, oy, P, x + 5, y + 2, 1, 1);
        px(c, pMug, ox, oy, P, x + 4, y + 3, 1, 1);
    }

    /** Клодик целиком: сетка 28×16, (ox, oy) — левый верхний угол. */
    static void draw(Canvas c, int ox, int oy, int P, Pose p) {
        if (p.lying) {
            int lt = 5 - p.breath;
            px(c, pBody, ox, oy, P, 5, lt, 18, 16 - lt);
            px(c, pBody, ox, oy, P, 4, lt + 1, 20, 14 - lt);
            px(c, pLight, ox, oy, P, 6, lt, 16, 1);
            px(c, pShade, ox, oy, P, 5, 15, 18, 1);
            px(c, pBody, ox, oy, P, 1, 13, 3, 2); px(c, pBody, ox, oy, P, 24, 13, 3, 2);
            px(c, pShade, ox, oy, P, 1, 14, 3, 1); px(c, pShade, ox, oy, P, 24, 14, 3, 1);
            px(c, pEye, ox, oy, P, 8, lt + 5, 2, 1); px(c, pEye, ox, oy, P, 18, lt + 5, 2, 1);
            if (p.blush) { px(c, pBlush, ox, oy, P, 6, lt + 7, 2, 1); px(c, pBlush, ox, oy, P, 20, lt + 7, 2, 1); }
            return;
        }
        int top = p.bob + p.squash;
        int bottom = 11 + p.bob;
        for (int i = 0; i < 4; i++) leg(c, ox, oy, P, i, bottom - 0.5f, p.footX[i], p.footY[i]);
        px(c, pBody, ox, oy, P, 5, top, 18, bottom - top);
        px(c, pBody, ox, oy, P, 4, top + 1, 20, bottom - top - 2);
        px(c, pLight, ox, oy, P, 6, top, 16, 1);
        px(c, pLight, ox, oy, P, 5, top + 1, 1, 2);
        px(c, pShade, ox, oy, P, 5, bottom - 1, 18, 1);
        px(c, pShade, ox, oy, P, 23, top + 2, 1, bottom - top - 4);
        arm(c, ox, oy, P, p, false);
        arm(c, ox, oy, P, p, true);
        int ey = top + 2 + p.eyeY;
        int[] eyeXs = {8 + p.eyeX, 18 + p.eyeX};
        for (int ex : eyeXs) {
            if (p.happy) {
                px(c, pEye, ox, oy, P, ex, ey + 1, 2, 1);
                px(c, pEye, ox, oy, P, ex - 1, ey + 2, 1, 1);
                px(c, pEye, ox, oy, P, ex + 2, ey + 2, 1, 1);
            } else {
                int n = Math.max(1, Math.min(4, p.eyeOpen));
                int y0 = ey + (4 - n + 1) / 2;
                px(c, pEye, ox, oy, P, ex, y0, 2, n);
                if (n == 4 && p.glint) px(c, pGlint, ox, oy, P, ex + 1, y0, 1, 1);
            }
        }
        if (p.blush) {
            px(c, pBlush, ox, oy, P, 5, ey + 5, 2, 1);
            px(c, pBlush, ox, oy, P, 21, ey + 5, 2, 1);
        }
        if (p.prop == 1) mug(c, ox, oy, P, hand(p, true));
    }

    /** Ноутбук: крышка 1 (закрыт) … 8, rise — насколько он ещё «под землёй». */
    static void laptop(Canvas c, int ox, int oy, int P, float lid, float rise, boolean logoBright) {
        int dy = (int) (rise * 7) * P;
        int h = Math.max(1, Math.min(8, Math.round(lid)));
        px(c, pLapBase, ox, oy + dy, P, 2, 14, 24, 1);
        px(c, pLapBase2, ox, oy + dy, P, 3, 15, 22, 1);
        px(c, pLapLid, ox, oy + dy, P, 4, 14 - h, 20, h);
        if (h > 1) {
            px(c, pLapEdge, ox, oy + dy, P, 4, 14 - h, 20, 1);
            px(c, pLapSide, ox, oy + dy, P, 23, 15 - h, 1, h - 1);
        }
        if (h >= 7) {
            Paint b = logoBright ? pLogoHi : pBody;
            int cy = 14 - h / 2 - 1;
            px(c, b, ox, oy + dy, P, 13, cy - 1, 2, 1);
            px(c, b, ox, oy + dy, P, 12, cy, 4, 1);
            px(c, b, ox, oy + dy, P, 13, cy + 1, 2, 1);
        }
    }

    /** Домик 32×28: (cx, baseY) — середина порога; rise: 0 стоит, 1 спрятан под землю. */
    static void house(Canvas c, int cx, int baseY, int P, float rise, float door, boolean lit) {
        int visible = Math.round(28 * (1 - rise));
        if (visible <= 0) return;
        int ox = cx - 16 * P, oy = baseY - 28 * P + (28 - visible) * P;
        c.save();
        c.clipRect(ox - 2 * P, baseY - visible * P - P, ox + 34 * P, baseY);
        px(c, hBrick, ox, oy, P, 21, 1, 3, 6);
        for (int r = 0; r < 10; r++) {
            int half = 3 + r * 13 / 9;
            px(c, r == 0 ? hRoofHi : hRoof, ox, oy, P, 16 - half, 1 + r, 2 * half, 1);
            px(c, hRoofHi, ox, oy, P, 16 - half, 1 + r, 1, 1);
        }
        px(c, hWall, ox, oy, P, 4, 11, 24, 17);
        px(c, hWallSh, ox, oy, P, 26, 11, 2, 17);
        px(c, hWallSh, ox, oy, P, 4, 11, 24, 1);
        px(c, hDoor, ox, oy, P, 6, 14, 7, 6);
        px(c, lit ? hLit : hGlass, ox, oy, P, 7, 15, 5, 4);
        px(c, hDoor, ox, oy, P, 9, 15, 1, 4);
        px(c, hDoor, ox, oy, P, 7, 17, 5, 1);
        px(c, hDoor, ox, oy, P, 15, 16, 9, 12);
        px(c, hDark, ox, oy, P, 16, 17, 7, 11);
        int leaf = Math.max(1, Math.round(7 * (1 - door)));
        px(c, hDoor, ox, oy, P, 16, 17, leaf, 11);
        if (leaf > 2) px(c, pLogoHi, ox, oy, P, 16 + leaf - 2, 22, 1, 1);
        px(c, hGrass, ox, oy, P, 2, 27, 28, 1);
        c.restore();
    }

    /** Порог домика относительно его центра. */
    static float houseDoorX(int P) { return 3.5f * P; }

    /** Пиксельный узор из строк вида ".#.". */
    static void pattern(Canvas c, Paint p, float cx, float cy, int pz, String[] pat) {
        int h = pat.length, w = pat[0].length();
        int ox = (int) (cx - w * pz / 2f), oy = (int) (cy - h * pz / 2f);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                if (pat[y].charAt(x) == '#') c.drawRect(ox + x * pz, oy + y * pz, ox + (x + 1) * pz, oy + (y + 1) * pz, p);
    }
}
