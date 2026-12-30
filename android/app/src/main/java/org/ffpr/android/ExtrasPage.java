package org.ffpr.android;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.DisplayMetrics;
import android.view.View;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The extras, all off until the player turns them on: at the left what there is; at the right how fast fast-forward is and which button does it,
 *  or the packs of each game, or how the games look: what the hand at the left is on. */
final class ExtrasPage extends Page {
    /** DIM, a little lighter: what is said on a button. */
    private static final int SOFTER = Color.rgb(204, 213, 242);

    private final Launcher app;
    private final SharedPreferences prefs;
    /** The button of this one is being chosen (Speed.HELD, TAPPED, SAVE, LOAD or SHOW), -1: none. */
    private int choosing = -1;
    /** What is at the right: what there is to choose for a row, or only what it is for. */
    private static final int SPEEDS = 0, QUICK = 1, PACKS = 2, SHOW = 3, LOOKS = 4, SAVES = 5, TELL = 6, FILTER = 7, FEEL = 8;
    private int side;
    /** What there is at the left, in parts; the button below goes to the next one, and from the last to the first. */
    private static final class Line {
        final int part, side, name, what, tell;
        final String key, pref, art;
        /** pref: its switch, null for one that is only a way to the right. tell: what it is for, 0 with something to choose at the right. */
        Line(int part, String key, String pref, int side, String art, int name, int what, int tell) { this.part = part; this.key = key; this.pref = pref; this.side = side; this.art = art; this.name = name; this.what = what; this.tell = tell; }
    }
    private static final int[] PARTS = { R.string.extras_part_play, R.string.extras_part_field, R.string.extras_part_look, R.string.extras_part_second };
    private static final Line[] LINES = {
        new Line(0, "speed", Speed.PREF_ON, SPEEDS, PageArt.FAST, R.string.extras_speed, R.string.extras_speed_what, 0),
        new Line(0, "quick", Speed.PREF_QUICK, QUICK, PageArt.MARK, R.string.extras_quick, R.string.extras_quick_what, 0),
        new Line(0, "saves", null, SAVES, GuideArt.SHIELD, R.string.extras_saves, R.string.extras_saves_what, 0),
        new Line(0, "wait", Launcher.PREF_WAIT, TELL, GuideArt.GLASS, R.string.extras_wait, R.string.extras_wait_what, R.string.extras_wait_tell),
        new Line(1, "run", Launcher.PREF_RUN, TELL, GuideArt.WORLD, R.string.extras_run, R.string.extras_run_what, R.string.extras_run_tell),
        new Line(1, "show", Speed.PREF_SHOW, SHOW, GuideArt.CHEST, R.string.extras_show, R.string.extras_show_what, 0),
        new Line(1, "words", Launcher.PREF_WORDS, TELL, GuideArt.PERSON, R.string.extras_words, R.string.extras_words_what, R.string.extras_words_tell),
        new Line(3, "map", Launcher.PREF_ONE_MAP, TELL, PageArt.DUO, R.string.extras_map, R.string.extras_map_what, R.string.extras_map_tell),
        new Line(1, "order", Launcher.PREF_ORDER, TELL, PageArt.ORDER, R.string.extras_order, R.string.extras_order_what, R.string.extras_order_tell),
        new Line(2, "logos", Launcher.PREF_LOGOS, TELL, PageArt.PAST, R.string.extras_logos, R.string.extras_logos_what, R.string.extras_logos_tell),
        new Line(2, "looks", null, LOOKS, PageArt.LOOKS, R.string.extras_looks, R.string.extras_looks_what, 0),
        new Line(2, "filter", null, FILTER, PageArt.SCREEN, R.string.extras_filter, R.string.extras_filter_what, 0),
        new Line(2, "packs", null, PACKS, PageArt.FOLDER, R.string.extras_packs, R.string.extras_packs_what, 0),
        new Line(3, "feel", null, FEEL, PageArt.HAND, R.string.extras_feel, R.string.extras_feel_what, 0),
    };
    private static List<Line> part(int n) { List<Line> l = new ArrayList<>(); for (Line i : LINES) if (i.part == n) l.add(i); return l; }
    private int part;
    /** The row that the hand was on last: it says what is at the right, and there the hand goes back to it. */
    private Line row = LINES[0];
    /** What the hand goes back from. */
    private final List<String> edge = new ArrayList<>();
    private void back(String key) { edge.add(key); way(key, View.FOCUS_LEFT, row.key); }
    /** The packs: of which game (1 to 6), from which one on, and what became of them the last time. */
    private int game, from;
    private final List<List<String>> have = new ArrayList<>();
    private final Games.Game[] games = new Games.Game[6];
    private Map<String, Packs.Result> last = new HashMap<>();

