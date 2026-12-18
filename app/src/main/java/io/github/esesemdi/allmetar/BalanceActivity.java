package io.github.esesemdi.allmetar;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.esesemdi.allmetar.core.Json;

/** Weight and balance: items with a weight and an arm; total weight, moment and centre of gravity. */
public final class BalanceActivity extends BaseActivity {
    private static final String KEY = "wb";
    private static final String[] STARTING_ITEMS = {"Empty aircraft", "Front seats", "Rear seats", "Fuel", "Baggage"};

    private final List<EditText[]> rows = new ArrayList<>();
    private LinearLayout items;
    private LinearLayout results;
    private EditText maxWeight;
    private EditText forward;
    private EditText aft;
    private boolean loading;
    private final TextWatcher watcher = new TextWatcher() {
        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {
        }

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {
        }

        @Override
        public void afterTextChanged(Editable s) {
            if (!loading) {
                compute();
            }
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout column = ToolActivity.frame(this, "Weight and balance");
        items = Ui.column(this);
        column.addView(items, Ui.fill());
        LinearLayout.LayoutParams lp = Ui.wrap();
        lp.topMargin = Ui.dp(this, 16);
        column.addView(Ui.button(this, "+ Add item", v -> {
            addRow("", "", "");
            compute();
        }), lp);

        column.addView(Ui.heading(this, "Limits"));
        maxWeight = ToolActivity.field(this, column, "Maximum weight", "", false);
        forward = ToolActivity.field(this, column, "Forward CG limit", "", true);
        aft = ToolActivity.field(this, column, "Aft CG limit", "", true);

        column.addView(Ui.heading(this, "Loaded"));
        results = Ui.column(this);
        column.addView(results, Ui.fill());

        loading = true;
        Map<String, Object> saved = null;
        try {
            saved = Json.obj(Json.parse(getSharedPreferences(ToolActivity.PREFS, Context.MODE_PRIVATE).getString(KEY, "")));
        } catch (RuntimeException e) {
            // nothing saved yet
        }
        List<Object> list = saved == null ? new ArrayList<>() : Json.arr(saved.get("items"));
        if (saved == null || !saved.containsKey("items")) {
            for (String name : STARTING_ITEMS) {
                addRow(name, "", "");
            }
        }
        for (Object o : list) {
            Map<String, Object> m = Json.obj(o);
            addRow(Json.str(m, "n", ""), Json.str(m, "w", ""), Json.str(m, "a", ""));
        }
        if (saved != null) {
            maxWeight.setText(Json.str(saved, "max", ""));
            forward.setText(Json.str(saved, "fwd", ""));
            aft.setText(Json.str(saved, "aft", ""));
        }
        maxWeight.addTextChangedListener(watcher);
        forward.addTextChangedListener(watcher);
        aft.addTextChangedListener(watcher);
        loading = false;
        compute();
    }

    private EditText input(String hint, String text, boolean number) {
        EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setTextColor(Ui.FG);
        e.setHintTextColor(Ui.FAINT);
        e.setHint(hint);
        e.setTextSize(number ? 16 : 14);
        if (number) {
            e.setTypeface(Typeface.MONOSPACE);
            e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        } else {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        }
        e.setText(text);
        e.addTextChangedListener(watcher);
        return e;
    }

    private void addRow(String name, String weight, String arm) {
        final LinearLayout box = Ui.column(this);
        box.setPadding(0, Ui.dp(this, 10), 0, 0);
        final EditText n = input("Item", name, false);
        final EditText w = input("WEIGHT", weight, true);
        final EditText a = input("ARM", arm, true);
        n.setContentDescription("Item name");
        w.setContentDescription("Weight of " + (name.isEmpty() ? "item" : name));
        a.setContentDescription("Arm of " + (name.isEmpty() ? "item" : name));
        final EditText[] row = {n, w, a};
        box.addView(n, Ui.fill());
        LinearLayout line = Ui.row(this);
        line.addView(w, Ui.weighted());
        line.addView(a, Ui.weighted());
        TextView remove = Ui.action(this, "×", v -> {
            rows.remove(row);
            items.removeView(box);
            compute();
        });
        remove.setTextSize(20);
        remove.setContentDescription("Remove item");
        line.addView(remove);
        box.addView(line, Ui.fill());
        rows.add(row);
        items.addView(box, Ui.fill());
    }

    private void compute() {
        double weight = 0;
        double moment = 0;
        boolean armMissing = false;
        List<Object> list = new ArrayList<>();
        for (EditText[] r : rows) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("n", r[0].getText().toString());
            m.put("w", r[1].getText().toString());
            m.put("a", r[2].getText().toString());
            list.add(m);
            double w = ToolActivity.number(r[1]);
            double a = ToolActivity.number(r[2]);
            if (Double.isNaN(w) || w == 0) {
                continue;
            }
            weight += w;
            if (Double.isNaN(a)) {
                armMissing = true;
            } else {
                moment += w * a;
            }
        }
        Map<String, Object> save = new LinkedHashMap<>();
        save.put("items", list);
        save.put("max", maxWeight.getText().toString());
        save.put("fwd", forward.getText().toString());
        save.put("aft", aft.getText().toString());
        getSharedPreferences(ToolActivity.PREFS, Context.MODE_PRIVATE).edit().putString(KEY, Json.write(save)).apply();

        results.removeAllViews();
        ToolActivity.resultRow(this, results, "Total weight", Tools.n(weight, 1));
        if (weight <= 0) {
            return;
        }
        if (armMissing) {
            ToolActivity.resultRow(this, results, "", "An item with weight has no arm");
            return;
        }
        double cg = moment / weight;
        ToolActivity.resultRow(this, results, "Total moment", Tools.n(moment, 1));
        ToolActivity.resultRow(this, results, "Centre of gravity", Tools.n(cg, 2));
        double max = ToolActivity.number(maxWeight);
        double fwd = ToolActivity.number(forward);
        double back = ToolActivity.number(aft);
        if (!Double.isNaN(max)) {
            ToolActivity.resultRow(this, results, "Weight", weight <= max ? Tools.n(max - weight, 1) + " BELOW MAXIMUM"
                    : Tools.n(weight - max, 1) + " OVER MAXIMUM");
        }
        if (!Double.isNaN(fwd) && cg < fwd) {
            ToolActivity.resultRow(this, results, "Balance", "AHEAD OF THE FORWARD LIMIT");
        } else if (!Double.isNaN(back) && cg > back) {
            ToolActivity.resultRow(this, results, "Balance", "BEHIND THE AFT LIMIT");
        } else if (!Double.isNaN(fwd) && !Double.isNaN(back)) {
            ToolActivity.resultRow(this, results, "Balance", "WITHIN THE LIMITS");
        }
    }
}
