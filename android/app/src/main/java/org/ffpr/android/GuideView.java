package org.ffpr.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.widget.OverScroller;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The guide on the second screen: draws what Guide says and answers the finger. It knows nothing of the games.
 * Its measures are those of a screen 1080 high, where it was drawn first; the real one is a scale.
 */
final class GuideView {
    interface Listener {
        /** The marks are wanted: the map comes to the front. */
        void onMap();
        /** The line under the map was touched: the guide comes to the front. */
        void onOpen();
        /** The level, the notice or the size of the text is another one. */
        void onChoice();
        void redraw();
    }

    static final int COUNTS = Guide.COUNTS, HINTS = Guide.HINTS, EVERYTHING = Guide.EVERYTHING;
    /** How high the line under the map is. */
    static final float STRIP = 99;
    private static final int HOME = 0, WHERE = 1, BACK = 2, PLACE = 3, NUDGE = 4, GOALS = 5, SETTINGS = 6;
    private static final int XL = 0, M = 1, S = 2, LEAST = 3;
    private static final int[][] SIZE = { { 72, 48, 38, 38 }, { 84, 58, 48, 38 } }, HIGH = { { 84, 58, 48, 48 }, { 98, 70, 58, 48 } };
    private static final float SIDE = 46, BORDER = 3.78f, TITLE = 124, WELL = 190;
    private static final int INK = DeckView.INK, DIM = DeckView.DIM, GOLD = DeckView.GOLD, DARK = DeckView.BOTTOM,
            SOFT = Color.argb(33, 255, 255, 255), DEEP = Color.argb(128, 5, 8, 44), RIM = Color.argb(153, 160, 176, 224), ROAD = Color.rgb(214, 176, 92), NIGHT = Color.rgb(6, 9, 48);

    int level = HINTS;
    boolean notice = true, large;

    private final Context context;
    private final Listener listener;
    private final TextPaint pen = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG | Paint.LINEAR_TEXT_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface plain = Typeface.create("sans-serif", Typeface.NORMAL), strong = Typeface.create("sans-serif", Typeface.BOLD);
    private final NumberFormat thousands;
    private final OverScroller scroller;
    private final Path path = new Path();
    private final List<RectF> targets = new ArrayList<>();
    private final List<Runnable> acts = new ArrayList<>();

    private Guide.Screen now = new Guide.Screen();
    private Map<Integer, Integer> looks = new HashMap<>();
    private int page = HOME, before = HOME, opened, area = -1;
    /** marked: the player wants the marks on the map; unmarked: does not, although they show unasked. */
    private boolean marked, unmarked, told, seek;
    private float scroll, most, passed;               // passed: where the way back was when a place of it was opened

    private Canvas c;
    private float s = 1, ox, oy, w, h, foot, clip;  // of the page that is being drawn: its scale, its corner on the screen, its size

    GuideView(Context context, Listener l) {
        this.context = context;
        listener = l;
        thousands = NumberFormat.getIntegerInstance(context.getResources().getConfiguration().getLocales().get(0));
        scroller = new OverScroller(context);
        line.setStyle(Paint.Style.STROKE);
        pen.setFontFeatureSettings("tnum");
    }

    // ---- what the player and the game say ----

    void show(Guide.Screen g) {
        boolean none = g.left + g.hiddenLeft == 0;
        if (g.area != area || none) marked = unmarked = false;
        if (page == WHERE && g.area != area) go(HOME);
        if (g.hint == null || now.hint == null || !g.hint.first.equals(now.hint.first)) told = false;
        area = g.area;
        now = g;
        if (!there(page)) go(HOME);
    }
    /** Whether there is something for that page to say. A touch can come just after what it was for has gone. */
    private boolean there(int page) {
        return page == NUDGE ? now.hint != null : page == WHERE ? now.left + now.hiddenLeft > 0 : page == BACK || page == PLACE ? !now.back.isEmpty() : page != GOALS || !now.goals.isEmpty();
    }
    /** How each place is drawn on the way back (GuideArt.place), by its area. */
    void looks(Map<Integer, Integer> byArea) { looks = byArea; }
    boolean ready() { return now.ready; }
    boolean last() { return now.ready && now.last; }
    boolean strip() { return now.ready && (marks() || now.strip != null); }
    boolean marks() { return now.ready && (now.left > 0 && !now.spots.isEmpty() || now.hiddenLeft > 0 && !now.hiddenSpots.isEmpty()) && (marked || level == EVERYTHING && !unmarked); }
    private void mark(boolean on) {
        marked = on && now.left + now.hiddenLeft > 0;
        unmarked = !on;
        if (on) listener.onMap();
    }
    /** Whether it needs the whole page: when there is nothing to miss, or one thing that has time, a note under the map is enough. */
    boolean whole() { return page != HOME || now.last || now.lines.size() > 1 || now.left + now.hiddenLeft > 0; }
    void home() { go(HOME); }

    private void go(int to) {
        if (!there(to)) to = HOME;
        if (to == NUDGE) before = page;
        if (to == PLACE) passed = scroll;
        boolean again = page == PLACE && to == BACK;
        page = to;
        scroll = again ? passed : 0;
        most = 0;
        seek = to == BACK && !again;
        scroller.forceFinished(true);
    }

    /** Before each drawing of the screen: nothing to touch yet. */
    void clear() {
        targets.clear();
        acts.clear();
    }
    boolean tap(float x, float y) {
        for (int i = targets.size() - 1; i >= 0; i--) if (targets.get(i).contains(x, y)) { acts.get(i).run(); return true; }
        return false;
    }
    void hold() { scroller.forceFinished(true); }
    void drag(float dy) { scroll = Math.max(0, Math.min(most, scroll + dy / s)); }
    void fling(float v) { scroller.fling(0, (int) scroll, 0, (int) (-v / s), 0, 0, 0, (int) most); }

    // ---- the parts that every page uses ----

    private void open(Canvas canvas, float left, float top, float width, float high, float scale) {
        c = canvas;
        s = scale;
        ox = left;
        oy = top;
        w = width / s;
        h = high / s;
        foot = h - 117;
        clip = 0;
        c.save();
        c.translate(ox, oy);
        c.scale(s, s);
    }
    private void touch(float l, float t, float r, float b, Runnable act) {
        t = Math.max(t, clip);
        b = Math.min(b, h);
        if (b <= t) return;
        targets.add(new RectF(ox + l * s, oy + t * s, ox + r * s, oy + b * s));
        acts.add(act);
    }
    private String say(int id, Object... with) { return context.getString(id, with); }
    private String many(int id, int n) { return context.getResources().getQuantityString(id, n, n); }

    private float size(int size) { return SIZE[large ? 1 : 0][size]; }
    private float high(int size) { return HIGH[large ? 1 : 0][size]; }
    private float wide(String t, int size, boolean bold) {
        pen.setTypeface(bold ? strong : plain);
        pen.setTextSize(size(size));
        return pen.measureText(t);
    }
    /** One line of text, its top and not its foot at y. Too long, it takes the next smaller size. align as in DeckView. Returns its width. */
    private float text(String t, float x, float y, int size, int color, boolean bold, int align, float max) {
        int i = size;
        float is = wide(t, i, bold);
        while (is > max && i < LEAST) is = wide(t, ++i, bold);
        if (is > max) {
            t = TextUtils.ellipsize(t, pen, max, TextUtils.TruncateAt.END).toString();
            is = pen.measureText(t);
        }
        pen.setColor(color);
        c.drawText(t, align < 0 ? x : align > 0 ? x - is : x - is / 2, y + high(size) / 2 + 0.342f * size(i), pen);
        return is;
    }
    private List<String> wrap(String t, int size, boolean bold, float max) {
        List<String> to = new ArrayList<>();
        t = t.replaceAll(" (?=\\d+[,.])|(?<=\\d) (?=\\p{L})", "\u00a0");       // (a number stays with its word)
        wide(t, size, bold);
        StaticLayout l = StaticLayout.Builder.obtain(t, 0, t.length(), pen, (int) max).setBreakStrategy(size == XL ? Layout.BREAK_STRATEGY_HIGH_QUALITY : Layout.BREAK_STRATEGY_BALANCED).build();
        for (int i = 0; i < l.getLineCount(); i++) to.add(t.substring(l.getLineStart(i), l.getLineEnd(i)).trim());
        return to;
    }
    // WHY: the layout adds the words up without the kerning between them, so that a line can come out a hair wider than it was asked for
    private static float loose(float max) { return max * 1.02f + 1; }
    /** The first size, from this one down, in which the text fits. */
    private int fit(String t, int size, boolean bold, float max, float high) {
        while (size < LEAST && wrap(t, size, bold, max).size() * high(size) > high) size++;
        return size;
    }
    private float tall(String t, int size, boolean bold, float max) { return wrap(t, size, bold, max).size() * high(size); }
    /** A text on as many lines as it needs. Returns its height. */
    private float block(String t, float x, float y, int size, int color, boolean bold, int align, float max) {
        List<String> l = wrap(t, size, bold, max);
        for (int i = 0; i < l.size(); i++) text(l.get(i), x, y + i * high(size), size, color, bold, align, loose(max));
        return l.size() * high(size);
    }

