package io.github.esesemdi.allmetar.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.net.UnknownHostException;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.Test;

public class SyncTest {
    /** 2026-11-25T14:34:00Z */
    private static final long T0 = 1795564800L + 14 * 3600 + 34 * 60;

    /** Stands in for both feeds: every station reports every {@code step} seconds, forever. */
    private static final class FakeFeeds implements Fetcher, Sync.Clock {
        long now = T0;
        boolean down;
        final Map<String, Long> step = new HashMap<>();
        final Set<String> withTaf = new HashSet<>();
        final List<String> urls = new ArrayList<>();
        /** The forecast part of every TAF, after the validity. */
        String tafBody;
        /** NAV CANADA's answer to the area request; null for an empty one. */
        String area;
        /** Answers to "which stations are around here": by product, "metar" or "taf". */
        final Map<String, String> near = new HashMap<>();
        /** The fire service's hotspot table; null when it is out of order. */
        String hotspots = "FID,lat,lon,rep_date,frp\n";
        /** The lists of fires the Canadian and the US agencies report. */
        String reported = "{\"features\":[]}";
        String reportedUs = "{\"features\":[]}";
        /** What the digital ATIS service answers, by airport; an airport not in here gets its "not found". */
        final Map<String, String> atis = new HashMap<>();
        boolean atisDown;

        @Override
        public long nowSec() {
            return now;
        }

        @Override
        public String get(String url) throws IOException {
            urls.add(url);
            if (down) {
                throw new UnknownHostException("aviationweather.gov");
            }
            Map<String, String> q = new HashMap<>();
            for (String kv : url.substring(url.indexOf('?') + 1).split("&")) {
                String[] p = kv.split("=", 2);
                q.put(p[0], p.length > 1 ? p[1] : "");
            }
            if (url.startsWith(Atis.SOURCE)) {
                String answer = atis.get(url.substring(Atis.SOURCE.length()));
                if (atisDown) {
                    throw new IOException("Server answered HTTP 502");
                }
                if (answer == null) {
                    throw new IOException("Server answered HTTP 404");
                }
                return answer;
            }
            if (url.contains("/activefires/")) {
                return reported;
            }
            if (url.contains("/WFIGS_Incident_Locations_Current/")) {
                return reportedUs;
            }
            if (url.contains("hotspots_last24hrs")) {
                if (hotspots == null) {
                    throw new IOException("Server answered HTTP 503");
                }
                return hotspots;
            }
            if (q.containsKey("bbox")) {
                return near.containsKey(url.contains("/taf?") ? "taf" : "metar")
                        ? near.get(url.contains("/taf?") ? "taf" : "metar") : "[]";
            }
            if (url.contains("/pirep?") || url.contains("/airsigmet?") || url.contains("/gairmet?")) {
                return "[]";
            }
            if (url.contains("/metar?")) {
                long end = now;
                if (q.containsKey("date")) {
                    end = LocalDateTime.parse(q.get("date"), DateTimeFormatter.ofPattern("yyyyMMdd_HHmm"))
                            .toEpochSecond(ZoneOffset.UTC);
                }
                long start = end - Long.parseLong(q.get("hours")) * 3600;
                List<String> items = new ArrayList<>();
                // newest first across stations, like the real feed
                for (String id : q.get("ids").split(",")) {
                    Long st = step.get(id);
                    if (st == null) {
                        continue;
                    }
                    for (long t = (Math.min(end, now) / st) * st; t >= start; t -= st) {
                        items.add(Fixtures.metarJson(id, t, "METAR", id + " OBS" + t));
                    }
                }
                if (items.size() > Feeds.AWC_MAX_ENTRIES) {
                    items = items.subList(0, Feeds.AWC_MAX_ENTRIES);
                }
                if (items.isEmpty()) {
                    return "";
                }
                return "[" + String.join(",", items) + "]";
            }
            if (url.contains("/taf?")) {
                List<String> items = new ArrayList<>();
                for (String id : q.get("ids").split(",")) {
                    if (withTaf.contains(id)) {
                        long issued = (now / 21600) * 21600;
                        items.add("{\"icaoId\":\"" + id + "\",\"issueTime\":\""
                                + java.time.Instant.ofEpochSecond(issued) + "\",\"validTimeFrom\":" + issued
                                + ",\"validTimeTo\":" + (issued + 86400) + ",\"rawTAF\":\"TAF " + id + " " + issued
                                + (tafBody == null ? "" : " " + tafBody) + "\"}");
                    }
                }
                return items.isEmpty() ? "" : "[" + String.join(",", items) + "]";
            }
            if (url.contains("alpha=sigmet")) {
                return area != null ? area : "{\"meta\":{},\"data\":[]}";
            }
            if (url.contains("alpha=upperwind")) {
                return "{\"meta\":{},\"data\":[]}";
            }
            if (url.contains("navcanada")) {
                return Fixtures.NOTAMS;
            }
            throw new IOException("unexpected url " + url);
        }

