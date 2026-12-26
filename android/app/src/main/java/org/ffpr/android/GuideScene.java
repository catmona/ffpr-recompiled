package org.ffpr.android;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

/** The inside of a place of each kind, drawn here in squares, dark on the window: behind the headline one even tone, below it the room with the chests on its floor. It shows
 *  the kind of the place and nothing of this one place: the party sees that much. */
final class GuideScene {
    private static final int Q = 8;                         // a square
    private static final int NIGHT = 0x060930, PALE = 0xaebbec, GLOW = 0x4670d6;
    private static final Paint fill = new Paint(), still = new Paint();
    private static Bitmap made;
    private static String of = "";

    private final Canvas c;
    /** In squares: the picture, where the room begins below the headline, and its floor. */
    private final int wide, high, top, ground;
    /** How much of its full size there is room for. */
    private final float u;

    private GuideScene(Bitmap to, int top, int ground) {
        c = new Canvas(to);
        wide = to.getWidth();
        high = to.getHeight();
        this.top = top;
        this.ground = ground;
        u = Math.max(0.5f, Math.min(1, (ground - top) / 38f));
    }

    /** On a page of w and h: the headline ends at roof, the chests stand on floor. */
    static void draw(Canvas c, int look, float w, float h, float roof, float floor) {
        int wide = (int) Math.ceil(w / Q), high = (int) Math.ceil(h / Q), top = Math.round(roof / Q), ground = Math.round(floor / Q);
        String now = look + " " + wide + " " + high + " " + top + " " + ground;
        if (!now.equals(of)) {
            made = Bitmap.createBitmap(wide, high, Bitmap.Config.ARGB_8888);
            new GuideScene(made, top, ground).room(look);
            of = now;
        }
        still.setFilterBitmap(false);
        c.drawBitmap(made, null, new RectF(0, 0, wide * Q, high * Q), still);
    }
    private void room(int look) {
        switch (look) {
        case 1: town(); break;
        case 2: castle(); break;
        case 3: cave(); break;
        case 4: tower(); break;
        case 5: falls(); break;
        case 6: shrine(); break;
        case 7: ship(); break;
        case 8: forest(); break;
        default: floor(0);                                  // (of no kind that is known: a floor, and nothing that may be wrong)
        }
    }

    private void part(float x, float y, float w, float h, int color, int strength) {
        if (h <= 0 || w <= 0) return;
        fill.setColor(color | strength << 24);
        c.drawRect(x, y, x + w, y + h, fill);
    }
    private int n(float squares) { return Math.max(1, Math.round(squares * u)); }
    private static double rough(int x, double seed) { return Math.sin(x * 0.21 + seed) * 1.9 + Math.sin(x * 0.53 + seed * 2.3) * 1.3 + Math.sin(x * 1.37 + seed * 0.7) * 0.8; }
    /** How far the longest of the spikes {middle, length, half width} reaches at x. */
    private double spike(float[][] spikes, int x) {
        double to = 0;
        for (float[] i : spikes) to = Math.max(to, u * i[1] * Math.pow(Math.max(0, 1 - Math.abs(x - i[0]) / (2.4 * i[2] * Math.max(u, 0.6f))), 1.12));
        return to;
    }
    /** An arch around x, its foot on the ground: half as wide as it says, so high. */
    private void arch(float x, float half, float tall, int color, int strength, int edge) {
        for (int i = (int) Math.ceil(x - half); i < x + half; i++) {
            double out = (i + 0.5 - x) / half;
            int from = (int) Math.round(ground - tall * Math.sqrt(Math.max(0, 1 - out * out)));
            part(i, from, 1, ground - from, color, strength);
            if (edge > 0) part(i, from, 1, 1, PALE, edge);
        }
    }
    /** The ceiling, in the one tone that the headline stands on. */
    private void ceiling(int strength) {
        part(0, 0, wide, top, NIGHT, strength);
        part(0, top, wide, 1, PALE, 48);
        part(0, top + 1, wide, 2, NIGHT, strength + 15);
    }
    /** joint: the slabs of the floor are so long, 0: none. */
    private void floor(int joint) {
        part(0, ground, wide, high - ground, NIGHT, 118);
        for (int i = 0; i < 3; i++) {
            int y = ground + 7 * i;
            part(0, y, wide, 1, PALE, i == 0 ? 44 : 24 - 6 * i);
            if (joint > 0) for (int x = i % 2 * joint / 2 + 3; x < wide; x += joint) part(x, y + 1, 1, 6, PALE, 16 - 4 * i);
        }
    }
    private void stars(int[][] at) {
        for (int[] i : at) if (top + 2 + i[1] * u < ground - 8) part(i[0], top + 2 + Math.round(i[1] * u), 1, 1, PALE, i[0] % 3 == 0 ? 150 : 100);
    }

