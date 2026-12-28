package org.ffpr.android;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;

/** The start screen: a chart on which every game is a land. What the player has not seen the end of lies under mist. */
final class Home extends Page {
    private final Launcher app;
    /** Null until the storage has been read. */
    private Library lib;
    private int chosen;
    /** The game that has just come in. */
    private int added;
    private Bitmap chart, shadow;
    private final Paint paint = new Paint();
    private final RectF at = new RectF();
    private final Runnable again = this::redo;

    Home(Launcher app) {
        super(app);
        this.app = app;
        paint.setFilterBitmap(false);
        first = "tab0";
    }

    void show(Library l) {
        boolean start = lib == null;
        lib = l;
        if (chosen == 0) {
            int last = Games.order(app.last()) + 1;
            for (Library.Entry e : l.six) if (chosen == 0 && e.here()) chosen = e.n;
            if (last <= 6 && l.of(last).here()) chosen = last;
            if (chosen == 0) chosen = 1;
        }
        redo();
        if (start && hasFocus()) aim(first);
    }
    void choose(int n) { if (n < 1 || n > 6 || n == chosen) return; chosen = n; added = 0; redo(); }
    void added(int n) { choose(n); added = n; redo(); if (hasFocus()) aim("game" + n); }
    Library library() { return lib; }

    // ---- what there is to say of a game ----

    private String say(int id, Object... with) { return with.length == 0 ? getContext().getString(id) : getContext().getString(id, with); }
    private static String number(long n) { return NumberFormat.getIntegerInstance().format(n); }
    private static boolean copying(int n) { return Copying.now != null && Copying.now.game != null && Games.order(Copying.now.game) == n - 1; }

    private String plate(Library.Entry e) {
        if (copying(e.n)) return say(R.string.page_percent, Math.round(100 * Copying.now.part()));
        if (!e.here()) return say(R.string.page_add);
        if (!e.game.complete) return e.game.total > 0 ? say(R.string.page_percent, Math.round(100f * e.game.have / e.game.total)) : say(R.string.page_part_plate);
        if (e.game.old) return say(R.string.page_old_plate);
        return e.goals.isEmpty() ? say(R.string.page_new) : say(R.string.page_of, number(e.earned), number(e.goals.size()));
    }
    private String low(Library.Entry e) {
        if (!e.here()) return say(R.string.page_not_here);
        if (!e.game.complete) return say(R.string.page_part_unknown);
        if (e.game.old) return e.game.needed != null ? say(R.string.page_old_needs, e.game.needed) : "";
        if (e.goals.isEmpty()) return say(R.string.page_new_help);
        if (e.earned == e.goals.size()) return say(R.string.page_all_earned);
        Achievements.Goal g = Library.closest(e);
        if (g == null) return "";
        String goal = number(g.goal), now = number(Math.max(0, g.now));
        switch (g.name) {
            case "level_all": return say(R.string.page_close_level, goal, now);
            case "monster_hunt": return say(R.string.page_close_monsters, goal, now);
            case "treasure_box": return say(R.string.page_close_chests, goal, now);
            case "picture_book": return say(R.string.page_close_book, goal, now);
            case "total_gil": return say(R.string.page_close_gil, goal, now);
            default: return say(R.string.page_close_other, Achievements.text(getContext(), e.goals, g), now);
        }
    }
    private void go(Library.Entry e) {
        if (copying(e.n)) return;
        if (!e.here()) { if (Copying.now == null) app.add(); }
        else if (!e.game.complete) { if (Copying.now == null) app.continueCopy(e.game); }
        else if (e.game.old) app.showOldForOpen(e.game);
        else app.launch(e.game);
    }

    /** What can be done with a game beside opening it. */
    private void menu(Library.Entry e, Games.Game g) {
        Question q = Question.menu(getContext(), g == e.game ? PageArt.number(e.n, false) : null, g.name);
        if (g.complete) q.row(GuideArt.FLAG, say(R.string.page_open), () -> { if (g.old) app.showOldForOpen(g); else app.launch(g); });
        else if (Copying.now == null) q.row(PageArt.FOLDER, say(R.string.page_finish), () -> app.continueCopy(g));
        if (e != null) q.row(PageArt.TROPHY, say(R.string.page_achievements), () -> app.achievements(e.n));
        if (g.complete) {
            q.row(PageArt.HOUSE, say(R.string.page_home), () -> app.pin(g));
            if (Copying.now == null) q.row(PageArt.FOLDER, say(R.string.page_again), app::add);
        }
        q.show();
    }
    private void others(int from) {
        Question q = Question.menu(getContext(), null, say(R.string.page_others_title));
        int left = lib.others.size() - from, to = from + (left > 6 ? 5 : left);
        for (Games.Game g : lib.others.subList(from, to)) {
            int n = Games.order(g.name) + 1;
            q.row(PageArt.FOLDER, g.name, () -> menu(n <= 6 ? lib.of(n) : null, g));
        }
        if (left > 6) q.row(PageArt.GO, say(R.string.page_more), () -> others(to));
        q.show();
    }
    @Override void more(String key) {
        if (lib == null || !key.startsWith("game") && !key.equals("go") && !key.equals("more")) return;
        Library.Entry e = lib.of(key.startsWith("game") ? key.charAt(4) - '0' : chosen);
        if (e.here() && !copying(e.n)) menu(e, e.game);
    }
    @Override void moved(String key) { if (key.startsWith("game")) choose(key.charAt(4) - '0'); }

