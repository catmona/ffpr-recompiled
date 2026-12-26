package org.ffpr.android;

import android.content.SharedPreferences;
import android.graphics.Color;

/** The extras, all off until the player turns them on: at the left what there is, at the right how fast fast-forward is and which button does it. */
final class ExtrasPage extends Page {
    private final Launcher app;
    private final SharedPreferences prefs;
    /** The button of this one is being chosen (Speed.HELD or TAPPED), -1: none. */
    private int choosing = -1;

    ExtrasPage(Launcher app) {
        super(app);
        this.app = app;
        prefs = app.prefs();
        first = "speed";
    }
    private String say(int id, Object... with) { return getContext().getString(id, with); }

    @Override boolean back() {
        if (choosing >= 0) { chosen(); return true; }
        app.options("list0");
        return true;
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
        float each = (h - 164 - 96 - 32) / 3;
        String[] key = { "speed", "logos", "run" }, pref = { Speed.PREF_ON, Launcher.PREF_LOGOS, Launcher.PREF_RUN }, art = { PageArt.FAST, PageArt.PAST, GuideArt.WORLD },
                name = { say(R.string.extras_speed), say(R.string.extras_logos), say(R.string.extras_run) }, what = { say(R.string.extras_speed_what), say(R.string.extras_logos_what), say(R.string.extras_run_what) };
        Words[] t = alike(M, true, 604 - 24 - 190, name), more = alike(S, false, 604, each - 48 - t[0].high() - 10, what);
        for (int i = 0; i < 3; i++) extra(key[i], pref[i], art[i], name[i], what[i], t[i], more[i], 188 + i * (each + 16), each);
        float x = 896, wide = w - 24 - x;
        draw(c -> window(c, x, 140, wide, h - 164, PLAIN));
        if (choosing >= 0) { buttons(); return; }
        float step = 190 + (h - 1080) / 4;
        speeds(Speed.HELD, R.string.extras_held, 180);
        speeds(Speed.TAPPED, R.string.extras_tapped, 180 + step);
        speeds(Speed.BATTLE, R.string.extras_battle, 180 + 2 * step);
        speeds(Speed.AUTO, R.string.extras_auto, 180 + 3 * step);
        Words not = words(say(R.string.extras_not), S, false, w - 72 - 944, h - 48 - (180 + 3 * step + 170));
        draw(c -> not.draw(c, 944, h - 52 - not.high(), DIM));
    }

    /** One that can be on or off. */
    private void extra(String key, String pref, String art, String name, String what, Words t, Words more, float y, float each) {
        boolean on = app.is(pref);
        Words state = word(say(on ? R.string.page_on : R.string.page_off), S, on, 150);
        spot(key, name + ", " + say(on ? R.string.page_on : R.string.page_off) + ". " + what, 72, y, 760, each, (c, s) -> {
            button(c, s, false);
            PageArt.middle(c, art, 4, 64, s.h / 2);
            float top = (s.h - t.high() - 10 - more.high()) / 2, tick = on ? 14 + 3 * PageArt.width(GuideArt.TICK) : 0, wide = tick + state.wide + 40, left = s.w - 24 - wide;
            t.draw(c, 132, top, INK);
            more.draw(c, 132, top + t.high() + 10, DIM);
            field(c, left, top, wide, t.high(), 12, on ? GOLD : SOFT);
            if (on) PageArt.draw(c, GuideArt.TICK, 3, Math.round(left + 20), Math.round(top + (t.high() - 3 * PageArt.height(GuideArt.TICK)) / 2));
            state.draw(c, left + 20 + tick, top + (t.high() - state.high()) / 2, on ? DARK : INK);
        }, () -> { app.set(pref, !on); redo(); });
    }

    /** How many times as fast; the first two have a button as well. Nothing to choose while fast-forward is off. */
    private void speeds(int which, int name, float y) {
        boolean able = app.is(Speed.PREF_ON), button = which == Speed.HELD || which == Speed.TAPPED;
        float[] f = Speed.choices(which);
        float x = 944, own = button ? 236 : 0, each = (w - 72 - x - (button ? own + 16 : 0) - 16 * (f.length - 1)) / f.length, now = Speed.times(prefs, which);
        Words t = word(say(name), S, false, w - 72 - x);
        draw(c -> t.draw(c, x, y + 50 - t.high(), DIM));
        if (button) {
            Words b = word(named(Speed.button(prefs, which)), S, false, own - 24);
            spot("button" + which, say(R.string.extras_button) + ", " + say(name) + ": " + named(Speed.button(prefs, which)), x, y + 58, own, 96, (c, s) -> {
                button(c, s, false);
                if (!s.on() && s.isEnabled()) frame(c, 0, 0, s.w, s.h, 3, LINE, 12);
                b.draw(c, s.w / 2, (s.h - b.high()) / 2, s.isEnabled() ? INK : DIM, MIDDLE);
            }, () -> { choosing = which; redo(); aim("pick" + place(which)); }).setEnabled(able);
        }
        for (int i = 0; i < f.length; i++) {
            float times = f[i];
            pick("speed" + which + i, say(name) + ": " + Speed.say(times), Speed.say(times), times == now, x + (button ? own + 16 : 0) + i * (each + 16), y + 58, each, () -> { Speed.choose(prefs, which, times); redo(); }).setEnabled(able);
        }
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
    private int place(int which) { for (int i = 0; ; i++) if (Speed.BUTTONS[i] == Speed.button(prefs, which)) return i; }
    private void buttons() {
        float x = 944, each = (w - 72 - x - 32) / 3;
        int now = place(choosing), which = choosing;
        Words t = word(say(which == Speed.HELD ? R.string.extras_which_held : R.string.extras_which_tapped), S, false, w - 72 - x);
        draw(c -> t.draw(c, x, 230 - t.high(), DIM));
        for (int i = 0; i < Speed.BUTTONS.length; i++) {
            int b = Speed.BUTTONS[i];
            pick("pick" + i, named(b), named(b), i == now, x + i % 3 * (each + 16), 238 + i / 3 * 112, each, () -> { Speed.give(prefs, which, b); chosen(); });
        }
        Words more = words(say(R.string.extras_buttons_what), S, false, w - 72 - x, h - 48 - 700);
        draw(c -> more.draw(c, x, 710, DIM));
    }
}
