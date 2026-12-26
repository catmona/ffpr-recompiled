package org.ffpr.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Build;
import android.text.TextPaint;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Button;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A page of the app in the windows of the second screen. Everything has its place on a field that is 1920 x 1080 or larger and fills the screen:
 * build() says what is on it, and says it again after each change (redo). What can be pressed is a view of Android, so that the pad, the finger
 * and a screen reader find it; what is only looked at is drawn under it.
 */
abstract class Page extends ViewGroup {
    /** The sizes of the text; one that does not fit takes the next smaller one. */
    static final int S = 0, M = 1, XL = 2;
    static final int LEFT = 0, MIDDLE = 1, RIGHT = 2;
    static final int INK = Color.WHITE, DIM = Color.rgb(172, 186, 230), GOLD = Color.rgb(255, 214, 110), DARK = Color.rgb(8, 12, 64), SOFT = Color.argb(33, 255, 255, 255), WELL = Color.argb(128, 5, 8, 44), LINE = Color.rgb(120, 138, 208);
    private static final int EDGE = Color.rgb(214, 220, 240);
    /** The looks of a window. */
    static final int PLAIN = 0, CHOSEN = 1, GOLDEN = 2, AWAY = 3;
    private static final int[][] SHADES = { { 0xff223096, 0xff080c40 }, { 0xff3e4eb8, 0xff1a2068 }, { 0xff223096, 0xff080c40 }, { 0xff121a56, 0xff080c38 } };

    interface Ink { void draw(Canvas c); }
    interface Look { void draw(Canvas c, Spot s); }

    float w, h;
    private float k;
    private int left, top, right, bottom;
    private boolean building;
    /** Asked for the hand before there was anything on the page. */
    private boolean wants;
    private final float[] sizes = new float[4];
    private final List<Ink> under = new ArrayList<>();
    private final Map<String, View> kids = new LinkedHashMap<>();
    private final Map<View, RectF> places = new HashMap<>();
    private final Map<View, Float> hands = new HashMap<>();
    private final Map<String, String> ways = new HashMap<>();
    private final Set<String> used = new HashSet<>();
    /** Where the pad begins. */
    String first;

