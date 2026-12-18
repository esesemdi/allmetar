package io.github.esesemdi.allmetar;

import android.text.Spannable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;

import java.util.List;

import io.github.esesemdi.allmetar.core.Decode;
import io.github.esesemdi.allmetar.core.Emphasis;
import io.github.esesemdi.allmetar.core.Watch;

/**
 * Colours the few words of a report that matter:
 * red for the ceiling / visibility that make it LIFR, yellow for values that meet a weather watch
 * target. Red wins. Everything else stays as it is.
 */
final class ReportStyle {
    /** LIFR, and what meets a weather watch target, on the black of the home-screen widget. */
    private static final int WIDGET_RED = 0xFFFF5252;
    private static final int WIDGET_YELLOW = 0xFFFFEB3B;

    private ReportStyle() {
    }

    /** A METAR's text with its words coloured for the screens of the app. */
    static CharSequence metar(String raw, Watch watch) {
        SpannableString s = new SpannableString(raw);
        markMetar(s, raw, watch);
        return s;
    }

    /** The same for the home-screen widget, which is white on black whatever the app looks like. */
    static CharSequence widgetMetar(String raw, Watch watch) {
        SpannableString s = new SpannableString(raw);
        try {
            int[][] ranges = Decode.wordRanges(raw);
            apply(s, ranges, Emphasis.metar(words(raw, ranges), watch), WIDGET_RED, WIDGET_YELLOW);
        } catch (RuntimeException ignored) {
            // an odd report is simply shown plain
        }
        return s;
    }

    static void markMetar(Spannable s, String text, Watch watch) {
        try {
            int[][] ranges = Decode.wordRanges(text);
            apply(s, ranges, Emphasis.metar(words(text, ranges), watch), Ui.red(), Ui.yellow());
        } catch (RuntimeException ignored) {
            // an odd report is simply shown plain
        }
    }

    static void markTaf(Spannable s, String text, long validFrom, long validTo, Watch watch) {
        try {
            int[][] ranges = Decode.wordRanges(text);
            apply(s, ranges, Emphasis.taf(words(text, ranges), validFrom, validTo, watch), Ui.red(), Ui.yellow());
        } catch (RuntimeException ignored) {
            // see markMetar()
        }
    }

    private static void apply(Spannable s, int[][] ranges, List<Emphasis.Mark> marks, int red, int yellow) {
        for (Emphasis.Mark m : marks) {
            if (m.word < 0 || m.word >= ranges.length) {
                continue;
            }
            int start = ranges[m.word][0] + m.from;
            int end = Math.min(ranges[m.word][0] + m.to, ranges[m.word][1]);
            if (end > start) {
                s.setSpan(new ForegroundColorSpan(m.level == Emphasis.RED ? red : yellow), start, end,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
    }

    private static String[] words(String text, int[][] ranges) {
        String[] words = new String[ranges.length];
        for (int i = 0; i < ranges.length; i++) {
            words[i] = text.substring(ranges[i][0], ranges[i][1]);
        }
        return words;
    }
}
