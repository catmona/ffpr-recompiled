package org.ffpr.android;

import org.ffpr.android.SteamWire.In;
import org.ffpr.android.SteamWire.Out;
import org.ffpr.android.SteamWire.Packet;
import org.ffpr.android.SteamWire.Schema;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * What goes to Steam and what comes from it, once the player has signed in: achievements, counts and "playing". Without a sign-in it
 * never connects. It only adds: a bit that Steam has stays, and a count only goes up. Every method can be called from any thread and
 * returns at once; the work is done by one thread, the worker, and view() says how things are.
 */
final class SteamSync implements SteamLink.Owner, SteamLogin.Owner {
    static final int[] APPS = { 1173770, 1173780, 1173790, 1173800, 1173810, 1173820 };

    /** What the sync needs from the app. All of it is called on the worker. */
    interface Host {
        /** What runtime/src/achievements.c wrote of a game. */
        File progress(int app);
        /** Where runtime/src/achievements.c looks for the counts that Steam has. */
        File counts(int app);
        /** The games that are on this device. */
        List<Integer> games();
        String device();
        /** Whether the orders of a test are going to play this game. */
        boolean orders(int app);
        void changed();
        /** Goals ("name goal") that a save had brought and that have been earned by playing now: new on Steam, but not in the list of the
         *  device, so the game says nothing of them. */
        void won(int app, List<String> goals);
        /** Never a name of an account, nor a token, nor what Steam says in words. */
        void log(String s);
    }

    enum Status { OUT, CONNECTING, LOGIN, ON, OFF }
    enum Say { NOTHING, LOST, PAUSED, RETRYING, EXPIRED, REFUSED, ELSEWHERE, WRONG_PASSWORD, THROTTLED, TIMED_OUT, FAILED, SIGNED_OUT, LEFT_BEHIND }

    static final class Line {
        int app, onSteam = -1, total, here, waiting;
        /** What the question is about: goals ("name goal") and counts ("#name value"). If the player has said no to all of it, those. */
        Set<String> items = new LinkedHashSet<>();
        /** Something of it is new since the last time that the player was asked. */
        boolean ask;
        boolean notOwned, test;
        /** The achievements that the account had when Steam was last asked, by Steam's names. */
        Set<String> there = Collections.emptySet();
        /** Whether it had a goal of the game ("name goal"). */
        boolean has(String goal) { return nameOf(goal, there) != null; }
        /** How many achievements are in items; the rest are counts. */
        int held() { int n = 0; for (String s : items) if (!s.startsWith("#")) n++; return n; }
    }
    /** How things are; it does not change once made. */
    static final class State {
        Status status = Status.OUT; Say say = Say.NOTHING; int result; String account;
        /** While signing in. */
        String qr, mail; boolean approve, wrong; int code;
        /** The game that is said to be played, whether Steam has confirmed it, and whether the account plays somewhere else. */
        int playing; boolean confirmed, blocked;
        long checked;
        /** What there is to remember could not be written. */
        boolean unsaved;
        List<Line> games = new ArrayList<>();
        Line game(int app) { for (Line l : games) if (l.app == app) return l; return null; }
        boolean signedIn() { return account != null; }
    }

    /** achievements.txt. */
    static final class Progress {
        /** Of the counts that only Steam keeps, what was counted on this device; of the others, the most that the game ever said. */
        final Map<String, Integer> stats = new TreeMap<>();
        /** How much of a count came with a save. */
        final Map<String, Integer> saved = new TreeMap<>();
        /** Of the others, in the present run (since the last load or new game): {at its start, now}. */
        final Map<String, int[]> play = new TreeMap<>();
        /** When that run began, and since when there is the file; 0 = it does not say. */
        long run, born;
        /** "name goal" of the ones that are earned, and when it was last by playing (after the baseline of the save that is loaded), 0 = never.
         *  The ones that the game only counts as earned because of a number of the account are not here. */
        final Map<String, Integer> earned = new LinkedHashMap<>();
        /** Orders of a test have played this game: nothing of it is the player's. */
        boolean test;

