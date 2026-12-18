package io.github.esesemdi.allmetar.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Plain-language meaning of one word (group) of a raw METAR, TAF or NOTAM.
 *
 * The report is passed as its whitespace-separated words plus the index of the word that was
 * pressed, because the meaning of a group often depends on where it stands. A {@link Hit} may
 * cover more than one word (for example "2 1/2SM"). Returns null when there is nothing to say.
 */
public final class Decode {
    public static final int METAR = 0;
    public static final int TAF = 1;
    public static final int NOTAM = 2;
    /** SIGMETs, AIRMETs and pilot reports. */
    public static final int AREA = 3;
    /** The text of an ATIS recording. Its words are passed with their punctuation: it marks the sentences. */
    public static final int ATIS = 4;

    private Decode() {
    }

    public static final class Hit {
        /** First and last word index (inclusive) that the explanation covers. */
        public final int from;
        public final int to;
        public final String text;

        Hit(int from, int to, String text) {
            this.from = from;
            this.to = to;
            this.text = text;
        }
    }

    public static Hit decode(int kind, String[] words, int index) {
        if (words == null || index < 0 || index >= words.length) {
            return null;
        }
        try {
            switch (kind) {
                case METAR:
                    return metar(words, index);
                case TAF:
                    return taf(words, index);
                case NOTAM:
                    return notam(words, index);
                case AREA:
                    return area(words, index);
                case ATIS:
                    return atis(words, index);
                default:
                    return null;
            }
        } catch (RuntimeException e) {
            return null; // an odd group must never break the screen
        }
    }

    /** Start and end offsets of each whitespace-separated word in {@code text}. */
    public static int[][] wordRanges(String text) {
        List<int[]> out = new ArrayList<>();
        int n = text.length();
        int i = 0;
        while (i < n) {
            while (i < n && Character.isWhitespace(text.charAt(i))) {
                i++;
            }
            int start = i;
            while (i < n && !Character.isWhitespace(text.charAt(i))) {
                i++;
            }
            if (i > start) {
                out.add(new int[]{start, i});
            }
        }
        return out.toArray(new int[0][]);
    }

    /**
     * The words of an ATIS text, one for each of {@link #wordRanges} and in the same order, without
     * the brackets and full stops around them: "(THREE" is THREE and "2353Z." is 2353Z.
     */
    public static int[][] atisRanges(String text) {
        int[][] out = wordRanges(text);
        for (int[] r : out) {
            int a = r[0];
            int b = r[1];
            while (a < b && "(.".indexOf(text.charAt(a)) >= 0) {
                a++;
            }
            while (b > a && ").,;:".indexOf(text.charAt(b - 1)) >= 0) {
                b--;
            }
            if (b > a) {
                r[0] = a;
                r[1] = b;
            }
        }
        return out;
    }

    private static final Pattern PIREP_MARK = Pattern.compile("/(OV|TM|FLT|FL|TP|SK|WX|TA|WV|TB|IC|RM)(?=$|\\s|\\d|/|UNKN|DURC|DURD)");

    /**
     * The words of a SIGMET, AIRMET or pilot report. As {@link #wordRanges}, and a pilot report's
     * field marks (/OV, /TM, /FL, ...) start a word of their own even where the report runs them
     * into what comes before, as US reports do ("TVF/TM 2031/FL030/TP E145/SK").
     */
    public static int[][] areaRanges(String text) {
        List<int[]> out = new ArrayList<>();
        for (int[] word : wordRanges(text)) {
            int from = word[0];
            Matcher m = PIREP_MARK.matcher(text).region(word[0], word[1]);
            while (m.find()) {
                if (m.start() > from) {
                    out.add(new int[]{from, m.start()});
                    from = m.start();
                }
            }
            out.add(new int[]{from, word[1]});
        }
        return out.toArray(new int[0][]);
    }

    // ================================================================ ATIS

    private static final java.util.Map<String, String> ATIS_WORDS = new java.util.HashMap<>();
    private static final String[] SPOKEN = {"ZERO", "ONE", "TWO", "THREE", "FOUR", "FIVE", "SIX", "SEVEN", "EIGHT", "NINER"};

    static {
        String[] pairs = {
                "ATIS", "Automatic terminal information service: the recorded weather, runways in use and notices of an airport.",
                "D-ATIS", "Digital ATIS: the recording as text.",
                "ARR", "Arrival: this recording is for aircraft landing.",
                "DEP", "Departure: this recording is for aircraft taking off.",
                "ADVS", "Advise: tell the controller on first contact.",
                "ADZY", "Advisory.",
                "ADZYS", "Advisories.",
                "EFCT", "In effect.",
                "CTN", "Caution.",
                "HLDSHRT", "Hold short: stop before the runway or taxiway named.",
                "DEPG", "Departing.",
                "DEPS", "Departures.",
                "ARRS", "Arrivals.",
                "LNDG", "Landing.",
                "RY", "Runway.",
                "RYS", "Runways.",
                "RWYS", "Runways.",
                "APCHS", "Approaches.",
                "SIMUL", "Simultaneous: more than one runway is used at the same time.",
                "VISUAL", "Visual approach: flown by looking at the runway, not on instruments.",
                "VIS", "Visual, or visibility.",
                "ILS", "Instrument landing system approach.",
                "LOC", "Localizer approach: left and right guidance only.",
                "RNAV", "Area navigation (GPS) approach.",
                "RNP", "Required navigation performance approach.",
                "LDA", "Localizer-type directional aid approach.",
                "PRM", "Precision runway monitor: close parallel approaches watched by a dedicated controller.",
                "LAHSO", "Land and hold short operations: landing aircraft may be told to stop before a crossing runway.",
                "CTC", "Contact.",
                "GC", "Ground control.",
                "GND", "Ground control.",
                "CD", "Clearance delivery.",
                "CLNC", "Clearance.",
                "DEL", "Delivery.",
                "METERING", "Metering: the position that lines up departures before they call for pushback or taxi.",
                "XPNDR", "Transponder.",
                "BA", "Braking action.",
                "RCC", "Runway condition code: 6 is dry, 0 is no braking at all.",
                "LLWS", "Low-level wind shear.",
                "WS", "Wind shear.",
                "MICROBURST", "Microburst: a short, strong downdraft that spreads out at the ground.",
                "NOTAMS", "Notices to airmen follow.",
                "NUM", "Numerous.",
                "ARPT", "Airport.",
                "VCNTY", "Vicinity.",
                "PIREPS", "Pilot reports.",
                "HAZDS", "Hazards.",
                "HIWAS", "Hazardous in-flight weather advisory service.",
                "READBACK", "Read back: repeat the instruction to the controller.",
                "TRSN", "Transition.",
                "CONVERGING", "Converging: the runways in use point towards each other.",
                "OTS", "Out of service.",
                "UNMON", "Unmonitored.",
                "CPDLC", "Controller-pilot data link: clearances sent as text.",
                "PDC", "Pre-departure clearance sent as text.",
                "DCL", "Departure clearance sent by data link.",
                "TDWR", "Terminal Doppler weather radar.",
                "ASDE-X", "Airport surface detection equipment: ground radar.",
                "SFC", "Surface.",
        };
        for (int k = 0; k + 1 < pairs.length; k += 2) {
            ATIS_WORDS.put(pairs[k], pairs[k + 1]);
        }
    }

    private static int spoken(String word) {
        for (int k = 0; k < SPOKEN.length; k++) {
            if (SPOKEN[k].equals(word) || (k == 9 && "NINE".equals(word))) {
                return k;
            }
        }
        return -1;
    }

    private static String runwayName(String t) {
        Matcher m = Pattern.compile("(\\d{1,2})([LRC]?)").matcher(t);
        if (!m.matches()) {
            return null;
        }
        String side = m.group(2).equals("L") ? " left" : m.group(2).equals("R") ? " right"
                : m.group(2).equals("C") ? " centre" : "";
        return "Runway " + num(m.group(1)) + side;
    }

    private static boolean endsSentence(String word) {
        return word.endsWith(".") && !word.endsWith("..");
    }

