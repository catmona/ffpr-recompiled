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
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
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
        /** Never a name of an account, nor a token, nor what Steam says in words. */
        void log(String s);
    }

    enum Status { OUT, CONNECTING, LOGIN, ON, OFF }
    enum Say { NOTHING, LOST, PAUSED, RETRYING, EXPIRED, REFUSED, ELSEWHERE, WRONG_PASSWORD, THROTTLED, TIMED_OUT, FAILED }

    static final class Line {
        int app, onSteam = -1, total, here, waiting, held;
        /** The question about this game is due: held says how many. */
        boolean ask;
        boolean refused, notOwned, test;
    }
    /** How things are; it does not change once made. */
    static final class State {
        Status status = Status.OUT; Say say = Say.NOTHING; int result; String account;
        /** While signing in. */
        String qr, mail; boolean approve, wrong; int code;
        /** The game that is said to be played, whether Steam has confirmed it, and whether the account plays somewhere else. */
        int playing; boolean confirmed, blocked;
        long checked;
        List<Line> games = new ArrayList<>();
        Line game(int app) { for (Line l : games) if (l.app == app) return l; return null; }
        boolean signedIn() { return account != null; }
    }

    /** achievements.txt. */
    static final class Progress {
        final Map<String, Integer> stats = new HashMap<>();
        /** "name goal" of the ones that are earned. */
        final Set<String> earned = new LinkedHashSet<>();
        /** Orders of a test have played this game: nothing of it is the player's. */
        boolean test;

        static Progress read(File f) {
            Progress p = new Progress();
            if (f == null || !f.isFile() || f.length() > 64 * 1024) return p;
            try {
                for (String l : Files.readAllLines(f.toPath(), StandardCharsets.UTF_8)) {
                    String[] w = l.split(" ");
                    try {
                        if (w[0].equals("test")) p.test = true;
                        else if (w[0].equals("stat") && w.length == 3) p.stats.put(w[1], Integer.parseInt(w[2]));
                        else if (w[0].equals("goal") && w.length == 6 && Long.parseLong(w[5]) != 0) p.earned.add(w[1] + " " + Integer.parseInt(w[3]));
                    } catch (NumberFormatException ignored) { }     // (only this line is lost)
                }
            } catch (IOException | java.io.UncheckedIOException e) { return new Progress(); }
            return p;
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

    private static final int TRIES = 8;
    /** Seconds before each new try: 30 and twice as long each time, up to 10 minutes. */
    static int retryAfter(int attempt) { return attempt >= TRIES ? -1 : Math.min(600, 30 << attempt); }

    private final class App {
        final int id;
        final Set<String> seen, queue, held;
        String answer;
        /** Steam has been asked about all that is held. */
        boolean checked;
        /** The counts of this device are not from before the sign-in, or the player said yes to sending what was. */
        boolean countsToo;
        int onSteam, total;
        Schema schema; Map<Integer, Integer> values = new HashMap<>(); long crc;
        /** Null: Steam has not said yet. */
        Boolean owned;
        boolean noCounts;
        Progress p = new Progress();
        long read = -1;

        App(int id) {
            this.id = id;
            seen = store.set(id + ".seen"); queue = store.set(id + ".queue"); held = store.set(id + ".held");
            answer = store.get(id + ".answer");
            checked = store.get(id + ".checked") != null;
            countsToo = store.get(id + ".counts") != null;
            String[] n = String.valueOf(store.get(id + ".steam")).split("/");
            try { onSteam = Integer.parseInt(n[0]); total = Integer.parseInt(n[1]); } catch (RuntimeException e) { onSteam = -1; }
        }
        void save() {
            store.set(id + ".seen", seen); store.set(id + ".queue", queue); store.set(id + ".held", held);
            store.set(id + ".answer", answer);
            store.set(id + ".checked", checked ? "1" : null);
            store.set(id + ".counts", countsToo ? "1" : null);
            store.set(id + ".steam", onSteam < 0 ? null : onSteam + "/" + total);
            store.save();
        }

        /** What the game has written. What was not seen when it was earned waits for the player's answer, if there is none yet. */
        void look() {
            File f = host.progress(id);
            long now = f != null ? f.lastModified() * 31 + f.length() : 0;
            if (now == read) return;
            read = now;
            p = Progress.read(f);
            if (p.test) return;
            boolean any = false;
            for (String g : p.earned) if (seen.add(g)) {
                any = true;
                if ("yes".equals(answer)) queue.add(g); else { held.add(g); checked = false; }
            }
            if (any) save();
        }

        boolean has(String goal) {
            String n = nameOf(goal, schema.achievements.keySet());
            int[] at = schema.achievements.get(n);
            return at != null && (values.getOrDefault(at[0], 0) >>> at[1] & 1) != 0;
        }
        /** Takes out what Steam has already, and the names that it does not know. */
        private void prune(Set<String> of) {
            for (Iterator<String> i = of.iterator(); i.hasNext(); ) {
                String g = i.next();
                boolean unknown = nameOf(g, schema.achievements.keySet()) == null;
                if (unknown) host.log("steam: " + id + " has no achievement " + g);
                if (unknown || has(g)) i.remove();
            }
        }
        /** The counts that are higher here: {number, value}. */
        private List<int[]> higher() {
            List<int[]> out = new ArrayList<>();
            for (Map.Entry<String, Integer> s : p.stats.entrySet()) {
                int[] at = schema.counts.get(s.getKey());
                if (at != null && s.getValue() > values.getOrDefault(at[0], at[1])) out.add(new int[] { at[0], s.getValue() });
            }
            return out;
        }

        void take(In b) throws IOException {
            byte[] s = b.bytes(4);
            if (s.length > 0) schema = new Schema(s);
            if (schema == null) throw new IOException("no list of achievements");
            crc = b.num(3, 0);
            values = new HashMap<>();
            for (In v : b.all(5)) values.put((int) v.num(1, 0), (int) v.num(2, 0));
            owned = true;
            total = schema.achievements.size();
            onSteam = 0;
            for (int[] at : schema.achievements.values()) onSteam += values.getOrDefault(at[0], 0) >>> at[1] & 1;
            StringBuilder c = new StringBuilder();
            for (String n : countsOf(id)) {
                int[] at = schema.counts.get(n);
                if (at != null) c.append("stat ").append(n).append(' ').append(values.getOrDefault(at[0], at[1])).append('\n');
            }
            SteamStore.write(host.counts(id), c.toString());
            look();
            prune(queue);
            prune(held);
            checked = true;
            if ("yes".equals(answer) || answer == null && held.isEmpty() && higher().isEmpty()) countsToo = true;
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
            if (countsToo && held.isEmpty() && !noCounts) for (int[] h : higher()) out.put(h[0], h[1]);
            return out;
        }
        boolean toSend() { return !p.test && !queue.isEmpty() && !Boolean.FALSE.equals(owned); }

        /** Whether asking Steam again could lead to something. */
        boolean worth() { return toSend() || schema != null && !changes().isEmpty(); }

        Line line() {
            Line l = new Line();
            l.app = id; l.onSteam = onSteam; l.total = total; l.here = p.earned.size(); l.waiting = queue.size(); l.held = held.size();
            l.notOwned = Boolean.FALSE.equals(owned);
            l.refused = "no".equals(answer) && !held.isEmpty();
            l.test = p.test;
            l.ask = answer == null && checked && !held.isEmpty() && !l.notOwned && !p.test;
            return l;
        }
    }

    private static final int ONLINE = 1, OWN_GAME = 1 | 2 | 16 | 256 | 512, IDLE_S = 60, EXTRA_WAITS = 4, COUNTS_S = 300, FIRST_WAIT_S = 5, LONGEST_WAIT_S = 120;

    private final Host host;
    private final SteamLink.Net net;
    private final long second;
    private final ScheduledThreadPoolExecutor worker;
    private SteamStore store;
    private volatile State view = new State();

    private final Map<Integer, App> apps = new LinkedHashMap<>();
    private SteamLink link;
    private SteamLogin login;
    private boolean on, page, quiet, blocked;
    private int front, announced, busy, turn, attempt, drops, waitS = FIRST_WAIT_S;
    private boolean confirmed;
    private long checkedAt;
    private final Set<Integer> todo = new LinkedHashSet<>();
    private Say say = Say.NOTHING; private int result;
    private Future<?> again, idle, retry;

    /** second: how long one lasts, in milliseconds (the tests are in a hurry). */
    SteamSync(Host host, SteamLink.Net net, File file, SteamStore.Seal seal, long second) {
        this.host = host; this.net = net; this.second = second;
        worker = new ScheduledThreadPoolExecutor(1, r -> { Thread t = new Thread(r, "steam-work"); t.setDaemon(true); return t; });
        worker.setRemoveOnCancelPolicy(true);
        worker.setRejectedExecutionHandler(new ThreadPoolExecutor.DiscardPolicy());        // (after stop)
        run(() -> {
            store = new SteamStore(file, seal);
            if (store.token() != null) for (int a : APPS) if (host.progress(a) != null || store.get(a + ".steam") != null) app(a).look();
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
        v.playing = announced; v.confirmed = confirmed; v.blocked = blocked; v.checked = checkedAt;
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
            store.signOut();
            forget();
            say(Say.NOTHING, 0);
        });
    }
    private void forget() {
        apps.clear();
        todo.clear();
        for (int a : APPS) host.counts(a).delete();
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
    /** The answer to "Send N achievements to Steam?", for this game and for good. */
    void answer(int app, boolean yes) {
        run(() -> {
            if (!signedIn()) return;
            App a = app(app);
            a.answer = yes ? "yes" : "no";
            if (yes) { a.queue.addAll(a.held); a.held.clear(); a.countsToo = true; }
            a.save();
            if (!yes) return;
            todo.add(app);
            connect();
            next();
            rest();
        });
    }
    /** The game that is open gave an achievement; count: how many came with it. One alone was earned by playing. */
    void earned(int app, String name, int goal, int count) {
        run(() -> {
            if (!signedIn()) return;
            App a = app(app);
            a.look();
            if (a.p.test) return;
            String g = name + " " + goal;
            if (count == 1 && a.p.earned.contains(g)) { a.seen.add(g); a.held.remove(g); a.queue.add(g); a.save(); }
            todo.add(app);
            next();
        });
    }

    /* ---- the connection ---- */

    private void connect() {
        if (link != null || quiet || login == null && !signedIn()) return;
        cancel(again);
        link = new SteamLink(net, worker, second, this);
        link.open(new ArrayList<>(store.servers()), turn);
    }
    private void drop() {
        SteamLink l = link;
        link = null;
        off();
        if (l != null) l.close();
    }
    private void off() { on = false; confirmed = false; blocked = false; announced = 0; busy = 0; cancel(retry); }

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
        boolean was = on;
        off();
        if (!was) turn++;
        if (login != null) {
            if (++drops > 3) { login.stop(); login = null; say(Say.LOST, 0); }
            else again = after(2 * drops, this::connect);
        } else if (signedIn()) {
            boolean left = wanted();
            if (say != Say.REFUSED) say(left ? Say.RETRYING : Say.PAUSED, 0);
            if (left) {
                again = after(waitS, this::connect);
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
            waitS = FIRST_WAIT_S;
            attempt = 0;
            say(Say.NOTHING, 0);
            link.send(SteamWire.STATUS, new Out().num(1, ONLINE));
            if (front != 0) todo.add(front);
            for (App a : apps.values()) if (a.toSend()) todo.add(a.id);
            next();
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
        for (int a : APPS) if (host.progress(a) != null) app(a).look();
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

    private void read(App a, Runnable then) {
        SteamLink l = link;
        l.ask(SteamWire.GET_STATS, SteamWire.GET_STATS_REPLY, a.id, new Out().fixed64(1, a.id).fixed64(4, l.steamId), r -> {
            if (l != link) return;
            if (r != null && r.result == SteamLink.OK) {
                try { a.take(r.body); } catch (IOException e) { host.log("steam: " + a.id + " has no list of achievements"); a.schema = null; done(); return; }
                play();
                then.run();
            } else if (r != null && isNo(r.result)) l.ask(SteamWire.TICKET, SteamWire.TICKET_REPLY, a.id, new Out().num(1, a.id), t -> {
                if (l != link) return;
                if (t == null || !isNo(t.result)) { tryLater(a); return; }
                host.log("steam: the account does not have " + a.id);
                a.owned = false;
                host.counts(a.id).delete();
                done();
            }); else tryLater(a);
        });
    }

    private void send(App a) {
        Map<Integer, Integer> c = a.changes();
        if (c.isEmpty()) { done(); return; }
        boolean counts = false;
        Set<Integer> bits = new LinkedHashSet<>();
        for (int[] at : a.schema.achievements.values()) bits.add(at[0]);
        for (int n : c.keySet()) counts |= !bits.contains(n);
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
