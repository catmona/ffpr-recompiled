package org.ffpr.android;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;

import java.util.HashMap;
import java.util.Map;

/** The drawings of the pages of the app, as in GuideArt: one letter for each square, all of them our own. */
final class PageArt {
    private static final String INKS = "nkmdAusSgWRGLqBbwtMoex";
    private static final int[] COLORS = { 0x0a0e44, 0x060930, 0x26357e, 0x4a5fbc, 0x6fdc7e, 0x70acff, 0x7489d8, 0xaebbec, 0xb9812c,
            0xdce3fa, 0xff6860, 0xffd66e, 0xfff0be, 0xc9862f, 0xa5622e, 0x6e3b1c, 0xffffff, 0x8296d6, 0x2e3f9a, 0x1b2870, 0x3c50b0, 0x5a3a24 };

    static final String TROPHY = GuideArt.TROPHY;
    static final String HAND = """
            ....nnnnn...........
            ...nSwwwSnnn........
            .nnSwwwwwwwSnnnnnn..
            nGGwwwwwwwwwwwwwwwn.
            nLGwwwwwwwwwwwwwwwwn
            nLGwwwwwwwwwwwwwwwSn
            nLGwwwwwwwwwwSSSSSn.
            nLGwwwwwwwwSSnnnnn..
            nLGwwwwwSwwwwn......
            nGGwwwwSwwwwSn......
            .nnSwwwSwwSSn.......
            ...nSwwwSwwwn.......
            ....nSSSwwwSn.......
            .....nnnSSSn........
            ........nnn.........""";
    static final String SKYSHIP = """
            ......nnnnnnnnnn.......nnnnnnnnnn.......
            .....nSwwwwwwwwSn.....nSwwwwwwwwSn......
            ......nnnnnSnnnn...n...nnnnnSnnnn.......
            ..........nsn.....nSnnn....nsn..........
            ..........nsn.....nRRRRnn..nsn..........
            ..........nsn.....nRRRRRRn.nsn..........
            ..........nsn.....nRRRnnn..nsn..........
            .nn.......nsn.....nsnn.....nsn......nnn.
            nGGn......nsnnnnnnnsnnnnnnnnsnn....nGGGn
            nGBGnn...nLLLLLLLLLLLLLLLLLLLLLn..nGGqGn
            nGBBGGnnnnLBBxBBBBxBBBBxBBBBxBLnnnGGBBqn
            .nGBBGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGBBqn.
            ..nGBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBqn..
            ..nGBBnGBBnGBBBnGBBBnGBBBnGBBBnGBBBqn...
            ..nqBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBqn....
            ...nqGGGGGGGGGGGGGGGGGGGGGGGGGGGGqn.....
            ....nbbBBBBBBBBBBBBBBBBBBBBBBBBbbn......
            .....nnbbbbbbbbbbbbbbbbbbbbbbbbnn.......
            .......nnnnbbbbbbbbbbbbbbbbnnnn.........
            ...........nnnnnnnnnnnnnnnn.............""";
    static final String PHONE = """
            ..nnnnnnnnnnnn..
            .nSSSSSSSSSSSSn.
            nSWWWWWWWWWWWWsn
            nSWnnnnnnnnnnWsn
            nSnoooooooooonSn
            nSnoGGGooGGGonSn
            nSnoGoGooGoGonSn
            nSnoGGGooGGGonSn
            nSnoooooooooonSn
            nSnoGooGGoGoonSn
            nSnooGGoooGGonSn
            nSnoooooooooonSn
            nSnoGGGooGoGonSn
            nSnoGoGoooGoonSn
            nSnoGGGooGoGonSn
            nSnoooooooooonSn
            nSnoooooooooonSn
            nSnooAAAAAAoonSn
            nSnooAAAAAAoonSn
            nSnoooooooooonSn
            nSsnnnnnnnnnnsSn
            nSsssssSSsssssdn
            .nddddddddddddn.
            ..nnnnnnnnnnnn..""";
    static final String PHONEYES = """
            .nnnnnnnnnnnnnn.
            nnSSSSSSSSSSSSnn
            nSWWWWWWWWWWWWsn
            nSWnnnnnnnnnnWsn
            nSnoooooooooonSn
            nSnoooooooooonSn
            nSnoooooooooonSn
            nSnoooooooooAnSn
            nSnooooooooAAnSn
            nSnoooooooAAonSn
            nSnAAooooAAoonSn
            nSnoAAooAAooonSn
            nSnooAAAAoooonSn
            nSnoooAAooooonSn
            nSnoooooooooonSn
            nSnoooooooooonSn
            nSnoGGGGGGGGonSn
            nSnoGGGGGGGGonSn
            nSnoooooooooonSn
            nSnoooooooooonSn
            nSsnnnnnnnnnnsSn
            nSsssssSSsssssdn
            nnddddddddddddnn
            .nnnnnnnnnnnnnn.""";
    static final String LOCK = GuideArt.LOCK;
    static final String LETTER = """
            .nnnnnnnnnnnnnnnn.
            nSSSSSSSSSSSSSSSSn
            nSdWWWWWWWWWWWWdSn
            nSWdWWWWWWWWWWdWSn
            nSWWdWWWWWWWWdWWSn
            nSWWWdWWRRWWdWWWSn
            nSWWWWdRRRRdWWWWSn
            nSWWWWWRRRRWWWWWSn
            nSWWWdWWRRWWdWWWSn
            nSWWdWWWWWWWWdWWSn
            nSWdWWWWWWWWWWdWSn
            nSSSSSSSSSSSSSSSSn
            .nnnnnnnnnnnnnnnn.""";
    static final String HOUSE = """
            .......nn.......
            .....nnGGnn.....
            ...nnGGGGGGnn...
            .nnGGGGGGGGGGnn.
            nGGGGGGGGGGGGGGn
            .nSSSSSSSSSSSsn.
            .nSooSSSSSooSsn.
            .nSooSSSSSooSsn.
            .nSSSSnnnSSSSsn.
            .nSSSSnnnSSSSsn.
            .nSSSSnnnSSSSsn.
            ..nnnnnnnnnnnn..""";
    static final String COIN = """
            ....nnnnnn....
            ..nnGGGGGGnn..
            .nGGLLLLGGGqn.
            .nGLGGGGGGqqn.
            nGLGGqqqqGGqqn
            nGLGqGGGGGGqqn
            nGLGqGGGGGGqqn
            nGLGqGGqqGGqqn
            nGLGqGGGqGGqqn
            nGLGGqqqqGGqqn
            .nGGGGGGGGqqn.
            .nGGGGGGGqqqn.
            ..nnqqqqqqnn..
            ....nnnnnn....""";
    static final String LEVEL = GuideArt.LEVEL;
    static final String STAR = """
            ......nn......
            .....nLGn.....
            .....nLGn.....
            ....nLGGqn....
            .nnnnLGGqnnnn.
            nLLLLLGGGGGGqn
            .nLGGGGGGGGqn.
            ..nLGGGGGGqn..
            ...nLGGGGqn...
            ..nLGGGGGGqn..
            ..nLGGqqGGqn..
            .nLGqqnnqqGqn.
            .nGqnn..nnqqn.
            ..nn......nn..""";
    static final String COMPASS = """
            ..........n..........
            .........nGn.........
            ........nLGqn........
            ......nnnLGqnnn......
            ....nnsssLGqsssnn....
            ...nssnnnLGqnnnssn...
            ..nsnn.nLGGqqn.nnsn..
            ..nsnsnnLGGqqnnsnsn..
            .nsn.nSnLGGqqnSn.nsn.
            .nsnnnnSLGGqqSnnnnsn.
            .nsSSSSSSWnwSSSSSSsn.
            .nsnnnndSSWWsdnnnnsn.
            .nsn.ndnSSWWsndn.nsn.
            ..nsndnnSSWWsnndnsn..
            ..nsnn.nSSWWsn.nnsn..
            ...nssnnnSWsnnnssn...
            ....nnsssSWssssnn....
            ......nnnSWsnnn......
            ........nSWsn........
            .........nSn.........
            ..........n..........""";
    static final String DUO = """
            .nnnnnnnnnnnnnnnnnn.
            nSSSSSSSSSSSSSSSSSSn
            nSnnnnnnnnnnnnnnnnSn
            nSnuuuuuuuuuuuuuunSn
            nSnuuuuuuuuuAuuuunSn
            nSnuuuAuuuuAAAuuunSn
            nSnAAAAAAAAAAAAAAnSn
            nSnAAAAAAAAAAAAAAnSn
            nSnnnnnnnnnnnnnnnnSn
            nSSSSSSSSSSSSSSSSSSn
            .nssdssssssssssdssn.
            nSSSSSSSSSSSSSSSSSSn
            nSdSnnnnnnnnnnnnSdSn
            nSSSnGGGGoGGGGGnSRSn
            nSdSnGGGGoGGoGGnSdSn
            nSSSnGGGGoGGGGGnSSSn
            nSdSnnnnnnnnnnnnSdSn
            nSSSSSSSSSSSSSSSSSSn
            .nnnnnnnnnnnnnnnnnn.""";
    static final String ORDER = """
            .nnnnnnnnnnnnnnnnn.
            nSSSSSSSSSSSSSSSSSn
            nSoSSnnnnnnnnnnSSSn
            nSooSnGGGGGGGGnSSSn
            nSoSSnnnnnnnnnnSSSn
            nSSSSSSSSSSSSSSSSSn
            nSSSSnnnnnnnnSSSSSn
            nSSSSnAAAAAAnSSSSSn
            nSSSSnnnnnnnnSSSSSn
            nSSSSSSSSSSSSSSSSSn
            nSSSSnnnnnnnnnnnSSn
            nSSSSnuuuuuuuuunSSn
            nSSSSnnnnnnnnnnnSSn
            nSSSSSSSSSSSSSSSSSn
            .nnnnnnnnnnnnnnnnn.""";
    static final String PC = """
            .nnnnnnnnnnnnnnnn.
            nSSSSSSSSSSSSSSSSn
            nSnnnnnnnnnnnnnnSn
            nSnoooooooooooonSn
            nSnoGooooooooGonSn
            nSnoGGooooooGGonSn
            nSnoooooooooooonSn
            nSnoooGGGGGGooonSn
            nSnoooooooooooonSn
            nSnnnnnnnnnnnnnnSn
            nSSSSSSSSSSSSSSSSn
            .nnnnnnssssnnnnnn.
            ....nSSSSSSSSn....
            .....nnnnnnnn.....""";
    static final String FOLDER = """
            ..nnnnn...........
            .nGGGGGn..........
            nGLLLLGGnnnnnnnn..
            nGLGGGGGGGGGGGGGn.
            nGGqqqqqqqqqqqqqn.
            nGLLLLLLLLLLLLLGqn
            nGLGGGGGGGGGGGGGqn
            nGGGGGGGGGGGGGGGqn
            nGGGGGGGGGGGGGGGqn
            nGGGGGGGGGGGGGGGqn
            nGGGGGGGGGGGGGGGqn
            nqqqqqqqqqqqqqqqqn
            .nnnnnnnnnnnnnnnn.""";
    static final String LIGHT = """
            ........nn........
            .......nGGn.......
            ......nddddn......
            .....ndssssdn.....
            ....nddddddddn....
            ....nSGLLLLGSn....
            ....nSGLwwLGSn....
            ....nSGLwwLGSn....
            ...nnSGLLLLGSnn...
            ..nSSSSSSSSSSSSn..
            ..nsnnWWSSssnnsn..
            ..nSSSWWSSssSSSn..
            ...nnnWWSSssnnn...
            .....nRRRRRRn.....
            .....nRRRRRRn.....
            ....nRRRRRRRRn....
            ....nWWWSSsssn....
            ....nWWWSSsssn....
            ....nWWWoosssn....
            ....nWWWoosssn....
            ....nWWWSSsssn....
            ....nRRRRRRRRn....
            ...nRRRRRRRRRRn...
            ...nRRRRRRRRRRn...
            ...nWWWSSSssssn...
            ...nWWWSSSssssn...
            ...nWWWSSSssssn...
            ...nWWWSnnssssn...
            ...nWWWnnnnsssn...
            ...nWWWnnnnsssn...
            ...nWWWnnnnsssn...
            ....nnnnnnnnnn....""";
    static final String FAST = """
            nn......nn......
            nGn.....nGn.....
            nGGn....nGGn....
            nGGGn...nGGGn...
            nGGGGn..nGGGGn..
            nGGGGGn.nGGGGGn.
            nGGGGGGnnGGGGGGn
            nqqqqqn.nqqqqqn.
            nqqqqn..nqqqqn..
            nqqqn...nqqqn...
            nqqn....nqqn....
            nqn.....nqn.....
            nn......nn......""";
    /** A window in several colours. */
    static final String LOOKS = """
            nnnnnnnnnnnnnnnn
            nWWWWWWWWWWWWWWn
            nWmmmmmmmmmmmmWn
            nWmwwwwwwwwmmmWn
            nWmmmmmmmmmmmmWn
            nWmwwwwwwwwwwmWn
            nWmmmmmmmmmmmmWn
            nWRRRmgggmGGGmWn
            nWRRRmgggmGGGmWn
            nWRRRmgggmGGGmWn
            nWmmmmmmmmmmmmWn
            nWWWWWWWWWWWWWWn
            nnnnnnnnnnnnnnnn""";
    /** A television. */
    static final String SCREEN = """
            ....n......n....
            ....nWn..nWn....
            .....nWnnWn.....
            nnnnnnnnnnnnnnnn
            nBBBBBBBBBBBBBBn
            nBggggggggggBWBn
            nBAAAAAAAAAABBBn
            nBggggggggggBWBn
            nBAAAAAAAAAABBBn
            nBggggggggggBbBn
            nBAAAAAAAAAABbBn
            nbbbbbbbbbbbbbbn
            nnnnnnnnnnnnnnnn
            ..nn........nn..""";
    /** A bookmark. */
    static final String MARK = """
            nnnnnnnnnn
            nLGGGGGGqn
            nLGGGGGGqn
            nLGGGGGGqn
            nLGGGGGGqn
            nLGGGGGGqn
            nLGGGGGGqn
            nLGGGGGGqn
            nLGGGGGGqn
            nLGGGGGGqn
            nLGGnnGGqn
            nLGn..nGqn
            nLn....nqn
            nn......nn""";
    /** Past the end of something. */
    static final String PAST = """
            nn.......nnnn
            nGn......nGGn
            nGGn.....nGGn
            nGGGn....nGGn
            nGGGGn...nGGn
            nGGGGGn..nGGn
            nGGGGGGn.nGGn
            nqqqqqn..nqqn
            nqqqqn...nqqn
            nqqqn....nqqn
            nqqn.....nqqn
            nqn......nqqn
            nn.......nnnn""";
    static final String BACK = """
            ....GG
            ...GG.
            ..GG..
            .GG...
            GG....
            .GG...
            ..GG..
            ...GG.
            ....GG""";
    static final String GO = """
            .....nn.....
            ....nGGn....
            ....nGGGn...
            .nnnnGGGGn..
            nGGGGGGGGGn.
            nGGGGGGGGGGn
            nGGGGGGGGGGn
            nqqqqGGGGqn.
            .nnnnGGGqn..
            ....nGGqn...
            ....nqqn....
            .....nn.....""";
    private static final String ONE = """
            GGGGGGGGG
            .qLGGGGq.
            ..LGGGq..
            ..LGGGq..
            ..LGGGq..
            ..LGGGq..
            ..LGGGq..
            ..LGGGq..
            ..LGGGq..
            ..LGGGq..
            ..LGGGq..
            ..LGGGq..
            ..LGGGq..
            ..LGGGq..
            ..LGGGq..
            .qLGGGGq.
            GGGGGGGGG""";
    private static final String FIVE = """
            GGGGGGGGG..GGGGGG
            .qLGGGGq....qGGq.
            ..LGGGq......Gq..
            ..LGGGGq....GGq..
            ...LGGGq....Gq...
            ...LGGGq....Gq...
            ...LGGGGq..GGq...
            ....LGGGq..Gq....
            ....LGGGq..Gq....
            ....LGGGGqGGq....
            .....LGGGqGq.....
            .....LGGGqGq.....
            .....LGGGGGq.....
            ......LGGGq......
            ......LGGGq......
            ......LGGGq......
            .......LGq.......""";
    static final String LIGHT_OUT = GuideArt.swap(LIGHT, "GLwRWSs", "dootstd");


