package org.ffpr.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.ffpr.android.SteamSync.Line;
import org.ffpr.android.SteamSync.State;
import org.ffpr.android.SteamSync.Status;

import java.text.DateFormat;
import java.util.Date;

/** The page of Steam: signing in with a QR code or a password, and once in, what Steam has, what waits, and signing out. */
public class SteamActivity extends Activity {
    private static final int FG = Color.rgb(230, 232, 238), DIM = Color.rgb(150, 160, 180), ACCENT = Color.rgb(120, 190, 255), BG = Color.rgb(12, 16, 28);

    private SteamSync sync;
    private TextView status, hint, games;
    private ImageView qr;
    private Button showQr, inApp, enter, sendCode, cancel, check, out;
    private EditText name, password, code;
    private LinearLayout col, asks;
    private String shownQr, shownAsks = "";
    private AlertDialog question;
    private final Runnable watch = this::render;

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private TextView text(int sp, int color) {
        TextView t = new TextView(this);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setPadding(dp(4), dp(6), dp(4), dp(6));
        col.addView(t);
        return t;
    }
    private Button button(ViewGroup to, String s, Runnable r) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setOnClickListener(v -> r.run());
        to.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return b;
    }
    private Button button(int res, Runnable r) { return button(col, getString(res), r); }
    /** Nothing written here is kept with the state of the page. */
    private EditText field(int res, int type, Runnable done) {
        EditText e = new EditText(this);
        e.setHint(res);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | type);
        e.setImeOptions((done == null ? EditorInfo.IME_ACTION_NEXT : EditorInfo.IME_ACTION_DONE) | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        e.setTextColor(FG);
        e.setHintTextColor(DIM);
        e.setSaveEnabled(false);
        if (done != null) e.setOnEditorActionListener((v, id, k) -> { if (id == EditorInfo.IME_ACTION_DONE) done.run(); return false; });
        col.addView(e, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return e;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        sync = Steam.make(this);
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(32), dp(20), dp(32), dp(20));
        TextView title = text(28, FG);
        title.setText(R.string.steam_title);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        status = text(18, ACCENT);
        hint = text(14, FG);
        qr = new ImageView(this);
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(dp(184), dp(184));
        at.gravity = Gravity.CENTER_HORIZONTAL;
        col.addView(qr, at);
        inApp = button(R.string.steam_in_app, this::openInApp);
        showQr = button(R.string.steam_show_qr, () -> sync.signInQr());
        name = field(R.string.steam_name, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, null);
        password = field(R.string.steam_password, InputType.TYPE_TEXT_VARIATION_PASSWORD, this::signIn);
        enter = button(R.string.steam_enter, this::signIn);
        code = field(R.string.steam_code, InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, this::sendCode);
        sendCode = button(R.string.steam_send_code, this::sendCode);
        cancel = button(android.R.string.cancel, () -> sync.cancelLogin());
        games = text(16, FG);
        asks = new LinearLayout(this);
        asks.setOrientation(LinearLayout.VERTICAL);
        col.addView(asks);
        check = button(R.string.steam_check, () -> sync.check());
        out = button(R.string.steam_out, () -> sync.signOut());
        text(12, DIM).setText(R.string.steam_what);
        down(showQr, name, password, enter);
        down(code, sendCode, cancel);

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setBackgroundColor(BG);
        sv.addView(col);
        setContentView(sv);
    }

    @Override protected void onStart() { super.onStart(); sync.page(true); Steam.watch(watch); }
    @Override protected void onStop() { Steam.unwatch(watch); sync.page(false); super.onStop(); }
    @Override protected void onDestroy() {
        if (isFinishing()) sync.cancelLogin();
        if (question != null) question.dismiss();
        super.onDestroy();
    }

    private void signIn() {
        String n = name.getText().toString().trim(), p = password.getText().toString();
        if (n.isEmpty() || p.isEmpty()) return;
        password.getText().clear();
        sync.signIn(n, p);
    }
    private void sendCode() {
        String c = code.getText().toString().trim();
        if (c.isEmpty()) return;
        code.getText().clear();
        sync.code(c.toUpperCase(java.util.Locale.ROOT));
    }
    /** The address in the QR code is one that Steam's app opens, to say yes on this device. Without the app, the browser says the same. */
    private void openInApp() {
        String url = Steam.view().qr;
        if (url == null || !url.startsWith("https://s.team/")) return;
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(new Intent(i).setPackage("com.valvesoftware.android.steam.community")); }
        catch (ActivityNotFoundException e) {
            try { startActivity(i); } catch (ActivityNotFoundException e2) { Toast.makeText(this, R.string.steam_no_app, Toast.LENGTH_LONG).show(); }
        }
    }

    /** The way of the pad: by itself it jumps over the fields. */
    private static void down(View... vs) {
        for (View v : vs) if (v.getId() == View.NO_ID) v.setId(View.generateViewId());
        for (int i = 1; i < vs.length; i++) { vs[i - 1].setNextFocusDownId(vs[i].getId()); vs[i].setNextFocusUpId(vs[i - 1].getId()); }
    }
    private static void show(boolean on, View... vs) { for (View v : vs) v.setVisibility(on ? View.VISIBLE : View.GONE); }

    private void render() {
        State v = Steam.view();
        boolean login = v.status == Status.LOGIN, idle = !login && !v.signedIn(), in = v.signedIn() && !login;
        View had = getCurrentFocus();
        status.setText(login ? getString(v.qr != null ? R.string.steam_scan : v.code != 0 ? R.string.steam_need_code
                        : v.approve ? R.string.steam_need_yes : R.string.steam_connecting)
                : idle ? getString(R.string.steam_is_out)
                : getString(v.status == Status.ON ? R.string.steam_is_on
                        : v.status == Status.CONNECTING ? R.string.steam_is_connecting : R.string.steam_is_off, v.account));
        String h = login ? loginHint(v) : said(v);
        hint.setText(h);
        show(!h.isEmpty(), hint);
        show(idle, showQr, name, password, enter);
        show(login, cancel);
        show(login && v.code != 0, code, sendCode);
        show(in, games, asks, check, out);
        show(login && v.qr != null, qr, inApp);
        if (!login) shownQr = null;
        else if (v.qr != null && !v.qr.equals(shownQr)) { shownQr = v.qr; qr.setImageBitmap(picture(v.qr)); qr.setContentDescription(getString(R.string.steam_scan)); }
        if (in) list(v);
        if (had == null || !had.isShown()) (login ? v.code != 0 ? code : v.qr != null ? inApp : cancel : idle ? showQr : check).requestFocus();
        if (in && (question == null || !question.isShowing())) { AlertDialog d = Steam.askNext(this); if (d != null) question = d; }
    }

    private String loginHint(State v) {
        if (v.qr != null) return getString(R.string.steam_scan_help);
        if (v.code != 0) return (v.wrong ? getString(R.string.steam_wrong_code) + "\n" : "")
                + (v.code == SteamLogin.MAIL_CODE ? getString(R.string.steam_code_mail, v.mail) : getString(R.string.steam_code_app))
                + (v.approve ? " " + getString(R.string.steam_or_yes) : "");
        return v.approve ? getString(R.string.steam_yes_help) : "";
    }
    private String said(State v) {
        switch (v.say) {
            case LOST: return getString(R.string.steam_say_lost);
            case RETRYING: return getString(R.string.steam_say_retrying);
            case EXPIRED: return getString(R.string.steam_say_expired);
            case REFUSED: return getString(R.string.steam_say_refused, v.result);
            case ELSEWHERE: return getString(R.string.steam_say_elsewhere);
            case WRONG_PASSWORD: return getString(R.string.steam_say_password);
            case THROTTLED: return getString(R.string.steam_say_throttled);
            case TIMED_OUT: return getString(R.string.steam_say_late);
            case SIGNED_OUT: return getString(R.string.steam_say_signed_out);
            case LEFT_BEHIND: return getString(R.string.steam_say_left);
            case FAILED: return getString(R.string.steam_say_failed, v.result);
            default: return v.signedIn() ? "" : getString(R.string.steam_help);
        }
    }

    private void list(State v) {
        StringBuilder s = new StringBuilder(v.blocked ? getString(R.string.steam_blocked)
                : v.playing == 0 ? getString(R.string.steam_not_playing)
                : getString(v.confirmed ? R.string.steam_playing : R.string.steam_playing_unsure, Steam.name(v.playing)));
        StringBuilder which = new StringBuilder();
        for (Line l : v.games) {
            s.append("\n\n").append(Steam.name(l.app)).append('\n');
            if (l.notOwned) s.append(getString(R.string.steam_not_owned));
            else if (l.test) s.append(getString(R.string.steam_test));
            else if (l.onSteam < 0) s.append(getString(R.string.steam_line_unknown, l.here, l.waiting));
            else s.append(getString(R.string.steam_line, l.onSteam, l.total, l.here, l.waiting));
            which.append(l.app).append(l.items);
        }
        if (v.unsaved) s.append("\n\n").append(getString(R.string.steam_unsaved));
        if (v.checked != 0) s.append("\n\n").append(getString(R.string.steam_checked, DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(v.checked))));
        games.setText(s);
        if (which.toString().equals(shownAsks)) return;         // (the focus stays where it was)
        shownAsks = which.toString();
        asks.removeAllViews();
        for (Line l : v.games) if (!l.items.isEmpty()) button(asks, l.held() > 0 ? getString(R.string.steam_ask_row, Steam.name(l.app), l.held())
                : getString(R.string.steam_ask_row_counts, Steam.name(l.app)), () -> question = Steam.ask(this, l));
    }

    /** With the four light modules around it that a reader needs. */
    private Bitmap picture(String url) {
        QrCode q = new QrCode(url);
        int all = q.size + 8, px = Math.max(1, dp(232) / all), side = all * px;
        int[] p = new int[side * side];
        for (int y = 0; y < side; y++) for (int x = 0; x < side; x++) {
            int u = x / px - 4, w = y / px - 4;
            p[y * side + x] = u >= 0 && w >= 0 && u < q.size && w < q.size && q.dark[w][u] ? Color.BLACK : Color.WHITE;
        }
        return Bitmap.createBitmap(p, side, side, Bitmap.Config.ARGB_8888);
    }
}
