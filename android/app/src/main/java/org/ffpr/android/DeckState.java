package org.ffpr.android;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** What the game says of itself at one moment (runtime/src/deck.c). */
final class DeckState {
    static final int MOVING = 1, PLAYER = 3, BATTLE = 13;

    static final class Unit {
        String name, ailments = "";
        int level, hp, maxHp, mp, maxMp;
        /** Magic in uses per level (FF I and III): left and most, of levels 1 to 8. */
        int[] uses;
        Known known;
        /** Whether what could be stolen from it was. */
        boolean robbed;
        /** Which one of the enemies it is, also when others have gone; without an answer to that, its place. */
        long unit;
    }
    static final class Trait { String name = ""; int kind, money, most; boolean twice, note; }
    static final class Known {
        int id;
        List<Trait> weak, resist, immune, absorb, steal, drop;
    }
    static final class Icon { float x, y; int type; }
    /** A place on the map of the world. */
    static final class Town { float x, y; boolean visited; String name; }
    /** A help that the game itself offers: on or off, or how many times more. */
    static final class Boost { String id, name; boolean onOff; float value; }
    static final class Item { String name, about; int count, equipped, type; }

    /** One who acts now, has chosen, or waits for its gauge (fill, in hundredths): whose it is, and which act, 0 for none yet. */
    static final class Turn {
        static final int WAITS = 0, NEXT = 1, ACTS = 2;
        long who, act;
        boolean foe;
        int state, fill;
        String name = "";
    }

    int state = -1, gil, steps;
    long seconds;
    /** How many times as fast the game goes now, 0 = as always. */
    float fast;
    String place = "";
    final List<Unit> party = new ArrayList<>();
    List<Unit> foes = new ArrayList<>();
    /** Who acts next, in the order of the game; empty where it is not told. foesAs: the enemies as the game has said them, only beside it. */
    final List<Turn> line = new ArrayList<>();
    String foesAs = "";
    final List<Icon> icons = new ArrayList<>();
    final List<Town> towns = new ArrayList<>();
    /** The picture of the map (0 = none), its size, where the party is on it and which way it looks; scale = its pixels per pixel of the game. */
    int picture, mapW, mapH;
    /** The game's own number of that map. */
    int mapId;
    float x, y, dx, dy, scale = 1;
    final List<Boost> boosts = new ArrayList<>();
    /** The game's own words: "hp", "mp", "lv" (empty in FF II, which has no levels), "gil", "keys", the multipliers ("x0", "x0.5"…),
     *  and how the bestiary calls its lines: "weak", "resist", "immune", "absorb", "steal", "drop", "none" (empty where that game has none). */
    JSONObject words = new JSONObject();

    boolean playing() { return !party.isEmpty(); }

    static DeckState parse(String json) throws JSONException {
        JSONObject o = new JSONObject(json);
        DeckState s = new DeckState();
        s.state = o.optInt("state", -1);
        s.place = o.optString("place");
        s.gil = o.optInt("gil");
        s.steps = o.optInt("steps");
        s.seconds = o.optLong("time");
        s.fast = (float) o.optDouble("fast", 0);
        units(o.optJSONArray("party"), s.party);
        units(o.optJSONArray("foes"), s.foes);
        JSONArray turns = o.optJSONArray("line");
        if (turns != null) {
            s.foesAs = String.valueOf(o.opt("foes"));
            for (int i = 0; i < turns.length(); i++) turn(turns.getJSONArray(i), o.optJSONArray("party"), s);
        }
        JSONObject m = o.optJSONObject("map");
        if (m != null) {
            s.picture = m.getInt("pic");
            s.mapId = m.optInt("id");
            s.mapW = m.getInt("w");
            s.mapH = m.getInt("h");
            s.scale = (float) m.getDouble("k");
            s.x = (float) m.getDouble("x");
            s.y = (float) m.getDouble("y");
            s.dx = (float) m.getDouble("dx");
            s.dy = (float) m.getDouble("dy");
            JSONArray a = m.getJSONArray("ic");
            for (int i = 0; i < a.length(); i++) {
                Icon c = new Icon();
                c.x = (float) a.getJSONArray(i).getDouble(0);
                c.y = (float) a.getJSONArray(i).getDouble(1);
                c.type = a.getJSONArray(i).getInt(2);
                s.icons.add(c);
            }
            a = m.optJSONArray("towns");
            for (int i = 0; a != null && i < a.length(); i++) {
                JSONArray t = a.getJSONArray(i);
                Town c = new Town();
                c.x = (float) t.getDouble(0);
                c.y = (float) t.getDouble(1);
                c.visited = t.getInt(3) != 0;
                c.name = t.getString(4);
                s.towns.add(c);
            }
        }
        if (o.has("words")) s.words = o.getJSONObject("words");
        JSONArray l = o.optJSONArray("boosts");
        for (int i = 0; l != null && i < l.length(); i++) {
            Boost b = new Boost();
            b.id = l.getJSONArray(i).getString(0);
            b.onOff = l.getJSONArray(i).getInt(1) != 0;
            b.value = (float) l.getJSONArray(i).getDouble(2);
            b.name = l.getJSONArray(i).getString(3);
            s.boosts.add(b);
        }
        return s;
    }

