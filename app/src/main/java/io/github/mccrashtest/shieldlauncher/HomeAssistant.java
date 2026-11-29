package io.github.mccrashtest.shieldlauncher;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Talks to Home Assistant's REST API on the local network. */
final class HomeAssistant {

    static final class Entity {
        final String id;
        final String domain;
        final String name;
        final String state;

        Entity(String id, String name, String state) {
            this.id = id;
            this.domain = id.substring(0, id.indexOf('.'));
            this.name = name;
            this.state = state;
        }

        boolean isScene() {
            return domain.equals("scene") || domain.equals("script");
        }

        boolean isOn() {
            return state.equals("on") || state.equals("open") || state.equals("opening")
                    || state.equals("playing") || state.equals("home");
        }

        String stateLabel() {
            switch (state) {
                case "on": return "On";
                case "off": return "Off";
                case "open": return "Open";
                case "closed": return "Closed";
                case "unavailable": return "Unavailable";
                default:
                    return state.isEmpty() ? "" : state.substring(0, 1).toUpperCase(Locale.ROOT) + state.substring(1);
            }
        }
    }

    interface Callback<T> {
        void done(T result, String error);
    }

    private static final List<String> TOGGLE_DOMAINS =
            Arrays.asList("light", "switch", "fan", "cover", "input_boolean");

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    private String base = "";
    private String token = "";
    private List<String> wanted = Collections.emptyList();

    void configure(String url, String token, String entities) {
        String b = url == null ? "" : url.trim();
        while (b.endsWith("/")) b = b.substring(0, b.length() - 1);
        this.base = b;
        this.token = token == null ? "" : token.trim();
        List<String> w = new ArrayList<>();
        if (entities != null) {
            for (String e : entities.split("[,\\s]+")) {
                if (e.contains(".")) w.add(e.trim());
            }
        }
        this.wanted = w;
    }

    boolean configured() {
        return !base.isEmpty() && !token.isEmpty();
    }

    /** Loads the entities to show: the configured list, or every scene and switchable device. */
    void load(Callback<List<Entity>> cb) {
        final String b = base, t = token;
        final List<String> w = wanted;
        worker.execute(() -> {
            try {
                JSONArray arr = new JSONArray(request(b, t, "GET", "/api/states", null));
                Map<String, Entity> byId = new LinkedHashMap<>();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    String id = o.getString("entity_id");
                    JSONObject attrs = o.optJSONObject("attributes");
                    String name = attrs != null ? attrs.optString("friendly_name", id) : id;
                    byId.put(id, new Entity(id, name, o.optString("state", "")));
                }
                List<Entity> out = new ArrayList<>();
                if (!w.isEmpty()) {
                    for (String id : w) if (byId.containsKey(id)) out.add(byId.get(id));
                } else {
                    List<Entity> scenes = new ArrayList<>();
                    List<Entity> devices = new ArrayList<>();
                    for (Entity e : byId.values()) {
                        if (e.isScene()) scenes.add(e);
                        else if (TOGGLE_DOMAINS.contains(e.domain) && !e.state.equals("unavailable")) devices.add(e);
                    }
                    Collections.sort(scenes, (x, y) -> x.name.compareToIgnoreCase(y.name));
                    Collections.sort(devices, (x, y) -> x.name.compareToIgnoreCase(y.name));
                    out.addAll(scenes.subList(0, Math.min(8, scenes.size())));
                    out.addAll(devices.subList(0, Math.min(24, devices.size())));
                }
                main.post(() -> cb.done(out, null));
            } catch (Exception e) {
                String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                main.post(() -> cb.done(null, msg));
            }
        });
    }

    /** Runs a scene or script, or toggles a device. */
    void activate(Entity e, Callback<Void> cb) {
        String path;
        if (e.isScene()) path = "/api/services/" + e.domain + "/turn_on";
        else if (e.domain.equals("cover")) path = "/api/services/cover/toggle";
        else path = "/api/services/homeassistant/toggle";
        final String b = base, t = token;
        worker.execute(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("entity_id", e.id);
                request(b, t, "POST", path, body.toString());
                main.post(() -> cb.done(null, null));
            } catch (Exception ex) {
                String msg = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
                main.post(() -> cb.done(null, msg));
            }
        });
    }

    private static String request(String base, String token, String method, String path, String body) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(base + path).openConnection();
        try {
            c.setRequestMethod(method);
            c.setConnectTimeout(5000);
            c.setReadTimeout(8000);
            c.setRequestProperty("Authorization", "Bearer " + token);
            c.setRequestProperty("Content-Type", "application/json");
            if (body != null) {
                c.setDoOutput(true);
                try (OutputStream os = c.getOutputStream()) {
                    os.write(body.getBytes(StandardCharsets.UTF_8));
                }
            }
            int code = c.getResponseCode();
            if (code == 401) throw new Exception("Home Assistant refused the access token (401)");
            if (code >= 400) throw new Exception("Home Assistant answered " + code);
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                return out.toString("UTF-8");
            }
        } finally {
            c.disconnect();
        }
    }
}