    /**
     * An ATIS reads: which airport and which letter, the weather as in a METAR, then the
     * approaches and runways in use and the notices, in clipped English.
     */
    private static Hit atis(String[] w, int i) {
        String t = trimPunctuation(w[i]);
        while (t.startsWith(".")) {
            t = t.substring(1);
        }
        if (t.isEmpty()) {
            return null;
        }
        // the heading: "MSP ARR INFO M 2353Z."
        int info = -1;
        for (int j = 0; j < Math.min(w.length, 6); j++) {
            String x = trimPunctuation(w[j]);
            if (x.equals("INFO") || x.equals("INFORMATION")) {
                info = j;
                break;
            }
        }
        int headEnd = -1;
        if (info >= 0) {
            headEnd = info;
            for (int j = info + 1; j < Math.min(w.length, info + 4); j++) {
                headEnd = j;
                if (endsSentence(w[j])) {
                    break;
                }
            }
        }
        if (info >= 0 && i <= headEnd) {
            if (i < info && ATIS_WORDS.containsKey(t) && !t.equals("VIS")) {
                return one(i, ATIS_WORDS.get(t));
            }
            if (i < info) {
                return one(i, "The airport this recording is for.");
            }
            if (i == info) {
                return one(i, "Information: the letter after it names this recording. A new recording gets the next letter.");
            }
            if (t.matches("[A-Z]")) {
                return one(i, "Information " + capital(Atis.letterName(t).toLowerCase(Locale.US))
                        + ". Say that you have it when you first call the controller.");
            }
            Matcher m = Pattern.compile("(\\d{2})(\\d{2})Z?").matcher(t);
            if (m.matches()) {
                return one(i, "Weather observed at " + m.group(1) + ":" + m.group(2) + " UTC.");
            }
        }
        // the letter again where it is said at the end: "...ADVS YOU HAVE INFO M."
        if (t.matches("[A-Z]") && i > 0 && trimPunctuation(w[i - 1]).matches("INFO|INFORMATION")) {
            return one(i, "Information " + capital(Atis.letterName(t).toLowerCase(Locale.US)) + ".");
        }
        if (t.equals("INFO") || t.equals("INFORMATION")) {
            return one(i, "Information.");
        }
        // digits said aloud: "(THREE ZERO ONE ONE)"
        if (spoken(t) >= 0) {
            int from = i;
            int to = i;
            while (from > 0 && spoken(trimPunctuation(w[from - 1])) >= 0) {
                from--;
            }
            while (to + 1 < w.length && spoken(trimPunctuation(w[to + 1])) >= 0) {
                to++;
            }
            if (to > from) {
                StringBuilder digits = new StringBuilder();
                for (int j = from; j <= to; j++) {
                    digits.append(spoken(trimPunctuation(w[j])));
                }
                return new Hit(from, to, "The number before it as it is said aloud: " + digits + ".");
            }
        }
        // the weather: the sentence after the heading, written as in a METAR
        if (headEnd >= 0 && i > headEnd) {
            int end = w.length - 1;
            for (int j = headEnd + 1; j < w.length; j++) {
                if (endsSentence(w[j])) {
                    end = j;
                    break;
                }
            }
            if (i <= end) {
                String[] part = new String[end - headEnd];
                for (int j = 0; j < part.length; j++) {
                    part[j] = trimPunctuation(w[headEnd + 1 + j]);
                }
                Hit h = metar(part, i - headEnd - 1);
                if (h != null) {
                    return new Hit(h.from + headEnd + 1, h.to + headEnd + 1, h.text);
                }
            }
        }
        // runways: "RWY 30L", "RWYS 4, 22", "RY 22R"
        String name = runwayName(t);
        if (name != null) {
            for (int j = i - 1; j >= 0 && j >= i - 6; j--) {
                String x = trimPunctuation(w[j]);
                if (x.matches("RWY|RY|RWYS|RYS|RUNWAY|RUNWAYS")) {
                    return one(i, name + ".");
                }
                if (runwayName(x) == null && !x.equals("AND")) {
                    break;
                }
            }
        }
        if (t.matches("RWY|RUNWAY")) {
            return one(i, "Runway.");
        }
        Matcher m = Pattern.compile("(\\d{3})\\.(\\d{1,3})").matcher(t);
        if (m.matches() && num(m.group(1)) >= 118 && num(m.group(1)) <= 136) {
            return one(i, "Radio frequency " + t + " MHz.");
        }
        m = Pattern.compile("(\\d{2})(\\d{2})Z").matcher(t);
        if (m.matches()) {
            return one(i, "At " + m.group(1) + ":" + m.group(2) + " UTC.");
        }
        String known = ATIS_WORDS.get(t);
        if (known != null) {
            return one(i, known);
        }
        // weather said again further on ("WIND 29008KT"), and everything a NOTAM would also say
        String[] alone = {t};
        Hit h = conditions(alone, 0, true);
        if (h != null) {
            return one(i, h.text);
        }
        h = notam(w, i);
        return h;
    }

    // ================================================================ METAR

    private static final Pattern STATION = Pattern.compile("[A-Z][A-Z0-9]{3}");
    private static final Pattern DAY_TIME = Pattern.compile("(\\d{2})(\\d{2})(\\d{2})Z");
    private static final Pattern WHOLE = Pattern.compile("\\d{1,2}");
    private static final Pattern FRACTION_SM = Pattern.compile("(\\d)/(\\d{1,2})SM");

    private static Hit metar(String[] w, int i) {
        String t = clean(w[i]);
        int rmk = indexOf(w, "RMK");
        if (i == rmk) {
            return one(i, "Remarks follow: extra detail added by the observer or station.");
        }
        if (rmk >= 0 && i > rmk) {
            return remark(w, i, rmk, false);
        }
        if (t.equals("METAR")) {
            return one(i, "Routine weather report, issued every hour.");
        }
        if (t.equals("SPECI")) {
            return one(i, "Special report, issued between routine reports because conditions changed significantly.");
        }
        if (isStation(w, i)) {
            return one(i, "Station identifier: where the observation was made.");
        }
        Matcher m = DAY_TIME.matcher(t);
        if (m.matches()) {
            return one(i, "Observed on the " + ordinal(num(m.group(1))) + " at " + m.group(2) + ":" + m.group(3) + " UTC.");
        }
        switch (t) {
            case "AUTO":
                return one(i, "Fully automated observation: no human observer checked it.");
            case "COR":
                return one(i, "Corrected report: replaces an earlier one for the same time.");
            case "RTD":
                return one(i, "Routine report sent late.");
            case "NIL":
                return one(i, "No report available.");
            case "NOSIG":
                return one(i, "No significant change expected in the next 2 hours.");
            default:
                break;
        }
        if (t.matches("CC[A-Z]")) {
            int n = t.charAt(2) - 'A' + 1;
            return one(i, "Corrected report: " + ordinal(n) + " correction to the report for this time.");
        }
        // wind shear: WS RWY 36 / WS ALL RWY
        Hit ws = windShearRunway(w, i);
        if (ws != null) {
            return ws;
        }
        Hit h = conditions(w, i, true);
        if (h != null) {
            return h;
        }
        m = Pattern.compile("(M)?(\\d{2})/(?:(M)?(\\d{2}))?").matcher(t);
        if (m.matches()) {
            String s = "Temperature " + celsius(m.group(1) != null, m.group(2));
            if (m.group(4) != null) {
                s += ", dew point " + celsius(m.group(3) != null, m.group(4));
            }
            return one(i, s + ".");
        }
        m = Pattern.compile("A(\\d{2})(\\d{2})").matcher(t);
        if (m.matches()) {
            return one(i, "Altimeter setting " + m.group(1) + "." + m.group(2) + " inches of mercury.");
        }
        m = Pattern.compile("Q(\\d{4})").matcher(t);
        if (m.matches()) {
            return one(i, "Altimeter setting (QNH) " + num(m.group(1)) + " hPa.");
        }
        return null;
    }

    private static boolean isStation(String[] w, int i) {
        String t = clean(w[i]);
        if (!STATION.matcher(t).matches() || isKeyword(t)) {
            return false;
        }
        for (int j = 0; j < i; j++) {
            if (!isKeyword(clean(w[j]))) {
                return false; // something other than METAR / SPECI / TAF / AMD / COR came first
            }
        }
        return true;
    }

    private static boolean isKeyword(String t) {
        return t.equals("METAR") || t.equals("SPECI") || t.equals("TAF") || t.equals("AMD") || t.equals("COR")
                || t.equals("AUTO") || t.equals("TEMPO") || t.equals("BECMG") || t.equals("NSW") || t.equals("RMK");
    }

    private static Hit windShearRunway(String[] w, int i) {
        for (int s = Math.max(0, i - 2); s <= i; s++) {
            if (s + 2 < w.length && clean(w[s]).equals("WS")) {
                String a = clean(w[s + 1]);
                String b = clean(w[s + 2]);
                if (a.equals("ALL") && b.equals("RWY") && i <= s + 2) {
                    return new Hit(s, s + 2, "Low-level wind shear reported on all runways.");
                }
                if (a.equals("RWY") && b.matches("\\d{2}[LCR]?") && i <= s + 2) {
                    return new Hit(s, s + 2, "Low-level wind shear reported on runway " + b + ".");
                }
            }
        }
        return null;
    }