        int count(String part) {
            int n = 0;
            for (String u : urls) {
                if (u.contains(part)) {
                    n++;
                }
            }
            return n;
        }
    }

    private static Store newStore() throws Exception {
        File d = Files.createTempDirectory("allmetar-sync").toFile();
        d.deleteOnExit();
        return new Store(d);
    }

    private static void assertHourlyWithoutGaps(Station s, long from, long to) {
        Set<Long> have = new HashSet<>();
        for (Metar m : s.metars) {
            assertTrue("duplicate " + m.obs, have.add(m.obs));
        }
        for (long t = (to / 3600) * 3600; t >= from; t -= 3600) {
            assertTrue("missing report at " + t, have.contains(t));
        }
        for (int i = 1; i < s.metars.size(); i++) {
            assertTrue("newest first", s.metars.get(i - 1).obs >= s.metars.get(i).obs);
        }
    }

    @Test
    public void addingALocationLoadsAWeekOfHistory() throws Exception {
        FakeFeeds f = new FakeFeeds();
        f.step.put("CYWG", 3600L);
        f.withTaf.add("CYWG");
        Store store = newStore();
        store.add(Station.create("CYWG", "", null));
        Sync sync = new Sync(store, f, f, 0);

        assertTrue(sync.refreshStation("CYWG"));

        Station s = store.get("CYWG");
        assertHourlyWithoutGaps(s, T0 - 7 * 86400, T0);
        assertEquals(T0, s.histTo);
        assertEquals(T0, s.metarAt);
        assertNull(s.wxError);
        assertEquals("CYWG name", s.name);
        assertEquals(1, s.tafs.size());
        assertEquals(3, s.notams.size());
        assertEquals(T0, s.notamAt);
        assertEquals(T0, store.lastRefresh());
        assertEquals("1 latest + 7 daily history requests", 8, f.count("/metar?"));
        for (History.Slot slot : History.threeHourly(s.metars, T0, 7)) {
            assertNotNull("slot " + slot.time, slot.metar);
        }
        assertEquals(56, History.threeHourly(s.metars, T0, 7).size());
        assertEquals(T0 / 3600 * 3600, History.latest(s.metars, 5).get(0).obs);
    }

    @Test
    public void hourlyRefreshIsOneWeatherRequestForAllLocations() throws Exception {
        FakeFeeds f = new FakeFeeds();
        f.step.put("CYWG", 3600L);
        f.step.put("KGFK", 3600L);
        f.withTaf.add("CYWG");
        Store store = newStore();
        store.add(Station.create("CYWG", "", null));
        store.add(Station.create("KGFK", "", null));
        Sync sync = new Sync(store, f, f, 0);
        assertTrue(sync.refreshAll());

        f.urls.clear();
        f.now += 3600;
        assertTrue(sync.refreshAll());

        assertEquals(1, f.count("/metar?"));
        assertTrue(f.urls.get(0).contains("ids=CYWG,KGFK"));
        assertFalse("no history request needed", f.urls.get(0).contains("date="));
        assertEquals(1, f.count("/taf?"));
        assertEquals("NOTAMs only for the Canadian aerodrome", 1, f.count("alpha=notam"));
        assertTrue(f.urls.toString().contains("site=CYWG"));
        assertEquals(f.now, store.get("CYWG").histTo);
        assertEquals(f.now, store.get("KGFK").histTo);
        assertHourlyWithoutGaps(store.get("KGFK"), f.now - 7 * 86400, f.now);
        assertEquals(0, store.get("KGFK").notams.size());
        assertEquals(0, store.get("KGFK").tafs.size());
        assertEquals(f.now, store.get("KGFK").tafAt);
    }

