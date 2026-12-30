package org.ffpr.android;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * What the pages of the guide are made of in each game. Everything that can differ is a field here; as the fields stand they are the look that belongs to no game, and
 * a game says only what is different in it. The pages, their words and where things stand are the same in all six: GuideScene and GuideView ask this table and know no game.
 */
final class GuideWorld {
    /** Another number for each look: the pictures that are kept go by it. */
    final int id;

    // ---- the land and the sea ----

    /** Of the ground in patches from light to dark, then its shore: the side in the shade and the one in the light. */
    int[] grass = { 0x6bb877, 0x4b9f6d, 0x3b8a66, 0xe3cf92, 0xf3e6b4 }, marsh = { 0x5a9a70, 0x3b7f68, 0x2c6a62, 0x9fae7c, 0xc9cf9c };
    /** Below the shore, from its edge down to the water. */
    int[] cliff = { 0xa98a5a, 0x7d6350, 0x54466a };
    /** What flowers in the grass, and how many of a hundred squares do; none: no flowers. */
    int[] flowers = {};
    double blooms;
    /** For the inks n, k, d, m, s of the trees, of the mountains, and of the woods at night. */
    int[] leaves = { 0x123a3a, 0x123a3a, 0x4d9a68, 0x2c6f5a, 0x7cc07e }, stone = { 0x2a2f5e, 0x2a2f5e, 0xa3a0c4, 0x6d6c9c, 0xdcd9ee }, woods = { 0x0f1654, 0x0f1654, 0x26357e, 0x1b2870, 0x3c50b0 };
    /** For the inks W, S, s, d, G of the houses; null: their own. */
    int[] houses;
    /** The open sea from top to bottom, the water around an island from far to near, the line between two of its bands, and the foam. */
    int[] deep = { 0x182372, 0x151f69, 0x121a5f, 0x0f1654, 0x0c124a }, shoals = { 0x1c2a80, 0x243592, 0x3047a8 };
    int ripple = 0x2f429f, foam = 0xc3cff2, wave = 0x3a4fae;
    /** How long and how high the bays of those bands are, and how deep: long and low is a swell. */
    double[] bays = { 6, 6, 5 };
    /** Light on the water near the land: its colours, how many of a hundred squares begin one, and how long one is. */
    int[] lights = {};
    double lit;
    int length = 1;

    // ---- the gate ----

    /** The sky behind it from the horizon up; above the wall, at its top and lower down, by day and in the evening. */
    int[] day = { 0xdce3fa, 0xaebbec, 0x8fb4f4, 0x70acff, 0x5a8fe6 }, evening = { 0xffd66e, 0xf3a35c, 0xc96a7a, 0x7d57a0, 0x4654ac }, above = { 0x4a74d0, 0x5a8fe6, 0x0f1654, 0x151f69 };
    /** The stones of the wall: how wide, how high, how far every second row is moved, and whether they are rough. */
    int[] block = { 16, 7, 8 };
    boolean rough;
    /** Its top: so many squares of wall and as many of sky, so deep; 0: it is level, with a ledge. */
    int merlon = 7, notch = 5;
    /** Its upper edge, the joints, the light edge of a stone, and two kinds of stones; then the same in the light of a torch: joints, near, far. */
    int[] wall = { 0x7489d8, 0x141d5a, 0x33459f, 0x263788, 0x2b3d94 }, glow = { 0x8a5a4a, 0xc9862f, 0x7a5a78 };
    /** The stones of the arch: its seams, the inner ring, the outer one. */
    int[] arch = { 0x26357e, 0xaebbec, 0x7489d8 };
    /** What climbs up the wall: leaves in the light and in the shade, flowers in the light and in the shade; null: nothing. */
    int[] vine;

    // ---- the night, and the wall with the shelves ----

