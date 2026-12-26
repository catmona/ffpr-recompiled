package org.ffpr.android;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;

/** Three ways to give the guide a face of its own, to choose from: PLACE, the place around the chests; OWL, a friend on the signpost; GAME, the colour and the emblem of each game. */
final class GuideIdeas {
    static final int PLACE = 1, OWL = 2, GAME = 3;
    /** Which one is drawn, and for GAME of which game. 0: none of them. */
    static int idea, game;

    static final String AWAKE = """
            ..kk........kk..
            .kSsk......ksSk.
            .kSSskkkkkksSSk.
            .kSSSsssssSSSSk.
            kSSWWSSSSSWWSSsk
            kSWWWWWSWWWWWSsk
            kSWWGGGWGGGWWSsk
            kSWGGwkWwkGGWSsk
            kSWGGkkqkkGGWSsk
            kSWWGGqqqGGWWSsk
            kSSWWWWqWWWWSSsk
            .kSSSWWWWWSSSsk.
            kdsSSSSSSSSSssdk
            kdsSdSSdSSdSssdk
            kddsSSdSSdSSsddk
            kddsSdSSdSSdsddk
            kdddsSSdSSdsdddk
            .kddssSSSSssddk.
            ..kkdkqkkqkdkk..
            ....kqqkkqqk....""";
    static final String ASLEEP = """
            ................
            ..kk........kk..
            .kSsk......ksSk.
            .kSSskkkkkksSSk.
            .kSSSsssssSSSSk.
            kSSWWSSSSSWWSSsk
            kSWWWWWSWWWWWSsk
            kSWWWWWWWWWWWSsk
            kSWkWWkWkWWkWSsk
            kSWWkkWqWkkWWSsk
            kSSWWWqqqWWWSSsk
            kdSSSWWqWWSSSsdk
            kddsSSSSSSSSsddk
            kddsSdSSdSSdsddk
            kdddsSSdSSdsdddk
            .kddssSSSSssddk.
            ..kkdkqkkqkdkk..
            ....kqqkkqqk....""";
    static final String DREAM = """
            WWWWW...
            ...W....
            ..W.....
            .W...WWW
            WWWWW.W.
            .....W..
            .....WWW""";
    static final String LANTERN = """
            ...kkkk...
            ..kgkkgk..
            ..kk..kk..
            .kkkkkkkk.
            kggggggggk
            .kLLLLLLk.
            .kLGGGGLk.
            .kLGwwGLk.
            .kLGwwGLk.
            .kGGLLGGk.
            .kqGGGGqk.
            kggggggggk
            .kkkkkkkk.""";
    static final String POST = """
            ...........kk...........
            .....kkkkkkggkkkkkk.....
            ....kLLLLLLLLLLLLLLk....
            ..kkGGGGGGGGGGGGGGGk....
            .kGGGGGGGGGGGGGGGGGk....
            .kGGGqqqGqqqqGqqGGGk....
            ..kkGGGGGGGGGGGGGGGk....
            ....kqqqqqqqqqqqqqqk....
            .....kkkkkkggkkkkkk.....
            ..........kggk..........
            .....kkkkkkggkkkkkk.....
            ....kLLLLLLLLLLLLLLk....
            ....kGGGGGGGGGGGGGGGkk..
            ....kGGGGGGGGGGGGGGGGGk.
            ....kGGGqqqqGqqGqqqGGGk.
            ....kGGGGGGGGGGGGGGGkk..
            ....kqqqqqqqqqqqqqqk....
            .....kkkkkkggkkkkkk.....
            ..........kggk..........
            ..........kgqk..........
            ..........kggk..........
            ..........kggk..........
            ..........kqgk..........
            ..........kggk..........
            ..........kggk..........
            ..........kgqk..........
            ..........kggk..........
            ..........kggk..........
            ...d......kggk..........
            ...d.d....kqgk......d...
            .d.dd..d..kggk..d..dd.d.
            ..ddd.dd.kkggkk.dd.ddd..
            .mdmdmdmdmmmmmmdmdmdmdm.""";
    static final String CRYSTAL = """
            .....w.....
            ....wSu....
            ...wSSuu...
            ...WSSuu...
            ..WWSsuud..
            ..WWSsuud..
            ..WWSsuud..
            ..WWSsuud..
            ...WSsud...
            ...WSsud...
            ....Ssu....
            .....s.....""";
    static final String ROSE = """
            .....nnn.....
            ...nnRRRnn...
            .nnnRRwRRnnn.
            nRRnRRRRRnRRn
            nRwRRRRRRRwRn
            nRRRRGGGRRRRn
            .nRRRGLGRRRn.
            ..nRRGGGRRn..
            .nRRRRRRRRRn.
            .nRwRRnRRwRn.
            .nRRRnAnRRRn.
            ..nnnnAnnnn..
            .....nnn.....""";