    // ---- where it all is ----

    private static int squares(float units) { return (int) Math.ceil(units / 5); }
    /** The chart as large as a page, also for the achievements; null: it is being drawn, and again is called then. */
    static Bitmap chart(Page p, Library lib, Runnable again) {
        int[] state = new int[6];
        float part = 0;
        for (Library.Entry e : lib.six) {
            if (copying(e.n)) { state[e.n - 1] = Scene.PART; part = Copying.now.part(); }
            else state[e.n - 1] = !e.here() ? Scene.GONE : !e.game.complete ? Scene.PART : e.finished ? Scene.OPEN : Scene.MIST;
        }
        if (part == 0) for (Library.Entry e : lib.six) if (e.here() && !e.game.complete) part = e.game.total > 0 ? e.game.have / (float) e.game.total : 0.5f;
        boolean route = !lib.empty() || Copying.now != null;
        int mw = squares(p.w), mh = squares(p.h);
        float share = Math.round(part * 20) / 20f;
        return Scene.get("chart" + java.util.Arrays.toString(state) + share + route + mw + "x" + mh, () -> Scene.chart(mw, mh, state, share, route), again);
    }

    @Override void build() {
        boolean none = lib != null && lib.empty() && Copying.now == null;
        int mw = squares(w), down = 5 * Scene.drop(squares(h));
        if (lib != null) {
            Bitmap b = chart(this, lib, again);
            if (b != null) chart = b;
            shadow = Scene.get("shadow", Scene::shadow, again);
        }
        draw(c -> {
            c.drawColor(0xff0f1654);
            if (chart != null) picture(c, chart, 0, 0, 5);
        });
        if (none) empty(mw, down); else if (lib != null) lands(mw, down);
        tabs();
    }
    private void picture(Canvas c, Bitmap b, float x, float y, float size) { at.set(x, y, x + b.getWidth() * size, y + b.getHeight() * size); c.drawBitmap(b, null, at, paint); }

    private void ship(int n, int mw, int down, boolean shade) {
        float x = Scene.landX(n, mw) * 5 - 100, y = (n % 2 == 1 ? 50 : 178) + down;
        draw(c -> {
            if (shade && shadow != null) picture(c, shadow, x - 14, y + 116, 5);
            PageArt.draw(c, PageArt.SKYSHIP, 5, x, y);
        });
    }

    private void empty(int mw, int down) {
        for (int n = 1; n <= 6; n++) {
            float x = Scene.landX(n, mw) * 5, y = (n % 2 == 1 ? 310 : 420) + down;
            String art = PageArt.number(n, true);
            draw(c -> PageArt.draw(c, art, 6, x - 3 * PageArt.width(art), y - 57));
        }
        ship(1, mw, down, false);
        float y = h - 500;
        Words t = words(say(R.string.page_first), XL, true, 690, 168);
        String[] art = { PageArt.PC, PageArt.FOLDER, GuideArt.CHECK }, say = { say(R.string.page_first_1), say(R.string.page_first_2), say(R.string.page_first_3) };
        Words[] steps = alike(M, false, w - 1010 - 60, say);
        draw(c -> {
            window(c, 24, y, w - 48, 352, GOLDEN);
            t.draw(c, 92, y + 106 - t.high() / 2, INK);
            for (int i = 0; i < 3; i++) { float my = y + 78 + i * 88; PageArt.middle(c, art[i], 5, 928, my); steps[i].draw(c, 1010, my - steps[i].high() / 2, INK); }
        });
        button("add", say(R.string.page_add_game), true, 92, y + 194, 560, 104, app::add);
        first = "add";
    }