    private void art(String art, float k, float x, float y) { GuideArt.draw(c, art, k, x, y, 1); }
    private void artAt(String art, float k, float x, float y, float strength) {
        GuideArt.draw(c, art, k, Math.round(x - GuideArt.width(art) * k / 2), Math.round(y - GuideArt.height(art) * k / 2), strength);
    }
    private void rule(float x, float y, float width) {
        fill.setColor(SOFT);
        c.drawRect(x, y, x + width, y + 3, fill);
    }
    private void plate(float l, float t, float r, float b, int color) {
        fill.setColor(color);
        c.drawRoundRect(l, t, r, b, 12, 12, fill);
    }
    private void rim(float l, float t, float r, float b) {
        line.setColor(RIM);
        line.setStrokeWidth(3);
        c.drawRoundRect(l + 1.5f, t + 1.5f, r - 1.5f, b - 1.5f, 10.5f, 10.5f, line);
    }
    /** An arrow head around x, y: 0 looks to the right, 90 down. */
    private void head(float x, float y, float turn, float half, float thick, int color) {
        float a = half - thick / 2;
        c.save();
        c.translate(x, y);
        c.rotate(turn - 45);
        path.reset();
        path.moveTo(a, -half);
        path.lineTo(a, a);
        path.lineTo(-half, a);
        line.setColor(color);
        line.setStrokeWidth(thick);
        c.drawPath(path, line);
        c.restore();
    }
    /** lit: what is wanted most, or what is chosen; ticked: a choice. */
    private void button(String t, float l, float y, float r, boolean lit, boolean choice, Runnable act) {
        plate(l, y, r, y + 100, lit ? GOLD : SOFT);
        float tick = choice && lit ? 60 : 0, is = Math.min(wide(t, M, lit), r - l - 24 - tick), x = (l + r - is - tick) / 2;
        if (tick > 0) art(GuideArt.TICK, 4, x, y + 34);
        text(t, x + tick, y + 50 - high(M) / 2, M, lit ? DARK : choice ? INK : GOLD, lit, -1, r - l - 24 - tick);
        touch(l, y, r, y + 100, act);
    }
    /** What can be asked for, and under it what the answer gives away. Its right side is at r; returns the left one. */
    private float ask(int label, int help, float r, float y, boolean lit, Runnable act) {
        String t = say(label), u = say(help);
        float is = Math.max(large ? 560 : 440, Math.max(wide(t, M, lit) + 60, wide(u, S, false)));
        button(t, r - is, y, r, lit, false, act);
        text(u, r - is / 2, y + 106, S, lit ? INK : DIM, false, 0, is);
        return r - is;
    }
    private void title(String t, int to) {
        head(69, 72, 180, 13, 6, INK);
        float is = text(t, 104, 72 - high(XL) / 2, XL, INK, true, -1, w - 104 - SIDE);
        touch(SIDE, 24, 104 + is, 120, () -> go(to));
    }

    // ---- what is left in this place: its chests, and beside them, with a number of their own, the things that lie hidden ----

    private static final class Heap { int kind, found, left, total, later, here, elsewhere; List<Guide.Spot> spots; }
    /** Those with something left, the chests first. */
    private List<Heap> heaps() {
        List<Heap> to = new ArrayList<>();
        if (now.left > 0) to.add(heap(Guide.CHEST, now.found, now.left, now.all, now.later - now.soon, now.here, now.elsewhere, now.spots));
        if (now.hiddenLeft > 0) to.add(heap(Guide.HIDDEN, now.hiddenFound, now.hiddenLeft, now.hiddenAll, now.hiddenLater - now.hiddenSoon, now.hiddenHere, now.hiddenElsewhere, now.hiddenSpots));
        return to;
    }
    private static Heap heap(int kind, int found, int left, int total, int later, int here, int elsewhere, List<Guide.Spot> spots) {
        Heap p = new Heap();
        p.kind = kind;
        p.found = found;
        p.left = left;
        p.total = total;
        p.later = later;
        p.here = here;
        p.elsewhere = elsewhere;
        p.spots = spots;
        return p;
    }
    private String counted(int kind, int n) { return many(kind == Guide.HIDDEN ? R.plurals.guide_hidden : R.plurals.guide_chests, n); }
    private String leftHere(Heap p) { return many(p.kind == Guide.HIDDEN ? R.plurals.guide_hidden_left_here : R.plurals.guide_left_here, p.left); }
    /** How many are found, and how many open later when there is room to say it: "3 left" beside "0 of 10 found" would not add up. */
    private String found(int kind, int found, int total, int later, float max) {
        boolean hides = kind == Guide.HIDDEN;
        String t = later > 0 ? withLater(kind, found, total, later, S, max) : null;
        return t != null ? t : say(hides ? R.string.guide_found_hidden : R.string.guide_found, found, total);
    }
    private String withLater(int kind, int found, int total, int later, int size, float max) {
        for (String t : new String[] { context.getResources().getQuantityString(kind == Guide.HIDDEN ? R.plurals.guide_found_hidden_later : R.plurals.guide_found_later, later, found, total, later),
                say(R.string.guide_of_later, found, total, later) }) if (wide(t, size, false) <= max) return t;
        return null;
    }
    /** A line for each heap with what opens later; null: too long at this size. */
    private List<String> counts(List<Heap> heaps, int size, float max) {
        List<String> to = new ArrayList<>();
        for (Heap p : heaps) {
            String t = p.later > 0 ? withLater(p.kind, p.found, p.total, p.later, size, max) : say(p.kind == Guide.HIDDEN ? R.string.guide_of_hidden : R.string.guide_of_chests, p.found, p.total);
            if (t == null || wide(t, size, false) > max) return null;
            to.add(t);
        }
        return to;
    }
    private String found(Heap p, float max) { return found(p.kind, p.found, p.total, p.later, max); }
    /** What cannot be had yet; null: nothing. */
    private String later(int chests, int hidden, boolean here) {
        return chests > 0 && hidden > 0 ? say(R.string.guide_later_both, counted(Guide.CHEST, chests), counted(Guide.HIDDEN, hidden))
                : chests > 0 ? many(here ? R.plurals.guide_later : R.plurals.guide_later_there, chests)
                : hidden > 0 ? many(here ? R.plurals.guide_hidden_later : R.plurals.guide_hidden_later_there, hidden) : null;
    }

    /** Chests side by side, in more rows when they are many: {squares per square, chests in a row}. */
    private static int[] grid(int n, float width, float high, int k, float air) {
        for (; k > 1; k--) {
            int fit = Math.max(1, (int) ((width + air * k) / ((16 + air) * k))), rows = (n + fit - 1) / fit;
            if (rows * 13 * k + (rows - 1) * air * k <= high) return new int[] { k, (n + rows - 1) / Math.max(1, rows) };
        }
        return new int[] { 1, n };
    }
    private static float deep(int n, int[] g, float air) {
        int rows = (n + g[1] - 1) / Math.max(1, g[1]);
        return (rows * 13 + (rows - 1) * air) * g[0];
    }
    private void things(int kind, int found, int left, int lost, float x, float y, int[] g, float air) {
        boolean hides = kind == Guide.HIDDEN;
        for (int i = 0; i < found + left + lost; i++)
            art(i < found ? hides ? GuideArt.TAKEN : GuideArt.OPENED : i < found + left ? art(kind) : hides ? GuideArt.GONE : GuideArt.MISSED, g[0], x + i % g[1] * (16 + air) * g[0], y + i / g[1] * (13 + air) * g[0]);
    }

    private static String art(int kind) {
        return kind == Guide.CHEST ? GuideArt.CHEST : kind == Guide.ENEMY ? GuideArt.FOE : kind == Guide.SEA ? GuideArt.SEA_FOE : kind == Guide.WORD ? GuideArt.BOOK
                : kind == Guide.HIDDEN ? GuideArt.GLINT : kind == Guide.PLACE ? GuideArt.PIN : GuideArt.FLAG;
    }
    /** Of a line about more than one kind of thing: the first two of them. */
    private static String art(Guide.Line l) {
        if (l.kind != Guide.MIXED) return art(l.kind);
        String to = null;
        for (int k : new int[] { Guide.CHEST, Guide.HIDDEN, Guide.ENEMY, Guide.SEA, Guide.WORD, Guide.PLACE, Guide.TODO }) {
            if (l.of[k] == 0) continue;
            if (to != null) return GuideArt.pair(to, art(k));
            to = art(k);
        }
        return to == null ? GuideArt.FLAG : to;
    }
    private static final class Row {
        String art, text, more;
        int times = 1;
        /** Two drawings in one take the room of one: their squares are smaller. */
        int side(int k) { return GuideArt.width(art) > 22 ? k - 1 : k; }
    }
    private Row row(String art, String text, String more) {
        Row r = new Row();
        r.art = art;
        r.text = text;
        r.more = more;
        return r;
    }
    /** Whether its chests and hidden things are those of this place. */
    private static boolean here(Guide.Screen s, Guide.Line l) {
        int chests = l.of[Guide.CHEST], hidden = l.of[Guide.HIDDEN];
        return chests + hidden > 0 && (chests == 0 || chests == s.left) && (hidden == 0 || hidden == s.hiddenLeft);
    }
    /** What the first of the last chances says: about what is left in this place, or about something else. */
    static boolean here(Guide.Screen s) {
        for (Guide.Line l : s.lines) if (l.last && here(s, l)) return true;
        return false;
    }
    /** The lines of the guide without what the counts of this place already say. */
    private List<Guide.Line> rest() {
        List<Guide.Line> to = new ArrayList<>();
        boolean[] said = new boolean[Guide.MIXED + 1];
        for (Guide.Line l : now.lines) {
            int foes = l.of[Guide.ENEMY], swimmers = l.of[Guide.SEA], others = l.left - l.of[Guide.CHEST] - l.of[Guide.HIDDEN];
            if (l.keep || said[l.kind] || !here(now, l) || others != foes && others != swimmers) { to.add(l); continue; }
            said[l.kind] = true;
            if (others == 0) continue;
            Guide.Line foe = new Guide.Line();              // (of finds and enemies in one sentence, the enemies)
            foe.kind = foes > 0 ? Guide.ENEMY : Guide.SEA;
            foe.of[foe.kind] = foe.left = others;
            foe.text = many(foes > 0 ? R.plurals.guide_enemies : R.plurals.guide_sea_enemies, others) + " " + say(R.string.guide_not_met);
            foe.more = l.more;
            foe.last = l.last;
            to.add(foe);
        }
        return to;
    }
    private List<Row> others(String said) {
        List<Row> to = new ArrayList<>();
        for (Guide.Line l : rest()) {
            Row r = row(art(l), l.text, l.more != null && l.more.equals(said) ? null : l.more);
            if ((l.kind == Guide.ENEMY || l.kind == Guide.SEA) && l.left == 2) r.times = 2;
            if (l.more != null) said = l.more;
            to.add(r);
        }
        return to;
    }
    /** Lines with their drawings, in the middle of a height: smaller, and then without their second line, until they fit. Returns the height taken. */
    private float rows(List<Row> l, float x, float y, float width, float high, int first, boolean draw) {
        for (int step = first; ; step++) {
            int size = step == 0 ? M : step < 3 ? S : LEAST, quiet = step == 0 || step == 1 ? S : LEAST, k = step > 1 ? 3 : l.size() > 1 ? 4 : step == 1 ? 5 : large ? 4 : 6;
            float gap = step > 1 ? 12 : 22, side = 0, all = -gap, in;
            for (Row r : l) side = Math.max(side, (GuideArt.width(r.art) * (l.size() == 1 ? r.times : 1) + (l.size() == 1 ? (r.times - 1) * 3 : 0)) * r.side(k));
            in = width - side - 30;
            float[] tall = new float[l.size()];
            for (int i = 0; i < tall.length; i++) {
                Row r = l.get(i);
                tall[i] = tall(r.text, size, false, in) + (r.more != null && step < 2 ? tall(r.more, quiet, false, in) : 0);
                all += Math.max(tall[i], GuideArt.height(r.art) * r.side(k)) + gap;
            }
            if (all > high && step < 3) continue;
            if (!draw) return all;
            float at = y + (high - all) / 2;
            for (int i = 0; i < tall.length; i++) {
                Row r = l.get(i);
                int n = r.side(k);
                float is = GuideArt.width(r.art) * n, own = Math.max(tall[i], GuideArt.height(r.art) * n), t = at + (own - tall[i]) / 2;
                if (l.size() == 1) for (int j = 0; j < r.times; j++) art(r.art, n, x + j * (is + 3 * n), at + (own - GuideArt.height(r.art) * n) / 2);
                else art(r.art, n, x + (side - is) / 2, at + (own - GuideArt.height(r.art) * n) / 2);
                t += block(r.text, x + side + 30, t, size, INK, false, -1, in);
                if (r.more != null && step < 2) block(r.more, x + side + 30, t, quiet, DIM, false, -1, in);
                at += own + gap;
            }
            return all;
        }
    }

