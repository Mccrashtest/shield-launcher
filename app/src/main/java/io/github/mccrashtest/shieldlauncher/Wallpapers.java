package io.github.mccrashtest.shieldlauncher;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Built-in wallpapers, and downloading the user's own pictures. */
final class Wallpapers {

    static final String[] BUILT_IN = {"Sunset", "Night", "Midnight", "Forest", "Dusk", "Ember"};
    /** The first built-ins are photos bundled with the app; the rest are colour gradients. */
    private static final String[] PHOTOS = {"wp_sunset", "wp_night"};
    private static final int[][] COLOURS = {
            {0xFF1A2C47, 0xFF0B1220, 0xFF05070A},
            {0xFF1B3D31, 0xFF0B1A14, 0xFF050807},
            {0xFF3B1E45, 0xFF170C1E, 0xFF0A0610},
            {0xFF4A2A14, 0xFF1C1009, 0xFF0A0705},
    };

    /** Entries in the rotation: "builtin:<n>" or a picture address. */
    static List<String> pool(String builtInCsv, String urls) {
        List<String> out = new ArrayList<>();
        if (builtInCsv != null) {
            for (String s : builtInCsv.split(",")) {
                try {
                    int i = Integer.parseInt(s.trim());
                    if (i >= 0 && i < BUILT_IN.length) out.add("builtin:" + i);
                } catch (NumberFormatException ignored) {
                }
            }
        }
        if (urls != null) {
            for (String u : urls.split("[,\\s]+")) {
                if (u.startsWith("http://") || u.startsWith("https://")) out.add(u);
            }
        }
        return out;
    }

    static boolean isPhoto(int i) {
        return i < PHOTOS.length;
    }

    static Drawable builtIn(Context c, int i) {
        if (isPhoto(i)) {
            int id = c.getResources().getIdentifier(PHOTOS[i], "drawable", c.getPackageName());
            return c.getDrawable(id);
        }
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, COLOURS[i - PHOTOS.length]);
        g.setGradientType(GradientDrawable.LINEAR_GRADIENT);
        return g;
    }

    interface Loaded {
        void done(Bitmap bitmap, String error);
    }

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final LruCache<String, Bitmap> cache = new LruCache<>(3);

    void load(String url, int maxW, int maxH, Loaded cb) {
        load(null, url, maxW, maxH, cb);
    }

    /** Loads a picture from a web address, or from a content:// or file address via {@code cr}. */
    void load(ContentResolver cr, String url, int maxW, int maxH, Loaded cb) {
        Bitmap cached = cache.get(url);
        if (cached != null) { cb.done(cached, null); return; }
        worker.execute(() -> {
            try {
                byte[] data;
                if (url.startsWith("http://") || url.startsWith("https://") || cr == null) {
                    data = download(url);
                } else {
                    try (InputStream in = cr.openInputStream(Uri.parse(url))) {
                        if (in == null) throw new Exception("no picture at " + url);
                        data = readAll(in);
                    }
                }
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(data, 0, data.length, o);
                if (o.outWidth <= 0) throw new Exception("not a picture");
                int sample = 1;
                while (o.outWidth / (sample * 2) >= maxW && o.outHeight / (sample * 2) >= maxH) sample *= 2;
                BitmapFactory.Options d = new BitmapFactory.Options();
                d.inSampleSize = sample;
                Bitmap b = BitmapFactory.decodeByteArray(data, 0, data.length, d);
                if (b == null) throw new Exception("not a picture");
                cache.put(url, b);
                main.post(() -> cb.done(b, null));
            } catch (Exception e) {
                String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                main.post(() -> cb.done(null, msg));
            }
        });
    }

    private static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
            if (out.size() > 25 * 1024 * 1024) throw new Exception("picture is larger than 25 MB");
        }
        return out.toByteArray();
    }

    private static byte[] download(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setConnectTimeout(5000);
            c.setReadTimeout(15000);
            int code = c.getResponseCode();
            if (code >= 400) throw new Exception("the server answered " + code);
            try (InputStream in = c.getInputStream()) {
                return readAll(in);
            }
        } finally {
            c.disconnect();
        }
    }
}
