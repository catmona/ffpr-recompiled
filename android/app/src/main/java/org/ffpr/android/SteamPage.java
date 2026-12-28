package org.ffpr.android;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;

import org.ffpr.android.SteamSync.Line;
import org.ffpr.android.SteamSync.State;
import org.ffpr.android.SteamSync.Status;

import java.text.DateFormat;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** How the page of Steam looks in each of its states; what its buttons do is SteamActivity's. */
final class SteamPage extends Page {
    private static final int CELLS = 5;

    private final SteamActivity app;
    private final Runnable again = this::redo;
    private final Paint paint = new Paint(), fade = new Paint();
    private final RectF at = new RectF();
    private State v = new State();
    EditText name, password, code;
    /** What must be answered; it stands at the top of the page. */
    private Question asked;
    private int askedApp;
    private String qr;
    private Bitmap picture;

    SteamPage(SteamActivity app) {
        super(app);
        this.app = app;
        paint.setFilterBitmap(false);
    }

    void show(State now) {
        v = now;
        redo();
        if (getFocusedChild() == null) aim(first);
    }
    void ask(Question q) {
        asked = q;
        askedApp = 0;
        for (Line l : v.games) if (q.message().startsWith(say(R.string.steam_ask_text, Steam.name(l.app)))) askedApp = l.app;
        redo();
        q.aim(this);
    }
    void answered(Question q) { if (asked != q) return; asked = null; redo(); aim(first); }
    @Override boolean back() { if (asked == null) return false; asked.cancel(); return true; }

    private String say(int id, Object... with) { return with.length == 0 ? getContext().getString(id) : getContext().getString(id, with); }
    private static String number(long n) { return NumberFormat.getIntegerInstance().format(n); }

    @Override void build() {
        draw(c -> c.drawColor(Color.BLACK));
        if (v.status == Status.LOGIN) {
            if (v.qr != null) scan(); else if (v.code != 0) code(); else wait_();
        } else if (!v.signedIn()) out(); else in();
    }

    // ---- not signed in ----

