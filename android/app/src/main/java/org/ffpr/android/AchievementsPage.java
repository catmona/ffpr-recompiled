package org.ffpr.android;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;

import java.text.DateFormat;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The achievements of the six games. The ones that count something are roads with a medal at each goal, the others stand on shelves. A game of
 * which nothing has been earned lies under the mist, and what has a name in a game that the player has not seen the end of is a "?".
 */
final class AchievementsPage extends Page {
    private static final String STORY = "scenario_", ALL = "all_achievement";

    /** The goals with one name: one count, one or more numbers to reach. */
    private static final class Road {
        final List<Achievements.Goal> goals = new ArrayList<>();
        int now;
        Achievements.Goal next() { for (Achievements.Goal g : goals) if (!g.earned()) return g; return null; }
        double part() { Achievements.Goal g = next(); return g == null ? 0 : Library.part(g); }
    }

    private final Launcher app;
    private final Runnable again = this::redo;
    private final Paint paint = new Paint(), fade = new Paint();
    private final Rect from = new Rect();
    private final RectF to = new RectF();
    private int game;
    /** The goal that the player looks at; null: the one that is closest. */
    private String looked;
    /** The goals on the page by their key, and the keys line by line, for the way of the pad. */
    private final Map<String, Achievements.Goal> shown = new LinkedHashMap<>();
    private final List<List<String>> lines = new ArrayList<>();

    AchievementsPage(Launcher app, int game) {
        super(app);
        this.app = app;
        this.game = game;
        paint.setFilterBitmap(false);
        first = "row" + game;
    }

    private String say(int id, Object... with) { return with.length == 0 ? getContext().getString(id) : getContext().getString(id, with); }
    private static String number(long n) { return NumberFormat.getIntegerInstance().format(n); }
    private void choose(int n) { if (n == game) return; game = n; looked = null; first = "row" + n; redo(); }
    @Override void moved(String key) {
        if (key.startsWith("row")) { boolean had = looked != null; looked = null; if (key.charAt(3) - '0' != game) choose(key.charAt(3) - '0'); else if (had) redo(); }
        else if (shown.containsKey(key) && !key.equals(looked)) { looked = key; redo(); }
    }

    /** Nobody and nothing that the player may not have met. */
    private boolean secret(Library.Entry e, Achievements.Goal g) { return !g.earned() && !e.finished && !Library.plain(g.name); }
    /** Under a "?" not even what kind of goal it is. */
    private String name(Library.Entry e, Achievements.Goal g) { return g.name.startsWith(STORY) && !g.earned() ? say(R.string.page_story_next) : secret(e, g) ? say(R.string.page_hidden) : Achievements.text(getContext(), e.goals, g); }
    private static String sign(String name) {
        switch (name) {
            case "total_gil": return "coin";
            case "monster_hunt": return "foe";
            case "treasure_box": case "get_hidden_item": return "chest";
            case "picture_book": return "book";
            case "area_visit": return "place";
            case "level_all": case "job_master": return "level";
            case "pazzle_play": return "puzzle";
            case "word_master": return "words";
            case "magic_skill_master": case "all_summon": case "all_hidden_summon": case "magic_learning": case "blue_magic_master": case "magicite_collect": return "spell";
            case "piano_master": return "note";
            case ALL: return "star";
            default: return "sword";
        }
    }

    @Override void build() {
        Library lib = app.home.library();
        shown.clear();
        lines.clear();
        draw(c -> c.drawColor(Color.BLACK));
        int all = 0;
        if (lib != null) for (Library.Entry e : lib.six) all += e.earned;
        header(say(R.string.page_achievements), PageArt.TROPHY, 4, lib == null ? null : say(R.string.page_earned, number(all)), false);
        draw(c -> window(c, 24, 140, 412, h - 164, PLAIN));
        if (lib == null) return;
        rows(lib);
        Library.Entry e = lib.of(game);
        if (e.earned == 0) mist(lib, e); else goals(e);
        for (int n = 1; n <= 6; n++) {
            way("row" + n, FOCUS_LEFT, "row" + n);
            way("row" + n, FOCUS_UP, n == 1 ? "back" : "row" + (n - 1));
            way("row" + n, FOCUS_DOWN, "row" + Math.min(6, n + 1));
            way("row" + n, FOCUS_RIGHT, looked == null || !shown.containsKey(looked) ? closest(e) : looked);
        }
        way("back", FOCUS_DOWN, "row" + game);
        for (int i = 0; i < lines.size(); i++) {
            List<String> l = lines.get(i);
            for (int k = 0; k < l.size(); k++) {
                way(l.get(k), FOCUS_LEFT, k == 0 ? "row" + game : l.get(k - 1));
                way(l.get(k), FOCUS_RIGHT, l.get(Math.min(l.size() - 1, k + 1)));
                way(l.get(k), FOCUS_UP, i == 0 ? "back" : nearest(lines.get(i - 1), l.get(k)));
                way(l.get(k), FOCUS_DOWN, nearest(lines.get(Math.min(lines.size() - 1, i + 1)), l.get(k)));
            }
        }
    }
    private String nearest(List<String> in, String key) {
        String best = key;
        float x = where(key).centerX(), least = 1e9f;
        for (String s : in) { float d = Math.abs(where(s).centerX() - x); if (d < least) { least = d; best = s; } }
        return best;
    }
    private String closest(Library.Entry e) {
        Achievements.Goal g = Library.closest(e);
        for (Map.Entry<String, Achievements.Goal> s : shown.entrySet()) if (s.getValue() == g) return s.getKey();
        return shown.isEmpty() ? "row" + game : shown.keySet().iterator().next();
    }