        /** Null: there is nothing to read, or it cannot be read. */
        static Progress read(File f) {
            Progress p = new Progress();
            if (f == null || !f.isFile() || f.length() > 64 * 1024) return null;
            try {
                for (String l : Files.readAllLines(f.toPath(), StandardCharsets.UTF_8)) {
                    String[] w = l.split(" ");
                    try {
                        if (w[0].equals("test")) p.test = true;
                        else if (w[0].equals("stat") && w.length == 3) p.stats.put(w[1], Integer.parseInt(w[2]));
                        else if (w[0].equals("save") && w.length == 3) p.saved.put(w[1], Integer.parseInt(w[2]));
                        else if (w[0].equals("play") && w.length == 4) p.play.put(w[1], new int[] { Integer.parseInt(w[2]), Integer.parseInt(w[3]) });
                        else if (w[0].equals("run") && w.length == 2) p.run = Long.parseLong(w[1]);
                        else if (w[0].equals("born") && w.length == 2) p.born = Long.parseLong(w[1]);
                        else if (w[0].equals("goal") && w.length >= 6 && Long.parseLong(w[5]) != 0 && !(w.length > 6 && w[6].equals("c")))
                            p.earned.put(w[1] + " " + Integer.parseInt(w[3]), w.length > 6 && w[6].equals("n") ? (int) Math.min(Integer.MAX_VALUE, Long.parseLong(w[w.length > 7 ? 7 : 5])) : 0);
                    } catch (NumberFormatException ignored) { }     // (only this line is lost)
                }
            } catch (IOException | java.io.UncheckedIOException e) { return null; }
            return p.test || p.born != 0 || p.run != 0 || !p.stats.isEmpty() || !p.earned.isEmpty() ? p : null;
        }
    }

    /** Steam's name of a goal of the game: its id, or its id and the goal when one id has several (and level_all, wild_master and
     *  blue_magic_master, that have one). Steam's own list decides; null when it has neither. */
    static String nameOf(String goal, Set<String> names) {
        int sp = goal.indexOf(' ');
        String id = goal.substring(0, sp), long_ = id + "_" + goal.substring(sp + 1);
        return names.contains(id) ? id : names.contains(long_) ? long_ : null;
    }

    /** The counts that only Steam keeps: the game goes on from its number. The other ones come from the save. */
    static List<String> countsOf(int app) {
        return app <= APPS[2] ? Arrays.asList("monster_hunt", "total_gil") : Arrays.asList("monster_hunt");
    }

    /** Steam says no, instead of "not now". */
    static boolean isNo(int result) {
        switch (result) { case 1: case 3: case 10: case 16: case 20: case 22: case 48: case 84: return false; default: return true; }
    }

    /** The one for having all the others. */
    private static final String ALL = "all_achievement", ALL_GOAL = ALL + " 0";
    private static final int TRIES = 8;
    /** Seconds before each new try: 30 and twice as long each time, up to 10 minutes. */
    static int retryAfter(int attempt) { return attempt >= TRIES ? -1 : Math.min(600, 30 << attempt); }

    private final class App {
        final int id;
        /** Goals ("name goal"): all that were ever looked at, the ones to send, and the ones that need a yes. ALL_GOAL is never held. */
        final Set<String> seen, queue, held;
        /** Items of the question that were shown and left for later, and the ones that the player does not want to send. */
        final Set<String> asked, no;
        /** Counts, by name. first: what this device had when the account signed in; yes: up to where the player has said yes;
         *  mark: of a count that only Steam keeps, how much of what was counted here is already in Steam's number. */
        final Map<String, Integer> first, yes, mark;
        /** By goal: when it was earned by playing, as far as that has been dealt with. */
        final Map<String, Integer> played;
        /** What was last asked of Steam for such a count, and the mark for when Steam has it. */
        final Map<String, Integer> aim, then;
        /** Steam has been asked about all that is held. */
        boolean checked;
        int onSteam, total;
        /** Which those on Steam are. Never changed, only replaced: the thread of the screen reads it. */
        Set<String> there;
        Schema schema; Map<Integer, Integer> values = new HashMap<>(); long crc;
        /** Whether the account has the game, by its ticket. Null: Steam has not said yet. */
        Boolean owned;
        boolean noCounts;
        Progress p = new Progress();
        long read = -1;

        App(int id) {
            this.id = id;
            seen = store.set(id + ".seen"); queue = store.set(id + ".queue"); held = store.set(id + ".held");
            asked = store.set(id + ".asked"); no = store.set(id + ".no");
            first = store.numbers(id + ".first"); yes = store.numbers(id + ".yes"); mark = store.numbers(id + ".mark");
            played = store.numbers(id + ".played");
            aim = store.numbers(id + ".aim"); then = store.numbers(id + ".then");
            checked = store.get(id + ".checked") != null;
            there = Collections.unmodifiableSet(store.set(id + ".there"));
            String[] n = String.valueOf(store.get(id + ".steam")).split("/");
            try { onSteam = Integer.parseInt(n[0]); total = Integer.parseInt(n[1]); } catch (RuntimeException e) { onSteam = -1; }
        }
        void save() {
            store.set(id + ".seen", seen); store.set(id + ".queue", queue); store.set(id + ".held", held);
            store.set(id + ".asked", asked); store.set(id + ".no", no);
            store.numbers(id + ".first", first); store.numbers(id + ".yes", yes); store.numbers(id + ".mark", mark);
            store.numbers(id + ".played", played);
            store.numbers(id + ".aim", aim); store.numbers(id + ".then", then);
            store.set(id + ".checked", checked ? "1" : null);
            store.set(id + ".there", there);
            store.set(id + ".steam", onSteam < 0 ? null : onSteam + "/" + total);
            store.save();
        }