    private void out() {
        header(say(R.string.steam_title), null, 0, say(R.string.steam_is_out), true);
        float mid = Math.round(w * 0.5802f / 4) * 4 - 14, right = mid + 16, high = h - 364, foot = 140 + high - 164;
        boolean wrong = v.say == SteamSync.Say.WRONG_PASSWORD, none = quiet();
        Words t = word(say(R.string.page_steam_phone), XL, true, 600), more = words(none || wrong ? say(R.string.page_steam_what) : app.said(v), M, false, 580, foot - 316);
        draw(c -> {
            window(c, 24, 140, mid - 24, high, GOLDEN);
            t.draw(c, 100, 208, INK);
            more.draw(c, 100, 232 + t.high(), none || wrong ? INK : GOLD);
            PageArt.middle(c, PageArt.PHONE, 18, mid - 212, 140 + high / 2 - 22);
        });
        button("qr", say(R.string.page_steam_show), true, 100, foot, 560, 104, () -> app.sync().signInQr());
        float x = right + 64, wide = w - 24 - 64 - x;
        Words n = word(say(R.string.page_steam_name), M, true, wide), help = words(say(wrong ? R.string.steam_say_password : R.string.page_steam_later), S, false, wide, 100);
        draw(c -> { window(c, right, 140, w - 24 - right, high, PLAIN); n.draw(c, x, 208, INK); help.draw(c, x, 596 - help.line / 2, wrong ? GOLD : INK); });
        String was = name == null ? "" : name.getText().toString();
        name = put("name", x, 304, wide, 108, () -> field(R.string.page_steam_account, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, null));
        password = put("password", x, 432, wide, 108, () -> field(R.string.steam_password, InputType.TYPE_TEXT_VARIATION_PASSWORD, app::signIn));
        if (name.length() == 0 && !was.isEmpty()) name.setText(was);
        dress(name);
        dress(password);
        button("enter", say(R.string.page_steam_enter), false, x, foot, wide, 104, app::signIn);
        first = "qr";
        way("qr", FOCUS_RIGHT, "enter");
        way("qr", FOCUS_UP, "back");
        way("name", FOCUS_UP, "back");
        way("name", FOCUS_DOWN, "password");
        way("password", FOCUS_UP, "name");
        way("password", FOCUS_DOWN, "enter");
        way("enter", FOCUS_UP, "password");
        way("enter", FOCUS_LEFT, "qr");
        String[] art = { PageArt.LOCK, PageArt.LETTER, PageArt.HOUSE };
        int[] say = { R.string.page_steam_fact_1, R.string.page_steam_fact_2, R.string.page_steam_fact_3 };
        float y = h - 208, each = (w - 48 - 112 - 96) / 3;
        draw(c -> window(c, 24, y, w - 48, 184, PLAIN));
        for (int i = 0; i < 3; i++) {
            Words f = words(say(say[i]), S, false, each - 130, 100);
            float fx = 84 + i * (each + 48);
            String a = art[i];
            draw(c -> { PageArt.middle(c, a, 5, fx + 40, y + 92); f.draw(c, fx + 108, y + 92 - f.high() / 2, INK); });
        }
    }
    /** Nothing written here is kept with the state of the page. */
    private EditText field(int hint, int type, Runnable done) {
        EditText e = new EditText(getContext());
        e.setHint(hint);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | type);
        e.setImeOptions((done == null ? EditorInfo.IME_ACTION_NEXT : EditorInfo.IME_ACTION_DONE) | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        e.setTypeface(Typeface.SANS_SERIF);
        e.setTextColor(INK);
        e.setHintTextColor(DIM);
        e.setSaveEnabled(false);
        e.setDefaultFocusHighlightEnabled(false);
        if (done != null) e.setOnEditorActionListener((t, id, k) -> { if (id == EditorInfo.IME_ACTION_DONE) done.run(); return false; });
        return e;
    }
    private void dress(EditText e) {
        float px = scale();
        GradientDrawable d = new GradientDrawable();
        d.setColor(WELL);
        d.setCornerRadius(12 * px);
        d.setStroke(Math.round((e.isFocused() ? 6 : 3) * px), e.isFocused() ? INK : LINE);
        e.setBackground(d);
        e.setOnFocusChangeListener((f, on) -> d.setStroke(Math.round((on ? 6 : 3) * px), on ? INK : LINE));
        e.setPadding(Math.round(35 * px), 0, Math.round(24 * px), 0);
        e.setTextSize(TypedValue.COMPLEX_UNIT_PX, small() * px);
    }

    // ---- signing in ----

    private void scan() {
        header(say(R.string.steam_title), GuideArt.GLASS, 3, say(R.string.page_steam_waits), false);
        if (!v.qr.equals(qr)) { picture = picture(v.qr); qr = v.qr; }
        float high = h - 164, side = Math.min(high, w * 0.48f), x = 24 + side + 16, wide = w - 24 - x;
        Bitmap b = picture;
        float dot = (float) Math.floor((side - 96) / b.getWidth()), size = dot * b.getWidth();
        Words t = word(say(R.string.page_steam_scan), XL, true, wide - 124);
        String[] art = { PageArt.PHONE, PageArt.LOCK, PageArt.PHONEYES }, say = { say(R.string.page_steam_scan_1), say(R.string.page_steam_scan_2), say(R.string.page_steam_scan_3) };
        int[] k = { 4, 6, 4 };
        Words[] row = alike(M, false, wide - 124 - 140, say);
        Words here = words(say(R.string.page_steam_here), S, false, wide - 124, 48);
        float y = h - 192;
        draw(c -> {
            window(c, 24, 140, side, high, PLAIN);
            float left = 24 + (side - size) / 2, top = 140 + (high - size) / 2;
            field(c, left, top, size, size, 8, INK);
            at.set(left, top, left + size, top + size);
            c.drawBitmap(b, null, at, paint);
            window(c, x, 140, wide, high, PLAIN);
            t.draw(c, x + 64, 200, INK);
            for (int i = 0; i < 3; i++) { float my = 312 + 132 * i + 66; PageArt.middle(c, art[i], k[i], x + 116, my); row[i].draw(c, x + 204, my - row[i].high() / 2, INK); }
            field(c, x + 64, y - 96, wide - 128, 3, 0, SOFT);
            here.draw(c, x + 64, y - 68, INK);
        });
        float all = wide - 124 - 20;
        button("here", say(R.string.page_steam_open), false, x + 64, y, all * 0.565f, 104, app::openInApp);
        button("cancel", say(R.string.page_steam_cancel), false, x + 84 + all * 0.565f, y, all * 0.435f, 104, () -> app.sync().cancelLogin());
        first = "here";
    }

