package io.github.esesemdi.allmetar.core;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The numbers of a METAR that calculations need. */
public final class Obs {
    private static final Pattern WIND = Pattern.compile("^(\\d{3}|VRB)(\\d{2,3})(?:G(\\d{2,3}))?(KT|MPS|KMH)$");
    private static final Pattern TEMPS = Pattern.compile("^(M?)(\\d{1,2})/(M?)(\\d{1,2})$");
    private static final Pattern ALTIMETER = Pattern.compile("^A(\\d{4})$");
    private static final Pattern QNH = Pattern.compile("^Q(\\d{3,4})$");

    /** Degrees true the wind blows from; -1 when calm, variable or not reported. */
    public final int windDir;
    /** Knots; -1 when not reported. */
    public final int windKt;
    /** Knots; -1 when there is no gust. */
    public final int gustKt;
    /** Degrees Celsius; NO_TEMP when not reported. */
    public final int tempC;
    public final int dewPointC;
    /** Inches of mercury; NaN when not reported. */
    public final double altimeter;

    private Obs(int windDir, int windKt, int gustKt, int tempC, int dewPointC, double altimeter) {
        this.windDir = windDir;
        this.windKt = windKt;
        this.gustKt = gustKt;
        this.tempC = tempC;
        this.dewPointC = dewPointC;
        this.altimeter = altimeter;
    }

    public static Obs of(String raw) {
        int dir = -1;
        int temp = Conditions.NO_TEMP;
        int dew = Conditions.NO_TEMP;
        double altimeter = Double.NaN;
        Conditions c;
        String[] w;
        try {
            w = Conditions.split(raw == null ? "" : raw);
            c = Conditions.ofMetar(w);
        } catch (RuntimeException e) {
            return new Obs(-1, -1, -1, temp, dew, altimeter);
        }
        if (c.windWord >= 0 && c.windWord < w.length) {
            Matcher m = WIND.matcher(Conditions.clean(w[c.windWord]));
            if (m.matches() && !m.group(1).equals("VRB") && c.windKt > 0) {
                dir = Integer.parseInt(m.group(1)) % 360;
            }
        }
        for (String word : w) {
            String t = Conditions.clean(word);
            if (t.equals("RMK")) {
                break;
            }
            Matcher m = TEMPS.matcher(t);
            if (m.matches() && temp == Conditions.NO_TEMP) {
                temp = (m.group(1).isEmpty() ? 1 : -1) * Integer.parseInt(m.group(2));
                dew = (m.group(3).isEmpty() ? 1 : -1) * Integer.parseInt(m.group(4));
            }
            m = ALTIMETER.matcher(t);
            if (m.matches()) {
                altimeter = Integer.parseInt(m.group(1)) / 100.0;
            }
            m = QNH.matcher(t);
            if (m.matches() && Double.isNaN(altimeter)) {
                altimeter = Integer.parseInt(m.group(1)) / E6B.HPA_PER_INHG;
            }
        }
        if (temp == Conditions.NO_TEMP) {
            temp = c.tempC;
        }
        return new Obs(dir, c.windKt, c.gustKt, temp, dew, altimeter);
    }
}