    /** Groups shared by METAR bodies and TAFs: wind, visibility, RVR, weather and cloud. */
    private static Hit conditions(String[] w, int i, boolean metar) {
        String t = clean(w[i]);

        // "2 1/2SM": whole number and fraction are two words but one group
        if (WHOLE.matcher(t).matches() && i + 1 < w.length && FRACTION_SM.matcher(clean(w[i + 1])).matches()) {
            return new Hit(i, i + 1, "Visibility " + t + " " + clean(w[i + 1]).replace("SM", "") + " statute miles.");
        }
        if (FRACTION_SM.matcher(t).matches() && i > 0 && WHOLE.matcher(clean(w[i - 1])).matches()) {
            return new Hit(i - 1, i, "Visibility " + clean(w[i - 1]) + " " + t.replace("SM", "") + " statute miles.");
        }

        Matcher m = Pattern.compile("(\\d{3}|VRB)(\\d{2,3})(?:G(\\d{2,3}))?(KT|MPS|KMH)").matcher(t);
        if (m.matches()) {
            String unit = m.group(4).equals("KT") ? "kt" : m.group(4).equals("MPS") ? "m/s" : "km/h";
            int speed = num(m.group(2));
            if (m.group(1).equals("000") && speed == 0) {
                return one(i, "Wind calm.");
            }
            String s = m.group(1).equals("VRB")
                    ? "Wind variable in direction at " + speed + " " + unit
                    : "Wind from " + m.group(1) + "° true at " + speed + " " + unit;
            if (m.group(3) != null) {
                s += ", gusting to " + num(m.group(3)) + " " + unit;
            }
            return one(i, s + ".");
        }
        m = Pattern.compile("(\\d{3})V(\\d{3})").matcher(t);
        if (m.matches()) {
            return one(i, "Wind direction varying between " + m.group(1) + "° and " + m.group(2) + "° true.");
        }
        m = Pattern.compile("WS(\\d{3})/(\\d{3})(\\d{2,3})KT").matcher(t);
        if (m.matches()) {
            return one(i, "Low-level wind shear at " + feet(num(m.group(1)) * 100) + " above ground: wind from "
                    + m.group(2) + "° true at " + num(m.group(3)) + " kt.");
        }

        m = Pattern.compile("([PM])?(\\d{1,2})SM").matcher(t);
        if (m.matches()) {
            int n = num(m.group(2));
            return one(i, "Visibility " + moreLess(m.group(1)) + n + " statute mile" + (n == 1 ? "" : "s") + ".");
        }
        m = Pattern.compile("([PM])?(\\d)/(\\d{1,2})SM").matcher(t);
        if (m.matches()) {
            return one(i, "Visibility " + moreLess(m.group(1)) + m.group(2) + "/" + m.group(3) + " statute mile.");
        }
        if (t.equals("CAVOK")) {
            return one(i, "Ceiling and visibility OK: visibility 10 km or more, no cloud below 5,000 ft and no significant weather.");
        }

        m = Pattern.compile("R(\\d{2}[LCR]?)/([PM])?(\\d{4})(?:V([PM])?(\\d{4}))?FT(?:/([UDN]))?").matcher(t);
        if (m.matches()) {
            String s = "Runway visual range, runway " + m.group(1) + ": ";
            if (m.group(5) != null) {
                s += "varying from " + moreLess(m.group(2)) + thousands(num(m.group(3))) + " to "
                        + moreLess(m.group(4)) + thousands(num(m.group(5))) + " ft";
            } else {
                s += moreLess(m.group(2)) + thousands(num(m.group(3))) + " ft";
            }
            if (m.group(6) != null) {
                s += m.group(6).equals("U") ? ", increasing" : m.group(6).equals("D") ? ", decreasing" : ", no change";
            }
            return one(i, s + ".");
        }
        m = Pattern.compile("R(\\d{2}[LCR]?)/([PM])?(\\d{4})([UDN])?").matcher(t);
        if (m.matches()) {
            String s = "Runway visual range, runway " + m.group(1) + ": " + moreLess(m.group(2))
                    + thousands(num(m.group(3))) + " m";
            if (m.group(4) != null) {
                s += m.group(4).equals("U") ? ", increasing" : m.group(4).equals("D") ? ", decreasing" : ", no change";
            }
            return one(i, s + ".");
        }

        String sky = sky(t);
        if (sky != null) {
            return one(i, sky);
        }
        if (t.equals("NSW")) {
            return one(i, "No significant weather: the weather forecast earlier ends.");
        }
        String wx = weather(t);
        if (wx != null) {
            return one(i, wx);
        }
        if (metar && t.matches("\\d{4}") && i >= 2 && looksLikeWind(clean(w[i - 1]))) {
            int metres = num(t);
            return one(i, metres == 9999 ? "Visibility 10 km or more." : "Visibility " + thousands(metres) + " m.");
        }
        return null;
    }

    private static boolean looksLikeWind(String t) {
        return t.matches("(\\d{3}|VRB)\\d{2,3}(G\\d{2,3})?(KT|MPS|KMH)") || t.matches("\\d{3}V\\d{3}");
    }

    private static String sky(String t) {
        switch (t) {
            case "SKC":
                return "Sky clear: no cloud.";
            case "CLR":
                return "No cloud detected by the automated station (it looks up to about 10,000 ft in Canada, 12,000 ft in the US).";
            case "NSC":
                return "No significant cloud.";
            case "NCD":
                return "No cloud detected by the automated station.";
            default:
                break;
        }
        Matcher m = Pattern.compile("(FEW|SCT|BKN|OVC)(\\d{3})(CB|TCU)?").matcher(t);
        if (m.matches()) {
            String amount;
            boolean ceiling = false;
            switch (m.group(1)) {
                case "FEW":
                    amount = "Few clouds (up to 2 eighths of the sky)";
                    break;
                case "SCT":
                    amount = "Scattered cloud (3 to 4 eighths of the sky)";
                    break;
                case "BKN":
                    amount = "Broken cloud (5 to 7 eighths of the sky)";
                    ceiling = true;
                    break;
                default:
                    amount = "Overcast (the whole sky)";
                    ceiling = true;
                    break;
            }
            String s = amount + ", base " + feet(num(m.group(2)) * 100) + " above ground";
            if (m.group(3) != null) {
                s += m.group(3).equals("CB") ? ", cumulonimbus" : ", towering cumulus";
            }
            return s + (ceiling ? ". Counts as a ceiling." : ".");
        }
        m = Pattern.compile("VV(\\d{3})").matcher(t);
        if (m.matches()) {
            return "Sky obscured: vertical visibility " + feet(num(m.group(1)) * 100) + ". Counts as a ceiling.";
        }
        if (t.equals("VV///")) {
            return "Sky obscured: vertical visibility not measured.";
        }
        return null;
    }

    private static final String[] DESCRIPTORS = {"MI", "PR", "BC", "DR", "BL", "SH", "TS", "FZ"};
    private static final String[][] PHENOMENA = {
            {"DZ", "drizzle"}, {"RA", "rain"}, {"SN", "snow"}, {"SG", "snow grains"}, {"IC", "ice crystals"},
            {"PL", "ice pellets"}, {"GR", "hail"}, {"GS", "snow pellets"}, {"UP", "unknown precipitation"},
            {"BR", "mist"}, {"FG", "fog"}, {"FU", "smoke"}, {"VA", "volcanic ash"}, {"DU", "dust"},
            {"SA", "sand"}, {"HZ", "haze"}, {"PY", "spray"}, {"PO", "dust or sand whirls"}, {"SQ", "squalls"},
            {"FC", "funnel cloud"}, {"SS", "sandstorm"}, {"DS", "duststorm"}};
    private static final String PRECIPITATION = "DZ RA SN SG PL GS GR UP";

