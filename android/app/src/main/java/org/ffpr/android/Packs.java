package org.ffpr.android;

import android.content.SharedPreferences;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** The packs for Magicite that lie in the folder of a game, which of them the player wants, and what became of their files (runtime/src/packs.c). */
final class Packs {
    /** What became of the files of one pack that the game has asked for: as the game's own, taken, refused; and why most of those were refused. */
    static final class Result { int same, taken, refused; String why = ""; }

    private Packs() { }

    /** Their names, in the order in which they count. */
    static List<String> in(File game, String name) {
        File[] d = new File(game, name + "_Data/StreamingAssets/Magicite").listFiles(File::isDirectory);
        Set<String> s = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        if (d != null) for (File f : d) if (!f.getName().startsWith(".") && f.getName().indexOf('\n') < 0) s.add(f.getName());
        return new ArrayList<>(s);
    }
    static Set<String> on(SharedPreferences p, String game) { return p.getStringSet("packs " + game, new HashSet<>()); }
    static void set(SharedPreferences p, String game, String pack, boolean on) {
        Set<String> s = new HashSet<>(on(p, game));        // (what comes from there must not be changed)
        if (on) s.add(pack); else s.remove(pack);
        p.edit().putStringSet("packs " + game, s).apply();
    }
    static final String LACKS = "extras.txt";
    /** The extras that did not work with this version of the game at its last start (runtime/src/managed.h), by their names there. */
    static Set<String> lacks(File userDir) {
        try { return new HashSet<>(Files.readAllLines(new File(userDir, LACKS).toPath(), StandardCharsets.UTF_8)); } catch (IOException e) { return new HashSet<>(); }       // (no such file: all of them worked)
    }
    /** W64_PACKS: those that are on and still there; null for none. */
    static String env(SharedPreferences p, File game, String name) {
        List<String> all = in(game, name);
        all.retainAll(on(p, name));
        return all.isEmpty() ? null : String.join("\n", all);
    }

    /** packs.txt of the last start, by the name of the pack. The last line about a file counts. */
    static Map<String, Result> read(File file) {
        Map<String, Result> to = new HashMap<>();
        List<Result> by = new ArrayList<>();
        Map<String, String[]> of = new HashMap<>();
        try (BufferedReader r = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
            for (String l; (l = r.readLine()) != null; ) {
                String[] w = l.split(" ", 4);
                if (w.length < 4) continue;
                if (w[0].equals("pack")) { Result n = new Result(); by.add(n); to.put(w[3], n); } else of.put(w[1] + " " + w[3], w);
            }
            Map<Result, Map<String, Integer>> why = new HashMap<>();
            for (String[] w : of.values()) {
                Result n = by.get(Integer.parseInt(w[1]));
                if (w[0].equals("S")) n.same++;
                else if (w[0].equals("T")) n.taken++;
                else { n.refused++; why.computeIfAbsent(n, k -> new HashMap<>()).merge(w[2], 1, Integer::sum); }
            }
            for (Map.Entry<Result, Map<String, Integer>> e : why.entrySet()) {
                int most = 0;
                for (Map.Entry<String, Integer> k : new java.util.TreeMap<>(e.getValue()).entrySet()) if (k.getValue() > most) { most = k.getValue(); e.getKey().why = k.getKey(); }
            }
        } catch (IOException | RuntimeException e) { return to; }       // (no such file yet, or one that was cut off: what there is)
        return to;
    }
}
