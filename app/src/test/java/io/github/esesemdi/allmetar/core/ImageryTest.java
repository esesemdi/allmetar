package io.github.esesemdi.allmetar.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.Test;

public class ImageryTest {
    /** NAV CANADA's answer for CYWG on 28 Nov 2026 at 14:57Z, as received. */
    private static final String CYWG =
            "{\"meta\":{\"now\":\"2026-11-28T14:57:19.661\",\"count\":{\"image\":4},\"messages\":[]},\"data\":[{\""
            + "type\":\"image\",\"pk\":\"474\",\"location\":\"GFA/CLDWX/GFACN32/\",\"startValidity\":\"2026-11-28T1"
            + "4:57:19.698\",\"endValidity\":null,\"text\":\"{\\\"product\\\": \\\"GFA\\\", \\\"sub_product\\\": \\\""
            + "CLDWX\\\", \\\"geography\\\": \\\"GFACN32\\\", \\\"sub_geography\\\": \\\"\\\", \\\"frame_lists\\\":"
            + " [{\\\"id\\\": 443373, \\\"sv\\\": \\\"2026-11-28T00:00:00\\\", \\\"ev\\\": \\\"2026-11-28T06:00:00\\\""
            + ", \\\"frames\\\": [{\\\"id\\\": 72795590, \\\"sv\\\": \\\"2026-11-28T00:00:00\\\", \\\"ev\\\": \\\"2"
            + "026-11-28T06:00:00\\\", \\\"images\\\": [{\\\"id\\\": 73494754, \\\"created\\\": \\\"2026-11-27T23:3"
            + "3:56.275\\\"}]}, {\\\"id\\\": 72795604, \\\"sv\\\": \\\"2026-11-28T06:00:00\\\", \\\"ev\\\": \\\"202"
            + "6-11-28T12:00:00\\\", \\\"images\\\": [{\\\"id\\\": 73494768, \\\"created\\\": \\\"2026-11-27T23:34:"
            + "03.198\\\"}]}, {\\\"id\\\": 72795618, \\\"sv\\\": \\\"2026-11-28T12:00:00\\\", \\\"ev\\\": \\\"2026-"
            + "11-28T18:00:00\\\", \\\"images\\\": [{\\\"id\\\": 73494782, \\\"created\\\": \\\"2026-11-27T23:34:09"
            + ".129\\\"}]}]}, {\\\"id\\\": 443433, \\\"sv\\\": \\\"2026-11-28T06:00:00\\\", \\\"ev\\\": \\\"2026-11"
            + "-28T12:00:00\\\", \\\"frames\\\": [{\\\"id\\\": 72803130, \\\"sv\\\": \\\"2026-11-28T06:00:00\\\", \\\""
            + "ev\\\": \\\"2026-11-28T12:00:00\\\", \\\"images\\\": [{\\\"id\\\": 73502375, \\\"created\\\": \\\"20"
            + "26-11-28T05:25:38.026\\\"}]}, {\\\"id\\\": 72803120, \\\"sv\\\": \\\"2026-11-28T12:00:00\\\", \\\"ev"
            + "\\\": \\\"2026-11-28T18:00:00\\\", \\\"images\\\": [{\\\"id\\\": 73502364, \\\"created\\\": \\\"2026"
            + "-11-28T05:25:36.248\\\"}]}, {\\\"id\\\": 72803146, \\\"sv\\\": \\\"2026-11-28T18:00:00\\\", \\\"ev\\\""
            + ": \\\"2026-11-29T00:00:00\\\", \\\"images\\\": [{\\\"id\\\": 73502391, \\\"created\\\": \\\"2026-11-"
            + "28T05:25:39.003\\\"}]}]}, {\\\"id\\\": 443469, \\\"sv\\\": \\\"2026-11-28T12:00:00\\\", \\\"ev\\\": "
            + "\\\"2026-11-28T18:00:00\\\", \\\"frames\\\": [{\\\"id\\\": 72810744, \\\"sv\\\": \\\"2026-11-28T12:0"
            + "0:00\\\", \\\"ev\\\": \\\"2026-11-28T18:00:00\\\", \\\"images\\\": [{\\\"id\\\": 73510073, \\\"creat"
            + "ed\\\": \\\"2026-11-28T11:33:01.449\\\"}]}, {\\\"id\\\": 72810750, \\\"sv\\\": \\\"2026-11-28T18:00:"
            + "00\\\", \\\"ev\\\": \\\"2026-11-29T00:00:00\\\", \\\"images\\\": [{\\\"id\\\": 73510078, \\\"created"
            + "\\\": \\\"2026-11-28T11:33:06.013\\\"}]}, {\\\"id\\\": 72810770, \\\"sv\\\": \\\"2026-11-29T00:00:00"
            + "\\\", \\\"ev\\\": \\\"2026-11-29T06:00:00\\\", \\\"images\\\": [{\\\"id\\\": 73510099, \\\"created\\\""
            + ": \\\"2026-11-28T11:33:11.053\\\"}]}]}]}\",\"hasError\":false,\"position\":{\"pointReference\":\"CYW"
            + "G\",\"radialDistance\":0}},{\"type\":\"image\",\"pk\":\"481\",\"location\":\"GFA/TURBC/GFACN32/\",\""
            + "startValidity\":\"2026-11-28T14:57:19.698\",\"endValidity\":null,\"text\":\"{\\\"product\\\": \\\"GF"
            + "A\\\", \\\"sub_product\\\": \\\"TURBC\\\", \\\"geography\\\": \\\"GFACN32\\\", \\\"sub_geography\\\""
            + ": \\\"\\\", \\\"frame_lists\\\": [{\\\"id\\\": 443377, \\\"sv\\\": \\\"2026-11-28T00:00:00\\\", \\\""
            + "ev\\\": \\\"2026-11-28T06:00:00\\\", \\\"frames\\\": [{\\\"id\\\": 72795594, \\\"sv\\\": \\\"2026-11"
            + "-28T00:00:00\\\", \\\"ev\\\": \\\"2026-11-28T06:00:00\\\", \\\"images\\\": [{\\\"id\\\": 73494758, \\\""
            + "created\\\": \\\"2026-11-27T23:33:58.544\\\"}]}, {\\\"id\\\": 72795609, \\\"sv\\\": \\\"2026-11-28T0"
            + "6:00:00\\\", \\\"ev\\\": \\\"2026-11-28T12:00:00\\\", \\\"images\\\": [{\\\"id\\\": 73494774, \\\"cr"
            + "eated\\\": \\\"2026-11-27T23:34:05.658\\\"}]}, {\\\"id\\\": 72795624, \\\"sv\\\": \\\"2026-11-28T12:"
            + "00:00\\\", \\\"ev\\\": \\\"2026-11-28T18:00:00\\\", \\\"images\\\": [{\\\"id\\\": 73494788, \\\"crea"
            + "ted\\\": \\\"2026-11-27T23:34:11.553\\\"}]}]}, {\\\"id\\\": 443435, \\\"sv\\\": \\\"2026-11-28T06:00"
            + ":00\\\", \\\"ev\\\": \\\"2026-11-28T12:00:00\\\", \\\"frames\\\": [{\\\"id\\\": 72803138, \\\"sv\\\""
            + ": \\\"2026-11-28T06:00:00\\\", \\\"ev\\\": \\\"2026-11-28T12:00:00\\\", \\\"images\\\": [{\\\"id\\\""
            + ": 73502385, \\\"created\\\": \\\"2026-11-28T05:25:38.630\\\"}]}, {\\\"id\\\": 72803122, \\\"sv\\\": "
            + "\\\"2026-11-28T12:00:00\\\", \\\"ev\\\": \\\"2026-11-28T18:00:00\\\", \\\"images\\\": [{\\\"id\\\": "
            + "73502367, \\\"created\\\": \\\"2026-11-28T05:25:37.433\\\"}]}, {\\\"id\\\": 72803158, \\\"sv\\\": \\\""
            + "2026-11-28T18:00:00\\\", \\\"ev\\\": \\\"2026-11-29T00:00:00\\\", \\\"images\\\": [{\\\"id\\\": 7350"
            + "2402, \\\"created\\\": \\\"2026-11-28T05:25:39.857\\\"}]}]}, {\\\"id\\\": 443472, \\\"sv\\\": \\\"20"
            + "26-11-28T12:00:00\\\", \\\"ev\\\": \\\"2026-11-28T18:00:00\\\", \\\"frames\\\": [{\\\"id\\\": 728107"
            + "47, \\\"sv\\\": \\\"2026-11-28T12:00:00\\\", \\\"ev\\\": \\\"2026-11-28T18:00:00\\\", \\\"images\\\""
            + ": [{\\\"id\\\": 73510075, \\\"created\\\": \\\"2026-11-28T11:33:03.668\\\"}]}, {\\\"id\\\": 72810762"
            + ", \\\"sv\\\": \\\"2026-11-28T18:00:00\\\", \\\"ev\\\": \\\"2026-11-29T00:00:00\\\", \\\"images\\\": "
            + "[{\\\"id\\\": 73510091, \\\"created\\\": \\\"2026-11-28T11:33:09.741\\\"}]}, {\\\"id\\\": 72810777, "
            + "\\\"sv\\\": \\\"2026-11-29T00:00:00\\\", \\\"ev\\\": \\\"2026-11-29T06:00:00\\\", \\\"images\\\": [{"
            + "\\\"id\\\": 73510106, \\\"created\\\": \\\"2026-11-28T11:33:14.753\\\"}]}]}]}\",\"hasError\":false,\""
            + "position\":{\"pointReference\":\"CYWG\",\"radialDistance\":0}},{\"type\":\"image\",\"pk\":\"570\",\""
            + "location\":\"RADAR/CAPPI_SNOW/CASWL/\",\"startValidity\":\"2026-11-28T14:57:19.698\",\"endValidity\""
            + ":null,\"text\":\"{\\\"product\\\": \\\"RADAR\\\", \\\"sub_product\\\": \\\"CAPPI_SNOW\\\", \\\"geogr"
            + "aphy\\\": \\\"CASWL\\\", \\\"sub_geography\\\": \\\"\\\", \\\"frame_lists\\\": [{\\\"id\\\": 91475, "
            + "\\\"sv\\\": null, \\\"ev\\\": null, \\\"frames\\\": [{\\\"id\\\": 72813884, \\\"sv\\\": \\\"2026-11-"
            + "28T14:00:00\\\", \\\"ev\\\": \\\"2026-11-28T14:06:00\\\", \\\"images\\\": [{\\\"id\\\": 73513242, \\\""
            + "created\\\": \\\"2026-11-28T14:00:47.365\\\"}]}, {\\\"id\\\": 72813986, \\\"sv\\\": \\\"2026-11-28T1"
            + "4:06:00\\\", \\\"ev\\\": \\\"2026-11-28T14:12:00\\\", \\\"images\\\": [{\\\"id\\\": 73513344, \\\"cr"
            + "eated\\\": \\\"2026-11-28T14:06:58.711\\\"}]}, {\\\"id\\\": 72814103, \\\"sv\\\": \\\"2026-11-28T14:"
            + "12:00\\\", \\\"ev\\\": \\\"2026-11-28T14:18:00\\\", \\\"images\\\": [{\\\"id\\\": 73513462, \\\"crea"
            + "ted\\\": \\\"2026-11-28T14:12:43.964\\\"}]}, {\\\"id\\\": 72814188, \\\"sv\\\": \\\"2026-11-28T14:18"
            + ":00\\\", \\\"ev\\\": \\\"2026-11-28T14:24:00\\\", \\\"images\\\": [{\\\"id\\\": 73513548, \\\"create"
            + "d\\\": \\\"2026-11-28T14:18:24.828\\\"}]}, {\\\"id\\\": 72814333, \\\"sv\\\": \\\"2026-11-28T14:24:0"
            + "0\\\", \\\"ev\\\": \\\"2026-11-28T14:30:00\\\", \\\"images\\\": [{\\\"id\\\": 73513694, \\\"created\\\""
            + ": \\\"2026-11-28T14:24:31.538\\\"}]}, {\\\"id\\\": 72814463, \\\"sv\\\": \\\"2026-11-28T14:30:00\\\""
            + ", \\\"ev\\\": \\\"2026-11-28T14:36:00\\\", \\\"images\\\": [{\\\"id\\\": 73513825, \\\"created\\\": "
            + "\\\"2026-11-28T14:30:30.222\\\"}]}, {\\\"id\\\": 72814557, \\\"sv\\\": \\\"2026-11-28T14:36:00\\\", "
            + "\\\"ev\\\": \\\"2026-11-28T14:42:00\\\", \\\"images\\\": [{\\\"id\\\": 73513935, \\\"created\\\": \\\""
            + "2026-11-28T14:36:19.859\\\"}]}, {\\\"id\\\": 72814770, \\\"sv\\\": \\\"2026-11-28T14:42:00\\\", \\\""
            + "ev\\\": \\\"2026-11-28T14:48:00\\\", \\\"images\\\": [{\\\"id\\\": 73514148, \\\"created\\\": \\\"20"
            + "26-11-28T14:42:13.675\\\"}]}, {\\\"id\\\": 72814946, \\\"sv\\\": \\\"2026-11-28T14:48:00\\\", \\\"ev"
            + "\\\": \\\"2026-11-28T14:54:00\\\", \\\"images\\\": [{\\\"id\\\": 73514329, \\\"created\\\": \\\"2026"
            + "-11-28T14:48:45.436\\\"}]}, {\\\"id\\\": 72815077, \\\"sv\\\": \\\"2026-11-28T14:54:00\\\", \\\"ev\\\""
            + ": \\\"2026-11-28T15:04:00\\\", \\\"images\\\": [{\\\"id\\\": 73514461, \\\"created\\\": \\\"2026-11-"
            + "28T14:54:31.185\\\"}]}]}]}\",\"hasError\":false,\"position\":{\"pointReference\":\"CYWG\",\"radialDi"
            + "stance\":0}},{\"type\":\"image\",\"pk\":\"539\",\"location\":\"RADAR/CAPPI_RAIN/CASWL/\",\"startVali"
            + "dity\":\"2026-11-28T14:57:19.698\",\"endValidity\":null,\"text\":\"{\\\"product\\\": \\\"RADAR\\\", "
            + "\\\"sub_product\\\": \\\"CAPPI_RAIN\\\", \\\"geography\\\": \\\"CASWL\\\", \\\"sub_geography\\\": \\\""
            + "\\\", \\\"frame_lists\\\": [{\\\"id\\\": 91472, \\\"sv\\\": null, \\\"ev\\\": null, \\\"frames\\\": "
            + "[{\\\"id\\\": 72813881, \\\"sv\\\": \\\"2026-11-28T14:00:00\\\", \\\"ev\\\": \\\"2026-11-28T14:06:00"
            + "\\\", \\\"images\\\": [{\\\"id\\\": 73513238, \\\"created\\\": \\\"2026-11-28T14:00:46.620\\\"}]}, {"
            + "\\\"id\\\": 72813978, \\\"sv\\\": \\\"2026-11-28T14:06:00\\\", \\\"ev\\\": \\\"2026-11-28T14:12:00\\\""
            + ", \\\"images\\\": [{\\\"id\\\": 73513336, \\\"created\\\": \\\"2026-11-28T14:06:57.149\\\"}]}, {\\\""
            + "id\\\": 72814114, \\\"sv\\\": \\\"2026-11-28T14:12:00\\\", \\\"ev\\\": \\\"2026-11-28T14:18:00\\\", "
            + "\\\"images\\\": [{\\\"id\\\": 73513473, \\\"created\\\": \\\"2026-11-28T14:12:45.564\\\"}]}, {\\\"id"
            + "\\\": 72814177, \\\"sv\\\": \\\"2026-11-28T14:18:00\\\", \\\"ev\\\": \\\"2026-11-28T14:24:00\\\", \\\""
            + "images\\\": [{\\\"id\\\": 73513536, \\\"created\\\": \\\"2026-11-28T14:18:18.933\\\"}]}, {\\\"id\\\""
            + ": 72814335, \\\"sv\\\": \\\"2026-11-28T14:24:00\\\", \\\"ev\\\": \\\"2026-11-28T14:30:00\\\", \\\"im"
            + "ages\\\": [{\\\"id\\\": 73513696, \\\"created\\\": \\\"2026-11-28T14:24:31.597\\\"}]}, {\\\"id\\\": "
            + "72814455, \\\"sv\\\": \\\"2026-11-28T14:30:00\\\", \\\"ev\\\": \\\"2026-11-28T14:36:00\\\", \\\"imag"
            + "es\\\": [{\\\"id\\\": 73513817, \\\"created\\\": \\\"2026-11-28T14:30:27.849\\\"}]}, {\\\"id\\\": 72"
            + "814554, \\\"sv\\\": \\\"2026-11-28T14:36:00\\\", \\\"ev\\\": \\\"2026-11-28T14:42:00\\\", \\\"images"
            + "\\\": [{\\\"id\\\": 73513932, \\\"created\\\": \\\"2026-11-28T14:36:18.681\\\"}]}, {\\\"id\\\": 7281"
            + "4754, \\\"sv\\\": \\\"2026-11-28T14:42:00\\\", \\\"ev\\\": \\\"2026-11-28T14:48:00\\\", \\\"images\\\""
            + ": [{\\\"id\\\": 73514132, \\\"created\\\": \\\"2026-11-28T14:42:10.673\\\"}]}, {\\\"id\\\": 72814944"
            + ", \\\"sv\\\": \\\"2026-11-28T14:48:00\\\", \\\"ev\\\": \\\"2026-11-28T14:54:00\\\", \\\"images\\\": "
            + "[{\\\"id\\\": 73514327, \\\"created\\\": \\\"2026-11-28T14:48:45.371\\\"}]}, {\\\"id\\\": 72815079, "
            + "\\\"sv\\\": \\\"2026-11-28T14:54:00\\\", \\\"ev\\\": \\\"2026-11-28T15:04:00\\\", \\\"images\\\": [{"
            + "\\\"id\\\": 73514463, \\\"created\\\": \\\"2026-11-28T14:54:31.286\\\"}]}]}]}\",\"hasError\":false,\""
            + "position\":{\"pointReference\":\"CYWG\",\"radialDistance\":0}}]}";

