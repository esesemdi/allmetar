package io.github.esesemdi.allmetar.core;

import java.util.LinkedHashMap;
import java.util.Map;

public final class Runway {
    public final String lowEnd;
    public final String highEnd;
    /** Feet as text; empty when unknown. */
    public final String lengthFt;
    public final String widthFt;
    public final String surface;
    public final boolean lighted;
    public final boolean closed;
    /** True when the user entered or changed this line. */
    public final boolean mine;
    /** Where the low-numbered and the high-numbered end are, in degrees; NaN when not known. */
    public final double lowLat;
    public final double lowLon;
    public final double highLat;
    public final double highLon;

    public Runway(String lowEnd, String highEnd, String lengthFt, String widthFt, String surface,
                  boolean lighted, boolean closed) {
        this(lowEnd, highEnd, lengthFt, widthFt, surface, lighted, closed, false);
    }

    public Runway(String lowEnd, String highEnd, String lengthFt, String widthFt, String surface,
                  boolean lighted, boolean closed, boolean mine) {
        this(lowEnd, highEnd, lengthFt, widthFt, surface, lighted, closed, mine,
                Double.NaN, Double.NaN, Double.NaN, Double.NaN);
    }

    public Runway(String lowEnd, String highEnd, String lengthFt, String widthFt, String surface,
                  boolean lighted, boolean closed, boolean mine,
                  double lowLat, double lowLon, double highLat, double highLon) {
        this.lowLat = lowLat;
        this.lowLon = lowLon;
        this.highLat = highLat;
        this.highLon = highLon;
        this.mine = mine;
        this.lowEnd = lowEnd;
        this.highEnd = highEnd;
        this.lengthFt = lengthFt;
        this.widthFt = widthFt;
        this.surface = surface;
        this.lighted = lighted;
        this.closed = closed;
    }

    /** True when both ends are known. */
    public boolean placed() {
        return !Double.isNaN(lowLat) && !Double.isNaN(lowLon) && !Double.isNaN(highLat) && !Double.isNaN(highLon);
    }

    public String designator() {
        if (highEnd.isEmpty()) {
            return lowEnd;
        }
        if (lowEnd.isEmpty()) {
            return highEnd;
        }
        return lowEnd + "/" + highEnd;
    }

    Map<String, Object> toJson() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("l", lowEnd);
        m.put("h", highEnd);
        m.put("len", lengthFt);
        m.put("w", widthFt);
        m.put("s", surface);
        m.put("lgt", lighted);
        m.put("c", closed);
        if (mine) {
            m.put("u", Boolean.TRUE);
        }
        if (placed()) {
            m.put("la", lowLat);
            m.put("lo", lowLon);
            m.put("ha", highLat);
            m.put("ho", highLon);
        }
        return m;
    }

    static Runway fromJson(Map<String, Object> m) {
        return new Runway(Json.str(m, "l", ""), Json.str(m, "h", ""), Json.str(m, "len", ""), Json.str(m, "w", ""),
                Json.str(m, "s", ""), Json.bool(m, "lgt", false), Json.bool(m, "c", false),
                Json.bool(m, "u", false), dbl(m, "la"), dbl(m, "lo"), dbl(m, "ha"), dbl(m, "ho"));
    }

    private static double dbl(Map<String, Object> m, String key) {
        Object v = m.get(key);
        return v instanceof Number ? ((Number) v).doubleValue() : Double.NaN;
    }
}