    @Test
    public void aGapAfterBeingOfflineIsFilledIn() throws Exception {
        FakeFeeds f = new FakeFeeds();
        f.step.put("CYWG", 3600L);
        Store store = newStore();
        store.add(Station.create("CYWG", "", null));
        Sync sync = new Sync(store, f, f, 0);
        assertTrue(sync.refreshAll());

        f.urls.clear();
        f.now += 10 * 3600; // ten hours with no updates
        assertTrue(sync.refreshAll());

        assertEquals("latest + one request for the gap", 2, f.count("/metar?"));
        assertTrue(f.urls.toString(), f.urls.toString().contains("hours=11&date="));
        assertHourlyWithoutGaps(store.get("CYWG"), f.now - 7 * 86400, f.now);
        assertEquals(f.now, store.get("CYWG").histTo);

        // three days offline: three daily requests, and reports older than 8 days are dropped
        f.urls.clear();
        f.now += 3 * 86400;
        assertTrue(sync.refreshAll());
        assertEquals(1 + 4, f.count("/metar?"));
        Station s = store.get("CYWG");
        assertHourlyWithoutGaps(s, f.now - 7 * 86400, f.now);
        assertTrue(s.metars.get(s.metars.size() - 1).obs >= f.now - 8 * 86400);
    }

    @Test
    public void aFailedRefreshKeepsWhatWasThereAndSaysWhy() throws Exception {
        FakeFeeds f = new FakeFeeds();
        f.step.put("CYWG", 3600L);
        f.withTaf.add("CYWG");
        Store store = newStore();
        store.add(Station.create("CYWG", "", null));
        Sync sync = new Sync(store, f, f, 0);
        assertTrue(sync.refreshAll());
        Station before = store.get("CYWG");

        f.down = true;
        f.now += 3600;
        assertFalse(sync.refreshAll());
        assertFalse(sync.refreshLatest());

        Station s = store.get("CYWG");
        assertEquals("No internet connection", s.wxError);
        assertEquals("No internet connection", s.notamError);
        assertEquals(before.metars.size(), s.metars.size());
        assertEquals(before.notams.size(), s.notams.size());
        assertEquals(before.histTo, s.histTo);
        assertEquals(before.notamAt, s.notamAt);
        assertEquals(T0, store.lastRefresh());

        f.down = false;
        assertTrue(sync.refreshAll());
        s = store.get("CYWG");
        assertNull(s.wxError);
        assertNull(s.notamError);
        assertEquals(f.now, s.histTo);
        assertFalse(Sync.isBusy());
    }

    @Test
    public void aLocationWithoutWeatherReportsIsNotAskedForAWeekOfThem() throws Exception {
        FakeFeeds f = new FakeFeeds();
        Store store = newStore();
        store.add(Station.create("CKK7", "Steinbach (South)", null));
        Sync sync = new Sync(store, f, f, 0);

        assertTrue(sync.refreshStation("CKK7"));

        assertEquals("latest + one day", 2, f.count("/metar?"));
        Station s = store.get("CKK7");
        assertEquals(0, s.metars.size());
        assertEquals(T0, s.histTo);
        assertEquals("Steinbach (South)", s.name);
        assertEquals(3, s.notams.size());

        f.urls.clear();
        f.now += 3600;
        assertTrue(sync.refreshAll());
        assertEquals(1, f.count("/metar?"));
    }

    @Test
    public void veryFrequentReportsBeyondTheFeedLimitAreFetchedInSmallerWindows() throws Exception {
        FakeFeeds f = new FakeFeeds();
        f.step.put("KXYZ", 180L); // every 3 minutes = 480 a day, above the 400-entry cap
        Store store = newStore();
        store.add(Station.create("KXYZ", "", null));
        Sync sync = new Sync(store, f, f, 0);

        assertTrue(sync.refreshStation("KXYZ"));

        Station s = store.get("KXYZ");
        Set<Long> have = new HashSet<>();
        for (Metar m : s.metars) {
            have.add(m.obs);
        }
        for (long t = (T0 / 180) * 180; t >= T0 - 7 * 86400; t -= 180) {
            assertTrue("missing " + t, have.contains(t));
        }
        assertEquals(0, f.count("alpha=notam"));
    }

