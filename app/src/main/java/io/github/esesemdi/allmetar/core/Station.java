package io.github.esesemdi.allmetar.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Everything stored for one saved location. Immutable; change it through {@link #edit()}. */
public final class Station {
    public final String id;
    public final String name;
    /** May be null when the identifier is not in the bundled aerodrome data. */
    public final Airport airport;
    /** Newest first. */
    public final List<Metar> metars;
    /** Newest first. */
    public final List<Taf> tafs;
    public final List<Notam> notams;
    /** The user's own version of the frequency list; null while the built-in list is unchanged. */
    public final List<Freq> freqsEdit;
    /** The user's own version of the runway list; null while the built-in list is unchanged. */
    public final List<Runway> runwaysEdit;
    /** Elevation in feet as entered by the user; null while the built-in value is unchanged. */
    public final String elevEdit;
    /** Fields the user added (heading + text). */
    public final List<Note> notes;
    /** Epoch seconds of the last successful fetch of each product; 0 = never. */
    public final long metarAt;
    public final long tafAt;
    public final long notamAt;
    /** METAR history is complete up to this time (epoch seconds); 0 = week of history not loaded yet. */
    public final long histTo;
    /** Last weather fetch problem, or null. */
    public final String wxError;
    /** Last NOTAM fetch problem, or null. */
    public final String notamError;
    /** This location's weather watch. */
    public final Watch watch;
    /** Watch targets (a bit per parameter) the current forecast has already been announced for. */
    public final int alerted;
    /** The station whose METARs are shown because this aerodrome has none; "" when it has its own. */
    public final String near;
    /** Where that station lies, e.g. "12 NM NW". */
    public final String nearInfo;
    /** The same for the TAF. */
    public final String nearTaf;
    public final String nearTafInfo;
    /** Epoch seconds a nearby station was last looked for. */
    public final long nearAt;
    /** SIGMETs, AIRMETs and pilot reports for the area, newest first; old ones are kept as history. */
    public final List<Area.Item> area;
    /** Epoch seconds of the last area download, 0 when never. */
    public final long areaAt;
    public final String areaError;
    /** Upper wind forecasts, earliest period first. */
    public final List<Area.Winds> winds;
    public final long windsAt;
    /** Satellite hotspots within 100 NM in the last 24 hours; -1 when not looked up yet. */
    public final int hotspots;
    /** Distance and direction to the nearest of them, e.g. "34 NM NE"; "" when there are none. */
    public final String hotspotNear;
    public final long hotspotsAt;
    /** The ATIS recordings last read; empty when the aerodrome has none that can be read. */
    public final List<Atis.Item> atis;
    /** Epoch seconds the ATIS was last asked for and answered; 0 when never. */
    public final long atisAt;
    /** Wildfires within 100 NM that the fire agencies report as not out, nearest first. */
    public final List<FireMap.Fire> fires;
    /** How many of those there are in all (the list keeps the nearest); -1 when not looked up yet. */
    public final int fireCount;

    private Station(Edit e) {
        this.id = e.id;
        this.name = e.name == null ? "" : e.name;
        this.airport = e.airport;
        this.metars = Collections.unmodifiableList(new ArrayList<>(e.metars));
        this.tafs = Collections.unmodifiableList(new ArrayList<>(e.tafs));
        this.notams = Collections.unmodifiableList(new ArrayList<>(e.notams));
        this.freqsEdit = e.freqsEdit == null ? null : Collections.unmodifiableList(new ArrayList<>(e.freqsEdit));
        this.runwaysEdit = e.runwaysEdit == null ? null
                : Collections.unmodifiableList(new ArrayList<>(e.runwaysEdit));
        this.elevEdit = e.elevEdit;
        this.notes = Collections.unmodifiableList(new ArrayList<>(e.notes));
        this.metarAt = e.metarAt;
        this.tafAt = e.tafAt;
        this.notamAt = e.notamAt;
        this.histTo = e.histTo;
        this.wxError = e.wxError;
        this.notamError = e.notamError;
        this.watch = e.watch == null ? Watch.none() : e.watch;
        this.alerted = e.alerted;
        this.near = e.near == null ? "" : e.near;
        this.nearInfo = e.nearInfo == null ? "" : e.nearInfo;
        this.nearTaf = e.nearTaf == null ? "" : e.nearTaf;
        this.nearTafInfo = e.nearTafInfo == null ? "" : e.nearTafInfo;
        this.nearAt = e.nearAt;
        this.area = Collections.unmodifiableList(new ArrayList<>(e.area));
        this.areaAt = e.areaAt;
        this.areaError = e.areaError;
        this.winds = Collections.unmodifiableList(new ArrayList<>(e.winds));
        this.windsAt = e.windsAt;
        this.hotspots = e.hotspots;
        this.hotspotNear = e.hotspotNear == null ? "" : e.hotspotNear;
        this.hotspotsAt = e.hotspotsAt;
        this.atis = Collections.unmodifiableList(new ArrayList<>(e.atis));
        this.atisAt = e.atisAt;
        this.fires = Collections.unmodifiableList(new ArrayList<>(e.fires));
        this.fireCount = e.fireCount;
    }

    public static Station create(String id, String name, Airport airport) {
        Edit e = new Edit();
        e.id = id;
        e.name = name;
        e.airport = airport;
        return e.build();
    }

    public Edit edit() {
        Edit e = new Edit();
        e.id = id;
        e.name = name;
        e.airport = airport;
        e.metars = new ArrayList<>(metars);
        e.tafs = new ArrayList<>(tafs);
        e.notams = new ArrayList<>(notams);
        e.freqsEdit = freqsEdit == null ? null : new ArrayList<>(freqsEdit);
        e.runwaysEdit = runwaysEdit == null ? null : new ArrayList<>(runwaysEdit);
        e.elevEdit = elevEdit;
        e.notes = new ArrayList<>(notes);
        e.metarAt = metarAt;
        e.tafAt = tafAt;
        e.notamAt = notamAt;
        e.histTo = histTo;
        e.wxError = wxError;
        e.notamError = notamError;
        e.watch = watch;
        e.alerted = alerted;
        e.near = near;
        e.nearInfo = nearInfo;
        e.nearTaf = nearTaf;
        e.nearTafInfo = nearTafInfo;
        e.nearAt = nearAt;
        e.area = new ArrayList<>(area);
        e.areaAt = areaAt;
        e.areaError = areaError;
        e.winds = new ArrayList<>(winds);
        e.windsAt = windsAt;
        e.hotspots = hotspots;
        e.hotspotNear = hotspotNear;
        e.hotspotsAt = hotspotsAt;
        e.atis = new ArrayList<>(atis);
        e.atisAt = atisAt;
        e.fires = new ArrayList<>(fires);
        e.fireCount = fireCount;
        return e;
    }

    public static final class Edit {
        public String id;
        public String name;
        public Airport airport;
        public List<Metar> metars = new ArrayList<>();
        public List<Taf> tafs = new ArrayList<>();
        public List<Notam> notams = new ArrayList<>();
        public List<Freq> freqsEdit;
        public List<Runway> runwaysEdit;
        public String elevEdit;
        public List<Note> notes = new ArrayList<>();

        /** The frequency list ready to be changed: the user's version, started from the built-in one. */
        public List<Freq> editableFreqs() {
            if (freqsEdit == null) {
                freqsEdit = airport == null ? new ArrayList<Freq>() : new ArrayList<>(airport.freqs);
            }
            return freqsEdit;
        }

        /** The runway list ready to be changed: the user's version, started from the built-in one. */
        public List<Runway> editableRunways() {
            if (runwaysEdit == null) {
                runwaysEdit = airport == null ? new ArrayList<Runway>() : new ArrayList<>(airport.runways);
            }
            return runwaysEdit;
        }

        /** Drops the user's changes to frequencies, runways and elevation. Added fields are kept. */
        public void resetToBuiltIn() {
            freqsEdit = null;
            runwaysEdit = null;
            elevEdit = null;
        }
        public long metarAt;
        public long tafAt;
        public long notamAt;
        public long histTo;
        public String wxError;
        public String notamError;
        public Watch watch;
        public int alerted;
        public String near;
        public String nearInfo;
        public String nearTaf;
        public String nearTafInfo;
        public long nearAt;
        public List<Area.Item> area = new ArrayList<>();
        public long areaAt;
        public String areaError;
        public List<Area.Winds> winds = new ArrayList<>();
        public long windsAt;
        public int hotspots = -1;
        public String hotspotNear = "";
        public long hotspotsAt;
        public List<Atis.Item> atis = new ArrayList<>();
        public long atisAt;
        public List<FireMap.Fire> fires = new ArrayList<>();
        public int fireCount = -1;

        public Station build() {
            return new Station(this);
        }
    }

    /** Frequencies to show: the user's version if they changed the list, otherwise the built-in one. */
    public List<Freq> freqs() {
        if (freqsEdit != null) {
            return freqsEdit;
        }
        return airport == null ? Collections.<Freq>emptyList() : airport.freqs;
    }

    /** Runways to show: the user's version if they changed the list, otherwise the built-in one. */
    public List<Runway> runways() {
        if (runwaysEdit != null) {
            return runwaysEdit;
        }
        return airport == null ? Collections.<Runway>emptyList() : airport.runways;
    }

    /** Elevation in feet as text; empty when unknown. */
    public String elevFt() {
        if (elevEdit != null) {
            return elevEdit;
        }
        return airport == null ? "" : airport.elevFt;
    }

    /** True when the user changed frequencies, runways or elevation. */
    public boolean hasEdits() {
        return freqsEdit != null || runwaysEdit != null || elevEdit != null;
    }

    /** Most recent observation, or null. */
    public Metar latestMetar() {
        return metars.isEmpty() ? null : metars.get(0);
    }

    /** Most recently issued forecast, or null. */
    public Taf latestTaf() {
        return tafs.isEmpty() ? null : tafs.get(0);
    }

    /** The station the METARs come from: this one, or the nearby one standing in for it. */
    public String metarSource() {
        return near.isEmpty() ? id : near;
    }

    public String tafSource() {
        return nearTaf.isEmpty() ? id : nearTaf;
    }

    /** Latitude and longitude, or null when the aerodrome is not in the reference data. */
    public double[] position() {
        if (airport == null) {
            return null;
        }
        try {
            return new double[]{Double.parseDouble(airport.lat), Double.parseDouble(airport.lon)};
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The upper wind forecast in force at a time, else the first later one, else null. */
    public Area.Winds windsAt(long sec) {
        Area.Winds next = null;
        for (Area.Winds w : winds) {
            if (w.validFrom <= sec && sec <= w.validTo) {
                return w;
            }
            if (w.validFrom > sec && next == null) {
                next = w;
            }
        }
        return next != null ? next : winds.isEmpty() ? null : winds.get(winds.size() - 1);
    }

    /** "CA", "US" or "" (other / unknown). */
    public String country() {
        if (airport != null && !airport.country.isEmpty()) {
            return airport.country;
        }
        return countryOfId(id);
    }

    /** Best guess of the country from an ICAO location indicator. */
    public static String countryOfId(String id) {
        if (id == null || id.length() != 4) {
            return "";
        }
        char c = id.charAt(0);
        if (c == 'C') {
            return "CA";
        }
        if (c == 'K') {
            return "US";
        }
        if (id.startsWith("PA") || id.startsWith("PH") || id.startsWith("PF") || id.startsWith("PO")
                || id.startsWith("PP")) {
            return "US";
        }
        return "";
    }

    Map<String, Object> toJson() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("name", name);
        if (airport != null) {
            m.put("airport", airport.toJson());
        }
        List<Object> a = new ArrayList<>();
        for (Metar x : metars) {
            a.add(x.toJson());
        }
        m.put("metars", a);
        a = new ArrayList<>();
        for (Taf x : tafs) {
            a.add(x.toJson());
        }
        m.put("tafs", a);
        a = new ArrayList<>();
        for (Notam x : notams) {
            a.add(x.toJson());
        }
        m.put("notams", a);
        if (freqsEdit != null) {
            a = new ArrayList<>();
            for (Freq x : freqsEdit) {
                a.add(x.toJson());
            }
            m.put("freqsEdit", a);
        }
        if (runwaysEdit != null) {
            a = new ArrayList<>();
            for (Runway x : runwaysEdit) {
                a.add(x.toJson());
            }
            m.put("runwaysEdit", a);
        }
        if (elevEdit != null) {
            m.put("elevEdit", elevEdit);
        }
        a = new ArrayList<>();
        for (Note x : notes) {
            a.add(x.toJson());
        }
        m.put("notes", a);
        m.put("metarAt", metarAt);
        m.put("tafAt", tafAt);
        m.put("notamAt", notamAt);
        m.put("histTo", histTo);
        if (wxError != null) {
            m.put("wxError", wxError);
        }
        if (notamError != null) {
            m.put("notamError", notamError);
        }
        m.put("watch", watch.toJson());
        m.put("alerted", (long) alerted);
        m.put("near", near);
        m.put("nearInfo", nearInfo);
        m.put("nearTaf", nearTaf);
        m.put("nearTafInfo", nearTafInfo);
        m.put("nearAt", nearAt);
        a = new ArrayList<>();
        for (Area.Item x : area) {
            a.add(x.toJson());
        }
        m.put("area", a);
        m.put("areaAt", areaAt);
        if (areaError != null) {
            m.put("areaError", areaError);
        }
        a = new ArrayList<>();
        for (Area.Winds x : winds) {
            a.add(x.toJson());
        }
        m.put("winds", a);
        m.put("windsAt", windsAt);
        m.put("hotspots", hotspots);
        m.put("hotspotNear", hotspotNear);
        m.put("hotspotsAt", hotspotsAt);
        if (atisAt > 0) {
            List<Object> recordings = new ArrayList<>();
            for (Atis.Item x : atis) {
                recordings.add(x.toJson());
            }
            m.put("atis", recordings);
            m.put("atisAt", atisAt);
        }
        List<Object> reported = new ArrayList<>();
        for (FireMap.Fire f : fires) {
            reported.add(f.toJson());
        }
        m.put("fires", reported);
        m.put("fireCount", fireCount);
        return m;
    }

    static Station fromJson(Map<String, Object> m) {
        return fromJson(m, null);
    }

    /** {@code fallbackWatch}: used when the stored location has no watch of its own yet (older versions). */
    static Station fromJson(Map<String, Object> m, Watch fallbackWatch) {
        Edit e = new Edit();
        e.id = Json.str(m, "id", "");
        e.name = Json.str(m, "name", "");
        if (m.get("airport") instanceof Map) {
            e.airport = Airport.fromJson(Json.obj(m.get("airport")));
        }
        for (Object o : Json.arr(m.get("metars"))) {
            e.metars.add(Metar.fromJson(Json.obj(o)));
        }
        for (Object o : Json.arr(m.get("tafs"))) {
            e.tafs.add(Taf.fromJson(Json.obj(o)));
        }
        for (Object o : Json.arr(m.get("notams"))) {
            e.notams.add(Notam.fromJson(Json.obj(o)));
        }
        if (m.get("freqsEdit") instanceof List) {
            e.freqsEdit = new ArrayList<>();
            for (Object o : Json.arr(m.get("freqsEdit"))) {
                e.freqsEdit.add(Freq.fromJson(Json.obj(o)));
            }
        }
        if (m.get("runwaysEdit") instanceof List) {
            e.runwaysEdit = new ArrayList<>();
            for (Object o : Json.arr(m.get("runwaysEdit"))) {
                e.runwaysEdit.add(Runway.fromJson(Json.obj(o)));
            }
        }
        e.elevEdit = Json.str(m, "elevEdit", null);
        for (Object o : Json.arr(m.get("notes"))) {
            e.notes.add(Note.fromJson(Json.obj(o)));
        }
        // Version 1.0.4 and earlier kept frequencies added by the user in a separate list.
        for (Object o : Json.arr(m.get("userFreqs"))) {
            Freq f = Freq.fromJson(Json.obj(o));
            e.editableFreqs().add(new Freq(f.type, f.desc, f.mhz, true));
        }
        e.metarAt = Json.lng(m, "metarAt", 0);
        e.tafAt = Json.lng(m, "tafAt", 0);
        e.notamAt = Json.lng(m, "notamAt", 0);
        e.histTo = Json.lng(m, "histTo", 0);
        e.wxError = Json.str(m, "wxError", null);
        e.notamError = Json.str(m, "notamError", null);
        e.watch = m.get("watch") instanceof Map ? Watch.fromJson(Json.obj(m.get("watch"))) : fallbackWatch;
        e.alerted = (int) Json.lng(m, "alerted", 0);
        e.near = Json.str(m, "near", "");
        e.nearInfo = Json.str(m, "nearInfo", "");
        e.nearTaf = Json.str(m, "nearTaf", "");
        e.nearTafInfo = Json.str(m, "nearTafInfo", "");
        e.nearAt = Json.lng(m, "nearAt", 0);
        for (Object o : Json.arr(m.get("area"))) {
            e.area.add(Area.Item.fromJson(Json.obj(o)));
        }
        e.areaAt = Json.lng(m, "areaAt", 0);
        e.areaError = Json.str(m, "areaError", null);
        for (Object o : Json.arr(m.get("winds"))) {
            e.winds.add(Area.Winds.fromJson(Json.obj(o)));
        }
        e.windsAt = Json.lng(m, "windsAt", 0);
        e.hotspots = (int) Json.lng(m, "hotspots", -1);
        e.hotspotNear = Json.str(m, "hotspotNear", "");
        e.hotspotsAt = Json.lng(m, "hotspotsAt", 0);
        for (Object o : Json.arr(m.get("atis"))) {
            e.atis.add(Atis.Item.fromJson(Json.obj(o)));
        }
        e.atisAt = Json.lng(m, "atisAt", 0);
        for (Object o : Json.arr(m.get("fires"))) {
            e.fires.add(FireMap.Fire.fromJson(Json.obj(o)));
        }
        e.fireCount = (int) Json.lng(m, "fireCount", -1);
        return e.build();
    }
}
