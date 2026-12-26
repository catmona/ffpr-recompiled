package org.ffpr.android;

import java.util.concurrent.CancellationException;

/** The copy that is under way. It belongs to the process: when Android makes the start screen anew, it goes on, and the new one shows it. */
final class Copying {
    /** Null: none. (main thread) */
    static Copying now;

    /** Null until the folder has been looked at. */
    volatile String game;
    volatile long done, total, speed;
    private volatile boolean stop;

    boolean stopping() { return stop; }
    void stop() { stop = true; }
    /** From the copy, a few times each second. Leaving it is the way to stop: what is there stays, as after any cut, and can go on later. */
    void at(String game, long done, long total, long speed) {
        if (stop) throw new CancellationException();
        this.game = game;
        this.done = done;
        this.total = total;
        this.speed = speed;
    }
    float part() { return total > 0 ? Math.min(1, done / (float) total) : 0; }
    /** 0: it cannot be said yet. */
    int minutes() { return speed > 0 && total > done ? (int) Math.max(1, Math.round((total - done) / (double) speed / 60)) : 0; }
}
