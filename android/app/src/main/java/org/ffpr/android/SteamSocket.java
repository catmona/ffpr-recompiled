package org.ffpr.android;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;

/** The WebSocket (RFC 6455) that carries Steam's messages, on a connection that is already open. */
final class SteamSocket implements Closeable {
    private static final int CONTINUES = 0, BINARY = 2, CLOSE = 8, PING = 9, PONG = 10, BIGGEST = 32 << 20;
    private static final String MAGIC = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";

    private final Socket s;
    private final DataInputStream in;
    private final OutputStream out;
    private final SecureRandom random = new SecureRandom();

    SteamSocket(Socket s, String host) throws IOException {
        this.s = s;
        in = new DataInputStream(new BufferedInputStream(s.getInputStream()));
        out = s.getOutputStream();
        byte[] k = new byte[16];
        random.nextBytes(k);
        String key = Base64.getEncoder().encodeToString(k);
        out.write(("GET /cmsocket/ HTTP/1.1\r\nHost: " + host + "\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: " + key
                + "\r\nSec-WebSocket-Version: 13\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        out.flush();
        String first = line(), accept = null;
        if (!first.startsWith("HTTP/1.1 101")) throw new IOException("no WebSocket: " + first);
        for (String l; !(l = line()).isEmpty(); )
            if (l.toLowerCase(Locale.ROOT).startsWith("sec-websocket-accept:")) accept = l.substring(21).trim();
        try {
            byte[] want = MessageDigest.getInstance("SHA-1").digest((key + MAGIC).getBytes(StandardCharsets.US_ASCII));
            if (!Base64.getEncoder().encodeToString(want).equals(accept)) throw new IOException("no WebSocket: wrong key");
        } catch (NoSuchAlgorithmException e) { throw new IOException(e); }
    }

    private String line() throws IOException {
        StringBuilder b = new StringBuilder();
        for (int c; (c = in.readUnsignedByte()) != '\n'; ) {
            if (b.length() > 8192) throw new IOException("no WebSocket: line too long");
            if (c != '\r') b.append((char) c);
        }
        return b.toString();
    }

    /** The next whole message, null when the server closes. One thread reads. */
    byte[] read() throws IOException {
        ByteArrayOutputStream whole = new ByteArrayOutputStream();
        for (boolean binary = false; ; ) {
            int a = in.readUnsignedByte(), b = in.readUnsignedByte(), kind = a & 15;
            long n = b & 127;
            if (n == 126) n = in.readUnsignedShort();
            else if (n == 127) n = in.readLong();
            if ((b & 128) != 0 || n < 0 || n > BIGGEST - whole.size()) throw new IOException("bad WebSocket frame");
            byte[] d = new byte[(int) n];
            in.readFully(d);
            if (kind == CLOSE) return null;
            if (kind == PING) frame(PONG, d);
            if (kind >= CLOSE) continue;
            if (kind != CONTINUES) { whole.reset(); binary = kind == BINARY; }
            whole.write(d, 0, d.length);
            if ((a & 128) == 0) continue;
            if (binary) return whole.toByteArray();
            whole.reset();
        }
    }

    void send(byte[] d) throws IOException { frame(BINARY, d); }
    void ping() throws IOException { frame(PING, new byte[0]); }

    private synchronized void frame(int kind, byte[] d) throws IOException {
        ByteArrayOutputStream f = new ByteArrayOutputStream(d.length + 14);
        f.write(128 | kind);
        if (d.length < 126) f.write(128 | d.length);
        else if (d.length < 65536) { f.write(128 | 126); f.write(d.length >> 8); f.write(d.length); }
        else { f.write(128 | 127); for (int i = 56; i >= 0; i -= 8) f.write((int) ((long) d.length >> i)); }
        byte[] mask = new byte[4];
        random.nextBytes(mask);
        f.write(mask, 0, 4);
        for (int i = 0; i < d.length; i++) f.write(d[i] ^ mask[i & 3]);
        out.write(f.toByteArray());
        out.flush();
    }

    /** From any thread: the one that reads gets an exception. */
    @Override public void close() { try { s.close(); } catch (IOException ignored) { } }
}