    // ---- the pages ----

    /** The whole page, inside a window that is already drawn. */
    void draw(Canvas canvas, RectF in, float scale) {
        float b = BORDER * scale;
        if (scroller.computeScrollOffset()) { scroll = scroller.getCurrY(); listener.redraw(); }
        open(canvas, in.left + b, in.top + b, in.width() - 2 * b, in.height() - 2 * b, scale);
        switch (page) {
        case WHERE: where(); break;
        case BACK: back(); break;
        case PLACE: place(); break;
        case NUDGE: nudge(); break;
        case GOALS: goals(); break;
        case SETTINGS: settings(); break;
        default: if (now.last) lastChance(); else calm();
        }
        c.restore();
    }

    /** The foot of the page, always the same: the nudge, and the ways to the other pages. */
    private void foot(boolean up) {
        float y = foot + 3, r = w - SIDE;
        rule(SIDE, foot, r - SIDE);
        if (now.hint == null) { ways(SIDE, r, y, 110, 20); return; }
        stuck(SIDE, y, 110, ways(r - waysWide(), r, y, 110, 20) - 20, up);
    }
    /** The way to the nudge, from l to end at most: without the question when that is too long. */
    private void stuck(float l, float y, float high, float end, boolean up) {
        float mid = y + high / 2, from = l + 86, room = end - 54 - from;
        artAt(GuideArt.SIGN, 4, l + 32, mid, 1);
        String stuck = say(R.string.guide_stuck), what = say(up ? R.string.guide_nudge_close : R.string.guide_nudge);
        float first = up || stuck.isEmpty() ? 0 : wide(stuck + " ", M, false);
        if (first + wide(what, M, false) > room) first = 0;
        if (first > 0) text(stuck, from, mid - high(M) / 2, M, INK, false, -1, first);
        from += first + text(what, from + first, mid - high(M) / 2, M, up ? INK : GOLD, false, -1, room - first);
        head(from + 41, up ? mid + 6 : mid - 6, up ? -90 : 90, 13, 6, DIM);
        touch(l, y, from + 62, y + high, () -> go(up ? before : NUDGE));
    }
    private String[] ways() { return new String[] { now.back.isEmpty() ? null : say(R.string.guide_back), now.goals.isEmpty() ? null : say(R.string.guide_goals) }; }
    private float waysWide() {
        float all = 80;
        for (String t : ways()) if (t != null) all += wide(t, S, false) + 38 + 20;
        return all;
    }
    /** To the places passed, the goals and the settings: from l on, the settings always at r. Returns l. */
    private float ways(float l, float r, float y, float high, float gap) {
        float mid = y + high / 2, x = l;
        String[] names = ways();
        for (int i = 0; i < 2; i++) {
            if (names[i] == null) continue;
            float is = wide(names[i], S, false) + 38;
            int to = i == 0 ? BACK : GOALS;
            rim(x, mid - 40, x + is, mid + 40);
            text(names[i], x + 19, mid - high(S) / 2, S, INK, false, -1, is);
            touch(x, y, x + is, y + high, () -> go(to));
            x += is + gap;
        }
        rim(r - 80, mid - 40, r, mid + 40);
        artAt(GuideArt.GEAR, 4, r - 40, mid, 1);
        touch(r - 80, y, r, y + high, () -> go(SETTINGS));
        return l;
    }

    private static List<Integer> maps(List<Heap> heaps) {
        List<Integer> maps = new ArrayList<>();
        for (Heap p : heaps) for (Guide.Spot i : p.spots) if (!maps.contains(i.map)) maps.add(i.map);
        return maps;
    }
    private String others(int maps, int here) { return say(maps > (here > 0 ? 2 : 1) ? R.string.guide_other_floors : R.string.guide_other_floor); }
    /** How many are on this floor and on others, said unasked when the player wants to know everything. */
    private List<String> floors(List<Heap> heaps) {
        List<String> to = new ArrayList<>();
        int here = now.here + now.hiddenHere, away = now.elsewhere + now.hiddenElsewhere;
        if (level != EVERYTHING || here + away == 0) return to;
        boolean one = heaps.size() == 1;
        to.add(say(R.string.guide_this_floor) + " " + (one && here > 0 ? counted(heaps.get(0).kind, here) : thousands.format(here)));
        if (away > 0) to.add(others(maps(heaps).size(), here) + " " + (one ? counted(heaps.get(0).kind, away) : thousands.format(away)));
        return to;
    }

    private void askWhere(float r, float y, boolean lit) {
        if (level == EVERYTHING && now.here + now.hiddenHere > 0) ask(R.string.guide_mark, R.string.guide_mark_help, r, y, lit, () -> mark(true));
        else ask(R.string.guide_where, R.string.guide_where_help, r, y, lit, () -> go(WHERE));
    }

    private void calm() {
        float in = w - 2 * SIDE;
        List<Row> l = others(null);
        List<Heap> heaps = heaps();
        text(say(R.string.guide_before), SIDE, 32, S, GOLD, true, -1, in);
        if (!heaps.isEmpty()) {
            Heap one = heaps.get(0), two = heaps.size() > 1 ? heaps.get(1) : null;
            if (two != null) l.add(0, row(art(two.kind), leftHere(two), found(two, in - 200)));
            while (l.size() > 2) l.remove(2);               // (three things at most: the least urgent waits for one of them to go)
            text(leftHere(one), SIDE, 88, XL, INK, true, -1, in);
            float beside = in - 68 - (level > COUNTS ? large ? 580 : 460 : 0);
            String found = found(one, l.isEmpty() ? beside : level > COUNTS ? Math.min(in / 2, in - (large ? 600 : 480)) : in / 2);
            List<String> floors = floors(heaps);
            int all = one.found + one.left;
            if (l.isEmpty()) {                              // they alone have the page
                float t = foot - 36 - WELL, room = t - 196;
                int[] g = grid(all, in, room - 50, 10, 1);
                things(one.kind, one.found, one.left, 0, SIDE, 196 + (room - deep(all, g, 1)) / 2, g, 1);
                plate(SIDE, t, w - SIDE, t + WELL, DEEP);
                if (level > COUNTS) askWhere(w - SIDE - 34, t + 20, false);
                float is = beside, y = t + (WELL - high(M) - floors.size() * high(S)) / 2;
                text(found, SIDE + 34, y, M, INK, false, -1, is);
                for (int i = 0; i < floors.size(); i++) text(floors.get(i), SIDE + 34, y + high(M) + i * high(S), S, DIM, false, -1, is);
            } else {
                things(one.kind, one.found, one.left, 0, SIDE, 206, grid(all, in, 90, 6, 1), 1);
                text(found, SIDE, floors.isEmpty() ? 318 : 302, S, DIM, false, -1, in / 2);
                for (int i = 0; i < floors.size(); i++) text(floors.get(i), SIDE, 302 + (i + 1) * high(S), S, DIM, false, -1, in / 2);
                if (level > COUNTS) askWhere(w - SIDE, large ? 302 : 308, false);
                rule(SIDE, 486, in);
                rows(l, SIDE, 489, in, foot - 489, 0, true);
            }
        } else {
            Row first = l.remove(0);
            float end = 486, k = first.side(7), side = GuideArt.width(first.art) * k, x = SIDE + side + 40, room = w - SIDE - x;
            boolean count = now.all + now.hiddenAll > 0;
            float t = 96, high = end - t - (count ? 90 : 20);
            int size = fit(first.text, XL, true, room, high - (first.more != null ? high(S) : 0));
            float is = tall(first.text, size, true, room) + (first.more != null ? tall(first.more, S, false, room) + 10 : 0), top = t + (high - Math.max(is, GuideArt.height(first.art) * k)) / 2;
            art(first.art, k, SIDE, top);
            float y = Math.max(top, top + (GuideArt.height(first.art) * k - is) / 2);
            y += block(first.text, x, y, size, INK, true, -1, room) + 10;
            if (first.more != null) block(first.more, x, y, S, DIM, false, -1, room);
            if (count) {
                float at = SIDE, mid = end - 58;
                String later = later(now.later - now.soon, now.hiddenLater - now.hiddenSoon, true), chests = found(Guide.CHEST, now.found, now.all, 0, 0), hides = found(Guide.HIDDEN, now.hiddenFound, now.hiddenAll, 0, 0);
                float need = (now.all > 0 ? 106 + wide(chests, S, false) : 0) + (now.hiddenAll > 0 ? 106 + wide(hides, S, false) : 0);
                boolean told = later != null && need + wide(later, S, false) <= in;
                if (!told) {                                // (no room for a sentence of its own: a word behind each number)
                    chests = found(Guide.CHEST, now.found, now.all, now.later - now.soon, in - 66 - (now.hiddenAll > 0 ? 106 + wide(hides, S, false) : 0));
                    hides = found(Guide.HIDDEN, now.hiddenFound, now.hiddenAll, now.hiddenLater - now.hiddenSoon, in - 66 - (now.all > 0 ? 106 + wide(chests, S, false) : 0));
                }
                if (now.all > 0) {
                    artAt(GuideArt.OPENED, 3, at + 24, mid, 1);
                    at += 66 + text(chests, at + 66, mid - high(S) / 2, S, DIM, false, -1, in - 66) + 40;
                }
                if (now.hiddenAll > 0) {
                    artAt(GuideArt.TAKEN, 3, at + 24, mid, 1);
                    at += 66 + text(hides, at + 66, mid - high(S) / 2, S, DIM, false, -1, w - SIDE - at - 66) + 40;
                }
                if (told) text(later, at, mid - high(S) / 2, S, DIM, false, -1, w - SIDE - at);
            }
            rule(SIDE, end, in);
            rows(l, SIDE, end + 3, in, foot - end - 3, 0, true);
        }
        foot(false);
    }