    private static void turn(JSONArray a, JSONArray party, DeckState s) throws JSONException {
        Turn t = new Turn();
        t.who = a.getLong(0);
        t.act = a.getLong(1);
        t.foe = a.getInt(2) != 0;
        int place = a.getInt(3);
        if (!t.foe) for (int i = 0; party != null && i < party.length(); i++) if (party.getJSONObject(i).optInt("id", -1) == place) t.name = s.party.get(i).name;
        if (t.foe && place >= 0 && place < s.foes.size()) t.name = s.foes.get(place).name;
        t.state = a.getInt(4);
        t.fill = a.getInt(5);
        if (!t.name.isEmpty()) s.line.add(t);
    }
    private static void units(JSONArray a, List<Unit> to) throws JSONException {
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            Unit u = new Unit();
            u.name = o.getString("n");
            u.unit = o.optLong("u", i + 1);
            u.level = o.getInt("lv");
            u.hp = o.getInt("hp");
            u.maxHp = o.getInt("mhp");
            u.mp = o.getInt("mp");
            u.maxMp = o.getInt("mmp");
            u.ailments = o.getJSONArray("st").join(", ").replace("\"", "");
            JSONArray l = o.optJSONArray("use");
            if (l != null) {
                u.uses = new int[l.length()];
                for (int k = 0; k < u.uses.length; k++) u.uses[k] = l.getInt(k);
            }
            u.known = known(o.optJSONObject("k"));
            u.robbed = o.optInt("robbed") != 0;
            to.add(u);
        }
    }
    private static Known known(JSONObject o) throws JSONException {
        if (o == null) return null;
        Known k = new Known();
        k.id = o.getInt("id");
        k.weak = elements(o.getJSONArray("weak"));
        k.resist = elements(o.getJSONArray("resist"));
        k.immune = elements(o.getJSONArray("immune"));
        k.absorb = elements(o.getJSONArray("absorb"));
        JSONArray states = o.getJSONArray("states");
        for (int i = 0; i < states.length(); i++) {
            Trait t = new Trait();
            t.name = states.getString(i);
            boolean had = false;
            for (Trait e : k.resist) had |= e.name.equals(t.name);      // WHY: instant death is an element and a status in some of the games
            if (!had) k.resist.add(t);
        }
        k.steal = things(o.getJSONArray("steal"));
        k.drop = things(o.getJSONArray("drop"));
        return k;
    }
    private static List<Trait> elements(JSONArray a) throws JSONException {
        List<Trait> to = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            Trait t = new Trait();
            t.kind = a.getJSONArray(i).getInt(0);
            t.twice = a.getJSONArray(i).getInt(1) == 2;
            t.name = a.getJSONArray(i).getString(2);
            to.add(t);
        }
        return to;
    }
    private static List<Trait> things(JSONArray a) throws JSONException {
        List<Trait> to = new ArrayList<>();
        Trait gil = null;
        for (int i = 0; i < a.length(); i++) {
            int money = a.getJSONArray(i).getInt(0);
            Trait t = money > 0 && gil != null ? gil : new Trait();
            t.name = a.getJSONArray(i).getString(1);
            t.money = t.money == 0 ? money : Math.min(t.money, money);
            t.most = Math.max(t.most, money);
            if (money > 0) gil = t; else to.add(t);
        }
        if (gil != null) to.add(gil);
        return to;
    }

    static List<Item> items(String json, String which) throws JSONException {
        List<Item> to = new ArrayList<>();
        JSONArray a = new JSONObject(json).optJSONArray(which);
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            Item t = new Item();
            t.name = o.getString("n");
            t.about = o.getString("d");
            t.count = o.getInt("c");
            t.equipped = o.getInt("e");
            t.type = o.getInt("t");
            to.add(t);
        }
        return to;
    }
}
