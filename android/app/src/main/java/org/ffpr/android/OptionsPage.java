package org.ffpr.android;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;

import org.ffpr.android.VulkanDriverManager.Config;

import java.util.ArrayList;
import java.util.List;

/** The options: at the right what can be chosen, at the left what the choice of a corner looks like, and the help. */
final class OptionsPage extends Page {
    private final Launcher app;
    private final Runnable again = this::redo;
    private final Paint paint = new Paint();
    private final Rect from = new Rect();
    private final RectF to = new RectF();
    private final Path round = new Path();
    private static final String[] WALK = { "", "80", "60", "120" };
    private static final int[] WALKS = { R.string.walk_as_game, R.string.walk_smooth_same, R.string.walk_smooth_75, R.string.walk_smooth_150 }, PERCENT = { 0, 100, 75, 150 };
    private final boolean walks;
    private boolean walking;

    /** at: where the hand begins, null: at the first choice. */
    OptionsPage(Launcher app, String at) {
        super(app);
        this.app = app;
        paint.setFilterBitmap(false);
        boolean any = false;
        for (String game : Games.KNOWN) any |= Games.find(app, game) != null;
        walks = any;
        first = at != null ? at : app.is(Launcher.PREF_NOTICE_TOP) ? "notice1" : "notice0";
    }
    @Override boolean back() {
        if (!walking) return false;
        walked();
        return true;
    }
    @Override void moved(String key) { if (walking && (key.equals("walk") || key.startsWith("list"))) { walking = false; redo(); } }
    private void walked() {
        walking = false;
        redo();
        aim("walk");
    }
    @Override boolean told(int what, String result, boolean ok) { redo(); return false; }

    private String say(int id, Object... with) { return with.length == 0 ? getContext().getString(id) : getContext().getString(id, with); }

    @Override void build() {
        draw(c -> c.drawColor(Color.BLACK));
        header(say(R.string.page_options), null, 0, say(R.string.page_version, BuildConfig.VERSION_NAME), true);
        boolean top = app.is(Launcher.PREF_NOTICE_TOP);
        int list = walks ? 602 : 548;
        example(top, h - list - 224);
        int pace = pace();
        List<String> key = new ArrayList<>(List.of("list0", "list1", "list2", "list3")), art = new ArrayList<>(List.of(PageArt.FAST, GuideArt.QUESTION, PageArt.LETTER, GuideArt.BOOK)),
                say = new ArrayList<>(List.of(say(R.string.page_extras_open), say(R.string.page_help), say(R.string.page_log), say(R.string.btn_about)));
        List<Runnable> does = new ArrayList<>(List.of(app::extras, app::help, app::exportLog, app::about));
        if (walks) {
            key.add(1, "walk");
            art.add(1, GuideArt.PERSON);
            say.add(1, say(R.string.page_walk, pace == 0 ? say(R.string.page_off) : PERCENT[pace] == 100 ? say(R.string.page_walk_smooth) : say(R.string.page_percent, PERCENT[pace])));
            does.add(1, () -> { walking = true; redo(); aim("pace" + pace); });
        }
        Words[] t = alike(S, false, 600, say.toArray(new String[0]));
        for (int i = 0; i < t.length; i++) {
            int n = i;
            spot(key.get(i), key.get(i).equals("walk") ? say(R.string.walk_title) + ": " + say(WALKS[pace]) : say.get(i), 72, h - list + i * (walks ? 108 : 122), 760, walks ? 94 : 106, (c, s) -> {
                button(c, s, false);
                PageArt.middle(c, art.get(n), 4, 64, s.h / 2);
                t[n].draw(c, 132, (s.h - t[n].high()) / 2, INK);
            }, does.get(i));
        }
        float x = 896, wide = w - 24 - x, step = 190 + (h - 1080) / 4;
        draw(c -> window(c, x, 140, wide, h - 164, PLAIN));
        if (walking) { paces(pace); return; }
        group("notice", R.string.page_notices, null, 180, new float[] { 1, 1 }, top ? 1 : 0, i -> app.set(Launcher.PREF_NOTICE_TOP, i == 1), say(R.string.page_notice_bottom), say(R.string.page_notice_top));
        group("pad", R.string.page_touch, null, 180 + step, new float[] { 1.35f, 1 }, app.is(Launcher.PREF_TOUCH_PAD) ? 1 : 0, i -> app.set(Launcher.PREF_TOUCH_PAD, i == 1), say(R.string.page_touch_without), say(R.string.page_touch_always));
        group("picture", R.string.page_picture, null, 180 + 2 * step, new float[] { 1, 1.35f }, app.is(Launcher.PREF_LOW_RES) ? 1 : 0, i -> app.set(Launcher.PREF_LOW_RES, i == 1), say(R.string.page_picture_full), say(R.string.page_picture_low, GameActivity.RENDER_MAX));
        driver(180 + 3 * step, wide);
    }

    private int pace() {
        String is = app.prefs().getString(Launcher.PREF_WALK, "");
        for (int i = 0; i < WALK.length; i++) if (WALK[i].equals(is)) return i;
        return 0;
    }
    private void paces(int on) {
        float x = 944, wide = w - 72 - x;
        Words t = word(say(R.string.walk_title), S, false, wide), more = words(say(R.string.walk_help), S, false, wide, h - 48 - 694);
        draw(c -> t.draw(c, x, 230 - t.high(), DIM));
        for (int i = 0; i < WALK.length; i++) {
            int n = i;
            choice("pace" + i, say(R.string.walk_title), say(WALKS[i]), i == on, x, 238 + i * 108, wide, () -> { app.prefs().edit().putString(Launcher.PREF_WALK, WALK[n]).apply(); walked(); });
            way("pace" + i, View.FOCUS_LEFT, "walk");
        }
        draw(c -> more.draw(c, x, 694, DIM));
    }