    private static final String NWS = "{\"id\":\"https://api.weather.gov/points/61.1744,-149.9964\",\"type\":\"Feature\",\"properties\":{\"cwa\":\"AFC\",\"gridId\":\"AER\",\"radarStation\":\"PAHG\",\"timeZone\":\"America/Anchorage\"}}";

    /** 2026-11-28T00:00:00Z */
    private static final long DAY = 1795824000L;
    private static final long H = 3600L;

    @Test
    public void request() {
        assertEquals("https://plan.navcanada.ca/weather/api/alpha/?site=CYWG"
                + "&image=GFA/CLDWX&image=GFA/TURBC&image=RADAR/CAPPI_RAIN&image=RADAR/CAPPI_SNOW",
                Imagery.cfpsUrl("CYWG"));
        assertEquals(DAY + 14 * H + 48 * 60, Imagery.time("2026-11-28T14:48:00"));
        assertEquals(DAY, Imagery.time("2026-11-28T00:00:00Z"));
        assertEquals(0, Imagery.time("soon"));
    }

    @Test
    public void canadianAnswer() {
        List<Imagery.Pic> pics = Imagery.parseCfps(CYWG, 49.91, -97.24);
        assertEquals(Arrays.asList("RAIN", "SNOW"), Imagery.kinds(pics, Imagery.RADAR));
        assertEquals(Arrays.asList("WOODLANDS"), Imagery.frames(pics, Imagery.RADAR, "RAIN"));
        Imagery.Pic rain = Imagery.find(pics, Imagery.RADAR, "RAIN", "WOODLANDS");
        assertEquals("the newest of the ten frames", "https://plan.navcanada.ca/weather/images/73514463.image", rain.url);
        assertEquals("cfps-73514463", rain.key);
        assertEquals(DAY + 14 * H + 54 * 60, rain.validFrom);
        assertEquals("an image id never changes its picture", 0, rain.maxAge);
        assertEquals("https://plan.navcanada.ca/weather/images/73514461.image",
                Imagery.find(pics, Imagery.RADAR, "SNOW", "WOODLANDS").url);

        assertEquals(Arrays.asList("CLOUDS & WX", "ICING & TURB"), Imagery.kinds(pics, Imagery.GFA));
        assertEquals("the three charts of the latest issue only", Arrays.asList("28 12Z", "28 18Z", "29 00Z"),
                Imagery.frames(pics, Imagery.GFA, "CLOUDS & WX"));
        assertEquals("https://plan.navcanada.ca/weather/images/73510073.image",
                Imagery.find(pics, Imagery.GFA, "CLOUDS & WX", "28 12Z").url);
        assertEquals("https://plan.navcanada.ca/weather/images/73510106.image",
                Imagery.find(pics, Imagery.GFA, "ICING & TURB", "29 00Z").url);
        assertEquals("two radar stills and two kinds of chart at three times", 8, pics.size());
    }