        /** The account has just signed in: all that is here is from before. */
        void meet() {
            if (store.get(id + ".since") == null) { store.set(id + ".since", "" + System.currentTimeMillis() / 1000); store.save(); read = -1; look(true); }
            else look();
        }
        private long since() { return Long.parseLong(store.get(id + ".since")); }

        void look() { look(false); }
        /** What the game has written. What was earned by playing since the sign-in is sent without a question, also when a save had brought
         *  it before and whatever was answered then: that was about the save. */
        private void look(boolean signIn) {
            File f = host.progress(id);
            long now = f != null ? f.lastModified() * 31 + f.length() : 0;
            if (now == read) return;
            Progress next = Progress.read(f);
            if (next == null) return;           // (what is known stays, and it is tried again)
            read = now;
            p = next;
            if (p.test) return;
            if (store.get(id + ".met") == null) {
                // The first look. It can come long after the sign-in, if the file was not there or could not be read: one that was
                // there before, or does not say since when, is from before all the same
                store.set(id + ".met", "1");
                if (signIn || p.born <= since()) {
                    first.putAll(p.stats);
                    mark.putAll(p.stats);
                    mark.keySet().retainAll(countsOf(id));
                    if (signIn) played.putAll(p.earned);          // (whatever their times: the clock may have been ahead)
                }
                store.save();
            }
            boolean any = false;
            for (Map.Entry<String, Integer> e : p.earned.entrySet()) {
                String g = e.getKey();
                if (g.equals(ALL_GOAL)) continue;
                if (e.getValue() > played.getOrDefault(g, 0) && e.getValue() > since()) {
                    any = true;
                    played.put(g, e.getValue());
                    seen.add(g);
                    mine(g);
                } else if (seen.add(g)) { any = true; held.add(g); checked = false; }
            }
            if (any) save();
            tell();
        }
        /** What waited for a yes, or had been declined, is not on Steam, and it is not new in the list of the device. */
        private final List<String> news = new ArrayList<>();
        private void tell() { if (!news.isEmpty()) host.won(id, new ArrayList<>(news)); news.clear(); }
        private void mine(String g) {
            boolean waited = held.remove(g);
            no.remove(g);
            if (schema != null && has(g)) return;
            queue.add(g);
            if (waited && !Boolean.FALSE.equals(owned)) news.add(g);
        }

        /** The goals of the counts that only Steam keeps: the game says each of them once, and that can have been long ago, with monsters
         *  from before the sign-in. What was counted since can get there again. */
        private void reached() {
            for (String n : countsOf(id)) if (!p.test && p.stats.containsKey(n) && schema.counts.containsKey(n) && goalOf(n) > steams(n))
                for (String a : schema.achievements.keySet()) if (a.startsWith(n + "_")) {
                    String goal = a.substring(n.length() + 1);
                    if (goal.matches("\\d{1,9}") && Integer.parseInt(goal) <= goalOf(n)) mine(n + " " + goal);
                }
        }
        /** Whether Steam has all the others, or will have them with these. */
        private boolean allWith(Set<String> goals) {
            Set<String> names = schema.achievements.keySet(), with = new LinkedHashSet<>();
            for (String g : goals) with.add(nameOf(g, names));
            for (String n : names) if (!n.equals(ALL) && !with.contains(n) && !on(schema.achievements.get(n))) return false;
            return names.contains(ALL);
        }

        /** What Steam has of a count. */
        private int steams(String name) { int[] at = schema.counts.get(name); return values.getOrDefault(at[0], at[1]); }
        private boolean only(String name) { return countsOf(id).contains(name); }

        /** The counts that need a yes: what came with a save, or was here before the sign-in, and is more than Steam has. */
        private Map<String, Integer> oldCounts() {
            Map<String, Integer> out = new TreeMap<>();
            if (schema != null && !p.test && !noCounts) for (String n : p.stats.keySet()) if (schema.counts.containsKey(n)) {
                int old = Math.max(first.getOrDefault(n, 0), only(n) ? 0 : p.saved.getOrDefault(n, 0));
                if (old > steams(n) && old > yes.getOrDefault(n, 0)) out.put(n, old);
            }
            return out;
        }
        /** What Steam's number of a count should be, as far as the player has agreed to it. */
        private int goalOf(String n) {
            int here = p.stats.get(n), steam = steams(n), old = first.getOrDefault(n, 0);
            if (!only(n)) {
                // (others may have had more: then this run counts, if it did not begin with anything that needs a yes)
                if (!oldCounts().containsKey(n)) return here;
                int[] now = p.play.get(n);
                return now != null && p.run > since() && now[0] <= Math.max(steam, yes.getOrDefault(n, 0)) ? Math.max(steam, now[1]) : steam;
            }
            int sum = steam + Math.max(0, here - mark.getOrDefault(n, 0));
            return old == 0 || old <= yes.getOrDefault(n, 0) ? Math.max(sum, here) : sum;
        }

