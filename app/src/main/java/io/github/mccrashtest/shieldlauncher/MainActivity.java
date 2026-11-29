package io.github.mccrashtest.shieldlauncher;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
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
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The home screen: a category sidebar on the left and the selected section on the right. */
public class MainActivity extends Activity {

    private static final String[] SECTIONS =
            {"Home", "Smart home", "Movies & shows", "Music", "Games", "Settings"};
    private static final int HOME = 0, SMART = 1, MOVIES = 2, MUSIC = 3, GAMES = 4, SETTINGS = 5;
    private static final long HA_REFRESH_MS = 10_000;
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final HomeAssistant ha = new HomeAssistant();
    private Apps apps;
    private SharedPreferences prefs;

    private TextView[] nav;
    private TextView heading;
    private FrameLayout content;
    private int current = HOME;
    private View firstTile;

    private ImageView heroBanner;
    private TextView heroName;
    private TextView heroHint;
    private Apps.App heroApp;

    private LinearLayout sceneRow;
    private GridLayout deviceGrid;
    private TextView haStatus;
    private final Map<String, View> haViews = new HashMap<>();
    private final Map<String, HomeAssistant.Entity> haLatest = new HashMap<>();
    private List<String> haShown = new ArrayList<>();
    private final Runnable haRefresh = this::refreshSmartHome;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().setBackgroundColor(Ui.BG);
        prefs = getSharedPreferences("settings", MODE_PRIVATE);
        apps = new Apps(getPackageManager(), getPackageName());
        configureHa();
        setContentView(buildRoot());
    }

    @Override
    protected void onResume() {
        super.onResume();
        apps.reload();
        showSection(current, true);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(haRefresh);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        current = HOME; // Home button pressed while we were already open.
    }

    @Override
    public void onBackPressed() {
        if (current != HOME) showSection(HOME, true);
        // On Home, Back does nothing: this is the home screen.
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    // ---------------------------------------------------------------- layout

    private View buildRoot() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setBackgroundColor(Ui.BG);
        Ui.noClip(root);

        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        side.setBackgroundColor(Ui.PANEL);
        side.setPadding(dp(15), dp(30), dp(15), dp(30));
        TextView title = Ui.text(this, "Living room", 17, Ui.TEXT, true);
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
        header.addView(heading, new LinearLayout.LayoutParams(0, WRAP, 1f));
        TextClock clock = new TextClock(this);
        clock.setFormat24Hour("HH:mm");
        clock.setFormat12Hour("HH:mm");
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
        return root;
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
        handler.removeCallbacks(haRefresh);
        current = section;
        heading.setText(SECTIONS[section]);
        styleNav();
        content.removeAllViews();
        firstTile = null;
        View v;
        switch (section) {
            case SMART: v = buildSmartHome(); break;
            case MOVIES: v = appsGrid(apps.section(ApplicationInfo.CATEGORY_VIDEO, false), ""); break;
            case MUSIC: v = appsGrid(apps.section(ApplicationInfo.CATEGORY_AUDIO, true), ""); break;
            case GAMES: v = appsGrid(apps.byCategory(ApplicationInfo.CATEGORY_GAME), "No games installed yet."); break;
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
        Ui.noClip(sv);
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

        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.HORIZONTAL);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setPadding(dp(21), dp(18), dp(24), dp(18));
        hero.setBackground(Ui.rounded(this, Ui.CARD, 15, Ui.LINE));
        hero.setForeground(Ui.focusRing(this, 15));
        hero.setFocusable(true);
        hero.setClickable(true);
        hero.setOnClickListener(v -> launch(heroApp));
        Ui.zoomOnFocus(hero, 1.02f);

        heroBanner = new ImageView(this);
        heroBanner.setScaleType(ImageView.ScaleType.CENTER_CROP);
        heroBanner.setBackground(Ui.rounded(this, Ui.BG, 10, Ui.LINE));
        heroBanner.setClipToOutline(true);
        hero.addView(heroBanner, new LinearLayout.LayoutParams(dp(192), dp(108)));

        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        TextView kicker = Ui.text(this, "SELECTED", 11, Ui.SUBTLE, true);
        kicker.setLetterSpacing(0.08f);
        words.addView(kicker);
        heroName = Ui.text(this, "", 30, Ui.TEXT, true);
        heroName.setSingleLine(true);
        heroName.setEllipsize(TextUtils.TruncateAt.END);
        words.addView(heroName);
        heroHint = Ui.text(this, "", 12, Ui.SUBTLE, false);
        words.addView(heroHint);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        wlp.leftMargin = dp(24);
        hero.addView(words, wlp);

        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(MATCH, dp(144));
        hlp.setMargins(dp(7), dp(4), dp(7), dp(10));
        col.addView(hero, hlp);

        GridLayout grid = Ui.grid(this, 5);
        Apps.App firstInstalled = null;
        for (Apps.App a : apps.favourites()) {
            View tile = appTile(a, true);
            grid.addView(tile, Ui.cell(this, dp(70), 7));
            if (firstTile == null) firstTile = tile;
            if (firstInstalled == null && a.installed()) firstInstalled = a;
        }
        col.addView(grid, new LinearLayout.LayoutParams(MATCH, WRAP));
        List<Apps.App> favs = apps.favourites();
        setHero(firstInstalled != null ? firstInstalled : (favs.isEmpty() ? null : favs.get(0)));
        return scroll(col);
    }

    private void setHero(Apps.App a) {
        heroApp = a;
        if (a == null || heroBanner == null) return;
        heroBanner.setImageDrawable(a.banner != null ? a.banner : a.icon);
        heroBanner.setScaleType(a.banner != null ? ImageView.ScaleType.CENTER_CROP : ImageView.ScaleType.CENTER_INSIDE);
        heroName.setText(a.name);
        heroHint.setText(a.installed() ? "Press OK to open" : "Not installed. Press OK to get it from the Play Store");
    }

    private View appsGrid(List<Apps.App> list, String emptyMessage) {
        LinearLayout col = column();
        if (list.isEmpty()) {
            col.addView(Ui.text(this, emptyMessage, 16, Ui.SUBTLE, false));
            return scroll(col);
        }
        GridLayout grid = Ui.grid(this, 5);
        for (Apps.App a : list) {
            View tile = appTile(a, false);
            grid.addView(tile, Ui.cell(this, dp(70), 7));
            if (firstTile == null) firstTile = tile;
        }
        col.addView(grid, new LinearLayout.LayoutParams(MATCH, WRAP));
        return scroll(col);
    }

    /** One app button: the app's own TV banner (its full logo), or its icon and name if it has none. */
    private View appTile(Apps.App a, boolean updatesHero) {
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
            if (has && updatesHero) setHero(a);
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

    // ---------------------------------------------------------------- smart home

    private void configureHa() {
        ha.configure(prefs.getString("ha_url", ""), prefs.getString("ha_token", ""),
                prefs.getString("ha_entities", ""));
    }

    private View buildSmartHome() {
        LinearLayout col = column();
        haViews.clear();
        haShown = new ArrayList<>();

        if (!ha.configured()) {
            TextView msg = Ui.text(this, "Connect Home Assistant to control your lights and scenes from here.",
                    17, Ui.TEXT, false);
            col.addView(msg);
            TextView go = pill("Open Settings");
            go.setOnClickListener(v -> showSection(SETTINGS, true));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, dp(42));
            lp.topMargin = dp(18);
            col.addView(go, lp);
            deviceGrid = null;
            return scroll(col);
        }

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        Ui.noClip(hs);
        sceneRow = new LinearLayout(this);
        sceneRow.setOrientation(LinearLayout.HORIZONTAL);
        sceneRow.setPadding(dp(7), dp(4), dp(7), dp(4));
        Ui.noClip(sceneRow);
        hs.addView(sceneRow);
        col.addView(hs, new LinearLayout.LayoutParams(MATCH, WRAP));

        deviceGrid = Ui.grid(this, 3);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(MATCH, WRAP);
        glp.topMargin = dp(8);
        col.addView(deviceGrid, glp);

        haStatus = Ui.text(this, "Loading from Home Assistant…", 12, Ui.MUTED, false);
        haStatus.setPadding(dp(7), dp(10), dp(7), 0);
        col.addView(haStatus);

        refreshSmartHome();
        return scroll(col);
    }

    private void refreshSmartHome() {
        handler.removeCallbacks(haRefresh);
        if (current != SMART || deviceGrid == null || !ha.configured()) return;
        ha.load((list, err) -> {
            if (current != SMART || deviceGrid == null) return;
            if (err != null) {
                haStatus.setText("Can't reach Home Assistant: " + err);
            } else {
                renderSmartHome(list);
                haStatus.setText(list.isEmpty()
                        ? "No scenes or devices found. Check the entity list in Settings."
                        : "Live from Home Assistant · updates every 10 seconds");
            }
            handler.removeCallbacks(haRefresh);
            handler.postDelayed(haRefresh, HA_REFRESH_MS);
        });
    }

    private void renderSmartHome(List<HomeAssistant.Entity> list) {
        List<String> ids = new ArrayList<>();
        for (HomeAssistant.Entity e : list) {
            ids.add(e.id);
            haLatest.put(e.id, e);
        }
        if (!ids.equals(haShown)) {
            View focused = getCurrentFocus();
            Object focusedId = focused != null ? focused.getTag() : null;
            sceneRow.removeAllViews();
            deviceGrid.removeAllViews();
            haViews.clear();
            for (HomeAssistant.Entity e : list) {
                if (e.isScene()) {
                    TextView b = pill(e.name);
                    b.setTag(e.id);
                    b.setOnClickListener(v -> activate(e.id));
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, dp(42));
                    lp.rightMargin = dp(12);
                    sceneRow.addView(b, lp);
                    haViews.put(e.id, b);
                } else {
                    View tile = deviceTile(e);
                    deviceGrid.addView(tile, Ui.cell(this, dp(90), 7));
                    haViews.put(e.id, tile);
                }
            }
            haShown = ids;
            if (focusedId != null && haViews.containsKey(focusedId)) haViews.get(focusedId).requestFocus();
            else if (focused == null || !focused.isAttachedToWindow()) focusContent();
        }
        for (HomeAssistant.Entity e : list) {
            if (!e.isScene()) updateDeviceTile(haViews.get(e.id), e);
        }
    }

    private View deviceTile(HomeAssistant.Entity e) {
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(dp(16), dp(14), dp(16), dp(14));
        t.setForeground(Ui.focusRing(this, 12));
        t.setFocusable(true);
        t.setClickable(true);
        t.setTag(e.id);
        Ui.zoomOnFocus(t, 1.04f);
        TextView name = Ui.text(this, e.name, 15, Ui.TEXT, true);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        t.addView(name, new LinearLayout.LayoutParams(MATCH, 0, 1f));
        t.addView(Ui.text(this, "", 12, Ui.MUTED, true));
        t.setOnClickListener(v -> activate(e.id));
        updateDeviceTile(t, e);
        return t;
    }

    private void updateDeviceTile(View v, HomeAssistant.Entity e) {
        if (!(v instanceof LinearLayout)) return;
        LinearLayout t = (LinearLayout) v;
        boolean on = e.isOn();
        t.setBackground(Ui.rounded(this, on ? Ui.TEXT : Ui.CARD, 12, on ? Ui.TEXT : Ui.LINE));
        TextView name = (TextView) t.getChildAt(0);
        TextView state = (TextView) t.getChildAt(1);
        name.setText(e.name);
        name.setTextColor(on ? Ui.BG : Ui.TEXT);
        state.setText(e.stateLabel());
        state.setTextColor(on ? 0xFF3A434E : Ui.MUTED);
        t.setContentDescription(e.name + ", " + e.stateLabel());
    }

    private void activate(String id) {
        HomeAssistant.Entity e = haLatest.get(id);
        if (e == null) return;
        if (e.isScene()) {
            toast("Running " + e.name);
        } else if (e.state.equals("on") || e.state.equals("off")) {
            // Show the new state straight away; the next refresh confirms it.
            HomeAssistant.Entity flipped = new HomeAssistant.Entity(e.id, e.name, e.state.equals("on") ? "off" : "on");
            haLatest.put(id, flipped);
            updateDeviceTile(haViews.get(id), flipped);
        }
        ha.activate(e, (r, err) -> {
            if (err != null) toast("Home Assistant: " + err);
            handler.removeCallbacks(haRefresh);
            handler.postDelayed(haRefresh, 600);
        });
    }

    // ---------------------------------------------------------------- settings

    private View buildSettings() {
        LinearLayout col = column();
        col.setPadding(dp(7), dp(4), dp(7), dp(12));

        col.addView(Ui.text(this, "Home Assistant", 18, Ui.TEXT, true));
        TextView help = Ui.text(this,
                "The access token is stored on this Shield only. Create one in Home Assistant under "
                        + "Profile → Security → Long-lived access tokens.", 12, Ui.SUBTLE, false);
        help.setPadding(0, dp(4), 0, dp(10));
        col.addView(help);

        EditText url = field("Address, for example http://homeassistant.local:8123",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        url.setText(prefs.getString("ha_url", ""));
        col.addView(url, fieldParams());

        EditText token = field(tokenHint(),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        col.addView(token, fieldParams());

        EditText entities = field("Optional: entities to show, for example light.living_room, scene.movie_night",
                InputType.TYPE_CLASS_TEXT);
        entities.setText(prefs.getString("ha_entities", ""));
        col.addView(entities, fieldParams());

        TextView status = Ui.text(this, "", 13, Ui.SUBTLE, false);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setPadding(0, dp(6), 0, dp(6));
        Ui.noClip(buttons);
        TextView save = pill("Save and test");
        save.setOnClickListener(v -> {
            SharedPreferences.Editor ed = prefs.edit()
                    .putString("ha_url", url.getText().toString().trim())
                    .putString("ha_entities", entities.getText().toString().trim());
            String t = token.getText().toString().trim();
            if (!t.isEmpty()) ed.putString("ha_token", t);
            ed.apply();
            token.setText("");
            token.setHint(tokenHint());
            configureHa();
            if (!ha.configured()) {
                status.setText("Saved. Enter both the address and an access token to connect.");
                return;
            }
            status.setText("Saved. Testing the connection…");
            ha.load((list, err) -> status.setText(err == null
                    ? "Connected. Found " + list.size() + " scenes and devices."
                    : "Can't reach Home Assistant: " + err));
        });
        buttons.addView(save, new LinearLayout.LayoutParams(WRAP, dp(42)));
        TextView system = pill("Android TV settings");
        system.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Exception e) {
                toast("Couldn't open settings");
            }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(WRAP, dp(42));
        slp.leftMargin = dp(12);
        buttons.addView(system, slp);
        col.addView(buttons);
        col.addView(status);

        TextView allTitle = Ui.text(this, "All apps", 18, Ui.TEXT, true);
        allTitle.setPadding(0, dp(24), 0, dp(6));
        col.addView(allTitle);
        GridLayout grid = Ui.grid(this, 5);
        for (Apps.App a : apps.all()) grid.addView(appTile(a, false), Ui.cell(this, dp(70), 7));
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(MATCH, WRAP);
        glp.leftMargin = -dp(7);
        glp.rightMargin = -dp(7);
        col.addView(grid, glp);
        return scroll(col);
    }

    private String tokenHint() {
        return prefs.getString("ha_token", "").isEmpty()
                ? "Long-lived access token"
                : "Access token saved. Type a new one only to replace it";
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
        lp.bottomMargin = dp(10);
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
