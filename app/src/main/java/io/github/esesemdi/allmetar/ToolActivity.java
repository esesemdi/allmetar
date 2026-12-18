package io.github.esesemdi.allmetar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.esesemdi.allmetar.core.AirportIndex;
import io.github.esesemdi.allmetar.core.Conditions;
import io.github.esesemdi.allmetar.core.E6B;
import io.github.esesemdi.allmetar.core.Metar;
import io.github.esesemdi.allmetar.core.Obs;
import io.github.esesemdi.allmetar.core.Runway;
import io.github.esesemdi.allmetar.core.Station;

/** One calculation of the flight computer: fields to fill in, the answer underneath. */
public final class ToolActivity extends BaseActivity {
    static final String EXTRA_TOOL = "tool";
    static final String PREFS = "tools";
    /** Fields a saved location can fill in. */
    private static final String[] FROM_LOCATION = {"elev", "altim", "oat", "dew", "palt", "wdir", "wspd", "gust", "var", "rwy"};

    private Tools.Tool tool;
    private final Map<String, EditText> inputs = new HashMap<>();
    private final Map<String, Integer> choices = new HashMap<>();
    private LinearLayout results;
    private TextView source;
    private boolean filling;

    static void open(Context c, String id) {
        if (Tools.BALANCE.equals(id)) {
            c.startActivity(new Intent(c, BalanceActivity.class));
        } else if (Tools.TRIP.equals(id)) {
            c.startActivity(new Intent(c, TripActivity.class));
        } else {
            c.startActivity(new Intent(c, ToolActivity.class).putExtra(EXTRA_TOOL, id));
        }
    }

    /** A screen frame shared by the tool screens: back arrow, title, scrolling column. Returns the column. */
    static LinearLayout frame(final Activity a, String title) {
        LinearLayout root = Ui.column(a);
        root.setBackgroundColor(Ui.BG);
        Ui.fitSystemBars(root);
        LinearLayout bar = Ui.row(a);
        bar.setPadding(Ui.dp(a, 4), Ui.dp(a, 4), Ui.dp(a, 16), Ui.dp(a, 4));
        TextView back = Ui.action(a, "‹", v -> a.finish());
        back.setTextSize(24);
        back.setContentDescription("Back");
        bar.addView(back);
        TextView label = Ui.oneLine(Ui.text(a, title.toUpperCase(Locale.US), 13, Ui.FG, false));
        label.setLetterSpacing(0.14f);
        bar.addView(label, Ui.weighted());
        root.addView(bar, Ui.fill());
        root.addView(Ui.divider(a));
        ScrollView scroll = new ScrollView(a);
        LinearLayout column = Ui.column(a);
        column.setPadding(Ui.dp(a, 16), Ui.dp(a, 4), Ui.dp(a, 16), Ui.dp(a, 32));
        scroll.addView(column, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        a.setContentView(root);
        return column;
    }

    /** A labelled number field as used on all tool screens. */
    static EditText field(Context c, LinearLayout into, String label, String unit, boolean signed) {
        TextView l = Ui.text(c, label.toUpperCase(Locale.US) + (unit.isEmpty() ? "" : "  ·  " + unit), 11, Ui.DIM, false);
        l.setLetterSpacing(0.1f);
        l.setPadding(0, Ui.dp(c, 14), 0, 0);
        into.addView(l, Ui.fill());
        EditText e = new EditText(c);
        e.setSingleLine(true);
        e.setTextColor(Ui.FG);
        e.setTextSize(18);
        e.setTypeface(Typeface.MONOSPACE);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL
                | (signed ? InputType.TYPE_NUMBER_FLAG_SIGNED : 0));
        e.setContentDescription(label);
        into.addView(e, Ui.fill());
        return e;
    }

    static double number(EditText e) {
        try {
            String s = e.getText().toString().trim().replace(',', '.');
            return s.isEmpty() ? Double.NaN : Double.parseDouble(s);
        } catch (NumberFormatException ex) {
            return Double.NaN;
        }
    }

