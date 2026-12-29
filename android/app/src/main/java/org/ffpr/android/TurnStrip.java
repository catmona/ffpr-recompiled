package org.ffpr.android;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;

/**
 * Who acts now and who comes next, in a battle: one line at the top, where the name of the place is otherwise. In a battle with gauges
 * the ones who have not chosen yet follow, the fullest gauge first. The one who has acted goes, and the others move up.
 */
final class TurnStrip {
    /** Who is this much fuller than the one before goes past it: two that are nearly the same do not change places all the time. */
    private static final int PAST = 5;
    private static final float SIZE = 3.7f, GAP = 2.4f, MARK = 3.2f, LOW = 0.85f;
    private static final int MOST = 24;

    /** One of them: whose act it is, which one, and where it stands. */
    private static final class Place {
        long who, act;
        int state, fill;
        boolean foe, there;
        String name, shown;
        float whole, wide;
        long goes, came;
        final Motion.Glide x = new Motion.Glide(), full = new Motion.Glide();
    }
    private final DeckView view;
    private final TextPaint pen = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG | Paint.LINEAR_TEXT_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF at = new RectF();
    /** In their order; and those that are on their way out. */
    private final List<Place> line = new ArrayList<>(), going = new ArrayList<>(), spare = new ArrayList<>();
    private DeckState of;
    private float room, u;
    private int rest;
    private String others = "";

    TurnStrip(DeckView v) { view = v; }

    boolean empty() { return line.isEmpty() && going.isEmpty(); }

    /** Another state of the game: who is new, who has gone, who has moved. */
    private void take(DeckState s, float wide, float unit) {
        boolean turned = wide != room || unit != u;
        of = s;
        room = wide;
        u = unit;
        if (s.state != DeckState.BATTLE || s.line.isEmpty()) {
            boolean over = s.state != DeckState.BATTLE;
            for (Place p : line) if (over || p != line.get(0)) spare.add(p); else go(p);
            line.clear();
            if (over) { spare.addAll(going); going.clear(); }
            rest = 0;
            return;
        }
        for (Place p : line) p.there = false;
        List<Place> old = new ArrayList<>(line);
        line.clear();
        for (DeckState.Turn t : s.line) {
            if (line.size() == MOST) break;
            Place p = null;                             // (who has chosen keeps the place that its gauge had; who has acted goes, and waits again at the end)
            for (Place o : old) if (!o.there && p == null && (o.act == 0 ? o.who == t.who : o.act == t.act)) p = o;
            if (p == null) {
                p = spare.isEmpty() ? new Place() : spare.remove(spare.size() - 1);
                p.who = t.who;
                p.came = p.goes = 0;
                p.name = p.shown = null;
                p.full.forget();
            }
            p.there = true;
            p.act = t.act;
            p.state = t.state;
            p.foe = t.foe;
            p.fill = t.fill;
            p.full.of("", t.state > 0 ? 1 : t.fill / 100f, Motion.GLIDE);
            if (turned || !t.name.equals(p.name)) measure(p, t.name);
            line.add(p);
        }
        for (Place o : old) if (!o.there) { if (o != old.get(0)) spare.add(o); else go(o); }       // (one that is beaten while it waits is away at once, and the gap closes)
        sort(old);
        place(turned);
    }
    private void go(Place p) {
        p.goes = Motion.now();
        going.add(p);
    }
    private void measure(Place p, String name) {
        p.name = name;
        pen.setTypeface(view.strong);
        pen.setTextSize(SIZE * u);
        p.whole = pen.measureText(name);
    }
    /** Those who wait for their gauge, the fullest first; who stood before the other stays there until it is really behind. */
    private void sort(List<Place> old) {
        int from = 0;
        while (from < line.size() && line.get(from).state > 0) from++;
        List<Place> wait = new ArrayList<>(line.subList(from, line.size()));
        List<Place> to = new ArrayList<>();
        for (Place o : old) if (wait.remove(o)) to.add(o);
        for (Place n : wait) {
            int i = to.size();
            while (i > 0 && to.get(i - 1).fill < n.fill) i--;
            to.add(i, n);
        }
        for (int i = 1; i < to.size(); i++) for (int k = i; k > 0 && ahead(to.get(k), to.get(k - 1)); k--) { Place p = to.remove(k); to.add(k - 1, p); }
        for (int i = 0; i < to.size(); i++) line.set(from + i, to.get(i));
    }
    private static boolean ahead(Place p, Place before) { return p.fill >= 100 ? before.fill < 100 : p.fill >= before.fill + PAST; }
    /** From the left as many as there is room for, whole; the first one always, shortened when it has to be; and how many more. */
    private void place(boolean turned) {
        float x = MARK * u, before = x;                 // before: where it would stand now, behind the one before it that is still on its way
        int n = 0;
        for (; n < line.size(); n++) {
            Place p = line.get(n);
            p.wide = p.whole;
            int left = line.size() - n - 1;
            float end = left == 0 ? 0 : GAP * u + number(left);
            if (n > 0 && x + p.wide + end > room) break;
            boolean fresh = p.shown == null;
            p.shown = p.name;
            if (x + p.wide + end > room) {
                pen.setTypeface(view.strong);
                pen.setTextSize(SIZE * u);
                p.shown = TextUtils.ellipsize(p.name, pen, room - x - end, TextUtils.TruncateAt.END).toString();
                p.wide = pen.measureText(p.shown);
            }
            if (fresh || turned) { p.x.set(turned ? x : before); p.came = turned ? 0 : Motion.now(); }
            p.x.to(x, Motion.GLIDE);
            before = p.x.at() + p.wide + GAP * u;
            x += p.wide + GAP * u;
        }
        for (int i = n; i < line.size(); i++) line.get(i).shown = null;
        if (rest != line.size() - n) { rest = line.size() - n; others = "+" + rest; }
    }
    private float number(int n) {
        pen.setTypeface(view.plain);
        pen.setTextSize(SIZE * u);
        return pen.measureText(n > 9 ? "+00" : "+0");
    }