    private void town() {
        stars(new int[][] { { 9, 3 }, { 21, 11 }, { 38, 1 }, { 52, 8 }, { 67, 3 }, { 83, 12 }, { 97, 2 }, { 111, 9 }, { 126, 4 }, { 141, 1 }, { 148, 12 } });
        int step = n(44);
        for (int k = 0, x = -n(15); x < wide; k++, x += step) {      // the houses, each other one turned to the street
            boolean side = k % 2 == 0;
            int w = side ? n(34) : n(24), walls = Math.min(n(side ? 17 : 20), ground - top - 8), roof = n(side ? 9 : 12), eave = ground - walls, mid = x + w / 2;
            part(x, eave, w, walls, NIGHT, 84);
            for (int i = 0; i < roof; i++) {
                int in = side ? i * n(5) / roof : Math.round((w / 2f + 1) * i / roof);
                part(x - 1 + in, eave - 1 - i, w + 2 - 2 * in, 1, NIGHT, 122);
                part(x - 1 + in, eave - 1 - i, 1, 1, PALE, 58);
                part(x + w - in, eave - 1 - i, 1, 1, PALE, 30);
            }
            part(x - 1, eave, w + 2, 1, PALE, 34);
            if (side) {
                part(x - 1 + n(5), eave - roof - 1, w + 2 - 2 * n(5), 1, PALE, 58);
                part(x + w - n(11), eave - roof - n(5), n(4), n(5), NIGHT, 122);
                part(x + w - n(11), eave - roof - n(5), n(4), 1, PALE, 50);
            }
            int pane = Math.max(2, n(4)), sill = eave + n(3);
            for (int i = 0; i < (side ? 3 : 1); i++) {
                int at = side ? x + n(4) + i * n(11) : mid - pane / 2;
                if (side && i == 1) { part(at - 1, ground - n(9), n(6), n(9), NIGHT, 90); part(at - 1, ground - n(9), n(6), 1, PALE, 44); continue; }
                part(at, sill, pane, pane, GLOW, 120);
                part(at, sill, pane, 1, PALE, 70);
                if (pane > 2) part(at + pane / 2, sill, 1, pane, NIGHT, 90);
            }
        }
        floor(9);
    }

