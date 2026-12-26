package org.ffpr.android;

import org.ffpr.android.SteamWire.In;
import org.ffpr.android.SteamWire.Out;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;

import javax.crypto.Cipher;

/** One attempt to sign in, on the worker: with a QR code, or with a name and a password and what Steam Guard asks for. */
final class SteamLogin {
    interface Owner {
        void loginChanged();
        void loginDone(String account, String token);
        /** result: what Steam said, 0 when it said nothing. */
        void loginFailed(int result);
        void later(double seconds, Runnable r);
    }
    /** Steam's numbers: how a sign-in is confirmed, and results. */
    static final int NONE = 1, MAIL_CODE = 2, APP_CODE = 3, APP_YES = 4, MAIL_YES = 5;
    static final int WRONG_PASSWORD = 5, NOT_FOUND = 9, TIMEOUT = 16, EXPIRED = 27, DUPLICATE = 29, WRONG_MAIL_CODE = 65, WRONG_APP_CODE = 88;
    private static final int STEAM_CLIENT = 1, PERSISTENT = 1;
    static final int ANDROID = -500;

    /** What the QR code says; null without one. */
    String qr;
    /** Steam waits for a yes in its app (or in a mail). */
    boolean approve;
    /** MAIL_CODE or APP_CODE when a code will do, else 0; the mail it went to; whether the last one was wrong. */
    int code; String mail = ""; boolean wrong;

    private final Owner owner;
    private final String device, account;
    private String password;
    private SteamLink link;
    private long client, steamId;
    private byte[] request;
    private double wait = 5;
    private boolean over;

    /** account == null: with a QR code. */
    SteamLogin(Owner owner, String device, String account, String password) {
        this.owner = owner; this.device = device; this.account = account; this.password = password;
    }

    boolean withQr() { return account == null; }
    void stop() { over = true; password = null; }
    private void fail(int result) { if (over) return; stop(); owner.loginFailed(result); }

    /** There is a connection, or there is one again: the attempt goes on where it was. */
    void on(SteamLink l) {
        link = l;
        if (request != null) poll();
        else if (withQr()) begin("BeginAuthSessionViaQR", new Out().msg(3, details()).text(4, "Client"));
        else l.call("Authentication.GetPasswordRSAPublicKey#1", new Out().text(1, account), a -> {
            if (over || a == null) { lost(l); return; }
            if (a.result != SteamLink.OK) { fail(a.result); return; }
            String secret;
            try { secret = seal(password, a.body.text(1), a.body.text(2)); }
            catch (GeneralSecurityException | NumberFormatException e) { fail(0); return; }
            begin("BeginAuthSessionViaCredentials", new Out().text(2, account).text(3, secret).num(4, a.body.num(3, 0)).num(7, PERSISTENT)
                    .text(8, "Client").msg(9, details()));
        });
    }

    static String seal(String password, String mod, String exp) throws GeneralSecurityException {
        Cipher c = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        c.init(Cipher.ENCRYPT_MODE, KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(new BigInteger(mod, 16), new BigInteger(exp, 16))));
        return Base64.getEncoder().encodeToString(c.doFinal(password.getBytes(StandardCharsets.UTF_8)));
    }
    private Out details() { return new Out().text(1, device).num(2, STEAM_CLIENT).num(3, ANDROID); }

    /** No answer on a connection that is still there: that connection is no good. */
    private void lost(SteamLink l) { if (!over) l.close(); }

    private void begin(String name, Out body) {
        SteamLink l = link;
        l.call("Authentication." + name + "#1", body, a -> {
            if (over || a == null) { lost(l); return; }
            password = null;
            if (a.result != SteamLink.OK) { fail(a.result); return; }
            In b = a.body;
            boolean q = withQr(), free = q;
            client = b.num(1, 0);
            request = b.bytes(q ? 3 : 2);
            wait = Math.max(1, Math.min(30, b.real(q ? 4 : 3, 5)));
            if (q) qr = b.text(2);
            else {
                steamId = b.num(5, 0);
                for (In c : b.all(4)) switch ((int) c.num(1, 0)) {
                    case NONE: free = true; break;
                    case APP_YES: case MAIL_YES: approve = true; break;
                    case APP_CODE: code = APP_CODE; break;
                    case MAIL_CODE: if (code == 0) { code = MAIL_CODE; mail = c.text(2); } break;
                    default: break;
                }
            }
            if (!free && !approve && code == 0) { fail(0); return; }
            owner.loginChanged();
            poll();
        });
    }

    /** Asks whether it is confirmed, every few seconds, until Steam says yes or that it is too late. */
    private void poll() {
        SteamLink l = link;
        if (over || !l.isOpen()) return;
        l.call("Authentication.PollAuthSessionStatus#1", new Out().num(1, client).bytes(2, request), a -> {
            if (over || a == null) { lost(l); return; }
            if (a.result != SteamLink.OK) { fail(a.result == NOT_FOUND ? EXPIRED : a.result); return; }
            In b = a.body;
            if (b.num(1, 0) != 0) client = b.num(1, 0);
            if (!b.text(2).isEmpty() && !b.text(2).equals(qr)) { qr = b.text(2); owner.loginChanged(); }
            String token = b.text(3), name = b.text(6);
            if (token.isEmpty()) { owner.later(wait, () -> { if (l == link) poll(); }); return; }
            stop();
            owner.loginDone(name.isEmpty() ? account : name, token);
        });
    }

    void code(String c) {
        SteamLink l = link;
        if (over || code == 0 || l == null) return;
        l.call("Authentication.UpdateAuthSessionWithSteamGuardCode#1", new Out().num(1, client).fixed64(2, steamId).text(3, c).num(4, code), a -> {
            if (over || a == null) { lost(l); return; }
            boolean bad = a.result == WRONG_MAIL_CODE || a.result == WRONG_APP_CODE;
            if (!bad && a.result != SteamLink.OK && a.result != DUPLICATE) { fail(a.result); return; }
            wrong = bad;
            if (!bad) { code = 0; approve = false; }       // (the next poll brings the token)
            owner.loginChanged();
        });
    }
}