    private static final int[] COLOURS = { R.string.look_as_game, R.string.look_graphite, R.string.look_wine, R.string.look_forest, R.string.look_violet, R.string.look_copper };
    private static final int[] FEELS = { R.string.page_off, R.string.feel_vibration, R.string.feel_both };
    private static final int[] FILTERS = { R.string.page_off, R.string.filter_tv, R.string.filter_lcd };
    private final Paint paint = new Paint();
    private final RectF to = new RectF();

    /** The games with which one of the extras did not work the last time, by its name in extras.txt. */
    private final Map<String, List<String>> lacks = new HashMap<>();

    ExtrasPage(Launcher app) {
        super(app);
        this.app = app;
        prefs = app.prefs();
        paint.setFilterBitmap(false);
        first = "speed";
        for (int i = 0; i < 6; i++) {
            for (String s : Packs.lacks(Games.userDir(app, Games.KNOWN[i]))) lacks.computeIfAbsent(s, k -> new ArrayList<>()).add(NUMBERS[i]);
            games[i] = Games.find(app, Games.KNOWN[i]);
            have.add(games[i] == null ? new ArrayList<>() : Packs.in(games[i].dir, games[i].name));
            if (!have.get(i).isEmpty() && (game == 0 || Games.KNOWN[i].equals(app.last()))) game = i + 1;
        }
        look();
    }
    private void look() { from = 0; if (game > 0) last = Packs.read(new File(Games.userDir(app, Games.KNOWN[game - 1]), "packs.txt")); }
    private String say(int id, Object... with) { return with.length == 0 ? getContext().getString(id) : getContext().getString(id, with); }

    @Override boolean back() {
        if (choosing >= 0) { chosen(); return true; }
        app.options("list0");
        return true;
    }
    /** What is at the right goes with the hand, or with the finger. */
    @Override void moved(String key) { for (Line l : LINES) if (l.key.equals(key)) on(l); }
    private void on(Line l) {
        boolean other = side != l.side || l.side == TELL && row != l || choosing >= 0;
        row = l;
        side = l.side;
        choosing = -1;
        if (other) redo(); else for (String k : edge) way(k, View.FOCUS_LEFT, row.key);
    }
    private void chosen() {
        String to = "button" + choosing;
        choosing = -1;
        redo();
        aim(to);
    }

