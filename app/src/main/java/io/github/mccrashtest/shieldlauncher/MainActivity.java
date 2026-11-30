package io.github.mccrashtest.shieldlauncher;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** The home screen: a category sidebar on the left and the selected section on the right. */
public class MainActivity extends Activity {

    private static final String[] SECTIONS =
            {"Home", "3D House", "HA Dashboard", "Movies & shows", "Music", "Settings"};
    private static final int HOME = 0, DASH_3D = 1, DASH_HA = 2, MOVIES = 3, MUSIC = 4, SETTINGS = 5;
    private static final int PERMISSION_REQUEST = 7;

    private static final String[] DASH_KEYS = {"dash_3d", "dash_ha"};
    private static final String[] DASH_DEFAULTS = {
            "http://192.168.178.134/3d-house/0",
            "http://192.168.178.134/dashboard-huis",
    };

    private static final String[] ROTATE_LABELS = {"Off", "5 min", "15 min", "1 hour"};
    private static final int[] ROTATE_MINUTES = {0, 5, 15, 60};
    private static final String[] TINT_LABELS = {"Light", "Medium", "Dark"};
    private static final float[] TINT_ALPHA = {0.30f, 0.50f, 0.70f};

    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Wallpapers wallpapers = new Wallpapers();
    private Apps apps;
    private SharedPreferences prefs;

    private TextView[] nav;
    private TextView heading;
    private TextView headingHint;
    private FrameLayout content;
    private int current = HOME;
    private View firstTile;

    private final Wallpapers posters = new Wallpapers();

    private final WebView[] dashViews = new WebView[2];
    private final boolean[] dashFailed = new boolean[2];