    /** Present-weather group such as -SHRA, FZFG, +TSRAGR or VCSH; null when the word is not one. */
    static String weather(String token) {
        String t = token;
        String intensity = "";
        boolean vicinity = false;
        boolean recent = false;
        if (t.equals("+FC")) {
            return "Tornado or waterspout.";
        }
        if (t.startsWith("+")) {
            intensity = "heavy ";
            t = t.substring(1);
        } else if (t.startsWith("-")) {
            intensity = "light ";
            t = t.substring(1);
        } else if (t.startsWith("VC")) {
            vicinity = true;
            t = t.substring(2);
        } else if (t.startsWith("RE") && t.length() >= 4) {
            recent = true;
            t = t.substring(2);
        }
        if (t.isEmpty() || t.length() % 2 != 0) {
            return null;
        }
        List<String> desc = new ArrayList<>();
        List<String> names = new ArrayList<>();
        boolean precipitation = false;
        for (int k = 0; k < t.length(); k += 2) {
            String code = t.substring(k, k + 2);
            boolean found = false;
            if (names.isEmpty()) {
                for (String d : DESCRIPTORS) {
                    if (d.equals(code)) {
                        desc.add(code);
                        found = true;
                        break;
                    }
                }
            }
            if (!found) {
                for (String[] p : PHENOMENA) {
                    if (p[0].equals(code)) {
                        names.add(p[1]);
                        precipitation |= PRECIPITATION.contains(code);
                        found = true;
                        break;
                    }
                }
            }
            if (!found) {
                return null;
            }
        }
        if (intensity.isEmpty() && precipitation && !vicinity && !recent) {
            intensity = "moderate ";
        }
        String what = intensity + join(names);
        String s;
        if (desc.contains("TS")) {
            s = names.isEmpty() ? "thunderstorm" : "thunderstorm with " + what;
        } else if (desc.contains("SH")) {
            s = names.isEmpty() ? "showers" : what + " showers";
        } else if (desc.contains("FZ")) {
            s = intensity + "freezing " + join(names);
        } else if (desc.contains("BL")) {
            s = "blowing " + join(names);
        } else if (desc.contains("DR")) {
            s = "low drifting " + join(names);
        } else if (desc.contains("MI")) {
            s = "shallow " + join(names);
        } else if (desc.contains("BC")) {
            s = "patches of " + join(names);
        } else if (desc.contains("PR")) {
            s = join(names) + " covering part of the aerodrome";
        } else {
            s = what;
        }
        if (names.isEmpty() && !desc.contains("TS") && !desc.contains("SH")) {
            return null;
        }
        if (recent) {
            s = "recent " + s + " (in the past hour, not now)";
        }
        if (vicinity) {
            s += " in the vicinity, not at the aerodrome itself";
        }
        String extra = "";
        if (token.equals("BR")) {
            extra = " Visibility is reduced but still 5/8 statute mile or more.";
        } else if (token.equals("FG")) {
            extra = " Visibility is below 5/8 statute mile.";
        } else if (token.equals("FZFG")) {
            extra = " Fog with the temperature below freezing.";
        }
        return capital(s) + "." + extra;
    }

    // ================================================================ remarks (METAR and TAF)

    private static final String[] LAYER_CODES = {"BLSN", "ACC", "TCU", "AC", "AS", "CB", "CC", "CF", "CI", "CS",
            "CU", "NS", "SC", "SF", "ST", "FG", "BR", "SN", "RA", "DZ", "FU", "HZ", "IC", "PL", "GR", "VA", "DU",
            "SA", "SG"};
    private static final String[] LAYER_NAMES = {"blowing snow", "altocumulus castellanus", "towering cumulus",
            "altocumulus", "altostratus", "cumulonimbus", "cirrocumulus", "cumulus fractus", "cirrus",
            "cirrostratus", "cumulus", "nimbostratus", "stratocumulus", "stratus fractus", "stratus", "fog", "mist",
            "snow", "rain", "drizzle", "smoke", "haze", "ice crystals", "ice pellets", "hail", "volcanic ash",
            "dust", "sand", "snow grains"};
    private static final String[] TENDENCY = {
            "rose, then fell; higher than 3 hours ago",
            "rose, then steadied or rose more slowly",
            "rose steadily",
            "fell or was steady, then rose; higher than 3 hours ago",
            "steady",
            "fell, then rose; lower than 3 hours ago",
            "fell, then steadied or fell more slowly",
            "fell steadily",
            "rose or was steady, then fell; lower than 3 hours ago"};

    private static Hit remark(String[] w, int i, int rmk, boolean taf) {
        String t = clean(w[i]);
        Matcher m = Pattern.compile("SLP(\\d{2})(\\d)").matcher(t);
        if (m.matches()) {
            int tens = num(m.group(1));
            String hpa = (tens >= 50 ? "9" : "10") + m.group(1) + "." + m.group(2);
            return one(i, "Sea-level pressure " + hpa + " hPa.");
        }
        m = DAY_TIME.matcher(t);
        if (m.matches()) {
            return one(i, "The " + ordinal(num(m.group(1))) + " at " + m.group(2) + ":" + m.group(3) + " UTC.");
        }
        // PK WND 28045/1955
        for (int s = Math.max(rmk + 1, i - 2); s <= i; s++) {
            if (s + 2 < w.length && clean(w[s]).equals("PK") && clean(w[s + 1]).equals("WND")) {
                Matcher p = Pattern.compile("(\\d{3})(\\d{2,3})/(\\d{2})?(\\d{2})").matcher(clean(w[s + 2]));
                if (p.matches()) {
                    String when = p.group(3) != null ? p.group(3) + ":" + p.group(4) + " UTC"
                            : p.group(4) + " minutes past the hour";
                    return new Hit(s, s + 2, "Peak wind since the last routine report: from " + p.group(1)
                            + "° at " + num(p.group(2)) + " kt, at " + when + ".");
                }
            }
        }
        // WSHFT 1930
        for (int s = Math.max(rmk + 1, i - 1); s <= i; s++) {
            if (s + 1 < w.length && clean(w[s]).equals("WSHFT")) {
                Matcher p = Pattern.compile("(\\d{2})?(\\d{2})").matcher(clean(w[s + 1]));
                if (p.matches()) {
                    String when = p.group(1) != null ? p.group(1) + ":" + p.group(2) + " UTC"
                            : p.group(2) + " minutes past the hour";
                    return new Hit(s, s + 1, "Wind shift (a change in direction of 45° or more) at " + when + ".");
                }
            }
        }
        if (!taf) {
            m = Pattern.compile("T([01])(\\d{2})(\\d)([01])(\\d{2})(\\d)").matcher(t);
            if (m.matches()) {
                return one(i, "Temperature " + tenths(m.group(1), m.group(2), m.group(3)) + " °C, dew point "
                        + tenths(m.group(4), m.group(5), m.group(6)) + " °C, to the nearest tenth.");
            }
            m = Pattern.compile("5([0-8])(\\d{2})(\\d)").matcher(t);
            if (m.matches()) {
                return one(i, "Pressure over the past 3 hours: " + TENDENCY[num(m.group(1))] + ". Net change "
                        + num(m.group(2)) + "." + m.group(3) + " hPa.");
            }
            m = Pattern.compile("([12])([01])(\\d{2})(\\d)").matcher(t);
            if (m.matches()) {
                return one(i, (m.group(1).equals("1") ? "Highest" : "Lowest") + " temperature in the past 6 hours: "
                        + tenths(m.group(2), m.group(3), m.group(4)) + " °C.");
            }
            m = Pattern.compile("4([01])(\\d{2})(\\d)([01])(\\d{2})(\\d)").matcher(t);
            if (m.matches()) {
                return one(i, "Past 24 hours: highest temperature " + tenths(m.group(1), m.group(2), m.group(3))
                        + " °C, lowest " + tenths(m.group(4), m.group(5), m.group(6)) + " °C.");
            }
            m = Pattern.compile("P(\\d{2})(\\d{2})").matcher(t);
            if (m.matches()) {
                return one(i, "Precipitation in the past hour: " + num(m.group(1)) + "." + m.group(2) + " inches.");
            }
            m = Pattern.compile("([67])(\\d{2})(\\d{2})").matcher(t);
            if (m.matches()) {
                return one(i, "Precipitation in the past " + (m.group(1).equals("6") ? "3 or 6" : "24")
                        + " hours: " + num(m.group(2)) + "." + m.group(3) + " inches.");
            }
            m = Pattern.compile("4/(\\d{3})").matcher(t);
            if (m.matches()) {
                return one(i, "Snow depth on the ground: " + num(m.group(1)) + " inches.");
            }
            m = Pattern.compile("(\\d{1,5})FT").matcher(t);
            if (m.matches()) {
                return one(i, feet(num(m.group(1))) + ".");
            }
            String began = beginEnd(t);
            if (began != null) {
                return one(i, began);
            }
            String layers = layers(t);
            if (layers != null) {
                return one(i, layers);
            }
        }
        String a = Abbrev.remark(t);
        return a == null ? null : one(i, a + ".");
    }

