package com.nelson.timerpantalla;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Estado compartido del timer. Usa los mismos campos que la versión web (familias/{codigo} en Firestore). */
public final class Store {
    public static String name = "";
    public static long mins = 60, used = 0, bonus = 0;
    public static String day = "";
    public static Long start = null;
    public static volatile boolean synced = false;
    public static volatile String error = null;

    static String apiKey, projectId, code;
    static boolean loaded = false;
    static final ExecutorService EXEC = Executors.newSingleThreadExecutor();

    private Store() {}

    static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences("timer", Context.MODE_PRIVATE);
    }

    public static synchronized void load(Context c) {
        if (loaded) return;
        SharedPreferences p = prefs(c);
        apiKey = p.getString("apiKey", null);
        projectId = p.getString("projectId", null);
        code = p.getString("code", null);
        name = p.getString("name", "");
        mins = p.getLong("mins", 60);
        used = p.getLong("used", 0);
        bonus = p.getLong("bonus", 0);
        day = p.getString("day", today());
        start = p.contains("start") ? p.getLong("start", 0) : null;
        loaded = true;
    }

    static synchronized void saveLocal(Context c) {
        SharedPreferences.Editor e = prefs(c).edit()
                .putString("name", name).putLong("mins", mins).putLong("used", used)
                .putLong("bonus", bonus).putString("day", day);
        if (start != null) e.putLong("start", start); else e.remove("start");
        e.apply();
    }

    public static boolean configured() {
        return apiKey != null && projectId != null && code != null;
    }

    /** Recibe el "enlace especial" de la versión web (…#f=BASE64). */
    public static boolean setLink(Context c, String link) {
        try {
            int i = link.indexOf("#f=");
            if (i < 0) return false;
            String b64 = link.substring(i + 3).trim();
            String json = new String(Base64.decode(b64, Base64.DEFAULT), StandardCharsets.UTF_8);
            JSONObject o = new JSONObject(json);
            JSONObject cfg = o.getJSONObject("c");
            String k = o.getString("k");
            String key = cfg.getString("apiKey"), pid = cfg.getString("projectId");
            if (k.length() < 20) return false;
            prefs(c).edit().putString("apiKey", key).putString("projectId", pid).putString("code", k).apply();
            synchronized (Store.class) { apiKey = key; projectId = pid; code = k; synced = false; }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static String today() {
        Calendar k = Calendar.getInstance();
        return k.get(Calendar.YEAR) + "-" + (k.get(Calendar.MONTH) + 1) + "-" + k.get(Calendar.DAY_OF_MONTH);
    }

    static boolean isToday() { return today().equals(day); }

    public static synchronized long usedMs() {
        if (!isToday()) return 0;
        return used + (start != null ? Math.max(0, System.currentTimeMillis() - start) : 0);
    }

    public static synchronized long limitMs() {
        return Math.max(1, mins + (isToday() ? bonus : 0)) * 60000L;
    }

    public static long leftMs() { return limitMs() - usedMs(); }

    public static synchronized boolean running() { return isToday() && start != null; }

    static synchronized void rollover() {
        if (!isToday()) { day = today(); used = 0; bonus = 0; start = null; }
    }

    public static void toggle(Context c) {
        synchronized (Store.class) {
            rollover();
            long now = System.currentTimeMillis();
            if (start != null) { used += Math.max(0, now - start); start = null; }
            else if (leftMs() > 0) { start = now; }
            saveLocal(c);
        }
        push(c);
    }

    /** Cuando se acaba el tiempo con el timer corriendo. */
    public static void finish(Context c) {
        synchronized (Store.class) {
            if (start == null) return;
            used = limitMs(); start = null;
            saveLocal(c);
        }
        push(c);
    }

    static String docUrl() {
        return "https://firestore.googleapis.com/v1/projects/" + projectId
                + "/databases/(default)/documents/familias/" + code + "?key=" + apiKey;
    }

    static long num(JSONObject f, String k, long def) {
        JSONObject v = f.optJSONObject(k);
        if (v == null) return def;
        try {
            if (v.has("integerValue")) return Long.parseLong(v.getString("integerValue"));
            if (v.has("doubleValue")) return (long) v.getDouble("doubleValue");
        } catch (Exception ignored) {}
        return def;
    }

    /** Lee el estado de Firestore. Se llama desde EXEC. */
    static void fetchNow(Context c) {
        if (!configured()) return;
        HttpURLConnection h = null;
        try {
            h = (HttpURLConnection) new URL(docUrl()).openConnection();
            h.setConnectTimeout(8000); h.setReadTimeout(8000);
            int rc = h.getResponseCode();
            if (rc == 404) { synced = true; error = null; push(c); return; }
            if (rc != 200) { error = "Error " + rc; return; }
            JSONObject f = new JSONObject(read(h.getInputStream())).optJSONObject("fields");
            if (f == null) f = new JSONObject();
            synchronized (Store.class) {
                JSONObject nm = f.optJSONObject("name");
                if (nm != null) name = nm.optString("stringValue", "");
                JSONObject d = f.optJSONObject("day");
                if (d != null) day = d.optString("stringValue", day);
                mins = num(f, "mins", mins);
                used = num(f, "used", 0);
                bonus = num(f, "bonus", 0);
                JSONObject st = f.optJSONObject("start");
                start = (st == null || st.has("nullValue")) ? null : num(f, "start", 0);
                saveLocal(c);
            }
            synced = true; error = null;
        } catch (Exception e) {
            error = "Sin conexión";
        } finally {
            if (h != null) h.disconnect();
        }
    }

    public static void fetch(Context c, Runnable after) {
        EXEC.execute(() -> { fetchNow(c); if (after != null) after.run(); });
    }

    static JSONObject intV(long v) throws Exception { return new JSONObject().put("integerValue", String.valueOf(v)); }

    public static void push(Context c) {
        if (!configured()) return;
        final String body;
        try {
            JSONObject f = new JSONObject();
            synchronized (Store.class) {
                f.put("name", new JSONObject().put("stringValue", name));
                f.put("mins", intV(mins));
                f.put("day", new JSONObject().put("stringValue", day));
                f.put("used", intV(used));
                f.put("bonus", intV(bonus));
                f.put("start", start == null ? new JSONObject().put("nullValue", JSONObject.NULL) : intV(start));
            }
            body = new JSONObject().put("fields", f).toString();
        } catch (Exception e) { return; }
        EXEC.execute(() -> {
            HttpURLConnection h = null;
            try {
                h = (HttpURLConnection) new URL(docUrl()).openConnection();
                h.setConnectTimeout(8000); h.setReadTimeout(8000);
                h.setRequestMethod("POST");
                h.setRequestProperty("X-HTTP-Method-Override", "PATCH");
                h.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                h.setDoOutput(true);
                try (OutputStream o = h.getOutputStream()) { o.write(body.getBytes(StandardCharsets.UTF_8)); }
                int rc = h.getResponseCode();
                error = rc == 200 ? null : "Error al guardar " + rc;
            } catch (Exception e) {
                error = "Sin conexión";
            } finally {
                if (h != null) h.disconnect();
            }
        });
    }

    static String read(InputStream in) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[4096]; int n;
        while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        in.close();
        return b.toString("UTF-8");
    }
}
