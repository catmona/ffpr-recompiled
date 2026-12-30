package org.ffpr.android;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;

final class Ground {
    private static final int EDGE = 48;
    private static final Paint dusk = new Paint();
    static { dress(); }
    /** The shade around a map, in the colour that the windows have now. */
    static void dress() {
        int dark = DeckView.own(0xFF04061A) & 0xFFFFFF;
        dusk.setShader(new LinearGradient(0, 0, 1, 0, new int[] { dark, 0x66 << 24 | dark, 0xA6 << 24 | dark, 0xCC << 24 | dark }, new float[] { 0, 0.3f, 0.65f, 1 }, Shader.TileMode.CLAMP));
    }

    private final Bitmap map;
    private final int w, h;
    private final Paint[] parts = new Paint[9];
    private final Paint photo = new Paint(), nothing;

    Ground(Bitmap map, boolean world) {
        this.map = map;
        w = map.getWidth();
        h = map.getHeight();
        nothing = world ? null : nothing(map);
        if (world) parts[4] = part(map, 0, 0, Shader.TileMode.REPEAT);
        if (world || nothing != null) return;
        int a = Math.min(EDGE, w - 1), b = Math.min(EDGE, h - 1);
        for (int i = 0; i < 9; i++) if (i != 4) {
            int across = i % 3, down = i / 3;
            Bitmap edge = Bitmap.createBitmap(map, across == 0 ? 1 : across == 1 ? 0 : w - 1 - a, down == 0 ? 1 : down == 1 ? 0 : h - 1 - b, across == 1 ? w : a, down == 1 ? h : b);
            parts[i] = part(edge, across == 2 ? w - a : 0, down == 2 ? h - b : 0, Shader.TileMode.MIRROR);
        }
    }
    private static Paint part(Bitmap b, int x, int y, Shader.TileMode on) {
        BitmapShader s = new BitmapShader(b, on, on);
        Matrix m = new Matrix();
        m.setTranslate(x, y);
        s.setLocalMatrix(m);
        Paint p = new Paint();
        p.setShader(s);
        return p;
    }
    private static Paint nothing(Bitmap map) {
        int w = map.getWidth(), h = map.getHeight(), n = 2 * (w + h), most = 0, votes = 0;
        int[] px = new int[n];
        map.getPixels(px, 0, w, 0, 0, w, 1);
        map.getPixels(px, w, w, 0, h - 1, w, 1);
        map.getPixels(px, 2 * w, 1, 0, 0, 1, h);
        map.getPixels(px, 2 * w + h, 1, w - 1, 0, 1, h);
        for (int c : px) { if (votes == 0) most = c; votes += c == most ? 1 : -1; }
        votes = 0;
        for (int c : px) if (c == most) votes++;
        if (2 * votes <= n && w > 1 && h > 1) return null;
        Paint p = new Paint();
        p.setColor(most);
        return p;
    }

    void draw(Canvas c, float l, float t, float r, float b, boolean smooth, float far) {
        if (nothing != null) c.drawRect(l, t, r, b, nothing);
        for (int i = 0; i < 9; i++) if (parts[i] != null) {
            int across = i == 4 ? -1 : i % 3, down = i == 4 ? -1 : i / 3;
            float x = across <= 0 ? l : across == 1 ? 0 : w - 1, x2 = across == 0 ? 1 : across == 1 ? w : r, y = down <= 0 ? t : down == 1 ? 0 : h - 1, y2 = down == 0 ? 1 : down == 1 ? h : b;
            if (x >= x2 || y >= y2) continue;
            parts[i].setFilterBitmap(smooth);
            c.drawRect(x, y, x2, y2, parts[i]);
        }
        photo.setFilterBitmap(smooth);
        if (parts[4] == null) c.drawBitmap(map, 0, 0, photo);
        if (nothing != null) return;
        darker(c, 0, -l, -1, t, b, far);
        darker(c, w, r - w, 1, t, b, far);
        c.save();
        c.rotate(90);
        darker(c, 0, -t, -1, -r, -l, far);
        darker(c, h, b - h, 1, -r, -l, far);
        c.restore();
    }
    private static void darker(Canvas c, float edge, float wide, int way, float from, float to, float far) {
        if (wide <= 0) return;
        c.save();
        c.translate(edge, 0);
        c.scale(way * far, 1);
        c.drawRect(0, from, wide / far, to, dusk);
        c.restore();
    }
}
