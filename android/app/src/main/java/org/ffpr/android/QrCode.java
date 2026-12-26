package org.ffpr.android;

import java.nio.charset.StandardCharsets;

/** A QR code (ISO 18004) of up to 106 bytes: versions 1 to 6, error correction M, bytes. */
final class QrCode {
    /** By version: blocks, bytes of data in each, bytes of correction in each. */
    private static final int[][] SIZES = { { 1, 16, 10 }, { 1, 28, 16 }, { 1, 44, 26 }, { 2, 32, 18 }, { 2, 43, 24 }, { 4, 27, 16 } };

    final int size;
    final boolean[][] dark;         // [y][x]
    private final boolean[][] fixed;

    QrCode(String text) {
        byte[] t = text.getBytes(StandardCharsets.UTF_8);
        int v = 0;
        while (v < SIZES.length && SIZES[v][0] * SIZES[v][1] < t.length + 2) v++;
        if (v == SIZES.length) throw new IllegalArgumentException("too long: " + t.length);
        size = 21 + 4 * v;
        dark = new boolean[size][size];
        fixed = new boolean[size][size];
        frame(v);
        place(codewords(t, SIZES[v]));
        int best = 0, least = Integer.MAX_VALUE;
        for (int m = 0; m < 8; m++) {
            mask(m); format(m);
            int p = penalty();
            if (p < least) { least = p; best = m; }
            mask(m);                // (twice is not at all)
        }
        mask(best); format(best);
    }

    private static byte[] codewords(byte[] t, int[] s) {
        int blocks = s[0], n = s[1], ec = s[2];
        byte[] d = new byte[blocks * n], out = new byte[blocks * (n + ec)];
        // 0100, the length in 8 bits, the text, 0000: everything half a byte off
        d[0] = (byte) (0x40 | t.length >> 4);
        d[1] = (byte) (t.length << 4);
        for (int i = 0; i < t.length; i++) { d[i + 1] = (byte) (d[i + 1] | (t[i] & 0xFF) >> 4); d[i + 2] = (byte) (t[i] << 4); }
        for (int i = t.length + 2, k = 0; i < d.length; i++, k++) d[i] = (byte) (k % 2 == 0 ? 0xEC : 0x11);
        for (int b = 0; b < blocks; b++) {
            byte[] r = correction(d, b * n, n, ec);
            for (int i = 0; i < n; i++) out[i * blocks + b] = d[b * n + i];
            for (int i = 0; i < ec; i++) out[(n + i) * blocks + b] = r[i];
        }
        return out;
    }

    private static int times(int a, int b) {
        int r = 0;
        for (; b != 0; b >>= 1, a = a << 1 ^ ((a & 0x80) != 0 ? 0x11D : 0)) if ((b & 1) != 0) r ^= a;
        return r;
    }
    /** Reed-Solomon: the rest of dividing the data by (x - 1)(x - 2)(x - 4)... */
    private static byte[] correction(byte[] d, int from, int n, int ec) {
        int[] g = new int[ec + 1], r = new int[ec];
        g[0] = 1;
        for (int i = 0, a = 1; i < ec; i++, a = times(a, 2)) for (int k = i + 1; k > 0; k--) g[k] ^= times(g[k - 1], a);
        for (int i = 0; i < n; i++) {
            int f = d[from + i] & 0xFF ^ r[0];
            System.arraycopy(r, 1, r, 0, ec - 1);
            r[ec - 1] = 0;
            for (int k = 0; k < ec; k++) r[k] ^= times(g[k + 1], f);
        }
        byte[] out = new byte[ec];
        for (int i = 0; i < ec; i++) out[i] = (byte) r[i];
        return out;
    }

    private void set(int x, int y, boolean on) { dark[y][x] = on; fixed[y][x] = true; }

