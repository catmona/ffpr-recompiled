package org.ffpr.android;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.SecureRandom;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;

/**
 * What the app remembers of Steam, in one file that never leaves the device: the account's name, its token, sealed, and for each game
 * what is still to be sent. The password is not here, nor anywhere else.
 */
final class SteamStore {
    /** Seals the token with a key of the device: SteamSeal in the app. */
    interface Seal {
        String close(String plain) throws Exception;
        /** Null: it can never be opened again. An exception: not now. */
        String open(String sealed) throws Exception;
        /** Nothing sealed until now can be opened any more. */
        void destroy() throws Exception;
    }

    private static final String ACCOUNT = "account", TOKEN = "token", DEVICE = "device", SERVERS = "servers";

    private final File file;
    private final Seal seal;
    private final Properties p = new Properties();
    private String token;
    /** The last write failed: what is in the file is old. */
    boolean stale;

    SteamStore(File file, Seal seal) {
        this.file = file; this.seal = seal;
        if (file.isFile()) try (InputStream in = new FileInputStream(file)) { p.load(in); } catch (IOException | IllegalArgumentException e) { p.clear(); }
        String s = p.getProperty(TOKEN);
        if (s == null) return;
        try {
            token = seal.open(s);
            if (token == null || account() == null) signOut();
        } catch (Exception e) { token = null; }
    }

    String account() { return p.getProperty(ACCOUNT); }
    /** Null: nobody has signed in. */
    String token() { return token; }

    /** Another account than the last one: nothing of what waited for that one may go to this one. */
    void signIn(String account, String t) {
        if (!account.equalsIgnoreCase(account())) forget();
        token = t;
        p.setProperty(ACCOUNT, account);
        try { p.setProperty(TOKEN, seal.close(t)); } catch (Exception e) { p.remove(TOKEN); }     // (then it lasts until the app closes)
        save();
    }
    /** The token does not work any more. What waits stays, for when the same account signs in again. */
    void expire() { token = null; p.remove(TOKEN); save(); }
    /** False: something of the account may be left on the device. */
    boolean signOut() {
        token = null;
        forget();
        try { seal.destroy(); } catch (Exception ignored) { }       // (the file is what counts: if it stays, the caller is told)
        save();
        return !stale || !file.exists() || file.delete();
    }
    private void forget() {
        String device = p.getProperty(DEVICE), servers = p.getProperty(SERVERS);
        p.clear();
        if (device != null) p.setProperty(DEVICE, device);
        if (servers != null) p.setProperty(SERVERS, servers);
    }

    /** A number made up once for this installation, so that Steam tells it from the player's other devices. */
    String device() {
        String d = p.getProperty(DEVICE);
        if (d != null) return d;
        byte[] r = new byte[16];
        new SecureRandom().nextBytes(r);
        StringBuilder s = new StringBuilder();
        for (byte b : r) s.append(String.format("%02x", b));
        p.setProperty(DEVICE, s.toString());
        save();
        return s.toString();
    }

    Set<String> servers() { return set(SERVERS); }
    void servers(Collection<String> l) { if (!l.isEmpty() && !servers().equals(new LinkedHashSet<>(l))) { set(SERVERS, l); save(); } }

    String get(String key) { return p.getProperty(key); }
    void set(String key, String v) { if (v == null) p.remove(key); else p.setProperty(key, v); }
    Set<String> set(String key) {
        Set<String> out = new LinkedHashSet<>();
        for (String s : p.getProperty(key, "").split("\n")) if (!s.isEmpty()) out.add(s);
        return out;
    }
    /** Numbers by name. */
    Map<String, Integer> numbers(String key) {
        Map<String, Integer> out = new TreeMap<>();
        for (String s : set(key)) {
            int sp = s.lastIndexOf(' ');
            try { out.put(s.substring(0, sp), Integer.parseInt(s.substring(sp + 1))); } catch (RuntimeException ignored) { }
        }
        return out;
    }
    void numbers(String key, Map<String, Integer> v) {
        Set<String> out = new LinkedHashSet<>();
        v.forEach((n, x) -> out.add(n + " " + x));
        set(key, out);
    }
    void set(String key, Collection<String> v) { set(key, v.isEmpty() ? null : String.join("\n", v)); }

    void save() {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try { p.store(b, null); } catch (IOException e) { stale = true; return; }
        stale = !write(file, b.toByteArray());
    }

    /** Whole or not at all: the process can end at any moment, and the game may be reading it. */
    static boolean write(File f, byte[] d) {
        File n = new File(f.getPath() + ".new");
        f.getParentFile().mkdirs();
        try {
            try (FileOutputStream o = new FileOutputStream(n)) { o.write(d); o.getFD().sync(); }
            Files.move(n.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (IOException e) { n.delete(); return false; }
    }
    static boolean write(File f, String text) { return write(f, text.getBytes(StandardCharsets.UTF_8)); }
}
