package org.ffpr.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Picture;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.Log;
import android.util.SparseArray;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.widget.OverScroller;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What the second screen shows: the party, and beside it the map (in battle, the enemies), the items or the helps
 * that the game itself offers; and the guide, where there is one. Everything is drawn here; only the picture of the map comes from the game.
 */
final class DeckView extends View {
    interface Listener {
        /** An order for the game: "encounters 0", "exp 2", "gil 0.5". */
        void onOrder(String order);
        /** Whether the game listens to the player now. */
        default boolean listens() { return true; }
        /** Whether the items are on view; also when the player has chosen what is told of the enemies. */
        void onWant(boolean items);
        /** Whether the map is what it shows. */
        default void onMap(boolean shown) { }
        void onHide();
    }

    private static final int MAP = 0, ITEMS = 1, KEYS = 2, HELPS = 3, HIDE = 4, GUIDE = 5, FOES = -1;
    private static final int[] TABS = { MAP, ITEMS, KEYS, HELPS, HIDE }, GUIDED = { MAP, GUIDE, ITEMS, KEYS, HELPS, HIDE };
    static final int INK = Color.WHITE, GOLD = Color.rgb(255, 214, 110), GREEN = Color.rgb(112, 222, 126), BLUE = Color.rgb(112, 172, 255), SHADE = Color.argb(70, 255, 255, 255);
    /** What is blue as the windows of the games, and takes the colour that the player chose for them. */
    static int TOP, BOTTOM, EDGE, DIM, RED;
    private static int tint;
    static { dress(""); }
    /** Before a view is made: look is one of Looks.IDS. */
    static void dress(String look) {
        tint = Looks.tint(look);
        TOP = own(Color.rgb(34, 48, 150));
        BOTTOM = own(Color.rgb(8, 12, 64));
        EDGE = own(Color.rgb(214, 220, 240));
        DIM = own(Color.rgb(160, 176, 224));
        int light = 0;
        do RED = Color.rgb(255, 104 + light, 96 + light); while (tint != 0 && contrast(RED, TOP) < 4.5f && ++light < 100);
        GuideArt.forget();
        GuideScene.forget();
        GuideFrame.forget();
        Ground.dress();
    }
    static float contrast(int light, int dark) { return (Color.luminance(light) + 0.05f) / (Color.luminance(dark) + 0.05f); }
    /** A blue of the panel in the colour of the windows, as light on it and as dark as it was. */
    static int own(int blue) { return Looks.tinted(blue, tint, (blue & 255) >= 200); }
    private static final int[] NAMES = { R.string.deck_map, R.string.deck_items, R.string.deck_keys, R.string.deck_helps, R.string.deck_hide, R.string.deck_guide };
    private static final float[] RATES = { 0, 0.5f, 1, 2, 4 };
    private static final String[] RATE = { "0", "0.5", "1", "2", "4" }, RATE_WORD = { "x0", "x0.5", "x1", "x2", "x4" }, YES_NO = { "1", "0" }, TOLD = { "0", "1", "2" };
    private static final String PREF_FOES = "deck_foes", PREF_BESTIARY = "deck_bestiary";
    /** Of the guide. Deck reads the level and the notice too. */
    static final String PREF_LEVEL = "guide_level", PREF_NOTICE = "guide_notice", PREF_LARGE = "guide_large";

    private final Listener listener;
    private final SharedPreferences prefs;
    private final TextPaint pen = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG | Paint.LINEAR_TEXT_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Typeface plain = Typeface.create("sans-serif", Typeface.NORMAL), strong = Typeface.create("sans-serif", Typeface.BOLD);
    private final NumberFormat thousands;
    private final Path arrow = new Path();
    private final OverScroller scroller;
    private final GestureDetector touch;
    private final GuideView guide;
    private final FoeSheet bestiary;
    private final TurnStrip turns;
    private boolean turning;                        // it is at the top, instead of the name of the place
    private volatile boolean guideFailed;           // the reader looks at it too

    private DeckState now = new DeckState(), here = new DeckState();     // here: the last one that said where the party is on the map that is shown
    private List<DeckState.Item> items = new ArrayList<>(), keys = new ArrayList<>();
    private boolean opened;                         // the items have come at least once: before that, nothing is said of them
    private Ground map;
    private Bitmap nextMap;                         // the next one waits for what the game says with it
    private Rect used = new Rect(), nextUsed;       // the part of the picture with something on it
    private final Feel feel;
    private Guide.Screen heard;
    private int mapId, nextId, tab = MAP, chosen = -1;
    private boolean near, foesLife, tells, telling, tellFailed;       // telling: the sheet of the enemies is at work
    private DeckState.Town town;                    // the one that the player has touched
    private final List<RectF> names = new ArrayList<>();        // where the names of the towns are, on the map at its closest
    private float closest;
    private float zoom = 1, left, top;              // how the map was drawn last
    private float x, y, panX, panY;                 // where the party is drawn, on its way to where it is; the player's finger
    private long mapless;

    private Picture spoken = new Picture(), before = new Picture();     // what the guide has drawn, as long as it says the same; and what it said before that
    private final RectF spokenIn = new RectF();
    private int spokenOf = -1, notedOf = -1;
    private float noteFrom;                          // where the note begins
    private boolean moved, spoke, was;               // was: there is something in before
    /** The goal that was just reached, on the line at the top; more: what is said behind it when there are others. */
    private String reached, more;
    private long reachedAt;                         // 0: it has not been drawn yet
    private boolean saying, reachedOff;             // saying: it is being drawn
    private int reaches = -1;
    private Picture old;                            // the map of the place that the party has left, while the new one comes
    private long came, late;                        // since when it comes, and since when a new place waits for its picture
    private boolean brief, busy;                    // the party was there a moment ago; something moves
    private boolean leaving;                        // the party has left the place whose map is still shown
    private Guide.Screen words;                     // what the guide says of the next place meanwhile: the marks and the words go with their map
    private float oldShade, fromX, fromY, partyX, partyY, mapW, mapH;
    private final List<Integer> lately = new ArrayList<>();     // the place where the party is, and the last four others
    private final Motion.Glide shade = new Motion.Glide(), closer = new Motion.Glide(), walkX = new Motion.Walk(), walkY = new Motion.Walk(), turn = new Motion.Walk();
    private final Motion.Glide[] life = new Motion.Glide[16], foeLife = new Motion.Glide[12];
    /** Whether there is a map to be seen here, or a battle in its place. */
    private boolean mapped = true;
    private int sheet;                              // what the window shows: a tab, or in battle FOES
    private boolean on, noted, asleep;              // the game has something to show; the note of the guide is there; and the owl on it
    private String title = "", lastTitle = "";
    private long lit, sheetAt, noteAt, wordsAt, owlAt, titleAt, townAt, chosenAt;       // since when each of them appears: everything, the window, the name of the place…
    private final Paint mist = new Paint(Paint.FILTER_BITMAP_FLAG);

    private float u;                                // 1 % of the short side
    private final RectF head = new RectF(), body = new RectF(), party = new RectF(), bar = new RectF(), page = new RectF(), note = new RectF(), list = new RectF(), tmp = new RectF();
    private final LinearGradient[] paints = new LinearGradient[6];
    /** What can be touched: where, and the order that it gives, in two parts. Made once and used again in every frame. */
    private static final class Button { final RectF at = new RectF(); String what, choice; final Motion.Glide lit = new Motion.Glide(); }
    private final List<Button> buttons = new ArrayList<>();
    private int touchable;
    private final String[] rates = new String[RATES.length], yesNo = new String[2], told = new String[3];
    /** Texts stay as they are from one frame to the next, so they are kept. */
    private final Map<String, SparseArray<String>> numbers = new HashMap<>();
    private final Map<String, StaticLayout> laid = new HashMap<>();
    private String gil = "", clock = "", fast;

