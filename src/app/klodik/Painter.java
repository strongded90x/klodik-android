package app.klodik;

import android.graphics.Bitmap;
import android.graphics.Color;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Клодик-художник: пейзажи, абстракции и портреты 32×24 пикселя. */
final class Painter {
    static final int W = 32, H = 24;

    static final class Art {
        final Bitmap bmp; final String title;
        Art(Bitmap b, String t) { bmp = b; title = t; }
    }

    static Art paint(Random r, int n) {
        int k = r.nextInt(3);
        if (k == 0) return landscape(r);
        if (k == 1) return abstractArt(r, n);
        return creature(r);
    }

    static int hsv(double h, double s, double v) {
        return Color.HSVToColor(new float[]{(float) ((h % 360 + 360) % 360), (float) s, (float) v});
    }

    static Art landscape(Random r) {
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        int kind = r.nextInt(3);
        int[] sky, hills; int sun; String title;
        if (kind == 0) {
            sky = new int[]{0xFF6FB7DD, 0xFF8CCAE8, 0xFFAEDBF0, 0xFFD2ECF7};
            hills = new int[]{0xFF8CC9A0, 0xFF5FAE62, 0xFF3E8A45};
            sun = 0xFFFFD45C;
            title = new String[]{"Утро в продакшене", "Пейзаж с холмами", "Вид из окна"}[r.nextInt(3)];
        } else if (kind == 1) {
            sky = new int[]{0xFF3B2A63, 0xFF7A3E7A, 0xFFC4577A, 0xFFF28C6B, 0xFFFFC27A};
            hills = new int[]{0xFF7A4A7E, 0xFF55355F, 0xFF33223F};
            sun = 0xFFFFE7A0;
            title = new String[]{"Закат над стектрейсом", "Вечерний коммит", "Последний закат перед релизом"}[r.nextInt(3)];
        } else {
            sky = new int[]{0xFF0B1026, 0xFF111A3A, 0xFF1A2650, 0xFF24346A};
            hills = new int[]{0xFF2A3B5E, 0xFF1C2944, 0xFF111A2E};
            sun = 0xFFF2F0D8;
            title = new String[]{"Ночной деплой", "Луна над серверной", "Тихая ночь, ноль ошибок"}[r.nextInt(3)];
        }
        int skyH = H * 3 / 4;
        for (int y = 0; y < H; y++) {
            int band = Math.min(sky.length - 1, y * sky.length / skyH);
            for (int x = 0; x < W; x++) b.setPixel(x, y, sky[band]);
        }
        if (kind == 2) for (int i = 0; i < 14; i++) b.setPixel(r.nextInt(W), r.nextInt(H / 2), 0xFFE6E6C8);
        int sx = 4 + r.nextInt(W - 8), sy = 3 + r.nextInt(6), rad = 2 + r.nextInt(2);
        for (int y = -rad; y <= rad; y++)
            for (int x = -rad; x <= rad; x++)
                if (x * x + y * y <= rad * rad + 1 && sx + x >= 0 && sx + x < W && sy + y >= 0) b.setPixel(sx + x, sy + y, sun);
        int[] heights = new int[W];
        for (int i = 0; i < 3; i++) {
            double baseY = 11 + i * 4, amp = 3 - i * 0.6, f = 0.12 + r.nextDouble() * 0.2, ph = r.nextDouble() * 6;
            for (int x = 0; x < W; x++) {
                int hy = (int) (baseY + amp * Math.sin(x * f + ph) + Math.sin(x * f * 2.3 + ph * 1.7));
                hy = Math.max(2, Math.min(H - 1, hy));
                for (int y = hy; y < H; y++) b.setPixel(x, y, hills[i]);
                if (i == 2) heights[x] = hy;
            }
        }
        if (r.nextDouble() < 0.6) {
            int x0 = 3 + r.nextInt(W - 9);
            int top = Math.min(Math.min(heights[x0], heights[x0 + 1]), Math.min(heights[x0 + 2], heights[x0 + 3]));
            int c = Sprite.BODY;
            for (int x = x0; x < x0 + 4; x++) { b.setPixel(x, top - 3, c); b.setPixel(x, top - 2, c); }
            b.setPixel(x0 + 1, top - 3, Sprite.EYE); b.setPixel(x0 + 2, top - 3, Sprite.EYE);
            b.setPixel(x0, top - 1, c); b.setPixel(x0 + 3, top - 1, c);
        }
        return new Art(b, title);
    }

