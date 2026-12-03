package com.rad.supmario63;

import android.content.res.AssetManager;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Tiny read-only static file server bound to 127.0.0.1, serving the app's assets.
 *
 * Why a real HTTP server at all: ruffle.js instantiates its wasm engine with
 * fetch() + WebAssembly.instantiateStreaming(). Neither works from file:///android_asset
 * in a WebView (fetch/XHR on file URLs is blocked and the MIME type cannot be set),
 * so the assets are published over a loopback HTTP origin instead. Nothing leaves the
 * phone and no socket other than 127.0.0.1 is ever bound.
 *
 * Path mapping: "/"            -> "www/index.html"
 *              "/foo/bar.js"   -> "www/foo/bar.js"
 */
final class LocalHttpServer {

    private static final String TAG = "SM63Http";
    private static final String ROOT = "www/";
    /**
     * FIXED port. Ruffle stores the game's SharedObject saves in localStorage, keyed by
     * the page origin. A random port every launch would change the origin and orphan
     * every save, so the port must be stable: 8765 first, then a short fallback range.
     */
    private static final int[] PORTS = { 8765, 8766, 8767, 8768, 8769, 8770, 8771, 8772 };

    private final AssetManager assets;
    private final ExecutorService pool = Executors.newCachedThreadPool();
    private ServerSocket socket;
    private volatile boolean running;

    LocalHttpServer(AssetManager assets) {
        this.assets = assets;
    }

    void start() throws IOException {
        IOException last = null;
        for (int p : PORTS) {
            try {
                ServerSocket s = new ServerSocket();
                s.setReuseAddress(true);
                s.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), p), 32);
                socket = s;
                break;
            } catch (IOException e) {
                last = e; // port taken on this device; try the next one
            }
        }
        if (socket == null) throw last != null ? last : new IOException("no free port");
        running = true;
        pool.execute(this::acceptLoop);
        Log.i(TAG, "serving http://127.0.0.1:" + socket.getLocalPort() + "/index.html (fixed port)");
    }

    int port() {
        return socket == null ? -1 : socket.getLocalPort();
    }

    void stop() {
        running = false;
        try {
            if (socket != null) socket.close();
        } catch (IOException ignored) {
            // shutting down anyway
        }
        pool.shutdownNow();
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket client = socket.accept();
                pool.execute(() -> serve(client));
            } catch (IOException e) {
                if (running) Log.w(TAG, "accept failed", e);
                return;
            }
        }
    }

    private void serve(Socket client) {
        try {
            client.setSoTimeout(10_000);
            client.setTcpNoDelay(true);
            InputStream in = client.getInputStream();
            OutputStream out = client.getOutputStream();

            String requestLine = readLine(in);
            if (requestLine == null || requestLine.isEmpty()) return;
            String[] parts = requestLine.split(" ");
            if (parts.length < 2) return;
            String method = parts[0];
            String target = parts[1];

            // Drain the remaining request headers (we never keep-alive: Connection: close).
            while (true) {
                String h = readLine(in);
                if (h == null || h.isEmpty()) break;
            }

            int q = target.indexOf('?');
            if (q >= 0) target = target.substring(0, q);
            String assetPath = sanitise(target);
            if (assetPath == null) {
                write(out, "403 Forbidden", "text/plain", "Forbidden".getBytes(StandardCharsets.UTF_8));
                return;
            }

            byte[] body;
            try {
                body = readAsset(assetPath);
            } catch (IOException e) {
                // Log what was asked for and why it missed: on a device this is the
                // only signal we get for "the asset could not be read from the APK".
                Log.w(TAG, "GET " + target + " -> 404 (asset " + assetPath + ": " + e + ")");
                write(out, "404 Not Found", "text/plain", "Not found".getBytes(StandardCharsets.UTF_8));
                return;
            }

            String mime = mimeFor(assetPath);
            Log.i(TAG, "GET " + target + " -> 200 (" + assetPath + ", " + body.length + " B, " + mime + ")");
            if ("HEAD".equals(method)) {
                writeHeaders(out, "200 OK", mime, body.length);
            } else {
                write(out, "200 OK", mime, body);
            }
        } catch (Exception e) {
            Log.w(TAG, "serve failed", e);
        } finally {
            try {
                client.close();
            } catch (IOException ignored) {
                // nothing to do
            }
        }
    }

    /** @return the asset path, or null when the request tries to escape www/. */
    private static String sanitise(String urlPath) {
        String p = urlPath;
        if (p.isEmpty() || p.charAt(0) != '/') return null;
        p = p.substring(1);
        if (p.isEmpty()) p = "index.html";
        if (p.endsWith("/")) p = p + "index.html";
        // Reject anything that is not a plain ascii path with no traversal.
        for (int i = 0; i < p.length(); i++) {
            char c = p.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                    || c == '/' || c == '.' || c == '_' || c == '-';
            if (!ok) return null;
        }
        if (p.contains("..")) return null;
        return ROOT + p;
    }

    private byte[] readAsset(String path) throws IOException {
        InputStream is = assets.open(path);
        try {
            ByteArrayOutputStream buf = new ByteArrayOutputStream(1 << 16);
            byte[] chunk = new byte[1 << 16];
            int n;
            while ((n = is.read(chunk)) != -1) buf.write(chunk, 0, n);
            return buf.toByteArray();
        } finally {
            is.close();
        }
    }

    private static String mimeFor(String path) {
        String p = path.toLowerCase();
        if (p.endsWith(".html") || p.endsWith(".htm")) return "text/html; charset=utf-8";
        if (p.endsWith(".js")) return "text/javascript; charset=utf-8";
        if (p.endsWith(".wasm")) return "application/wasm";
        if (p.endsWith(".swf")) return "application/x-shockwave-flash";
        if (p.endsWith(".json")) return "application/json";
        if (p.endsWith(".css")) return "text/css; charset=utf-8";
        if (p.endsWith(".map")) return "application/json";
        return "application/octet-stream";
    }

    private static void write(OutputStream out, String status, String mime, byte[] body)
            throws IOException {
        writeHeaders(out, status, mime, body.length);
        out.write(body);
    }

    /**
     * Writes the status line and headers.
     *
     * The header block MUST be terminated by an empty line (CRLF CRLF): the final
     * "\r\n" after the last header is that terminator. Without it every response
     * this server sends is a malformed HTTP message and Chromium/WebView fails
     * the main frame with net::ERR_HTTP_RESPONSE_CODE_FAILURE ("Webpage not
     * available"). That is exactly what the v1.0.1 APK did on a real device
     * (see reports/FIX2-http-headers.md).
     */
    private static void writeHeaders(OutputStream out, String status, String mime, int length)
            throws IOException {
        String head = "HTTP/1.0 " + status + "\r\n"
                + "Content-Type: " + mime + "\r\n"
                + "Content-Length: " + length + "\r\n"
                + "Cache-Control: no-cache\r\n"
                + "Access-Control-Allow-Origin: *\r\n"
                + "Connection: close\r\n"
                + "\r\n";
        out.write(head.getBytes(StandardCharsets.US_ASCII));
    }

    private static String readLine(InputStream in) throws IOException {
        StringBuilder sb = new StringBuilder();
        int c;
        while ((c = in.read()) != -1) {
            if (c == '\n') break;
            if (c != '\r') sb.append((char) c);
            if (sb.length() > 8192) break;
        }
        return c == -1 && sb.length() == 0 ? null : sb.toString();
    }
}