package org.ffpr.android;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * What the guide says at one moment: from what the game says (runtime/src/guide.c) and our own data (assets/guide/ff&lt;n&gt;.json).
 * No Android here, so that it can be tested on a PC. One thread at a time. Flags are looked at one by one, never compared as numbers.
 */
final class Guide {
    static final int CHEST = 0, ENEMY = 1, SEA = 2, WORD = 3, TODO = 4;
    /** How much it shows: only counts, more on request, everything unasked. */
    static final int COUNTS = 0, HINTS = 1, EVERYTHING = 2;
    private static final int LINES = 3;

    /** text: the short sentence; more: the quiet second line, may be null; all = 0 if unknown; id: the same for as long as it is the same warning. */
    static final class Line { String id; int kind; String text, more; int left, all; boolean last; }
    /** Of a chest that is left: the middle of it, in pixels of the game's map from its upper left corner. */
    static final class Spot { int flag, map; float x, y; }
    /** canOpen: something is left there and can still be opened. missed: names, empty as long as the game is not asked for them. */
    static final class Place { int area; String name; int found, all, lost; boolean here, canOpen; List<String> missed = new ArrayList<>(); }
    static final class Hint { String first, answer; }
    /** goal = 0: the total stays hidden. */
    static final class Goal { String text; int now, goal; boolean story, earned; }

    static final class Screen {
        /** false: no save is loaded, or the game has no guide yet. */
        boolean ready;
        /** A last chance is on. */
        boolean last;
        int level;
        /** Which part of the story, for the log and the tests: never for the player. */
        String card;
        /** Chests of the place where the party is; all = 0: none. left: without the ones that are lost. */
        int found, all, left;
        /** Of those left: on this map, on others. */
        int here, elsewhere;
        /** At most three, the most urgent first; empty: nothing to miss. extra: only on request. */
        final List<Line> lines = new ArrayList<>(), extra = new ArrayList<>();
        /** Drawn only when the player asks, or at EVERYTHING; empty at COUNTS. */
        final List<Spot> spots = new ArrayList<>();
        /** null: none for this moment. others: more ways to go, side trips at the end. */
        Hint hint;
        final List<Hint> others = new ArrayList<>();
        /** Places visited, in the order of the story. */
        final List<Place> back = new ArrayList<>();
        final List<Goal> goals = new ArrayList<>();
        /** The line under the map; null: nothing to say. */
        String strip;
    }
    /** Who draws it. */
    interface Viewer { void showGuide(Screen s); }

    private static final class Card { String key; int[] from, to; boolean optional; }
    private static final class Need { char store; int[] any; }
    private static final class Warning {
        String id, text, one, more;
        char store;
        int kind, priority;
        int[] ids, from, late, hide, done, by, last;
        List<Need> needs;
    }
    private static final class Nudge { List<Need> from, until; int[] areas; boolean optional; Hint says; }
    private static final class Chest { int flag, area, map; float x, y; }
    private static final class Site { int area, title, visited, closed = -1; }

    private final int game;
    private final List<Card> cards = new ArrayList<>();
    private final List<Warning> warnings = new ArrayList<>();
    private final List<Nudge> nudges = new ArrayList<>();
    private final List<Chest> chests = new ArrayList<>();
    private final List<Site> sites = new ArrayList<>();
    private final Set<Integer> sea = new HashSet<>();
    private final JSONObject say;
    private final Locale locale;
    private List<Goal> goals = Collections.emptyList();
    private String card, areas = "";

    /* What the game said last. */
    private int[] story = new int[0], opened = story, ever = story;
    private Set<Integer> beaten = Collections.emptySet(), words = beaten, learned = beaten;

