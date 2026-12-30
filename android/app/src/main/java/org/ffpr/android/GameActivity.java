package org.ffpr.android;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.hardware.input.InputManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Process;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Display;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.PixelCopy;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.RelativeLayout;

import org.libsdl.app.SDLActivity;
import org.libsdl.app.SDLControllerManager;

import android.text.format.DateUtils;
import android.widget.Toast;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Locale;

/**
 * Runs one game: SDL3 hosts the window, input and audio; libmain.so is the Win64 runtime that runs the
 * player's own game modules (recompiled on the device) with Direct3D 11 through DXVK.
 */
public class GameActivity extends SDLActivity {
    static final String EXTRA_DIR = "dir", EXTRA_NAME = "name";
    /** Longest side of the render surface when the player asks for a reduced resolution. */
    static final int RENDER_MAX = 1280;
    /** The height of a picture that is RENDER_MAX wide, for a display of w x h. Both sides are a multiple of 16: with an odd height the compositor can corrupt scaled swap chains. */
    static int lowHeight(int w, int h) { return Math.round((float) h * RENDER_MAX / w / 16f) * 16; }

    /** The game that this process runs, null until one starts. */
    static volatile String running;

    static Intent intent(Context c, Games.Game g) {
        c.getSharedPreferences(Launcher.PREFS, MODE_PRIVATE).edit().putString(Launcher.PREF_LAST, g.name).apply();
        return new Intent(c, GameActivity.class).putExtra(EXTRA_DIR, g.dir.getAbsolutePath()).putExtra(EXTRA_NAME, g.name);
    }

    @Override protected String[] getLibraries() { return new String[] { "SDL3", "main" }; }

    @Override protected String[] getArguments() {
        File user = Games.userDir(this, String.valueOf(getIntent().getStringExtra(EXTRA_NAME)));
        user.mkdirs();
        readySaves();
        askWhereLeft();
        return new String[] { String.valueOf(getIntent().getStringExtra(EXTRA_DIR)), user.getAbsolutePath() };
    }

    private final CountDownLatch answered = new CountDownLatch(1);

