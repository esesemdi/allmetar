package io.github.esesemdi.allmetar.core;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Where the weather pictures come from: a still radar image and the graphic area forecast.
 *
 * Canada: NAV CANADA's flight planning site (one request lists the radar nearest the aerodrome and
 * the GFA charts of its region). United States: the National Weather Service radar still of the
 * station that covers the aerodrome, and the Aviation Weather Center's regional forecast charts.
 */
public final class Imagery {
    public static final String RADAR = "RADAR";
    public static final String GFA = "GFA";

    public static final String RAIN = "RAIN";
    public static final String SNOW = "SNOW";

    private static final String CFPS = "https://plan.navcanada.ca/weather/api/alpha/";
    private static final String CFPS_IMAGE = "https://plan.navcanada.ca/weather/images/";
    private static final String NWS_POINTS = "https://api.weather.gov/points/";
    private static final String NWS_RADAR = "https://radar.weather.gov/ridge/standard/";
    private static final String AWC_GFA = "https://aviationweather.gov/data/products/gfa/";

    private Imagery() {
    }

    /** One picture that can be shown. */
    public static final class Pic {
        public final String section;
        /** First choice within the section, e.g. RAIN / SNOW or the chart type. May be empty. */
        public final String kind;
        /** Second choice, e.g. the valid time of a chart or the radar site. May be empty. */
        public final String frame;
        public final String url;
        /** File name for the saved copy. */
        public final String key;
        /** Epoch seconds the picture is valid from, or 0 when unknown. */
        public final long validFrom;
        /** Seconds a saved copy stays current; 0 when the address never changes its content. */
        public final long maxAge;
        /** Expected width divided by height, used to reserve room before the picture is there. */
        public final float aspect;

        Pic(String section, String kind, String frame, String url, String key, long validFrom, long maxAge,
            float aspect) {
            this.section = section;
            this.kind = kind;
            this.frame = frame;
            this.url = url;
            this.key = key;
            this.validFrom = validFrom;
            this.maxAge = maxAge;
            this.aspect = aspect;
        }
    }

    // ------------------------------------------------------------ Canada

    public static String cfpsUrl(String site) {
        return CFPS + "?site=" + site
                + "&image=GFA/CLDWX&image=GFA/TURBC&image=RADAR/CAPPI_RAIN&image=RADAR/CAPPI_SNOW";
    }

    /**
     * Reads NAV CANADA's answer. Radar sites are ordered nearest first when the aerodrome's
     * position is known (pass NaN otherwise).
     */
    public static List<Pic> parseCfps(String json, final double lat, final double lon) {
        List<Pic> radar = new ArrayList<>();
        List<Pic> gfa = new ArrayList<>();
        if (json == null || json.trim().isEmpty()) {
            return radar;
        }
        Map<String, Object> root = Json.obj(Json.parse(json));
        for (Object o : Json.arr(root.get("data"))) {
            Map<String, Object> entry = Json.obj(o);
            if (!"image".equals(Json.str(entry, "type", ""))) {
                continue;
            }
            Map<String, Object> t;
            try {
                t = Json.obj(Json.parse(Json.str(entry, "text", "")));
            } catch (RuntimeException e) {
                continue;
            }
            String product = Json.str(t, "product", "");
            String sub = Json.str(t, "sub_product", "");
            String geography = Json.str(t, "geography", "");
            List<Object> lists = Json.arr(t.get("frame_lists"));
            if (lists.isEmpty()) {
                continue;
            }
            if (product.equals("RADAR") && (sub.equals("CAPPI_RAIN") || sub.equals("CAPPI_SNOW"))) {
                Map<String, Object> newest = null;
                long newestTime = Long.MIN_VALUE;
                for (Object l : lists) {
                    for (Object f : Json.arr(Json.obj(l).get("frames"))) {
                        Map<String, Object> frame = Json.obj(f);
                        long sv = time(Json.str(frame, "sv", ""));
                        if (sv >= newestTime && imageId(frame) > 0) {
                            newestTime = sv;
                            newest = frame;
                        }
                    }
                }
                if (newest != null) {
                    long id = imageId(newest);
                    radar.add(new Pic(RADAR, sub.equals("CAPPI_RAIN") ? RAIN : SNOW, radarName(geography),
                            CFPS_IMAGE + id + ".image", "cfps-" + id, Math.max(0, newestTime), 0, 572f / 480f));
                }
            } else if (product.equals("GFA") && (sub.equals("CLDWX") || sub.equals("TURBC"))) {
                // several issues are listed; the last one is the current forecast
                Map<String, Object> issue = null;
                long issueTime = Long.MIN_VALUE;
                for (Object l : lists) {
                    Map<String, Object> list = Json.obj(l);
                    long sv = time(Json.str(list, "sv", ""));
                    if (sv >= issueTime && !Json.arr(list.get("frames")).isEmpty()) {
                        issueTime = sv;
                        issue = list;
                    }
                }
                if (issue == null) {
                    continue;
                }
                List<Pic> frames = new ArrayList<>();
                for (Object f : Json.arr(issue.get("frames"))) {
                    Map<String, Object> frame = Json.obj(f);
                    long id = imageId(frame);
                    long sv = time(Json.str(frame, "sv", ""));
                    if (id <= 0 || sv <= 0) {
                        continue;
                    }
                    frames.add(new Pic(GFA, sub.equals("CLDWX") ? "CLOUDS & WX" : "ICING & TURB",
                            dayHour(sv), CFPS_IMAGE + id + ".image", "cfps-" + id, sv, 0, 758f / 608f));
                }
                Collections.sort(frames, new Comparator<Pic>() {
                    @Override
                    public int compare(Pic a, Pic b) {
                        return Long.compare(a.validFrom, b.validFrom);
                    }
                });
                if (sub.equals("CLDWX")) {
                    gfa.addAll(0, frames);
                } else {
                    gfa.addAll(frames);
                }
            }
        }
        if (!Double.isNaN(lat) && !Double.isNaN(lon)) {
            Collections.sort(radar, new Comparator<Pic>() {
                @Override
                public int compare(Pic a, Pic b) {
                    return Double.compare(radarDistance(a.frame, lat, lon), radarDistance(b.frame, lat, lon));
                }
            });
        }
        // rain before snow for each site, sites in the order settled above
        List<Pic> out = new ArrayList<>();
        for (Pic p : radar) {
            if (p.kind.equals(RAIN)) {
                out.add(p);
            }
        }
        for (Pic p : radar) {
            if (p.kind.equals(SNOW)) {
                out.add(p);
            }
        }
        out.addAll(gfa);
        return out;
    }

