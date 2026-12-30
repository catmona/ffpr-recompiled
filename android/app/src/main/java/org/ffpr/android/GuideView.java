package org.ffpr.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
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
    private static final int HOME = 0, WHERE = 1, BACK = 2, PLACE = 3, NUDGE = 4, GOALS = 5, SETTINGS = 6, ALL = 7;
    private static final int XL = 0, M = 1, S = 2, LEAST = 3;
    private static final int[][] SIZE = { { 72, 48, 38, 38 }, { 84, 58, 48, 38 } }, HIGH = { { 84, 58, 48, 48 }, { 98, 70, 58, 48 } };
    private static final float SIDE = 46, BORDER = 3.78f, TITLE = 124, WELL = 170, LOW = 140, FOOT = 130, EDGE = 24;
    private static final int INK = DeckView.INK, GOLD = DeckView.GOLD, SOFT = Color.argb(33, 255, 255, 255), ROAD = Color.rgb(214, 176, 92);
    private final int DIM = DeckView.DIM, DARK = DeckView.BOTTOM, DEEP = DeckView.own(Color.argb(128, 5, 8, 44)), RIM = DeckView.own(Color.argb(153, 160, 176, 224)), NIGHT = DeckView.own(Color.rgb(6, 9, 48));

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
    /** What is said as soon as the drawings have shown what was found; null: nothing waits. */
    private Guide.Screen next;
    private final GuideMoves moves = new GuideMoves(plain, strong);
    private Map<Integer, Integer> looks = new HashMap<>();
    private int page = HOME, before = HOME, opened, area = -1;
    /** Another number as soon as it can look another way. */
    int changed;
    /** marked: the player wants the marks on the map; unmarked: does not, although they show unasked. */
    private boolean marked, unmarked, told, seek;
    private float scroll, most, passed;               // passed: where the way back was when a place of it was opened

    private Canvas c;
    private float s = 1, ox, oy, w, h, foot, clip, rim;  // of the page that is being drawn: its scale, its corner on the screen, its size; rim: how far its edge reaches into it

    GuideView(Context context, Listener l) {
        this.context = context;
        listener = l;
        thousands = NumberFormat.getIntegerInstance(context.getResources().getConfiguration().getLocales().get(0));
        scroller = new OverScroller(context);
        line.setStyle(Paint.Style.STROKE);
        pen.setFontFeatureSettings("tnum");
    }

    // ---- what the player and the game say ----

    /** seen: it is before the player's eyes at this moment. Only then what was found there moves; anywhere else it is simply so. */
    void show(Guide.Screen g, boolean seen) {
        if (next != null && moves.marking() && g.ready && g.load == next.load && g.area == next.area) { next = g; return; }      // (one more thing while the first ones move)
        finish();
        if (seen && moves.begin(now, g)) {
            next = g;
            changed++;
        } else take(g);
    }
    /** Before each drawing. Returns whether something moves. */
    boolean moves() {
        if (!moves.moving()) return false;
        if (moves.marking() && moves.marked()) {
            moves.turn();
            Guide.Screen g = next;
            next = null;
            take(g);
        }
        if (!moves.marking() && moves.over()) {
            moves.stop();
            changed++;
        }
        return moves.moving();
    }
    /** What moves is where it belongs. */
    void finish() {
        if (!moves.moving()) return;
        moves.stop();
        settled();
    }
    /** What moves cannot be drawn: it is where it belongs from here on. false: nothing moves, and the fault is not of a movement. */
    boolean still(RuntimeException e) {
        if (!moves.moving()) return false;
        moves.off(e);
        settled();
        return true;
    }
    private void settled() {
        changed++;
        Guide.Screen g = next;
        next = null;
        if (g != null) take(g);
    }
    /** What moves on the page, over it. */
    void move(Canvas canvas) { moves.draw(canvas); }
    void moved(Canvas canvas) { moves.drawBefore(canvas); }
    /** How far the page has come over the one before. */
    float come() { return moves.come(); }
    float edge(RectF in) { return moves.edge(in.top, in.bottom); }

    private void take(Guide.Screen g) {
        changed++;
        boolean none = g.left + g.hiddenLeft == 0;
        if (g.area != area || none) marked = unmarked = false;
        if (page == WHERE && g.area != area) go(HOME);
        if (g.hint == null || now.hint == null || !g.hint.answer.equals(now.hint.answer)) told = false;
        if (page == ALL && (g.area != area || !names(g).equals(names(now)))) {      // (another list: from its top)
            scroll = 0;
            scroller.forceFinished(true);
        }
        area = g.area;
        now = g;
        if (!there(page)) go(HOME);
    }
    private static List<String> names(Guide.Screen g) {
        List<String> to = new ArrayList<>();
        for (Guide.Line l : g.lines) to.add(l.id);
        return to;
    }
    /** Whether there is something for that page to say. A touch can come just after what it was for has gone. */
    private boolean there(int page) {
        return page == NUDGE ? now.hint != null : page == WHERE ? now.left + now.hiddenLeft > 0 : page == ALL ? !now.lines.isEmpty() : page == BACK || page == PLACE ? !now.back.isEmpty() : page != GOALS || !now.goals.isEmpty();
    }
    /** How each place is drawn on the way back (GuideArt.place), by its area. */
    void looks(Map<Integer, Integer> byArea) { looks = byArea; changed++; }
    boolean ready() { return now.ready; }
    /** Whether the hint has been opened. */
    boolean told() { return told; }
    /** Whether the page of the hint is open. */
    boolean nudges() { return page == NUDGE; }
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
    boolean warns() { return !now.lines.isEmpty(); }
    /** Whether nothing at all can be missed here. */
    boolean sure() { return now.lines.isEmpty() && now.left + now.hiddenLeft == 0; }

    private void go(int to) {
        finish();
        changed++;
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

    /** Before each drawing of it: nothing to touch yet. */
    void clear() {
        targets.clear();
        acts.clear();
        moves.clear();
    }
    boolean tap(float x, float y) {
        for (int i = targets.size() - 1; i >= 0; i--) if (targets.get(i).contains(x, y)) { Runnable act = acts.get(i); finish(); changed++; act.run(); return true; }
        return false;
    }
    void hold() { scroller.forceFinished(true); }
    void drag(float dy) { scroll = Math.max(0, Math.min(most, scroll + dy / s)); changed++; }
    boolean rolls() { return !scroller.isFinished(); }
    void fling(float v) {
        scroller.fling(0, (int) scroll, 0, (int) (-v / s), 0, 0, 0, (int) most);
        if (page == BACK) rest(scroller.getFinalY(), 450);
    }
    /** The finger has gone: the way back comes to rest where no place is cut. */
    void settle() { if (page == BACK && most > 0 && scroller.isFinished()) rest(scroll, 220); }
    private void rest(float near, int ms) {
        int from = Math.round(scroll), to = Math.round(Math.min(most, Math.round(near / pitch) * pitch));
        scroller.forceFinished(true);
        if (to != from) scroller.startScroll(0, from, 0, to - from, ms);
        listener.redraw();
    }

    // ---- the parts that every page uses ----

    private void open(Canvas canvas, float left, float top, float width, float high, float scale) {
        c = canvas;
        s = scale;
        ox = left;
        oy = top;
        w = width / s;
        h = high / s;
        foot = h - FOOT;
        clip = 0;
        if (width > 0) moves.page(ox, oy, s);           // (the marks have no page of their own: they move by themselves)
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
    /** In a town nothing lies on floors: the words for its parts. */
    private static final java.util.Map<Integer, Integer> IN_TOWN = new java.util.HashMap<>();
    static {
        int[][] all = {
                { R.string.guide_where_help, R.string.guide_where_town }, { R.string.guide_mark_far_any, R.string.guide_mark_far_any_town },
                { R.string.guide_all_elsewhere, R.string.guide_all_elsewhere_town }, { R.string.guide_mark_far, R.string.guide_mark_far_town },
                { R.string.guide_this_floor, R.string.guide_this_floor_town }, { R.string.guide_other_floor, R.string.guide_other_floor_town },
                { R.string.guide_other_floors, R.string.guide_other_floors_town }, { R.string.guide_on_floors, R.string.guide_on_floors_town },
                { R.string.guide_on_this_floor, R.string.guide_on_this_floor_town }, { R.string.guide_on_other_floor, R.string.guide_on_other_floor_town },
                { R.string.guide_on_other_floors, R.string.guide_on_other_floors_town }, { R.string.guide_mark_rest, R.string.guide_mark_rest_town },
                { R.string.guide_mark_rest_any, R.string.guide_mark_rest_any_town },
                { R.string.guide_marks_more, R.string.guide_marks_more_town }, { R.string.guide_rest_elsewhere, R.string.guide_rest_elsewhere_town },
        };
        for (int[] i : all) IN_TOWN.put(i[0], i[1]);
    }
    private String say(int id, Object... with) {
        int of = looks.getOrDefault(now.area, 0) == GuideScene.TOWN ? IN_TOWN.getOrDefault(id, id) : id;
        return with.length == 0 ? context.getString(of) : context.getString(of, with);
    }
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
        float l = align < 0 ? x : align > 0 ? x - is : x - is / 2, base = y + high(size) / 2 + 0.342f * size(i);
        if (moves.writes(t, x, y, align, l, base, high(size), size(i), color, bold, pen)) {
            c.drawText(moves.first(), l, base, pen);
            c.drawText(moves.rest, moves.restAt(), base, pen);
        } else c.drawText(t, l, base, pen);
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
    /** What can be asked for at a last chance, and under it what the answer gives away. Its right side is at r; returns the left one. */
    private float ask(int label, int help, float r, float y, Runnable act) {
        String t = say(label), u = help == 0 ? "" : say(help);
        float is = Math.max(help == 0 ? 0 : 440, Math.max(wide(t, M, true) + 80, wide(u, S, false)));
        button(t, r - is, y, r, true, false, act);
        if (help != 0) text(u, r - is / 2, y + 104, S, INK, false, 0, is);
        return r - is;
    }
    /** What can be asked for, on the plate at the foot of a page, and beside it what the answer gives away or what is known already. */
    private void askBar(int label, List<String> beside, float t, boolean lit, Runnable act) {
        plate(SIDE, t, w - SIDE, t + LOW, DEEP);
        float is = Math.max(400, wide(say(label), M, lit) + 80), x = SIDE + 20 + is + 34, room = w - SIDE - 24 - x;
        button(say(label), SIDE + 20, t + 20, SIDE + 20 + is, lit, false, act);
        List<String> l = new ArrayList<>();
        int size = S;
        for (String i : beside) if (wide(i, S, false) > room) size = LEAST;
        for (String i : beside) {
            List<String> more = wrap(i, size, false, room);
            if ((l.size() + more.size()) * high(size) <= LOW - 8) l.addAll(more);        // (what has no room is left out whole)
        }
        for (int i = 0; i < l.size(); i++) text(l.get(i), x, t + LOW / 2 + (i - l.size() / 2f) * high(size), size, i == 0 ? INK : DIM, false, -1, loose(room));
    }
    /** The first thing of a page, and at the end of its line, or above it when that is full, how much of it is done. */
    private void headline(String t, String done) {
        float in = w - 2 * SIDE, is = wide(t, XL, true), side = wide(done, S, false);
        boolean beside = is + 40 + side <= in;
        text(say(R.string.guide_before), SIDE, 32, S, GOLD, true, -1, in - (beside ? 0 : side + 40));
        text(t, SIDE, 82, XL, INK, true, -1, in);
        text(done, w - SIDE, beside ? 82 + high(XL) / 2 + 0.342f * (size(XL) - size(S)) - high(S) / 2 : 32, S, DIM, false, 1, in);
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
        String t = later > 0 ? withLater(kind, found, total, later, S, false, max) : null;
        return t != null ? t : say(hides ? R.string.guide_found_hidden : R.string.guide_found, found, total);
    }
    private String withLater(int kind, int found, int total, int later, int size, boolean bold, float max) {
        for (String t : new String[] { context.getResources().getQuantityString(kind == Guide.HIDDEN ? R.plurals.guide_found_hidden_later : R.plurals.guide_found_later, later, found, total, later),
                say(R.string.guide_of_later, found, total, later) }) if (wide(t, size, bold) <= max) return t;
        return null;
    }
    /** A line for each heap with what opens later, in the first size from this one down in which they fit; null: nothing opens later. */
    private Said counts(List<Heap> heaps, int size, boolean bold, float max) {
        boolean later = false;
        for (Heap p : heaps) later |= p.later > 0;
        if (!later) return null;
        Said to = new Said();
        for (to.size = size; ; to.size++) {
            to.lines.clear();
            for (Heap p : heaps) {
                String t = p.later > 0 ? withLater(p.kind, p.found, p.total, p.later, to.size, bold, max) : say(p.kind == Guide.HIDDEN ? R.string.guide_of_hidden : R.string.guide_of_chests, p.found, p.total);
                if (t != null && (to.size == LEAST || wide(t, to.size, bold) <= max)) to.lines.add(t);
                else if (to.size == LEAST) to.lines.add(say(R.string.guide_of_later, p.found, p.total, p.later));
            }
            if (to.lines.size() == heaps.size()) return to;
        }
    }
    private static final class Said { int size; final List<String> lines = new ArrayList<>(); }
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
    /** The same from side to side, with as much air between the rows as beside the chests, and the last row as full as it can be; null: that does not go. */
    private static int[] even(int n, float width, float high, int k) {
        for (; k > 2; k--) {
            int[] to = null;
            int gone = n;
            for (int each = 2; each <= n && each * 17 * k - k <= width; each++) {
                int rows = (n + each - 1) / each;
                if (rows == 1) return new int[] { k, n };
                float air = (width - 16 * k * each) / (each - 1);
                if (rows * 13 * k + (rows - 1) * air > high || rows * each - n > gone) continue;
                gone = rows * each - n;
                to = new int[] { k, each };
            }
            if (to != null) return to;
        }
        return null;
    }
    private static float deep(int n, int[] g, float air) {
        int rows = (n + g[1] - 1) / Math.max(1, g[1]);
        return (rows * 13 + (rows - 1) * air) * g[0];
    }
    private void things(int kind, int found, int left, int lost, float x, float y, int[] g) { things(kind, found, left, lost, x, y, g, g[0]); }
    /** With so much air on each side. */
    private void things(int kind, int found, int left, int lost, float x, float y, int[] g, float air) {
        boolean hides = kind == Guide.HIDDEN;
        int opens = page == PLACE && !hereNow() ? 0 : Math.min(left, moves.taken[hides ? GuideMoves.HIDDEN : GuideMoves.CHEST]);
        for (int i = 0; i < found + left + lost; i++)
            if (i >= found && i < found + opens) moves.opens(hides, i - found, g[0], x + i % g[1] * (16 * g[0] + air), y + i / g[1] * (13 * g[0] + air), false);
            else art(i < found ? hides ? GuideArt.TAKEN : GuideArt.OPENED : i < found + left ? art(kind) : hides ? GuideArt.GONE : GuideArt.MISSED, g[0], x + i % g[1] * (16 * g[0] + air), y + i / g[1] * (13 * g[0] + air));
    }

    private boolean hereNow() {
        for (Guide.Place i : now.back) if (i.area == opened) return i.here;
        return false;
    }
    /** The drawing of a kind of things before their number: one of them opens there when some were found. */
    private void one(String art, float k, float x, float y) {
        boolean hides = art.equals(GuideArt.GLINT);
        if ((hides || art.equals(GuideArt.CHEST)) && moves.taken[hides ? GuideMoves.HIDDEN : GuideMoves.CHEST] > 0) moves.opens(hides, 0, k, Math.round(x), Math.round(y), true);
        else art(art, k, x, y);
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
        String art, text, more, id;
        int times = 1;
        /** It says once more what a count says, for the sake of its reason. */
        boolean counted;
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
    /** The lines of the guide without what the counts of this place already say. */
    private List<Guide.Line> rest() {
        List<Guide.Line> to = new ArrayList<>();
        boolean[] said = new boolean[Guide.MIXED + 1];
        for (Guide.Line l : now.lines) {
            int foes = l.of[Guide.ENEMY], swimmers = l.of[Guide.SEA], others = l.left - l.of[Guide.CHEST] - l.of[Guide.HIDDEN];
            if (l.keep || said[l.kind] || !l.whole || others != foes && others != swimmers) { to.add(l); continue; }
            said[l.kind] = true;
            if (others == 0) continue;
            Guide.Line foe = new Guide.Line();              // (of finds and enemies in one sentence, the enemies)
            foe.kind = foes > 0 ? Guide.ENEMY : Guide.SEA;
            foe.of[foe.kind] = foe.left = others;
            foe.id = l.id;
            foe.text = many(foes > 0 ? R.plurals.guide_enemies : R.plurals.guide_sea_enemies, others) + " " + say(R.string.guide_not_met);
            foe.more = l.more;
            foe.last = l.last;
            to.add(foe);
        }
        return to;
    }
    private List<Row> others(String said) {
        String first = said;
        List<Row> to = new ArrayList<>();
        for (Guide.Line l : rest()) {
            Row r = row(art(l), l.text, l.more != null && l.more.equals(said) ? null : l.more);
            r.id = l.id;
            if ((l.kind == Guide.ENEMY || l.kind == Guide.SEA) && l.left == 2) r.times = 2;
            if (l.more != null) said = l.more;
            to.add(r);
        }
        List<Row> why = new ArrayList<>();                  // (a line that the count of this place says already can have a reason, and that is not said yet: it goes first)
        for (Guide.Line l : now.lines) {
            boolean told = l.more == null || !l.whole || l.keep || l.more.equals(first);
            for (Row r : to) told |= l.more != null && r.more != null && r.more.contains(l.more);
            for (Row r : why) told |= l.more != null && r.more.contains(l.more);
            if (told) continue;
            Row r = row(art(l), l.text, l.more);
            r.id = l.id;
            r.counted = true;
            why.add(r);
        }
        why.addAll(to);
        return why;
    }
    /** The lines for which there is room, and for the rest one that leads to all of them: nothing that can be missed goes without a word. */
    private List<Row> page(List<Row> l, float y, float high) {
        float in = w - 2 * SIDE;
        if (l.size() < 2 || rows(l, SIDE, 0, in, high, 0, false) <= high) return l;
        List<Row> to;
        int k = l.size();
        do {
            to = new ArrayList<>(l.subList(0, --k));
            int n = 0;
            for (Row r : l.subList(k, l.size())) if (!r.counted) n++;       // (that page has the reason beside the count)
            to.add(row(GuideArt.STAIRS, many(R.plurals.guide_more, Math.max(1, n)), null));
        } while (k > 0 && rows(to, SIDE, 0, in, high, 0, false) > high);
        touch(SIDE, y, w - SIDE, y + high, () -> go(ALL));
        return to;
    }
    /** What is left in this place, on a line for each kind. */
    private List<Row> counts(boolean together) {
        List<Row> to = new ArrayList<>();
        List<Heap> heaps = heaps();
        if (heaps.size() > 1 && together)
            to.add(row(GuideArt.pair(GuideArt.CHEST, GuideArt.GLINT), say(R.string.guide_both_left, counted(Guide.CHEST, now.left), many(R.plurals.guide_and_hidden, now.hiddenLeft)), null));
        else for (Heap p : heaps) to.add(row(art(p.kind), p.kind == Guide.HIDDEN ? leftHere(p) : many(R.plurals.guide_left, p.left), found(p, w - 2 * SIDE - 200)));
        return to;
    }
    /** All that can be missed now, each with its reason, and what is left here, on a page of its own. */
    private void all() {
        List<Row> l = counts(true);
        for (Guide.Line i : now.lines) if (i.whole && !i.keep && i.more != null) l.get(0).more = i.more;       // (the count stands for that line, and gives its reason)
        for (Guide.Line i : rest()) { Row r = row(art(i), i.text, i.more); r.id = i.id; l.add(r); }
        float room = h - TITLE - 40, high = rows(l, SIDE, 0, w - 2 * SIDE, room, 0, false);
        most = high - room > 16 ? high - room : 0;          // (too much for the page: it rolls; a hair too much goes into its margins)
        scroll = Math.max(0, Math.min(most, scroll));
        c.save();
        if (most > 0) { c.clipRect(0, TITLE, w, h - rim); moves.clip(TITLE); }
        rows(l, SIDE, TITLE + 20 - scroll, w - 2 * SIDE, most > 0 ? high : room, 0, true);
        c.restore();
        if (most - scroll >= 1) fade();
        thumb();
        if (scroll > 0) rule(SIDE, TITLE - 3, w - 2 * SIDE);
        title(say(now.last ? R.string.guide_last : R.string.guide_before), HOME);
    }
    /** Lines with their drawings, in the middle of a height: smaller until they fit. Returns the height taken. */
    private float rows(List<Row> l, float x, float y, float width, float high, int first, boolean draw) {
        for (int step = first; ; step++) {
            int size = step == 0 ? M : step < 3 ? S : LEAST, quiet = step == 0 || step == 1 ? S : LEAST, k = step > 1 ? 3 : l.size() > 1 ? 4 : step == 1 ? 5 : large ? 4 : 6;
            float gap = step > 1 ? 12 : 22, side = 0, all = -gap, in;
            for (Row r : l) side = Math.max(side, (GuideArt.width(r.art) * (l.size() == 1 ? r.times : 1) + (l.size() == 1 ? (r.times - 1) * 3 : 0)) * r.side(k));
            in = width - side - 30;
            float[] tall = new float[l.size()];
            for (int i = 0; i < tall.length; i++) {
                Row r = l.get(i);
                tall[i] = tall(r.text, size, false, in) + (r.more != null ? tall(r.more, quiet, false, in) : 0);
                all += Math.max(tall[i], GuideArt.height(r.art) * r.side(k)) + gap;
            }
            if (all > high && step < 3) continue;
            if (!draw) return all;
            moves.list(y, y + high);
            float at = y + (high - all) / 2;
            int ticked = 0;
            for (int i = 0; i < tall.length; i++) {
                Row r = l.get(i);
                int n = r.side(k);
                float is = GuideArt.width(r.art) * n, own = Math.max(tall[i], GuideArt.height(r.art) * n), t = at + (own - tall[i]) / 2;
                if (l.size() == 1 && r.times == 1 && moves.isDone(r.id)) moves.ticks(r.art, ticked, n, x, at + (own - GuideArt.height(r.art) * n) / 2);
                else if (l.size() == 1) for (int j = 0; j < r.times; j++) art(r.art, n, x + j * (is + 3 * n), at + (own - GuideArt.height(r.art) * n) / 2);
                else if (moves.isDone(r.id)) moves.ticks(r.art, ticked, n, x + (side - is) / 2, at + (own - GuideArt.height(r.art) * n) / 2);
                else if (r.id == null) one(r.art, n, x + (side - is) / 2, at + (own - GuideArt.height(r.art) * n) / 2);
                else art(r.art, n, x + (side - is) / 2, at + (own - GuideArt.height(r.art) * n) / 2);
                if (moves.isDone(r.id)) {
                    List<String> words = wrap(r.text, size, false, in);
                    for (int j = 0; j < words.size(); j++) moves.strikes(ticked + j, x + side + 30, t + (j + 0.55f) * high(size), wide(words.get(j), size, false));
                    ticked++;
                }
                t += block(r.text, x + side + 30, t, size, INK, false, -1, in);
                if (r.more != null) block(r.more, x + side + 30, t, quiet, DIM, false, -1, in);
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
        GuideFrame frame = GuideFrame.of(now.game);
        rim = frame == null ? 0 : frame.deep();
        switch (page) {
        case WHERE: where(); break;
        case BACK: back(); break;
        case PLACE: place(); break;
        case NUDGE: nudge(); break;
        case GOALS: goals(); break;
        case SETTINGS: settings(); break;
        case ALL: all(); break;
        default: if (now.last) lastChance(); else calm();
        }
        if (frame != null) frame.page(c, w, h);
        c.restore();
    }

    /** The foot of the page, always the same: the nudge, and the ways to the other pages. */
    private void foot(boolean up) {
        float r = w - SIDE;
        rule(SIDE, foot, r - SIDE);
        if (now.hint == null) { ways(SIDE, r, foot + 14, false); return; }
        stuck(SIDE, foot + 14, 90, ways(SIDE, r, foot + 14, false) - 20, up);
    }
    /** The way to the nudge, from l to end at most: without the question when that is too long. */
    private void stuck(float l, float y, float high, float end, boolean up) {
        float mid = y + high / 2, from = up ? l : l + 86, room = end - 54 - from;
        if (!up) artAt(GuideArt.SIGN, 4, l + 32, mid, 1);
        String stuck = say(R.string.guide_stuck), what = say(up ? R.string.guide_nudge_close : R.string.guide_nudge);
        float first = up || stuck.isEmpty() ? 0 : wide(stuck + " ", M, false);
        if (first + wide(what, M, false) > room) first = 0;
        if (first > 0) text(stuck, from, mid - high(M) / 2, M, INK, false, -1, first);
        from += first + text(what, from + first, mid - high(M) / 2, M, up ? INK : GOLD, false, -1, room - first);
        head(from + 41, up ? mid + 6 : mid - 6, up ? -90 : 90, 13, 6, DIM);
        touch(l, y, from + 62, y + high, () -> go(up ? before : NUDGE));
    }
    /** To the places passed, the goals and the settings, 90 high with 20 between them: at the right, or over the whole width. Returns where they begin. */
    private float ways(float l, float r, float y, boolean whole) {
        String[] names = { now.back.isEmpty() ? null : say(R.string.guide_back), now.goals.isEmpty() ? null : say(R.string.guide_goals) };
        float x = r - 90, all = 90;
        int n = 0;
        for (String t : names) if (t != null) { x -= wide(t, S, false) + 48 + 20; all += wide(t, S, false) + 48 + 20; n++; }
        float more = whole && n > 0 ? (r - l - all) / n : 0, from = whole ? x = l : x;
        for (int i = 0; i < 2; i++) {
            if (names[i] == null) continue;
            float is = wide(names[i], S, false) + 48 + more;
            int to = i == 0 ? BACK : GOALS;
            rim(x, y, x + is, y + 90);
            text(names[i], x + is / 2, y + 45 - high(S) / 2, S, INK, false, 0, is);
            touch(x, y, x + is, y + 90, () -> go(to));
            x += is + 20;
        }
        rim(r - 90, y, r, y + 90);
        artAt(GuideArt.GEAR, 4, r - 45, y + 45, 1);
        touch(r - 90, y, r, y + 90, () -> go(SETTINGS));
        return from;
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
        to.add(say(R.string.guide_on_this_floor, one && here > 0 ? counted(heaps.get(0).kind, here) : thousands.format(here)));
        if (away > 0) to.add(say(maps(heaps).size() > (here > 0 ? 2 : 1) ? R.string.guide_on_other_floors : R.string.guide_on_other_floor, one ? counted(heaps.get(0).kind, away) : thousands.format(away)));
        return to;
    }
    /** With everything on view the exact spots can be asked for at once. */
    private boolean exact() { return level == EVERYTHING && now.here + now.hiddenHere > 0; }

    /** The place where the party is, from the inside, behind the whole page: under its first lines, which stand on one even tone, and so far down that things can stand on its
     *  floor: so tall, to right, in rows. Its walls are there only where one row leaves as much room above it, and 100 at least: else they would look out between the things as scraps.
     *  Below the floor so much is free, before words or a plate. Returns 0 without room for it, 1: its floor, 2: all of it. */
    private int inside(float top, float floor, float tall, float right, int rows, float free) {
        if (floor - top < 72) return 0;
        boolean all = rows < 2 && floor + 6 - tall - top >= Math.max(tall, 100);
        path.reset();
        path.addRoundRect(0, 0, w, h, 11, 11, Path.Direction.CW);
        c.save();
        c.clipPath(path);
        GuideScene.draw(c, looks.getOrDefault(now.area, 0), w, h, top, floor, floor + 6 - tall, right, free, all);
        c.restore();
        return all ? 2 : 1;
    }
    private void calm() {
        float in = w - 2 * SIDE;
        List<Row> l = others(null);
        List<Heap> heaps = heaps();
        if (!heaps.isEmpty()) {
            Heap one = heaps.get(0), two = heaps.size() > 1 ? heaps.get(1) : null;
            if (two != null) l.add(0, row(art(two.kind), leftHere(two), found(two, in - 200)));
            int all = one.found + one.left;
            boolean asks = level > COUNTS, alone = l.isEmpty();
            float end = alone ? foot - EDGE : l.size() > 1 ? 438 : 454, t = asks ? end - LOW : end, top = 176, room = t - top - (alone ? 48 : 24);
            int[] g = grid(all, in, room, alone ? 10 : 7, 1), even = null;
            if (all * 17 * 5 <= in + 5) g = new int[] { Math.min(alone ? 10 : 7, (int) (in / (all * 17 - 1))), all };       // (side by side on the floor, not piled up)
            else even = even(all, in, t - 28 - top, alone ? 10 : 7);
            if (even != null) g = even;
            int rows = (all + g[1] - 1) / g[1];
            float ground = alone || asks ? t - 32 : t - 24, air = rows > 1 && even != null ? (in - 16 * g[0] * g[1]) / (g[1] - 1) : g[0], tall = rows * 13 * g[0] + (rows - 1) * air;
            inside(top, ground, tall, SIDE + g[1] * (16 * g[0] + air), rows, t - ground);
            headline(leftHere(one), found(one, in - 40 - wide(say(R.string.guide_before), S, true)));
            things(one.kind, one.found, one.left, 0, SIDE, ground + 6 - tall, g, air);
            if (asks) {
                List<String> help = floors(heaps);
                if (help.size() < 2) help.add(say(exact() ? R.string.guide_mark_help : R.string.guide_where_help));
                askBar(exact() ? R.string.guide_mark : R.string.guide_where, help, t, false, () -> { if (exact()) mark(true); else go(WHERE); });
            }
            if (!alone) rows(page(l, end + 10, foot - end - 14), SIDE, end + 10, in, foot - end - 14, 0, true);
        } else {
            Row first = l.remove(0);
            float end = 470, k = first.side(7), side = GuideArt.width(first.art) * k, x = SIDE + side + 40, room = w - SIDE - x;
            boolean count = now.all + now.hiddenAll > 0;
            String before = say(R.string.guide_before), later = later(now.later - now.soon, now.hiddenLater - now.hiddenSoon, true), chests = found(Guide.CHEST, now.found, now.all, 0, 0), hides = found(Guide.HIDDEN, now.hiddenFound, now.hiddenAll, 0, 0);
            float need = (now.all > 0 ? 106 + wide(chests, S, false) : 0) + (now.hiddenAll > 0 ? 106 + wide(hides, S, false) : 0);
            boolean up = count && later == null && wide(before, S, true) + need <= in;           // (the counts at the end of the first line)
            float t = 96, high = end - t - (count && !up ? 90 : 20);
            int size = fit(first.text, XL, true, room, high - (first.more != null ? high(S) : 0));
            float is = tall(first.text, size, true, room) + (first.more != null ? tall(first.more, S, false, room) + 10 : 0), deep = Math.max(is, GuideArt.height(first.art) * k), floor = end - (count && !up ? 98 : 24);
            if (is > high || !l.isEmpty() && rows(l, SIDE, 0, in, foot - end - 3, 0, false) > foot - end - 3) {      // (too much for one of them to stand out: all alike)
                l.add(0, first);
                text(before, SIDE, 32, S, GOLD, true, -1, in);
                rows(page(l, t, foot - t - 4), SIDE, t, in, foot - t - 4, 0, true);
                foot(false);
                return;
            }
            int n = now.found + now.hiddenFound, each = Math.min(5, Math.min((int) ((floor - t - deep - 18) / 13), (int) (in / (17 * Math.max(1, n)))));
            if (n == 0 || each < 3) each = n = 0;
            boolean inside = inside(t + deep + 10, floor, 13 * each, SIDE + n * 17 * each, 1, count && !up ? 0 : 24) > 0;
            float top = inside ? t : t + (high - deep) / 2;
            if (inside && n > 0) {                          // (what was in them stands open)
                things(Guide.CHEST, now.found, 0, 0, SIDE, floor + 6 - 13 * each, new int[] { each, n });
                things(Guide.HIDDEN, now.hiddenFound, 0, 0, SIDE + now.found * 17 * each, floor + 6 - 13 * each, new int[] { each, n });
            }
            text(before, SIDE, 32, S, GOLD, true, -1, in);
            art(first.art, k, SIDE, top);
            float y = Math.max(top, top + (GuideArt.height(first.art) * k - is) / 2);
            y += block(first.text, x, y, size, INK, true, -1, room) + 10;
            if (first.more != null) block(first.more, x, y, S, DIM, false, -1, room);
            if (count) {
                float at = up ? w - SIDE - need + 40 : SIDE, mid = up ? 32 + high(S) / 2 : end - 58;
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
            if (!inside || count && !up) rule(SIDE, end, in);
            if (!l.isEmpty()) rows(page(l, end + 3, foot - end - 3), SIDE, end + 3, in, foot - end - 3, 0, true);
        }
        foot(false);
    }

    private String why() {
        for (Guide.Line l : now.lines) if (l.last) return l.away ? null : l.more;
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
    /** The heaps and the enemies of this place side by side, a big heap on more room, all of it between top and end. */
    private void columns(List<Heap> l, float in, float top, float end, int size, String why) {
        float spare = in - (l.size() - 1) * 50, deep = 0, text = 16 + high(size) + high(S), x = SIDE;
        int things = 0, k = 5;
        for (Heap p : l) {
            spare -= least(p, size) + 1;
            if (p.total > 0) things += p.found + p.left;
        }
        float[] room = new float[l.size()];
        for (int i = 0; i < room.length; i++) {
            Heap p = l.get(i);
            room[i] = least(p, size) + 1 + (p.total > 0 ? spare * (p.found + p.left) / things : 0);
            if (p.total > 0) k = Math.min(k, grid(p.found + p.left, room[i], end - top - text, 5, 1)[0]);
        }
        int rows = 1;
        for (int i = 0; i < room.length; i++) {
            int n = l.get(i).found + l.get(i).left;
            if (l.get(i).total == 0) continue;
            int[] g = grid(n, room[i], end - top - text, k, 1);
            rows = Math.max(rows, (n + g[1] - 1) / g[1]);
            deep = Math.max(deep, deep(n, g, 1));
        }
        float t = (top + end - deep - text) / 2, foot = t + deep + 16;
        lastHead(why, 200, t + deep - 6, deep, w, rows, 0);
        for (int i = 0; i < room.length; i++) {
            Heap p = l.get(i);
            if (p.total > 0) {
                int n = p.found + p.left;
                int[] g = grid(n, room[i], end - top - text, k, 1);
                things(p.kind, p.found, p.left, 0, x, t + deep - deep(n, g, 1), g);
            } else art(art(p.kind), 5, x, t + deep - 5 * GuideArt.height(art(p.kind)));
            text(head(p), x, foot, size, INK, true, -1, room[i]);
            text(p.total > 0 ? found(p, room[i]) : under(p), x, foot + high(size), S, DIM, false, -1, room[i]);
            x += room[i] + 50;
        }
    }
    /** On one line, or on two small ones. */
    private void reason(String why, float x, float y, float max) {
        if (wide(why, LEAST, false) <= max) { text(why, x, y, M, INK, false, -1, max); return; }
        List<String> two = wrap(why, LEAST, false, max);
        for (int i = 0; i < two.size(); i++) text(two.get(i), x, y - 6 + 40 * i, LEAST, INK, false, -1, loose(max));
    }
    /** The place, with its floor there, and over it what it is about. */
    private void lastHead(String why, float top, float floor, float tall, float right, int rows, float free) {
        float x = 184;
        boolean all = inside(top, floor, tall, right, rows, free) == 2;
        art(GuideArt.GLASS, 7, 50, 36);
        text(say(now.lastHere ? R.string.guide_last_here : R.string.guide_last), x, large ? 22 : 30, XL, GOLD, true, -1, w - SIDE - x);
        if (why != null) reason(why, x, (large ? 22 : 32) + high(XL), w - SIDE - x);
        if (!all || top > 200) rule(SIDE, 200, w - 2 * SIDE);        // (else the ceiling of the place is that line)
    }
    private void lastChance() {
        float in = w - 2 * SIDE, end = foot - EDGE, low = large ? LOW : WELL, top = 222;     // (in Large the button says it all: its second line makes room for the things)
        String why = why();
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
        if (beside && heaps.size() > 1) columns(cols, in, top, end - low - 14, names, why);
        else if (beside) {
            String who = l.isEmpty() ? "" : many(foe.kind == Guide.SEA ? R.plurals.guide_sea_enemies : R.plurals.guide_enemies, foe.left), not = say(R.string.guide_not_met);
            float own = l.isEmpty() ? 0 : Math.max(192, Math.max(wide(who, M, true), wide(not, S, false))), text = 16 + high(M) + high(S), room = end - low - 14 - top;
            float right = own > 0 ? Math.min(w - SIDE - own, w - 285) : w - SIDE;
            int all = one.found + one.left;
            int[] g = grid(all, right - SIDE - (own > 0 ? 20 : 0), room - text, l.isEmpty() ? 8 : 5, 1);
            float high = deep(all, g, 1), t = top + (room - high - text) / 2, foot = t + high + 16;
            lastHead(why, 200, t + high - 6, high, SIDE + 17 * g[0] * g[1], (all + g[1] - 1) / g[1], 0);
            things(one.kind, one.found, one.left, 0, SIDE, t, g);
            text(one.kind == Guide.HIDDEN ? leftHere(one) : many(R.plurals.guide_left, one.left), SIDE, foot, M, INK, true, -1, right - SIDE - 20);
            text(found(one, right - SIDE - 20), SIDE, foot + high(M), S, DIM, false, -1, right - SIDE - 20);
            if (own > 0) {
                String art = art(foe.kind);
                art(art, 5, right, t + high - 5 * GuideArt.height(art));
                text(who, right, foot, M, INK, true, -1, own);
                text(not, right, foot + high(M), S, DIM, false, -1, own);
            }
        } else {
            List<Row> counts = counts(l.size() > 1), lines = l;
            boolean told = false;
            for (Guide.Line i : now.lines) told |= i.whole && !i.keep;
            l = new ArrayList<>(counts);
            l.addAll(lines);
            float room = end - low - 14 - top;
            small = low > LOW && rows(l, SIDE, 0, in, room, 0, false) > room;
            if (small) low = LOW;
            room = end - low - 14 - top;
            if (rows(l, SIDE, 0, in, room, 0, false) > room) {      // (too much: the count of this place is the least urgent, when it does not stand for a line)
                l = new ArrayList<>(lines);
                l.addAll(told ? 0 : l.size(), counts(true));
            }
            l = page(l, top, room);
            float all = rows(l, SIDE, 0, in, room, 0, false), floor = end - low - 32;
            boolean inside = floor - top - all - 16 >= 72;      // (what is to be read stands above the place, not on it)
            lastHead(why, top + all + 16, floor, 0, 0, 1, 32);
            rows(l, SIDE, top, in, inside ? all : room, 0, true);
        }
        float t = end - low, r = w - SIDE - 20;
        boolean slim = low == LOW;
        plate(SIDE, t, w - SIDE, end, DEEP);
        if (one != null && level > COUNTS)
            r = exact() ? ask(R.string.guide_mark, slim ? 0 : R.string.guide_mark_help, r, t + (slim ? 20 : 12), () -> mark(true)) - 20 : ask(R.string.guide_where, slim ? 0 : R.string.guide_where_help, r, t + (slim ? 20 : 12), () -> go(WHERE)) - 20;
        String look = say(R.string.guide_save_then);
        float room = r - SIDE - 34;
        List<String> floors = floors(heaps);
        if (floors.isEmpty()) floors = wrap(look, fit(look, S, false, room, low - 20 - high(M)), false, room);
        int size = floors.size() > 1 ? LEAST : S;
        for (String i : floors) if (wide(i, size, false) > room) size = LEAST;
        boolean then = now.lastHere && floors.size() * high(size) <= low - 8 - high(M);
        float y = t + (low - high(M) - (then ? floors.size() * high(size) : 0)) / 2;
        text(say(R.string.guide_save), SIDE + 34, y, M, GOLD, true, -1, room);
        for (int i = 0; then && i < floors.size(); i++) text(floors.get(i), SIDE + 34, y + high(M) + i * high(size), size, INK, false, -1, loose(room));
        foot(false);
    }

    private void where() {
        float in = w - 2 * SIDE, end = foot - EDGE, t = end - LOW;
        List<Heap> heaps = heaps();
        Heap one = heaps.get(0);
        boolean both = heaps.size() > 1, hides = heaps.get(heaps.size() - 1).kind == Guide.HIDDEN;
        String art = now.last ? GuideArt.GLASS : both ? GuideArt.pair(GuideArt.CHEST, GuideArt.GLINT) : art(one.kind);
        float x0 = 242, up = large ? 24 : 34;
        head(69, 99, 180, 13, 6, INK);
        artAt(art, now.last ? 7 : both ? 4 : 6, 157, 99, 1);
        String gold = now.last ? say(now.lastHere ? R.string.guide_last_here : R.string.guide_last) + ". " + say(R.string.guide_save) : say(R.string.guide_before);
        text(gold, x0, up, S, GOLD, true, -1, w - SIDE - x0);
        List<Integer> maps = maps(heaps);
        int here = 0, away = 0, held = hides ? now.hiddenLeft - now.hiddenHere - now.hiddenElsewhere : 0;
        for (Heap p : heaps) {
            here += p.here;
            away += p.elsewhere;
        }
        String head = both ? counted(Guide.CHEST, now.left) + ", " + counted(Guide.HIDDEN, now.hiddenLeft)
                : maps.size() > 1 && held == 0 ? say(R.string.guide_on_floors, counted(one.kind, one.left), maps.size()) : leftHere(one);
        text(head, x0, up + high(S), XL, INK, true, -1, w - SIDE - x0);
        touch(SIDE, 24, w - SIDE, 190, () -> go(HOME));
        rule(SIDE, 200, in);
        Said said = counts(heaps, S, false, both ? (in - 172) / 2 : in - 66);         // (without it "3 left" beside "0 of 10" would not add up)
        float base = t, last = wide(gold, S, true);
        if (said != null && !both && last + 40 + wide(said.lines.get(0), said.size, false) <= w - SIDE - x0) text(said.lines.get(0), w - SIDE, up, said.size, DIM, false, 1, in);
        else if (said != null) {
            base = t - 60;
            float at = SIDE;
            for (int i = 0; i < said.lines.size(); i++) {
                artAt(heaps.get(i).kind == Guide.HIDDEN ? GuideArt.TAKEN : GuideArt.OPENED, 3, at + 24, t - 42, 1);
                at += 66 + text(said.lines.get(i), at + 66, t - 42 - high(said.size) / 2, said.size, DIM, false, -1, in) + 40;
            }
        }

        // a column for each floor, with what lies there, and one for what somebody has
        List<String> names = new ArrayList<>(), signs = new ArrayList<>();
        List<int[]> counts = new ArrayList<>();
        if (here + away > 0) {
            names.add(say(R.string.guide_this_floor));
            signs.add(GuideArt.HERE);
            counts.add(new int[] { one.here, both ? now.hiddenHere : 0 });
        }
        if (away > 0) {
            names.add(say(maps.size() > (here > 0 ? 2 : 1) ? R.string.guide_other_floors : R.string.guide_other_floor));
            signs.add(GuideArt.STAIRS);
            counts.add(new int[] { one.elsewhere, both ? now.hiddenElsewhere : 0 });
        }
        if (held > 0) {
            names.add(say(R.string.guide_somebody));
            signs.add(GuideArt.PERSON);
            counts.add(both ? new int[] { 0, held } : new int[] { held, 0 });
        }
        int n = names.size(), k = n > 2 ? 4 : n > 1 ? 6 : 9, title = n > 1 ? S : M, bold = M;
        float gap = 56, own = (in - (n - 1) * gap) / n, space = base - 203, most = 0, sign = 56;
        String[] what = new String[n];
        for (int i = 0; i < n; i++) {
            int[] of = counts.get(i);
            what[i] = of[0] + of[1] == 0 ? say(hides ? R.string.guide_nothing : R.string.guide_none) : !both ? counted(one.kind, of[0])
                    : of[1] == 0 ? counted(Guide.CHEST, of[0]) : of[0] == 0 ? counted(Guide.HIDDEN, of[1]) : counted(Guide.CHEST, of[0]) + ", " + many(R.plurals.guide_and_hidden, of[1]);
            if (wide(names.get(i), S, false) > own - 60) title = LEAST;
            if (wide(names.get(i), LEAST, false) > own - 56) sign = 0;       // (three columns on a narrow screen: the words without their signs)
            if (n == 1) what[i] = null;                     // (all in one place: the line above says how many)
            while (what[i] != null && bold < LEAST && wide(what[i], bold, true) > own) bold++;
        }
        int deep = 1;                                       // (three columns on a narrow screen: what lies there takes two lines)
        for (String i : what) if (i != null) deep = Math.max(deep, wrap(i, bold, true, own).size());
        float lines = high(title) + (n > 1 ? deep * high(bold) : 0);
        for (int[] of : counts) k = Math.min(k, grid(Math.max(1, of[0] + of[1]), own, space - 88 - lines, k, 1)[0]);
        for (int[] of : counts) most = Math.max(most, deep(Math.max(1, of[0] + of[1]), grid(Math.max(1, of[0] + of[1]), own, 999, k, 1), 1));
        float y = 203 + (space - lines - 24 - most) / 2;
        for (int i = 0; i < n; i++) {
            int[] of = counts.get(i);
            float x = SIDE + i * (own + gap);
            if (i > 0) {
                fill.setColor(SOFT);
                c.drawRect(x - gap / 2 - 1.5f, 203 + 30, x - gap / 2 + 1.5f, base - 30, fill);
            }
            if (sign > 0) artAt(signs.get(i), 3, x + 20, y + high(title) / 2, 1);
            text(names.get(i), x + sign, y, title, n > 1 ? DIM : INK, false, -1, own - sign);
            if (what[i] != null) block(what[i], x, y + high(title), bold, of[0] + of[1] == 0 ? DIM : INK, true, -1, own);
            float at = y + lines + 24;
            int all = Math.max(1, of[0] + of[1]);
            int[] g = grid(all, own, 999, k, 1);
            for (int j = 0; j < all; j++) {
                boolean glints = j >= of[0] || one.kind == Guide.HIDDEN;
                int behind = (j < of[0] ? of[0] : all) - 1 - j;       // (what is taken goes from the end of its row)
                float ax = x + j % g[1] * 17 * k, ay = at + j / g[1] * 14 * k;
                if (i == 0 && here > 0 && of[0] + of[1] > 0 && behind < moves.taken[glints ? GuideMoves.HIDDEN : GuideMoves.CHEST]) moves.opens(glints, behind, k, ax, ay, false);
                else art(of[0] + of[1] == 0 ? hides ? GuideArt.TAKEN : GuideArt.OPENED : art(j < of[0] ? one.kind : Guide.HIDDEN), k, ax, ay);
            }
        }

        List<String> beside = new ArrayList<>();
        if (here > 0) {
            beside.add(say(R.string.guide_mark_help));
            if (away > 0) beside.add(say(hides ? R.string.guide_mark_rest_any : R.string.guide_mark_rest));
            askBar(R.string.guide_mark, beside, t, now.last, () -> mark(true));
        } else {
            plate(SIDE, t, w - SIDE, end, DEEP);
            artAt(away > 0 ? GuideArt.PIN : GuideArt.PERSON, 6, SIDE + 34 + 36, t + LOW / 2, 1);
            String look = say(away == 0 ? R.string.guide_somebody_help : hides ? R.string.guide_mark_far_any : R.string.guide_mark_far);
            float x = SIDE + 34 + 72 + 34, room = w - SIDE - 24 - x;
            int size = fit(look, M, false, room, LOW - 12);
            block(look, x, t + (LOW - tall(look, size, false, room)) / 2, size, INK, false, -1, room);
        }
        foot(false);
    }

    private void nudge() {
        float top = 36, end = foot - EDGE, left = SIDE + 262, in = w - SIDE - 34 - left, cut = end - 184, k = 9, post = end - 4 - k * GuideArt.height(GuideArt.POST), at = SIDE + 30;
        plate(SIDE, top, w - SIDE, end, DEEP);
        art(GuideArt.POST, k, at, post);
        art(GuideArt.AWAKE, k, at + 4 * k, post - 19 * k);
        art(GuideArt.LANTERN, 7, at + 15 * k, post + 17 * k - 5);
        float t = top + 30 + high(S);
        boolean only = told && t + tall(now.hint.first, LEAST, false, in) + 21 + high(S) + tall(now.hint.answer, LEAST, true, in) > end;      // (no room for both steps, on a screen that is not high: the first one has been read)
        leftBeside(left + text(say(only ? R.string.guide_second : R.string.guide_first), left, top + 26, S, GOLD, true, -1, in) + 40, w - SIDE - 34, top + 26);
        if (only) block(now.hint.answer, left, t, fit(now.hint.answer, XL, true, in, end - t - 12), INK, true, -1, in);
        else if (told) {                                         // (the answer is what was asked for: the first step above it is small, and it takes the rest)
            int size = S, as;
            float need;
            while (true) {
                cut = t + tall(now.hint.first, size, false, in) + 18;
                as = fit(now.hint.answer, XL, true, in, end - cut - 3 - high(S) - 36);
                if (size == LEAST || tall(now.hint.answer, as, true, in) <= end - cut - 3 - high(S) - 36) break;
                size++;
            }
            block(now.hint.first, left, t, size, INK, false, -1, in);
            rule(left, cut, in);
            need = high(S) + tall(now.hint.answer, as, true, in);
            t = cut + 3 + Math.min(24, (end - cut - 3 - need) / 2);
            text(say(R.string.guide_second), left, t, S, GOLD, true, -1, in);
            block(now.hint.answer, left, t + high(S), as, INK, true, -1, in);
        } else {
            float mid = (cut + 3 + end) / 2;
            block(now.hint.first, left, t, fit(now.hint.first, XL, true, in, cut - 16 - t), INK, true, -1, in);
            rule(left, cut, in);
            String ask = say(R.string.guide_still_stuck), help = say(R.string.guide_tell_help);
            float is = Math.max(400, wide(say(R.string.guide_tell), M, false) + 72), room = w - SIDE - 34 - is - 4 - left;
            button(say(R.string.guide_tell), w - SIDE - 34 - is, mid - 50, w - SIDE - 34, false, false, () -> told = true);
            boolean two = Math.max(wide(ask, LEAST, false), wide(help, LEAST, false)) <= room;      // (on a narrow screen the button has the line alone)
            if (two) text(ask, left, mid - (high(M) + high(S)) / 2, M, INK, false, -1, room);
            if (two) text(help, left, mid + (high(M) - high(S)) / 2, S, DIM, false, -1, room);
        }
        foot(true);
    }

    /** What is still left here, at the end of a line from x to r: in a few words, or without room for them as numbers. */
    private void leftBeside(float x, float r, float y) {
        List<Heap> heaps = heaps();
        if (heaps.isEmpty()) return;
        String t = heaps.size() > 1 ? counted(Guide.CHEST, now.left) + ", " + counted(Guide.HIDDEN, now.hiddenLeft) : leftHere(heaps.get(0));
        boolean words = x + 62 + wide(t, S, false) <= r;
        for (int i = heaps.size() - 1; i >= 0; i--) {
            if (words && i > 0) continue;
            r -= text(words ? t : thousands.format(heaps.get(i).left), r, y, S, DIM, false, 1, r - x) + 38;
            artAt(art(heaps.get(i).kind), 3, r, y + high(S) / 2, 1);
            r -= 24 + 28;
        }
    }

    /** The note under the map says it in a few lines: what has time and can still be missed; null: nothing. */
    private Row one() { return now.lines.size() == 1 ? others(null).get(0) : null; }
    /** The upper part of the note: a long sentence gets smaller, so that the map keeps its room. Returns its height. */
    private float noteTop(boolean draw) {
        Row r = one();
        if (r == null) { if (draw) calmNote(); return 92; }
        float in = w - 126, high;
        int size = M;
        while ((high = 28 + tall(r.text, size, false, in) + (r.more != null ? tall(r.more, Math.max(S, size), false, in) : 0)) > 300 && size < LEAST) size++;
        if (!draw) return Math.max(92, high);
        artAt(r.art, Math.min(4, 80 / GuideArt.width(r.art)), 52, high / 2, 1);
        float y = 14 + block(r.text, 100, 14, size, INK, false, -1, in);
        if (r.more != null) block(r.more, 100, y, Math.max(S, size), DIM, false, -1, in);
        return Math.max(92, high);
    }
    /** How high the note under the map is, on so much room: that nothing can be missed here or the one thing that can, the nudge, the ways to the other pages. */
    float noteHigh(float width) {
        w = width - 2 * BORDER;
        return noteTop(false) + (now.hint == null ? 133 : 229) + 2 * BORDER;
    }
    /** The note under the map when nothing can be missed here, or one thing that has time. */
    void note(Canvas canvas, RectF in, float scale) {
        float b = BORDER * scale;
        open(canvas, in.left + b, in.top + b, in.width() - 2 * b, in.height() - 2 * b, scale);
        GuideFrame frame = GuideFrame.of(now.game);
        if (frame != null) frame.note(c, w, h);
        float top = noteTop(true);
        rule(26, top, w - 52);
        float r = w - 26, y = top + 3;
        if (now.hint != null) {                             // (being stuck has nothing to do with the chests)
            stuck(20, y, 93, r, false);
            rule(26, y + 93, w - 52);
            y += 96;
        }
        ways(26, r, y + 20, true);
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

    /** Where each place is: the first one alone at the foot, by the sea, and above it three (two on a narrow screen) in each row, to one side and back, as a road
     *  goes. What is missing to full rows is missing in the lowest ones, so that no place stands alone at the top. */
    private int[][] way(int n) {
        int each = w < 1150 ? 2 : 3, full = (n - 1 + each - 1) / each, less = full * each - (n - 1);
        int[][] to = new int[n][];                          // {row, place in it from the left, places in it}
        for (int i = 1, r = 1; i < n; r++) {
            int in = each - less / full - (r - 1 < less % full ? 1 : 0);
            for (int k = 0; k < in; k++) to[i++] = new int[] { r, r % 2 == 1 ? k : in - 1 - k, in };
        }
        if (n > 0) to[0] = new int[] { 0, 0, 1 };
        return to;
    }

    private final List<RectF> taken = new ArrayList<>(), dots = new ArrayList<>();
    private int nameSize;
    private float pitch = 1;                          // from one row of places to the next

    private void back() {
        List<Guide.Place> l = now.back;
        int n = l.size(), rows = n == 0 ? 0 : way(n)[n - 1][0] + 1;
        int[][] at = way(n);
        float room = h - TITLE, widest[] = new float[n], under = 0;
        pitch = room / Math.max(1, Math.min(rows, Math.round(room / 335)));     // (as many rows as fit, and none of them cut)
        nameSize = M;                                       // all the names alike
        for (int i = 0; i < n; i++) {
            widest[i] = at[i][2] > 2 ? Math.min(380, (w - 70) / 3) : i == 0 ? 396 : 460;
            if (wide(l.get(i).name, M, true) > labelRoom(l.get(i), widest[i])) nameSize = S;
        }
        for (int i = 0; i < n; i++) under = Math.max(under, labelHigh(l.get(i), widest[i]));
        float spare = 26 + rim;
        int k = rows == 1 ? 9 : 6;                          // the squares of the drawings: those of the place where the party is are bigger
        while (k > 4 && pitch < spare + under + 23 * k) k--;
        pitch = Math.max(pitch, spare + under + 23 * k);
        most = Math.max(0, rows * pitch - room);
        if (seek) {
            for (int i = 0; i < n; i++) if (l.get(i).here) scroll = (rows - 1 - at[i][0]) * pitch;
            seek = false;
        }
        scroll = Math.max(0, Math.min(most, scroll));

        c.save();
        c.clipRect(0, TITLE, w, h - rim);
        clip = TITLE;
        taken.clear();
        dots.clear();
        float[] x = new float[n], y = new float[n], tops = new float[n], wides = new float[n], line = new float[rows];
        int[] big = new int[n];
        for (int r = 0; r < rows; r++) {
            float label = 0, art = 0;
            for (int i = 0; i < n; i++) if (at[i][0] == r) {
                big[i] = l.get(i).here ? (int) Math.max(k, Math.min(k + 3, (pitch - 14 - labelHigh(l.get(i), widest[i])) / GuideArt.height(GuideArt.place(look(l.get(i)))))) : k;
                label = Math.max(label, labelHigh(l.get(i), widest[i]));
                art = Math.max(art, GuideArt.height(GuideArt.place(look(l.get(i)))) * big[i]);
            }
            line[r] = TITLE - scroll + (rows - 1 - r) * pitch + Math.min((pitch - label - art) / 2, 22) + art;       // (the names of a row stand on one line)
        }
        for (int i = 0; i < n; i++) {
            Guide.Place p = l.get(i);
            wides[i] = labelWide(p, widest[i]);
            x[i] = at[i][2] > 2 ? 28 + (w - 56) * (at[i][1] + 0.5f) / 3 : at[i][2] > 1 ? w * (at[i][1] == 0 ? 0.27f : 0.73f) : i == 0 ? 220 : w / 2;
            x[i] = Math.max(28 + wides[i] / 2, Math.min(w - 28 - wides[i] / 2, x[i]));
        }
        for (int i = 0; i < n; i++) if (at[i][2] > 2 && at[i][1] == 1) {        // (three wide names: the same room between them)
            int a = at[i - 1][1] == 0 ? i - 1 : i + 1, b = 2 * i - a;
            x[a] = Math.min(x[a], Math.max(28 + wides[a] / 2, x[i] - wides[i] / 2 - 20 - wides[a] / 2));
            x[b] = Math.max(x[b], Math.min(w - 28 - wides[b] / 2, x[i] + wides[i] / 2 + 20 + wides[b] / 2));
            float l1 = x[a] + wides[a] / 2, r1 = x[b] - wides[b] / 2;
            if (x[i] - wides[i] / 2 < l1 + 20 || x[i] + wides[i] / 2 > r1 - 20) x[i] = (l1 + r1) / 2;
        }
        for (int i = 0; i < n; i++) {
            String art = GuideArt.place(look(l.get(i)));
            tops[i] = line[at[i][0]] + 6;
            float a = GuideArt.width(art) * big[i] / 2f, b = GuideArt.height(art) * big[i];
            y[i] = line[at[i][0]] - b / 2;
            taken.add(new RectF(x[i] - a, y[i] - b / 2, x[i] + a, y[i] + b / 2));
            taken.add(new RectF(x[i] - wides[i] / 2, tops[i], x[i] + wides[i] / 2, tops[i] + labelHigh(l.get(i), widest[i])));
        }
        if (n > 0) sea(tops[0], TITLE - scroll + rows * pitch);
        for (int i = 1; i < n; i++) road(x[i - 1], y[i - 1], x[i], y[i], at[i][0] == at[i - 1][0]);
        for (int r = 0; r < rows; r++) land(line[r] + 6, r % 2 == 1);
        for (int i = 0; i < n; i++) {
            if (tops[i] - 250 > h || tops[i] + under < TITLE) continue;
            artAt(GuideArt.place(look(l.get(i))), big[i], x[i], y[i], 1);
            label(l.get(i), x[i], tops[i], wides[i], widest[i]);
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
        c.drawRoundRect(w - 24, t, w - 18, t + part, 3, 3, fill);
    }
    /** More comes below: the last line sinks into the night, it is not cut. */
    private void fade() {
        fill.setColor(DARK);                            // (a shader takes the transparency of the colour)
        fill.setShader(new LinearGradient(0, h - 110, 0, h - 12, DARK & 0xffffff, DARK, Shader.TileMode.CLAMP));
        c.drawRoundRect(0, h - 110, w, h, 11, 11, fill);
        fill.setShader(null);
    }
    /** What stands under the name of a place, on one line: where the party is, or its chests and its hidden things. */
    private List<Row> under(Guide.Place p) {
        List<Row> to = new ArrayList<>();
        boolean both = p.all > 0 && p.hidden.all > 0;
        if (p.here) to.add(row(GuideArt.HERE, say(R.string.guide_you), null));
        if (!p.here && p.all > 0) to.add(row(GuideArt.OPENED, say(both ? R.string.guide_slash : R.string.guide_of, p.found, p.all), null));
        if (!p.here && p.hidden.all > 0) to.add(row(GuideArt.TAKEN, say(both ? R.string.guide_slash : R.string.guide_of, p.hidden.found, p.hidden.all), null));
        return to;
    }
    private float underWide(List<Row> l) {
        float is = (l.size() - 1) * 20;
        for (Row r : l) is += GuideArt.width(r.art) * (l.size() > 1 ? 2 : 3) + 10 + wide(r.text, S, false);
        return is;
    }
    private boolean opens(Guide.Place p) { return p.all + p.hidden.all > 0; }
    private static int lost(Guide.Place p) { return p.lost + p.hidden.lost; }
    private String missed(Guide.Place p) { return many(p.lost > 0 ? R.plurals.guide_missed : R.plurals.guide_missed_hidden, lost(p)); }
    private float labelRoom(Guide.Place p, float widest) { return widest - 38 - (opens(p) ? 32 : 0); }
    private int labelSize(Guide.Place p, float widest) { return nameSize == M ? M : fit(p.name, S, true, labelRoom(p, widest), 2 * high(S)); }
    private float labelHigh(Guide.Place p, float widest) {
        return 16 + tall(p.name, labelSize(p, widest), true, labelRoom(p, widest)) + ((under(p).isEmpty() ? 0 : 1) + (lost(p) > 0 ? 1 : 0)) * high(S);
    }
    private float labelWide(Guide.Place p, float widest) {
        float is = 0;
        for (String t : wrap(p.name, labelSize(p, widest), true, labelRoom(p, widest))) is = Math.max(is, wide(t, labelSize(p, widest), true));
        is += opens(p) ? 32 : 0;
        is = Math.max(is, underWide(under(p)));
        if (lost(p) > 0) is = Math.max(is, wide(missed(p), S, false));
        return Math.min(widest, is + 38);
    }
    private void label(Guide.Place p, float x, float y, float is, float widest) {
        float l = x - is / 2, r = x + is / 2, t = y + 7, in = is - 34;
        int size = labelSize(p, widest);
        if (p.here) {
            line.setColor(GOLD);
            line.setStrokeWidth(4);
            c.drawRoundRect(l + 2, y + 2, r - 2, y + labelHigh(p, widest) - 2, 10, 10, line);
        } else rim(l, y, r, y + labelHigh(p, widest));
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
        List<Row> under = under(p);
        float at = x - underWide(under) / 2;
        for (Row u : under) {
            int k = under.size() > 1 ? 2 : 3;
            float side = GuideArt.width(u.art) * k;
            artAt(u.art, k, at + side / 2, t + high(S) / 2, 1);
            at += side + 10 + text(u.text, at + side + 10, t, S, p.here ? GOLD : DIM, false, -1, in) + 20;
        }
        if (!under.isEmpty()) t += high(S);
        if (lost(p) > 0) text(missed(p), x, t, S, INK, false, 0, in + 8);
    }
    /** Dots from one place to the next, but not under a picture or a name. */
    private void road(float ax, float ay, float bx, float by, boolean along) {
        if (Math.min(ay, by) > h + 100 || Math.max(ay, by) < TITLE - 100) return;
        float cx = along ? ax + (bx - ax) * 0.45f : ax + 40, cy = along ? ay - 40 : ay - 90, dx = along ? ax + (bx - ax) * 0.55f : bx - 40, dy = along ? by + 34 : by + 200, wx = ax, wy = ay, run = 13;
        int from = dots.size();
        for (int i = 1; i <= 600; i++) {
            float t = i / 600f, k = 1 - t, x = k * k * k * ax + 3 * k * k * t * cx + 3 * k * t * t * dx + t * t * t * bx, y = k * k * k * ay + 3 * k * k * t * cy + 3 * k * t * t * dy + t * t * t * by;
            run += Math.hypot(x - wx, y - wy);
            wx = x;
            wy = y;
            if (run < 26) continue;
            run = 0;
            if (y + 14 <= h && free(x - 12, y - 12, x + 12, y + 12, 10)) dots.add(new RectF(x - 16, y - 16, x + 16, y + 16));
        }
        if (dots.size() - from == 1) dots.remove(from);     // (one dot is no road)
        for (RectF i : dots.subList(from, dots.size())) {
            float px = Math.round(i.centerX() / 4) * 4, py = Math.round(i.centerY() / 4) * 4;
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
        for (RectF i : dots) if (i.intersects(x - a, y - b, x + a, y + b)) return;
        if (y + b > TITLE && y - b < h && free(x - a, y - b, x + a, y + b, 0)) artAt(art, k, x, y, strength);
    }
    /** The sea at the foot of the way, with the enemies of it that have not been met. */
    private void sea(float y, float end) {
        if (y - 90 > h) return;
        path.reset();
        path.addRoundRect(0, 0, w, h, 11, 11, Path.Direction.CW);
        c.save();
        c.clipPath(path);
        for (float x = 440; x < w; x += 8) {
            float t = Math.round(Math.max(y - 80, y - 6 + 22 * Math.sin(x / 90) + 12 * Math.sin(x / 31) - (x - 440) / 14 + Math.max(0, (560 - x) * 2.2)) / 4) * 4;
            if (t >= end) continue;
            fill.setColor(DeckView.own(Color.argb(87, 70, 112, 214)));
            c.drawRect(x, t, x + 8, end, fill);
            fill.setColor(DeckView.own(Color.argb(140, 174, 187, 236)));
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
        float at = Math.min(y + 34, end - 18 - t.size() * high(size) - (more == null ? 0 : high(LEAST)));
        for (int i = 0; i < t.size(); i++) text(t.get(i), x, at + i * high(size), size, INK, true, -1, loose(in));
        if (more != null) text(more, x, at + t.size() * high(size), LEAST, INK, false, -1, in);
    }

    private void place() {
        Guide.Place p = null;
        for (Guide.Place i : now.back) if (i.area == opened) p = i;
        if (p == null) { go(BACK); back(); return; }
        title(p.name, BACK);
        String art = GuideArt.place(look(p));
        float x = 426, in = w - SIDE - x;
        Guide.Finds hid = p.hidden;
        boolean both = p.all > 0 && hid.all > 0;
        int[] g, g2 = { 1, 1 };
        float half = (in - 50) / 2, deep, y, is;
        List<Heap> of = new ArrayList<>();
        if (p.all > 0) of.add(heap(Guide.CHEST, p.found, 0, p.all, p.later - p.soon, 0, 0, null));
        if (hid.all > 0) of.add(heap(Guide.HIDDEN, hid.found, 0, hid.all, hid.later - hid.soon, 0, 0, null));
        Said said = counts(of, both ? S : M, !both, both ? in - 66 : in);             // (with what opens later the two counts have a line each)
        if (both) {                                         // a column for each, the squares alike
            float high = said != null ? h - 363 - 202 - 2 * high(said.size) : p.here ? 120 : 176;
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
            things(Guide.CHEST, p.found, p.all - p.found - p.lost, p.lost, x, 168, g, 2.6f * g[0]);
            if (said == null) is = text(chests, x, y, as, INK, true, -1, !both ? in : wide(chests, LEAST, true) > half ? half + 26 : half);      // (into the gap between the columns before it is cut)
        }
        if (hid.all > 0) {
            float hx = both ? x + half + 50 : x;
            things(Guide.HIDDEN, hid.found, hid.all - hid.found - hid.lost, hid.lost, hx, 168, g2, 2.6f * g2[0]);
            if (said == null) is = hx - x + text(hides, hx, y, as, INK, true, -1, both ? half : in);
        }
        if (said != null) {
            as = said.size;
            if (both) y -= 6;
            for (int i = 0; i < of.size(); i++) {
                if (both) artAt(art(of.get(i).kind), 3, x + 24, y + (i + 0.5f) * high(as), 1);
                is = Math.max(is, (both ? 66 : 0) + text(said.lines.get(i), x + (both ? 66 : 0), y + i * high(as), as, INK, !both, -1, in));
            }
        }
        float middle = 286;
        if (p.here) {
            boolean beside = is + 90 + wide(say(R.string.guide_you), S, false) < in;
            float end = y + (said != null ? of.size() : 1) * high(as);
            boolean under = !beside && end + high(S) > h - 363 - 12;       // (no room for another line above the plate: below the drawing of the place)
            float hx = beside ? x + is + 40 : under ? 196 - (51 + wide(say(R.string.guide_you), S, false)) / 2 : x, hy = beside ? y + high(as) / 2 : under ? h - 363 - 12 - high(S) / 2 : end + high(S) / 2;
            artAt(GuideArt.HERE, 3, hx + 20, hy, 1);
            text(say(R.string.guide_you), hx + 51, hy - high(S) / 2, S, GOLD, false, -1, in);
            if (under) middle = Math.min(middle, hy - high(S) / 2 - 8 - 5 * GuideArt.height(art));
        }
        artAt(art, 10, 196, middle, 1);

        int left = p.all - p.found - p.lost - p.later, more = hid.all - hid.found - hid.lost - hid.later, gone = lost(p);
        List<Row> l = new ArrayList<>();                    // what is lost, and what is not: never in one sentence
        List<String> missed = new ArrayList<>();
        if (gone > 0) {
            missed.addAll(p.missed);
            missed.addAll(hid.missed);
            int same = p.missedElsewhere.size() + hid.missedElsewhere.size();     // (a list with a gap would say that the rest was not missed)
            l.add(row(p.lost == 0 ? GuideArt.GONE : GuideArt.MISSED, missed.size() == gone ? TextUtils.join(", ", missed) : missed(p),
                    same == 0 ? context.getResources().getQuantityString(p.lost > 0 ? R.plurals.guide_older : R.plurals.guide_older_hidden, gone) : say(same < gone ? hid.lost > 0 ? R.string.guide_missed_some_any : R.string.guide_missed_some : hid.lost > 0 ? R.string.guide_missed_same : R.string.guide_missed_chest)));
        }
        if (p.call != null) l.add(row(p.soon == 0 ? GuideArt.GLINT : GuideArt.CHEST, p.call.text, p.call.more));       // (a warning asks for them: the same words)
        else if (left + more > 0)
            l.add(row(left == 0 ? GuideArt.GLINT : GuideArt.CHEST, left > 0 && more > 0 ? say(R.string.guide_both_still, counted(Guide.CHEST, left), counted(Guide.HIDDEN, more)) : left > 0 ? many(R.plurals.guide_can_open, left) : many(R.plurals.guide_hidden_still, more),
                    p.here ? say(R.string.guide_can_get_sub) : context.getResources().getQuantityString(R.plurals.guide_go_back, left + more)));
        else if (gone == 0 && p.later + hid.later > 0) l.add(row(p.later > 0 ? GuideArt.CHEST : GuideArt.GLINT, later(p.later, hid.later, p.here), null));
        else if (gone == 0) l.add(row(GuideArt.CHECK, say(R.string.guide_all_found), null));

        float t = h - 363, high = 317, each = (high - 36) / l.size(), from = SIDE + 34, side = from + (l.size() > 1 ? 96 : 160) + 40;
        plate(SIDE, t, w - SIDE, t + high, DEEP);
        in = w - SIDE - 34 - side;
        for (int i = 0; i < l.size(); i++) {
            Row r = l.get(i);
            float mid = t + 18 + (i + 0.5f) * each, room = each - 8 - (r.more == null ? 0 : tall(r.more, S, false, in));
            artAt(r.art, l.size() > 1 ? 6 : 10, from + (l.size() > 1 ? 48 : 80), mid, 1);
            String told = i == 0 && gone > 0 && missed.size() == gone ? some(missed, in, room, missed(p)) : r.text;
            int size = fit(told, M, true, in, room);
            List<String> name = wrap(told, size, true, in);
            float y0 = mid - (name.size() * high(size) + (r.more == null ? 0 : tall(r.more, S, false, in))) / 2;
            for (int j = 0; j < name.size(); j++, y0 += high(size)) text(name.get(j), side, y0, size, INK, true, -1, loose(in));
            if (r.more != null) block(r.more, side, y0, S, DIM, false, -1, in);
        }
    }

    /** As many of these names as there is room for, and how many more there are. */
    private String some(List<String> names, float in, float room, String all) {
        for (int k = names.size(); k > 0; k--) {
            String s = TextUtils.join(", ", names.subList(0, k)) + (k < names.size() ? ", " + many(R.plurals.guide_more, names.size() - k) : "");
            int size = fit(s, M, true, in, room);
            if (wrap(s, size, true, in).size() * high(size) <= room) return s;
        }
        return all;
    }

    // ---- the goals and the settings ----

    private void goals() {
        float in = w - 2 * SIDE, end = 144;
        List<Guide.Goal> own = new ArrayList<>(), story = new ArrayList<>();
        for (Guide.Goal g : now.goals) (g.story ? story : own).add(g);
        for (Guide.Goal g : own) end += goal(g, 0, false, 0);
        float room = in / 2 - 121, rows = 0;
        List<List<String>> names = new ArrayList<>();
        for (Guide.Goal g : story) names.add(wide(g.text, LEAST, false) <= room ? List.of(g.text) : wrap(g.text, M, false, room));       // (on more lines only when no size is small enough for one)
        for (int i = 0; i < story.size(); i += 2) rows += storyRow(names, i);
        float bottom = end + (story.isEmpty() ? 0 : rows + 60), over = bottom - h, tight = over > 0 && over <= own.size() * 24 ? over / own.size() : 0;       // (a little too long: closer together, and nothing is cut)
        bottom -= tight * own.size();
        most = Math.max(0, bottom - h);
        scroll = Math.max(0, Math.min(most, scroll));
        c.save();
        c.clipRect(0, TITLE, w, h - rim);
        float y = 144 - scroll;
        for (Guide.Goal g : own) y += goal(g, y, true, tight);
        if (!story.isEmpty()) {
            if (!own.isEmpty()) rule(SIDE, y + 2, in);
            y += 40;
            for (int i = 0; i < story.size(); i++) {
                Guide.Goal g = story.get(i);
                float x = SIDE + i % 2 * in / 2, t = y, tx = x + 101, all = names.get(i).size() * high(M) + high(S);
                artAt(g.earned ? GuideArt.MEDAL : GuideArt.HIDDEN, 5, x + 37, t + all / 2, 1);
                for (String s : names.get(i)) { text(s, tx, t, M, g.earned ? INK : DIM, false, -1, names.get(i).size() > 1 ? loose(room) : room); t += high(M); }
                text(say(g.earned ? R.string.guide_earned : R.string.guide_not_yet), tx, t, S, g.earned ? GOLD : DIM, false, -1, room);
                if (i % 2 == 1) y += storyRow(names, i - 1);
            }
        }
        c.restore();
        if (most - scroll >= 1) fade();
        thumb();
        if (scroll > 0) rule(SIDE, TITLE - 3, in);
        title(say(R.string.guide_goals), HOME);
    }
    /** How high the row is that begins with this one, for the longer of its two. */
    private float storyRow(List<List<String>> names, int i) { return Math.max(names.get(i).size(), i + 1 < names.size() ? names.get(i + 1).size() : 1) * high(M) + high(S) + 22; }
    /** One that is not of the story, its text on two lines when it is long. Returns its height. */
    private float goal(Guide.Goal g, float y, boolean draw, float tight) {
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
            if (g.goal > 0) trail(y + 18 + tall, g.earned ? 1 : (float) g.now / g.goal);
        }
        return tall - high(M) + (g.goal > 0 ? 132 : 98) + (large ? 14 : 0) - tight;
    }
    /** How far a goal is: a dotted way with a flag on it. */
    private void trail(float y, float part) {
        int n = (int) ((w - 2 * SIDE + 10) / 22), on = Math.min(n - 1, Math.round(n * Math.min(1, part)));
        for (int i = 0; i < n; i++) {
            float x = SIDE + i * 22, is = i < on ? 11 : 9;
            fill.setColor(i < on ? ROAD : DeckView.own(Color.argb(107, 160, 176, 224)));
            if (i != on) c.drawRect(x, y, x + is, y + is, fill);
        }
        GuideFrame frame = GuideFrame.of(now.game);
        if (frame == null) art(GuideArt.FLAG, 2, SIDE + on * 22 - 4, y - 16);
        else frame.flag(c, 2, SIDE + on * 22 - 4, y - 16);
    }

    private void settings() {
        title(say(R.string.guide_settings), HOME);
        float in = w - 2 * SIDE, one = (in - 50) / 3;
        text(say(R.string.guide_how_much), SIDE, 134, M, INK, false, -1, in);
        int[] names = { R.string.guide_counts, R.string.guide_hints, R.string.guide_everything }, helps = { R.string.guide_counts_help, R.string.guide_hints_help, R.string.guide_everything_help };
        float foot = 546, room = 182 - high(M);
        for (int i : helps) if (tall(say(i), fit(say(i), S, false, one - 28, room), false, one - 28) > room)      // (narrow boxes, on a tall screen: they get higher)
            foot = Math.max(foot, Math.min(374 + high(M) + tall(say(i), S, false, one - 28), 546 + Math.max(0, h - 810)));
        float up = 0, words = foot - 364 - high(M);         // (a screen that is neither high nor wide: smaller drawings, and the words begin higher)
        for (int i : helps) if (tall(say(i), fit(say(i), S, false, one - 28, words), false, one - 28) > words) up = 40;
        int k = up > 0 ? 4 : 6;
        float y = up > 0 ? 264 : 290;
        for (int i = 0; i < 3; i++) {
            float l = SIDE + i * (one + 25), mid = l + one / 2;
            boolean on = i == level;
            int to = i;
            c.save();
            path.reset();
            fill.setColor(on ? GOLD : DEEP);
            c.drawRoundRect(l, 212, l + one, foot, 14, 14, fill);
            c.restore();
            if (i == COUNTS) artAt(GuideArt.CHEST, k, mid, y, 1);
            else if (i == HINTS) {
                artAt(GuideArt.CHEST, k, mid - 56, y, 1);
                artAt(GuideArt.QUESTION, k, mid + 56, y, 1);
            } else {
                c.save();
                if (up > 0) c.scale(0.68f, 0.68f, mid, 205);
                plan(mid - 100, 232);
                c.restore();
            }
            String name = say(names[i]);
            float tick = on ? 60 : 0, is = Math.min(one - 28 - tick, wide(name, M, true)), x = mid - (is + tick) / 2;
            if (on) art(GuideArt.TICK, 4, x, 356 - up + high(M) / 2 - 16);
            text(name, x + tick, 356 - up, M, on ? DARK : INK, true, -1, one - 28 - tick);
            String help = say(helps[i]);
            float t = 360 - up + high(M);
            block(help, mid, t, fit(help, S, false, one - 28, foot - 4 - t), on ? DARK : DIM, false, 0, one - 28);
            touch(l, 212, l + one, foot, () -> { level = to; unmarked = false; listener.onChoice(); });
        }
        choice(foot + 30, R.string.guide_notice, R.string.deck_on, R.string.deck_off, notice, () -> notice = true, () -> notice = false);
        choice(foot + 144, R.string.guide_text, R.string.guide_normal, R.string.guide_large, !large, () -> large = false, () -> large = true);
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
        fill.setColor(DeckView.own(Color.rgb(56, 72, 156)));
        c.drawPath(path, fill);
        line.setColor(DeckView.own(Color.rgb(130, 150, 214)));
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
    /** Those of this map, where they are in the game, and how near two of them are. */
    private final List<float[]> shown = new ArrayList<>();
    private int shownOf = -1, shownOn;
    private float near;
    /** The chests and the hidden things that are left on this map of the game, on its picture: zoom = screen for each pixel of the game; left, top = what is at the corner. */
    void marks(Canvas canvas, int map, float left, float top, float zoom, float scale) {
        open(canvas, 0, 0, 0, 0, scale);
        if (shownOf != changed || shownOn != map) {
            shownOf = changed;
            shownOn = map;
            shown.clear();
            near = 1000;
            for (Heap i : heaps()) for (Guide.Spot p : i.spots) if (p.map == map) {
                float[] a = { p.x, p.y, i.kind, moves.isGone(p) };
                for (float[] b : shown) near = Math.min(near, Math.max(Math.abs(a[0] - b[0]), Math.abs(a[1] - b[1])));
                shown.add(a);
            }
        }
        zoom /= scale;
        float r = Math.max(15, Math.min(42, near * zoom / 2 - 14));     // (side by side they get smaller, so that each one is seen)
        for (int i = 0; i < shown.size(); i++) {
            float[] a = shown.get(i);
            float x = (a[0] - left) * zoom, y = (a[1] - top) * zoom;
            int k = r > 36 ? 3 : r > 16.5f ? 2 : 1;
            float open = r;
            if (a[3] >= 0 && moves.marking()) open = moves.mark(c, a[2] == Guide.HIDDEN, (int) a[3], x, y, r, Math.max(2, k));
            else artAt(art((int) a[2]), k, x, y, 1);
            if (open > 0) ring(x, y, open);
        }
        c.restore();
    }
    /** So many on other floors, or in other parts of a town. */
    private String elsewhere(int n) { return n == 1 ? say(R.string.guide_on_other_floor, "1") : many(R.plurals.guide_elsewhere, n); }
    /** The last chance in gold, below it what the marks show, and beside both the way to take the marks away. */
    private void lastAndMarks(float l, float r, String last, String no) {
        float x = l + 68, end = r - text(no, r, 49 - high(LEAST) / 2, LEAST, GOLD, true, 1, r - l) - 28;
        int here = now.here + now.hiddenHere, away = now.elsewhere + now.hiddenElsewhere;
        String marks = here == 0 ? elsewhere(away) : say(R.string.guide_here, here) + (away == 0 ? "" : ", " + elsewhere(away));
        artAt(GuideArt.GLASS, 4, l + 24, 49, 1);
        text(wide(last, LEAST, true) <= end - x ? last : say(R.string.guide_last), x, 28 - high(LEAST) / 2, LEAST, GOLD, true, -1, end - x);
        if (here > 0 && wide(marks, LEAST, false) > end - x) marks = say(R.string.guide_here, here);
        text(marks, x, 70 - high(LEAST) / 2, LEAST, INK, false, -1, end - x);
        touch(26, 3, end + 14, 95, listener::onOpen);
        touch(end + 14, 3, w - 26, 95, () -> mark(false));
    }
    /** The line under the map: what is left, or what the marks show; a last chance stays on it, in gold, also with the marks. */
    void strip(Canvas canvas, float left, float top, float width, float scale) {
        open(canvas, left, top, width, STRIP * scale, scale);
        float l = 26, r = w - 26, x = l;
        rule(l, 0, r - l);
        boolean marks = marks(), hot = now.last;
        String t = now.strip, no = say(R.string.guide_unmark);
        if (hot && marks) { lastAndMarks(l, r, t, no); c.restore(); return; }
        List<Heap> heaps = heaps();
        boolean both = heaps.size() > 1;
        if (marks && both && now.here > 0 && now.hiddenHere > 0) {     // each number behind its own drawing
            for (Heap p : heaps) {
                one(art(p.kind), 2, x, 36);
                x += 40 + text(thousands.format(p.here), x + 40, 49 - high(S) / 2, S, INK, true, -1, 100) + 18;
            }
            t = say(now.elsewhere + now.hiddenElsewhere > 0 ? R.string.guide_marks_more : R.string.guide_marks_here);
        } else {
            Heap one = marks && both && now.here == 0 ? heaps.get(1) : heaps.isEmpty() ? null : heaps.get(0);
            if (marks) {
                String there = one.elsewhere > 0 ? elsewhere(one.elsewhere) : null;
                t = one.here == 0 ? there == null ? now.strip : there : say(R.string.guide_here, one.here) + (both ? ", " + say(R.string.guide_rest_elsewhere) : there != null ? ", " + there : "");
                if (both && one.here == 0) t = say(R.string.guide_all_elsewhere);
            }
            String art = hot ? GuideArt.GLASS : one == null ? now.lines.isEmpty() ? GuideArt.CHEST : art(now.lines.get(0)) : both && (!marks || one.here == 0) ? GuideArt.pair(GuideArt.CHEST, GuideArt.GLINT) : art(one.kind);
            float k = marks || GuideArt.width(art) > 22 ? 2 : 3;
            one(art, k, x, Math.round(49 - GuideArt.height(art) * k / 2));
            x += GuideArt.width(art) * k + (marks ? 12 : 20);
        }
        if (marks) r -= text(no, r, 49 - high(LEAST) / 2, LEAST, GOLD, true, 1, r - l) + 16;
        else {
            head(r - 25, 49, 0, 13, 6, hot ? GOLD : DIM);
            r -= 60;
        }
        int size = wide(t, S, hot) <= r - x ? S : LEAST;
        List<String> two = wrap(t, size, hot, r - x);
        if (hot && two.size() > 2) two = wrap(say(R.string.guide_last), size, hot, r - x);       // (no room for all that is missing: the guide says it)
        float step = two.size() > 1 ? 42 : high(size);
        for (int i = 0; i < two.size(); i++) text(two.get(i), x, 49 - high(size) / 2 + (i - (two.size() - 1) / 2f) * step, size, hot ? GOLD : INK, hot, -1, loose(r - x));
        touch(26, 3, w - 26, 95, marks ? () -> mark(false) : listener::onOpen);
        c.restore();
    }
}
