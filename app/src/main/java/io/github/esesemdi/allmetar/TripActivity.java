package io.github.esesemdi.allmetar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.esesemdi.allmetar.core.AirportIndex;
import io.github.esesemdi.allmetar.core.Area;
import io.github.esesemdi.allmetar.core.E6B;
import io.github.esesemdi.allmetar.core.Json;
import io.github.esesemdi.allmetar.core.Station;

/**
 * Trip planner: legs with distance, course and wind give heading, groundspeed, time and fuel.
 * Distance, course and variation can be looked up between any two aerodromes of the bundled
 * list; the wind can be taken from the upper winds stored for a saved location.
 */
public final class TripActivity extends BaseActivity {
    private static final String KEY = "trip";
    private static final String[] LEG_KEYS = {"from", "to", "dist", "tc", "alt", "wdir", "wspd", "var"};

    private final List<Map<String, String>> legs = new ArrayList<>();
    private EditText tas;
    private EditText burn;
    private LinearLayout list;
    private LinearLayout totals;
    private final Runnable onChange = this::render;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout column = ToolActivity.frame(this, "Trip planner");
        tas = ToolActivity.field(this, column, "True airspeed", "KT", false);
        burn = ToolActivity.field(this, column, "Fuel flow", "PER HOUR", false);
        column.addView(Ui.heading(this, "Legs"));
        list = Ui.column(this);
        column.addView(list, Ui.fill());
        LinearLayout.LayoutParams lp = Ui.wrap();
        lp.topMargin = Ui.dp(this, 14);
        column.addView(Ui.button(this, "+ Add leg", v -> edit(-1)), lp);
        column.addView(Ui.heading(this, "Total"));
        totals = Ui.column(this);
        column.addView(totals, Ui.fill());