    int[] night = { 0x121a5f, 0x182372, 0x1f2d86, 0x283b9b, 0x3047a8 };
    /** The moon: its halo, its rim, its face, its spots. */
    int[] moon = { 0x2f429f, 0xdce3fa, 0xfff0be, 0xe0d3a4 };
    double stars = 1.4;
    /** Clouds in the sky of the night and of the day, from their light side to the dark one; none: it is clear. */
    int[] clouds = {}, veils = {};
    /** The mountains far away: their edge, their light, their shade; or the sea there with the way of the moon on it. */
    int[] ridge = { 0x8296d6, 0x4a5fbc, 0x33459f };
    boolean shore;
    /** The hill of the owl: near its lantern, in the light of it, its edge, and three times darker. */
    int[] hill = { 0xa9b765, 0x4b9f6d, 0x6bb877, 0x2c6f5a, 0x1d4f52, 0x123a3a };
    /** The wall behind the shelves: its joints, the light edge of a stone, the stones; in the light of the lantern: joints, near, far. */
    int[] room = { 0x0f1654, 0x18236e, 0x141d5f, 0x3d3560, 0x6a4a5c, 0x3a3a78 };
    /** The boards: their edge and their front. */
    int[] board = { 0xa5622e, 0x6e3b1c };

    // ---- the small things ----

    /** Drawings that take the place of those in GuideArt, each as big as the one that it stands for. */
    private final Map<String, String> own = new HashMap<>();
    private String coin = GuideArt.DISC, small = GuideArt.SMALL_DISC;
    /** The sand of the big hourglass and its frame: light, middle, shade. */
    String sand = "GGq", frame = "LGq";
    /** What was found, as the rows of a square: 6, 5 and 4 squares high; null: full ones. */
    String[] crumbs;
    /** At the end of the band with the words that a page begins with; null: nothing. */
    String mark;

    private GuideWorld(int id, Consumer<GuideWorld> what) { this.id = id; if (what != null) what.accept(this); }

    /** The same drawing as this game has it. */
    String art(String of) { return own.getOrDefault(of, of); }
    String medal(String sign, boolean earned) { return GuideArt.medal(coin, sign, earned); }
    String smallMedal(String sign, boolean earned) { return GuideArt.medal(small, sign, earned); }

    // ---- the games ----

    /** Four strangers come with a crystal each, and the light goes back into the earth, the fire, the water and the wind: a bright morning by a clear sea, white stone and gold. */
    private static void firstLand(GuideWorld w) {
        w.grass = new int[] { 0xa6dc72, 0x74c263, 0x4aa65e, 0xf2e2ac, 0xfff6d2 };
        w.marsh = new int[] { 0x86c07a, 0x5aa274, 0x3b8570, 0xc8cf98, 0xe6e8ba };
        w.cliff = new int[] { 0xe9e0c8, 0xb9ae9e, 0x7f86a8 };
        w.flowers = new int[] { 0xffffff, 0xffe27a };
        w.blooms = 3;
        w.leaves = new int[] { 0x17503f, 0x17503f, 0x5cb85c, 0x348f55, 0xa8e078 };
        w.stone = new int[] { 0x3a4a86, 0x3a4a86, 0xc6d4f4, 0x8ea2d8, 0xffffff };
        w.houses = new int[] { 0xffffff, 0xe2e6f6, 0xb2bce4, 0x8894cc, 0xffd66e };
        w.shoals = new int[] { 0x1c3a8c, 0x1f63a8, 0x35a2c4 };
        w.ripple = 0x2a5cae;
        w.foam = 0xeafcff;
        w.wave = 0x3f7cc4;
        w.bays = new double[] { 8, 7, 4 };
        w.own.put(GuideArt.TREE, ROUND_TREE);
        w.own.put(GuideArt.WAVE, GLITTER);
        w.board = new int[] { 0xc6d2f2, 0x7489d8 };
        w.block = new int[] { 26, 11, 13 };
        w.merlon = 0;
        w.wall = new int[] { 0xe8eefc, 0x2b3f92, 0x6a82d2, 0x4660b8, 0x4e69c2 };
        w.glow = new int[] { 0xa87a5a, 0xf0c070, 0x9a88a8 };
        w.arch = new int[] { 0x7489d8, 0xffffff, 0xc6d2f2 };
        w.room = new int[] { 0x111a60, 0x1c2a7c, 0x17226c, 0x4a4470, 0x7a5e64, 0x3e4488 };
    }
    private static void firstLight(GuideWorld w) {
        w.day = new int[] { 0xfff4d0, 0xd4f0fa, 0xa6dcfa, 0x7cc4fa, 0x5aa8f0 };
        w.above = new int[] { 0x4c9ae8, 0x7cc4fa, 0x101a5c, 0x1a2878 };
        w.night = new int[] { 0x101c66, 0x14287c, 0x1a3890, 0x224ca4, 0x2e66b8 };
        w.shore = true;
        w.ridge = new int[] { 0x5fa8d4, 0x24609f, 0x1b4b8e };
        w.moon = new int[] { 0x2a56a8, 0xffffff, 0xfff6d6, 0xeadfb4 };
        w.stars = 2.2;
        w.hill = new int[] { 0xd8e07a, 0x6cc068, 0x8fd880, 0x3b8f60, 0x24685c, 0x174a4c };
        w.woods = new int[] { 0x0f1f5c, 0x0f1f5c, 0x2a5a94, 0x1c4078, 0x4c8cc0 };
    }
    private static void firstWeather(GuideWorld w) {
        w.lights = new int[] { 0xe2fbff, 0x8fdcec };
        w.lit = 1.3;
        w.length = 2;
        w.veils = new int[] { 0xffffff, 0xe6f2fc };
    }
    /** What stands for something: the crystal. */
    private static void firstThings(GuideWorld w) {
        w.chest(GEM_CHEST, "GLqWSsCcD", "SwtnnnnSn");
        w.coin = GEM_COIN;
        w.small = SMALL_GEM_COIN;
        w.owls(PENDANT);
    }
    private static void firstMarks(GuideWorld w) {
        w.own.put(GuideArt.GLASS, GEM_GLASS);
        w.own.put(GuideArt.TROPHY, GEM_CUP);
        w.sand = "CCD";
        w.crumbs = new String[] { "..XX...XXXX.XXXXXXXXXXXX.XXXX...XX..", "..X...XXX.XXXXX.XXX...X..", ".XX.XXXXXXXX.XX." };
        w.mark = GEM;
    }

