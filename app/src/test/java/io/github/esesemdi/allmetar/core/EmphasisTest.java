package io.github.esesemdi.allmetar.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

public class EmphasisTest {
    /** 2026-11-25T00:00:00Z */
    private static final long MIDNIGHT = 1795564800L;
    private static final long H = 3600L;

    /** The marked text, e.g. "R:VV001 Y:M03". */
    private static String show(String raw, List<Emphasis.Mark> marks) {
        String[] w = Conditions.split(raw);
        StringBuilder sb = new StringBuilder();
        for (Emphasis.Mark m : marks) {
            sb.append(sb.length() > 0 ? " " : "").append(m.level == Emphasis.RED ? "R:" : "Y:")
                    .append(w[m.word], m.from, m.to);
        }
        return sb.toString();
    }

    private static String metar(String raw, Watch watch) {
        return show(raw, Emphasis.metar(Conditions.split(raw), watch));
    }

    private static String taf(String raw, Watch watch) {
        return show(raw, Emphasis.taf(Conditions.split(raw), MIDNIGHT + 12 * H, MIDNIGHT + 36 * H, watch));
    }

    private static Watch on() {
        return Watch.none().withOn(true);
    }

    @Test
    public void onlyWhatMakesItLifrIsRed() {
        assertEquals("", metar("CYWG 251500Z 19013KT 15SM FEW040 M03/M04 A3042 RMK CU1", null));
        assertEquals("nothing for IFR", "", metar("CYWG 251500Z 19013KT 2SM BR OVC007 M03/M04 A3042", null));
        assertEquals("R:VV001 R:1/2SM",
                metar("CYWG 251500Z 19013KT 1/2SM R36/P6000FT/D FZFG VV001 M03/M04 A3042 RMK FG8 SLP319", null));
        assertEquals("ceiling only", "R:OVC003", metar("CYWG 251500Z 19013KT 4SM BR OVC003 M03/M04 A3042", null));
        assertEquals("visibility only", "R:3/4SM",
                metar("CYWG 251500Z 19013KT 3/4SM SN BKN012 OVC030 M03/M04 A3042", null));
        assertEquals("the lowest ceiling layer, not the layers above it", "R:BKN004",
                metar("CYWG 251500Z 19013KT 6SM FEW002 BKN004 OVC010 M03/M04 A3042", null));
        assertEquals("1 1/4 SM is not below 1 SM", "",
                metar("CYWG 251500Z 19013KT 1 1/4SM BR OVC008 M03/M04 A3042", null));
        assertEquals("the end mark is not coloured", "R:OVC002", metar("CYWG 251500Z 19013KT 5SM OVC002=", null));
        assertEquals("remarks are left alone", "",
                metar("CYWG 251500Z 19013KT 15SM SKC M03/M04 A3042 RMK VIS LWR 1/2SM OVC001", null));
    }

    @Test
    public void watchIsYellowAndOffMeansNothing() {
        String raw = "CYWG 221500Z 35020G28KT 3SM -SN OVC009 M04/M05 A3007 RMK ST8 SLP199";
        assertEquals("", metar(raw, Watch.none().with(Watch.CEILING, 1000, true)));
        assertEquals("", metar(raw, on()));
        assertEquals("Y:OVC009", metar(raw, on().with(Watch.CEILING, 1000, true)));
        assertEquals("Y:3SM", metar(raw, on().with(Watch.VISIBILITY, 3, true)));
        assertEquals("only the temperature, not the dew point", "Y:M04",
                metar(raw, on().with(Watch.TEMPERATURE, 0, true)));
        assertEquals("Y:35020G28KT", metar(raw, on().with(Watch.WIND, 15, false)));
        assertEquals("only the gust", "Y:G28", metar(raw, on().with(Watch.GUST, 25, false)));
        assertEquals("Y:35020G28KT", metar(raw, on().with(Watch.WIND, 15, false).with(Watch.GUST, 25, false)));
        assertEquals("every target that is met", "Y:OVC009 Y:3SM Y:M04",
                metar(raw, on().with(Watch.CEILING, 1000, true).with(Watch.VISIBILITY, 5, true)
                        .with(Watch.TEMPERATURE, -2, true)));
        assertEquals("targets that are not met stay plain", "Y:3SM",
                metar(raw, on().with(Watch.CEILING, 500, true).with(Watch.VISIBILITY, 5, true)));
    }

    @Test
    public void noCeilingMeetsAnAtOrAboveTarget() {
        Watch high = on().with(Watch.CEILING, 3000, false);
        assertEquals("Y:FEW040 Y:SCT250", metar("CYWG 251500Z 19013KT 15SM FEW040 SCT250 M03/M04 A3042", high));
        assertEquals("Y:SKC", metar("CYWG 251500Z 19013KT 15SM SKC M03/M04 A3042", high));
        assertEquals("Y:BKN050", metar("CYWG 251500Z 19013KT 15SM FEW020 BKN050 M03/M04 A3042", high));
        assertEquals("", metar("CYWG 251500Z 19013KT 15SM BKN020 M03/M04 A3042", high));
    }

    @Test
    public void redWinsOverYellow() {
        Watch w = on().with(Watch.CEILING, 1000, true).with(Watch.VISIBILITY, 3, true).with(Watch.TEMPERATURE, 0, true);
        assertEquals("R:VV001 R:1/2SM Y:M03",
                metar("CYWG 251500Z 19013KT 1/2SM FZFG VV001 M03/M04 A3042 RMK FG8", w));
        assertEquals("red ceiling, yellow visibility", "R:OVC003 Y:2SM Y:M03",
                metar("CYWG 251500Z 19013KT 2SM BR OVC003 M03/M04 A3042", w));
        assertEquals("yellow ceiling, red visibility", "R:1/4SM Y:OVC008 Y:M03",
                metar("CYWG 251500Z 19013KT 1/4SM FG OVC008 M03/M04 A3042", w));
    }

    @Test
    public void tafGroupsAreJudgedSeparately() {
        String raw = "TAF CYWG 251140Z 2512/2612 18010KT P6SM OVC008 TEMPO 2512/2515 1/2SM FZFG VV002 "
                + "FM251700 20012G22KT P6SM SCT030 BECMG 2520/2522 OVC004 RMK NXT FCST BY 251800Z";
        assertEquals("R:VV002 R:1/2SM R:OVC004", taf(raw, null));
        Watch w = on().with(Watch.CEILING, 1000, true).with(Watch.GUST, 20, false);
        assertEquals("Y:OVC008 R:VV002 R:1/2SM Y:G22 R:OVC004", taf(raw, w));
        assertEquals("red stays whatever the watch says", "Y:P6SM R:VV002 R:1/2SM Y:P6SM R:OVC004",
                taf(raw, on().with(Watch.VISIBILITY, 6, false)));
    }

    @Test
    public void oddInputIsHarmless() {
        assertTrue(Emphasis.metar(new String[0], on().with(Watch.CEILING, 1000, true)).isEmpty());
        assertTrue(Emphasis.taf(new String[0], 0, 0, null).isEmpty());
        assertEquals("", metar("NIL", on().with(Watch.WIND, 0, false)));
    }
}
