package org.ffpr.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.text.format.DateUtils;
import android.view.WindowManager;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Start screen: the installed games, adding one from a folder, and the settings.
 * For front ends: am start -n org.ffpr.android.steam/org.ffpr.android.Launcher --es play "FINAL FANTASY IV"
 */
public class Launcher extends Activity {
    private static final int PICK_FOLDER = 1, PICK_VK_DRIVER = 2, EXPORT_LOG = 3, SAVES_IN = 4, SAVES_OUT = 5;
    static final String PREFS = "ffpr", PREF_LOW_RES = "low_res", PREF_TOUCH_PAD = "touch_pad", PREF_NOTICE_TOP = "notice_top", PREF_DECK = "second_screen", PREF_GUIDE = "guide", PREF_LOGOS = "skip_logos", PREF_RUN = "run", PREF_PORTRAITS = "portraits", PREF_WORDS = "words_tried", PREF_ONE_MAP = "one_map", PREF_ORDER = "turn_order", PREF_WAIT = "battles_wait", PREF_LAST = "last", PREF_TREE = "tree", PREF_WALK = "walk_speed", PREF_COPIES = "save_copies", PREF_AUTOSAVE = "autosave";
    /** A game by its name or its folder, to open it without showing this list. */
    static final String EXTRA_PLAY = "play";
    /** A game whose copy is unfinished, to say so when a shortcut brings the list up. */
    static final String EXTRA_UNFINISHED = "unfinished";

    /** The one in front of the player, null while there is none: a copy outlives it. */
    private static Launcher shown;
    Home home;
    private Page page;
    /** For the page of the saves: bring them, take them, and which of the two is running now (0: none). */
    static final int IN = SAVES_IN, OUT = SAVES_OUT, BACK = 6;
    static int busy;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final java.util.concurrent.ExecutorService reader = java.util.concurrent.Executors.newSingleThreadExecutor();

    SharedPreferences prefs() { return getSharedPreferences(PREFS, MODE_PRIVATE); }
    boolean is(String pref) { return prefs().getBoolean(pref, false); }
    void set(String pref, boolean on) { prefs().edit().putBoolean(pref, on).apply(); }
    String last() { return prefs().getString(PREF_LAST, ""); }
    boolean hasDeck() { return Deck.has(this); }

    // ---- the pages: the start screen, and one of the others over it ----

