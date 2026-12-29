package org.ffpr.android;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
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
    /** What is at the right. */
    private static final int SPEEDS = 0, QUICK = 1, PACKS = 2, SHOW = 3, LOOKS = 4, SAVES = 5;
    private int side;
    /** The second half of what there is at the left. */
    private boolean second;
    /** The packs: of which game (1 to 6), from which one on, and what became of them the last time. */
    private int game, from;
    private final List<List<String>> have = new ArrayList<>();
    private final Games.Game[] games = new Games.Game[6];
    private Map<String, Packs.Result> last = new HashMap<>();

    private static final int[] COLOURS = { R.string.look_as_game, R.string.look_graphite, R.string.look_wine, R.string.look_forest, R.string.look_violet, R.string.look_copper };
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
    @Override void moved(String key) {
        if (!Arrays.asList(KEYS).contains(key)) return;
        row = key;
        side(sideOf(key));
        for (String k : edge) way(k, View.FOCUS_LEFT, row);
    }
    /** The rows, in the order of the two halves: what most look for first, and what belongs together in the same half. */
    private static final String[] KEYS = { "speed", "quick", "saves", "run", "logos", "looks", "show", "words", "map", "packs" };
    private static final int HALF = 5;
    /** The row at the left that the hand was on last, and what the hand goes back to it from. */
    private String row = KEYS[0];
    private final List<String> edge = new ArrayList<>();
    private void back(String key) { edge.add(key); way(key, View.FOCUS_LEFT, row); }
    private static int sideOf(String key) {
        switch (key) {
        case "quick": return QUICK;
        case "saves": return SAVES;
        case "looks": return LOOKS;
        case "packs": return PACKS;
        case "show": case "words": case "map": return SHOW;
        default: return SPEEDS;
        }
    }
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
        edge.clear();
        int from = second ? HALF : 0;
        float each = (h - 164 - 96 - HALF * 14) / (HALF + 1);
        String[] pref = { Speed.PREF_ON, Speed.PREF_QUICK, null, Launcher.PREF_RUN, Launcher.PREF_LOGOS, null, Speed.PREF_SHOW, Launcher.PREF_WORDS, Launcher.PREF_ONE_MAP, null },
                art = { PageArt.FAST, PageArt.MARK, GuideArt.SHIELD, GuideArt.WORLD, PageArt.PAST, PageArt.LOOKS, GuideArt.CHEST, GuideArt.PERSON, PageArt.DUO, PageArt.FOLDER },
                name = { say(R.string.extras_speed), say(R.string.extras_quick), say(R.string.extras_saves), say(R.string.extras_run), say(R.string.extras_logos), say(R.string.extras_looks), say(R.string.extras_show), say(R.string.extras_words), say(R.string.extras_map), say(R.string.extras_packs) },
                what = { say(R.string.extras_speed_what), say(R.string.extras_quick_what), say(R.string.extras_saves_what), say(R.string.extras_run_what), say(R.string.extras_logos_what), say(R.string.extras_looks_what), say(R.string.extras_show_what), say(R.string.extras_words_what), say(R.string.extras_map_what), say(game == 0 ? R.string.extras_packs_none : R.string.extras_packs_what) };
        for (int i = 0; i < KEYS.length; i++) { List<String> l = lacks.get(KEYS[i]); if (l != null) what[i] = l.size() > 3 ? say(R.string.extras_lacks_all) : say(R.string.extras_lacks, String.join(", ", l)); }
        Words[] t = alike(M, true, 604 - 24 - 190, name), more = alike(S, false, 604, each - 8 - t[0].high() - 4, what);
        for (int i = from; i < from + HALF; i++) {
            String key = KEYS[i], p = pref[i], is;
            boolean on;
            Runnable does;
            if (p != null) {
                on = app.is(p);
                is = say(on ? R.string.page_on : R.string.page_off);
                does = () -> { row = key; side(sideOf(key)); app.set(p, !app.is(p)); redo(); };
            } else if (key.equals("looks")) {
                on = Looks.index(prefs.getString(Looks.PREF_LOOK, "")) > 0 || app.is(Looks.PREF_BUTTONS) || app.is(Launcher.PREF_PORTRAITS);
                is = say(on ? R.string.page_on : R.string.page_off);
                does = () -> { row = key; side(LOOKS); aim("look" + Looks.index(prefs.getString(Looks.PREF_LOOK, ""))); };
            } else {
                boolean saves = key.equals("saves");
                int count = 0;
                if (saves) { for (String k : KEPT) if (app.is(k)) count++; }
                else for (int n = 0; n < 6; n++) for (String k : have.get(n)) if (Packs.on(prefs, Games.KNOWN[n]).contains(k)) count++;
                on = count > 0;
                is = String.valueOf(count);
                does = saves ? () -> { row = key; side(SAVES); aim("kept0"); } : () -> { row = key; side(PACKS); if (game > 0) aim("game" + game); };
            }
            extra(key, on, is, art[i], name[i], what[i], t[i], more[i], 188 + (i - from) * (each + 14), each, does);
        }
        button("more", say(R.string.page_more), false, 72, 188 + HALF * (each + 14), 760, each, () -> {
            second = !second;
            first = row = KEYS[second ? HALF : 0];
            side = sideOf(row);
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
        int k = Math.max(1, (int) Math.min(wide / p.w, (h - 816) / p.h));
        float y = 188 + k * p.h + 6, each = (wide - 2 * 16) / 3;
        draw(c -> { to.set(x, 188, x + k * p.w, 188 + k * p.h); c.drawBitmap(b, null, to, paint); });
        Words t = word(say(R.string.extras_looks_windows), S, false, wide);
        draw(c -> t.draw(c, x, y + 50 - t.high(), DIM));
        for (int i = 0; i < COLOURS.length; i++) {
            String id = Looks.IDS[i];
            pick("look" + i, say(R.string.extras_looks_windows) + ": " + say(COLOURS[i]), say(COLOURS[i]), i == Looks.index(now), x + i % 3 * (each + 16), y + 58 + i / 3 * 108, each, () -> { prefs.take().putString(Looks.PREF_LOOK, id).apply(); redo(); });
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
        Words where = words(say(R.string.extras_looks_where), S, false, wide, h - 48 - (y + 282 + 204 + 12));
        draw(c -> where.draw(c, x, h - 48 - where.high(), DIM));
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