        try {
            Map<String, Object> saved = Json.obj(Json.parse(
                    getSharedPreferences(ToolActivity.PREFS, Context.MODE_PRIVATE).getString(KEY, "")));
            tas.setText(Json.str(saved, "tas", ""));
            burn.setText(Json.str(saved, "burn", ""));
            for (Object o : Json.arr(saved.get("legs"))) {
                Map<String, String> leg = new LinkedHashMap<>();
                for (String k : LEG_KEYS) {
                    leg.put(k, Json.str(Json.obj(o), k, ""));
                }
                legs.add(leg);
            }
        } catch (RuntimeException e) {
            // nothing saved yet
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
                render();
            }
        };
        tas.addTextChangedListener(watcher);
        burn.addTextChangedListener(watcher);
        App.entry(this, "CYWG"); // starts reading the aerodrome list for the look-up
        render();
    }

    @Override
    protected void onStart() {
        super.onStart();
        App.addListener(onChange);
    }

    @Override
    protected void onStop() {
        App.removeListener(onChange);
        super.onStop();
    }

    private static double num(String s) {
        try {
            return s == null || s.trim().isEmpty() ? Double.NaN : Double.parseDouble(s.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    private void save() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("tas", tas.getText().toString());
        m.put("burn", burn.getText().toString());
        List<Object> all = new ArrayList<>();
        for (Map<String, String> leg : legs) {
            all.add(new LinkedHashMap<String, Object>(leg));
        }
        m.put("legs", all);
        getSharedPreferences(ToolActivity.PREFS, Context.MODE_PRIVATE).edit().putString(KEY, Json.write(m)).apply();
    }

    private void render() {
        save();
        double speed = ToolActivity.number(tas);
        double flow = ToolActivity.number(burn);
        list.removeAllViews();
        double distance = 0;
        double minutes = 0;
        boolean complete = !legs.isEmpty();
        for (int i = 0; i < legs.size(); i++) {
            final int index = i;
            Map<String, String> leg = legs.get(i);
            LinearLayout item = Ui.column(this);
            item.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
            Ui.ripple(item);
            String from = leg.get("from").isEmpty() ? "?" : leg.get("from");
            String to = leg.get("to").isEmpty() ? "?" : leg.get("to");
            item.addView(Ui.text(this, from + "  →  " + to, 15, Ui.FG, true), Ui.fill());
            double dist = num(leg.get("dist"));
            double tc = num(leg.get("tc"));
            double wdir = num(leg.get("wdir"));
            double wspd = num(leg.get("wspd"));
            double variation = num(leg.get("var"));
            StringBuilder sb = new StringBuilder();
            if (!Double.isNaN(dist)) {
                sb.append(Tools.n(dist, 0)).append(" NM");
                distance += dist;
            }
            if (!Double.isNaN(tc)) {
                sb.append(sb.length() > 0 ? "  \u00b7  " : "").append("TC ").append(Tools.deg(tc));
            }
            E6B.Track t = Double.isNaN(tc) || Double.isNaN(speed) ? null
                    : E6B.windCorrection(tc, speed, Double.isNaN(wdir) ? 0 : wdir, Double.isNaN(wspd) ? 0 : wspd);
            String flown = null;
            if (t != null && !Double.isNaN(dist)) {
                double legMinutes = dist / t.groundSpeed * 60.0;
                minutes += legMinutes;
                sb.append("  \u00b7  ").append(Double.isNaN(variation) ? "TH " + Tools.deg(t.heading)
                        : "MH " + Tools.deg(E6B.magnetic(t.heading, variation)));
                flown = "GS " + Tools.n(t.groundSpeed, 0) + " KT  \u00b7  " + Tools.time(legMinutes)
                        + (Double.isNaN(flow) ? "" : "  \u00b7  FUEL " + Tools.n(flow * legMinutes / 60.0, 1));
            } else {
                complete = false;
            }
            TextView detail = Ui.text(this, sb.length() == 0 ? "TAP TO FILL IN" : sb.toString(), 12, Ui.DIM, true);
            detail.setPadding(0, Ui.dp(this, 4), 0, 0);
            item.addView(detail, Ui.fill());
            if (flown != null) {
                TextView second = Ui.text(this, flown, 12, Ui.DIM, true);
                second.setPadding(0, Ui.dp(this, 2), 0, 0);
                item.addView(second, Ui.fill());
            }
            item.setOnClickListener(v -> edit(index));
            list.addView(item, Ui.fill());
            list.addView(Ui.divider(this));
        }
        totals.removeAllViews();
        ToolActivity.resultRow(this, totals, "Distance", Tools.n(distance, 0) + " NM");
        if (complete) {
            ToolActivity.resultRow(this, totals, "Time", Tools.time(minutes));
            if (!Double.isNaN(flow)) {
                ToolActivity.resultRow(this, totals, "Fuel", Tools.n(flow * minutes / 60.0, 1));
            }
        } else if (!legs.isEmpty()) {
            ToolActivity.resultRow(this, totals, "", Double.isNaN(speed) ? "Enter the true airspeed" : "A leg is not complete");
        }
    }

    // ------------------------------------------------------------ one leg

    private void edit(final int index) {
        final Map<String, String> leg = new LinkedHashMap<>();
        for (String k : LEG_KEYS) {
            leg.put(k, index >= 0 ? legs.get(index).get(k) : "");
        }
        if (index < 0 && !legs.isEmpty()) {
            Map<String, String> last = legs.get(legs.size() - 1);
            leg.put("from", last.get("to"));
            leg.put("alt", last.get("alt"));
        }
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = Ui.column(this);
        int pad = Ui.dp(this, 20);
        box.setPadding(pad, 0, pad, 0);
        scroll.addView(box, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        final EditText from = ident(box, "From", leg.get("from"));
        final EditText to = ident(box, "To", leg.get("to"));
        final EditText dist = number(box, "Distance", "NM", leg.get("dist"));
        final EditText tc = number(box, "True course", "°T", leg.get("tc"));
        final EditText var = number(box, "Variation (east +, west −)", "°", leg.get("var"));
        LinearLayout.LayoutParams lp = Ui.wrap();
        lp.topMargin = Ui.dp(this, 12);
        box.addView(Ui.button(this, "Look up distance and course", v -> lookUp(from, to, dist, tc, var)), lp);
        final EditText alt = number(box, "Altitude", "FT", leg.get("alt"));
        final EditText wdir = number(box, "Wind from", "°T", leg.get("wdir"));
        final EditText wspd = number(box, "Wind speed", "KT", leg.get("wspd"));
        LinearLayout.LayoutParams lw = Ui.wrap();
        lw.topMargin = Ui.dp(this, 12);
        lw.bottomMargin = Ui.dp(this, 12);
        box.addView(Ui.button(this, "Use the upper winds", v -> upperWinds(from, to, alt, wdir, wspd)), lw);

        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(index >= 0 ? "Leg " + (index + 1) : "New leg")
                .setView(scroll)
                .setPositiveButton("Save", (d, w) -> {
                    EditText[] fields = {from, to, dist, tc, alt, wdir, wspd, var};
                    for (int i = 0; i < LEG_KEYS.length; i++) {
                        leg.put(LEG_KEYS[i], fields[i].getText().toString().trim().toUpperCase(Locale.US));
                    }
                    if (index >= 0) {
                        legs.set(index, leg);
                    } else {
                        legs.add(leg);
                    }
                    render();
                })
                .setNegativeButton("Cancel", null);
        if (index >= 0) {
            b.setNeutralButton("Remove", (d, w) -> {
                legs.remove(index);
                render();
            });
        }
        b.show();
    }

    private EditText ident(LinearLayout box, String label, String value) {
        EditText e = ToolActivity.field(this, box, label, "IDENT", false);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setText(value);
        return e;
    }

    private EditText number(LinearLayout box, String label, String unit, String value) {
        EditText e = ToolActivity.field(this, box, label, unit, true);
        e.setText(value);
        return e;
    }

    private void lookUp(EditText from, EditText to, EditText dist, EditText tc, EditText var) {
        AirportIndex.Entry a = App.entry(this, from.getText().toString().trim().toUpperCase(Locale.US));
        AirportIndex.Entry b = App.entry(this, to.getText().toString().trim().toUpperCase(Locale.US));
        if (a == null || b == null || Double.isNaN(a.lat) || Double.isNaN(b.lat)) {
            Toast.makeText(this, "Both must be Canadian or US aerodrome identifiers, e.g. CYWG.", Toast.LENGTH_LONG).show();
            return;
        }
        dist.setText(String.format(Locale.US, "%.0f", E6B.distance(a.lat, a.lon, b.lat, b.lon)));
        tc.setText(String.format(Locale.US, "%.0f", E6B.course(a.lat, a.lon, b.lat, b.lon)));
        double v = Double.isNaN(a.variation) ? b.variation : Double.isNaN(b.variation) ? a.variation
                : (a.variation + b.variation) / 2.0;
        if (!Double.isNaN(v)) {
            var.setText(String.format(Locale.US, "%.0f", v));
        }
    }

    /** Wind at the leg's altitude from the forecast stored for the departure (else the destination). */
    private void upperWinds(EditText from, EditText to, EditText alt, EditText wdir, EditText wspd) {
        double altitude = ToolActivity.number(alt);
        if (Double.isNaN(altitude)) {
            Toast.makeText(this, "Enter the altitude first.", Toast.LENGTH_SHORT).show();
            return;
        }
        for (EditText end : new EditText[]{from, to}) {
            String id = end.getText().toString().trim().toUpperCase(Locale.US);
            Station s = App.store(this).ids().contains(id) ? App.store(this).get(id) : null;
            Area.Winds w = s == null ? null : s.windsAt(App.now());
            double[] at = w == null ? null : w.at(altitude);
            if (at != null) {
                wdir.setText(String.format(Locale.US, "%.0f", at[0]));
                wspd.setText(String.format(Locale.US, "%.0f", at[1]));
                Toast.makeText(this, "Upper winds for " + w.site + ", valid " + Ui.dayHm(w.validFrom) + " to "
                        + Ui.dayHm(w.validTo), Toast.LENGTH_LONG).show();
                return;
            }
        }
        Toast.makeText(this, "No upper winds are stored for these aerodromes. Save one of them as a location first.",
                Toast.LENGTH_LONG).show();
    }
}