    /** The newest image of a frame (a corrected chart is appended after the original). */
    private static long imageId(Map<String, Object> frame) {
        long id = 0;
        for (Object i : Json.arr(frame.get("images"))) {
            id = Math.max(id, Json.lng(Json.obj(i), "id", 0));
        }
        return id;
    }

    /** "2026-11-28T14:48:00" (UTC, no zone) to epoch seconds; 0 when unreadable. */
    static long time(String s) {
        try {
            String t = s.endsWith("Z") ? s.substring(0, s.length() - 1) : s;
            return LocalDateTime.parse(t).toEpochSecond(ZoneOffset.UTC);
        } catch (RuntimeException e) {
            return 0;
        }
    }

    private static String dayHour(long sec) {
        LocalDateTime t = LocalDateTime.ofEpochSecond(sec, 0, ZoneOffset.UTC);
        return String.format(Locale.US, "%02d %02dZ", t.getDayOfMonth(), t.getHour());
    }

    /** Environment and Climate Change Canada's weather radars: id, name, latitude, longitude. */
    private static final String[][] RADARS = {
            {"CASAG", "ALDERGROVE", "49.016441", "-122.487357"},
            {"CASBE", "BETHUNE", "50.571232", "-105.182848"},
            {"CASBI", "BRITT", "45.793091", "-80.534137"},
            {"CASBV", "BLAINVILLE", "45.70628", "-73.85892"},
            {"CASCL", "COLD LAKE", "54.378884", "-110.061378"},
            {"CASCM", "CHIPMAN", "46.222378", "-65.699294"},
            {"CASCV", "CARVEL", "53.560612", "-114.144469"},
            {"CASDR", "DRYDEN", "49.858047", "-92.797566"},
            {"CASET", "EXETER", "43.372425", "-81.380698"},
            {"CASFM", "FORT MCMURRAY", "56.375628", "-111.21515"},
            {"CASFT", "FRANKTOWN", "45.041147", "-76.116384"},
            {"CASFW", "FOXWARREN", "50.548748", "-101.08563"},
            {"CASGO", "GORE", "45.098183", "-63.704942"},
            {"CASHP", "HALFMOON PEAK", "49.527035", "-123.853712"},
            {"CASHR", "HOLYROOD", "47.326604", "-53.12667"},
            {"CASKR", "KING CITY", "43.96366", "-79.572884"},
            {"CASLA", "LANDRIENNE", "48.551355", "-77.808086"},
            {"CASMA", "MONT APICA", "47.977908", "-71.430833"},
            {"CASMB", "MARION BRIDGE", "45.949718", "-60.205246"},
            {"CASMM", "MARBLE MOUNTAIN", "48.930228", "-57.834579"},
            {"CASMR", "MONTREAL RIVER", "47.247807", "-84.596686"},
            {"CASPG", "PRINCE GEORGE", "53.61539", "-122.95469"},
            {"CASRA", "RADISSON", "52.52048", "-107.44269"},
            {"CASRF", "SMOOTH ROCK FALLS", "49.28126", "-81.79385"},
            {"CASSF", "SAINTE-FRANCOISE", "46.449476", "-71.913832"},
            {"CASSM", "STRATHMORE", "51.20613", "-113.399366"},
            {"CASSN", "SHUNIAH", "48.596001", "-89.100038"},
            {"CASSR", "SPIRIT RIVER", "55.694942", "-119.230432"},
            {"CASSS", "SILVER STAR", "50.369109", "-119.064196"},
            {"CASSU", "SCHULER", "50.312503", "-110.195362"},
            {"CASVD", "VAL D'IRENE", "48.480468", "-67.601036"},
            {"CASWL", "WOODLANDS", "50.153001", "-97.780482"},
    };