    @Override void build() {
        draw(c -> c.drawColor(Color.BLACK));
        header(say(R.string.page_extras), null, 0, say(R.string.extras_when), true);
        draw(c -> window(c, 24, 140, 856, h - 164, PLAIN));
        edge.clear();
        String[] name = new String[LINES.length], what = new String[LINES.length];
        int most = 0;
        for (int i = 0; i < PARTS.length; i++) most = Math.max(most, part(i).size());
        for (int i = 0; i < LINES.length; i++) {
            List<String> l = LINES[i].side == LOOKS ? null : lacks.get(LINES[i].key.equals("saves") ? "autosave" : LINES[i].key);      // (two things in one row: at the right it says which)
            name[i] = say(LINES[i].name);
            what[i] = l != null ? l.size() > 3 ? say(R.string.extras_lacks_all) : say(R.string.extras_lacks, String.join(", ", l)) : say(LINES[i].side == PACKS && game == 0 ? R.string.extras_packs_none : LINES[i].what);
        }
        Words head = word(say(PARTS[part]), S, false, 600), of = word((part + 1) + "/" + PARTS.length, S, false, 120);
        draw(c -> { head.draw(c, 72, 160, DIM); of.draw(c, 832, 160, DIM, RIGHT); });
        List<Line> here = part(part);
        float top = 160 + head.high() + 10, all = h - 48 - top, least = (all - most * 14) / (most + 1), each = (all - here.size() * 14) / (here.size() + 1);
        Words[] t = alike(M, true, 604 - 24 - 190, name), more = alike(S, false, 604, least - 8 - t[0].high() - 4, what);
        for (int i = 0, n = 0; i < LINES.length; i++) {
            Line l = LINES[i];
            if (l.part != part) continue;
            boolean on = l.pref != null && app.is(l.pref);
            String is = null;
            Runnable does = () -> { on(l); app.set(l.pref, !app.is(l.pref)); redo(); };
            if (l.side == LOOKS) {
                on = Looks.index(prefs.getString(Looks.PREF_LOOK, "")) > 0 || app.is(Looks.PREF_BUTTONS) || app.is(Launcher.PREF_PORTRAITS);
                does = () -> { on(l); aim("look" + Looks.index(prefs.getString(Looks.PREF_LOOK, ""))); };
            } else if (l.side == FEEL) {
                on = Feel.level(prefs) > Feel.OFF;
                does = () -> { on(l); aim("feel" + Feel.level(prefs)); };
            } else if (l.side == FILTER) {
                on = Filters.index(prefs.getString(Filters.PREF_FILTER, "")) > 0;
                does = () -> { on(l); aim("filter" + Filters.index(prefs.getString(Filters.PREF_FILTER, ""))); };
            } else if (l.pref == null) {
                int count = 0;
                if (l.side == SAVES) { for (String k : KEPT) if (app.is(k)) count++; }
                else for (int g = 0; g < 6; g++) for (String k : have.get(g)) if (Packs.on(prefs, Games.KNOWN[g]).contains(k)) count++;
                on = count > 0;
                is = String.valueOf(count);
                does = () -> { on(l); if (l.side == SAVES) aim("kept0"); else if (game > 0) aim("game" + game); };
            }
            extra(l.key, on, is != null ? is : say(on ? R.string.page_on : R.string.page_off), l.art, name[i], what[i], t[i], more[i], top + n++ * (each + 14), each, does);
        }
        button("more", say(R.string.page_more), false, 72, h - 48 - each, 760, each, () -> {
            part = (part + 1) % PARTS.length;
            row = part(part).get(0);
            side = row.side;
            first = row.key;
            choosing = -1;
            redo();
            aim(first);
        });
        float x = 896, wide = w - 24 - x;
        draw(c -> window(c, x, 140, wide, h - 164, PLAIN));
        if (choosing >= 0) { buttons(); return; }
        if (side == PACKS) { packs(); return; }
        if (side == QUICK) { quick(); return; }
        if (side == SHOW) { show(); return; }
        if (side == LOOKS) { looks(); return; }
        if (side == FILTER) { filter(); return; }
        if (side == FEEL) { feel(); return; }
        if (side == SAVES) { kept(); return; }
        if (side == TELL) { tell(); return; }
        float step = 190 + (h - 1080) / 4;
        speeds(Speed.HELD, R.string.extras_held, 180);
        speeds(Speed.TAPPED, R.string.extras_tapped, 180 + step);
        speeds(Speed.BATTLE, R.string.extras_battle, 180 + 2 * step);
        speeds(Speed.AUTO, R.string.extras_auto, 180 + 3 * step);
        Words not = words(say(R.string.extras_not), S, false, w - 72 - 944, h - 48 - (180 + 3 * step + 170));
        draw(c -> not.draw(c, 944, h - 52 - not.high(), DIM));
    }

    /** What a row is for, where there is nothing more to choose. */
    private void tell() {
        float x = 944, wide = w - 72 - x;
        Line l = row;
        Words name = words(say(l.name), M, true, wide, 200), text = words(say(l.tell), S, false, wide, 480);
        float top = 140 + (h - 164 - 150 - 32 - name.high() - 16 - text.high()) / 2;
        draw(c -> {
            PageArt.middle(c, l.art, 9, x + wide / 2, top + 75);
            name.draw(c, x + wide / 2, top + 182, INK, MIDDLE);
            text.draw(c, x + wide / 2, top + 198 + name.high(), SOFTER, MIDDLE);
        });
    }

