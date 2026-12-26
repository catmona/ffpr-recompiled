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
 * that the game itself offers. Everything is drawn here; only the picture of the map comes from the game.
 */
final class DeckView extends View {
    interface Listener {
        /** An order for the game: "encounters 0", "exp 2", "gil 0.5". */
        void onOrder(String order);
        /** Whether the items are on view. */
        void onWant(boolean items);
        void onHide();
    }

    private static final int MAP = 0, ITEMS = 1, KEYS = 2, HELPS = 3, HIDE = 4;
    static final int TOP = Color.rgb(34, 48, 150), BOTTOM = Color.rgb(8, 12, 64), EDGE = Color.rgb(214, 220, 240), INK = Color.WHITE, DIM = Color.rgb(160, 176, 224),
            GOLD = Color.rgb(255, 214, 110), GREEN = Color.rgb(112, 222, 126), BLUE = Color.rgb(112, 172, 255), RED = Color.rgb(255, 104, 96), SHADE = Color.argb(70, 255, 255, 255);
    private static final int[] TABS = { R.string.deck_map, R.string.deck_items, R.string.deck_keys, R.string.deck_helps, R.string.deck_hide };
    private static final float[] RATES = { 0, 0.5f, 1, 2, 4 };
    private static final String[] RATE = { "0", "0.5", "1", "2", "4" }, RATE_WORD = { "x0", "x0.5", "x1", "x2", "x4" }, YES_NO = { "1", "0" };
    private static final String PREF_FOES = "deck_foes";

