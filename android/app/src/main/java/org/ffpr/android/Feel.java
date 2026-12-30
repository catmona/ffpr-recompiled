package org.ffpr.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.SystemClock;
import android.os.Vibrator;
import android.util.Log;
import android.view.HapticFeedbackConstants;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * What the second screen lets the player hear and feel. The sounds are those of the running game, played by the game itself (runtime/src/sound.c): the app has none.
 * The vibration is Android's own and follows its setting for touch. What the finger does ticks and clicks; of what happens by itself only a goal, a whole place and
 * a last chance say something, for the game has its own sound for a chest.
 */
final class Feel {
    static final String PREF_FEEL = "touch_feel";
    static final int OFF = 0, VIBRATION = 1, BOTH = 2;

    enum Event {
        TAB("choice", TICK), TILE("choice", TICK), KEY("choice", CLICK), NOT("beep", DOUBLE), HINT("open", HEAVY), CLOSE("close", TICK),
        CHEST(null, NOTHING), PLACE("found", CLICK), GOAL("save", HEAVY), WARNING("alert", DOUBLE), CLEARED(null, NOTHING);

        /** The name of the sound in sound.c. */
        final String sound;
        final int touch;
        Event(String sound, int touch) { this.sound = sound; this.touch = touch; }
    }
    static final int NOTHING = 0, TICK = 1, CLICK = 2, HEAVY = 3, DOUBLE = 4;
    /** One touch does one thing, also where it changes the page and the tab, and where it ends a movement whose sound is still due: that one is heard. So many thousandths of a second. */
    private static final int ONE = 50;

    interface Game {
        void order(String order);
        /** Whether it listens to the player now; it looks only while it is asked, so the first answer is no. */
        boolean listens();
    }
    interface Start { void go(boolean listens); }
    private static final class Later { Start start; long until; }
    private static final int LONGEST = 15_000, LOOK = 50, APART = 250;
    private final List<Later> waits = new ArrayList<>();
    private final Runnable look = this::look;

    final int level;
    private final Game game;
    private final View view;
    private long last;

    Feel(View view, SharedPreferences prefs, Game game) {
        this.view = view;
        this.game = game;
        level = level(prefs);
        if (level == OFF) return;
        Vibrator v = (Vibrator) view.getContext().getSystemService(Context.VIBRATOR_SERVICE);
        Log.i(Deck.TAG, "touch: " + (level == BOTH ? "sound and vibration" : "vibration") + (v != null && v.hasVibrator() ? "" : ", but this device does not vibrate"));
    }
    static int level(SharedPreferences prefs) { return Math.max(OFF, Math.min(BOTH, prefs.getInt(PREF_FEEL, OFF))); }

    void on(Event e) {
        if (level == OFF || e == null) return;
        long now = SystemClock.uptimeMillis();
        if (byFinger(e) && now - last < ONE) return;
        last = now;
        if (e.touch != NOTHING) view.performHapticFeedback(constant(e.touch));
        if (level == BOTH && e.sound != null) game.order("sound " + e.sound);
    }
    private static boolean byFinger(Event e) { return e.ordinal() <= Event.CLOSE.ordinal(); }

    /**
     * For what happens by itself, so that its movement and its sound begin together: start is called, on this thread, as soon as the game listens to the
     * player, one at a time, and then calls on(e) where the sound belongs. After LONGEST it is called with false: the movement comes, and is quiet.
     * What makes no sound does not wait: it is called at once.
     */
    void when(Event e, Start start) {
        if (level != BOTH || e.sound == null) { start.go(true); return; }
        Later l = new Later();
        l.start = start;
        l.until = SystemClock.uptimeMillis() + LONGEST;
        waits.add(l);
        if (waits.size() == 1) look();
    }
    /** Another save, or the title: what waited is not so any more, and is not called. */
    void forget() {
        waits.clear();
        view.removeCallbacks(look);
    }
    private void look() {
        if (waits.isEmpty()) return;
        boolean listens = game.listens();
        long now = SystemClock.uptimeMillis();
        boolean goes = listens || now >= waits.get(0).until;
        Later first = goes ? waits.remove(0) : null;
        if (!waits.isEmpty()) view.postDelayed(look, goes ? APART : LOOK);
        if (goes) first.start.go(listens);
    }

    private static int constant(int touch) {
        switch (touch) {
        case TICK: return HapticFeedbackConstants.CLOCK_TICK;
        case CLICK: return HapticFeedbackConstants.VIRTUAL_KEY;
        case HEAVY: return HapticFeedbackConstants.LONG_PRESS;
        default: return Build.VERSION.SDK_INT >= 30 ? HapticFeedbackConstants.REJECT : HapticFeedbackConstants.LONG_PRESS;
        }
    }

    /** What happened by itself between two answers of the guide, the weightiest of it; null: nothing. A save that was loaded is no happening. */
    static Event between(Guide.Screen was, Guide.Screen now) {
        if (was == null || !was.ready || !now.ready || was.load != now.load) return null;
        if (now.last && !was.last) return Event.WARNING;
        if (now.reaches != was.reaches && !now.reached.isEmpty()) return Event.GOAL;
        if (was.area == now.area && was.all == now.all && was.hiddenAll == now.hiddenAll) {
            boolean more = now.found + now.hiddenFound > was.found + was.hiddenFound;
            if (more && now.found == now.all && now.hiddenFound == now.hiddenAll) return Event.PLACE;
            if (more) return Event.CHEST;
        }
        return was.last && !now.last ? Event.CLEARED : null;
    }
}