    /** One of the extras, and how it is. */
    private void extra(String key, boolean on, String is, String art, String name, String what, Words t, Words more, float y, float each, Runnable does) {
        Words state = word(is, S, on, 150);
        spot(key, name + ", " + is + ". " + what, 72, y, 760, each, (c, s) -> {
            button(c, s, false);
            PageArt.middle(c, art, 4, 64, s.h / 2);
            float top = (s.h - t.high() - 4 - more.high()) / 2, tick = on ? 14 + 3 * PageArt.width(GuideArt.TICK) : 0, wide = tick + state.wide + 40, left = s.w - 24 - wide, tall = Math.max(t.high(), state.high()), at = top + (t.high() - tall) / 2;
            t.draw(c, 132, top, INK);
            more.draw(c, 132, top + t.high() + 4, SOFTER);
            field(c, left, at, wide, tall, 12, on ? GOLD : SOFT);
            if (on) PageArt.draw(c, GuideArt.TICK, 3, Math.round(left + 20), Math.round(at + (tall - 3 * PageArt.height(GuideArt.TICK)) / 2));
            state.draw(c, left + 20 + tick, at + (tall - state.high()) / 2, on ? DARK : INK);
        }, does);
    }

    private static final String[] KEPT = { Launcher.PREF_COPIES, Launcher.PREF_AUTOSAVE };
    private void kept() {
        float x = 944, wide = w - 72 - x, each = (h - 48 - 180) / 2;
        String[] name = { say(R.string.extras_copies), say(R.string.extras_left) }, how = { say(R.string.extras_copies_how), say(R.string.extras_left_how) };
        Words[] t = alike(M, true, wide - 24 - 48 - 190, name), more = alike(wide, each - 120 - 16 - 24, how);
        for (int i = 0; i < KEPT.length; i++) {
            String p = KEPT[i];
            boolean on = app.is(p);
            Words title = t[i], text = more[i], state = word(say(on ? R.string.page_on : R.string.page_off), S, on, 150);
            float y = 180 + i * each;
            spot("kept" + i, name[i] + ", " + say(on ? R.string.page_on : R.string.page_off) + ". " + how[i], x, y, wide, 120, (c, s) -> {
                button(c, s, false);
                float tick = on ? 14 + 3 * PageArt.width(GuideArt.TICK) : 0, all = tick + state.wide + 40, left = s.w - 24 - all, tall = Math.max(title.high(), state.high()), at = (s.h - tall) / 2;
                title.draw(c, 24, (s.h - title.high()) / 2, INK);
                field(c, left, at, all, tall, 12, on ? GOLD : SOFT);
                if (on) PageArt.draw(c, GuideArt.TICK, 3, Math.round(left + 20), Math.round(at + (tall - 3 * PageArt.height(GuideArt.TICK)) / 2));
                state.draw(c, left + 20 + tick, at + (tall - state.high()) / 2, on ? DARK : INK);
            }, () -> { app.set(p, !on); redo(); });
            back("kept" + i);
            draw(c -> text.draw(c, x, y + 136, SOFTER));
        }
        way("saves", View.FOCUS_RIGHT, "kept0");
    }
    private Words[] alike(float wide, float high, String... text) {
        Words[] all = new Words[text.length];
        for (int i = 0; i < all.length; i++) all[i] = words(text[i], S, false, wide, high);
        return all;
    }

