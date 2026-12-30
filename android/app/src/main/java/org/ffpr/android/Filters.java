package org.ffpr.android;

import java.util.Arrays;

/**
 * The filters for the game's picture: which one is chosen, and the same sums as in gfx/dxvk/hp_filter_*.frag for the example on the page of
 * the extras. No Android in it, so that it runs on a PC, where a test holds the two against each other.
 */
final class Filters {
    static final String PREF_FILTER = "picture_filter";
    /** What is kept in the settings, and the names of the shaders; the first one is none. */
    static final String[] IDS = {"", "tv", "lcd"};

    private static final float LINE = 0.5f, MASK = 0.08f, SEAM = 0.3f;

    static int index(String id) { return Math.max(0, Arrays.asList(IDS).indexOf(id)); }
    /** For W64_FILTER, or null to leave the picture alone. */
    static String env(String id) { int i = index(id); return i == 0 ? null : IDS[i]; }
    /** How many rows of a screen one line takes. */
    static int rows(float high) { return Math.max(2, Math.round(high / 360)); }

    /** The last pixel of n gives light to the others. */
    private static float dark(int at, int n, float much) { return (float) -Math.cos(2 * Math.PI * (at % n + 1) / n) * (n == 3 ? much : 0.6f * much); }

    /** A picture of w pixels in a row as it looks on the screen; rows: see above. */
    static int[] on(String id, int[] px, int w, int rows) {
        if (index(id) == 0) return px;
        boolean tv = id.equals("tv");
        int[] to = new int[px.length];
        float[] light = new float[3];
        for (int i = 0; i < px.length; i++) {
            int x = i % w, y = i / w, left = px[tv && x > 0 ? i - 1 : i], right = px[tv && x < w - 1 ? i + 1 : i];
            float most = 0;
            for (int c = 0, s = 16; c < 3; c++, s -= 8) {
                float v = ((left >> s & 255) + 6 * (px[i] >> s & 255) + (right >> s & 255)) / 2040f;
                light[c] = v * v;
                most = Math.max(most, light[c]);
            }
            float room = 1 - most * most, line = dark(y, rows, tv ? LINE : SEAM), seam = tv ? 0 : dark(x, rows, SEAM);
            int out = 0xFF;
            for (int c = 0; c < 3; c++) {
                float mask = tv ? MASK * (x % 3 == c ? 2 : -1) : seam;
                out = out << 8 | Math.round(255 * (float) Math.sqrt(Math.min(1, light[c] * (1 + room * line) * (1 + room * mask))));
            }
            to[i] = out;
        }
        return to;
    }

    private Filters() { }
}