        private boolean has(String goal) {
            int[] at = schema.achievements.get(nameOf(goal, schema.achievements.keySet()));
            return at != null && on(at);
        }
        private boolean on(int[] at) { return (values.getOrDefault(at[0], 0) >>> at[1] & 1) != 0; }
        /** Takes out what Steam has already, and the names that it does not know. */
        private void prune(Set<String> of) {
            for (Iterator<String> i = of.iterator(); i.hasNext(); ) {
                String g = i.next();
                boolean unknown = nameOf(g, schema.achievements.keySet()) == null;
                if (unknown) host.log("steam: " + id + " has no achievement " + g);
                if (unknown || has(g)) i.remove();
            }
        }

        void take(In b) throws IOException {
            byte[] s = b.bytes(4);
            if (s.length > 0) schema = new Schema(s);
            if (schema == null) throw new IOException("no list of achievements");
            crc = b.num(3, 0);
            values = new HashMap<>();
            for (In v : b.all(5)) values.put((int) v.num(1, 0), (int) v.num(2, 0));
            total = schema.achievements.size();
            Set<String> now = new TreeSet<>();
            for (Map.Entry<String, int[]> a : schema.achievements.entrySet()) if (on(a.getValue())) now.add(a.getKey());
            there = Collections.unmodifiableSet(now);
            onSteam = now.size();
            look();
            for (String n : countsOf(id)) if (schema.counts.containsKey(n) && aim.containsKey(n)) {
                if (steams(n) >= aim.get(n)) mark.put(n, then.getOrDefault(n, 0));
                aim.remove(n);
                then.remove(n);
            }
            StringBuilder c = new StringBuilder();
            for (String n : countsOf(id)) if (schema.counts.containsKey(n))
                c.append("stat ").append(n).append(' ').append(steams(n)).append(' ').append(mark.getOrDefault(n, 0)).append('\n');
            if (!SteamStore.write(host.counts(id), c.toString())) host.log("steam: cannot write the counts of " + id);
            prune(queue);
            prune(held);
            reached();
            tell();
            // (reached only with what was counted here before the sign-in)
            for (Iterator<String> i = queue.iterator(); i.hasNext(); ) {
                String g = i.next(), n = g.substring(0, g.indexOf(' '));
                int goal = Integer.parseInt(g.substring(g.indexOf(' ') + 1));
                if (only(n) && p.stats.containsKey(n) && schema.counts.containsKey(n) && goalOf(n) < goal && yes.getOrDefault(n, 0) < goal) { i.remove(); held.add(g); }
            }
            // It goes with the last of the others. What the game says of it does not count: it takes the ones that were declined for earned
            boolean all = allWith(queue);
            if (!all) queue.remove(ALL_GOAL); else if (!queue.isEmpty() && !has(ALL_GOAL)) queue.add(ALL_GOAL);
            checked = true;
            save();
        }

        /** What to store: each number whole, with all that Steam has in it. */
        Map<Integer, Integer> changes() {
            Map<Integer, Integer> out = new TreeMap<>();
            if (p.test) return out;
            for (String g : queue) {
                int[] at = schema.achievements.get(nameOf(g, schema.achievements.keySet()));
                out.put(at[0], out.getOrDefault(at[0], values.getOrDefault(at[0], 0)) | 1 << at[1]);
            }
            if (!noCounts) for (String n : p.stats.keySet()) if (schema.counts.containsKey(n) && goalOf(n) > steams(n)) out.put(schema.counts.get(n)[0], goalOf(n));
            return out;
        }
        /** Written down before it is sent: a process that ends in between must not count the same monsters twice. */
        void sending(Map<Integer, Integer> c) {
            for (String n : countsOf(id)) if (schema.counts.containsKey(n) && c.containsKey(schema.counts.get(n)[0])) {
                aim.put(n, c.get(schema.counts.get(n)[0]));
                then.put(n, p.stats.get(n));
            }
            save();
        }
        void answer(Set<String> items, boolean send) {
            for (String i : items) {
                String n = i.substring(i.startsWith("#") ? 1 : 0, i.indexOf(' '));
                int v = Integer.parseInt(i.substring(i.indexOf(' ') + 1));
                if (!send) { no.add(i); continue; }
                no.remove(i);
                if (i.startsWith("#") || only(n)) yes.merge(n, v, Math::max);
                if (held.remove(i) || i.equals(ALL_GOAL)) queue.add(i);
            }
            save();
        }
        boolean toSend() { return !p.test && !queue.isEmpty() && !Boolean.FALSE.equals(owned); }
        /** Whether asking Steam again could lead to something. */
        boolean worth() { return toSend() || schema != null && !changes().isEmpty(); }

