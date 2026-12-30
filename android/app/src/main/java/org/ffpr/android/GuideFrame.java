package org.ffpr.android;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;

/**
 * What each of the six games has of its own on the pages of the guide: an edge, what sits at its corners and in its middle, and their colours. Of all six the same sizes at the same places, where
 * nothing is written and nothing is touched. Drawn as GuideArt is, one letter for each square, all of it our own.
 */
final class GuideFrame {
    /** A square on a page, and on the note under the map. */
    private static final int BIG = 4, SMALL = 2;
    /** o the line around, in the colour of the windows; d m l w the metal from dark to light, a e h the other colour, its shadow and its light. */
    private static final String INKS = "odmlwaeh";
    /** Of each game: the seven colours after o, a corner at the top left, a piece of the edge at the top, the crest. */
    private static final String[][] OF = {
            { "5c7c9c 9cc0d8 d4ecf6 ffffff 5cc8e8 2c7cb0 b4f0ff", """
                    ....o....
                    ...oho...
                    ..ohhao..
                    .ohwhaao.
                    ohhhaaaeo
                    .oaaaeeo.
                    ..oaaeo..
                    ...oeo...
                    ....o....""", """
                    mmmmmmmmmmolhaommmmmmmmm
                    dddddddddddoaeoddddddddd
                    oooooooooooooooooooooooo""", """
                    ......oooooooooooo......
                    ooooooomhhhaaaaeemoooooo
                    .dmmloomhwhaaaaeemoolmmd
                    ..ooooomhhaaaaeeemooooo.
                    .......omhhaaaeemo......
                    ........omhhaaemo.......
                    .........omhaemo........
                    ..........omemo.........
                    ...........omo..........""" },
            { "5a4420 a07c38 dcb868 ffe8b0 d83850 8c1c34 ff8c94", """
                    ..ooooo..
                    .oahhaao.
                    oahaaahao
                    oahaeeaao
                    oaaehaeao
                    oeaaaaaeo
                    oaeeeeaeo
                    .oeaaaeo.
                    ..ooooo..""", """
                    mmmllmmmmmmmmmmmllmmmmmm
                    dddddddddddmdddddddddddd
                    ooooooooooomoooooooooooo""", """
                    ......oo.........oo......
                    .oo..olloooooooooloo..oo.
                    olloommmoaahaaaommmoolloo
                    olmmmlloaahhheaaollmmmloo
                    ooooooooaheaaheaooooooooo
                    .......oaaeeehaao........
                    ........oaaaaaeo.........
                    .........oeeeeo..........
                    ..........oooo...........""" },
            { "4c5460 8c98a4 d0d8dc ffffff 3c9c84 1c5c50 8ce0c4", """
                    ooooooooo
                    oeeewoeeo
                    oeelwmeeo
                    oeelwmeeo
                    oeelwmeeo
                    ohhhhhhao
                    ooooaoooo
                    oeeohoeeo
                    oooooooo.""", """
                    aaaaaaaaaaolwlloaaaaaaaa
                    eeeeeeeeeeommddoeeeeeeee
                    oooooooooooooooooooooooo""", """
                    ...........ooo...........
                    ..........ohaeo..........
                    ..........oaeeo..........
                    .oooooooo.ooaoo.oooooooo.
                    ollwwwlllooeaeoolllwwwllo
                    .ooddmmmmooaeaoommmmddoo.
                    ...ooooooooaeaoooooooo...
                    ..........oaeeo..........
                    ...........ooo...........""" },
            { "6c70b8 a8b0e8 dce0ff ffffff c08cf4 8450c0 f0d8ff", """
                    oooooooo.
                    owwwwwlo.
                    owllllo..
                    owlllo...
                    owlloho..
                    owlooaao.
                    oloo.oaeo
                    oo....oeo
                    .......oo""", """
                    mmmmmmmmmmmohaommmmmmmmm
                    dddddddddddoaeoddddddddd
                    oooooooooooooooooooooooo""", """
                    ..oooooolaaemoooooo..
                    .ollloomwhaeldoommmo.
                    olwlooommaeeddooomlmo
                    olloo.oommwddoo.oommo
                    oloo...ommwddo...oomo
                    ooo....oomwdoo....ooo
                    ........omwdo........
                    ........oowoo........
                    .........ooo.........""" },
            { "8c5c24 d49c40 f4d888 fffbe0 f0ece0 b0a48c ffffff", """
                    ooooooooo
                    omlhhhhho
                    olmaaaaeo
                    ohaohhhho
                    ohaohaaeo
                    ohaohaooo
                    ohaohaoo.
                    oheoheo..
                    ooooooo..""", """
                    mmmmmmmllmmmmmmmmmmmllmm
                    ddddddmmddddddddddddmmdd
                    oooooooooooooooooooooooo""", """
                    ooooo...............ooooo
                    ohhaaooooo.....oooooaahho
                    .ohhhhaaaaoooooaaaahhhho.
                    .oeaahhhaaolmloaahhhaaeo.
                    ..oeeaahhholwlohhhaaeeo..
                    ...oeeeaaaomlmoaaaeeeo...
                    ....oooeeeoodooeeeooo....
                    .......ooo.omo.ooo.......
                    ............o............""" },
            { "5c4028 a06c38 dca45c ffe0a8 8c94a0 4c525c d0d8e0", """
                    ..ooooo..
                    .omolomo.
                    oomlllmoo
                    olloooldo
                    oolohoooo
                    ommoooddo
                    oomdddmoo
                    .omodomo.
                    ..ooooo..""", """
                    haaaaaaaaaaaoaahaaaaahaa
                    aeeeeeeeeeeeoeeeeeeeeeee
                    oooooooooooooooooooooooo""", """
                    .........ooomooo.........
                    ......oooooomoooooo......
                    ooooooomloommmoolmooooooo
                    hhhhhhoomllooollmoohhhhhh
                    aeaaaaommlohhholmmoaaaaea
                    eeeeeeoomllooollmooeeeeee
                    ooooooomloommmoolmooooooo
                    ......oooooomoooooo......
                    .........ooomooo.........""" }
    };

