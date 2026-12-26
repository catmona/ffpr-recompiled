package org.ffpr.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import org.ffpr.android.SteamSync.Line;
import org.ffpr.android.SteamSync.State;
import org.ffpr.android.SteamSync.Status;

/** The page of Steam: signing in with a QR code or a password, and once in, what Steam has, what waits, and signing out. */
public class SteamActivity extends Activity implements Question.Host {
    private SteamSync sync;
    private SteamPage page;
    private AlertDialog question;
    private final Runnable watch = this::render;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        sync = Steam.make(this);
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN);
        setContentView(page = new SteamPage(this));
        Page.whole(getWindow());
    }
    SteamSync sync() { return sync; }
    @Override public void onBackPressed() { if (!page.back()) super.onBackPressed(); }

    // ---- a question stands on the page itself ----

    @Override public void asks(Question q) { page.ask(q); }
    @Override public void answered(Question q) { page.answered(q); }
    void ask(Line l) { question = Steam.ask(this, l); }

    @Override protected void onStart() { super.onStart(); sync.page(true); Steam.watch(watch); }
    @Override protected void onStop() { Steam.unwatch(watch); sync.page(false); super.onStop(); }
    @Override protected void onDestroy() {
        if (isFinishing()) sync.cancelLogin();
        if (question != null) question.dismiss();
        super.onDestroy();
    }

    void signIn() {
        String n = page.name.getText().toString().trim(), p = page.password.getText().toString();
        if (n.isEmpty() || p.isEmpty()) return;
        page.password.getText().clear();
        sync.signIn(n, p);
    }
    void sendCode() {
        String c = page.code.getText().toString().trim();
        if (c.isEmpty()) return;
        page.code.getText().clear();
        sync.code(c.toUpperCase(java.util.Locale.ROOT));
    }
    /** The address in the QR code is one that Steam's app opens, to say yes on this device. Without the app, the browser says the same. */
    void openInApp() {
        String url = Steam.view().qr;
        if (url == null || !url.startsWith("https://s.team/")) return;
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(new Intent(i).setPackage("com.valvesoftware.android.steam.community")); }
        catch (ActivityNotFoundException e) {
            try { startActivity(i); } catch (ActivityNotFoundException e2) { Toast.makeText(this, R.string.steam_no_app, Toast.LENGTH_LONG).show(); }
        }
    }

    private void render() {
        State v = Steam.view();
        boolean in = v.signedIn() && v.status != Status.LOGIN;
        if (!in && question != null) question.dismiss();        // (nothing is answered by it)
        page.show(v);
        if (!in || question != null && question.isShowing()) return;
        AlertDialog d = Steam.askNext(this);
        if (d != null) question = d;
    }

    String said(State v) {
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
}
