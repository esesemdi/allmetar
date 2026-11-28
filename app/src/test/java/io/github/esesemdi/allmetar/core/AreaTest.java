package io.github.esesemdi.allmetar.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.Test;

/** Parsing of the area products, on answers as received on 28 Nov 2026 around 18:10Z. */
public class AreaTest {
    private static final String UPPER_WINDS =
            "{\"meta\":{\"now\":\"2026-11-28T18:10:28.218\",\"count\":{\"upperwind\":3},\"messages\":[]},\"data\""
            + ":[{\"type\":\"upperwind\",\"pk\":\"416503064\",\"location\":\"YWG\",\"startValidity\":\"2026-11-28T1"
            + "4:00:00\",\"endValidity\":\"2026-11-28T20:59:59\",\"text\":\"[\\\"FBCN31\\\", \\\"CWAO\\\", \\\"2026"
            + "-11-28T15:20:00+00:00\\\", \\\"2026-11-28T12:00:00+00:00\\\", \\\"2026-11-28T18:00:00+00:00\\\", \\\""
            + "2026-11-28T14:00:00+00:00\\\", \\\"2026-11-28T21:00:00+00:00\\\", null, null, null, null, [[18000,32"
            + "0,24,-29,0],[12000,320,26,-16,0],[3000,310,29,null,0],[9000,320,26,-10,0],[6000,310,24,-9,0]]]\",\"h"
            + "asError\":false,\"position\":{\"pointReference\":\"CYWG\",\"radialDistance\":0}},{\"type\":\"upperwi"
            + "nd\",\"pk\":\"416503114\",\"location\":\"YWG\",\"startValidity\":\"2026-11-28T21:00:00\",\"endValidi"
            + "ty\":\"2026-11-29T05:59:59\",\"text\":\"[\\\"FBCN33\\\", \\\"CWAO\\\", \\\"2026-11-28T15:30:00+00:00"
            + "\\\", \\\"2026-11-28T12:00:00+00:00\\\", \\\"2026-11-29T00:00:00+00:00\\\", \\\"2026-11-28T21:00:00+"
            + "00:00\\\", \\\"2026-11-29T06:00:00+00:00\\\", null, null, null, null, [[9000,330,38,-10,0],[3000,320"
            + ",32,null,0],[6000,330,34,-8,0],[12000,330,36,-16,0],[18000,320,36,-30,0]]]\",\"hasError\":false,\"po"
            + "sition\":{\"pointReference\":\"CYWG\",\"radialDistance\":0}},{\"type\":\"upperwind\",\"pk\":\"416503"
            + "297\",\"location\":\"YWG\",\"startValidity\":\"2026-11-29T06:00:00\",\"endValidity\":\"2026-11-29T18"
            + ":00:00\",\"text\":\"[\\\"FBCN35\\\", \\\"CWAO\\\", \\\"2026-11-28T15:30:00+00:00\\\", \\\"2026-11-28"
            + "T12:00:00+00:00\\\", \\\"2026-11-29T12:00:00+00:00\\\", \\\"2026-11-29T06:00:00+00:00\\\", \\\"2026-"
            + "11-29T18:00:00+00:00\\\", null, null, null, null, [[18000,310,44,-32,0],[3000,320,26,null,0],[6000,3"
            + "20,19,-13,0],[9000,320,32,-11,0],[12000,320,37,-17,0]]]\",\"hasError\":false,\"position\":{\"pointRe"
            + "ference\":\"CYWG\",\"radialDistance\":0}}]}";