    /** null: a game that has none. */
    static GuideFrame of(int game) {
        if (game < 1 || game > OF.length) return null;
        if (game != made) { frame = new GuideFrame(OF[game - 1]); made = game; }
        return frame;
    }
    private static GuideFrame frame;
    private static int made;
    /** The colours are others from now on. */
    static void forget() { made = 0; }

    private final int[] colors = new int[INKS.length()];
    private final Bitmap corner, crest, flag;
    private final BitmapShader edge;
    private final int deep, along;
    private final Paint paint = new Paint(), rail = new Paint();
    private final Matrix at = new Matrix();

    private GuideFrame(String[] of) {
        colors[0] = DeckView.own(0x101430);
        String[] ink = of[0].split(" ");
        for (int i = 0; i < ink.length; i++) colors[i + 1] = Integer.parseInt(ink[i], 16);
        corner = make(of[1]);
        crest = make(of[3]);
        flag = make(GuideArt.FLAG.replace('k', 'o').replace('S', 'l').replace('L', 'h').replace('G', 'a').replace('g', 'e'));
        Bitmap b = make(of[2]);
        deep = b.getHeight();
        along = b.getWidth();
        edge = new BitmapShader(b, Shader.TileMode.REPEAT, Shader.TileMode.CLAMP);
        rail.setShader(edge);
        rail.setFilterBitmap(false);
        paint.setFilterBitmap(false);
    }
    private Bitmap make(String art) {
        int w = GuideArt.width(art), h = GuideArt.height(art);
        int[] px = new int[w * h];
        for (int i = 0; i < px.length; i++) {
            int ink = INKS.indexOf(art.charAt(i / w * (w + 1) + i % w));
            px[i] = ink < 0 ? Color.TRANSPARENT : 0xff000000 | colors[ink];
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888);
    }

    /** Around a page of w and h. */
    void page(Canvas c, float w, float h) {
        for (int side = 0; side < 4; side++) {
            boolean flat = side % 2 == 0;
            float is = flat ? w : h;
            c.save();
            if (side == 1) c.translate(w, 0);
            if (side == 2) c.scale(1, -1, 0, h / 2);
            if (!flat) c.rotate(90);
            if (side == 3) c.scale(1, -1);
            at.setScale(BIG, BIG);
            at.postTranslate(Math.round(is / 2 - along * BIG / 2f), 0);
            edge.setLocalMatrix(at);
            c.drawRect(0, 0, is, deep * BIG, rail);
            c.restore();
        }
        c.save();
        c.translate(Math.round(w / 2 - crest.getWidth() * BIG / 2f), 0);
        c.scale(BIG, BIG);
        c.drawBitmap(crest, 0, 0, paint);
        c.restore();
        corners(c, w, h, BIG);
    }
    /** The flag on the way to a goal: how far the player is. */
    void flag(Canvas c, float k, float x, float y) {
        c.save();
        c.translate(x, y);
        c.scale(k, k);
        c.drawBitmap(flag, 0, 0, paint);
        c.restore();
    }
    /** At the corners of the note under the map. */
    void note(Canvas c, float w, float h) { corners(c, w, h, SMALL); }
    private void corners(Canvas c, float w, float h, int k) {
        for (int i = 0; i < 4; i++) {
            c.save();
            c.scale(i % 2 == 0 ? 1 : -1, i < 2 ? 1 : -1, w / 2, h / 2);
            c.scale(k, k);
            c.drawBitmap(corner, 0, 0, paint);
            c.restore();
        }
    }
}
