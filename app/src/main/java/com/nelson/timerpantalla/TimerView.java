package com.nelson.timerpantalla;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Pastel de colores que se va vaciando, con el amiguito en el centro. */
public class TimerView extends View {
    static final int GREEN = 0xFF2FC46B, YELLOW = 0xFFFFC928, RED = 0xFFFF5A4E, INK = 0xFF10223A;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF r = new RectF();

    public TimerView(Context c) { super(c); }

    @Override
    protected void onDraw(Canvas cv) {
        float w = getWidth(), h = getHeight(), s = Math.min(w, h) / 240f;
        cv.save();
        cv.translate((w - 240 * s) / 2f, (h - 240 * s) / 2f);
        cv.scale(s, s);

        long left = Store.leftMs(), lim = Store.limitMs();
        float f = Math.max(0f, Math.min(1f, left / (float) lim));
        boolean done = left <= 0;
        int col = done || left <= 5 * 60000 ? RED : left <= 15 * 60000 ? YELLOW : GREEN;

        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFFFFF); cv.drawCircle(120, 120, 118, p);
        p.setColor(0xFFE6E6E6); cv.drawCircle(120, 120, 106, p);
        if (f > 0) {
            p.setColor(col);
            r.set(14, 14, 226, 226);
            cv.drawArc(r, -90, 360 * f, true, p);
        }
        p.setColor(0xFFFFFFFF); cv.drawCircle(120, 120, 54, p);
        drawFace(cv, p, r, col, left, done);
        cv.restore();
    }

    /** Dibuja la carita centrada en (120,122) con radio ~38. */
    static void drawFace(Canvas cv, Paint p, RectF r, int col, long left, boolean done) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(col);
        r.set(82, 88, 158, 156);
        cv.drawOval(r, p);

        p.setColor(INK);
        if (done) {
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(5); p.setStrokeCap(Paint.Cap.ROUND);
            r.set(100, 108, 112, 120); cv.drawArc(r, 10, 160, false, p);
            r.set(128, 108, 140, 120); cv.drawArc(r, 10, 160, false, p);
        } else {
            cv.drawCircle(106, 114, 6, p);
            cv.drawCircle(134, 114, 6, p);
            p.setColor(0xFFFFFFFF);
            cv.drawCircle(108, 112, 2.2f, p);
            cv.drawCircle(136, 112, 2.2f, p);
            p.setColor(INK);
        }
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(5); p.setStrokeCap(Paint.Cap.ROUND);
        if (done) {
            r.set(112, 134, 128, 146); cv.drawArc(r, 200, 140, false, p);
        } else if (left <= 5 * 60000) {
            r.set(106, 136, 134, 156); cv.drawArc(r, 205, 130, false, p);
        } else if (left <= 15 * 60000) {
            cv.drawLine(108, 138, 132, 138, p);
        } else {
            r.set(106, 118, 134, 146); cv.drawArc(r, 25, 130, false, p);
        }
        if (done) {
            p.setStyle(Paint.Style.FILL); p.setTextSize(22); p.setFakeBoldText(true);
            cv.drawText("z z", 150, 96, p);
        }
    }
}