    @Test
    public void forecastsAccumulateAndOldOnesAreDropped() throws Exception {
        FakeFeeds f = new FakeFeeds();
        f.step.put("CYWG", 3600L);
        f.withTaf.add("CYWG");
        Store store = newStore();
        store.add(Station.create("CYWG", "", null));
        Sync sync = new Sync(store, f, f, 0);
        sync.refreshAll();
        sync.refreshAll();
        assertEquals("same forecast is stored once", 1, store.get("CYWG").tafs.size());

        f.now += 6 * 3600;
        sync.refreshAll();
        Station s = store.get("CYWG");
        assertEquals(2, s.tafs.size());
        assertTrue(s.tafs.get(0).issued > s.tafs.get(1).issued);
        assertEquals(s.tafs.get(0), s.latestTaf());

        f.now += 40 * 3600;
        sync.refreshAll();
        s = store.get("CYWG");
        assertEquals(1, s.tafs.size());
        assertEquals((f.now / 21600) * 21600, s.tafs.get(0).issued);
    }

    @Test
    public void listenerHearsAboutChanges() throws Exception {
        FakeFeeds f = new FakeFeeds();
        f.step.put("CYWG", 3600L);
        Store store = newStore();
        store.add(Station.create("CYWG", "", null));
        Sync sync = new Sync(store, f, f, 0);
        final int[] calls = {0};
        sync.setListener(new Sync.Listener() {
            @Override
            public void onChanged() {
                calls[0]++;
            }

            @Override
            public void onAlert(String id, String text) {
            }
        });
        sync.refreshAll();
        assertTrue(calls[0] >= 2);
    }
    private static Station at(String id, double lat, double lon) {
        Airport a = new Airport(id, id, "", "", id.startsWith("K") ? "US" : "CA", "800", String.valueOf(lat),
                String.valueOf(lon), "S", "", new ArrayList<Runway>(), new ArrayList<Freq>());
        return Station.create(id, "", a);
    }

    @Test
    public void aStripWithoutReportsBorrowsTheNearestStation() throws Exception {
        FakeFeeds f = new FakeFeeds();
        f.step.put("CYWG", 3600L);
        f.withTaf.add("CYWG");
        // The Forks is closer to Steinbach than the airport is, but reports no visibility
        f.near.put("metar", "[{\"icaoId\":\"CXWN\",\"lat\":49.889,\"lon\":-97.13},"
                + "{\"icaoId\":\"CYWG\",\"lat\":49.916,\"lon\":-97.249,\"visib\":15},"
                + "{\"icaoId\":\"KRRT\",\"lat\":48.93,\"lon\":-95.34,\"visib\":\"10+\"}]");
        f.near.put("taf", "[{\"icaoId\":\"CYWG\",\"lat\":49.916,\"lon\":-97.249,\"rawTAF\":\"TAF CYWG\"}]");
        Store store = newStore();
        store.add(at("CKK7", 49.4939, -96.6989));
        Sync sync = new Sync(store, f, f, 0);
        assertTrue(sync.refreshStation("CKK7"));
        Station s = store.get("CKK7");
        assertEquals("CYWG", s.near);
        assertEquals("33 NM NW", s.nearInfo);
        assertEquals("CYWG", s.nearTaf);
        assertEquals("CYWG", s.metarSource());
        assertTrue("its reports are shown", s.latestMetar().raw.startsWith("CYWG "));
        assertHourlyWithoutGaps(s, f.now - 7 * 86400 + 3600, f.now);
        assertEquals(1, s.tafs.size());
        assertEquals("the name stays the strip's own", "", s.name);

        // the hourly refresh asks for the stand-in, and does not search again
        int searches = f.count("bbox=");
        f.now += 3600;
        assertTrue(sync.refreshAll());
        assertEquals(searches, f.count("bbox="));
        assertEquals((f.now / 3600) * 3600, store.get("CKK7").latestMetar().obs);
    }

