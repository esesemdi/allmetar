package io.github.esesemdi.allmetar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.esesemdi.allmetar.core.E6B;

/** The flight computer: what each calculation asks for and how it answers. */
final class Tools {
    /** Opened by their own screens rather than the common form. */
    static final String BALANCE = "wb";
    static final String TRIP = "trip";

    private Tools() {
    }

    static final class Field {
        final String key;
        final String label;
        final String unit;
        /** For a choice instead of a number; null otherwise. */
        final String[] options;

        Field(String key, String label, String unit) {
            this(key, label, unit, null);
        }

        Field(String key, String label, String unit, String[] options) {
            this.key = key;
            this.label = label;
            this.unit = unit;
            this.options = options;
        }
    }

    /** What was typed in. */
    static final class In {
        private final Map<String, Double> values = new HashMap<>();

        void put(String key, double v) {
            values.put(key, v);
        }

        /** NaN when the field is empty. */
        double get(String key) {
            Double v = values.get(key);
            return v == null ? Double.NaN : v;
        }

        boolean has(String... keys) {
            for (String k : keys) {
                if (Double.isNaN(get(k))) {
                    return false;
                }
            }
            return true;
        }
    }

    /** Lines of the answer: {label, value}. */
    static final class Out {
        final List<String[]> rows = new ArrayList<>();

        void add(String label, String value) {
            rows.add(new String[]{label, value});
        }
    }

    interface Calc {
        void run(In in, Out out);
    }

    static final class Tool {
        final String id;
        final String group;
        final String title;
        final Field[] fields;
        final Calc calc;

        Tool(String id, String group, String title, Field[] fields, Calc calc) {
            this.id = id;
            this.group = group;
            this.title = title;
            this.fields = fields;
            this.calc = calc;
        }

        boolean has(String key) {
            for (Field f : fields) {
                if (f.key.equals(key)) {
                    return true;
                }
            }
            return false;
        }
    }

    // ------------------------------------------------------------ writing numbers

    static String n(double v, int decimals) {
        if (Double.isNaN(v) || Double.isInfinite(v)) {
            return "-";
        }
        String s = String.format(Locale.US, "%,." + decimals + "f", v);
        return s.equals("-0") ? "0" : s;
    }

    static String deg(double v) {
        if (Double.isNaN(v)) {
            return "-";
        }
        long d = Math.round(E6B.norm(v));
        return String.format(Locale.US, "%03d°", d == 0 ? 360 : d);
    }

    /** Minutes as h:mm, with seconds for short times. */
    static String time(double minutes) {
        if (Double.isNaN(minutes) || Double.isInfinite(minutes) || minutes < 0) {
            return "-";
        }
        long sec = Math.round(minutes * 60.0);
        if (sec < 600) {
            return String.format(Locale.US, "%d:%02d MIN", sec / 60, sec % 60);
        }
        long min = Math.round(minutes);
        return String.format(Locale.US, "%d:%02d H", min / 60, min % 60);
    }

    // ------------------------------------------------------------ the calculations

    private static final Field ELEV = new Field("elev", "Field elevation", "FT");
    private static final Field ALTIM = new Field("altim", "Altimeter setting", "inHg");
    private static final Field OAT = new Field("oat", "Temperature", "°C");
    private static final Field DEW = new Field("dew", "Dew point", "°C");
    private static final Field PALT = new Field("palt", "Pressure altitude", "FT");
    private static final Field WDIR = new Field("wdir", "Wind from", "°T");
    private static final Field WSPD = new Field("wspd", "Wind speed", "KT");
    private static final Field VAR = new Field("var", "Variation (east +, west −)", "°");
    private static final Field GS = new Field("gs", "Groundspeed", "KT");