    private boolean aboutHere() { return here(now); }
    private String why() {
        for (Guide.Line l : now.lines) if (l.last) return l.more;
        return null;
    }
    private String head(Heap p) { return p.kind == Guide.CHEST ? many(R.plurals.guide_left, p.left) : p.kind == Guide.HIDDEN ? counted(p.kind, p.left) : many(p.kind == Guide.SEA ? R.plurals.guide_sea_enemies : R.plurals.guide_enemies, p.left); }
    private String under(Heap p) { return p.total > 0 ? found(p, 0) : say(R.string.guide_not_met); }
    private float least(Heap p, int size) { return Math.max(wide(head(p), size, true), wide(under(p), S, false)); }
    /** The size of the names with which they stand side by side; LEAST: there is no room for that. */
    private int columns(List<Heap> l, float in) {
        for (int size = M; size < LEAST; size++) {
            float all = (l.size() - 1) * 50;
            for (Heap p : l) all += least(p, size) + 1;
            if (all <= in) return size;
        }
        return LEAST;
    }
    /** The heaps and the enemies of this place side by side, a big heap on more room, all of it above end. */
    private void columns(List<Heap> l, float in, float end, int size) {
        float spare = in - (l.size() - 1) * 50, deep = 0, text = 20 + high(size) + high(S), x = SIDE;
        int things = 0, k = 5;
        for (Heap p : l) {
            spare -= least(p, size) + 1;
            if (p.total > 0) things += p.found + p.left;
        }
        float[] room = new float[l.size()];
        for (int i = 0; i < room.length; i++) {
            Heap p = l.get(i);
            room[i] = least(p, size) + 1 + (p.total > 0 ? spare * (p.found + p.left) / things : 0);
            if (p.total > 0) k = Math.min(k, grid(p.found + p.left, room[i], 236 - text, 5, 1)[0]);
        }
        for (int i = 0; i < room.length; i++) if (l.get(i).total > 0) deep = Math.max(deep, deep(l.get(i).found + l.get(i).left, grid(l.get(i).found + l.get(i).left, room[i], 236 - text, k, 1), 1));
        float t = (200 + end - deep - text) / 2, foot = t + deep + 20;
        for (int i = 0; i < room.length; i++) {
            Heap p = l.get(i);
            if (p.total > 0) {
                int n = p.found + p.left;
                int[] g = grid(n, room[i], 236 - text, k, 1);
                things(p.kind, p.found, p.left, 0, x, t + deep - deep(n, g, 1), g, 1);
            } else art(art(p.kind), 5, x, t + deep - 5 * GuideArt.height(art(p.kind)));
            text(head(p), x, foot, size, INK, true, -1, room[i]);
            text(p.total > 0 ? found(p, room[i]) : under(p), x, foot + high(size), S, DIM, false, -1, room[i]);
            x += room[i] + 50;
        }
    }
    private void lastChance() {
        float in = w - 2 * SIDE, end = foot - 36, x = 184;
        art(GuideArt.GLASS, 7, 50, 36);
        text(say(aboutHere() ? R.string.guide_last_here : R.string.guide_last), x, large ? 22 : 30, XL, GOLD, true, -1, w - SIDE - x);
        String why = why();
        if (why != null) text(why, x, (large ? 22 : 32) + high(XL), M, INK, false, -1, w - SIDE - x);
        rule(SIDE, 200, in);

        List<Row> l = others(why);
        List<Heap> heaps = heaps();
        Heap one = heaps.isEmpty() ? null : heaps.get(0);
        Guide.Line foe = null;
        for (Guide.Line i : rest()) if (i.kind == Guide.ENEMY || i.kind == Guide.SEA) foe = i;
        boolean small = false, beside = one != null && (l.isEmpty() || l.size() == 1 && foe != null && foe.text.length() <= 28);
        List<Heap> cols = new ArrayList<>(heaps);
        if (foe != null && beside && heaps.size() > 1) cols.add(heap(foe.kind, 0, foe.left, 0, 0, 0, 0, null));
        int names = beside && heaps.size() > 1 ? columns(cols, in) : M;
        if (names == LEAST) beside = false;
        if (beside && heaps.size() > 1) columns(cols, in, end - WELL, names);
        else if (beside) {
            String who = l.isEmpty() ? "" : many(foe.kind == Guide.SEA ? R.plurals.guide_sea_enemies : R.plurals.guide_enemies, foe.left), not = say(R.string.guide_not_met);
            float own = l.isEmpty() ? 0 : Math.max(192, Math.max(wide(who, M, true), wide(not, S, false))), text = 20 + high(M) + high(S);
            float right = own > 0 ? Math.min(w - SIDE - own, w - 285) : w - SIDE;
            int all = one.found + one.left;
            int[] g = grid(all, right - SIDE - (own > 0 ? 20 : 0), 236 - text, l.isEmpty() ? 6 : 5, 1);
            float high = deep(all, g, 1), t = (200 + end - WELL - high - text) / 2, foot = t + high + 20;
            things(one.kind, one.found, one.left, 0, SIDE, t, g, 1);
            text(one.kind == Guide.HIDDEN ? leftHere(one) : many(R.plurals.guide_left, one.left), SIDE, foot, M, INK, true, -1, right - SIDE - 20);
            text(found(one, right - SIDE - 20), SIDE, foot + high(M), S, DIM, false, -1, right - SIDE - 20);
            if (own > 0) {
                String art = art(foe.kind);
                art(art, 5, right, t + high - 5 * GuideArt.height(art));
                text(who, right, foot, M, INK, true, -1, own);
                text(not, right, foot + high(M), S, DIM, false, -1, own);
            }
        } else {
            if (heaps.size() > 1 && l.size() > 1)
                l.add(0, row(GuideArt.pair(GuideArt.CHEST, GuideArt.GLINT), say(R.string.guide_both_left, counted(Guide.CHEST, now.left), counted(Guide.HIDDEN, now.hiddenLeft)), null));
            else for (int i = heaps.size() - 1; i >= 0; i--) {
                Heap p = heaps.get(i);
                l.add(0, row(art(p.kind), p.kind == Guide.HIDDEN ? leftHere(p) : many(R.plurals.guide_left, p.left), found(p, in - 200)));
            }
            float room = end - WELL - 200 - 30;
            small = rows(l, SIDE, 0, in, room, 0, false) > room;
            rows(l, SIDE, 212, in, small ? room + 66 : room, 0, true);
        }
        float high = small ? 124 : WELL, t = end - high;
        plate(SIDE, t, w - SIDE, end, DEEP);
        float r = w - SIDE - 34;
        if (one != null && level > COUNTS) {
            if (small) {
                float is = wide(say(R.string.guide_where), M, true) + 80;
                button(say(R.string.guide_where), r - is + 22, t + 12, r + 22, true, false, () -> go(WHERE));
                r -= is;
            } else {
                askWhere(r, t + 20, true);
                r -= (large ? 560 : 440) + 20;
            }
        }
        String save = say(R.string.guide_save), look = say(R.string.guide_save_then);
        float room = r - SIDE - 34;
        List<String> floors = floors(heaps);
        if (floors.isEmpty()) floors = wrap(look, fit(look, S, false, room, WELL - 34 - high(M)), false, room);
        int size = floors.size() > 1 ? LEAST : S;
        boolean then = aboutHere() && !small && floors.size() * high(size) <= WELL - 20 - high(M);
        float is = high(M) + (then ? 4 + floors.size() * high(size) : 0), y = t + (high - is) / 2;
        text(save, SIDE + 34, y, M, GOLD, true, -1, room);
        for (int i = 0; then && i < floors.size(); i++) text(floors.get(i), SIDE + 34, y + high(M) + 4 + i * high(size), size, INK, false, -1, loose(room));
        foot(false);
    }

