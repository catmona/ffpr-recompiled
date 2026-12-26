package org.ffpr.android;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/** The way out to Steam: always TLS, and the certificate has to be the one of the server's name. */
final class SteamNet implements SteamLink.Net {
    private static final String LIST = "https://api.steampowered.com/ISteamDirectory/GetCMListForConnect/v1/?cellid=0&format=json";
    private static final int WAIT_MS = 10000;

    @Override public String servers() throws IOException {
        HttpsURLConnection c = (HttpsURLConnection) new URL(LIST).openConnection();
        c.setConnectTimeout(WAIT_MS);
        c.setReadTimeout(WAIT_MS);
        c.setRequestProperty("User-Agent", "Mozilla/5.0");
        c.setRequestProperty("Connection", "close");            // (Android would keep it open for minutes, for a next question)
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            for (int n; (n = in.read(b)) > 0 && out.size() < 1 << 20; ) out.write(b, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } finally { c.disconnect(); }
    }

    /** Steam's own names and no others, whatever the list says. */
    static boolean isSteams(String host) { return host.endsWith(".steamserver.net") || host.endsWith(".steampowered.com"); }

    @Override public Socket open(String host, int port) throws IOException {
        if (!isSteams(host)) throw new IOException("not a server of Steam");
        return tls(host, port);
    }

    static Socket tls(String host, int port) throws IOException {
        Socket raw = new Socket();
        try {
            raw.connect(new InetSocketAddress(host, port), WAIT_MS);
            raw.setSoTimeout(WAIT_MS);
            SSLSocket s = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(raw, host, port, true);
            SSLParameters p = s.getSSLParameters();
            p.setEndpointIdentificationAlgorithm("HTTPS");
            s.setSSLParameters(p);
            s.startHandshake();
            return s;
        } catch (IOException | RuntimeException e) { raw.close(); throw e; }
    }
}
