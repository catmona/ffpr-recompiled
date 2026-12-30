package org.ffpr.android;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;

/**
 * The colours for the windows of the games and our own pictures of the gamepad's buttons, for runtime/src/looks.c. No Android in it, so
 * that it runs on a PC. All of it is drawn here, in the blue of the games' windows, and {@link #tinted} gives it the colour of the look, as
 * looks.c does with the game's own windows.
 */
final class Looks {
    static final String PREF_LOOK = "menu_look", PREF_BUTTONS = "menu_buttons";
    /** What is kept in the settings; the first one is the game's own blue. */
    static final String[] IDS = {"", "graphite", "wine", "forest", "violet", "copper"};
    private static final int[] TINTS = {0, 0x5C6270, 0x961C34, 0x166838, 0x7A2CAA, 0x8C4E1C};
    private static final int BLOCK = 3;

    static int index(String id) { return Math.max(0, Arrays.asList(IDS).indexOf(id)); }
    /** 0: the game's blue. */
    static int tint(String id) { return TINTS[index(id)]; }
    /** For looks.c: the colour as six digits, or null to leave the windows alone. */
    static String colour(String id) { int i = index(id); return i == 0 ? null : String.format(Locale.ROOT, "%06x", TINTS[i]); }

    /** A pixel in another colour: what it has more of blue than of red and green takes the tint, the greys stay. 0 = the game's blue. */
    static int tinted(int argb, int tint, boolean light) {
        int r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255, m = Math.max(r, g), c = b - m;
        if (tint == 0 || c <= 0) return argb;
        int k = Math.min(48, c), y = (r + g) / 2, dark = light ? 240 : 240 - 2 * k;
        return argb & 0xFF000000 | mix(r, y, k, dark, c, tint >> 16 & 255) << 16 | mix(g, y, k, dark, c, tint >> 8 & 255) << 8 | mix(m, y, k, dark, c, tint & 255);
    }
    private static int mix(int v, int y, int k, int dark, int c, int t) { return Math.min(255, (v * (48 - k) + y * k) / 48 * dark / 240 + (c * t + 127) / 255); }

    /** ARGB, from the top. */
    static final class Picture {
        final int w, h;
        final int[] px;
        Picture(int w, int h) { this.w = w; this.h = h; px = new int[w * h]; }
        void set(int x, int y, int argb) { if (x >= 0 && y >= 0 && x < w && y < h) px[y * w + x] = argb; }
        void box(int x, int y, int bw, int bh, int argb) { for (int j = 0; j < bh; j++) for (int i = 0; i < bw; i++) set(x + i, y + j, argb); }
        void put(Picture p, int x, int y) { for (int j = 0; j < p.h; j++) for (int i = 0; i < p.w; i++) if (p.px[j * p.w + i] >>> 24 != 0) set(x + i, y + j, p.px[j * p.w + i]); }
        void tint(int tint) { for (int i = 0; i < px.length; i++) px[i] = tinted(px[i], tint, false); }
    }

