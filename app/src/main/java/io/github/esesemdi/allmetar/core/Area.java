package io.github.esesemdi.allmetar.core;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Weather for the area around an aerodrome: SIGMETs, AIRMETs, pilot reports and the upper winds.
 * Canada: NAV CANADA's flight planning site. United States: the Aviation Weather Center.
 */
public final class Area {
    public static final String SIGMET = "SIGMET";
    public static final String AIRMET = "AIRMET";
    public static final String PIREP = "PIREP";

    /** Nautical miles around the aerodrome that are looked at. */
    public static final int RADIUS_NM = 100;

    private Area() {
    }

    /** One SIGMET, AIRMET or pilot report. */
    public static final class Item {
        public final String kind;
        /** Tells two reports apart. */
        public final String key;
        /** Epoch seconds it was issued or observed. */
        public final long time;
        /** Epoch seconds it stops applying; 0 when it has no end. */
        public final long validTo;
        public final String raw;
        /** Epoch seconds of the last download that still listed it. */
        public final long lastSeen;

        public Item(String kind, String key, long time, long validTo, String raw, long lastSeen) {
            this.kind = kind;
            this.key = key;
            this.time = time;
            this.validTo = validTo;
            this.raw = raw;
            this.lastSeen = lastSeen;
        }

        Item seenAt(long sec) {
            return new Item(kind, key, time, validTo, raw, sec);
        }

        Map<String, Object> toJson() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("k", kind);
            m.put("id", key);
            m.put("t", time);
            m.put("to", validTo);
            m.put("raw", raw);
            m.put("seen", lastSeen);
            return m;
        }