    private static final String CFPS_PIREPS =
            "{\"meta\":{\"now\":\"2026-11-28T18:19:38.384\",\"count\":{\"pirep\":110},\"messages\":[]},\"data\":["
            + "{\"type\":\"pirep\",\"pk\":\"46220992\",\"location\":\"JNU\",\"startValidity\":\"2026-11-28T17:26:00"
            + "\",\"endValidity\":null,\"text\":\"JNU UA /OV JNU /TM 1726 /FL011 /TP C25C /RM DURD RWY08 JNU BASES\\"
            + "n    AND AIS 1,150FT WITH \\\"GOOD VIS\\\". (AKFSS=\",\"hasError\":false,\"position\":{\"pointRefere"
            + "nce\":\"CZEG\",\"radialDistance\":1940737}},{\"type\":\"pirep\",\"pk\":\"46220985\",\"location\":\"J"
            + "NU\",\"startValidity\":\"2026-11-28T17:26:00\",\"endValidity\":null,\"text\":\"JNU UA /OV JNU /TM 17"
            + "26 /FL011 /TP C25C /RM DURD RWY08 JNU BASES\\nAND AIS 1,150FT WITH \\\"GOOD VIS\\\". (AKFSS)=\",\"ha"
            + "sError\":false,\"position\":{\"pointReference\":\"CZEG\",\"radialDistance\":1940737}},{\"type\":\"pi"
            + "rep\",\"pk\":\"46220924\",\"location\":\"KTN310080-KTN300020\",\"startValidity\":\"2026-11-28T17:19:"
            + "00\",\"endValidity\":null,\"text\":\"KTN UA /OV KTN310080-KTN300020 /TM 1719 /FL190 /TP B737 /SK\\nO"
            + "VC180-TOP190/BKN030-TOP050 /TA M24 /WV 24722KT /TB NEG /IC NEG\\n/RM DURD RWY11 TA M24 F190 TA M03 0"
            + "50 (AKFSS)=\",\"hasError\":false,\"position\":{\"pointReference\":\"CZEG\",\"radialDistance\":208753"
            + "5}}]}";

    private static final String AWC_SIGMET =
            "[{\"icaoId\":\"KKCI\",\"alphaChar\":\"M\",\"seriesId\":\"ROMEO 7\",\"receiptTime\":\"2026-11-28T15:2"
            + "1:34.183Z\",\"creationTime\":\"2026-11-28T15:21:00.000Z\",\"validTimeFrom\":1795879260,\"validTimeTo"
            + "\":1795893600,\"airSigmetType\":\"SIGMET\",\"hazard\":\"TURB\",\"altitudeHi1\":null,\"altitudeHi2\":"
            + "37000,\"altitudeLow1\":24000,\"altitudeLow2\":null,\"movementDir\":180,\"movementSpd\":0,\"rawAirSig"
            + "met\":\"WSUS04 KKCI 281521\\nDFWR WS 281521\\nSIGMET ROMEO 7 VALID UNTIL 281920\\nTX LA MS AL FL AND"
            + " CSTL WTRS\\nFROM 50SW VUZ TO 60SE SJI TO 20N BRO TO 70SSE LRD TO 60NNW LRD TO\\n50SW VUZ\\nOCNL SEV"
            + " TURB BTN FL240 AND FL370. DUE TO WNDSHR ASSOCD WITH\\nJTST. RPTD BY ACFT. CONDS CONTG BYD 1920Z.\\n"
            + "....\",\"postProcessFlag\":0,\"severity\":5,\"coords\":[{\"lon\":-87.602,\"lat\":33.08},{\"lon\":-87"
            + ".545,\"lat\":30.022},{\"lon\":-97.38,\"lat\":26.253},{\"lon\":-98.912,\"lat\":26.407},{\"lon\":-99.8"
            + "63,\"lat\":28.398},{\"lon\":-87.602,\"lat\":33.08}]}]";