    @Test
    public void nothingNearbyIsNotAskedAgainForAWeek() throws Exception {
        FakeFeeds f = new FakeFeeds();
        Store store = newStore();
        store.add(at("CKK7", 49.4939, -96.6989));
        Sync sync = new Sync(store, f, f, 0);
        sync.refreshStation("CKK7");
        assertEquals("", store.get("CKK7").near);
        assertEquals(2, f.count("bbox="));
        f.now += 3 * 86400;
        sync.refreshAll();
        assertEquals(2, f.count("bbox="));
        f.now += 5 * 86400;
        sync.refreshAll();
        assertEquals(4, f.count("bbox="));
    }

    @Test
    public void aLocationWithItsOwnReportsBorrowsNothing() throws Exception {
        FakeFeeds f = new FakeFeeds();
        f.step.put("CYWG", 3600L);
        f.withTaf.add("CYWG");
        Store store = newStore();
        store.add(at("CYWG", 49.91, -97.24));
        new Sync(store, f, f, 0).refreshStation("CYWG");
        assertEquals(0, f.count("bbox="));
        assertEquals("", store.get("CYWG").near);
        assertEquals("CYWG", store.get("CYWG").tafSource());
    }

    @Test
    public void aForecastThatMeetsAWatchTargetIsAnnouncedOnce() throws Exception {
        FakeFeeds f = new FakeFeeds();
        f.step.put("CYWG", 3600L);
        f.withTaf.add("CYWG");
        f.tafBody = "2512/2612 18010KT P6SM SCT040";
        Store store = newStore();
        store.add(Station.create("CYWG", "", null));
        store.update("CYWG", new Store.Change() {
            @Override
            public void apply(Station.Edit e) {
                e.watch = Watch.none().withOn(true).with(Watch.CEILING, 1000, true).with(Watch.GUST, 20, false);
            }
        });
        Sync sync = new Sync(store, f, f, 0);
        final List<String> alerts = new ArrayList<>();
        sync.setListener(new Sync.Listener() {
            @Override
            public void onChanged() {
            }

            @Override
            public void onAlert(String id, String text) {
                alerts.add(id + " " + text);
            }
        });
        sync.refreshAll();
        assertTrue("nothing forecast: " + alerts, alerts.isEmpty());

        f.now += 6 * 3600;
        f.tafBody = "2512/2612 18010KT P6SM OVC008";
        sync.refreshAll();
        assertEquals(1, alerts.size());
        assertTrue(alerts.get(0), alerts.get(0).startsWith("CYWG TAF CYWG: CEILING OVC008 NOW"));
        sync.refreshAll();
        f.now += 3600;
        sync.refreshAll();
        assertEquals("the same forecast is not announced twice", 1, alerts.size());

        f.now += 5 * 3600;
        f.tafBody = "2512/2612 18010G25KT P6SM OVC008";
        sync.refreshAll();
        assertEquals("a further target is", 2, alerts.size());
        assertTrue(alerts.get(1), alerts.get(1).contains("GUST 18010G25KT") && !alerts.get(1).contains("CEILING"));

        f.now += 6 * 3600;
        f.tafBody = "2512/2612 18010KT P6SM SKC";
        sync.refreshAll();
        f.now += 6 * 3600;
        f.tafBody = "2512/2612 18010KT P6SM BKN005";
        sync.refreshAll();
        assertEquals("and again once it had gone away", 3, alerts.size());

        store.update("CYWG", new Store.Change() {
            @Override
            public void apply(Station.Edit e) {
                e.watch = e.watch.withOn(false);
            }
        });
        f.now += 6 * 3600;
        f.tafBody = "2512/2612 18010G40KT 1/4SM VV001";
        sync.refreshAll();
        assertEquals("a watch that is off says nothing", 3, alerts.size());
    }

