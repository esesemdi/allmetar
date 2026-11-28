package io.github.esesemdi.allmetar.core;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Wildfires and their smoke around an aerodrome, as layers of one picture: a base map, the fires
 * (satellite hotspots of the last 24 hours and the outlines of fires that are still burning) and
 * the smoke forecast for a chosen hour.
 *
 * Fires and base map: Canadian Wildland Fire Information System (Natural Resources Canada), which
 * covers North America. Smoke: Environment and Climate Change Canada's FireWork forecast (RAQDPS).
 * Fires reported by the fire agencies: the copy of the CWFIS active fire list kept by Esri Canada,
 * and for the United States the National Interagency Fire Center's list of current incidents.
 */
public final class FireMap {
    public static final String SECTION = "FIRE";
    /** Smoke at the surface, drawn as the visibility it leaves. */
    public static final String SURFACE = "SURFACE";
    /** Smoke in the whole column of air above: what is seen from the cockpit as haze layers. */
    public static final String ALOFT = "ALOFT";

    /** Nautical miles from the aerodrome to the top and bottom edges of the picture. */
    public static final int HALF_HEIGHT_NM = 300;
    /** Hotspots are counted within this many nautical miles. */
    public static final int NEAR_NM = 100;
    public static final int SIZE = 900;

    static final String CWFIS_WMS = "https://cwfis.cfs.nrcan.gc.ca/geoserver/public/wms";
    static final String CWFIS_WFS = "https://cwfis.cfs.nrcan.gc.ca/geoserver/public/ows";
    static final String GEOMET = "https://geo.weather.gc.ca/geomet";
    static final String REPORTED = "https://services.arcgis.com/wjcPoefzjpzCgffS/arcgis/rest/services/activefires/FeatureServer/0/query";
    static final String REPORTED_US = "https://services3.arcgis.com/T4QMspbfLg3qTGWY/arcgis/rest/services/WFIGS_Incident_Locations_Current/FeatureServer/0/query";
    /** A US incident nobody has touched for this long is taken to be over. */
    private static final long US_STALE = 14 * 86400L;
    private static final double HA_PER_ACRE = 0.40468564224;
    /** The most reported fires kept for one aerodrome (the nearest ones). */
    public static final int MAX_FIRES = 8;
    private static final String SMOKE_SURFACE = "RAQDPS.Sfc_PM2.5-WildfireSmokePlume";
    private static final String SMOKE_ALOFT = "RAQDPS.EAtm_PM2.5-WildfireSmokePlume";
    private static final String VISIBILITY_STYLE = "Visibility_SmokePlume_0.5to270SM_Dis";

    private static final String[] FRAMES = {"NOW", "+6H", "+12H", "+24H", "+48H"};
    private static final int[] FRAME_HOURS = {0, 6, 12, 24, 48};
    /** A fire outline is drawn while a hotspot was seen in it within this many days. */
    private static final int OUTLINE_DAYS = 3;
    private static final DateTimeFormatter ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
            .withZone(ZoneOffset.UTC);

    private FireMap() {
    }

    public static List<String> kinds() {
        return Arrays.asList(SURFACE, ALOFT);
    }

    public static List<String> frames() {
        return Arrays.asList(FRAMES);
    }

    /** The whole hour a frame shows; the first frame when the name is not one of them. */
    public static long frameTime(String frame, long now) {
        long hour = now - Math.floorMod(now, 3600L);
        for (int i = 0; i < FRAMES.length; i++) {
            if (FRAMES[i].equals(frame)) {
                return hour + FRAME_HOURS[i] * 3600L;
            }
        }
        return hour;
    }

    /**
     * {south, west, north, east} of the picture: a square on the ground, so wider in degrees of
     * longitude the further north the aerodrome is.
     */
    public static double[] box(double lat, double lon) {
        double half = HALF_HEIGHT_NM / 60.0;
        double centre = Math.max(-80, Math.min(80, lat));
        double halfLon = half / Math.cos(Math.toRadians(centre));
        return new double[]{centre - half, lon - halfLon, centre + half, lon + halfLon};
    }

    private static String n(double v) {
        return String.format(Locale.US, "%.3f", v);
    }

    private static String place(double lat, double lon) {
        return String.format(Locale.US, "%.2f_%.2f", lat, lon).replace('-', 'm');
    }

    /** WMS 1.1.1 takes west,south,east,north. */
    private static String cwfis(double[] b, String rest) {
        return CWFIS_WMS + "?service=WMS&version=1.1.1&request=GetMap&srs=EPSG:4326&format=image/png"
                + "&bbox=" + n(b[1]) + "," + n(b[0]) + "," + n(b[3]) + "," + n(b[2])
                + "&width=" + SIZE + "&height=" + SIZE + rest;
    }