    private static final int ROWS = 5;
    private static final String[] NUMBERS = { "I", "II", "III", "IV", "V", "VI" };
    /** The games that have packs, and those of one of them. */
    private void packs() {
        float x = 944, wide = w - 72 - x, each = (wide - 5 * 12) / 6, high = 124;
        Words title = word(say(R.string.extras_packs_of), S, false, wide);
        draw(c -> title.draw(c, x, 230 - title.high(), DIM));
        for (int i = 0; i < 6; i++) {
            int n = i + 1;
            boolean open = n == game;
            Words l = word(NUMBERS[i], S, open, each);
            spot("game" + n, Games.KNOWN[i] + (open ? ", " + say(R.string.page_on) : ""), x + i * (each + 12), 238, each, 96, (c, s) -> {
                button(c, s, open);
                l.draw(c, 30, (s.h - l.high()) / 2, open ? DARK : s.isEnabled() ? INK : DIM);      // (between the finger of the hand on this one and the hand on the next)
            }, () -> { game = n; look(); redo(); }).setEnabled(!have.get(i).isEmpty());
        }
        int before = 0;
        for (int i = 1; i <= 6; i++) if (!have.get(i - 1).isEmpty()) { if (before == 0) back("game" + i); else way("game" + i, View.FOCUS_LEFT, "game" + before); before = i; }
        if (game == 0) {
            Words none = words(say(R.string.extras_packs_how), M, false, wide, 500);
            draw(c -> none.draw(c, x, 390, INK));
            return;
        }
        way("packs", View.FOCUS_RIGHT, "game" + game);
        List<String> all = have.get(game - 1);
        String of = Games.KNOWN[game - 1];
        Set<String> on = Packs.on(prefs, of);
        int rows = all.size() <= ROWS ? all.size() : Math.min(ROWS - 1, all.size() - from);
        for (int i = 0; i < rows; i++) {
            String name = all.get(from + i), said = said(last.get(name), on.contains(name));
            boolean is = on.contains(name);
            Words t = word(name, S, true, wide - 48 - 170), more = said == null ? null : word(said, S, false, wide - 48), state = word(say(is ? R.string.page_on : R.string.page_off), S, is, 150);
            spot("pack" + i, name + ", " + say(is ? R.string.page_on : R.string.page_off) + (said == null ? "" : ". " + said), x, 358 + i * (high + 12), wide, high, (c, s) -> {
                button(c, s, false);
                float top = more == null ? (s.h - t.high()) / 2 : (s.h - t.high() - 4 - more.high()) / 2, tick = is ? 14 + 3 * PageArt.width(GuideArt.TICK) : 0, w = tick + state.wide + 40, left = s.w - 24 - w, tall = Math.max(t.high(), state.high()), at = top + (t.high() - tall) / 2;
                t.draw(c, 24, top, INK);
                if (more != null) more.draw(c, 24, top + t.high() + 4, SOFTER);
                field(c, left, at, w, tall, 12, is ? GOLD : SOFT);
                if (is) PageArt.draw(c, GuideArt.TICK, 3, Math.round(left + 20), Math.round(at + (tall - 3 * PageArt.height(GuideArt.TICK)) / 2));
                state.draw(c, left + 20 + tick, at + (tall - state.high()) / 2, is ? DARK : INK);
            }, () -> { Packs.set(prefs, of, name, !is); redo(); });
            back("pack" + i);
        }
        if (all.size() > ROWS) button("next", say(R.string.page_more), false, x, 358 + (ROWS - 1) * (high + 12), wide, 100, () -> { from = from + ROWS - 1 < all.size() ? from + ROWS - 1 : 0; redo(); });
    }
    /** "12 taken, 40 the same, 1 refused: older scene"; null for one that is off. */
    private String said(Packs.Result r, boolean on) {
        if (!on) return null;
        if (r == null || r.same + r.taken + r.refused == 0) return say(R.string.extras_pack_new);
        String s = say(R.string.extras_pack_is, r.taken, r.same);
        if (r.refused == 0) return s;
        int why;
        switch (r.why) {
        case "script": why = R.string.extras_no_script; break;
        case "map": why = R.string.extras_no_map; break;
        case "table": why = R.string.extras_no_table; break;
        case "size": why = R.string.extras_no_size; break;
        case "broken": why = R.string.extras_no_file; break;
        default: why = R.string.extras_no_kind;
        }
        return s + ", " + say(R.string.extras_pack_no, r.refused, say(why));
    }