    private void lands(int mw, int down) {
        String[] say = new String[6];
        for (int n = 1; n <= 6; n++) say[n - 1] = plate(lib.of(n));
        Words[] normal = alike(S, false, 153, say), strong = alike(S, true, 153, say);
        for (int n = 1; n <= 6; n++) {
            int i = n;
            Library.Entry e = lib.of(n);
            float mid = Scene.landX(n, mw) * 5, x = Math.max(24, Math.min(w - 24 - 284, mid - 142)), y = (n % 2 == 1 ? 450 : 566) + down;
            Spot land = spot("land" + n, e.name, mid - 150, y - 300, 300, 290, null, () -> choose(i));
            land.setFocusable(false);
            land.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            boolean gone = !e.here() && !copying(n), part = copying(n) || e.here() && !e.game.complete;
            float share = copying(n) ? Copying.now.part() : part && e.game.total > 0 ? e.game.have / (float) e.game.total : 0;
            Words a = normal[n - 1], b = strong[n - 1];
            String art = PageArt.number(n, gone || part), gold = PageArt.number(n, false);
            float iw = 3 * PageArt.width(art);
            spot("game" + n, e.name + ", " + say[n - 1], x, y, 284, 96, (c, s) -> {
                boolean on = i == chosen;
                window(c, 0, 0, s.w, s.h, on ? CHOSEN : gone ? AWAY : PLAIN);
                Words t = on ? b : a;
                float left = Math.round((s.w - iw - 20 - t.wide) / 2), top = Math.round((s.h - 3 * PageArt.height(art)) / 2);
                PageArt.draw(c, art, 3, left, top);
                if (part && share > 0) PageArt.draw(c, gold, 3, left, top, share);
                t.draw(c, left + iw + 20, (s.h - t.high()) / 2, INK);
            }, () -> { if (isInTouchMode()) choose(i); else go(e); });
            hand("game" + n, 12);
            way("game" + n, FOCUS_LEFT, "game" + Math.max(1, n - 1));
            way("game" + n, FOCUS_RIGHT, "game" + Math.min(6, n + 1));
            way("game" + n, FOCUS_DOWN, "go");
            way("game" + n, FOCUS_UP, lib.others.isEmpty() ? "game" + n : "others");
        }
        if (!lib.others.isEmpty()) {
            Words t = word(say(R.string.page_others, lib.others.size()), S, false, 230);
            spot("others", say(R.string.page_others, lib.others.size()), w - 294, 150, 270, 96, (c, s) -> { window(c, 0, 0, s.w, s.h, s.on() ? CHOSEN : PLAIN); t.draw(c, s.w / 2, (s.h - t.high()) / 2, INK, MIDDLE); }, () -> others(0));
            way("others", FOCUS_DOWN, "game6");
            way("others", FOCUS_LEFT, "game5");
        }
        ship(chosen, mw, down, true);
        first = "game" + chosen;
        boolean deck = app.hasDeck();
        facts(lib.of(chosen), deck ? w - 740 : w - 48);
        if (deck) switches();
    }

    private void facts(Library.Entry e, float wide) {
        float y = h - 396, x = 24 + 4 + wide - 440;
        Copying now = Copying.now;
        boolean mine = copying(e.n) || now != null && now.game != null && Games.order(now.game) > 5, looking = now != null && now.game == null, wait = now != null && (!e.here() || !e.game.complete);
        draw(c -> window(c, 24, y, wide, 248, PLAIN));
        String eye = "", low, go = say(R.string.page_open);
        float room = wide - 44 - 440 - 24;
        long have = 0, total = 0;
        if (mine) {
            eye = say(now.stopping() ? R.string.page_stopping : R.string.page_copying);
            have = now.done;
            total = now.total;
            int m = now.minutes();
            low = m > 0 && !now.stopping() ? getResources().getQuantityString(R.plurals.page_minutes, m, m) : "";
        } else if (looking) { eye = say(R.string.page_looking); low = say(R.string.page_looking_help); }
        else {
            low = low(e);
            if (!e.here()) go = say(R.string.page_add_this);
            else if (!e.game.complete) { eye = say(R.string.page_part); go = say(R.string.page_finish); have = e.game.have; total = e.game.total; if (total > 0) low = ""; }
            else if (e.game.old) eye = say(R.string.page_old);
            else if (added == e.n) eye = say(R.string.page_added);
            else if (e.name.equals(app.last())) eye = say(R.string.page_last);
            if (wait) low = say(R.string.page_other_copy);
        }
        boolean bar = total > 0;
        Words gb = bar ? word(say(R.string.page_gb, have / 1e9, total / 1e9), S, false, room - 348) : null, name = word(e.name, M, true, room);
        float part = bar ? have / (float) total : 0;
        Words over = eye.isEmpty() ? null : word(eye, S, true, room);
        float below = 216 - name.high() - (over == null ? 0 : over.high() + 2);
        if (over != null && !bar && eye.equals(say(R.string.page_last)) && words(low, S, false, room, 999).high() > below) over = null;
        Stack s = new Stack().add(over, GOLD, 0).add(name, INK, 2);
        boolean close = bar && !low.isEmpty() && gb.high() + 47 > below;
        if (close) s.add(word(low, S, false, room), INK, 8);
        else if (bar) s.add(gb.line, 8, (c, tx, ty) -> { trail(c, tx, ty + gb.line / 2 - 6, 320, part, 6); gb.draw(c, tx + 334, ty, INK); });
        if (!close && !low.isEmpty()) s.add(words(low, S, false, room, 224 - s.high), INK, bar ? 0 : 8);
        draw(c -> s.draw(c, 72, y + 124 - s.high / 2));
        Library.Entry it = e;
        if (mine || looking) {
            button("go", say(R.string.page_stop), false, x, y + 72, 408, 104, () -> { if (Copying.now != null) Copying.now.stop(); redo(); }).setEnabled(!now.stopping());
        } else {
            boolean more = e.here() && !(wait && e.goals.isEmpty());
            button("go", go, true, x, more ? y + 24 : y + 72, 408, more ? 96 : 104, () -> go(it)).setEnabled(!wait);
            if (more) button("more", say(R.string.page_more), false, x, y + 132, 408, 92, () -> menu(it, it.game));
        }
        way("go", FOCUS_UP, "game" + chosen);
        way("go", FOCUS_LEFT, "go");
        way("more", FOCUS_LEFT, "more");
    }
    /** A way of small squares, gold as far as it has been walked. */
    static void trail(Canvas c, float x, float y, float wide, float part, float size) {
        int n = (int) (wide / (3 * size));
        for (int i = 0; i < n; i++) field(c, x + i * 3 * size, y, 2 * size, 2 * size, 0, (i + 0.5f) / n <= part ? GOLD : 0xff6476c4);
    }