    private static final String AWC_GAIRMET =
            "[{\"tag\":\"6C\",\"forecastHour\":3,\"validTime\":\"2026-11-28T18:00:00.000Z\",\"hazard\":\"ICE\",\""
            + "geometryType\":\"AREA\",\"latlonpairs\":13,\"frequency\":null,\"severity\":\"MOD\",\"due_to\":\"ICE\""
            + ",\"status\":\"NEW\",\"top\":\"270\",\"base\":\"FZL\",\"fzltop\":\"140\",\"fzlbase\":\"120\",\"level\""
            + ":null,\"receiptTime\":1795889023,\"issueTime\":1795888980,\"expireTime\":1795899600,\"product\":\"ZU"
            + "LU\",\"geom\":\"AREA\",\"coords\":[{\"lat\":\"30.18\",\"lon\":\"-78.76\"},{\"lat\":\"29.87\",\"lon\""
            + ":\"-77.73\"},{\"lat\":\"29.32\",\"lon\":\"-77.65\"},{\"lat\":\"28.78\",\"lon\":\"-78.39\"},{\"lat\":"
            + "\"28.31\",\"lon\":\"-80.04\"},{\"lat\":\"27.69\",\"lon\":\"-82.16\"},{\"lat\":\"27.30\",\"lon\":\"-8"
            + "3.98\"},{\"lat\":\"27.30\",\"lon\":\"-85.24\"},{\"lat\":\"28.16\",\"lon\":\"-85.68\"},{\"lat\":\"28."
            + "97\",\"lon\":\"-85.10\"},{\"lat\":\"29.79\",\"lon\":\"-83.56\"},{\"lat\":\"30.15\",\"lon\":\"-80.75\""
            + "},{\"lat\":\"30.18\",\"lon\":\"-78.76\"}]},{\"tag\":\"1C\",\"forecastHour\":3,\"validTime\":\"2026-1"
            + "1-28T18:00:00.000Z\",\"hazard\":\"ICE\",\"geometryType\":\"AREA\",\"latlonpairs\":14,\"frequency\":n"
            + "ull,\"severity\":\"MOD\",\"due_to\":\"ICE\",\"status\":\"NRML\",\"top\":\"140\",\"base\":\"FZL\",\"f"
            + "zltop\":\"040\",\"fzlbase\":\"010\",\"level\":null,\"receiptTime\":1795889023,\"issueTime\":17958889"
            + "80,\"expireTime\":1795899600,\"product\":\"ZULU\",\"geom\":\"AREA\",\"coords\":[{\"lat\":\"47.42\",\""
            + "lon\":\"-69.09\"},{\"lat\":\"47.16\",\"lon\":\"-67.70\"},{\"lat\":\"45.79\",\"lon\":\"-67.84\"},{\"l"
            + "at\":\"44.69\",\"lon\":\"-68.32\"},{\"lat\":\"43.07\",\"lon\":\"-70.55\"},{\"lat\":\"41.97\",\"lon\""
            + ":\"-72.80\"},{\"lat\":\"40.92\",\"lon\":\"-74.86\"},{\"lat\":\"41.18\",\"lon\":\"-76.36\"},{\"lat\":"
            + "\"42.32\",\"lon\":\"-77.25\"},{\"lat\":\"43.74\",\"lon\":\"-78.35\"},{\"lat\":\"43.80\",\"lon\":\"-7"
            + "6.92\"},{\"lat\":\"44.96\",\"lon\":\"-74.88\"},{\"lat\":\"45.31\",\"lon\":\"-71.25\"},{\"lat\":\"47."
            + "42\",\"lon\":\"-69.09\"}]},{\"tag\":\"1C\",\"forecastHour\":3,\"validTime\":\"2026-11-28T18:00:00.00"
            + "0Z\",\"hazard\":\"FZLVL\",\"geometryType\":\"AREA\",\"latlonpairs\":19,\"frequency\":null,\"severity"
            + "\":null,\"due_to\":null,\"status\":\"NRML\",\"top\":null,\"base\":null,\"fzltop\":null,\"fzlbase\":n"
            + "ull,\"level\":\"SFC\",\"receiptTime\":1795889023,\"issueTime\":1795888980,\"expireTime\":1795899600,"
            + "\"product\":\"ZULU\",\"geom\":\"LINE\",\"coords\":[{\"lat\":\"49.41\",\"lon\":\"-70.17\"},{\"lat\":\""
            + "49.12\",\"lon\":\"-70.58\"},{\"lat\":\"49.07\",\"lon\":\"-70.61\"},{\"lat\":\"48.80\",\"lon\":\"-70."
            + "72\"},{\"lat\":\"48.47\",\"lon\":\"-70.81\"},{\"lat\":\"48.16\",\"lon\":\"-71.04\"},{\"lat\":\"47.84"
            + "\",\"lon\":\"-71.20\"},{\"lat\":\"47.67\",\"lon\":\"-70.99\"},{\"lat\":\"47.55\",\"lon\":\"-70.51\"}"
            + ",{\"lat\":\"47.70\",\"lon\":\"-70.00\"},{\"lat\":\"47.75\",\"lon\":\"-69.95\"},{\"lat\":\"48.00\",\""
            + "lon\":\"-69.76\"},{\"lat\":\"48.32\",\"lon\":\"-69.58\"},{\"lat\":\"48.64\",\"lon\":\"-69.40\"},{\"l"
            + "at\":\"48.96\",\"lon\":\"-69.24\"},{\"lat\":\"49.28\",\"lon\":\"-69.16\"},{\"lat\":\"49.58\",\"lon\""
            + ":\"-69.43\"},{\"lat\":\"49.52\",\"lon\":\"-69.97\"},{\"lat\":\"49.41\",\"lon\":\"-70.17\"}]}]";