    private void rows(Library lib) {
        String[] say = new String[6];
        for (int i = 0; i < 6; i++) { Library.Entry e = lib.six[i]; say[i] = !e.goals.isEmpty() ? say(R.string.page_of, number(e.earned), number(e.goals.size())) : say(!e.here() ? R.string.page_not_here_short : e.game.complete ? R.string.page_new : R.string.page_part_plate); }
        Words[] normal = alike(M, false, 194, say), strong = alike(M, true, 194, say);
        float step = (h - 164 - 40) / 6;
        for (int n = 1; n <= 6; n++) {
            int i = n;
            Library.Entry e = lib.of(n);
            boolean on = n == game;
            String art = PageArt.number(n, e.goals.isEmpty());
            float part = e.goals.isEmpty() ? 0 : e.earned / (float) e.goals.size();
            spot("row" + n, e.name + ", " + say[n - 1], 44, 160 + (n - 1) * step, 372, step - 8, (c, s) -> {
                if (on || s.isPressed()) field(c, 0, 0, s.w, s.h, 12, Color.argb(51, 255, 255, 255));
                if (s.on()) frame(c, 0, 0, s.w, s.h, 6, GOLD, 12);
                Words t = on ? strong[i - 1] : normal[i - 1];
                PageArt.middle(c, art, 3, 108, s.h / 2);
                t.draw(c, 172, s.h / 2 - 9 - t.high() / 2, on ? GOLD : INK);
                Home.trail(c, 172, s.h / 2 + 29, 200, part, 5);
            }, () -> choose(i));
            hand("row" + n, 62);
        }
    }

    private void mist(Library lib, Library.Entry e) {
        float wide = w - 476, high = h - 164;
        Bitmap b = Home.chart(this, lib, again);
        Words count = word(e.goals.isEmpty() ? e.name : say(R.string.page_of, number(e.earned), number(e.goals.size())), XL, true, wide - 120);
        Words t = words(say(!e.goals.isEmpty() ? R.string.page_mist : e.ready() ? R.string.page_new_help : e.here() ? R.string.page_part_unopened : R.string.page_not_here), M, false, wide - 120, 124);
        draw(c -> {
            window(c, 452, 140, wide, high, PLAIN);
            if (b != null) {
                int cw = Math.min(b.getWidth(), (int) (wide / 8)), x = Math.max(0, Math.min(b.getWidth() - cw, Scene.landX(e.n, b.getWidth()) - cw / 2)), y = 32 + Scene.drop(b.getHeight());
                float show = high - 8 - 218;
                from.set(x, y, x + cw, Math.min(b.getHeight(), y + (int) (show / 8)));
                to.set(456, 144, 452 + wide - 4, 144 + (from.height()) * 8);
                c.drawBitmap(b, from, to, paint);
                fade.setShader(new LinearGradient(0, to.bottom - 50, 0, to.bottom, Color.argb(0, 8, 12, 64), DARK, Shader.TileMode.CLAMP));
                c.drawRect(to.left, to.bottom - 50, to.right, to.bottom, fade);
                field(c, 456, to.bottom - 1, wide - 8, 140 + high - 4 - to.bottom + 1, 0, DARK);
                frame(c, 452, 140, wide, high, 4, 0xffd6dcf0, 15);
            }
            float mid = 140 + high - 137, x = 452 + wide / 2, y = mid - (count.high() + t.high()) / 2;
            count.draw(c, x, y, INK, MIDDLE);
            t.draw(c, x, y + count.high(), INK, MIDDLE);
        });
    }