    /** A line of an answer: what it is on the left, the number on the right. */
    static void resultRow(Context c, LinearLayout into, String label, String value) {
        LinearLayout row = Ui.row(c);
        row.setPadding(0, Ui.dp(c, 7), 0, Ui.dp(c, 7));
        TextView l = Ui.text(c, label.toUpperCase(Locale.US), 11, Ui.DIM, false);
        l.setLetterSpacing(0.1f);
        row.addView(l, Ui.weighted());
        TextView v = Ui.text(c, value, 16, Ui.FG, true);
        v.setGravity(Gravity.END);
        row.addView(v, Ui.wrap());
        into.addView(row, Ui.fill());
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        tool = Tools.find(getIntent().getStringExtra(EXTRA_TOOL));
        if (tool == null) {
            finish();
            return;
        }
        LinearLayout column = frame(this, tool.title);
        SharedPreferences prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);

        boolean fromLocation = false;
        for (String key : FROM_LOCATION) {
            fromLocation |= tool.has(key);
        }
        if (fromLocation) {
            TextView use = Ui.button(this, "Use a location", v -> pickLocation());
            LinearLayout.LayoutParams lp = Ui.wrap();
            lp.topMargin = Ui.dp(this, 14);
            column.addView(use, lp);
            source = Ui.text(this, prefs.getString(tool.id + ".source", ""), 11, Ui.DIM, false);
            source.setLetterSpacing(0.1f);
            source.setPadding(0, Ui.dp(this, 8), 0, 0);
            column.addView(source, Ui.fill());
        }

