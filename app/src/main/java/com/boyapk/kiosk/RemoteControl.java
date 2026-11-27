package com.boyapk.kiosk;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Talks to the Laravel "Tablet Control" backend.
 * Every few seconds it reports which screen is showing and picks up new Connect / Close commands.
 */
public class RemoteControl {

    // ====== Settings you may want to change ======
    /** Backend address, e.g. "https://control.yourstore.com". Can also be set on the tablet (admin menu). */
    public static final String DEFAULT_BACKEND_URL = "";
    /** Must match TABLET_REGISTER_KEY in the backend's .env file. */
    public static final String REGISTER_KEY = "14f86d959130c1ed9e2b5136c4f93483";
    private static final long POLL_MS = 3000;
    // ============================================

    public interface Listener {
        /** Which screen is showing now: "youtube", "login" or "site". Called on the main thread. */
        String currentScreen();

        /**
         * A command from the backend: "connect" or "close". Called on the main thread.
         * For "connect", siteUsername / sitePassword hold the FsMart login to sign in with,
         * or null if no login was set for this tablet.
         */
        void onCommand(String command, String siteUsername, String sitePassword);
    }

    private final Context context;
    private final Listener listener;
    private final SharedPreferences prefs;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService net = Executors.newSingleThreadExecutor();
    private final AtomicBoolean inFlight = new AtomicBoolean(false);
    private boolean running = false;
    private volatile String status = "Not connected";

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            final String screen = listener.currentScreen();
            if (inFlight.compareAndSet(false, true)) {
                net.execute(() -> {
                    try {
                        pollOnce(screen);
                    } finally {
                        inFlight.set(false);
                    }
                });
            }
            main.postDelayed(this, POLL_MS);
        }
    };

    public RemoteControl(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
        this.prefs = context.getSharedPreferences("remote", Context.MODE_PRIVATE);
    }

    public void start() {
        if (running) return;
        running = true;
        main.post(tick);
    }

    public void stop() {
        running = false;
        main.removeCallbacks(tick);
    }

    public String getBackendUrl() {
        return prefs.getString("backendUrl", DEFAULT_BACKEND_URL);
    }

    /** Change the server; the tablet registers again with the new one. */
    public void setBackendUrl(String url) {
        url = url == null ? "" : url.trim();
        while (url.endsWith("/")) url = url.substring(0, url.length() - 1);
        if (!url.isEmpty() && !url.startsWith("http://") && !url.startsWith("https://")) {
            url = "https://" + url;
        }
        prefs.edit().putString("backendUrl", url).remove("token").apply();
        status = "Connecting…";
    }

    public String getStatus() {
        String name = prefs.getString("name", null);
        return name != null && prefs.getString("token", null) != null ? status + " (" + name + ")" : status;
    }

    // ------------------------------------------------------------------ network (background thread)

    private void pollOnce(String screen) {
        String base = getBackendUrl();
        if (base.isEmpty()) {
            status = "No server set";
            return;
        }
        try {
            String token = prefs.getString("token", null);
            if (token == null) {
                register(base);
                return;
            }

            JSONObject body = new JSONObject();
            body.put("screen", screen);
            body.put("app_version", appVersion());
            JSONObject res = post(base + "/api/tablets/poll", body, token, null);

            long seq = res.optLong("seq", 0);
            long lastSeq = prefs.getLong("lastSeq", 0);
            String command = res.isNull("command") ? null : res.optString("command", null);
            if (res.has("name")) prefs.edit().putString("name", res.optString("name")).apply();

            String siteUser = null, sitePass = null;
            JSONObject login = res.optJSONObject("login");
            if (login != null) {
                siteUser = login.optString("username", null);
                sitePass = login.optString("password", null);
            }

            if (seq != lastSeq) {
                prefs.edit().putLong("lastSeq", seq).apply();
                if (seq > lastSeq && command != null) {
                    final String cmd = command, u = siteUser, p = sitePass;
                    main.post(() -> listener.onCommand(cmd, u, p));
                }
            }
            status = "Connected";
        } catch (UnauthorizedException e) {
            // Removed from the list on the backend: register again on the next tick.
            prefs.edit().remove("token").apply();
            status = "Re-registering…";
        } catch (Exception e) {
            status = "Cannot reach server: " + e.getMessage();
        }
    }

    private void register(String base) throws Exception {
        JSONObject body = new JSONObject();
        body.put("device_id", deviceId());
        body.put("model", (Build.MANUFACTURER + " " + Build.MODEL).trim());
        body.put("app_version", appVersion());
        JSONObject res = post(base + "/api/tablets/register", body, null, REGISTER_KEY);
        prefs.edit()
                .putString("token", res.getString("token"))
                .putLong("lastSeq", res.optLong("seq", 0))
                .putString("name", res.optString("name", ""))
                .apply();
        status = "Connected";
    }

    private String deviceId() {
        String id = prefs.getString("deviceId", null);
        if (id == null) {
            id = UUID.randomUUID().toString();
            prefs.edit().putString("deviceId", id).apply();
        }
        return id;
    }

    private String appVersion() {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "";
        }
    }

    private static JSONObject post(String url, JSONObject body, String bearer, String registerKey) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setConnectTimeout(5000);
            c.setReadTimeout(5000);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("Accept", "application/json");
            if (bearer != null) c.setRequestProperty("Authorization", "Bearer " + bearer);
            if (registerKey != null) c.setRequestProperty("X-Register-Key", registerKey);

            try (OutputStream out = c.getOutputStream()) {
                out.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }

            int code = c.getResponseCode();
            String text = read(code >= 400 ? c.getErrorStream() : c.getInputStream());
            if (code == 401) throw new UnauthorizedException();
            if (code == 403) throw new IOException("wrong register key");
            if (code >= 400) throw new IOException("HTTP " + code);
            return new JSONObject(text);
        } finally {
            c.disconnect();
        }
    }

    private static String read(InputStream in) throws IOException {
        if (in == null) return "";
        try (InputStream is = in) {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] b = new byte[4096];
            int n;
            while ((n = is.read(b)) != -1) buf.write(b, 0, n);
            return buf.toString("UTF-8");
        }
    }

    private static class UnauthorizedException extends Exception {
    }
}
