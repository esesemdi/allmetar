package io.github.esesemdi.allmetar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.Locale;

import io.github.esesemdi.allmetar.core.Category;
import io.github.esesemdi.allmetar.core.Metar;
import io.github.esesemdi.allmetar.core.Station;
import io.github.esesemdi.allmetar.core.Store;
import io.github.esesemdi.allmetar.core.Sync;

/**
 * The home screen, in two sections: INFORMATION (the saved locations, each with its current METAR)
 * and TOOLS (the flight computer). The name in the top left corner is typed out letter by letter,
 * in turn the app's name and the section's; a tap on it moves to the other section.
 */
public final class MainActivity extends Activity {
    /** Refresh on opening the app when the data is older than this (seconds). */
    static final long STALE_AFTER = 10 * 60;
    /** A METAR older than this is flagged as old (seconds). */
    static final long OLD_METAR = 2 * 3600 + 15 * 60;

    private static final String PREFS = "main";
    private static final String KEY_SECTION = "section";
    private static final String[] SECTIONS = {"INFORMATION", "TOOLS"};
    /** The typewriter in the corner: a letter appears, a letter goes, the finished word stays. */
    private static final long TYPE_MS = 130;
    private static final long ERASE_MS = 70;
    private static final long HOLD_MS = 3600;
    private static final long BLINK_MS = 530;
    private static final int HOLD = 0;
    private static final int ERASE = 1;
    private static final int TYPE = 2;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView brand;
    private TextView addButton;
    private View information;
    private View tools;
    private View footer;
    private LinearLayout list;
    private TextView status;
    private int section;
    /** The word in the corner, how much of it is written, and what the typewriter is doing. */
    private String word = "ALLMETAR";
    private int letters = word.length();
    private int phase = HOLD;
    private String next;
    private long heldSince;
    private boolean cursor = true;
    private final Runnable onChange = this::render;
    private final Runnable typewriter = new Runnable() {
        @Override
        public void run() {
            long wait;
            long now = android.os.SystemClock.uptimeMillis();
            if (phase == HOLD) {
                if (now - heldSince >= HOLD_MS) {
                    next = word.equals("ALLMETAR") ? SECTIONS[section] : "ALLMETAR";
                    phase = ERASE;
                    cursor = true;
                    wait = ERASE_MS;
                } else {
                    cursor = !cursor; // the underscore blinks while the word rests
                    wait = BLINK_MS;
                }
            } else if (phase == ERASE) {
                if (letters > 0) {
                    letters--;
                    wait = ERASE_MS;
                } else {
                    word = next;
                    phase = TYPE;
                    wait = TYPE_MS * 2; // a breath before the new word
                }
            } else {
                if (letters < word.length()) {
                    letters++;
                    wait = TYPE_MS;
                } else {
                    phase = HOLD;
                    heldSince = now;
                    wait = BLINK_MS;
                }
            }
            drawBrand();
            handler.postDelayed(this, wait);
        }
    };

