package org.ffpr.android;

import android.content.SharedPreferences;
import android.graphics.Color;
import android.view.View;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The extras, all off until the player turns them on: at the left what there is; at the right how fast fast-forward is and which button does it,
 *  or, with the hand on the last one, the packs of each game. */
final class ExtrasPage extends Page {
    /** DIM, a little lighter: what is said on a button. */
    private static final int SOFTER = Color.rgb(204, 213, 242);

    private final Launcher app;
    private final SharedPreferences prefs;
    /** The button of this one is being chosen (Speed.HELD, TAPPED, SAVE or LOAD), -1: none. */
    private int choosing = -1;
    /** What is at the right. */
    private static final int SPEEDS = 0, QUICK = 1, PACKS = 2, SAVES = 3;
    private int side;
    /** The packs: of which game (1 to 6), from which one on, and what became of them the last time. */
    private int game, from;
    private final List<List<String>> have = new ArrayList<>();
    private final Games.Game[] games = new Games.Game[6];
    private Map<String, Packs.Result> last = new HashMap<>();

    /** The games with which one of the extras did not work the last time, by its name in extras.txt. */
    private final Map<String, List<String>> lacks = new HashMap<>();

    ExtrasPage(Launcher app) {
        super(app);
        this.app = app;
        prefs = app.prefs();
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
    @Override void moved(String key) { if (key.equals("speed") || key.equals("logos") || key.equals("run") || key.equals("quick") || key.equals("saves") || key.equals("packs")) side(key.equals("packs") ? PACKS : key.equals("saves") ? SAVES : key.equals("quick") ? QUICK : SPEEDS); }
    private void side(int s) { if (side != s || choosing >= 0) { side = s; choosing = -1; redo(); } }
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
        float each = (h - 164 - 96 - 5 * 14) / 6;
        String[] key = { "speed", "logos", "run", "quick" }, pref = { Speed.PREF_ON, Launcher.PREF_LOGOS, Launcher.PREF_RUN, Speed.PREF_QUICK }, art = { PageArt.FAST, PageArt.PAST, GuideArt.WORLD, PageArt.MARK, PageArt.FOLDER, GuideArt.CHEST },
                name = { say(R.string.extras_speed), say(R.string.extras_logos), say(R.string.extras_run), say(R.string.extras_quick), say(R.string.extras_packs), say(R.string.extras_saves) },
                what = { say(R.string.extras_speed_what), say(R.string.extras_logos_what), say(R.string.extras_run_what), say(R.string.extras_quick_what), say(game == 0 ? R.string.extras_packs_none : R.string.extras_packs_what), say(R.string.extras_saves_what) };
        for (int i = 0; i < 5; i++) { List<String> l = lacks.get(i < 4 ? key[i] : "packs"); if (l != null) what[i] = l.size() > 3 ? say(R.string.extras_lacks_all) : say(R.string.extras_lacks, String.join(", ", l)); }
        Words[] t = alike(M, true, 604 - 24 - 190, name), more = alike(S, false, 604, each - 16 - t[0].high() - 4, what);
        for (int i = 0; i < 4; i++) {
            int to = i == 3 ? QUICK : SPEEDS;
            String p = pref[i];
            extra(key[i], app.is(p), app.is(p) ? say(R.string.page_on) : say(R.string.page_off), art[i], name[i], what[i], t[i], more[i], 188 + i * (each + 14), each, () -> { side(to); app.set(p, !app.is(p)); redo(); });
        }
        int on = 0;
        for (int i = 0; i < 6; i++) for (String p : have.get(i)) if (Packs.on(prefs, Games.KNOWN[i]).contains(p)) on++;
        extra("packs", on > 0, String.valueOf(on), art[4], name[4], what[4], t[4], more[4], 188 + 5 * (each + 14), each, () -> { side(PACKS); if (game > 0) aim("game" + game); });
        int kept = 0;
        for (String p : KEPT) if (app.is(p)) kept++;
        extra("saves", kept > 0, String.valueOf(kept), art[5], name[5], what[5], t[5], more[5], 188 + 4 * (each + 14), each, () -> { side(SAVES); aim("kept0"); });
        float x = 896, wide = w - 24 - x;
        draw(c -> window(c, x, 140, wide, h - 164, PLAIN));
        if (choosing >= 0) { buttons(); return; }
        if (side == PACKS) { packs(); return; }
        if (side == QUICK) { quick(); return; }
        if (side == SAVES) { kept(); return; }
        float step = 190 + (h - 1080) / 4;
        speeds(Speed.HELD, R.string.extras_held, 180);
        speeds(Speed.TAPPED, R.string.extras_tapped, 180 + step);
        speeds(Speed.BATTLE, R.string.extras_battle, 180 + 2 * step);
        speeds(Speed.AUTO, R.string.extras_auto, 180 + 3 * step);
        Words not = words(say(R.string.extras_not), S, false, w - 72 - 944, h - 48 - (180 + 3 * step + 170));
        draw(c -> not.draw(c, 944, h - 52 - not.high(), DIM));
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
            way("kept" + i, View.FOCUS_LEFT, "saves");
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
        for (int i = 5; i >= 0; i--) if (!have.get(i).isEmpty()) { for (int k = i + 1; k < 6; k++) way("game" + (k + 1), View.FOCUS_LEFT, "game" + (i + 1)); way("game" + (i + 1), View.FOCUS_LEFT, "packs"); }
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
            way("pack" + i, View.FOCUS_LEFT, "packs");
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

    /** How many times as fast; the first two have a button as well. Nothing to choose while fast-forward is off. */
    private void speeds(int which, int name, float y) {
        boolean able = app.is(Speed.PREF_ON), button = which == Speed.HELD || which == Speed.TAPPED;
        float[] f = Speed.choices(which);
        float x = 944, own = button ? 236 : 0, each = (w - 72 - x - (button ? own + 16 : 0) - 16 * (f.length - 1)) / f.length, now = Speed.times(prefs, which);
        Words t = word(say(name), S, false, w - 72 - x);
        draw(c -> t.draw(c, x, y + 50 - t.high(), DIM));
        if (button) {
            key(which, say(name), x, y + 58, own, able, "speed");
        }
        if (!button) way("speed" + which + 0, View.FOCUS_LEFT, "speed");
        for (int i = 0; i < f.length; i++) {
            float times = f[i];
            pick("speed" + which + i, say(name) + ": " + Speed.say(times), Speed.say(times), times == now, x + (button ? own + 16 : 0) + i * (each + 16), y + 58, each, () -> { Speed.choose(prefs, which, times); redo(); }).setEnabled(able);
        }
    }
    /** The button of something: pressing it shows all that there are. */
    private void key(int which, String what, float x, float y, float wide, boolean able, String back) {
        String is = named(Speed.button(prefs, which));
        Words b = word(is, S, false, wide - 24);
        spot("button" + which, say(R.string.extras_button) + ", " + what + ": " + is, x, y, wide, 96, (c, s) -> {
            button(c, s, false);
            if (!s.on() && s.isEnabled()) frame(c, 0, 0, s.w, s.h, 3, LINE, 12);
            b.draw(c, s.w / 2, (s.h - b.high()) / 2, s.isEnabled() ? INK : DIM, MIDDLE);
        }, () -> { choosing = which; redo(); aim("pick" + place(which)); }).setEnabled(able);
        way("button" + which, View.FOCUS_LEFT, back);
    }
    private void quick() {
        float x = 944, wide = w - 72 - x;
        int[] name = { R.string.extras_quick_save, R.string.extras_quick_load };
        for (int i = 0; i < 2; i++) {
            float y = 180 + i * 190;
            Words t = word(say(name[i]), S, false, wide);
            draw(c -> t.draw(c, x, y + 50 - t.high(), DIM));
            key(Speed.SAVE + i, say(name[i]), x, y + 58, 444, app.is(Speed.PREF_QUICK), "quick");
        }
        way("quick", View.FOCUS_RIGHT, "button" + Speed.SAVE);
        Words t = words(say(R.string.extras_quick_how), S, false, wide, h - 48 - 590);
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
        Words t = word(say(which == Speed.HELD ? R.string.extras_which_held : which == Speed.TAPPED ? R.string.extras_which_tapped : which == Speed.SAVE ? R.string.extras_quick_save : R.string.extras_quick_load), S, false, w - 72 - x);
        draw(c -> t.draw(c, x, 230 - t.high(), DIM));
        for (int i = 0; i < may.size(); i++) {
            int b = may.get(i);
            pick("pick" + i, named(b), named(b), i == now, x + i % 2 * (each + 16), 238 + i / 2 * 108, each, () -> { Speed.give(prefs, which, b); chosen(); });
        }
        for (int i = 0; i < may.size(); i += 2) way("pick" + i, View.FOCUS_LEFT, fast ? "speed" : "quick");
        Words more = words(say(fast ? R.string.extras_buttons_what : R.string.extras_buttons_quick), S, false, w - 72 - x, h - 48 - 886);
        draw(c -> more.draw(c, x, h - 48 - more.high(), DIM));
    }
}