    static Art abstractArt(Random r, int n) {
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        List<int[]> leaves = new ArrayList<>();
        split(r, leaves, 0, 0, W, H, 4);
        int[] cols = {0xFFD9413A, 0xFF2D5BA8, 0xFFF2C230, Sprite.BODY};
        int paper = 0xFFF3EFE6, ink = 0xFF1E1A18;
        for (int[] rc : leaves) {
            int c = r.nextDouble() < 0.4 ? cols[r.nextInt(cols.length)] : paper;
            for (int y = rc[1]; y < rc[1] + rc[3]; y++) for (int x = rc[0]; x < rc[0] + rc[2]; x++) b.setPixel(x, y, c);
        }
        for (int[] rc : leaves) {
            for (int x = rc[0]; x < rc[0] + rc[2]; x++) b.setPixel(x, rc[1], ink);
            for (int y = rc[1]; y < rc[1] + rc[3]; y++) b.setPixel(rc[0], y, ink);
        }
        for (int x = 0; x < W; x++) b.setPixel(x, H - 1, ink);
        for (int y = 0; y < H; y++) b.setPixel(W - 1, y, ink);
        String title = new String[]{"Абстракция №" + n, "Рефакторинг", "Композиция в CSS-сетке", "Архитектура проекта"}[r.nextInt(4)];
        return new Art(b, title);
    }

    static void split(Random r, List<int[]> out, int x, int y, int w, int h, int depth) {
        if (depth <= 0 || (w < 8 && h < 8)) { out.add(new int[]{x, y, w, h}); return; }
        if (w >= h) {
            int cut = w * (30 + r.nextInt(41)) / 100;
            split(r, out, x, y, cut, h, depth - 1 - r.nextInt(2));
            split(r, out, x + cut, y, w - cut, h, depth - 1 - r.nextInt(2));
        } else {
            int cut = h * (30 + r.nextInt(41)) / 100;
            split(r, out, x, y, w, cut, depth - 1 - r.nextInt(2));
            split(r, out, x, y + cut, w, h - cut, depth - 1 - r.nextInt(2));
        }
    }

    static Art creature(Random r) {
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        double hue = r.nextInt(360);
        int bg = hsv(hue + 180, 0.18, 0.97), body = hsv(hue, 0.6, 0.85), ink = 0xFF1E1A18;
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) b.setPixel(x, y, bg);
        boolean[][] cell = new boolean[8][10];
        for (int y = 0; y < 8; y++)
            for (int x = 0; x < 5; x++) {
                boolean on = r.nextDouble() < (x >= 2 ? 0.75 : 0.45);
                cell[y][x] = on; cell[y][9 - x] = on;
            }
        int ey = 2 + r.nextInt(2), ex = 2 + r.nextInt(2);
        for (int y = ey - 1; y <= ey + 1; y++) for (int x = ex - 1; x <= ex + 1; x++) { cell[y][x] = true; cell[y][9 - x] = true; }
        for (int y = 0; y < 8; y++)
            for (int x = 0; x < 10; x++) {
                if (!cell[y][x]) continue;
                int c = (y == ey && (x == ex || x == 9 - ex)) ? ink : body;
                for (int dy = 0; dy < 2; dy++) for (int dx = 0; dx < 2; dx++) b.setPixel(6 + x * 2 + dx, 4 + y * 2 + dy, c);
            }
        String title = new String[]{"Мой друг Пиксель", "Портрет незнакомца", "Сосед по экрану", "Кто-то из интернета"}[r.nextInt(4)];
        return new Art(b, title);
    }
}
