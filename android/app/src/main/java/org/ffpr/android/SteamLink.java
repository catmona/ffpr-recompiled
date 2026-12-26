package org.ffpr.android;

import org.ffpr.android.SteamWire.In;
import org.ffpr.android.SteamWire.Out;
import org.ffpr.android.SteamWire.Packet;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.Socket;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

/**
 * One connection to a server of Steam: finds one, keeps it alive, and pairs each question with its answer. A thread of its own
 * connects and reads; everything else, the calls to Owner too, happens on the worker.
 */
final class SteamLink {
    /** How the app gets out: SteamNet in the app, a local server in the tests. */
    interface Net {
        /** Steam's list of servers, in JSON. */
        String servers() throws IOException;
        Socket open(String host, int port) throws IOException;
    }
    interface Owner {
        /** servers: the list it found, to remember it. */
        void opened(SteamLink l, List<String> servers);
        void got(SteamLink l, Packet p) throws IOException;
        void closed(SteamLink l);
    }
    static final class Answer {
        final int result; final In body;
        Answer(int result, In body) { this.result = result; this.body = body; }
    }
    /** a == null: no answer in time, or the connection ended. */
    interface Reply { void on(Answer a) throws IOException; }
    private static final class Job {
        final int answer, app; final Reply reply; ScheduledFuture<?> late;
        Job(int answer, int app, Reply reply) { this.answer = answer; this.app = app; this.reply = reply; }
        long key() { return (long) answer << 32 | app; }
    }

    static final int OK = 1, VERSION = 65581;
    private static final int TRIES = 4, ANSWER_S = 20, QUIET_S = 45, PING_S = 10, MOST = 16 << 20;
    private static final Pattern ENTRY = Pattern.compile("\\{[^{}]*\\}"), ENDPOINT = Pattern.compile("\"endpoint\"\\s*:\\s*\"([A-Za-z0-9.-]+:\\d{1,5})\"");

    private final Net net;
    private final ScheduledExecutorService worker;
    private final long second;
    private final Owner owner;
    private volatile SteamSocket socket;
    private volatile boolean closed;
    private boolean told;
    private final Map<Long, Job> jobs = new LinkedHashMap<>();
    /** Questions about a game that ran out of time, by kind and game: an answer without a number may still be theirs. */
    private final Map<Long, Integer> owed = new HashMap<>();
    private long nextJob = 1;
    private ScheduledFuture<?> beat;
    /** Of the account, once logged on; before that, 0. */
    long steamId;
    private int session;

    SteamLink(Net net, ScheduledExecutorService worker, long second, Owner owner) {
        this.net = net; this.worker = worker; this.second = second; this.owner = owner;
    }

    /** known: the servers of the last time, for when the list does not come. turn: the first of the list to try. */
    void open(List<String> known, int turn) {
        Thread t = new Thread(() -> {
            try { run(known, turn); }
            catch (Exception e) { close(); }
            worker.execute(this::end);
        }, "steam");
        t.setDaemon(true);
        t.start();
    }

    static List<String> parseServers(String json) {
        List<String> out = new ArrayList<>();
        for (Matcher m = ENTRY.matcher(json); m.find(); ) {
            String e = m.group();
            Matcher p = ENDPOINT.matcher(e);
            if (e.contains("\"websockets\"") && !e.contains("\"steamchina\"") && p.find()) out.add(p.group(1));
        }
        return out;
    }

    private void run(List<String> known, int turn) throws IOException {
        List<String> found;
        try { found = parseServers(net.servers()); } catch (IOException e) { found = new ArrayList<>(); }
        if (found.isEmpty()) found = known;
        if (found.isEmpty()) throw new IOException("no servers");
        SteamSocket s = null;
        for (int i = 0; i < TRIES && s == null; i++) {
            if (closed) return;
            String at = found.get((turn + i) % found.size());
            int colon = at.indexOf(':');
            Socket raw = null;
            try {
                raw = net.open(at.substring(0, colon), Integer.parseInt(at.substring(colon + 1)));
                raw.setSoTimeout((int) (QUIET_S * second));
                s = new SteamSocket(raw, at);
            } catch (IOException | NumberFormatException e) { if (raw != null) raw.close(); }
        }
        if (s == null) throw new IOException("no server answers");
        socket = s;
        if (closed) { s.close(); return; }
        List<String> list = found;
        worker.execute(() -> safely(() -> {
            if (closed) return;
            beat(PING_S);
            send(SteamWire.HELLO, new Out().num(1, VERSION));
            owner.opened(this, list);
        }));
        for (byte[] d; (d = s.read()) != null; ) take(d, 0, new int[] { MOST });
        close();
    }