    private void castle() {
        ceiling(105);
        int step = n(38);
        for (int x = n(2), k = 0; x < wide; x += step, k++) {
            int tall = ground - top - 3 - n(5), at = x + n(12), w = n(12);
            for (int i = 0; i < w; i++) {                   // a window up to the ceiling, with the night behind it
                double out = (i + 0.5 - w / 2.0) / (w / 2.0);
                int from = top + n(6) + (int) Math.round(n(8) * (1 - Math.sqrt(1 - out * out)));
                part(at + i, from, 1, top + 3 + tall - n(6) - from, GLOW, 62);
                part(at + i, from, 1, 1, PALE, 66);
            }
            part(at + w / 2 - 0.5f, top + n(6), 1, tall - n(9), NIGHT, 110);
            for (int i = 1; i < 3; i++) part(at, top + n(6) + i * n(8), w, 1, NIGHT, 110);
            part(at - 1, top + 3 + tall - n(6), w + 2, 1, PALE, 50);
            int pole = x + n(30);                           // and between two of them a banner
            if (pole > wide) continue;
            part(pole - 1, top + n(5), n(8) + 2, 1, PALE, 70);
            for (int i = 0; i < n(8); i++) {
                int point = Math.round(Math.abs(i + 0.5f - n(8) / 2f));
                part(pole + i, top + n(5) + 1, 1, n(17) - point, NIGHT, 110);
                part(pole + i, top + n(5) + n(17) - point, 1, 1, PALE, 40);
            }
            part(pole + n(3), top + n(5) + n(6), n(2), n(2), PALE, 60);
        }
        part(0, ground - n(4), wide, n(4), NIGHT, 70);
        part(0, ground - n(4), wide, 1, PALE, 30);
        floor(15);
    }

    private void cave() {
        float[][] above = { { 24, 15, 1.7f }, { 69, 9, 1.2f }, { 96, 13, 1.6f }, { 103, 7, 1.1f }, { 121, 18, 2 }, { 140, 10, 1.4f } }, below = { { 63, 5, 1.8f }, { 68, 3, 1.3f }, { 90, 8, 2 }, { 131, 11, 2.2f }, { 137, 6, 1.5f }, { 147, 14, 2.6f } };
        for (int x = 0; x < wide; x++) {
            int roof = (int) Math.round(top + 1 + (rough(x, 1) * 0.6 + Math.max(0, 5 - x) * 1.6 + Math.max(0, x - wide + 6) * 1.6) * Math.max(0.6, u) + spike(above, x));
            part(x, 0, 1, roof, NIGHT, 118);
            part(x, roof, 1, 1, PALE, 40);
        }
        arch(110, 11 * u, 17 * u, NIGHT, 110, 52);          // a hollow in the wall, with some light in it
        arch(111, 7 * u, 11 * u, GLOW, 70, 0);
        for (int x = 0; x < wide; x++) {
            int soil = (int) Math.round(ground + rough(x, 9) * 0.3 - spike(below, x));
            part(x, soil, 1, high - soil, NIGHT, 125);
            part(x, soil, 1, 1, PALE, 46);
        }
    }

    private void tower() {
        ceiling(110);
        for (int y = top + 3, k = 0; y < ground; y += Math.max(3, n(5)), k++) {      // the round wall: its stones get narrower to the sides
            part(0, y, wide, 1, NIGHT, 46);
            for (int i = -7; i <= 7; i++) {
                double at = wide / 2.0 * (1 + Math.sin((i + k % 2 * 0.5) * 0.2));
                part((int) at, y, 1, Math.max(3, n(5)), NIGHT, 46);
            }
        }
        for (int i = 0; i < 9; i++) { part(i * 2, top + 3, 2, ground - top, NIGHT, 90 - 10 * i); part(wide - 2 - i * 2, top + 3, 2, ground - top, NIGHT, 90 - 10 * i); }
        int[] slits = { 33, 76, 119 };
        for (int x : slits) {
            part(x - 1, top + n(8), n(4) + 2, n(13), NIGHT, 110);
            part(x, top + n(9), n(4), n(11), GLOW, 84);
            part(x, top + n(9), n(4), 1, PALE, 70);
            part(x - 1, top + n(8) + n(13), n(4) + 2, 1, PALE, 50);
        }
        int steps = Math.max(5, Math.round((ground - top) / 2f)), run = Math.max(3, wide / steps);
        for (int i = 0; i * run < wide; i++) {              // the stairs along it, up and out of the picture
            int y = ground - 2 - i * Math.max(1, (ground - top - 2) / steps);
            if (y < top + 3) break;
            part(i * run, y, wide - i * run > run ? run : wide - i * run, 2, NIGHT, 128);
            part(i * run, y, run, 1, PALE, 56);
        }
        floor(19);
    }

