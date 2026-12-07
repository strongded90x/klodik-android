package app.klodik;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.PixelFormat;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

/**
 * Маленькое окно поверх всех приложений. Рисует «мировые» координаты экрана:
 * перед отрисовкой холст сдвигается на позицию окна, поэтому окно можно двигать
 * каждый кадр, а рисунок остаётся на месте.
 */
@SuppressLint("ViewConstructor")
final class FloatWin extends View {
    interface Painter { void paint(Canvas c); }
    interface Toucher { boolean touch(MotionEvent e); }

    final WindowManager wm;
    final WindowManager.LayoutParams lp;
    Painter painter;
    Toucher toucher;
    boolean attached;

    FloatWin(Context ctx, WindowManager wm, boolean watchOutside) {
        super(ctx);
        this.wm = wm;
        int flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED;
        if (watchOutside) flags |= WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH;
        lp = new WindowManager.LayoutParams(1, 1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        lp.setFitInsetsTypes(0);
        lp.setTitle("Klodik");
    }

    int wx() { return lp.x; }
    int wy() { return lp.y; }
    int ww() { return lp.width; }
    int wh() { return lp.height; }

    void place(int x, int y, int w, int h) {
        w = Math.max(1, w);
        h = Math.max(1, h);
        if (attached && lp.x == x && lp.y == y && lp.width == w && lp.height == h) { invalidate(); return; }
        lp.x = x; lp.y = y; lp.width = w; lp.height = h;
        try {
            if (!attached) { wm.addView(this, lp); attached = true; }
            else wm.updateViewLayout(this, lp);
        } catch (Exception ignored) {
        }
        invalidate();
    }

    void hide() {
        if (!attached) return;
        try { wm.removeViewImmediate(this); } catch (Exception ignored) { }
        attached = false;
    }

    @Override
    protected void onDraw(Canvas c) {
        if (painter == null) return;
        c.translate(-lp.x, -lp.y);
        painter.paint(c);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        return toucher != null && toucher.touch(e);
    }
}