    Page(Context c) {
        super(c);
        setWillNotDraw(false);
        setClipChildren(false);
        setMotionEventSplittingEnabled(false);
        float larger = c.getResources().getConfiguration().fontScale;
        sizes[0] = 38;
        sizes[1] = Math.round(38 * Math.max(1, Math.min(larger, 1.35f)));
        sizes[2] = Math.round(48 * Math.max(1, Math.min(larger, 1.25f)));
        sizes[3] = Math.round(72 * Math.max(1, Math.min(larger, 1.1f)));
        setOnApplyWindowInsetsListener((v, i) -> {
            int l, t, r, b;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets n = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                l = n.left; t = n.top; r = n.right; b = n.bottom;
            } else { l = i.getSystemWindowInsetLeft(); t = i.getSystemWindowInsetTop(); r = i.getSystemWindowInsetRight(); b = 0; }
            if (l != left || t != top || r != right || b != bottom) { left = l; top = t; right = r; bottom = b; requestLayout(); }
            return i;
        });
    }

    abstract void build();
    /** What B does here; false: nothing, so it leaves. */
    boolean back() { return false; }
    /** Y on the pad, or the menu key, with the hand on that. */
    void more(String key) { }
    /** The hand has moved there. */
    void moved(String key) { }
    /** What came of something that the player has chosen in one of Android's own windows; false: this page says nothing about it. */
    boolean told(int what, String result, boolean ok) { return false; }
    /** A finger beside everything that can be pressed. */
    void beside(float x, float y) { }

    // ---- the field ----

    @Override protected void onMeasure(int ws, int hs) {
        int wide = MeasureSpec.getSize(ws), high = MeasureSpec.getSize(hs);
        setMeasuredDimension(wide, high);
        float fw = wide - left - right, fh = high - top - bottom;
        if (fw <= 0 || fh <= 0) return;
        float s = Math.min(fw / 1920, fh / 1080);
        if (s != k || w != fw / s || h != fh / s) { k = s; w = fw / s; h = fh / s; said(); }
        for (Map.Entry<View, RectF> e : places.entrySet()) measure(e.getKey(), e.getValue());
    }
    private void measure(View v, RectF r) { v.measure(MeasureSpec.makeMeasureSpec(Math.round(r.width() * k), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(Math.round(r.height() * k), MeasureSpec.EXACTLY)); }
    private void place(View v, RectF r) { int x = left + Math.round(r.left * k), y = top + Math.round(r.top * k); v.layout(x, y, x + v.getMeasuredWidth(), y + v.getMeasuredHeight()); }
    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) { for (Map.Entry<View, RectF> e : places.entrySet()) place(e.getKey(), e.getValue()); }

    /** Says again what is on the page. What stays keeps its view, and with it the hand and the finger that is on it. */
    final void redo() {
        if (k == 0 || building) return;
        said();
        for (Map.Entry<View, RectF> e : places.entrySet()) { measure(e.getKey(), e.getValue()); place(e.getKey(), e.getValue()); }
        invalidate();
    }
    private void said() {
        building = true;
        boolean had = hasFocus();
        under.clear();
        used.clear();
        ways.clear();
        build();
        for (String key : new ArrayList<>(kids.keySet())) if (!used.contains(key)) { View v = kids.remove(key); places.remove(v); hands.remove(v); removeView(v); }
        building = false;
        if (wants && !kids.isEmpty()) { wants = false; aim(first); }
        else if (had && (getFocusedChild() == null || !getFocusedChild().isEnabled())) aim(first);
    }
    /** Puts the hand there, or where the page begins. */
    boolean aim(String key) {
        View v = kids.get(key);
        if (v != null && v.isEnabled() && v.requestFocus()) return true;
        v = kids.get(first);
        return v != null && v.isEnabled() && v.requestFocus();
    }
    String aimed() { View v = getFocusedChild(); for (Map.Entry<String, View> e : kids.entrySet()) if (e.getValue() == v) return e.getKey(); return null; }
    View kid(String key) { return kids.get(key); }
    RectF where(String key) { return places.get(kids.get(key)); }
    @Override protected boolean onRequestFocusInDescendants(int d, android.graphics.Rect r) {
        wants = kids.isEmpty();
        View v = kids.get(first);
        return v != null && v.requestFocus() || super.onRequestFocusInDescendants(d, r);
    }
    /** The way of the pad from one to another, where the nearest one is not the one meant. */
    void way(String from, int direction, String to) { ways.put(from + direction, to); }
    @Override public View focusSearch(View from, int direction) {
        String key = aimed(), to = key == null ? null : ways.get(key + direction);
        if (to != null) { View v = kids.get(to); if (v != null && v.isEnabled()) return v; }
        return super.focusSearch(from, direction);
    }
    @Override public void requestChildFocus(View child, View focused) { super.requestChildFocus(child, focused); invalidate(); String key = aimed(); if (key != null && !building) moved(key); }
    @Override public void onWindowFocusChanged(boolean has) { super.onWindowFocusChanged(has); invalidate(); for (View v : places.keySet()) v.invalidate(); }
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if ((e.getKeyCode() == KeyEvent.KEYCODE_BUTTON_Y || e.getKeyCode() == KeyEvent.KEYCODE_MENU) && aimed() != null) {
            if (e.getAction() == KeyEvent.ACTION_UP) more(aimed());
            return true;
        }
        return super.dispatchKeyEvent(e);
    }
    @Override public boolean onTouchEvent(android.view.MotionEvent e) {
        if (e.getAction() == android.view.MotionEvent.ACTION_UP) beside((e.getX() - left) / k, (e.getY() - top) / k);
        return true;
    }
    @Override protected LayoutParams generateDefaultLayoutParams() { return new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT); }

    // ---- what is on it ----

    void draw(Ink i) { under.add(i); }
    /** Something that Android has, in its place; how: called the first time. */
    <V extends View> V put(String key, float x, float y, float wide, float high, java.util.function.Supplier<V> how) {
        @SuppressWarnings("unchecked") V v = (V) kids.get(key);
        if (v == null) v = how.get();
        adopt(key, v, x, y, wide, high);
        return v;
    }
    void adopt(String key, View v, float x, float y, float wide, float high) {
        if (v.getParent() != this) {
            if (v.getParent() != null) ((ViewGroup) v.getParent()).removeView(v);
            addView(v);
        }
        kids.put(key, v);
        used.add(key);
        places.put(v, new RectF(x, y, x + wide, y + high));
        if (v instanceof Spot) { Spot s = (Spot) v; s.k = k; s.w = wide; s.h = high; }
    }
    /** Something to press. */
    Spot spot(String key, String name, float x, float y, float wide, float high, Look look, Runnable does) {
        Spot s = put(key, x, y, wide, high, () -> new Spot(getContext()));
        s.set(name, look, does);
        return s;
    }
    /** Where the point of the hand is, from the left edge of what it is on; without it a little inside. */
    void hand(String key, float x) { hands.put(kids.get(key), x); }

    static final class Spot extends Button {
        float w, h;
        private float k = 1;
        private Look look;
        private String name = "";
        /** Somebody has asked for the hand to be here, also when there is no hand to be seen because the player uses the finger. */
        Runnable wanted;
        Spot(Context c) {
            super(c);
            setBackground(null);
            setStateListAnimator(null);
            setDefaultFocusHighlightEnabled(false);
            setMinimumWidth(0);
            setMinimumHeight(0);
            setFocusable(true);
            setFocusableInTouchMode(false);
        }
        void set(String n, Look l, Runnable does) {
            if (!name.equals(n)) setContentDescription(name = n);
            look = l;
            setOnClickListener(does == null ? null : v -> does.run());
            invalidate();
        }
        void look(Look l) { look = l; invalidate(); }
        /** The hand is on it. */
        boolean on() { return isFocused() && hasWindowFocus(); }
        @Override protected void onDraw(Canvas c) {
            if (look == null) return;
            c.save();
            c.scale(k, k);
            look.draw(c, this);
            c.restore();
        }
        @Override public boolean requestFocus(int d, android.graphics.Rect r) { if (wanted != null) wanted.run(); return super.requestFocus(d, r); }
        @Override protected void drawableStateChanged() { super.drawableStateChanged(); invalidate(); }
    }

    @Override protected void onDraw(Canvas c) {
        c.save();
        c.translate(left, top);
        c.scale(k, k);
        for (Ink i : under) i.draw(c);
        c.restore();
    }
    @Override protected void dispatchDraw(Canvas c) {
        super.dispatchDraw(c);
        View v = getFocusedChild();
        RectF r = v == null || isInTouchMode() || !hasWindowFocus() ? null : places.get(v);
        if (r == null) return;
        c.save();
        c.translate(left, top);
        c.scale(k, k);
        PageArt.draw(c, PageArt.HAND, 5, Math.max(2, r.left + hands.getOrDefault(v, 19f) - 95), Math.round(r.centerY() - 37));
        c.restore();
    }

    /** How many real dots one of the field is, and how high the small text is, for what Android draws itself. */
    float scale() { return k; }
    float small() { return sizes[1]; }

    // ---- text ----

    private static final TextPaint pen = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG | Paint.LINEAR_TEXT_FLAG);
    private static final Typeface plain = Typeface.create("sans-serif", Typeface.NORMAL), strong = Typeface.create("sans-serif", Typeface.BOLD);

    /** Some words, broken into lines. */
    static final class Words {
        final List<String> lines = new ArrayList<>();
        final float size, line;
        final boolean bold;
        float wide;
        /** There was no room for all of it. */
        boolean cut;
        /** split: a word that is longer than a line, as a folder's name can be, goes on in the next one. */
        private Words(String text, float size, boolean bold, float room, boolean split) {
            this.size = size;
            this.bold = bold;
            line = Math.round(size * (size > 60 ? 1.17f : 1.24f));
            ready();
            for (String part : text.split("\n", -1)) {
                String now = "";
                for (String word : part.split(" ")) {
                    String more = now.isEmpty() ? word : now + " " + word;
                    if (!now.isEmpty() && pen.measureText(more) > room) { lines.add(now); now = word; } else now = more;
                    for (int n; split && (n = pen.breakText(now, true, room, null)) > 0 && n < now.length(); now = now.substring(n)) lines.add(now.substring(0, n));
                }
                lines.add(now);
            }
            for (String l : lines) wide = Math.max(wide, pen.measureText(l));
        }
        private void ready() { pen.setTextSize(size); pen.setTypeface(bold ? strong : plain); }
        float high() { return lines.size() * line; }
        void draw(Canvas c, float x, float y, int color) { draw(c, x, y, color, LEFT); }
        /** x: the left edge, the middle or the right edge. */
        void draw(Canvas c, float x, float y, int color, int side) {
            ready();
            pen.setColor(color);
            float at = y + line / 2 + 0.3415f * size;
            for (String l : lines) { c.drawText(l, side == LEFT ? x : x - pen.measureText(l) / (side == MIDDLE ? 2 : 1), at, pen); at += line; }
        }
    }
    Words words(String text, int size, boolean bold, float wide, float high) { return words(text, size, bold, wide, high, true); }
    private Words words(String text, int size, boolean bold, float wide, float high, boolean split) {
        for (int i = size + 1; ; i--) {
            Words t = new Words(text, sizes[i], bold, wide, split && i == 0);
            if (t.wide <= wide && t.high() <= high + 1) return t;
            if (i == 0) return shorter(t, text, wide, high, split);
        }
    }
    /** One line. */
    Words word(String text, int size, boolean bold, float wide) { return words(text.replace(' ', '\u00a0'), size, bold, wide, 200, false); }
    /** One line each, all of the same size. */
    Words[] alike(int size, boolean bold, float wide, String... text) {
        Words[] all = new Words[text.length];
        float least = 999;
        for (int i = 0; i < text.length; i++) least = Math.min(least, (all[i] = word(text[i], size, bold, wide)).size);
        for (int i = 0; i < text.length; i++) if (all[i].size != least) all[i] = new Words(text[i].replace(' ', '\u00a0'), least, bold, wide, false);
        return all;
    }
    /** Some lines each, all of the same size. */
    Words[] alike(int size, boolean bold, float wide, float high, String... text) {
        Words[] all = new Words[text.length];
        float least = 999;
        for (int i = 0; i < text.length; i++) least = Math.min(least, (all[i] = words(text[i], size, bold, wide, high)).size);
        for (int i = 0; i < text.length; i++) if (all[i].size != least) all[i] = new Words(text[i], least, bold, wide, false);
        return all;
    }
    private Words shorter(Words t, String text, float wide, float high, boolean split) {
        int fits = 0;
        for (int over = text.length(); over - fits > 1; ) {
            int n = (fits + over) / 2;
            Words s = new Words(text.substring(0, n).trim() + "…", t.size, t.bold, wide, split);
            if (s.wide <= wide && s.high() <= high + 1) { fits = n; t = s; } else over = n;
        }
        t.cut = true;
        return t;
    }

    interface Row { void draw(Canvas c, float x, float y); }
    /** Lines of different kinds under each other. */
    static final class Stack {
        private final List<Row> rows = new ArrayList<>();
        private final List<Float> tops = new ArrayList<>();
        float high;
        Stack add(float tall, float gap, Row r) { if (!rows.isEmpty()) high += gap; rows.add(r); tops.add(high); high += tall; return this; }
        /** Nothing for null. */
        Stack add(Words t, int color, float gap) { return t == null ? this : add(t.high(), gap, (c, x, y) -> t.draw(c, x, y, color)); }
        void draw(Canvas c, float x, float y) { for (int i = 0; i < rows.size(); i++) rows.get(i).draw(c, x, y + tops.get(i)); }
    }

    // ---- windows and buttons ----

    private static final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Shader[] shades = new Shader[SHADES.length];
    private static final Matrix stretch = new Matrix();
    private static final RectF at = new RectF();
    static { edge.setStyle(Paint.Style.STROKE); }

    static void window(Canvas c, float x, float y, float wide, float high, int look) {
        if (shades[look] == null) shades[look] = new LinearGradient(0, 0, 0, 1, SHADES[look][0], SHADES[look][1], Shader.TileMode.CLAMP);
        stretch.setScale(1, high);
        stretch.postTranslate(0, y);
        shades[look].setLocalMatrix(stretch);
        fill.setColor(Color.BLACK);
        fill.setShader(shades[look]);
        at.set(x + 1, y + 1, x + wide - 1, y + high - 1);
        c.drawRoundRect(at, 14, 14, fill);
        fill.setShader(null);
        frame(c, x, y, wide, high, look == CHOSEN ? 8 : 4, look == CHOSEN || look == GOLDEN ? GOLD : look == AWAY ? 0xff5c6cac : EDGE, 15);
    }
    static void frame(Canvas c, float x, float y, float wide, float high, float thick, int color, float round) {
        edge.setColor(color);
        edge.setStrokeWidth(thick);
        at.set(x + thick / 2, y + thick / 2, x + wide - thick / 2, y + high - thick / 2);
        c.drawRoundRect(at, round - thick / 2, round - thick / 2, edge);
    }
    static void field(Canvas c, float x, float y, float wide, float high, float round, int color) {
        fill.setColor(color);
        at.set(x, y, x + wide, y + high);
        c.drawRoundRect(at, round, round, fill);
    }

    /** The one that is meant is gold; with the hand on it, it has a white frame. */
    static final int NEXT = 0, GO = 1;
    static void button(Canvas c, Spot s, boolean go) {
        field(c, 0, 0, s.w, s.h, 12, !s.isEnabled() ? Color.argb(13, 255, 255, 255) : go ? GOLD : s.isPressed() ? Color.argb(80, 255, 255, 255) : SOFT);
        if (go && s.isPressed()) field(c, 0, 0, s.w, s.h, 12, Color.argb(60, 8, 12, 64));
        if (s.on()) frame(c, 0, 0, s.w, s.h, 6, INK, 12);
    }
    Spot button(String key, String label, boolean go, float x, float y, float wide, float high, Runnable does) { return button(key, words(label, M, go, wide - 40, high - 8), label, go, x, y, wide, high, does); }
    Spot button(String key, Words t, String label, boolean go, float x, float y, float wide, float high, Runnable does) {
        Spot s = spot(key, label, x, y, wide, high, (c, v) -> {
            button(c, v, go && v.isEnabled());
            t.draw(c, v.w / 2, (v.h - t.high()) / 2, !v.isEnabled() ? DIM : go ? DARK : INK, MIDDLE);
        }, does);
        return s;
    }

    /** The bar at the top of every page but the start screen: the way back, what the page is, and at the right how things are. */
    void header(String title, String icon, float size, String state, boolean quiet) {
        draw(c -> window(c, 24, 24, w - 48, 100, PLAIN));
        Words t = word(title, M, true, 700), r = state == null ? null : word(state, S, false, w - 900);
        spot("back", getContext().getString(R.string.page_back, title), 28, 28, 32 + 30 + 28 + t.wide + 32, 92, (c, v) -> {
            if (v.on() || v.isPressed()) field(c, 0, 0, v.w, v.h, 12, SOFT);
            if (v.on()) frame(c, 0, 0, v.w, v.h, 8, GOLD, 12);
            PageArt.draw(c, PageArt.BACK, 5, 32, Math.round(v.h / 2 - 22.5f));
            t.draw(c, 90, (v.h - t.high()) / 2, GOLD);
        }, () -> ((android.app.Activity) getContext()).onBackPressed());
        hand("back", 40);
        if (r != null) draw(c -> {
            r.draw(c, w - 60, 74 - r.high() / 2, quiet ? DIM : INK, RIGHT);
            if (icon != null) PageArt.middle(c, icon, size, w - 60 - r.wide - 20 - size * PageArt.width(icon) / 2, 74);
        });
    }

    /** All of the screen: without the bars of Android, and beside the hole of a camera. */
    static void whole(Window to) {
        to.getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        if (Build.VERSION.SDK_INT >= 30) {
            to.setDecorFitsSystemWindows(false);
            WindowInsetsController i = to.getDecorView().getWindowInsetsController();
            if (i == null) return;
            i.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            i.hide(WindowInsets.Type.systemBars());
        } else to.getDecorView().setSystemUiVisibility(SYSTEM_UI_FLAG_IMMERSIVE_STICKY | SYSTEM_UI_FLAG_FULLSCREEN | SYSTEM_UI_FLAG_HIDE_NAVIGATION | SYSTEM_UI_FLAG_LAYOUT_STABLE
                | SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }
}