    private void where() {
        float in = w - 2 * SIDE, end = foot - 36, t = end - WELL;
        List<Heap> heaps = heaps();
        Heap one = heaps.get(0);
        boolean both = heaps.size() > 1, hides = heaps.get(heaps.size() - 1).kind == Guide.HIDDEN;
        String art = now.last ? GuideArt.GLASS : both ? GuideArt.pair(GuideArt.CHEST, GuideArt.GLINT) : art(one.kind);
        float x0 = 242, up = large ? 24 : 34;
        head(69, 99, 180, 13, 6, INK);
        artAt(art, now.last ? 7 : both ? 4 : 6, 157, 99, 1);
        text(now.last ? say(aboutHere() ? R.string.guide_last_here : R.string.guide_last) + ". " + say(R.string.guide_save) : say(R.string.guide_before), x0, up, S, GOLD, true, -1, w - SIDE - x0);
        List<Integer> maps = maps(heaps);
        int here = 0, away = 0, held = hides ? now.hiddenLeft - now.hiddenHere - now.hiddenElsewhere : 0;
        for (Heap p : heaps) {
            here += p.here;
            away += p.elsewhere;
        }
        String head = both ? counted(Guide.CHEST, now.left) + ", " + counted(Guide.HIDDEN, now.hiddenLeft)
                : maps.size() > 1 ? say(R.string.guide_on_floors, counted(one.kind, one.left), maps.size()) : leftHere(one);
        text(head, x0, up + high(S), XL, INK, true, -1, w - SIDE - x0);
        touch(SIDE, 24, w - SIDE, 190, () -> go(HOME));
        rule(SIDE, 200, in);

        // each floor with its chests and its hidden things, and at the end those that somebody has
        List<String> names = new ArrayList<>();
        List<int[]> counts = new ArrayList<>();
        if (here + away > 0) {
            names.add(say(R.string.guide_this_floor));
            counts.add(new int[] { one.here, both ? now.hiddenHere : 0 });
        }
        if (away > 0) {
            names.add(others(maps.size(), here));
            counts.add(new int[] { one.elsewhere, both ? now.hiddenElsewhere : 0 });
        }
        if (held > 0) {
            names.add(say(R.string.guide_somebody));
            counts.add(both ? new int[] { 0, held } : new int[] { held, 0 });
        }
        int rows = names.size();
        float mid = 203 + (t - 203) / 2, step = rows > 2 ? 86 : 114, widest = 0;
        for (String i : names) widest = Math.max(widest, wide(i, M, false));
        for (int i = 0; i < rows; i++) {
            int[] n = counts.get(i);
            float y = mid + (i - (rows - 1) / 2f) * step, x = SIDE + 206;
            if (both) {
                text(names.get(i), SIDE, y - high(M) / 2, M, INK, false, -1, widest + 1);
                x = SIDE + widest + 60;
                if (n[0] + n[1] == 0) text(say(R.string.guide_nothing), x, y - high(M) / 2, M, DIM, true, -1, w - SIDE - x);
                for (int k = 0; k < 2; k++) if (n[k] > 0) {
                    artAt(art(heaps.get(k).kind), 5, x + k * 230 + 40, y, 1);
                    text(thousands.format(n[k]), x + k * 230 + 98, y - high(M) / 2, M, INK, true, -1, 110);
                }
                continue;
            }
            int shown = n[0] > 6 ? 1 : n[0];
            int[] g = grid(shown, 206, rows > 2 ? 70 : 86, rows > 2 ? 5 : 6, 2.33f);
            things(one.kind, 0, shown, 0, x - Math.min(shown, g[1]) * 18.33f * g[0] + 2.33f * g[0], y - deep(shown, g, 2.33f) / 2, g, 2.33f);
            if (n[0] == 0) artAt(hides ? GuideArt.TAKEN : GuideArt.OPENED, 6, x - 48, y, 1);
            float is = text(names.get(i) + " ", x + 36, y - high(M) / 2, M, INK, false, -1, w - SIDE - x);
            text(n[0] == 0 ? say(hides ? R.string.guide_nothing : R.string.guide_none) : counted(one.kind, n[0]), x + 36 + is, y - high(M) / 2, M, n[0] == 0 ? DIM : INK, true, -1, w - SIDE - x - 36 - is);
        }

        plate(SIDE, t, w - SIDE, end, DEEP);
        List<Row> l = others(null);
        for (Row r : l) r.more = null;
        float r = w - SIDE - 34;
        if (here > 0) r = ask(R.string.guide_mark, R.string.guide_mark_help, r, t + 20, true, () -> mark(true)) - 30;
        else if (away > 0) l.add(0, row(GuideArt.PIN, say(hides ? R.string.guide_mark_far_any : R.string.guide_mark_far), null));
        while (!l.isEmpty() && rows(l, 0, 0, r - SIDE - 34, WELL - 16, 1, false) > WELL - 16) l.remove(l.size() - 1);     // (the page before has them all)
        if (!l.isEmpty()) rows(l, SIDE + 34, t + 8, r - SIDE - 34, WELL - 16, 1, true);
        else {
            float x = SIDE + 34 + 100;
            List<String> said = null;
            int as = S;
            boolean later = false;
            for (Heap p : heaps) later |= p.later > 0;
            if (later && !now.last) for (float from : new float[] { x, SIDE + 34 })      // (the words need the room more than the drawing does)
                for (int size = S; size <= LEAST && said == null; size++) if ((said = counts(heaps, size, r - from)) != null) { as = size; x = from; }
            if (x > SIDE + 34) art(GuideArt.PIN, 6, SIDE + 34, t + (WELL - 90) / 2);
            String look = now.last ? say(R.string.guide_save_then) : both ? say(R.string.guide_of_chests, now.found, now.all) + ", " + say(R.string.guide_of_hidden, now.hiddenFound, now.hiddenAll) : null;
            if (said != null) for (int i = 0; i < said.size(); i++) text(said.get(i), x, t + (WELL - said.size() * high(both ? as : M)) / 2 + i * high(as), both ? as : M, INK, false, -1, r - x);
            else if (look != null) block(look, x, t + (WELL - tall(look, S, false, r - x)) / 2, S, INK, false, -1, r - x);
            else text(found(one, r - x), x, t + (WELL - high(M)) / 2, M, INK, false, -1, r - x);
        }
        foot(false);
    }

    private void nudge() {
        float x = SIDE, y = 64;
        List<Row> l = others(null);
        List<Heap> heaps = heaps();
        for (int i = heaps.size() - 1; i >= 0; i--) l.add(0, row(art(heaps.get(i).kind), leftHere(heaps.get(i)), null));
        if (l.isEmpty() && !now.last) l.add(row(GuideArt.CHECK, say(R.string.guide_clear), null));
        boolean any = false;
        for (Row r : l) {
            float is = GuideArt.width(r.art) * 3 + 18 + wide(r.text, S, false);
            if (x + is > w - SIDE) continue;                // only what fits: the page before has them all
            artAt(r.art, 3, x + GuideArt.width(r.art) * 1.5f, y, 1);
            text(r.text, x + is - wide(r.text, S, false), y - high(S) / 2, S, INK, false, -1, w);
            x += is + 62;
            any = true;
        }
        float top = any ? 116 : 36, end = foot - 32, left = SIDE + 34, in = w - 2 * left, cut = foot - 268;
        plate(SIDE, top, w - SIDE, end, DEEP);
        text(say(R.string.guide_step, 1), left, top + 30, S, GOLD, true, -1, in);
        float t = top + 38 + high(S);
        int size = fit(now.hint.first, XL, true, in, cut - 16 - t), as = M;
        if (told) {                                         // (the answer takes what the first step leaves, and both get smaller together)
            float need;
            while ((need = 35 + high(S) + tall(now.hint.answer, as, true, in - 102)) > end - t - 16 - tall(now.hint.first, size, true, in) && as < LEAST) if (size < as) size++; else as++;
            cut = Math.min(cut, end - need);
        }
        block(now.hint.first, left, t, size, INK, true, -1, in);
        rule(left, cut, in);
        artAt(GuideArt.PIN, 6, left + 36, (cut + 3 + end) / 2, 1);
        float r = told ? w - left : ask(R.string.guide_tell, R.string.guide_tell_help, w - left, cut + 34 + 8, false, () -> told = true) - 20;
        x = left + 102;
        String what = told ? now.hint.answer : say(R.string.guide_answer);
        if (!told) as = fit(what, M, false, r - x, 220 - high(S));
        float is = high(S) + tall(what, as, told, r - x);
        t = cut + 3 + (end - cut - 3 - is) / 2;
        text(say(R.string.guide_step, 2), x, t, S, GOLD, true, -1, r - x);
        block(what, x, t + high(S), as, INK, told, -1, r - x);
        foot(true);
    }

    /** The note under the map says it in a few lines: what has time and can still be missed; null: nothing. */
    private Row one() { return now.lines.size() == 1 ? others(null).get(0) : null; }
    /** The upper part of the note: a long sentence gets smaller, and then loses its second line, so that the map keeps its room. Returns its height. */
    private float noteTop(boolean draw) {
        Row r = one();
        if (r == null) { if (draw) calmNote(); return 92; }
        float in = w - 126, high;
        int size = M;
        boolean more = r.more != null;
        while ((high = 28 + tall(r.text, size, false, in) + (more ? tall(r.more, Math.max(S, size), false, in) : 0)) > 300) if (size < LEAST) size++; else if (more) more = false; else break;
        if (!draw) return Math.max(92, high);
        artAt(r.art, Math.min(4, 80 / GuideArt.width(r.art)), 52, high / 2, 1);
        float y = 14 + block(r.text, 100, 14, size, INK, false, -1, in);
        if (more) block(r.more, 100, y, Math.max(S, size), DIM, false, -1, in);
        return Math.max(92, high);
    }
    /** How high the note under the map is, on so much room: that nothing can be missed here or the one thing that can, the nudge, the ways to the other pages. */
    float noteHigh(float width) {
        w = width - 2 * BORDER;
        return noteTop(false) + (now.hint == null ? 106 : 202) + 2 * BORDER;
    }
    /** The note under the map when nothing can be missed here, or one thing that has time. */
    void note(Canvas canvas, RectF in, float scale) {
        float b = BORDER * scale;
        open(canvas, in.left + b, in.top + b, in.width() - 2 * b, in.height() - 2 * b, scale);
        float top = noteTop(true);
        rule(26, top, w - 52);
        float r = w - 26, all = waysWide(), y = top + 3;
        if (now.hint != null) {                             // (being stuck has nothing to do with the chests)
            stuck(20, y, 93, r, false);
            rule(26, y + 93, w - 52);
            y += 96;
        }
        int n = 0;
        for (String t : ways()) if (t != null) n++;
        ways(26, r, y, 103, 20 + (r - 26 - all) / Math.max(1, n));
        c.restore();
    }
    private void calmNote() {
        artAt(GuideArt.CHECK, 4, 52, 46, 1);
        String clear = say(R.string.guide_clear), later = later(now.later - now.soon, now.hiddenLater - now.hiddenSoon, true);
        float is = wide(clear, M, false) + 30;
        if (later == null || is + wide(later, S, false) <= w - 126) {
            text(clear, 100, 46 - high(M) / 2, M, INK, false, -1, w - 126);
            if (later != null) text(later, w - 26, 46 - high(S) / 2, S, DIM, false, 1, w - 126 - is);
        } else {                                            // (no room for both: this one says more)
            int size = fit(later, M, false, w - 126, high(M));
            List<String> two = wrap(later, size, false, w - 126);
            for (int i = 0; i < two.size(); i++) text(two.get(i), 100, 46 - high(size) / 2 + (i - (two.size() - 1) / 2f) * 42, size, INK, false, -1, loose(w - 126));
        }
    }

    // ---- the way back ----

    /** Where each place is: the first one alone at the foot, by the sea, and above it three (two on a narrow screen) in each row, to one side and back, as a road goes. */
    private int row(int i) { return i == 0 ? 0 : 1 + (i - 1) / columns; }
    private int column(int i) { return i == 0 ? 0 : row(i) % 2 == 1 ? (i - 1) % columns : columns - 1 - (i - 1) % columns; }