    private static final int NIGHT = 0x060930, PALE = 0xaebbec, GLOW = 0x4670d6;
    private static final int Q = 8;                         // a square of the scenes
    private static final Paint fill = new Paint(), still = new Paint();
    private static Bitmap made;
    private static String of = "";

    private static void part(Canvas c, float x, float y, float w, float h, int color, int strength) {
        if (h <= 0) return;
        fill.setColor(color | strength << 24);
        c.drawRect(x, y, x + w, y + h, fill);
    }
    private static double rough(int x, double seed) { return Math.sin(x * 0.21 + seed) * 1.9 + Math.sin(x * 0.53 + seed * 2.3) * 1.3 + Math.sin(x * 1.37 + seed * 0.7) * 0.8; }
    /** How far the longest of the spikes {middle, length, half width} reaches at x. */
    private static double spike(float[][] spikes, int x) {
        double to = 0;
        for (float[] i : spikes) to = Math.max(to, i[1] * Math.pow(Math.max(0, 1 - Math.abs(x - i[0]) / (2.4 * i[2])), 1.12));
        return to;
    }

    /** The inside of the place, all of it dark: around the headline one even tone, and the chests stand on its floor. */
    static void scene(Canvas c, int look, float w, float h, float floor) {
        int wide = (int) Math.ceil(w / Q), high = (int) Math.ceil(h / Q), ground = Math.round(floor / Q);
        String now = look + " " + wide + " " + high + " " + ground;
        if (!now.equals(of)) {
            made = Bitmap.createBitmap(wide, high, Bitmap.Config.ARGB_8888);
            Canvas to = new Canvas(made);
            if (look == 3) cave(to, wide, high, ground);
            else if (look == 6) shrine(to, wide, high, ground);
            of = now;
        }
        still.setFilterBitmap(false);
        c.drawBitmap(made, null, new RectF(0, 0, wide * Q, high * Q), still);
    }
    private static void cave(Canvas c, int wide, int high, int ground) {
        float[][] above = { { 24, 15, 1.7f }, { 69, 9, 1.2f }, { 96, 13, 1.6f }, { 103, 7, 1.1f }, { 121, 18, 2 }, { 140, 10, 1.4f } }, below = { { 63, 5, 1.8f }, { 68, 3, 1.3f }, { 90, 8, 2 }, { 131, 11, 2.2f }, { 137, 6, 1.5f }, { 147, 14, 2.6f } };
        for (int x = 0; x < wide; x++) {
            int roof = (int) Math.round(23 + rough(x, 1) * 0.6 + spike(above, x) + Math.max(0, 5 - x) * 1.6 + Math.max(0, x - wide + 6) * 1.6), soil = (int) Math.round(ground + rough(x, 9) * 0.3 - spike(below, x));
            part(c, x, 0, 1, roof, NIGHT, 118);
            part(c, x, roof, 1, 1, PALE, 40);
            double out = (x - 109.5) / 11, in = (x - 110.5) / 7;
            if (Math.abs(out) < 1) {                        // the way deeper into it, with a light at its end
                int top = (int) Math.round(ground - 17 * Math.sqrt(1 - out * out));
                part(c, x, top, 1, soil - top, NIGHT, 110);
                part(c, x, top, 1, 1, PALE, 52);
            }
            if (Math.abs(in) < 1) {
                int top = (int) Math.round(ground - 11 * Math.sqrt(1 - in * in));
                part(c, x, top, 1, soil - top, GLOW, 70);
            }
            part(c, x, soil, 1, high - soil, NIGHT, 125);
            part(c, x, soil, 1, 1, PALE, 46);
        }
    }
    private static void shrine(Canvas c, int wide, int high, int ground) {
        int roof = 21;
        part(c, 0, 0, wide, roof, NIGHT, 105);
        part(c, 0, roof, wide, 1, PALE, 48);
        part(c, 0, roof + 1, wide, 2, NIGHT, 120);
        for (int x = 2; x < wide; x += 4) part(c, x, roof + 1, 2, 1, PALE, 26);
        part(c, 0, roof + 3, wide, 1, PALE, 26);
        int[][] stars = { { 23, 30 }, { 26, 45 }, { 49, 35 }, { 53, 50 }, { 73, 31 }, { 78, 44 }, { 88, 28 }, { 98, 37 }, { 104, 48 }, { 127, 29 }, { 133, 44 } };
        for (int[] i : stars) part(c, i[0], i[1], 1, 1, PALE, 120);
        for (int n = 0, x = 4; x < wide; n++, x += 27) {
            boolean broken = n == 3;                        // (nobody has looked after it for a long time)
            int top = broken ? ground - 17 : roof + 7, foot = ground - 3;
            if (broken) for (int k = 0; k < 8; k++) part(c, x + k, top - new int[] { 3, 3, 2, 1, 0, 1, 2, 1 }[k], 1, 3, NIGHT, 105);
            else {
                part(c, x - 2, roof + 4, 12, 2, NIGHT, 125);
                part(c, x - 2, roof + 4, 12, 1, PALE, 36);
                part(c, x - 1, roof + 6, 10, 1, NIGHT, 125);
            }
            int from = broken ? top + 3 : top;
            part(c, x, from, 8, foot - from, NIGHT, 105);
            for (int k = 0; k < 8; k += 3) part(c, x + k, from, 1, foot - from, PALE, 24);
            part(c, x - 1, foot, 10, 3, NIGHT, 125);
            part(c, x - 1, foot, 10, 1, PALE, 36);
        }
        part(c, 0, ground, wide, high - ground, NIGHT, 118);
        for (int i = 0; i < 3; i++) part(c, 0, ground + 7 * i, wide, 1, PALE, 44 - 12 * i);
        part(c, 88, ground - 2, 5, 2, NIGHT, 140);          // what has fallen off
        part(c, 95, ground - 1, 3, 1, NIGHT, 140);
    }

