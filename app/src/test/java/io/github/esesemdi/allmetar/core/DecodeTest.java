package io.github.esesemdi.allmetar.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Decodes real reports word by word. */
public class DecodeTest {
    private static String[] words(String text) {
        return text.trim().split("\\s+");
    }

    /** Explanation for the first occurrence of {@code word}. */
    private static String say(int kind, String report, String word) {
        String[] w = words(report);
        for (int i = 0; i < w.length; i++) {
            if (w[i].equals(word)) {
                Decode.Hit h = Decode.decode(kind, w, i);
                return h == null ? null : h.text;
            }
        }
        throw new IllegalArgumentException("no word " + word);
    }

    private static final String WG_FOG =
            "CYWG 251500Z 19013KT 1/2SM R36/P6000FT/D R13/5500VP6000FT/U FZFG VV001 M03/M04 A3042 RMK FG8 SLP319";
    private static final String WG_SPECI =
            "SPECI CYWG 251213Z 18010G16KT 3/4SM R36/P6000FT/N BR VV002 M05/M06 A3040 RMK FG8 SLP314";
    private static final String WG_DRIZZLE =
            "CYWG 190900Z 02007KT 2 1/2SM -DZ BR OVC003 07/07 A2964 RMK ST8 SLP045";
    private static final String WG_LAYERS =
            "CYWG 250600Z 21009KT 10SM BKN007 OVC016 M01/M02 A3038 RMK ST7SC1 PRESRR SLP306";
    private static final String GFK =
            "KGFK 251453Z 18008KT 10SM FEW039 M03/M04 A3045 RMK AO2 SLP328 T10281044 51005 $";

    @Test
    public void metarBody() {
        assertEquals("Station identifier: where the observation was made.", say(Decode.METAR, WG_FOG, "CYWG"));
        assertEquals("Observed on the 25th at 15:00 UTC.", say(Decode.METAR, WG_FOG, "251500Z"));
        assertEquals("Wind from 190° true at 13 kt.", say(Decode.METAR, WG_FOG, "19013KT"));
        assertEquals("Visibility 1/2 statute mile.", say(Decode.METAR, WG_FOG, "1/2SM"));
        assertEquals("Runway visual range, runway 36: more than 6,000 ft, decreasing.",
                say(Decode.METAR, WG_FOG, "R36/P6000FT/D"));
        assertEquals("Runway visual range, runway 13: varying from 5,500 to more than 6,000 ft, increasing.",
                say(Decode.METAR, WG_FOG, "R13/5500VP6000FT/U"));
        assertEquals("Freezing fog. Fog with the temperature below freezing.", say(Decode.METAR, WG_FOG, "FZFG"));
        assertEquals("Sky obscured: vertical visibility 100 ft. Counts as a ceiling.",
                say(Decode.METAR, WG_FOG, "VV001"));
        assertEquals("Temperature −3 °C, dew point −4 °C.", say(Decode.METAR, WG_FOG, "M03/M04"));
        assertEquals("Altimeter setting 30.42 inches of mercury.", say(Decode.METAR, WG_FOG, "A3042"));
        assertTrue(say(Decode.METAR, WG_FOG, "RMK").startsWith("Remarks follow"));
    }

    @Test
    public void metarVariants() {
        assertTrue(say(Decode.METAR, WG_SPECI, "SPECI").startsWith("Special report"));
        assertEquals("Station identifier: where the observation was made.", say(Decode.METAR, WG_SPECI, "CYWG"));
        assertEquals("Wind from 180° true at 10 kt, gusting to 16 kt.", say(Decode.METAR, WG_SPECI, "18010G16KT"));
        assertEquals("Visibility 3/4 statute mile.", say(Decode.METAR, WG_SPECI, "3/4SM"));
        assertEquals("Runway visual range, runway 36: more than 6,000 ft, no change.",
                say(Decode.METAR, WG_SPECI, "R36/P6000FT/N"));
        assertEquals("Mist. Visibility is reduced but still 5/8 statute mile or more.",
                say(Decode.METAR, WG_SPECI, "BR"));
        assertEquals("Wind from 020° true at 7 kt.", say(Decode.METAR, WG_DRIZZLE, "02007KT"));
        assertEquals("Light drizzle.", say(Decode.METAR, WG_DRIZZLE, "-DZ"));
        assertEquals("Overcast (the whole sky), base 300 ft above ground. Counts as a ceiling.",
                say(Decode.METAR, WG_DRIZZLE, "OVC003"));
        assertEquals("Temperature 7 °C, dew point 7 °C.", say(Decode.METAR, WG_DRIZZLE, "07/07"));
        assertEquals("Broken cloud (5 to 7 eighths of the sky), base 700 ft above ground. Counts as a ceiling.",
                say(Decode.METAR, WG_LAYERS, "BKN007"));
        assertEquals("Visibility 10 statute miles.", say(Decode.METAR, WG_LAYERS, "10SM"));
        assertEquals("Few clouds (up to 2 eighths of the sky), base 3,900 ft above ground.",
                say(Decode.METAR, GFK, "FEW039"));
        assertEquals("Wind calm.", say(Decode.METAR, "CYAV 251500Z 00000KT 15SM SKC M04/M06 A3035", "00000KT"));
        assertEquals("Sky clear: no cloud.", say(Decode.METAR, "CYAV 251500Z 00000KT 15SM SKC M04/M06 A3035", "SKC"));
        assertEquals("Wind variable in direction at 3 kt.",
                say(Decode.METAR, "CYAV 251500Z AUTO VRB03KT 9SM CLR 01/M01 A3001", "VRB03KT"));
        assertTrue(say(Decode.METAR, "CYAV 251500Z AUTO VRB03KT 9SM CLR 01/M01 A3001", "AUTO").startsWith("Fully automated"));
        assertTrue(say(Decode.METAR, "CYAV 251500Z AUTO VRB03KT 9SM CLR 01/M01 A3001", "CLR").startsWith("No cloud detected"));
        assertEquals("Temperature 1 °C, dew point −1 °C.",
                say(Decode.METAR, "CYAV 251500Z AUTO VRB03KT 9SM CLR 01/M01 A3001", "01/M01"));
        assertEquals("Wind direction varying between 160° and 220° true.",
                say(Decode.METAR, "CYWG 251500Z 19013KT 160V220 15SM FEW040 M03/M04 A3042", "160V220"));
        assertEquals("Corrected report: 1st correction to the report for this time.",
                say(Decode.METAR, "CYWG 251500Z CCA 19013KT 15SM FEW040 M03/M04 A3042", "CCA"));
    }