    /** Canadian remark such as SF2ST6 or FG8: layer types and how many eighths of the sky each covers. */
    static String layers(String t) {
        List<String> parts = new ArrayList<>();
        int pos = 0;
        boolean cloud = false;
        while (pos < t.length()) {
            boolean found = false;
            for (int k = 0; k < LAYER_CODES.length; k++) {
                String code = LAYER_CODES[k];
                if (t.startsWith(code, pos) && pos + code.length() < t.length()) {
                    char d = t.charAt(pos + code.length());
                    if (d >= '1' && d <= '8') {
                        parts.add(LAYER_NAMES[k] + " " + d + "/8");
                        cloud |= k >= 1 && k <= 14;
                        pos += code.length() + 1;
                        found = true;
                        break;
                    }
                }
            }
            if (!found) {
                return null;
            }
        }
        if (parts.isEmpty()) {
            return null;
        }
        String intro = parts.size() > 1 ? "Layers from the lowest up, with the eighths of the sky each covers: "
                : cloud ? "Cloud type and the eighths of the sky it covers: "
                : "Obscuring layer and the eighths of the sky it hides: ";
        return intro + String.join(", ", parts) + ".";
    }

    /** US remark such as RAB05E30: when precipitation or a thunderstorm began and ended. */
    private static String beginEnd(String t) {
        Matcher m = Pattern.compile("([A-Z]{2,6}?)((?:[BE]\\d{2,4})+)").matcher(t);
        if (!m.matches()) {
            return null;
        }
        String wx = weather(m.group(1));
        if (wx == null) {
            return null;
        }
        StringBuilder sb = new StringBuilder(wx.substring(0, wx.indexOf('.')));
        Matcher e = Pattern.compile("([BE])(\\d{2})?(\\d{2})").matcher(m.group(2));
        while (e.find()) {
            sb.append(e.group(1).equals("B") ? " began at " : " ended at ");
            sb.append(e.group(2) != null ? e.group(2) + ":" + e.group(3) + " UTC"
                    : e.group(3) + " minutes past the hour");
            sb.append(',');
        }
        sb.setLength(sb.length() - 1);
        return sb + ".";
    }

    // ================================================================ TAF

    private static final Pattern PERIOD = Pattern.compile("(\\d{2})(\\d{2})/(\\d{2})(\\d{2})");

    private static Hit taf(String[] w, int i) {
        String t = clean(w[i]);
        int rmk = indexOf(w, "RMK");
        if (i == rmk) {
            return one(i, "Remarks follow.");
        }
        if (rmk >= 0 && i > rmk) {
            return remark(w, i, rmk, true);
        }
        switch (t) {
            case "TAF":
                return one(i, "Terminal aerodrome forecast: expected conditions within 5 nautical miles of the aerodrome.");
            case "AMD":
                return one(i, "Amended forecast: replaces the one issued earlier.");
            case "COR":
                return one(i, "Corrected forecast.");
            case "TEMPO":
                return one(i, "Temporary: the conditions that follow are expected for less than an hour at a time and less than half of the period.");
            case "BECMG":
                return one(i, "Becoming: a gradual, lasting change to the conditions that follow, during the period given.");
            default:
                break;
        }
        if (isStation(w, i)) {
            return one(i, "Station identifier: the aerodrome the forecast is for.");
        }
        Matcher m = DAY_TIME.matcher(t);
        if (m.matches()) {
            return one(i, "Issued on the " + ordinal(num(m.group(1))) + " at " + m.group(2) + ":" + m.group(3) + " UTC.");
        }
        m = PERIOD.matcher(t);
        if (m.matches()) {
            String span = "the " + ordinal(num(m.group(1))) + " at " + m.group(2) + ":00 UTC to the "
                    + ordinal(num(m.group(3))) + " at " + m.group(4) + ":00 UTC";
            String prev = i > 0 ? clean(w[i - 1]) : "";
            if (prev.equals("TEMPO") || prev.equals("BECMG") || prev.matches("PROB\\d{2}")) {
                return one(i, "Period the change applies to: from " + span + ".");
            }
            return one(i, "Forecast valid from " + span + ".");
        }
        m = Pattern.compile("FM(\\d{2})(\\d{2})(\\d{2})").matcher(t);
        if (m.matches()) {
            return one(i, "From the " + ordinal(num(m.group(1))) + " at " + m.group(2) + ":" + m.group(3)
                    + " UTC: a lasting change to the conditions that follow.");
        }
        m = Pattern.compile("PROB(\\d{2})").matcher(t);
        if (m.matches()) {
            return one(i, m.group(1) + "% probability of the conditions that follow.");
        }
        return conditions(w, i, false);
    }

    // ================================================================ SIGMET, AIRMET, PIREP

    private static final java.util.Map<String, String> AREA_WORDS = new java.util.HashMap<>();
    private static final java.util.Map<String, String> PIREP_FIELDS = new java.util.HashMap<>();

    static {
        String[] words = {
                "UA", "Routine pilot report",
                "UUA", "Urgent pilot report",
                "PIREP", "Pilot report",
                "SIGMET", "SIGMET: a warning of weather that is hazardous to all aircraft",
                "AIRMET", "AIRMET: a notice of weather that may affect flight, short of SIGMET strength",
                "G-AIRMET", "Graphical AIRMET: a forecast area of weather that may affect flight (US)",
                "CONVECTIVE", "Convective: about thunderstorms",
                "VALID", "The period it applies to follows",
                "UNTIL", "Until",
                "FIR", "Flight information region",
                "TURB", "Turbulence",
                "ICG", "Icing",
                "ICE", "Icing",
                "MTW", "Mountain waves",
                "LLWS", "Low-level wind shear",
                "TS", "Thunderstorms",
                "TSGR", "Thunderstorms with hail",
                "SQL", "Squall line",
                "SQLN", "Squall line",
                "EMBD", "Embedded in cloud layers, so they can't be seen",
                "OBSC", "Obscured by haze, smoke or darkness",
                "FRQ", "Frequent: little or no separation between the storms",
                "ISOLD", "Isolated",
                "OCNL", "Occasional",
                "LGT", "Light",
                "MDT", "Moderate",
                "MOD", "Moderate",
                "SEV", "Severe",
                "EXTRM", "Extreme",
                "NEG", "None met",
                "NIL", "None",
                "SMTH", "Smooth",
                "CAT", "Clear air turbulence",
                "CHOP", "Chop: rhythmic bumps",
                "RIME", "Rime ice: rough, milky, brittle",
                "CLR", "Clear ice: smooth and glassy",
                "MXD", "Mixed rime and clear ice",
                "TRACE", "Trace: barely perceptible",
                "FZLVL", "Freezing level",
                "FZL", "Freezing level",
                "TOPS", "Cloud tops",
                "TOP", "Cloud top",
                "BASES", "Cloud bases",
                "BASE", "Cloud base",
                "SKC", "Sky clear",
                "FEW", "Few clouds",
                "SCT", "Scattered cloud",
                "BKN", "Broken cloud",
                "OVC", "Overcast",
                "IMC", "In cloud or below visual minima",
                "VMC", "Visual conditions",
                "OBS", "Observed",
                "FCST", "Forecast",
                "WTN", "Within",
                "WI", "Within",
                "LINE", "A line between the points that follow",
                "AREA", "An area",
                "BOUNDED", "Bounded by the points that follow",
                "FROM", "From",
                "QS", "Quasi-stationary: hardly moving",
                "STNR", "Stationary",
                "MOV", "Moving",
                "MOVG", "Moving",
                "NC", "No change in intensity",
                "WKN", "Weakening",
                "WKNG", "Weakening",
                "INTSF", "Intensifying",
                "INTSFYG", "Intensifying",
                "CNCL", "Cancelled",
                "CNL", "Cancelled",
                "RMK", "Remarks follow",
                "POSS", "Possible",
                "DURC", "During the climb",
                "DURD", "During the descent",
                "UNKN", "Unknown",
                "IFR", "Ceilings below 1,000 ft or visibility below 3 miles",
                "MVFR", "Ceilings 1,000 to 3,000 ft or visibility 3 to 5 miles",
                "MTN", "Mountains",
                "SIERRA", "Sierra: IFR conditions and mountain obscuration",
                "TANGO", "Tango: turbulence, strong surface winds, low-level wind shear",
                "ZULU", "Zulu: icing and freezing levels",
                "SFC_WIND", "Sustained surface wind above 30 knots",
                "SFC", "Surface",
                "ABV", "Above",
                "BLW", "Below",
                "BTN", "Between",
                "N", "North", "NE", "North-east", "E", "East", "SE", "South-east",
                "S", "South", "SW", "South-west", "W", "West", "NW", "North-west",
        };
        for (int k = 0; k + 1 < words.length; k += 2) {
            AREA_WORDS.put(words[k], words[k + 1]);
        }
        String[] fields = {
                "OV", "Where: the place the report was made over, or a bearing and distance from it",
                "TM", "Time of the observation, UTC",
                "FL", "Altitude or flight level of the aircraft",
                "FLT", "Altitude or flight level of the aircraft",
                "TP", "Aircraft type",
                "SK", "Sky cover: layers with their bases and tops",
                "WX", "Flight visibility and weather",
                "TA", "Air temperature in degrees Celsius",
                "WV", "Wind: direction and speed",
                "TB", "Turbulence: intensity, type and altitudes",
                "IC", "Icing: intensity, type and altitudes",
                "RM", "Remarks",
        };
        for (int k = 0; k + 1 < fields.length; k += 2) {
            PIREP_FIELDS.put(fields[k], fields[k + 1]);
        }
    }