    private final Listener listener;
    private final SharedPreferences prefs;
    private final TextPaint pen = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG | Paint.LINEAR_TEXT_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG), photo = new Paint();
    private final Typeface plain = Typeface.create("sans-serif", Typeface.NORMAL), strong = Typeface.create("sans-serif", Typeface.BOLD);
    private final NumberFormat thousands = NumberFormat.getIntegerInstance();
    private final Path arrow = new Path();
    private final OverScroller scroller;
    private final GestureDetector touch;

    private DeckState now = new DeckState(), here = new DeckState();     // here: the last one that said where the party is on the map that is shown
    private List<DeckState.Item> items = new ArrayList<>(), keys = new ArrayList<>();
    private boolean opened;                         // the items have come at least once: before that, nothing is said of them
    private Bitmap map, nextMap;                    // the next one waits for what the game says with it
    private Rect used = new Rect(), nextUsed;       // the part of the picture with something on it
    private int mapId, nextId, tab = MAP, chosen = -1;
    private boolean near, foesLife;
    private DeckState.Town town;                    // the one that the player has touched
    private float zoom = 1, left, top;              // how the map was drawn last
    private float x, y, panX, panY;                 // where the party is drawn, on its way to where it is; the player's finger
    private long lastFrame, mapless;

    private Picture old;                            // the map of the place that the party has left, while the new one comes
    private long came;                              // since when it comes
    private boolean gone = true, brief, busy;       // no map belongs to this moment; the party was there a moment ago; something moves
    private float oldShade, fromX, fromY, partyX, partyY;
    private final int[] lately = new int[4];
    private final Motion.Glide shade = new Motion.Glide();
    private final Paint mist = new Paint(Paint.FILTER_BITMAP_FLAG);

    private float u;                                // 1 % of the short side
    private final RectF head = new RectF(), body = new RectF(), party = new RectF(), bar = new RectF(), list = new RectF(), tmp = new RectF();
    private final LinearGradient[] paints = new LinearGradient[4];
    /** What can be touched: where, and the order that it gives, in two parts. Made once and used again in every frame. */
    private static final class Button { final RectF at = new RectF(); String what, choice; }
    private final List<Button> buttons = new ArrayList<>();
    private int touchable;
    private final String[] rates = new String[RATES.length], yesNo = new String[2];
    /** Texts stay as they are from one frame to the next, so they are kept. */
    private final SparseArray<String> numbers = new SparseArray<>();
    private final Map<String, StaticLayout> laid = new HashMap<>();
    private String gil = "", clock = "";

    DeckView(Context c, Listener l) {
        super(c);
        listener = l;
        prefs = c.getSharedPreferences(Launcher.PREFS, Context.MODE_PRIVATE);
        foesLife = prefs.getBoolean(PREF_FOES, true);
        scroller = new OverScroller(c);
        line.setStyle(Paint.Style.STROKE);
        mist.setShader(new BitmapShader(Motion.mist(), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        mist.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        touch = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { scroller.forceFinished(true); return true; }
            @Override public boolean onSingleTapUp(MotionEvent e) { tap(e.getX(), e.getY()); return true; }
            @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) { drag(dx, dy); return true; }
            @Override public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                if (listed()) scroller.fling(0, (int) panY, 0, (int) -vy, 0, 0, 0, (int) bottom());
                invalidate();
                return true;
            }
        });
    }

    // ---- what comes from the game ----

    void show(DeckState s) {
        invalidate();
        if (s.state == DeckState.MOVING && now.playing()) {     // through a door: the game says nothing else until the other place is there
            shade.to(1, Motion.LEAVE);
            return;
        }
        if (!s.playing()) { gone = true; old = null; }
        if (s.picture != 0 && (nextMap != null && s.picture == nextId || gone && s.picture == mapId)) arrive(s);
        if (s.picture != 0 || s.state != DeckState.PLAYER) mapless = 0; else if (mapless == 0) mapless = Motion.now();
        if (s.picture != 0 && s.picture == mapId) {
            if (Math.abs(s.x - x) + Math.abs(s.y - y) > 96 * s.scale) { x = s.x; y = s.y; }
            if (s.x != here.x || s.y != here.y) if (!listed()) panX = panY = 0;
            here = s;
            shade.to(0, Motion.GLIDE);
        } else if (s.state != DeckState.BATTLE) shade.to(1, Motion.LEAVE);
        if (s.gil != now.gil || gil.isEmpty()) gil = thousands.format(s.gil);
        if (s.seconds / 60 != now.seconds / 60 || clock.isEmpty()) clock = String.format(Locale.ROOT, "%d:%02d", s.seconds / 3600, s.seconds / 60 % 60);
        now = s;
    }
    void showMap(int id, Bitmap b, Rect part) {
        nextMap = b;
        nextUsed = part;
        nextId = id;
    }
    /** Another picture. Of another place, it comes over the one that was there; of the same place, it only takes its place. */
    private void arrive(DeckState s) {
        if (gone || s.mapId != here.mapId) {
            old = null;
            if (!gone && tab == MAP && !unseen()) {
                old = new Picture();
                drawPlace(old.beginRecording((int) body.width(), (int) body.height()), body.width() - 2.4f * u, body.height() - 2.4f * u);
                old.endRecording();
                oldShade = shade.at();
                fromX = partyX;
                fromY = partyY;
            }
            shade.set(0);
            gone = false;
            came = Motion.now();
            brief = false;
            for (int i : lately) brief |= i == s.mapId;
            System.arraycopy(lately, 0, lately, 1, lately.length - 1);
            lately[0] = s.mapId;
            x = s.x;
            y = s.y;
            town = null;
            panX = panY = 0;
        }
        if (nextMap == null) return;
        map = nextMap;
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
    void showItems(List<DeckState.Item> i, List<DeckState.Item> k) {
        items = i;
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
        RectF[] all = { head, party, body, bar };
        for (int i = 0; i < 4; i++) paints[i] = new LinearGradient(0, all[i].top, 0, all[i].bottom, TOP, BOTTOM, Shader.TileMode.CLAMP);
        line.setStrokeWidth(Math.max(2, 0.35f * u));
        arrow.reset();
        arrow.moveTo(0, -2.1f * u);
        arrow.lineTo(1.6f * u, 1.7f * u);
        arrow.lineTo(0, 0.8f * u);
        arrow.lineTo(-1.6f * u, 1.7f * u);
        arrow.close();
        laid.clear();
    }
    @Override protected void onConfigurationChanged(Configuration c) { laid.clear(); }

    private void box(Canvas c, RectF r, int which) { box(c, r, which, false); }
    private void box(Canvas c, RectF r, int which, boolean lit) {
        fill.setColor(INK);                             // (a shader takes the transparency of the colour)
        fill.setShader(paints[which]);
        c.drawRoundRect(r, 1.4f * u, 1.4f * u, fill);
        fill.setShader(null);
        if (lit) { fill.setColor(SHADE); c.drawRoundRect(r, 1.4f * u, 1.4f * u, fill); }
        line.setColor(lit ? GOLD : EDGE);
        tmp.set(r);
        tmp.inset(line.getStrokeWidth() / 2, line.getStrokeWidth() / 2);
        c.drawRoundRect(tmp, 1.2f * u, 1.2f * u, line);
    }

    /** One line of text: align < 0 starts at x, 0 is centred on it, > 0 ends there. Returns its width. */
    private float write(Canvas c, String s, float x, float base, float size, int color, boolean bold, int align, float max) {
        pen.setTypeface(bold ? strong : plain);
        pen.setTextSize(size);
        pen.setColor(color);
        pen.setFontFeatureSettings("tnum");
        float w = pen.measureText(s);
        for (int i = 0; i < 2 && w > max; i++) {        // a little smaller before losing letters
            pen.setTextSize(Math.max(0.66f * size, pen.getTextSize() * 0.98f * max / w));
            w = pen.measureText(s);
        }
        if (w > max) {
            s = TextUtils.ellipsize(s, pen, max, TextUtils.TruncateAt.END).toString();
            w = pen.measureText(s);
        }
        c.drawText(s, align < 0 ? x : align > 0 ? x - w : x - w / 2, base, pen);
        return w;
    }
    private String word(String key) { return now.words.optString(key); }
    private String number(int n) {
        String s = numbers.get(n);
        if (s != null) return s;
        if (numbers.size() > 500) numbers.clear();
        numbers.put(n, s = String.valueOf(n));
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
        busy = false;
        drawAll(c);
        if (busy) postInvalidateOnAnimation();
    }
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
        float base = head.centerY() + 1.5f * u, pad = 2.5f * u;
        float w = write(c, word("gil"), head.right - pad, base, 3.4f * u, DIM, true, 1, head.width());
        w += write(c, gil, head.right - pad - w - 0.8f * u, base, 4.2f * u, INK, false, 1, head.width());
        w += write(c, clock, head.right - pad - w - 4 * u, base, 4.2f * u, INK, false, 1, head.width());
        write(c, now.place, head.left + pad, base, 4.4f * u, GOLD, true, -1, head.width() - w - 12 * u);
        drawParty(c);
        box(c, body, 2);
        if (tab == MAP && now.state == DeckState.BATTLE) drawFoes(c);
        else if (tab == MAP) drawMap(c);
        else if (tab == HELPS) drawHelps(c);
        else drawItems(c, tab == ITEMS ? items : keys);
        drawBar(c);
    }

    private void drawBar(Canvas c) {
        int first = now.playing() ? MAP : HIDE;
        float gap = u, w = (bar.width() - 4 * gap) / 5;
        for (int i = first; i <= HIDE; i++) {
            RectF r = button(bar.left + i * (w + gap), bar.top, bar.left + i * (w + gap) + w, bar.bottom, "tab", number(i));
            box(c, r, 3, i == tab);
            String name = getContext().getString(i == MAP && now.state == DeckState.BATTLE ? R.string.deck_battle : TABS[i]);
            write(c, i == KEYS && !word("keys").isEmpty() ? word("keys") : name, r.centerX(), r.centerY() + 1.4f * u, 3.8f * u, i == tab ? GOLD : i == HIDE ? DIM : INK, i == tab, 0, w - 2 * u);
        }
    }
    private RectF button(float l, float t, float r, float b, String what, String choice) {
        if (touchable == buttons.size()) buttons.add(new Button());
        Button n = buttons.get(touchable++);
        n.at.set(l, t, r, b);
        n.what = what;
        n.choice = choice;
        return n.at;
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
            float side = write(c, !p.ailments.isEmpty() ? p.ailments : level.isEmpty() ? "" : number(p.level), r, t + 4.9f * f, 3.3f * f, p.ailments.isEmpty() ? DIM : GOLD, false, 1, (r - l) * 0.55f);
            if (p.ailments.isEmpty() && !level.isEmpty()) side += write(c, level, r - side - f, t + 4.9f * f, 3.3f * f, DIM, false, 1, (r - l) * 0.3f) + f;
            write(c, p.name, l, t + 4.9f * f, 4.2f * f, p.hp <= 0 ? RED : INK, true, -1, r - l - side - u);
            amount(c, word("hp"), p.hp, p.maxHp, l, r, t + 9.6f * f, 3.7f * f, lifeColor(p));
            gauge(c, l, t + 10.5f * f, r, p.maxHp > 0 ? (float) p.hp / p.maxHp : 0, p.hp * 4 <= p.maxHp ? GOLD : GREEN);
            if (p.uses != null) uses(c, p, l, r, t + 15.6f * f, f);
            else if (p.maxMp > 0) {
                amount(c, word("mp"), p.mp, p.maxMp, l, r, t + 15.6f * f, 3.7f * f, INK);
                gauge(c, l, t + 16.5f * f, r, (float) p.mp / p.maxMp, BLUE);
            }
            if (i / cols < rows - 1) {
                line.setColor(SHADE);
                c.drawLine(l, t + h, r, t + h, line);
            }
        }
    }
    private void amount(Canvas c, String label, int have, int most, float l, float r, float base, float size, int color) {
        write(c, label, l, base, size * 0.85f, DIM, true, -1, r - l);
        float w = write(c, number(most), r, base, size * 0.85f, DIM, false, 1, r - l);
        w += write(c, "/", r - w, base, size * 0.85f, DIM, false, 1, r - l);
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
        int n = now.foes.size(), cols = n > 6 ? 2 : 1, rows = Math.max(5, (n + cols - 1) / cols);
        float pad = 3 * u, w = body.width() / cols, h = Math.min(14 * u, (body.height() - 2 * u) / rows);
        for (int i = 0; i < n; i++) {
            DeckState.Unit p = now.foes.get(i);
            float l = body.left + i / rows * w + pad, r = body.left + (i / rows + 1) * w - pad, t = body.top + u + i % rows * h;
            boolean gone = p.hp <= 0;
            float side = p.ailments.isEmpty() || gone ? 0 : write(c, p.ailments, r, t + 5 * u, 3.3f * u, GOLD, false, 1, (r - l) * 0.5f);
            write(c, p.name, l, t + 5 * u, 4.2f * u, gone ? DIM : INK, true, -1, r - l - side - u);
            if (!foesLife || gone) continue;
            amount(c, word("hp"), p.hp, p.maxHp, l, r, t + 9.4f * u, 3.4f * u, lifeColor(p));
            gauge(c, l, t + 10.3f * u, r, p.maxHp > 0 ? (float) p.hp / p.maxHp : 0, RED);
        }
    }

    // ---- the map ----

    private static String sign(int type) {
        switch (type) {
        case 2: return "🚪";
        case 3: return "🌍";
        case 4: return "➡️";
        case 6: return "🧪";
        case 7: return "⚔️";
        case 8: return "🛡️";
        case 9: return "✨";
        case 10: return "🔮";
        case 11: return "🛏️";
        case 12: return "⛪";
        case 13: return "🍺";
        case 14: return "💍";
        case 15: return "🐤";
        default: return "❔";
        }
    }

    /** The game has had time enough to give a picture of this place: there is none. */
    private boolean unseen() { return mapless != 0 && Motion.now() - mapless > 1500; }

    private void drawMap(Canvas c) {
        if (mapless != 0) postInvalidateDelayed(500);
        if (unseen()) {
            tmp.set(body);
            tmp.inset(6 * u, 0);
            paragraph(c, getContext().getString(R.string.deck_no_map), tmp, 3.8f * u, DIM);
            return;
        }
        if (gone) return;
        long t = Motion.now();
        float k = Math.min(1, (t - lastFrame) / 90f);         // the game says where the party is ten times a second
        lastFrame = t;
        x += (here.x - x) * k;
        y += (here.y - y) * k;
        if (Math.abs(here.x - x) + Math.abs(here.y - y) > 0.3f) busy = true; else { x = here.x; y = here.y; }
        float come = brief ? Motion.part(came, Motion.APPEAR) : Motion.gently(came, Motion.MAP), walk = Motion.part(came, brief ? Motion.APPEAR : Motion.GLIDE);
        if (come >= 1) { came = 0; old = null; } else busy = true;
        tmp.set(body);
        tmp.inset(1.2f * u, 1.2f * u);
        used.union((int) here.x, (int) here.y);
        float fw = tmp.width(), fh = tmp.height();
        c.save();
        c.clipRect(tmp);
        c.translate(tmp.left, tmp.top);
        look(fw, fh);
        partyX = (x - left) * zoom;
        partyY = (y - top) * zoom;
        if (old != null) {
            partyX = fromX + (partyX - fromX) * walk;
            partyY = fromY + (partyY - fromY) * walk;
            old.draw(c);
            shade(c, fw, fh, oldShade);
        }
        if (come < 1) uncover(c, fw, fh, come); else drawPlace(c, fw, fh);
        if (shade.moving()) busy = true;
        shade(c, fw, fh, shade.at());
        c.save();
        c.translate(partyX, partyY);
        c.rotate((float) Math.toDegrees(Math.atan2(here.dx, -here.dy)));
        fill.setColor(RED);
        c.drawPath(arrow, fill);
        line.setColor(INK);
        line.setStrokeWidth(0.45f * u);
        c.drawPath(arrow, line);
        c.restore();
        c.restore();
        line.setStrokeWidth(Math.max(2, 0.35f * u));
    }
    /** How the map of another place comes, over the one that was there: how far, from 0 to 1. The look of it is decided here and nowhere else.
     *  Out of the mist, from the party outwards; for a place where the party was a moment ago, only all at once. */
    private void uncover(Canvas c, float fw, float fh, float come) {
        if (brief) c.saveLayerAlpha(0, 0, fw, fh, Math.round(255 * come)); else c.saveLayer(0, 0, fw, fh, null);
        fill.setColor(INK);
        fill.setShader(paints[2]);
        c.translate(-body.left - 1.2f * u, -body.top - 1.2f * u);
        c.drawRect(body, fill);
        c.translate(body.left + 1.2f * u, body.top + 1.2f * u);
        fill.setShader(null);
        drawPlace(c, fw, fh);
        if (!brief) {
            float far = (float) Math.hypot(Math.max(partyX, fw - partyX), Math.max(partyY, fh - partyY)) / Motion.CLEAR, r = 4 * u + (far - 4 * u) * come, k = 2 * r / Motion.SIDE;
            c.translate(partyX, partyY);
            c.scale(k, k);
            c.translate(-Motion.SIDE / 2f, -Motion.SIDE / 2f);
            c.drawRect(-fw / k, -fh / k, fw / k + Motion.SIDE, fh / k + Motion.SIDE, mist);
        }
        c.restore();
    }
    private void shade(Canvas c, float fw, float fh, float much) {
        if (much <= 0) return;
        fill.setColor(Motion.faded(BOTTOM, 0.72f * much));
        c.drawRect(0, 0, fw, fh, fill);
    }
    /** Which part of the map is in view, and how large. */
    private void look(float fw, float fh) {
        float fit = Math.min(0.4f * u, Math.min(fw / used.width(), fh / used.height()));
        zoom = near ? Math.max(1.6f * fit, 0.22f * u * (here.towns.isEmpty() ? 1 : 1.6f)) : fit;
        left = window(x + panX, fw / zoom, used.left, used.width());
        top = window(y + panY, fh / zoom, used.top, used.height());
    }
    /** The map with all that is on it, but for the party. */
    private void drawPlace(Canvas c, float fw, float fh) {
        c.save();
        c.scale(zoom, zoom);
        c.translate(-left, -top);
        photo.setFilterBitmap(zoom < 2);
        c.drawBitmap(map, 0, 0, photo);
        c.restore();
        for (int n = 0; n < here.icons.size(); n++) {
            DeckState.Icon i = here.icons.get(n);
            float sx = (i.x - left) * zoom, sy = (i.y - top) * zoom;
            fill.setColor(Color.argb(190, 10, 14, 60));
            c.drawCircle(sx, sy, 2.4f * u, fill);
            line.setColor(EDGE);
            line.setStrokeWidth(0.2f * u);
            c.drawCircle(sx, sy, 2.4f * u, line);
            write(c, sign(i.type), sx, sy + u, 2.9f * u, INK, false, 0, 9 * u);
        }
        for (int n = 0; n < here.towns.size(); n++) {
            DeckState.Town i = here.towns.get(n);
            float sx = (i.x - left) * zoom, sy = (i.y - top) * zoom, r = (near ? 1.1f : 0.7f) * u;
            fill.setColor(i.visited ? GOLD : DIM);
            c.drawCircle(sx, sy, r, fill);
            line.setColor(BOTTOM);
            line.setStrokeWidth(0.25f * u);
            c.drawCircle(sx, sy, r, line);
            if (near && i.visited) write(c, i.name, sx, sy - 1.8f * u, 2.9f * u, INK, true, 0, 40 * u);
        }
        if (town != null) {                             // its name, on a plate at the foot of the map
            tmp.set(2 * u, fh - 10 * u, fw - 2 * u, fh - 2 * u);
            fill.setColor(Color.argb(225, 8, 12, 64));
            c.drawRoundRect(tmp, u, u, fill);
            write(c, town.visited ? town.name : "???", fw / 2, fh - 4.6f * u, 4 * u, GOLD, true, 0, fw - 8 * u);
        }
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
        c.save();
        c.clipRect(list);
        for (int i = 0; i < all.size(); i++) {
            float l = body.left + i % 2 * w, t = list.top + i / 2 * row - panY;
            if (t > list.bottom || t + row < list.top) continue;
            DeckState.Item o = all.get(i);
            if (i == chosen) {
                fill.setColor(SHADE);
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
        paragraph(c, chosen >= 0 && chosen < all.size() ? all.get(chosen).about : getContext().getString(R.string.deck_touch), tmp, 3.5f * u, chosen >= 0 ? INK : DIM);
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
        yesNo(c, t, h, getContext().getString(R.string.deck_foes), "foes", foesLife);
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
            RectF b = button(from + i * (w + gap), top, from + i * (w + gap) + w, t + h - 0.9f * u, what, choice[i]);
            fill.setColor(i == on ? GOLD : SHADE);
            c.drawRoundRect(b, u, u, fill);
            write(c, names[i], b.centerX(), b.centerY() + 1.3f * u, 3.7f * u, i == on ? BOTTOM : INK, true, 0, w - 0.6f * u);
        }
    }

    // ---- the player's finger ----

    @Override public boolean onTouchEvent(MotionEvent e) { return touch.onTouchEvent(e); }

    private void tap(float tx, float ty) {
        for (int i = 0; i < touchable; i++) {
            Button b = buttons.get(i);
            if (b.at.contains(tx, ty)) { order(b.what + " " + b.choice); return; }
        }
        if (!now.playing() || !body.contains(tx, ty)) return;
        if (tab == MAP && !here.towns.isEmpty()) {       // a place of the world: its name; anywhere else, closer or farther
            DeckState.Town best = null;
            float most = 5 * u;
            for (DeckState.Town i : here.towns) {
                float d = (float) Math.hypot((i.x - left) * zoom + body.left + 1.2f * u - tx, (i.y - top) * zoom + body.top + 1.2f * u - ty);
                if (d < most && !i.name.isEmpty()) { most = d; best = i; }
            }
            if (best == null && town == null) near = !near;
            town = best;
        } else if (tab == MAP) near = !near;
        else if (listed() && list.contains(tx, ty)) {
            int i = (int) ((ty - list.top + panY) / (7.4f * u)) * 2 + (tx > body.centerX() ? 1 : 0);
            chosen = i < shown().size() && i != chosen ? i : -1;
        }
        panX = tab == MAP ? 0 : panX;
        if (tab == MAP) panY = 0;
        invalidate();
    }
    private void order(String o) {
        if (o.equals("tab " + HIDE)) { listener.onHide(); return; }
        if (o.startsWith("tab ")) {
            tab = o.charAt(4) - '0';
            chosen = -1;
            panX = panY = 0;
            listener.onWant(listed());
        } else if (o.startsWith("foes ")) {
            foesLife = o.endsWith("1");
            prefs.edit().putBoolean(PREF_FOES, foesLife).apply();
        } else listener.onOrder(o);
        invalidate();
    }
    private void drag(float dx, float dy) {
        if (listed()) panY = Math.max(0, Math.min(bottom(), panY + dy));
        else if (tab == MAP && near && map != null) {
            panX += dx / zoom;
            panY += dy / zoom;
        }
        invalidate();
    }
}