    private void example(boolean top, float high) {
        Library lib = app.home.library();
        Bitmap b = lib == null ? null : Home.chart(this, lib, again);
        draw(c -> {
            window(c, 24, 140, 856, h - 164, PLAIN);
            c.save();
            round.reset();
            to.set(72, 188, 832, 188 + high);
            round.addRoundRect(to, 12, 12, Path.Direction.CW);
            c.clipPath(round);
            c.drawColor(0xff0f1654);
            if (b != null) {
                int y = 22 + Scene.drop(b.getHeight()), tall = Math.min(b.getHeight() - y, (int) Math.ceil(high / 5));
                from.set(2, y, 154, y + tall);
                to.set(72, 188, 832, 188 + tall * 5);
                c.drawBitmap(b, from, to, paint);
            }
            c.restore();
            float ny = top ? 208 : 188 + high - 20 - 77;
            window(c, 558, ny, 254, 77, PLAIN);
            PageArt.middle(c, PageArt.TROPHY, 3, 601, ny + 38);
            field(c, 640, ny + 32, 150, 12, 0, GOLD);
        });
    }

    private interface Pick { void at(int i); }
    private void group(String key, int title, String more, float y, float[] shares, int on, Pick pick, String... say) {
        float x = 944, wide = w - 72 - x - 16 * (say.length - 1), all = 0;
        Words t = word(more == null ? say(title) : say(title) + ": " + more, S, false, w - 72 - x);
        draw(c -> t.draw(c, x, y, DIM));
        for (float s : shares) all += s;
        float at = x;
        for (int i = 0; i < say.length; i++) {
            int n = i;
            float each = wide * shares[i] / all;
            choice(key + i, say(title), say[i], i == on, at, y + 58, each, () -> { pick.at(n); redo(); });
            at += each + 16;
        }
    }
    private void choice(String key, String title, String say, boolean chosen, float x, float y, float wide, Runnable does) {
        float tick = chosen ? 14 + 3 * PageArt.width(GuideArt.TICK) : 0;
        Words l = word(say, S, chosen, wide - 24 - tick);
        spot(key, title + ": " + say + (chosen ? ", " + say(R.string.page_on) : ""), x, y, wide, 96, (c, s) -> {
            button(c, s, chosen);
            float left = (s.w - tick - l.wide) / 2;
            if (chosen) PageArt.draw(c, GuideArt.TICK, 3, Math.round(left), Math.round((s.h - 3 * PageArt.height(GuideArt.TICK)) / 2));
            l.draw(c, left + tick, (s.h - l.high()) / 2, chosen ? DARK : INK);
        }, does);
    }

    private void driver(float y, float wide) {
        Config cfg = VulkanDriverManager.load(getContext(), Launcher.PREFS);
        boolean own = VulkanDriverManager.hasCustomDriver(cfg), turnip = VulkanDriverManager.hasBundledTurnip(getContext());
        String[] mode = turnip ? new String[] { VulkanDriverManager.MODE_AUTO, VulkanDriverManager.MODE_TURNIP, VulkanDriverManager.MODE_SYSTEM, VulkanDriverManager.MODE_CUSTOM }
                : new String[] { VulkanDriverManager.MODE_AUTO, VulkanDriverManager.MODE_SYSTEM, VulkanDriverManager.MODE_CUSTOM }, say = new String[mode.length];
        int on = 0;
        for (int i = 0; i < mode.length; i++) {
            if (mode[i].equals(cfg.mode)) on = i;
            say[i] = say(mode[i].equals(VulkanDriverManager.MODE_AUTO) ? R.string.page_driver_auto : mode[i].equals(VulkanDriverManager.MODE_TURNIP) ? R.string.page_driver_turnip
                    : mode[i].equals(VulkanDriverManager.MODE_SYSTEM) ? R.string.page_driver_system : R.string.page_driver_own);
        }
        group("driver", R.string.page_driver, !own ? null : cfg.name.isEmpty() ? cfg.lib : cfg.name, y, turnip ? new float[] { 1.1f, 1, 1, 1 } : new float[] { 1.1f, 1, 1 }, on, i -> {
            if (mode[i].equals(VulkanDriverManager.MODE_CUSTOM) && !own) app.importDriver(); else VulkanDriverManager.setMode(getContext(), Launcher.PREFS, mode[i]);
        }, say);
        float x = 944, half = (w - 72 - x - 16) / 2;
        small("import", R.string.page_driver_import, x, y + 170, half, app::importDriver);
        small("remove", R.string.page_driver_remove, x + half + 16, y + 170, half, () -> { VulkanDriverManager.removeCustomDriver(getContext(), Launcher.PREFS); redo(); }).setEnabled(own);
    }
    private Spot small(String key, int label, float x, float y, float wide, Runnable does) {
        Words t = word(say(label), S, false, wide - 24);
        return spot(key, say(label), x, y, wide, 96, (c, s) -> { button(c, s, false); t.draw(c, s.w / 2, (s.h - t.high()) / 2, s.isEnabled() ? INK : DIM, MIDDLE); }, does);
    }
}
