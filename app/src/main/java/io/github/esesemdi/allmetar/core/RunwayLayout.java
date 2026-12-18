package io.github.esesemdi.allmetar.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * The runways of an aerodrome laid out as they lie on the ground: each with its two ends on a
 * plane (x east, y north, in feet from the middle of the aerodrome), its width and what it is
 * made of. Where the ends of the runways are not known, the runways are laid through the middle
 * on their headings instead, with their lengths in proportion.
 */
public final class RunwayLayout {
    public static final int PAVED = 0;
    /** Grass, gravel, dirt, snow: drawn dotted, as the Canada Flight Supplement does. */
    public static final int UNPAVED = 1;
    public static final int WATER = 2;
    public static final int UNKNOWN = 3;

    private static final double FT_PER_DEGREE = 60.0 * 6076.11549;

    public static final class Strip {
        public final String lowEnd;
        public final String highEnd;
        /** The low-numbered end and the high-numbered end. */
        public final double x1;
        public final double y1;
        public final double x2;
        public final double y2;
        public final double widthFt;
        /** Degrees true flown when landing on the low-numbered end. */
        public final double heading;
        public final int surface;

        Strip(String lowEnd, String highEnd, double x1, double y1, double x2, double y2, double widthFt,
              double heading, int surface) {
            this.lowEnd = lowEnd;
            this.highEnd = highEnd;
            this.x1 = x1;
            this.y1 = y1;
            this.x2 = x2;
            this.y2 = y2;
            this.widthFt = widthFt;
            this.heading = heading;
            this.surface = surface;
        }

        public double lengthFt() {
            return Math.hypot(x2 - x1, y2 - y1);
        }
    }

    public final List<Strip> strips;
    /** Feet from the middle to the farthest runway end; at least a little, so that nothing is divided by zero. */
    public final double radiusFt;
    /** True when the runways are where they really are; false when they were laid through the middle. */
    public final boolean real;

    private RunwayLayout(List<Strip> strips, double radiusFt, boolean real) {
        this.strips = Collections.unmodifiableList(strips);
        this.radiusFt = radiusFt;
        this.real = real;
    }

    /** Knots of wind that carry a wind arrow one compass radius in a second. */
    public static final double KT_PER_RADIUS = 22;
    /** Seconds from one gust to the next in the drawing, and how long one lasts. */
    public static final double GUST_EVERY = 5.5;
    public static final double GUST_LASTS = 1.8;

    /**
     * How fast the wind arrows move, in compass radii a second: in proportion to the wind speed,
     * so that twice the wind is twice as fast. When gusts are reported the arrows swell to the
     * gust speed for a moment every few seconds. Never quite still (2 kt), never a blur (70 kt, 90 in a gust).
     *
     * @param seconds how long the drawing has been running
     */
    public static double arrowRadiiPerSecond(int windKt, int gustKt, double seconds) {
        double kt = Math.max(2, Math.min(windKt, 70));
        if (gustKt > windKt) {
            double into = seconds % GUST_EVERY;
            if (into < GUST_LASTS) {
                double swell = Math.sin(Math.PI * into / GUST_LASTS);
                kt += (Math.min(gustKt, 90) - kt) * swell * swell;
            }
        }
        return kt / KT_PER_RADIUS;
    }

    /** "13L" gives 130; -1 when the end is not a number (a helipad, a water lane named by letters). */
    public static int number(String end) {
        String e = end == null ? "" : end.trim().toUpperCase(Locale.US);
        if (!e.matches("\\d{1,2}[A-Z]{0,2}")) {
            return -1;  // "H1", "NE", "": not a runway number
        }
        int n = Integer.parseInt(e.replaceAll("[A-Z]", ""));
        return n >= 1 && n <= 36 ? n * 10 : -1;
    }

    /** Runway numbers are magnetic, except those marked T in the far north. */
    public static double trueHeading(String end, double variationEast) {
        int n = number(end);
        boolean isTrue = end != null && end.toUpperCase(Locale.US).endsWith("T");
        return isTrue || Double.isNaN(variationEast) ? n : E6B.norm(n + variationEast);
    }