    private void switches() {
        float x = w - 700, y = h - 396;
        boolean on = app.is(Launcher.PREF_DECK);
        toggle("deck", PageArt.DUO, R.string.page_deck, on ? null : say(R.string.page_deck_short), x, y, on ? 116 : 248, Launcher.PREF_DECK);
        if (on) toggle("guide", GuideArt.SIGN, R.string.page_guide, null, x, y + 132, 116, Launcher.PREF_GUIDE);
        way("deck", FOCUS_UP, "game" + chosen);
        way("deck", FOCUS_LEFT, "go");
        way("guide", FOCUS_LEFT, "more");
    }
    private void toggle(String key, String art, int name, String help, float x, float y, float high, String pref) {
        boolean on = app.is(pref);
        Words is = word(say(on ? R.string.page_on : R.string.page_off), M, on, 160);
        float right = is.wide + (on ? 18 + 4 * PageArt.width(GuideArt.CHECK) : 0), left = 40 + 4 * PageArt.width(art) + 28;
        Words t = word(say(name), M, false, 676 - left - right - 60), more = help == null ? null : words(help, S, false, 676 - 80, 100);
        spot(key, say(name) + ", " + say(on ? R.string.page_on : R.string.page_off), x, y, 676, high, (c, s) -> {
            window(c, 0, 0, s.w, s.h, s.on() || s.isPressed() ? CHOSEN : PLAIN);
            float mid = help == null ? s.h / 2 : 70;
            PageArt.draw(c, art, 4, 40, Math.round(mid - 2 * PageArt.height(art)));
            t.draw(c, left, mid - t.high() / 2, INK);
            is.draw(c, s.w - 40, mid - is.high() / 2, on ? GOLD : DIM, RIGHT);
            if (on) PageArt.draw(c, GuideArt.CHECK, 4, s.w - 40 - right, Math.round(mid - 2 * PageArt.height(GuideArt.CHECK)));
            if (more != null) more.draw(c, 40, 126, INK);
        }, () -> { app.set(pref, !on); redo(); });
    }

    private void tabs() {
        String[] say = { say(R.string.page_saves), say(R.string.page_achievements), say(R.string.steam_title), say(R.string.page_options) }, art = { GuideArt.CHEST, PageArt.TROPHY, PageArt.LIGHT, GuideArt.GEAR };
        Runnable[] to = { app::saves, () -> app.achievements(0), app::steam, app::options };
        float each = (w - 48 - 48) / 4, y = h - 132;
        Words[] t = alike(M, false, each - 130, say);
        String who = Steam.view().account;
        for (int i = 0; i < 4; i++) {
            int k = i, size = i == 2 ? 2 : 3;
            float iw = size * PageArt.width(art[i]);
            spot("tab" + i, i == 2 && who != null ? say(R.string.steam_row_in, who) : say[i], 24 + i * (each + 16), y, each, 104, (c, s) -> {
                window(c, 0, 0, s.w, s.h, s.on() || s.isPressed() ? CHOSEN : PLAIN);
                float left = Math.round((s.w - iw - 24 - t[k].wide) / 2);
                PageArt.draw(c, art[k], size, left, Math.round((s.h - size * PageArt.height(art[k])) / 2));
                t[k].draw(c, left + iw + 24, (s.h - t[k].high()) / 2, INK);
            }, to[i]);
        }
    }
}