    private final List<RectF> taken = new ArrayList<>();
    private int nameSize, columns = 3;

    private void back() {
        List<Guide.Place> l = now.back;
        columns = w < 1150 ? 2 : 3;
        int n = l.size(), rows = n == 0 ? 0 : row(n - 1);
        float[] at = { 203, columns < 3 ? w - 213 : 595 * w / 1211, w - 213 }, widest = { 352, 380, 356 };
        float tallest = 0;
        float[] roomy = new float[n];
        for (int i = 0; i < n; i++) roomy[i] = i == 0 ? 396 : widest[column(i)];
        nameSize = M;                                       // all the names alike
        for (int i = 0; i < n; i++) if (wide(l.get(i).name, M, true) > labelRoom(l.get(i), roomy[i])) nameSize = S;
        for (int i = 0; i < n; i++) tallest = Math.max(tallest, labelHigh(l.get(i), roomy[i]));
        float pitch = Math.max(342, tallest + 170), low = Math.max(167, n == 0 ? 0 : labelHigh(l.get(0), 396) + 14), top0 = 304 - Math.max(0, Math.min(24, 304 + pitch * Math.max(1, rows) + low - h)), end = top0 + pitch * Math.max(1, rows);
        most = Math.max(0, end + low - h);
        if (seek) {
            for (int i = 0; i < n; i++) if (l.get(i).here) scroll = top0 + (rows - row(i)) * pitch - h / 2;
            seek = false;
        }
        scroll = Math.max(0, Math.min(most, scroll));
        float base = most > 0 ? end - scroll : h - low;     // of the lowest name

        c.save();
        c.clipRect(0, TITLE, w, h);
        clip = TITLE;
        taken.clear();
        float[] x = new float[n], y = new float[n], tops = new float[n], wides = new float[n];
        for (int i = 0; i < n; i++) {
            Guide.Place p = l.get(i);
            int in = column(i);
            float top = base - row(i) * pitch + (in > 0 ? 62 : 0), high = labelHigh(p, roomy[i]);
            String art = GuideArt.place(look(p));
            wides[i] = labelWide(p, roomy[i]);
            x[i] = Math.max(40 + wides[i] / 2, Math.min(w - 40 - wides[i] / 2, at[in]));
            tops[i] = top;
            float a = GuideArt.width(art) * 3, b = GuideArt.height(art) * 6;
            y[i] = top - 6 - b / 2;
            taken.add(new RectF(x[i] - a, top - 6 - b, x[i] + a, top));
            taken.add(new RectF(x[i] - wides[i] / 2, top, x[i] + wides[i] / 2, top + high));
        }
        sea(base);
        for (int r = 0; r <= Math.max(1, rows); r++) land(base - r * pitch, r % 2 == 1);
        for (int i = 1; i < n; i++) road(x[i - 1], y[i - 1], x[i], y[i], row(i) == row(i - 1));
        for (int i = 0; i < n; i++) {
            if (tops[i] > h + 150 || tops[i] + tallest < TITLE) continue;
            artAt(GuideArt.place(look(l.get(i))), 6, x[i], y[i], 1);
            label(l.get(i), x[i], tops[i], wides[i], roomy[i]);
        }
        c.restore();
        clip = 0;
        thumb();
        if (scroll > 0) rule(SIDE, TITLE - 3, w - 2 * SIDE);
        title(say(R.string.guide_back_title), HOME);
    }
    private int look(Guide.Place p) {
        Integer i = looks.get(p.area);
        return i == null ? 0 : i;
    }
    /** How far down the page is, at its side. */
    private void thumb() {
        if (most <= 0) return;
        float room = h - TITLE - 24, part = Math.max(60, room * h / (h + most)), t = TITLE + 12 + (room - part) * scroll / most;
        fill.setColor(RIM);
        c.drawRoundRect(w - 14, t, w - 8, t + part, 3, 3, fill);
    }
    /** What stands under the name of a place: where the party is, or its chests and its hidden things. */
    private List<Row> under(Guide.Place p) {
        List<Row> to = new ArrayList<>();
        if (p.here) to.add(row(GuideArt.HERE, say(R.string.guide_you), null));
        if (!p.here && p.all > 0) to.add(row(GuideArt.OPENED, say(R.string.guide_of, p.found, p.all), null));
        if (!p.here && p.hidden.all > 0) to.add(row(GuideArt.TAKEN, say(R.string.guide_of, p.hidden.found, p.hidden.all), null));
        return to;
    }
    private boolean opens(Guide.Place p) { return p.all + p.hidden.all > 0; }
    private static int lost(Guide.Place p) { return p.lost + p.hidden.lost; }
    private float labelRoom(Guide.Place p, float widest) { return widest - 38 - (opens(p) ? 32 : 0); }
    private int labelSize(Guide.Place p, float widest) { return nameSize == M ? M : fit(p.name, S, true, labelRoom(p, widest), 2 * high(S)); }
    private float labelHigh(Guide.Place p, float widest) {
        return 16 + tall(p.name, labelSize(p, widest), true, labelRoom(p, widest)) + (under(p).size() + (lost(p) > 0 ? 1 : 0)) * high(S);
    }
    private float labelWide(Guide.Place p, float widest) {
        float is = 0;
        for (String t : wrap(p.name, labelSize(p, widest), true, labelRoom(p, widest))) is = Math.max(is, wide(t, labelSize(p, widest), true));
        is += opens(p) ? 32 : 0;
        for (Row r : under(p)) is = Math.max(is, wide(r.text, S, false) + (p.here ? 51 : 60));
        if (lost(p) > 0) is = Math.max(is, wide(many(R.plurals.guide_missed, lost(p)), S, false));
        return Math.min(widest, is + 38);
    }
    private void label(Guide.Place p, float x, float y, float is, float widest) {
        float l = x - is / 2, r = x + is / 2, t = y + 7, in = is - 34;
        int size = labelSize(p, widest);
        rim(l, y, r, y + labelHigh(p, widest));
        List<String> name = wrap(p.name, size, true, labelRoom(p, widest));
        float own = 0;
        for (String i : name) own = Math.max(own, wide(i, size, true));
        float mid = opens(p) ? x - 16 : x;
        for (int i = 0; i < name.size(); i++) text(name.get(i), mid, t + i * high(size), size, INK, true, 0, in);
        if (opens(p)) {
            head(mid + own / 2 + 23, t + name.size() * high(size) / 2, 0, 9, 5, DIM);
            touch(l, y, r, y + labelHigh(p, widest), () -> { opened = p.area; go(PLACE); });
        }
        t += name.size() * high(size);
        for (Row u : under(p)) {
            float side = GuideArt.width(u.art) * 3 + 12, all = side + Math.min(wide(u.text, S, false), in - side);
            artAt(u.art, 3, x - all / 2 + (side - 12) / 2, t + high(S) / 2, 1);
            text(u.text, x - all / 2 + side, t, S, p.here ? GOLD : DIM, false, -1, in - side);
            t += high(S);
        }
        if (lost(p) > 0) text(many(R.plurals.guide_missed, lost(p)), x, t, S, INK, false, 0, in + 8);
    }
    /** Dots from one place to the next, but not under a picture or a name. */
    private void road(float ax, float ay, float bx, float by, boolean along) {
        if (Math.min(ay, by) > h + 100 || Math.max(ay, by) < TITLE - 100) return;
        float cx = along ? ax + (bx - ax) * 0.45f : ax + 40, cy = along ? ay - 32 : ay - 70, dx = along ? ax + (bx - ax) * 0.55f : bx - 40, dy = along ? by + 10 : by + 200, wx = ax, wy = ay, run = 13;
        for (int i = 1; i <= 600; i++) {
            float t = i / 600f, k = 1 - t, x = k * k * k * ax + 3 * k * k * t * cx + 3 * k * t * t * dx + t * t * t * bx, y = k * k * k * ay + 3 * k * k * t * cy + 3 * k * t * t * dy + t * t * t * by;
            run += Math.hypot(x - wx, y - wy);
            wx = x;
            wy = y;
            if (run < 26) continue;
            run = 0;
            if (!free(x - 12, y - 12, x + 12, y + 12, 10)) continue;
            float px = Math.round(x / 4) * 4, py = Math.round(y / 4) * 4;
            fill.setColor(NIGHT);
            c.drawRect(px - 10, py - 10, px + 10, py + 10, fill);
            fill.setColor(ROAD);
            c.drawRect(px - 6, py - 6, px + 6, py + 6, fill);
        }
    }
    private boolean free(float l, float t, float r, float b, float room) {
        for (RectF i : taken) if (l < i.right + room && r > i.left - room && t < i.bottom + room && b > i.top - room) return false;
        return true;
    }
    /** What stands around, where there is room for it: hills and woods by turns. y: the names of that row. */
    private void land(float y, boolean peaks) {
        if (peaks) {
            some(GuideArt.PEAK, 6, 440, y - 128, 0.7f);
            some(GuideArt.HILL, 6, 502, y - 112, 0.65f);
            some(GuideArt.PEAK, 6, w - 115, y - 128, 0.7f);
        } else {
            some(GuideArt.TREE, 5, 500, y - 90, 0.75f);
            some(GuideArt.TREE, 5, 534, y - 76, 0.75f);
        }
    }
    private void some(String art, float k, float x, float y, float strength) {
        float a = GuideArt.width(art) * k / 2, b = GuideArt.height(art) * k / 2;
        if (y + b > TITLE && y - b < h && free(x - a, y - b, x + a, y + b, 0)) artAt(art, k, x, y, strength);
    }
    /** The sea at the foot of the way, with the enemies of it that have not been met. */
    private void sea(float y) {
        float end = Math.max(y + 170, h);
        if (y - 90 > h) return;
        path.reset();
        path.addRoundRect(0, 0, w, h, 11, 11, Path.Direction.CW);
        c.save();
        c.clipPath(path);
        for (float x = 440; x < w; x += 8) {
            float t = Math.round(Math.max(y - 80, y - 6 + 22 * Math.sin(x / 90) + 12 * Math.sin(x / 31) - (x - 440) / 14 + Math.max(0, (560 - x) * 2.2)) / 4) * 4;
            if (t >= end) continue;
            fill.setColor(Color.argb(87, 70, 112, 214));
            c.drawRect(x, t, x + 8, end, fill);
            fill.setColor(Color.argb(140, 174, 187, 236));
            c.drawRect(x, t, x + 8, t + 4, fill);
        }
        c.restore();
        artAt(GuideArt.WAVE, 5, w - 81, y - 20, 0.8f);
        artAt(GuideArt.WAVE, 5, w - 351, y + 16, 0.8f);
        Guide.Line foe = null;
        for (Guide.Line i : now.lines) if (i.kind == Guide.SEA) foe = i;
        if (foe == null) return;
        artAt(GuideArt.SEA_FOE, 7, 612, y + 82, 1);
        String more = foe.last ? foe.more : say(R.string.guide_can_meet);
        float x = 704, in = w - x - 24, room = 150 - (more == null ? 0 : high(LEAST));
        int size = fit(foe.text, S, true, in, room);
        List<String> t = wrap(foe.text, size, true, in);
        if (t.size() * high(size) > room) t = wrap(many(R.plurals.guide_sea_enemies, foe.left) + " " + say(R.string.guide_not_met), size, true, in);
        float at = y + Math.min(34, 162 - t.size() * high(size) - (more == null ? 0 : high(LEAST)));
        for (int i = 0; i < t.size(); i++) text(t.get(i), x, at + i * high(size), size, INK, true, -1, loose(in));
        if (more != null) text(more, x, at + t.size() * high(size), LEAST, INK, false, -1, in);
    }