    private static final String AWC_PIREPS =
            "[{\"receiptTime\":\"2026-11-28T17:50:05.635Z\",\"obsTime\":1795887720,\"qcField\":0,\"icaoId\":\"\","
            + "\"acType\":\"A21N\",\"lat\":44.3998,\"lon\":-91.5272,\"fltLvl\":340,\"fltLvlType\":\"OTHER\",\"cloud"
            + "s\":null,\"visib\":null,\"wxString\":\"\",\"temp\":null,\"wdir\":null,\"wspd\":null,\"icgBas1\":null"
            + ",\"icgTop1\":null,\"icgInt1\":\"\",\"icgType1\":\"\",\"icgBas2\":null,\"icgTop2\":null,\"icgInt2\":\""
            + "\",\"icgType2\":\"\",\"tbBas1\":null,\"tbTop1\":null,\"tbInt1\":\"NEG\",\"tbType1\":\"\",\"tbFreq1\""
            + ":\"\",\"tbBas2\":null,\"tbTop2\":null,\"tbInt2\":\"\",\"tbType2\":\"\",\"tbFreq2\":\"\",\"vertGust\""
            + ":null,\"brkAction\":\"\",\"pirepType\":\"PIREP\",\"rawOb\":\"EAU UA /OV EAU180030/TM 1742/FL340/TP A"
            + "21N/TB NEG\"},{\"receiptTime\":\"2026-11-28T17:50:05.519Z\",\"obsTime\":1795887660,\"qcField\":0,\"i"
            + "caoId\":\"\",\"acType\":\"E75L\",\"lat\":44.2507,\"lon\":-90.8553,\"fltLvl\":280,\"fltLvlType\":\"OT"
            + "HER\",\"clouds\":null,\"visib\":null,\"wxString\":\"\",\"temp\":null,\"wdir\":null,\"wspd\":null,\"i"
            + "cgBas1\":null,\"icgTop1\":null,\"icgInt1\":\"\",\"icgType1\":\"\",\"icgBas2\":null,\"icgTop2\":null,"
            + "\"icgInt2\":\"\",\"icgType2\":\"\",\"tbBas1\":280,\"tbTop1\":null,\"tbInt1\":\"NEG\",\"tbType1\":\"\""
            + ",\"tbFreq1\":\"\",\"tbBas2\":null,\"tbTop2\":null,\"tbInt2\":\"\",\"tbType2\":\"\",\"tbFreq2\":\"\","
            + "\"vertGust\":null,\"brkAction\":\"\",\"pirepType\":\"PIREP\",\"rawOb\":\"BCK UA /OV BCK/TM 1741/FL28"
            + "0/TP E75L/TB NEG 280\"},{\"receiptTime\":\"2026-11-28T17:05:04.116Z\",\"obsTime\":1795884840,\"qcFie"
            + "ld\":0,\"icaoId\":\"\",\"acType\":\"CRJ7\",\"lat\":44.8977,\"lon\":-91.4785,\"fltLvl\":270,\"fltLvlT"
            + "ype\":\"OTHER\",\"clouds\":null,\"visib\":null,\"wxString\":\"\",\"temp\":null,\"wdir\":null,\"wspd\""
            + ":null,\"icgBas1\":null,\"icgTop1\":null,\"icgInt1\":\"\",\"icgType1\":\"\",\"icgBas2\":null,\"icgTop"
            + "2\":null,\"icgInt2\":\"\",\"icgType2\":\"\",\"tbBas1\":null,\"tbTop1\":null,\"tbInt1\":\"LGT\",\"tbT"
            + "ype1\":\"\",\"tbFreq1\":\"CONT\",\"tbBas2\":null,\"tbTop2\":null,\"tbInt2\":\"\",\"tbType2\":\"\",\""
            + "tbFreq2\":\"\",\"vertGust\":null,\"brkAction\":\"\",\"pirepType\":\"PIREP\",\"rawOb\":\"EAU UA /OV E"
            + "AU/TM 1654/FL270/TP CRJ7/TB CONS LGT\"}]";

