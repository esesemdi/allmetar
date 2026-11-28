package io.github.esesemdi.allmetar.core;

/**
 * Sunrise, sunset and civil twilight (NOAA's solar position formulas; good to about a minute
 * away from the polar regions). Night for a pilot runs from the end of evening civil twilight to
 * the beginning of morning civil twilight.
 */
public final class Sun {
    /** Epoch seconds (UTC); 0 where the event does not happen that day. */
    public final long dawn;
    public final long sunrise;
    public final long sunset;
    public final long dusk;
    /** True when the sun stays up (or, with {@link #sunrise} 0 and this false, stays down) all day. */
    public final boolean upAllDay;

    private Sun(long dawn, long sunrise, long sunset, long dusk, boolean upAllDay) {
        this.dawn = dawn;
        this.sunrise = sunrise;
        this.sunset = sunset;
        this.dusk = dusk;
        this.upAllDay = upAllDay;
    }

    /** The day, by the sun at that longitude, that contains the given moment. */
    public static Sun of(double lat, double lon, long epochSec) {
        long day = Math.floorDiv(epochSec + Math.round(lon * 240.0), 86400L);
        double jd = day + 2440587.5 + 0.5 - lon / 360.0; // local solar noon, near enough
        double t = (jd - 2451545.0) / 36525.0;
        double l0 = norm(280.46646 + t * (36000.76983 + 0.0003032 * t));
        double m = 357.52911 + t * (35999.05029 - 0.0001537 * t);
        double e = 0.016708634 - t * (0.000042037 + 0.0000001267 * t);
        double mr = Math.toRadians(m);
        double c = Math.sin(mr) * (1.914602 - t * (0.004817 + 0.000014 * t))
                + Math.sin(2 * mr) * (0.019993 - 0.000101 * t) + Math.sin(3 * mr) * 0.000289;
        double omega = Math.toRadians(125.04 - 1934.136 * t);
        double lambda = Math.toRadians(l0 + c - 0.00569 - 0.00478 * Math.sin(omega));
        double eps = Math.toRadians(23.0 + (26.0 + (21.448 - t * (46.815 + t * (0.00059 - t * 0.001813))) / 60.0) / 60.0
                + 0.00256 * Math.cos(omega));
        double decl = Math.asin(Math.sin(eps) * Math.sin(lambda));
        double y = Math.tan(eps / 2) * Math.tan(eps / 2);
        double l0r = Math.toRadians(l0);
        double eqTime = 4.0 * Math.toDegrees(y * Math.sin(2 * l0r) - 2 * e * Math.sin(mr)
                + 4 * e * y * Math.sin(mr) * Math.cos(2 * l0r) - 0.5 * y * y * Math.sin(4 * l0r)
                - 1.25 * e * e * Math.sin(2 * mr));
        double noon = day * 86400.0 + (720.0 - 4.0 * lon - eqTime) * 60.0;
        double rise = hourAngle(lat, decl, 90.833);
        double civil = hourAngle(lat, decl, 96.0);
        long sunrise = Double.isNaN(rise) ? 0 : Math.round(noon - rise * 240.0);
        long sunset = Double.isNaN(rise) ? 0 : Math.round(noon + rise * 240.0);
        long dawn = Double.isNaN(civil) ? 0 : Math.round(noon - civil * 240.0);
        long dusk = Double.isNaN(civil) ? 0 : Math.round(noon + civil * 240.0);
        boolean up = Double.isNaN(rise) && Math.tan(Math.toRadians(lat)) * Math.tan(decl) > 0;
        return new Sun(dawn, sunrise, sunset, dusk, up);
    }

    /** Degrees the earth turns between the event and solar noon; NaN when the sun never gets there. */
    private static double hourAngle(double lat, double decl, double zenith) {
        double la = Math.toRadians(lat);
        double x = Math.cos(Math.toRadians(zenith)) / (Math.cos(la) * Math.cos(decl)) - Math.tan(la) * Math.tan(decl);
        return x < -1 || x > 1 ? Double.NaN : Math.toDegrees(Math.acos(x));
    }

    private static double norm(double deg) {
        double d = deg % 360.0;
        return d < 0 ? d + 360.0 : d;
    }
}