    private void falls() {
        int from = Math.round(wide * 0.36f), to = Math.round(wide * 0.68f);
        for (int x = 0; x < wide; x++) {
            boolean water = x >= from && x < to;
            int roof = (int) Math.round(top + 1 + rough(x, 4) * 0.5);
            part(x, 0, 1, water ? top - 1 : roof, NIGHT, 104);
            if (water) {
                part(x, top - 1, 1, ground - top + 1, GLOW, 58 + (x * 7 % 5) * 9);
                part(x, top - 1, 1, 1, PALE, 90);
                int run = 5 + x * 13 % 9;
                for (int y = top + 1 + x * 31 % 11; y < ground - 3; y += run + 4 + x * 17 % 6) part(x, y, 1, Math.min(run, ground - 2 - y), PALE, x % 3 == 0 ? 74 : 34);
            } else {                                        // the rock beside it, in steps
                int out = x < from ? from - x : x - to + 1, step = Math.min(3, out / Math.max(2, n(9)));
                int edge = (int) Math.round(top + 1 + n(7) * step + rough(x, 6) * 0.5);
                part(x, roof, 1, Math.max(0, ground - roof), NIGHT, 40);
                part(x, edge, 1, ground - edge, NIGHT, 78);
                part(x, edge, 1, 1, PALE, 44);
            }
        }
        for (int x = from - n(5); x < to + n(5); x++) {     // the spray where it lands
            int up = 1 + (int) Math.round(Math.abs(rough(x, 2)) * 0.9 * Math.max(u, 0.6));
            part(x, ground - up, 1, up, PALE, 64);
        }
        part(0, ground, wide, high - ground, NIGHT, 118);
        part(0, ground, wide, 1, PALE, 44);
        for (int i = 0; i < 24; i++) part((i % 6 * 27 + i / 6 * 11 + i * i % 7) % wide, ground + 4 + i / 6 * 5 + i % 2 * 2, 7 + i * 5 % 9, 1, i % 3 == 0 ? PALE : GLOW, i % 3 == 0 ? 18 : 40);
    }

    private void shrine() {
        ceiling(105);
        for (int x = 2; x < wide; x += 4) part(x, top + 1, 2, 1, PALE, 26);
        part(0, top + 3, wide, 1, PALE, 26);
        stars(new int[][] { { 23, 7 }, { 26, 22 }, { 49, 12 }, { 53, 27 }, { 73, 8 }, { 78, 21 }, { 88, 5 }, { 98, 14 }, { 104, 25 }, { 127, 6 }, { 133, 21 } });
        int step = n(27), w = Math.max(4, n(8));
        for (int k = 0, x = n(4); x < wide; k++, x += step) {
            boolean broken = k % 7 == 3;                    // (nobody has looked after it for a long time)
            int from = broken ? ground - n(17) : top + 7, foot = ground - 3;
            if (broken) for (int i = 0; i < w; i++) part(x + i, from - new int[] { 3, 3, 2, 1, 0, 1, 2, 1 }[i * 8 / w], 1, 3, NIGHT, 105);
            else {
                part(x - 2, top + 4, w + 4, 2, NIGHT, 125);
                part(x - 2, top + 4, w + 4, 1, PALE, 36);
                part(x - 1, top + 6, w + 2, 1, NIGHT, 125);
            }
            if (broken) from += 3;
            part(x, from, w, foot - from, NIGHT, 105);
            for (int i = 0; i < w; i += 3) part(x + i, from, 1, foot - from, PALE, 24);
            part(x - 1, foot, w + 2, 3, NIGHT, 125);
            part(x - 1, foot, w + 2, 1, PALE, 36);
            if (broken) {                                   // what has fallen off
                part(x + w - 1 + n(2), ground - 2, n(5), 2, NIGHT, 140);
                part(x + w + n(9), ground - 1, n(3), 1, NIGHT, 140);
            }
        }
        floor(0);
    }

