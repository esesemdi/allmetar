package io.github.esesemdi.allmetar.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Which parts of a raw report are coloured.
 *
 * Red: the ceiling and/or the visibility that make the report LIFR (ceiling below 500 ft,
 * visibility below 1 statute mile). Yellow: the values that meet a weather watch target.
 * Where both apply, red wins. Nothing else in the report is marked.
 */
public final class Emphasis {
    public static final int RED = 1;
    public static final int YELLOW = 2;

    private Emphasis() {
    }

    /** A stretch of one word: characters {@code from} (inclusive) to {@code to} (exclusive). */
    public static final class Mark {
        public final int word;
        public final int from;
        public final int to;
        public final int level;

        Mark(int word, int from, int to, int level) {
            this.word = word;
            this.from = from;
            this.to = to;
            this.level = level;
        }

        @Override
        public String toString() {
            return (level == RED ? "R" : "Y") + word + "[" + from + "," + to + ")";
        }
    }

    /** Marks for a METAR (its remarks are left alone). */
    public static List<Mark> metar(String[] words, Watch watch) {
        List<Mark> out = new ArrayList<>();
        add(out, words, Conditions.ofMetar(words), watch);
        return out;
    }

    /** Marks for a TAF: every group is judged on its own. */
    public static List<Mark> taf(String[] words, long validFrom, long validTo, Watch watch) {
        List<Mark> out = new ArrayList<>();
        for (TafParts.Part p : TafParts.of(words, validFrom, validTo)) {
            add(out, words, p.conditions, watch);
        }
        return out;
    }

    private static void add(List<Mark> out, String[] words, Conditions c, Watch watch) {
        boolean redCeiling = c.hasCeiling() && c.ceilingFt < 500;
        boolean redVisibility = c.visibilityKnown() && c.visibilitySm < 1.0;
        if (redCeiling) {
            whole(out, words, c.ceilingWord, RED);
        }
        if (redVisibility) {
            for (int i = c.visFrom; i >= 0 && i <= c.visTo; i++) {
                whole(out, words, i, RED);
            }
        }
        if (watch == null || !watch.active()) {
            return;
        }
        if (!redCeiling && watch.meets(Watch.CEILING, c)) {
            if (c.hasCeiling()) {
                whole(out, words, c.ceilingWord, YELLOW);
            } else {
                // "at or above" with no ceiling at all: the whole sky group says so
                for (int i : c.skyWords) {
                    if (!(redVisibility && i >= c.visFrom && i <= c.visTo)) {
                        whole(out, words, i, YELLOW);
                    }
                }
            }
        }
        if (!redVisibility && watch.meets(Watch.VISIBILITY, c)) {
            for (int i = c.visFrom; i >= 0 && i <= c.visTo; i++) {
                if (!contains(out, i)) {
                    whole(out, words, i, YELLOW);
                }
            }
        }
        if (watch.meets(Watch.TEMPERATURE, c) && valid(words, c.tempWord)) {
            String w = Conditions.clean(words[c.tempWord]);
            int slash = w.indexOf('/');
            out.add(new Mark(c.tempWord, 0, slash > 0 ? slash : w.length(), YELLOW));
        }
        boolean wind = watch.meets(Watch.WIND, c);
        boolean gust = watch.meets(Watch.GUST, c);
        if ((wind || gust) && valid(words, c.windWord)) {
            String w = Conditions.clean(words[c.windWord]);
            int g = w.indexOf('G', 3);
            if (wind || g < 0) {
                out.add(new Mark(c.windWord, 0, w.length(), YELLOW));
            } else {
                int end = g + 1;
                while (end < w.length() && Character.isDigit(w.charAt(end))) {
                    end++;
                }
                out.add(new Mark(c.windWord, g, end, YELLOW));
            }
        }
    }

    private static boolean valid(String[] words, int i) {
        return i >= 0 && i < words.length;
    }

    private static boolean contains(List<Mark> marks, int word) {
        for (Mark m : marks) {
            if (m.word == word) {
                return true;
            }
        }
        return false;
    }

    private static void whole(List<Mark> out, String[] words, int i, int level) {
        if (valid(words, i) && !contains(out, i)) {
            out.add(new Mark(i, 0, Conditions.clean(words[i]).length(), level));
        }
    }
}
