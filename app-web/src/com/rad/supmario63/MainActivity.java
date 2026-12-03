package com.rad.supmario63;

import android.app.Activity;
import android.graphics.Color;
import android.net.Uri;

import java.io.InputStream;
import android.os.Bundle;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/**
 * Super Mario 63 (SWF v8, AVM1/AS2) hosted by ruffle-web inside a WebView.
 *
 * The AIR captive-runtime build cannot play this game at all because AIR's mobile
 * profile does not execute ActionScript 2; ruffle-web does, so the very same,
 * byte-identical SWF plays here. This class only: starts the loopback asset
 * server, shows a full-screen landscape WebView on it, and keeps a hardware
 * keyboard working (touch controls live in assets/www/index.html).
 */
public class MainActivity extends Activity {

    private WebView web;
    private LocalHttpServer server;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setFlags(
                WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);

        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        // Hardware keyboard and gamepads deliver real key events; let them through.
        // The WebViewClient also carries the offline fallback: if the loopback HTTP
        // main frame ever fails inside the WebView (cleartext policy, proxy, loopback
        // quirks on some OEM builds), we re-load the very same assets through an
        // intercepted https://appassets.androidplatform.net origin — no socket, no
        // cleartext, same files, same MIME types.
        web.setWebViewClient(new WebViewClient() {
            private boolean fallbackTried;

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return true; // never leave the local player page
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame() && !fallbackTried) {
                    fallbackTried = true;
                    Log.w("SM63Boot", "main frame failed: " + error.getDescription()
                            + " (code " + error.getErrorCode() + ") at " + request.getUrl());
                    web.loadUrl("https://appassets.androidplatform.net/www/index.html");
                }
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if (u == null || !"appassets.androidplatform.net".equals(u.getHost())) return null;
                String p = u.getPath();
                if (p == null || p.isEmpty()) return null;
                String rel = p.charAt(0) == '/' ? p.substring(1) : p;
                try {
                    InputStream is = getAssets().open(rel);
                    return new WebResourceResponse(mimeOf(rel), "utf-8", is);
                } catch (Exception e) {
                    Log.w("SM63Boot", "intercept miss: " + rel + " (" + e + ")");
                    return null;
                }
            }
        });
        web.setWebChromeClient(new WebChromeClient());

        // Save-state bridge: the game stores its progress in a Flash SharedObject, which
        // Ruffle keeps in the WebView's localStorage (keyed by the page origin — hence the
        // fixed port). This bridge additionally mirrors that localStorage into the app's
        // private storage and puts it back on launch, so a cleared WebView cache or an
        // origin hiccup can never wipe the player's files.
        web.addJavascriptInterface(new SaveBridge(), "SaveBridge");

        setContentView(web);
        enterImmersive();

        try {
            server = new LocalHttpServer(getAssets());
            server.start();
            final int port = server.port();
            // Self-probe on a worker thread: if the app itself cannot read its own
            // page, we show exactly WHY instead of an opaque browser error page.
            new Thread(() -> {
                String diag = probeLocal(port);
                Log.i("SM63Boot", diag);
                if (!diag.startsWith("OK")) {
                    runOnUiThread(() -> showDiagnostic(diag));
                    return;
                }
                runOnUiThread(() -> web.loadUrl("http://127.0.0.1:" + port + "/index.html"));
            }, "sm63-boot").start();
        } catch (Exception e) {
            // Nothing else this app can do without the player; crash loudly rather
            // than show an empty black screen that looks like a broken game.
            throw new RuntimeException("Super Mario 63: cannot start the local asset server", e);
        }
    }

    /**
     * Reads back the app's own page through the app's own asset store and through the
     * local server, and reports anything unexpected in one line. "OK ..." means the
     * WebView should be able to load the game.
     */
    private String probeLocal(int port) {
        StringBuilder sb = new StringBuilder();
        // Which APK is actually running? Fingerprint it so the screenshot alone proves
        // whether the installed file is the one we shipped.
        try {
            android.content.pm.ApplicationInfo ai =
                    getPackageManager().getApplicationInfo(getPackageName(), 0);
            sb.append("apk: ").append(ai.sourceDir);
            sb.append(" | sha256: ").append(sha256Prefix(ai.sourceDir)).append('\n');
        } catch (Exception e) {
            sb.append("apk info FAILED: ").append(e).append('\n');
        }
        try {
            String[] root = getAssets().list("");
            sb.append("asset root: ");
            if (root == null) {
                sb.append("null");
            } else {
                sb.append(root.length).append(": ");
                for (int i = 0; i < root.length && i < 16; i++) sb.append(root[i]).append(' ');
            }
        } catch (Exception e) {
            sb.append("asset root FAILED: ").append(e);
        }
        sb.append('\n');
        try {
            String[] entries = getAssets().list("www");
            sb.append("assets www/ = ");
            if (entries == null) {
                sb.append("null");
            } else {
                sb.append(entries.length).append(" entries: ");
                for (int i = 0; i < entries.length && i < 12; i++) sb.append(entries[i]).append(' ');
            }
        } catch (Exception e) {
            sb.append("assets www/ FAILED: ").append(e);
            return sb.toString();
        }
        try {
            java.net.HttpURLConnection c = (java.net.HttpURLConnection)
                    new java.net.URL("http://127.0.0.1:" + port + "/index.html").openConnection();
            c.setConnectTimeout(4000);
            c.setReadTimeout(8000);
            int code = c.getResponseCode();
            String ct = c.getHeaderField("Content-Type");
            int len = c.getContentLength();
            c.disconnect();
            sb.append(" | GET /index.html = ").append(code).append(" ").append(ct)
              .append(" len=").append(len);
            if (code != 200) {
                java.io.InputStream err = c.getErrorStream();
                if (err != null) {
                    byte[] b = new byte[200];
                    int n = err.read(b);
                    err.close();
                    sb.append(" body='").append(n > 0 ? new String(b, 0, n, java.nio.charset.StandardCharsets.UTF_8) : "").append('\'');
                }
                return sb.toString();
            }
        } catch (Exception e) {
            sb.append(" | self-GET FAILED: ").append(e);
            return sb.toString();
        }
        return "OK " + sb;
    }

    /** Shows the probe result as plain readable text on the phone screen. */
    private void showDiagnostic(String diag) {
        String html = "<!doctype html><meta charset='utf-8'>"
                + "<body style=\"margin:0;padding:14px;background:#000;color:#fff;"
                + "font:13px/1.45 monospace;white-space:pre-wrap\">"
                + "Super Mario 63 — local asset server failed<br><br>" + escapeHtml(diag)
                + "<br><br>Send this text + 'adb logcat | grep -i sm63' to the developer.</body>";
        web.loadDataWithBaseURL(null, html, "text/html", "utf-8", null);
    }

    private static String escapeHtml(String s) {
        return s.replace("&", "&").replace("<", "<").replace(">", ">");
    }

    /** First/last hex of a file's SHA-256 — enough to identify which APK is installed. */
    private static String sha256Prefix(String path) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            java.io.InputStream in = new java.io.FileInputStream(path);
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            in.close();
            byte[] d = md.digest();
            StringBuilder hx = new StringBuilder();
            for (byte b : d) hx.append(String.format("%02x", b));
            String h = hx.toString();
            return h.length() > 24 ? h.substring(0, 12) + "…" + h.substring(h.length() - 12) : h;
        } catch (Exception e) {
            return "unreadable (" + e + ")";
        }
    }

    /** Same MIME map the local server uses; the fallback path must be identical. */
    private static String mimeOf(String path) {
        String p = path.toLowerCase();
        if (p.endsWith(".html") || p.endsWith(".htm")) return "text/html; charset=utf-8";
        if (p.endsWith(".js")) return "text/javascript; charset=utf-8";
        if (p.endsWith(".wasm")) return "application/wasm";
        if (p.endsWith(".swf")) return "application/x-shockwave-flash";
        if (p.endsWith(".json")) return "application/json";
        if (p.endsWith(".css")) return "text/css; charset=utf-8";
        return "application/octet-stream";
    }

    private void enterImmersive() {
        View decor = getWindow().getDecorView();
        decor.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) enterImmersive();
    }

    /** Hardware key events (USB-OTG / BT keyboard, gamepad) go straight to the page. */
    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (web != null) {
            web.dispatchKeyEvent(event);
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    protected void onPause() {
        if (web != null) {
            web.evaluateJavascript("if (window.sm63Snapshot) window.sm63Snapshot();", null);
            web.onPause();
        }
        super.onPause();
    }

    /**
     * Reads / writes the mirror of the page's localStorage (a JSON object) in the app's
     * private storage. Called from the page through the injected "SaveBridge" object.
     */
    private final class SaveBridge {
        private final java.io.File file =
                new java.io.File(getFilesDir(), "mario63-save.json");
        private final Object lock = new Object();

        @android.webkit.JavascriptInterface
        public String backup() {
            synchronized (lock) {
                if (!file.exists()) return "";
                try {
                    byte[] b = new byte[(int) file.length()];
                    java.io.InputStream in = new java.io.FileInputStream(file);
                    int n = in.read(b);
                    in.close();
                    return new String(b, 0, Math.max(0, n), java.nio.charset.StandardCharsets.UTF_8);
                } catch (Exception e) {
                    Log.w("SM63Boot", "save bridge read failed", e);
                    return "";
                }
            }
        }

        @android.webkit.JavascriptInterface
        public void save(String json) {
            if (json == null || json.length() < 2) return; // "{}" — nothing worth storing
            synchronized (lock) {
                try {
                    java.io.OutputStream out = new java.io.FileOutputStream(file);
                    out.write(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    out.close();
                    Log.i("SM63Boot", "save-state mirror written (" + json.length() + " B)");
                } catch (Exception e) {
                    Log.w("SM63Boot", "save bridge write failed", e);
                }
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
        enterImmersive();
    }

    @Override
    protected void onDestroy() {
        if (server != null) server.stop();
        if (web != null) {
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}