    static final Tool[] ALL = {
            new Tool("alt", "Altitude", "Pressure and density altitude", new Field[]{ELEV, ALTIM, OAT}, (in, out) -> {
                if (!in.has("elev", "altim")) {
                    return;
                }
                double pa = E6B.pressureAltitude(in.get("elev"), in.get("altim"));
                out.add("Pressure altitude", n(pa, 0) + " FT");
                out.add("Standard temperature", n(E6B.isaTemp(pa), 1) + " °C");
                if (in.has("oat")) {
                    double dev = in.get("oat") - E6B.isaTemp(pa);
                    out.add("Against standard", (dev >= 0 ? "+" : "−") + n(Math.abs(dev), 1) + " °C");
                    out.add("Density altitude", n(E6B.densityAltitude(pa, in.get("oat")), 0) + " FT");
                }
            }),
            new Tool("cloud", "Altitude", "Cloud base", new Field[]{OAT, DEW, ELEV}, (in, out) -> {
                if (!in.has("oat", "dew")) {
                    return;
                }
                double agl = E6B.cloudBase(in.get("oat"), in.get("dew"));
                out.add("Cloud base", n(agl, 0) + " FT AGL");
                if (in.has("elev")) {
                    out.add("", n(agl + in.get("elev"), 0) + " FT ASL");
                }
            }),
            new Tool("tas", "Airspeed", "True airspeed", new Field[]{new Field("cas", "Calibrated airspeed", "KT"), PALT, OAT},
                    (in, out) -> {
                        if (in.has("cas", "palt", "oat")) {
                            out.add("True airspeed", n(E6B.trueAirspeed(in.get("cas"), in.get("palt"), in.get("oat")), 0) + " KT");
                            out.add("Density altitude", n(E6B.densityAltitude(in.get("palt"), in.get("oat")), 0) + " FT");
                        }
                    }),
            new Tool("cas", "Airspeed", "Airspeed to fly", new Field[]{new Field("tas", "Planned true airspeed", "KT"), PALT, OAT},
                    (in, out) -> {
                        if (in.has("tas", "palt", "oat")) {
                            out.add("Calibrated airspeed", n(E6B.calibratedAirspeed(in.get("tas"), in.get("palt"), in.get("oat")), 0) + " KT");
                        }
                    }),
            new Tool("hdg", "Wind", "Heading and groundspeed", new Field[]{new Field("tc", "True course", "°T"),
                    new Field("tas", "True airspeed", "KT"), WDIR, WSPD, VAR}, (in, out) -> {
                if (!in.has("tc", "tas", "wdir", "wspd")) {
                    return;
                }
                E6B.Track t = E6B.windCorrection(in.get("tc"), in.get("tas"), in.get("wdir"), in.get("wspd"));
                if (t == null) {
                    out.add("", "The wind is too strong for this airspeed");
                    return;
                }
                long wca = Math.round(Math.abs(t.correction));
                out.add("Wind correction", wca == 0 ? "0°" : wca + "° " + (t.correction > 0 ? "RIGHT" : "LEFT"));
                out.add("True heading", deg(t.heading));
                if (in.has("var")) {
                    out.add("Magnetic heading", deg(E6B.magnetic(t.heading, in.get("var"))));
                }
                out.add("Groundspeed", n(t.groundSpeed, 0) + " KT");
            }),
            new Tool("xw", "Wind", "Runway wind components", new Field[]{WDIR, WSPD, new Field("gust", "Gust", "KT"),
                    new Field("rwy", "Runway heading", "°M"), VAR}, (in, out) -> {
                if (!in.has("wdir", "wspd", "rwy")) {
                    return;
                }
                double rwyTrue = E6B.trueFromMagnetic(in.get("rwy"), in.has("var") ? in.get("var") : 0);
                components(out, rwyTrue, in.get("wdir"), in.get("wspd"), "");
                if (in.has("gust") && in.get("gust") > in.get("wspd")) {
                    components(out, rwyTrue, in.get("wdir"), in.get("gust"), "In gusts: ");
                }
            }),
            new Tool("wind", "Wind", "Wind found in flight", new Field[]{new Field("hdg", "True heading", "°T"),
                    new Field("tas", "True airspeed", "KT"), new Field("trk", "Track", "°T"), GS}, (in, out) -> {
                if (in.has("hdg", "tas", "trk", "gs")) {
                    double[] w = E6B.windFound(in.get("hdg"), in.get("tas"), in.get("trk"), in.get("gs"));
                    out.add("Wind", w[1] < 0.5 ? "CALM" : deg(w[0]) + " AT " + n(w[1], 0) + " KT");
                }
            }),
            new Tool("tsd", "Time · speed · distance", "Time, speed, distance", new Field[]{
                    new Field("dist", "Distance", "NM"), GS, new Field("time", "Time", "MIN")}, (in, out) -> {
                if (in.has("dist", "gs") && in.get("gs") > 0) {
                    out.add("Time", time(in.get("dist") / in.get("gs") * 60.0));
                } else if (in.has("dist", "time") && in.get("time") > 0) {
                    out.add("Groundspeed", n(in.get("dist") / in.get("time") * 60.0, 0) + " KT");
                } else if (in.has("gs", "time")) {
                    out.add("Distance", n(in.get("gs") * in.get("time") / 60.0, 1) + " NM");
                }
            }),
            new Tool("fuel", "Fuel", "Fuel burn, rate, endurance", new Field[]{new Field("rate", "Fuel flow", "PER HOUR"),
                    new Field("time", "Time", "MIN"), new Field("amount", "Fuel", "SAME UNIT")}, (in, out) -> {
                if (in.has("rate", "time")) {
                    out.add("Fuel used", n(in.get("rate") * in.get("time") / 60.0, 1));
                } else if (in.has("rate", "amount") && in.get("rate") > 0) {
                    out.add("Endurance", time(in.get("amount") / in.get("rate") * 60.0));
                } else if (in.has("amount", "time") && in.get("time") > 0) {
                    out.add("Fuel flow", n(in.get("amount") / in.get("time") * 60.0, 1) + " PER HOUR");
                }
            }),
            new Tool("climb", "Climb · descent", "Rate for a distance", new Field[]{
                    new Field("height", "Height to gain or lose", "FT"), new Field("dist", "Distance", "NM"), GS}, (in, out) -> {
                if (in.has("height", "dist", "gs") && in.get("dist") > 0 && in.get("gs") > 0) {
                    out.add("Rate", n(E6B.rateForDistance(in.get("height"), in.get("dist"), in.get("gs")), 0) + " FT/MIN");
                    out.add("Gradient", n(in.get("height") / in.get("dist"), 0) + " FT/NM");
                    out.add("Time", time(in.get("dist") / in.get("gs") * 60.0));
                }
            }),
            new Tool("tod", "Climb · descent", "Top of descent", new Field[]{new Field("height", "Height to lose", "FT"),
                    new Field("rate", "Rate of descent", "FT/MIN"), GS}, (in, out) -> {
                if (in.has("height", "rate", "gs") && in.get("rate") > 0) {
                    out.add("Start down", n(E6B.descentDistance(in.get("height"), in.get("rate"), in.get("gs")), 1) + " NM BEFORE");
                    out.add("Time", time(in.get("height") / in.get("rate")));
                    out.add("Gradient", n(E6B.gradient(in.get("rate"), in.get("gs")), 0) + " FT/NM");
                }
            }),
            new Tool("glide", "Climb · descent", "Glide", new Field[]{new Field("height", "Height above ground", "FT"),
                    new Field("ratio", "Glide ratio", ": 1")}, (in, out) -> {
                if (in.has("height", "ratio")) {
                    double nm = E6B.glideDistance(in.get("height"), in.get("ratio"));
                    out.add("Still-air distance", n(nm, 1) + " NM");
                    out.add("", n(nm * E6B.SM_PER_NM, 1) + " SM");
                }
            }),
            new Tool("hold", "Planning", "Holding entry", new Field[]{new Field("inbound", "Inbound course to the fix", "°"),
                    new Field("hdg", "Heading to the fix", "°"),
                    new Field("turns", "Turns", "", new String[]{"Right", "Left"})}, (in, out) -> {
                if (!in.has("inbound", "hdg")) {
                    return;
                }
                boolean right = !(in.get("turns") == 1);
                int entry = E6B.holdEntry(in.get("inbound"), in.get("hdg"), right);
                out.add("Entry", entry == E6B.DIRECT ? "DIRECT" : entry == E6B.TEARDROP ? "TEARDROP" : "PARALLEL");
                out.add("Outbound course", deg(in.get("inbound") + 180));
                if (entry != E6B.DIRECT) {
                    out.add("After the fix fly", deg(E6B.holdOutboundHeading(in.get("inbound"), right, entry)));
                }
                out.add("Then turn", entry == E6B.PARALLEL ? (right ? "LEFT" : "RIGHT") + " TO INTERCEPT INBOUND"
                        : (right ? "RIGHT" : "LEFT") + (entry == E6B.DIRECT ? " TO THE OUTBOUND HEADING" : " TO INTERCEPT INBOUND"));
            }),
            new Tool("conv", "Conversions", "Unit conversions", new Field[]{new Field("value", "Value", "")}, (in, out) -> {
                if (!in.has("value")) {
                    return;
                }
                double v = in.get("value");
                out.add("NM or KT", n(v * E6B.SM_PER_NM, 2) + " SM or MPH");
                out.add("", n(v * E6B.KM_PER_NM, 2) + " KM or KM/H");
                out.add("SM or MPH", n(v / E6B.SM_PER_NM, 2) + " NM or KT");
                out.add("KM or KM/H", n(v / E6B.KM_PER_NM, 2) + " NM or KT");
                out.add("FT", n(v * E6B.M_PER_FT, 2) + " M");
                out.add("M", n(v / E6B.M_PER_FT, 1) + " FT");
                out.add("°C", n(E6B.fahrenheit(v), 1) + " °F");
                out.add("°F", n(E6B.celsius(v), 1) + " °C");
                out.add("US GAL", n(v * E6B.L_PER_USGAL, 2) + " L");
                out.add("L", n(v / E6B.L_PER_USGAL, 2) + " US GAL");
                out.add("IMP GAL", n(v * E6B.L_PER_IMPGAL, 2) + " L");
                out.add("LB", n(v * E6B.KG_PER_LB, 2) + " KG");
                out.add("KG", n(v / E6B.KG_PER_LB, 2) + " LB");
                out.add("inHg", n(v * E6B.HPA_PER_INHG, 1) + " hPa");
                out.add("hPa", n(v / E6B.HPA_PER_INHG, 2) + " inHg");
                out.add("US GAL of avgas", n(v * E6B.AVGAS_LB_PER_USGAL, 1) + " LB");
                out.add("L of avgas", n(v / E6B.L_PER_USGAL * E6B.AVGAS_LB_PER_USGAL, 1) + " LB");
            }),
    };

    private static void components(Out out, double runwayTrue, double windFrom, double speed, String prefix) {
        double head = E6B.headwind(runwayTrue, windFrom, speed);
        double cross = E6B.crosswind(runwayTrue, windFrom, speed);
        out.add(prefix + (head >= 0 ? "Headwind" : "Tailwind"), n(Math.abs(head), 0) + " KT");
        long x = Math.round(Math.abs(cross));
        out.add(prefix + "Crosswind", x == 0 ? "0 KT" : x + " KT FROM THE " + (cross > 0 ? "RIGHT" : "LEFT"));
    }

    static Tool find(String id) {
        for (Tool t : ALL) {
            if (t.id.equals(id)) {
                return t;
            }
        }
        return null;
    }

    /** The menu: {group, id, title} in the order shown. */
    static List<String[]> menu() {
        List<String[]> out = new ArrayList<>();
        for (Tool t : ALL) {
            if (t.id.equals("hold")) {
                out.add(new String[]{"Planning", BALANCE, "Weight and balance"});
                out.add(new String[]{"Planning", TRIP, "Trip planner"});
            }
            out.add(new String[]{t.group, t.id, t.title});
        }
        return out;
    }
}