    private static final String METARS_AROUND =
            "[{\"icaoId\":\"CYWG\",\"visib\":15,\"rawOb\":\"METAR CYWG 281800Z 31023G29KT 15SM -SN SCT022 OVC051 "
            + "M01/M04 A2952 RMK SC3SC5 SLP008\",\"lat\":49.916,\"lon\":-97.249},{\"icaoId\":\"CXWN\",\"rawOb\":\"M"
            + "ETAR CXWN 281800Z AUTO 30006G17KT M00/M05 RMK AO1 PK WND 27017/1759 SLP003 T10031052 51022\",\"lat\""
            + ":49.889,\"lon\":-97.13},{\"icaoId\":\"CXMD\",\"rawOb\":\"METAR CXMD 281800Z AUTO 31013G19KT 02/M02 R"
            + "MK AO1 PK WND 31019/1702 SLP014 T00211015 51021\",\"lat\":49.188,\"lon\":-98.084},{\"icaoId\":\"CXGH"
            + "\",\"rawOb\":\"METAR CXGH 281800Z AUTO 31012KT M02/M05 RMK AO1 PK WND 31017/1747 SLP999 T10171052 51"
            + "018\",\"lat\":50.631,\"lon\":-96.984},{\"icaoId\":\"CWII\",\"rawOb\":\"METAR CWII 281800Z AUTO 30023"
            + "KT M01/M05 RMK AO1 PK WND 31027/1745 SLP993 T10141046 51018\",\"lat\":50.695,\"lon\":-96.562},{\"ica"
            + "oId\":\"CWNK\",\"rawOb\":\"METAR CWNK 281800Z AUTO 33008KT M00/M02 RMK AO1 SLP018 T10031017 52022\","
            + "\"lat\":49.498,\"lon\":-98.03},{\"icaoId\":\"KRRT\",\"visib\":9,\"rawOb\":\"METAR KRRT 281755Z AUTO "
            + "29009KT 9SM OVC018 02/M02 A2945 RMK AO2 UPB1744E1750 CIG 017V021 P0000 60000 T00201020 10022 20012 5"
            + "1007\",\"lat\":48.9318,\"lon\":-95.3405},{\"icaoId\":\"K96D\",\"visib\":\"10+\",\"rawOb\":\"METAR K9"
            + "6D 281755Z AUTO 30015G24KT 10SM BKN027 BKN035 OVC050 03/M02 A2955 RMK AO2\",\"lat\":48.9402,\"lon\":"
            + "-97.9053}]";

    /** 2026-11-28T18:10:00Z */
    private static final long NOW = 1795889400L;

    @Test
    public void requests() {
        assertEquals("https://plan.navcanada.ca/weather/api/alpha/?site=CYWG&radius=100&alpha=sigmet&alpha=airmet&alpha=pirep",
                Area.cfpsUrl("CYWG"));
        assertEquals("https://plan.navcanada.ca/weather/api/alpha/?site=CKK7&site=CYWG&alpha=upperwind",
                Area.cfpsWindsUrl(Arrays.asList("CKK7", "CYWG")));
        assertEquals("https://aviationweather.gov/api/data/pirep?id=KGFK&distance=100&age=3&format=json", Area.awcPirepUrl("KGFK"));
        assertEquals("https://aviationweather.gov/api/data/metar?bbox=48.29,-98.55,50.69,-94.85&format=json",
                Feeds.boxUrl("metar", 49.4939, -96.6989, 1.2));
    }