    /** Land, lakes and borders. It never changes, so one copy is kept. */
    public static Imagery.Pic base(double lat, double lon) {
        String url = cwfis(box(lat, lon), "&layers=public:basemap_land,public:basemap_na_lakes,public:basemap_inside_bndry");
        return new Imagery.Pic(SECTION, "", "", url, "fire_base_" + place(lat, lon) + ".png", 0, 0, 1f);
    }

    /** Provincial and state borders on their own, to draw over the smoke so that they stay visible. */
    public static Imagery.Pic borders(double lat, double lon) {
        String url = cwfis(box(lat, lon), "&transparent=true&layers=public:basemap_inside_bndry");
        return new Imagery.Pic(SECTION, "", "", url, "fire_borders_" + place(lat, lon) + ".png", 0, 0, 1f);
    }

    /** Hotspots of the last 24 hours and the outlines of fires seen burning in the last days. */
    public static Imagery.Pic fires(double lat, double lon, long now) {
        String since = ISO.format(Instant.ofEpochSecond(now - Math.floorMod(now, 86400L) - OUTLINE_DAYS * 86400L));
        String url = cwfis(box(lat, lon), "&transparent=true&layers=public:m3_polygons_current,public:hotspots_last24hrs"
                + "&cql_filter=lastdate%20AFTER%20" + since + ";INCLUDE");
        return new Imagery.Pic(SECTION, "", "", url, "fire_spots_" + place(lat, lon) + ".png", 0, 1800, 1f);
    }

    /** The smoke forecast for one hour. WMS 1.3.0 takes south,west,north,east. */
    public static Imagery.Pic smoke(double lat, double lon, String kind, long hour) {
        boolean aloft = ALOFT.equals(kind);
        double[] b = box(lat, lon);
        String url = GEOMET + "?service=WMS&version=1.3.0&request=GetMap&crs=EPSG:4326&format=image/png&transparent=true"
                + "&layers=" + (aloft ? SMOKE_ALOFT : SMOKE_SURFACE)
                + (aloft ? "" : "&styles=" + VISIBILITY_STYLE)
                + "&bbox=" + n(b[0]) + "," + n(b[1]) + "," + n(b[2]) + "," + n(b[3])
                + "&width=" + SIZE + "&height=" + SIZE
                + "&time=" + ISO.format(Instant.ofEpochSecond(hour));
        String key = "fire_smoke_" + (aloft ? "aloft" : "surface") + "_" + (hour / 3600) + "_" + place(lat, lon) + ".png";
        return new Imagery.Pic(SECTION, aloft ? ALOFT : SURFACE, "", url, key, hour, 3 * 3600, 1f);
    }

    /** What the stars of the fire layer mean (how long ago each hotspot was seen). */
    public static Imagery.Pic firesLegend() {
        String url = CWFIS_WMS + "?service=WMS&version=1.1.1&request=GetLegendGraphic&format=image/png"
                + "&layer=public:hotspots_last24hrs";
        return new Imagery.Pic(SECTION, "", "", url, "fire_legend_spots.png", 0, 0, 1.8f);
    }

    /** The colour scale that goes with a kind of smoke picture. */
    public static Imagery.Pic legend(String kind) {
        boolean aloft = ALOFT.equals(kind);
        String url = GEOMET + "?service=WMS&version=1.3.0&request=GetLegendGraphic&format=image/png&sld_version=1.1.0"
                + "&layer=" + (aloft ? SMOKE_ALOFT : SMOKE_SURFACE)
                + (aloft ? "" : "&style=" + VISIBILITY_STYLE);
        return new Imagery.Pic(SECTION, aloft ? ALOFT : SURFACE, "", url,
                "fire_legend_" + (aloft ? "aloft" : "surface") + ".png", 0, 0, 0.27f);
    }

    // ------------------------------------------------------------ hotspots near the aerodrome

    /** What the satellites saw burning near an aerodrome in the last 24 hours. */
    public static final class Hotspots {
        /** How many within {@link #NEAR_NM}. */
        public final int count;
        /** Nautical miles to the nearest one; meaningless when there are none. */
        public final int nearestNm;
        /** Compass point towards the nearest one, e.g. "NE". */
        public final String direction;

        Hotspots(int count, int nearestNm, String direction) {
            this.count = count;
            this.nearestNm = nearestNm;
            this.direction = direction;
        }

