package org.ffpr.android;

final class FoeArt {
    private static final String FIRE = """
            ......n.....
            .....nRn....
            ....nRRn....
            ...nRRRRn.n.
            ..nRRqRRnnRn
            .nRRqGRRRRRn
            .nRRGGqRRRRn
            nRRqGGGqRqRn
            nRRGGLGGqRRn
            nRRGLLLGGRRn
            .nRqGLLGqRn.
            ..nnnnnnnn..""";
    private static final String ICE = """
            .....nn.....
            ....nuwn....
            ..n.nuwn.n..
            .nwnnuwnnwn.
            ..nuwuwuun..
            ..nnuwwunn..
            ..nnuwwunn..
            ..nuuwuwun..
            .nwnnuwnnwn.
            ..n.nuwn.n..
            ....nuwn....
            .....nn.....""";
    private static final String LIGHTNING = """
            .....nnnnnn.
            ....nLGGGn..
            ...nLGGGn...
            ..nLGGGn....
            .nLGGGnnnn..
            .nGGGGGGGn..
            ..nnnGGGn...
            ...nGGGn....
            ..nGGGn.....
            ..nGGn......
            .nGn........
            .nn.........""";
    private static final String EARTH = """
            ............
            .....nn.....
            ....nbbn....
            ...nBbqqn...
            ..nBbbqqqn..
            ..nbbbqqbnn.
            .nBbbqqqnBbn
            nBbbbqqnBbqn
            nbbbqqqnbbqq
            nbbqqqqnbqqq
            nqqqqqqnqqqn
            nnnnnnnnnnnn""";
    private static final String WIND = """
            .....nnnn...
            ....nWWWWn..
            ...nWnnnWWn.
            ....n...nWn.
            .nnnnnnnWWn.
            nWWWWWWWWn..
            .nnnnnnnnnn.
            nWWWWWWWWWWn
            .nnnnnnnnnWn
            ..nWWWn.nWWn
            ...nnnWWWWn.
            ......nnnn..""";
    private static final String WATER = """
            .....nn.....
            .....nun....
            ....nuun....
            ...nuuuun...
            ...nuuuun...
            ..nuwuuuun..
            .nuwuuuuuun.
            .nuwuuuuudn.
            .nuuuuuuudn.
            .nuuuuuuddn.
            ..nuddddnn..
            ...nnnnn....""";
    private static final String POISON = """
            ....nnnn....
            ....nqqn....
            ....nWWn....
            ....nWWn....
            ...nWAAWn...
            ..nWAAAAWn..
            .nWAAwAAAWn.
            .nWAwAAAAWn.
            .nWAAAAAAWn.
            .nWAAAAAAWn.
            ..nWWWWWWn..
            ...nnnnnn...""";
    private static final String LIGHT = """
            .....nn.....
            .n..nLLn..n.
            nLn.nLLn.nLn
            .nLnnnnnnLn.
            ..nnGLLGnn..
            nnnGLwwLGnnn
            LLnLwwwwLnLL
            nnnGLwwLGnnn
            ..nnGLLGnn..
            .nLnnnnnnLn.
            nLn.nLLn.nLn
            .n..nLLn..n.""";
    private static final String DARK = """
            ....nnnnn...
            ..nnSSSSWn..
            .nSSSSnnnn..
            .nSSSn......
            nSSSn.......
            nSSSn.......
            nSSSn.......
            nSSSSn....n.
            .nSSSSnnnnSn
            .nSSSSSSSSn.
            ..nnSSSSnn..
            ....nnnn....""";
    private static final String DEATH = """
            ...nnnnnn...
            ..nWWWWWWn..
            .nWWWWWWWWn.
            .nWnnWWnnWn.
            .nWnnWWnnWn.
            .nWnnWWnnWn.
            .nWWWnnWWWn.
            ..nWWWWWWn..
            ...nWnWnn...
            ...nWnWnWn..
            ...nWWWWWn..
            ....nnnnn...""";
    private static final String MIND = """
            ............
            ....nnnn....
            ..nnwwwwnn..
            .nwwnnnnwwn.
            nwwnuuuunwwn
            nwnuunnuunwn
            nwnuunnuunwn
            nwwnuuuunwwn
            .nwwnnnnwwn.
            ..nnwwwwnn..
            ....nnnn....
            ............""";
    private static final String TIME = """
            nnnnnnnnnnnn
            nqGGGGGGGGqn
            .nnnnnnnnnn.
            ..nWwwwwWn..
            ..nWLGGLWn..
            ...nWLLWn...
            ....nGWn....
            ...nWLWWn...
            ..nWwLwwWn..
            ..nWGLLGWn..
            nnnnnnnnnnnn
            nqGGGGGGGGqn""";
    private static final String ARROW = """
            .......nnnnn
            ......nwWWWn
            .......nWWWn
            .......nbWWn
            ......nbbnWn
            .....nbbn.nn
            ....nbbn....
            .nnnbbn.....
            nRRnbn......
            nRRRnn......
            .nRRRn......
            ..nnn.......""";
    private static final String CHANGE = """
            .......nn...
            .nnnnnnnAn..
            nAAAAAAAAAn.
            nAAAAAAAAAAn
            nAAnnnnnAAn.
            .nn....nAn..
            ..nun...nn..
            .nuunnnnnuun
            nuuuuuuuuuun
            .nuuuuuuuuun
            ..nunnnnnnn.
            ...nn.......""";
    private static final String GHOST = """
            ....nnnn....
            ..nnwwwwnn..
            .nwwwwwwwwn.
            .nwnnwwnnwn.
            nwwnnwwnnwwn
            nwwwwwwwwwwn
            nwwwwnnwwwwn
            nWwwwwwwwwWn
            nWWwwwwwwWWn
            nWWWWWWWWWWn
            nWnnWWWWnnWn
            .n..nnnn..n.""";
    private static final String[] ELEMENTS = { null, FIRE, ICE, LIGHTNING, EARTH, WIND, WATER, POISON, LIGHT, DARK, DEATH, MIND, TIME, ARROW, CHANGE, GHOST };

    static String element(int kind) { return kind > 0 && kind < ELEMENTS.length ? ELEMENTS[kind] : null; }
}