    @Test
    public void upperWinds() {
        Map<String, List<Area.Winds>> all = Area.parseCfpsWinds(UPPER_WINDS);
        assertEquals("[CYWG]", all.keySet().toString());
        List<Area.Winds> w = all.get("CYWG");
        assertEquals(3, w.size());
        assertEquals("earliest period first", 1795874400L, w.get(0).validFrom); // 28 14:00Z
        assertEquals(1795874400L + 7 * 3600 - 1, w.get(0).validTo);
        assertTrue(w.get(1).validFrom > w.get(0).validFrom);
        int[][] levels = w.get(0).levels;
        assertEquals("lowest level first", 3000, levels[0][0]);
        assertEquals(310, levels[0][1]);
        assertEquals(29, levels[0][2]);
        assertEquals("no temperature at 3,000 ft", Conditions.NO_TEMP, levels[0][3]);
        assertEquals(18000, levels[4][0]);
        assertEquals(-29, levels[4][3]);
        assertEquals(310.0, w.get(0).at(3000)[0], 0.01);
        assertEquals("between 3,000 (310/29) and 6,000 (310/24)", 26.5, w.get(0).at(4500)[1], 0.01);
        assertEquals("between 6,000 (310) and 9,000 (320)", 315.0, w.get(0).at(7500)[0], 0.01);
        assertEquals("below the lowest level: the lowest level", 29.0, w.get(0).at(1500)[1], 0.01);
        assertTrue(Area.parseCfpsWinds("{\"data\":[]}").isEmpty());
        assertTrue(Area.parseCfpsWinds("").isEmpty());
        // kept through storage
        Area.Winds back = Area.Winds.fromJson(w.get(0).toJson());
        assertEquals(w.get(0).validTo, back.validTo);
        assertEquals(Conditions.NO_TEMP, back.levels[0][3]);
        assertEquals(24, back.levels[1][2]);
    }

    @Test
    public void windsTurnTheShortWayThroughNorth() {
        Area.Winds w = new Area.Winds("X", 0, 0, new int[][]{{3000, 350, 10, 0}, {6000, 10, 20, 0}, {9000, -1, 0, 0}});
        assertEquals(0.0, w.at(4500)[0], 0.01);
        assertEquals(15.0, w.at(4500)[1], 0.01);
        assertEquals("light and variable levels are passed over", 10.0, w.at(9000)[0], 0.01);
        assertNull(new Area.Winds("X", 0, 0, new int[][]{{3000, -1, 0, 0}}).at(3000));
    }

    @Test
    public void canadianPilotReports() {
        List<Area.Item> items = Area.parseCfps(CFPS_PIREPS, NOW);
        assertEquals("the same report listed twice counts once", 2, items.size());
        assertEquals(Area.PIREP, items.get(0).kind);
        assertTrue("newest first", items.get(0).time >= items.get(1).time);
        Area.Item jnu = items.get(0).raw.startsWith("JNU") ? items.get(0) : items.get(1);
        assertEquals(1795886760L, jnu.time); // 17:26Z
        assertEquals(0, jnu.validTo);
        assertTrue(jnu.raw, jnu.raw.startsWith("JNU UA /OV JNU /TM 1726 /FL011 /TP C25C /RM DURD RWY08 JNU BASES\nAND AIS"));
        assertFalse("no end mark", jnu.raw.endsWith("="));
        assertEquals(NOW, jnu.lastSeen);
        assertTrue(Area.parseCfps("{\"meta\":{},\"data\":[{\"type\":\"notam\",\"text\":\"x\"}]}", NOW).isEmpty());
        assertTrue(Area.parseCfps("", NOW).isEmpty());
    }

