package io.github.esesemdi.allmetar;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Small helpers for building the black-and-white screens in code. The screens are white on black
 * or, when the user turns the light look on, black on white: the colours below are set for the
 * one in use before a screen is built.
 */
final class Ui {
    static int BG = 0xFF000000;
    static int FG = 0xFFFFFFFF;
    static int DIM = 0xFF9E9E9E;
    static int LINE = 0xFF2B2B2B;
    /** Fainter than DIM: rings and empty boxes in drawings, hints in fields. */
    static int FAINT = 0xFF5A5A5A;
    /** True while the light look (black on white) is in use. */
    static boolean light;

    private static final String LOOK = "look";
    private static final String KEY_LIGHT = "light";

    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm'Z'", Locale.US)
            .withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.US)
            .withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter DAY_HM = DateTimeFormatter.ofPattern("d MMM HH:mm'Z'", Locale.US)
            .withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HHmm'Z'", Locale.US)
            .withZone(ZoneOffset.UTC);

    private Ui() {
    }

    static boolean isLight(Context c) {
        return c.getSharedPreferences(LOOK, Context.MODE_PRIVATE).getBoolean(KEY_LIGHT, false);
    }

    /** Remembers the look; screens take it on when they are next built. */
    static void setLight(Context c, boolean on) {
        c.getSharedPreferences(LOOK, Context.MODE_PRIVATE).edit().putBoolean(KEY_LIGHT, on).apply();
        colours(on);
    }

    private static void colours(boolean on) {
        light = on;
        BG = on ? 0xFFFFFFFF : 0xFF000000;
        FG = on ? 0xFF000000 : 0xFFFFFFFF;
        DIM = on ? 0xFF6B6B6B : 0xFF9E9E9E;
        LINE = on ? 0xFFD4D4D4 : 0xFF2B2B2B;
        FAINT = on ? 0xFFA6A6A6 : 0xFF5A5A5A;
    }

    /** First thing in onCreate, before the screen's own start-up: sets the colours and the theme. */
    static void theme(Activity a) {
        colours(isLight(a));
        a.setTheme(light ? R.style.AppThemeLight : R.style.AppTheme);
    }

    /** Dark clock and buttons on the system bars of a light screen, light ones on a dark screen. */
    @SuppressWarnings("deprecation")
    static void bars(Activity a) {
        try {
            a.getWindow().setStatusBarColor(BG);
            a.getWindow().setNavigationBarColor(BG);
            View decor = a.getWindow().getDecorView();
            int dark = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            int flags = decor.getSystemUiVisibility();
            decor.setSystemUiVisibility(light ? flags | dark : flags & ~dark);
        } catch (RuntimeException ignored) {
            // the bars keep what the theme gave them
        }
    }

    /** What makes a report LIFR, the ceiling when it is that low, the wind arrows. */
    static int red() {
        return light ? 0xFFC62828 : 0xFFFF5252;
    }

    /** What meets a weather watch target: yellow on black, a dark amber on white, where yellow cannot be read. */
    static int yellow() {
        return light ? 0xFF9A6200 : 0xFFFFEB3B;
    }

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static TextView text(Context c, CharSequence s, float sp, int color, boolean mono) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (mono) {
            t.setTypeface(Typeface.MONOSPACE);
        }
        t.setLineSpacing(0f, 1.15f);
        return t;
    }

    /** Small spaced-out section heading. */
    static TextView heading(Context c, String s) {
        TextView t = text(c, s.toUpperCase(Locale.US), 11, DIM, false);
        t.setLetterSpacing(0.14f);
        t.setPadding(0, dp(c, 22), 0, dp(c, 8));
        return t;
    }

    /** Flight category colours: VFR green, MVFR blue, IFR red, LIFR magenta. */
    static int categoryColor(int category) {
        switch (category) {
            case io.github.esesemdi.allmetar.core.Category.VFR:
                return light ? 0xFF2E7D32 : 0xFF4CAF50;
            case io.github.esesemdi.allmetar.core.Category.MVFR:
                return light ? 0xFF1565C0 : 0xFF42A5F5;
            case io.github.esesemdi.allmetar.core.Category.IFR:
                return light ? 0xFFD32F2F : 0xFFFF5252;
            case io.github.esesemdi.allmetar.core.Category.LIFR:
                return light ? 0xFFAA00FF : 0xFFE040FB;
            default:
                return 0;
        }
    }

    /**
     * The flight category dot. A ring instead of a filled dot when the report behind it comes
     * from a nearby station; nothing to see when the category is unknown.
     */
    static View dot(Context c, int category, boolean ring) {
        View v = new View(c);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(c, 10), dp(c, 10));
        lp.leftMargin = dp(c, 10);
        v.setLayoutParams(lp);
        paintDot(v, category, ring);
        return v;
    }

    static void paintDot(View v, int category, boolean ring) {
        int color = categoryColor(category);
        if (color == 0) {
            v.setBackground(null);
            v.setContentDescription(null);
            return;
        }
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        if (ring) {
            d.setColor(0);
            d.setStroke(dp(v.getContext(), 2), color);
        } else {
            d.setColor(color);
        }
        v.setBackground(d);
        v.setContentDescription(io.github.esesemdi.allmetar.core.Category.name(category));
    }

    static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(LINE);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 1))));
        return v;
    }

    /** Text-only button with a thin white outline. */
    static TextView button(Context c, String s, View.OnClickListener l) {
        TextView t = text(c, s.toUpperCase(Locale.US), 12, FG, false);
        t.setLetterSpacing(0.12f);
        t.setGravity(Gravity.CENTER);
        int h = dp(c, 14);
        int v = dp(c, 9);
        t.setPadding(h, v, h, v);
        GradientDrawable d = new GradientDrawable();
        d.setColor(BG);
        d.setStroke(Math.max(1, dp(c, 1)), FG);
        t.setBackground(d);
        t.setOnClickListener(l);
        return t;
    }

    /** Borderless tappable text for the header bar. */
    static TextView action(Context c, String s, View.OnClickListener l) {
        TextView t = text(c, s, 13, FG, false);
        t.setLetterSpacing(0.12f);
        t.setGravity(Gravity.CENTER);
        int p = dp(c, 12);
        t.setPadding(p, p, p, p);
        t.setMinWidth(dp(c, 48));
        t.setMinHeight(dp(c, 48));
        t.setOnClickListener(l);
        ripple(t);
        return t;
    }

    static void ripple(View v) {
        TypedValue out = new TypedValue();
        if (v.getContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground, out, true)
                && out.resourceId != 0) {
            v.setBackgroundResource(out.resourceId);
        }
    }

    static TextView oneLine(TextView t) {
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout.LayoutParams fill() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    static LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    static LinearLayout.LayoutParams weighted() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    }

    /** Keeps content clear of the status bar, navigation bar, display cut-out and keyboard. */
    @SuppressWarnings("deprecation")
    static void fitSystemBars(View root) {
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int l;
            int t;
            int r;
            int b;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets i = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                l = i.left;
                t = i.top;
                r = i.right;
                b = i.bottom;
            } else {
                l = insets.getSystemWindowInsetLeft();
                t = insets.getSystemWindowInsetTop();
                r = insets.getSystemWindowInsetRight();
                b = insets.getSystemWindowInsetBottom();
            }
            v.setPadding(l, t, r, b);
            return insets;
        });
    }

    // ------------------------------------------------------------ time text (always UTC)

    static String hm(long sec) {
        return HM.format(Instant.ofEpochSecond(sec));
    }

    static String hhmm(long sec) {
        return HHMM.format(Instant.ofEpochSecond(sec));
    }

    static String day(long sec) {
        return DAY.format(Instant.ofEpochSecond(sec)).toUpperCase(Locale.US);
    }

    static String dayHm(long sec) {
        return DAY_HM.format(Instant.ofEpochSecond(sec)).toUpperCase(Locale.US);
    }

    /** "35 MIN", "3 H", "2 D" */
    static String age(long sec, long now) {
        long d = Math.max(0, now - sec);
        if (d < 5400) {
            return (d / 60) + " MIN";
        }
        if (d < 2 * 86400) {
            return (d / 3600) + " H";
        }
        return (d / 86400) + " D";
    }
}
