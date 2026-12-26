package org.ffpr.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyPermanentlyInvalidatedException;
import android.security.keystore.KeyProperties;
import android.util.Log;
import android.widget.Button;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyStore;
import java.security.UnrecoverableKeyException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * SteamSync in the app: one for the process, which the list, the page of Steam and the game share. Its files are in the folder that
 * Android leaves out of backups. Until the player opens the page of Steam for the first time there is nothing of it, not even a thread.
 */
final class Steam implements SteamSync.Host {
    private static SteamSync sync;
    private static final List<Runnable> WATCHERS = new ArrayList<>();       // (main thread)
    private static final Handler UI = new Handler(Looper.getMainLooper());
    /** What was last answered: the answer takes a moment to arrive, and until then the question must not come up again. One that was
     *  only shown does come back, if Android rebuilds the list under it. */
    private static List<Object> answered;

    private final Context ctx;
    private Steam(Context c) { ctx = c; }

    private static File dir(Context c) { return new File(c.getNoBackupFilesDir(), "steam"); }
    /** Where the game looks for the counts that Steam has. */
    static File counts(Context c, int app) { return new File(dir(c), app + ".txt"); }

    /** Null: the player has never been to the page of Steam. */
    private static synchronized SteamSync get(Context c) {
        return sync != null || !new File(dir(c), "state").isFile() ? sync : make(c);
    }
    static synchronized SteamSync make(Context c) {
        Context app = c.getApplicationContext();
        if (sync == null) sync = new SteamSync(new Steam(app), new SteamNet(), new File(dir(app), "state"), new Seal(), 1000);
        return sync;
    }

    /** Steam's number of a game, 0 for one that it does not know. */
    static int app(String game) { int i = Games.order(String.valueOf(game)); return i < SteamSync.APPS.length ? SteamSync.APPS[i] : 0; }
    static String name(int app) { return Games.KNOWN[(app - SteamSync.APPS[0]) / 10]; }

    static synchronized SteamSync.State view() { return sync != null ? sync.view() : OUT; }
    private static final SteamSync.State OUT = new SteamSync.State();
    /** What the account has of a count, with what was counted here since then (own: all that was counted here), as achievements.c works it
     *  out for the game; 0: not known. */
    static int count(Context c, String game, String name, int own) {
        File f = counts(c, app(game));
        if (f.isFile()) try {
            for (String l : Files.readAllLines(f.toPath(), StandardCharsets.UTF_8)) {
                String[] w = l.split(" ");
                if (w.length == 4 && w[0].equals("stat") && w[1].equals(name)) return Integer.parseInt(w[2]) + Math.max(0, own - Integer.parseInt(w[3]));
            }
        } catch (IOException | NumberFormatException e) { Log.w("ffpr", "steam: counts of " + game, e); }
        return 0;
    }
    /** The game in front, null: none. */
    static void front(Context c, String game) { SteamSync s = get(c); if (s != null) s.front(game != null ? app(game) : 0); }
    static void earned(Context c, String game) { SteamSync s = get(c); if (s != null && app(game) != 0) s.earned(app(game)); }
    static void sendLeft(Context c) { SteamSync s = get(c); if (s != null) s.sendLeft(); }

    /** r runs on the main thread now and each time that something changes. */
    static void watch(Runnable r) { if (!WATCHERS.contains(r)) WATCHERS.add(r); r.run(); }
    static void unwatch(Runnable r) { WATCHERS.remove(r); }

    /** The game that is open, for what is new on Steam but not in its list; null: none. (main thread) */
    interface Won { void won(String name, int goal, int count); }
    static Won won;

    /** The question about the first game with something new to ask, as a dialog; null without one. */
    static AlertDialog askNext(Activity a) {
        if (a.isFinishing() || a.isDestroyed()) return null;
        for (SteamSync.Line l : view().games) {
            if (answered != null && !l.ask && answered.get(0).equals(l.app)) answered = null;       // (it has arrived)
            if (l.ask && !about(l).equals(answered)) return ask(a, l);
        }
        return null;
    }

    private static List<Object> about(SteamSync.Line l) { return Arrays.asList(l.app, l.items); }