    @Test
    public void choosing() {
        List<Imagery.Pic> pics = Imagery.parseCfps(CYWG, Double.NaN, Double.NaN);
        long now = DAY + 14 * H + 57 * 60;
        assertEquals("the chart that is valid now", "28 12Z", Imagery.choose(pics, Imagery.GFA, null, null, now).frame);
        assertEquals("CLOUDS & WX", Imagery.choose(pics, Imagery.GFA, null, null, now).kind);
        assertEquals("28 18Z", Imagery.choose(pics, Imagery.GFA, null, null, DAY + 18 * H).frame);
        assertEquals("29 00Z", Imagery.choose(pics, Imagery.GFA, null, null, DAY + 40 * H).frame);
        assertEquals("before the first chart: the first", "28 12Z",
                Imagery.choose(pics, Imagery.GFA, null, null, DAY).frame);
        Imagery.Pic p = Imagery.choose(pics, Imagery.GFA, "ICING & TURB", "28 18Z", now);
        assertEquals("ICING & TURB", p.kind);
        assertEquals("28 18Z", p.frame);
        assertEquals("a choice that no longer exists falls back", "28 12Z",
                Imagery.choose(pics, Imagery.GFA, "ICING & TURB", "27 06Z", now).frame);
        assertEquals("CLOUDS & WX", Imagery.choose(pics, Imagery.GFA, "WINDS", null, now).kind);
        assertEquals("SNOW", Imagery.choose(pics, Imagery.RADAR, "SNOW", null, now).kind);
        assertEquals("RAIN", Imagery.choose(pics, Imagery.RADAR, null, null, now).kind);
        assertNull(Imagery.choose(Imagery.us("", 61.2, -150.0), Imagery.GFA, null, null, now));
    }