    @Test
    public void americanProducts() {
        List<Area.Item> pireps = Area.parseAwcPireps(AWC_PIREPS, NOW);
        assertEquals(3, pireps.size());
        assertEquals("EAU UA /OV EAU180030/TM 1742/FL340/TP A21N/TB NEG", pireps.get(0).raw);
        assertEquals(1795887720L, pireps.get(0).time);

        // SIGMET ROMEO 7 lies over Texas, Louisiana and the Gulf coast
        List<Area.Item> houston = Area.parseAwcSigmets(AWC_SIGMET, 29.98, -95.34, NOW);
        assertEquals(1, houston.size());
        assertEquals(Area.SIGMET, houston.get(0).kind);
        assertTrue(houston.get(0).raw.contains("SIGMET ROMEO 7 VALID UNTIL 281920"));
        assertEquals(1795879260L, houston.get(0).time);
        assertEquals(1795893600L, houston.get(0).validTo);
        assertTrue("not over Grand Forks", Area.parseAwcSigmets(AWC_SIGMET, 47.95, -97.18, NOW).isEmpty());

        // the icing area sits off the Florida and Georgia coast
        List<Area.Item> offshore = Area.parseAwcGairmets(AWC_GAIRMET, 29.0, -81.0, NOW);
        assertEquals(1, offshore.size());
        assertEquals(Area.AIRMET, offshore.get(0).kind);
        assertEquals("G-AIRMET ZULU MOD ICE FZL-FL270 VALID 281800Z", offshore.get(0).raw);
        assertTrue(Area.parseAwcGairmets(AWC_GAIRMET, 47.95, -97.18, NOW).isEmpty());
        assertTrue("a snapshot for much later is left out", Area.parseAwcGairmets(AWC_GAIRMET, 29.0, -81.0, NOW - 12 * 3600).isEmpty());
        assertTrue(Area.parseAwcSigmets("", 0, 0, NOW).isEmpty());
        assertTrue(Area.parseAwcPireps("{\"status\":\"error\"}", NOW).isEmpty());
    }

    @Test
    public void nearestStation() throws Exception {
        // Steinbach (South): The Forks is nearer than Winnipeg airport but reports no visibility
        String[] n = Feeds.parseNearest(METARS_AROUND, 49.4939, -96.6989, "CKK7", 60);
        assertEquals("CYWG", n[0]);
        assertEquals("33 NM NW", n[1]);
        assertEquals("the location itself is never its own neighbour", "CXWN",
                Feeds.parseNearest(METARS_AROUND, 49.91, -97.24, "CYWG", 60)[0]);
        assertNull("nothing within 5 NM", Feeds.parseNearest(METARS_AROUND, 49.4939, -96.6989, "CKK7", 5));
        assertNull(Feeds.parseNearest("", 49.4939, -96.6989, "CKK7", 60));
        assertNull(Feeds.parseNearest("[]", 49.4939, -96.6989, "CKK7", 60));
    }

    @Test
    public void whatIsNoLongerListedBecomesHistory() {
        List<Area.Item> first = new ArrayList<>();
        first.add(new Area.Item(Area.PIREP, "P1", NOW - 600, 0, "UA ONE", NOW));
        first.add(new Area.Item(Area.SIGMET, "S1", NOW - 300, NOW + 3600, "SIGMET ONE", NOW));
        List<Area.Item> stored = Area.merge(new ArrayList<Area.Item>(), first, NOW, 7 * 86400);
        assertEquals("S1", stored.get(0).key);
        long later = NOW + 3600;
        List<Area.Item> second = new ArrayList<>();
        second.add(new Area.Item(Area.SIGMET, "S1", NOW - 300, NOW + 3600, "SIGMET ONE", later));
        stored = Area.merge(stored, second, later, 7 * 86400);
        assertEquals(2, stored.size());
        assertEquals(later, stored.get(0).lastSeen);
        assertEquals("P1", stored.get(1).key);
        assertEquals(NOW, stored.get(1).lastSeen);
        assertTrue(Area.merge(stored, new ArrayList<Area.Item>(), NOW + 8 * 86400, 7 * 86400).isEmpty());
        Area.Item back = Area.Item.fromJson(stored.get(0).toJson());
        assertEquals("SIGMET ONE", back.raw);
        assertEquals(NOW + 3600, back.validTo);
    }
}