    /** The written part of the word and the underscore after it (kept in place, unseen, while it is off). */
    private void drawBrand() {
        android.text.SpannableString text = new android.text.SpannableString(word.substring(0, letters) + "_");
        if (!cursor) {
            text.setSpan(new android.text.style.ForegroundColorSpan(0), text.length() - 1, text.length(),
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        brand.setText(text);
    }

    private void restBrand(String shown) {
        handler.removeCallbacks(typewriter);
        word = shown;
        letters = shown.length();
        phase = HOLD;
        cursor = true;
        heldSince = android.os.SystemClock.uptimeMillis();
        drawBrand();
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        section = Math.max(0, Math.min(getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_SECTION, 0),
                SECTIONS.length - 1));

        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);
        Ui.fitSystemBars(root);

        LinearLayout bar = Ui.row(this);
        bar.setPadding(Ui.dp(this, 16), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        brand = Ui.text(this, "ALLMETAR", 15, Ui.FG, false);
        brand.setLetterSpacing(0.3f);
        Ui.oneLine(brand);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        brand.setMinHeight(Ui.dp(this, 48));
        brand.setContentDescription("Switch section");
        brand.setOnClickListener(v -> show((section + 1) % SECTIONS.length, true));
        bar.addView(brand, Ui.weighted());
        addButton = Ui.action(this, "+", v -> add());
        addButton.setTextSize(24);
        addButton.setContentDescription("Add location");
        bar.addView(addButton);
        root.addView(bar, Ui.fill());
        root.addView(Ui.divider(this));

        FrameLayout body = new FrameLayout(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        list = Ui.column(this);
        scroll.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        information = new PullRefreshLayout(this, scroll, () -> refresh(true));
        body.addView(information, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        tools = toolsMenu();
        body.addView(tools, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout foot = Ui.column(this);
        foot.addView(Ui.divider(this));
        status = Ui.text(this, "", 11, Ui.DIM, false);
        status.setLetterSpacing(0.1f);
        status.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 10));
        foot.addView(status, Ui.fill());
        footer = foot;
        root.addView(foot, Ui.fill());

        setContentView(root);
        show(section, false);
        Scheduler.ensure(this);
    }

    /** The flight computer's menu. */
    private View toolsMenu() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout column = Ui.column(this);
        column.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 32));
        String group = null;
        for (final String[] entry : Tools.menu()) {
            if (!entry[0].equals(group)) {
                group = entry[0];
                column.addView(Ui.heading(this, group));
            }
            TextView item = Ui.text(this, entry[2], 15, Ui.FG, false);
            item.setPadding(0, Ui.dp(this, 13), 0, Ui.dp(this, 13));
            Ui.ripple(item);
            item.setOnClickListener(v -> ToolActivity.open(this, entry[1]));
            column.addView(item, Ui.fill());
            column.addView(Ui.divider(this));
        }
        scroll.addView(column, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    private void show(int index, boolean byUser) {
        section = index;
        getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_SECTION, section).apply();
        information.setVisibility(section == 0 ? View.VISIBLE : View.GONE);
        footer.setVisibility(section == 0 ? View.VISIBLE : View.GONE);
        addButton.setVisibility(section == 0 ? View.VISIBLE : View.INVISIBLE);
        tools.setVisibility(section == 1 ? View.VISIBLE : View.GONE);
        if (byUser) {
            // type where we are now straight away, then carry on taking turns
            handler.removeCallbacks(typewriter);
            next = SECTIONS[section];
            phase = ERASE;
            cursor = true;
            drawBrand();
            handler.postDelayed(typewriter, ERASE_MS);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        App.addListener(onChange);
        render();
        refresh(false);
        restBrand("ALLMETAR");
        handler.postDelayed(typewriter, BLINK_MS);
    }

    @Override
    protected void onStop() {
        App.removeListener(onChange);
        handler.removeCallbacks(typewriter);
        super.onStop();
    }

    private void add() {
        if (App.store(this).isFull()) {
            Toast.makeText(this, "The list holds " + Store.MAX_STATIONS + " locations. Remove one first.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        startActivity(new Intent(this, AddActivity.class));
    }

    private void refresh(boolean byUser) {
        Store store = App.store(this);
        if (store.ids().isEmpty()) {
            return;
        }
        if (!byUser && (Sync.isBusy() || App.now() - store.lastRefresh() < STALE_AFTER)) {
            return;
        }
        App.refreshAll(this);
    }

    private void render() {
        Store store = App.store(this);
        List<Station> stations = store.stations();
        long now = App.now();
        list.removeAllViews();

        if (stations.isEmpty()) {
            TextView empty = Ui.text(this, "No locations yet.\n\nTap + to add up to " + Store.MAX_STATIONS
                    + " aerodromes.", 14, Ui.DIM, false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(Ui.dp(this, 32), Ui.dp(this, 96), Ui.dp(this, 32), Ui.dp(this, 32));
            list.addView(empty, Ui.fill());
        }

        String problem = null;
        for (final Station s : stations) {
            if (s.wxError != null) {
                problem = s.wxError;
            }
            LinearLayout item = Ui.column(this);
            int pad = Ui.dp(this, 16);
            item.setPadding(pad, Ui.dp(this, 24), pad, Ui.dp(this, 24));
            Ui.ripple(item);

            Metar m = s.latestMetar();
            LinearLayout head = Ui.row(this);
            TextView id = Ui.text(this, s.id, 17, Ui.FG, true);
            id.setTypeface(id.getTypeface(), android.graphics.Typeface.BOLD);
            head.addView(id, Ui.wrap());
            head.addView(Ui.dot(this, m == null ? Category.UNKNOWN : Category.ofMetar(m.raw), !s.near.isEmpty()));
            TextView name = Ui.oneLine(Ui.text(this, s.name, 12, Ui.DIM, false));
            name.setPadding(Ui.dp(this, 10), 0, 0, 0);
            head.addView(name, Ui.weighted());
            item.addView(head, Ui.fill());

            CharSequence body;
            int color = Ui.FG;
            if (m != null) {
                body = ReportStyle.metar(m.raw, s.watch);
            } else if (s.metarAt == 0) {
                body = s.wxError != null ? "Not loaded yet" : "Loading…";
                color = Ui.DIM;
            } else {
                body = "No METAR reported";
                color = Ui.DIM;
            }
            if (m != null && !s.near.isEmpty()) {
                TextView from = Ui.text(this, "NEAREST REPORT  ·  " + s.near + "  " + s.nearInfo, 11, Ui.DIM, false);
                from.setLetterSpacing(0.1f);
                from.setPadding(0, Ui.dp(this, 8), 0, 0);
                item.addView(from, Ui.fill());
            }
            TextView raw = Ui.text(this, body, 13, color, true);
            raw.setPadding(0, Ui.dp(this, m != null && !s.near.isEmpty() ? 2 : 8), 0, 0);
            item.addView(raw, Ui.fill());

            if (m != null && now - m.obs > OLD_METAR) {
                TextView old = Ui.text(this, "! OBSERVED " + Ui.age(m.obs, now) + " AGO", 11, Ui.FG, false);
                old.setLetterSpacing(0.1f);
                old.setPadding(0, Ui.dp(this, 6), 0, 0);
                item.addView(old, Ui.fill());
            }

            item.setOnClickListener(v -> startActivity(new Intent(this, DetailActivity.class)
                    .putExtra(DetailActivity.EXTRA_ID, s.id)));
            item.setOnLongClickListener(v -> {
                menu(s);
                return true;
            });
            list.addView(item, Ui.fill());
            list.addView(Ui.divider(this));
        }

        StringBuilder sb = new StringBuilder();
        long last = store.lastRefresh();
        if (Sync.isBusy()) {
            sb.append("UPDATING…");
        } else if (problem != null) {
            sb.append("! UPDATE FAILED: ").append(problem.toUpperCase(Locale.US));
            if (last > 0) {
                sb.append("  ·  DATA FROM ").append(Ui.dayHm(last));
            }
        } else if (last > 0) {
            sb.append("UPDATED ").append(Ui.dayHm(last));
        }
        if (!stations.isEmpty()) {
            if (sb.length() > 0) {
                sb.append("  ·  ");
            }
            sb.append(stations.size()).append('/').append(Store.MAX_STATIONS);
        }
        status.setText(sb);
        status.setTextColor(problem != null && !Sync.isBusy() ? Ui.FG : Ui.DIM);
    }

    private void menu(final Station s) {
        final String[] items = {"Weather watch", "Move up", "Move down", "Remove"};
        new AlertDialog.Builder(this)
                .setTitle(s.id)
                .setItems(items, (d, which) -> {
                    Store store = App.store(this);
                    if (which == 0) {
                        startActivity(new Intent(this, WatchActivity.class).putExtra(WatchActivity.EXTRA_ID, s.id));
                        return;
                    } else if (which == 1) {
                        store.move(s.id, -1);
                    } else if (which == 2) {
                        store.move(s.id, 1);
                    } else {
                        store.remove(s.id);
                    }
                    App.notifyChanged(this);
                })
                .show();
    }
}
