package org.ffpr.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class FoeSheet {
    private static final int ALL = 0, ONE = 1, PAGE = 2, STEAL = 4;
    private static final float ROW = 11.6f, MOST = 14, NAME = 31, INFO = 40, TEXT = 3.4f, LINE = 4.9f, CLOSE = 4.1f, GAP = 1.1f, HEAD = 6.2f, HINT = 5.4f, PAD = 3, CLOSER = 2.5f, WIDEST = 34;
    /** The first line for the states of an enemy makes its row this much higher, and the next one this much. */
    static final float UNDER = 1.6f, STATE = 3.3f;
    /** So much further to the right than the bar a state may go. */
    static final float OVER = 1.4f;

    private final DeckView view;
    private final TextPaint pen = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG | Paint.LINEAR_TEXT_FLAG);
    private final Paint line = new Paint();
    private final RectF at = new RectF(), body = new RectF();
    private final NumberFormat thousands;
    private List<DeckState.Unit> foes, kinds = new ArrayList<>();
    private float u, names, space, apart = LINE, gap = GAP, pan, hidden;
    private float widest, column;
    private int mode, columns, single, touched = -1;
    /** The enemy that was touched, 0 for none; touched is its place now. */
    private long who;
    private final Map<String, StaticLayout> made = new HashMap<>();
    private final Map<String, List<String>> under = new HashMap<>();
    private boolean beside, alone, small;

    FoeSheet(DeckView v) {
        view = v;
        thousands = NumberFormat.getIntegerInstance(v.getContext().getResources().getConfiguration().getLocales().get(0));
    }

    void forget() { touch(-1); foes = null; }
    void touch(int i) {
        touched = foes == null || i >= foes.size() ? -1 : i;
        who = touched < 0 ? 0 : foes.get(touched).unit;
        pan = 0;
    }
    void drag(float by) { pan = Math.max(0, Math.min(hidden, pan + by)); }

    boolean draw(Canvas c, RectF in, float unit, List<DeckState.Unit> now) {
        if (now != foes || !in.equals(body) || unit != u) {
            foes = now;
            body.set(in);
            u = unit;
            made.clear();
            under.clear();
            loots.clear();
            if (who != 0) {
                touched = -1;
                for (int i = 0; i < foes.size(); i++) if (foes.get(i).unit == who) touched = i;
                if (touched < 0) touch(-1);
            }
            plan();
        }
        hidden = 0;
        if (kinds.isEmpty()) return false;
        line.setColor(DeckView.SHADE);
        line.setStrokeWidth(Math.max(2, 0.35f * u));
        if (mode == PAGE) page(c); else list(c);
        return true;
    }

    private void plan() {
        kinds = new ArrayList<>();
        apart = LINE;
        gap = GAP;
        alone = true;
        for (DeckState.Unit p : foes) {
            boolean had = p.known == null;
            for (DeckState.Unit k : kinds) had |= p.known != null && k.known.id == p.known.id;
            if (!had) kinds.add(p);
            alone &= p.known != null && kinds.get(0) != null && p.known.id == kinds.get(0).known.id;
        }
        if (kinds.isEmpty()) return;
        widest = 0;
        pen.setTypeface(view.strong);
        pen.setTextSize(0.66f * 4.2f * u);          // (as small as DeckView.write makes a name before it cuts it)
        for (DeckState.Unit p : foes) widest = Math.max(widest, pen.measureText(p.name) / u + 0.1f);
        column = Math.max(NAME, Math.min(WIDEST, widest + 2 * CLOSER));
        single = 0;
        names = 0;
        for (DeckState.Unit p : kinds) names = Math.max(names, namesOf(p.known));
        for (mode = ALL; mode < PAGE; mode++)
            for (columns = 1; columns <= 3; columns++)
                for (int side = 0; side < 2; side++) if (fits(beside = side == (foes.size() == 1 ? 1 : 0))) return;
        float high = body.height() - 2 * u;
        int all = 1;
        while (all < 3 && body.width() / (all + 1) >= column * u) all++;
        beside = false;
        for (; single <= foes.size(); single++) {
            for (columns = 1; columns <= all; columns++) if (sum(least()) <= high - HINT * u) return;
            columns = all;
            if (sum(least()) <= high) return;
        }
    }
    private int rows() { return (foes.size() + columns - 1) / columns; }
    private float listWide() { return !beside ? body.width() : u * (columns == 1 ? Math.max(34, 0.45f * body.width() / u) : columns * column + 1); }
    private float pad() { return Math.max(CLOSER, Math.min(PAD, (listWide() / columns / u - widest) / 2)) * u; }
    private float infoWide() { return (beside ? body.width() - listWide() : body.width()) - 2 * PAD * u; }
    private float infoHigh() { return body.height() - 2 * u - (beside ? 0 : sum(least()) + 2 * u); }
    private boolean fits(boolean side) {
        if (sum(least()) > body.height() - 2 * u || listWide() / columns < column * u || side && infoWide() < INFO * u) return false;
        float most = space = 0;
        small = false;
        for (DeckState.Unit p : kinds) {
            float high = sheet(null, p, 0, 0, infoWide(), !alone);
            space += high;
            most = Math.max(most, high);
        }
        if (mode == ONE) space = most;
        return space <= infoHigh() && !(side && small);
    }

    static float lower(List<String> states) { return states == null || states.isEmpty() ? 0 : UNDER + (states.size() - 1) * STATE; }
    /** What an enemy suffers from, on lines of its own when its name has no room beside it; null: there is room; empty: nothing to say. */
    private List<String> states(DeckState.Unit p, float wide, int most) {
        if (p.hp <= 0 || p.ailments.isEmpty()) return List.of();
        if (most == 0) return null;
        List<String> to = under.computeIfAbsent(p.name + '|' + p.ailments + '|' + wide + '|' + most, k -> split(p, wide, most));
        return to.isEmpty() ? null : to;
    }
    private List<String> split(DeckState.Unit p, float wide, int most) {
        pen.setTypeface(view.strong);
        pen.setTextSize(0.8f * 4.2f * u);
        float name = pen.measureText(p.name);
        pen.setTypeface(view.plain);
        pen.setTextSize(3.3f * u);
        float side = pen.measureText(p.ailments);
        if (side <= wide / 2 && name <= wide - side - u) return List.of();
        String[] all = p.ailments.split(", ");
        wide += OVER * u;
        if (most == 1 && pen.measureText(p.ailments) > wide) Arrays.sort(all, (a, b) -> a.length() - b.length());
        List<String> to = new ArrayList<>();
        for (int n = all.length; n > 0; n--) {      // (more than there is room for: how many more)
            String s = String.join(", ", Arrays.copyOf(all, n)) + (n < all.length ? " +" + (all.length - n) : "");
            to.clear();
            if (most == 1 && (pen.measureText(s) <= wide || n == 1)) { to.add(s); return to; }
            if (most == 1) continue;
            StaticLayout l = StaticLayout.Builder.obtain(s, 0, s.length(), pen, (int) wide).build();
            for (int i = 0; i < l.getLineCount(); i++) to.add(s.substring(l.getLineStart(i), l.getLineEnd(i)).trim());
            if (to.size() <= most) break;
        }
        return to;
    }
    /** On how many lines the states may be in this row: the last rows get one when two in each are too much, and none when that does not help. */
    private int lines(int row) { return single > foes.size() ? 0 : row >= rows() - single ? 1 : 2; }
    /** How high each row has to be. */
    private float[] least() {
        float[] to = new float[rows()];
        Arrays.fill(to, ROW * u);
        float wide = listWide() / columns - 2 * pad();
        for (int i = 0; i < foes.size(); i++) {
            List<String> s = states(foes.get(i), wide, lines(i % to.length));
            if (s != null && !s.isEmpty()) to[i % to.length] = Math.max(to[i % to.length], (ROW + lower(s) + 0.1f) * u);
        }
        return to;
    }
    private static float sum(float[] of) { float s = 0; for (float i : of) s += i; return s; }
    /** The rows in this much room: all of them as high as the others where that is enough, and none higher than it is good. */
    private float[] share(float room) {
        float[] least = least();
        float each = Math.min(MOST * u, room / least.length);
        for (int k = 0; k < least.length && sum(least) < room; k++) {
            float rest = room;
            int n = 0;
            for (float i : least) if (i > each) rest -= i; else n++;
            if (n > 0) each = Math.min(MOST * u, rest / n);
        }
        boolean over = sum(least) > room + 1;
        for (int i = 0; i < least.length; i++) least[i] = over ? each : Math.max(least[i], each);
        return least;
    }

    private void list(Canvas c) {
        int one = touched;
        for (int i = 0; one < 0 && i < foes.size(); i++) if (foes.get(i).known != null && foes.get(i).hp > 0 && !foes.get(i).known.weak.isEmpty()) one = i;
        for (int i = 0; one < 0 && i < foes.size(); i++) if (foes.get(i).known != null && foes.get(i).hp > 0) one = i;
        for (int i = 0; one < 0 && i < foes.size(); i++) if (foes.get(i).known != null) one = i;
        float[] high = share(body.height() - 2 * u - (beside ? 0 : space + 2 * u));
        rows(c, listWide() / columns, high, mode == ONE ? one : -1, mode == ONE);
        float l = body.left + (beside ? listWide() : 0) + PAD * u, t = body.top + u;
        if (beside) c.drawLine(l - PAD * u, t + u, l - PAD * u, body.bottom - 2 * u, line);
        else {
            t += sum(high) + u;
            c.drawLine(l, t, body.right - PAD * u, t, line);
            t += u;
        }
        if (mode == ALL) for (DeckState.Unit p : kinds) t += sheet(c, p, l, t, infoWide(), !alone);
        else tell(c, foes.get(one), l, t, true);
    }
    private void rows(Canvas c, float wide, float[] all, int lit, boolean touch) {
        float t = body.top + u, pad = pad();
        for (int i = 0; i < foes.size(); i++) {
            int row = i % all.length;
            float l = body.left + i / all.length * wide, high = all[row];
            if (row == 0) t = body.top + u;
            List<String> states = states(foes.get(i), wide - 2 * pad, lines(row));
            at.set(l + u, t + 0.3f * u, l + wide - u, t + high - 0.5f * u);
            if (i == lit) {
                pen.setColor(DeckView.SHADE);
                c.drawRoundRect(at, u, u, pen);
            }
            if (touch) view.touchable(at.left, t, at.right, t + high, "foe", i);
            view.drawFoe(c, i, l + pad, l + wide - pad, t, states);
            if (touch && foes.get(i).known != null && foes.get(i).hp > 0) weak(c, foes.get(i), l + pad, t + lower(states) * u, wide - 2 * pad);
            t += high;
        }
    }
    private void page(Canvas c) {
        float l = body.left + PAD * u, t = body.top + u;
        boolean single = foes.size() == 1;
        if (touched < 0 && !single) {
            float room = body.height() - 2 * u;
            float[] high = share(room);
            if (room - sum(high) < HINT * u && sum(least()) <= room - HINT * u) high = share(room - HINT * u);
            rows(c, body.width() / columns, high, -1, true);
            if (room - sum(high) >= HINT * u - 1) hint(c, R.string.deck_touch_foe);
            return;
        }
        int one = single ? 0 : touched;
        if (!single) view.touchable(body.left, body.top, body.right, body.bottom, "foe", -1);
        List<String> states = states(foes.get(one), infoWide(), 3);
        view.drawFoe(c, one, l, body.right - PAD * u, t, states);
        t += (ROW + 0.7f + lower(states)) * u;
        float room = body.bottom - t - 2 * u;
        apart = LINE;
        gap = GAP;
        if (foes.get(one).known != null && sheet(null, foes.get(one), l, t, infoWide(), false) > room) { apart = CLOSE; gap = 0.4f; }
        float high = foes.get(one).known == null ? 0 : sheet(null, foes.get(one), l, t, infoWide(), false);
        if (high > room) {
            c.drawLine(l, t, body.right - PAD * u, t, line);
            at.set(body.left, t + 0.3f * u, body.right, body.bottom - HINT * u);
            hidden = high + 0.6f * u - at.height();
            drag(0);
            c.save();
            c.clipRect(at);
            sheet(c, foes.get(one), l, t + 0.6f * u - pan, infoWide(), false);
            c.restore();
            hint(c, R.string.deck_drag);
            return;
        }
        c.drawLine(l, t, body.right - PAD * u, t, line);
        t += tell(c, foes.get(one), l, t + 0.6f * u, false);
        if (!single && t < body.bottom - (HINT + 1) * u) hint(c, R.string.deck_touch_back);
    }
    private float tell(Canvas c, DeckState.Unit p, float l, float t, boolean name) {
        if (p.known != null) return sheet(c, p, l, t, infoWide(), name && !alone);
        float y = t;
        if (name) y = head(c, p, l, t, infoWide());
        StaticLayout s = layout(view.getContext().getString(R.string.deck_unknown), infoWide(), 3, DeckView.DIM, false);
        put(c, s, l, y + 0.6f * u);
        return y - t + s.getHeight() + u;
    }
    private void hint(Canvas c, int text) { view.write(c, view.getContext().getString(text), body.centerX(), body.bottom - 2.2f * u, TEXT * u, DeckView.DIM, false, 0, body.width() - 2 * PAD * u); }
    private void weak(Canvas c, DeckState.Unit p, float l, float t, float wide) {
        pen.setTypeface(view.strong);
        pen.setTextSize(TEXT * u);
        float x = l + pen.measureText(view.word("hp")) + 1.2f * u, end = l + wide - pen.measureText(p.hp + "/" + p.maxHp) - 1.2f * u;
        for (DeckState.Trait i : p.known.weak) {
            String art = FoeArt.element(i.kind);
            if (art == null || x + icon() * 12 > end) continue;
            GuideArt.draw(c, art, icon(), Math.round(x), Math.round(t + 6.5f * u), 1);
            x += icon() * 12 + 0.8f * u;
        }
    }
    private int icon() { return Math.max(1, Math.round(TEXT * u / 12)); }

    private String name(String key, int own) { return view.word(key).isEmpty() ? view.getContext().getString(own) : view.word(key); }
    private String[] names() {
        return new String[] { name("weak", R.string.deck_weak), name("resist", R.string.deck_resist), name("immune", R.string.deck_immune), name("absorb", R.string.deck_absorb),
                name("steal", R.string.deck_steal), name("drop", R.string.deck_drop) };
    }
    private static List<List<DeckState.Trait>> lines(DeckState.Known k) { return List.of(k.weak, k.resist, k.immune, k.absorb, k.steal, k.drop); }
    private float namesOf(DeckState.Known k) {
        String[] name = names();
        float most = 0;
        pen.setTypeface(view.strong);
        pen.setTextSize(TEXT * u);
        for (int i = 0; i < name.length; i++) if (i == 0 || !lines(k).get(i).isEmpty()) most = Math.max(most, pen.measureText(name[i]));
        return Math.min(most + 1, 20 * u);
    }
    /** What can be stolen, and how many of its kind have lost it: of the one that was touched, or of all that stand there when the sheet speaks of the kind. */
    private Loot loot(DeckState.Unit p) {
        if (looted != mode) { loots.clear(); looted = mode; }
        Loot l = loots.get(p);
        if (l == null) loots.put(p, l = count(p));
        return l;
    }
    private static final class Loot { List<DeckState.Trait> things; boolean gone; }
    /** Made once for each state of the game. */
    private final Map<DeckState.Unit, Loot> loots = new HashMap<>();
    private int looted;
    private Loot count(DeckState.Unit p) {
        int all = 0, gone = 0;
        for (DeckState.Unit f : foes) if (mode == ALL && f != p && f.hp > 0 && f.known != null && f.known.id == p.known.id) { all++; if (f.robbed) gone++; }
        if (all == 0 || p.hp > 0) { all++; if (p.robbed) gone++; }
        Loot l = new Loot();
        l.gone = gone == all;
        l.things = p.known.steal;
        if (gone == 0 || l.things.isEmpty()) return l;
        DeckState.Trait t = new DeckState.Trait();
        t.note = true;
        t.name = l.gone ? view.getContext().getString(R.string.deck_robbed) : view.getContext().getString(R.string.deck_robbed_some, gone, all);
        l.things = new ArrayList<>(l.things);
        l.things.add(t);
        return l;
    }
    private float sheet(Canvas c, DeckState.Unit p, float l, float t, float wide, boolean name) {
        float y = name ? head(c, p, l, t, wide) : t + 0.8f * u;
        String[] is = names();
        List<List<DeckState.Trait>> lines = lines(p.known);
        Loot loot = loot(p);
        for (int i = 0; i < is.length; i++) if (i == 0 || !lines.get(i).isEmpty()) y += line(c, is[i], i == STEAL ? loot.things : lines.get(i), i == 0 ? DeckView.GOLD : i == STEAL && loot.gone ? DeckView.DIM : DeckView.INK, l, y, wide) + gap * u;
        return y - t;
    }
    private float head(Canvas c, DeckState.Unit p, float l, float t, float wide) {
        if (c != null) view.write(c, p.name, l, t + 4.6f * u, 4.2f * u, DeckView.INK, true, -1, wide);
        return t + HEAD * u;
    }
    private float line(Canvas c, String name, List<DeckState.Trait> all, int color, float l, float t, float wide) {
        StaticLayout s = layout(name, names, 2, DeckView.DIM, true);
        if (c != null) put(c, s, l, t + 0.5f * u);
        float from = l + names + 2 * u, end = l + wide, x = from, base = t + 3.7f * u;
        if (all.isEmpty() && c != null) view.write(c, name("none", R.string.deck_no_weakness), x, base, TEXT * u, DeckView.INK, false, -1, end - x);
        for (int i = 0; i < all.size(); i++) {
            DeckState.Trait o = all.get(i);
            String art = FoeArt.element(o.kind), what = o.money > 0 ? thousands.format(o.money) + (o.most > o.money ? "–" + thousands.format(o.most) : "") + " " + view.word("gil") : o.twice ? o.name + " ×2" : o.name;
            if (art == null && i < all.size() - 1 && !all.get(i + 1).note) what += ",";
            float drawn = art == null ? 0 : icon() * 12 + 0.7f * u;
            pen.setTypeface(view.plain);
            pen.setTextSize(TEXT * u);
            small |= drawn + pen.measureText(what) > end - from + 0.1f;
            float w = Math.min(drawn + pen.measureText(what), end - from);
            if (x + w > end + 1 && x > from) { x = from; base += apart * u; }
            if (c != null) {
                if (art != null) GuideArt.draw(c, art, icon(), Math.round(x), Math.round(base - 1.2f * u - 6 * icon()), 1);
                view.write(c, what, x + drawn, base, TEXT * u, color, false, -1, w - drawn + 1);
            }
            x += w + (art == null ? 1.1f : 2.2f) * u;
        }
        return Math.max(base - t + 1.2f * u, s.getHeight() + 0.5f * u);
    }
    /** Made once until something changes; each with a pen of its own, because it draws with the one that it was made with. */
    private StaticLayout layout(String text, float wide, int lines, int color, boolean bold) {
        return made.computeIfAbsent(text + '|' + wide + '|' + lines + '|' + color + '|' + bold, k -> make(text, wide, lines, color, bold));
    }
    private StaticLayout make(String text, float wide, int lines, int color, boolean bold) {
        pen.setTypeface(bold ? view.strong : view.plain);
        pen.setTextSize(TEXT * u);
        pen.setColor(color);
        return StaticLayout.Builder.obtain(text, 0, text.length(), new TextPaint(pen), (int) Math.ceil(wide)).setAlignment(Layout.Alignment.ALIGN_NORMAL).setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).build();
    }
    private static void put(Canvas c, StaticLayout s, float l, float t) {
        c.save();
        c.translate(l, t);
        s.draw(c);
        c.restore();
    }
}