    private void askWhereLeft() {
        if (!autosave) return;
        SaveCopies saves = SaveTransfer.copies(this, running);
        File user = Games.userDir(this, running), left = new File(user, "left.sav"), none = new File(user, "left.no");
        AtomicBoolean yes = new AtomicBoolean();
        try {
            long newest = saves.newest();
            boolean failed = none.lastModified() > newest && none.lastModified() >= left.lastModified();
            boolean had = left.length() > 0 && left.lastModified() > newest && saves.has(SaveTransfer.AUTOSAVE);
            if (!failed && !had) return;
            String text = had ? getString(R.string.left_ask) : getString(R.string.left_none_go);
            if (failed) text = whyNone(none) + " " + (had ? getString(R.string.left_none_before, date(left)) + " " : "") + text;
            String said = text;
            runOnUiThread(() -> {
                AlertDialog.Builder ask = Question.on(this)
                        .setTitle(failed ? getString(R.string.left_none_title, date(none)) : getString(R.string.left_title, date(left)))
                        .setMessage(said);
                if (had) ask.setPositiveButton(R.string.btn_left, (d, w) -> yes.set(true)).setNegativeButton(R.string.btn_left_not, null);
                else ask.setPositiveButton(R.string.btn_left_not, null);
                ask.show().setOnDismissListener(d -> answered.countDown());
            });
            answered.await();
            if (yes.get()) saves.put(SaveTransfer.AUTOSAVE, left);
            else if (!had) none.delete();
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        catch (IOException | RuntimeException e) {
            String why = getString(R.string.copies_failed, String.valueOf(e.getMessage()));
            runOnUiThread(() -> Toast.makeText(getApplicationContext(), why, Toast.LENGTH_LONG).show());
        }
    }
    private String date(File f) { return DateUtils.formatDateTime(this, f.lastModified(), DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_WEEKDAY | DateUtils.FORMAT_SHOW_TIME | DateUtils.FORMAT_ABBREV_ALL); }
    private String whyNone(File none) throws IOException {
        String why = new String(Files.readAllBytes(none.toPath()), StandardCharsets.UTF_8);
        return getString(why.equals("here") ? R.string.left_none_here : why.equals("lacks") ? R.string.left_none_lacks : R.string.left_none_failed);
    }

    static native void nativeBack();
    static native void nativeLeaving();
    static native void nativeLeft(int ms);
    private boolean autosave;

    /** On-screen pad state for XInput pad 0 (PadView); implemented in android_main.c. */
    static native void nativeSetPad(int buttons, int lt, int rt, int lx, int ly, int rx, int ry);
    /** A click at a relative position of the game surface. */
    static native void nativeTap(float x, float y);
    /** The text for the game's active field, followed by Enter ("": only Enter, which leaves what it had). */
    static native void nativeText(String text);
    /** The game sees the pad at rest while the player writes. */
    static native void nativeMutePad(boolean mute);

    private TextPanel panel;
    private boolean wantsText;
    private int padDown;

    /** Called by android_main.c when a text field of the game opens or closes. */
    void textInput(boolean on) {
        runOnUiThread(() -> {
            wantsText = on;
            if (on) openPanel(); else closePanel();
        });
    }

    private void openPanel() {
        if (panel != null || mLayout == null) return;
        panel = new TextPanel(this, text -> {
            closePanel();
            nativeText(text);
            // (a field that is still open would leave the player without a keyboard)
            mLayout.postDelayed(() -> { if (wantsText) openPanel(); }, 2000);
        });
        RelativeLayout.LayoutParams at = new RelativeLayout.LayoutParams(mLayout.getWidth() * 3 / 5, ViewGroup.LayoutParams.WRAP_CONTENT);
        at.addRule(RelativeLayout.ALIGN_PARENT_TOP);
        at.addRule(RelativeLayout.CENTER_HORIZONTAL);
        at.topMargin = mLayout.getHeight() / 50;
        mLayout.addView(panel, at);
        padDown = 0;
        nativeMutePad(true);
        panel.open();
    }

    private void closePanel() {
        if (panel == null) return;
        panel.close();
        mLayout.removeView(panel);
        panel = null;
        mSurface.requestFocus();
        nativeMutePad(false);
    }

    /** With the panel open, the pad only accepts (A, Start) or leaves (B). SDL still has to see every event. */
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (opening != null && Opening.pressed(e)) opening.leave("a button");
        if (panel == null) return super.dispatchKeyEvent(e);
        int key = e.getKeyCode();
        boolean pad = KeyEvent.isGamepadButton(key) || e.isFromSource(InputDevice.SOURCE_GAMEPAD);
        if (!pad && key != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(e);
        if (pad) handleKeyEvent(mSurface, key, e, null);
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            if (e.getRepeatCount() == 0) padDown = key;
        } else if (padDown == key) {
            padDown = 0;
            if (key == KeyEvent.KEYCODE_BUTTON_A || key == KeyEvent.KEYCODE_BUTTON_START) panel.accept();
            else if (key == KeyEvent.KEYCODE_BUTTON_B || key == KeyEvent.KEYCODE_BACK) panel.cancel();
        }
        return true;
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if (opening != null && (e.getAxisValue(MotionEvent.AXIS_HAT_X) != 0 || e.getAxisValue(MotionEvent.AXIS_HAT_Y) != 0)) opening.leave("a button");
        if (panel != null && e.isFromSource(InputDevice.SOURCE_JOYSTICK)) return SDLControllerManager.handleJoystickMotionEvent(e);
        return super.dispatchGenericMotionEvent(e);
    }

    static boolean hasGamepad() {
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice d = InputDevice.getDevice(id);
            if (d != null && !d.isVirtual() && (d.getSources() & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD) return true;
        }
        return false;
    }

    private EarnedNotice earned;
    /** The game is on no screen: the notices wait. */
    private boolean unseen;