    @Test
    public void areaReportsAreKeptAsHistoryOnceTheyAreNoLongerListed() throws Exception {
        FakeFeeds f = new FakeFeeds();
        f.step.put("CYWG", 3600L);
        Store store = newStore();
        store.add(Station.create("CYWG", "", null));
        Sync sync = new Sync(store, f, f, 0);
        f.area = "{\"data\":[{\"type\":\"pirep\",\"pk\":\"1\",\"startValidity\":\"" + iso(f.now - 600)
                + "\",\"endValidity\":\"None\",\"text\":\"UA /OV YWG /TM 1750 /FL060 /TP C172 /TB LGT=\"}]}";
        sync.refreshAll();
        Station s = store.get("CYWG");
        assertEquals(1, s.area.size());
        assertEquals(Area.PIREP, s.area.get(0).kind);
        assertEquals("UA /OV YWG /TM 1750 /FL060 /TP C172 /TB LGT", s.area.get(0).raw);
        assertEquals(s.areaAt, s.area.get(0).lastSeen);

        f.now += 3 * 3600;
        f.area = "{\"data\":[{\"type\":\"sigmet\",\"pk\":\"2\",\"startValidity\":\"" + iso(f.now - 60)
                + "\",\"endValidity\":\"" + iso(f.now + 4 * 3600) + "\",\"text\":\"WSCN03 CWAO 281800\\nSIGMET A1 VALID\"}]}";
        sync.refreshAll();
        s = store.get("CYWG");
        assertEquals(2, s.area.size());
        assertEquals("newest first", Area.SIGMET, s.area.get(0).kind);
        assertEquals(s.areaAt, s.area.get(0).lastSeen);
        assertTrue("the pilot report is history now", s.area.get(1).lastSeen < s.areaAt);

        f.now += 8 * 86400;
        f.area = null;
        sync.refreshAll();
        assertTrue("gone after a week", store.get("CYWG").area.isEmpty());
    }

    private static String iso(long sec) {
        return LocalDateTime.ofEpochSecond(sec, 0, ZoneOffset.UTC).format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"));
    }

    @Test
    public void hotspotsNearALocationAreCountedAndSurviveAnOutage() throws Exception {
        FakeFeeds f = new FakeFeeds();
        f.step.put("CYWG", 3600L);
        Store store = newStore();
        store.add(at("CYWG", 49.91, -97.24));
        Sync sync = new Sync(store, f, f, 0);
        assertEquals("not looked up yet", -1, store.get("CYWG").hotspots);
        // one 30 NM north, one 60 NM east, one in the corner of the box beyond 100 NM
        f.hotspots = "FID,lat,lon,rep_date,frp\n"
                + "hotspots_last24hrs.1,50.41,-97.24,2026-11-28T17:00:00,12.5\n"
                + "hotspots_last24hrs.2,49.91,-95.69,2026-11-28T17:00:00,3.1\n"
                + "hotspots_last24hrs.3,51.5,-99.7,2026-11-28T17:00:00,3.1\n";
        sync.refreshAll();
        Station s = store.get("CYWG");
        assertEquals(2, s.hotspots);
        assertEquals("30 NM N", s.hotspotNear);
        assertEquals(f.now, s.hotspotsAt);
        boolean asked = false;
        for (String u : f.urls) {
            asked |= u.contains("hotspots_last24hrs") && u.contains("lat%20BETWEEN%2048.243%20AND%2051.577");
        }
        assertTrue("asks for the box around the aerodrome only", asked);

        long before = s.hotspotsAt;
        f.now += 3600;
        f.hotspots = null;
        assertTrue("an outage of the fire service is not a failed update", sync.refreshAll());
        s = store.get("CYWG");
        assertEquals(2, s.hotspots);
        assertEquals(before, s.hotspotsAt);

        f.now += 3600;
        f.hotspots = "<html>Service unavailable</html>";
        sync.refreshAll();
        assertEquals("an error page is not a table", 2, store.get("CYWG").hotspots);

        f.now += 3600;
        f.hotspots = "FID,lat,lon,rep_date,frp\n";
        sync.refreshAll();
        s = store.get("CYWG");
        assertEquals(0, s.hotspots);
        assertEquals("", s.hotspotNear);
    }

    private static int asked(FakeFeeds f, String part) {
        int n = 0;
        for (String u : f.urls) {
            if (u.contains(part)) {
                n++;
            }
        }
        return n;
    }