    /** A lost war and a few who hide and go on; the word among them is the name of a wild rose: a late evening on a cold coast, dark rock, trees turning red, and the roses. */
    private static void secondLand(GuideWorld w) {
        w.grass = new int[] { 0x93965c, 0x6c7754, 0x4e5b54, 0x8d87ab, 0xc2bcd6 };
        w.marsh = new int[] { 0x7a7c60, 0x585f58, 0x434a56, 0x7c7a98, 0xa9a6c0 };
        w.cliff = new int[] { 0x635e86, 0x47436a, 0x322e54 };
        w.flowers = new int[] { 0xe0507a, 0xb03060 };
        w.blooms = 5;
        w.leaves = new int[] { 0x3a1a34, 0x3a1a34, 0xb4523c, 0x7a3440, 0xe08a4c };
        w.stone = new int[] { 0x221f46, 0x221f46, 0x77719c, 0x4e496f, 0xa9a3c6 };
        w.houses = new int[] { 0xc3bfd6, 0x9b96b8, 0x706a94, 0x514c76, 0xffb04e };
        w.shoals = new int[] { 0x1e2470, 0x2a2c7c, 0x3b3a8c };
        w.ripple = 0x34367f;
        w.foam = 0x9a98c8;
        w.wave = 0x4a4a98;
        w.bays = new double[] { 15, 2.2, 7 };
        w.own.put(GuideArt.TREE, LEAN_TREE);
        w.own.put(GuideArt.WAVE, SWELL);
        w.board = new int[] { 0x8e8caa, 0x4c4a6a };
        w.block = new int[] { 13, 8, 5 };
        w.rough = true;
        w.merlon = 11;
        w.notch = 6;
        w.wall = new int[] { 0x8883ae, 0x19173f, 0x4b4678, 0x322e60, 0x3b3669 };
        w.glow = new int[] { 0x7a4038, 0xc9702f, 0x7a4a60 };
        w.arch = new int[] { 0x2c2852, 0x9a95b8, 0x676290 };
        w.vine = new int[] { 0x5c9a5a, 0x2f5a4a, 0xe0507a, 0xa02c56 };
        w.room = new int[] { 0x120f3c, 0x201c56, 0x1a164a, 0x3f2a4a, 0x70404a, 0x3c2c5e };
    }
    private static void secondLight(GuideWorld w) {
        w.day = new int[] { 0xf4dccb, 0xd9c0cc, 0xb4a5cc, 0x908bc4, 0x7175b4 };
        w.evening = new int[] { 0xffa050, 0xe0604a, 0xa63a54, 0x64305e, 0x342a5c };
        w.above = new int[] { 0x5f64a6, 0x7d7fba, 0x120e3a, 0x241a4e };
        w.night = new int[] { 0x15133f, 0x1e1a52, 0x2c2264, 0x412b70, 0x5c3674 };
        w.moon = new int[] { 0x4a3478, 0xf2d8d0, 0xffe6c0, 0xdcb49c };
        w.stars = 0.5;
        w.ridge = new int[] { 0x8a6a9c, 0x4c3a74, 0x352a60 };
        w.hill = new int[] { 0xc0a45c, 0x74704e, 0x8a8c70, 0x4a4c54, 0x36364c, 0x26263e };
        w.woods = new int[] { 0x17123a, 0x17123a, 0x5a3258, 0x3a2348, 0x8a4a5c };
    }
    private static void secondWeather(GuideWorld w) {
        w.lights = new int[] { 0x5a57a4, 0x46458f };
        w.lit = 0.8;
        w.length = 7;
        w.clouds = new int[] { 0x6a4a84, 0x3c2c66 };
        w.veils = new int[] { 0xc8b4cc, 0xa496c0 };
    }
    /** What stands for something: the wild rose. */
    private static void secondThings(GuideWorld w) {
        w.chest(IRON_CHEST, "iIrvGLq", "StnnSwt");
        w.coin = ROSE_COIN;
        w.small = SMALL_ROSE_COIN;
        w.owls(SCARF);
    }
    private static void secondMarks(GuideWorld w) {
        w.own.put(GuideArt.GLASS, IRON_GLASS);
        w.own.put(GuideArt.TROPHY, IRON_CUP);
        w.frame = "iiI";
        w.crumbs = new String[] { ".XXXX.XXXXXXXX..XXXX..XXXXXXXX.XXXX.", ".XXX.XXXXXXX.XXXXXXX.XXX.", "XXXXX..XX..XXXXX" };
        w.mark = ROSE;
    }