    /** "Send N achievements to Steam?" Steam does not take them back, so nothing but moving to "Send" and pressing it sends them: the
     *  focus starts on "Not now", and the other two do nothing in the first second. The answer is for what is listed now. */
    static AlertDialog ask(Activity a, SteamSync.Line l) {
        int n = l.held();
        AlertDialog d = new AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(n > 0 ? a.getResources().getQuantityString(R.plurals.steam_ask, n, n, name(l.app)) : a.getString(R.string.steam_ask_counts, name(l.app)))
                .setMessage(a.getString(R.string.steam_ask_text) + (n > 0 && n < l.items.size() ? " " + a.getString(R.string.steam_ask_too) : ""))
                .setPositiveButton(R.string.steam_send, (x, w) -> { answered = about(l); make(a).answer(l.app, l.items, true); })
                .setNegativeButton(R.string.steam_dont_send, (x, w) -> { answered = about(l); make(a).answer(l.app, l.items, false); })
                .setNeutralButton(R.string.steam_later, (x, w) -> { answered = about(l); make(a).later(l.app, l.items); })
                .setOnCancelListener(x -> { answered = about(l); make(a).later(l.app, l.items); })
                .create();
        d.setCanceledOnTouchOutside(false);
        d.show();
        Button yes = d.getButton(DialogInterface.BUTTON_POSITIVE), no = d.getButton(DialogInterface.BUTTON_NEGATIVE), later = d.getButton(DialogInterface.BUTTON_NEUTRAL);
        yes.setEnabled(false);
        no.setEnabled(false);
        later.requestFocus();
        UI.postDelayed(() -> { yes.setEnabled(true); no.setEnabled(true); later.requestFocus(); }, 1000);        // (nobody can have left it yet, but Android can)
        return d;
    }

    @Override public File progress(int app) { File f = new File(Games.userDir(ctx, name(app)), "achievements.txt"); return f.isFile() ? f : null; }
    @Override public File counts(int app) { return counts(ctx, app); }
    @Override public List<Integer> games() {
        List<Integer> out = new ArrayList<>();
        for (Games.Game g : Games.list(ctx)) if (g.complete && app(g.name) != 0) out.add(app(g.name));
        for (int a : SteamSync.APPS) if (!out.contains(a) && progress(a) != null) out.add(a);
        return out;
    }
    @Override public String device() { return ctx.getString(R.string.app_name) + " (" + Build.MODEL + ")"; }
    @Override public boolean orders(int app) {
        StringBuilder all = new StringBuilder();
        File f = new File(Games.userDir(ctx, name(app)), "debug.env");
        try {
            if (f.isFile()) all.append(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
            Process p = new ProcessBuilder("getprop", "debug.ffpr.env").start();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                for (String l; (l = r.readLine()) != null; ) all.append('\n').append(l);
            }
        } catch (IOException e) { Log.w("ffpr", "steam: debug settings", e); }
        return all.indexOf("W64_INPUT=") >= 0 || all.indexOf("W64_CTL=") >= 0;
    }
    @Override public void changed() { UI.post(() -> { for (Runnable r : new ArrayList<>(WATCHERS)) r.run(); }); }
    @Override public void won(int app, List<String> goals) {
        String g = goals.get(0);
        int sp = g.indexOf(' ');
        UI.post(() -> { if (won != null && app == app(GameActivity.running)) won.won(g.substring(0, sp), Integer.parseInt(g.substring(sp + 1)), goals.size()); });
    }
    @Override public void log(String s) { Log.i("ffpr", s); }

    /** AES-GCM with a key that never leaves the Keystore of the device. */
    private static final class Seal implements SteamStore.Seal {
        private static final String KEY = "steam", HOW = "AES/GCM/NoPadding";
        private static final int IV = 12;

        private static SecretKey key(boolean make) throws Exception {
            KeyStore s = KeyStore.getInstance("AndroidKeyStore");
            s.load(null);
            SecretKey k = (SecretKey) s.getKey(KEY, null);
            if (k != null || !make) return k;
            KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            g.init(new KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());
            return g.generateKey();
        }
        @Override public String close(String plain) throws Exception {
            Cipher c = Cipher.getInstance(HOW);
            c.init(Cipher.ENCRYPT_MODE, key(true));
            byte[] iv = c.getIV(), d = c.doFinal(plain.getBytes(StandardCharsets.UTF_8)), all = Arrays.copyOf(iv, IV + d.length);
            System.arraycopy(d, 0, all, IV, d.length);
            return Base64.getEncoder().encodeToString(all);
        }
        @Override public void destroy() throws Exception {
            KeyStore s = KeyStore.getInstance("AndroidKeyStore");
            s.load(null);
            s.deleteEntry(KEY);
        }
        @Override public String open(String sealed) throws Exception {
            try {
                byte[] all = Base64.getDecoder().decode(sealed);
                SecretKey k = key(false);
                if (k == null || all.length <= IV) return null;
                Cipher c = Cipher.getInstance(HOW);
                c.init(Cipher.DECRYPT_MODE, k, new GCMParameterSpec(128, all, 0, IV));
                return new String(c.doFinal(all, IV, all.length - IV), StandardCharsets.UTF_8);
            } catch (IllegalArgumentException | AEADBadTagException | UnrecoverableKeyException | KeyPermanentlyInvalidatedException e) { return null; }
        }
    }
}
