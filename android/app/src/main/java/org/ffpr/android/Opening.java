package org.ffpr.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.View;

/** Which game is being opened, on the black before its first image: its number as in the list, and its name. It stands still, and GameActivity takes it away. */
final class Opening extends View {
    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String name, art;
    private long since;

    Opening(Context context, String name) {
        super(context);
        this.name = name;
        int n = Games.order(name) + 1;
        art = n > 6 ? null : PageArt.number(n, false);
        pen.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        pen.setTextAlign(Paint.Align.CENTER);
        pen.setColor(Color.WHITE);
        setBackgroundColor(Color.BLACK);
        setContentDescription(name);
    }

    @Override protected void onDraw(Canvas c) {
        if (since == 0) since = Motion.now();
        float come = Motion.part(since, Motion.APPEAR), u = Math.min(getWidth(), getHeight()) / 100f, x = getWidth() / 2f, y = getHeight() / 2f + 5 * u;
        int k = Math.max(1, Math.round(0.9f * u));
        if (art != null) PageArt.draw(c, art, k, Math.round(x - k * PageArt.width(art) / 2f), Math.round(y - k * PageArt.height(art)));
        pen.setTextSize(4.4f * u);
        pen.setTextSize(Math.min(4.4f, 4.4f * 90 * u / Math.max(1, pen.measureText(name))) * u);
        c.drawText(name, x, y + 7.5f * u, pen);
        if (come < 1) { c.drawColor(Motion.faded(Color.BLACK, 1 - come)); postInvalidateOnAnimation(); }
    }
}