    @Override protected void onStart() {
        super.onStart();
        unseen = false;
        if (earned != null) earned.hold(false);
    }

    @Override protected void onStop() {
        // WHY: Android takes the surface away after onStop, and the game cannot go on without it.
        if (autosave) nativeLeft(500);
        if (running != null) {
            SaveCopies copies = SaveTransfer.copies(this, running);
            new Thread(() -> copySaves(copies), "ffpr-copies").start();
        }
        unseen = true;
        if (earned != null) earned.hold(true);
        super.onStop();
    }

    private void copySaves(SaveCopies copies) {
        if (!getSharedPreferences(Launcher.PREFS, MODE_PRIVATE).getBoolean(Launcher.PREF_COPIES, false)) return;
        try { copies.keep(); }
        catch (Throwable t) { Log.w("ffpr", "no copy of the saves", t); }
    }

    private boolean stuck;

    private void readySaves() {
        SaveCopies copies = SaveTransfer.copies(this, running);
        for (String why; (why = finish(copies)) != null; ) askAgain(why);
        copySaves(copies);
    }
    private static String finish(SaveCopies copies) {
        try { copies.finish(); return null; }
        catch (IOException | RuntimeException e) { return String.valueOf(e.getMessage()); }
    }
    private void askAgain(String why) {
        CountDownLatch again = new CountDownLatch(1);
        runOnUiThread(() -> {
            stuck = true;
            if (isDestroyed()) { close(); return; }
            Question.on(this).setTitle(running)
                    .setMessage(getString(R.string.copies_stuck, running, why))
                    .setPositiveButton(R.string.page_try, (d, w) -> { stuck = false; again.countDown(); })
                    .setNegativeButton(R.string.btn_close, (d, w) -> close())
                    .setOnCancelListener(d -> close())
                    .show();
        });
        try { again.await(); }
        catch (InterruptedException ignored) { }
    }
    private void close() {
        finish();
        Process.killProcess(Process.myPid());
    }

