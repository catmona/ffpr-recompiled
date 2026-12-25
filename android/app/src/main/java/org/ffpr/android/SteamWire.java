package org.ffpr.android;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** How the messages of Steam are written: protocol buffers, the packet around them, and the binary lists with a game's achievements. */
final class SteamWire {
    /** The kinds of message that the app uses (EMsg). */
    static final int MULTI = 1, JOB_FAILED = 113, SERVICE_REPLY = 147, SERVICE_CALL = 151, HEARTBEAT = 703, STATUS = 716, LOGON_REPLY = 751,
            LOGGED_OFF = 757, PERSONA = 766, FRIEND_DATA = 815, GET_STATS = 818, GET_STATS_REPLY = 819, STORE_STATS_REPLY = 821, TICKET = 857,
            TICKET_REPLY = 858, PLAYING = 5410, STORE_STATS = 5466, UNAVAILABLE = 5500, LOGON = 5514, PLAYING_STATE = 9600,
            SERVICE_CALL_SIGNED_OUT = 9804, HELLO = 9805;
    private static final int PROTO = 0x80000000;

    private SteamWire() { }

    /** A message being written. Fields go in the order they are given. */
    static final class Out {
        private final ByteArrayOutputStream b = new ByteArrayOutputStream();

        private Out varint(long v) {
            for (; (v & ~0x7FL) != 0; v >>>= 7) b.write((int) (v & 0x7F) | 0x80);
            b.write((int) v);
            return this;
        }
        private Out fixed(long v, int bytes) { for (int i = 0; i < bytes; i++) b.write((int) (v >>> 8 * i)); return this; }
        /** int32, uint32, uint64, bool and enum. */
        Out num(int field, long v) { return varint((long) field << 3).varint(v); }
        Out fixed64(int field, long v) { return varint((long) field << 3 | 1).fixed(v, 8); }
        Out fixed32(int field, int v) { return varint((long) field << 3 | 5).fixed(v, 4); }
        Out bytes(int field, byte[] v) { varint((long) field << 3 | 2).varint(v.length); b.write(v, 0, v.length); return this; }
        Out text(int field, String s) { return bytes(field, s.getBytes(StandardCharsets.UTF_8)); }
        Out msg(int field, Out m) { return bytes(field, m.done()); }
        byte[] done() { return b.toByteArray(); }
    }

    /** A message that was read. A field that is not there gives what the caller says. */
    static final class In {
        private final List<Integer> fields = new ArrayList<>();
        private final List<Object> values = new ArrayList<>();      // Long or byte[]