    @Test
    public void theAtisIsReadWhereItIsPublishedAsData() throws Exception {
        FakeFeeds f = new FakeFeeds();
        f.step.put("KMSP", 3600L);
        f.step.put("KGFK", 3600L);
        f.step.put("CYWG", 3600L);
        Store store = newStore();
        store.add(Station.create("KMSP", "", null));
        store.add(Station.create("KGFK", "", null));
        store.add(Station.create("CYWG", "", null));
        Sync sync = new Sync(store, f, f, 0);
        f.atis.put("KMSP", "[{\"airport\":\"KMSP\",\"type\":\"dep\",\"code\":\"Z\",\"datis\":\"MSP DEP INFO Z 2353Z. 29008KT 10SM SCT041 M01/M07 A3011. DEPARTING RWY 30L.\",\"time\":\"2353\",\"updatedAt\":\"2026-11-28T18:01:02.5015786Z\"},"
                + "{\"airport\":\"KMSP\",\"type\":\"arr\",\"code\":\"M\",\"datis\":\"MSP ARR INFO M 2353Z. 29008KT 10SM SCT041 M01/M07 A3011. ILS RWY 30L APCH IN USE.\",\"time\":\"2353\",\"updatedAt\":\"2026-11-28T18:00:00Z\"}]");
        sync.refreshAll();
        Station s = store.get("KMSP");
        assertEquals(2, s.atis.size());
        assertEquals("arrival first", "ARRIVAL INFORMATION MIKE", s.atis.get(0).title());
        assertEquals("DEPARTURE INFORMATION ZULU", s.atis.get(1).title());
        assertTrue(s.atis.get(0).text.startsWith("MSP ARR INFO M 2353Z."));
        assertEquals(f.now, s.atisAt);
        assertTrue(s.atis.get(1).updated > 0);
        assertEquals("an airport the service does not know has none", 0, store.get("KGFK").atis.size());
        assertEquals("and that is remembered", f.now, store.get("KGFK").atisAt);
        assertEquals("Canadian aerodromes are not asked for", 0, asked(f, Atis.SOURCE + "CYWG"));
        assertEquals(0, store.get("CYWG").atisAt);

        // it survives being saved
        Station again = Station.fromJson(Json.obj(Json.parse(Json.write(s.toJson()))));
        assertEquals(2, again.atis.size());
        assertEquals("M", again.atis.get(0).code);
        assertEquals(s.atisAt, again.atisAt);

        // a refresh a minute later does not ask again; one after five minutes does, for the airport that has one
        int before = asked(f, Atis.SOURCE);
        f.now += 60;
        sync.refreshStation("KMSP");
        assertEquals(before, asked(f, Atis.SOURCE));
        f.now += 300;
        sync.refreshAll();
        assertEquals(before + 1, asked(f, Atis.SOURCE));
        assertEquals("the airport without one is asked once a day", 1, asked(f, Atis.SOURCE + "KGFK"));

        // an outage keeps what was read
        f.now += 600;
        f.atisDown = true;
        long readAt = store.get("KMSP").atisAt;
        assertTrue("the ATIS service being away is not a failed update", sync.refreshAll());
        assertEquals(2, store.get("KMSP").atis.size());
        assertEquals(readAt, store.get("KMSP").atisAt);
        f.atisDown = false;
        f.now += 86400;
        sync.refreshAll();
        assertEquals(2, asked(f, Atis.SOURCE + "KGFK"));
    }