    Guide(String data, String language) throws JSONException {
        JSONObject o = new JSONObject(data);
        game = o.getInt("game");
        say = o.getJSONObject("say").getJSONObject(o.getJSONObject("say").has(language) ? language : "en");
        locale = new Locale(language);
        JSONArray a = o.getJSONArray("cards");
        for (int i = 0; i < a.length(); i++) {
            JSONObject c = a.getJSONObject(i);
            Card k = new Card();
            k.key = c.getString("key");
            k.from = numbers(c, "from");
            k.to = numbers(c, "to");
            k.optional = c.getBoolean("optional");
            cards.add(k);
        }
        a = o.getJSONArray("warnings");
        for (int i = 0; i < a.length(); i++) warnings.add(warning(a.getJSONObject(i), language));
        a = o.getJSONArray("hints");
        for (int i = 0; i < a.length(); i++) {
            JSONObject h = a.getJSONObject(i), t = h.getJSONObject(h.has(language) ? language : "en");
            Nudge n = new Nudge();
            n.from = needs(h, "from");
            n.until = needs(h, "until");
            n.areas = numbers(h, "areas");
            n.optional = h.optBoolean("optional");
            n.says = new Hint();
            n.says.first = t.getString("first");
            n.says.answer = t.getString("answer");
            nudges.add(n);
        }
        a = o.getJSONArray("chests");
        for (int i = 0; i < a.length(); i++) {
            JSONArray c = a.getJSONArray(i);
            Chest k = new Chest();
            k.flag = c.getInt(0);
            k.area = c.getInt(1);
            k.map = c.getInt(2);
            k.x = c.getInt(3);
            k.y = c.getInt(4);
            chests.add(k);
        }
        a = o.getJSONArray("places");
        for (int i = 0; i < a.length(); i++) {
            JSONArray p = a.getJSONArray(i);
            Site s = new Site();
            s.area = p.getInt(0);
            s.title = p.getInt(1);
            s.visited = p.getInt(2);
            if (p.length() > 3) s.closed = p.getInt(3);
            sites.add(s);
        }
        for (int id : numbers(o, "sea")) sea.add(id);
    }