        TextWatcher watcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (!filling) {
                    compute();
                }
            }
        };
        for (final Tools.Field f : tool.fields) {
            if (f.options != null) {
                choices.put(f.key, prefs.getInt(tool.id + "." + f.key, 0));
                TextView l = Ui.text(this, f.label.toUpperCase(Locale.US), 11, Ui.DIM, false);
                l.setLetterSpacing(0.1f);
                l.setPadding(0, Ui.dp(this, 14), 0, 0);
                column.addView(l, Ui.fill());
                final LinearLayout row = Ui.row(this);
                column.addView(row, Ui.fill());
                drawChoice(row, f);
                continue;
            }
            EditText e = field(this, column, f.label, f.unit, true);
            e.setText(prefs.getString(tool.id + "." + f.key, ""));
            e.addTextChangedListener(watcher);
            inputs.put(f.key, e);
        }

        results = Ui.column(this);
        LinearLayout.LayoutParams lp = Ui.fill();
        lp.topMargin = Ui.dp(this, 22);
        column.addView(Ui.divider(this));
        column.addView(results, lp);
        TextView clear = Ui.button(this, "Clear", v -> clear());
        LinearLayout.LayoutParams cl = Ui.wrap();
        cl.topMargin = Ui.dp(this, 26);
        column.addView(clear, cl);
        compute();
    }

    private void drawChoice(final LinearLayout row, final Tools.Field f) {
        row.removeAllViews();
        for (int i = 0; i < f.options.length; i++) {
            final int index = i;
            boolean on = choices.get(f.key) == i;
            TextView t = Ui.text(this, f.options[i].toUpperCase(Locale.US), 13, on ? Ui.FG : Ui.DIM, false);
            t.setLetterSpacing(0.1f);
            t.setPadding(0, Ui.dp(this, 10), Ui.dp(this, 24), Ui.dp(this, 10));
            t.setOnClickListener(v -> {
                choices.put(f.key, index);
                drawChoice(row, f);
                compute();
            });
            row.addView(t, Ui.wrap());
        }
    }

    private void clear() {
        filling = true;
        for (EditText e : inputs.values()) {
            e.setText("");
        }
        filling = false;
        if (source != null) {
            source.setText("");
        }
        compute();
    }

    private void compute() {
        Tools.In in = new Tools.In();
        SharedPreferences.Editor save = getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        for (Map.Entry<String, EditText> e : inputs.entrySet()) {
            in.put(e.getKey(), number(e.getValue()));
            save.putString(tool.id + "." + e.getKey(), e.getValue().getText().toString());
        }
        for (Map.Entry<String, Integer> e : choices.entrySet()) {
            in.put(e.getKey(), e.getValue());
            save.putInt(tool.id + "." + e.getKey(), e.getValue());
        }
        if (source != null) {
            save.putString(tool.id + ".source", source.getText().toString());
        }
        save.apply();
        Tools.Out out = new Tools.Out();
        try {
            tool.calc.run(in, out);
        } catch (RuntimeException ex) {
            out.rows.clear();
        }
        results.removeAllViews();
        for (String[] row : out.rows) {
            resultRow(this, results, row[0], row[1]);
        }
    }

    // ------------------------------------------------------------ values from a saved location

    private void pickLocation() {
        final List<Station> stations = App.store(this).stations();
        if (stations.isEmpty()) {
            android.widget.Toast.makeText(this, "No saved locations yet.", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        String[] names = new String[stations.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = stations.get(i).id + "  " + stations.get(i).name;
        }
        new AlertDialog.Builder(this)
                .setTitle("Use a location")
                .setItems(names, (d, which) -> fill(stations.get(which)))
                .show();
    }

    private void set(String key, double value, int decimals) {
        EditText e = inputs.get(key);
        if (e != null && !Double.isNaN(value)) {
            e.setText(String.format(Locale.US, "%." + decimals + "f", value));
        }
    }

    private void fill(final Station s) {
        Metar m = s.latestMetar();
        Obs o = Obs.of(m == null ? "" : m.raw);
        double elev = Double.NaN;
        try {
            elev = Double.parseDouble(s.elevFt());
        } catch (RuntimeException ignored) {
            // unknown elevation
        }
        filling = true;
        set("elev", elev, 0);
        set("altim", o.altimeter, 2);
        if (o.tempC != Conditions.NO_TEMP) {
            set("oat", o.tempC, 0);
        }
        if (o.dewPointC != Conditions.NO_TEMP) {
            set("dew", o.dewPointC, 0);
        }
        if (!Double.isNaN(elev) && !Double.isNaN(o.altimeter)) {
            set("palt", E6B.pressureAltitude(elev, o.altimeter), 0);
        }
        if (o.windKt >= 0) {
            set("wspd", o.windKt, 0);
            set("wdir", o.windDir < 0 ? 0 : o.windDir, 0);
            EditText gust = inputs.get("gust");
            if (gust != null) {
                gust.setText(o.gustKt > 0 ? String.valueOf(o.gustKt) : "");
            }
        }
        AirportIndex.Entry entry = App.entry(this, s.id);
        if (entry != null) {
            set("var", entry.variation, 0);
        }
        filling = false;
        String report = m == null ? "NO METAR" : "METAR " + firstWords(m.raw);
        if (source != null) {
            source.setText(s.id + "  ·  " + report);
        }
        compute();
        if (tool.has("rwy")) {
            pickRunway(s);
        }
    }

    private static String firstWords(String raw) {
        String[] w = raw.trim().split("\\s+");
        return w.length >= 2 ? w[0] + " " + w[1] : raw;
    }

    private void pickRunway(Station s) {
        final List<String> ends = new ArrayList<>();
        for (Runway r : s.runways()) {
            if (r.closed) {
                continue;
            }
            for (String end : new String[]{r.lowEnd, r.highEnd}) {
                if (heading(end) >= 0 && !ends.contains(end)) {
                    ends.add(end);
                }
            }
        }
        if (ends.isEmpty()) {
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Runway")
                .setItems(ends.toArray(new String[0]), (d, which) -> {
                    EditText e = inputs.get("rwy");
                    if (e != null) {
                        e.setText(String.valueOf(heading(ends.get(which))));
                    }
                })
                .show();
    }

    /** "13L" to 130; -1 when the designator is not a number. */
    static int heading(String end) {
        String digits = end == null ? "" : end.replaceAll("[^0-9]", "");
        if (digits.isEmpty() || digits.length() > 2) {
            return -1;
        }
        int n = Integer.parseInt(digits);
        return n >= 1 && n <= 36 ? n * 10 : -1;
    }
}