    /** W: the land, its light and its weather; S: the small things; WS: of both what is seen first, without the weather and the marks. */
    private static final String WAY = System.getProperty("guide.world", "");
    private static final GuideWorld NONE = new GuideWorld(0, null);
    private static final GuideWorld[] WORLDS = {
            NONE,
            world(1, GuideWorld::firstLand, GuideWorld::firstLight, GuideWorld::firstWeather, GuideWorld::firstThings, GuideWorld::firstMarks),
            world(2, GuideWorld::secondLand, GuideWorld::secondLight, GuideWorld::secondWeather, GuideWorld::secondThings, GuideWorld::secondMarks) };
    @SafeVarargs private static GuideWorld world(int id, Consumer<GuideWorld>... of) {
        return new GuideWorld(id, w -> { for (int i = 0; i < of.length; i++) if (WAY.equals("W") && i < 3 || WAY.equals("S") && i > 2 || WAY.equals("WS") && i != 2 && i != 4) of[i].accept(w); });
    }
    /** A game that has none yet has the look that belongs to none. */
    static GuideWorld of(int game) { return game > 0 && game < WORLDS.length ? WORLDS[game] : NONE; }

    /** The chest, and what becomes of it: opened while light comes out, and missed, with the inks from as those in to. */
    private void chest(String shut, String from, String to) {
        String[] r = shut.split("\n");
        String foot = String.join("\n", r[7], r[8], r[9], r[10], r[11], r[12]), seam = "\nnLwwwwwLLwwwwwLn\n";
        own.put(GuideArt.CHEST, shut);
        own.put(GuideArt.MISSED, GuideArt.swap(shut, from, to));
        own.put(GuideArt.AJAR, String.join("\n", r[0], r[1], r[2], r[3], r[4], r[5]) + seam + r[6] + "\n" + foot);
        own.put(GuideArt.LIGHT, String.join("\n", r[0], "." + r[1].substring(1, 15) + ".", ".n" + r[4].substring(2, 14) + "n.", ".nnnnnnnnnnnnnn.", ".nLLwwwwwwwwLLn.", "nLLwwwwwwwwwwLLn", "nGLLLLLLLLLLLLqn", "nnnnnnnnnnnnnnnn") + "\n" + foot);
        GuideMoves.dress(own, shut);
    }
    /** The owl wears it in each of its pictures, from its neck on. */
    private void owls(String wears) {
        for (String of : new String[] { GuideArt.AWAKE, GuideArt.ASLEEP, GuideArt.DROWSY, GuideArt.BLINK, GuideArt.BREATH }) own.put(of, GuideArt.over(of, wears, 0, 12));
        String cut = own.get(GuideArt.ASLEEP);
        own.put(GuideArt.ASLEEP.substring(GuideArt.width(GuideArt.ASLEEP) + 1), cut.substring(GuideArt.width(cut) + 1));
    }