    /** The place a radar is named after, or the id itself when it is not in the list. */
    static String radarName(String id) {
        for (String[] r : RADARS) {
            if (r[0].equals(id)) {
                return r[1];
            }
        }
        return id;
    }

    private static double radarDistance(String name, double lat, double lon) {
        for (String[] r : RADARS) {
            if (r[1].equals(name)) {
                return distanceKm(lat, lon, Double.parseDouble(r[2]), Double.parseDouble(r[3]));
            }
        }
        return Double.MAX_VALUE;
    }

    static double distanceKm(double lat1, double lon1, double lat2, double lon2) {
        double p1 = Math.toRadians(lat1);
        double p2 = Math.toRadians(lat2);
        double dp = p2 - p1;
        double dl = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2) + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 6371.0 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    // ------------------------------------------------------------ United States

    /** Address that tells which radar covers a position. */
    public static String nwsPointsUrl(double lat, double lon) {
        return NWS_POINTS + trim(lat) + "," + trim(lon);
    }

    /** At most four decimals and no trailing zeros, as the service asks. */
    private static String trim(double v) {
        String s = String.format(Locale.US, "%.4f", v);
        while (s.endsWith("0")) {
            s = s.substring(0, s.length() - 1);
        }
        return s.endsWith(".") ? s.substring(0, s.length() - 1) : s;
    }

    /** The radar station named in the answer, or "" when there is none. */
    public static String parseNwsRadar(String json) {
        try {
            Map<String, Object> p = Json.obj(Json.obj(Json.parse(json)).get("properties"));
            String id = Json.str(p, "radarStation", "");
            return id.matches("[A-Z0-9]{4}") ? id : "";
        } catch (RuntimeException e) {
            return "";
        }
    }

    private static final String[][] AWC_REGIONS = {
            {"nw", "45.5", "-116.5"}, {"nc", "44.5", "-97"}, {"ne", "43", "-74.5"},
            {"w", "38.5", "-118.5"}, {"c", "38.5", "-96"}, {"e", "37.5", "-80"},
            {"sw", "33.5", "-111.5"}, {"sc", "31.5", "-96.5"}, {"se", "31", "-84"},
    };

    /** The forecast chart region around a position in the contiguous United States, or null. */
    public static String awcRegion(double lat, double lon) {
        if (Double.isNaN(lat) || Double.isNaN(lon) || lat < 24 || lat > 50 || lon < -125.5 || lon > -66) {
            return null;
        }
        String best = null;
        double bestDistance = Double.MAX_VALUE;
        for (String[] r : AWC_REGIONS) {
            double d = distanceKm(lat, lon, Double.parseDouble(r[1]), Double.parseDouble(r[2]));
            if (d < bestDistance) {
                bestDistance = d;
                best = r[0];
            }
        }
        return best;
    }

    /** Pictures for a US aerodrome. {@code radarStation} may be empty when it is not known (yet). */
    public static List<Pic> us(String radarStation, double lat, double lon) {
        List<Pic> out = new ArrayList<>();
        if (radarStation != null && radarStation.matches("[A-Z0-9]{4}")) {
            out.add(new Pic(RADAR, "", "", NWS_RADAR + radarStation + "_0.gif", "nws-" + radarStation, 0, 240,
                    600f / 550f));
        }
        String region = awcRegion(lat, lon);
        if (region != null) {
            String[][] products = {{"clouds", "CLOUDS"}, {"sfc", "SURFACE"}};
            for (String[] product : products) {
                for (int h = 3; h <= 18; h += 3) {
                    String name = String.format(Locale.US, "F%02d_gfa_%s_%s", h, product[0], region);
                    out.add(new Pic(GFA, product[1], "+" + h + "H", AWC_GFA + name + ".png", "awc-" + name, 0, 600,
                            1500f / 1050f));
                }
            }
        }
        return out;
    }

