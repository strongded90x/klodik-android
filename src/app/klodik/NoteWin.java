package app.klodik;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.WindowManager;

/** Записка или картина в отдельном окошке: заголовок, крестик, можно таскать пальцем. */
final class NoteWin {
    interface OnClosed { void closed(NoteWin n); }

    static final int PAPER = 0xFFFAF6EE, INK = 0xFF2B2420;

    final FloatWin win;
    final String title;
    final String[] lines;
    final Bitmap art;
    final int w, h, hdr, pad, border;
    final Paint pTitle, pBody, pPaper, pHead, pInk, pX, pArt;
    final Rect artRect = new Rect();
    final boolean isPicture;
    boolean touched, closed, shown;
    OnClosed onClosed;
    private float dragX, dragY;
    private int startX, startY;
    private boolean dragging;

    NoteWin(Context ctx, WindowManager wm, float d, float ts, String title, String body, Bitmap art) {
        this.title = title;
        this.art = art;
        this.isPicture = art != null;
        this.lines = body == null ? new String[0] : body.split("\n", -1);
        float k = d * ts;
        pTitle = new Paint(Paint.ANTI_ALIAS_FLAG);
        pTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        pTitle.setTextSize(13 * k);
        pTitle.setColor(PAPER);
        pBody = new Paint(Paint.ANTI_ALIAS_FLAG);
        pBody.setTypeface(Typeface.MONOSPACE);
        pBody.setTextSize(13.5f * k);
        pBody.setColor(INK);
        pPaper = Sprite.paint(PAPER);
        pHead = Sprite.paint(Sprite.BODY);
        pInk = Sprite.paint(INK);
        pX = new Paint(Paint.ANTI_ALIAS_FLAG);
        pX.setColor(PAPER);
        pX.setStrokeWidth(Math.max(2, 2 * d));
        pX.setStrokeCap(Paint.Cap.ROUND);
        pArt = new Paint();
        pArt.setFilterBitmap(false);
        hdr = Math.round(30 * k);
        pad = Math.round(14 * k);
        border = Math.max(2, Math.round(2 * d));
        int cw, ch;
        if (art != null) {
            int sc = Math.max(2, Math.round(7 * d * ts));
            cw = art.getWidth() * sc;
            ch = art.getHeight() * sc;
        } else {
            float mw = 0;
            for (String l : lines) mw = Math.max(mw, pBody.measureText(l));
            cw = (int) Math.ceil(mw);
            ch = (int) Math.ceil(pBody.getFontSpacing() * lines.length);
        }
        int tw = (int) pTitle.measureText(title);
        int ww = Math.max(cw + 2 * pad, tw + hdr + 2 * pad);
        ww = Math.max(ww, Math.round(180 * k));
        w = ww;
        h = hdr + ch + 2 * pad;
        artRect.set((w - cw) / 2, hdr + pad, (w - cw) / 2 + cw, hdr + pad + ch);
        win = new FloatWin(ctx, wm, false);
        win.painter = this::paint;
        win.toucher = this::touch;
    }

    int x() { return win.wx(); }
    int y() { return win.wy(); }

    void moveTo(int x, int y) {
        if (closed) return;
        shown = true;
        win.place(x, y, w, h);
    }

    void close() {
        if (closed) return;
        closed = true;
        win.hide();
        if (art != null) art.recycle();
        if (onClosed != null) onClosed.closed(this);
    }

    private void paint(Canvas c) {
        int ox = win.wx(), oy = win.wy();
        c.drawRect(ox, oy, ox + w, oy + h, pPaper);
        c.drawRect(ox, oy, ox + w, oy + hdr, pHead);
        Paint.FontMetrics fm = pTitle.getFontMetrics();
        float ty = oy + hdr / 2f - (fm.ascent + fm.descent) / 2;
        c.drawText(title, ox + pad, ty, pTitle);
        float cx = ox + w - hdr / 2f, cy = oy + hdr / 2f, r = hdr / 5f;
        c.drawLine(cx - r, cy - r, cx + r, cy + r, pX);
        c.drawLine(cx - r, cy + r, cx + r, cy - r, pX);
        if (art != null) {
            Rect dst = new Rect(artRect);
            dst.offset(ox, oy);
            c.drawBitmap(art, null, dst, pArt);
        } else {
            float y = oy + hdr + pad - pBody.ascent();
            for (String l : lines) {
                c.drawText(l, ox + pad, y, pBody);
                y += pBody.getFontSpacing();
            }
        }
        c.drawRect(ox, oy, ox + w, oy + border, pInk);
        c.drawRect(ox, oy + h - border, ox + w, oy + h, pInk);
        c.drawRect(ox, oy, ox + border, oy + h, pInk);
        c.drawRect(ox + w - border, oy, ox + w, oy + h, pInk);
    }

    private boolean touch(MotionEvent e) {
        float rx = e.getRawX(), ry = e.getRawY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                touched = true;
                if (rx > x() + w - hdr * 1.4f && ry < y() + hdr * 1.4f) { close(); return true; }
                dragging = true;
                dragX = rx; dragY = ry; startX = x(); startY = y();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragging) win.place(startX + Math.round(rx - dragX), startY + Math.round(ry - dragY), w, h);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                return true;
        }
        return false;
    }
}
