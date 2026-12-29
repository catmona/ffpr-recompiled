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
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

final class SaveCopies {
    static final String FOLDER = "saves kept";
    static final int NEWEST = 10, DAYS = 10;
    // WHY: the games need room for their own saves.
    static final long ROOM = 64L << 20;
    private static final String DATE = "yyyy-MM-dd HH.mm.ss", NAME = "\\d{4}-\\d\\d-\\d\\d \\d\\d\\.\\d\\d\\.\\d\\d\\.zip";
    private static final Object LOCK = new Object();

    private final File saves, kept, part, going;
    private final String settings;

    SaveCopies(File userDir, File saves, String settings) {
        this.saves = saves;
        this.settings = settings;
        kept = new File(userDir, FOLDER);
        part = new File(kept, "part");
        going = new File(kept, "going back");
    }

    List<File> list() {
        List<File> out = new ArrayList<>();
        File[] fs = kept.listFiles((d, n) -> n.matches(NAME));
        if (fs != null) out.addAll(Arrays.asList(fs));
        out.sort(Collections.reverseOrder());
        return out;
    }

    static Date dateOf(File copy) {
        try { return new SimpleDateFormat(DATE, Locale.ROOT).parse(copy.getName()); }
        catch (java.text.ParseException e) { return new Date(copy.lastModified()); }
    }

    void keep() throws IOException { synchronized (LOCK) { keep(null); } }

    private Map<String, byte[]> keep(File spare) throws IOException {
        Map<String, byte[]> now = steady();
        List<File> had = list();
        if (now.isEmpty() || !had.isEmpty() && same(had.get(0), now)) return now;
        kept.mkdirs();
        long size = 0;
        for (byte[] b : now.values()) size += b.length;
        if (kept.getUsableSpace() < ROOM + size) throw new IOException("no room");
        try (FileOutputStream out = new FileOutputStream(part)) {
            ZipOutputStream zip = new ZipOutputStream(out);
            for (Map.Entry<String, byte[]> e : now.entrySet()) {
                zip.putNextEntry(new ZipEntry(e.getKey()));
                zip.write(e.getValue());
                zip.closeEntry();
            }
            zip.finish();
            out.getFD().sync();
        }
        if (!same(part, now)) throw new IOException(part.getName());
        File to;
        for (long t = System.currentTimeMillis(); (to = new File(kept, new SimpleDateFormat(DATE, Locale.ROOT).format(new Date(t)) + ".zip")).exists(); ) t += 1000;
        move(part, to);
        thin(to, spare);
        return now;
    }

    private void thin(File made, File spare) {
        List<File> all = list();
        String day = "";
        for (int i = 0, days = 0; i < all.size(); i++) {
            File f = all.get(i);
            String its = f.getName().substring(0, 10);
            boolean last = !its.equals(day);
            day = its;
            if (i < NEWEST || last && days++ < DAYS || f.equals(made) || f.equals(spare)) continue;
            f.delete();
        }
    }

    void goBack(File copy) throws IOException {
        synchronized (LOCK) {
            Map<String, byte[]> then = read(copy);
            if (then.isEmpty()) throw new IOException(copy.getName());
            Map<String, byte[]> now = keep(copy);
            write(going, copy.getName().getBytes(StandardCharsets.UTF_8));
            for (Map.Entry<String, byte[]> e : then.entrySet()) write(new File(saves, e.getKey()), e.getValue());
            for (String n : now.keySet()) if (!then.containsKey(n)) new File(saves, n).delete();
            going.delete();
        }
    }

    void finish() {
        synchronized (LOCK) {
            if (!going.exists()) return;
            try { goBack(new File(kept, new String(read(new FileInputStream(going)), StandardCharsets.UTF_8))); }
            catch (IOException e) { going.delete(); }
        }
    }

    void put(String name, File from) throws IOException {
        synchronized (LOCK) {
            finish();
            byte[] b = read(new FileInputStream(from));
            if (b.length == 0) throw new IOException(from.getName());
            keep(null);
            write(new File(saves, name), b);
        }
    }

    boolean olderThan(File f, String name) {
        List<File> all = files();
        boolean there = false;
        for (File s : all) {
            if (s.lastModified() >= f.lastModified()) return false;
            there |= s.getName().equals(name);
        }
        return there && f.length() > 0;
    }

    private void write(File to, byte[] b) throws IOException {
        kept.mkdirs();
        saves.mkdirs();
        try (FileOutputStream out = new FileOutputStream(part)) {
            out.write(b);
            out.getFD().sync();
        }
        move(part, to);
    }

    private static void move(File from, File to) throws IOException {
        Files.move(from.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }

    // WHY: ".rl-part" is what RecompSaveDoor calls a file that it is still writing here.
    private List<File> files() {
        File[] fs = saves.listFiles(f -> f.isFile() && !f.getName().equals(settings) && !f.getName().endsWith(".rl-part"));
        return fs == null ? new ArrayList<>() : Arrays.asList(fs);
    }

    private String look() {
        List<String> s = new ArrayList<>();
        for (File f : files()) s.add(f.getName() + '/' + f.length() + '/' + f.lastModified());
        Collections.sort(s);
        return s.toString();
    }

    private Map<String, byte[]> steady() throws IOException {
        if (saves.exists() && saves.listFiles() == null) throw new IOException(saves.getName());
        for (int i = 0; i < 5; i++) {
            String was = look();
            if (was.equals("[]")) return new TreeMap<>();
            Map<String, byte[]> out = new TreeMap<>();
            for (File f : files()) out.put(f.getName(), read(new FileInputStream(f)));
            try { Thread.sleep(200); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IOException(e); }
            if (look().equals(was)) return out;
        }
        throw new IOException("the game is saving");
    }

    private static byte[] read(InputStream from) throws IOException {
        try (InputStream in = from; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] b = new byte[1 << 16];
            for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
            return out.toByteArray();
        }
    }

    private static Map<String, byte[]> read(File copy) throws IOException {
        Map<String, byte[]> out = new TreeMap<>();
        try (ZipFile zip = new ZipFile(copy)) {
            for (Enumeration<? extends ZipEntry> es = zip.entries(); es.hasMoreElements(); ) {
                ZipEntry e = es.nextElement();
                byte[] b = read(zip.getInputStream(e));
                CRC32 sum = new CRC32();
                sum.update(b);
                if (sum.getValue() != e.getCrc() || !new File(e.getName()).getName().equals(e.getName())) throw new IOException(copy.getName());
                out.put(e.getName(), b);
            }
        }
        return out;
    }

    private static boolean same(File copy, Map<String, byte[]> now) {
        try {
            Map<String, byte[]> had = read(copy);
            if (!had.keySet().equals(now.keySet())) return false;
            for (Map.Entry<String, byte[]> e : now.entrySet()) if (!Arrays.equals(e.getValue(), had.get(e.getKey()))) return false;
            return true;
        } catch (IOException | RuntimeException e) { return false; }
    }
}