    private static String radar(String sub, String site, long id) {
        String text = "{\"product\":\"RADAR\",\"sub_product\":\"" + sub + "\",\"geography\":\"" + site
                + "\",\"frame_lists\":[{\"id\":1,\"sv\":null,\"ev\":null,\"frames\":["
                + "{\"id\":2,\"sv\":\"2026-11-28T14:48:00\",\"ev\":\"2026-11-28T14:54:00\",\"images\":[{\"id\":" + (id - 1) + "}]},"
                + "{\"id\":3,\"sv\":\"2026-11-28T14:54:00\",\"ev\":\"2026-11-28T15:04:00\",\"images\":[{\"id\":" + id + "}]}]}]}";
        return "{\"type\":\"image\",\"location\":\"RADAR/" + sub + "/" + site + "/\",\"text\":" + Json.write(text) + "}";
    }

    @Test
    public void nearestRadarFirst() {
        String json = "{\"meta\":{},\"data\":[" + radar("CAPPI_RAIN", "CASET", 100) + "," + radar("CAPPI_SNOW", "CASET", 200)
                + "," + radar("CAPPI_SNOW", "CASKR", 300) + "," + radar("CAPPI_RAIN", "CASKR", 400)
                + "," + radar("CAPPI_RAIN", "CASZZ", 500) + "]}";
        List<Imagery.Pic> toronto = Imagery.parseCfps(json, 43.68, -79.63);
        assertEquals(Arrays.asList("KING CITY", "EXETER", "CASZZ"), Imagery.frames(toronto, Imagery.RADAR, "RAIN"));
        assertEquals(Arrays.asList("KING CITY", "EXETER"), Imagery.frames(toronto, Imagery.RADAR, "SNOW"));
        assertEquals("https://plan.navcanada.ca/weather/images/400.image",
                Imagery.choose(toronto, Imagery.RADAR, null, null, 0).url);
        assertEquals("https://plan.navcanada.ca/weather/images/300.image",
                Imagery.choose(toronto, Imagery.RADAR, "SNOW", null, 0).url);
        assertEquals("https://plan.navcanada.ca/weather/images/200.image",
                Imagery.choose(toronto, Imagery.RADAR, "SNOW", "EXETER", 0).url);
        List<Imagery.Pic> london = Imagery.parseCfps(json, 43.03, -81.15);
        assertEquals("EXETER", Imagery.choose(london, Imagery.RADAR, null, null, 0).frame);
        assertEquals("order as received when the position is unknown", "EXETER",
                Imagery.choose(Imagery.parseCfps(json, Double.NaN, Double.NaN), Imagery.RADAR, null, null, 0).frame);
    }