        static Item fromJson(Map<String, Object> m) {
            return new Item(Json.str(m, "k", ""), Json.str(m, "id", ""), Json.lng(m, "t", 0), Json.lng(m, "to", 0),
                    Json.str(m, "raw", ""), Json.lng(m, "seen", 0));
        }
    }

    /** Forecast winds and temperatures aloft over one place for one period. */
    public static final class Winds {
        public final String site;
        public final long validFrom;
        public final long validTo;
        /** Rows of {altitude ft, direction (-1: light and variable), speed kt, temperature C (NO_TEMP: none)}. */
        public final int[][] levels;

        public Winds(String site, long validFrom, long validTo, int[][] levels) {
            this.site = site;
            this.validFrom = validFrom;
            this.validTo = validTo;
            this.levels = levels;
        }

        /** {direction, speed} at an altitude, between the forecast levels; null when there is no usable level. */
        public double[] at(double altitudeFt) {
            int[] below = null;
            int[] above = null;
            for (int[] l : levels) {
                if (l[1] < 0) {
                    continue;
                }
                if (l[0] <= altitudeFt && (below == null || l[0] > below[0])) {
                    below = l;
                }
                if (l[0] >= altitudeFt && (above == null || l[0] < above[0])) {
                    above = l;
                }
            }
            if (below == null && above == null) {
                return null;
            }
            if (below == null || above == null || below == above) {
                int[] l = below != null ? below : above;
                return new double[]{l[1], l[2]};
            }
            double f = (altitudeFt - below[0]) / (double) (above[0] - below[0]);
            double turn = ((above[1] - below[1] + 540) % 360) - 180;
            return new double[]{E6B.norm(below[1] + f * turn), below[2] + f * (above[2] - below[2])};
        }

        Map<String, Object> toJson() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("site", site);
            m.put("from", validFrom);
            m.put("to", validTo);
            List<Object> rows = new ArrayList<>();
            for (int[] l : levels) {
                List<Object> row = new ArrayList<>();
                for (int v : l) {
                    row.add((long) v);
                }
                rows.add(row);
            }
            m.put("levels", rows);
            return m;
        }

        static Winds fromJson(Map<String, Object> m) {
            List<Object> rows = Json.arr(m.get("levels"));
            int[][] levels = new int[rows.size()][];
            for (int i = 0; i < levels.length; i++) {
                List<Object> row = Json.arr(rows.get(i));
                levels[i] = new int[4];
                for (int j = 0; j < 4 && j < row.size(); j++) {
                    levels[i][j] = row.get(j) instanceof Number ? ((Number) row.get(j)).intValue() : 0;
                }
            }
            return new Winds(Json.str(m, "site", ""), Json.lng(m, "from", 0), Json.lng(m, "to", 0), levels);
        }
    }

    // ------------------------------------------------------------ Canada

    public static String cfpsUrl(String site) {
        return Feeds.CFPS + "?site=" + site + "&radius=" + RADIUS_NM + "&alpha=sigmet&alpha=airmet&alpha=pirep";
    }

    public static String cfpsWindsUrl(List<String> sites) {
        StringBuilder sb = new StringBuilder(Feeds.CFPS).append('?');
        for (String s : sites) {
            sb.append("site=").append(s).append('&');
        }
        return sb.append("alpha=upperwind").toString();
    }

    /** SIGMETs, AIRMETs and pilot reports in NAV CANADA's answer, newest first. */
    public static List<Item> parseCfps(String json, long now) {
        List<Item> out = new ArrayList<>();
        Set<String> texts = new HashSet<>();
        for (Object o : data(json)) {
            Map<String, Object> e = Json.obj(o);
            String type = Json.str(e, "type", "");
            String kind = type.equals("sigmet") ? SIGMET : type.equals("airmet") ? AIRMET : type.equals("pirep") ? PIREP : null;
            String raw = tidy(Json.str(e, "text", ""));
            // the same report is sometimes listed twice with a slightly different ending
            if (kind == null || raw.isEmpty() || !texts.add(raw.replaceAll("[^A-Z0-9]", ""))) {
                continue;
            }
            long from = time(Json.str(e, "startValidity", ""));
            long to = time(Json.str(e, "endValidity", ""));
            out.add(new Item(kind, kind.charAt(0) + Json.str(e, "pk", Integer.toHexString(raw.hashCode())),
                    from > 0 ? from : now, to, raw, now));
        }
        sort(out);
        return out;
    }

    /** Upper wind forecasts in NAV CANADA's answer, by the aerodrome they are for, earliest period first. */
    public static Map<String, List<Winds>> parseCfpsWinds(String json) {
        Map<String, List<Winds>> out = new LinkedHashMap<>();
        Pattern ref = Pattern.compile("'pointReference':\\s*'([A-Z0-9]{3,4})'");
        for (Object o : data(json)) {
            Map<String, Object> e = Json.obj(o);
            if (!"upperwind".equals(Json.str(e, "type", ""))) {
                continue;
            }
            Matcher m = ref.matcher(Json.str(e, "position", ""));
            String loc = Json.str(e, "location", "");
            String site = m.find() ? m.group(1) : loc.length() == 3 ? "C" + loc : loc;
            List<Object> fields;
            try {
                fields = Json.arr(Json.parse(Json.str(e, "text", "")));
            } catch (RuntimeException ex) {
                continue;
            }
            if (fields.size() < 12 || !(fields.get(11) instanceof List)) {
                continue;
            }
            List<int[]> rows = new ArrayList<>();
            for (Object r : Json.arr(fields.get(11))) {
                List<Object> row = Json.arr(r);
                if (row.size() < 3 || !(row.get(0) instanceof Number)) {
                    continue;
                }
                rows.add(new int[]{((Number) row.get(0)).intValue(),
                        row.get(1) instanceof Number ? ((Number) row.get(1)).intValue() : -1,
                        row.get(2) instanceof Number ? ((Number) row.get(2)).intValue() : 0,
                        row.size() > 3 && row.get(3) instanceof Number ? ((Number) row.get(3)).intValue() : Conditions.NO_TEMP});
            }
            Collections.sort(rows, new Comparator<int[]>() {
                @Override
                public int compare(int[] a, int[] b) {
                    return Integer.compare(a[0], b[0]);
                }
            });
            if (rows.isEmpty()) {
                continue;
            }
            List<Winds> list = out.get(site);
            if (list == null) {
                list = new ArrayList<>();
                out.put(site, list);
            }
            list.add(new Winds(site, time(Json.str(e, "startValidity", "")), time(Json.str(e, "endValidity", "")),
                    rows.toArray(new int[0][])));
        }
        for (List<Winds> list : out.values()) {
            Collections.sort(list, new Comparator<Winds>() {
                @Override
                public int compare(Winds a, Winds b) {
                    return Long.compare(a.validFrom, b.validFrom);
                }
            });
        }
        return out;
    }

    private static List<Object> data(String json) {
        if (json == null || json.trim().isEmpty()) {
            return new ArrayList<>();
        }
        return Json.arr(Json.obj(Json.parse(json)).get("data"));
    }

    // ------------------------------------------------------------ United States

    public static String awcPirepUrl(String id) {
        return Feeds.AWC + "pirep?id=" + id + "&distance=" + RADIUS_NM + "&age=3&format=json";
    }

    public static String awcSigmetUrl() {
        return Feeds.AWC + "airsigmet?format=json";
    }

    public static String awcGairmetUrl() {
        return Feeds.AWC + "gairmet?format=json";
    }

    public static List<Item> parseAwcPireps(String json, long now) {
        List<Item> out = new ArrayList<>();
        for (Object o : list(json)) {
            Map<String, Object> e = Json.obj(o);
            String raw = tidy(Json.str(e, "rawOb", ""));
            // bulletin headers sometimes come glued to the front of the report
            raw = raw.replaceFirst("^\\d{3} UB[A-Z]{2}\\d{2} [A-Z]{4} \\d{6}( [A-Z]{2} \\d{6})? ?", "");
            long obs = Json.lng(e, "obsTime", 0);
            if (!raw.isEmpty() && raw.contains("/")) {
                out.add(new Item(PIREP, "P" + Integer.toHexString((raw + obs).hashCode()), obs > 0 ? obs : now, 0, raw, now));
            }
        }
        sort(out);
        return out;
    }

    /** SIGMETs whose area covers the position. */
    public static List<Item> parseAwcSigmets(String json, double lat, double lon, long now) {
        List<Item> out = new ArrayList<>();
        for (Object o : list(json)) {
            Map<String, Object> e = Json.obj(o);
            String raw = tidy(Json.str(e, "rawAirSigmet", ""));
            if (raw.isEmpty() || !inside(Json.arr(e.get("coords")), lat, lon)) {
                continue;
            }
            long from = Json.lng(e, "validTimeFrom", 0);
            String kind = "AIRMET".equalsIgnoreCase(Json.str(e, "airSigmetType", "")) ? AIRMET : SIGMET;
            out.add(new Item(kind, kind.charAt(0) + Integer.toHexString(raw.hashCode()), from > 0 ? from : now,
                    Json.lng(e, "validTimeTo", 0), raw, now));
        }
        sort(out);
        return out;
    }

    /** Graphical AIRMETs covering the position around now, each put into one line of text. */
    public static List<Item> parseAwcGairmets(String json, double lat, double lon, long now) {
        List<Item> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Object o : list(json)) {
            Map<String, Object> e = Json.obj(o);
            long valid = Feeds.isoToEpoch(Json.str(e, "validTime", null));
            String hazard = Json.str(e, "hazard", "");
            if (!"AREA".equals(Json.str(e, "geometryType", "AREA")) || hazard.isEmpty() || hazard.equals("FZLVL")
                    || valid < now - 3 * 3600 || valid > now + 3 * 3600 || !inside(Json.arr(e.get("coords")), lat, lon)) {
                continue;
            }
            StringBuilder sb = new StringBuilder("G-AIRMET ").append(Json.str(e, "product", "")).append(' ');
            String severity = Json.str(e, "severity", "");
            sb.append(severity.isEmpty() ? "" : severity + " ").append(hazard);
            String base = Json.str(e, "base", "");
            String top = Json.str(e, "top", "");
            if (!base.isEmpty() || !top.isEmpty()) {
                sb.append(' ').append(base.isEmpty() ? "SFC" : level(base)).append('-').append(top.isEmpty() ? "?" : level(top));
            }
            String dueTo = Json.str(e, "due_to", "");
            if (!dueTo.isEmpty() && !dueTo.equals(hazard)) {
                sb.append(" DUE TO ").append(dueTo);
            }
            String body = sb.toString().replaceAll("\\s+", " ").trim();
            if (!seen.add(body)) {
                continue;
            }
            LocalDateTime t = LocalDateTime.ofEpochSecond(valid, 0, ZoneOffset.UTC);
            String raw = body + String.format(Locale.US, " VALID %02d%02d%02dZ", t.getDayOfMonth(), t.getHour(), t.getMinute());
            long expire = Json.lng(e, "expireTime", 0);
            out.add(new Item(AIRMET, "G" + Integer.toHexString(body.hashCode()) + valid, valid, expire, raw, now));
        }
        sort(out);
        return out;
    }

    private static String level(String s) {
        return s.matches("\\d{2,3}") ? "FL" + s : s;
    }

    private static List<Object> list(String json) {
        if (json == null || json.trim().isEmpty()) {
            return new ArrayList<>();
        }
        Object root = Json.parse(json);
        return root instanceof List ? Json.arr(root) : new ArrayList<>();
    }

    /** True when the position lies inside the closed outline given as {lat, lon} points. */
    static boolean inside(List<Object> coords, double lat, double lon) {
        boolean in = false;
        int n = coords.size();
        for (int i = 0, j = n - 1; i < n; j = i++) {
            double[] a = point(coords.get(i));
            double[] b = point(coords.get(j));
            if (a == null || b == null) {
                continue;
            }
            if ((a[0] > lat) != (b[0] > lat) && lon < (b[1] - a[1]) * (lat - a[0]) / (b[0] - a[0]) + a[1]) {
                in = !in;
            }
        }
        return in;
    }

    private static double[] point(Object o) {
        Map<String, Object> m = Json.obj(o);
        try {
            return new double[]{Double.parseDouble(String.valueOf(m.get("lat"))), Double.parseDouble(String.valueOf(m.get("lon")))};
        } catch (RuntimeException e) {
            return null;
        }
    }

    // ------------------------------------------------------------ keeping

    /**
     * What to store after a download: everything just received, plus what was stored before and
     * is no longer listed (that becomes history), for {@code keepSec} seconds.
     */
    public static List<Item> merge(List<Item> stored, List<Item> received, long now, long keepSec) {
        List<Item> out = new ArrayList<>(received);
        Set<String> keys = new HashSet<>();
        for (Item i : received) {
            keys.add(i.key);
        }
        for (Item i : stored) {
            if (keys.add(i.key) && Math.max(i.time, i.lastSeen) >= now - keepSec) {
                out.add(i);
            }
        }
        sort(out);
        return out;
    }

    /** Newest first. */
    public static void sort(List<Item> items) {
        Collections.sort(items, new Comparator<Item>() {
            @Override
            public int compare(Item a, Item b) {
                int c = Long.compare(b.time, a.time);
                return c != 0 ? c : a.key.compareTo(b.key);
            }
        });
    }

    /** Line breaks kept, runs of blanks and a trailing "=" removed. */
    static String tidy(String s) {
        StringBuilder sb = new StringBuilder();
        for (String line : s.replace("\r", "").split("\n")) {
            String l = line.trim().replaceAll("[ \\t]+", " ");
            if (!l.isEmpty()) {
                sb.append(sb.length() > 0 ? "\n" : "").append(l);
            }
        }
        String out = sb.toString();
        return out.endsWith("=") ? out.substring(0, out.length() - 1).trim() : out;
    }

    /** "2026-11-28T14:48:00", with or without a zone, to epoch seconds; 0 when unreadable. */
    static long time(String s) {
        if (s == null || s.length() < 16 || s.equals("None")) {
            return 0;
        }
        try {
            if (s.endsWith("Z") || s.matches(".*[+-]\\d{2}:\\d{2}$")) {
                return OffsetDateTime.parse(s).toEpochSecond();
            }
            return LocalDateTime.parse(s).toEpochSecond(ZoneOffset.UTC);
        } catch (RuntimeException e) {
            return 0;
        }
    }
}
