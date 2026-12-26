package org.ffpr.android;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * An AlertDialog in the windows of the app: a question, a notice, something longer to read, or the list of what can be done with a game.
 * Question.on(context) stands where "new AlertDialog.Builder(context)" would; what the answers do and when they can be given is the
 * caller's, as with any AlertDialog. An activity with a place of its own for questions (Host) shows it there instead of over its page.
 */
final class Question extends AlertDialog {
    interface Host {
        /** The question goes on the page, which gives its buttons their places. */
        void asks(Question q);
        void answered(Question q);
    }
    private static final class Choice { String art, label; Runnable does; }
    /** So many letters never fit; they are not measured, which would take long for a file. */
    private static final int MUCH = 4000;
    private static final int[] ORDER = { BUTTON_NEUTRAL, BUTTON_NEGATIVE, BUTTON_POSITIVE };

    static AlertDialog.Builder on(Context c) { return new Maker(c, true); }
    /** Over the page in any case. */
    static AlertDialog.Builder over(Context c) { return new Maker(c, false); }
    /** What can be done with a game. */
    static Question menu(Context c, String art, String title) { Question q = new Question(c, false); q.art = art; q.title = title; return q; }

    private static final class Maker extends AlertDialog.Builder {
        private final Question q;
        Maker(Context c, boolean there) { super(c); q = new Question(c, there); }
        private CharSequence say(int id) { return getContext().getText(id); }
        @Override public AlertDialog.Builder setTitle(int id) { return setTitle(say(id)); }
        @Override public AlertDialog.Builder setTitle(CharSequence s) { q.title = s; return this; }
        @Override public AlertDialog.Builder setMessage(int id) { return setMessage(say(id)); }
        @Override public AlertDialog.Builder setMessage(CharSequence s) { q.message = s; return this; }
        @Override public AlertDialog.Builder setPositiveButton(int id, OnClickListener l) { return setPositiveButton(say(id), l); }
        @Override public AlertDialog.Builder setPositiveButton(CharSequence s, OnClickListener l) { q.choice(BUTTON_POSITIVE, s, l); return this; }
        @Override public AlertDialog.Builder setNegativeButton(int id, OnClickListener l) { return setNegativeButton(say(id), l); }
        @Override public AlertDialog.Builder setNegativeButton(CharSequence s, OnClickListener l) { q.choice(BUTTON_NEGATIVE, s, l); return this; }
        @Override public AlertDialog.Builder setNeutralButton(int id, OnClickListener l) { return setNeutralButton(say(id), l); }
        @Override public AlertDialog.Builder setNeutralButton(CharSequence s, OnClickListener l) { q.choice(BUTTON_NEUTRAL, s, l); return this; }
        @Override public AlertDialog.Builder setOnCancelListener(OnCancelListener l) { q.setOnCancelListener(l); return this; }
        @Override public AlertDialog create() { return q; }
    }

    private final Host host;
    private CharSequence title, message;
    private String art;
    private final Page.Spot[] choices = new Page.Spot[3];
    private final String[] labels = new String[3];
    private final List<Choice> rows = new ArrayList<>();
    private boolean outside = true, here;
    /** The caller has said where the pad begins, right after show(); what the player does later does not change it. */
    private boolean asked;
    private final Sheet sheet;

    private Question(Context c, boolean there) {
        super(c, android.R.style.Theme_Translucent_NoTitleBar);
        host = there && c instanceof Host ? (Host) c : null;
        sheet = new Sheet(c);
    }

