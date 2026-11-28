package io.github.esesemdi.allmetar.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ToolsTest {
    @Test
    public void flightCategory() {
        assertEquals(Category.VFR, Category.ofMetar("CYWG 281800Z 31023G29KT 15SM -SN SCT022 OVC051 M01/M04 A2952 RMK SC3SC5"));
        assertEquals(Category.VFR, Category.ofMetar("CYWG 281800Z 31023KT 6SM SKC M01/M04 A2952"));
        assertEquals("3,000 ft is still marginal", Category.MVFR, Category.ofMetar("CYWG 281800Z 31023KT 15SM BKN030 M01/M04 A2952"));
        assertEquals(Category.VFR, Category.ofMetar("CYWG 281800Z 31023KT 15SM BKN031 M01/M04 A2952"));
        assertEquals("5 SM is still marginal", Category.MVFR, Category.ofMetar("CYWG 281800Z 31023KT 5SM BR FEW040 M01/M04 A2952"));
        assertEquals(Category.IFR, Category.ofMetar("CYWG 281800Z 31023KT 2SM BR OVC050 M01/M04 A2952"));
        assertEquals(Category.IFR, Category.ofMetar("CYWG 281800Z 31023KT 15SM OVC009 M01/M04 A2952"));
        assertEquals("1,000 ft is marginal, not IFR", Category.MVFR, Category.ofMetar("CYWG 281800Z 31023KT 15SM OVC010 M01/M04 A2952"));
        assertEquals(Category.LIFR, Category.ofMetar("CYWG 281800Z 31023KT 15SM OVC004 M01/M04 A2952"));
        assertEquals(Category.LIFR, Category.ofMetar("CYWG 281800Z 31023KT 1/2SM FG VV002 M01/M04 A2952"));
        assertEquals("the worse of the two decides", Category.LIFR, Category.ofMetar("CYWG 281800Z 31023KT 3/4SM BR SCT100 M01/M04 A2952"));
        assertEquals("no clouds or visibility reported", Category.UNKNOWN,
                Category.ofMetar("CXWN 281800Z AUTO 30006G17KT M00/M05 RMK AO1 SLP003"));
        assertEquals("visibility alone cannot promise VFR", Category.UNKNOWN, Category.ofMetar("CXXX 281800Z AUTO 30006KT 9SM M00/M05"));
        assertEquals("but it can tell LIFR", Category.LIFR, Category.ofMetar("CXXX 281800Z AUTO 30006KT 1/4SM M00/M05"));
        assertEquals(Category.UNKNOWN, Category.ofMetar("NIL"));
        assertEquals("MVFR", Category.name(Category.MVFR));
        assertEquals("", Category.name(Category.UNKNOWN));
    }

    private static void near(String what, long expected, long actual, long tolerance) {
        assertTrue(what + ": expected " + expected + " got " + actual, Math.abs(expected - actual) <= tolerance);
    }

    @Test
    public void sunAgainstAnAlmanac() {
        Sun w = Sun.of(49.91, -97.2399, 1795888800L); // Winnipeg, 28 Nov 2026
        near("dawn", 1795872243L, w.dawn, 120);
        near("sunrise", 1795874508L, w.sunrise, 120);
        near("sunset", 1795905108L, w.sunset, 120);
        near("dusk", 1795907372L, w.dusk, 120);
        // any moment of that local day gives the same day, also after 00Z
        assertEquals(w.sunrise, Sun.of(49.91, -97.2399, 1795888800L + 9 * 3600).sunrise);
        assertEquals(w.sunrise, Sun.of(49.91, -97.2399, 1795888800L - 11 * 3600).sunrise);

        Sun summer = Sun.of(49.91, -97.2399, 1813600800L); // 21 Jun 2027: sets after 00Z
        near("summer sunrise", 1813573226L, summer.sunrise, 120);
        near("summer sunset", 1813545655L + 86400, summer.sunset, 180);
        Sun miami = Sun.of(25.79, -80.29, 1797872400L); // 21 Dec 2026
        near("miami dawn", 1797853079L, miami.dawn, 120);
        near("miami sunrise", 1797854622L, miami.sunrise, 120);
        near("miami sunset", 1797892499L, miami.sunset, 120);
        near("miami dusk", 1797894041L, miami.dusk, 120);
        Sun vancouver = Sun.of(49.1939, -123.184, 1805572800L); // 20 Mar 2027
        near("vancouver sunrise", 1805552150L, vancouver.sunrise, 120);
        near("vancouver sunset", 1805509428L + 86400, vancouver.sunset, 240);

        Sun polarNight = Sun.of(74.7, -94.97, 1797872400L); // Resolute in December
        assertEquals(0, polarNight.sunrise);
        assertFalse(polarNight.upAllDay);
        Sun polarDay = Sun.of(74.7, -94.97, 1813600800L);
        assertEquals(0, polarDay.sunset);
        assertTrue(polarDay.upAllDay);
    }

    @Test
    public void altitudeAndAirspeed() {
        assertEquals(783.0, E6B.pressureAltitude(783, 29.92126), 0.5);
        assertEquals(1156.0, E6B.pressureAltitude(783, 29.52), 1.0);
        assertEquals("a little under 1,000 ft per inch", 938.0, E6B.pressureAltitude(0, 28.92), 3.0);
        assertEquals(15.0, E6B.isaTemp(0), 0.01);
        assertEquals(5.1, E6B.isaTemp(5000), 0.05);
        assertEquals("standard day: density altitude is pressure altitude", 5000.0, E6B.densityAltitude(5000, E6B.isaTemp(5000)), 15.0);
        assertEquals("some 110 ft per degree above standard", 7800.0, E6B.densityAltitude(5000, 30), 30.0);
        assertTrue(E6B.densityAltitude(783, -25) < -2000);
        assertEquals(2000.0, E6B.cloudBase(15, 10), 0.01);
        assertEquals(0.0, E6B.cloudBase(3, 5), 0.01);

        assertEquals(100.0, E6B.trueAirspeed(100, 0, 15), 0.05);
        assertEquals("about 2% per 1,000 ft", 107.8, E6B.trueAirspeed(100, 5000, E6B.isaTemp(5000)), 0.4);
        assertTrue(E6B.trueAirspeed(100, 5000, 25) > E6B.trueAirspeed(100, 5000, 5));
        double tas = E6B.trueAirspeed(118, 6500, -3);
        assertEquals("there and back", 118.0, E6B.calibratedAirspeed(tas, 6500, -3), 0.01);
    }

    @Test
    public void wind() {
        E6B.Track t = E6B.windCorrection(90, 100, 360, 20);
        assertEquals(-11.54, t.correction, 0.01);
        assertEquals(78.46, t.heading, 0.01);
        assertEquals(97.98, t.groundSpeed, 0.01);
        t = E6B.windCorrection(360, 100, 360, 20);
        assertEquals(0.0, t.correction, 0.001);
        assertEquals(80.0, t.groundSpeed, 0.001);
        t = E6B.windCorrection(350, 110, 40, 25);
        assertTrue("wind from the right: turn right", t.correction > 0);
        assertEquals(t.heading, E6B.norm(350 + t.correction), 0.001);
        assertNull("a wind stronger than the aeroplane", E6B.windCorrection(90, 40, 360, 60));
        assertNull(E6B.windCorrection(90, 0, 360, 10));

        assertEquals(14.14, E6B.headwind(360, 45, 20), 0.01);
        assertEquals("from the right", 14.14, E6B.crosswind(360, 45, 20), 0.01);
        assertEquals("from the left", -14.14, E6B.crosswind(360, 315, 20), 0.01);
        assertEquals("tailwind is negative", -20.0, E6B.headwind(180, 360, 20), 0.01);
        assertEquals(0.0, E6B.crosswind(310, 310, 23), 0.001);

        // the wind that explains heading 078 at 100 kt giving track 090 at 98 kt is the one put in above
        double[] found = E6B.windFound(78.46, 100, 90, 97.98);
        assertEquals(360.0, found[0] < 1 ? found[0] + 360 : found[0], 0.2);
        assertEquals(20.0, found[1], 0.05);
        assertEquals(0.0, E6B.windFound(90, 100, 90, 100)[1], 0.001);

        assertEquals("east is least", 86.0, E6B.magnetic(90, 4), 0.001);
        assertEquals("west is best", 108.0, E6B.magnetic(90, -18), 0.001);
        assertEquals(2.0, E6B.magnetic(358, -4), 0.001);
        assertEquals(90.0, E6B.trueFromMagnetic(86, 4), 0.001);
    }

    @Test
    public void climbDescentGlideAndPosition() {
        assertEquals(500.0, E6B.rateForDistance(3000, 12, 120), 0.01);
        assertEquals(12.0, E6B.descentDistance(3000, 500, 120), 0.01);
        assertEquals(250.0, E6B.gradient(500, 120), 0.01);
        assertEquals(9.0 * 5000 / E6B.FT_PER_NM, E6B.glideDistance(5000, 9), 0.0001);
        assertTrue(Double.isNaN(E6B.rateForDistance(3000, 0, 120)));

        assertEquals(117.75, E6B.distance(49.91, -97.2399, 47.9493, -97.1761), 0.05);
        assertEquals(178.75, E6B.course(49.91, -97.2399, 47.9493, -97.1761), 0.05);
        assertEquals(104.86, E6B.distance(49.91, -97.2399, 49.91, -99.9519), 0.05);
        assertEquals(271.04, E6B.course(49.91, -97.2399, 49.91, -99.9519), 0.05);
        assertEquals("N", E6B.compassPoint(350));
        assertEquals("NE", E6B.compassPoint(45));
        assertEquals("S", E6B.compassPoint(178.75));
        assertEquals("NW", E6B.compassPoint(300));
        assertEquals(32.0, E6B.fahrenheit(0), 0.001);
        assertEquals(-40.0, E6B.celsius(-40), 0.001);
    }

    @Test
    public void holdingEntry() {
        // hold inbound on 270, right turns: the racetrack lies north of the inbound course
        assertEquals("along the inbound course", E6B.DIRECT, E6B.holdEntry(270, 270, true));
        assertEquals(E6B.DIRECT, E6B.holdEntry(270, 10, true));
        assertEquals(E6B.DIRECT, E6B.holdEntry(270, 210, true));
        assertEquals("outbound course 30 degrees right of the nose", E6B.TEARDROP, E6B.holdEntry(270, 60, true));
        assertEquals(E6B.TEARDROP, E6B.holdEntry(270, 21, true));
        assertEquals("outbound course 10 degrees left of the nose", E6B.PARALLEL, E6B.holdEntry(270, 100, true));
        assertEquals(E6B.PARALLEL, E6B.holdEntry(270, 180, true));
        assertEquals("just outside the 110 degrees", E6B.DIRECT, E6B.holdEntry(270, 201, true));
        // left turns mirror it
        assertEquals(E6B.TEARDROP, E6B.holdEntry(270, 100, false));
        assertEquals(E6B.PARALLEL, E6B.holdEntry(270, 60, false));
        assertEquals(E6B.DIRECT, E6B.holdEntry(270, 270, false));
        assertEquals(E6B.DIRECT, E6B.holdEntry(270, 170, false));
        assertEquals(60.0, E6B.holdOutboundHeading(270, true, E6B.TEARDROP), 0.001);
        assertEquals(120.0, E6B.holdOutboundHeading(270, false, E6B.TEARDROP), 0.001);
        assertEquals(90.0, E6B.holdOutboundHeading(270, true, E6B.PARALLEL), 0.001);
        assertEquals(90.0, E6B.holdOutboundHeading(270, true, E6B.DIRECT), 0.001);
        // across north
        assertEquals(E6B.DIRECT, E6B.holdEntry(10, 350, true));
        assertEquals(E6B.TEARDROP, E6B.holdEntry(10, 150, true));
    }

    @Test
    public void numbersOfAMetar() {
        Obs o = Obs.of("CYWG 281800Z 31023G29KT 15SM -SN SCT022 OVC051 M01/M04 A2952 RMK SC3SC5 SLP008");
        assertEquals(310, o.windDir);
        assertEquals(23, o.windKt);
        assertEquals(29, o.gustKt);
        assertEquals(-1, o.tempC);
        assertEquals(-4, o.dewPointC);
        assertEquals(29.52, o.altimeter, 0.0001);
        o = Obs.of("KGFK 281753Z VRB04KT 10SM CLR 03/01 A2953 RMK AO2 SLP012 T00330006");
        assertEquals("variable: no direction", -1, o.windDir);
        assertEquals(4, o.windKt);
        assertEquals(-1, o.gustKt);
        assertEquals(3, o.tempC);
        assertEquals(1, o.dewPointC);
        o = Obs.of("EGLL 281750Z 00000KT 9999 FEW030 12/08 Q1013");
        assertEquals("calm", -1, o.windDir);
        assertEquals(0, o.windKt);
        assertEquals(29.92, o.altimeter, 0.01);
        o = Obs.of("CXWN 281800Z AUTO 30006G17KT M00/M05 RMK AO1 PK WND 27017/1759 A9999");
        assertEquals(300, o.windDir);
        assertEquals(0, o.tempC);
        assertTrue("nothing from the remarks", Double.isNaN(o.altimeter));
        o = Obs.of("NIL");
        assertEquals(-1, o.windKt);
        assertEquals(Conditions.NO_TEMP, o.tempC);
        assertTrue(Double.isNaN(Obs.of(null).altimeter));
    }

    @Test
    public void cloudLayersAreReadLowestFirstWithTheCeilingMarked() {
        Sky sky = Sky.of("CYWG 282100Z 32019G26KT 15SM -SN OVC054 FEW009 BKN020CB M01/M05 A2959 RMK SC6SC2 SLP032");
        assertEquals(3, sky.layers.size());
        assertEquals("FEW", sky.layers.get(0).cover);
        assertEquals(900, sky.layers.get(0).baseFt);
        assertEquals(2, sky.layers.get(0).oktas());
        assertTrue(!sky.layers.get(0).ceiling);
        assertEquals("BKN", sky.layers.get(1).cover);
        assertEquals("CB", sky.layers.get(1).type);
        assertTrue("the lowest broken or overcast layer is the ceiling", sky.layers.get(1).ceiling);
        assertEquals(6, sky.layers.get(1).oktas());
        assertTrue(!sky.layers.get(2).ceiling);
        assertEquals(2000, sky.ceiling().baseFt);
        assertTrue(sky.reported && !sky.clear);

        Sky fog = Sky.of("CYWG 251500Z 19013KT 1/2SM FZFG VV001 M03/M04 A3042");
        assertEquals(1, fog.layers.size());
        assertEquals("VV", fog.layers.get(0).cover);
        assertEquals(8, fog.layers.get(0).oktas());
        assertTrue(fog.layers.get(0).ceiling);
        assertEquals(100, fog.ceiling().baseFt);

        Sky clear = Sky.of("CYWG 270000Z 17012KT 15SM SKC 01/M01 A2998");
        assertTrue(clear.clear && clear.reported && clear.layers.isEmpty());
        assertNull(clear.ceiling());
        Sky few = Sky.of("KGFK 281853Z 31016G22KT 10SM FEW020 SCT250 04/01 A2956");
        assertNull("few and scattered make no ceiling", few.ceiling());
        assertTrue(!Sky.of("CYWG 270000Z 17012KT 15SM 01/M01 A2998").reported);
        assertTrue(!Sky.of(null).reported);
    }
}