    /** What every code of this size has. */
    private void frame(int v) {
        for (int i = 0; i < size; i++) { set(i, 6, i % 2 == 0); set(6, i, i % 2 == 0); }
        int[][] corners = { { 3, 3 }, { size - 4, 3 }, { 3, size - 4 } };
        for (int[] c : corners) for (int dy = -4; dy <= 4; dy++) for (int dx = -4; dx <= 4; dx++) {
            int x = c[0] + dx, y = c[1] + dy, ring = Math.max(Math.abs(dx), Math.abs(dy));
            if (x >= 0 && y >= 0 && x < size && y < size) set(x, y, ring != 2 && ring != 4);
        }
        if (v > 0) for (int dy = -2; dy <= 2; dy++) for (int dx = -2; dx <= 2; dx++) set(size - 7 + dx, size - 7 + dy, Math.max(Math.abs(dx), Math.abs(dy)) != 1);
        format(0);
    }

    /** Which correction and mask, twice, around the corners. */
    private void format(int mask) {
        int r = mask;               // (M is 00)
        for (int i = 0; i < 10; i++) r = r << 1 ^ (r >> 9) * 0x537;
        int bits = (mask << 10 | r) ^ 0x5412;
        for (int i = 0; i < 15; i++) {
            boolean on = (bits >> i & 1) != 0;
            if (i < 6) set(8, i, on); else if (i < 8) set(8, i + 1, on); else if (i == 8) set(7, 8, on); else set(14 - i, 8, on);
            if (i < 8) set(size - 1 - i, 8, on); else set(8, size - 15 + i, on);
        }
        set(8, size - 8, true);
    }

    private void place(byte[] d) {
        int i = 0;
        for (int right = size - 1; right > 0; right -= 2) {
            if (right == 6) right = 5;
            for (int k = 0; k < size; k++) for (int x = right; x > right - 2; x--) {
                int y = (right + 1 & 2) == 0 ? size - 1 - k : k;
                if (fixed[y][x]) continue;
                if (i < d.length * 8) dark[y][x] = (d[i >> 3] >> 7 - (i & 7) & 1) != 0;
                i++;
            }
        }
    }

    private void mask(int m) {
        for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) if (!fixed[y][x]) {
            boolean f;
            switch (m) {
                case 0: f = (x + y) % 2 == 0; break;
                case 1: f = y % 2 == 0; break;
                case 2: f = x % 3 == 0; break;
                case 3: f = (x + y) % 3 == 0; break;
                case 4: f = (x / 3 + y / 2) % 2 == 0; break;
                case 5: f = x * y % 2 + x * y % 3 == 0; break;
                case 6: f = (x * y % 2 + x * y % 3) % 2 == 0; break;
                default: f = ((x + y) % 2 + x * y % 3) % 2 == 0;
            }
            dark[y][x] ^= f;
        }
    }

    /** How hard it is to read, as the standard counts it: long runs, blocks, things like a corner, too dark or too light. */
    private int penalty() {
        int p = 0, on = 0;
        for (int turn = 0; turn < 2; turn++) for (int a = 0; a < size; a++) {
            int run = 0, last = 0;      // (last: the last 11, light ones before the first)
            for (int b = 0; b < size; b++) {
                boolean d = turn == 0 ? dark[a][b] : dark[b][a], before = b > 0 && (turn == 0 ? dark[a][b - 1] : dark[b - 1][a]);
                run = b > 0 && d == before ? run + 1 : 1;
                if (run == 5) p += 3; else if (run > 5) p++;
                last = (last << 1 | (d ? 1 : 0)) & 0x7FF;
                if (b >= 10 && (last == 0x5D0 || last == 0x05D)) p += 40;
                if (turn == 0 && d) on++;
                if (turn == 0 && a > 0 && b > 0 && d == before && dark[a - 1][b] == d && dark[a - 1][b - 1] == d) p += 3;
            }
        }
        return p + Math.abs(on * 20 - size * size * 10) / (size * size) * 10;
    }
}