    private static final Map<String, String> put = new HashMap<>();
    private static final Map<String, Bitmap> made = new HashMap<>();
    private static final Paint paint = new Paint();
    private static final RectF at = new RectF();

    private PageArt() { }

    /** The number of a game, 1 to 6; dim: of one that is not here. */
    static String number(int n, boolean dim) {
        return put.computeIfAbsent((dim ? "D" : "N") + n, k -> {
            String s = n == 1 ? ONE : n == 2 ? GuideArt.beside(ONE, ONE) : n == 3 ? GuideArt.beside(GuideArt.beside(ONE, ONE), ONE) : n == 4 ? GuideArt.beside(ONE, FIVE) : n == 5 ? FIVE : GuideArt.beside(FIVE, ONE);
            return GuideArt.outline(dim ? GuideArt.swap(s, "GLq", "sSd") : s);
        });
    }

    static int width(String art) { return art.indexOf('\n'); }
    static int height(String art) { return (art.length() + 1) / (width(art) + 1); }
    static char ink(String art, int x, int y) { return x < 0 || y < 0 || x >= width(art) || y >= height(art) ? '.' : art.charAt(y * (width(art) + 1) + x); }
    /** 0: nothing is drawn. */
    static int color(char ink) { int i = INKS.indexOf(ink); return i < 0 ? 0 : 0xff000000 | COLORS[i]; }


    /** With its top left corner at x, y; every square of it is k wide. */
    static void draw(Canvas c, String art, float k, float x, float y) { draw(c, art, k, x, y, 1); }
    /** Only the left part of it. */
    static void draw(Canvas c, String art, float k, float x, float y, float part) {
        Bitmap b = made.get(art);
        if (b == null) made.put(art, b = make(art));
        paint.setFilterBitmap(false);
        at.set(x, y, x + k * b.getWidth(), y + k * b.getHeight());
        if (part < 1) { c.save(); c.clipRect(x, y, x + Math.round(k * b.getWidth() * part), at.bottom); }
        c.drawBitmap(b, null, at, paint);
        if (part < 1) c.restore();
    }
    static void middle(Canvas c, String art, float k, float x, float y) { draw(c, art, k, Math.round(x - k * width(art) / 2), Math.round(y - k * height(art) / 2)); }
    private static Bitmap make(String art) {
        int w = width(art), h = height(art);
        int[] px = new int[w * h];
        for (int i = 0; i < px.length; i++) px[i] = color(art.charAt(i / w * (w + 1) + i % w));
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888);
    }
}