        /** "34 NM NE", or "" when there are none. */
        public String nearest() {
            return count == 0 ? "" : nearestNm + " NM " + direction;
        }
    }

    /** The hotspots in the box around the circle of {@link #NEAR_NM}, as a small table. */
    public static String hotspotsUrl(double lat, double lon) {
        double half = NEAR_NM / 60.0;
        double halfLon = half / Math.cos(Math.toRadians(Math.max(-80, Math.min(80, lat))));
        return CWFIS_WFS + "?service=WFS&version=2.0.0&request=GetFeature&typeNames=public:hotspots_last24hrs"
                + "&outputFormat=csv&propertyName=lat,lon,rep_date,frp&count=3000"
                + "&cql_filter=lat%20BETWEEN%20" + n(lat - half) + "%20AND%20" + n(lat + half)
                + "%20AND%20lon%20BETWEEN%20" + n(lon - halfLon) + "%20AND%20" + n(lon + halfLon);
    }

    /** Reads the table. Throws when the answer is not one (an error page, for instance). */
    public static Hotspots parseHotspots(String csv, double lat, double lon) {
        String[] lines = csv == null ? new String[0] : csv.split("\\r?\\n");
        if (lines.length == 0 || lines[0].trim().isEmpty()) {
            throw new IllegalArgumentException("Empty answer");
        }
        List<String> header = new ArrayList<>();
        for (String h : lines[0].split(",")) {
            header.add(h.trim().toLowerCase(Locale.US));
        }
        int latAt = header.indexOf("lat");
        int lonAt = header.indexOf("lon");
        if (latAt < 0 || lonAt < 0) {
            throw new IllegalArgumentException("Not a hotspot table");
        }
        int count = 0;
        double nearest = Double.MAX_VALUE;
        double bearing = 0;
        for (int i = 1; i < lines.length; i++) {
            String[] cell = lines[i].split(",");
            if (cell.length <= Math.max(latAt, lonAt)) {
                continue;
            }
            double la;
            double lo;
            try {
                la = Double.parseDouble(cell[latAt].trim());
                lo = Double.parseDouble(cell[lonAt].trim());
            } catch (NumberFormatException e) {
                continue;
            }
            double d = E6B.distance(lat, lon, la, lo);
            if (d > NEAR_NM) {
                continue;
            }
            count++;
            if (d < nearest) {
                nearest = d;
                bearing = E6B.course(lat, lon, la, lo);
            }
        }
        return new Hotspots(count, count == 0 ? 0 : (int) Math.round(nearest), count == 0 ? "" : E6B.compassPoint(bearing));
    }

    // ------------------------------------------------------------ fires reported by the agencies

    /** A wildfire as its fire agency reports it. */
    public static final class Fire {
        /** Nautical miles from the aerodrome. */
        public final int nm;
        /** Compass point towards it, e.g. "NW". */
        public final String direction;
        /** Size in hectares; negative when not given. */
        public final double hectares;
        /** OC out of control, BH being held, UC under control, or words such as "40% CONTAINED"; "" when not given. */
        public final String stage;
        /** Province, territory or park agency, e.g. "MB"; "conus" for the United States. */
        public final String agency;

        public Fire(int nm, String direction, double hectares, String stage, String agency) {
            this.nm = nm;
            this.direction = direction;
            this.hectares = hectares;
            this.stage = stage;
            this.agency = agency;
        }

        /** The stage of control in words. */
        public String stageName() {
            switch (stage) {
                case "OC":
                    return "OUT OF CONTROL";
                case "BH":
                    return "BEING HELD";
                case "UC":
                    return "UNDER CONTROL";
                default:
                    return stage;
            }
        }

        Map<String, Object> toJson() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("nm", nm);
            m.put("dir", direction);
            m.put("ha", hectares);
            m.put("stage", stage);
            m.put("agency", agency);
            return m;
        }