    @Test
    public void nothingUsable() {
        assertTrue(Imagery.parseCfps("", 0, 0).isEmpty());
        assertTrue(Imagery.parseCfps("{\"meta\":{\"count\":{}},\"data\":[]}", 0, 0).isEmpty());
        assertTrue(Imagery.parseCfps("{\"data\":[{\"type\":\"image\",\"text\":\"not json\"},"
                + "{\"type\":\"image\",\"text\":\"{\\\"product\\\":\\\"RADAR\\\",\\\"sub_product\\\":\\\"CAPPI_RAIN\\\",\\\"frame_lists\\\":[]}\"},"
                + "{\"type\":\"notam\",\"text\":\"x\"}]}", 0, 0).isEmpty());
        assertNull(Imagery.choose(Imagery.parseCfps("", 0, 0), Imagery.RADAR, null, null, 0));
    }

    @Test
    public void unitedStates() {
        assertEquals("https://api.weather.gov/points/47.9493,-97.1761", Imagery.nwsPointsUrl(47.94930, -97.17610));
        assertEquals("https://api.weather.gov/points/61.17,-150", Imagery.nwsPointsUrl(61.17, -150.0));
        assertEquals("PAHG", Imagery.parseNwsRadar(NWS));
        assertEquals("", Imagery.parseNwsRadar("{\"properties\":{}}"));
        assertEquals("", Imagery.parseNwsRadar("<html>"));

        assertEquals("nc", Imagery.awcRegion(47.95, -97.18)); // Grand Forks
        assertEquals("ne", Imagery.awcRegion(40.64, -73.78)); // New York
        assertEquals("nw", Imagery.awcRegion(47.45, -122.31)); // Seattle
        assertEquals("sw", Imagery.awcRegion(33.43, -112.01)); // Phoenix
        assertEquals("se", Imagery.awcRegion(33.64, -84.43)); // Atlanta
        assertEquals("sc", Imagery.awcRegion(32.90, -97.04)); // Dallas
        assertEquals("c", Imagery.awcRegion(39.30, -94.71)); // Kansas City
        assertEquals("w", Imagery.awcRegion(37.62, -122.38)); // San Francisco
        assertNull("Alaska has no chart", Imagery.awcRegion(61.17, -150.0));
        assertNull(Imagery.awcRegion(21.32, -157.92));
        assertNull(Imagery.awcRegion(Double.NaN, Double.NaN));

        List<Imagery.Pic> pics = Imagery.us("KMVX", 47.95, -97.18);
        Imagery.Pic radar = Imagery.choose(pics, Imagery.RADAR, null, null, 0);
        assertEquals("https://radar.weather.gov/ridge/standard/KMVX_0.gif", radar.url);
        assertTrue("the address stays the same, so the copy goes stale", radar.maxAge > 0);
        assertEquals(Arrays.asList("CLOUDS", "SURFACE"), Imagery.kinds(pics, Imagery.GFA));
        assertEquals(Arrays.asList("+3H", "+6H", "+9H", "+12H", "+15H", "+18H"),
                Imagery.frames(pics, Imagery.GFA, "SURFACE"));
        assertEquals("https://aviationweather.gov/data/products/gfa/F03_gfa_clouds_nc.png",
                Imagery.choose(pics, Imagery.GFA, null, null, 0).url);
        assertEquals("https://aviationweather.gov/data/products/gfa/F12_gfa_sfc_nc.png",
                Imagery.choose(pics, Imagery.GFA, "SURFACE", "+12H", 0).url);
        assertNotNull(Imagery.choose(Imagery.us("PAHG", 61.17, -150.0), Imagery.RADAR, null, null, 0));
        assertTrue("radar not known yet, outside the chart area", Imagery.us("", 61.17, -150.0).isEmpty());
    }