    @Test
    public void wholeNumberAndFractionAreOneVisibilityGroup() {
        String[] w = words(WG_DRIZZLE);
        Decode.Hit whole = Decode.decode(Decode.METAR, w, 3);
        Decode.Hit fraction = Decode.decode(Decode.METAR, w, 4);
        assertEquals("Visibility 2 1/2 statute miles.", whole.text);
        assertEquals(whole.text, fraction.text);
        assertEquals(3, whole.from);
        assertEquals(4, whole.to);
        assertEquals(3, fraction.from);
        assertEquals(4, fraction.to);
        // also right after a TAF change period
        String[] t = words("TAF CYWG 251140Z 2512/2612 18010KT P6SM SKC TEMPO 2513/2515 1 1/2SM BR");
        assertEquals("Visibility 1 1/2 statute miles.", Decode.decode(Decode.TAF, t, t.length - 2).text);
        assertEquals("Visibility 1 1/2 statute miles.", Decode.decode(Decode.TAF, t, t.length - 3).text);
    }

    @Test
    public void weatherGroups() {
        assertEquals("Light rain showers.", Decode.weather("-SHRA"));
        assertEquals("Thunderstorm with heavy rain and hail.", Decode.weather("+TSRAGR"));
        assertEquals("Thunderstorm.", Decode.weather("TS"));
        assertEquals("Moderate snow.", Decode.weather("SN"));
        assertEquals("Heavy snow.", Decode.weather("+SN"));
        assertEquals("Light freezing drizzle.", Decode.weather("-FZDZ"));
        assertEquals("Moderate freezing rain.", Decode.weather("FZRA"));
        assertEquals("Blowing snow.", Decode.weather("BLSN"));
        assertEquals("Low drifting snow.", Decode.weather("DRSN"));
        assertEquals("Shallow fog.", Decode.weather("MIFG"));
        assertEquals("Patches of fog.", Decode.weather("BCFG"));
        assertEquals("Showers in the vicinity, not at the aerodrome itself.", Decode.weather("VCSH"));
        assertEquals("Light snow and rain showers.", Decode.weather("-SHSNRA"));
        assertEquals("Fog. Visibility is below 5/8 statute mile.", Decode.weather("FG"));
        assertEquals("Haze.", Decode.weather("HZ"));
        assertEquals("Ice crystals.", Decode.weather("IC"));
        assertEquals("Tornado or waterspout.", Decode.weather("+FC"));
        assertNull(Decode.weather("TEMPO"));
        assertNull(Decode.weather("CYWG"));
        assertNull(Decode.weather("BECMG"));
        assertNull(Decode.weather("A3042"));
        assertNull(Decode.weather("FZ"));
    }

    @Test
    public void canadianRemarks() {
        assertEquals("Obscuring layer and the eighths of the sky it hides: fog 8/8.", say(Decode.METAR, WG_FOG, "FG8"));
        assertEquals("Sea-level pressure 1031.9 hPa.", say(Decode.METAR, WG_FOG, "SLP319"));
        assertEquals("Sea-level pressure 1004.5 hPa.", say(Decode.METAR, WG_DRIZZLE, "SLP045"));
        assertEquals("Sea-level pressure 998.2 hPa.", say(Decode.METAR, "CYWG 251500Z 19013KT 15SM SKC 01/00 A2950 RMK SLP982", "SLP982"));
        assertEquals("Cloud type and the eighths of the sky it covers: stratus 8/8.", say(Decode.METAR, WG_DRIZZLE, "ST8"));
        assertEquals("Layers from the lowest up, with the eighths of the sky each covers: stratus 7/8, stratocumulus 1/8.",
                say(Decode.METAR, WG_LAYERS, "ST7SC1"));
        assertEquals("Pressure rising rapidly.", say(Decode.METAR, WG_LAYERS, "PRESRR"));
        assertEquals("Layers from the lowest up, with the eighths of the sky each covers: stratus fractus 2/8, stratus 6/8.",
                Decode.layers("SF2ST6"));
        assertEquals("Cloud type and the eighths of the sky it covers: altocumulus castellanus 3/8.", Decode.layers("ACC3"));
        assertNull(Decode.layers("SLP319"));
        assertNull(Decode.layers("AO2"));
        assertNull(Decode.layers("ST"));
    }

