package org.ffpr.android;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * What the pages of the guide are made of in each game: a season, a time of day, stone and plants, and a chest, a coin and an owl that go with them. Everything that can
 * differ is a field here; as the fields stand they are the look of no game, and a game says only what is different in it. The pages, their words and where things stand are
 * the same in all six: GuideScene and GuideView ask this table and know no game. A look is a mood and tells nothing of what happens in its game.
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
    /** For the inks n, k, d, m, s and b of the trees, and of the woods at night; for n, k, d, m and s of the mountains. */
    int[] leaves = { 0x123a3a, 0x123a3a, 0x4d9a68, 0x2c6f5a, 0x7cc07e, 0x2c6f5a }, woods = { 0x0f1654, 0x0f1654, 0x26357e, 0x1b2870, 0x3c50b0, 0x1b2870 };
    int[] stone = { 0x2a2f5e, 0x2a2f5e, 0xa3a0c4, 0x6d6c9c, 0xdcd9ee };
    /** For the inks W, S, s, d, G of the houses; null: their own. */
    int[] houses;
    /** The water around an island from far to near, the line between two of its bands, the foam, and the waves out on the open sea. */
    int[] shoals = { 0x1c2a80, 0x243592, 0x3047a8 };
    int ripple = 0x2f429f, foam = 0xc3cff2, wave = 0x3a4fae;
    /** How long and how high the bays of those bands are, and how deep: long and low is a swell. */
    double[] bays = { 6, 6, 5 };
    /** Mist: before the mountains, and in long bands over the water around an island; none: the air is clear. */
    int[] mist = {};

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
    /** Moss on its stones, more of it near the ground: on their upper edge and in the joints; none: they are bare. */
    int[] moss = {};

    // ---- the night, and the wall with the shelves ----

    int[] night = { 0x121a5f, 0x182372, 0x1f2d86, 0x283b9b, 0x3047a8 };
    /** The moon: its halo, its rim, its face, its spots. */
    int[] moon = { 0x2f429f, 0xdce3fa, 0xfff0be, 0xe0d3a4 };
    double stars = 1.4;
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

    private GuideWorld(int id, Consumer<GuideWorld> what) { this.id = id; what.accept(this); }

    /** The same drawing as this game has it. */
    String art(String of) { return own.getOrDefault(of, of); }
    String medal(String sign, boolean earned) { return GuideArt.medal(coin, sign, earned); }
    String smallMedal(String sign, boolean earned) { return GuideArt.medal(small, sign, earned); }

    // ---- the games ----

    /** A bright morning in summer: a clear shallow sea, white stone and gold. */
    private static void first(GuideWorld w) {
        w.grass = new int[] { 0xa6dc72, 0x74c263, 0x4aa65e, 0xf2e2ac, 0xfff6d2 };
        w.marsh = new int[] { 0x86c07a, 0x5aa274, 0x3b8570, 0xc8cf98, 0xe6e8ba };
        w.cliff = new int[] { 0xe9e0c8, 0xb9ae9e, 0x7f86a8 };
        w.flowers = new int[] { 0xffffff, 0xffe27a };
        w.blooms = 3;
        w.leaves = new int[] { 0x17503f, 0x17503f, 0x5cb85c, 0x348f55, 0xa8e078, 0x348f55 };
        w.stone = new int[] { 0x3a4a86, 0x3a4a86, 0xc6d4f4, 0x8ea2d8, 0xffffff };
        w.houses = new int[] { 0xffffff, 0xe2e6f6, 0xb2bce4, 0x8894cc, 0xffd66e };
        w.shoals = new int[] { 0x22509c, 0x2f86be, 0x62c4d8 };
        w.ripple = 0x3a78bc;
        w.foam = 0xeafcff;
        w.wave = 0x3f7cc4;
        w.bays = new double[] { 8, 7, 4 };
        w.day = new int[] { 0xfff4d0, 0xd4f0fa, 0xa6dcfa, 0x7cc4fa, 0x5aa8f0 };
        w.above = new int[] { 0x4c9ae8, 0x7cc4fa, 0x101a5c, 0x1a2878 };
        w.block = new int[] { 26, 11, 13 };
        w.merlon = 0;
        w.wall = new int[] { 0xe8eefc, 0x2b3f92, 0x6a82d2, 0x4660b8, 0x4e69c2 };
        w.glow = new int[] { 0xa87a5a, 0xf0c070, 0x9a88a8 };
        w.arch = new int[] { 0x7489d8, 0xffffff, 0xc6d2f2 };
        w.night = new int[] { 0x101c66, 0x14287c, 0x1a3890, 0x224ca4, 0x2e66b8 };
        w.moon = new int[] { 0x2a56a8, 0xffffff, 0xfff6d6, 0xeadfb4 };
        w.stars = 2.2;
        w.ridge = new int[] { 0x5fa8d4, 0x24609f, 0x1b4b8e };
        w.shore = true;
        w.hill = new int[] { 0xd8e07a, 0x6cc068, 0x8fd880, 0x3b8f60, 0x24685c, 0x174a4c };
        w.woods = new int[] { 0x0f1f5c, 0x0f1f5c, 0x2a5a94, 0x1c4078, 0x4c8cc0, 0x1c4078 };
        w.room = new int[] { 0x111a60, 0x1c2a7c, 0x17226c, 0x4a4470, 0x7a5e64, 0x3e4488 };
        w.board = new int[] { 0xc6d2f2, 0x7489d8 };
        w.grows(ROUND_TREE, GLITTER);
        w.chest(CRYSTAL_CHEST, 'S', "GLqWSsCcD", "SwtnnnnSn");
        w.coins(HEXAGON_COIN, SMALL_HEXAGON_COIN);
        w.owls(PENDANT);
    }
    /** A late evening in autumn: a cold coast of dark rock, trees turning red, and wild roses. */
    private static void second(GuideWorld w) {
        w.grass = new int[] { 0xb4b070, 0x8a9464, 0x64745c, 0xa8a0c4, 0xe0d8ec };
        w.marsh = new int[] { 0x969672, 0x707a68, 0x545f60, 0x9490b0, 0xc4c0d8 };
        w.cliff = new int[] { 0x7a749c, 0x545078, 0x38335c };
        w.flowers = new int[] { 0xe0507a, 0xb03060 };
        w.blooms = 5;
        w.leaves = new int[] { 0x3a1a34, 0x3a1a34, 0xb4523c, 0x7a3440, 0xe08a4c, 0x7a3440 };
        w.stone = new int[] { 0x221f46, 0x221f46, 0x857fac, 0x575279, 0xb8b2d4 };
        w.houses = new int[] { 0xcfcbe0, 0xa7a2c4, 0x7a749e, 0x575280, 0xffb04e };
        w.shoals = new int[] { 0x1a1f66, 0x24266f, 0x34337c };
        w.ripple = 0x2e2f74;
        w.foam = 0xa4a2d0;
        w.wave = 0x4a4a98;
        w.bays = new double[] { 15, 2.2, 7 };
        w.day = new int[] { 0xf4dccb, 0xd9c0cc, 0xb4a5cc, 0x908bc4, 0x7175b4 };
        w.evening = new int[] { 0xffa050, 0xe0604a, 0xa63a54, 0x64305e, 0x342a5c };
        w.above = new int[] { 0x5f64a6, 0x7d7fba, 0x120e3a, 0x241a4e };
        w.block = new int[] { 13, 8, 5 };
        w.rough = true;
        w.merlon = 11;
        w.notch = 6;
        w.wall = new int[] { 0x8883ae, 0x19173f, 0x4b4678, 0x322e60, 0x3b3669 };
        w.glow = new int[] { 0x7a4038, 0xc9702f, 0x7a4a60 };
        w.arch = new int[] { 0x2c2852, 0x9a95b8, 0x676290 };
        w.vine = new int[] { 0x5c9a5a, 0x2f5a4a, 0xe0507a, 0xa02c56 };
        w.night = new int[] { 0x15133f, 0x1e1a52, 0x2c2264, 0x412b70, 0x5c3674 };
        w.moon = new int[] { 0x4a3478, 0xf2d8d0, 0xffe6c0, 0xdcb49c };
        w.stars = 0.5;
        w.ridge = new int[] { 0x8a6a9c, 0x4c3a74, 0x352a60 };
        w.hill = new int[] { 0xc0a45c, 0x74704e, 0x8a8c70, 0x4a4c54, 0x36364c, 0x26263e };
        w.woods = new int[] { 0x17123a, 0x17123a, 0x5a3258, 0x3a2348, 0x8a4a5c, 0x3a2348 };
        w.room = new int[] { 0x120f3c, 0x201c56, 0x1a164a, 0x3f2a4a, 0x70404a, 0x3c2c5e };
        w.board = new int[] { 0x8e8caa, 0x4c4a6a };
        w.grows(LEAN_TREE, SWELL);
        w.chest(IRON_CHEST, 'h', "piIhHGLq", "SStnnSwt");
        w.coins(ROSE_COIN, SMALL_ROSE_COIN);
        w.owls(SCARF);
    }
    /** A soft early day in spring: trees in blossom, pale stone with a touch of rose, and fresh grass. */
    private static void third(GuideWorld w) {
        w.grass = new int[] { 0xcfe08a, 0x9fcf80, 0x74b377, 0xe9d6c2, 0xf8ece0 };
        w.marsh = new int[] { 0xa9c892, 0x7eae86, 0x5c9480, 0xcdbfae, 0xe6dccc };
        w.cliff = new int[] { 0xd9b8b0, 0xa98a94, 0x746a8c };
        w.flowers = new int[] { 0xffffff, 0xf6bccd };
        w.blooms = 5;
        w.leaves = new int[] { 0x6a3a58, 0x6a3a58, 0xf0a9c0, 0xcf7f9f, 0xfcd9e2, 0x8a5a58 };
        w.stone = new int[] { 0x4a4478, 0x4a4478, 0xc3b6dc, 0x9588b8, 0xf0e8f6 };
        w.houses = new int[] { 0xfff4ec, 0xf0dcd8, 0xcdb6c4, 0x9c86a4, 0xffd66e };
        w.shoals = new int[] { 0x203a88, 0x2c5e98, 0x5a9ab4 };
        w.ripple = 0x34609c;
        w.foam = 0xe8f4f6;
        w.wave = 0x4a78b0;
        w.bays = new double[] { 10, 4, 5 };
        w.day = new int[] { 0xfff0d8, 0xfbdcd8, 0xd8dcee, 0xaccdf0, 0x8cb8ea };
        w.evening = new int[] { 0xffd9a0, 0xf4a892, 0xc986a4, 0x8c74b4, 0x5f62ac };
        w.above = new int[] { 0x7fa8e4, 0xa4c6f0, 0x161a5c, 0x262a74 };
        w.block = new int[] { 18, 9, 9 };
        w.merlon = 9;
        w.notch = 4;
        w.wall = new int[] { 0xf0e2f0, 0x3a3474, 0x8d82c0, 0x6a60a4, 0x7268ac };
        w.glow = new int[] { 0xa0685c, 0xf0b070, 0xa07c98 };
        w.arch = new int[] { 0x6f5f90, 0xf8ece4, 0xd8c0c4 };
        w.vine = new int[] { 0x8cc870, 0x4a8a5c, 0xfcd9e2, 0xf0a9c0 };
        w.night = new int[] { 0x141a58, 0x1a2468, 0x243278, 0x34468e, 0x4a5ea2 };
        w.moon = new int[] { 0x3a4a98, 0xf2eef8, 0xfff2d8, 0xe6d8b8 };
        w.stars = 1.2;
        w.ridge = new int[] { 0x8fa0cc, 0x4a5c98, 0x36447e };
        w.hill = new int[] { 0xe0e08c, 0x86c078, 0xb8dc94, 0x4c8c70, 0x2f665e, 0x1d4850 };
        w.woods = new int[] { 0x2a2050, 0x2a2050, 0x9a6a9c, 0x6a4a80, 0xc89cc0, 0x3a2c5c };
        w.room = new int[] { 0x17144f, 0x2a256e, 0x221e60, 0x4a3a64, 0x80586a, 0x403a80 };
        w.board = new int[] { 0xe2c4b8, 0x9a7484 };
        w.grows(BLOSSOM_TREE, GuideArt.WAVE);
        w.chest(BIRCH_CHEST, 'P', "yYpPzfLGq", "StnnSSwSt");
        w.coins(BLOSSOM_COIN, SMALL_BLOSSOM_COIN);
        w.owls(GARLAND);
    }
    /** A clear day in winter: snow on the ground and on the firs, slate, and lit windows. */
    private static void fourth(GuideWorld w) {
        w.grass = new int[] { 0xffffff, 0xe4eefa, 0xc4d6ee, 0xaebfd8, 0xf4f9ff };
        w.marsh = new int[] { 0xdfe9ee, 0xb9cad6, 0x94a9be, 0x8d9cb4, 0xd2deea };
        w.cliff = new int[] { 0x7f90b4, 0x596a94, 0x3d4a76 };
        w.leaves = new int[] { 0x12303c, 0x12303c, 0x2f6a68, 0x1f4a52, 0xf4f9ff, 0x3a2c34 };
        w.stone = new int[] { 0x2c3868, 0x2c3868, 0x9db0d4, 0x6a7cac, 0xffffff };
        w.houses = new int[] { 0xa8b4cc, 0x8794b4, 0x64719a, 0x46527e, 0xffc860 };
        w.shoals = new int[] { 0x1b3276, 0x2a5090, 0x4f82b4 };
        w.ripple = 0x2c4a90;
        w.foam = 0xdff0fb;
        w.wave = 0x5a80b8;
        w.bays = new double[] { 7, 5, 3 };
        w.day = new int[] { 0xfdf0e0, 0xe6ecf6, 0xc8dcf2, 0xaacaec, 0x90b6e2 };
        w.evening = new int[] { 0xffdca8, 0xf0b0a0, 0xb890b8, 0x7880bc, 0x5068a8 };
        w.above = new int[] { 0x86aee0, 0xb0cef0, 0x0e1850, 0x1c2c6c };
        w.block = new int[] { 22, 9, 11 };
        w.merlon = 8;
        w.wall = new int[] { 0xffffff, 0x1d2a5c, 0x6f80b0, 0x4b5a8c, 0x546496 };
        w.glow = new int[] { 0x8a5a50, 0xe0a060, 0x7a6a8c };
        w.arch = new int[] { 0x3a4878, 0xf4f9ff, 0xa4b4d4 };
        w.night = new int[] { 0x0d1a50, 0x14265f, 0x1d3672, 0x2a4a86, 0x3e629c };
        w.ridge = new int[] { 0xf0f6ff, 0x7a90c0, 0x52689c };
        w.hill = new int[] { 0xfff0c8, 0xdfe8f4, 0xffffff, 0x9db4d8, 0x6a84b4, 0x46608e };
        w.woods = new int[] { 0x0c2036, 0x0c2036, 0x2c5a64, 0x1c3e4c, 0xb8cce4, 0x1c3e4c };
        w.room = new int[] { 0x101a4c, 0x24306c, 0x1a255c, 0x3f3858, 0x6e5460, 0x343c70 };
        w.board = new int[] { 0x8a6a5c, 0x553f42 };
        w.grows(GuideArt.TREE, FLOES);
        w.chest(SNOW_CHEST, 'a', "WSaZwLGq", "StnnSwSt");
        w.coins(FLAKE_COIN, SMALL_FLAKE_COIN);
        w.owls(WOOL);
    }
    /** An afternoon in late summer under a pale sky: ripe fields, dark cypresses, sandstone. */
    private static void fifth(GuideWorld w) {
        w.grass = new int[] { 0xf4d878, 0xdcb654, 0xb8983f, 0xc8a46a, 0xf6e2ae };
        w.marsh = new int[] { 0xcfc070, 0xa39c55, 0x7c8048, 0xa8905e, 0xd8c898 };
        w.cliff = new int[] { 0xc88a58, 0x945c48, 0x5c4458 };
        w.flowers = new int[] { 0xfff4d0, 0xa8b85c };
        w.blooms = 3;
        w.leaves = new int[] { 0x1c3c2c, 0x1c3c2c, 0x4c7c44, 0x30593a, 0x84a858, 0x5a3a2c };
        w.stone = new int[] { 0x4a3a5c, 0x4a3a5c, 0xc4a490, 0x8e7074, 0xecd4b4 };
        w.houses = new int[] { 0xfbe8c8, 0xe8c89c, 0xbc9478, 0x865f5c, 0xffe08a };
        w.shoals = new int[] { 0x1c3490, 0x1f55a6, 0x3a86bc };
        w.ripple = 0x2a4ea4;
        w.foam = 0xf6efdc;
        w.wave = 0x3f68ba;
        w.bays = new double[] { 12, 3, 5 };
        w.day = new int[] { 0xfff8e0, 0xf4f0dc, 0xdce8ec, 0xb8d4f0, 0x92bcea };
        w.evening = new int[] { 0xffc860, 0xf0985c, 0xc07080, 0x7c5a98, 0x4c4c9c };
        w.above = new int[] { 0x78a8e4, 0xb0ccee, 0x121a58, 0x202870 };
        w.block = new int[] { 11, 6, 5 };
        w.merlon = 0;
        w.wall = new int[] { 0xf6e2ae, 0x232a66, 0x6a78b4, 0x4e5a98, 0x46528e };
        w.glow = new int[] { 0x9a6040, 0xf0b058, 0x8c6c80 };
        w.arch = new int[] { 0x8a6048, 0xf6deac, 0xd4a868 };
        w.night = new int[] { 0x181c58, 0x22266a, 0x34327a, 0x4e4488, 0x725c92 };
        w.moon = new int[] { 0x4a4490, 0xf6e8d8, 0xffeec0, 0xe4cc98 };
        w.stars = 1;
        w.ridge = new int[] { 0xc8a880, 0x6a5880, 0x4a406c };
        w.hill = new int[] { 0xf8dc80, 0xc09c4c, 0xe0c068, 0x84703e, 0x56503c, 0x343848 };
        w.woods = new int[] { 0x161c40, 0x161c40, 0x3c5a54, 0x284044, 0x607c5c, 0x284044 };
        w.room = new int[] { 0x181a50, 0x282c70, 0x20245f, 0x54406a, 0x86604c, 0x443c70 };
        w.board = new int[] { 0xc8904c, 0x7c4c2c };
        w.grows(CYPRESS, SWELL);
        w.chest(GREEN_CHEST, 'o', "oOpPLGq", "nnStwSt");
        w.coins(LOAF_COIN, SMALL_LOAF_COIN);
        w.owls(SHEAF);
    }
    /** A cool early morning with mist over the water and the hills: wet dark stone, moss, muted green. */
    private static void sixth(GuideWorld w) {
        w.grass = new int[] { 0x86a890, 0x648c7c, 0x4a7068, 0x7c8c8c, 0xb4c4c0 };
        w.marsh = new int[] { 0x74988c, 0x547c76, 0x3e6260, 0x748484, 0xa4b4b0 };
        w.cliff = new int[] { 0x5c6e78, 0x425464, 0x324058 };
        w.leaves = new int[] { 0x14343a, 0x14343a, 0x548474, 0x36605a, 0x84a890, 0x46403e };
        w.stone = new int[] { 0x243a54, 0x243a54, 0x6e8698, 0x4a6278, 0xa8bcc6 };
        w.houses = new int[] { 0x94a8b4, 0x748a9a, 0x546a80, 0x3a4e68, 0xffd68e };
        w.shoals = new int[] { 0x1f386a, 0x2c4c78, 0x44688c };
        w.ripple = 0x2b4874;
        w.foam = 0xb4c8d4;
        w.wave = 0x4a6c90;
        w.bays = new double[] { 14, 3, 5 };
        w.mist = new int[] { 0x34528a, 0x26407a };
        w.day = new int[] { 0xf6eedc, 0xe4eae6, 0xccdada, 0xb0c6cc, 0x98b2be };
        w.evening = new int[] { 0xffd8a4, 0xe8a894, 0xa48ca4, 0x687a9c, 0x425c84 };
        w.above = new int[] { 0x90acbe, 0xb8ccd2, 0x0e2048, 0x223c60 };
        w.block = new int[] { 15, 9, 6 };
        w.rough = true;
        w.merlon = 8;
        w.notch = 4;
        w.wall = new int[] { 0x90a8b8, 0x122642, 0x4a667e, 0x2c465e, 0x38546c };
        w.moss = new int[] { 0x6e9074, 0x456a60 };
        w.glow = new int[] { 0x74584c, 0xd0965e, 0x5c6878 };
        w.arch = new int[] { 0x22405a, 0xa8bcc6, 0x6c8698 };
        w.night = new int[] { 0x0e1e44, 0x142a52, 0x1e3a60, 0x2c4e72, 0x426686 };
        w.moon = new int[] { 0x34587e, 0xdce6e8, 0xf4ecd0, 0xd0ceb4 };
        w.stars = 0.5;
        w.ridge = new int[] { 0x7c98ac, 0x3c5c7a, 0x2a4664 };
        w.hill = new int[] { 0xc0cc90, 0x64907c, 0x8cac94, 0x40706a, 0x2c5558, 0x1c3c4a };
        w.woods = new int[] { 0x10283c, 0x10283c, 0x38606a, 0x264a58, 0x5c8486, 0x264a58 };
        w.room = new int[] { 0x10223e, 0x283e5a, 0x1c304c, 0x3c4258, 0x685a5c, 0x344860 };
        w.board = new int[] { 0x9c8c80, 0x5e5450 };
        w.grows(WILLOW, CALM);
        w.chest(PEWTER_CHEST, 'T', "TUEFLGq", "nnSnwSt");
        w.coins(LEAF_COIN, SMALL_LEAF_COIN);
        w.owls(LEAVES);
    }

    /** What belongs to no game. */
    static final GuideWorld PLAIN = new GuideWorld(0, w -> { });
    private static final GuideWorld[] WORLDS = { PLAIN, new GuideWorld(1, GuideWorld::first), new GuideWorld(2, GuideWorld::second), new GuideWorld(3, GuideWorld::third), new GuideWorld(4, GuideWorld::fourth), new GuideWorld(5, GuideWorld::fifth), new GuideWorld(6, GuideWorld::sixth) };
    static GuideWorld of(int game) { return game > 0 && game < WORLDS.length ? WORLDS[game] : PLAIN; }

    private void grows(String tree, String wave) {
        own.put(GuideArt.TREE, tree);
        own.put(GuideArt.WAVE, wave);
    }
    private void coins(String coin, String small) {
        this.coin = coin;
        this.small = small;
    }
    /** The chest, its box of this ink, and what becomes of it: opened while light comes out, and missed, with the inks from as those in to. */
    private void chest(String shut, char box, String from, String to) {
        String[] r = shut.split("\n");
        String foot = String.join("\n", r[7], r[8], r[9], r[10], r[11], r[12]), seam = "\nnLwwwwwLLwwwwwLn\n";
        own.put(GuideArt.CHEST, shut);
        own.put(GuideArt.MISSED, GuideArt.swap(shut, from, to));
        own.put(GuideArt.AJAR, String.join("\n", r[0], r[1], r[2], r[3], r[4], r[5]) + seam + r[6] + "\n" + foot);
        own.put(GuideArt.LIGHT, String.join("\n", r[0], "." + r[1].substring(1, 15) + ".", ".n" + r[4].substring(2, 14) + "n.", ".nnnnnnnnnnnnnn.", ".nLLwwwwwwwwLLn.", "nLLwwwwwwwwwwLLn", "nGLLLLLLLLLLLLqn", "nnnnnnnnnnnnnnnn") + "\n" + foot);
        GuideMoves.dress(own, shut, box);
    }
    /** The owl wears it in each of its pictures, from its neck on. */
    private void owls(String wears) {
        for (String of : new String[] { GuideArt.AWAKE, GuideArt.ASLEEP, GuideArt.DROWSY, GuideArt.BLINK, GuideArt.BREATH }) own.put(of, GuideArt.over(of, wears, 0, 12));
        String cut = own.get(GuideArt.ASLEEP);
        own.put(GuideArt.ASLEEP.substring(GuideArt.width(GuideArt.ASLEEP) + 1), cut.substring(GuideArt.width(cut) + 1));
    }

    // ---- the drawings ----

    /** White and gold, with a crystal for a lock. */
    private static final String CRYSTAL_CHEST = """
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
    /** Warm brown wood bound in iron, with a light edge. */
    private static final String IRON_CHEST = """
            nnnnnnnnnnnnnnnn
            nppppppppppppppn
            nihhihhhhhhihhIn
            nihhihhhhhhihhIn
            niHHiHHHHHHiHHIn
            niiiiinnnniiiiIn
            nnnnnnnLGnnnnnnn
            nppppinGqnippppn
            nihhihnnnnhihhIn
            nihhihhhhhhihhIn
            niHHiHHHHHHiHHIn
            nIIIIIIIIIIIIIIn
            nnnnnnnnnnnnnnnn""";
    /** Pale birch with bands of old rose, and a blossom for a lock. */
    private static final String BIRCH_CHEST = """
            ...nnnnnnnnnn...
            .nnpppppppppPnn.
            nppypppppppyPPPn
            nppypppppppyPPPn
            nPPYPPPPPPPYPPPn
            nyyyyynnnnyyyyYn
            nnnnnnnfznnnnnnn
            nyyyyynffnyyyyYn
            nppyppnnnnpyPPPn
            nppypppppppyPPPn
            nPPYPPPPPPPYPPPn
            nYYYYYYYYYYYYYYn
            nnnnnnnnnnnnnnnn""";
    /** Blue wood bound in silver, with snow on its lid. */
    private static final String SNOW_CHEST = """
            ..nnnnnnnnnnnn..
            .nwwwwwwwwwwwwn.
            nwwwwwwwwwwwwwSn
            nWwWwwWWwwwWwWSn
            nWaWaaaaaaaaWaZn
            nWWWWWnnnnWWWWSn
            nnnnnnnLGnnnnnnn
            nWWWWWnGqnWWWWSn
            nWaWaannnnaaWaZn
            nWaWaaaaaaaaWaZn
            nWZSZZZZZZZZSZZn
            nSSSSSSSSSSSSSSn
            nnnnnnnnnnnnnnnn""";
    /** Green wood, bound in linen. */
    private static final String GREEN_CHEST = """
            ..nnnnnnnnnnnn..
            .nopoooooooopon.
            noopoooooooopOOn
            noopoooooooopOOn
            nOOPOOOOOOOOPOOn
            npppppnnnnppppPn
            nnnnnnnLLnnnnnnn
            npppppnGqnppppPn
            noopoonnnnoopOOn
            noopoooooooopOOn
            nOOPOOOOOOOOPOOn
            nPPPPPPPPPPPPPPn
            nnnnnnnnnnnnnnnn""";
    /** Slats of dark teal between bands of pewter, under a high lid. */
    private static final String PEWTER_CHEST = """
            ....nnnnnnnn....
            ..nnEEEEEEEEnn..
            .nTTTTTTTTTTUUn.
            nEEEEEEEEEEEEEFn
            nTTTTTTTTTTTTUUn
            nEEEEEnnnnEEEEFn
            nnnnnnnLGnnnnnnn
            nTTTTTnGqnTTTUUn
            nTTTTTnnnnTTTUUn
            nEEEEEEEEEEEEEFn
            nUUUUUUUUUUUUUUn
            nFFFFFFFFFFFFFFn
            nnnnnnnnnnnnnnnn""";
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
    private static final String GARLAND = """
            .lf.........fl..
            ..elfll.llfle...
            ....leflfel.....""";
    private static final String WOOL = """
            .aawaawaawaawaZ.
            .ZaZZaZZaZZaZZZ.
            ....ww....ww....
            ....wS....wS....""";
    private static final String SHEAF = """
            .oooooooooooooO.
            ..OOooGooooOOO..
            ......LGL.......
            .....GLqLG......
            ......GqG.......
            .......q........""";
    private static final String LEAVES = """
            .llllle..elllll.
            ..llllewwelllle.
            ...leee..eeel...""";
    /** The coins, each in two sizes. */
    private static final String HEXAGON_COIN = """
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
    private static final String SMALL_HEXAGON_COIN = """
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
    private static final String BLOSSOM_COIN = """
            ......GGGGq......
            .....GLLLLqq.....
            ....GLGGGGGqq....
            ..GGLGGGGGGGLGq..
            .GLLGGGGGGGGGLqq.
            GLGGGGGGGGGGGGGqq
            GLGGGGGGGGGGGGGqq
            GLGGGGGGGGGGGGGqq
            qLGGGGGGGGGGGGGqq
            .GLGGGGGGGGGGGqq.
            .GLGGGGGGGGGGGqq.
            .qLGGGGGGGGGGGqq.
            ..GLGGGGGGGGGqq..
            ..GqGGGGGGGGGqq..
            ..qqqqqqqqqqqqq..
            ....qqqqqqqqq....
            .................""";
    private static final String SMALL_BLOSSOM_COIN = """
            .....GGq.....
            ....GLLqq....
            ..GGLGGGLGq..
            .GLLGGGGGLqq.
            GLGGGGGGGGGqq
            GLGGGGGGGGGqq
            qLGGGGGGGGGqq
            .GLGGGGGGGqq.
            .GLGGGGGGGqq.
            .qLGGGGGGGqq.
            ..Gqqqqqqqq..
            ..qqqqqqqqq..
            .............""";
    private static final String FLAKE_COIN = """
            .......GGq.......
            ......GLLqq......
            ..GGGGLGGGLGGGq..
            ..GLLLGGGGGLLqq..
            ..GLGGGGGGGGGqq..
            ..GLGGGGGGGGGqq..
            .GLGGGGGGGGGGGqq.
            GLGGGGGGGGGGGGGqq
            GLGGGGGGGGGGGGGqq
            qqGGGGGGGGGGGGGqq
            .qLGGGGGGGGGGGqq.
            ..GLGGGGGGGGGqq..
            ..GLGGGGGGGGGqq..
            ..GqqqGGGGGqqqq..
            ..qqqqqGGGqqqqq..
            ......qqqqq......
            .......qqq.......""";
    private static final String SMALL_FLAKE_COIN = """
            ......L......
            .....GLG.....
            ..GGGGLGGGq..
            ..GLLLLLLGq..
            ..GLGGGGGGq..
            .GGLGGGGGGqq.
            LLLLGGGGGGGqq
            .GGLGGGGGGqq.
            ..GLGGGGGGq..
            ..GGGGGGGGq..
            ..qqqqGqqqq..
            .....qqq.....
            ......q......""";
    private static final String LOAF_COIN = """
            .................
            ...GGGGGGGGGGq...
            ..GLLLLLLLLLLqq..
            .GLGGGGGGGGGGGqq.
            .GLGGGGGGGGGGGqq.
            .GLGGGGGGGGGGGqq.
            .GLGGGGGGGGGGGqq.
            .GLGGGGGGGGGGGqq.
            .GLGGGGGGGGGGGqq.
            .GLGGGGGGGGGGGqq.
            .GLGGGGGGGGGGGqq.
            .GLGGGGGGGGGGGqq.
            .GLGGGGGGGGGGGqq.
            .qqGGGGGGGGGGGqq.
            ..qqqqqqqqqqqqq..
            ...qqqqqqqqqqq...
            .................""";
    private static final String SMALL_LOAF_COIN = """
            .............
            ..GGGGGGGGq..
            .GLLLLLLLLqq.
            .GLGGGGGGGqq.
            .GLGGGGGGGqq.
            .GLGGGGGGGqq.
            .GLGGGGGGGqq.
            .GLGGGGGGGqq.
            .GLGGGGGGGqq.
            .GLGGGGGGGqq.
            .qqqqqqqqqqq.
            ..qqqqqqqqq..
            .............""";
    private static final String LEAF_COIN = """
            ......GGGGq......
            ....GGLLLLLGGGGq.
            ...GLLGGGGGLLLqq.
            ..GLGGGGGGGGGGqq.
            .GLGGGGGGGGGGGqq.
            .GLGGGGGGGGGGGqq.
            GLGGGGGGGGGGGGGqq
            GLGGGGGGGGGGGGGqq
            GLGGGGGGGGGGGGGqq
            GLGGGGGGGGGGGGGqq
            qLGGGGGGGGGGGGGqq
            .GLGGGGGGGGGGGqq.
            .qqGGGGGGGGGGGqq.
            ..qqGGGGGGGGGqq..
            ...qqqGGGGGqqq...
            ....qqqqqqqqq....
            ......qqqqq......""";
    private static final String SMALL_LEAF_COIN = """
            .....GGq.....
            ...GGLLLGGGq.
            ..GLLGGGLLqq.
            .GLGGGGGGGqq.
            .GLGGGGGGGqq.
            GLGGGGGGGGGqq
            GLGGGGGGGGGqq
            qLGGGGGGGGGqq
            .GLGGGGGGGqq.
            .qqGGGGGGGqq.
            ..qqqGGGqqq..
            ...qqqqqqq...
            .....qqq.....""";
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
    private static final String BLOSSOM_TREE = """
            ..kkkkk..
            .kssdssk.
            ksdssddsk
            kssddsdmk
            ksddmddmk
            .kmddmmk.
            ..kkbkk..
            ...kbk...
            ...kbk...
            ...kbk...
            ....k....""";
    private static final String CYPRESS = """
            ....k....
            ...ksk...
            ...ksk...
            ..ksdmk..
            ..ksdmk..
            ..ksdmk..
            ..kddmk..
            ..ksdmk..
            ..kdmmk..
            ...kbk...
            ....k....""";
    private static final String WILLOW = """
            ..kkkkk..
            .kssddsk.
            ksdsdddmk
            ksdddmdmk
            kdsdmddmk
            kdmdkdmdk
            kmdkbkmdk
            kdk.b.kmk
            .k.kbk.k.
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
    private static final String FLOES = """
            ...............
            .dddd.....ddd..
            ..dd...ddd..d..
            ......ddddd....
            ...............""";
    private static final String CALM = """
            ...............
            ..dddddddd.....
            ...............
            .......ddddd...
            ...............""";
}