    @Test
    public void rainOrSnow() {
        assertEquals("SNOW", Imagery.radarKind(-4, 7));
        assertEquals("SNOW", Imagery.radarKind(0, 7));
        assertEquals("RAIN", Imagery.radarKind(3, 1));
        assertEquals("SNOW", Imagery.radarKind(Conditions.NO_TEMP, 12));
        assertEquals("SNOW", Imagery.radarKind(Conditions.NO_TEMP, 3));
        assertEquals("RAIN", Imagery.radarKind(Conditions.NO_TEMP, 6));
    }

    // ------------------------------------------------------------ fire and smoke map

    @Test
    public void fireMapIsASquareOnTheGroundAroundTheAerodrome() {
        double[] b = FireMap.box(49.91, -97.24);
        assertEquals(44.91, b[0], 0.001);
        assertEquals(54.91, b[2], 0.001);
        // 300 NM east and west: more degrees of longitude than of latitude at this latitude
        assertEquals(300.0, E6B.distance(49.91, -97.24, 49.91, b[3]), 3.0);
        assertEquals(-97.24, (b[1] + b[3]) / 2, 0.001);
        double[] north = FireMap.box(82.5, -62.3);
        assertTrue("stays on the globe", north[2] <= 90 && north[3] - north[1] < 180);
    }