    @Test
    public void usRemarks() {
        assertTrue(say(Decode.METAR, GFK, "AO2").startsWith("Automated station with a precipitation discriminator"));
        assertEquals("Sea-level pressure 1032.8 hPa.", say(Decode.METAR, GFK, "SLP328"));
        assertEquals("Temperature −2.8 °C, dew point −4.4 °C, to the nearest tenth.", say(Decode.METAR, GFK, "T10281044"));
        assertEquals("Pressure over the past 3 hours: rose, then steadied or rose more slowly. Net change 0.5 hPa.",
                say(Decode.METAR, GFK, "51005"));
        assertEquals("Station flagged as needing maintenance.", say(Decode.METAR, GFK, "$"));
        String pk = "KMSP 251453Z 28020G35KT 10SM FEW050 05/M02 A2990 RMK AO2 PK WND 28045/1425 WSHFT 1410 RAB05E30 P0003 60012 SLP130";
        String[] w = words(pk);
        assertEquals("28045/1425", w[11]);
        Decode.Hit h = Decode.decode(Decode.METAR, w, 11);
        assertEquals("Peak wind since the last routine report: from 280° at 45 kt, at 14:25 UTC.", h.text);
        assertEquals(9, h.from);
        assertEquals(11, h.to);
        assertEquals(h.text, Decode.decode(Decode.METAR, w, 9).text);
        assertEquals(h.text, Decode.decode(Decode.METAR, w, 10).text);
        Decode.Hit shift = Decode.decode(Decode.METAR, w, 13);
        assertEquals(12, shift.from);
        assertEquals(13, shift.to);
        assertEquals("Wind shift (a change in direction of 45° or more) at 14:10 UTC.", say(Decode.METAR, pk, "WSHFT"));
        assertEquals("Moderate rain began at 05 minutes past the hour, ended at 30 minutes past the hour.",
                say(Decode.METAR, pk, "RAB05E30"));
        assertEquals("Precipitation in the past hour: 0.03 inches.", say(Decode.METAR, pk, "P0003"));
        assertEquals("Precipitation in the past 3 or 6 hours: 0.12 inches.", say(Decode.METAR, pk, "60012"));
    }

    @Test
    public void taf() {
        String t = "TAF AMD CYWG 251312Z 2513/2612 18010KT 1/2SM FZFG VV001 TEMPO 2513/2515 3SM BR OVC003 "
                + "FM251500 19012KT 1SM BR OVC002 BECMG 2520/2522 18018G28KT PROB30 2522/2524 P6SM -SHRA "
                + "WS015/27045KT RMK NXT FCST BY 251800Z";
        assertTrue(say(Decode.TAF, t, "TAF").startsWith("Terminal aerodrome forecast"));
        assertEquals("Amended forecast: replaces the one issued earlier.", say(Decode.TAF, t, "AMD"));
        assertEquals("Station identifier: the aerodrome the forecast is for.", say(Decode.TAF, t, "CYWG"));
        assertEquals("Issued on the 25th at 13:12 UTC.", say(Decode.TAF, t, "251312Z"));
        assertEquals("Forecast valid from the 25th at 13:00 UTC to the 26th at 12:00 UTC.", say(Decode.TAF, t, "2513/2612"));
        assertTrue(say(Decode.TAF, t, "TEMPO").startsWith("Temporary"));
        assertEquals("Period the change applies to: from the 25th at 13:00 UTC to the 25th at 15:00 UTC.",
                say(Decode.TAF, t, "2513/2515"));
        assertEquals("From the 25th at 15:00 UTC: a lasting change to the conditions that follow.",
                say(Decode.TAF, t, "FM251500"));
        assertTrue(say(Decode.TAF, t, "BECMG").startsWith("Becoming"));
        assertEquals("Period the change applies to: from the 25th at 20:00 UTC to the 25th at 22:00 UTC.",
                say(Decode.TAF, t, "2520/2522"));
        assertEquals("30% probability of the conditions that follow.", say(Decode.TAF, t, "PROB30"));
        assertEquals("Period the change applies to: from the 25th at 22:00 UTC to the 25th at 24:00 UTC.",
                say(Decode.TAF, t, "2522/2524"));
        assertEquals("Visibility more than 6 statute miles.", say(Decode.TAF, t, "P6SM"));
        assertEquals("Visibility 1 statute mile.", say(Decode.TAF, t, "1SM"));
        assertEquals("Light rain showers.", say(Decode.TAF, t, "-SHRA"));
        assertEquals("Low-level wind shear at 1,500 ft above ground: wind from 270° true at 45 kt.",
                say(Decode.TAF, t, "WS015/27045KT"));
        assertEquals("Wind from 180° true at 18 kt, gusting to 28 kt.", say(Decode.TAF, t, "18018G28KT"));
        assertEquals("Next.", say(Decode.TAF, t, "NXT"));
        assertEquals("Forecast.", say(Decode.TAF, t, "FCST"));
        assertNull(say(Decode.TAF, t, "BY"));
        assertEquals("The 25th at 18:00 UTC.", say(Decode.TAF, t, "251800Z"));
        assertEquals("No significant weather: the weather forecast earlier ends.",
                say(Decode.TAF, "TAF CYWG 251140Z 2512/2612 18010KT P6SM -SN BKN030 FM251500 18010KT P6SM NSW SKC", "NSW"));
    }