    /** The same window in the language of the app. WHY: Android gives a window on another screen the language of the device, also when the player
     *  has chosen another one for this app. */
    static Context speaking(Context window, Context app) {
        Configuration c = new Configuration();
        c.setLocales(app.getResources().getConfiguration().getLocales());
        return window.createConfigurationContext(c);
    }
    DeckView(Context c, Listener l) {
        super(c);
        listener = l;
        thousands = NumberFormat.getIntegerInstance(c.getResources().getConfiguration().getLocales().get(0));
        prefs = c.getSharedPreferences(Launcher.PREFS, Context.MODE_PRIVATE);
        feel = new Feel(this, prefs, new Feel.Game() {
            @Override public void order(String o) { listener.onOrder(o); }
            @Override public boolean listens() { return listener.listens(); }
        });
        foesLife = prefs.getBoolean(PREF_FOES, true);
        tells = foesLife && prefs.getBoolean(PREF_BESTIARY, false);
        bestiary = new FoeSheet(this);
        turns = new TurnStrip(this);
        scroller = new OverScroller(c);
        line.setStyle(Paint.Style.STROKE);
        guide = new GuideView(c, new GuideView.Listener() {
            @Override public void onMap() { order("tab " + MAP); }
            @Override public void onOpen() { order("tab " + GUIDE); }
            @Override public void onChoice() { prefs.edit().putInt(PREF_LEVEL, guide.level).putBoolean(PREF_NOTICE, guide.notice).putBoolean(PREF_LARGE, guide.large).apply(); }
            @Override public void redraw() { postInvalidateOnAnimation(); }
        });
        guide.level = prefs.getInt(PREF_LEVEL, GuideView.HINTS);
        guide.notice = prefs.getBoolean(PREF_NOTICE, true);
        guide.large = prefs.getBoolean(PREF_LARGE, false);
        for (int i = 0; i < life.length; i++) life[i] = new Motion.Glide();
        for (int i = 0; i < foeLife.length; i++) foeLife[i] = new Motion.Glide();
        mist.setShader(new BitmapShader(Motion.mist(), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        mist.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        touch = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { scroller.forceFinished(true); guide.hold(); return true; }
            @Override public boolean onSingleTapUp(MotionEvent e) { tap(e.getX(), e.getY()); return true; }
            @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) { drag(dx, dy); return true; }
            @Override public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                if (tab == GUIDE) guide.fling(vy);
                else if (listed()) scroller.fling(0, (int) panY, 0, (int) -vy, 0, 0, 0, (int) bottom());
                invalidate();
                return true;
            }
        });
        touch.setOnDoubleTapListener(null);             // (or the second of two quick taps would not count)
    }

    boolean tells() { return tells; }
    /** The sheet of the enemies goes until the next start if it fails; the choice stays as the player has made it. */
    private void sheetOff(RuntimeException e) {
        Log.w(Deck.TAG, "the sheet of the enemies is off, it cannot be drawn: " + e);
        tells = telling = false;
        tellFailed = true;
        listener.onWant(listed());
    }

    // ---- what comes from the game ----

    void show(DeckState s) {
        invalidate();
        if (s.state == DeckState.MOVING && now.playing()) {     // through a door: the game says nothing else until the other place is there
            leaving = here.picture != 0;
            mapless = 0;
            if (leaving) shade.to(1, Motion.LEAVE);
            return;
        }
        if (!s.playing()) { forget(); reached = null; }
        long before = came;
        if (s.picture != 0 && (nextMap != null && s.picture == nextId || here.picture == 0 && s.picture == mapId)) arrive(s);
        if (s.picture != 0 || s.state != DeckState.PLAYER) mapless = 0; else if (mapless == 0) mapless = Motion.now();
        if (s.picture != 0 && s.picture == mapId) {
            if (Math.abs(s.x - x) + Math.abs(s.y - y) > 96 * s.scale) { walkX.set(s.x); walkY.set(s.y); }
            else { walkX.to(s.x, Motion.STEP); walkY.to(s.y, Motion.STEP); }
            float way = (looks(s) - turn.at()) % 360;
            if (s.dx != here.dx || s.dy != here.dy) turn.to(turn.at() + (way > 180 ? way - 360 : way < -180 ? way + 360 : way), Motion.STEP);
            if (s.x != here.x || s.y != here.y) if (!listed()) panX = panY = 0;
            here = s;
            late = 0;
            leaving = false;
            shade.to(0, Motion.GLIDE);
        } else {
            leaving = here.picture != 0 && (leaving || s.state != DeckState.BATTLE);
            if (leaving) shade.to(1, Motion.LEAVE);
            if (leaving && late == 0) late = Motion.now();
        }
        if (s.state != DeckState.BATTLE) bestiary.forget();
        if (!leaving && words != null) {
            if (came != before) wordsAt = came;
            hear(words, false);
        }
        if (s.gil != now.gil || gil.isEmpty()) gil = thousands.format(s.gil);
        if (s.fast != now.fast) fast = s.fast > 0 ? Speed.say(s.fast) : null;
        if (s.seconds / 60 != now.seconds / 60 || clock.isEmpty()) clock = String.format(Locale.ROOT, "%d:%02d", s.seconds / 3600, s.seconds / 60 % 60);
        if (!s.line.isEmpty() && s.foesAs.equals(now.foesAs)) s.foes = now.foes;      // (gauges change all the time: the sheet is only laid out again when it says something else)
        now = s;
    }
    /**
     * One place at a time, all of it: its name, its map with the marks and the arrow, what the guide says. The one that the party has left stays until there
     * is a picture of the next, but no longer than Motion.LATE after the first word of it, whatever the game does then; from there on it is as if it had never been.
     */
    private void forget() {
        here = new DeckState();
        old = null;
        came = late = 0;
        leaving = false;
        shade.set(0);
        if (words != null) hear(words, false);
    }
    private static float looks(DeckState s) { return (float) Math.toDegrees(Math.atan2(s.dx, -s.dy)); }
    void showMap(int id, Bitmap b, Rect part) {
        nextMap = b;
        nextUsed = part;
        nextId = id;
    }
    /** Another picture. Of another place, it comes over the one that was there; of the same place, it only takes its place. */
    private void arrive(DeckState s) {
        if (here.picture == 0 || s.mapId != here.mapId) {
            old = null;
            if (here.picture != 0 && sheet == MAP && mapH > 0) try {
                Picture p = new Picture();
                Canvas c = p.beginRecording((int) (mapW + 2 * rim()) + 1, (int) (mapH + 2 * rim()) + 1);
                c.translate(rim(), rim());
                drawPlace(c);
                p.endRecording();
                old = p;
                oldShade = shade.at();
                fromX = partyX;
                fromY = partyY;
            } catch (RuntimeException e) { broken(e); }
            shade.set(0);
            came = Motion.now();
            brief = lately.remove((Integer) s.mapId);
            lately.add(0, s.mapId);
            if (lately.size() > 5) lately.remove(5);
            walkX.set(s.x);
            walkY.set(s.y);
            turn.set(looks(s));
            town = null;
            panX = panY = 0;
        }
        if (nextMap == null) return;
        map = new Ground(nextMap, !s.towns.isEmpty());
        used = nextUsed;
        mapId = nextId;
        nextMap = null;
    }
    /** Where the picture stops being all of one colour: many places are small in the middle of nothing. */
    static Rect part(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight(), none = b.getPixel(0, 0), edge = 8;
        int[] row = new int[w];
        Rect r = new Rect(w, h, 0, 0);
        for (int y = 0; y < h; y++) {
            b.getPixels(row, 0, w, 0, y, w, 1);
            int l = 0, e = w - 1;
            while (l < w && row[l] == none) l++;
            if (l == w) continue;
            while (row[e] == none) e--;
            r.set(Math.min(r.left, l), Math.min(r.top, y), Math.max(r.right, e + 1), y + 1);
        }
        if (r.isEmpty()) return new Rect(0, 0, w, h);
        r.inset(-edge, -edge);
        return r.intersect(0, 0, w, h) ? r : new Rect(0, 0, w, h);
    }
    /** Nothing of the guide from here on: its data are not what they should be. */
    void guideOff() {
        guideFailed = true;
        hear(new Guide.Screen(), false);
    }
    /** What says a goal, what moves in the guide, the sheet of the enemies or the guide goes if it cannot be drawn; any other fault is not theirs. */
    private void broken(RuntimeException e) {
        if (saying) {
            Log.w(Deck.TAG, "the goals that are reached are not said any more, that cannot be drawn: " + e);
            saying = false;
            reachedOff = true;
            reached = null;
            return;
        }
        if (telling && !tellFailed) { sheetOff(e); return; }
        if (guide.still(e)) return;
        if (!guide.ready()) throw e;
        Log.w(Deck.TAG, "the guide is off, it cannot be drawn: " + e);
        guideOff();
    }
    boolean guideFailed() { return guideFailed; }
    void showGuide(Guide.Screen s) {
        if (guideFailed) return;
        if (heard == null || heard.load != s.load || !s.ready) feel.forget();
        Feel.Event by = now.playing() ? Feel.between(heard, s) : null;
        if (by != null) feel.when(by, listens -> { if (listens) feel.on(by); });
        heard = s;
        if (s.reaches != reaches) {
            if (reaches >= 0 && now.playing() && !s.reached.isEmpty() && !reachedOff) {
                reached = s.reached.get(0);
                more = s.reached.size() > 1 ? getContext().getString(R.string.guide_reached_more, "", s.reached.size() - 1) : "";
                reachedAt = 0;
            }
            reaches = s.reaches;
        }
        if (leaving) words = s; else hear(s, spoke && now.playing());
    }
    private void hear(Guide.Screen s, boolean seen) {
        words = null;
        guide.show(s, seen);
        if (tab == GUIDE && !s.ready) tab = MAP;
        invalidate();
    }
    /** How the guide draws each place, by the number of its area. */
    void guideLooks(Map<Integer, Integer> byArea) { guide.looks(byArea); }
    void showItems(List<DeckState.Item> i, List<DeckState.Item> k) {
        items = i;
        if (!opened && listed()) sheetAt = Motion.now();
        opened = true;
        keys = k;
        if (listed()) invalidate();
    }

    // ---- the parts of the screen ----

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        u = Math.min(w, h) / 100f;
        float gap = u;
        head.set(gap, gap, w - gap, gap + 9 * u);
        bar.set(gap, h - gap - 11 * u, w - gap, h - gap);
        boolean wide = w > h;
        if (wide) party.set(gap, head.bottom + gap, gap + Math.min(w * 0.37f, 48 * u), bar.top - gap);
        else party.set(gap, bar.top - gap - 40 * u, w - gap, bar.top - gap);
        body.set(wide ? party.right + gap : gap, head.bottom + gap, w - gap, wide ? bar.top - gap : party.top - gap);
        page.set(gap, head.bottom + gap, w - gap, bar.top - gap);
        note.set(body);
        RectF[] all = { head, party, body, bar, page, note };
        for (int i = 0; i < all.length; i++) paints[i] = new LinearGradient(0, all[i].top, 0, all[i].bottom, TOP, BOTTOM, Shader.TileMode.CLAMP);
        arrow.reset();
        arrow.moveTo(0, -2.1f * u);
        arrow.lineTo(1.6f * u, 1.7f * u);
        arrow.lineTo(0, 0.8f * u);
        arrow.lineTo(-1.6f * u, 1.7f * u);
        arrow.close();
        laid.clear();
        notedOf = -1;
    }
    @Override protected void onConfigurationChanged(Configuration c) { laid.clear(); notedOf = -1; }

    private float guideScale() { return u / 10.8f; }

    private void box(Canvas c, RectF r, int which) { box(c, r, which, 0, 0); }
    private void box(Canvas c, RectF r, int which, float lit, float gold) {
        fill.setColor(INK);                             // (a shader takes the transparency of the colour)
        fill.setShader(paints[which]);
        c.drawRoundRect(r, 1.4f * u, 1.4f * u, fill);
        fill.setShader(null);
        if (lit > 0) { fill.setColor(Motion.faded(guide.ready() ? Color.argb(51, 255, 255, 255) : SHADE, lit)); c.drawRoundRect(r, 1.4f * u, 1.4f * u, fill); }
        border(c, r, Motion.mix(EDGE, GOLD, gold));
    }
    private void border(Canvas c, RectF r, int color) {
        line.setColor(color);
        line.setStrokeWidth(Math.max(2, 0.35f * u));
        tmp.set(r);
        tmp.inset(line.getStrokeWidth() / 2, line.getStrokeWidth() / 2);
        c.drawRoundRect(tmp, 1.2f * u, 1.2f * u, line);
    }

    /** The smallest that a text gets before it loses letters. */
    private static final float LEAST = 0.66f;
    /** One line of text: align < 0 starts at x, 0 is centred on it, > 0 ends there. Returns its width. */
    float write(Canvas c, String s, float x, float base, float size, int color, boolean bold, int align, float max) {
        pen.setTypeface(bold ? strong : plain);
        pen.setTextSize(size);
        pen.setColor(color);
        pen.setFontFeatureSettings("tnum");
        float w = pen.measureText(s);
        for (int i = 0; i < 2 && w > max; i++) {        // a little smaller before losing letters
            pen.setTextSize(Math.max(LEAST * size, pen.getTextSize() * 0.98f * max / w));
            w = pen.measureText(s);
        }
        if (w > max) {
            s = TextUtils.ellipsize(s, pen, max, TextUtils.TruncateAt.END).toString();
            w = pen.measureText(s);
        }
        c.drawText(s, align < 0 ? x : align > 0 ? x - w : x - w / 2, base, pen);
        return w;
    }
    String word(String key) { return now.words.optString(key); }
    private String number(int n) { return number("", "", n); }
    private String number(String before, String between, int n) {
        SparseArray<String> all = numbers.get(before);
        if (all == null) numbers.put(before, all = new SparseArray<>());
        String s = all.get(n);
        if (s != null) return s;
        if (all.size() > 500) all.clear();
        all.put(n, s = before + between + n);
        return s;
    }
    private void paragraph(Canvas c, String s, RectF in, float size, int color) {
        pen.setTypeface(plain);
        pen.setTextSize(size);
        pen.setColor(color);
        StaticLayout l = laid.get(s);
        if (l == null || l.getWidth() != (int) in.width()) {
            if (laid.size() > 50) laid.clear();
            laid.put(s, l = StaticLayout.Builder.obtain(s, 0, s.length(), pen, (int) in.width()).setAlignment(Layout.Alignment.ALIGN_CENTER).build());
        }
        c.save();
        c.translate(in.left, in.centerY() - l.getHeight() / 2f);
        l.draw(c);
        c.restore();
    }
    /** A label on one line, or on two when it is long, in the middle of its height. */
    private void label(Canvas c, String s, float l, float t, float w, float h) {
        pen.setTypeface(strong);
        pen.setTextSize(3.5f * u);
        pen.setColor(DIM);
        if (pen.measureText(s) > w) pen.setTextSize(3.1f * u);
        StaticLayout y = laid.get(s);
        if (y == null || y.getWidth() != (int) w)
            laid.put(s, y = StaticLayout.Builder.obtain(s, 0, s.length(), pen, (int) w).setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).build());
        c.save();
        c.translate(l, t + (h - y.getHeight()) / 2);
        y.draw(c);
        c.restore();
    }
    private void gauge(Canvas c, float l, float t, float r, float part, int color) {
        tmp.set(l, t, r, t + 0.9f * u);
        fill.setColor(SHADE);
        c.drawRoundRect(tmp, u, u, fill);
        if (part <= 0) return;
        tmp.right = l + (r - l) * Math.min(1, part);
        fill.setColor(color);
        c.drawRoundRect(tmp, u, u, fill);
    }

    @Override protected void onDraw(Canvas c) {
        moved = busy;
        busy = spoke = false;
        if (late != 0) {
            long left = late + Motion.LATE - Motion.now();
            if (left > 0) postInvalidateDelayed(left); else forget();
        }
        int saved = c.getSaveCount();
        for (boolean done = false; !done; ) try {           // (at most four times more: what fails is off then, and another fault goes on)
            changes();
            drawAll(c);
            done = true;
        } catch (RuntimeException e) {
            broken(e);
            c.restoreToCount(saved);
        }
        if (!spoke) guide.clear();
        float k = appear(lit);
        if (k < 1) c.drawColor(Motion.faded(Color.BLACK, 1 - k));
        if (busy) postInvalidateOnAnimation();
    }
    /** Whether the guide has the whole page: when it needs that, or when the note with its warning would leave the map no room. */
    private boolean guideFills() {
        if (tab != GUIDE || guide.whole()) return tab == GUIDE;
        if (notedOf != guide.changed) {
            notedOf = guide.changed;
            noteFrom = note.bottom - guide.noteHigh(note.width() / guideScale()) * guideScale();
        }
        return guide.warns() && noteFrom - body.top < 100 * guideScale();
    }
    /** What is not the same as in the frame before begins to appear. */
    private void changes() {
        long t = Motion.now();
        busy |= guide.moves();
        String name = leaving ? here.place : now.place;
        boolean noting = tab == GUIDE && !guideFills(), all = lit == 0 || on != now.playing();
        int p = tab != MAP && !noting ? tab : now.state == DeckState.BATTLE ? FOES : MAP;
        if (all) lit = t;
        if (all || p != sheet && (p == GUIDE || sheet == GUIDE)) for (Motion.Glide i : life) i.forget();
        if (all || p != sheet) { sheetAt = all ? 0 : t; for (Motion.Glide i : foeLife) i.forget(); }
        if (all || noting != noted) noteAt = all ? 0 : t;
        if (all || !name.equals(title)) { titleAt = all ? 0 : t; lastTitle = title; }
        on = now.playing();
        sheet = p;
        boolean shows = p == FOES || p == MAP && map != null;
        if (now.playing() && shows != mapped) {
            mapped = shows;
            listener.onMap(shows);
            listener.onWant(listed());
        }
        noted = noting;
        title = name;
    }
    /** How far it has come, what appears since then. As long as something is on its way, there is another frame. */
    private float appear(long since) {
        float k = Motion.part(since, Motion.APPEAR);
        busy |= k < 1;
        return k;
    }
    private float at(Motion.Glide g) {
        busy |= g.moving();
        return g.at();
    }
    /** What is drawn until the next restore has only come so far. */
    private static void layer(Canvas c, RectF in, float k) { if (k < 1) c.saveLayerAlpha(in, Math.round(255 * k)); else c.save(); }
    private void drawAll(Canvas c) {
        c.drawColor(Color.BLACK);
        touchable = 0;
        if (!now.playing()) {
            RectF r = new RectF(8 * u, body.centerY() - 20 * u, getWidth() - 8 * u, body.centerY() + 12 * u);
            box(c, r, 2);
            write(c, getContext().getString(R.string.app_name), r.centerX(), r.top + 12 * u, 7 * u, GOLD, true, 0, r.width() - 6 * u);
            r.set(r.left + 5 * u, r.top + 14 * u, r.right - 5 * u, r.bottom - 2 * u);
            paragraph(c, getContext().getString(R.string.deck_wait), r, 3.8f * u, INK);
            drawBar(c);
            return;
        }
        box(c, head, 0);
        drawHead(c);
        if (reached != null) {
            saying = true;
            drawReached(c);
            saying = false;
        }
        float k = appear(sheetAt);
        if (sheet == GUIDE) {
            box(c, page, 4, 0, guide.last() ? 1 : 0);
            if (k < 1) c.saveLayerAlpha(page.left, page.top - u, page.right, page.bottom, Math.round(255 * k)); else c.save();       // (the crest stands out above it)
            speak(c, GUIDE, page);
            c.restore();
            drawBar(c);
            return;
        }
        drawBar(c);
        drawParty(c);
        if (tab == GUIDE && note.top != noteFrom) {         // (it is as high as what it says)
            note.top = noteFrom;
            paints[5] = new LinearGradient(0, noteFrom, 0, note.bottom, TOP, BOTTOM, Shader.TileMode.CLAMP);
        }
        body.bottom = tab == GUIDE ? note.top - u : note.bottom;
        box(c, body, 2);
        layer(c, body, k);
        if (sheet != MAP) c.translate(0, 2 * u * (1 - k));
        if (sheet == FOES) drawFoes(c);
        else if (sheet == MAP) drawMap(c);
        else if (sheet == HELPS) drawHelps(c);
        else drawItems(c, sheet == ITEMS ? items : keys);
        c.restore();
        if (tab == GUIDE) drawNote(c);
    }
    /** The line at the top: the place, the time, the money. */
    private void drawHead(Canvas c) {
        float base = head.centerY() + 1.5f * u, pad = 2.5f * u;
        float w = write(c, word("gil"), head.right - pad, base, 3.4f * u, DIM, true, 1, head.width());
        w += write(c, gil, head.right - pad - w - 0.8f * u, base, 4.2f * u, INK, false, 1, head.width());
        w += write(c, clock, head.right - pad - w - 4 * u, base, 4.2f * u, INK, false, 1, head.width());
        if (fast != null) w += 2.5f * u + write(c, fast, head.right - pad - w - 6.5f * u, base, 3.4f * u, DIM, true, 1, head.width());
        boolean told = turns.shown(c, now, head.left + pad, base, head.width() - w - 12 * u, u);
        busy |= turns.moving;
        if (turning && !told) { titleAt = Motion.now(); lastTitle = ""; }
        turning = told;
        float k = appear(titleAt);
        if (!told) write(c, k < 0.5f ? lastTitle : title, head.left + pad, base, 4.4f * u, Motion.faded(GOLD, Math.abs(2 * k - 1)), true, -1, head.width() - w - 12 * u);
    }
    /** For a moment that line says the goal that was just reached: it runs over it in steps, a medal turns up, and it runs off again. */
    private void drawReached(Canvas c) {
        boolean first = reachedAt == 0;
        if (first) reachedAt = Motion.now();
        long t = Motion.now() - reachedAt;
        boolean still = !android.animation.ValueAnimator.areAnimatorsEnabled();
        if (t >= Motion.REACHED) { reached = null; return; }
        int in = still ? 6 : (int) Math.min(6, t / 40 + 1), out = still ? 0 : (int) Math.max(0, 6 - (Motion.REACHED - t) / 40), beat = still ? 99 : (int) (t / 60);
        if (in < 6 || out > 0 || beat < 16) busy = true; else postInvalidateDelayed(Math.max(1, Motion.REACHED - (still ? 0 : 240) - t));
        float k = Math.max(1, Math.round(0.42f * u)), x = head.left + 2.5f * u, mid = head.centerY();
        c.save();
        float from = head.left + head.width() * out / 6, to = head.left + head.width() * in / 6, edge = 1.2f * u;
        c.clipRect(from, head.top, to, head.bottom);
        box(c, head, 0, 0, 1);
        float turn = beat < 5 ? 0 : beat == 5 ? 0.7f : beat == 6 ? 0.25f : beat == 7 ? 0.25f : beat == 8 ? 0.7f : 1, w = GuideArt.width(GuideArt.MEDAL) * k;
        c.save();
        c.scale(turn == 0 ? 1 : turn, 1, x + w / 2, mid);
        GuideArt.draw(c, beat < 7 ? GuideArt.HIDDEN : GuideArt.MEDAL, k, x, mid - 8.5f * k, 1);
        c.restore();
        x += w + 2 * u;
        w = 1.4f * u + write(c, getContext().getString(R.string.guide_reached), x, mid + 1.5f * u, 4.2f * u, GOLD, true, -1, head.width() / 2);
        float room = head.right - x - w - 2.5f * u;
        if (first) {                                    // (what does not fit is cut off the goal, and never how many more there are)
            pen.setTypeface(plain);
            pen.setTextSize(LEAST * 4.2f * u);
            reached = TextUtils.ellipsize(reached, pen, room - pen.measureText(more) - 0.2f * u, TextUtils.TruncateAt.END) + more;
        }
        write(c, reached, x + w, mid + 1.5f * u, 4.2f * u, INK, false, -1, room);
        fill.setColor(GOLD);                            // (the edge that runs over it)
        if (in < 6) c.drawRect(to - edge, head.top, to, head.bottom, fill);
        if (out > 0) c.drawRect(from, head.top, from + edge, head.bottom, fill);
        c.restore();
        x = head.left + 2.5f * u;
        w = GuideArt.width(GuideArt.MEDAL) * k;
        for (int i = 0; i < 3; i++) if (beat >= 9 + i && beat < 12 + i) GuideArt.draw(c, GuideMoves.GLEAM, k * 0.6f, x + w * SPARK[2 * i], mid + 7 * k * SPARK[2 * i + 1], 1);
    }
    private static final float[] SPARK = { 0.75f, -1.1f, -0.15f, -0.2f, 0.8f, 0.35f };
    /** What the guide says: on its page, in the note or under the map. While something moves it stands still, and is not laid out in every frame. */
    private void speak(Canvas c, int what, RectF in) {
        spoke = true;
        if (!moved && !busy || guide.rolls()) { spokenOf = -1; speaks(c, what, in); guide.move(c); return; }
        float come = guide.come();
        if (spokenOf != guide.changed || !in.equals(spokenIn)) {
            was = come < 1 && spokenOf >= 0 && in.equals(spokenIn);
            if (was) { Picture p = before; before = spoken; spoken = p; }
            try { speaks(spoken.beginRecording(getWidth(), getHeight()), what, in); } finally { spoken.endRecording(); }
            spokenOf = guide.changed;
            spokenIn.set(in);
        }
        if (come >= 1 || !was) { c.drawPicture(spoken); guide.move(c); return; }
        float edge = guide.edge(in);                    // (from above, in steps)
        c.save();
        c.clipRect(in.left, edge, in.right, in.bottom);
        c.drawPicture(before);
        guide.moved(c);
        c.restore();
        c.save();
        c.clipRect(in.left, in.top - u, in.right, edge);
        c.drawPicture(spoken);
        guide.move(c);
        c.restore();
    }
    private void speaks(Canvas c, int what, RectF in) {
        guide.clear();
        if (what == GUIDE) guide.draw(c, in, guideScale());
        else if (what == MAP) guide.strip(c, in.left, in.top, in.width(), guideScale());
        else guide.note(c, in, guideScale());
    }
    private void drawNote(Canvas c) {
        float dark = at(shade);
        box(c, note, 5);
        layer(c, note, appear(noteAt));
        layer(c, note, appear(wordsAt));
        speak(c, FOES, note);
        c.restore();
        shade(c, note.left + 1.2f * u, note.top + 1.2f * u, note.right - 1.2f * u, note.bottom - 1.2f * u, dark);
        c.restore();
        boolean owl = guide.sure() && now.state != DeckState.BATTLE && !leaving && came == 0;
        if (owl && !asleep) owlAt = Motion.now();       // (it sits on the edge of the map: it comes when the map is there, and has gone when that goes)
        asleep = owl;
        if (!owl) return;
        float k = Math.round(5 * guideScale()), x = note.right - 22 * k, come = appear(owlAt);
        GuideArt.draw(c, GuideArt.ASLEEP, k, x, note.top - 17 * k, come);
        GuideArt.draw(c, GuideArt.DREAM, Math.round(3 * guideScale()), x + 12 * k, note.top - 24 * k, 0.8f * come);
    }

    private void drawBar(Canvas c) {
        int[] tabs = guide.ready() ? GUIDED : TABS;
        float gap = u, w = (bar.width() - (tabs.length - 1) * gap) / tabs.length, size = (guide.ready() ? 3.52f : 3.8f) * u, most = w - (guide.ready() ? 1.2f : 2) * u;
        for (int n = now.playing() ? 0 : tabs.length - 1; n < tabs.length; n++) {
            int i = tabs[n];
            boolean on = i == tab;
            Button b = button(bar.left + n * (w + gap), bar.top, bar.left + n * (w + gap) + w, bar.bottom, "tab", number(i), on);
            RectF r = b.at;
            float lit = at(b.lit);
            box(c, r, 3, lit, lit);
            String name = getContext().getString(i == MAP && now.state == DeckState.BATTLE ? R.string.deck_battle : NAMES[i]);
            if (i == KEYS && !word("keys").isEmpty() && (!guide.ready() || fits(word("keys"), 3.2f * u, on, most))) name = word("keys");
            float mark = i == GUIDE && !on && guide.last() ? 5.2f * u : 0;
            if (mark > 0) {
                pen.setTypeface(plain);
                pen.setTextSize(size);
                float k = 0.28f * u, left = r.centerX() - (pen.measureText(name) + mark) / 2;
                GuideArt.draw(c, GuideArt.GLASS, k, left, r.centerY() - 9 * k, 1);
            }
            write(c, name, r.centerX() + mark / 2, r.centerY() + 1.4f * u, size, Motion.mix(i == HIDE ? DIM : INK, GOLD, lit), on, 0, most - mark);
        }
    }
    private boolean fits(String s, float size, boolean bold, float max) {
        pen.setTypeface(bold ? strong : plain);
        pen.setTextSize(size);
        return pen.measureText(s) <= max;
    }
    private Button button(float l, float t, float r, float b, String what, String choice, boolean lit) {
        if (touchable == buttons.size()) buttons.add(new Button());
        Button n = buttons.get(touchable++);
        n.at.set(l, t, r, b);
        if (!what.equals(n.what)) n.lit.forget();
        n.what = what;
        n.choice = choice;
        n.lit.of(choice, lit ? 1 : 0, Motion.APPEAR);
        return n;
    }

    // ---- the party and the enemies ----

    private static int lifeColor(DeckState.Unit p) { return p.hp <= 0 ? RED : p.hp * 4 <= p.maxHp ? GOLD : INK; }

    private void drawParty(Canvas c) {
        box(c, party, 1);
        boolean wide = getWidth() > getHeight();
        int n = Math.max(4, now.party.size()), cols = wide ? 1 : 2, rows = (n + cols - 1) / cols;
        float w = party.width() / cols, h = (party.height() - u) / rows, f = Math.min(h / 18.5f, u), pad = 2.2f * u;
        for (int i = 0; i < now.party.size(); i++) {
            DeckState.Unit p = now.party.get(i);
            float l = party.left + i % cols * w + pad, r = party.left + (i % cols + 1) * w - pad, t = party.top + u / 2 + i / cols * h;
            String level = now.words.optString("lv");
            float side = write(c, !p.ailments.isEmpty() ? p.ailments : level.isEmpty() ? "" : number(level, " ", p.level), r, t + 4.9f * f, 3.3f * f, p.ailments.isEmpty() ? DIM : GOLD, false, 1, (r - l) * 0.55f);
            write(c, p.name, l, t + 4.9f * f, 4.2f * f, p.hp <= 0 ? RED : INK, true, -1, r - l - side - u);
            amount(c, word("hp"), p.hp, p.maxHp, l, r, t + 9.6f * f, 3.7f * f, lifeColor(p));
            gauge(c, l, t + 10.5f * f, r, bar(life, 2 * i, p.name, p.hp, p.maxHp), p.hp * 4 <= p.maxHp ? GOLD : GREEN);
            if (p.uses != null) uses(c, p, l, r, t + 15.6f * f, f);
            else if (p.maxMp > 0) {
                amount(c, word("mp"), p.mp, p.maxMp, l, r, t + 15.6f * f, 3.7f * f, INK);
                gauge(c, l, t + 16.5f * f, r, bar(life, 2 * i + 1, p.name, p.mp, p.maxMp), BLUE);
            }
            if (i / cols < rows - 1) {
                line.setColor(SHADE);
                c.drawLine(l, t + h, r, t + h, line);
            }
        }
    }
    /** How full a bar is, on its way to where it belongs. */
    private float bar(Motion.Glide[] all, int i, String who, int have, int most) {
        float v = most > 0 ? Math.max(0, (float) have / most) : 0;
        if (i >= all.length) return v;
        all[i].of(who, v, Motion.GLIDE);
        return at(all[i]);
    }
    private void amount(Canvas c, String label, int have, int most, float l, float r, float base, float size, int color) {
        write(c, label, l, base, size * 0.85f, DIM, true, -1, r - l);
        float w = write(c, number("/", "", most), r, base, size * 0.85f, DIM, false, 1, r - l);
        write(c, number(have), r - w, base, size, color, true, 1, r - l);
    }
    /** Magic in uses per level: what is left of each of the eight. */
    private void uses(Canvas c, DeckState.Unit p, float l, float r, float base, float f) {
        float at = l + write(c, word("mp"), l, base, 3.1f * f, DIM, true, -1, r - l) + 2 * f, step = (r - at) / (p.uses.length / 2f);
        boolean many = false;
        for (int i : p.uses) many |= i > 9;
        for (int i = 0; i + 1 < p.uses.length; i += 2)
            write(c, number(p.uses[i]), at + (i / 2 + 0.5f) * step, base, (many ? 2.7f : 3.5f) * f, p.uses[i + 1] == 0 ? SHADE : p.uses[i] == 0 ? RED : INK, p.uses[i] > 0, 0, step);
    }

    private void drawFoes(Canvas c) {
        if (tells) {
            telling = true;
            boolean told = bestiary.draw(c, body, u, now.foes);
            telling = false;
            if (told) return;
        }
        int n = now.foes.size(), cols = n > 6 ? 2 : 1, rows = Math.max(5, (n + cols - 1) / cols);
        float pad = 3 * u, w = body.width() / cols, h = Math.min(14 * u, (body.height() - 2 * u) / rows);
        for (int i = 0; i < n; i++) drawFoe(c, i, body.left + i / rows * w + pad, body.left + (i / rows + 1) * w - pad, body.top + u + i % rows * h, null);
    }
    /** states: what it suffers from, on lines of their own, or none, and the name has the whole width; null: beside its name. */
    void drawFoe(Canvas c, int i, float l, float r, float t, List<String> states) {
        DeckState.Unit p = now.foes.get(i);
        boolean gone = p.hp <= 0, below = states != null && !states.isEmpty();
        float side = states != null || p.ailments.isEmpty() || gone ? 0 : write(c, p.ailments, r, t + 5 * u, 3.3f * u, GOLD, false, 1, (r - l) * 0.5f);
        write(c, p.name, l, t + (below ? 4.3f : 5) * u, 4.2f * u, gone ? DIM : INK, true, -1, r - l - side - (states == null ? u : 0));
        if (below) {
            for (int k = 0; k < states.size(); k++) write(c, states.get(k), l, t + (7.6f + k * FoeSheet.STATE) * u, 3.3f * u, GOLD, false, -1, r - l + FoeSheet.OVER * u);
            t += FoeSheet.lower(states) * u;
        }
        float left = bar(foeLife, i, p.name, p.hp, p.maxHp);
        if (!foesLife || gone && left <= 0) return;      // (the bar of a beaten one still runs empty)
        if (!gone) amount(c, word("hp"), p.hp, p.maxHp, l, r, t + 9.4f * u, 3.4f * u, lifeColor(p));
        gauge(c, l, t + 10.3f * u, r, left, RED);
    }
    void touchable(float l, float t, float r, float b, String what, int which) { button(l, t, r, b, what, number(which), false); }

    // ---- the map ----

    private boolean stripped() { return tab == MAP && guide.strip(); }
    private float rim() { return 1.2f * u; }

    private void drawMap(Canvas c) {
        float foot = body.bottom - GuideView.STRIP * guideScale(), dark = at(shade);
        if (stripped()) {
            tmp.set(body.left, foot, body.right, body.bottom);
            layer(c, tmp, appear(wordsAt));
            speak(c, MAP, tmp);
            c.restore();
            shade(c, body.left + 1.2f * u, foot - 0.6f * u, body.right - 1.2f * u, body.bottom - 1.2f * u, dark);
        }
        if (here.picture == 0) {
            if (mapless == 0) return;
            if (Motion.now() - mapless > Motion.LATE) {
                tmp.set(body);
                tmp.inset(6 * u, 0);
                paragraph(c, getContext().getString(R.string.deck_no_map), tmp, 3.8f * u, DIM);
            } else postInvalidateDelayed(500);
            return;
        }
        x = at(walkX);
        y = at(walkY);
        float come = brief ? Motion.part(came, Motion.APPEAR) : Motion.gently(came, Motion.MAP), walk = Motion.part(came, brief ? Motion.APPEAR : Motion.GLIDE);
        if (come >= 1) { came = 0; old = null; } else busy = true;
        tmp.set(body);
        tmp.inset(rim(), rim());
        if (stripped()) tmp.bottom = foot - 0.6f * u;
        used.union((int) here.x, (int) here.y);
        float fw = mapW = tmp.width(), fh = mapH = tmp.height(), l = tmp.left, t = tmp.top;
        tmp.set(body);
        tmp.inset(0.3f * u, 0.3f * u);
        if (stripped()) tmp.bottom = foot;
        c.save();
        c.clipRect(tmp);
        c.translate(l, t);
        look(fw, fh);
        partyX = (x - left) * zoom;
        partyY = (y - top) * zoom;
        if (old != null) {
            partyX = fromX + (partyX - fromX) * walk;
            partyY = fromY + (partyY - fromY) * walk;
            c.translate(-rim(), -rim());
            old.draw(c);
            c.translate(rim(), rim());
            shade(c, -rim(), -rim(), fw + rim(), fh + rim(), oldShade);
        }
        if (come < 1) uncover(c, fw, fh, come); else drawPlace(c);
        shade(c, -rim(), -rim(), fw + rim(), fh + rim(), at(shade));
        c.save();
        c.translate(partyX, partyY);
        c.rotate(at(turn));
        line.setColor(BOTTOM);                          // (its own dark edge, so that it stands out on a sign too)
        line.setStrokeWidth(1.1f * u);
        c.drawPath(arrow, line);
        fill.setColor(RED);
        c.drawPath(arrow, fill);
        line.setColor(INK);
        line.setStrokeWidth(0.45f * u);
        c.drawPath(arrow, line);
        c.restore();
        if (town != null) drawTown(c, fw, fh);
        c.restore();
        border(c, body, EDGE);
    }
    /** How the map of another place comes, over the one that was there: how far, from 0 to 1. The look of it is decided here and nowhere else.
     *  Out of the mist, from the party outwards; for a place where the party was a moment ago, only all at once. */
    private void uncover(Canvas c, float fw, float fh, float come) {
        float m = rim();
        if (brief) c.saveLayerAlpha(-m, -m, fw + m, fh + m, Math.round(255 * come)); else c.saveLayer(-m, -m, fw + m, fh + m, null);
        drawPlace(c);
        if (!brief) {
            float far = (float) Math.hypot(m + Math.max(partyX, fw - partyX), m + Math.max(partyY, fh - partyY)) / Motion.CLEAR, r = 4 * u + (far - 4 * u) * come, k = 2 * r / Motion.SIDE;
            c.translate(partyX, partyY);
            c.scale(k, k);
            c.translate(-Motion.SIDE / 2f, -Motion.SIDE / 2f);
            c.drawRect(-fw / k, -fh / k, fw / k + Motion.SIDE, fh / k + Motion.SIDE, mist);
        }
        c.restore();
    }
    private void shade(Canvas c, float l, float t, float r, float b, float much) {
        if (much <= 0) return;
        fill.setColor(Motion.faded(BOTTOM, 0.72f * much));
        c.drawRect(l, t, r, b, fill);
    }
    /** Which part of the map is in view, and how large. */
    private void look(float fw, float fh) {
        float fit = Math.min(0.5f * u, Math.min(fw / used.width(), fh / used.height()));
        float most = Math.max(1.6f * fit, 0.22f * u * (here.towns.isEmpty() ? 1 : 1.6f)), k = at(closer);
        zoom = k <= 0 ? fit : k >= 1 ? most : fit * (float) Math.pow(most / fit, k);
        closest = most;
        left = window(x + panX * k, fw / zoom, used.left, used.width());
        top = window(y + panY * k, fh / zoom, used.top, used.height());
    }
    /** The map with all that is on it, but for the party. */
    private void drawPlace(Canvas c) {
        c.save();
        c.scale(zoom, zoom);
        c.translate(-left, -top);
        float m = rim() / zoom;
        map.draw(c, left - m, top - m, left + mapW / zoom + m, top + mapH / zoom + m, zoom < 2, 20 * u / zoom);
        c.restore();
        for (int n = 0; n < here.icons.size(); n++) {
            DeckState.Icon i = here.icons.get(n);
            float sx = (i.x - left) * zoom, sy = (i.y - top) * zoom;
            fill.setColor(own(Color.argb(216, 10, 14, 60)));
            c.drawCircle(sx, sy, 2.5f * u, fill);
            line.setColor(EDGE);
            line.setStrokeWidth(0.2f * u);
            c.drawCircle(sx, sy, 2.5f * u, line);
            GuideArt.draw(c, GuideArt.sign(i.type), u / 3.6f, sx - 6 * u / 3.6f, sy - 6 * u / 3.6f, 1);
        }
        for (int n = 0; n < here.towns.size(); n++) {
            DeckState.Town i = here.towns.get(n);
            float sx = (i.x - left) * zoom, sy = (i.y - top) * zoom, k = closer.at(), r = (0.7f + 0.4f * k) * u;
            fill.setColor(i.visited ? GOLD : DIM);
            c.drawCircle(sx, sy, r, fill);
            line.setColor(BOTTOM);
            line.setStrokeWidth(0.25f * u);
            c.drawCircle(sx, sy, r, line);
        }
        if (closer.at() > 0) drawNames(c, closer.at());
        if (tab == MAP && guide.marks()) guide.marks(c, here.mapId, left / here.scale, top / here.scale, zoom * here.scale, guideScale());
    }
    /** The names of the towns that were visited: each over its dot, under it where another name is already, and not at all where there is one too (a tap says it). */
    private void drawNames(Canvas c, float k) {
        names.clear();
        for (int n = 0; n < here.towns.size(); n++) {
            DeckState.Town i = here.towns.get(n);
            if (!i.visited) continue;
            pen.setTypeface(strong);
            pen.setTextSize(2.9f * u);
            float half = Math.min(pen.measureText(i.name), 40 * u) / 2 + 0.5f * u, base = -1.8f * u;
            RectF at = new RectF(-half, base - 2.3f * u, half, base + 0.7f * u);
            at.offset(i.x * closest, i.y * closest);
            if (taken(at)) {
                at.offset(0, 5.8f * u);
                if (taken(at)) continue;
                base += 5.8f * u;
            }
            names.add(at);
            write(c, i.name, (i.x - left) * zoom, (i.y - top) * zoom + base, 2.9f * u, Motion.faded(INK, k), true, 0, 40 * u);
        }
    }
    private boolean taken(RectF at) {
        for (int n = 0; n < names.size(); n++) if (RectF.intersects(names.get(n), at)) return true;
        return false;
    }
    /** The name of the town that was touched, on a plate at the foot of the map. */
    private void drawTown(Canvas c, float fw, float fh) {
        tmp.set(2 * u, fh - 10 * u, fw - 2 * u, fh - 2 * u);
        float k = appear(townAt);
        fill.setColor(Motion.faded(own(Color.argb(225, 8, 12, 64)), k));
        c.drawRoundRect(tmp, u, u, fill);
        write(c, town.visited ? town.name : "???", fw / 2, fh - 4.6f * u, 4 * u, Motion.faded(GOLD, k), true, 0, fw - 8 * u);
    }
    /** First pixel of the map in view, along one axis: around the party, without leaving the map. */
    private static float window(float centre, float view, float from, float size) {
        return size <= view ? from + (size - view) / 2 : Math.max(from, Math.min(from + size - view, centre - view / 2));
    }

    // ---- the items, in two columns as in the game ----

    private boolean listed() { return tab == ITEMS || tab == KEYS; }
    private List<DeckState.Item> shown() { return tab == KEYS ? keys : items; }
    private float bottom() { return Math.max(0, (shown().size() + 1) / 2 * 7.4f * u - list.height()); }

    private void drawItems(Canvas c, List<DeckState.Item> all) {
        float foot = 13 * u, row = 7.4f * u, w = body.width() / 2, pad = 2.4f * u;
        list.set(body.left, body.top + 1.2f * u, body.right, body.bottom - foot);
        if (scroller.computeScrollOffset()) { panY = scroller.getCurrY(); postInvalidateOnAnimation(); }
        panY = Math.max(0, Math.min(panY, bottom()));
        if (all.isEmpty() && opened) write(c, getContext().getString(R.string.deck_none), body.centerX(), list.centerY(), 3.8f * u, DIM, false, 0, body.width());
        float k = appear(chosenAt);
        c.save();
        c.clipRect(list);
        for (int i = 0; i < all.size(); i++) {
            float l = body.left + i % 2 * w, t = list.top + i / 2 * row - panY;
            if (t > list.bottom || t + row < list.top) continue;
            DeckState.Item o = all.get(i);
            if (i == chosen) {
                fill.setColor(Motion.faded(SHADE, k));
                tmp.set(l + u, t, l + w - u, t + row - 0.4f * u);
                c.drawRoundRect(tmp, u, u, fill);
            }
            float n = write(c, number(o.count), l + w - pad, t + 4.9f * u, 3.6f * u, GOLD, true, 1, w);
            write(c, o.name, l + pad, t + 4.9f * u, 3.6f * u, INK, false, -1, w - 2 * pad - n - u);
        }
        c.restore();
        line.setColor(SHADE);
        c.drawLine(body.left + pad, list.bottom, body.right - pad, list.bottom, line);
        tmp.set(body.left + pad, list.bottom, body.right - pad, body.bottom);
        paragraph(c, chosen >= 0 && chosen < all.size() ? all.get(chosen).about : getContext().getString(R.string.deck_touch), tmp, 3.5f * u, Motion.faded(chosen >= 0 ? INK : DIM, k));
    }

    // ---- the helps of the game ----

    /** Each help with its choices: beside its name when there are many. */
    private void drawHelps(Canvas c) {
        int n = now.boosts.size() + 1;
        float h = Math.min(16 * u, (body.height() - 3 * u) / n), t = body.top + 1.5f * u;
        for (int k = 0; k < n - 1; k++) {
            DeckState.Boost b = now.boosts.get(k);
            if (b.onOff) yesNo(c, t, h, b.name, b.id, b.value != 0);
            else {
                int on = -1;
                for (int i = 0; i < RATES.length; i++) {
                    rates[i] = word(RATE_WORD[i]).isEmpty() ? "×" + RATE[i] : word(RATE_WORD[i]);
                    if (Math.abs(RATES[i] - b.value) < 0.01f) on = i;
                }
                choices(c, t, h, b.name, rates, b.id, RATE, on);
            }
            t += h;
        }
        told[0] = getContext().getString(R.string.deck_off);
        told[1] = getContext().getString(R.string.deck_foes_hp);
        told[2] = getContext().getString(R.string.deck_foes_bestiary);
        choices(c, t, h, getContext().getString(R.string.deck_foes), told, "foes", TOLD, tells ? 2 : foesLife ? 1 : 0);
    }
    private void yesNo(Canvas c, float t, float h, String label, String what, boolean on) {
        yesNo[0] = getContext().getString(R.string.deck_on);
        yesNo[1] = getContext().getString(R.string.deck_off);
        choices(c, t, h, label, yesNo, what, YES_NO, on ? 0 : 1);
    }
    private void choices(Canvas c, float t, float h, String label, String[] names, String what, String[] choice, int on) {
        float l = body.left + 2.5f * u, r = body.right - 2.5f * u, gap = u, from = l, top = t + 5.4f * u;
        boolean beside = h < 13 * u;
        if (beside) { from = l + (r - l) * 0.36f; top = t + 0.7f * u; }
        label(c, label, l, beside ? top : t + 0.6f * u, beside ? (r - l) * 0.34f : r - l, beside ? h - 1.6f * u : 4.4f * u);
        float w = (r - from - gap * (names.length - 1)) / names.length;
        for (int i = 0; i < names.length; i++) {
            Button n = button(from + i * (w + gap), top, from + i * (w + gap) + w, t + h - 0.9f * u, what, choice[i], i == on);
            RectF b = n.at;
            float k = at(n.lit);
            fill.setColor(Motion.mix(SHADE, GOLD, k));
            c.drawRoundRect(b, u, u, fill);
            write(c, names[i], b.centerX(), b.centerY() + 1.3f * u, 3.7f * u, Motion.mix(INK, BOTTOM, k), true, 0, w - 0.6f * u);
        }
    }

    // ---- the player's finger ----

    @Override public boolean onTouchEvent(MotionEvent e) {
        boolean taken = touch.onTouchEvent(e);
        if (tab == GUIDE && (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL)) guide.settle();
        return taken;
    }

    private void tap(float tx, float ty) {
        for (int i = 0; i < touchable; i++) {
            Button b = buttons.get(i);
            if (b.at.contains(tx, ty)) { order(b.what + " " + b.choice); return; }
        }
        boolean sealed = !guide.told(), nudge = guide.nudges();
        if (guide.tap(tx, ty)) { feel.on(sealed && guide.told() ? Feel.Event.HINT : nudge && !guide.nudges() ? Feel.Event.CLOSE : Feel.Event.KEY); invalidate(); return; }
        if (tab == GUIDE || tab == MAP && now.state == DeckState.BATTLE || !now.playing() || !body.contains(tx, ty)) return;
        if (tab == MAP && !here.towns.isEmpty()) {       // a place of the world: its name; anywhere else, closer or farther
            DeckState.Town best = null;
            float most = 5 * u;
            for (DeckState.Town i : here.towns) {
                float d = (float) Math.hypot((i.x - left) * zoom + body.left + rim() - tx, (i.y - top) * zoom + body.top + rim() - ty);
                if (d < most && !i.name.isEmpty()) { most = d; best = i; }
            }
            if (best == null && town == null) near = !near;
            feel.on(best != null && best != town ? Feel.Event.TILE : Feel.Event.KEY);
            if (best != town) townAt = Motion.now();
            town = best;
        } else if (tab == MAP) {
            near = !near;
            feel.on(Feel.Event.KEY);
        } else if (listed() && list.contains(tx, ty)) {
            int i = (int) ((ty - list.top + panY) / (7.4f * u)) * 2 + (tx > body.centerX() ? 1 : 0);
            if (i < shown().size()) feel.on(Feel.Event.TILE);
            chosen = i < shown().size() && i != chosen ? i : -1;
            chosenAt = Motion.now();
        }
        if (tab == MAP && near) panX = panY = 0;        // (from near to far, the way of the finger fades with the nearness)
        closer.to(near ? 1 : 0, Motion.GLIDE);
        invalidate();
    }
    private void order(String o) {
        boolean not = o.equals("tab " + GUIDE) && !guide.ready();
        feel.on(not ? Feel.Event.NOT : o.startsWith("tab ") ? Feel.Event.TAB : o.startsWith("foe ") ? Feel.Event.TILE : Feel.Event.KEY);
        if (o.equals("tab " + HIDE)) { listener.onHide(); return; }
        if (not) return;
        if (o.startsWith("tab ")) {
            tab = o.charAt(4) - '0';
            guide.finish();
            if (tab == GUIDE) guide.home();
            chosen = -1;
            chosenAt = 0;
            panX = panY = 0;
            listener.onWant(listed());
        } else if (o.startsWith("foes ")) {
            boolean all = o.endsWith("2");
            tells = all && !tellFailed;
            foesLife = all || o.endsWith("1");
            prefs.edit().putBoolean(PREF_FOES, foesLife).putBoolean(PREF_BESTIARY, all).apply();
            listener.onWant(listed());
        } else if (o.startsWith("foe ")) {
            if (tells) try { bestiary.touch(Integer.parseInt(o.substring(4))); } catch (RuntimeException e) { sheetOff(e); }
        }
        else listener.onOrder(o);
        invalidate();
    }
    private void drag(float dx, float dy) {
        if (tells && now.state == DeckState.BATTLE && (tab == MAP || tab == GUIDE && noted)) {
            try { bestiary.drag(dy); } catch (RuntimeException e) { sheetOff(e); }
        } else if (tab == GUIDE) guide.drag(dy);
        else if (listed()) panY = Math.max(0, Math.min(bottom(), panY + dy));
        else if (tab == MAP && near && map != null) {
            panX += dx / zoom;
            panY += dy / zoom;
        }
        invalidate();
    }
}
