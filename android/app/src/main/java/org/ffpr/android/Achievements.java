package org.ffpr.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.Color;
import android.util.TypedValue;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The achievements of a game, as runtime/src/achievements.c leaves them in files/user/&lt;name&gt;/achievements.txt. The goals and the
 * progress come from the game. Its titles are on Steam, not in the game, so what each one asks is said here in our own words.
 */
final class Achievements {
    static final class Goal {
        String name;
        int type, goal, now;
        /** When it was earned, in seconds since 1970; 0 = not yet. */
        long when;
        /** How it came: 'n' by playing, 's' with a save, 'c' only because of a count of the account. */
        char how = 's';
        /** The account that is signed in has it, whether or not it was earned here. */
        boolean onSteam;
        boolean earned() { return when != 0 || onSteam; }
    }

    private Achievements() { }

    /** In the order of the game; empty until the game has been opened once. */
    static List<Goal> of(Context c, String game) {
        List<Goal> out = new ArrayList<>();
        File f = new File(Games.userDir(c, game), "achievements.txt");
        if (!f.isFile()) return out;
        SteamSync.State steam = Steam.view();
        SteamSync.Line account = steam.game(Steam.app(game));
        Map<String, Integer> own = new HashMap<>();       // (what was counted here: those lines come first)
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            // a real one is a few KB (achievements.c keeps 128 of each): a much bigger one could run the app out of memory
            if (f.length() > 64 * 1024) throw new IOException("too big: " + f.length() + " bytes");
            for (String l; (l = r.readLine()) != null; ) {
                String[] w = l.split(" ");
                if (w.length == 3 && w[0].equals("stat") && w[2].matches("\\d{1,9}")) own.put(w[1], Integer.parseInt(w[2]));
                if (w.length < 6 || w.length > 8 || !w[0].equals("goal")) continue;
                Goal g = new Goal();
                g.name = w[1];
                try {
                    g.type = Integer.parseInt(w[2]);
                    g.goal = Integer.parseInt(w[3]);
                    g.now = Integer.parseInt(w[4]);
                    g.when = Long.parseLong(w[5]);
                    if (w.length > 6 && w[6].length() == 1) g.how = w[6].charAt(0);
                    if (g.how == 'c' && !Steam.view().signedIn()) g.when = 0;     // (earned by the account, and it is gone)
                    if (account != null) {
                        g.onSteam = account.has(g.name + " " + g.goal);
                        if (SteamSync.countsOf(account.app).contains(g.name)) g.now = Math.max(g.now, Steam.count(c, game, g.name, own.getOrDefault(g.name, 0)));
                    }
                    out.add(g);
                } catch (NumberFormatException e) {     // only this line is lost, as in achievements.c
                    android.util.Log.w("ffpr", "achievements of " + game, e);
                }
            }
        } catch (IOException e) {
            android.util.Log.w("ffpr", "achievements of " + game, e);
        }
        return out;
    }

    /** The same list for the guide, in the lines that it reads: both say the same of each goal, also of what only Steam has. */
    static String lines(List<Goal> all) {
        StringBuilder s = new StringBuilder();
        for (Goal g : all) s.append("goal ").append(g.name).append(' ').append(g.type).append(' ').append(g.goal).append(' ').append(g.now).append(' ').append(g.earned() ? Math.max(1, g.when) : 0).append(' ').append(g.how).append('\n');
        return s.toString();
    }

    static int earned(List<Goal> all) {
        int n = 0;
        for (Goal g : all) if (g.earned()) n++;
        return n;
    }

    private static boolean story(Goal g) { return g.name.startsWith("scenario_"); }

    /** What it asks for. The ones of the story only say which part they are: the player may not have got there. */
    static String text(Context c, List<Goal> all, Goal g) {
        if (story(g)) {
            int part = 1;
            for (Goal o : all) if (o == g) break; else if (story(o)) part++;
            return c.getString(R.string.ach_story, part);
        }
        boolean secret = false;
        for (Goal o : all) secret |= o.name.equals(SECRET_SUMMONS);
        String t = text(c, g.name, g.type, g.goal, g.earned(), secret);
        return t != null ? t : g.goal > 1 ? g.name + " " + NumberFormat.getIntegerInstance().format(g.goal) : g.name;
    }
    private static final String SECRET_SUMMONS = "all_hidden_summon";
    /** The same words for the guide, which has none of its own for some of them. kept: the text of achievements.txt. */
    static Guide.Words words(Context c, String kept) {
        boolean secret = kept.contains("goal " + SECRET_SUMMONS + " ");
        return new Guide.Words() {
            @Override public String of(String name, int type, int goal, boolean earned) { return text(c, name, type, goal, earned, secret); }
        };
    }
    /** null: not one that we know. Until it is earned it names nobody and nothing that the player may not have met: those have a second
     *  text (_unmet). secretSummons: the game has some, with a goal of their own. */
    private static String text(Context c, String name, int type, int n, boolean earned, boolean secretSummons) {
        Resources r = c.getResources();
        String goal = NumberFormat.getIntegerInstance().format(n);
        switch (name) {
            case "all_achievement": return r.getString(R.string.ach_all);
            case "total_gil": return r.getString(R.string.ach_gil, goal);
            case "monster_hunt": return r.getString(R.string.ach_monsters, goal);
            case "picture_book": return r.getString(R.string.ach_bestiary, goal);
            case "treasure_box": return r.getString(R.string.ach_chests, goal);
            case "area_visit": return r.getString(R.string.ach_places);
            case "level_all": return r.getString(R.string.ach_level, goal);
            case "pazzle_play": return r.getString(R.string.ach_puzzle);
            case "word_master": return r.getString(R.string.ach_words);
            case "equip_skill_master": return r.getString(R.string.ach_weapon_skill);
            case "magic_skill_master": return r.getString(R.string.ach_spell_skill);
            // FF III counts the level of one job, FF V how many jobs are mastered
            case "job_master": return type == 17 ? r.getString(R.string.ach_job_level, goal) : r.getQuantityString(R.plurals.ach_jobs, n, n);
            case "get_hidden_item": return r.getString(R.string.ach_hidden_items);
            // FF IV asks for six chests, and two of them hold no weapon
            case "get_weapon": if (secretSummons) return r.getString(R.string.ach_guarded);
            case "get_sealed_weapon": return r.getString(earned ? R.string.ach_sealed : R.string.ach_sealed_unmet);
            case "all_summon": return r.getString(secretSummons ? R.string.ach_summons : R.string.ach_all_summons);     // (only FF IV has secret ones)
            case SECRET_SUMMONS: return r.getString(R.string.ach_secret_summons);
            case "get_hidden_job": return r.getString(R.string.ach_secret_job);
            case "ultimate_omega": return earned ? r.getString(R.string.ach_defeat, "Omega") : r.getString(R.string.ach_defeat_unmet);
            case "ultimate_dragon": return earned ? r.getString(R.string.ach_defeat, "Shinryu") : r.getString(R.string.ach_defeat_other_unmet);
            case "magic_learning": case "blue_magic_master": return r.getString(R.string.ach_blue_magic, goal);
            case "piano_master": return r.getString(R.string.ach_piano);
            case "coliseum_champion": return r.getString(earned ? R.string.ach_coliseum : R.string.ach_coliseum_unmet);
            case "machinery_master": return r.getString(earned ? R.string.ach_tools : R.string.ach_tools_unmet);
            case "magicite_collect": return r.getString(earned ? R.string.ach_magicite : R.string.ach_magicite_unmet, goal);
            case "monk_master": return r.getString(earned ? R.string.ach_blitz : R.string.ach_blitz_unmet);
            case "samurai_master": return r.getString(earned ? R.string.ach_bushido : R.string.ach_bushido_unmet);
            case "wild_master": return r.getString(earned ? R.string.ach_leap : R.string.ach_leap_unmet, goal);
            case "gambler_master": return r.getString(earned ? R.string.ach_slot : R.string.ach_slot_unmet);
            case "auction_battle": return r.getString(R.string.ach_auction);
            default: return null;
        }
    }
}