    /** An example, the colours, and what is on or off. */
    private void looks() {
        float x = 944, wide = w - 72 - x;
        String now = prefs.getString(Looks.PREF_LOOK, "");
        Looks.Picture p = Looks.example(now, app.is(Looks.PREF_BUTTONS));
        Bitmap b = Bitmap.createBitmap(p.px, p.w, p.h, Bitmap.Config.ARGB_8888);
        List<String> no = lacks.get("looks"), none = lacks.get("portraits");
        String says = none == null ? say(R.string.extras_looks_where) : say(R.string.extras_portraits_not, String.join(", ", none));
        Words where = words(no == null ? says : say(R.string.extras_looks_not, String.join(", ", no)) + "\n" + says, S, false, wide, 240);
        int k = Math.max(1, (int) Math.min(wide / p.w, (h - 740 - where.high()) / p.h));
        float y = 188 + k * p.h + 6, each = (wide - 2 * 16) / 3;
        draw(c -> { to.set(x, 188, x + k * p.w, 188 + k * p.h); c.drawBitmap(b, null, to, paint); });
        Words t = word(say(R.string.extras_looks_windows), S, false, wide);
        draw(c -> t.draw(c, x, y + 50 - t.high(), DIM));
        for (int i = 0; i < COLOURS.length; i++) {
            String id = Looks.IDS[i];
            pick("look" + i, say(R.string.extras_looks_windows) + ": " + say(COLOURS[i]), say(COLOURS[i]), i == Looks.index(now), x + i % 3 * (each + 16), y + 58 + i / 3 * 108, each, () -> { prefs.edit().putString(Looks.PREF_LOOK, id).apply(); redo(); });
        }
        String[] pref = { Looks.PREF_BUTTONS, Launcher.PREF_PORTRAITS };
        int[] name = { R.string.extras_looks_buttons, R.string.extras_looks_portraits };
        for (int i = 0; i < 2; i++) {
            String of = pref[i], is = say(app.is(of) ? R.string.page_on : R.string.page_off);
            boolean on = app.is(of);
            Words n = word(say(name[i]), S, true, wide - 48 - 170), state = word(is, S, on, 150);
            spot("own" + i, say(name[i]) + ", " + is, x, y + 282 + i * 108, wide, 96, (c, s) -> {
                button(c, s, false);
                float tick = on ? 14 + 3 * PageArt.width(GuideArt.TICK) : 0, wd = tick + state.wide + 40, left = s.w - 24 - wd, top = (s.h - state.high()) / 2;
                n.draw(c, 24, (s.h - n.high()) / 2, INK);
                field(c, left, top, wd, state.high(), 12, on ? GOLD : SOFT);
                if (on) PageArt.draw(c, GuideArt.TICK, 3, Math.round(left + 20), Math.round(top + (state.high() - 3 * PageArt.height(GuideArt.TICK)) / 2));
                state.draw(c, left + 20 + tick, top, on ? DARK : INK);
            }, () -> { app.set(of, !on); redo(); });
        }
        for (String s : new String[] { "look0", "look3", "own0", "own1" }) back(s);
        way("looks", View.FOCUS_RIGHT, "look" + Looks.index(now));
        draw(c -> where.draw(c, x, h - 48 - where.high(), DIM));
    }

