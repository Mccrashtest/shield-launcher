package io.github.mccrashtest.shieldlauncher;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.tv.TvContract;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Reads Android TV's "Play Next" list: the shows that streaming apps report as "continue
 * watching", each with a link straight into that show. Whether this works depends on the apps
 * sharing it and on Android letting this launcher read it, so every failure is reported.
 */
final class WatchNext {

    static final String PERMISSION = "com.android.providers.tv.permission.READ_EPG_DATA";

    static final class Show {
        String title = "";
        String subtitle = "";
        String pkg = "";
        String image;
        Intent intent;
        long lastWatched;
    }

    static final class Result {
        final List<Show> shows = new ArrayList<>();
        /** Null when it worked; otherwise "permission", "empty" or an error description. */
        String problem;
    }

    static boolean permitted(Context c) {
        return c.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED;
    }

    static Result load(Context c, int max) {
        Result r = new Result();
        if (!permitted(c)) {
            r.problem = "permission";
            return r;
        }
        List<Show> all = new ArrayList<>();
        try (Cursor cur = c.getContentResolver().query(
                TvContract.WatchNextPrograms.CONTENT_URI, null, null, null, null)) {
            if (cur == null) {
                r.problem = "Android TV's Play Next list isn't available on this device";
                return r;
            }
            while (cur.moveToNext()) {
                if (getInt(cur, TvContract.WatchNextPrograms.COLUMN_BROWSABLE, 1) == 0) continue;
                Show s = new Show();
                s.title = getString(cur, TvContract.WatchNextPrograms.COLUMN_TITLE);
                s.pkg = getString(cur, TvContract.WatchNextPrograms.COLUMN_PACKAGE_NAME);
                s.lastWatched = getLong(cur, TvContract.WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS);
                s.subtitle = subtitle(
                        getString(cur, TvContract.WatchNextPrograms.COLUMN_SEASON_DISPLAY_NUMBER),
                        getString(cur, TvContract.WatchNextPrograms.COLUMN_EPISODE_DISPLAY_NUMBER),
                        getString(cur, TvContract.WatchNextPrograms.COLUMN_EPISODE_TITLE));
                String img = getString(cur, TvContract.WatchNextPrograms.COLUMN_POSTER_ART_URI);
                if (img.isEmpty()) img = getString(cur, TvContract.WatchNextPrograms.COLUMN_THUMBNAIL_URI);
                s.image = img.isEmpty() ? null : img;
                String uri = getString(cur, TvContract.WatchNextPrograms.COLUMN_INTENT_URI);
                if (!uri.isEmpty()) {
                    try {
                        s.intent = Intent.parseUri(uri, Intent.URI_INTENT_SCHEME);
                    } catch (Exception ignored) {
                        s.intent = null;
                    }
                }
                if (!s.title.isEmpty()) all.add(s);
            }
        } catch (SecurityException e) {
            r.problem = "Android doesn't let this launcher read the Play Next list ("
                    + (e.getMessage() == null ? "permission denied" : e.getMessage()) + ")";
            return r;
        } catch (Exception e) {
            r.problem = "Couldn't read the Play Next list: " + e;
            return r;
        }

        Collections.sort(all, (a, b) -> Long.compare(b.lastWatched, a.lastWatched));
        Set<String> seen = new HashSet<>();
        for (Show s : all) {
            if (seen.add(s.pkg + "|" + s.title)) r.shows.add(s);
            if (r.shows.size() >= max) break;
        }
        if (r.shows.isEmpty()) r.problem = "empty";
        return r;
    }

    private static String subtitle(String season, String episode, String episodeTitle) {
        StringBuilder b = new StringBuilder();
        if (!season.isEmpty()) b.append("Season ").append(season);
        if (!episode.isEmpty()) b.append(b.length() > 0 ? " · " : "").append("Episode ").append(episode);
        if (!episodeTitle.isEmpty()) b.append(b.length() > 0 ? " · " : "").append(episodeTitle);
        return b.toString();
    }

    private static String getString(Cursor c, String col) {
        int i = c.getColumnIndex(col);
        if (i < 0 || c.isNull(i)) return "";
        String s = c.getString(i);
        return s == null ? "" : s.trim();
    }

    private static long getLong(Cursor c, String col) {
        int i = c.getColumnIndex(col);
        return i < 0 || c.isNull(i) ? 0 : c.getLong(i);
    }

    private static int getInt(Cursor c, String col, int fallback) {
        int i = c.getColumnIndex(col);
        return i < 0 || c.isNull(i) ? fallback : c.getInt(i);
    }
}