    private void goals(Library.Entry e) {
        float x = 512, wide = w - 588, high = h - 164;
        List<Achievements.Goal> story = new ArrayList<>();
        Map<String, Road> named = new LinkedHashMap<>();
        for (Achievements.Goal g : e.goals) {
            if (g.name.startsWith(STORY)) { story.add(g); continue; }
            Road r = named.get(g.name);
            if (r == null) named.put(g.name, r = new Road());
            r.goals.add(g);
            r.now = Math.max(r.now, g.now);
        }
        List<Road> roads = new ArrayList<>();
        Road rest = null;
        for (Road r : named.values()) {
            Achievements.Goal g = r.next();
            if (g != null && g.name.equals(ALL)) { rest = r; r.now = 0; for (Achievements.Goal o : e.goals) if (o.earned() && o != g) r.now++; }
            else if (g != null && g.goal > 1 && !secret(e, g)) roads.add(r);
        }
        roads.sort((a, b) -> Double.compare(b.part(), a.part()));
        if (rest != null && roads.size() < 4) roads.add(rest);
        int each = (int) ((wide - 176 + 5) / 105), parts = 0;
        for (Achievements.Goal g : story) if (g.earned()) parts++;
        boolean more = parts < story.size();
        int shelves, others, n = Math.min(4, roads.size());
        for (; ; n--) {
            others = 0;
            for (Road r : named.values()) if (roads.indexOf(r) < 0 || roads.indexOf(r) >= n) others += r.goals.size();
            shelves = Math.max(1, (others + each - 1) / each);
            if (n * 132 + 142 <= high - 132 - 110 * shelves || n == 0) break;
        }
        List<Achievements.Goal> shelf = new ArrayList<>();
        for (Road r : named.values()) if (roads.indexOf(r) < 0 || roads.indexOf(r) >= n) shelf.addAll(r.goals);
        for (Achievements.Goal g : new ArrayList<>(shelf)) if (g.name.equals(ALL)) { shelf.remove(g); shelf.add(g); }

        draw(c -> { window(c, 452, 140, w - 476, high, PLAIN); field(c, x, 172, wide, 92, 12, WELL); });
        float top = 144 + (n > 3 ? 142 : 136), tall = n > 3 ? 132 : Math.min(174, (high - 132 - 110 * shelves - 136) / Math.max(1, n));
        for (int i = 0; i < n; i++) road(e, roads.get(i), i, x, top + i * tall, wide, tall);
        float y = 140 + high - 128 - 110 * shelves;
        List<Achievements.Goal> done = new ArrayList<>();
        for (Achievements.Goal g : story) if (g.earned()) done.add(g);
        if (more) for (Achievements.Goal g : story) if (!g.earned()) { done.add(g); break; }
        shelf(e, "story", say(R.string.page_story), done, story, x, y, wide, Math.min(105, (wide - 176 + 5) / Math.max(1, done.size())));
        for (int i = 0; i < shelves; i++) shelf(e, "other" + i, i == 0 ? say(R.string.page_others_shelf) : "", shelf.subList(Math.min(shelf.size(), i * each), Math.min(shelf.size(), (i + 1) * each)), story, x, y + 110 * (i + 1), wide, 105);
        said(e, x, wide);
    }

    /** The line at the top: the goal under the hand, or the closest one. */
    private void said(Library.Entry e, float x, float wide) {
        Achievements.Goal g = looked != null && shown.containsKey(looked) ? shown.get(looked) : Library.closest(e);
        if (g == null) return;
        String is = name(e, g), now = "";
        if (g.earned()) now = g.when != 0 ? say(R.string.page_earned_on, DateFormat.getDateInstance(DateFormat.MEDIUM).format(new Date(g.when * 1000))) : say(R.string.page_on_steam);
        else if (g.name.startsWith(STORY) || secret(e, g)) now = "";
        else if (g.name.equals(ALL)) now = say(R.string.page_so_far, number(e.earned));
        else if (g.goal > 1) now = say(g.name.equals("level_all") ? R.string.page_level_now : R.string.page_so_far, number(Math.max(0, g.now)));
        Words r = word(now, S, false, 460), l = words(is, M, true, wide - 64 - (now.isEmpty() ? 0 : r.wide + 40), 88);
        draw(c -> { l.draw(c, x + 32, 218 - l.high() / 2, GOLD); r.draw(c, x + wide - 32, 218 - r.high() / 2, INK, RIGHT); });
    }