    /** Hundreds of feet as written in pilot reports and SIGMETs. */
    private static String level(String digits) {
        return feet(num(digits) * 100);
    }

    private static final Pattern FIELD = Pattern.compile("/(OV|TM|FLT|FL|TP|SK|WX|TA|WV|TB|IC|RM)(.*)");

    /** Words such as LGT-MOD or OCNL-CONS: each part explained, joined by "to". */
    private static String span(String t) {
        String[] parts = t.split("-");
        if (parts.length != 2) {
            return null;
        }
        String a = AREA_WORDS.get(parts[0]);
        String b = AREA_WORDS.get(parts[1]);
        return a == null || b == null ? null : a + " to " + b.toLowerCase(Locale.US);
    }

    private static Hit area(String[] w, int i) {
        String raw = w[i];
        // pilot report fields: /OV, /TM, /FL080 ...
        Matcher m = FIELD.matcher(raw);
        if (m.matches()) {
            String meaning = PIREP_FIELDS.get(m.group(1));
            String rest = trimPunctuation(m.group(2));
            if (m.group(1).startsWith("FL")) {
                if (rest.matches("\\d{3}")) {
                    return one(i, "Altitude of the aircraft: " + level(rest) + ".");
                }
                if (rest.equals("UNKN")) {
                    return one(i, "Altitude of the aircraft: not given.");
                }
                if (rest.equals("DURC") || rest.equals("DURD")) {
                    return one(i, "Altitude of the aircraft: " + AREA_WORDS.get(rest).toLowerCase(Locale.US) + ".");
                }
            }
            return one(i, meaning + ".");
        }
        String field = "";
        int reportAt = -1;
        for (int j = i - 1; j >= 0; j--) {
            Matcher f = FIELD.matcher(w[j]);
            if (f.matches() && field.isEmpty()) {
                field = f.group(1);
            }
        }
        for (int j = 0; j < w.length; j++) {
            String x = trimPunctuation(w[j]);
            if (x.equals("UA") || x.equals("UUA")) {
                reportAt = j;
                break;
            }
        }
        String t = trimPunctuation(raw);
        if (t.isEmpty()) {
            return null;
        }
        if (t.matches("UACN\\d{2}")) {
            return one(i, t.equals("UACN01") ? "Heading of an urgent pilot report bulletin."
                    : "Heading of a pilot report bulletin.");
        }
        if (t.matches("W[SACV][A-Z]{2}\\d{2}")) {
            return one(i, "Bulletin heading: the product and the area it is issued for.");
        }
        if (reportAt > 0 && i < reportAt && field.isEmpty()) {
            if (t.matches("\\d{6}")) {
                return one(i, "Filed on the " + ordinal(num(t.substring(0, 2))) + " at " + t.substring(2, 4) + ":"
                        + t.substring(4) + " UTC.");
            }
            if (t.matches("[A-Z][A-Z0-9]{2,3}")) {
                return one(i, "The station or office that passed the report on.");
            }
        }
        switch (field) {
            case "TM":
                if (t.matches("\\d{4}")) {
                    return one(i, "Observed at " + t.substring(0, 2) + ":" + t.substring(2) + " UTC.");
                }
                break;
            case "FL":
            case "FLT":
                if (t.matches("\\d{3}")) {
                    return one(i, "Altitude of the aircraft: " + level(t) + ".");
                }
                break;
            case "TP":
                return one(i, t.equals("UNKN") ? "Aircraft type not given." : "Aircraft type: " + t + ".");
            case "TA":
                m = Pattern.compile("(M|-)?(\\d{1,2})").matcher(t);
                if (m.matches()) {
                    return one(i, "Air temperature " + celsius(m.group(1) != null, m.group(2)) + ".");
                }
                break;
            case "WV":
                m = Pattern.compile("(\\d{3})(\\d{2,3})(?:KT)?").matcher(t);
                if (m.matches()) {
                    return one(i, "Wind from " + m.group(1) + "\u00b0 at " + num(m.group(2)) + " knots.");
                }
                break;
            case "OV":
                m = Pattern.compile("([A-Z][A-Z0-9]{2,3})?(\\d{3})(\\d{3})").matcher(t);
                if (m.matches()) {
                    return one(i, "Bearing " + m.group(2) + "\u00b0 and " + num(m.group(3)) + " nautical miles from "
                            + (m.group(1) != null ? m.group(1) : "the place named before") + ".");
                }
                if (t.matches("[A-Z0-9]{3,4}(-[A-Z0-9]{3,10})+")) {
                    return one(i, "Along the route between these places.");
                }
                if (t.matches("[A-Z][A-Z0-9]{2,3}")) {
                    return one(i, "Over this place.");
                }
                break;
            case "SK":
                m = Pattern.compile("(\\d{3})?(SKC|FEW|SCT|BKN|OVC)(\\d{3})?(?:-TOP(\\d{3}|UNKN))?").matcher(t);
                if (m.matches()) {
                    StringBuilder sb = new StringBuilder(AREA_WORDS.get(m.group(2)));
                    // Canada writes the base before the amount and the top after it, the US the base after it
                    String base = m.group(1) != null ? m.group(1) : m.group(4) != null || m.group(1) == null ? m.group(3) : null;
                    String top = m.group(1) != null ? m.group(3) : m.group(4);
                    if (base != null) {
                        sb.append(", base ").append(level(base));
                    }
                    if (top != null && !top.equals("UNKN")) {
                        sb.append(", top ").append(level(top));
                    }
                    return one(i, sb + ".");
                }
                m = Pattern.compile("(?:BASES?(\\d{3}))?-?(?:TOPS?(\\d{3}))?").matcher(t);
                if (m.matches() && (m.group(1) != null || m.group(2) != null)) {
                    return one(i, "Cloud" + (m.group(1) != null ? " base " + level(m.group(1)) : "")
                            + (m.group(1) != null && m.group(2) != null ? "," : "")
                            + (m.group(2) != null ? " top " + level(m.group(2)) : "") + ".");
                }
                if (t.equals("CLR")) {
                    return one(i, "Sky clear.");
                }
                break;
            case "WX":
                m = Pattern.compile("FV(\\d{2})(SM)?").matcher(t);
                if (m.matches()) {
                    return one(i, num(m.group(1)) == 99 ? "Flight visibility unrestricted."
                            : "Flight visibility " + num(m.group(1)) + " statute miles.");
                }
                break;
            default:
                break;
        }
        if (field.equals("TB") || field.equals("IC") || field.equals("SK")) {
            m = Pattern.compile("(\\d{3})-(\\d{3})").matcher(t);
            if (m.matches()) {
                return one(i, "Between " + level(m.group(1)) + " and " + level(m.group(2)) + ".");
            }
            if (t.matches("\\d{3}")) {
                return one(i, "At " + level(t) + ".");
            }
        }
        if (field.equals("TB")) {
            switch (t) {
                case "CONS":
                    return one(i, "Continuous.");
                case "INTMT":
                    return one(i, "Intermittent.");
                case "BLO":
                    return one(i, "Below the altitude that follows.");
                default:
                    break;
            }
        }
        String both = span(t);
        if (both != null) {
            return one(i, both + ".");
        }
        m = Pattern.compile("(\\d{2})(\\d{2})(\\d{2})/(\\d{2})(\\d{2})(\\d{2})").matcher(t);
        if (m.matches()) {
            return one(i, "Applies from the " + ordinal(num(m.group(1))) + " at " + m.group(2) + ":" + m.group(3)
                    + " until the " + ordinal(num(m.group(4))) + " at " + m.group(5) + ":" + m.group(6) + " UTC.");
        }
        m = Pattern.compile("(\\d{2})(\\d{2})(\\d{2})Z?").matcher(t);
        if (m.matches() && num(m.group(1)) >= 1 && num(m.group(1)) <= 31 && num(m.group(2)) < 24 && num(m.group(3)) < 60) {
            return one(i, "The " + ordinal(num(m.group(1))) + " at " + m.group(2) + ":" + m.group(3) + " UTC.");
        }
        m = Pattern.compile("(\\d{2})(\\d{2})Z").matcher(t);
        if (m.matches()) {
            return one(i, m.group(1) + ":" + m.group(2) + " UTC.");
        }
        m = Pattern.compile("FL(\\d{3})[/-](?:FL)?(\\d{3})").matcher(t);
        if (m.matches()) {
            return one(i, "Between flight levels " + m.group(1) + " and " + m.group(2) + ": " + level(m.group(1))
                    + " to " + level(m.group(2)) + ".");
        }
        m = Pattern.compile("(SFC|FZL)[/-](?:FL)?(\\d{3})").matcher(t);
        if (m.matches()) {
            return one(i, "From the " + (m.group(1).equals("SFC") ? "surface" : "freezing level") + " up to "
                    + level(m.group(2)) + ".");
        }
        m = Pattern.compile("/?([NS])(\\d{2})(\\d{2})").matcher(t);
        if (m.matches()) {
            return one(i, "Latitude " + dms(m.group(2), m.group(3), null) + (m.group(1).equals("N") ? " north." : " south."));
        }
        m = Pattern.compile("([EW])(\\d{3})(\\d{2})(?:/.*)?").matcher(t);
        if (m.matches()) {
            return one(i, "Longitude " + dms(m.group(2), m.group(3), null) + (m.group(1).equals("W") ? " west." : " east."));
        }
        m = Pattern.compile("(\\d{3})(\\d{2,3})KT").matcher(t);
        if (m.matches() && num(m.group(1)) <= 360) {
            return one(i, "From " + m.group(1) + "\u00b0 at " + num(m.group(2)) + " knots.");
        }
        m = Pattern.compile("(\\d{1,3})KT").matcher(t);
        if (m.matches()) {
            return one(i, num(m.group(1)) + " knots.");
        }
        m = Pattern.compile("(\\d{1,3})([NSEW]{1,3})").matcher(t);
        if (m.matches() && AREA_WORDS.containsKey(m.group(2))) {
            return one(i, num(m.group(1)) + " nautical miles " + AREA_WORDS.get(m.group(2)).toLowerCase(Locale.US)
                    + " of the place that follows.");
        }
        if (field.equals("SK") && t.equals("CLR")) {
            return one(i, "Sky clear.");
        }
        String word = AREA_WORDS.get(t);
        if (word != null) {
            return one(i, word + ".");
        }
        if (field.isEmpty() || field.equals("RM") || field.equals("WX")) {
            String wx = t.matches("[-+]?[A-Z]{2,6}") && Abbrev.general(t) == null ? weather(t) : null;
            if (wx != null) {
                return one(i, wx);
            }
        }
        return notam(w, i);
    }

