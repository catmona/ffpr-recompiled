package org.ffpr.android;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/** The big drawings, worked out square by square: the chart with the six lands and the lighthouse. Away from the main thread, and once. */
final class Scene {
    /** A land of the chart: only its outline, part of it, whole but under mist, or in the open. */
    static final int GONE = 0, PART = 1, MIST = 2, OPEN = 3;
    /** The chart as it is on a screen of 1920 x 1080; every square is 5 wide. */
    static final int W = 384, H = 216, K = 5;

    private static final class Land {
        final int x, y, rx, ry, s;
        final Object[] things;
        Land(int x, int y, int rx, int ry, int s, Object... things) { this.x = x; this.y = y; this.rx = rx; this.ry = ry; this.s = s; this.things = things; }
    }
    /** What stands on the last four names nothing of their games. */
    private static final Land[] LANDS = {
            new Land(38, 62, 32, 24, 11, "PEAK", -24, -15, "HILL", -10, -19, "PEAK", 6, -19, "SHRINE", -14, -10, "TREE", -26, -1, "TREE", -21, 5, "TREE", 17, -7, "TREE", 21, 0, "TREE", 13, 7, "TREE", -9, 10),
            new Land(102, 84, 32, 25, 23, "PEAK", 8, -19, "HILL", -20, -14, "TREE", 21, -8, "CASTLE", -14, -17, "TOWN", -2, 1, "TREE", -25, 0, "TREE", -20, 5, "TREE", -12, 8),
            new Land(164, 60, 29, 21, 37, "HILL", -20, -11, "PEAK", -4, -16, "TREE", 14, -9, "TOWN", -11, -4, "TREE", -21, 0, "TREE", 13, 1, "TREE", 18, 5, "TREE", -9, 9),
            new Land(226, 84, 29, 22, 41, "PEAK", -16, -15, "HILL", 9, -14, "TOWN", -4, -5, "TREE", -23, 0, "TREE", 17, -3, "TREE", -14, 6, "TREE", 11, 8),
            new Land(286, 60, 29, 21, 59, "PEAK", 2, -16, "HILL", -16, -12, "TREE", 17, -5, "TOWN", -13, -3, "TREE", -22, -1, "TREE", 12, 3, "TREE", -4, 9),
            new Land(346, 84, 29, 22, 67, "HILL", -16, -14, "PEAK", 5, -16, "TOWN", -7, -5, "TREE", -22, -1, "TREE", 16, -2, "TREE", -15, 7, "TREE", 9, 7) };
    static int landX(int n, int w) { return Math.round(LANDS[n - 1].x * w / (float) W); }
    static int landY(int n, int h) { return LANDS[n - 1].y + drop(h); }
    /** How much lower everything is on a screen that is higher than wide screens are. */
    static int drop(int h) { return Math.round((h - H) * 0.4f); }

    // ---- made once, in a thread of their own ----