    /** The same, but when it cannot be drawn it is off until the next start, and the name of the place stands there again. */
    boolean shown(Canvas c, DeckState now, float x, float base, float wide, float unit) {
        if (off) return false;
        int saved = c.getSaveCount();
        try { return draw(c, now, x, base, wide, unit); } catch (RuntimeException e) {
            Log.w(Deck.TAG, "who acts next is off, it cannot be drawn: " + e);
            c.restoreToCount(saved);
            off = true;
            moving = false;
            return false;
        }
    }
    /** Draws it from x on, not wider than that; base: where its names stand. False: nothing is to be said, and nothing was drawn. Whether something moves is asked after it. */
    private boolean draw(Canvas c, DeckState now, float x, float base, float wide, float unit) {
        moving = false;
        if (now != of || wide != room || unit != u) take(now, wide, unit);
        for (int i = going.size() - 1; i >= 0; i--) if (Motion.part(going.get(i).goes, Motion.APPEAR) >= 1) spare.add(going.remove(i));
        if (empty()) return false;
        if (!line.isEmpty()) {
            boolean acts = line.get(0).state == DeckState.Turn.ACTS;
            fill.setColor(acts ? DeckView.GOLD : DeckView.DIM);
            int dot = Math.max(1, Math.round(0.36f * u)), l = Math.round(x), t = Math.round(base - 1.3f * u - 3.5f * dot);
            for (int i = 0; i < 4; i++) c.drawRect(l + i * dot, t + i * dot, l + (i + 1) * dot, t + (7 - i) * dot, fill);
        }
        c.save();
        c.clipRect(x + MARK * u - 0.1f * u, base - 5 * u, x + wide, base + 3 * u);
        for (int i = 0; i < going.size(); i++) {
            Place p = going.get(i);
            float k = Motion.part(p.goes, Motion.APPEAR);
            moving = true;
            one(c, p, x + p.x.at() - k * (p.wide + GAP * u), base, 1 - k);
        }
        for (int i = 0; i < line.size() - rest; i++) {
            Place p = line.get(i);
            float k = Motion.part(p.came, Motion.APPEAR);
            moving |= k < 1 || p.x.moving() || p.full.moving();
            one(c, p, x + p.x.at(), base, k);
        }
        if (rest > 0) {
            pen.setTypeface(view.plain);
            pen.setTextSize(SIZE * u);
            pen.setColor(DeckView.DIM);
            Place last = line.get(line.size() - rest - 1);
            c.drawText(others, x + last.x.at() + last.wide + GAP * u, base, pen);
        }
        c.restore();
        return true;
    }
    boolean moving;
    private boolean off;
    private void one(Canvas c, Place p, float x, float base, float much) {
        int color = p.state == DeckState.Turn.ACTS ? DeckView.GOLD : p.state == DeckState.Turn.WAITS && p.fill < 100 ? DeckView.DIM : DeckView.INK;
        pen.setTypeface(view.strong);
        pen.setTextSize(SIZE * u);
        pen.setColor(Motion.faded(color, much));
        c.drawText(p.shown, x, base, pen);
        at.set(x, base + LOW * u, x + p.wide, base + (LOW + 0.7f) * u);
        fill.setColor(Motion.faded(DeckView.SHADE, much));
        c.drawRect(at, fill);
        at.right = x + p.wide * p.full.at();
        fill.setColor(Motion.faded(p.foe ? DeckView.RED : DeckView.GREEN, much));
        c.drawRect(at, fill);
    }
}