    // ================================================================ NOTAM

    private static final Pattern NOTAM_ID = Pattern.compile("([A-Z])(\\d{4})/(\\d{2})");
    private static final String[] MONTHS = {"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct",
            "Nov", "Dec"};

    private static Hit notam(String[] w, int i) {
        String raw = w[i];
        // field markers
        String marker = stripOpen(raw);
        switch (marker) {
            case "Q)":
                return one(i, "Qualifier line. In order: FIR, NOTAM code, traffic, purpose, scope, lower limit, upper limit, centre and radius.");
            case "A)":
                return one(i, "Location: the aerodrome or FIR the NOTAM applies to.");
            case "B)":
                return one(i, "Start: when the NOTAM takes effect.");
            case "C)":
                return one(i, "End: when the NOTAM stops applying.");
            case "D)":
                return one(i, "Schedule: the times within the period when it applies.");
            case "E)":
                return one(i, "Text: what the NOTAM is about.");
            case "F)":
                return one(i, "Lower limit of the affected airspace.");
            case "G)":
                return one(i, "Upper limit of the affected airspace.");
            default:
                break;
        }
        String field = "";
        for (int j = 0; j < i; j++) {
            String f = stripOpen(w[j]);
            if (f.length() == 2 && f.charAt(1) == ')' && "QABCDEFG".indexOf(f.charAt(0)) >= 0) {
                field = f.substring(0, 1);
            }
        }
        String t = trimPunctuation(raw);
        if (t.isEmpty()) {
            return null;
        }
        if (t.matches("([A-Z]\\.){2,}[A-Z]?")) {
            t = t.replace(".", ""); // C.R.F.I. is CRFI
        }

        Matcher m = NOTAM_ID.matcher(t);
        if (m.matches() && (field.isEmpty() || field.equals("E"))) {
            String prev = i > 0 ? trimPunctuation(w[i - 1]) : "";
            String what = prev.equals("NOTAMR") ? "The NOTAM being replaced: "
                    : prev.equals("NOTAMC") ? "The NOTAM being cancelled: " : "NOTAM ";
            return one(i, what + "number " + m.group(2) + " of 20" + m.group(3) + ", series " + m.group(1) + ".");
        }
        switch (t) {
            case "NOTAMN":
                return one(i, "New NOTAM.");
            case "NOTAMR":
                return one(i, "Replaces the NOTAM whose number follows.");
            case "NOTAMC":
                return one(i, "Cancels the NOTAM whose number follows.");
            default:
                break;
        }
        if (t.matches("[A-Z]{4}/Q[A-Z]{4}/.*")) {
            String q = qualifier(t);
            if (q != null) {
                return one(i, q);
            }
        }
        if (field.equals("A") && t.matches("[A-Z]{4}")) {
            String fir = QCode.fir(t);
            return one(i, fir != null ? fir + "." : "Location indicator of the aerodrome or FIR.");
        }

        String before = i > 0 ? trimPunctuation(w[i - 1]) : "";
        boolean phone = before.equals("CTC") || before.equals("TEL") || before.equals("PHONE");
        m = Pattern.compile("(\\d{10})(EST)?").matcher(t);
        if (m.matches() && !phone) {
            String when = dateTime("20" + m.group(1));
            if (when != null) {
                String lead = field.equals("B") ? "Takes effect " : field.equals("C") ? "Ends " : "";
                String s = lead.isEmpty() ? capital(when) : lead + when;
                return one(i, s + (m.group(2) != null ? " (estimated)." : "."));
            }
        }
        if (t.matches("\\d{12}")) {
            String when = dateTime(t);
            if (when != null) {
                return one(i, capital(when) + ".");
            }
        }
        if (t.equals("PERM")) {
            return one(i, "Permanent: no end date.");
        }
        m = Pattern.compile("(\\d{2})(\\d{2})-(\\d{2})(\\d{2})").matcher(t);
        if (m.matches() && num(m.group(1)) <= 24 && num(m.group(3)) <= 24 && num(m.group(2)) < 60 && num(m.group(4)) < 60) {
            return one(i, "From " + m.group(1) + ":" + m.group(2) + " to " + m.group(3) + ":" + m.group(4) + " UTC.");
        }
        m = Pattern.compile("(\\d{1,6})FT").matcher(t);
        if (m.matches()) {
            return one(i, feet(num(m.group(1))) + ".");
        }
        m = Pattern.compile("(\\d{1,4}(?:\\.\\d+)?)NM").matcher(t);
        if (m.matches()) {
            return one(i, m.group(1) + " nautical miles.");
        }
        m = Pattern.compile("FL(\\d{3})").matcher(t);
        if (m.matches()) {
            return one(i, "Flight level " + m.group(1) + ": " + feet(num(m.group(1)) * 100)
                    + " on the standard pressure setting.");
        }
        m = Pattern.compile("(\\d{2,3}(?:\\.\\d{1,3})?)(MHZ|KHZ)").matcher(t);
        if (m.matches()) {
            return one(i, "Frequency " + m.group(1) + (m.group(2).equals("MHZ") ? " MHz." : " kHz."));
        }
        m = Pattern.compile("(\\d{2})(\\d{2})(\\d{2})?N(\\d{3})(\\d{2})(\\d{2})?W").matcher(t);
        if (m.matches()) {
            return one(i, "Position " + dms(m.group(1), m.group(2), m.group(3)) + " north, "
                    + dms(m.group(4), m.group(5), m.group(6)) + " west.");
        }
        m = Pattern.compile("(\\d{2})(\\d{2})(\\d{2})?N").matcher(t);
        if (m.matches() && num(m.group(1)) <= 90 && num(m.group(2)) < 60) {
            return one(i, "Latitude " + dms(m.group(1), m.group(2), m.group(3)) + " north.");
        }
        m = Pattern.compile("(\\d{3})(\\d{2})(\\d{2})?W").matcher(t);
        if (m.matches() && num(m.group(1)) <= 180 && num(m.group(2)) < 60) {
            return one(i, "Longitude " + dms(m.group(1), m.group(2), m.group(3)) + " west.");
        }
        if (t.matches("\\d{2}[LCR]?(/\\d{2}[LCR]?)?") && (before.equals("RWY") || before.equals("RSC"))) {
            return one(i, "Runway " + t + ".");
        }
        if (t.matches("[0-6]/[0-6]/[0-6]")) {
            return one(i, "Runway condition code for each third of the runway, from 6 (dry) down to 0 (nil braking).");
        }
        String a = Abbrev.general(t);
        if (a != null) {
            return one(i, a + ".");
        }
        // MON-FRI, SR-SS, LOC/DME and the like: explain the parts when every part is known
        if (t.contains("-") || t.contains("/")) {
            boolean range = t.contains("-") && !t.contains("/");
            String[] parts = t.split("[-/]");
            List<String> meanings = new ArrayList<>();
            for (String part : parts) {
                String x = Abbrev.general(part);
                if (x == null) {
                    meanings.clear();
                    break;
                }
                meanings.add(meanings.isEmpty() ? x : x.toLowerCase(Locale.US));
            }
            if (meanings.size() >= 2) {
                return one(i, String.join(range ? " to " : " / ", meanings) + ".");
            }
        }
        return null;
    }

