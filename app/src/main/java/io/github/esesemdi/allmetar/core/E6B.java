package io.github.esesemdi.allmetar.core;

/**
 * The sums of a flight computer. Angles in degrees, speeds in knots, distances in nautical
 * miles, altitudes in feet, temperatures in degrees Celsius, pressure in inches of mercury.
 */
public final class E6B {
    private static final double STD_INHG = 29.92126;
    private static final double SEA_LEVEL_K = 288.15;
    private static final double LAPSE_K_PER_FT = 0.0019812;
    private static final double SOUND_KT = 661.4786;
    public static final double FT_PER_NM = 6076.11549;

    private E6B() {
    }

    // ------------------------------------------------------------ altitude

    public static double pressureAltitude(double elevationFt, double altimeterInHg) {
        return elevationFt + 145366.45 * (1.0 - Math.pow(altimeterInHg / STD_INHG, 0.190284));
    }

    /** Standard temperature at a pressure altitude. */
    public static double isaTemp(double pressureAltFt) {
        return 15.0 - LAPSE_K_PER_FT * pressureAltFt;
    }

    /** Air pressure at a pressure altitude, as a fraction of standard sea level pressure. */
    static double pressureRatio(double pressureAltFt) {
        return Math.pow(1.0 - 6.8755856e-6 * pressureAltFt, 5.2558797);
    }

    public static double densityAltitude(double pressureAltFt, double oatC) {
        double sigma = pressureRatio(pressureAltFt) / ((oatC + 273.15) / SEA_LEVEL_K);
        return 145442.16 * (1.0 - Math.pow(sigma, 0.234969));
    }

    /** Height of the cloud base above the ground from the temperature / dew point spread. */
    public static double cloudBase(double tempC, double dewPointC) {
        return Math.max(0, tempC - dewPointC) * 400.0;
    }

    // ------------------------------------------------------------ airspeed

    public static double trueAirspeed(double casKt, double pressureAltFt, double oatC) {
        double p = pressureRatio(pressureAltFt);
        double qc = Math.pow(1.0 + 0.2 * Math.pow(casKt / SOUND_KT, 2), 3.5) - 1.0;
        double mach = Math.sqrt(5.0 * (Math.pow(qc / p + 1.0, 2.0 / 7.0) - 1.0));
        return mach * SOUND_KT * Math.sqrt((oatC + 273.15) / SEA_LEVEL_K);
    }

    /** The calibrated airspeed to fly for a wanted true airspeed. */
    public static double calibratedAirspeed(double tasKt, double pressureAltFt, double oatC) {
        double p = pressureRatio(pressureAltFt);
        double mach = tasKt / (SOUND_KT * Math.sqrt((oatC + 273.15) / SEA_LEVEL_K));
        double qc = p * (Math.pow(1.0 + 0.2 * mach * mach, 3.5) - 1.0);
        return SOUND_KT * Math.sqrt(5.0 * (Math.pow(qc + 1.0, 2.0 / 7.0) - 1.0));
    }

    // ------------------------------------------------------------ wind

    /** Result of the wind triangle. */
    public static final class Track {
        /** Degrees to turn into the wind: positive right, negative left. */
        public final double correction;
        public final double heading;
        public final double groundSpeed;

        Track(double correction, double heading, double groundSpeed) {
            this.correction = correction;
            this.heading = heading;
            this.groundSpeed = groundSpeed;
        }
    }

    /** Heading and groundspeed for a course; null when the wind is too strong to hold the course. */
    public static Track windCorrection(double course, double tasKt, double windFrom, double windKt) {
        if (tasKt <= 0) {
            return null;
        }
        double angle = Math.toRadians(windFrom - course);
        double s = windKt * Math.sin(angle) / tasKt;
        if (s < -1 || s > 1) {
            return null;
        }
        double wca = Math.asin(s);
        double gs = tasKt * Math.cos(wca) - windKt * Math.cos(angle);
        return gs <= 0 ? null : new Track(Math.toDegrees(wca), norm(course + Math.toDegrees(wca)), gs);
    }

    /** Headwind (negative: tailwind) on a runway. */
    public static double headwind(double runwayHeading, double windFrom, double windKt) {
        return windKt * Math.cos(Math.toRadians(windFrom - runwayHeading));
    }

    /** Crosswind on a runway: positive from the right, negative from the left. */
    public static double crosswind(double runwayHeading, double windFrom, double windKt) {
        return windKt * Math.sin(Math.toRadians(windFrom - runwayHeading));
    }

    /** The wind found in flight: {direction it blows from, speed}. */
    public static double[] windFound(double heading, double tasKt, double track, double groundSpeedKt) {
        double x = tasKt * Math.sin(Math.toRadians(heading)) - groundSpeedKt * Math.sin(Math.toRadians(track));
        double y = tasKt * Math.cos(Math.toRadians(heading)) - groundSpeedKt * Math.cos(Math.toRadians(track));
        double speed = Math.hypot(x, y);
        return new double[]{speed < 0.05 ? 0 : norm(Math.toDegrees(Math.atan2(x, y))), speed};
    }