    private Opening opening;
    /** Called by android_main.c when the game shows its first image. */
    void firstImage() {
        runOnUiThread(() -> {
            SurfaceView game = mSurface;
            if (opening != null) opening.watch((to, done, on) -> PixelCopy.request(game, to, done, on));
        });
    }
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        if (opening != null && e.getActionMasked() == MotionEvent.ACTION_DOWN) opening.leave("a touch");
        return super.dispatchTouchEvent(e);
    }

    /** Called by android_main.c when the game gives an achievement, or several at once (a save brought from a PC): the first is named.
     *  count 0: only some that the list had, earned again. If they are new on Steam, SteamSync says so (Steam.won). */
    void achievementEarned(String name, int goal, int count) {
        if (count > 0) runOnUiThread(() -> sayEarned(name, goal, count));
        Steam.earned(this, running);
    }
    private void sayEarned(String name, int goal, int count) {
        if (running == null || mLayout == null || isDestroyed()) return;
        String text = null;
        if (count == 1) {
            List<Achievements.Goal> all = Achievements.of(this, running);
            for (Achievements.Goal g : all) if (g.name.equals(name) && g.goal == goal) text = Achievements.text(this, all, g);
        }
        String heading = getString(text != null ? R.string.ach_earned : R.string.btn_achievements);
        if (text == null) text = getResources().getQuantityString(R.plurals.ach_earned_many, count, count);
        notice().say(heading, text);
    }

    /** Called by Deck when a last chance of the guide has begun. here: it is about what is left in the place where the party is. */
    void lastChance(String what, boolean here) {
        runOnUiThread(() -> {
            if (running == null || mLayout == null || isDestroyed()) return;
            notice().warn(getString(here ? R.string.guide_last_here : R.string.guide_last), what);
        });
    }
    /** Called by android_main.c when a tap turns fast-forward on for the first time. The second screen shows it all the time. */
    void speedTapped(float times) {
        runOnUiThread(() -> {
            if (running == null || mLayout == null || isDestroyed() || deck != null && deck.showing()) return;
            String button = Speed.name(Speed.button(getSharedPreferences(Launcher.PREFS, MODE_PRIVATE), Speed.TAPPED));
            notice().fast(getString(R.string.speed_on, Speed.say(times)), getString(R.string.speed_off, button));
        });
    }
    /** Called by android_main.c: how it went with the save of its own (QUICK_... in w64.h). */
    void quickSaid(int what) {
        runOnUiThread(() -> {
            if (running == null || mLayout == null || isDestroyed()) return;
            SharedPreferences p = getSharedPreferences(Launcher.PREFS, MODE_PRIVATE);
            String load = Speed.name(Speed.button(p, Speed.LOAD));
            long when = new File(Games.userDir(this, running), what == 6 ? "quick.old" : "quick.sav").lastModified();
            String title = getString(R.string.extras_quick), text;
            switch (what) {
            case 0: text = getString(R.string.quick_saved, load); break;
            case 1: case 6: text = getString(R.string.quick_again, load, android.text.format.DateUtils.formatDateTime(this, when, android.text.format.DateUtils.FORMAT_SHOW_TIME | android.text.format.DateUtils.FORMAT_SHOW_DATE | android.text.format.DateUtils.FORMAT_ABBREV_ALL)); break;
            case 2: text = getString(R.string.quick_none); break;
            case 3: text = getString(R.string.quick_other); break;
            case 4: text = getString(R.string.quick_not_here); break;
            default: text = getString(R.string.quick_failed);
            }
            notice().quick(title, text);
        });
    }
    private EarnedNotice notice() {
        if (earned == null) {
            earned = new EarnedNotice(this, mLayout, getSharedPreferences(Launcher.PREFS, MODE_PRIVATE).getBoolean(Launcher.PREF_NOTICE_TOP, false));
            earned.hold(unseen);
        }
        return earned;
    }

    private java.util.Set<String> toldToAnswer;

    /** A save brought something that Steam does not have: it waits for an answer, which the list of games asks for. Not here:
     *  a button of the game pressed at the wrong moment must not answer it. */
    private void steamChanged() {
        SteamSync.Line l = Steam.view().game(Steam.app(running));
        if (l == null || !l.ask || l.items.equals(toldToAnswer) || l.held() == 0 || mLayout == null || mLayout.getWidth() == 0) return;
        toldToAnswer = l.items;
        notice().say("Steam", getResources().getQuantityString(R.plurals.steam_waiting_notice, l.held(), l.held()));
    }
    private final Runnable steamWatch = this::steamChanged;

    private PadView touchPad;
    private final InputManager.InputDeviceListener padWatch = new InputManager.InputDeviceListener() {
        @Override public void onInputDeviceAdded(int id) { showTouchPad(); }
        @Override public void onInputDeviceRemoved(int id) { showTouchPad(); }
        @Override public void onInputDeviceChanged(int id) { showTouchPad(); }
    };

    /** The on-screen pad is there while no gamepad is connected, and always if the player asks for it. */
    private void showTouchPad() {
        boolean want = !hasGamepad() || getSharedPreferences(Launcher.PREFS, MODE_PRIVATE).getBoolean(Launcher.PREF_TOUCH_PAD, false);
        if (mLayout == null || want == (touchPad != null)) return;
        if (want) {
            touchPad = new PadView(this);
            touchPad.onChange = () -> { if (earned != null) earned.padChanged(); };
            // Right above the game's surface, under the text panel.
            mLayout.addView(touchPad, mLayout.indexOfChild(mSurface) + 1,
                    new RelativeLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            touchPad.release();
            mLayout.removeView(touchPad);
            touchPad = null;
        }
        if (earned != null) earned.padChanged();
    }

    /** The games run at 60 frames per second. On a screen at 60 Hz each frame stays for the same time; with any other
     *  rate that is not a multiple some stay longer, and a faster screen only uses more power. */
    private void askFor60Hz() {
        Display d = getWindowManager().getDefaultDisplay();
        Display.Mode now = d.getMode(), best = null;
        for (Display.Mode m : d.getSupportedModes())
            if (m.getPhysicalWidth() == now.getPhysicalWidth() && m.getPhysicalHeight() == now.getPhysicalHeight()
                    && Math.abs(m.getRefreshRate() - 60f) < 1f) best = m;
        Log.i("ffpr", "screen at " + now.getRefreshRate() + " Hz" + (best == null ? ", no mode of 60 Hz" : ""));
        if (best == null || best.getModeId() == now.getModeId()) return;
        WindowManager.LayoutParams p = getWindow().getAttributes();
        p.preferredDisplayModeId = best.getModeId();
        getWindow().setAttributes(p);
    }

    /** The panel of the second screen, if the player wants it. */
    private Deck deck;

    private volatile boolean inFront;

    @Override protected void onResume() {
        super.onResume();
        inFront = true;
        if (autosave) {
            nativeBack();
            nativeMutePad(panel != null);
        }
        if (opening != null) opening.away(false);
        if (deck != null) deck.resume();
        if (running == null) return;
        Steam.won = this::sayEarned;
        Steam.watch(steamWatch);
        Steam.front(this, running);
    }

    @Override protected void onPause() {
        inFront = false;
        if (autosave) {
            // WHY: the game saves only between two steps.
            nativeMutePad(true);
            nativeLeaving();
        }
        if (opening != null) opening.away(true);
        if (deck != null) deck.pause();
        Steam.won = null;
        Steam.unwatch(steamWatch);
        Steam.front(this, null);
        super.onPause();
    }

    /** Called by android_main.c when the game has failed, just before the process ends. A game opened from the list has the list
     *  under it; one opened by a shortcut or a front end has nothing, so the list is brought up to say what happened. */
    void gameFailed() {
        if (!inFront || !isTaskRoot()) return;
        startActivity(new Intent(this, RestartActivity.class).putExtra(RestartActivity.EXTRA_PID, Process.myPid())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
    }

    /** As SDL does it for a window that fills the screen, so that nothing moves when it does. */
    private void hideBars() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FORCE_NOT_FULLSCREEN);
    }

    @Override protected void onDestroy() {
        // WHY: SDL waits here for the thread that asks.
        answered.countDown();
        if (stuck) Process.killProcess(Process.myPid());
        if (deck != null) deck.close();
        getSystemService(InputManager.class).unregisterInputDeviceListener(padWatch);
        super.onDestroy();
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        DeckView.dress(getSharedPreferences(Launcher.PREFS, MODE_PRIVATE).getString(Looks.PREF_LOOK, ""));
        if (mSurface == null) return;
        running = getIntent().getStringExtra(EXTRA_NAME);
        autosave = getSharedPreferences(Launcher.PREFS, MODE_PRIVATE).getBoolean(Launcher.PREF_AUTOSAVE, false);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);
        // (Android paints a strip behind each system bar, and the upper one can stay over the game after the bar has gone)
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        // WHY: SDL's onCreate leaves a message that shows the bars, until its window exists; this one comes after it and before the first drawing
        new Handler(getMainLooper()).post(this::hideBars);
        askFor60Hz();
        showTouchPad();
        if (running != null) mLayout.addView(opening = new Opening(this, running), mLayout.indexOfChild(mSurface) + 1,
                new RelativeLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (getSharedPreferences(Launcher.PREFS, MODE_PRIVATE).getBoolean(Launcher.PREF_DECK, false)) deck = new Deck(this);
        getSystemService(InputManager.class).registerInputDeviceListener(padWatch, null);
        VulkanDriverManager.Config vk = VulkanDriverManager.load(this, Launcher.PREFS);
        nativeSetenv("NINAH_VK_DRIVER", vk.mode);
        nativeSetenv("NINAH_VK_DRIVER_DIR", vk.dir);
        nativeSetenv("NINAH_VK_DRIVER_LIB", vk.lib);
        nativeSetenv("NINAH_VK_DRIVER_NAME", vk.name);
        nativeSetenv("NINAH_VK_TEMP_DIR", VulkanDriverManager.tempDir(this).getAbsolutePath());
        new File(Games.userDir(this, running), Packs.LACKS).delete();
        String speed = Speed.env(getSharedPreferences(Launcher.PREFS, MODE_PRIVATE));
        if (speed != null) nativeSetenv("W64_SPEED", speed);
        if (getSharedPreferences(Launcher.PREFS, MODE_PRIVATE).getBoolean(Launcher.PREF_LOGOS, false)) nativeSetenv("W64_SKIP_LOGOS", "1");
        if (getSharedPreferences(Launcher.PREFS, MODE_PRIVATE).getBoolean(Launcher.PREF_RUN, false)) nativeSetenv("W64_RUN", "1");
        String quick = Speed.quick(getSharedPreferences(Launcher.PREFS, MODE_PRIVATE));
        if (quick != null) nativeSetenv("W64_QUICK", quick);
        String show = Speed.show(getSharedPreferences(Launcher.PREFS, MODE_PRIVATE));
        if (show != null) nativeSetenv("W64_SHOW", show);
        if (getSharedPreferences(Launcher.PREFS, MODE_PRIVATE).getBoolean(Launcher.PREF_WORDS, false)) nativeSetenv("W64_WORDS", "1");
        if (getSharedPreferences(Launcher.PREFS, MODE_PRIVATE).getBoolean(Launcher.PREF_WAIT, false)) nativeSetenv("W64_WAIT", "1");
        String packs = Packs.env(getSharedPreferences(Launcher.PREFS, MODE_PRIVATE), new File(String.valueOf(getIntent().getStringExtra(EXTRA_DIR))), running);
        if (packs != null) nativeSetenv("W64_PACKS", packs);
        SharedPreferences looks = getSharedPreferences(Launcher.PREFS, MODE_PRIVATE);
        String look = looks.getString(Looks.PREF_LOOK, ""), colour = Looks.colour(look);
        if (colour != null) nativeSetenv("W64_LOOK", colour);
        String filter = Filters.env(looks.getString(Filters.PREF_FILTER, ""));
        if (filter != null) nativeSetenv("W64_FILTER", filter);
        File buttons = new File(getFilesDir(), "buttons.bin");
        if (looks.getBoolean(Looks.PREF_BUTTONS, false) && Looks.write(buttons, look)) nativeSetenv("W64_BUTTONS", buttons.getAbsolutePath());
        if (looks.getBoolean(Launcher.PREF_PORTRAITS, false)) nativeSetenv("W64_PORTRAITS", "1");
        nativeSetenv("W64_LANG", Locale.getDefault().stripExtensions().toLanguageTag());
        if (Games.order(running) < Games.KNOWN.length) {
            String walk = getSharedPreferences(Launcher.PREFS, MODE_PRIVATE).getString(Launcher.PREF_WALK, "");
            if (walk.equals("60") || walk.equals("80") || walk.equals("120")) nativeSetenv("W64_WALK", walk);
        }
        nativeSetenv("W64_STEAM_COUNTS", Steam.counts(this, Steam.app(running)).getAbsolutePath());
        nativeSetenv("W64_FONT_DIR", new File(getFilesDir(), "fonts").getAbsolutePath());
        // The whole display: the view has no size yet.
        DisplayMetrics dm = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(dm);
        int w = Math.max(dm.widthPixels, dm.heightPixels), h = Math.min(dm.widthPixels, dm.heightPixels);
        if (w > RENDER_MAX && getSharedPreferences(Launcher.PREFS, MODE_PRIVATE).getBoolean(Launcher.PREF_LOW_RES, false)) {
            h = lowHeight(w, h);
            w = RENDER_MAX;
            mSurface.setLayoutParams(new RelativeLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            mSurface.getHolder().setFixedSize(w, h);
        }
        Log.i("ffpr", "render surface " + w + "x" + h + " (display " + dm.widthPixels + "x" + dm.heightPixels + ")");
        nativeSetenv("W64_RENDER_SIZE", w + "x" + h);
    }
}
