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

    // ------------------------------------------------------------ runway layout

    private static Runway rw(String low, String high, String len, String wid, String surface,
                             double la, double lo, double ha, double ho) {
        return new Runway(low, high, len, wid, surface, true, false, false, la, lo, ha, ho);
    }

    @Test
    public void runwaysAreLaidOutWhereTheyLie() {
        // Winnipeg: 18/36 runs north-south, 13/31 crosses it well south of its middle; 07/25 is closed
        java.util.List<Runway> bundled = java.util.Arrays.asList(
                new Runway("07", "25", "4500", "200", "ASP", false, true, false, 49.9086, -97.2353, 49.9117, -97.2169),
                rw("13", "31", "8841", "200", "ASP", 49.9128, -97.2522, 49.8953, -97.2272),
                rw("18", "36", "11000", "200", "ASP", 49.9253, -97.2342, 49.8956, -97.2417));
        // what an older version saved: no positions
        java.util.List<Runway> saved = java.util.Arrays.asList(
                new Runway("07", "25", "4500", "200", "ASP", false, true),
                new Runway("13", "31", "8841", "200", "ASP", true, false),
                new Runway("18", "36", "11000", "200", "ASP", true, false));
        RunwayLayout l = RunwayLayout.of(saved, bundled, 2.7);
        assertTrue(l.real);
        assertEquals("the closed runway is left out", 2, l.strips.size());
        RunwayLayout.Strip r13 = l.strips.get(0);
        RunwayLayout.Strip r18 = l.strips.get(1);
        assertEquals("13", r13.lowEnd);
        assertEquals("within a few percent of the published length", 8841, r13.lengthFt(), 300);
        assertEquals(11000, r18.lengthFt(), 300);
        assertEquals(137.3, r13.heading, 1.0);
        assertEquals(189.3, r18.heading, 1.0);
        assertTrue("18 is the north end", r18.y1 > r18.y2);
        assertTrue("13 is the north-west end", r13.x1 < r13.x2 && r13.y1 > r13.y2);
        // they cross about a quarter of the way up 18/36 from its south end, not in the middle
        double t = ((r13.x1 + r13.x2) / 2 - r18.x1) * (r18.x2 - r18.x1) + ((r13.y1 + r13.y2) / 2 - r18.y1) * (r18.y2 - r18.y1);
        t /= r18.lengthFt() * r18.lengthFt();
        assertTrue("the middle of 13/31 lies towards the south end of 18/36: " + t, t > 0.55 && t < 0.95);
        assertEquals(PAVED(), r13.surface);
        assertTrue(l.radiusFt > 5000 && l.radiusFt < 7000);
        for (RunwayLayout.Strip s : l.strips) {
            assertTrue(Math.hypot(s.x1, s.y1) <= l.radiusFt + 1 && Math.hypot(s.x2, s.y2) <= l.radiusFt + 1);
        }
    }

    private static int PAVED() {
        return RunwayLayout.PAVED;
    }

    @Test
    public void windArrowsMoveInProportionToTheWind() {
        double five = RunwayLayout.arrowRadiiPerSecond(5, 0, 1.0);
        double ten = RunwayLayout.arrowRadiiPerSecond(10, 0, 1.0);
        double thirty = RunwayLayout.arrowRadiiPerSecond(30, 0, 1.0);
        assertEquals("twice the wind, twice as fast", 2.0, ten / five, 1e-9);
        assertEquals(6.0, thirty / five, 1e-9);
        assertEquals("22 kt carries an arrow one radius a second", 1.0, RunwayLayout.arrowRadiiPerSecond(22, 0, 0), 1e-9);
        assertEquals("steady without gusts, whenever it is looked at", ten, RunwayLayout.arrowRadiiPerSecond(10, 0, 3.3), 1e-9);
        assertEquals("a gust figure below the wind is no gust", ten, RunwayLayout.arrowRadiiPerSecond(10, 8, 0.9), 1e-9);
        // 15 kt gusting 30: the wind speed between gusts, the gust speed at the top of one
        double calm = RunwayLayout.arrowRadiiPerSecond(15, 30, RunwayLayout.GUST_LASTS + 1);
        double peak = RunwayLayout.arrowRadiiPerSecond(15, 30, RunwayLayout.GUST_LASTS / 2);
        assertEquals(15 / RunwayLayout.KT_PER_RADIUS, calm, 1e-9);
        assertEquals(30 / RunwayLayout.KT_PER_RADIUS, peak, 1e-9);
        double rising = RunwayLayout.arrowRadiiPerSecond(15, 30, RunwayLayout.GUST_LASTS / 4);
        assertTrue("it swells, it does not jump", rising > calm && rising < peak);
        assertEquals("and comes round again", peak,
                RunwayLayout.arrowRadiiPerSecond(15, 30, RunwayLayout.GUST_EVERY * 3 + RunwayLayout.GUST_LASTS / 2), 1e-9);
        assertEquals("a breath of wind still moves", 2 / RunwayLayout.KT_PER_RADIUS, RunwayLayout.arrowRadiiPerSecond(1, 0, 0), 1e-9);
        assertEquals("a storm is not a blur", 70 / RunwayLayout.KT_PER_RADIUS, RunwayLayout.arrowRadiiPerSecond(120, 0, 0), 1e-9);
    }

    @Test
    public void theDrawingIsCentredOnTheSmallestCircleAroundTheRunwayEnds() {
        // two points: the circle on them as a diameter
        double[] c = RunwayLayout.smallestCircle(new double[]{0, 10}, new double[]{0, 0});
        assertEquals(5, c[0], 1e-9);
        assertEquals(5, c[2], 1e-9);
        // a right triangle: the circle on its longest side; the fourth point inside changes nothing
        c = RunwayLayout.smallestCircle(new double[]{0, 6, 0, 1}, new double[]{0, 0, 8, 1});
        assertEquals(3, c[0], 1e-9);
        assertEquals(4, c[1], 1e-9);
        assertEquals(5, c[2], 1e-9);
        // an equal-sided triangle: the circle through all three
        c = RunwayLayout.smallestCircle(new double[]{-1, 1, 0}, new double[]{0, 0, Math.sqrt(3)});
        assertEquals(0, c[0], 1e-9);
        assertEquals(2 / Math.sqrt(3), c[2], 1e-9);
        // a long runway with a short one off one end (as at Brandon): every end is inside, two are on the edge
        java.util.List<Runway> two = java.util.Arrays.asList(
                rw("08", "26", "6500", "150", "ASP", 49.9096, -100.0064, 49.9103, -99.9372),
                rw("14", "32", "3000", "100", "TURF", 49.9156, -99.9517, 49.9079, -99.9364));
        RunwayLayout l = RunwayLayout.of(two, null, 5);
        int onEdge = 0;
        for (RunwayLayout.Strip s : l.strips) {
            for (double far : new double[]{Math.hypot(s.x1, s.y1), Math.hypot(s.x2, s.y2)}) {
                assertTrue(far <= l.radiusFt + 1);
                if (far > l.radiusFt - 1) {
                    onEdge++;
                }
            }
        }
        assertTrue("the circle is as small as it can be", onEdge >= 2);
        assertEquals(RunwayLayout.UNPAVED, l.strips.get(1).surface);
    }

    @Test
    public void runwaysWithoutKnownEndsGoThroughTheMiddleInProportion() {
        java.util.List<Runway> strips = java.util.Arrays.asList(
                new Runway("09", "27", "3000", "120", "GRASS", false, false),
                new Runway("17", "35", "2500", "200", "TURF", false, false),
                new Runway("H1", "", "", "", "ASP", false, false));
        RunwayLayout l = RunwayLayout.of(strips, null, 3);
        assertTrue(!l.real);
        assertEquals("a helipad is not a runway", 2, l.strips.size());
        assertEquals(93, l.strips.get(0).heading, 0.01);
        assertEquals(173, l.strips.get(1).heading, 0.01);
        assertEquals(3000, l.strips.get(0).lengthFt(), 0.5);
        assertEquals(2500, l.strips.get(1).lengthFt(), 0.5);
        assertEquals(0, (l.strips.get(0).x1 + l.strips.get(0).x2) / 2, 0.5);
        assertEquals(1500, l.radiusFt, 1);
        assertEquals(RunwayLayout.UNPAVED, l.strips.get(0).surface);
        // one runway known and one not: all through the middle rather than half and half
        java.util.List<Runway> mixed = java.util.Arrays.asList(
                rw("13", "31", "8841", "200", "ASP", 49.9128, -97.2522, 49.8953, -97.2272),
                new Runway("18", "36", "11000", "200", "ASP", true, false));
        assertTrue(!RunwayLayout.of(mixed, null, 3).real);
        // parallel runways are put side by side
        java.util.List<Runway> pair = java.util.Arrays.asList(
                new Runway("13L", "31R", "3000", "150", "ASP", true, false),
                new Runway("13R", "31L", "7000", "200", "ASP", true, false));
        RunwayLayout p = RunwayLayout.of(pair, null, 0);
        double mx0 = (p.strips.get(0).x1 + p.strips.get(0).x2) / 2;
        double mx1 = (p.strips.get(1).x1 + p.strips.get(1).x2) / 2;
        assertTrue(Math.abs(mx0 - mx1) > 300);
        assertEquals(0, RunwayLayout.of(new java.util.ArrayList<Runway>(), null, 0).strips.size());
        // true headings in the far north, and no variation known
        assertEquals(160, RunwayLayout.trueHeading("16T", 25), 0.01);
        assertEquals(160, RunwayLayout.trueHeading("16", Double.NaN), 0.01);
        assertEquals(RunwayLayout.WATER, RunwayLayout.surface("WATER"));
        assertEquals(RunwayLayout.PAVED, RunwayLayout.surface("ASPH/GRASS"));
        assertEquals(RunwayLayout.UNPAVED, RunwayLayout.surface("GVL"));
        assertEquals(RunwayLayout.UNKNOWN, RunwayLayout.surface(""));
    }

    @Test
    public void runwayEndsSurviveSavingAndComeFromTheBundledTable() throws Exception {
        Runway r = rw("18", "36", "11000", "200", "ASP", 49.9253, -97.2342, 49.8956, -97.2417);
        assertTrue(r.placed());
        assertTrue(!new Runway("18", "36", "11000", "200", "ASP", true, false).placed());
        String table = "A\tCYWG\tWinnipeg\tWinnipeg\tMB\tCA\t783\t49.9100\t-97.2399\tL\tYWG\t2.7\n"
                + "R\t13\t31\t8841\t200\tASP\t1\t0\t49.91280\t-97.25220\t49.89530\t-97.22720\n"
                + "R\t18\t36\t11000\t200\tASP\t1\t0\n"
                + "A\tCYXX\tOther\tX\tBC\tCA\t10\t49\t-122\tS\t\t15\n";
        Airport a = AirportIndex.find(new java.io.ByteArrayInputStream(table.getBytes("UTF-8")), "CYWG");
        assertEquals(2, a.runways.size());
        assertTrue(a.runways.get(0).placed());
        assertEquals(-97.2522, a.runways.get(0).lowLon, 1e-6);
        assertTrue("a line in the old format still reads", !a.runways.get(1).placed());
    }
}