    private static final String NOTAM_OBST = "(U1651/26 NOTAMN\nQ) CZWG/QOLAS/IV/M/AE/000/010/4954N09711W005\n"
            + "A) CYWG B) 2609270942 C) 2611272359\nE) OBST LGT U/S TOWER 495422N 0971119W (APRX 2NM E AD) 155FT AGL,\n"
            + "921FT AMSL.)";
    private static final String NOTAM_FIR = "(G4138/26 NOTAMR G4044/26\nQ) CZXX/QXXXX/IV/NBO/E/000/999/5245N09040W999\n"
            + "A) CZWG CZYZ B) 2611201552 C) 2612111700EST\nE) UPPER WIND ABV FL180 NOT AVBL)";
    private static final String NOTAM_RWY = "(M1234/26 NOTAMN\nQ) CZWG/QMRLC/IV/NBO/A/000/999/4955N09714W005\n"
            + "A) CYWG B) 2611010000 C) PERM\nD) MON-FRI 1200-2200\nE) RWY 07/25 CLSD. ILS RWY 36 LOC/DME U/S. "
            + "RSC 18/36 5/5/5 100 PCT DRY. CTC 2045551234.)";

    @Test
    public void notamHeaderAndFields() {
        assertEquals("NOTAM number 1651 of 2026, series U.", say(Decode.NOTAM, NOTAM_OBST, "(U1651/26"));
        assertEquals("New NOTAM.", say(Decode.NOTAM, NOTAM_OBST, "NOTAMN"));
        assertEquals("Replaces the NOTAM whose number follows.", say(Decode.NOTAM, NOTAM_FIR, "NOTAMR"));
        assertEquals("The NOTAM being replaced: number 4044 of 2026, series G.", say(Decode.NOTAM, NOTAM_FIR, "G4044/26"));
        assertTrue(say(Decode.NOTAM, NOTAM_OBST, "Q)").startsWith("Qualifier line"));
        assertTrue(say(Decode.NOTAM, NOTAM_OBST, "A)").startsWith("Location"));
        assertEquals("Location indicator of the aerodrome or FIR.", say(Decode.NOTAM, NOTAM_OBST, "CYWG"));
        assertEquals("Winnipeg FIR.", say(Decode.NOTAM, NOTAM_FIR, "CZWG"));
        assertEquals("Toronto FIR.", say(Decode.NOTAM, NOTAM_FIR, "CZYZ"));
        assertEquals("Takes effect 27 Sep 2026 at 09:42 UTC.", say(Decode.NOTAM, NOTAM_OBST, "2609270942"));
        assertEquals("Ends 27 Nov 2026 at 23:59 UTC.", say(Decode.NOTAM, NOTAM_OBST, "2611272359"));
        assertEquals("Ends 11 Dec 2026 at 17:00 UTC (estimated).", say(Decode.NOTAM, NOTAM_FIR, "2612111700EST"));
        assertEquals("Permanent: no end date.", say(Decode.NOTAM, NOTAM_RWY, "PERM"));
        assertTrue(say(Decode.NOTAM, NOTAM_RWY, "D)").startsWith("Schedule"));
        assertEquals("Monday to friday.", say(Decode.NOTAM, NOTAM_RWY, "MON-FRI"));
        assertEquals("From 12:00 to 22:00 UTC.", say(Decode.NOTAM, NOTAM_RWY, "1200-2200"));
        assertTrue(say(Decode.NOTAM, NOTAM_OBST, "E)").startsWith("Text"));
    }

    @Test
    public void notamQualifierLine() {
        assertEquals("FIR: CZWG (Winnipeg FIR)\n"
                        + "Subject (OL): obstacle lights\n"
                        + "Condition (AS): unserviceable\n"
                        + "Traffic: IFR and VFR\n"
                        + "Purpose: miscellaneous, not in briefings unless requested\n"
                        + "Scope: aerodrome and en route\n"
                        + "Vertical limits: surface to FL010\n"
                        + "Centre: 49°54'N 097°11'W, radius 5 NM",
                say(Decode.NOTAM, NOTAM_OBST, "CZWG/QOLAS/IV/M/AE/000/010/4954N09711W005"));
        String fir = say(Decode.NOTAM, NOTAM_FIR, "CZXX/QXXXX/IV/NBO/E/000/999/5245N09040W999");
        assertTrue(fir, fir.contains("FIR: CZXX (More than one Canadian FIR)"));
        assertTrue(fir, fir.contains("Subject (XX): not coded: see the plain-language text"));
        assertTrue(fir, fir.contains("Purpose: immediate attention of flight crews; included in pre-flight briefings; "
                + "significant for flight operations"));
        assertTrue(fir, fir.contains("Scope: en route"));
        assertTrue(fir, fir.contains("Vertical limits: surface to unlimited"));
        assertTrue(fir, fir.contains("whole area"));
        String rwy = Decode.qualifier("CZWG/QMRLC/IV/NBO/A/000/999/4955N09714W005");
        assertTrue(rwy, rwy.contains("Subject (MR): runway\nCondition (LC): closed"));
        assertTrue(Decode.qualifier("CZWG/QZZZZ/IV/NBO/A/000/999/4955N09714W005").contains("not in the decoder's table"));
        assertNull(Decode.qualifier("garbage"));
    }