    @Test
    public void reportedFiresAreKeptNearestFirst() throws Exception {
        FakeFeeds f = new FakeFeeds();
        f.step.put("CYWG", 3600L);
        Store store = newStore();
        store.add(at("CYWG", 49.91, -97.24));
        Sync sync = new Sync(store, f, f, 0);
        assertEquals(-1, store.get("CYWG").fireCount);
        StringBuilder sb = new StringBuilder("{\"features\":[");
        // 12 fires going north, 5 NM apart, listed farthest first; one of them is out
        for (int i = 12; i >= 1; i--) {
            sb.append("{\"attributes\":{\"Agency\":\"MB\",\"Latitude\":").append(49.91 + i * 5 / 60.0)
                    .append(",\"Longitude\":-97.24,\"Hectares__Ha_\":").append(i * 10)
                    .append(",\"Stage_of_Control\":\"").append(i == 2 ? "EX" : i == 1 ? "OC" : "BH").append("\"}},");
        }
        sb.append("{\"attributes\":{\"Agency\":\"ON\",\"Latitude\":54.0,\"Longitude\":-97.24,\"Hectares__Ha_\":null,"
                + "\"Stage_of_Control\":\"OC\"}}]}");
        f.reported = sb.toString();
        sync.refreshAll();
        Station s = store.get("CYWG");
        assertEquals("the one that is out and the one beyond 100 NM do not count", 11, s.fireCount);
        assertEquals(FireMap.MAX_FIRES, s.fires.size());
        assertEquals(5, s.fires.get(0).nm);
        assertEquals("N", s.fires.get(0).direction);
        assertEquals("OUT OF CONTROL", s.fires.get(0).stageName());
        assertEquals(10.0, s.fires.get(0).hectares, 0.001);
        assertEquals(15, s.fires.get(1).nm);
        assertEquals("BEING HELD", s.fires.get(1).stageName());

        // survives being saved and read again
        Station again = Station.fromJson(Json.obj(Json.parse(Json.write(s.toJson()))));
        assertEquals(11, again.fireCount);
        assertEquals(FireMap.MAX_FIRES, again.fires.size());
        assertEquals("MB", again.fires.get(0).agency);

        // across the border: one burning 60 NM south, one contained, one forgotten, one prescribed-burn-sized without size
        long ms = f.now * 1000;
        f.reportedUs = "{\"features\":["
                + "{\"attributes\":{\"IncidentSize\":1000,\"PercentContained\":40,\"ModifiedOnDateTime_dt\":" + ms
                + ",\"POOState\":\"US-ND\"},\"geometry\":{\"x\":-97.24,\"y\":48.91}},"
                + "{\"attributes\":{\"IncidentSize\":50,\"PercentContained\":100,\"ModifiedOnDateTime_dt\":" + ms
                + ",\"POOState\":\"US-ND\"},\"geometry\":{\"x\":-97.24,\"y\":48.95}},"
                + "{\"attributes\":{\"IncidentSize\":50,\"PercentContained\":null,\"ModifiedOnDateTime_dt\":"
                + (ms - 20L * 86400000L) + ",\"POOState\":\"US-MN\"},\"geometry\":{\"x\":-97.24,\"y\":49.0}},"
                + "{\"attributes\":{\"IncidentSize\":null,\"PercentContained\":null,\"ModifiedOnDateTime_dt\":" + ms
                + ",\"POOState\":\"US-MN\"},\"geometry\":{\"x\":-97.24,\"y\":49.86}}]}";
        int asksBefore = f.urls.size();
        sync.refreshAll();
        assertEquals("a second refresh right away does not ask the fire services again", 11, store.get("CYWG").fireCount);
        for (String u : f.urls.subList(asksBefore, f.urls.size())) {
            assertTrue(u, !u.contains("hotspots_last24hrs") && !u.contains("FeatureServer"));
        }
        f.now += 3600;
        sync.refreshAll();
        s = store.get("CYWG");
        assertEquals(13, s.fireCount);
        assertEquals("the nearest of both countries first", 3, s.fires.get(0).nm);
        assertEquals("S", s.fires.get(0).direction);
        assertEquals("MN", s.fires.get(0).agency);
        assertTrue(s.fires.get(0).hectares < 0);
        assertEquals("", s.fires.get(0).stageName());
        FireMap.Fire nd = null;
        for (FireMap.Fire x : FireMap.parseReportedUs(f.reportedUs, 49.91, -97.24, f.now)) {
            if (x.agency.equals("ND")) {
                nd = x;
            }
        }
        assertNotNull(nd);
        assertEquals(60, nd.nm);
        assertEquals("40% CONTAINED", nd.stageName());
        assertEquals(404.7, nd.hectares, 0.1);

        f.reported = "{\"error\":{\"code\":400,\"message\":\"Invalid query\"}}";
        f.reportedUs = "{\"error\":{\"code\":400,\"message\":\"Invalid query\"}}";
        f.now += 3600;
        sync.refreshAll();
        assertEquals("error answers change nothing", 13, store.get("CYWG").fireCount);
        boolean asked = false;
        for (String u : f.urls) {
            asked |= u.contains("/activefires/") && u.contains("geometry=-99.828,48.243,-94.652,51.577");
        }
        assertTrue(asked);
    }
}
