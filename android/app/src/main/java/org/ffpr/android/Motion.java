package org.ffpr.android;

import android.animation.ValueAnimator;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.view.animation.AnimationUtils;

/**
 * The movements of the second screen. There are two: what is new appears, and what is there already glides to where it
 * belongs. Each one answers something that has happened, and ends by itself. Nothing is made while they run.
 */
final class Motion {
    /** In thousandths of a second: LEAVE is how long the games take to darken their own screen at a door, LATE how long a picture may keep one waiting. */
    static final int APPEAR = 150, GLIDE = 200, MAP = 350, LEAVE = 400, LATE = 1500;
    /** The party's next step: a little longer than from one word of the game to the next, so that it walks evenly and does not stop between them. */
    static final int STEP = 120;
    /** How long the line at the top says that a goal is reached: to be read once. */
    static final int REACHED = 2800;
    /** The picture of the mist: its side, and how far from its middle, as a part of the way to the edge, it is clear everywhere. */
    static final int SIDE = 256;
    static final float CLEAR = 0.45f;

    private Motion() { }

    static long now() { return AnimationUtils.currentAnimationTimeMillis(); }

    /** How far a movement of that length has come since then, from 0 to 1 (since 0 = there is none): fast first, then slower. */
    static float part(long since, int length) {
        float t = 1 - even(since, length);
        return 1 - t * t * t;
    }
    /** The same, slow at both ends: for something as large as the map. */
    static float gently(long since, int length) {
        float t = even(since, length);
        return t * t * (3 - 2 * t);
    }
    /** (When the player has removed the animations in the settings of Android, every movement is at its end from its start.) */
    private static float even(long since, int length) { return since == 0 || !ValueAnimator.areAnimatorsEnabled() ? 1 : Math.max(0, Math.min(1, (now() - since) / (float) length)); }

    static int mix(int a, int b, float k) {
        float i = 1 - k;
        return Color.argb(Math.round(Color.alpha(a) * i + Color.alpha(b) * k), Math.round(Color.red(a) * i + Color.red(b) * k), Math.round(Color.green(a) * i + Color.green(b) * k), Math.round(Color.blue(a) * i + Color.blue(b) * k));
    }
    static int faded(int color, float much) { return Color.argb(Math.round(Color.alpha(color) * much), Color.red(color), Color.green(color), Color.blue(color)); }

    /** A value on its way to where it belongs. */
    static class Glide {
        private float from, to;
        private long since;
        private int length;
        private Object whose;

        /** The same for what can change hands: it glides as long as it is of the same one, and of another one it is there at once. */
        void of(Object who, float v, int ms) {
            if (who.equals(whose)) { to(v, ms); return; }
            whose = who;
            set(v);
        }
        void forget() { whose = null; }
        void set(float v) { from = to = v; since = 0; }
        void to(float v, int ms) {
            if (v == to) return;
            from = at();
            to = v;
            since = now();
            length = ms;
        }
        float at() {
            float p = way(since, length);
            return p >= 1 ? to : from + (to - from) * p;
        }
        boolean moving() { return way(since, length) < 1; }
        float way(long since, int length) { return part(since, length); }
    }
    /** The same, as fast at its end as at its start: for what goes on. */
    static final class Walk extends Glide {
        @Override float way(long since, int length) { return even(since, length); }
    }

    /** What is seen through the mist: all in the middle, nothing at the edge, and clouds between them. */
    static Bitmap mist() {
        int[] px = new int[SIDE * SIDE];
        for (int y = 1; y < SIDE - 1; y++) for (int x = 1; x < SIDE - 1; x++) {
            float dx = (x + 0.5f) * 2 / SIDE - 1, dy = (y + 0.5f) * 2 / SIDE - 1, r = (float) Math.sqrt(dx * dx + dy * dy);
            float cloud = 0.6f * cloud(x * 7f / SIDE, y * 7f / SIDE) + 0.4f * cloud(x * 15f / SIDE + 9, y * 15f / SIDE + 4);
            float v = Math.max(0, Math.min(1, (0.93f - r - (cloud - 0.5f) * 0.3f) / 0.31f)) * Math.min(1, Math.max(0, 1 - r) / 0.05f);
            px[y * SIDE + x] = Math.round(255 * v * v * (3 - 2 * v)) << 24;
        }
        return Bitmap.createBitmap(px, SIDE, SIDE, Bitmap.Config.ARGB_8888);
    }
    private static float cloud(float x, float y) {
        int i = (int) x, j = (int) y;
        float a = x - i, b = y - j;
        a = a * a * (3 - 2 * a);
        b = b * b * (3 - 2 * b);
        return (dot(i, j) * (1 - a) + dot(i + 1, j) * a) * (1 - b) + (dot(i, j + 1) * (1 - a) + dot(i + 1, j + 1) * a) * b;
    }
    private static float dot(int i, int j) {
        int h = i * 374761393 + j * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xffff) / 65535f;
    }
}