    // ------------------------------------------------------------ choosing

    /** The first-row choices of a section, in order. */
    public static List<String> kinds(List<Pic> pics, String section) {
        List<String> out = new ArrayList<>();
        for (Pic p : pics) {
            if (p.section.equals(section) && !out.contains(p.kind)) {
                out.add(p.kind);
            }
        }
        return out;
    }

    /** The second-row choices for one kind, in order. */
    public static List<String> frames(List<Pic> pics, String section, String kind) {
        List<String> out = new ArrayList<>();
        for (Pic p : pics) {
            if (p.section.equals(section) && p.kind.equals(kind) && !out.contains(p.frame)) {
                out.add(p.frame);
            }
        }
        return out;
    }

    public static Pic find(List<Pic> pics, String section, String kind, String frame) {
        for (Pic p : pics) {
            if (p.section.equals(section) && p.kind.equals(kind) && p.frame.equals(frame)) {
                return p;
            }
        }
        return null;
    }

    /**
     * The picture to show: the wanted kind and frame when they exist, otherwise the first kind and
     * the frame that is valid now (the latest one that has begun), otherwise the first frame.
     */
    public static Pic choose(List<Pic> pics, String section, String wantKind, String wantFrame, long now) {
        List<String> kinds = kinds(pics, section);
        if (kinds.isEmpty()) {
            return null;
        }
        String kind = wantKind != null && kinds.contains(wantKind) ? wantKind : kinds.get(0);
        if (wantFrame != null) {
            Pic exact = find(pics, section, kind, wantFrame);
            if (exact != null) {
                return exact;
            }
        }
        Pic first = null;
        Pic current = null;
        for (Pic p : pics) {
            if (!p.section.equals(section) || !p.kind.equals(kind)) {
                continue;
            }
            if (first == null) {
                first = p;
            }
            if (p.validFrom > 0 && p.validFrom <= now && (current == null || p.validFrom > current.validFrom)) {
                current = p;
            }
        }
        // radar frames are sites, not times: the first (nearest) one is the one to show
        return section.equals(RADAR) || current == null ? first : current;
    }

    // ------------------------------------------------------------ pictures kept for the history

    /** A radar picture is kept once per this many seconds, a chart without a valid time likewise. */
    public static final long RADAR_EVERY = 3 * 3600L;
    public static final long CHART_EVERY = 6 * 3600L;

    /**
     * The pictures worth keeping right now: the radar picture that would be shown, and the charts
     * that are valid now. Charts that come with a valid time: one of each kind. Charts that do not
     * (the US ones, which are forecasts for a number of hours ahead): the first of the first kind.
     */
    public static List<Pic> toKeep(List<Pic> pics, String radarKind, long now) {
        List<Pic> out = new ArrayList<>();
        Pic radar = choose(pics, RADAR, radarKind, null, now);
        if (radar != null) {
            out.add(radar);
        }
        for (String kind : kinds(pics, GFA)) {
            Pic chart = choose(pics, GFA, kind, null, now);
            if (chart == null) {
                continue;
            }
            out.add(chart);
            if (chart.validFrom <= 0) {
                break;
            }
        }
        return out;
    }

    /** The time a kept picture is filed under: when it is valid, else when it was fetched. */
    public static long historyTime(Pic p, long now) {
        if (p.validFrom > 0) {
            return p.validFrom;
        }
        return p.section.equals(RADAR) ? now : now - Math.floorMod(now, CHART_EVERY);
    }

    /**
     * Two pictures with the same answer here are the same piece of history, and only the first is
     * kept: one radar picture per three hours, one chart of each kind per valid time.
     */
    public static String historySlot(Pic p, long now) {
        long time = historyTime(p, now);
        return p.section.equals(RADAR) ? RADAR + "|" + Math.floorDiv(time, RADAR_EVERY)
                : p.section + "|" + p.kind + "|" + (p.validFrom > 0 ? time : Math.floorDiv(time, CHART_EVERY));
    }

    /** False for a chart that is a forecast for later: that is not history yet. */
    public static boolean isHistoryYet(Pic p, long now) {
        return p.validFrom <= now + 3600;
    }

    /** Snow rather than rain when it is freezing; by the calendar when no temperature is known. */
    public static String radarKind(int tempC, int month) {
        if (tempC != Conditions.NO_TEMP) {
            return tempC <= 0 ? SNOW : RAIN;
        }
        return month >= 11 || month <= 3 ? SNOW : RAIN;
    }
}
