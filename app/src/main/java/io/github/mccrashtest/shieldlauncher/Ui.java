package io.github.mccrashtest.shieldlauncher;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.GridLayout;
import android.widget.TextView;

/** Colours, sizes and small view helpers shared by every screen. */
final class Ui {
    static final int BG = 0xFF0B0D10;
    static final int PANEL = 0xD914181D;
    static final int CARD = 0xE6161A20;
    static final int LINE = 0xFF2A313A;
    static final int TEXT = 0xFFEEF1F4;
    static final int MUTED = 0xFFA9B3BF;
    static final int SUBTLE = 0xFFC3CBD5;
    static final int ACCENT = 0xFF8EE0B5;

    static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    private Ui() {}

    static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics()));
    }

    static GradientDrawable rounded(Context c, int fill, float radiusDp, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(c, radiusDp));
        if (stroke != 0) d.setStroke(dp(c, 1), stroke);
        return d;
    }

    /** A ring drawn on top of a view while it has focus. */
    static Drawable focusRing(Context c, float radiusDp) {
        GradientDrawable ring = new GradientDrawable();
        ring.setColor(Color.TRANSPARENT);
        ring.setCornerRadius(dp(c, radiusDp));
        ring.setStroke(dp(c, 3), ACCENT);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, ring);
        s.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
        return s;
    }

    /** Grows a view slightly while focused, like the stock TV home screen. */
    static void zoomOnFocus(View v, float scale) {
        v.setOnFocusChangeListener((view, has) ->
                view.animate().scaleX(has ? scale : 1f).scaleY(has ? scale : 1f)
                        .translationZ(has ? 8f : 0f).setDuration(140).start());
    }

    static TextView text(Context c, String s, float sizeDp, int color, boolean medium) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, sizeDp);
        if (medium) t.setTypeface(MEDIUM);
        return t;
    }

    static GridLayout grid(Context c, int columns) {
        GridLayout g = new GridLayout(c);
        g.setColumnCount(columns);
        g.setUseDefaultMargins(false);
        g.setClipChildren(false);
        g.setClipToPadding(false);
        return g;
    }

    /** Layout params for an equal-width cell in a {@link #grid}. */
    static GridLayout.LayoutParams cell(Context c, int heightPx, float marginDp) {
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED),
                GridLayout.spec(GridLayout.UNDEFINED, 1f));
        lp.width = 0;
        lp.height = heightPx;
        int m = dp(c, marginDp);
        lp.setMargins(m, m, m, m);
        return lp;
    }

    static void noClip(ViewGroup g) {
        g.setClipChildren(false);
        g.setClipToPadding(false);
    }
}