        Line line() {
            Line l = new Line();
            l.app = id; l.onSteam = onSteam; l.total = total; l.here = p.earned.size(); l.waiting = queue.size();
            l.notOwned = Boolean.FALSE.equals(owned);
            l.test = p.test;
            if (!l.notOwned) l.there = there;
            if (l.test || l.notOwned || !checked) return l;
            Set<String> all = new LinkedHashSet<>(held);
            oldCounts().forEach((n, v) -> all.add("#" + n + " " + v));
            l.items.addAll(all);
            l.items.removeAll(no);
            l.ask = !asked.containsAll(l.items);
            if (l.items.isEmpty()) l.items = all;
            if (schema == null || has(ALL_GOAL)) return l;
            Set<String> with = new LinkedHashSet<>(l.items);
            with.addAll(queue);
            if (!allWith(with) || l.items.isEmpty() && (!p.earned.containsKey(ALL_GOAL) || queue.contains(ALL_GOAL))) return l;
            if (l.items.isEmpty()) l.ask = !asked.contains(ALL_GOAL) && !no.contains(ALL_GOAL);
            l.items.add(ALL_GOAL);
            return l;
        }
    }

    private static final int ONLINE = 1, OWN_GAME = 1 | 2 | 16 | 256 | 512, IDLE_S = 60, EXTRA_WAITS = 4, COUNTS_S = 300, FIRST_WAIT_S = 5, LONGEST_WAIT_S = 120, HOLDS_S = 60;

    private final Host host;
    private final SteamLink.Net net;
    private final long second;
    private final ScheduledThreadPoolExecutor worker;
    private SteamStore store;
    private volatile State view = new State();

    private final Map<Integer, App> apps = new LinkedHashMap<>();
    private SteamLink link;
    private SteamLogin login;
    /** held: the connection has lasted for a while. */
    private boolean on, held, page, quiet, blocked;
    private int front, announced, busy, turn, attempt, drops, waitS = FIRST_WAIT_S;
    private boolean confirmed;
    private long checkedAt;
    private final Set<Integer> todo = new LinkedHashSet<>();
    private Say say = Say.NOTHING; private int result;
    private Future<?> again, idle, retry, holds;

    /** second: how long one lasts, in milliseconds (the tests are in a hurry). */
    SteamSync(Host host, SteamLink.Net net, File file, SteamStore.Seal seal, long second) {
        this.host = host; this.net = net; this.second = second;
        worker = new ScheduledThreadPoolExecutor(1, r -> { Thread t = new Thread(r, "steam-work"); t.setDaemon(true); return t; });
        worker.setRemoveOnCancelPolicy(true);
        worker.setRejectedExecutionHandler(new ThreadPoolExecutor.DiscardPolicy());        // (after stop)
        run(() -> {
            store = new SteamStore(file, seal);
            if (store.token() != null) for (int a : APPS) if (host.progress(a) != null || store.get(a + ".steam") != null) app(a).meet();
        });
        run(() -> later(COUNTS_S, this::countsAgain));
    }

    State view() { return view; }
    void stop() { run(() -> { if (link != null) link.close(); worker.shutdownNow(); }); }

    private void run(Runnable r) {
        worker.execute(() -> {
            try { r.run(); } catch (RuntimeException e) { host.log("steam: " + e.getClass().getSimpleName()); }
            show();
        });
    }
    @Override public void later(double seconds, Runnable r) { after(seconds, r); }
    private Future<?> after(double seconds, Runnable r) { return worker.schedule(() -> run(r), (long) (seconds * second), TimeUnit.MILLISECONDS); }
    private static void cancel(Future<?> f) { if (f != null) f.cancel(false); }

    private App app(int id) { return apps.computeIfAbsent(id, App::new); }
    private boolean signedIn() { return store.token() != null; }
    private boolean wanted() { return front != 0 || page || login != null; }

    private void show() {
        State v = new State();
        v.account = signedIn() ? store.account() : null;
        v.status = login != null ? Status.LOGIN : !signedIn() ? Status.OUT : on ? Status.ON : link != null ? Status.CONNECTING : Status.OFF;
        v.say = say; v.result = result;
        if (login != null) { v.qr = login.qr; v.mail = login.mail; v.approve = login.approve; v.wrong = login.wrong; v.code = login.code; }
        v.playing = announced; v.confirmed = confirmed; v.blocked = blocked; v.checked = checkedAt; v.unsaved = store.stale;
        if (signedIn()) for (int a : APPS) if (apps.containsKey(a)) v.games.add(apps.get(a).line());
        view = v;
        host.changed();
    }
    private void say(Say s, int r) { say = s; result = r; }

    /* ---- what the player does ---- */