    @Test
    public void notamText() {
        assertEquals("Obstacle.", say(Decode.NOTAM, NOTAM_OBST, "OBST"));
        assertEquals("Light / lighting.", say(Decode.NOTAM, NOTAM_OBST, "LGT"));
        assertEquals("Unserviceable.", say(Decode.NOTAM, NOTAM_OBST, "U/S"));
        assertNull(say(Decode.NOTAM, NOTAM_OBST, "TOWER"));
        assertEquals("Latitude 49°54'22\" north.", say(Decode.NOTAM, NOTAM_OBST, "495422N"));
        assertEquals("Longitude 97°11'19\" west.", say(Decode.NOTAM, NOTAM_OBST, "0971119W"));
        assertEquals("Approximately.", say(Decode.NOTAM, NOTAM_OBST, "(APRX"));
        assertEquals("2 nautical miles.", say(Decode.NOTAM, NOTAM_OBST, "2NM"));
        assertEquals("Aerodrome.", say(Decode.NOTAM, NOTAM_OBST, "AD)"));
        assertEquals("155 ft.", say(Decode.NOTAM, NOTAM_OBST, "155FT"));
        assertEquals("Above ground level.", say(Decode.NOTAM, NOTAM_OBST, "AGL,"));
        assertEquals("Above mean sea level.", say(Decode.NOTAM, NOTAM_OBST, "AMSL.)"));
        assertEquals("Above.", say(Decode.NOTAM, NOTAM_FIR, "ABV"));
        assertEquals("Flight level 180: 18,000 ft on the standard pressure setting.", say(Decode.NOTAM, NOTAM_FIR, "FL180"));
        assertEquals("Available.", say(Decode.NOTAM, NOTAM_FIR, "AVBL)"));
        assertEquals("Runway.", say(Decode.NOTAM, NOTAM_RWY, "RWY"));
        assertEquals("Runway 07/25.", say(Decode.NOTAM, NOTAM_RWY, "07/25"));
        assertEquals("Closed.", say(Decode.NOTAM, NOTAM_RWY, "CLSD."));
        assertEquals("Instrument landing system.", say(Decode.NOTAM, NOTAM_RWY, "ILS"));
        assertEquals("Localizer / distance measuring equipment.", say(Decode.NOTAM, NOTAM_RWY, "LOC/DME"));
        assertEquals("Runway surface condition.", say(Decode.NOTAM, NOTAM_RWY, "RSC"));
        assertEquals("Runway 18/36.", say(Decode.NOTAM, NOTAM_RWY, "18/36"));
        assertTrue(say(Decode.NOTAM, NOTAM_RWY, "5/5/5").startsWith("Runway condition code for each third"));
        assertEquals("Percent.", say(Decode.NOTAM, NOTAM_RWY, "PCT"));
        assertNull("a phone number is not a date", say(Decode.NOTAM, NOTAM_RWY, "2045551234.)"));
        assertNull(say(Decode.NOTAM, NOTAM_RWY, "DRY."));
        String rsc = "(S0234/26 NOTAMR S0205/26\nQ) CZWG/QFAXX/IV/NBO/A/000/999/4955N09714W005\n"
                + "A) CYWG B) 2611251408 C) 2611252208\nE) RSC 13 5/5/6 50 PCT FROST. NO\nC.R.F.I. DUE TO HIGH "
                + "FRICTION VALUES. VALID NOV 25 1404.\nADDN NON-GRF/TALPA INFO:\nRMK: TWY ALPHA, 202611251358, FROST.)";
        assertEquals("Runway 13.", say(Decode.NOTAM, rsc, "13"));
        assertTrue(say(Decode.NOTAM, rsc, "5/5/6").startsWith("Runway condition code"));
        assertEquals("Canadian runway friction index.", say(Decode.NOTAM, rsc, "C.R.F.I."));
        assertEquals("November.", say(Decode.NOTAM, rsc, "NOV"));
        assertEquals("Additional.", say(Decode.NOTAM, rsc, "ADDN"));
        assertEquals("Remark.", say(Decode.NOTAM, rsc, "RMK:"));
        assertEquals("Taxiway.", say(Decode.NOTAM, rsc, "TWY"));
        assertEquals("25 Nov 2026 at 13:58 UTC.", say(Decode.NOTAM, rsc, "202611251358,"));
        assertNull(say(Decode.NOTAM, rsc, "VALID"));
        assertNull(say(Decode.NOTAM, rsc, "NO"));
    }