    private void open(Page p) {
        page = p;
        setContentView(p);
        Page.whole(getWindow());
        p.requestFocus();
    }
    void add() { pickFolder(PICK_FOLDER); }
    void steam() { startActivity(new Intent(this, SteamActivity.class)); }
    void saves() { open(new SavesPage(this)); }
    void folder(int what) { pickFolder(what); }
    void older() {
        List<String> games = new ArrayList<>();
        for (String g : Games.KNOWN) if (!SaveTransfer.copies(this, g).list().isEmpty()) games.add(g);
        if (games.isEmpty()) { say(getString(R.string.page_saves_old), getString(R.string.copies_none)); return; }
        if (games.size() == 1) { older(games.get(0), 0); return; }
        Question q = Question.menu(this, null, getString(R.string.page_saves_old));
        for (String g : games) q.row(PageArt.number(Games.order(g) + 1, false), g, () -> older(g, 0));
        q.show();
    }
    private void older(String game, int from) {
        if (game.equals(GameActivity.running)) { say(game, getString(R.string.copies_open)); return; }
        List<File> all = SaveTransfer.copies(this, game).list();
        int left = all.size() - from, to = from + (left > 6 ? 5 : left);
        Question q = Question.menu(this, PageArt.number(Games.order(game) + 1, false), game);
        for (File f : all.subList(from, to)) {
            String date = DateUtils.formatDateTime(this, SaveCopies.dateOf(f).getTime(), DateUtils.FORMAT_NO_YEAR | DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_WEEKDAY | DateUtils.FORMAT_SHOW_TIME | DateUtils.FORMAT_ABBREV_ALL);
            q.row(GuideArt.CHEST, date, () -> {
                AlertDialog d = Question.on(this).setTitle(date).setMessage(getString(R.string.copies_ask, game))
                        .setPositiveButton(R.string.btn_go_back, (d2, w) -> goBack(game, f, date)).setNegativeButton(R.string.btn_close, null).show();
                d.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
            });
        }
        if (left > 6) q.row(PageArt.GO, getString(R.string.page_more), () -> older(game, to));
        q.show();
    }
    private void goBack(String game, File copy, String date) {
        Context app = getApplicationContext();
        busy = BACK;
        page.redo();
        new Thread(() -> {
            SaveCopies copies = SaveTransfer.copies(app, game);
            String msg;
            boolean good = false;
            try {
                synchronized (SaveCopies.LOCK) {
                    if (game.equals(GameActivity.running)) msg = app.getString(R.string.copies_open);
                    else {
                        copies.goBack(copy);
                        msg = app.getString(R.string.copies_back, game, date);
                        good = true;
                    }
                }
            } catch (Throwable t) { msg = copies.unfinished() ? app.getString(R.string.copies_stuck, game, t.getMessage()) : app.getString(R.string.copies_failed, t.getMessage()); }
            String m = msg;
            boolean ok = good;
            ui.post(() -> {
                busy = 0;
                if (shown == null) Toast.makeText(app, m, Toast.LENGTH_LONG).show();
                else if (!shown.page.told(BACK, m, ok)) shown.say(shown.getString(R.string.page_saves_old), m);
            });
        }, "ffpr-io").start();
    }
    /** game: 0 for the last one. */
    void achievements(int game) {
        int last = Games.order(last()) + 1;
        open(new AchievementsPage(this, game > 0 ? game : last <= 6 ? last : 1));
    }
    void options() { options(null); }
    void options(String at) { open(new OptionsPage(this, at)); }
    void extras() { open(new ExtrasPage(this)); }
    void importDriver() { openDocument(PICK_VK_DRIVER); }
    void help() {
        Question.on(this).setTitle(R.string.page_help).setMessage(getString(R.string.page_help_text, Games.root(this).getAbsolutePath(), new File(getExternalFilesDir(null), "user").getAbsolutePath())
                + "\n\n" + getString(R.string.page_deck) + ". " + getString(R.string.opt_deck_help) + "\n\n" + getString(R.string.page_guide) + ". " + getString(R.string.opt_guide_help)
                + "\n\n" + getString(R.string.steam_title) + ". " + getString(R.string.steam_what)).setPositiveButton(R.string.btn_close, null).show();
    }
    @Override public void onBackPressed() {
        if (page == null || page.back()) return;
        if (page != home) open(home); else super.onBackPressed();
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (playFrom(getIntent())) return;
        if (!isTaskRoot() && Intent.ACTION_MAIN.equals(getIntent().getAction()) && getIntent().hasCategory(Intent.CATEGORY_LAUNCHER)) {
            finish();
            return;
        }
        Games.root(this).mkdirs();
        shown = this;
        open(home = new Home(this));
        String was = b == null ? "" : b.getString("page", "");
        if (was.equals("saves")) saves(); else if (was.equals("options")) options(); else if (was.equals("extras")) extras(); else if (was.equals("achievements")) achievements(0);
        keepOn();
        sayUnfinished(getIntent());
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        if (page != null) b.putString("page", page instanceof SavesPage ? "saves" : page instanceof OptionsPage ? "options" : page instanceof ExtrasPage ? "extras" : page instanceof AchievementsPage ? "achievements" : "");
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); if (!playFrom(i)) sayUnfinished(i); }
    @Override protected void onResume() {
        super.onResume();
        if (home == null || isFinishing()) return;
        shown = this;           // (one that lay over this one has gone)
        refresh();
        if (Copying.now != null) return;
        sayFailure();
        Steam.sendLeft(this);
        Steam.watch(steamWatch);
    }
    @Override protected void onPause() { Steam.unwatch(steamWatch); super.onPause(); }

    private final Runnable steamWatch = this::steamChanged;
    private void steamChanged() {
        if (home == null) return;
        refresh();
        if (notice == null || !notice.isShowing()) { AlertDialog d = Steam.askNext(this); if (d != null) notice = d; }
    }

    @Override protected void onDestroy() {
        if (notice != null) notice.dismiss();       // (not closed by the player: it is said again)
        if (shown == this) shown = null;
        reader.shutdown();
        super.onDestroy();
    }

    private AlertDialog notice;

    /** The last game did not get to its first image: why, once. Not while it is still running in this process. It counts as said
     *  when the player closes the notice, so it comes back if Android rebuilds the list under it. */
    private void sayFailure() {
        if (GameActivity.running != null || notice != null && notice.isShowing()) return;
        String game = prefs().getString(PREF_LAST, "");
        Failure f = Failure.unsaid(this, game);
        if (f == null) return;
        notice = Question.on(this)
                .setTitle(f.title(this))
                .setMessage(f.message(this))
                .setPositiveButton(R.string.page_save_log, (d, w) -> { Failure.told(this, game); exportLog(); })
                .setNegativeButton(R.string.btn_close, (d, w) -> Failure.told(this, game))
                .setOnCancelListener(d -> Failure.told(this, game))
                .show();
        notice.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
    }

    /** A shortcut opened a game that is not whole: the list says why and offers to continue the copy. */
    private void sayUnfinished(Intent i) {
        if (i == null) return;
        String name = i.getStringExtra(EXTRA_UNFINISHED);
        if (name == null) return;
        i.removeExtra(EXTRA_UNFINISHED);
        Games.Game g = Games.find(this, name);
        Question.on(this)
                .setTitle(R.string.page_part)
                .setMessage(getString(R.string.page_unfinished, name))
                .setPositiveButton(R.string.page_finish, (d, w) -> continueCopy(g))
                .setNegativeButton(R.string.btn_close, null)
                .show().getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
    }

    /** A front end asked for a game: leaving it goes back there, not to this list. */
    private boolean playFrom(Intent i) {
        String key = i.getStringExtra(EXTRA_PLAY);
        if (key == null) return false;
        startActivity(PlayActivity.intent(this, key));
        finish();
        return true;
    }

    /** Asks the home screen for a shortcut to a game; Android shows it to the player before adding it. */
    void pin(Games.Game g) {
        Bitmap icon = GameIcon.of(g);
        ShortcutInfo s = new ShortcutInfo.Builder(this, g.name).setShortLabel(Games.shortName(g.name)).setLongLabel(g.name)
                .setIcon(icon != null ? Icon.createWithAdaptiveBitmap(icon) : Icon.createWithResource(this, R.mipmap.ic_launcher))
                .setIntent(PlayActivity.intent(this, g.name)).build();
        ShortcutManager home = getSystemService(ShortcutManager.class);
        if (!home.isRequestPinShortcutSupported() || !home.requestPinShortcut(s, null)) say(getString(R.string.page_no_shortcut), getString(R.string.err_shortcut));
    }

    /** Looks again at what is on the storage, away from the main thread. */
    void refresh() { refresh(() -> { }); }
    private void refresh(Runnable then) {
        if (reader.isShutdown()) return;
        reader.execute(() -> {
            Library l = Library.read(getApplicationContext());
            ui.post(() -> { if (!isDestroyed()) { home.show(l); if (page != home) page.redo(); then.run(); } });
        });
    }
    private void say(String title, String text) { Question.on(this).setTitle(title).setMessage(text).setPositiveButton(R.string.btn_close, null).show(); }

    void launch(Games.Game g) {
        startActivity(GameActivity.running == null ? GameActivity.intent(this, g) : PlayActivity.intent(this, g.name));
    }

    /** The old-version notice: the main button leaves it alone; the quieter one goes on anyway. */
    private AlertDialog oldNotice(String message, int anyway, Runnable onAnyway) {
        AlertDialog d = Question.on(this)
                .setTitle(R.string.page_old_title)
                .setMessage(message)
                .setPositiveButton(R.string.btn_close, null)
                .setNegativeButton(anyway, (d2, w) -> onAnyway.run())
                .show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).requestFocus();
        return d;
    }

    void showOldForOpen(Games.Game g) {
        oldNotice(GameVersions.oldMessage(this, g.found, g.needed), R.string.page_open_anyway, () -> launch(g));
    }

    /** Goes on copying that game from the folder its unfinished copy came from, when Android still lets the app read it. */
    void continueCopy(Games.Game g) {
        String saved = g != null ? Games.readTree(g.dir) : null;
        // An old copy without a mark has no folder saved with it; the last one chosen is all the app knows.
        if (saved == null && g != null && !Games.mark(g.dir).isFile()) saved = prefs().getString(PREF_TREE, "");
        if (saved != null && !saved.isEmpty()) {
            Uri uri = Uri.parse(saved);
            for (android.content.UriPermission p : getContentResolver().getPersistedUriPermissions()) {
                if (p.getUri().equals(uri) && p.isReadPermission()) { importFrom(uri); return; }
            }
        }
        pickFolder(PICK_FOLDER);
    }

    /** Opens in Download: that is where a folder copied from a PC can go (Android does not let anybody pick the storage root). */
    private void pickFolder(int req) {
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).putExtra(DocumentsContract.EXTRA_INITIAL_URI,
                DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Download")), req);
    }
    private void openDocument(int req) {
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), req);
    }
    void about() {
        String t = getString(R.string.fork_about, BuildConfig.VERSION_NAME, FORK, ORIGINAL) + "\n\n" + getString(R.string.about) + "\n\n";
        Question q = (Question) Question.on(this).setTitle(R.string.btn_about).setMessage(t).setPositiveButton(R.string.btn_close, null)
                .setNegativeButton(R.string.fork_open, (d, w) -> browse(FORK)).setNeutralButton(R.string.fork_original, (d, w) -> browse(ORIGINAL)).show();
        reader.execute(() -> {
            String all;
            try (java.io.InputStream in = getAssets().open("licenses.txt"); java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
                byte[] b = new byte[8192];
                for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
                all = out.toString("UTF-8");
            } catch (java.io.IOException e) { all = String.valueOf(e.getMessage()); }
            String text = t + all;
            ui.post(() -> { if (q.isShowing()) q.message(text); });
        });
    }
    private static final String FORK = "https://github.com/catmona/ffpr-recompiled", ORIGINAL = "https://github.com/ElKiro1311/ffpr-recompiled";
    private void browse(String page) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(page))); }
        catch (android.content.ActivityNotFoundException e) { Toast.makeText(this, getString(R.string.fork_no_browser, page), Toast.LENGTH_LONG).show(); }
    }

    void exportLog() {
        String name = "ffpr-log-" + new java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US).format(new java.util.Date()) + ".txt";
        startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain")
                .putExtra(Intent.EXTRA_TITLE, name), EXPORT_LOG);
    }

    /** Device, driver and the end of the last game's runtime.log; the folder names in it are the app's own. */
    private String diagnosticLog() {
        StringBuilder sb = new StringBuilder();
        sb.append("APK ").append(BuildConfig.VERSION_NAME).append(" (").append(BuildConfig.VERSION_CODE).append(")\n");
        sb.append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append(", Android ").append(Build.VERSION.RELEASE).append('\n');
        String last = prefs().getString(PREF_LAST, "");
        Failure failure = Failure.last(this, last);
        if (failure != null) sb.append(failure.forLog(this));
        sb.append("Driver: ").append(VulkanDriverManager.describeActive(this, VulkanDriverManager.load(this, PREFS))).append('\n');
        sb.append("Game: ").append(last).append("\n");
        Games.Game gv = last.isEmpty() ? null : Games.find(this, last);
        sb.append("Game version: ").append(gv != null && gv.found != null ? gv.found : "unknown")
                .append(", Unity: ").append(gv != null && gv.unity != null ? gv.unity : "unknown").append("\n\n");
        try (RandomAccessFile f = new RandomAccessFile(new File(Games.userDir(this, last), "runtime.log"), "r")) {
            long from = Math.max(0, f.length() - (4L << 20));
            f.seek(from);
            byte[] b = new byte[(int) (f.length() - from)];
            f.readFully(b);
            sb.append(new String(b, StandardCharsets.UTF_8));
        } catch (Exception e) { sb.append("no runtime.log\n"); }
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new ProcessBuilder("logcat", "-d", "-t", "300", "-s", "ffpr:V", "AndroidRuntime:E", "DEBUG:V")
                .start().getInputStream(), StandardCharsets.UTF_8))) {
            sb.append("--- logcat ---\n");
            for (String l; (l = br.readLine()) != null; ) sb.append(l).append('\n');
        } catch (Exception ignored) { }
        return sb.toString();
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        Uri uri = res == RESULT_OK && data != null ? data.getData() : null;
        if (uri == null) return;
        if (req == PICK_FOLDER) {
            try { getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) { }
            prefs().edit().putString(PREF_TREE, uri.toString()).apply();
            importFrom(uri);
            return;
        }
        Context app = getApplicationContext();
        if (req == SAVES_IN || req == SAVES_OUT) { busy = req; page.redo(); }
        new Thread(() -> {
            String msg;
            boolean good = true;
            try {
                if (req == EXPORT_LOG) {
                    try (OutputStream os = app.getContentResolver().openOutputStream(uri)) { os.write(diagnosticLog().getBytes(StandardCharsets.UTF_8)); }
                    msg = getString(R.string.msg_log_exported);
                } else if (req == SAVES_IN) msg = new SaveTransfer(app).bring(uri);
                else if (req == SAVES_OUT) msg = new SaveTransfer(app).take(uri);
                else msg = getString(R.string.vk_status_imported, VulkanDriverManager.importFromUri(this, PREFS, uri));
            } catch (Throwable t) { msg = getString(R.string.err_failed, String.valueOf(t.getMessage())); good = false; }
            final String m = msg;
            final boolean ok = good;
            ui.post(() -> {
                if (busy == req) busy = 0;
                if (shown != null && shown.page.told(req, m, ok)) return;
                if (shown != null && (req == SAVES_IN || req == SAVES_OUT)) shown.say(getString(R.string.page_saves), m);
                else Toast.makeText(app, m, Toast.LENGTH_LONG).show();
            });
        }, "ffpr-io").start();
    }

    private void importFrom(Uri tree) {
        startImport(tree, false);
    }
    private void keepOn() {
        if (Copying.now != null) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    /** Looks at the version before copying anything: an old copy is warned about, and only copied on the player's say-so. */
    private void startImport(Uri tree, boolean allowOld) {
        if (Copying.now != null) return;
        Copying now = Copying.now = new Copying();
        keepOn();
        home.redo();
        GameImporter[] own = new GameImporter[1];
        GameImporter imp = own[0] = new GameImporter(this, (file, done, total, bps) -> {
            boolean first = now.game == null;
            now.at(own[0].gameName(), done, total, bps);
            ui.post(() -> { if (shown != null && Copying.now == now) shown.copying(first ? now.game : null); });
        });
        new Thread(() -> {
            GameVersions.Info v = allowOld ? null : imp.peek(tree);
            if (v != null && v.isOld(imp.gameName())) {
                final String gname = imp.gameName();
                ui.post(() -> {
                    Copying.now = null;
                    if (shown == null || shown.isFinishing()) return;     // (left while it was being read: nowhere to ask)
                    shown.keepOn();
                    shown.home.redo();
                    if (now.stopping()) return;
                    shown.oldNotice(GameVersions.oldMessage(shown, v.game, v.needed(gname)), R.string.btn_add_anyway,
                            () -> shown.startImport(tree, true));
                });
                return;
            }
            GameImporter.Result r = now.stopping() ? new GameImporter.Result(false, "") : imp.importTree(tree, allowOld);
            ui.post(() -> {
                Copying.now = null;
                if (shown != null) shown.copied(imp.gameName(), tree, r, now.stopping());
            });
        }, "ffpr-import").start();
    }
    private void copying(String begun) {
        if (begun != null) home.choose(Games.order(begun) + 1);
        home.redo();
    }
    private void copied(String game, Uri tree, GameImporter.Result r, boolean stopped) {
        keepOn();
        refresh(() -> { if (r.ok) home.added(Games.order(game) + 1); });
        if (!r.ok && !stopped && !isFinishing()) Question.on(this).setTitle(R.string.page_failed).setMessage(r.message).setPositiveButton(R.string.page_try, (d, w) -> importFrom(tree)).setNegativeButton(R.string.btn_close, null).show();
    }
}