    void signInQr() { run(() -> begin(new SteamLogin(this, host.device(), null, null))); }
    /** The password goes to Steam, sealed with Steam's own key, and is forgotten. */
    void signIn(String account, String password) { run(() -> begin(new SteamLogin(this, host.device(), account, password))); }
    private void begin(SteamLogin l) {
        if (login != null) login.stop();
        login = l;
        quiet = false;
        drops = 0;
        say(Say.NOTHING, 0);
        if (link != null && link.isOpen()) drop();
        connect();
    }
    void code(String c) { run(() -> { if (login != null) login.code(c); }); }
    void cancelLogin() { run(() -> { if (login != null) { login.stop(); login = null; drop(); } }); }

    void signOut() {
        run(() -> {
            if (login != null) { login.stop(); login = null; }
            drop();
            cancel(again);
            boolean gone = store.signOut() & forget();
            say(gone ? Say.SIGNED_OUT : Say.LEFT_BEHIND, 0);
        });
    }
    /** False: a file of the account is still there. */
    private boolean forget() {
        apps.clear();
        todo.clear();
        boolean gone = true;
        for (int a : APPS) { File f = host.counts(a); gone &= !f.exists() || f.delete(); }
        return gone;
    }

    /** The page of Steam is open: that keeps the connection. */
    void page(boolean open) {
        run(() -> {
            if (page == open) return;
            page = open;
            if (open) { quiet = false; everything(); connect(); }
            rest();
        });
    }
    /** Which game is in front, 0 = none. */
    void front(int which) {
        run(() -> {
            int app = which != 0 && signedIn() && host.orders(which) ? 0 : which, old = front;
            if (old == app) return;
            front = app;
            if (!signedIn()) return;
            if (app != 0) { quiet = false; app(app).look(); todo.add(app); connect(); }
            else if (old != 0) { app(old).look(); if (app(old).worth()) todo.add(old); }
            play();
            next();
            rest();
        });
    }
    void check() {
        run(() -> {
            if (!signedIn()) return;
            quiet = false;
            attempt = 0;
            announced = 0;
            for (App a : apps.values()) { a.owned = null; a.noCounts = false; }
            everything();
            connect();
            next();
            rest();
        });
    }
    private void everything() {
        if (!signedIn()) return;
        for (int a : host.games()) todo.add(a);
        for (App a : apps.values()) if (a.toSend()) todo.add(a.id);
    }
    /** What an earlier game left to send goes now. */
    void sendLeft() {
        run(() -> {
            for (App a : apps.values()) if (a.toSend()) todo.add(a.id);
            if (todo.isEmpty()) return;
            connect();
            next();
            rest();
        });
    }
    /** The answer to the question, for what it listed and nothing else: what comes with a later save is asked again. */
    void answer(int app, Set<String> items, boolean yes) {
        run(() -> {
            if (!signedIn()) return;
            app(app).answer(items, yes);
            if (!yes) return;
            todo.add(app);
            connect();
            next();
            rest();
        });
    }
    /** "Not now": it is not asked again until there is something new. */
    void later(int app, Set<String> items) { run(() -> { if (signedIn()) { app(app).asked.addAll(items); app(app).save(); } }); }
    /** The game that is open has written achievements. */
    void earned(int app) {
        run(() -> {
            if (!signedIn()) return;
            app(app).look();
            todo.add(app);
            next();
        });
    }

    /* ---- the connection ---- */

    private void connect() {
        if (link != null || quiet || login == null && !signedIn()) return;
        cancel(again);
        held = false;
        link = new SteamLink(net, worker, second, this);
        link.open(new ArrayList<>(store.servers()), turn);
    }
    /** After a while without a connection: only if somebody is still there. */
    private void reconnect() { if (wanted()) connect(); else say(Say.PAUSED, 0); }
    private void drop() {
        SteamLink l = link;
        link = null;
        off();
        if (l != null) l.close();
    }
    private void off() { on = false; confirmed = false; blocked = false; announced = 0; busy = 0; cancel(retry); cancel(holds); }

    @Override public void opened(SteamLink l, List<String> servers) {
        if (l != link) { l.close(); return; }
        store.servers(servers);
        if (login != null) login.on(l); else logOn();
        show();
    }

    @Override public void closed(SteamLink l) {
        if (l != link) return;
        host.log("steam: connection closed");
        link = null;
        off();
        if (!held) turn++;
        if (login != null) {
            if (++drops > 3) { login.stop(); login = null; say(Say.LOST, 0); }
            else again = after(2 * drops, this::reconnect);
        } else if (signedIn()) {
            boolean left = wanted();
            if (say != Say.REFUSED) say(left ? Say.RETRYING : Say.PAUSED, 0);
            if (left) {
                again = after(waitS, this::reconnect);
                waitS = Math.min(LONGEST_WAIT_S, waitS * 2);
            }
        }
        show();
    }

