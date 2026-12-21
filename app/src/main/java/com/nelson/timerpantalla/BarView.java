package com.nelson.timerpantalla;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Barra flotante: la carita a la izquierda y una barra de color que se va vaciando. */
public class BarView extends View {
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF r = new RectF();

    public BarView(Context c) { super(c); }

    @Override
    protected void onDraw(Canvas cv) {
        float w = getWidth(), h = getHeight();
        long left = Store.leftMs(), lim = Store.limitMs();
        float f = Math.max(0f, Math.min(1f, left / (float) lim));
        boolean done = left <= 0;
        int col = done || left <= 5 * 60000 ? TimerView.RED : left <= 15 * 60000 ? TimerView.YELLOW : TimerView.GREEN;
        float rad = h / 2f, pad = h * 0.12f;

        p.setStyle(Paint.Style.FILL);
        p.setColor(done ? 0xFF2B2160 : 0xFFFFFFFF);
        r.set(0, 0, w, h);
        cv.drawRoundRect(r, rad, rad, p);

        float tl = h, tr = w - pad, tt = pad, tb = h - pad, tr2 = (tb - tt) / 2f;
        p.setColor(0xFFE6E6E6);
        r.set(tl, tt, tr, tb);
        cv.drawRoundRect(r, tr2, tr2, p);
        if (f > 0) {
            p.setColor(col);
            float fw = Math.max(tb - tt, (tr - tl) * f);
            r.set(tl, tt, tl + fw, tb);
            cv.drawRoundRect(r, tr2, tr2, p);
        }
        p.setColor(0x33FFFFFF);
        for (int i = 1; i < 5; i++) {
            float x = tl + (tr - tl) * i / 5f;
            cv.drawRect(x - 1.5f, tt + 4, x + 1.5f, tb - 4, p);
        }

        cv.save();
        float s = (h * 0.42f) / 38f;
        cv.translate(h / 2f, h / 2f);
        cv.scale(s, s);
        cv.translate(-120, -122);
        TimerView.drawFace(cv, p, new RectF(), col, left, done);
        cv.restore();
    }
}