    private void choice(int which, CharSequence label, OnClickListener l) {
        int i = -which - 1;
        Page.Spot s = new Page.Spot(getContext());
        choices[i] = s;
        labels[i] = label.toString();
        s.set(labels[i], null, () -> {
            if (l != null) l.onClick(this, which);
            dismiss();
        });
        s.wanted = () -> { if (!asked) sheet.first = "choice" + which; };
        if (which == BUTTON_POSITIVE || sheet.first == null) sheet.first = "choice" + which;
    }
    Question row(String art, String label, Runnable does) {
        Choice r = new Choice();
        r.art = art;
        r.label = label;
        r.does = does;
        rows.add(r);
        if (sheet.first == null) sheet.first = "row0";
        return this;
    }
    String title() { return String.valueOf(title); }
    String message() { return String.valueOf(message); }
    /** The buttons from left to right, for the page that shows them; the one that sends or goes on is gold. */
    void choices(Page p, float x, float y, float wide, float high) {
        List<Integer> all = new ArrayList<>();
        boolean three = choices[2] != null;
        for (int w : three ? ORDER : new int[] { BUTTON_POSITIVE, BUTTON_NEGATIVE }) if (choices[-w - 1] != null) all.add(w);
        if (all.isEmpty()) return;
        float each = (wide - 20 * (all.size() - 1)) / all.size();
        String[] say = new String[all.size()];
        for (int i = 0; i < say.length; i++) say[i] = labels[-all.get(i) - 1];
        Page.Words[] normal = p.alike(Page.M, false, each - 40, say), strong = p.alike(Page.M, true, each - 40, say);
        for (int i = 0; i < say.length; i++) {
            int which = all.get(i);
            boolean go = which == BUTTON_POSITIVE;
            Page.Words t = go ? strong[i] : normal[i];
            Page.Spot s = choices[-which - 1];
            p.adopt("choice" + which, s, x + i * (each + 20), y, each, high);
            s.look((c, v) -> { Page.button(c, v, go && v.isEnabled()); t.draw(c, v.w / 2, (v.h - t.high()) / 2, !v.isEnabled() ? Page.DIM : go ? Page.DARK : Page.INK, Page.MIDDLE); });
        }
        p.first = sheet.first;
    }
    /** The page of the host shows it: the pad begins at the button that the caller has chosen. */
    void aim(Page p) { p.first = sheet.first; p.aim(sheet.first); }

    @Override public Button getButton(int which) { return choices[-which - 1]; }
    @Override public void setCanceledOnTouchOutside(boolean on) { outside = on; super.setCanceledOnTouchOutside(on); }
    @Override public void show() {
        if (host == null) super.show();
        else { here = true; host.asks(this); }
        new Handler(Looper.getMainLooper()).post(() -> asked = true);
    }
    @Override public boolean isShowing() { return here || super.isShowing(); }
    @Override public void dismiss() {
        if (!here) { super.dismiss(); return; }
        here = false;
        host.answered(this);
    }

    @Override protected void onCreate(Bundle b) {
        setContentView(sheet);
        android.view.Window w = getWindow();
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
        w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        Page.whole(w);
        for (int i = 0; i < 3; i++) if (choices[i] != null) sheet.adopt("choice" + (-i - 1), choices[i], 0, 0, 0, 0);
    }

    /** The window over the page. */
    private final class Sheet extends Page {
        private float x, y, wide, high;
        Sheet(Context c) { super(c); }
        @Override void beside(float px, float py) { if (outside && (px < x || py < y || px > x + wide || py > y + high)) cancel(); }