    private void logOn() {
        String device = store.device();
        int here = (int) Long.parseLong(device.substring(0, 8), 16);        // (so that it does not take the place of another device)
        Out head = new Out().fixed64(1, 0x0110000100000000L).num(2, 0);
        link.send(SteamWire.LOGON, head, new Out().num(1, SteamLink.VERSION).num(2, here & 0xFFFFFFFFL).num(3, 0).num(5, 1771).text(6, "english")
                .num(7, SteamLogin.ANDROID & 0xFFFFFFFFL).num(8, 1).msg(11, new Out().fixed32(1, here)).bytes(30, device.getBytes(StandardCharsets.US_ASCII))
                .text(50, store.account()).text(96, host.device()).num(102, 1).text(108, store.token()));
    }

    /** While nobody looks, the connection ends after a minute, or a few more if something is still to be sent. */
    private void rest() {
        cancel(idle);
        if (!wanted()) idle = after(IDLE_S, () -> rested(0));
    }
    private void rested(int waits) {
        if (wanted() || link == null) return;
        boolean left = false;
        for (App a : apps.values()) left |= a.toSend();
        if (on && left && waits < EXTRA_WAITS) {
            for (App a : apps.values()) if (a.toSend()) todo.add(a.id);
            next();
            idle = after(IDLE_S, () -> rested(waits + 1));
            return;
        }
        drop();
        cancel(again);
        say(Say.PAUSED, 0);
    }

    @Override public void got(SteamLink l, Packet p) throws IOException {
        if (l != link) return;
        switch (p.kind) {
            case SteamWire.LOGON_REPLY: { In b = p.read(); logged(p.head, p.head != null ? (int) b.num(1, 2) : p.oldResult(), (int) b.num(3, 0)); break; }
            case SteamWire.LOGGED_OFF: {
                int r = p.head != null ? (int) p.read().num(1, 2) : p.oldResult();
                host.log("steam: logged off, " + r);
                if (r == 6 || r == 34) {            // the account plays somewhere else: this device leaves it alone until the player comes back
                    drop();
                    quiet = true;
                    say(Say.ELSEWHERE, 0);
                } else l.close();
                break;
            }
            case SteamWire.PLAYING_STATE: {
                In b = p.read();
                blocked = b.num(2, 0) != 0;
                if (blocked) { announced = 0; confirmed = false; }
                else if (announced != 0 && b.num(3, 0) == announced) confirmed = true;
                play();
                break;
            }
            case SteamWire.PERSONA:
                for (In f : p.read().all(2)) if (f.num(1, 0) == l.steamId && announced != 0 && f.num(3, 0) == announced) confirmed = true;
                break;
            case SteamWire.UNAVAILABLE: l.close(); break;
            default: return;
        }
        show();
    }

    private void logged(In head, int r, int seconds) {
        host.log("steam: log on, " + r);
        if (r == SteamLink.OK) {
            link.loggedOn(head, seconds);
            on = true;
            holds = after(HOLDS_S, () -> { held = true; waitS = FIRST_WAIT_S; });        // (some servers say yes and hang up)
            attempt = 0;
            say(Say.NOTHING, 0);
            link.send(SteamWire.STATUS, new Out().num(1, ONLINE));
            if (front != 0) todo.add(front);
            for (App a : apps.values()) if (a.toSend()) todo.add(a.id);
            next();
            rest();                 // (nobody may be there any more)
            return;
        }
        switch (r) {
            case 5: case 15: case 26: case 27: case 43: case 121:       // the token is no good: the player has to sign in again
                drop();
                store.expire();
                say(Say.EXPIRED, r);
                break;
            default:
                link.close();
                say(Say.REFUSED, r);
        }
    }

    /* ---- the sign-in ---- */

    @Override public void loginChanged() { show(); }
    @Override public void loginDone(String account, String token) {
        login = null;
        if (!account.equalsIgnoreCase(store.account())) forget();
        store.signIn(account, token);
        for (int a : APPS) app(a).meet();
        everything();
        logOn();
        show();
    }
    @Override public void loginFailed(int r) {
        login = null;
        drop();
        switch (r) {
            case SteamLogin.WRONG_PASSWORD: say(Say.WRONG_PASSWORD, r); break;
            case 84: case 87: say(Say.THROTTLED, r); break;
            case SteamLogin.EXPIRED: case SteamLogin.TIMEOUT: say(Say.TIMED_OUT, r); break;
            default: say(Say.FAILED, r);
        }
        host.log("steam: sign-in, " + r);
        show();
    }

    /* ---- "playing" ---- */