    private void feel() {
        float x = 944, wide = w - 72 - x;
        int now = Feel.level(prefs);
        for (int i = 0; i < FEELS.length; i++) {
            int level = i;
            pick("feel" + i, say(R.string.extras_feel) + ": " + say(FEELS[i]), say(FEELS[i]), i == now, x, 188 + i * 108, wide, () -> { prefs.edit().putInt(Feel.PREF_FEEL, level).apply(); redo(); });
            back("feel" + i);
        }
        way("feel", View.FOCUS_RIGHT, "feel" + now);
        Words t = words(say(R.string.extras_feel_tell), S, false, wide, h - 48 - 544);
        draw(c -> t.draw(c, x, 544, SOFTER));
    }
    /** An example, pixel for pixel as on the screen, and which filter. */
    private void filter() {
        float x = 944, wide = w - 72 - x, high = 420, each = (wide - 16 * (FILTERS.length - 1)) / FILTERS.length;
        int now = Filters.index(prefs.getString(Filters.PREF_FILTER, ""));
        // The low resolution: the game draws a smaller picture, with the filter on it, and the screen makes it larger.
        DisplayMetrics screen = new DisplayMetrics();
        app.getWindowManager().getDefaultDisplay().getRealMetrics(screen);
        int across = Math.max(screen.widthPixels, screen.heightPixels), down = Math.min(screen.widthPixels, screen.heightPixels);
        boolean low = across > GameActivity.RENDER_MAX && app.is(Launcher.PREF_LOW_RES);
        int rows = Filters.rows(low ? GameActivity.lowHeight(across, down) : down);
        float k = low ? scale() * GameActivity.RENDER_MAX / across : scale();
        Bitmap b = example(wide, high, k);
        int[] px = new int[b.getWidth() * b.getHeight()];
        b.getPixels(px, 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight());
        b.setPixels(Filters.on(Filters.IDS[now], px, b.getWidth(), rows), 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight());
        draw(c -> { to.set(x, 188, x + b.getWidth() / k, 188 + b.getHeight() / k); paint.setFilterBitmap(low); c.drawBitmap(b, null, to, paint); paint.setFilterBitmap(false); });
        for (int i = 0; i < FILTERS.length; i++) {
            String id = Filters.IDS[i];
            pick("filter" + i, say(R.string.extras_filter) + ": " + say(FILTERS[i]), say(FILTERS[i]), i == now, x + i * (each + 16), 188 + high + 24, each, () -> { prefs.edit().putString(Filters.PREF_FILTER, id).apply(); redo(); });
        }
        back("filter0");
        way("filter", View.FOCUS_RIGHT, "filter" + now);
        float y = 188 + high + 24 + 96 + 32;
        Words t = words(say(R.string.extras_filter_tell), S, false, wide, h - 48 - y);
        draw(c -> t.draw(c, x, y, SOFTER));
    }
    /** A coast, a town and a window: drawings of our own, as large as the art of the games. */
    private Bitmap example(float wide, float high, float k) {
        Bitmap b = Bitmap.createBitmap(Math.round(wide * k), Math.round(high * k), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.scale(k, k);
        c.drawColor(Color.rgb(58, 132, 70));
        Paint p = new Paint();
        for (int y = 0; y < high; y += 6) for (int x = 0; x < wide; x += 6) {
            boolean sea = x < 270 + 6 * Math.round(4 * Math.sin(y / 40.0));
            if (!sea && (x / 6 * 7 + y / 6 * 13) % 11 > 1) continue;
            p.setColor(sea ? (x / 6 + y / 6 * 5) % 13 < 3 ? Color.rgb(92, 156, 226) : Color.rgb(38, 84, 176) : Color.rgb(86, 164, 84));
            c.drawRect(x, y, x + 6, y + 6, p);
        }
        PageArt.draw(c, GuideArt.SHIP, 6, 36, 72);
        PageArt.draw(c, GuideArt.CASTLE, 6, 402, 36);
        PageArt.draw(c, GuideArt.TOWN, 6, 642, 60);
        PageArt.draw(c, GuideArt.TREE, 6, 804, 36);
        PageArt.draw(c, GuideArt.TREE, 6, 828, 114);
        Looks.Picture window = Looks.example(prefs.getString(Looks.PREF_LOOK, ""), app.is(Looks.PREF_BUTTONS));
        to.set(24, high - 24 - 3 * window.h, 24 + 3 * window.w, high - 24);
        c.drawBitmap(Bitmap.createBitmap(window.px, window.w, window.h, Bitmap.Config.ARGB_8888), null, to, paint);
        return b;
    }

    /** How many times as fast; the first two have a button as well. Nothing to choose while fast-forward is off. */
    private void speeds(int which, int name, float y) {
        boolean able = app.is(Speed.PREF_ON), button = which == Speed.HELD || which == Speed.TAPPED;
        float[] f = Speed.choices(which);
        float x = 944, own = button ? 236 : 0, each = (w - 72 - x - (button ? own + 16 : 0) - 16 * (f.length - 1)) / f.length, now = Speed.times(prefs, which);
        Words t = word(say(name), S, false, w - 72 - x);
        draw(c -> t.draw(c, x, y + 50 - t.high(), DIM));
        if (button) {
            key(which, say(name), x, y + 58, own, able);
        }
        if (!button) back("speed" + which + 0);
        for (int i = 0; i < f.length; i++) {
            float times = f[i];
            pick("speed" + which + i, say(name) + ": " + Speed.say(times), Speed.say(times), times == now, x + (button ? own + 16 : 0) + i * (each + 16), y + 58, each, () -> { Speed.choose(prefs, which, times); redo(); }).setEnabled(able);
        }
    }
    /** The button of something: pressing it shows all that there are. */
    private void key(int which, String what, float x, float y, float wide, boolean able) {
        String is = named(Speed.button(prefs, which));
        Words b = word(is, S, false, wide - 24);
        spot("button" + which, say(R.string.extras_button) + ", " + what + ": " + is, x, y, wide, 96, (c, s) -> {
            button(c, s, false);
            if (!s.on() && s.isEnabled()) frame(c, 0, 0, s.w, s.h, 3, LINE, 12);
            b.draw(c, s.w / 2, (s.h - b.high()) / 2, s.isEnabled() ? INK : DIM, MIDDLE);
        }, () -> { choosing = which; redo(); aim("pick" + place(which)); }).setEnabled(able);
        back("button" + which);
    }
    private void quick() {
        float x = 944, wide = w - 72 - x;
        int[] name = { R.string.extras_quick_save, R.string.extras_quick_load };
        for (int i = 0; i < 2; i++) {
            float y = 180 + i * 190;
            Words t = word(say(name[i]), S, false, wide);
            draw(c -> t.draw(c, x, y + 50 - t.high(), DIM));
            key(Speed.SAVE + i, say(name[i]), x, y + 58, 444, app.is(Speed.PREF_QUICK));
        }
        way("quick", View.FOCUS_RIGHT, "button" + Speed.SAVE);
        Words t = words(say(R.string.extras_quick_how), S, false, wide, h - 48 - 590);
        draw(c -> t.draw(c, x, 590, SOFTER));
    }
    private void show() {
        float x = 944, wide = w - 72 - x, each = (wide - 16) / 2;
        boolean able = app.is(Speed.PREF_SHOW), on = prefs.getBoolean(Speed.PREF_PASSAGES, false);
        Words held = word(say(R.string.extras_held), S, false, wide), hidden = word(say(R.string.extras_passages), S, false, wide);
        draw(c -> { held.draw(c, x, 230 - held.high(), DIM); hidden.draw(c, x, 420 - hidden.high(), DIM); });
        key(Speed.SHOW, say(R.string.extras_held), x, 238, 444, able);
        for (int i = 0; i < 2; i++) {
            boolean is = i == 1;
            pick("passages" + i, say(R.string.extras_passages) + ": " + say(is ? R.string.page_on : R.string.page_off), say(is ? R.string.page_on : R.string.page_off), is == on, x + i * (each + 16), 428, each, () -> { app.set(Speed.PREF_PASSAGES, is); redo(); }).setEnabled(able);
        }
        back("passages0");
        if (able) way("show", View.FOCUS_RIGHT, "button" + Speed.SHOW);
        Words t = words(say(R.string.extras_show_how), S, false, wide, h - 48 - 590);
        draw(c -> t.draw(c, x, 590, SOFTER));
    }
    /** One of several, of which one is chosen. */
    private Spot pick(String key, String name, String text, boolean chosen, float x, float y, float wide, Runnable does) {
        float tick = chosen ? 12 + 3 * PageArt.width(GuideArt.TICK) : 0;
        Words l = word(text, S, chosen, wide - 16 - tick);
        return spot(key, name + (chosen ? ", " + say(R.string.page_on) : ""), x, y, wide, 96, (c, s) -> {
            boolean gold = chosen && s.isEnabled();
            button(c, s, gold);
            float left = (s.w - tick - l.wide) / 2;
            if (chosen) PageArt.draw(c, GuideArt.TICK, 3, Math.round(left), Math.round((s.h - 3 * PageArt.height(GuideArt.TICK)) / 2));
            l.draw(c, left + tick, (s.h - l.high()) / 2, gold ? DARK : s.isEnabled() ? INK : DIM);
        }, does);
    }

    private String named(int button) { return button == 0 ? say(R.string.extras_no_button) : Speed.name(button); }
    private int place(int which) { int at = 0; for (int b : Speed.BUTTONS) if (b == Speed.button(prefs, which)) return at; else if (Speed.can(which, b)) at++; return 0; }
    private void buttons() {
        float x = 944, each = (w - 72 - x - 16) / 2;      // (two beside each other: the hand on the right one leaves the words of the left one free)
        int now = place(choosing), which = choosing;
        boolean fast = which < Speed.SAVE;
        List<Integer> may = new ArrayList<>();
        for (int b : Speed.BUTTONS) if (Speed.can(which, b)) may.add(b);
        Words t = word(say(which == Speed.HELD ? R.string.extras_which_held : which == Speed.TAPPED ? R.string.extras_which_tapped : which == Speed.SAVE ? R.string.extras_quick_save : which == Speed.LOAD ? R.string.extras_quick_load : R.string.extras_held), S, false, w - 72 - x);
        draw(c -> t.draw(c, x, 230 - t.high(), DIM));
        for (int i = 0; i < may.size(); i++) {
            int b = may.get(i);
            pick("pick" + i, named(b), named(b), i == now, x + i % 2 * (each + 16), 238 + i / 2 * 108, each, () -> { Speed.give(prefs, which, b); chosen(); });
        }
        for (int i = 0; i < may.size(); i += 2) back("pick" + i);
        Words more = words(say(fast ? R.string.extras_buttons_what : R.string.extras_buttons_quick), S, false, w - 72 - x, h - 48 - 886);
        draw(c -> more.draw(c, x, h - 48 - more.high(), DIM));
    }
}