    /** left: how many bytes more this message may unpack, all that is inside it together. */
    private void take(byte[] d, int depth, int[] left) throws IOException {
        Packet p = new Packet(d);
        if (p.kind != SteamWire.MULTI) { worker.execute(() -> safely(() -> got(p))); return; }
        if (depth > 2) throw new IOException("too deep");
        In m = p.read();
        InputStream i = new ByteArrayInputStream(m.bytes(2));
        if (m.num(1, 0) > 0) i = new GZIPInputStream(i);
        try (DataInputStream all = new DataInputStream(i)) {
            for (int first; (first = all.read()) >= 0; ) {
                int n = first | all.readUnsignedByte() << 8 | all.readUnsignedByte() << 16 | all.readUnsignedByte() << 24;
                if (n < 0 || (left[0] -= n + 4) < 0) throw new IOException("message too big");
                byte[] one = new byte[n];
                all.readFully(one);
                take(one, depth + 1, left);
            }
        }
    }

    private interface Step { void run() throws IOException; }
    /** What comes from outside can be broken: then this connection ends, and nothing else. */
    private void safely(Step s) { try { s.run(); } catch (IOException | RuntimeException e) { close(); } }

    private void got(Packet p) throws IOException {
        if (closed) return;
        if (p.head != null) {
            long id = p.head.num(11, -1);
            Job j = jobs.get(id);
            if (p.kind == SteamWire.GET_STATS_REPLY || p.kind == SteamWire.STORE_STATS_REPLY || p.kind == SteamWire.TICKET_REPLY) {
                // About which game, and whose: an answer for another one is nobody's
                In b = p.read();
                int app = (int) b.num(p.kind == SteamWire.TICKET_REPLY ? 2 : 1, 0);
                long whose = p.head.num(1, 0);
                if (whose != 0 && whose != steamId) return;
                if (id == -1) {
                    long key = (long) p.kind << 32 | app;
                    if (owed.merge(key, -1, Integer::sum) >= 0) return;
                    owed.remove(key);
                    for (Map.Entry<Long, Job> e : jobs.entrySet()) if (e.getValue().key() == key) { id = e.getKey(); j = e.getValue(); break; }
                }
                // (a "no" to this very question may leave the game out)
                boolean plainNo = app == 0 && b.num(p.kind == SteamWire.TICKET_REPLY ? 1 : 2, 2) != OK;
                if (j == null || j.answer != p.kind || j.app != app && !plainNo) return;
            }
            if (j != null) {
                jobs.remove(id);
                j.late.cancel(false);
                In b = p.kind == SteamWire.JOB_FAILED ? null : p.read();
                j.reply.on(b == null ? null : new Answer((int) (p.kind == SteamWire.SERVICE_REPLY ? p.head.num(13, 2)
                        : b.num(p.kind == SteamWire.TICKET_REPLY ? 1 : 2, 2)), b));
                return;
            }
        }
        owner.got(this, p);
    }

    /** Steam says who we are from here on, and how often it wants to hear from us. */
    void loggedOn(In head, int seconds) {
        steamId = head.num(1, 0);
        session = (int) head.num(2, 0);
        beat(seconds > 0 ? seconds : PING_S);
    }

    private void beat(int seconds) {
        if (beat != null) beat.cancel(false);
        beat = worker.scheduleWithFixedDelay(() -> safely(() -> {
            if (closed) return;
            if (steamId != 0) send(SteamWire.HEARTBEAT, new Out().num(1, 1));
            else socket.ping();
        }), seconds * second, seconds * second, TimeUnit.MILLISECONDS);
    }

    private Out head(int app) {
        Out h = new Out();
        if (steamId != 0) h.fixed64(1, steamId).num(2, session);
        if (app != 0) h.num(3, app);
        return h;
    }
    void send(int kind, Out body) { send(kind, head(0), body); }
    void send(int kind, Out head, Out body) {
        try { socket.send(SteamWire.packet(kind, head, body)); } catch (IOException e) { close(); }
    }

    /** A question about a game, with the kind of message that answers it. */
    void ask(int kind, int answer, int app, Out body, Reply r) { ask(kind, answer, app, head(app), body, r); }
    /** A call to one of Steam's services, "Authentication.PollAuthSessionStatus#1". */
    void call(String name, Out body, Reply r) {
        ask(steamId != 0 ? SteamWire.SERVICE_CALL : SteamWire.SERVICE_CALL_SIGNED_OUT, SteamWire.SERVICE_REPLY, 0, head(0).text(12, name), body, r);
    }
    private void ask(int kind, int answer, int app, Out head, Out body, Reply r) {
        long id = nextJob++;
        Job j = new Job(answer, app, r);
        j.late = worker.schedule(() -> safely(() -> { if (jobs.remove(id) != null) { owed.merge(j.key(), 1, Integer::sum); r.on(null); } }), ANSWER_S * second, TimeUnit.MILLISECONDS);
        jobs.put(id, j);
        send(kind, head.fixed64(10, id), body);
    }

    /** From any thread. The owner hears of it later, on the worker. */
    void close() {
        closed = true;
        SteamSocket s = socket;
        if (s != null) s.close();
    }
    boolean isOpen() { return !closed; }

    private void end() {
        if (told) return;
        told = true;
        closed = true;
        if (beat != null) beat.cancel(false);
        List<Job> left = new ArrayList<>(jobs.values());
        jobs.clear();
        for (Job j : left) { j.late.cancel(false); safely(() -> j.reply.on(null)); }
        owner.closed(this);
    }
}