    private ImageView wall;
    private View tint;
    private List<String> wallPool = new ArrayList<>();
    private int wallIndex;
    private final Runnable rotateWall = () -> {
        if (wallPool.size() > 1) {
            wallIndex = (wallIndex + 1) % wallPool.size();
            showWallpaper();
        }
        scheduleRotate();
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().setBackgroundColor(Ui.BG);
        prefs = getSharedPreferences("settings", MODE_PRIVATE);
        apps = new Apps(getPackageManager(), getPackageName());
        setContentView(buildRoot());
        applyWallpaperSettings();
        if (!WatchNext.permitted(this)) {
            // Works only if Android lets apps ask for it; otherwise it's granted once via adb.
            requestPermissions(new String[]{WatchNext.PERMISSION}, PERMISSION_REQUEST);
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code == PERMISSION_REQUEST && current == HOME) showSection(HOME, false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        for (WebView w : dashViews) if (w != null) w.onResume();
        apps.reload();
        showSection(current, true);
        scheduleRotate();
    }

    @Override
    protected void onPause() {
        super.onPause();
        for (WebView w : dashViews) if (w != null) w.onPause();
        handler.removeCallbacks(rotateWall);
        CookieManager.getInstance().flush();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        current = HOME; // Home button pressed while we were already open.
    }

    @Override
    public void onBackPressed() {
        int d = dashIndex(current);
        if (d >= 0 && dashViews[d] != null && dashViews[d].hasFocus()) {
            // Back first closes pop-ups on the dashboard, then returns to the menu.
            if (dashViews[d].canGoBack()) dashViews[d].goBack();
            else nav[current].requestFocus();
            return;
        }
        if (current != HOME) showSection(HOME, true);
        // On Home, Back does nothing: this is the home screen.
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    private static int dashIndex(int section) {
        return section == DASH_3D ? 0 : section == DASH_HA ? 1 : -1;
    }

    // ---------------------------------------------------------------- layout

    private View buildRoot() {
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(Ui.BG);

        wall = new ImageView(this);
        wall.setScaleType(ImageView.ScaleType.CENTER_CROP);
        frame.addView(wall, new FrameLayout.LayoutParams(MATCH, MATCH));
        tint = new View(this);
        tint.setBackgroundColor(Color.BLACK);
        frame.addView(tint, new FrameLayout.LayoutParams(MATCH, MATCH));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        Ui.noClip(root);

        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        side.setBackgroundColor(Ui.PANEL);
        side.setPadding(dp(15), dp(30), dp(15), dp(30));
        TextView title = Ui.text(this, "Martin & David's House", 17, Ui.TEXT, true);
        title.setPadding(dp(12), 0, dp(12), dp(21));
        side.addView(title);
        nav = new TextView[SECTIONS.length];
        for (int i = 0; i < SECTIONS.length; i++) {
            final int idx = i;
            TextView t = Ui.text(this, SECTIONS[i], 14, Ui.SUBTLE, true);
            t.setGravity(Gravity.CENTER_VERTICAL);
            t.setPadding(dp(12), 0, dp(12), 0);
            t.setFocusable(true);
            t.setClickable(true);
            t.setOnFocusChangeListener((v, has) -> {
                if (has && current != idx) showSection(idx, false);
                else styleNav();
            });
            t.setOnClickListener(v -> {
                if (current != idx) showSection(idx, false);
                focusContent();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, dp(39));
            lp.bottomMargin = dp(4);
            side.addView(t, lp);
            nav[i] = t;
        }
        root.addView(side, new LinearLayout.LayoutParams(dp(195), MATCH));

        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        main.setPadding(dp(42), dp(30), dp(42), dp(20));
        Ui.noClip(main);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        heading = Ui.text(this, "", 27, Ui.TEXT, true);
        header.addView(heading, new LinearLayout.LayoutParams(WRAP, WRAP));
        headingHint = Ui.text(this, "Back returns to the menu", 12, Ui.SUBTLE, false);
        headingHint.setPadding(dp(18), 0, 0, 0);
        header.addView(headingHint, new LinearLayout.LayoutParams(0, WRAP, 1f));
        TextClock clock = new TextClock(this);
        clock.setFormat24Hour("EEEE dd/MM/yyyy  HH:mm");
        clock.setFormat12Hour("EEEE dd/MM/yyyy  HH:mm");
        clock.setTextColor(Ui.TEXT);
        clock.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        clock.setTypeface(Ui.MEDIUM);
        header.addView(clock);
        main.addView(header, new LinearLayout.LayoutParams(MATCH, WRAP));

        content = new FrameLayout(this);
        Ui.noClip(content);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(MATCH, 0, 1f);
        clp.topMargin = dp(14);
        main.addView(content, clp);
        root.addView(main, new LinearLayout.LayoutParams(0, MATCH, 1f));

        frame.addView(root, new FrameLayout.LayoutParams(MATCH, MATCH));
        return frame;
    }

    private void styleNav() {
        for (int i = 0; i < nav.length; i++) {
            TextView t = nav[i];
            if (i == current) {
                t.setBackground(Ui.rounded(this, Ui.TEXT, 9, 0));
                t.setTextColor(Ui.BG);
            } else {
                android.graphics.drawable.StateListDrawable s = new android.graphics.drawable.StateListDrawable();
                s.addState(new int[]{android.R.attr.state_focused}, Ui.rounded(this, Ui.LINE, 9, 0));
                s.addState(new int[]{}, new android.graphics.drawable.ColorDrawable(0));
                t.setBackground(s);
                t.setTextColor(Ui.SUBTLE);
            }
        }
    }

    private void showSection(int section, boolean focusInside) {
        current = section;
        heading.setText(SECTIONS[section]);
        headingHint.setVisibility(dashIndex(section) >= 0 ? View.VISIBLE : View.INVISIBLE);
        styleNav();
        content.removeAllViews();
        firstTile = null;
        View v;
        switch (section) {
            case DASH_3D: v = dashboard(0); break;
            case DASH_HA: v = dashboard(1); break;
            case MOVIES: v = appsGrid(apps.section(ApplicationInfo.CATEGORY_VIDEO, false), ""); break;
            case MUSIC: v = appsGrid(apps.section(ApplicationInfo.CATEGORY_AUDIO, true), ""); break;
            case SETTINGS: v = buildSettings(); break;
            default: v = buildHome(); break;
        }
        content.addView(v, new FrameLayout.LayoutParams(MATCH, MATCH));
        if (focusInside) focusContent();
    }

    private void focusContent() {
        content.post(() -> {
            if (firstTile != null) { firstTile.requestFocus(); return; }
            ArrayList<View> f = content.getFocusables(View.FOCUS_DOWN);
            if (!f.isEmpty()) f.get(0).requestFocus();
        });
    }

    private ScrollView scroll(View child) {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipChildren(true); // keep scrolled content from drawing over the header
        sv.addView(child, new FrameLayout.LayoutParams(MATCH, WRAP));
        return sv;
    }

    private LinearLayout column() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, dp(4), 0, dp(12));
        Ui.noClip(col);
        return col;
    }

    // ---------------------------------------------------------------- apps

    private View buildHome() {
        LinearLayout col = column();

        // Continue watching: the last two shows from Android TV's Play Next list.
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Ui.noClip(row);
        WatchNext.Result watch = WatchNext.load(this, 2);
        if (watch.shows.isEmpty()) {
            row.addView(watchMessage(watch.problem), new LinearLayout.LayoutParams(0, MATCH, 1f));
        } else {
            for (int i = 0; i < watch.shows.size(); i++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, MATCH, 1f);
                if (i > 0) lp.leftMargin = dp(14);
                row.addView(showCard(watch.shows.get(i)), lp);
            }
            if (watch.shows.size() == 1) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, MATCH, 1f);
                lp.leftMargin = dp(14);
                row.addView(new View(this), lp);
            }
        }
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(MATCH, dp(144));
        rlp.setMargins(dp(7), dp(4), dp(7), dp(10));
        col.addView(row, rlp);

        GridLayout grid = Ui.grid(this, 5);
        for (Apps.App a : apps.favourites()) {
            View tile = appTile(a);
            grid.addView(tile, Ui.cell(this, dp(70), 7));
            if (firstTile == null) firstTile = tile;
        }
        col.addView(grid, new LinearLayout.LayoutParams(MATCH, WRAP));
        return scroll(col);
    }

    /** One show you're in the middle of: its picture, title and episode. OK opens it in its app. */
    private View showCard(WatchNext.Show s) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(16), dp(16), dp(18), dp(16));
        card.setBackground(Ui.rounded(this, Ui.CARD, 15, Ui.LINE));
        card.setForeground(Ui.focusRing(this, 15));
        card.setFocusable(true);
        card.setClickable(true);
        card.setContentDescription(s.title + " " + s.subtitle);
        Ui.zoomOnFocus(card, 1.03f);

        ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        img.setBackground(Ui.rounded(this, Ui.BG, 10, Ui.LINE));
        img.setClipToOutline(true);
        Apps.App app = appFor(s.pkg);
        if (app != null) img.setImageDrawable(app.banner != null ? app.banner : app.icon);
        if (s.image != null) {
            posters.load(getContentResolver(), s.image, dp(160), dp(112), (bmp, err) -> {
                if (bmp != null) img.setImageBitmap(bmp);
            });
        }
        card.addView(img, new LinearLayout.LayoutParams(dp(150), dp(100)));

        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        TextView kicker = Ui.text(this, "CONTINUE WATCHING", 10, Ui.SUBTLE, true);
        kicker.setLetterSpacing(0.08f);
        words.addView(kicker);
        TextView title = Ui.text(this, s.title, 18, Ui.TEXT, true);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        words.addView(title);
        if (!s.subtitle.isEmpty()) {
            TextView sub = Ui.text(this, s.subtitle, 12, Ui.SUBTLE, false);
            sub.setMaxLines(1);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            words.addView(sub);
        }
        if (app != null) words.addView(Ui.text(this, app.name, 11, Ui.MUTED, false));
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        wlp.leftMargin = dp(16);
        card.addView(words, wlp);

        card.setOnClickListener(v -> openShow(s, app));
        return card;
    }

    private void openShow(WatchNext.Show s, Apps.App app) {
        if (s.intent != null) {
            try {
                startActivity(new Intent(s.intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            } catch (Exception ignored) {
                // Fall back to opening the app itself.
            }
        }
        if (app != null) launch(app);
        else toast("Couldn't open " + s.title);
    }

    private Apps.App appFor(String pkg) {
        if (pkg == null || pkg.isEmpty()) return null;
        for (Apps.App a : apps.all()) if (a.pkg.equals(pkg)) return a;
        return null;
    }

    /** Shown instead of the shows when the list can't be read or is empty, saying why. */
    private View watchMessage(String problem) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(dp(21), dp(14), dp(21), dp(14));
        box.setBackground(Ui.rounded(this, Ui.CARD, 15, Ui.LINE));
        TextView kicker = Ui.text(this, "CONTINUE WATCHING", 10, Ui.SUBTLE, true);
        kicker.setLetterSpacing(0.08f);
        box.addView(kicker);
        String head;
        String body;
        if ("permission".equals(problem)) {
            head = "Needs a one-time permission";
            body = "In Termux, run:  adb -s localhost:5555 shell pm grant " + getPackageName()
                    + " " + WatchNext.PERMISSION;
        } else if ("empty".equals(problem)) {
            head = "Nothing to continue yet";
            body = "Shows appear here when an app (HBO Max, Netflix, Disney+…) adds them to "
                    + "Android TV's Play Next list. Not every app does.";
        } else {
            head = "Can't show your shows";
            body = problem == null ? "" : problem;
        }
        TextView h = Ui.text(this, head, 18, Ui.TEXT, true);
        h.setPadding(0, dp(4), 0, dp(4));
        box.addView(h);
        TextView b = Ui.text(this, body, 12, Ui.SUBTLE, false);
        b.setTextIsSelectable(false);
        box.addView(b);
        return box;
    }

    private View appsGrid(List<Apps.App> list, String emptyMessage) {
        LinearLayout col = column();
        if (list.isEmpty()) {
            col.addView(Ui.text(this, emptyMessage, 16, Ui.SUBTLE, false));
            return scroll(col);
        }
        GridLayout grid = Ui.grid(this, 5);
        for (Apps.App a : list) {
            View tile = appTile(a);
            grid.addView(tile, Ui.cell(this, dp(70), 7));
            if (firstTile == null) firstTile = tile;
        }
        col.addView(grid, new LinearLayout.LayoutParams(MATCH, WRAP));
        return scroll(col);
    }

    /** One app button: the app's own TV banner (its full logo), or its icon and name if it has none. */
    private View appTile(Apps.App a) {
        FrameLayout tile = new FrameLayout(this);
        tile.setBackground(Ui.rounded(this, Ui.CARD, 10, a.banner != null ? 0 : Ui.LINE));
        tile.setClipToOutline(true);
        tile.setForeground(Ui.focusRing(this, 10));
        tile.setFocusable(true);
        tile.setClickable(true);
        tile.setContentDescription(a.name);

        if (a.banner != null) {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(a.banner);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            tile.addView(iv, new FrameLayout.LayoutParams(MATCH, MATCH));
        } else {
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER);
            box.setPadding(dp(6), dp(4), dp(6), dp(4));
            if (a.icon != null) {
                ImageView iv = new ImageView(this);
                iv.setImageDrawable(a.icon);
                box.addView(iv, new LinearLayout.LayoutParams(dp(28), dp(28)));
            }
            TextView name = Ui.text(this, a.name, 12, a.installed() ? Ui.TEXT : Ui.MUTED, true);
            name.setGravity(Gravity.CENTER);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            box.addView(name);
            if (!a.installed()) box.addView(Ui.text(this, "Not installed", 10, Ui.MUTED, false));
            tile.addView(box, new FrameLayout.LayoutParams(MATCH, MATCH));
        }

        tile.setOnFocusChangeListener((v, has) -> {
            v.animate().scaleX(has ? 1.08f : 1f).scaleY(has ? 1.08f : 1f)
                    .translationZ(has ? 8f : 0f).setDuration(140).start();
        });
        tile.setOnClickListener(v -> launch(a));
        return tile;
    }

    private void launch(Apps.App a) {
        if (a == null) return;
        try {
            if (a.installed()) {
                startActivity(a.launch);
            } else {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + a.pkg))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
        } catch (Exception e) {
            toast(a.installed() ? "Couldn't open " + a.name : "Install " + a.name + " from the Play Store");
        }
    }

    // ---------------------------------------------------------------- Home Assistant dashboards

    private String dashUrl(int d) {
        String u = prefs.getString(DASH_KEYS[d], DASH_DEFAULTS[d]);
        return u.isEmpty() ? DASH_DEFAULTS[d] : u;
    }

    /** The dashboard's web page. It is kept between visits so it doesn't reload or log out. */
    @SuppressLint("SetJavaScriptEnabled")
    private View dashboard(int d) {
        WebView w = dashViews[d];
        if (w == null) {
            w = new WebView(this);
            WebSettings s = w.getSettings();
            s.setJavaScriptEnabled(true);
            s.setDomStorageEnabled(true);
            s.setDatabaseEnabled(true);
            s.setMediaPlaybackRequiresUserGesture(false);
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
            CookieManager.getInstance().setAcceptCookie(true);
            w.setBackgroundColor(Ui.BG);
            w.setFocusable(true);
            w.setWebViewClient(new WebViewClient() {
                @Override
                public void onReceivedError(WebView view, WebResourceRequest req, WebResourceError err) {
                    if (!req.isForMainFrame()) return;
                    dashFailed[d] = true;
                    String html = "<html><body style=\"background:#0B0D10;color:#EEF1F4;font-family:sans-serif;"
                            + "padding:40px\"><h2>Can't reach Home Assistant</h2><p>" + TextUtils.htmlEncode(dashUrl(d))
                            + "</p><p>Error: " + TextUtils.htmlEncode(String.valueOf(err.getDescription()))
                            + " (" + err.getErrorCode() + ")</p>"
                            + "<p style=\"color:#C3CBD5\">Check that Home Assistant is running, or change the "
                            + "address in Settings. Open this section again to retry.</p></body></html>";
                    view.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null);
                }
            });
            w.loadUrl(dashUrl(d));
            dashViews[d] = w;
        } else if (dashFailed[d]) {
            dashFailed[d] = false;
            w.loadUrl(dashUrl(d));
        }
        if (w.getParent() instanceof ViewGroup) ((ViewGroup) w.getParent()).removeView(w);

        FrameLayout box = new FrameLayout(this);
        box.setBackground(Ui.rounded(this, Ui.BG, 14, Ui.LINE));
        box.setClipToOutline(true);
        box.addView(w, new FrameLayout.LayoutParams(MATCH, MATCH));
        return box;
    }

    private void resetDashboard(int d) {
        WebView w = dashViews[d];
        if (w == null) return;
        if (w.getParent() instanceof ViewGroup) ((ViewGroup) w.getParent()).removeView(w);
        w.destroy();
        dashViews[d] = null;
        dashFailed[d] = false;
    }

    // ---------------------------------------------------------------- wallpaper

    private void applyWallpaperSettings() {
        wallPool = Wallpapers.pool(prefs.getString("wp_builtin", "0"), prefs.getString("wp_urls", ""));
        if (wallIndex >= wallPool.size()) wallIndex = 0;
        tint.setAlpha(TINT_ALPHA[prefs.getInt("wp_tint", 1)]);
        showWallpaper();
        scheduleRotate();
    }

    private void scheduleRotate() {
        handler.removeCallbacks(rotateWall);
        int minutes = ROTATE_MINUTES[prefs.getInt("wp_rotate", 0)];
        if (minutes > 0 && wallPool.size() > 1) handler.postDelayed(rotateWall, minutes * 60_000L);
    }

    private void showWallpaper() {
        if (wallPool.isEmpty()) {
            fadeWall(() -> { wall.setImageDrawable(null); wall.setBackgroundColor(Ui.BG); });
            return;
        }
        String entry = wallPool.get(wallIndex);
        if (entry.startsWith("builtin:")) {
            int i = Integer.parseInt(entry.substring(8));
            fadeWall(() -> { wall.setImageDrawable(null); wall.setBackground(Wallpapers.builtIn(i)); });
            return;
        }
        int w = getResources().getDisplayMetrics().widthPixels;
        int h = getResources().getDisplayMetrics().heightPixels;
        wallpapers.load(entry, w, h, (bitmap, err) -> {
            if (bitmap != null) {
                fadeWall(() -> { wall.setBackgroundColor(Ui.BG); wall.setImageBitmap(bitmap); });
            } else if (wallPool.size() == 1) {
                // The only picture can't be loaded: fall back to a built-in wallpaper.
                fadeWall(() -> { wall.setImageDrawable(null); wall.setBackground(Wallpapers.builtIn(0)); });
            }
        });
    }

    private void fadeWall(Runnable change) {
        wall.animate().cancel();
        wall.animate().alpha(0f).setDuration(250).withEndAction(() -> {
            change.run();
            wall.animate().alpha(1f).setDuration(500).start();
        }).start();
    }

    // ---------------------------------------------------------------- settings

    private View buildSettings() {
        LinearLayout col = column();
        col.setPadding(dp(7), dp(4), dp(7), dp(12));

        // Dashboards
        col.addView(sectionTitle("Home Assistant dashboards", 0));
        col.addView(label("3D House address"));
        EditText dash3d = field("http://…", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        dash3d.setText(dashUrl(0));
        col.addView(dash3d, fieldParams());
        col.addView(label("HA Dashboard address"));
        EditText dashHa = field("http://…", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        dashHa.setText(dashUrl(1));
        col.addView(dashHa, fieldParams());
        TextView dashStatus = Ui.text(this, "", 13, Ui.SUBTLE, false);
        TextView saveDash = pill("Save addresses");
        saveDash.setOnClickListener(v -> {
            EditText[] fields = {dash3d, dashHa};
            SharedPreferences.Editor ed = prefs.edit();
            for (int d = 0; d < 2; d++) {
                String u = fields[d].getText().toString().trim();
                if (!u.equals(dashUrl(d))) resetDashboard(d);
                ed.putString(DASH_KEYS[d], u);
            }
            ed.apply();
            dashStatus.setText("Saved. The dashboards load the new addresses next time you open them.");
        });
        col.addView(saveDash, pillParams(0));
        col.addView(dashStatus);

        // Wallpaper
        col.addView(sectionTitle("Wallpaper", 24));
        col.addView(label("Built-in wallpapers (choose one or more)"));
        LinearLayout builtRow = chipRow();
        List<String> chosen = new ArrayList<>();
        for (String s : prefs.getString("wp_builtin", "0").split(",")) if (!s.trim().isEmpty()) chosen.add(s.trim());
        for (int i = 0; i < Wallpapers.BUILT_IN.length; i++) {
            final String key = String.valueOf(i);
            TextView chip = pill(Wallpapers.BUILT_IN[i]);
            styleChip(chip, chosen.contains(key));
            chip.setOnClickListener(v -> {
                if (chosen.contains(key)) chosen.remove(key); else chosen.add(key);
                styleChip(chip, chosen.contains(key));
                prefs.edit().putString("wp_builtin", TextUtils.join(",", chosen)).apply();
                applyWallpaperSettings();
            });
            builtRow.addView(chip, pillParams(10));
        }
        col.addView(builtRow);

        col.addView(label("Your own pictures: web addresses, separated by commas"));
        EditText urls = field("For example http://192.168.178.134/local/wallpaper.jpg",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        urls.setText(prefs.getString("wp_urls", ""));
        col.addView(urls, fieldParams());
        TextView wpStatus = Ui.text(this, "", 13, Ui.SUBTLE, false);
        TextView saveUrls = pill("Save pictures");
        saveUrls.setOnClickListener(v -> {
            prefs.edit().putString("wp_urls", urls.getText().toString().trim()).apply();
            applyWallpaperSettings();
            List<String> pool = Wallpapers.pool("", prefs.getString("wp_urls", ""));
            if (pool.isEmpty()) { wpStatus.setText("Saved."); return; }
            wpStatus.setText("Saved. Checking the first picture…");
            int w = getResources().getDisplayMetrics().widthPixels;
            int h = getResources().getDisplayMetrics().heightPixels;
            wallpapers.load(pool.get(0), w, h, (b, err) -> wpStatus.setText(err == null
                    ? "Saved. " + pool.size() + (pool.size() == 1 ? " picture" : " pictures") + " added."
                    : "Couldn't load " + pool.get(0) + ": " + err));
        });
        col.addView(saveUrls, pillParams(0));
        col.addView(wpStatus);

        col.addView(label("Change wallpaper every"));
        col.addView(singleChoice(ROTATE_LABELS, "wp_rotate", 0));
        col.addView(label("Darken the wallpaper"));
        col.addView(singleChoice(TINT_LABELS, "wp_tint", 1));

        // System
        col.addView(sectionTitle("Shield", 24));
        TextView system = pill("Android TV settings");
        system.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Exception e) {
                toast("Couldn't open settings");
            }
        });
        col.addView(system, pillParams(0));

        col.addView(sectionTitle("All apps", 24));
        GridLayout grid = Ui.grid(this, 5);
        for (Apps.App a : apps.all()) grid.addView(appTile(a), Ui.cell(this, dp(70), 7));
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(MATCH, WRAP);
        col.addView(grid, glp);
        return scroll(col);
    }

    private TextView sectionTitle(String s, float topDp) {
        TextView t = Ui.text(this, s, 18, Ui.TEXT, true);
        t.setPadding(0, dp(topDp), 0, dp(4));
        return t;
    }

    private TextView label(String s) {
        TextView t = Ui.text(this, s, 12, Ui.SUBTLE, false);
        t.setPadding(0, dp(8), 0, dp(6));
        return t;
    }

    private LinearLayout chipRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(2), 0, dp(2));
        Ui.noClip(row);
        return row;
    }

    /** A row of chips where exactly one is selected; the choice is saved under {@code key}. */
    private LinearLayout singleChoice(String[] labels, String key, int fallback) {
        LinearLayout row = chipRow();
        TextView[] chips = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            chips[i] = pill(labels[i]);
            chips[i].setOnClickListener(v -> {
                prefs.edit().putInt(key, idx).apply();
                for (int j = 0; j < chips.length; j++) styleChip(chips[j], j == idx);
                applyWallpaperSettings();
            });
            row.addView(chips[i], pillParams(10));
        }
        int sel = prefs.getInt(key, fallback);
        for (int j = 0; j < chips.length; j++) styleChip(chips[j], j == sel);
        return row;
    }

    private void styleChip(TextView chip, boolean selected) {
        chip.setBackground(Ui.rounded(this, selected ? Ui.TEXT : Ui.CARD, 21, selected ? Ui.TEXT : Ui.LINE));
        chip.setTextColor(selected ? Ui.BG : Ui.TEXT);
    }

    private EditText field(String hint, int inputType) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(inputType);
        e.setSingleLine(true);
        e.setImeOptions(EditorInfo.IME_ACTION_DONE);
        e.setTextColor(Ui.TEXT);
        e.setHintTextColor(Ui.MUTED);
        e.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        e.setBackground(Ui.rounded(this, Ui.CARD, 10, Ui.LINE));
        e.setForeground(Ui.focusRing(this, 10));
        e.setPadding(dp(14), 0, dp(14), 0);
        return e;
    }

    private LinearLayout.LayoutParams fieldParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, dp(42));
        lp.bottomMargin = dp(6);
        return lp;
    }

    private LinearLayout.LayoutParams pillParams(float rightDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, dp(42));
        lp.rightMargin = dp(rightDp);
        lp.topMargin = dp(4);
        lp.bottomMargin = dp(4);
        return lp;
    }

    private TextView pill(String label) {
        TextView b = Ui.text(this, label, 14, Ui.TEXT, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(20), 0, dp(20), 0);
        b.setBackground(Ui.rounded(this, Ui.CARD, 21, Ui.LINE));
        b.setForeground(Ui.focusRing(this, 21));
        b.setFocusable(true);
        b.setClickable(true);
        Ui.zoomOnFocus(b, 1.05f);
        return b;
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }
}