    /** Says which game is played, once it is known that the account has it. */
    private void play() {
        if (!on || blocked) return;
        App a = front != 0 ? app(front) : null;
        int now = a != null && Boolean.TRUE.equals(a.owned) && !a.p.test ? front : 0;
        if (now == announced) return;
        announced = now;
        confirmed = false;
        SteamLink l = link;
        Out b = new Out();
        if (now != 0) b.msg(1, new Out().fixed64(2, now).num(9, 1).num(12, l.steamId & 0xFFFFFFFFL));
        l.send(SteamWire.PLAYING, b.num(2, SteamLogin.ANDROID & 0xFFFFFFFFL));
        if (now != 0) after(2, () -> { if (l == link && on) l.send(SteamWire.FRIEND_DATA, new Out().num(1, OWN_GAME).fixed64(2, l.steamId)); });
    }

    /* ---- achievements and counts, one game after another ---- */

    private void next() {
        if (busy != 0 || !on || todo.isEmpty()) return;
        int id = todo.contains(front) ? front : todo.iterator().next();
        todo.remove(id);
        busy = id;
        App a = app(id);
        read(a, () -> send(a));
    }
    private void done() { busy = 0; checkedAt = System.currentTimeMillis(); play(); next(); show(); }

    /** Steam gives the numbers of a game to some who do not have it: before anything else, once, the ticket. */
    private void read(App a, Runnable then) { if (Boolean.TRUE.equals(a.owned)) stats(a, then); else ticket(a, () -> stats(a, then)); }
    private void ticket(App a, Runnable then) {
        SteamLink l = link;
        l.ask(SteamWire.TICKET, SteamWire.TICKET_REPLY, a.id, new Out().num(1, a.id), t -> {
            if (l != link) return;
            if (t != null && t.result == SteamLink.OK) { a.owned = true; play(); then.run(); return; }
            if (t == null || !isNo(t.result)) { tryLater(a); return; }
            host.log("steam: the account does not have " + a.id);
            a.owned = false;
            host.counts(a.id).delete();
            done();
        });
    }
    private void stats(App a, Runnable then) {
        SteamLink l = link;
        l.ask(SteamWire.GET_STATS, SteamWire.GET_STATS_REPLY, a.id, new Out().fixed64(1, a.id).fixed64(4, l.steamId), r -> {
            if (l != link) return;
            if (r != null && r.result == SteamLink.OK) {
                try { a.take(r.body); } catch (IOException e) { host.log("steam: " + a.id + " has no list of achievements"); a.schema = null; done(); return; }
                then.run();
            } else if (r != null && isNo(r.result)) ticket(a, () -> tryLater(a));          // (the account may have lost it since)
            else tryLater(a);
        });
    }

    private void send(App a) {
        Map<Integer, Integer> c = a.changes();
        if (c.isEmpty()) { done(); return; }
        boolean counts = false;
        Set<Integer> bits = new LinkedHashSet<>();
        for (int[] at : a.schema.achievements.values()) bits.add(at[0]);
        for (int n : c.keySet()) counts |= !bits.contains(n);
        a.sending(c);
        if (store.stale) { host.log("steam: cannot write what is being sent"); done(); return; }
        SteamLink l = link;
        Out b = new Out().fixed64(1, a.id).fixed64(2, l.steamId).fixed64(3, l.steamId).num(4, a.crc).num(5, 0);
        for (Map.Entry<Integer, Integer> e : c.entrySet()) b.msg(6, new Out().num(1, e.getKey()).num(2, e.getValue() & 0xFFFFFFFFL));
        int sent = a.queue.size();
        boolean withCounts = counts;
        l.ask(SteamWire.STORE_STATS, SteamWire.STORE_STATS_REPLY, a.id, b, r -> {
            if (l != link) return;
            if (r == null) { tryLater(a); return; }
            if (r.result != SteamLink.OK) {
                host.log("steam: not stored, " + r.result);
                if (withCounts && isNo(r.result)) { a.noCounts = true; read(a, () -> send(a)); }      // (so that a count does not keep the achievements back)
                else tryLater(a);
                return;
            }
            // Its yes is not enough: an achievement has been sent when its bit is there
            read(a, () -> {
                host.log("steam: " + (sent - a.queue.size()) + " achievements stored in " + a.id);
                for (Map.Entry<Integer, Integer> e : c.entrySet())       // (a count that Steam did not take: it does not want it)
                    if (!bits.contains(e.getKey()) && a.values.getOrDefault(e.getKey(), 0) < e.getValue()) a.noCounts = true;
                if (a.queue.isEmpty()) { attempt = 0; done(); } else tryLater(a);
            });
        });
    }

    private void tryLater(App a) {
        int s = retryAfter(attempt);
        if (s >= 0) {
            attempt++;
            retry = after(s, () -> { todo.add(a.id); next(); });
        } else host.log("steam: no more tries until the next connection");
        done();
    }

    /** The counts of a long session, every few minutes: Steam does not want them after each battle. */
    private void countsAgain() {
        later(COUNTS_S, this::countsAgain);
        if (!on || front == 0) return;
        App a = app(front);
        a.look();
        if (a.worth()) { todo.add(front); next(); }
    }
}