        @Override void build() {
            draw(c -> field(c, -200, -200, w + 400, h + 400, 0, Color.argb(184, 2, 4, 22)));
            if (rows.isEmpty()) asked(); else listed();
        }
        private void listed() {
            wide = 900;
            Words t = word(String.valueOf(title), M, true, 640);
            String[] say = new String[rows.size()];
            for (int i = 0; i < say.length; i++) say[i] = rows.get(i).label;
            Words[] normal = alike(M, false, 590, say), strong = alike(M, true, 590, say);
            float step = Math.min(132, (h - 48 - 236) / rows.size());
            high = 236 + step * rows.size();
            x = Math.round((w - wide) / 2);
            y = Math.round((h - high) / 2);
            float x0 = x, y0 = y;
            draw(c -> {
                window(c, x0, y0, 900, high, PLAIN);
                float tx = x0 + 60;
                if (art != null) { PageArt.draw(c, art, 5, x0 + 60, y0 + 48); tx += 5 * PageArt.width(art) + 32; }
                t.draw(c, tx, y0 + 48 + 47 - t.high() / 2, INK);
                field(c, x0 + 60, y0 + 172, 780, 3, 0, SOFT);
            });
            for (int i = 0; i < say.length; i++) {
                Choice r = rows.get(i);
                Words n = normal[i], s = strong[i];
                spot("row" + i, r.label, x + 44, y + 196 + i * step, 812, step - 16, (c, v) -> {
                    if (v.on() || v.isPressed()) field(c, 0, 0, v.w, v.h, 12, Color.argb(51, 255, 255, 255));
                    if (v.on()) frame(c, 0, 0, v.w, v.h, 6, GOLD, 12);
                    PageArt.middle(c, r.art, 4, 84 + 38, v.h / 2);
                    (v.on() ? s : n).draw(c, 192, (v.h - n.high()) / 2, v.on() ? GOLD : INK);
                }, () -> { dismiss(); r.does.run(); });
                hand("row" + i, 60);
            }
        }
        private void asked() {
            String say = message == null ? "" : message.toString();
            wide = choices[2] != null ? 1400 : 1100;
            float most = h - 48 - 60 - 64 - 104 - 40;           // (what the text may take, with the title)
            Words t = title == null ? null : words(title.toString(), XL, true, wide - 136, 190);
            float room = most - (t == null ? 0 : t.high() + 20);
            boolean much = say.length() > MUCH;
            Words m = much ? null : words(say, M, false, wide - 136, 9999);
            if (much || m.high() > 420 || say.length() > 700) { wide = Math.min(w - 96, 1640); t = title == null ? null : words(title.toString(), XL, true, wide - 136, 190); room = most - (t == null ? 0 : t.high() + 20); if (!much) m = words(say, S, false, wide - 136, 9999); }
            boolean scrolls = much || m.high() > room;
            float text = scrolls ? room : m.high(), head = t == null ? 0 : t.high() + 20;
            high = 60 + head + text + 60 + 104 + 44;
            x = Math.round((w - wide) / 2);
            y = Math.round((h - high) / 2);
            float x0 = x, y0 = y;
            Words tt = t, mm = m;
            draw(c -> {
                window(c, x0, y0, wide, high, PLAIN);
                if (tt != null) tt.draw(c, x0 + 68, y0 + 56, INK);
                if (!scrolls) mm.draw(c, x0 + 68, y0 + 56 + head, INK);
            });
            if (scrolls) reader(x + 44, y + 56 + head, wide - 88, text);
            choices(this, x + 68, y + high - 148, wide - 136, 104);
        }
        /** More than there is room for: the pad and the finger move it. */
        private void reader(float x, float y, float wide, float high) {
            float px = scale();
            ScrollView v = put("text", x, y, wide, high, () -> {
                ScrollView s = new ScrollView(getContext());
                TextView t = new TextView(getContext());
                t.setTextColor(INK);
                t.setLineSpacing(0, 1.1f);
                t.setGravity(Gravity.START);
                s.addView(t);
                s.setFocusable(true);
                s.setFocusableInTouchMode(false);
                s.setDefaultFocusHighlightEnabled(false);
                GradientDrawable at = new GradientDrawable();
                at.setColor(WELL);
                at.setCornerRadius(12 * px);
                s.setBackground(at);
                s.setOnFocusChangeListener((f, on) -> at.setStroke(Math.round(6 * px), on ? GOLD : Color.TRANSPARENT));
                return s;
            });
            v.setClipBounds(new Rect(0, 0, Math.round(wide * px), Math.round(high * px)));       // (the page does not cut what is on it)
            TextView t = (TextView) v.getChildAt(0);
            t.setPadding(Math.round(36 * px), Math.round(24 * px), Math.round(36 * px), Math.round(24 * px));
            t.setTextSize(TypedValue.COMPLEX_UNIT_PX, small() * px);
            if (!t.getText().toString().contentEquals(message)) t.setText(message);
        }
    }

    /** For something long that has to be read from a file first. */
    void message(CharSequence s) { message = s; sheet.redo(); }
}