    private static Warning warning(JSONObject o, String language) throws JSONException {
        Warning w = new Warning();
        w.id = o.getString("id");
        w.kind = o.getInt("kind");
        w.priority = o.getInt("p");
        w.store = o.getString("in").charAt(0);
        w.ids = numbers(o, "ids");
        w.from = numbers(o, "from");
        w.late = numbers(o, "late");
        w.hide = numbers(o, "hide");
        w.done = numbers(o, "done");
        w.by = numbers(o, "by");
        w.last = numbers(o, "last");
        w.needs = needs(o, "needs");
        JSONObject t = o.getJSONObject(o.has(language) ? language : "en");
        w.text = t.getString("text");
        w.one = t.has("one") ? t.getString("one") : null;
        w.more = t.has("more") ? t.getString("more") : null;
        return w;
    }
    private static List<Need> needs(JSONObject o, String key) throws JSONException {
        List<Need> to = new ArrayList<>();
        JSONArray a = o.optJSONArray(key);
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONArray l = a.getJSONArray(i);
            Need n = new Need();
            n.store = l.getString(0).charAt(0);
            n.any = new int[l.length() - 1];
            for (int k = 0; k < n.any.length; k++) n.any[k] = l.getInt(k + 1);
            to.add(n);
        }
        return to;
    }
    private static int[] numbers(JSONObject o, String key) throws JSONException {
        JSONArray a = o.optJSONArray(key);
        int[] to = new int[a == null ? 0 : a.length()];
        for (int i = 0; i < to.length; i++) to[i] = a.getInt(i);
        return to;
    }
    private static Set<Integer> set(JSONObject o, String key) throws JSONException {
        Set<Integer> to = new HashSet<>();
        for (int n : numbers(o, key)) to.add(n);
        return to;
    }
    private static int[] bits(String hex) {
        int[] to = new int[hex.length() / 8];
        for (int i = 0; i < to.length; i++) to[i] = (int) Long.parseLong(hex.substring(8 * i, 8 * i + 8), 16);
        return to;
    }

    private static boolean bit(int[] of, int n) { return n / 32 < of.length && (of[n / 32] >> (n % 32) & 1) != 0; }
    private boolean has(char store, int id) {
        switch (store) {
            case 's': return bit(story, id);
            case 'v': return bit(story, id) || bit(ever, id);       // the game takes some of these flags back: any save counts
            case 't': return bit(opened, id);
            case 'm': return beaten.contains(id);
            case 'w': return words.contains(id);
            case 'a': return learned.contains(id);
            default: throw new IllegalArgumentException("store " + store);
        }
    }
    /** All of them; nothing asked = yes. */
    private boolean on(int[] flags) {
        for (int f : flags) if (!bit(story, f)) return false;
        return true;
    }
    /** The same for a border that may not exist: nothing asked = no. */
    private boolean past(int[] flags) { return flags.length > 0 && on(flags); }
    private boolean met(List<Need> needs) {
        for (Need n : needs) {
            boolean any = false;
            for (int id : n.any) any |= has(n.store, id);
            if (!any) return false;
        }
        return true;
    }
    private boolean lost(Warning w) { return !past(w.done) && (past(w.late) || (!met(w.needs) && past(w.by))); }
    private List<Integer> missing(Warning w) {
        List<Integer> to = new ArrayList<>();
        for (int id : w.ids) if (!has(w.store, id)) to.add(id);
        return to;
    }
    private boolean shown(Warning w, List<Integer> missing) {
        return on(w.from) && !past(w.late) && !past(w.hide) && !past(w.done) && met(w.needs) && (w.ids.length == 0 || !missing.isEmpty());
    }

    /** The places whose names it needs, for the game: "area:number of its text", only ones where the player has been. */
    String areas() { return areas; }

    /** The progress of the achievements, as runtime/src/achievements.c keeps it (achievements.txt). */
    void goals(String kept) throws JSONException {
        Map<String, List<long[]>> all = new java.util.LinkedHashMap<>();
        List<Goal> to = new ArrayList<>();
        JSONObject texts = say.getJSONObject("goals");
        int part = 0;
        boolean hidden = false;
        for (String l : kept.split("\n")) {                   // goal <name> <type> <goal> <now> <when>
            String[] w = l.trim().split(" ");
            if (w.length != 6 || !w[0].equals("goal")) continue;
            long[] n = { Long.parseLong(w[3]), Long.parseLong(w[4]), Long.parseLong(w[5]) };
            if (!w[1].startsWith("scenario_")) { all.computeIfAbsent(w[1], k -> new ArrayList<>()).add(n); continue; }
            part++;
            if (n[2] == 0) hidden = true; else to.add(goal(count(say.getString("story"), part), 0, 0, true, true));
        }
        if (hidden) to.add(goal(say.getString("hidden"), 0, 0, true, false));      // only one: how many are left would tell how long the story is
        List<Goal> counted = new ArrayList<>();
        for (Map.Entry<String, List<long[]>> e : all.entrySet()) {
            if (!texts.has(e.getKey())) continue;
            List<long[]> l = e.getValue();
            l.sort((a, b) -> Long.compare(a[0], b[0]));
            boolean total = e.getKey().equals("treasure_box") || e.getKey().equals("picture_book");
            long[] top = l.get(l.size() - 1), next = top;
            if (!total) for (int i = l.size() - 1; i >= 0; i--) if (l.get(i)[2] == 0) next = l.get(i);
            Goal g = goal(count(texts.getString(e.getKey()), (int) next[0]), (int) Math.max(0, next[1]), next[0] > 1 ? (int) next[0] : 0, false, next[2] != 0);
            if (g.goal == 0) g.now = 0;
            counted.add(g);
        }
        totals.clear();
        for (String s : new String[] { "treasure_box", "picture_book" }) if (texts.has(s)) totals.add(texts.getString(s));
        counted.addAll(to);
        goals = counted;
    }
    private final Set<String> totals = new HashSet<>();
    private static Goal goal(String text, int now, int goal, boolean story, boolean earned) {
        Goal g = new Goal();
        g.text = text;
        g.now = now;
        g.goal = goal;
        g.story = story;
        g.earned = earned;
        return g;
    }
    private String count(String text, int n) { return text.replace("{n}", String.format(locale, "%,d", n)); }
    private String count(JSONArray oneMany, int n) throws JSONException { return count(oneMany.getString(n == 1 ? 0 : 1), n); }

    Screen look(String now, int level) throws JSONException {
        Screen s = new Screen();
        JSONObject o = new JSONObject(now);
        s.level = level;
        if (!o.optBoolean("loaded") || o.getInt("game") != game) { card = null; areas = ""; return s; }
        s.ready = true;
        story = bits(o.getString("s"));
        opened = bits(o.getString("t"));
        ever = bits(o.getString("v"));
        beaten = set(o, "m");
        words = set(o, "w");
        learned = set(o, "a");
        int map = o.getInt("map"), area = o.getInt("area");

        s.card = part();
        for (Warning w : warnings) {
            List<Integer> left = missing(w);
            if (shown(w, left)) (w.priority > 2 ? s.extra : s.lines).add(line(w, left));
        }
        // (as urgent as each other: in the order of the story)
        s.lines.sort((a, b) -> (a.last ? 0 : 1) - (b.last ? 0 : 1));
        while (s.lines.size() > LINES) s.lines.remove(LINES);
        for (Line l : s.lines) s.last |= l.last;

        Set<Integer> gone = new HashSet<>();
        for (Warning w : warnings) if (w.store == 't' && lost(w)) for (int id : w.ids) if (!bit(opened, id)) gone.add(id);
        places(s, o.getJSONObject("areas"), map, area, gone, level);

        if (level > COUNTS) hints(s, area);
        for (Goal g : goals) s.goals.add(goal(g.text, g.now, level < EVERYTHING && totals.contains(g.text) ? 0 : g.goal, g.story, g.earned));
        s.strip = strip(s);
        return s;
    }

    /** The first part that has begun and has not ended; between two parts, still the one before. */
    private String part() {
        boolean all = true;
        for (Card c : cards) {
            if (c.optional) continue;
            boolean done = past(c.to);
            if (!done && on(c.from)) return card = c.key;
            all &= done;
        }
        return all ? card = null : card;
    }

    /** One made for the place where the party is goes first, then the first of the list; a side trip only wins by its place. */
    private void hints(Screen s, int area) {
        List<Nudge> fit = new ArrayList<>(), trips = new ArrayList<>();
        Nudge first = null;
        for (Nudge n : nudges) {
            if (!met(n.from) || (!n.until.isEmpty() && met(n.until))) continue;
            (n.optional ? trips : fit).add(n);
            for (int a : n.areas) if (a == area && first == null) first = n;
        }
        if (first == null && !fit.isEmpty()) first = fit.get(0);
        fit.addAll(trips);
        for (Nudge n : fit) if (n == first) s.hint = n.says; else s.others.add(n.says);
    }

    private Line line(Warning w, List<Integer> left) throws JSONException {
        Line l = new Line();
        l.id = w.id;
        l.kind = w.kind;
        if (w.kind == ENEMY && !left.isEmpty() && sea.containsAll(left)) l.kind = SEA;
        l.left = w.kind == TODO ? 1 : left.size();
        l.all = w.kind == TODO ? 0 : w.ids.length;
        l.last = w.priority == 1 && on(w.last);
        l.text = count(left.size() == 1 && w.one != null ? w.one : w.text, left.size());
        l.more = w.more;
        return l;
    }

    private void places(Screen s, JSONObject names, int map, int area, Set<Integer> gone, int level) {
        Map<Integer, Place> all = new HashMap<>();
        Map<Integer, Spot> left = new java.util.LinkedHashMap<>();
        Set<Integer> seen = new HashSet<>();
        for (Chest c : chests) {
            Place p = all.computeIfAbsent(c.area, k -> new Place());
            if (seen.add(c.flag)) {
                p.all++;
                if (bit(opened, c.flag)) p.found++; else if (gone.contains(c.flag)) p.lost++; else p.canOpen = true;
            }
            if (c.area != area || bit(opened, c.flag) || gone.contains(c.flag)) continue;
            Spot t = left.get(c.flag);
            if (t != null && t.map == map) continue;           // (a chest can be on two versions of a map)
            t = new Spot();
            t.flag = c.flag;
            t.map = c.map;
            t.x = c.x;
            t.y = c.y;
            left.put(c.flag, t);
        }
        Place now = all.get(area);
        if (now != null) { s.found = now.found; s.all = now.all; s.left = left.size(); }
        if (level > COUNTS) for (Spot t : left.values()) { s.spots.add(t); if (t.map == map) s.here++; else s.elsewhere++; }

        StringBuilder ask = new StringBuilder();
        for (Site t : sites) {
            Place p = all.computeIfAbsent(t.area, k -> new Place());
            p.here = t.area == area;
            if (!p.here && p.found == 0 && !bit(story, t.visited) && !(t.closed >= 0 && bit(story, t.closed))) continue;
            ask.append(ask.length() > 0 ? " " : "").append(t.area).append(':').append(t.title);
            p.area = t.area;
            p.name = names.optString(String.valueOf(t.area), "");
            if (!p.name.isEmpty()) s.back.add(p);
        }
        areas = ask.toString();
    }

    private String strip(Screen s) throws JSONException {
        if (!s.last) return s.left > 0 ? count(say.getJSONArray("here"), s.left) : null;
        int[] n = new int[TODO + 1];
        for (Line l : s.lines) if (l.last) n[l.kind] += l.left;
        StringBuilder b = new StringBuilder();
        for (int k = 0; k < n.length; k++) if (n[k] > 0) b.append(b.length() > 0 ? ", " : "").append(count(say.getJSONArray("count").getJSONArray(k), n[k]));
        return say.getString("last").replace("{list}", b);
    }
}
