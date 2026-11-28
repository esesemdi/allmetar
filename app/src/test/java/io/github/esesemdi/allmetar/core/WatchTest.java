package io.github.esesemdi.allmetar.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.util.List;

import org.junit.Test;

public class WatchTest {
    private static final Conditions LOW = Conditions.ofMetar(
            "CYWG 221500Z 35020G28KT 3SM -SN OVC009 M04/M05 A3007 RMK ST8 SLP199");
    private static final Conditions CLEAR = Conditions.ofMetar(
            "CYWG 272300Z 21011KT 15SM SKC 06/04 A2946 RMK SLP987");
    private static final Conditions COLD = Conditions.ofMetar(
            "CYWG 230900Z 00000KT 15SM FEW250 M27/M30 A3050 RMK CI1 SLP400");

    @Test
    public void windAndGustAreRead() {
        assertEquals(20, LOW.windKt);
        assertEquals(28, LOW.gustKt);
        assertEquals(11, CLEAR.windKt);
        assertEquals(-1, CLEAR.gustKt);
        assertEquals(0, COLD.windKt);
        assertEquals(-27, COLD.tempC);
        Conditions metric = Conditions.ofMetar("UUEE 251500Z 24005G10MPS 9999 BKN030 01/M01 Q1012");
        assertEquals(10, metric.windKt);
        assertEquals(19, metric.gustKt);
        assertEquals(-1, Conditions.ofMetar("CYWG 251500Z 15SM SKC").windKt);
    }

    @Test
    public void offOrEmptyNeverMatches() {
        Watch w = Watch.none();
        assertFalse(w.on);
        assertFalse(w.anySet());
        assertFalse(w.matches(LOW));
        w = w.with(Watch.CEILING, 3000, true);
        assertFalse("targets set but the watch is off", w.matches(LOW));
        assertFalse(w.active());
        assertTrue(w.withOn(true).matches(LOW));
        assertTrue(w.withOn(true).active());
        assertFalse(Watch.none().withOn(true).matches(LOW));
        assertFalse(Watch.none().withOn(true).active());
    }

    @Test
    public void ceilingTargets() {
        Watch below = Watch.none().withOn(true).with(Watch.CEILING, 1000, true);
        assertTrue("900 ft is at or below 1000", below.matches(LOW));
        assertFalse("no ceiling is not a low ceiling", below.matches(CLEAR));
        assertTrue(Watch.none().withOn(true).with(Watch.CEILING, 900, true).matches(LOW));
        assertFalse(Watch.none().withOn(true).with(Watch.CEILING, 800, true).matches(LOW));

        Watch above = Watch.none().withOn(true).with(Watch.CEILING, 3000, false);
        assertFalse(above.matches(LOW));
        assertTrue("no ceiling counts as above any height", above.matches(CLEAR));
        assertFalse("nothing known about cloud", above.matches(Conditions.ofMetar("CYAV 251500Z AUTO 19008KT 9SM")));
    }

    @Test
    public void anyOneTargetIsEnough() {
        Watch w = Watch.none().withOn(true)
                .with(Watch.CEILING, 500, true)
                .with(Watch.VISIBILITY, 5, true)
                .with(Watch.TEMPERATURE, -25, true)
                .with(Watch.WIND, 25, false)
                .with(Watch.GUST, 25, false);
        assertEquals("visibility 3 SM", Watch.VISIBILITY, w.firstMatch(LOW));
        assertEquals(Watch.TEMPERATURE, w.firstMatch(COLD));
        assertEquals(-1, w.firstMatch(CLEAR));
        assertTrue(w.without(Watch.VISIBILITY).matches(LOW)); // gust 28
        assertEquals(Watch.GUST, w.without(Watch.VISIBILITY).firstMatch(LOW));
        assertFalse(w.without(Watch.VISIBILITY).without(Watch.GUST).matches(LOW));

        Watch warm = Watch.none().withOn(true).with(Watch.TEMPERATURE, 5, false);
        assertTrue(warm.matches(CLEAR));
        assertFalse(warm.matches(COLD));
        Watch calm = Watch.none().withOn(true).with(Watch.WIND, 5, true);
        assertTrue(calm.matches(COLD));
        assertFalse(calm.matches(CLEAR));
        Watch good = Watch.none().withOn(true).with(Watch.VISIBILITY, 6, false);
        assertTrue("P6SM is more than 6", good.matches(Conditions.of(Conditions.split("19012KT P6SM SKC"), 0, 3)));
        assertFalse(Watch.none().withOn(true).with(Watch.VISIBILITY, 6, true)
                .matches(Conditions.of(Conditions.split("19012KT P6SM SKC"), 0, 3)));
    }

    @Test
    public void tafGroupsAreJudgedOnWhatTheySay() {
        Watch w = Watch.none().withOn(true).with(Watch.CEILING, 1000, true).with(Watch.GUST, 25, false);
        List<TafParts.Part> p = TafParts.of(Conditions.split(
                "TAF CYWG 251140Z 2512/2612 18010KT P6SM SCT030 TEMPO 2513/2515 3SM BR OVC008 "
                        + "FM251800 20015G27KT P6SM SKC BECMG 2520/2522 22010KT"),
                1795564800L + 12 * 3600, 1795564800L + 36 * 3600);
        assertEquals(4, p.size());
        assertFalse(w.matches(p.get(0).conditions));
        assertTrue("TEMPO ceiling 800", w.matches(p.get(1).conditions));
        assertTrue("gust 27", w.matches(p.get(2).conditions));
        assertFalse("wind-only change without a gust", w.matches(p.get(3).conditions));
        assertFalse("a TAF has no temperature", Watch.none().withOn(true).with(Watch.TEMPERATURE, 50, true)
                .matches(p.get(0).conditions));
    }

