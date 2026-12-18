package io.github.esesemdi.allmetar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.text.Layout;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.method.LinkMovementMethod;
import android.text.style.BackgroundColorSpan;
import android.text.style.ClickableSpan;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import io.github.esesemdi.allmetar.core.Airport;
import io.github.esesemdi.allmetar.core.AirportIndex;
import io.github.esesemdi.allmetar.core.Area;
import io.github.esesemdi.allmetar.core.Atis;
import io.github.esesemdi.allmetar.core.Category;
import io.github.esesemdi.allmetar.core.Conditions;
import io.github.esesemdi.allmetar.core.Decode;
import io.github.esesemdi.allmetar.core.E6B;
import io.github.esesemdi.allmetar.core.FireMap;
import io.github.esesemdi.allmetar.core.Freq;
import io.github.esesemdi.allmetar.core.History;
import io.github.esesemdi.allmetar.core.Imagery;
import io.github.esesemdi.allmetar.core.Metar;
import io.github.esesemdi.allmetar.core.Notam;
import io.github.esesemdi.allmetar.core.Note;
import io.github.esesemdi.allmetar.core.Obs;
import io.github.esesemdi.allmetar.core.Runway;
import io.github.esesemdi.allmetar.core.RunwayLayout;
import io.github.esesemdi.allmetar.core.Sky;
import io.github.esesemdi.allmetar.core.Station;
import io.github.esesemdi.allmetar.core.Store;
import io.github.esesemdi.allmetar.core.Sun;
import io.github.esesemdi.allmetar.core.Sync;
import io.github.esesemdi.allmetar.core.Taf;
import io.github.esesemdi.allmetar.core.TafFormat;
import io.github.esesemdi.allmetar.core.Watch;

/**
 * One location, on two pages: the aerodrome and its weather (forecast, reports, radar, charts,
 * upper winds, fires and smoke, and a week of history).
 */
public final class DetailActivity extends BaseActivity {
    static final String EXTRA_ID = "id";
    /** Optional: the page to open on (0 aerodrome, 1 weather). */
    static final String EXTRA_TAB = "tab";
    static final String FAA_NOTAM_SEARCH = "https://notams.aim.faa.gov/notamSearch/";

    private static final String PREFS = "ui";
    private static final String KEY_TAB = "tab";
    private static final String KEY_EDITING = "editing";
    private static final String[] TABS = {"AERODROME", "WEATHER"};
    private static final int WX = 1;
    /** Dates in the METAR history. */
    private static final int DATE = 0xFF7A7A7A;
    private static final int REQUEST_CHARTS = 7;

    private String id;
    private int tab;
    /** True while the aerodrome tab is in edit mode. */
    private boolean editing;
    private TextView nameView;
    private View dot;
    private TextView watchButton;
    private final TextView[] tabLabels = new TextView[TABS.length];
    private final View[] tabMarks = new View[TABS.length];
    private Pager pager;
    private final ScrollView[] scrolls = new ScrollView[TABS.length];
    private final LinearLayout[] pages = new LinearLayout[TABS.length];
    /** Pages whose content no longer matches the stored data. */
    private final boolean[] dirty = new boolean[TABS.length];
    /** The page that is being filled. */
    private LinearLayout content;
    private PopupWindow popup;
    private Pictures pictures;
    /** Each fills one picture view from what has been downloaded so far. */
    private final List<Runnable> radarAndCharts = new ArrayList<>();
    private final List<Runnable> aerodromeCharts = new ArrayList<>();
    /** What the user picked in the radar and GFA rows; null until then. */
    private String radarKind;
    private String radarFrame;
    private String gfaKind;
    private String gfaFrame;
    private String windsFrame;
    private String fireKind;
    private String fireFrame;
    /** True once the history on the weather page has been opened. */
    private boolean historyOpen;
    /** True once the fire and smoke part has been opened. */
    private boolean fireOpen;
    /** True once the raw reports have been opened. */
    private boolean reportsOpen;
    private PictureHistory pictureHistory;
    /** Pictures already handed to the history in this visit. */
    private final java.util.Set<String> handedOver = new java.util.HashSet<>();
    private int picturesCheckedAt;
    /** Chart pictures by file, kept across redraws so that a refresh does not blank them. */
    private final Map<String, PictureView> chartViews = new HashMap<>();
    private int chartsCheckedAt;
    /** Set by a long press so that lifting the finger does not also count as a tap on the word. */
    private boolean longPressed;

    private Station shown;
    private boolean shownBusy;
    private boolean shownEditing;
    private String shownImporting;
    private String shownPictures;
    private double shownVariation = Double.NaN;
    private List<Runway> shownPlaced;
    private final Runnable onChange = this::render;
    private final Runnable onPictures = this::picturesChanged;
    private final Runnable renderRest = () -> {
        for (int i = 0; i < TABS.length; i++) {
            renderPage(i);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        id = getIntent().getStringExtra(EXTRA_ID);
        if (id == null || App.store(this).get(id) == null) {
            startActivity(new Intent(this, MainActivity.class));
            finish();
            return;
        }
        tab = state != null ? state.getInt(KEY_TAB, 0)
                : getIntent().hasExtra(EXTRA_TAB) ? getIntent().getIntExtra(EXTRA_TAB, 0)
                : getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_TAB, 0);
        tab = Math.max(0, Math.min(tab, TABS.length - 1));
        editing = state != null && state.getBoolean(KEY_EDITING, false);

        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);
        Ui.fitSystemBars(root);

        LinearLayout bar = Ui.row(this);
        bar.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        TextView back = Ui.action(this, "‹", v -> goBack());
        back.setTextSize(24);
        back.setContentDescription("Back");
        bar.addView(back);
        LinearLayout titles = Ui.column(this);
        LinearLayout titleRow = Ui.row(this);
        TextView title = Ui.text(this, id, 19, Ui.FG, true);
        title.setTypeface(title.getTypeface(), Typeface.BOLD);
        titleRow.addView(title, Ui.wrap());
        dot = Ui.dot(this, Category.UNKNOWN, false);
        titleRow.addView(dot);
        titles.addView(titleRow, Ui.fill());
        nameView = Ui.oneLine(Ui.text(this, "", 12, Ui.DIM, false));
        titles.addView(nameView, Ui.fill());
        bar.addView(titles, Ui.weighted());
        watchButton = Ui.action(this, "WATCH", v -> startActivity(new Intent(this, WatchActivity.class)
                .putExtra(WatchActivity.EXTRA_ID, id)));
        bar.addView(watchButton);
        root.addView(bar, Ui.fill());