    @Test
    public void fireMapLayersShareOneBoxInEachServersOwnOrder() {
        long now = 1795892400L + 1234; // some seconds past a whole hour
        Imagery.Pic base = FireMap.base(49.91, -97.24);
        Imagery.Pic fires = FireMap.fires(49.91, -97.24, now);
        Imagery.Pic smoke = FireMap.smoke(49.91, -97.24, FireMap.SURFACE, FireMap.frameTime("+6H", now));
        Imagery.Pic aloft = FireMap.smoke(49.91, -97.24, FireMap.ALOFT, FireMap.frameTime("NOW", now));
        // west,south,east,north for the fire service
        assertTrue(base.url, base.url.contains("&bbox=-105.004,44.910,-89.476,54.910&width=900&height=900"));
        assertTrue(fires.url, fires.url.contains("&bbox=-105.004,44.910,-89.476,54.910"));
        // south,west,north,east for the weather service
        assertTrue(smoke.url, smoke.url.contains("&bbox=44.910,-105.004,54.910,-89.476&width=900&height=900"));
        assertTrue(base.url.contains("basemap_land") && !base.url.contains("transparent"));
        Imagery.Pic borders = FireMap.borders(49.91, -97.24);
        assertTrue(borders.url.contains("&bbox=-105.004,44.910,-89.476,54.910") && borders.url.contains("transparent=true"));
        assertTrue(!borders.key.equals(base.key) && borders.maxAge == 0);
        assertTrue(fires.url.contains("transparent=true") && fires.url.contains("hotspots_last24hrs"));
        assertTrue("only fires seen burning lately keep their outline", fires.url.contains("cql_filter=lastdate%20AFTER%20"));
        assertTrue(fires.url.endsWith("T00:00:00Z;INCLUDE"));
        assertTrue(smoke.url.contains("RAQDPS.Sfc_PM2.5-WildfireSmokePlume") && smoke.url.contains("styles=Visibility_"));
        assertTrue(aloft.url.contains("RAQDPS.EAtm_PM2.5-WildfireSmokePlume") && !aloft.url.contains("styles="));
        assertEquals("a whole hour", 0, FireMap.frameTime("NOW", now) % 3600);
        assertEquals(6 * 3600, FireMap.frameTime("+6H", now) - FireMap.frameTime("NOW", now));
        assertEquals(48 * 3600, FireMap.frameTime("+48H", now) - FireMap.frameTime("NOW", now));
        assertEquals(0, base.maxAge);
        assertTrue(fires.maxAge > 0 && smoke.maxAge > 0);
        assertTrue("every hour and kind has its own file", !smoke.key.equals(aloft.key)
                && !smoke.key.equals(FireMap.smoke(49.91, -97.24, FireMap.SURFACE, FireMap.frameTime("NOW", now)).key));
        assertTrue(base.key.matches("[A-Za-z0-9_.]+") && smoke.key.matches("[A-Za-z0-9_.]+"));
        assertTrue(FireMap.legend(FireMap.SURFACE).url.contains("GetLegendGraphic"));
    }