    static int top(int own) { return idea != GAME ? own : game == 2 ? Color.rgb(92, 36, 104) : Color.rgb(20, 66, 150); }
    static int bottom(int own) { return idea != GAME ? own : game == 2 ? Color.rgb(32, 8, 48) : Color.rgb(4, 16, 60); }
    /** On the upper edge of a window, in its middle, and a stud on each corner. */
    static void crest(Canvas c, float l, float t, float r, float b, int edge, float s) {
        String art = game == 2 ? ROSE : CRYSTAL;
        float k = Math.round(5 * s), x = Math.round((l + r) / 2 - GuideArt.width(art) * k / 2);
        for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++) {
            float cx = i == 0 ? l + 2 * s : r - 2 * s, cy = j == 0 ? t + 2 * s : b - 2 * s;
            for (int pass = 0; pass < 2; pass++) {
                fill.setColor(pass == 0 ? 0xff000000 | NIGHT : edge);
                float is = pass == 0 ? 11 * s : 7 * s;
                c.save();
                c.rotate(45, cx, cy);
                c.drawRect(cx - is, cy - is, cx + is, cy + is, fill);
                c.restore();
            }
        }
        GuideArt.draw(c, art, k, x, Math.round(t - GuideArt.height(art) * k / 2 + 6 * s), 1);
    }
}