    private void code() {
        header(say(R.string.steam_title), null, 0, say(R.string.page_steam_entering), true);
        boolean mail = v.code == SteamLogin.MAIL_CODE;
        Words t = word(say(R.string.page_steam_code), XL, true, w - 220);
        String help = mail ? v.mail == null || v.mail.isEmpty() ? say(R.string.page_steam_code_mail) : say(R.string.steam_code_mail, v.mail) : say(R.string.page_steam_code_app);
        Words more = words((v.wrong ? say(R.string.steam_wrong_code) + " " : "") + help, M, false, w - 220, 94);
        String now = code == null || code.getParent() != this ? "" : code.getText().toString();
        int n = Math.max(CELLS, now.length());
        float each = (700 - 20 * (n - 1)) / n;
        draw(c -> {
            window(c, 24, 140, w - 48, 460, GOLDEN);
            t.draw(c, 100, 188, INK);
            more.draw(c, 100, 280, v.wrong ? GOLD : INK);
            for (int i = 0; i < n; i++) {
                float x = 100 + i * (each + 20);
                boolean next = code != null && code.isFocused() && i == Math.min(now.length(), n - 1);
                field(c, x, 380, each, 148, 12, WELL);
                frame(c, x, 380, each, 148, next ? 6 : 3, next ? INK : LINE, 12);
                if (i < now.length()) { Words l = word(now.substring(i, i + 1).toUpperCase(java.util.Locale.ROOT), n > 7 ? S : XL, true, each); l.draw(c, x + each / 2, 454 - l.high() / 2, INK, MIDDLE); }
                else if (next) field(c, x + each / 2 - 3, 414, 6, 80, 0, INK);
            }
        });
        code = put("code", 100, 380, 700, 148, () -> {
            EditText e = field(R.string.steam_code, InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, app::sendCode);
            e.setContentDescription(say(R.string.steam_code));
            e.setHint(null);
            e.setBackground(null);
            e.setTextColor(Color.TRANSPARENT);
            e.setCursorVisible(false);
            e.setOnFocusChangeListener((f, on) -> redo());
            e.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
                @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
                @Override public void afterTextChanged(Editable s) { redo(); }
            });
            return e;
        });
        float x = 888, all = w - 92 - x - 20;
        button("send", say(R.string.steam_send_code), true, x, 402, all * 0.58f, 104, app::sendCode);
        button("cancel", say(R.string.page_steam_cancel), false, x + all * 0.58f + 20, 402, all * 0.42f, 104, () -> app.sync().cancelLogin());
        first = "code";
        way("code", FOCUS_RIGHT, "send");
        way("send", FOCUS_LEFT, "code");
        note(v.approve ? PageArt.PHONEYES : mail ? PageArt.LETTER : PageArt.PHONE,
                say(v.approve ? R.string.page_steam_yes : mail ? R.string.page_steam_mail : R.string.page_steam_where), say(v.approve ? R.string.page_steam_yes_help : mail ? R.string.page_steam_mail_help : R.string.page_steam_where_help), 616, h - 640);
    }
    private void note(String art, String title, String text, float y, float high) {
        float wide = w - 48 - 384 - 80;
        Words t = words(title, M, true, wide, 124), more = words(text, M, false, wide, 190);
        draw(c -> {
            window(c, 24, y, w - 48, high, PLAIN);
            PageArt.middle(c, art, art.equals(PageArt.LETTER) ? 12 : 14, 212, y + high / 2);
            float ty = y + high / 2 - (t.high() + 12 + more.high()) / 2;
            t.draw(c, 408, ty, INK);
            more.draw(c, 408, ty + t.high() + 12, INK);
        });
    }

    /** Between two answers of Steam, or when a yes on the phone is all that is missing. */
    private void wait_() {
        header(say(R.string.steam_title), v.approve ? null : GuideArt.GLASS, 3, say(R.string.page_steam_entering), true);
        float high = h - 164;
        Words t = words(say(v.approve ? R.string.steam_need_yes : R.string.steam_connecting), XL, true, w - 700, 170), more = v.approve ? words(say(R.string.steam_yes_help), M, false, w - 700, 180) : null;
        String art = v.approve ? PageArt.PHONEYES : PageArt.LIGHT;
        draw(c -> {
            window(c, 24, 140, w - 48, high, GOLDEN);
            PageArt.middle(c, art, v.approve ? 18 : 12, 300, 140 + high / 2);
            float y = 140 + high / 2 - (t.high() + (more == null ? 0 : more.high() + 20) + 164) / 2;
            t.draw(c, 540, y, INK);
            if (more != null) more.draw(c, 540, y + t.high() + 20, INK);
        });
        float y = 140 + high / 2 - (t.high() + (more == null ? 0 : more.high() + 20) + 164) / 2 + t.high() + (more == null ? 0 : more.high() + 20) + 60;
        button("cancel", say(R.string.page_steam_cancel), false, 540, y, 420, 104, () -> app.sync().cancelLogin());
        first = "cancel";
    }

    // ---- signed in ----

    private void in() {
        boolean on = v.status == Status.ON;
        header(say(R.string.steam_title), on ? GuideArt.CHECK : GuideArt.GLASS, on ? 4 : 3, say(on ? R.string.page_steam_on : v.status == Status.CONNECTING ? R.string.page_steam_going : R.string.page_steam_off, v.account), false);
        int waiting = 0, open = 0;
        for (Line l : v.games) { waiting += l.waiting; if (!l.items.isEmpty()) open++; }
        boolean scene = false;
        first = "check";
        if (asked != null) question();
        else if (v.unsaved) { scene = true; sea(false, say(R.string.page_steam_nothing_sent), say(R.string.steam_unsaved) + (!quiet() ? " " + app.said(v) : v.blocked ? " " + say(R.string.steam_blocked) : "")); }
        else if (!quiet() || !on) { scene = true; trouble(); }
        else if (v.blocked) { scene = true; sea(false, say(R.string.page_steam_elsewhere), say(R.string.steam_blocked)); }
        else if (open > 0) open();
        else { scene = true; sea(true, v.playing == 0 ? say(R.string.page_steam_connected) : say(R.string.page_steam_playing, Steam.name(v.playing)), say(v.playing == 0 ? R.string.page_steam_hours : v.confirmed ? R.string.page_steam_counting : R.string.page_steam_unsure)); }
        if (scene) medals(waiting, on, v.playing != 0 && (!on || v.blocked || v.unsaved)); else tower(on);
        tally(on);
    }

    private void question() {
        float x = 456, wide = w - 88 - x;
        Line l = v.game(askedApp);
        int n = l == null ? 0 : Math.min(3, l.held());
        String number = l == null ? null : PageArt.number((l.app - SteamSync.APPS[0]) / 10 + 1, false);
        Words t = words(asked.title(), XL, true, wide, 90), more = words(asked.message(), M, false, wide, 424 - 188 - t.high() - 12);
        float y = Math.min(188, 404 - 12 - t.high() - more.high());
        float size = 7 * PageArt.width(GuideArt.MEDAL), row = size + (Math.max(1, n) - 1) * (size - 14);
        draw(c -> {
            window(c, 24, 140, w - 48, 436, GOLDEN);
            for (int i = 0; i < n; i++) PageArt.draw(c, GuideArt.MEDAL, 7, 239.5f - row / 2 + i * (size - 14), 200);
            if (n == 0) PageArt.middle(c, GuideArt.CHEST, 7, 240, 255);
            if (number != null) PageArt.middle(c, number, 5, 240, 411);
            t.draw(c, x, y, INK);
            more.draw(c, x, y + t.high() + 12, INK);
        });
        asked.choices(this, x, 428, wide, 104);
    }

    /** What waits for a yes, when the question was put off. */
    private void open() {
        List<Line> all = new ArrayList<>();
        for (Line l : v.games) if (!l.items.isEmpty()) all.add(l);
        Words t = word(say(R.string.page_steam_decide), XL, true, w - 200), more = words(say(R.string.page_steam_decide_help), S, false, w - 200, 50);
        draw(c -> { window(c, 24, 140, w - 48, 436, PLAIN); t.draw(c, 92, 176, INK); more.draw(c, 92, 176 + t.high() + 4, INK); });
        int in = Math.min(3, all.size()), rows = all.size() > 3 ? 2 : 1;
        float each = (w - 48 - 136 - 20 * (in - 1)) / in;
        for (int i = 0; i < all.size(); i++) {
            Line l = all.get(i);
            int n = (l.app - SteamSync.APPS[0]) / 10 + 1, held = l.held();
            String art = PageArt.number(n, false);
            Words is = word(held > 0 ? getResources().getQuantityString(R.plurals.page_steam_new, held, held) : say(R.string.page_steam_counts), M, false, each - 160);
            spot("ask" + n, held > 0 ? say(R.string.steam_ask_row, Steam.name(l.app), held) : say(R.string.steam_ask_row_counts, Steam.name(l.app)), 92 + i % 3 * (each + 20), rows == 2 ? 326 + i / 3 * 116 : 372, each, 104, (c, s) -> {
                button(c, s, false);
                float left = (s.w - 3 * PageArt.width(art) - 24 - is.wide) / 2;
                PageArt.middle(c, art, 3, left + 1.5f * PageArt.width(art), s.h / 2);
                is.draw(c, left + 3 * PageArt.width(art) + 24, (s.h - is.high()) / 2, INK);
            }, () -> app.ask(l));
        }
    }

    private boolean quiet() { return v.say == SteamSync.Say.NOTHING || v.say == SteamSync.Say.PAUSED; }
    private void trouble() {
        boolean off = v.say == SteamSync.Say.RETRYING || v.say == SteamSync.Say.LOST || quiet();
        if (quiet() && v.status == Status.CONNECTING) { sea(false, say(R.string.steam_connecting), say(R.string.page_steam_off_help)); return; }
        sea(false, say(off ? R.string.page_steam_no : v.say == SteamSync.Say.ELSEWHERE ? R.string.page_steam_elsewhere : v.say == SteamSync.Say.REFUSED ? R.string.page_steam_no : R.string.steam_title), off && v.say != SteamSync.Say.LOST ? say(R.string.page_steam_off_help) : app.said(v));
    }
    private void sea(boolean on, String title, String text) {
        int cw = (int) Math.ceil((w - 56) / 5);
        Bitmap b = Scene.get("sea" + on + cw, () -> Scene.lighthouse(cw, 86, on, on ? 0.08f : 0.06f, !on), again);
        float x = 672, wide = w - 92 - x;
        Words t = words(title, XL, true, wide, 170), more = words(text, M, false, wide, 380 - t.high());
        draw(c -> {
            window(c, 24, 140, w - 48, 436, PLAIN);
            if (b != null) {
                c.save();
                c.clipRect(28, 144, w - 28, 572);
                at.set(28, 144, 28 + b.getWidth() * 5, 144 + b.getHeight() * 5);
                c.drawBitmap(b, null, at, paint);
                fade.setShader(new LinearGradient(508, 0, 648, 0, Color.argb(0, 12, 18, 74), 0xff0c124a, Shader.TileMode.CLAMP));
                c.drawRect(508, 144, w - 28, 572, fade);
                c.restore();
                frame(c, 24, 140, w - 48, 436, 4, 0xffd6dcf0, 15);
            }
            float y = 358 - (t.high() + 16 + more.high()) / 2;
            t.draw(c, x, y, INK);
            more.draw(c, x, y + t.high() + 16, INK);
        });
    }
    private void tower(boolean on) {
        boolean lit = on && !v.blocked;
        float high = h - 616;
        int ch = (int) Math.ceil((high - 8) / 5);
        Bitmap b = Scene.get("tower" + lit + ch, () -> Scene.lighthouse(139, ch, lit, 0.16f, !lit), again);
        String is = v.unsaved ? say(R.string.steam_unsaved) : !quiet() ? app.said(v) : v.blocked ? say(R.string.steam_blocked) : !on ? say(R.string.page_steam_off_help) : v.playing == 0 ? say(R.string.steam_not_playing) : say(R.string.page_steam_playing, Steam.name(v.playing)) + "\n" + say(v.confirmed ? R.string.page_steam_counting : R.string.page_steam_unsure);
        Words t = words(is, S, false, 620, 240);
        float bar = Math.max(132, t.high() + 36);
        draw(c -> {
            window(c, 24, 592, 700, high, PLAIN);
            if (b != null) {
                c.save();
                c.clipRect(28, 596, 720, 592 + high - 4);
                at.set(28, 596, 28 + b.getWidth() * 5, 596 + b.getHeight() * 5);
                c.drawBitmap(b, null, at, paint);
                c.restore();
                field(c, 28, 588 + high - bar, 692, bar, 0, Color.argb(235, 8, 12, 64));
                frame(c, 24, 592, 700, high, 4, 0xffd6dcf0, 15);
            }
            t.draw(c, 68, 588 + high - bar / 2 - t.high() / 2, INK);
        });
    }
    private void medals(int waiting, boolean on, boolean playing) {
        float high = h - 616;
        Words t = words(waiting > 0 ? getResources().getQuantityString(R.plurals.page_steam_wait_here, waiting, waiting) : say(R.string.page_steam_none), M, true, 604, 120), more = words(say(on ? R.string.page_steam_by_itself : waiting > 0 ? R.string.page_steam_when_back : R.string.page_steam_none_back) + (playing ? "\n" + say(R.string.page_steam_playing, Steam.name(v.playing)) : ""), S, false, 604, 160);
        draw(c -> {
            window(c, 24, 592, 700, high, PLAIN);
            for (int i = 0; i < Math.max(1, Math.min(3, waiting)); i++) PageArt.draw(c, waiting > 0 ? GuideArt.MEDAL : GuideArt.CHECK, 8, 72 + i * 140, 644);
            t.draw(c, 72, 816, INK);
            more.draw(c, 72, 816 + t.high() + 12, INK);
        });
    }

    private void tally(boolean on) {
        float x = 740, wide = w - 24 - x, high = h - 616, each = (wide - 96) / 3, foot = 592 + high - 128;
        String when = v.checked == 0 ? null : DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(v.checked));
        Words t = word(when == null ? say(R.string.page_steam_there) : say(on ? R.string.page_steam_checked : R.string.page_steam_seen, when), S, false, wide - 88);
        draw(c -> { window(c, x, 592, wide, high, PLAIN); t.draw(c, x + 48, 624, DIM); });
        String[] main = new String[6], sub = new String[6];
        for (int n = 1; n <= 6; n++) {
            Line l = v.game(SteamSync.APPS[n - 1]);
            main[n - 1] = l == null ? say(R.string.page_steam_no_game) : l.notOwned ? say(R.string.page_steam_not_owned) : l.onSteam < 0 ? say(R.string.page_steam_have, number(l.here)) : say(R.string.page_of, number(l.onSteam), number(l.total));
            sub[n - 1] = l == null || l.notOwned ? "" : l.test ? say(R.string.page_steam_test) : l.waiting > 0 ? say(R.string.page_steam_wait, number(l.waiting)) : l.held() > 0 ? say(R.string.page_steam_to_decide, number(l.held())) : l.items.isEmpty() ? "" : say(R.string.page_steam_counts_short);
        }
        Words[] a = alike(M, false, each - 134, main), b = alike(S, true, each - 134, sub), plain = alike(S, false, each - 134, sub);
        for (int n = 1; n <= 6; n++) {
            Line l = v.game(SteamSync.APPS[n - 1]);
            int i = n - 1;
            boolean gold = l != null && l.waiting > 0;
            String art = PageArt.number(n, l == null || l.notOwned || l.test);
            Words m = a[i], s1 = gold ? b[i] : plain[i];
            float cx = x + 48 + i % 3 * each, cy = 684 + i / 3 * 116;
            Ink look = c -> {
                PageArt.middle(c, art, 3, 46, 55);
                boolean two = !sub[i].isEmpty();
                float y = 55 - (m.high() + (two ? s1.high() : 0)) / 2;
                m.draw(c, 117, y, l == null || l.notOwned ? DIM : INK);
                if (two) s1.draw(c, 117, y + m.high(), gold ? GOLD : INK);
            };
            if (l == null) { draw(c -> { c.save(); c.translate(cx, cy); look.draw(c); c.restore(); }); continue; }
            String line = l.notOwned ? say(R.string.steam_not_owned) : l.test ? say(R.string.steam_test) : l.onSteam < 0 ? say(R.string.steam_line_unknown, l.here, l.waiting) : say(R.string.steam_line, l.onSteam, l.total, l.here, l.waiting);
            spot("game" + n, Steam.name(l.app) + ": " + line, cx, cy, each - 12, 110, (c, s) -> {
                if (s.on() || s.isPressed()) field(c, 0, 0, s.w, s.h, 12, Color.argb(40, 255, 255, 255));
                if (s.on()) frame(c, 0, 0, s.w, s.h, 6, GOLD, 12);
                look.draw(c);
            }, () -> { if (asked == null && !l.items.isEmpty()) app.ask(l); else Question.over(getContext()).setTitle(Steam.name(l.app)).setMessage(line).setPositiveButton(R.string.btn_close, null).show(); });
            hand("game" + n, 4);
        }
        float half = (wide - 88 - 20) / 2;
        button("check", say(on ? R.string.steam_check : R.string.page_steam_try), false, x + 44, foot, half, 104, () -> app.sync().check());
        button("out", say(R.string.steam_out), false, x + 64 + half, foot, half, 104, () -> app.sync().signOut());
    }

    /** With the four light modules around it that a reader needs. */
    private static Bitmap picture(String url) {
        QrCode q = new QrCode(url);
        int all = q.size + 8;
        int[] p = new int[all * all];
        for (int y = 0; y < all; y++) for (int x = 0; x < all; x++) {
            int u = x - 4, w = y - 4;
            p[y * all + x] = u >= 0 && w >= 0 && u < q.size && w < q.size && q.dark[w][u] ? Color.BLACK : Color.WHITE;
        }
        return Bitmap.createBitmap(p, all, all, Bitmap.Config.ARGB_8888);
    }
}