    @Test
    public void hotspotTableIsReadByItsColumnNames() {
        FireMap.Hotspots h = FireMap.parseHotspots("FID,frp,lon,lat\nx.1,3.5,-97.24,49.41\nx.2,,bad,row\n\n", 49.91, -97.24);
        assertEquals(1, h.count);
        assertEquals("30 NM S", h.nearest());
        assertEquals("", FireMap.parseHotspots("FID,lat,lon,rep_date,frp\n", 49.91, -97.24).nearest());
        try {
            FireMap.parseHotspots("<?xml version=\"1.0\"?><ows:ExceptionReport/>", 49.91, -97.24);
            throw new AssertionError("an error report is not a table");
        } catch (IllegalArgumentException expected) {
            // good
        }
        assertTrue(FireMap.hotspotsUrl(49.91, -97.24).contains("outputFormat=csv"));
    }

    // ------------------------------------------------------------ pictures kept for the history

    @Test
    public void picturesKeptAreTheRadarShownAndTheChartsValidNow() {
        long t0 = 1795867200L; // a whole six hours
        List<Imagery.Pic> ca = Arrays.asList(
                new Imagery.Pic(Imagery.RADAR, "RAIN", "CASWL", "u1", "cfps-1", t0 + 600, 0, 1f),
                new Imagery.Pic(Imagery.RADAR, "SNOW", "CASWL", "u2", "cfps-2", t0 + 600, 0, 1f),
                new Imagery.Pic(Imagery.GFA, "CLOUDS & WX", "28 12Z", "u3", "cfps-3", t0, 0, 1f),
                new Imagery.Pic(Imagery.GFA, "CLOUDS & WX", "28 18Z", "u4", "cfps-4", t0 + 21600, 0, 1f),
                new Imagery.Pic(Imagery.GFA, "ICING & TURB", "28 12Z", "u5", "cfps-5", t0, 0, 1f),
                new Imagery.Pic(Imagery.GFA, "ICING & TURB", "28 18Z", "u6", "cfps-6", t0 + 21600, 0, 1f));
        long now = t0 + 1800;
        List<Imagery.Pic> keep = Imagery.toKeep(ca, "SNOW", now);
        assertEquals(3, keep.size());
        assertEquals("cfps-2", keep.get(0).key);
        assertEquals("cfps-3", keep.get(1).key);
        assertEquals("cfps-5", keep.get(2).key);
        assertEquals(t0 + 600, Imagery.historyTime(keep.get(0), now));
        assertEquals(t0, Imagery.historyTime(keep.get(1), now));
        assertEquals("rain and snow of the same hours are one piece of history",
                Imagery.historySlot(ca.get(0), now), Imagery.historySlot(ca.get(1), now));
        assertTrue(!Imagery.historySlot(ca.get(2), now).equals(Imagery.historySlot(ca.get(3), now)));
        assertTrue(!Imagery.historySlot(ca.get(2), now).equals(Imagery.historySlot(ca.get(4), now)));
        assertTrue(Imagery.isHistoryYet(ca.get(2), now));
        assertTrue("a chart for six hours from now is not history", !Imagery.isHistoryYet(ca.get(3), now));

        List<Imagery.Pic> us = Imagery.us("KMVX", 47.95, -97.18);
        List<Imagery.Pic> kept = Imagery.toKeep(us, null, now);
        assertEquals("the radar and one chart: these charts are large", 2, kept.size());
        assertEquals("nws-KMVX", kept.get(0).key);
        assertEquals("+3H", kept.get(1).frame);
        assertEquals(now, Imagery.historyTime(kept.get(0), now));
        assertEquals(t0, Imagery.historyTime(kept.get(1), now));
        assertEquals(Imagery.historySlot(kept.get(0), now), Imagery.historySlot(kept.get(0), now + 3600));
        assertTrue(!Imagery.historySlot(kept.get(0), now).equals(Imagery.historySlot(kept.get(0), now + 3 * 3600)));
        assertEquals(Imagery.historySlot(kept.get(1), now), Imagery.historySlot(kept.get(1), now + 3 * 3600));
        assertTrue(!Imagery.historySlot(kept.get(1), now).equals(Imagery.historySlot(kept.get(1), now + 6 * 3600)));
        assertTrue(Imagery.toKeep(new java.util.ArrayList<Imagery.Pic>(), null, now).isEmpty());
    }
}
