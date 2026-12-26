package org.ffpr.android;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.Process;
import android.util.Log;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.PixelCopy;
import android.view.View;
import android.view.ViewGroup;

/**
 * Which game is being opened, on the black before it shows something: its number as in the list, and its name. It stands still.
 * The first images of a game are of one colour, grey or black, so what the game shows is looked at in a very small copy until it is
 * a picture. Then, at a touch or a button, or after some seconds, this goes, and nothing looks any more.
 */
final class Opening extends View {
    /** Makes a small copy of what the game shows, as PixelCopy does. */
    interface Eye { void copy(Bitmap to, PixelCopy.OnPixelCopyFinishedListener done, Handler on); }

    /** In thousandths of a second: from one look to the next, from the moment the game is in front again to the next look (it needs a new surface
     *  first), and how long this stays at most after the first image. */
    static final int LOOK = 200, BACK = 1000, MOST = 8000;
    private static final int W = 64, H = 36;
    /** How far apart the pixels of one colour can be, and from where on a colour is white: the first logo stands on it. */
    private static final int ALIKE = 24, WHITE = 230;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable look = this::look;
    private HandlerThread aside;
    private Handler looker;
    private Eye eye;
    private Bitmap small;
    private int[] pixels;
    private int failed;
    private boolean gone, away;

    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String name, art;
    private long since;

    Opening(Context context, String name) {
        super(context);
        this.name = name;
        int n = Games.order(name) + 1;
        art = n > 6 ? null : PageArt.number(n, false);
        pen.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        pen.setTextAlign(Paint.Align.CENTER);
        pen.setColor(Color.WHITE);
        setBackgroundColor(Color.BLACK);
        setContentDescription(name);
    }

    @Override protected void onDraw(Canvas c) {
        if (since == 0) since = Motion.now();
        float come = Motion.part(since, Motion.APPEAR), u = Math.min(getWidth(), getHeight()) / 100f, x = getWidth() / 2f, y = getHeight() / 2f + 5 * u;
        int k = Math.max(1, Math.round(0.9f * u));
        if (art != null) PageArt.draw(c, art, k, Math.round(x - k * PageArt.width(art) / 2f), Math.round(y - k * PageArt.height(art)));
        pen.setTextSize(4.4f * u);
        pen.setTextSize(Math.min(4.4f, 4.4f * 90 * u / Math.max(1, pen.measureText(name))) * u);
        c.drawText(name, x, y + 7.5f * u, pen);
        if (come < 1) { c.drawColor(Motion.faded(Color.BLACK, 1 - come)); postInvalidateOnAnimation(); }
    }

    /** The game has shown its first image: from now on it is looked at. */
    void watch(Eye game) {
        if (gone || eye != null) return;
        eye = game;
        small = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        pixels = new int[W * H];
        aside = new HandlerThread("opening", Process.THREAD_PRIORITY_BACKGROUND);
        aside.start();
        looker = new Handler(aside.getLooper());
        main.postDelayed(() -> leave("no picture so far"), MOST);
        if (!away) looker.post(look);
    }
    private void look() {
        try {
            eye.copy(small, result -> say(result == PixelCopy.SUCCESS, result == PixelCopy.SUCCESS && picture()), looker);
        } catch (RuntimeException e) {                      // (the game has no surface at the moment)
            say(false, false);
        }
    }
    private boolean picture() {
        small.getPixels(pixels, 0, W, 0, 0, W, H);
        return picture(pixels);
    }
    /** Whether that is more than one plain colour. White is enough. */
    static boolean picture(int[] pixels) {
        int least = 255;
        boolean many = false;
        for (int shift = 0; shift <= 16; shift += 8) {
            int from = 255, to = 0;
            for (int p : pixels) { int v = p >> shift & 255; from = Math.min(from, v); to = Math.max(to, v); }
            many |= to - from > ALIKE;
            least = Math.min(least, from);
        }
        return many || least >= WHITE;
    }
    private void say(boolean copied, boolean picture) {
        main.post(() -> {
            if (gone || away) return;
            if (!copied) failed++;
            if (picture || failed == 2) leave(picture ? "a picture" : "no copy"); else next(LOOK);
        });
    }

    private void next(int ms) {
        looker.removeCallbacks(look);
        looker.postDelayed(look, ms);
    }

    /** While the game is not in front it has no surface, so there is nothing to look at. */
    void away(boolean on) {
        if (away == on) return;
        away = on;
        if (gone || eye == null) return;
        failed = 0;
        if (on) looker.removeCallbacks(look); else next(BACK);
    }

    /** Whether the player goes on with that: a button or the cross of a pad, Enter or Space. */
    static boolean pressed(KeyEvent e) {
        if (e.getAction() != KeyEvent.ACTION_DOWN || e.getRepeatCount() != 0) return false;
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER: case KeyEvent.KEYCODE_SPACE:
                return true;
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN: case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT:
                return e.isFromSource(InputDevice.SOURCE_GAMEPAD);
            case KeyEvent.KEYCODE_BUTTON_MODE:              // (the system's own button on a pad)
                return false;
            default:
                return KeyEvent.isGamepadButton(e.getKeyCode());
        }
    }

    /** Goes, in one short fade. */
    void leave(String why) {
        if (gone) return;
        Log.i("ffpr", "opening: goes, " + why);
        stop();
        animate().alpha(0).setDuration(Motion.APPEAR).withEndAction(() -> { if (getParent() != null) ((ViewGroup) getParent()).removeView(this); });
    }
    private void stop() {
        gone = true;
        main.removeCallbacksAndMessages(null);
        if (aside != null) aside.quitSafely();
    }
    @Override protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
    }
}