    private void place() {
        Guide.Place p = null;
        for (Guide.Place i : now.back) if (i.area == opened) p = i;
        if (p == null) { go(BACK); back(); return; }
        title(p.name, BACK);
        String art = GuideArt.place(look(p));
        artAt(art, 10, 196, 286, 1);
        float x = 426, in = w - SIDE - x;
        Guide.Finds hid = p.hidden;
        boolean both = p.all > 0 && hid.all > 0;
        int[] g, g2 = { 1, 1 };
        float half = (in - 50) / 2, deep, y, is;
        if (both) {                                         // a column for each, the squares alike
            float high = p.here ? 120 : 176;
            int k = Math.min(grid(p.all, half, high, 6, 2.6f)[0], grid(hid.all, half, high, 6, 2.6f)[0]);
            g = grid(p.all, half, high, k, 2.6f);
            g2 = grid(hid.all, half, high, k, 2.6f);
            deep = Math.max(deep(p.all, g, 2.6f), deep(hid.all, g2, 2.6f));
        } else {
            g = g2 = grid(p.all + hid.all, in, 176, 6, 2.6f);
            deep = deep(p.all + hid.all, g, 2.6f);
        }
        y = 168 + deep + 20;
        is = 0;
        String chests = say(R.string.guide_of_chests, p.found, p.all), hides = say(both ? R.string.guide_of_hidden : R.string.guide_of_hidden_things, hid.found, hid.all);
        int as = both && Math.max(wide(chests, M, true), wide(hides, M, true)) > half ? S : M;
        if (p.all > 0) {
            things(Guide.CHEST, p.found, p.all - p.found - p.lost, p.lost, x, 168, g, 2.6f);
            is = text(chests, x, y, as, INK, true, -1, both ? half : in);
        }
        if (hid.all > 0) {
            float hx = both ? x + half + 50 : x;
            things(Guide.HIDDEN, hid.found, hid.all - hid.found - hid.lost, hid.lost, hx, 168, g2, 2.6f);
            is = hx - x + text(hides, hx, y, as, INK, true, -1, both ? half : in);
        }
        if (p.here) {
            boolean beside = is + 90 + wide(say(R.string.guide_you), S, false) < in;
            float hx = beside ? x + is + 40 : x, hy = beside ? y + high(as) / 2 : y + high(as) + high(S) / 2;
            artAt(GuideArt.HERE, 3, hx + 20, hy, 1);
            text(say(R.string.guide_you), hx + 51, hy - high(S) / 2, S, GOLD, false, -1, in);
        }

        float t = h - 343, high = 290, from = SIDE + 44, side;
        int left = p.all - p.found - p.lost - p.later, more = hid.all - hid.found - hid.lost - hid.later, gone = lost(p);
        plate(SIDE, t, w - SIDE, t + high, DEEP);
        String mark = p.lost > 0 ? GuideArt.MISSED : hid.lost > 0 ? GuideArt.GONE : left > 0 ? GuideArt.CHEST : more > 0 ? GuideArt.GLINT : p.later > 0 ? GuideArt.CHEST : hid.later > 0 ? GuideArt.GLINT : GuideArt.CHECK;
        String still = p.call != null ? p.call.text : left > 0 && more > 0 ? say(R.string.guide_both_still, counted(Guide.CHEST, left), counted(Guide.HIDDEN, more)) : left > 0 ? many(R.plurals.guide_can_open, left) : more > 0 ? many(R.plurals.guide_hidden_still, more) : null;
        artAt(mark, 10, from + 80, t + high / 2, 1);
        side = from + 160 + 44;
        in = w - SIDE - 40 - side;
        String head, under = null, quiet = null;
        if (gone > 0) {
            List<String> names = new ArrayList<>(p.missed);
            names.addAll(hid.missed);
            boolean named = names.size() == gone;           // (a list with a gap would say that the rest was not missed)
            int same = p.missedElsewhere.size() + hid.missedElsewhere.size();
            head = named ? TextUtils.join(", ", names) : many(R.plurals.guide_missed, gone);
            under = still != null ? still : !named ? null : say(same == 0 ? R.string.guide_missed_sub : same < gone ? hid.lost > 0 ? R.string.guide_missed_some_any : R.string.guide_missed_some
                    : hid.lost > 0 ? R.string.guide_missed_same : R.string.guide_missed_chest);
            quiet = context.getResources().getQuantityString(R.plurals.guide_older, gone);
        } else if (still != null) {
            head = still;
            under = p.call != null ? p.call.more : say(more > 0 ? R.string.guide_can_get_sub : R.string.guide_can_open_sub);
        } else if (p.later + hid.later > 0) {
            head = later(p.later, hid.later, p.here);
        } else head = say(R.string.guide_all_found);
        if (gone > 0 || still != null) {                    // (without it "0 of 10" and "3 still there" would not add up)
            String rest = p.later > p.soon ? found(Guide.CHEST, p.found, p.all, p.later - p.soon, in) : null;
            if (hid.later > hid.soon) rest = (rest == null ? "" : rest + "\n") + found(Guide.HIDDEN, hid.found, hid.all, hid.later - hid.soon, in);
            if (rest != null) under = under == null || gone == 0 && p.call == null ? rest : under + "\n" + rest;
        }
        int us = under == null || p.call == null && p.later + hid.later == 0 ? S : fit(under, S, false, in, high - 38 - tall(head, LEAST, true, in));
        if (quiet != null && fit(head, M, true, in, high - 38 - high(S) - 6 - tall(quiet, S, false, in)) == LEAST) quiet = null;
        float room = high - 32 - (under != null ? tall(under, us, false, in) + 6 : 0) - (quiet != null ? tall(quiet, S, false, in) + 6 : 0);
        int size = fit(head, M, true, in, room);
        List<String> name = wrap(head, size, true, in);
        while (name.size() > 1 && name.size() * high(size) > room) name.remove(name.size() - 1);
        float at = t + (high - (high - 32 - room) - name.size() * high(size)) / 2;
        boolean cut = name.size() < wrap(head, size, true, in).size();
        for (int i = 0; i < name.size(); i++, at += high(size)) text(name.get(i) + (cut && i == name.size() - 1 ? " …" : ""), side, at, size, INK, true, -1, loose(in));
        if (under != null) at += 6 + block(under, side, at + 6, us, INK, false, -1, in);
        if (quiet != null) block(quiet, side, at + 6, S, DIM, false, -1, in);
    }

    // ---- the goals and the settings ----

    private void goals() {
        float in = w - 2 * SIDE, end = 144;
        List<Guide.Goal> own = new ArrayList<>(), story = new ArrayList<>();
        for (Guide.Goal g : now.goals) (g.story ? story : own).add(g);
        for (Guide.Goal g : own) end += goal(g, 0, false);
        float each = high(M) + high(S) + 22, bottom = end + (story.isEmpty() ? 0 : (story.size() + 1) / 2 * each + 74);
        most = Math.max(0, bottom - h);
        scroll = Math.max(0, Math.min(most, scroll));
        c.save();
        c.clipRect(0, TITLE, w, h);
        float y = 144 - scroll;
        for (Guide.Goal g : own) y += goal(g, y, true);
        if (!story.isEmpty()) {
            if (!own.isEmpty()) rule(SIDE, y + 2, in);
            y += 40;
            for (int i = 0; i < story.size(); i++) {
                Guide.Goal g = story.get(i);
                float x = SIDE + i % 2 * in / 2, t = y + i / 2 * each, tx = x + 101, all = high(M) + high(S);
                artAt(g.earned ? GuideArt.MEDAL : GuideArt.HIDDEN, 5, x + 37, t + all / 2, 1);
                text(g.text, tx, t, M, g.earned ? INK : DIM, false, -1, in / 2 - 121);
                text(say(g.earned ? R.string.guide_earned : R.string.guide_not_yet), tx, t + high(M), S, g.earned ? GOLD : DIM, false, -1, in / 2 - 121);
            }
        }
        c.restore();
        thumb();
        if (scroll > 0) rule(SIDE, TITLE - 3, in);
        title(say(R.string.guide_goals), HOME);
    }
    /** One that is not of the story, its text on two lines when it is long. Returns its height. */
    private float goal(Guide.Goal g, float y, boolean draw) {
        boolean counts = g.goal > 0 || g.kind == Guide.CHESTS || g.kind == Guide.BESTIARY;
        String of = g.earned ? say(R.string.guide_earned) : !counts ? say(R.string.guide_not_yet)
                : g.goal > 0 && level == EVERYTHING ? say(g.kind == Guide.HERE ? R.string.guide_goal_of_app : R.string.guide_goal_of, thousands.format(g.goal))
                : say(g.kind == Guide.CHESTS ? R.string.guide_goal_found : g.kind == Guide.BESTIARY ? R.string.guide_goal_filled : g.kind == Guide.LEVEL ? R.string.guide_goal_now : g.kind == Guide.HERE ? R.string.guide_goal_app : R.string.guide_so_far);
        String n = g.earned || !counts ? null : thousands.format(g.now), art = g.earned ? GuideArt.CHECK : g.kind == Guide.CHESTS ? GuideArt.CHEST : g.kind == Guide.BESTIARY ? GuideArt.FOE : null;
        float in = w - 2 * SIDE, right = wide(of, S, false) + (n == null ? 0 : 10 + wide(n, M, true)), side = art == null ? 0 : GuideArt.width(art) * 3, room = in - right - (art == null ? 0 : 18 + side) - 24;
        int size = fit(g.text, M, false, room, high(M));
        if (size == LEAST) size = S;
        List<String> t = wrap(g.text, size, false, room);
        float tall = Math.max(high(M), t.size() * high(size)), mid = y + tall / 2;
        if (draw) {
            float is = text(of, w - SIDE, mid - high(S) / 2 + (n == null ? 0 : 3), S, g.earned ? GOLD : DIM, false, 1, in);
            if (n != null) text(n, w - SIDE - is - 10, mid - high(M) / 2, M, GOLD, true, 1, in);
            if (art != null) artAt(art, 3, w - SIDE - right - 18 - side / 2, mid, 1);
            for (int i = 0; i < t.size(); i++) text(t.get(i), SIDE, mid + (i - t.size() / 2f) * high(size), size, INK, false, -1, loose(room));
            if (g.goal > 0) trail(y + 12 + tall, g.earned ? 1 : (float) g.now / g.goal);
        }
        return tall - high(M) + (g.goal > 0 ? 132 : 98) + (large ? 14 : 0);
    }
    /** How far a goal is: a dotted way with a flag on it. */
    private void trail(float y, float part) {
        int n = (int) ((w - 2 * SIDE + 10) / 22), on = Math.min(n - 1, Math.round(n * Math.min(1, part)));
        for (int i = 0; i < n; i++) {
            float x = SIDE + i * 22, is = i < on ? 11 : 9;
            fill.setColor(i < on ? ROAD : Color.argb(107, 160, 176, 224));
            if (i != on) c.drawRect(x, y, x + is, y + is, fill);
        }
        art(GuideArt.FLAG, 2, SIDE + on * 22 - 4, y - 16);
    }

