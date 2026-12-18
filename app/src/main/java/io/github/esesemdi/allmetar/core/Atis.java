package io.github.esesemdi.allmetar.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The text of an aerodrome's ATIS, where it is published as data.
 *
 * United States: the FAA's digital ATIS, which about 75 large airports have, read through the
 * community service datis.clowd.io. Canada: NAV CANADA shows ATIS text only on its NC-AeroView
 * site and offers no data service for it, so there is nothing to read here.
 */
public final class Atis {
    public static final String SOURCE = "https://datis.clowd.io/api/";
    /** Where NAV CANADA shows the ATIS text of Canadian aerodromes. */
    public static final String NAV_CANADA_PAGE = "https://spaces.navcanada.ca/workspace/aeroview";

    private static final String[] LETTERS = {"ALFA", "BRAVO", "CHARLIE", "DELTA", "ECHO", "FOXTROT", "GOLF", "HOTEL",
            "INDIA", "JULIETT", "KILO", "LIMA", "MIKE", "NOVEMBER", "OSCAR", "PAPA", "QUEBEC", "ROMEO", "SIERRA",
            "TANGO", "UNIFORM", "VICTOR", "WHISKEY", "X-RAY", "YANKEE", "ZULU"};

    private Atis() {
    }

    /** One recording: some airports have one for arrivals and one for departures. */
    public static final class Item {
        /** "arr", "dep" or "combined". */
        public final String type;
        /** The letter of the recording; empty when not given. */
        public final String code;
        public final String text;
        /** Epoch seconds the source last saw it; 0 when not given. */
        public final long updated;

        public Item(String type, String code, String text, long updated) {
            this.type = type == null ? "" : type;
            this.code = code == null ? "" : code;
            this.text = text == null ? "" : text;
            this.updated = updated;
        }

        /** "INFORMATION KILO" or "ARRIVAL INFORMATION MIKE". */
        public String title() {
            String kind = type.equals("arr") ? "ARRIVAL " : type.equals("dep") ? "DEPARTURE " : "";
            return kind + "INFORMATION" + (code.isEmpty() ? "" : " " + letterName(code));
        }

        Map<String, Object> toJson() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("t", type);
            m.put("c", code);
            m.put("x", text);
            m.put("u", updated);
            return m;
        }

        static Item fromJson(Map<String, Object> m) {
            return new Item(Json.str(m, "t", ""), Json.str(m, "c", ""), Json.str(m, "x", ""), Json.lng(m, "u", 0));
        }
    }

    /** "K" gives "KILO"; anything that is not one letter comes back as it is. */
    public static String letterName(String code) {
        String c = code == null ? "" : code.trim().toUpperCase(Locale.US);
        return c.length() == 1 && c.charAt(0) >= 'A' && c.charAt(0) <= 'Z' ? LETTERS[c.charAt(0) - 'A'] : c;
    }

    /** True for identifiers the digital ATIS can exist for: the United States and its territories. */
    public static boolean covered(String id, String country) {
        return id != null && id.matches("[KPT][A-Z]{3}") && !"CA".equals(country);
    }

    public static String url(String id) {
        return SOURCE + id;
    }

    /** The recordings in an answer: arrival first, then departure. Empty when the airport has none. */
    public static List<Item> parse(String body) throws Feeds.FeedException {
        List<Item> out = new ArrayList<>();
        if (body == null || body.trim().isEmpty()) {
            return out;
        }
        Object root;
        try {
            root = Json.parse(body);
        } catch (Json.JsonException e) {
            throw new Feeds.FeedException("Unreadable ATIS response");
        }
        if (!(root instanceof List)) {
            return out; // {"error": "No results found"}
        }
        for (Object o : Json.arr(root)) {
            if (!(o instanceof Map)) {
                continue;
            }
            Map<String, Object> m = Json.obj(o);
            String text = Json.str(m, "datis", "").replaceAll("\\s+", " ").trim();
            if (text.isEmpty()) {
                continue;
            }
            out.add(new Item(Json.str(m, "type", "").toLowerCase(Locale.US), Json.str(m, "code", "").trim(), text,
                    Feeds.isoToEpoch(Json.str(m, "updatedAt", ""))));
        }
        java.util.Collections.sort(out, (a, b) -> rank(a.type) - rank(b.type));
        return out;
    }

    private static int rank(String type) {
        return type.equals("combined") ? 0 : type.equals("arr") ? 1 : type.equals("dep") ? 2 : 3;
    }
}