    private void road(Library.Entry e, Road r, int line, float x, float y, float wide, float high) {
        String name = r.goals.get(0).name, icon, label;
        switch (name) {
            case "level_all": icon = PageArt.LEVEL; label = say(R.string.page_level); break;
            case "treasure_box": icon = GuideArt.CHEST; label = say(R.string.page_chests); break;
            case "monster_hunt": icon = GuideArt.FOE; label = say(R.string.page_monsters); break;
            case "picture_book": icon = GuideArt.BOOK; label = say(R.string.page_book); break;
            case "total_gil": icon = PageArt.COIN; label = say(R.string.page_gil); break;
            case ALL: icon = PageArt.STAR; label = say(R.string.ach_all); break;
            default: icon = PageArt.TROPHY; label = Achievements.text(getContext(), e.goals, r.next());
        }
        boolean rest = name.equals(ALL);
        int n = r.goals.size();
        float x0 = 520, len = wide - x0 - 60, seg = len / n, part = 0;
        int before = 0;
        int[] reach = new int[n];
        for (int i = 0; i < n; i++) reach[i] = rest ? e.goals.size() - 1 : r.goals.get(i).goal;
        for (int i = 0; i < n; i++) { if (r.now >= reach[i]) part = i + 1; else if (r.now > before) { part = i + (r.now - before) / (float) (reach[i] - before); before = r.now; } before = Math.max(before, reach[i]); }
        float share = part / n;
        Words t = words(label, S, false, 376, 94), now = word(number(r.now), M, true, 376);
        draw(c -> {
            PageArt.middle(c, icon, 5, x + 46, y + high / 2);
            float at = y + high / 2 - (t.high() + now.high()) / 2;
            t.draw(c, x + 124, at, INK);
            now.draw(c, x + 124, at + t.high(), INK);
            Home.trail(c, x + x0, y + high / 2 - 29, len, share, 7);
        });
        List<String> keys = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            Achievements.Goal g = r.goals.get(i);
            float tap = Math.min(180, seg - 8);
            Words goal = word(number(reach[i]), S, !g.earned(), tap - 16);
            String art = PageArt.medal(sign(name), g.earned());
            medal("road" + line + "-" + i, e, g, x + x0 + seg * (i + 1) - tap / 2, y + high / 2 - 63, tap, 124, (c, s) -> {
                PageArt.middle(c, art, 4, s.w / 2, 38);
                goal.draw(c, s.w / 2, 72, INK, MIDDLE);
            });
            keys.add("road" + line + "-" + i);
        }
        lines.add(keys);
    }
    private void shelf(Library.Entry e, String key, String title, List<Achievements.Goal> on, List<Achievements.Goal> story, float x, float y, float wide, float step) {
        Words t = word(title, S, false, 164);
        draw(c -> {
            field(c, x, y + 82, wide, 6, 0, 0xffa5622e);
            field(c, x, y + 88, wide, 12, 0, 0xff6e3b1c);
            t.draw(c, x, y + 45 - t.high() / 2, DIM);
        });
        List<String> keys = new ArrayList<>();
        for (int i = 0; i < on.size(); i++) {
            Achievements.Goal g = on.get(i);
            boolean part = g.name.startsWith(STORY);
            String art = PageArt.medal(part ? g.earned() ? String.valueOf(story.indexOf(g) + 1) : "?" : secret(e, g) ? "?" : sign(g.name), g.earned());
            medal(key + "-" + i, e, g, x + 176 + i * step, y - 7, Math.min(100, step - 1), 97, (c, s) -> PageArt.middle(c, art, 4, s.w / 2, 51));
            keys.add(key + "-" + i);
        }
        if (!keys.isEmpty()) lines.add(keys);
    }
    private void medal(String key, Library.Entry e, Achievements.Goal g, float x, float y, float wide, float high, Look look) {
        shown.put(key, g);
        spot(key, name(e, g) + (g.earned() ? ", " + say(R.string.page_done) : ""), x, y, wide, high, (c, s) -> {
            if (s.on() || isInTouchMode() && key.equals(looked)) { field(c, 0, 0, s.w, s.h, 12, Color.argb(51, 255, 255, 255)); frame(c, 0, 0, s.w, s.h, 6, GOLD, 12); }
            look.draw(c, s);
        }, () -> { looked = key; redo(); });
        hand(key, wide / 2 - 44);
    }
}