    private void settings() {
        title(say(R.string.guide_settings), HOME);
        float in = w - 2 * SIDE, one = (in - 50) / 3;
        text(say(R.string.guide_how_much), SIDE, 122, M, INK, false, -1, in);
        int[] names = { R.string.guide_counts, R.string.guide_hints, R.string.guide_everything }, helps = { R.string.guide_counts_help, R.string.guide_hints_help, R.string.guide_everything_help };
        for (int i = 0; i < 3; i++) {
            float l = SIDE + i * (one + 25), mid = l + one / 2;
            boolean on = i == level;
            int to = i;
            c.save();
            path.reset();
            fill.setColor(on ? GOLD : DEEP);
            c.drawRoundRect(l, 196, l + one, 532, 14, 14, fill);
            c.restore();
            if (i == COUNTS) artAt(GuideArt.CHEST, 6, mid, 274, 1);
            else if (i == HINTS) {
                artAt(GuideArt.CHEST, 6, mid - 56, 274, 1);
                artAt(GuideArt.QUESTION, 6, mid + 56, 274, 1);
            } else plan(mid - 100, 216);
            String name = say(names[i]);
            float tick = on ? 60 : 0, is = Math.min(one - 28 - tick, wide(name, M, true)), x = mid - (is + tick) / 2;
            if (on) art(GuideArt.TICK, 4, x, 342 + high(M) / 2 - 16);
            text(name, x + tick, 342, M, on ? DARK : INK, true, -1, one - 28 - tick);
            String help = say(helps[i]);
            float t = 348 + high(M);
            block(help, mid, t, fit(help, S, false, one - 28, 528 - t), on ? DARK : DIM, false, 0, one - 28);
            touch(l, 196, l + one, 532, () -> { level = to; unmarked = false; listener.onChoice(); });
        }
        choice(570, R.string.guide_notice, R.string.deck_on, R.string.deck_off, notice, () -> notice = true, () -> notice = false);
        choice(686, R.string.guide_text, R.string.guide_normal, R.string.guide_large, !large, () -> large = false, () -> large = true);
    }
    private void choice(float y, int label, int a, int b, boolean first, Runnable yes, Runnable no) {
        float r = w - SIDE, one = 264;
        String t = say(label);
        float in = r - 2 * one - 14 - 24 - SIDE;
        int size = fit(t, M, false, in, high(M));
        block(t, SIDE, y + 52 - tall(t, size, false, in) / 2, size, INK, false, -1, in);
        button(say(a), r - 2 * one - 14, y + 2, r - one - 14, first, true, () -> { yes.run(); listener.onChoice(); });
        button(say(b), r - one, y + 2, r, !first, true, () -> { no.run(); listener.onChoice(); });
    }
    /** A floor with a marked chest. */
    private void plan(float x, float y) {
        float[] p = { 4, 4, 88, 4, 88, 36, 112, 36, 112, 4, 196, 4, 196, 112, 112, 112, 112, 72, 88, 72, 88, 112, 4, 112 };
        path.reset();
        path.moveTo(x + p[0], y + p[1]);
        for (int i = 2; i < p.length; i += 2) path.lineTo(x + p[i], y + p[i + 1]);
        path.close();
        fill.setColor(Color.rgb(56, 72, 156));
        c.drawPath(path, fill);
        line.setColor(Color.rgb(130, 150, 214));
        line.setStrokeWidth(7);
        c.drawPath(path, line);
        artAt(GuideArt.CHEST, 3, x + 154, y + 58, 1);
        ring(x + 154, y + 58, 38);
    }

    // ---- on the map ----

    /** Four corners around a spot. */
    private void ring(float x, float y, float r) {
        float arm = Math.min(16, r * 0.42f), thick = Math.max(4, r * 0.19f);
        for (int pass = 0; pass < 2; pass++) {
            line.setColor(pass == 0 ? Color.rgb(26, 15, 2) : GOLD);
            line.setStrokeWidth(pass == 0 ? thick + 7 : thick);
            line.setStrokeCap(Paint.Cap.SQUARE);
            for (int i = 0; i < 4; i++) {
                float a = i % 2 == 0 ? 1 : -1, b = i < 2 ? 1 : -1;
                path.reset();
                path.moveTo(x + a * r, y + b * (r - arm));
                path.lineTo(x + a * r, y + b * r);
                path.lineTo(x + a * (r - arm), y + b * r);
                c.drawPath(path, line);
            }
            line.setStrokeCap(Paint.Cap.BUTT);
        }
    }
    /** The chests and the hidden things that are left on this map of the game, on its picture: zoom = screen for each pixel of the game; left, top = what is at the corner. */
    void marks(Canvas canvas, int map, float left, float top, float zoom, float scale) {
        open(canvas, 0, 0, 0, 0, scale);
        List<float[]> all = new ArrayList<>();
        float near = 1000;                                  // side by side they get smaller, so that each one is seen
        for (Heap i : heaps()) for (Guide.Spot p : i.spots) if (p.map == map) {
            float[] a = { (p.x - left) * zoom / scale, (p.y - top) * zoom / scale, i.kind };
            for (float[] b : all) near = Math.min(near, Math.max(Math.abs(a[0] - b[0]), Math.abs(a[1] - b[1])));
            all.add(a);
        }
        float r = Math.max(15, Math.min(42, near / 2 - 14));
        for (float[] a : all) {
            artAt(art((int) a[2]), r > 36 ? 3 : r > 16.5f ? 2 : 1, a[0], a[1], 1);
            ring(a[0], a[1], r);
        }
        c.restore();
    }
    /** The line under the map: what is left, or what the marks show. */
    void strip(Canvas canvas, float left, float top, float width, float scale) {
        open(canvas, left, top, width, STRIP * scale, scale);
        float l = 26, r = w - 26, x = l;
        rule(l, 0, r - l);
        boolean marks = marks(), hot = now.last && !marks;
        String t = now.strip, no = say(R.string.guide_unmark);
        List<Heap> heaps = heaps();
        boolean both = heaps.size() > 1;
        if (marks && both && now.here > 0 && now.hiddenHere > 0) {     // each number behind its own drawing
            for (Heap p : heaps) {
                artAt(art(p.kind), 2, x + 16, 49, 1);
                x += 40 + text(thousands.format(p.here), x + 40, 49 - high(S) / 2, S, INK, true, -1, 100) + 18;
            }
            t = say(now.elsewhere + now.hiddenElsewhere > 0 ? R.string.guide_marks_more : R.string.guide_marks_here);
        } else {
            Heap one = marks && both && now.here == 0 ? heaps.get(1) : heaps.isEmpty() ? null : heaps.get(0);
            if (marks) {
                String there = one.elsewhere > 0 ? many(R.plurals.guide_elsewhere, one.elsewhere) : null;
                t = one.here == 0 ? there == null ? now.strip : there : say(R.string.guide_here, one.here) + (both ? ", " + say(R.string.guide_rest_elsewhere) : there != null ? ", " + there : "");
                if (both && one.here == 0) t = say(R.string.guide_all_elsewhere);
            }
            String art = hot ? GuideArt.GLASS : one == null ? now.lines.isEmpty() ? GuideArt.CHEST : art(now.lines.get(0)) : both && (!marks || one.here == 0) ? GuideArt.pair(GuideArt.CHEST, GuideArt.GLINT) : art(one.kind);
            float k = marks || GuideArt.width(art) > 22 ? 2 : 3;
            artAt(art, k, x + GuideArt.width(art) * k / 2, 49, 1);
            x += GuideArt.width(art) * k + (marks ? 12 : 20);
        }
        if (marks) r -= text(no, r, 49 - high(LEAST) / 2, LEAST, GOLD, true, 1, r - l) + 16;
        else {
            head(r - 25, 49, 0, 13, 6, hot ? GOLD : DIM);
            r -= 60;
        }
        int size = wide(t, S, hot) <= r - x ? S : LEAST;
        List<String> two = wrap(t, size, hot, r - x);
        float step = two.size() > 1 ? 42 : high(size);
        for (int i = 0; i < two.size(); i++) text(two.get(i), x, 49 - high(size) / 2 + (i - (two.size() - 1) / 2f) * step, size, hot ? GOLD : INK, hot, -1, loose(r - x));
        touch(26, 3, w - 26, 95, marks ? () -> mark(false) : listener::onOpen);
        c.restore();
    }
}