        static Fire fromJson(Map<String, Object> m) {
            double ha = -1;
            Object h = m.get("ha");
            if (h instanceof Number) {
                ha = ((Number) h).doubleValue();
            }
            return new Fire((int) Json.lng(m, "nm", 0), Json.str(m, "dir", ""), ha, Json.str(m, "stage", ""),
                    Json.str(m, "agency", ""));
        }
    }

    /** The box around the circle of {@link #NEAR_NM}, as both fire lists want it. */
    private static String envelope(double lat, double lon) {
        double half = NEAR_NM / 60.0;
        double halfLon = half / Math.cos(Math.toRadians(Math.max(-80, Math.min(80, lat))));
        return "&geometry=" + n(lon - halfLon) + "," + n(lat - half) + "," + n(lon + halfLon) + "," + n(lat + half)
                + "&geometryType=esriGeometryEnvelope&inSR=4326&spatialRel=esriSpatialRelIntersects";
    }

    /** Fires the Canadian agencies list near the aerodrome. */
    public static String reportedUrl(double lat, double lon) {
        return REPORTED + "?where=1%3D1" + envelope(lat, lon)
                + "&outFields=Agency,Latitude,Longitude,Hectares__Ha_,Stage_of_Control&returnGeometry=false&f=json";
    }

    /** Wildfires (not prescribed burns) the US agencies list near the aerodrome. */
    public static String reportedUsUrl(double lat, double lon) {
        return REPORTED_US + "?where=IncidentTypeCategory%3D%27WF%27" + envelope(lat, lon)
                + "&outFields=IncidentSize,PercentContained,ModifiedOnDateTime_dt,POOState"
                + "&returnGeometry=true&outSR=4326&f=json";
    }

    /** The US wildfires within {@link #NEAR_NM} that are not contained yet. Throws when the answer is an error. */
    public static List<Fire> parseReportedUs(String json, double lat, double lon, long now) {
        Map<String, Object> root = Json.obj(Json.parse(json));
        if (!root.containsKey("features")) {
            throw new IllegalArgumentException("Not a list of fires");
        }
        List<Fire> out = new ArrayList<>();
        for (Object o : Json.arr(root.get("features"))) {
            Map<String, Object> a = Json.obj(Json.obj(o).get("attributes"));
            Map<String, Object> g = Json.obj(Json.obj(o).get("geometry"));
            Object x = g.get("x");
            Object y = g.get("y");
            if (!(x instanceof Number) || !(y instanceof Number)) {
                continue;
            }
            Object contained = a.get("PercentContained");
            if (contained instanceof Number && ((Number) contained).doubleValue() >= 100) {
                continue;
            }
            long touched = Json.lng(a, "ModifiedOnDateTime_dt", 0) / 1000;
            if (touched > 0 && now - touched > US_STALE) {
                continue;
            }
            double la = ((Number) y).doubleValue();
            double lo = ((Number) x).doubleValue();
            double d = E6B.distance(lat, lon, la, lo);
            if (d > NEAR_NM) {
                continue;
            }
            Object acres = a.get("IncidentSize");
            String state = Json.str(a, "POOState", "").trim();
            out.add(new Fire((int) Math.round(d), E6B.compassPoint(E6B.course(lat, lon, la, lo)),
                    acres instanceof Number ? ((Number) acres).doubleValue() * HA_PER_ACRE : -1,
                    contained instanceof Number ? Math.round(((Number) contained).doubleValue()) + "% CONTAINED" : "",
                    state.startsWith("US-") ? state.substring(3) : state));
        }
        return out;
    }

    /** Nearest first. */
    public static void sort(List<Fire> fires) {
        Collections.sort(fires, new Comparator<Fire>() {
            @Override
            public int compare(Fire x, Fire y) {
                return Integer.compare(x.nm, y.nm);
            }
        });
    }

    /** The fires within {@link #NEAR_NM} that are not out, nearest first. Throws when the answer is an error. */
    public static List<Fire> parseReported(String json, double lat, double lon) {
        Map<String, Object> root = Json.obj(Json.parse(json));
        if (!root.containsKey("features")) {
            throw new IllegalArgumentException("Not a list of fires");
        }
        List<Fire> out = new ArrayList<>();
        for (Object o : Json.arr(root.get("features"))) {
            Map<String, Object> a = Json.obj(Json.obj(o).get("attributes"));
            Object la = a.get("Latitude");
            Object lo = a.get("Longitude");
            if (!(la instanceof Number) || !(lo instanceof Number)) {
                continue;
            }
            String stage = Json.str(a, "Stage_of_Control", "").trim().toUpperCase(Locale.US);
            if (stage.equals("EX") || Json.str(a, "Agency", "").trim().equalsIgnoreCase("conus")) {
                continue; // out, or a US fire: those come from the US list
            }
            double d = E6B.distance(lat, lon, ((Number) la).doubleValue(), ((Number) lo).doubleValue());
            if (d > NEAR_NM) {
                continue;
            }
            Object ha = a.get("Hectares__Ha_");
            out.add(new Fire((int) Math.round(d),
                    E6B.compassPoint(E6B.course(lat, lon, ((Number) la).doubleValue(), ((Number) lo).doubleValue())),
                    ha instanceof Number ? ((Number) ha).doubleValue() : -1, stage, Json.str(a, "Agency", "").trim()));
        }
        sort(out);
        return out;
    }
}