    public static int surface(String text) {
        String s = text == null ? "" : text.toUpperCase(Locale.US);
        if (s.isEmpty() || s.equals("U") || s.equals("UNK") || s.equals("UNKNOWN")) {
            return UNKNOWN;
        }
        if (s.contains("WATER") || s.equals("WTR")) {
            return WATER;
        }
        // in mixed surfaces the hard part is the middle, the part that is used
        for (String hard : new String[]{"ASP", "CON", "PEM", "BIT", "PAV", "TAR", "MAC", "PSP", "BRI"}) {
            if (s.contains(hard)) {
                return PAVED;
            }
        }
        return UNPAVED;
    }

    private static String key(String end) {
        String s = end == null ? "" : end.trim().toUpperCase(Locale.US);
        return s.replaceFirst("^0+(?=\\d)", "");
    }

    /** The runway of the reference list that has the same two ends, either way round; null when there is none. */
    private static Runway match(Runway r, List<Runway> reference) {
        if (reference == null) {
            return null;
        }
        for (Runway b : reference) {
            if (key(b.lowEnd).equals(key(r.lowEnd)) && key(b.highEnd).equals(key(r.highEnd))) {
                return b;
            }
        }
        return null;
    }

    /**
     * The smallest circle around a handful of points: {x, y, radius}. Tried the plain way, from
     * every pair and every three of them, which is nothing for the dozen ends an aerodrome has.
     */
    static double[] smallestCircle(double[] x, double[] y) {
        int n = x.length;
        double[] best = null;
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                double[] c = {(x[i] + x[j]) / 2, (y[i] + y[j]) / 2, Math.hypot(x[i] - x[j], y[i] - y[j]) / 2};
                if ((best == null || c[2] < best[2]) && holds(c, x, y)) {
                    best = c;
                }
                for (int k = j + 1; k < n; k++) {
                    double[] t = through(x[i], y[i], x[j], y[j], x[k], y[k]);
                    if (t != null && (best == null || t[2] < best[2]) && holds(t, x, y)) {
                        best = t;
                    }
                }
            }
        }
        if (best == null) {
            best = new double[]{n > 0 ? x[0] : 0, n > 0 ? y[0] : 0, 0};
        }
        return best;
    }

    private static boolean holds(double[] c, double[] x, double[] y) {
        for (int i = 0; i < x.length; i++) {
            if (Math.hypot(x[i] - c[0], y[i] - c[1]) > c[2] * (1 + 1e-9) + 1e-6) {
                return false;
            }
        }
        return true;
    }

    /** The circle through three points; null when they lie on one line. */
    private static double[] through(double ax, double ay, double bx, double by, double cx, double cy) {
        double d = 2 * (ax * (by - cy) + bx * (cy - ay) + cx * (ay - by));
        if (Math.abs(d) < 1e-9) {
            return null;
        }
        double ux = ((ax * ax + ay * ay) * (by - cy) + (bx * bx + by * by) * (cy - ay) + (cx * cx + cy * cy) * (ay - by)) / d;
        double uy = ((ax * ax + ay * ay) * (cx - bx) + (bx * bx + by * by) * (ax - cx) + (cx * cx + cy * cy) * (bx - ax)) / d;
        return new double[]{ux, uy, Math.hypot(ax - ux, ay - uy)};
    }

    private static double feet(String text, double otherwise) {
        try {
            double v = Double.parseDouble(text.trim());
            return v > 0 ? v : otherwise;
        } catch (RuntimeException e) {
            return otherwise;
        }
    }

    /**
     * @param runways the runways to draw (closed ones and those without a numbered end are left out)
     * @param reference where runway ends are looked up when {@code runways} does not say; may be null
     * @param variationEast magnetic variation, for the headings of runways whose ends are not known; NaN when unknown
     */
    public static RunwayLayout of(List<Runway> runways, List<Runway> reference, double variationEast) {
        List<Runway> open = new ArrayList<>();
        List<Runway> where = new ArrayList<>();
        boolean allPlaced = true;
        for (Runway r : runways) {
            if (r.closed || (number(r.lowEnd) < 0 && number(r.highEnd) < 0)) {
                continue;
            }
            Runway at = r.placed() ? r : match(r, reference);
            if (at == null || !at.placed()) {
                allPlaced = false;
            }
            open.add(r);
            where.add(at);
        }
        List<Strip> strips = new ArrayList<>();
        if (open.isEmpty()) {
            return new RunwayLayout(strips, 1, false);
        }
        if (allPlaced) {
            double south = 90;
            double north = -90;
            double west = 180;
            double east = -180;
            for (Runway at : where) {
                south = Math.min(south, Math.min(at.lowLat, at.highLat));
                north = Math.max(north, Math.max(at.lowLat, at.highLat));
                west = Math.min(west, Math.min(at.lowLon, at.highLon));
                east = Math.max(east, Math.max(at.lowLon, at.highLon));
            }
            double lat0 = (south + north) / 2;
            double lon0 = (west + east) / 2;
            double shrink = Math.cos(Math.toRadians(lat0));
            // the middle of the drawing is the middle of the smallest circle that holds every runway end
            double[] xs = new double[open.size() * 2];
            double[] ys = new double[open.size() * 2];
            for (int i = 0; i < open.size(); i++) {
                Runway at = where.get(i);
                xs[2 * i] = (at.lowLon - lon0) * shrink * FT_PER_DEGREE;
                ys[2 * i] = (at.lowLat - lat0) * FT_PER_DEGREE;
                xs[2 * i + 1] = (at.highLon - lon0) * shrink * FT_PER_DEGREE;
                ys[2 * i + 1] = (at.highLat - lat0) * FT_PER_DEGREE;
            }
            double[] circle = smallestCircle(xs, ys);
            double radius = 1;
            for (int i = 0; i < open.size(); i++) {
                Runway r = open.get(i);
                Runway at = where.get(i);
                double x1 = xs[2 * i] - circle[0];
                double y1 = ys[2 * i] - circle[1];
                double x2 = xs[2 * i + 1] - circle[0];
                double y2 = ys[2 * i + 1] - circle[1];
                double heading = E6B.norm(Math.toDegrees(Math.atan2(x2 - x1, y2 - y1)));
                // the numbers may be the other way round in the list being drawn
                boolean swapped = number(r.lowEnd) >= 0 && number(at.lowEnd) >= 0
                        && !key(r.lowEnd).equals(key(at.lowEnd));
                strips.add(swapped
                        ? new Strip(r.lowEnd, r.highEnd, x2, y2, x1, y1, feet(r.widthFt, 75), E6B.norm(heading + 180), surface(r.surface))
                        : new Strip(r.lowEnd, r.highEnd, x1, y1, x2, y2, feet(r.widthFt, 75), heading, surface(r.surface)));
                radius = Math.max(radius, Math.max(Math.hypot(x1, y1), Math.hypot(x2, y2)));
            }
            return new RunwayLayout(strips, radius, true);
        }
        // Not known where they lie: through the middle on their headings, parallel ones side by side.
        double longest = 0;
        for (Runway r : open) {
            longest = Math.max(longest, feet(r.lengthFt, 0));
        }
        if (longest <= 0) {
            longest = 3000;
        }
        double radius = 1;
        for (int i = 0; i < open.size(); i++) {
            Runway r = open.get(i);
            boolean fromLow = number(r.lowEnd) >= 0;
            double heading = fromLow ? trueHeading(r.lowEnd, variationEast)
                    : E6B.norm(trueHeading(r.highEnd, variationEast) + 180);
            double length = feet(r.lengthFt, longest * 0.6);
            int twins = 0;
            int mine = 0;
            for (int j = 0; j < open.size(); j++) {
                Runway o = open.get(j);
                double other = number(o.lowEnd) >= 0 ? trueHeading(o.lowEnd, variationEast)
                        : E6B.norm(trueHeading(o.highEnd, variationEast) + 180);
                double apart = Math.abs(((other - heading) % 180 + 270) % 180 - 90);
                if (apart < 8) {
                    if (j < i) {
                        mine++;
                    }
                    twins++;
                }
            }
            double aside = twins > 1 ? (mine - (twins - 1) / 2.0) * longest * 0.14 : 0;
            double a = Math.toRadians(heading);
            double dx = Math.sin(a);
            double dy = Math.cos(a);
            double px = Math.cos(a) * aside;
            double py = -Math.sin(a) * aside;
            double x1 = px - dx * length / 2;
            double y1 = py - dy * length / 2;
            double x2 = px + dx * length / 2;
            double y2 = py + dy * length / 2;
            strips.add(new Strip(r.lowEnd, r.highEnd, x1, y1, x2, y2, feet(r.widthFt, 75), heading, surface(r.surface)));
            radius = Math.max(radius, Math.max(Math.hypot(x1, y1), Math.hypot(x2, y2)));
        }
        return new RunwayLayout(strips, radius, false);
    }
}