        LinearLayout tabs = Ui.row(this);
        for (int i = 0; i < TABS.length; i++) {
            final int index = i;
            LinearLayout cell = Ui.column(this);
            Ui.ripple(cell);
            TextView label = Ui.text(this, TABS[i], 12, Ui.DIM, false);
            label.setLetterSpacing(0.14f);
            label.setGravity(Gravity.CENTER);
            label.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 10));
            cell.addView(label, Ui.fill());
            View mark = new View(this);
            cell.addView(mark, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 2)));
            cell.setOnClickListener(v -> selectTab(index));
            tabLabels[i] = label;
            tabMarks[i] = mark;
            tabs.addView(cell, Ui.weighted());
        }
        root.addView(tabs, Ui.fill());
        root.addView(Ui.divider(this));


        pictures = Pictures.get(this);
        pictureHistory = PictureHistory.get(this);
        pager = new Pager(this);
        for (int i = 0; i < TABS.length; i++) {
            ScrollView scroll = new ScrollView(this);
            LinearLayout page = Ui.column(this);
            page.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 32));
            scroll.addView(page, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            if (i == 0) {
                // charts are loaded as they come near the screen
                scroll.setOnScrollChangeListener((v, x, y, oldX, oldY) -> {
                    if (Math.abs(y - chartsCheckedAt) > Ui.dp(this, 120)) {
                        chartsCheckedAt = y;
                        fillCharts();
                    }
                });
                page.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> page.post(this::fillCharts));
            } else {
                // radar, charts and the fire map are fetched once they come near the screen
                scroll.setOnScrollChangeListener((v, x, y, oldX, oldY) -> {
                    if (Math.abs(y - picturesCheckedAt) > Ui.dp(this, 120)) {
                        picturesCheckedAt = y;
                        fillPictures();
                    }
                });
                page.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> page.post(this::fillPictures));
            }
            scrolls[i] = scroll;
            pages[i] = page;
            pager.addView(new PullRefreshLayout(this, scroll, this::refresh));
        }
        content = pages[tab];
        pager.setPage(tab, false);
        pager.setListener(index -> {
            tab = index;
            getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_TAB, tab).apply();
            dismissPopup();
            render();
        });
        root.addView(pager, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (content == null) {
            return; // onCreate bailed out
        }
        App.addListener(onChange);
        pictures.addListener(onPictures);
        shown = null;
        render();
        Station s = App.store(this).get(id);
        if (s != null && !Sync.isBusy() && App.now() - s.metarAt > MainActivity.STALE_AFTER) {
            refresh();
        }
    }

    @Override
    protected void onStop() {
        App.removeListener(onChange);
        if (pictures != null) {
            pictures.removeListener(onPictures);
        }
        if (pager != null) {
            pager.removeCallbacks(renderRest);
        }
        dismissPopup();
        super.onStop();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt(KEY_TAB, tab);
        out.putBoolean(KEY_EDITING, editing);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (popup != null) {
            dismissPopup();
        } else if (editing && tab == 0) {
            editing = false;
            render();
        } else {
            super.onBackPressed();
        }
    }

    private void goBack() {
        if (isTaskRoot()) {
            startActivity(new Intent(this, MainActivity.class));
        }
        finish();
    }

    /** Pulled down: weather, NOTAMs and pictures are fetched again. */
    private void refresh() {
        App.refreshStation(this, id);
        Station s = App.store(this).get(id);
        if (s != null) {
            pictures.refresh(s);
        }
    }

    private void selectTab(int index) {
        pager.setPage(index, true);
    }

    // ------------------------------------------------------------ rendering

    private void render() {
        Station s = App.store(this).get(id);
        if (s == null) {
            finish();
            return;
        }
        boolean busy = Sync.isBusy();
        String importing = Charts.progress();
        if (importing == null) {
            importing = "";
        }
        importing += "#" + Charts.changes(); // also changes when an import was over in an instant
        if (s != shown || busy != shownBusy) {
            Arrays.fill(dirty, true);
        }
        // the variation turns runway numbers into true headings; it arrives a moment after the first draw
        AirportIndex.Entry entry = App.entry(this, id);
        double variation = entry == null ? Double.NaN : entry.variation;
        if (editing != shownEditing || !Objects.equals(importing, shownImporting)) {
            dirty[0] = true;
        }
        if (Double.compare(variation, shownVariation) != 0) {
            dirty[WX] = true; // the wind on the runways is drawn with it
        }
        // where the runways lie comes from the bundled table, also a moment after the first draw
        List<Runway> placed = App.bundledRunways(this, id);
        if (placed != shownPlaced) {
            dirty[WX] = true;
        }
        shownPlaced = placed;
        if (!Objects.equals(importing, shownImporting)) {
            chartViews.clear(); // another chart pack may have other pictures under the same names
        }
        shown = s;
        shownBusy = busy;
        shownEditing = editing;
        shownImporting = importing;
        shownVariation = variation;

        // What is going on is said in the line under the identifier: a line of its own would push
        // the page down and up again with every refresh.
        String progress = Charts.progress();
        nameView.setText(progress != null ? progress : busy ? "UPDATING\u2026" : s.name);
        Metar newest = s.latestMetar();
        Ui.paintDot(dot, newest == null ? Category.UNKNOWN : Category.ofMetar(newest.raw), !s.near.isEmpty());
        watchButton.setTextColor(s.watch.on ? Ui.yellow() : Ui.FG);
        for (int i = 0; i < TABS.length; i++) {
            tabLabels[i].setTextColor(i == tab ? Ui.FG : Ui.DIM);
            tabMarks[i].setBackgroundColor(i == tab ? Ui.FG : Ui.BG);
        }

        if (tab == WX) {
            // looking at the weather is what starts the look-up of its pictures
            String state = pictureState(pictures.index(s));
            if (!state.equals(shownPictures)) {
                dirty[WX] = true;
            }
        }
        renderPage(tab);
        if (tab == WX) {
            fillPictures();
        }
        // the neighbouring pages are filled right after, ready to be swiped to
        pager.removeCallbacks(renderRest);
        pager.post(renderRest);
    }

    private void renderPage(int index) {
        Station s = shown;
        if (s == null || !dirty[index] || isFinishing()) {
            return;
        }
        dirty[index] = false;
        if (index == tab) {
            dismissPopup();
        }
        content = pages[index];
        content.removeAllViews();
        long now = App.now();
        if (index == 0) {
            aerodromeCharts.clear();
            aerodrome(s, now, shownBusy);
        } else {
            radarAndCharts.clear();
            weather(s, now, shownBusy);
        }
    }

    private void fillPictures() {
        for (Runnable r : radarAndCharts) {
            r.run();
        }
    }

    /** Something about the pictures changed: a list arrived, a download finished or failed. */
    private void picturesChanged() {
        Station s = shown;
        if (s == null) {
            return;
        }
        if (!pictureState(pictures.peek(s)).equals(shownPictures)) {
            dirty[WX] = true;
            renderPage(WX);
        }
        fillCharts();
        fillPictures();
    }

    /** Changes whenever the page with the pictures has to be laid out again. */
    private static String pictureState(Pictures.Index ix) {
        return System.identityHashCode(ix.pics) + "/" + ix.busy + "/" + ix.error;
    }

    private TextView add(TextView t) {
        content.addView(t, Ui.fill());
        return t;
    }

    /** Room left above a section, so that the parts of a page stand clearly apart. */
    private int sectionGap() {
        return Ui.dp(this, content.getChildCount() == 0 ? 20 : 46);
    }

    /** The heading of a part of the page. */
    private TextView section(String title) {
        TextView t = Ui.heading(this, title);
        t.setPadding(0, sectionGap(), 0, Ui.dp(this, 10));
        return add(t);
    }

    private TextView note(String s) {
        TextView t = Ui.text(this, s, 13, Ui.DIM, false);
        t.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        return add(t);
    }

    private TextView warn(String s) {
        TextView t = Ui.text(this, "! " + s, 13, Ui.FG, false);
        t.setPadding(0, Ui.dp(this, 14), 0, 0);
        return add(t);
    }

    private TextView small(String s) {
        TextView t = Ui.text(this, s, 11, Ui.DIM, false);
        t.setLetterSpacing(0.1f);
        return add(t);
    }

    private TextView button(String label, View.OnClickListener l) {
        TextView b = Ui.button(this, label, l);
        LinearLayout.LayoutParams lp = Ui.wrap();
        lp.topMargin = Ui.dp(this, 12);
        content.addView(b, lp);
        return b;
    }

    private String pending(boolean busy) {
        return busy ? "Loading…" : "Not loaded yet. Pull down to refresh.";
    }

    // ------------------------------------------------------------ raw text whose words can be pressed

    /**
     * Raw report text; pressing a word explains it, a long press copies the whole report.
     * Pass the TAF itself for TAF text so its groups can be told apart.
     */
    private TextView words(final String text, float sp, int color, final int kind, Taf taf) {
        final TextView t = Ui.text(this, "", sp, color, true);
        t.setPadding(0, Ui.dp(this, 9), 0, Ui.dp(this, 9));
        // pilot reports run their fields together: those are taken apart so that each can be explained
        final int[][] ranges = kind == Decode.AREA ? Decode.areaRanges(text)
                : kind == Decode.ATIS ? Decode.atisRanges(text) : Decode.wordRanges(text);
        // an ATIS is read with its full stops, which mark its sentences, but they are not part of the words shown
        final int[][] whole = kind == Decode.ATIS ? Decode.wordRanges(text) : ranges;
        final String[] tokens = new String[ranges.length];
        SpannableString span = new SpannableString(text);
        for (int k = 0; k < ranges.length; k++) {
            tokens[k] = text.substring(whole[k][0], whole[k][1]);
            final int index = k;
            span.setSpan(new ClickableSpan() {
                @Override
                public void onClick(View widget) {
                    if (longPressed) {
                        longPressed = false;
                        return;
                    }
                    explain(t, tokens, ranges, index, kind);
                }

                @Override
                public void updateDrawState(TextPaint paint) {
                    // leave the word looking like the rest of the report
                }
            }, ranges[k][0], ranges[k][1], Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        Watch watch = shown == null ? Watch.none() : shown.watch;
        if (kind == Decode.METAR) {
            ReportStyle.markMetar(span, text, watch);
        } else if (kind == Decode.TAF && taf != null) {
            ReportStyle.markTaf(span, text, taf.validFrom, taf.validTo, watch);
        }
        t.setText(span, TextView.BufferType.SPANNABLE);
        t.setMovementMethod(LinkMovementMethod.getInstance());
        t.setHighlightColor(0);
        t.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                longPressed = false;
            }
            return false;
        });
        t.setOnLongClickListener(v -> {
            longPressed = true;
            copy(text);
            return true;
        });
        return add(t);
    }

    /** Something a screen knows about a word of a report beyond what the word itself says. */
    private interface More {
        /** A sentence or two to add to the word's explanation, or null. */
        String of(String word);
    }

    private void copy(String text) {
        ClipboardManager clipboard = getSystemService(ClipboardManager.class);
        if (clipboard == null) {
            return;
        }
        clipboard.setPrimaryClip(ClipData.newPlainText("AllMetar", text));
        if (Build.VERSION.SDK_INT < 33) { // newer Android versions show their own confirmation
            Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show();
        }
    }

    private void dismissPopup() {
        PopupWindow p = popup;
        popup = null;
        if (p != null) {
            try {
                p.dismiss();
            } catch (RuntimeException ignored) {
                // window already gone
            }
        }
    }

    /** Shows a small box above (or below) the pressed word with its meaning. */
    private void explain(TextView view, String[] tokens, int[][] ranges, int index, int kind) {
        dismissPopup();
        Layout layout = view.getLayout();
        if (layout == null || !(view.getText() instanceof Spannable)) {
            return;
        }
        Decode.Hit hit = Decode.decode(kind, tokens, index);
        int from = hit == null ? index : hit.from;
        int to = hit == null ? index : hit.to;
        StringBuilder heading = new StringBuilder();
        for (int k = from; k <= to; k++) {
            heading.append(k > from ? " " : "").append(view.getText().subSequence(ranges[k][0], ranges[k][1]));
        }
        // what the screen itself can add to a word: the altitudes worked out from the current METAR
        String more = view.getTag() instanceof More ? ((More) view.getTag()).of(tokens[index]) : null;
        final String meaning = hit == null ? more : more == null ? hit.text : hit.text + "\n\n" + more;

        final Spannable text = (Spannable) view.getText();
        final BackgroundColorSpan back = new BackgroundColorSpan(Ui.DIM);
        final ForegroundColorSpan fore = new ForegroundColorSpan(Ui.BG);
        text.setSpan(back, ranges[from][0], ranges[to][1], Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(fore, ranges[from][0], ranges[to][1], Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

        int margin = Ui.dp(this, 12);
        int pad = Ui.dp(this, 12);
        int windowWidth = getWindow().getDecorView().getWidth();
        int windowHeight = getWindow().getDecorView().getHeight();
        int maxWidth = Math.min(windowWidth - 2 * margin, Ui.dp(this, 340));

        LinearLayout box = Ui.column(this);
        GradientDrawable frame = new GradientDrawable();
        frame.setColor(Ui.BG);
        frame.setStroke(Math.max(1, Ui.dp(this, 1)), Ui.FG);
        box.setBackground(frame);
        box.setPadding(pad, pad, pad, pad);
        TextView head = Ui.text(this, heading, 13, Ui.FG, true);
        head.setTypeface(head.getTypeface(), Typeface.BOLD);
        head.setMaxWidth(maxWidth - 2 * pad);
        box.addView(head, Ui.wrap());
        TextView body = Ui.text(this, meaning == null ? "No decode for this word." : meaning, 13,
                meaning == null ? Ui.DIM : Ui.FG, false);
        body.setMaxWidth(maxWidth - 2 * pad);
        body.setPadding(0, Ui.dp(this, 6), 0, 0);
        box.addView(body, Ui.wrap());
        box.measure(View.MeasureSpec.makeMeasureSpec(maxWidth, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int boxWidth = box.getMeasuredWidth();
        int boxHeight = box.getMeasuredHeight();

        int[] at = new int[2];
        view.getLocationInWindow(at);
        int line = layout.getLineForOffset(ranges[index][0]);
        int wordX = at[0] + view.getTotalPaddingLeft() + (int) layout.getPrimaryHorizontal(ranges[index][0]);
        int lineTop = at[1] + view.getTotalPaddingTop() + layout.getLineTop(line);
        int lineBottom = at[1] + view.getTotalPaddingTop() + layout.getLineBottom(line);
        int[] area = new int[2];
        scrolls[tab].getLocationInWindow(area);
        int gap = Ui.dp(this, 6);
        int x = Math.max(margin, Math.min(wordX, windowWidth - boxWidth - margin));
        int y = lineTop - boxHeight - gap;
        if (y < area[1]) {
            y = lineBottom + gap;
        }
        y = Math.max(margin, Math.min(y, windowHeight - boxHeight - margin));

        // Exact size: a wrap-content window is laid out narrower than this measurement on some
        // devices, which would re-wrap the text and make the box taller than the space reserved.
        final PopupWindow p = new PopupWindow(box, boxWidth, boxHeight, false);
        p.setBackgroundDrawable(new ColorDrawable(0));
        p.setOutsideTouchable(true);
        p.setOnDismissListener(() -> {
            text.removeSpan(back);
            text.removeSpan(fore);
            if (popup == p) {
                popup = null;
            }
        });
        box.setOnClickListener(v -> dismissPopup());
        try {
            p.showAtLocation(view, Gravity.NO_GRAVITY, x, y);
            popup = p;
        } catch (RuntimeException e) {
            text.removeSpan(back);
            text.removeSpan(fore);
        }
    }

    // ------------------------------------------------------------ AERODROME

    private void aerodrome(final Station s, long now, boolean busy) {
        Airport a = s.airport;
        if (a != null) {
            TextView n = Ui.text(this, a.name, 16, Ui.FG, false);
            n.setPadding(0, Ui.dp(this, 18), 0, Ui.dp(this, 2));
            add(n);
            StringBuilder sb = new StringBuilder(a.place());
            if (!a.country.isEmpty()) {
                sb.append(sb.length() > 0 ? " · " : "").append(a.country);
            }
            if (!a.others.isEmpty()) {
                sb.append(sb.length() > 0 ? " · " : "").append(a.others.replace(" ", " / "));
            }
            note(sb.toString());
        } else {
            TextView n = Ui.text(this, "Not in the built-in aerodrome list. Use EDIT to enter its data yourself.",
                    13, Ui.DIM, false);
            n.setPadding(0, Ui.dp(this, 18), 0, 0);
            add(n);
        }
        StringBuilder geo = new StringBuilder();
        String elev = s.elevFt();
        if (!elev.isEmpty()) {
            geo.append("ELEV ").append(elev).append(" FT").append(s.elevEdit != null ? " (YOURS)" : "");
        }
        String pos = a == null ? "" : position(a.lat, a.lon);
        if (!pos.isEmpty()) {
            geo.append(geo.length() > 0 ? "  ·  " : "").append(pos);
        }
        if (geo.length() > 0) {
            small(geo.toString());
        }

        button(editing ? "Done editing" : "Edit aerodrome data", v -> {
            editing = !editing;
            render();
        });
        if (editing) {
            line("ELEVATION", elev.isEmpty() ? "not set" : elev + " FT", "", false, v -> editElevation(s));
        }

        section("Frequencies");
        List<Freq> freqs = s.freqs();
        for (final Freq f : freqs) {
            String d = f.desc == null ? "" : f.desc;
            if (d.equalsIgnoreCase(f.type)) {
                d = "";
            }
            line(f.type, f.mhzFormatted(), d, f.mine, editing ? v -> editFreq(s, f) : null);
        }
        if (freqs.isEmpty()) {
            note("None on file.");
        }
        if (editing) {
            button("+ Add frequency", v -> editFreq(s, null));
        }

        section("Runways");
        List<Runway> runways = s.runways();
        for (final Runway r : runways) {
            StringBuilder sb = new StringBuilder();
            if (!r.lengthFt.isEmpty()) {
                sb.append(r.lengthFt);
                if (!r.widthFt.isEmpty()) {
                    sb.append(" × ").append(r.widthFt);
                }
                sb.append(" FT");
            }
            if (!r.surface.isEmpty()) {
                sb.append(sb.length() > 0 ? "  " : "").append(r.surface);
            }
            if (r.lighted) {
                sb.append(sb.length() > 0 ? "  " : "").append("LGT");
            }
            if (r.closed) {
                sb.append(sb.length() > 0 ? "  " : "").append("CLOSED");
            }
            TextView[] cells = line(r.designator(), sb.toString(), "", r.mine,
                    editing ? v -> editRunway(s, r) : null);
            if (r.closed) {
                cells[0].setTextColor(Ui.DIM);
                cells[1].setTextColor(Ui.DIM);
            }
        }
        if (runways.isEmpty()) {
            note("None on file.");
        }
        if (editing) {
            button("+ Add runway", v -> editRunway(s, null));
        } else {
            daylight(s, now);
        }

        aerodromeCharts(s);

        for (final Note n : s.notes) {
            section(n.header.isEmpty() ? "Note" : n.header);
            TextView body = Ui.text(this, n.text, 14, Ui.FG, false);
            body.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 2));
            if (editing) {
                Ui.ripple(body);
                body.setOnClickListener(v -> editNote(s, n));
            } else {
                body.setTextIsSelectable(true);
            }
            add(body);
        }
        if (editing) {
            section("Your own fields");
            note("Add anything you want to keep with this aerodrome: circuit, fuel, phone numbers, procedures.");
            button("+ Add field", v -> editNote(s, null));
            if (s.hasEdits()) {
                TextView reset = button("Reset to built-in data", v -> confirmReset());
                ((LinearLayout.LayoutParams) reset.getLayoutParams()).topMargin = Ui.dp(this, 28);
            }
        }

        TextView src = small(a != null
                ? "BUILT-IN FREQUENCIES AND RUNWAYS: OURAIRPORTS (COMMUNITY DATA). LINES MARKED YOURS WERE ENTERED BY YOU. VERIFY IN THE CFS / CHART SUPPLEMENT."
                : "LINES MARKED YOURS WERE ENTERED BY YOU. VERIFY IN THE CFS / CHART SUPPLEMENT.");
        src.setPadding(0, Ui.dp(this, 20), 0, 0);

        notams(s, now, busy);
    }

    // ------------------------------------------------------------ what the latest report means here

    private static double number(String s) {
        try {
            return s == null || s.trim().isEmpty() ? Double.NaN : Double.parseDouble(s.trim());
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    /**
     * The current METAR: the cloud layers drawn with the ceiling marked, the wind blowing across
     * the runways with what it means for each of them, and then the report as it was sent, each
     * word of which explains itself when pressed.
     */
    private void currentMetar(Station s, long now, boolean busy) {
        section("Current METAR");
        Metar m = s.latestMetar();
        if (m == null) {
            note(s.metarAt == 0 ? pending(busy) : "No METAR reported for this location or any within 60 NM.");
            return;
        }
        small((s.near.isEmpty() ? "" : "NEAREST METAR  \u00b7  " + s.near + "  " + s.nearInfo + "  \u00b7  ")
                + "OBSERVED " + Ui.dayHm(m.obs));
        if (now - m.obs > MainActivity.OLD_METAR) {
            warn("This METAR is " + Ui.age(m.obs, now).toLowerCase(Locale.US) + " old.");
        }
        Obs o = Obs.of(m.raw);
        Conditions c = null;
        try {
            c = Conditions.ofMetar(m.raw);
        } catch (RuntimeException e) {
            // drawn without what cannot be read
        }

        // 1. the sky
        Sky sky = Sky.of(m.raw);
        if (!sky.layers.isEmpty()) {
            boolean low = c != null && c.hasCeiling() && c.ceilingFt < 500;
            LinearLayout.LayoutParams lp = Ui.fill();
            lp.topMargin = Ui.dp(this, 14);
            content.addView(new CloudView(this, sky, low ? Ui.red() : Ui.FG), lp);
        }

        // 2. the wind on the runways: where they lie when that is known, otherwise through the
        // middle on their numbers, turned true with the variation in whole degrees as by hand
        double variation = Double.isNaN(shownVariation) ? Double.NaN : Math.rint(shownVariation);
        RunwayLayout layout = RunwayLayout.of(s.runways(), shownPlaced, variation);
        boolean blowing = o.windKt > 0 && o.windDir >= 0;
        if (!layout.strips.isEmpty() || blowing) {
            LinearLayout.LayoutParams lp = Ui.fill();
            lp.topMargin = Ui.dp(this, 18);
            content.addView(new RunwayCompass(this, layout, blowing ? o.windDir : Double.NaN, o.windKt, o.gustKt), lp);
        }
        if (blowing) {
            for (RunwayLayout.Strip strip : layout.strips) {
                // the end that faces the wind
                String end = strip.lowEnd;
                double heading = strip.heading;
                boolean hasLow = RunwayLayout.number(strip.lowEnd) >= 0;
                boolean hasHigh = RunwayLayout.number(strip.highEnd) >= 0;
                if (!hasLow || (E6B.headwind(heading, o.windDir, o.windKt) < 0 && hasHigh)) {
                    end = strip.highEnd;
                    heading = E6B.norm(heading + 180);
                }
                runwayWind(end, heading, o.windDir, o.windKt, "");
                if (o.gustKt > o.windKt) {
                    runwayWind("", heading, o.windDir, o.gustKt, " IN GUSTS");
                }
            }
            if (!layout.strips.isEmpty() && !layout.real) {
                long v = Double.isNaN(variation) ? 0 : Math.round(Math.abs(variation));
                small(Double.isNaN(variation) ? "VARIATION UNKNOWN: RUNWAY NUMBERS TAKEN AS TRUE"
                        : v == 0 ? "NO VARIATION" : "VARIATION " + v + "\u00b0" + (variation > 0 ? "E" : "W"))
                        .setPadding(0, Ui.dp(this, 6), 0, 0);
            }
        }

        // 3. the report itself; pressing a word explains it, and the altimeter setting and the
        // temperature also say the pressure and the density altitude they give here
        View gap = new View(this);
        content.addView(gap, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 10)));
        TextView raw = words(m.raw, 13, Ui.FG, Decode.METAR, null);
        final double elev = number(s.elevFt());
        final double altimeter = o.altimeter;
        final int temp = o.tempC;
        if (!Double.isNaN(elev) && !Double.isNaN(altimeter)) {
            final double pa = E6B.pressureAltitude(elev, altimeter);
            raw.setTag((More) word -> {
                if (word.matches("[AQ]\\d{4}=?")) {
                    return "Pressure altitude here (elevation " + Tools.n(elev, 0) + " ft): " + Tools.n(pa, 0) + " ft.";
                }
                if (temp != Conditions.NO_TEMP && word.matches("M?\\d{2}/(M?\\d{2})?=?")) {
                    return "Density altitude here: " + Tools.n(E6B.densityAltitude(pa, temp), 0) + " ft.";
                }
                return null;
            });
        }
    }

    /**
     * The ATIS as text where it can be read (the digital ATIS of large US airports); for a
     * Canadian aerodrome that has an ATIS, the way to NAV CANADA's page, the one place its text
     * is published.
     */
    private void atis(Station s, long now) {
        if (!s.atis.isEmpty()) {
            section("ATIS");
            if (s.atisAt > 0 && now - s.atisAt > 2 * 3600) {
                warn("Read " + Ui.age(s.atisAt, now).toLowerCase(Locale.US) + " ago: it will have changed since.");
            }
            for (int i = 0; i < s.atis.size(); i++) {
                Atis.Item a = s.atis.get(i);
                TextView title = small(a.title());
                if (i > 0) {
                    title.setPadding(0, Ui.dp(this, 14), 0, 0);
                }
                words(a.text, 13, Ui.FG, Decode.ATIS, null);
            }
            return;
        }
        if (!"CA".equals(s.country())) {
            return;
        }
        String frequency = null;
        for (Freq f : s.freqs()) {
            if (f.type.toUpperCase(Locale.US).contains("ATIS")) {
                frequency = f.mhz;
                break;
            }
        }
        if (frequency == null) {
            return;
        }
        section("ATIS");
        note("On " + frequency + " MHz. NAV CANADA publishes its text only on the NC-AeroView site.");
        button("Open NC-AeroView", v -> openUrl(Atis.NAV_CANADA_PAGE));
    }

    private void runwayWind(String end, double heading, double windFrom, double speed, String suffix) {
        long head = Math.round(E6B.headwind(heading, windFrom, speed));
        double cross = E6B.crosswind(heading, windFrom, speed);
        long x = Math.round(Math.abs(cross));
        String side = !suffix.isEmpty() ? suffix : x == 0 ? "" : cross > 0 ? " FROM RIGHT" : " FROM LEFT";
        line(end.isEmpty() ? "" : "RWY " + end, (head >= 0 ? "HEAD " : "TAIL ") + Math.abs(head) + " KT",
                "CROSS " + x + " KT" + side, false, null);
    }

    /** The day at the aerodrome as a bar, with sunrise and sunset above it and civil twilight below. */
    private void daylight(Station s, long now) {
        double[] at = s.position();
        if (at == null) {
            return;
        }
        Sun sun = Sun.of(at[0], at[1], now);
        section("Daylight");
        // the bar runs from one solar midnight to the next, so that the day sits in its middle
        long noon = sun.sunrise != 0 && sun.sunset != 0 ? (sun.sunrise + sun.sunset) / 2
                : sun.dawn != 0 && sun.dusk != 0 ? (sun.dawn + sun.dusk) / 2
                : Math.floorDiv(now + Math.round(at[1] * 240.0), 86400L) * 86400L + 43200L - Math.round(at[1] * 240.0);
        content.addView(sunTimes("SUNRISE", sun.sunrise, "SUNSET", sun.sunset), Ui.fill());
        content.addView(new DaylightBar(this, sun, noon - 43200L, now), Ui.fill());
        content.addView(sunTimes("TWILIGHT", sun.dawn, "TWILIGHT", sun.dusk), Ui.fill());
        if (sun.sunrise == 0) {
            note(sun.upAllDay ? "The sun stays up all day." : "The sun stays down all day.");
        } else if (sun.dawn == 0) {
            note("Twilight lasts all night.");
        }
    }

    /** Two times, one at each end of the daylight bar; UTC and, unless that is the same, the phone's time. */
    private View sunTimes(String left, long leftTime, String right, long rightTime) {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        String[] names = {left, right};
        long[] times = {leftTime, rightTime};
        ZoneId zone = ZoneId.systemDefault();
        DateTimeFormatter local = DateTimeFormatter.ofPattern("HH:mm zzz", Locale.US).withZone(zone);
        for (int i = 0; i < 2; i++) {
            LinearLayout cell = Ui.column(this);
            int side = i == 0 ? Gravity.START : Gravity.END;
            TextView name = Ui.text(this, names[i], 10, Ui.DIM, false);
            name.setLetterSpacing(0.12f);
            name.setGravity(side);
            cell.addView(name, Ui.fill());
            String value = "";
            if (times[i] != 0) {
                Instant when = Instant.ofEpochSecond(times[i]);
                boolean utc = zone.getRules().getOffset(when).getTotalSeconds() == 0;
                value = Ui.hhmm(times[i]) + (utc ? "" : "  \u00b7  " + local.format(when));
            }
            TextView time = Ui.text(this, value.isEmpty() ? "\u2013" : value, 13, Ui.FG, true);
            time.setGravity(side);
            cell.addView(time, Ui.fill());
            row.addView(cell, Ui.weighted());
        }
        return row;
    }

    private static String position(String lat, String lon) {
        try {
            double la = Double.parseDouble(lat);
            double lo = Double.parseDouble(lon);
            return String.format(Locale.US, "%.4f%s %.4f%s", Math.abs(la), la >= 0 ? "N" : "S",
                    Math.abs(lo), lo >= 0 ? "E" : "W");
        } catch (NumberFormatException e) {
            return "";
        }
    }

    /** One three-column line of aerodrome data; returns its first two text views. */
    private TextView[] line(String first, String second, String rest, boolean mine, View.OnClickListener onClick) {
        LinearLayout row = Ui.row(this);
        row.setGravity(Gravity.TOP);
        row.setPadding(0, Ui.dp(this, 7), 0, Ui.dp(this, 7));
        TextView a = Ui.text(this, first, 13, Ui.FG, true);
        row.addView(a, new LinearLayout.LayoutParams(Ui.dp(this, 92), ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView b = Ui.text(this, second, 13, Ui.FG, true);
        boolean wide = rest.isEmpty();
        row.addView(b, wide ? Ui.weighted()
                : new LinearLayout.LayoutParams(Ui.dp(this, 84), ViewGroup.LayoutParams.WRAP_CONTENT));
        if (!wide) {
            row.addView(Ui.text(this, rest, 12, Ui.DIM, false), Ui.weighted());
        }
        if (mine) {
            TextView tag = Ui.text(this, "YOURS", 10, Ui.DIM, false);
            tag.setLetterSpacing(0.1f);
            tag.setPadding(Ui.dp(this, 8), Ui.dp(this, 2), 0, 0);
            row.addView(tag, Ui.wrap());
        }
        if (onClick != null) {
            TextView arrow = Ui.text(this, "›", 16, Ui.DIM, false);
            arrow.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 2), 0);
            row.addView(arrow, Ui.wrap());
            row.setOnClickListener(onClick);
            Ui.ripple(row);
        }
        content.addView(row, Ui.fill());
        return new TextView[]{a, b};
    }

    // ------------------------------------------------------------ editing

    private EditText input(LinearLayout box, String hint, String value, int type) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value == null ? "" : value);
        e.setInputType(type);
        if ((type & InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0) {
            e.setMinLines(3);
            e.setGravity(Gravity.TOP | Gravity.START);
        } else {
            e.setSingleLine(true);
        }
        box.addView(e, Ui.fill());
        return e;
    }

    private LinearLayout form() {
        LinearLayout box = Ui.column(this);
        int pad = Ui.dp(this, 20);
        box.setPadding(pad, Ui.dp(this, 8), pad, 0);
        return box;
    }

    private static String value(EditText e) {
        return e.getText().toString().trim();
    }

    private void change(Store.Change change) {
        App.store(this).update(id, change);
        App.notifyChanged(this);
    }

    private void editFreq(Station s, final Freq old) {
        LinearLayout box = form();
        final EditText label = input(box, "Label, e.g. ATF", old == null ? "" : old.type,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        final EditText mhz = input(box, "Frequency in MHz, e.g. 123.2", old == null ? "" : old.mhz,
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        final EditText desc = input(box, "Description (optional)",
                old == null || old.desc.equalsIgnoreCase(old.type) ? "" : old.desc,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(old == null ? "Add frequency" : "Edit frequency")
                .setView(box)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> {
                    final String l = value(label).toUpperCase(Locale.US);
                    final String f = value(mhz);
                    final String ds = value(desc);
                    if (l.isEmpty() || f.isEmpty()) {
                        Toast.makeText(this, "Not saved: enter a label and a frequency.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    change(e -> {
                        List<Freq> list = e.editableFreqs();
                        Freq next = new Freq(l, ds, f, true);
                        int at = old == null ? -1 : list.indexOf(old);
                        if (at >= 0) {
                            list.set(at, next);
                        } else {
                            list.add(next);
                        }
                    });
                });
        if (old != null) {
            b.setNeutralButton("Remove", (d, w) -> change(e -> e.editableFreqs().remove(old)));
        }
        b.show();
    }

    private void editRunway(Station s, final Runway old) {
        LinearLayout box = form();
        final EditText ends = input(box, "Runway, e.g. 18/36", old == null ? "" : old.designator(),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        final EditText length = input(box, "Length in feet", old == null ? "" : old.lengthFt,
                InputType.TYPE_CLASS_NUMBER);
        final EditText width = input(box, "Width in feet", old == null ? "" : old.widthFt,
                InputType.TYPE_CLASS_NUMBER);
        final EditText surface = input(box, "Surface, e.g. ASPHALT", old == null ? "" : old.surface,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        final CheckBox lighted = new CheckBox(this);
        lighted.setText("Lighted");
        lighted.setChecked(old != null && old.lighted);
        box.addView(lighted, Ui.fill());
        final CheckBox closed = new CheckBox(this);
        closed.setText("Closed");
        closed.setChecked(old != null && old.closed);
        box.addView(closed, Ui.fill());
        ScrollView wrap = new ScrollView(this);
        wrap.addView(box);
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(old == null ? "Add runway" : "Edit runway")
                .setView(wrap)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> {
                    String designator = value(ends).toUpperCase(Locale.US).replace(" ", "");
                    if (designator.isEmpty()) {
                        Toast.makeText(this, "Not saved: enter the runway, e.g. 18/36.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    int slash = designator.indexOf('/');
                    final String low = slash < 0 ? designator : designator.substring(0, slash);
                    final String high = slash < 0 ? "" : designator.substring(slash + 1);
                    final Runway next = new Runway(low, high, value(length), value(width),
                            value(surface).toUpperCase(Locale.US), lighted.isChecked(), closed.isChecked(), true);
                    change(e -> {
                        List<Runway> list = e.editableRunways();
                        int at = old == null ? -1 : list.indexOf(old);
                        if (at >= 0) {
                            list.set(at, next);
                        } else {
                            list.add(next);
                        }
                    });
                });
        if (old != null) {
            b.setNeutralButton("Remove", (d, w) -> change(e -> e.editableRunways().remove(old)));
        }
        b.show();
    }

    private void editElevation(Station s) {
        LinearLayout box = form();
        final EditText feet = input(box, "Elevation in feet", s.elevFt(), InputType.TYPE_CLASS_NUMBER);
        new AlertDialog.Builder(this)
                .setTitle("Elevation")
                .setView(box)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> {
                    final String v = value(feet);
                    change(e -> {
                        boolean same = e.airport != null && e.airport.elevFt.equals(v);
                        e.elevEdit = v.isEmpty() || same ? null : v;
                    });
                })
                .show();
    }

    private void editNote(Station s, final Note old) {
        LinearLayout box = form();
        final EditText header = input(box, "Heading, e.g. Circuit", old == null ? "" : old.header,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        final EditText text = input(box, "Text", old == null ? "" : old.text,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                        | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        ScrollView wrap = new ScrollView(this);
        wrap.addView(box);
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(old == null ? "Add field" : "Edit field")
                .setView(wrap)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> {
                    final String h = value(header);
                    final String t = value(text);
                    if (h.isEmpty() && t.isEmpty()) {
                        Toast.makeText(this, "Not saved: the field is empty.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    change(e -> {
                        Note next = new Note(h, t);
                        int at = old == null ? -1 : e.notes.indexOf(old);
                        if (at >= 0) {
                            e.notes.set(at, next);
                        } else {
                            e.notes.add(next);
                        }
                    });
                });
        if (old != null) {
            b.setNeutralButton("Remove", (d, w) -> change(e -> e.notes.remove(old)));
        }
        b.show();
    }

    private void confirmReset() {
        new AlertDialog.Builder(this)
                .setTitle("Reset to built-in data?")
                .setMessage("Your changes to the frequencies, runways and elevation of " + id
                        + " will be discarded. Fields you added yourself are kept.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Reset", (d, w) -> change(Station.Edit::resetToBuiltIn))
                .show();
    }

    // ------------------------------------------------------------ NOTAMs

    private void notams(Station s, long now, boolean busy) {
        String country = s.country();
        if (!"CA".equals(country)) {
            section("NOTAMs");
            if ("US".equals(country)) {
                note("US NOTAMs can't be shown in the app: the FAA does not offer an open NOTAM feed. "
                        + "Look up " + s.id + " on the FAA NOTAM Search site.");
                button("Open FAA NOTAM Search", v -> openUrl(FAA_NOTAM_SEARCH));
            } else {
                note("NOTAMs are available in the app for Canadian aerodromes only.");
            }
            return;
        }

        int atAerodrome = 0;
        for (Notam n : s.notams) {
            if (n.aerodrome) {
                atAerodrome++;
            }
        }
        section(s.notamAt > 0 ? "NOTAMs · " + s.notams.size() : "NOTAMs");
        if (s.notamError != null) {
            TextView w = warn("NOTAM update failed: " + s.notamError
                    + (s.notamAt > 0 ? ". Showing NOTAMs as of " + Ui.dayHm(s.notamAt) + "." : "."));
            w.setPadding(0, 0, 0, Ui.dp(this, 8));
        }
        if (s.notamAt == 0) {
            if (s.notamError == null) {
                note(pending(busy));
            }
            return;
        }
        small("NAV CANADA · AS OF " + Ui.dayHm(s.notamAt));
        if (s.notams.isEmpty()) {
            note("No NOTAMs returned for this aerodrome.");
            return;
        }
        boolean inArea = false;
        boolean first = true;
        if (atAerodrome > 0) {
            subheading("AERODROME · " + atAerodrome);
        }
        for (Notam n : s.notams) {
            if (!n.aerodrome && !inArea) {
                inArea = true;
                first = true;
                subheading("FIR / AREA · " + (s.notams.size() - atAerodrome));
            }
            if (!first) {
                content.addView(Ui.divider(this));
            }
            first = false;
            words(n.raw, 12, Ui.FG, Decode.NOTAM, null);
        }
    }

    private void subheading(String s) {
        TextView t = Ui.text(this, s, 11, Ui.FG, false);
        t.setLetterSpacing(0.14f);
        t.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 2));
        add(t);
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "No browser available.", Toast.LENGTH_SHORT).show();
        }
    }

    // ------------------------------------------------------------ WX: TAF, then everything else newest first

    /**
     * One line of the weather page: a METAR, an area report, a picture kept from the past, or an
     * hour nothing was reported for.
     */
    private static final class Report {
        final long time;
        final Metar metar;
        final Area.Item item;
        final PictureHistory.Entry picture;

        Report(long time, Metar metar, Area.Item item) {
            this.time = time;
            this.metar = metar;
            this.item = item;
            this.picture = null;
        }

        Report(long time, PictureHistory.Entry picture) {
            this.time = time;
            this.metar = null;
            this.item = null;
            this.picture = picture;
        }
    }

    /**
     * A heading that opens and closes what is under it. Returns whether it is open; a tap turns
     * it over and draws the page again.
     */
    private boolean fold(String title, boolean open, final Runnable turn) {
        return fold(title, title, open, turn);
    }

    /** @param name what the fold is called for the screen reader, when the title carries more than its name */
    private boolean fold(String title, String name, boolean open, final Runnable turn) {
        LinearLayout fold = Ui.row(this);
        fold.setPadding(0, sectionGap() - Ui.dp(this, 16), 0, Ui.dp(this, 4));
        Ui.ripple(fold);
        TextView heading = Ui.heading(this, title);
        heading.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 10));
        fold.addView(heading, Ui.weighted());
        TextView sign = Ui.text(this, open ? "\u2212" : "+", 20, Ui.DIM, false);
        sign.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 4), 0);
        fold.addView(sign, Ui.wrap());
        fold.setContentDescription((open ? "Close " : "Open ") + name.toLowerCase(Locale.US));
        fold.setOnClickListener(v -> {
            turn.run();
            relay(WX);
        });
        content.addView(fold, Ui.fill());
        return open;
    }

    private static void newestFirst(List<Report> list) {
        Collections.sort(list, (a, b) -> Long.compare(b.time, a.time));
    }

    /** True while a SIGMET, AIRMET or pilot report is still being issued and has not run out. */
    private static boolean current(Station s, Area.Item item, long now) {
        if (item.validTo == 0 && now - item.time > 12 * 3600) {
            return false; // a pilot report that old says little about now, even if it is still listed
        }
        return s.areaAt > 0 && item.lastSeen >= s.areaAt && (item.validTo == 0 || item.validTo > now);
    }

    private void weather(final Station s, long now, boolean busy) {
        if (s.wxError != null) {
            warn("Weather update failed: " + s.wxError
                    + (s.metarAt > 0 ? ". Showing data as of " + Ui.dayHm(s.metarAt) + "." : "."));
        }
        section("TAF");
        Taf cur = s.latestTaf();
        if (cur == null) {
            note(s.tafAt == 0 ? pending(busy) : "No TAF issued for this aerodrome or any within 100 NM.");
        } else {
            if (cur.validTo > 0 && cur.validTo < now) {
                TextView w = warn("Expired " + Ui.dayHm(cur.validTo) + " and no newer TAF has been issued.");
                w.setPadding(0, 0, 0, Ui.dp(this, 6));
            }
            small((s.nearTaf.isEmpty() ? "" : "NEAREST TAF  \u00b7  " + s.nearTaf + "  " + s.nearTafInfo + "  \u00b7  ")
                    + "ISSUED " + Ui.dayHm(cur.issued));
            words(TafFormat.lines(cur.raw), 13, Ui.FG, Decode.TAF, cur);
        }

        currentMetar(s, now, busy);
        atis(s, now);

        // the raw reports: METARs with the SIGMETs, AIRMETs and pilot reports among them, newest first
        List<Report> feed = new ArrayList<>();
        for (Metar m : History.latest(s.metars, 5)) {
            feed.add(new Report(m.obs, m, null));
        }
        List<Report> past = new ArrayList<>();
        int sigmets = 0;
        int airmets = 0;
        for (Area.Item item : s.area) {
            boolean active = current(s, item, now);
            (active ? feed : past).add(new Report(item.time, null, item));
            if (active && item.kind.equals(Area.SIGMET)) {
                sigmets++;
            } else if (active && item.kind.equals(Area.AIRMET)) {
                airmets++;
            }
        }
        newestFirst(feed);
        // a warning in force is named on the fold, so that it is not missed while this is closed
        String title = "Reports" + (sigmets > 0 ? "  \u00b7  " + sigmets + " SIGMET" : "")
                + (airmets > 0 ? "  \u00b7  " + airmets + " AIRMET" : "");
        if (fold(title, "reports", reportsOpen, () -> reportsOpen = !reportsOpen)) {
            if (feed.isEmpty()) {
                note(s.metarAt == 0 ? pending(busy) : "No reports.");
            }
            for (int i = 0; i < feed.size(); i++) {
                if (i > 0) {
                    content.addView(Ui.divider(this));
                }
                report(feed.get(i), 13);
            }
        }
        if (s.areaError != null) {
            warn("SIGMETs, AIRMETs and pilot reports not updated: " + s.areaError
                    + (s.areaAt > 0 ? ". Showing them as of " + Ui.dayHm(s.areaAt) + "." : "."));
        }

        // radar, charts, upper winds and (folded away) fires and smoke
        charts(s, now, busy);

        // a clear break between what is current and what is past
        View gap = Ui.divider(this);
        ((LinearLayout.LayoutParams) gap.getLayoutParams()).topMargin = Ui.dp(this, 36);
        content.addView(gap);
        if (!fold("History", historyOpen, () -> historyOpen = !historyOpen)) {
            return;
        }
        for (PictureHistory.Entry e : pictureHistory.of(id, now)) {
            past.add(new Report(e.time, e));
        }
        if (s.histTo == 0) {
            note(busy ? "Loading history\u2026" : "History not loaded yet. Pull down to refresh.");
        } else {
            for (History.Slot slot : History.threeHourly(s.metars, now, Sync.HISTORY_DAYS)) {
                past.add(new Report(slot.time, slot.metar, null));
            }
        }
        newestFirst(past);
        if (past.isEmpty() && s.histTo != 0) {
            note("No reports.");
        }
        String lastDay = null;
        for (Report r : past) {
            String day = Ui.day(r.time);
            if (!day.equals(lastDay)) {
                TextView d = Ui.text(this, day, 12, DATE, false);
                d.setTypeface(Typeface.defaultFromStyle(Typeface.ITALIC));
                d.setLetterSpacing(0.08f);
                d.setPadding(0, Ui.dp(this, lastDay == null ? 2 : 20), 0, Ui.dp(this, 2));
                add(d);
                lastDay = day;
            }
            report(r, 12);
        }
    }

    /** A METAR as it is; an area report under a line saying what it is and when it applies. */
    private void report(Report r, float sp) {
        boolean compact = sp < 13;
        int pad = Ui.dp(this, compact ? 6 : 9);
        if (r.picture != null) {
            // a radar picture or chart of that time: its name, and a tap shows it
            final PictureHistory.Entry e = r.picture;
            LinearLayout row = Ui.row(this);
            row.setPadding(0, pad, 0, pad);
            Ui.ripple(row);
            row.addView(Ui.text(this, Ui.hhmm(e.time) + "  " + e.label(), sp, Ui.FG, true), Ui.weighted());
            row.addView(Ui.text(this, "\u203a", 16, Ui.DIM, false), Ui.wrap());
            row.setContentDescription(e.label() + " " + Ui.dayHm(e.time));
            row.setOnClickListener(v -> {
                if (pictureHistory.file(e).isFile()) {
                    ImageActivity.show(this, pictureHistory.file(e), id + " \u00b7 " + e.label() + " \u00b7 " + Ui.dayHm(e.time), false);
                }
            });
            content.addView(row, Ui.fill());
        } else if (r.item != null) {
            words(r.item.raw, sp, Ui.FG, Decode.AREA, null).setPadding(0, pad, 0, pad);
        } else if (r.metar != null) {
            words(r.metar.raw, sp, Ui.FG, Decode.METAR, null).setPadding(0, pad, 0, pad);
        } else {
            add(Ui.text(this, Ui.hhmm(r.time) + "  no report", sp, Ui.DIM, true)).setPadding(0, pad, 0, pad);
        }
    }

    private void relay(int page) {
        dirty[page] = true;
        renderPage(page);
    }

    // ------------------------------------------------------------ radar, charts, upper winds, fires

    private void charts(Station s, long now, boolean busy) {
        String country = s.country();
        Pictures.Index ix = pictures.peek(s);
        shownPictures = pictureState(ix);
        if (!"CA".equals(country) && !"US".equals(country)) {
            return; // radar, charts and upper winds are there for Canadian and US aerodromes only
        }
        pictureSection(s, ix, Imagery.RADAR, "Radar", now);
        pictureSection(s, ix, Imagery.GFA, "GFA", now);
        upperWinds(s, now, busy);
        if (s.position() != null && fold("Fire and smoke", fireOpen, () -> fireOpen = !fireOpen)) {
            fireSection(s, now);
        }
    }

    // ------------------------------------------------------------ wildfires and their smoke

    /**
     * A map of 300 NM around the aerodrome: the hotspots satellites saw in the last 24 hours, the
     * outlines of fires still burning and the smoke forecast for the chosen hour, with what is
     * known about fires within 100 NM written above it.
     */
    private void fireSection(final Station s, long now) {
        final double[] at = s.position();
        if (at == null) {
            return;
        }
        if (s.hotspots >= 0) {
            small(s.hotspots == 0 ? "NO HOTSPOTS WITHIN " + FireMap.NEAR_NM + " NM IN THE LAST 24 H"
                    : s.hotspots + (s.hotspots == 1 ? " HOTSPOT" : " HOTSPOTS") + " WITHIN " + FireMap.NEAR_NM
                    + " NM IN THE LAST 24 H  \u00b7  NEAREST " + s.hotspotNear);
        }
        if (s.fireCount > 0) {
            TextView reported = small(s.fireCount + (s.fireCount == 1 ? " REPORTED FIRE" : " REPORTED FIRES") + " NOT OUT"
                    + (s.fireCount > s.fires.size() ? "  \u00b7  THE NEAREST " + s.fires.size() : ""));
            reported.setPadding(0, Ui.dp(this, 8), 0, 0);
            for (FireMap.Fire f : s.fires) {
                String size = f.hectares < 0 ? "" : f.hectares < 10 ? Tools.n(f.hectares, 1) + " HA" : Tools.n(f.hectares, 0) + " HA";
                line(f.nm + " NM " + f.direction, size, f.stageName(), false, null);
            }
        }
        final String kind = fireKind != null ? fireKind : FireMap.SURFACE;
        final String frame = fireFrame != null ? fireFrame : FireMap.frames().get(0);
        choices(FireMap.kinds(), kind, picked -> {
            fireKind = picked;
            relay(WX);
        });
        choices(FireMap.frames(), frame, picked -> {
            fireFrame = picked;
            relay(WX);
        });
        final long hour = FireMap.frameTime(frame, now);
        final Imagery.Pic base = FireMap.base(at[0], at[1]);
        final Imagery.Pic borders = FireMap.borders(at[0], at[1]);
        final Imagery.Pic fires = FireMap.fires(at[0], at[1], now);
        final Imagery.Pic smoke = FireMap.smoke(at[0], at[1], kind, hour);
        final boolean aloft = FireMap.ALOFT.equals(kind);
        final Imagery.Pic scale = FireMap.legend(kind);
        final Imagery.Pic stars = FireMap.firesLegend();
        final PictureView view = new PictureView(this);
        view.setAspect(1f);
        view.setContentDescription("Fire and smoke");
        float span = 2f * FireMap.HALF_HEIGHT_NM;
        view.setMap(s.id, FireMap.SIZE, new float[]{100 / span, 200 / span}, new String[]{"100 NM", "200 NM"});
        LinearLayout.LayoutParams lp = Ui.fill();
        lp.topMargin = Ui.dp(this, 6);
        content.addView(view, lp);
        final String what = aloft ? "SMOKE IN THE WHOLE COLUMN" : "VISIBILITY IN SMOKE AT THE SURFACE";
        final TextView under = small("");
        under.setPadding(0, Ui.dp(this, 8), 0, 0);
        final String caption = id + " \u00b7 FIRE AND SMOKE \u00b7 " + kind + " \u00b7 " + Ui.dayHm(hour);
        view.setOnClickListener(v -> {
            Bitmap whole = view.snapshot();
            if (whole == null) {
                return;
            }
            // the viewer shows files: write the map as it is drawn
            java.io.File out = new java.io.File(getCacheDir(), "fire-map-view.png");
            try (java.io.FileOutputStream stream = new java.io.FileOutputStream(out)) {
                whole.compress(Bitmap.CompressFormat.PNG, 100, stream);
            } catch (java.io.IOException e) {
                return;
            }
            ImageActivity.show(this, out, caption, false);
        });
        Runnable fill = () -> {
            boolean look = tab == WX && isNear(view, WX);
            Bitmap map = look ? pictures.bitmap(base) : pictures.cached(base);
            Bitmap lines = look ? pictures.bitmap(borders) : pictures.cached(borders);
            Bitmap spots = look ? pictures.bitmap(fires) : pictures.cached(fires);
            Bitmap plume = look ? pictures.bitmap(smoke) : pictures.cached(smoke);
            // For an hour it has no column data for, the server sends one flat colour all over.
            boolean empty = aloft && plume != null && oneColour(plume);
            view.setBitmap(map);
            // smoke a little see-through so that lakes still show; borders and fires on top of it
            view.setOverlays(new Bitmap[]{empty ? null : plume, lines, spots}, new int[]{205, 255, 255});
            view.setScales(look ? pictures.bitmap(scale) : pictures.cached(scale),
                    look ? pictures.bitmap(stars) : pictures.cached(stars));
            view.setMessage(map != null || !look ? "" : pictures.error(base.key) != null ? "NOT LOADED" : "LOADING\u2026");
            if (!look) {
                return; // not on screen yet: nothing has been asked for, so there is nothing to say
            }
            // A map without one of its layers must say so: no smoke drawn is not the same as no smoke.
            StringBuilder missing = new StringBuilder();
            if (empty) {
                missing.append("! NO SMOKE FORECAST FOR THIS HOUR");
            } else if (plume == null) {
                missing.append(pictures.error(smoke.key) != null ? "! SMOKE FORECAST NOT LOADED" : "LOADING THE SMOKE FORECAST\u2026");
            }
            if (spots == null) {
                missing.append(missing.length() > 0 ? "  \u00b7  " : "")
                        .append(pictures.error(fires.key) != null ? "! FIRES NOT LOADED" : "LOADING THE FIRES\u2026");
            }
            boolean problem = missing.indexOf("!") >= 0;
            String say = missing.length() > 0 ? missing.toString() : what + "  \u00b7  " + Ui.dayHm(hour);
            if (!say.contentEquals(under.getText())) {
                under.setText(say);
            }
            under.setTextColor(problem ? Ui.FG : Ui.DIM);
        };
        fill.run();
        radarAndCharts.add(fill);
    }

    /** True for a picture that is the same solid colour wherever it is looked at. */
    private static boolean oneColour(Bitmap b) {
        int w = b.getWidth();
        int h = b.getHeight();
        if (w < 12 || h < 12) {
            return false;
        }
        int first = b.getPixel(w / 2, h / 2);
        if ((first >>> 24) != 0xFF) {
            return false;
        }
        for (int i = 0; i < 12; i++) {
            for (int j = 0; j < 12; j++) {
                if (b.getPixel((int) ((i + 0.5f) * w / 12), (int) ((j + 0.5f) * h / 12)) != first) {
                    return false;
                }
            }
        }
        return true;
    }

    private static final DateTimeFormatter DAY_HOUR = DateTimeFormatter.ofPattern("dd HH'Z'", Locale.US)
            .withZone(ZoneOffset.UTC);

    private static String period(Area.Winds w) {
        return DAY_HOUR.format(Instant.ofEpochSecond(w.validFrom));
    }

    /** The forecast winds and temperatures aloft for the nearest place that has them. */
    private void upperWinds(Station s, long now, boolean busy) {
        section("Upper winds");
        if (!"CA".equals(s.country())) {
            note("Not available for US aerodromes.");
            return;
        }
        if (s.winds.isEmpty()) {
            note(s.windsAt == 0 ? pending(busy) : "No upper wind forecast for this area.");
            return;
        }
        Area.Winds chosen = null;
        List<String> periods = new ArrayList<>();
        for (Area.Winds w : s.winds) {
            String label = period(w);
            if (!periods.contains(label)) {
                periods.add(label);
            }
            if (label.equals(windsFrame)) {
                chosen = w;
            }
        }
        if (chosen == null) {
            chosen = s.windsAt(now);
        }
        if (chosen == null) {
            return;
        }
        small(chosen.site + "  \u00b7  " + Ui.dayHm(chosen.validFrom) + " TO " + Ui.dayHm(chosen.validTo)
                + "  \u00b7  DEGREES TRUE");
        choices(periods, period(chosen), label -> {
            windsFrame = label;
            relay(WX);
        });
        for (int[] level : chosen.levels) {
            String wind = level[1] < 0 ? "LIGHT, VARIABLE"
                    : String.format(Locale.US, "%03d\u00b0  %d KT", level[1] == 0 ? 360 : level[1], level[2]);
            String temp = level[3] == Conditions.NO_TEMP ? ""
                    : (level[3] > 0 ? "+" : level[3] < 0 ? "\u2212" : "") + Math.abs(level[3]) + " \u00b0C";
            line(Tools.n(level[0], 0) + " FT", wind + (temp.isEmpty() ? "" : "    " + temp), "", false, null);
        }
    }

    private void pictureSection(Station s, Pictures.Index ix, final String section, final String title, long now) {
        final boolean radar = section.equals(Imagery.RADAR);
        section(title);
        if (Imagery.kinds(ix.pics, section).isEmpty()) {
            if (ix.busy || ix.at == 0 && ix.error == null) {
                note("Loading…");
            } else if (ix.error != null) {
                note("Not loaded: " + ix.error + ".");
            } else {
                note(radar ? "No radar picture for this aerodrome." : "No chart for this region.");
            }
            return;
        }
        String wantKind = radar ? (radarKind != null ? radarKind : defaultRadarKind(s)) : gfaKind;
        final Imagery.Pic pic = Imagery.choose(ix.pics, section, wantKind, radar ? radarFrame : gfaFrame, now);
        if (pic == null) {
            return;
        }
        choices(Imagery.kinds(ix.pics, section), pic.kind, kind -> {
            if (radar) {
                radarKind = kind;
            } else {
                gfaKind = kind;
                gfaFrame = pic.frame; // stay on the same time when switching charts
            }
            relay(WX);
        });
        choices(Imagery.frames(ix.pics, section, pic.kind), pic.frame, frame -> {
            if (radar) {
                radarKind = pic.kind;
                radarFrame = frame;
            } else {
                gfaKind = pic.kind;
                gfaFrame = frame;
            }
            relay(WX);
        });
        final PictureView view = new PictureView(this);
        view.setAspect(pic.aspect);
        view.setContentDescription(title);
        LinearLayout.LayoutParams lp = Ui.fill();
        lp.topMargin = Ui.dp(this, 6);
        content.addView(view, lp);
        final String caption = id + " · " + title.toUpperCase(Locale.US)
                + (pic.kind.isEmpty() ? "" : " · " + pic.kind) + (pic.frame.isEmpty() ? "" : " · " + pic.frame);
        view.setOnClickListener(v -> {
            if (view.hasBitmap() && pictures.file(pic).isFile()) {
                ImageActivity.show(this, pictures.file(pic), caption, false);
            }
        });
        Runnable fill = () -> {
            boolean look = tab == WX && isNear(view, WX);
            Bitmap b = look ? pictures.bitmap(pic) : pictures.cached(pic);
            view.setBitmap(b);
            view.setMessage(b != null || !look ? "" : pictures.error(pic.key) != null ? "NOT LOADED" : "LOADING…");
            if (b != null && handedOver.add(pic.key)) {
                // what has been looked at becomes part of the location's history
                final java.io.File file = pictures.file(pic);
                final long at = App.now();
                App.run(() -> pictureHistory.keep(id, pic, file, at));
            }
        };
        fill.run();
        radarAndCharts.add(fill);
    }

    /** Snow radar when it is freezing at the aerodrome, rain radar otherwise. */
    static String defaultRadarKind(Station s) {
        int temp = Conditions.NO_TEMP;
        Metar m = s.latestMetar();
        if (m != null) {
            try {
                temp = Conditions.ofMetar(m.raw).tempC;
            } catch (RuntimeException ignored) {
                // decided by the calendar instead
            }
        }
        return Imagery.radarKind(temp, Instant.ofEpochSecond(App.now()).atZone(ZoneOffset.UTC).getMonthValue());
    }

    private interface Choice {
        void pick(String value);
    }

    /** A row of words to pick one from; left out when there is nothing to choose. */
    private void choices(List<String> values, String selected, final Choice onPick) {
        if (values.size() < 2) {
            return;
        }
        LinearLayout row = Ui.row(this);
        for (final String value : values) {
            TextView t = Ui.text(this, value, 11, value.equals(selected) ? Ui.FG : Ui.DIM, false);
            t.setLetterSpacing(0.1f);
            t.setPadding(0, Ui.dp(this, 9), Ui.dp(this, 18), Ui.dp(this, 9));
            t.setOnClickListener(v -> onPick.pick(value));
            row.addView(t, Ui.wrap());
        }
        content.addView(row, Ui.fill());
    }

    // ------------------------------------------------------------ charts from a chart pack

    private void aerodromeCharts(Station s) {
        if (!"CA".equals(s.country())) {
            return;
        }
        List<Charts.Chart> list = Charts.of(this, s.id);
        boolean importing = Charts.progress() != null;
        for (final Charts.Chart chart : list) {
            final String title = chart.title.isEmpty() ? "Chart" : chart.title;
            section(title);
            // The same view is put back on every redraw: it still holds its picture, so a refresh
            // (which redraws the page twice) no longer blanks the charts while they are read again.
            PictureView kept = chartViews.get(chart.file.getPath());
            if (kept != null && kept.getParent() != null) {
                ((ViewGroup) kept.getParent()).removeView(kept);
            }
            if (kept == null) {
                kept = new PictureView(this);
                kept.setInverted(!Ui.light); // the charts are black on white: turned over on a black screen
                BitmapFactory.Options size = new BitmapFactory.Options();
                size.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(chart.file.getPath(), size);
                if (size.outWidth > 0 && size.outHeight > 0) {
                    kept.setAspect(size.outWidth / (float) size.outHeight);
                }
                kept.setContentDescription(title);
                chartViews.put(chart.file.getPath(), kept);
            }
            final PictureView view = kept;
            content.addView(view, Ui.fill());
            view.setOnClickListener(v -> {
                if (view.hasBitmap()) {
                    ImageActivity.show(this, chart.file, id + " \u00b7 " + title.toUpperCase(Locale.US), !Ui.light);
                }
            });
            Runnable fill = () -> {
                if (!view.isLaidOut() || scrolls[0].getHeight() == 0) {
                    return; // where it sits is not known yet: leave it as it is
                }
                // only charts on or near the screen are kept in memory: some aerodromes have a dozen
                if (!isNearScreen(view)) {
                    view.setBitmap(null);
                    view.setMessage("");
                    return;
                }
                Bitmap b = pictures.bitmap(chart.file);
                if (b != null) {
                    view.setBitmap(b);
                    view.setMessage("");
                } else if (pictures.error(pictures.keyOf(chart.file)) != null) {
                    view.setBitmap(null);
                    view.setMessage("NOT READABLE");
                }
                // otherwise it is being read: what is shown stays until the picture is there
            };
            aerodromeCharts.add(fill);
        }
        if (!list.isEmpty()) {
            String edition = Charts.edition(this);
            if (!edition.isEmpty()) {
                TextView e = small(edition.toUpperCase(Locale.US));
                e.setPadding(0, Ui.dp(this, 8), 0, 0);
            }
        }
        if (importing) {
            return;
        }
        if (!Charts.installed(this)) {
            section("Charts");
            button("Import CFS charts", v -> pickChartPack()).setContentDescription("Import CFS charts");
        } else if (editing) {
            button("Replace CFS charts", v -> pickChartPack());
        }
    }

    private boolean isNearScreen(View v) {
        return isNear(v, 0);
    }

    /** True for a view of a page that is on the screen or within a screen's height of it. */
    private boolean isNear(View v, int page) {
        ScrollView scroll = scrolls[page];
        int height = scroll.getHeight();
        if (!v.isLaidOut() || height == 0) {
            return false;
        }
        int y = scroll.getScrollY();
        return v.getBottom() > y - height && v.getTop() < y + 2 * height;
    }

    private void fillCharts() {
        for (Runnable r : aerodromeCharts) {
            r.run();
        }
    }

    private void pickChartPack() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/zip", "application/x-zip-compressed",
                        "application/octet-stream"});
        try {
            startActivityForResult(pick, REQUEST_CHARTS);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "No file picker available.", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == REQUEST_CHARTS && result == RESULT_OK && data != null && data.getData() != null) {
            Charts.importPack(this, data.getData());
        }
    }
}
