package org.ffpr.android;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

/** The six games as the pages show them: what is on the device and what has been earned. Read from the storage, so never on the main thread. */
final class Library {
    static final class Entry {
        final int n;
        final String name;
        /** Null: not on the device. */
        Games.Game game;
        List<Achievements.Goal> goals = new ArrayList<>();
        int earned;
        /** The player has seen the end of it, so nothing of it is a secret. */
        boolean finished;
        Entry(int n) { this.n = n; name = Games.KNOWN[n - 1]; }
        boolean here() { return game != null; }
        /** Whole, and not an old version. */
        boolean ready() { return game != null && game.complete && !game.old; }
    }
    /** Which part of the story of each game is its end ("scenario_7"); the numbers after it are something on the way. */
    private static final int[] END = { 7, 10, 10, 10, 12, 11 };

    final Entry[] six = new Entry[6];
    /** What is there beside the six: a second copy, or a game with another name. */
    final List<Games.Game> others = new ArrayList<>();

    static Library read(Context c) {
        Library l = new Library();
        for (int n = 1; n <= 6; n++) l.six[n - 1] = new Entry(n);
        for (Games.Game g : Games.list(c)) {
            int i = Games.order(g.name);
            if (i < 6 && l.six[i].game == null) l.six[i].game = g; else l.others.add(g);
        }
        for (Entry e : l.six) {
            e.goals = Achievements.of(c, e.name);
            e.earned = Achievements.earned(e.goals);
            for (Achievements.Goal g : e.goals) if (g.name.equals("scenario_" + END[e.n - 1]) && g.earned()) e.finished = true;
        }
        return l;
    }
    Entry of(int n) { return six[n - 1]; }
    boolean empty() { for (Entry e : six) if (e.here()) return false; return others.isEmpty(); }

    /** The one with a number that is closest to being reached. Before the end of a game only the ones that every game has. */
    static Achievements.Goal closest(Entry e) {
        Achievements.Goal best = null;
        for (Achievements.Goal g : e.goals) if (!g.earned() && g.goal > 1 && g.now > 0 && (plain(g.name) || e.finished) && (best == null || part(g) > part(best))) best = g;
        return best;
    }
    static double part(Achievements.Goal g) { return Math.min(1, Math.max(0, g.now) / (double) Math.max(1, g.goal)); }
    /** The goals that all six games have, and that tell nothing of any. */
    static boolean plain(String name) {
        switch (name) {
            case "level_all": case "monster_hunt": case "treasure_box": case "picture_book": case "total_gil": case "area_visit": case "all_achievement": return true;
            default: return false;
        }
    }
}