    private static final int EDGE = 0xFF10121C, RIM = 0xFFD6DEE4, RIM_LOW = 0xFF8C96A2, INK = 0xFFFFFFFF, SHADE = 0xFF0A0A3C, DOWN = 0xFF1A1A78;
    private static final String[][] GLYPHS = {
        {"A", ".####.", "##..##", "##..##", "######", "##..##", "##..##", "##..##", "##..##"},
        {"B", "#####.", "##..##", "##..##", "#####.", "##..##", "##..##", "##..##", "#####."},
        {"X", "##..##", "##..##", ".####.", "..##..", "..##..", ".####.", "##..##", "##..##"},
        {"Y", "##..##", "##..##", "##..##", ".####.", "..##..", "..##..", "..##..", "..##.."},
        {"L", "##...", "##...", "##...", "##...", "##...", "##...", "##...", "#####"},
        {"R", "#####.", "##..##", "##..##", "#####.", "####..", "##.##.", "##..##", "##..##"},
        {"2", "####.", "...##", "...##", ".###.", "##...", "##...", "##...", "#####"},
        {"+", "...##...", "...##...", "...##...", "########", "########", "...##...", "...##...", "...##..."},
    };
    private static String[] glyph(char c) { for (String[] g : GLYPHS) if (g[0].charAt(0) == c) return Arrays.copyOfRange(g, 1, g.length); throw new IllegalArgumentException("" + c); }
    /** The text in the middle of the picture, with its shadow. */
    private static void write(Picture p, String text, int y) {
        int w = text.length() - 1;
        for (char c : text.toCharArray()) w += glyph(c)[0].length();
        for (int pass = 0; pass < 2; pass++) {
            int x = (p.w - w) / 2;
            for (char c : text.toCharArray()) {
                String[] g = glyph(c);
                for (int j = 0; j < g.length; j++) for (int i = 0; i < g[j].length(); i++) if (g[j].charAt(i) == '#') p.set(x + i + 1 - pass, y + j + 1 - pass, pass == 0 ? SHADE : INK);
                x += g[0].length() + 1;
            }
        }
    }
    /** The blue of a face, lighter at the top, like the windows. */
    private static int face(int y, int h) { int k = h < 2 ? 0 : 255 * y / (h - 1); return 0xFF000000 | (84 * (255 - k) + 8 * k) / 255 * 0x010100 | (232 * (255 - k) + 124 * k) / 255; }
    /** Fills a shape: the outside is dark, then comes a light rim, then the face. */
    private static Picture shape(boolean[][] in) {
        int h = in.length, w = in[0].length;
        Picture p = new Picture(w, h);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int d = in[y][x] ? 3 : 0;
            for (int j = -2; j <= 2; j++) for (int i = -2; i <= 2; i++) {
                boolean out = y + j < 0 || x + i < 0 || y + j >= h || x + i >= w || !in[y + j][x + i];
                if (out && Math.abs(i) + Math.abs(j) < 3) d = Math.min(d, Math.abs(i) + Math.abs(j));
            }
            if (d > 0) p.set(x, y, d == 1 ? EDGE : d == 2 ? y > h * 2 / 3 ? RIM_LOW : RIM : face(y - 2, h - 4));
        }
        return p;
    }
    private static Picture round() {
        boolean[][] in = new boolean[18][18];
        for (int y = 0; y < 18; y++) for (int x = 0; x < 18; x++) in[y][x] = (2 * x - 17) * (2 * x - 17) + (2 * y - 17) * (2 * y - 17) <= 330;
        return shape(in);
    }
    /** A bar with round corners, cut: how much; the outer upper one is cut more. */
    private static Picture bar(int w, int h, boolean left, int big) {
        boolean[][] in = new boolean[h][w];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int near = left ? x : w - 1 - x, far = w - 1 - near;
            in[y][x] = near + y >= big && far + y >= 2 && near + h - 1 - y >= 2 && far + h - 1 - y >= 2;
        }
        return shape(in);
    }
    private static Picture cross() {
        boolean[][] in = new boolean[19][19];
        for (int y = 0; y < 19; y++) for (int x = 0; x < 19; x++) in[y][x] = x >= 6 && x < 13 || y >= 6 && y < 13;
        return shape(in);
    }

    /** The pictures that take the place of the game's, by the names and the sizes that they have there. */
    static final String[] BUTTONS = {"A", "B", "X", "Y", "LB", "RB", "LT", "RT", "L3", "R3", "Menu", "Tenkey", "up", "down", "l", "r"};
    static String name(String button) {
        switch (button) {
            case "Tenkey": return "Tenkeybutton01";
            case "up": case "down": case "l": case "r": return "Tenkeybutton_" + button;
            default: return button + "button01";
        }
    }
    /** One block is one pixel. */
    static Picture button(String button) {
        Picture p;
        switch (button) {
            case "A": case "B": case "X": case "Y": p = round(); write(p, button, 5); return p;
            case "Menu": p = round(); write(p, "+", 5); return p;
            case "LB": case "RB": p = bar(22, 16, button.charAt(0) == 'L', 6); write(p, button.substring(0, 1), 4); return p;
            case "LT": case "RT": p = bar(20, 18, button.charAt(0) == 'L', 7); write(p, button.charAt(0) + "2", 5); return p;
            case "L3": case "R3":
                p = round();
                for (int y = 0; y < 18; y++) for (int x = 0; x < 18; x++) { int d = (2 * x - 17) * (2 * x - 17) + (2 * y - 17) * (2 * y - 17); if (d > 128 && d <= 180) p.set(x, y, DOWN); }
                write(p, button.substring(0, 1), 5);
                return p;
            case "Tenkey": p = cross(); p.box(8, 8, 3, 3, DOWN); return p;
            default:
                p = new Picture(19, 19);
                for (int i = 0; i < 3; i++) for (int j = -i; j <= i; j++) {
                    int a = 3 + i, b = 9 + j;
                    if (button.equals("up")) p.set(b, a, INK); else if (button.equals("down")) p.set(b, 18 - a, INK);
                    else if (button.equals("l")) p.set(a, b, INK); else p.set(18 - a, b, INK);
                }
                return p;
        }
    }
    /** As the game has it: three pixels for each block, on an empty ground of the size of the game's picture. */
    static Picture whole(String button, int tint) {
        boolean wide = button.length() == 2 && button.charAt(1) != '3';
        int w = wide ? button.equals("RT") ? 69 : 71 : button.length() < 2 && Character.isUpperCase(button.charAt(0)) || button.equals("Menu") || button.endsWith("3") ? 66 : 69, h = wide ? 64 : w;
        Picture small = button(button), p = new Picture(w, h);
        small.tint(tint);
        int x = (w - small.w * BLOCK) / 2, y = (h - small.h * BLOCK) / 2;
        for (int j = 0; j < small.h; j++) for (int i = 0; i < small.w; i++) if (small.px[j * small.w + i] != 0) p.box(x + i * BLOCK, y + j * BLOCK, BLOCK, BLOCK, small.px[j * small.w + i]);
        return p;
    }
    /** For looks.c: for each picture its name (32 bytes), its width and height, and its pixels as bytes R, G, B, A, the lowest row first. */
    static byte[] buttons(String id) {
        int tint = TINTS[index(id)], n = 0;
        Picture[] all = new Picture[BUTTONS.length];
        for (int i = 0; i < all.length; i++) { all[i] = whole(BUTTONS[i], tint); n += 40 + 4 * all[i].px.length; }
        ByteBuffer b = ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < all.length; i++) {
            Picture p = all[i];
            b.put(Arrays.copyOf(name(BUTTONS[i]).getBytes(StandardCharsets.US_ASCII), 32)).putInt(p.w).putInt(p.h);
            for (int y = p.h - 1; y >= 0; y--) for (int x = 0; x < p.w; x++) { int c = p.px[y * p.w + x]; b.put((byte) (c >> 16)).put((byte) (c >> 8)).put((byte) c).put((byte) (c >>> 24)); }
        }
        return b.array();
    }
    /** Leaves them in a file; false = without them. */
    static boolean write(File to, String id) {
        try (FileOutputStream f = new FileOutputStream(to)) { f.write(buttons(id)); return true; } catch (IOException e) { return false; }
    }

    private static final int[] LINES = {34, 26, 30};
    /** A small example, one pixel for each block: a window with three lines, the second one chosen, and four buttons, if they are ours. */
    static Picture example(String id, boolean buttons) {
        int w = 148, h = 44, tint = TINTS[index(id)];
        Picture p = new Picture(w, h);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int d = Math.min(Math.min(x, y), Math.min(w - 1 - x, h - 1 - y));
            boolean corner = Math.min(x, w - 1 - x) + Math.min(y, h - 1 - y) < 2;
            if (corner) continue;
            p.set(x, y, d == 0 ? EDGE : d == 1 ? RIM : d == 2 ? RIM_LOW : d == 3 ? tinted(0xFF182354, tint, false) : tinted(face(y - 4, h - 8), tint, false));
        }
        int chosen = p.px[22 * w + 6], lit = tinted(0xFF2C54FF, tint, true);
        p.box(6, 17, 46, 10, 0xFF000000 | ((chosen >> 16 & 255) + (lit >> 16 & 255)) / 2 << 16 | ((chosen >> 8 & 255) + (lit >> 8 & 255)) / 2 << 8 | ((chosen & 255) + (lit & 255)) / 2);
        for (int i = 0; i < 3; i++) {
            p.box(12, 10 + 11 * i, LINES[i], 3, SHADE);
            for (int x = 0; x < LINES[i]; x++) if (x % 7 != 5) p.box(11 + x, 9 + 11 * i, 1, 3, INK);
        }
        if (buttons) for (int i = 0; i < 4; i++) {
            Picture b = button(new String[] {"A", "B", "LB", "Menu"}[i]);
            b.tint(tint);
            p.put(b, new int[] {62, 81, 100, 123}[i], (h - b.h) / 2);
        }
        return p;
    }

    private Looks() { }
}
