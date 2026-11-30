package io.github.mccrashtest.shieldlauncher;

import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Finds the installed apps and matches them to the favourites list. */
final class Apps {

    static final class App {
        final String name;
        final String pkg;
        final Intent launch;
        final Drawable banner;
        final Drawable icon;
        final int category;

        App(String name, String pkg, Intent launch, Drawable banner, Drawable icon, int category) {
            this.name = name;
            this.pkg = pkg;
            this.launch = launch;
            this.banner = banner;
            this.icon = icon;
            this.category = category;
        }

        boolean installed() {
            return launch != null;
        }
    }

    /**
     * The favourites, in order: display name, known package names, and app labels to fall back on
     * when the package name differs (for example after an app is renamed).
     */
    private static final String[][] FAVOURITES = {
            {"Apple TV", "com.apple.atve.androidtv.appletv", "apple tv"},
            {"HBO Max", "com.wbd.hbomax|com.wbd.stream|com.hbo.hbonow|com.hbo.max.android.tv", "hbo max|max|hbo"},
            {"YouTube", "com.google.android.youtube.tv|com.google.android.youtube.googletv", "youtube"},
            {"Twitch", "tv.twitch.android.app|tv.twitch.android.viewer", "twitch"},
            {"Ziggo", "com.lgi.ziggotv|nl.ziggo.android.tv|com.lgi.orionandroid", "ziggo go|ziggo"},
            {"Spotify", "com.spotify.tv.android|com.spotify.music", "spotify"},
            {"Prime Video", "com.amazon.amazonvideo.livingroom", "prime video|amazon prime video"},
            {"Disney+", "com.disney.disneyplus", "disney+|disney plus"},
            {"Netflix", "com.netflix.ninja", "netflix"},
            {"VLC", "org.videolan.vlc", "vlc"},
    };

    private final PackageManager pm;
    private final String self;
    private final List<App> all = new ArrayList<>();
    private final List<App> favourites = new ArrayList<>();

    Apps(PackageManager pm, String selfPackage) {
        this.pm = pm;
        this.self = selfPackage;
    }

    void reload() {
        all.clear();
        favourites.clear();
        Map<String, App> byPkg = new LinkedHashMap<>();
        collect(byPkg, Intent.CATEGORY_LEANBACK_LAUNCHER);
        collect(byPkg, Intent.CATEGORY_LAUNCHER);
        all.addAll(byPkg.values());
        Collections.sort(all, (a, b) -> a.name.compareToIgnoreCase(b.name));

        for (String[] f : FAVOURITES) {
            App found = null;
            for (String p : f[1].split("\\|")) {
                if (byPkg.containsKey(p)) { found = byPkg.get(p); break; }
            }
            if (found == null) found = byLabel(f[2], true);
            if (found == null) found = byLabel(f[2], false);
            if (found != null) {
                favourites.add(new App(f[0], found.pkg, found.launch, found.banner, found.icon, found.category));
            } else {
                String firstPkg = f[1].split("\\|")[0];
                favourites.add(new App(f[0], firstPkg, null, null, null, ApplicationInfo.CATEGORY_UNDEFINED));
            }
        }
    }

    private void collect(Map<String, App> into, String category) {
        Intent q = new Intent(Intent.ACTION_MAIN).addCategory(category);
        for (ResolveInfo ri : pm.queryIntentActivities(q, 0)) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(self) || into.containsKey(pkg)) continue;
            Intent launch = new Intent(Intent.ACTION_MAIN)
                    .addCategory(category)
                    .setClassName(pkg, ri.activityInfo.name)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            Drawable banner = ri.activityInfo.loadBanner(pm);
            if (banner == null) banner = ri.activityInfo.applicationInfo.loadBanner(pm);
            into.put(pkg, new App(String.valueOf(ri.loadLabel(pm)), pkg, launch, banner,
                    ri.loadIcon(pm), ri.activityInfo.applicationInfo.category));
        }
    }

    private App byLabel(String labels, boolean exact) {
        for (String l : labels.split("\\|")) {
            for (App a : all) {
                String name = a.name.toLowerCase(Locale.ROOT);
                if (exact ? name.equals(l) : (l.length() > 3 && name.contains(l))) return a;
            }
        }
        return null;
    }

    List<App> favourites() {
        return favourites;
    }

    List<App> all() {
        return all;
    }

    /** Matching favourites (music or not), followed by other installed apps in that category. */
    List<App> section(int category, boolean musicSection) {
        List<App> out = new ArrayList<>();
        List<String> seen = new ArrayList<>();
        for (App a : favourites) {
            boolean isMusic = a.name.equals("Spotify");
            if (musicSection == isMusic) { out.add(a); seen.add(a.pkg); }
        }
        for (App a : all) {
            if (a.category == category && !seen.contains(a.pkg)) out.add(a);
        }
        return out;
    }

    List<App> byCategory(int category) {
        List<App> out = new ArrayList<>();
        for (App a : all) if (a.category == category) out.add(a);
        return out;
    }
}