    /** "CZWG/QOLAS/IV/M/AE/000/010/4954N09711W005" spelled out line by line. */
    static String qualifier(String q) {
        String[] p = q.split("/");
        if (p.length < 5 || p[1].length() != 5) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        String fir = QCode.fir(p[0]);
        sb.append("FIR: ").append(p[0]).append(fir != null ? " (" + fir + ")" : "");
        String subjectCode = p[1].substring(1, 3);
        String conditionCode = p[1].substring(3, 5);
        String subject = QCode.subject(subjectCode);
        String condition = QCode.condition(conditionCode);
        sb.append("\nSubject (").append(subjectCode).append("): ")
                .append(subject != null ? subject : "not in the decoder's table");
        sb.append("\nCondition (").append(conditionCode).append("): ")
                .append(condition != null ? condition : "not in the decoder's table");
        String traffic = p[2].equals("IV") ? "IFR and VFR" : p[2].equals("I") ? "IFR only"
                : p[2].equals("V") ? "VFR only" : p[2].equals("K") ? "checklist" : p[2];
        sb.append("\nTraffic: ").append(traffic);
        List<String> purpose = new ArrayList<>();
        for (char c : p[3].toCharArray()) {
            switch (c) {
                case 'N':
                    purpose.add("immediate attention of flight crews");
                    break;
                case 'B':
                    purpose.add("included in pre-flight briefings");
                    break;
                case 'O':
                    purpose.add("significant for flight operations");
                    break;
                case 'M':
                    purpose.add("miscellaneous, not in briefings unless requested");
                    break;
                case 'K':
                    purpose.add("checklist");
                    break;
                default:
                    break;
            }
        }
        sb.append("\nPurpose: ").append(purpose.isEmpty() ? p[3] : String.join("; ", purpose));
        List<String> scope = new ArrayList<>();
        for (char c : p[4].toCharArray()) {
            switch (c) {
                case 'A':
                    scope.add("aerodrome");
                    break;
                case 'E':
                    scope.add("en route");
                    break;
                case 'W':
                    scope.add("navigation warning");
                    break;
                case 'K':
                    scope.add("checklist");
                    break;
                default:
                    break;
            }
        }
        sb.append("\nScope: ").append(scope.isEmpty() ? p[4] : String.join(" and ", scope));
        if (p.length >= 7 && p[5].matches("\\d{3}") && p[6].matches("\\d{3}")) {
            String lower = p[5].equals("000") ? "surface" : "FL" + p[5];
            String upper = p[6].equals("999") ? "unlimited" : "FL" + p[6];
            sb.append("\nVertical limits: ").append(lower).append(" to ").append(upper);
        }
        if (p.length >= 8) {
            Matcher m = Pattern.compile("(\\d{2})(\\d{2})([NS])(\\d{3})(\\d{2})([EW])(\\d{3})").matcher(p[7]);
            if (m.matches()) {
                int radius = num(m.group(7));
                sb.append("\nCentre: ").append(m.group(1)).append("°").append(m.group(2)).append("'")
                        .append(m.group(3)).append(" ").append(m.group(4)).append("°").append(m.group(5)).append("'")
                        .append(m.group(6)).append(radius == 999 ? ", whole area" : ", radius " + radius + " NM");
            }
        }
        return sb.toString();
    }

    /** "202611251408" -> "25 Nov 2026 at 14:08 UTC"; null when it is not a plausible date. */
    private static String dateTime(String d) {
        int year = num(d.substring(0, 4));
        int month = num(d.substring(4, 6));
        int day = num(d.substring(6, 8));
        int hour = num(d.substring(8, 10));
        int minute = num(d.substring(10, 12));
        if (month < 1 || month > 12 || day < 1 || day > 31 || hour > 24 || minute > 59) {
            return null;
        }
        return day + " " + MONTHS[month - 1] + " " + year + " at " + d.substring(8, 10) + ":" + d.substring(10, 12)
                + " UTC";
    }

    // ================================================================ helpers

    private static Hit one(int i, String text) {
        return new Hit(i, i, text);
    }

    /** METAR / TAF word without the end-of-report "=". */
    private static String clean(String w) {
        String t = w.trim();
        while (t.length() > 1 && t.endsWith("=")) {
            t = t.substring(0, t.length() - 1);
        }
        return t;
    }

    private static String stripOpen(String w) {
        String t = w.trim();
        while (t.startsWith("(")) {
            t = t.substring(1);
        }
        return t;
    }

    /** NOTAM word without surrounding brackets and sentence punctuation. */
    private static String trimPunctuation(String w) {
        int a = 0;
        int b = w.length();
        while (a < b && "(\"'".indexOf(w.charAt(a)) >= 0) {
            a++;
        }
        while (b > a && ").,;:\"'".indexOf(w.charAt(b - 1)) >= 0) {
            b--;
        }
        return w.substring(a, b).toUpperCase(Locale.US);
    }

    private static int indexOf(String[] w, String word) {
        for (int k = 0; k < w.length; k++) {
            if (clean(w[k]).equals(word)) {
                return k;
            }
        }
        return -1;
    }

    private static int num(String s) {
        return Integer.parseInt(s);
    }

    private static String ordinal(int n) {
        int mod100 = n % 100;
        int mod10 = n % 10;
        String suffix = (mod100 >= 11 && mod100 <= 13) ? "th" : mod10 == 1 ? "st" : mod10 == 2 ? "nd"
                : mod10 == 3 ? "rd" : "th";
        return n + suffix;
    }

    private static String thousands(int n) {
        return String.format(Locale.US, "%,d", n);
    }

    private static String feet(int n) {
        return thousands(n) + " ft";
    }

    private static String celsius(boolean minus, String digits) {
        int v = num(digits);
        return (minus && v != 0 ? "−" : "") + v + " °C";
    }

    private static String tenths(String sign, String whole, String tenth) {
        boolean minus = sign.equals("1");
        return (minus ? "−" : "") + num(whole) + "." + tenth;
    }

    private static String moreLess(String pm) {
        return pm == null ? "" : pm.equals("P") ? "more than " : "less than ";
    }

    private static String dms(String d, String m, String s) {
        return num(d) + "°" + m + "'" + (s != null ? s + "\"" : "");
    }

    private static String join(List<String> names) {
        if (names.isEmpty()) {
            return "";
        }
        if (names.size() == 1) {
            return names.get(0);
        }
        return String.join(", ", names.subList(0, names.size() - 1)) + " and " + names.get(names.size() - 1);
    }

    private static String capital(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