    @Test
    public void isRememberedPerLocation() throws Exception {
        File dir = Files.createTempDirectory("allmetar-watch").toFile();
        dir.deleteOnExit();
        Store a = new Store(dir);
        a.add(Station.create("CYWG", "", null));
        a.add(Station.create("CYAV", "", null));
        assertFalse(a.get("CYWG").watch.on);
        a.update("CYWG", new Store.Change() {
            @Override
            public void apply(Station.Edit e) {
                e.watch = Watch.none().withOn(true).with(Watch.CEILING, 2500, true).with(Watch.WIND, 15, false)
                        .with(Watch.TEMPERATURE, -20.5, false);
            }
        });
        Store b = new Store(dir);
        Watch w = b.get("CYWG").watch;
        assertTrue(w.on);
        assertTrue(w.isSet(Watch.CEILING));
        assertEquals(2500, (int) w.value(Watch.CEILING));
        assertTrue(w.below(Watch.CEILING));
        assertFalse(w.below(Watch.WIND));
        assertEquals(-20.5, w.value(Watch.TEMPERATURE), 0.001);
        assertFalse(w.isSet(Watch.VISIBILITY));
        assertFalse("the other location keeps its own", b.get("CYAV").watch.active());
    }

    @Test
    public void theOldSingleWatchCarriesOverToEveryLocation() throws Exception {
        File dir = Files.createTempDirectory("allmetar-watch-old").toFile();
        dir.deleteOnExit();
        // files as version 1.0.15 wrote them: one watch in the index, none in the locations
        Files.write(new File(dir, "index.json").toPath(), ("{\"order\":[\"CYWG\",\"KGFK\"],\"widgets\":{},\"lastRefresh\":0,"
                + "\"watch\":{\"on\":true,\"t\":[{\"p\":1,\"v\":3.0,\"below\":true}]}}").getBytes("UTF-8"));
        Store seed = new Store(dir);
        Watch old = Watch.none().withOn(true).with(Watch.VISIBILITY, 3, true);
        Files.write(new File(dir, "index.json").toPath(), ("{\"order\":[\"CYWG\",\"KGFK\"],\"widgets\":{},\"lastRefresh\":0,"
                + "\"watch\":" + Json.write(old.toJson()) + "}").getBytes("UTF-8"));
        Files.write(new File(dir, "st_CYWG.json").toPath(), "{\"id\":\"CYWG\",\"name\":\"Winnipeg\"}".getBytes("UTF-8"));
        Files.write(new File(dir, "st_KGFK.json").toPath(), "{\"id\":\"KGFK\",\"name\":\"Grand Forks\"}".getBytes("UTF-8"));
        Store s = new Store(dir);
        assertTrue(s.get("CYWG").watch.active());
        assertEquals(3, (int) s.get("KGFK").watch.value(Watch.VISIBILITY));
        s.update("CYWG", new Store.Change() {
            @Override
            public void apply(Station.Edit e) {
                e.watch = Watch.none();
            }
        });
        Store again = new Store(dir);
        assertFalse("once a location has its own watch the old one no longer applies", again.get("CYWG").watch.active());
        assertTrue(again.get("KGFK").watch.active());
    }

    @Test
    public void forecastHits() {
        long midnight = 1795564800L; // 2026-11-25T00:00:00Z
        Taf taf = new Taf(midnight + 11 * 3600, midnight + 12 * 3600, midnight + 36 * 3600,
                "TAF CYWG 251140Z 2512/2612 18010KT P6SM OVC008 TEMPO 2512/2515 1/2SM FZFG VV002 "
                        + "FM251700 20012G22KT P6SM SCT030 BECMG 2520/2522 OVC004 RMK NXT FCST BY 251800Z");
        assertTrue(Watch.none().with(Watch.CEILING, 1000, true).forecast(taf, midnight + 12 * 3600).isEmpty());
        Watch w = Watch.none().withOn(true).with(Watch.CEILING, 1000, true).with(Watch.GUST, 20, false);
        java.util.List<Watch.Hit> hits = w.forecast(taf, midnight + 12 * 3600);
        assertEquals(2, hits.size());
        assertEquals(Watch.CEILING, hits.get(0).parameter);
        assertEquals("OVC008", hits.get(0).words);
        assertEquals(midnight + 12 * 3600, hits.get(0).from);
        assertEquals(Watch.GUST, hits.get(1).parameter);
        assertEquals("20012G22KT", hits.get(1).words);
        assertEquals(midnight + 17 * 3600, hits.get(1).from);
        assertEquals((1 << Watch.CEILING) | (1 << Watch.GUST), Watch.mask(hits));
        // later on, the groups that are over no longer count
        hits = w.forecast(taf, midnight + 18 * 3600);
        assertEquals("the low ceiling before 17Z is past; the one forecast for 20Z counts", "OVC004", hits.get(0).words);
        assertTrue(Watch.none().withOn(true).with(Watch.VISIBILITY, 0.25, true).forecast(taf, midnight + 12 * 3600).isEmpty());
        assertTrue(w.forecast(null, 0).isEmpty());
    }

}