    private static final ExecutorService maker = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "ffpr-scenes"); t.setPriority(Thread.NORM_PRIORITY - 1); return t; });
    private static final Handler ui = new Handler(Looper.getMainLooper());
    private static final Map<String, Bitmap> made = new LinkedHashMap<String, Bitmap>(8, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Bitmap> e) { return size() > 8; }
    };
    private static final Map<String, List<Runnable>> asked = new LinkedHashMap<>();

    /** The drawing, or null until it is ready; then the main thread runs again. (main thread) */
    static Bitmap get(String key, Supplier<Bitmap> how, Runnable again) {
        Bitmap b = made.get(key);
        if (b != null) return b;
        List<Runnable> wait = asked.get(key);
        if (wait != null) { if (!wait.contains(again)) wait.add(again); return null; }
        asked.put(key, new ArrayList<>(Arrays.asList(again)));
        maker.execute(() -> {
            Bitmap done = how.get();
            ui.post(() -> { made.put(key, done); for (Runnable r : asked.remove(key)) r.run(); });
        });
        return null;
    }
    static boolean busy() { return !asked.isEmpty(); }

    // ---- squares ----

    private static double hash(int x, int y, int s) {
        int h = x * 374761393 + y * 668265263 + s * 1442695041;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xffffffffL) / 4294967296.0;
    }
    private static double smooth(double t) { return t * t * (3 - 2 * t); }
    private static double noise(double x, double y, int s) {
        int a = (int) Math.floor(x), b = (int) Math.floor(y);
        double u = smooth(x - a), v = smooth(y - b);
        return (hash(a, b, s) * (1 - u) + hash(a + 1, b, s) * u) * (1 - v) + (hash(a, b + 1, s) * (1 - u) + hash(a + 1, b + 1, s) * u) * v;
    }
    private static final int[] BAYER = { 0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5 };
    private static double dith(int x, int y) { return (BAYER[(y & 3) * 4 + (x & 3)] + 0.5) / 16; }

    private final int w, h;
    private final int[] px;
    private Scene(int w, int h) { this.w = w; this.h = h; px = new int[w * h]; }
    private void dot(int x, int y, int rgb) { if (x >= 0 && y >= 0 && x < w && y < h) px[y * w + x] = 0xff000000 | rgb; }
    private Bitmap done() { return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888); }

    /** from and to: inks that this one drawing has in other colours; 0 = not drawn. */
    private void sprite(String art, int x, int y, String from, int... to) {
        for (int j = 0; j < PageArt.height(art); j++) for (int i = 0; i < PageArt.width(art); i++) {
            char c = PageArt.ink(art, i, j);
            int k = from.indexOf(c), color = k >= 0 ? to[k] : PageArt.color(c);
            if (color != 0) dot(x + i, y + j, color);
        }
    }
    private static final String GROUND = "nkdms";
    private static final int[] GREEN_TREE = { 0x123a3a, 0x123a3a, 0x4d9a68, 0x2c6f5a, 0x7cc07e }, ROCK = { 0x2a2f5e, 0x2a2f5e, 0xa3a0c4, 0x6d6c9c, 0xdcd9ee },
            GREY_TREE = { 0x141d5a, 0x141d5a, 0x5b70c8, 0x3a4ca6, 0x8296d6 }, GREY_ROCK = { 0x141d5a, 0x141d5a, 0x6f83d4, 0x4a5fbc, 0xaebbec };

    private void thing(String n, int x, int y) {
        switch (n) {
            case "TREE": sprite(GuideArt.TREE, x, y, GROUND, GREEN_TREE); break;
            case "PEAK": sprite(GuideArt.PEAK, x, y, GROUND, ROCK); break;
            case "HILL": sprite(GuideArt.HILL, x, y, GROUND, ROCK); break;
            case "SHRINE": sprite(GuideArt.SHRINE, x, y, ""); break;
            case "CASTLE": sprite(GuideArt.CASTLE, x, y, ""); break;
            default: sprite(GuideArt.TOWN, x, y, "");
        }
    }

    // ---- the chart ----

    /** state: of the six lands. part: how much is there of the ones that are PART. route: the way from one land to the next. */
    static Bitmap chart(int w, int h, int[] state, float part, boolean route) {
        Scene s = new Scene(w, h);
        s.sea(state, part, route);
        return s.done();
    }
    private void sea(int[] state, float share, boolean route) {
        int size = w * h;
        byte[] own = new byte[size], shape = new byte[size];
        for (int n = 1; n <= 6; n++) {
            Land l = LANDS[n - 1];
            int cx = landX(n, w), cy = landY(n, h);
            for (int y = Math.max(0, cy - 40); y < Math.min(h, cy + 40); y++) for (int x = Math.max(0, cx - 44); x < Math.min(w, cx + 44); x++) if (inLand(l, x - cx + l.x, y - cy + l.y)) {
                shape[y * w + x] = (byte) n;
                if (state[n - 1] >= MIST || state[n - 1] == PART && x < cx - l.rx + 2 * l.rx * share) own[y * w + x] = (byte) n;
            }
            whole(shape, own, n, cy * w + cx);
        }
        float[] far = far(own);
        int[] deep = { 0x182372, 0x151f69, 0x121a5f, 0x0f1654, 0x0c124a };
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int i = y * w + x;
            double d = far[i] + (noise(x / 6.0, y / 6.0, 5) - 0.5) * 5;
            int c = deep[(int) Math.min(4, Math.floor(y / (double) h * 4.6 + dith(x, y) * 0.9))];
            if (d < 22) c = 0x1c2a80;
            if (d < 14) c = 0x243592;
            if (d < 7.5) c = 0x3047a8;
            if (d < 22.7 && d >= 21.7 || d < 14.6 && d >= 13.7) c = 0x2f429f;
            if (far[i] > 0 && far[i] < 1.5) c = 0xc3cff2;
            if (far[i] >= 3 && far[i] < 4 && noise(x / 3.0, y / 3.0, 8) > 0.5) c = 0x8fa2e6;
            dot(x, y, c);
        }
        for (int k = 0; k < 90 * size / (W * H); k++) {
            int x = (int) (hash(k, 1, 3) * (w - 16)), y = (int) (hash(k, 2, 3) * (h - 8));
            boolean clear = true;
            for (int j = 0; j < 6; j++) for (int i = 0; i < 16; i += 3) if (far[(y + j) * w + x + i] < 9 || shape[(y + j) * w + x + i] != 0) clear = false;
            if (clear) sprite(GuideArt.WAVE, x, y, "kd", 0, 0x3a4fae);
        }
        if (route) route(state);
        for (int n = 1; n <= 6; n++) land(n, state[n - 1], own, shape);
        sprite(PageArt.COMPASS, w - 34, 6, "nGLqsSWwd", 0x121a5f, 0xc9a24e, 0xe6c878, 0x8a6a3a, 0x4a5fbc, 0x6f83d4, 0xaebbec, 0xffffff, 0x33459f);
    }
    private static boolean inLand(Land l, int x, int y) {
        double dx = (x - l.x) / (double) l.rx, dy = (y - l.y) / (double) l.ry;
        return 1 - Math.sqrt(dx * dx + dy * dy) + (noise(x / 9.0, y / 9.0, l.s) * 0.62 + noise(x / 4.0, y / 4.0, l.s + 1) * 0.3 - 0.46) * 0.6 > 0.08;
    }
    /** Without the crumbs that do not hang together with its middle. */
    private void whole(byte[] shape, byte[] own, int n, int middle) {
        boolean[] seen = new boolean[shape.length];
        int[] todo = new int[shape.length];
        int top = 0;
        seen[middle] = true;
        todo[top++] = middle;
        while (top > 0) {
            int i = todo[--top];
            for (int j : new int[] { i - 1, i + 1, i - w, i + w }) if (j >= 0 && j < shape.length && shape[j] == n && !seen[j]) { seen[j] = true; todo[top++] = j; }
        }
        for (int i = 0; i < shape.length; i++) if (shape[i] == n && !seen[i]) shape[i] = own[i] = 0;
    }
    /** How far every square is from land. */
    private float[] far(byte[] own) {
        float[] d = new float[own.length];
        for (int i = 0; i < d.length; i++) d[i] = own[i] != 0 ? 0 : 999;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int i = y * w + x;
            if (x > 0) d[i] = Math.min(d[i], d[i - 1] + 1);
            if (y > 0) { d[i] = Math.min(d[i], d[i - w] + 1); if (x > 0) d[i] = Math.min(d[i], d[i - w - 1] + 1.41f); if (x < w - 1) d[i] = Math.min(d[i], d[i - w + 1] + 1.41f); }
        }
        for (int y = h - 1; y >= 0; y--) for (int x = w - 1; x >= 0; x--) {
            int i = y * w + x;
            if (x < w - 1) d[i] = Math.min(d[i], d[i + 1] + 1);
            if (y < h - 1) { d[i] = Math.min(d[i], d[i + w] + 1); if (x < w - 1) d[i] = Math.min(d[i], d[i + w + 1] + 1.41f); if (x > 0) d[i] = Math.min(d[i], d[i + w - 1] + 1.41f); }
        }
        return d;
    }
    private void route(int[] state) {
        for (int i = 1; i < 6; i++) {
            double ax = landX(i, w), ay = landY(i, h), bx = landX(i + 1, w), by = landY(i + 1, h), length = Math.hypot(bx - ax, by - ay);
            boolean gold = state[i - 1] == OPEN && state[i] == OPEN;
            for (int k = 0; k < 6; k++) {
                double d = length / 2 + (k - 2.5) * 5.2;
                int x = (int) Math.round(ax + (bx - ax) / length * d), y = (int) Math.round(ay + (by - ay) / length * d + Math.sin(k / 5.0 * 3.14) * (i % 2 == 0 ? -3 : 3));
                for (int v = -1; v < 3; v++) for (int u = -1; u < 3; u++) dot(x + u, y + v, u >= 0 && v >= 0 && u < 2 && v < 2 ? gold ? 0xffd66e : 0x8296d6 : 0x0a0e44);
            }
        }
    }
    private void land(int n, int state, byte[] own, byte[] shape) {
        Land l = LANDS[n - 1];
        int cx = landX(n, w), cy = landY(n, h);
        boolean open = state == OPEN;
        for (int y = Math.max(1, cy - 40); y < Math.min(h - 5, cy + 40); y++) for (int x = Math.max(2, cx - 44); x < Math.min(w - 2, cx + 44); x++) {
            int i = y * w + x;
            if (own[i] != n) {
                if (shape[i] == n && (shape[i - 1] != n || shape[i + 1] != n || shape[i - w] != n || shape[i + w] != n) && (x + y) % 3 != 0) dot(x, y, 0x8296d6);
                continue;
            }
            int lx = x - cx + l.x, ly = y - cy + l.y;
            double t = noise(lx / 8.0, ly / 8.0, l.s + 9) + (dith(x, y) - 0.5) * 0.3;
            int c = open ? t > 0.62 ? 0x6bb877 : t > 0.34 ? 0x4b9f6d : 0x3b8a66 : t > 0.55 ? 0x5468c2 : 0x4659b2;
            if (open && (own[i + 2 * w] != n || own[i + 2] != n || own[i - 2] != n)) c = 0xe3cf92;
            if (own[i - w] != n || own[i - 1] != n) c = open ? 0xf3e6b4 : 0x7f92dc;
            dot(x, y, c);
            if (own[i + w] != n) {
                int[] cliff = open ? new int[] { 0xa98a5a, 0x7d6350, 0x54466a } : new int[] { 0x35469c, 0x2b3a8a, 0x223078 };
                for (int j = 0; j < 3; j++) dot(x, y + 1 + j, cliff[j]);
                if (hash(x, y, 4) > 0.3) dot(x, y + 4, 0xc3cff2);
            }
        }
        if (open) for (int i = 0; i < l.things.length; i += 3) thing((String) l.things[i], cx + (int) l.things[i + 1], cy + (int) l.things[i + 2]);
        if (state != MIST) return;
        sprite(GuideArt.PEAK, cx - 15, cy - 14, GROUND, GREY_ROCK);
        sprite(GuideArt.HILL, cx - 1, cy - 11, GROUND, GREY_ROCK);
        sprite(GuideArt.TREE, cx + 12, cy - 3, GROUND, GREY_TREE);
        mist(l, cx, cy);
    }
    private void mist(Land l, int cx, int cy) {
        List<double[]> puffs = new ArrayList<>();
        double[] wide = { 0.62, 0.95, 0.74 };
        for (int r = 0; r < 3; r++) for (int k = 0; k < 7; k++) puffs.add(new double[] { cx + (k / 6.0 * 2 - 1) * l.rx * wide[r] + (hash(k, r, l.s) - 0.5) * 5,
                cy - 3 + r * 6 + (hash(k, r + 5, l.s) - 0.5) * 4, (k == 0 || k == 6 ? 3.6 : 5.6) + hash(k, r + 9, l.s) * 2.6 });
        puffs.sort((a, b) -> Double.compare(a[1], b[1]));
        for (double[] p : puffs) for (int y = (int) Math.floor(p[1] - p[2]); y <= p[1] + p[2] * 0.62; y++) for (int x = (int) Math.floor(p[0] - p[2]); x <= p[0] + p[2]; x++) {
            double u = (x - p[0]) / p[2], v = (y - p[1]) / p[2];
            if (u * u + v * v > 1) continue;
            double lit = -u * 0.4 - v * 0.95 + (dith(x, y) - 0.5) * 0.22;
            dot(x, y, lit > 0.55 ? 0xe6ecff : lit > 0.12 ? 0xc3cff2 : lit > -0.3 ? 0xa3b3e8 : 0x8597da);
        }
    }

    /** What the ship of the chart throws on the sea. */
    static Bitmap shadow() {
        Scene s = new Scene(46, 8);
        for (int y = 0; y < 8; y++) for (int x = 0; x < 46; x++) { double u = (x - 23) / 22.0, v = (y - 4) / 3.6; if (u * u + v * v < 1 && dith(x, y) < 0.62) s.px[y * 46 + x] = Color.argb(140, 8, 16, 64); }
        return s.done();
    }

    // ---- the lighthouse of Steam ----

    /** at: where it stands, as a part of the width. fog: over the water behind it. */
    static Bitmap lighthouse(int w, int h, boolean on, float at, boolean fog) {
        Scene s = new Scene(w, h);
        s.coast(on, at, fog);
        return s.done();
    }
    private void coast(boolean on, float at, boolean fog) {
        int sea = (int) Math.floor(h * 0.72), lx = (int) Math.floor(w * at), ly = sea - 36;
        for (int k = 0; k < w * h / 260; k++) dot((int) (hash(k, 9, 1) * w), (int) (hash(k, 9, 2) * sea * 0.8), hash(k, 9, 3) > 0.75 ? 0xdce3fa : 0x6f83d4);
        if (on) for (int x = lx + 13; x < w; x++) {
            double s = 1.5 + (x - lx) * 0.13, cy = ly + 7.5;
            for (int y = (int) Math.floor(cy - s); y <= cy + s; y++) if (0.5 - (x - lx) / (double) w * 0.42 > dith(x, y) * 0.62 && y >= 0 && y < h && x >= 0)
                px[y * w + x] = Math.abs(y - cy) < s * 0.45 ? 0xbfffe9a8 : 0xbfd9b766;
        }
        for (int y = sea; y < h; y++) for (int x = 0; x < w; x++) {
            int d = y - sea;
            dot(x, y, d == 0 ? 0x8296d6 : d < 5 + dith(x, y) * 4 ? 0x2f429f : d < 12 + dith(x, y) * 5 ? 0x243592 : 0x1b2878);
            if (on && x > lx + 14 && d > 0 && (d * 3 + x) % 9 < 3 && hash(x >> 2, y, 6) > 0.72) dot(x, y, 0xd9b766);
            else if (d > 2 && hash(x >> 2, y, 6) > 0.95) dot(x, y, 0x6f83d4);
        }
        for (int x = lx - 14; x < lx + 32; x++) {
            double t = (x - lx - 9) / 23.0, top = sea + 2 - Math.sqrt(Math.max(0, 1 - t * t)) * 8 + (noise(x / 3.0, 2, 2) - 0.5) * 4;
            for (int y = (int) Math.floor(top); y < sea + 4 + noise(x / 4.0, 1, 4) * 3; y++) dot(x, y, y < top + 1 ? 0xaebbec : y < top + 4 ? 0x7489d8 : 0x4a5fbc);
        }
        sprite(on ? PageArt.LIGHT : PageArt.LIGHT_OUT, lx, sea - 36, "");
        if (fog) for (int k = 0; k < 9; k++) {
            double cx = w * (0.42 + k * 0.075), cy = sea - 13 + hash(k, 2, 7) * 9, r = 5 + hash(k, 3, 7) * 4;
            for (int y = (int) Math.floor(cy - r); y < cy + r * 0.6; y++) for (int x = (int) Math.floor(cx - r * 1.6); x < cx + r * 1.6; x++) {
                double u = (x - cx) / (r * 1.6), v = (y - cy) / r;
                if (u * u + v * v > 1) continue;
                double lit = -u * 0.4 - v + (dith(x, y) - 0.5) * 0.3;
                dot(x, y, lit > 0.5 ? 0x6f83d4 : lit > 0 ? 0x5468b8 : 0x3d50a8);
            }
        }
    }
}