        In(byte[] d) throws IOException {
            ByteBuffer b = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN);
            while (b.hasRemaining()) {
                long tag = varint(b);
                Object v;
                switch ((int) (tag & 7)) {
                    case 0: v = varint(b); break;
                    case 1: need(b, 8); v = b.getLong(); break;
                    case 2: v = take(b, varint(b)); break;
                    case 5: need(b, 4); v = (long) b.getInt(); break;
                    default: throw new IOException("wire type " + (tag & 7));
                }
                fields.add((int) (tag >>> 3));
                values.add(v);
            }
        }
        private static long varint(ByteBuffer b) throws IOException {
            long v = 0;
            for (int shift = 0; shift < 64; shift += 7) {
                need(b, 1);
                byte x = b.get();
                v |= (long) (x & 0x7F) << shift;
                if (x >= 0) return v;
            }
            throw new IOException("number too long");
        }
        private Object last(int field) {
            for (int i = fields.size() - 1; i >= 0; i--) if (fields.get(i) == field) return values.get(i);
            return null;
        }
        long num(int field, long none) { Object v = last(field); return v instanceof Long ? (Long) v : none; }
        float real(int field, float none) { Object v = last(field); return v instanceof Long ? Float.intBitsToFloat((int) (long) (Long) v) : none; }
        byte[] bytes(int field) { Object v = last(field); return v instanceof byte[] ? (byte[]) v : new byte[0]; }
        String text(int field) { return new String(bytes(field), StandardCharsets.UTF_8); }
        List<In> all(int field) throws IOException {
            List<In> out = new ArrayList<>();
            for (int i = 0; i < fields.size(); i++) if (fields.get(i) == field && values.get(i) instanceof byte[]) out.add(new In((byte[]) values.get(i)));
            return out;
        }
    }

    private static void need(ByteBuffer b, long n) throws IOException { if (n < 0 || n > b.remaining()) throw new IOException("message cut short"); }
    private static byte[] take(ByteBuffer b, long n) throws IOException { need(b, n); byte[] v = new byte[(int) n]; b.get(v); return v; }

    static byte[] packet(int kind, Out head, Out body) {
        byte[] h = head.done(), m = body.done();
        return ByteBuffer.allocate(8 + h.length + m.length).order(ByteOrder.LITTLE_ENDIAN).putInt(kind | PROTO).putInt(h.length).put(h).put(m).array();
    }

    static final class Packet {
        final int kind;
        /** Null in the few old messages that are not protocol buffers: only their kind and, in LOGGED_OFF, their first number matter. */
        final In head;
        final byte[] body;
        Packet(byte[] d) throws IOException {
            ByteBuffer b = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN);
            need(b, 4);
            int k = b.getInt();
            kind = k & ~PROTO;
            if ((k & PROTO) != 0) {
                need(b, 4);
                head = new In(take(b, b.getInt()));
            } else {
                head = null;
                b.position(Math.min(d.length, 36));         // (the size of the old header)
            }
            body = take(b, b.remaining());
        }
        In read() throws IOException { return new In(head != null ? body : new byte[0]); }
        /** The result an old message starts with. */
        int oldResult() { return body.length < 4 ? 2 : ByteBuffer.wrap(body).order(ByteOrder.LITTLE_ENDIAN).getInt(); }
    }

    /** A node of Valve's binary KeyValues: a text (numbers too), or a list of nodes. */
    static final class Node {
        final String name, value;
        final List<Node> in = new ArrayList<>();
        private Node(String name, String value) { this.name = name; this.value = value; }

        static Node read(byte[] d) throws IOException {
            Node root = new Node("", null);
            root.fill(ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN), 0, new int[] { 200_000 });
            return root;
        }
        /** left: how many nodes more there may be (a real list has a few thousand). */
        private void fill(ByteBuffer b, int depth, int[] left) throws IOException {
            if (depth > 16) throw new IOException("too deep");
            for (;;) {
                if (depth == 0 && !b.hasRemaining()) return;
                need(b, 1);
                int type = b.get();
                if (type == 8 || type == 11) return;
                if (--left[0] < 0) throw new IOException("too many");
                String n = text(b);
                switch (type) {
                    case 0: { Node l = new Node(n, null); l.fill(b, depth + 1, left); in.add(l); break; }
                    case 1: in.add(new Node(n, text(b))); break;
                    case 2: case 4: case 6: need(b, 4); in.add(new Node(n, String.valueOf(b.getInt()))); break;
                    case 3: need(b, 4); in.add(new Node(n, String.valueOf(b.getFloat()))); break;
                    case 7: need(b, 8); in.add(new Node(n, Long.toUnsignedString(b.getLong()))); break;
                    case 10: need(b, 8); in.add(new Node(n, String.valueOf(b.getLong()))); break;
                    default: throw new IOException("kind of value " + type);
                }
            }
        }
        private static String text(ByteBuffer b) throws IOException {
            int from = b.position(), n = 0;
            while (from + n < b.limit() && b.get(from + n) != 0) n++;
            byte[] s = take(b, n);
            need(b, 1);
            b.get();
            return new String(s, StandardCharsets.UTF_8);
        }
        Node get(String key) { for (Node n : in) if (n.name.equalsIgnoreCase(key)) return n; return null; }
        String text(String key) { Node n = get(key); return n != null ? n.value : null; }
        int num(String key, int none) {
            String s = text(key);
            try { return s != null ? Integer.parseInt(s) : none; } catch (NumberFormatException e) { return none; }
        }
    }

    /** What Steam keeps of a game: each achievement is a bit of a number, and each count a number. */
    static final class Schema {
        /** By name: {number, bit}. */
        final Map<String, int[]> achievements = new HashMap<>();
        /** By name: {number, what it is while nobody has set it}. Whole numbers only. */
        final Map<String, int[]> counts = new HashMap<>();

        Schema(byte[] d) throws IOException {
            Node root = Node.read(d), stats = root.get("stats");
            for (Node n : root.in) if (stats == null) stats = n.get("stats");       // (under the number of the game)
            if (stats == null) throw new IOException("no stats");
            for (Node s : stats.in) {
                int id;
                try { id = Integer.parseInt(s.name); } catch (NumberFormatException e) { continue; }
                Node bits = s.get("bits");
                if (bits != null) for (Node b : bits.in) {
                    String name = b.text("name");
                    int bit = b.num("bit", -1);
                    if (bit < 0) try { bit = Integer.parseInt(b.name); } catch (NumberFormatException e) { continue; }
                    if (name != null && bit >= 0 && bit < 32) achievements.put(name, new int[] { id, bit });
                } else {
                    String name = s.text("name"), type = String.valueOf(s.text("type"));
                    boolean whole = type.equals("1") || type.equalsIgnoreCase("INT") || s.num("type_int", 0) == 1;
                    if (name != null && whole) counts.put(name, new int[] { id, s.num("default", 0) });
                }
            }
        }
    }
}