    // ---- the drawings ----

    /** White and gold, with a crystal for a lock. */
    private static final String GEM_CHEST = """
            ...nnnnnnnnnn...
            .nnGLWWWWWWLGnn.
            nWWGLWWWWWWLGSSn
            nWSGLSSSSSSLGSsn
            nSSGLSSSSSSLGssn
            nGGGGGnnnnGGGGqn
            nnnnnnncCnnnnnnn
            nGGGGGnCDnGGGGqn
            nWSGLSnnnnSLGSsn
            nWSGLSSSSSSLGSsn
            nSsGLssssssLGssn
            nqqqqqqqqqqqqqqn
            nnnnnnnnnnnnnnnn""";
    /** Bound in iron, in the red of the rose. */
    private static final String IRON_CHEST = """
            nnnnnnnnnnnnnnnn
            niiiiiiiiiiiiiIn
            nirrirrrrrrirrIn
            nivvivvvvvvivvIn
            nivvivvvvvvivvIn
            niiiiinnnniiiiIn
            nnnnnnnLGnnnnnnn
            niiiiinGqniiiiIn
            nirrirnnnnrirrIn
            nivvivvvvvvivvIn
            nivvivvvvvvivvIn
            nIIIIIIIIIIIIIIn
            nnnnnnnnnnnnnnnn""";
    private static final String GEM_GLASS = """
            .kkkkkkkkkkkk.
            kGLLLLLLLLLLGk
            kqqqqqqqqqqqqk
            .kGkkkkkkkkGk.
            .kGkCCCCCckGk.
            ..kWCCCCcCWk..
            ...kWCCcCWk...
            ....kWCCWk....
            .....kWWk.....
            .....kWWk.....
            ....kWkCWk....
            ...kWkkCkWk...
            ..kWkkkCkkWk..
            .kGkkcCCCkkGk.
            .kGcCCCCCDDGk.
            kGLLLLLLLLLLGk
            kqqqqqqqqqqqqk
            .kkkkkkkkkkkk.""";
    private static final String IRON_GLASS = """
            .kkkkkkkkkkkk.
            kiiiiiiiiiiiIk
            kIIIIIIIIIIIIk
            .kikkkkkkkkik.
            .kikGGGGGqkik.
            ..kWGGGGGqWk..
            ...kWGGGqWk...
            ....kWGqWk....
            .....kWWk.....
            .....kWWk.....
            ....kWkGWk....
            ...kWkkGkWk...
            ..kWkkkGkkWk..
            .kikkGGGqkkik.
            .kiGGGGGGqqik.
            kiiiiiiiiiiiIk
            kIIIIIIIIIIIIk
            .kkkkkkkkkkkk.""";
    private static final String GEM_CUP = """
            ...nnnnnnnnn...
            .nnLGGGGGGGqnn.
            nGGLGGncnGGqGGn
            nGnLGncCCnGqnGn
            nGnLGncCDnGqnGn
            .nGLGnCCDnGqGn.
            ..nGLGnDnGqGn..
            ...nLGGGGGqn...
            ....nLGGGqn....
            .....nLGqn.....
            .....nLGqn.....
            ....nLGGGqn....
            ...nWWSSSSsn...
            ...nWSSSSssn...
            ....nnnnnnn....""";
    private static final String IRON_CUP = """
            ...nnnnnnnnn...
            .nnLGGGGGGGqnn.
            nGGLGGvvvGGqGGn
            nGnLGvrrrvGqnGn
            nGnLGvrGrvGqnGn
            .nGLGvrrrvGqGn.
            ..nGLGvvvGqGn..
            ...nLGGlGGqn...
            ....nLllGqn....
            .....nLGqn.....
            .....nLGqn.....
            ....nLGGGqn....
            ...niiiiiiIn...
            ...nIIIIIIIn...
            ....nnnnnnn....""";
    /** What the band wears. */
    private static final String GEM = """
            ....n....
            ...ncn...
            ..ncwCn..
            .nccCCDn.
            ncwcCCDDn
            ncwcCCDDn
            ncccCCDDn
            nccCCCDDn
            ncCCCDDDn
            .nCCCDDn.
            ..nCCDn..
            ...nDn...
            ....n....""";
    private static final String ROSE = """
            ...nnnnnn....
            ..nrrrrrvnn..
            .nrrvvvvrrvn.
            nrrvrrrrvrrvn
            nrvrrvvrrvrvn
            nrvrvrrvrvrvn
            nrvrrvvvrvrvn
            nvrvrrrrrvvn.
            .nvrvvvvvvvn.
            ..nnvvvvvnnn.
            .nllnnnnnlen.
            ..nelnnnlen..
            ...nnn.nnn...""";
    /** What the owl wears, from the row of its neck on. */
    private static final String PENDANT = """
            ...GG......GG...
            .....GG..GG.....
            .......cC.......
            .......CD.......""";
    private static final String SCARF = """
            .rrrrrrrrrrrrrv.
            .vvrrrrrrrrrvvv.
            ..........rrv...
            ..........rrv...
            ...........rv...""";
    private static final String GEM_COIN = """
            .......GGq.......
            .....GGLLLGq.....
            ...GGLLGGGLLGq...
            .GGLLGGGGGGGLLGq.
            .GLGGGGGGGGGGGqq.
            .GLGGGGGGGGGGGqq.
            .GLGGGGGGGGGGGqq.
            .GLGGGGGGGGGGGqq.
            .GLGGGGGGGGGGGqq.
            .GLGGGGGGGGGGGqq.
            .GLGGGGGGGGGGGqq.
            .GLGGGGGGGGGGGqq.
            .GqGGGGGGGGGGGqq.
            .qqqqGGGGGGGqqqq.
            ...qqqqGGGqqqq...
            .....qqqqqqq.....
            .......qqq.......""";
    private static final String SMALL_GEM_COIN = """
            .....GGq.....
            ...GGLLLGq...
            .GGLLGGGLLGq.
            GLLGGGGGGGLqq
            GLGGGGGGGGGqq
            GLGGGGGGGGGqq
            GLGGGGGGGGGqq
            GLGGGGGGGGGqq
            GLGGGGGGGGGqq
            qqqGGGGGGGqqq
            .qqqqGGGqqqq.
            ...qqqqqqq...
            .....qqq.....""";
    private static final String ROSE_COIN = """
            ...GGGq...GGGq...
            ..GLLLLGGGLLLqq..
            .GLGGGGLLLGGGGqq.
            GLGGGGGGGGGGGGGqq
            GLGGGGGGGGGGGGGqq
            GLGGGGGGGGGGGGGqq
            qLGGGGGGGGGGGGGqq
            .GLGGGGGGGGGGGqq.
            .GLGGGGGGGGGGGqq.
            .GLGGGGGGGGGGGqq.
            GLGGGGGGGGGGGGGqq
            GLGGGGGGGGGGGGGqq
            GLGGGGGGGGGGGGGqq
            qqGGGGGGGGGGGGGqq
            .qqGGGGqqqGGGGqq.
            ..qqqqqqqqqqqqq..
            ...qqqq...qqqq...""";
    private static final String SMALL_ROSE_COIN = """
            ..GGGq.GGGq..
            .GLLLLGLLLqq.
            GLGGGGLGGGGqq
            GLGGGGGGGGGqq
            GLGGGGGGGGGqq
            qLGGGGGGGGGqq
            .GLGGGGGGGqq.
            GLGGGGGGGGGqq
            GLGGGGGGGGGqq
            GLGGGGGGGGGqq
            qqGGGGqGGGGqq
            .qqqqqqqqqqq.
            ..qqqq.qqqq..""";
    /** What grows there. */
    private static final String ROUND_TREE = """
            ...kkk...
            ..kssdkk.
            .kssddssk
            kssddsddk
            ksddddmdk
            kdddmdddk
            kdmddmmmk
            .kdmmmmk.
            ..kkbbk..
            ...kbbk..
            ....kk...""";
    private static final String LEAN_TREE = """
            ....k....
            ...ksk...
            ...kdmk..
            ..ksdmk..
            ..kddmk..
            .ksddmmk.
            .kddmmk..
            ..kdmmk..
            ...kbk...
            ...kbk...
            ....k....""";
    /** The water between the islands. */
    private static final String SWELL = """
            ...............
            ...ddddd.......
            ddd.....dddd...
            ............ddd
            ...............""";
    private static final String GLITTER = """
            ...............
            ...ddd..d......
            .d...ddddd..d..
            ...dd....ddd...
            ...............""";
}