    private void ship() {
        ceiling(108);
        for (int y = top + 3 + n(9); y < ground; y += n(9)) part(0, y, wide, 1, NIGHT, 64);
        int step = n(38);
        for (int x = n(9), k = 0; x < wide + step; x += step, k++) {
            for (int y = top + 3; y < ground; y++) {        // a rib of the hull, bent to the keel
                double down = (y - top - 3) / (double) Math.max(1, ground - top - 3);
                float in = (float) Math.round(n(4) * (1 - down) * (1 - down));
                part(x - n(3) - in, y, n(5) + 2 * in, 1, NIGHT, 116);
                part(x - n(3) - in, y, 1, 1, PALE, 40);
            }
            int mid = x + step / 2, r = Math.max(4, n(7)), cy = top + 4 + r + n(2);
            for (int i = -r; i < r; i++) {                  // the sea through a round window
                double out = (i + 0.5) / r;
                int half = (int) Math.round(r * Math.sqrt(1 - out * out)), sea = cy + (int) Math.round(Math.sin((mid + i) * 0.7) * 0.6 + 1);
                part(mid + i, cy - half - 1, 1, 2 * half + 2, NIGHT, 130);
                part(mid + i, cy - half, 1, 2 * half, GLOW, 44);
                part(mid + i, Math.max(cy - half, sea), 1, Math.max(0, cy + half - Math.max(cy - half, sea)), GLOW, 96);
                if (half > 1) part(mid + i, sea, 1, 1, PALE, 60);
                part(mid + i, cy - half - 1, 1, 1, PALE, 66);
            }
        }
        floor(0);
        for (int y = ground, i = 0; i < 3; y += 7, i++) for (int x = 11 + i * 23 % 41; x < wide; x += 41) part(x, y + 1, 1, 6, PALE, 14);
    }

    private void forest() {
        int[][] trunks = { { 8, 9 }, { 33, 5 }, { 47, 11 }, { 72, 6 }, { 93, 8 }, { 112, 5 }, { 129, 12 }, { 150, 6 } };
        for (int x = 0; x < wide; x += 1) {                 // far ones, a wall of them
            if (Math.sin(x * 0.9) + Math.sin(x * 0.37 + 2) > 0.7) part(x, top + 3, 1, ground - top - 3, NIGHT, 44);
        }
        for (int[] i : trunks) {
            int w = Math.max(2, Math.round(i[1] * Math.max(0.6f, u)));
            for (int y = top + n(6); y < ground; y++) {
                int root = Math.max(0, n(6) - (ground - y)), out = root * root / Math.max(2, n(6));
                part(i[0] - w / 2 - out, y, w + 2 * out, 1, NIGHT, 112);
                part(i[0] - w / 2 - out, y, 1, 1, PALE, 40);
            }
            if (w > 6) for (int k = 0; k < 3; k++) part(i[0] - w / 2 + 2 + k * 5 % (w - 3), top + n(11) + k * n(7), 1, n(5), PALE, 24);
        }
        for (int x = 0; x < wide; x++) {                    // the leaves, one roof
            int leaf = (int) Math.round(top + 2 + (Math.abs(Math.sin(x * 0.19)) * 5 + Math.abs(Math.sin(x * 0.47 + 1)) * 3) * Math.max(0.5, u));
            part(x, 0, 1, leaf, NIGHT, 116);
            part(x, leaf, 1, 1, PALE, 44);
        }
        for (int x = 0; x < wide; x++) {
            int grass = x * 7 % 5 == 0 ? 3 : x * 11 % 7 < 2 ? 2 : 0, soil = (int) Math.round(ground + rough(x, 5) * 0.2);
            part(x, soil - grass, 1, high - soil + grass, NIGHT, 122);
            part(x, soil - grass, 1, 1, PALE, 46);
        }
    }
}