    /** True to magnetic: easterly variation is positive and is subtracted ("east is least"). */
    public static double magnetic(double trueDeg, double variationEast) {
        return norm(trueDeg - variationEast);
    }

    /** Magnetic to true. */
    public static double trueFromMagnetic(double magneticDeg, double variationEast) {
        return norm(magneticDeg + variationEast);
    }

    // ------------------------------------------------------------ climb, descent, glide

    /** Feet per minute to gain or lose a height over a distance at a groundspeed. */
    public static double rateForDistance(double heightFt, double distanceNm, double groundSpeedKt) {
        return distanceNm <= 0 ? Double.NaN : heightFt / (distanceNm / groundSpeedKt * 60.0);
    }

    /** Distance needed to lose a height at a rate of descent and groundspeed. */
    public static double descentDistance(double heightFt, double rateFpm, double groundSpeedKt) {
        return rateFpm <= 0 ? Double.NaN : heightFt / rateFpm / 60.0 * groundSpeedKt;
    }

    /** Feet per nautical mile for a rate at a groundspeed. */
    public static double gradient(double rateFpm, double groundSpeedKt) {
        return groundSpeedKt <= 0 ? Double.NaN : rateFpm * 60.0 / groundSpeedKt;
    }

    /** Still-air glide distance for a height and a glide ratio (distance : height). */
    public static double glideDistance(double heightFt, double ratio) {
        return heightFt * ratio / FT_PER_NM;
    }

    // ------------------------------------------------------------ position

    /** Great circle distance. */
    public static double distance(double lat1, double lon1, double lat2, double lon2) {
        double p1 = Math.toRadians(lat1);
        double p2 = Math.toRadians(lat2);
        double dp = p2 - p1;
        double dl = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2) + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 3440.065 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    /** True course at the start of the great circle from the first place to the second. */
    public static double course(double lat1, double lon1, double lat2, double lon2) {
        double p1 = Math.toRadians(lat1);
        double p2 = Math.toRadians(lat2);
        double dl = Math.toRadians(lon2 - lon1);
        double y = Math.sin(dl) * Math.cos(p2);
        double x = Math.cos(p1) * Math.sin(p2) - Math.sin(p1) * Math.cos(p2) * Math.cos(dl);
        return norm(Math.toDegrees(Math.atan2(y, x)));
    }

    /** N, NE, E ... for a direction. */
    public static String compassPoint(double deg) {
        String[] names = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        return names[(int) Math.floor(norm(deg + 22.5) / 45.0) % 8];
    }

    // ------------------------------------------------------------ holding

    public static final int DIRECT = 0;
    public static final int TEARDROP = 1;
    public static final int PARALLEL = 2;

    /**
     * How to enter a hold. {@code inbound} is the course flown towards the fix in the hold,
     * {@code heading} the heading on which the aircraft reaches the fix.
     * The teardrop sector is the 70 degrees on the side the turns are made to, the parallel
     * sector the 110 degrees on the other side, seen from the aircraft looking for the outbound course.
     */
    public static int holdEntry(double inbound, double heading, boolean rightTurns) {
        double off = norm(inbound + 180.0 - heading); // where the outbound course lies from the nose
        if (off > 180.0) {
            off -= 360.0;
        }
        if (!rightTurns) {
            off = -off;
        }
        if (off > 0 && off <= 70.0) {
            return TEARDROP;
        }
        if (off <= 0 && off >= -110.0) {
            return PARALLEL;
        }
        return DIRECT;
    }

    /** The heading to take up after crossing the fix for that entry. */
    public static double holdOutboundHeading(double inbound, boolean rightTurns, int entry) {
        double outbound = norm(inbound + 180.0);
        if (entry == TEARDROP) {
            return norm(outbound + (rightTurns ? -30.0 : 30.0));
        }
        return outbound;
    }

    // ------------------------------------------------------------ units

    public static final double KM_PER_NM = 1.852;
    public static final double SM_PER_NM = 1.150779448;
    public static final double M_PER_FT = 0.3048;
    public static final double KG_PER_LB = 0.45359237;
    public static final double L_PER_USGAL = 3.785411784;
    public static final double L_PER_IMPGAL = 4.54609;
    public static final double HPA_PER_INHG = 33.8638866667;
    /** Aviation gasoline: pounds per US gallon. */
    public static final double AVGAS_LB_PER_USGAL = 6.0;
    /** Jet fuel: pounds per US gallon. */
    public static final double JET_LB_PER_USGAL = 6.7;

    public static double fahrenheit(double c) {
        return c * 9.0 / 5.0 + 32.0;
    }

    public static double celsius(double f) {
        return (f - 32.0) * 5.0 / 9.0;
    }

    /** 0 to just under 360. */
    public static double norm(double deg) {
        double d = deg % 360.0;
        return d < 0 ? d + 360.0 : d;
    }
}