    @Test
    public void wordRangesAndOddInput() {
        int[][] r = Decode.wordRanges("TAF CYWG\n  FM251500 19012KT ");
        assertEquals(4, r.length);
        assertEquals(0, r[0][0]);
        assertEquals(3, r[0][1]);
        assertEquals(11, r[2][0]);
        assertEquals(19, r[2][1]);
        assertEquals(0, Decode.wordRanges("   ").length);
        assertNull(Decode.decode(Decode.METAR, words(WG_FOG), 99));
        assertNull(Decode.decode(Decode.METAR, null, 0));
        assertNull(Decode.decode(7, words(WG_FOG), 0));
        // every word of every sample decodes without throwing
        for (String s : new String[]{WG_FOG, WG_SPECI, WG_DRIZZLE, WG_LAYERS, GFK, NOTAM_OBST, NOTAM_FIR, NOTAM_RWY}) {
            String[] w = words(s);
            for (int kind = 0; kind < 3; kind++) {
                for (int i = 0; i < w.length; i++) {
                    Decode.Hit h = Decode.decode(kind, w, i);
                    if (h != null) {
                        assertNotNull(h.text);
                        assertTrue(h.from <= i && i <= h.to && h.to < w.length);
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------ SIGMET, AIRMET, PIREP

    private static String area(String text, String word) {
        String[] w = text.split("\\s+");
        for (int i = 0; i < w.length; i++) {
            if (w[i].equals(word)) {
                Decode.Hit h = Decode.decode(Decode.AREA, w, i);
                return h == null ? null : h.text;
            }
        }
        throw new AssertionError("no word " + word);
    }

    @Test
    public void pilotReportFieldsAreExplained() {
        String p = "UACN10 CYXU 032133 YZ UA /OV CYXU 090010 /TM 2120 /FL080 /TP PA31 /SK 020BKN040 110OVC"
                + " /TA -12 /WV 030045 /TB MDT CAT 060-080 /IC LGT RIME 020-040 /RM NIL TURB CYYZ-CYHM";
        assertEquals("Routine pilot report.", area(p, "UA"));
        assertTrue(area(p, "/OV").startsWith("Where"));
        assertEquals("Bearing 090\u00b0 and 10 nautical miles from the place named before.", area(p, "090010"));
        assertEquals("Observed at 21:20 UTC.", area(p, "2120"));
        assertEquals("Altitude of the aircraft: 8,000 ft.", area(p, "/FL080"));
        assertEquals("Aircraft type: PA31.", area(p, "PA31"));
        assertEquals("Broken cloud, base 2,000 ft, top 4,000 ft.", area(p, "020BKN040"));
        assertEquals("Overcast, base 11,000 ft.", area(p, "110OVC"));
        assertTrue(area(p, "-12").contains("12"));
        assertEquals("Wind from 030\u00b0 at 45 knots.", area(p, "030045"));
        assertEquals("Moderate.", area(p, "MDT"));
        assertEquals("Between 6,000 ft and 8,000 ft.", area(p, "060-080"));
        assertEquals("Rime ice: rough, milky, brittle.", area(p, "RIME"));
        assertEquals("Turbulence.", area(p, "TURB"));
    }

    @Test
    public void sigmetWordsAreExplained() {
        String s = "WSCN23 CWAO 281726 CZWG SIGMET B2 VALID 281725/282125 CWEG- CZWG WINNIPEG FIR SEV TURB FCST"
                + " WTN 45 NM OF LINE /N4930 W09830/25 N YWG - /N5210 W10040 FL280/380 QS NC";
        assertEquals("Applies from the 28th at 17:25 until the 28th at 21:25 UTC.", area(s, "281725/282125"));
        assertEquals("Severe.", area(s, "SEV"));
        assertEquals("Within.", area(s, "WTN"));
        assertEquals("Latitude 49\u00b030' north.", area(s, "/N4930"));
        assertEquals("Longitude 98\u00b030' west.", area(s, "W09830/25"));
        assertTrue(area(s, "FL280/380").contains("28,000 ft to 38,000 ft"));
        assertEquals("Quasi-stationary: hardly moving.", area(s, "QS"));
        assertEquals("No change in intensity.", area(s, "NC"));
        String us = "CONVECTIVE SIGMET 45C VALID UNTIL 1955Z MN ND FROM 40NNW INL-30E INL AREA SEV TS MOV FROM 26025KT."
                + " TOPS TO FL380.";
        assertEquals("19:55 UTC.", area(us, "1955Z"));
        assertEquals("From 260\u00b0 at 25 knots.", area(us, "26025KT."));
        assertEquals("Thunderstorms.", area(us, "TS"));
        assertTrue(area(us, "FL380.").contains("38,000 ft"));
    }

    /** Splits a report the way the screen does and explains the word that reads {@code word}. */
    private static String areaSplit(String text, String word) {
        int[][] ranges = Decode.areaRanges(text);
        String[] w = new String[ranges.length];
        for (int i = 0; i < w.length; i++) {
            w[i] = text.substring(ranges[i][0], ranges[i][1]);
        }
        for (int i = 0; i < w.length; i++) {
            if (w[i].equals(word)) {
                Decode.Hit h = Decode.decode(Decode.AREA, w, i);
                return h == null ? null : h.text;
            }
        }
        throw new AssertionError("no word " + word + " in " + java.util.Arrays.toString(w));
    }

    @Test
    public void usPilotReportsRunTheirFieldsTogether() {
        String p = "TVF UA /OV TVF/TM 2031/FL030/TP E145/SK BASE037-TOP070/TA M08/IC\nLGT-MOD CLR";
        int[][] ranges = Decode.areaRanges(p);
        StringBuilder words = new StringBuilder();
        for (int[] r : ranges) {
            words.append(p, r[0], r[1]).append('|');
        }
        assertEquals("TVF|UA|/OV|TVF|/TM|2031|/FL030|/TP|E145|/SK|BASE037-TOP070|/TA|M08|/IC|LGT-MOD|CLR|", words.toString());
        assertEquals("The station or office that passed the report on.", area("TVF UA /OV TVF", "TVF"));
        assertEquals("Over this place.", area("FAR UA /OV TVF", "TVF"));
        assertEquals("Observed at 20:31 UTC.", areaSplit(p, "2031"));
        assertEquals("Altitude of the aircraft: 3,000 ft.", areaSplit(p, "/FL030"));
        assertEquals("Aircraft type: E145.", areaSplit(p, "E145"));
        assertEquals("Cloud base 3,700 ft, top 7,000 ft.", areaSplit(p, "BASE037-TOP070"));
        assertTrue(areaSplit(p, "M08").contains("8"));
        assertEquals("Light to moderate.", areaSplit(p, "LGT-MOD"));
        assertEquals("Clear ice: smooth and glassy.", areaSplit(p, "CLR"));

        String q = "FAR UA /OV KFAR290010/TM 1837/FLUNKN/TP C208/SK OVC035-TOP045/WX FV03SM -SN/TB NEG/RM DURC";
        assertEquals("Bearing 290\u00b0 and 10 nautical miles from KFAR.", areaSplit(q, "KFAR290010"));
        assertEquals("Altitude of the aircraft: not given.", areaSplit(q, "/FLUNKN"));
        assertEquals("Overcast, base 3,500 ft, top 4,500 ft.", areaSplit(q, "OVC035-TOP045"));
        assertEquals("Flight visibility 3 statute miles.", areaSplit(q, "FV03SM"));
        assertTrue(areaSplit(q, "-SN").toLowerCase().contains("snow"));
        assertEquals("None met.", areaSplit(q, "NEG"));
        assertEquals("During the climb.", areaSplit(q, "DURC"));
        // the Canadian layout, with spaces, reads as before
        String c = "UACN10 CYXU 032133 YZ UA /OV CYXU 090010 /TM 2120 /FL080 /TP PA31 /SK 020BKN040 110OVC /TA -12";
        assertEquals("Broken cloud, base 2,000 ft, top 4,000 ft.", areaSplit(c, "020BKN040"));
        assertEquals("Overcast, base 11,000 ft.", areaSplit(c, "110OVC"));
        assertEquals("Altitude of the aircraft: 8,000 ft.", areaSplit(c, "/FL080"));
        // a SIGMET's slashes are left alone
        assertEquals(1, Decode.areaRanges("FL280/380").length);
        assertEquals(1, Decode.areaRanges("281725/282125").length);
        assertEquals(1, Decode.areaRanges("W09830/25").length);
    }

    // ------------------------------------------------------------ ATIS

    private static String atis(String text, String word) {
        int[][] whole = Decode.wordRanges(text);
        int[][] shown = Decode.atisRanges(text);
        assertEquals(whole.length, shown.length);
        String[] words = new String[whole.length];
        int at = -1;
        for (int i = 0; i < whole.length; i++) {
            words[i] = text.substring(whole[i][0], whole[i][1]);
            if (at < 0 && text.substring(shown[i][0], shown[i][1]).equals(word)) {
                at = i;
            }
        }
        assertTrue("word not found: " + word, at >= 0);
        Decode.Hit h = Decode.decode(Decode.ATIS, words, at);
        return h == null ? null : h.text;
    }

    @Test
    public void atisTextIsExplainedWordByWord() {
        String msp = "MSP ARR INFO M 2353Z. 29008KT 10SM SCT041 M01/M07 A3011 (THREE ZERO ONE ONE) RMK AO2 SLP208 "
                + "T10061067. SIMUL DEPENDENT, ILS RWY 30L APCH IN USE, ILS RWY 30R APCH IN USE. NOTICE TO AIRMEN. "
                + "RWYS 4, 22 CLSD. BA ADZYS IN EFCT. CTN, BIRDS NEAR MSP. ALL ACFT CTC METERING ON 133.57 WHEN READY. "
                + "...ADVS YOU HAVE INFO M.";
        assertEquals("The airport this recording is for.", atis(msp, "MSP"));
        assertTrue(atis(msp, "ARR").startsWith("Arrival"));
        assertTrue(atis(msp, "INFO").startsWith("Information: the letter"));
        assertTrue(atis(msp, "M").startsWith("Information Mike."));
        assertEquals("Weather observed at 23:53 UTC.", atis(msp, "2353Z"));
        // the weather sentence reads as a METAR does
        assertEquals("Wind from 290\u00b0 true at 8 kt.", atis(msp, "29008KT"));
        assertEquals("Visibility 10 statute miles.", atis(msp, "10SM"));
        assertTrue(atis(msp, "SCT041").contains("4,100 ft"));
        assertEquals("Temperature \u22121 \u00b0C, dew point \u22127 \u00b0C.", atis(msp, "M01/M07"));
        assertEquals("Altimeter setting 30.11 inches of mercury.", atis(msp, "A3011"));
        assertEquals("The number before it as it is said aloud: 3011.", atis(msp, "THREE"));
        assertTrue("remarks are remarks", atis(msp, "SLP208").contains("1020.8"));
        // and the rest as clipped English
        assertTrue(atis(msp, "SIMUL").startsWith("Simultaneous"));
        assertTrue(atis(msp, "ILS").startsWith("Instrument landing system"));
        assertEquals("Runway 30 left.", atis(msp, "30L"));
        assertEquals("Runway 22.", atis(msp, "22"));
        assertEquals("Runways.", atis(msp, "RWYS"));
        assertEquals("Braking action.", atis(msp, "BA"));
        assertEquals("Advisories.", atis(msp, "ADZYS"));
        assertEquals("Caution.", atis(msp, "CTN"));
        assertEquals("Radio frequency 133.57 MHz.", atis(msp, "133.57"));
        assertTrue(atis(msp, "ADVS").startsWith("Advise"));
        assertNotNull("words a NOTAM also uses", atis(msp, "CLSD"));
        assertNotNull(atis(msp, "ACFT"));
        assertNotNull(atis(msp, "APCH"));

        String jfk = "JFK ATIS INFO K 2351Z. 24014KT 10SM FEW041 FEW250 04/M02 A3018 (THREE ZERO ONE EIGHT). "
                + "APPROACH IN USE ILS RY 22L, ILS RY 22R. DEPG RY 22R. READBACK ALL RWY ASSIGNMENTS. ...ADVS YOU HAVE INFO K.";
        assertTrue(atis(jfk, "ATIS").startsWith("Automatic terminal information service"));
        assertTrue(atis(jfk, "K").startsWith("Information Kilo."));
        assertEquals("Wind from 240\u00b0 true at 14 kt.", atis(jfk, "24014KT"));
        assertEquals("Altimeter setting 30.18 inches of mercury.", atis(jfk, "A3018"));
        assertEquals("Runway 22 left.", atis(jfk, "22L"));
        assertEquals("Departing.", atis(jfk, "DEPG"));
        assertEquals("Runway.", atis(jfk, "RY"));
        // the brackets and full stops are not part of the words that are shown
        int[][] shown = Decode.atisRanges("A3018 (THREE ZERO ONE EIGHT). ...ADVS YOU.");
        String t = "A3018 (THREE ZERO ONE EIGHT). ...ADVS YOU.";
        assertEquals("THREE", t.substring(shown[1][0], shown[1][1]));
        assertEquals("EIGHT", t.substring(shown[4][0], shown[4][1]));
        assertEquals("ADVS", t.substring(shown[5][0], shown[5][1]));
        assertEquals("YOU", t.substring(shown[6][0], shown[6][1]));
    }

    @Test
    public void atisAnswersAreReadAndOddOnesAreNotAProblem() throws Exception {
        assertEquals(0, Atis.parse("{\"error\":\"No results found\"}").size());
        assertEquals(0, Atis.parse("").size());
        assertEquals(0, Atis.parse("[]").size());
        assertEquals(0, Atis.parse("[{\"airport\":\"KJFK\",\"datis\":\"  \"}]").size());
        assertEquals(1, Atis.parse("[{\"airport\":\"KJFK\",\"type\":\"combined\",\"code\":\"K\",\"datis\":\"JFK ATIS INFO K 2351Z.\\n 24014KT\"}]").size());
        assertEquals("line breaks become spaces", "JFK ATIS INFO K 2351Z. 24014KT",
                Atis.parse("[{\"airport\":\"KJFK\",\"type\":\"combined\",\"code\":\"K\",\"datis\":\"JFK ATIS INFO K 2351Z.\\n 24014KT\"}]").get(0).text);
        assertEquals("INFORMATION KILO", new Atis.Item("combined", "K", "x", 0).title());
        assertEquals("INFORMATION", new Atis.Item("combined", "", "x", 0).title());
        try {
            Atis.parse("<html>Bad gateway</html>");
            fail("an error page is not an ATIS");
        } catch (Feeds.FeedException expected) {
            // as it should be
        }
        assertTrue(Atis.covered("KMSP", "US"));
        assertTrue(Atis.covered("PANC", "US"));
        assertTrue(Atis.covered("TJSJ", "PR"));
        assertTrue(!Atis.covered("CYWG", "CA"));
        assertTrue("a small strip with a code of letters and digits", !Atis.covered("K1D7", "US"));
        assertTrue(!Atis.covered("CKK7", "CA"));
        assertEquals("X-RAY", Atis.letterName("x"));
    }
}
