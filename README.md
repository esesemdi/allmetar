# AllMetar

A minimalist Android app for aviation weather, in two sections. **Information**: up to 10 saved
aerodromes, each with its current METAR, TAF, SIGMETs, AIRMETs and pilot reports, a week of history,
radar, GFA charts, upper winds, frequencies, runways and (for Canada) NOTAMs. **Tools**: a flight
computer that can take its numbers from the saved aerodromes. Includes a 4x1 home-screen widget
showing the current METAR of one saved location.

**Not an official briefing source.** Always confirm weather, NOTAMs and aerodrome data with
NAV CANADA / FAA sources and current publications (CFS, Chart Supplement) before flight.

## Install

1. On your phone, open the [latest release](../../releases/latest) and download `allmetar.apk`.
2. Open the file and allow your browser to install apps when Android asks.

To add the widget: long-press the home screen, choose Widgets, find AllMetar, place it and pick a location.
Long-press the widget to change its location later.

## Information

| Where | Content | Source |
| --- | --- | --- |
| List | Current METAR and flight category of each saved location | aviationweather.gov |
| Weather | Current TAF | aviationweather.gov |
| Weather | Current METAR: the cloud layers drawn with the ceiling marked, the runways as they lie inside a compass with the wind blowing across them, the head and crosswind on each, then the METAR as it was sent | worked out from the latest METAR; runway positions from OurAirports |
| Weather | ATIS as text (about 75 large US airports with a digital ATIS). For a Canadian aerodrome with an ATIS: its frequency and a button to NAV CANADA's NC-AeroView page, the only place its text is published | datis.clowd.io (community service for the FAA's digital ATIS) |
| Weather, folded away | Reports: the 5 latest METARs with the SIGMETs, AIRMETs and pilot reports within 100 NM among them, newest first. A SIGMET or AIRMET in force is named on the fold. | aviationweather.gov, NAV CANADA CFPS |
| Weather | Radar still and graphic area forecast (Canada) | NAV CANADA CFPS |
| Weather | Radar still and regional forecast charts (contiguous US) | weather.gov, aviationweather.gov |
| Weather | Upper winds and temperatures (Canada) | NAV CANADA CFPS |
| Weather, folded away | Fire and smoke: hotspots of the last 24 hours and fires still burning within 300 NM, with the smoke forecast up to 48 hours ahead | Canadian Wildland Fire Information System (Natural Resources Canada), Environment and Climate Change Canada (FireWork) |
| Weather, folded away | Fires within 100 NM that the fire agencies report as not out: distance, size, stage of control or containment | CWFIS active fires as republished by Esri Canada; National Interagency Fire Center (US) |
| Weather, History | One METAR every 3 hours for the past 7 days, the area reports that are over, and the radar pictures and charts of the past week | as above |
| Aerodrome | Frequencies, runways, elevation | OurAirports (bundled, community data) |
| Aerodrome | Daylight: the day as a bar with sunrise, sunset and civil twilight | worked out from the position |
| Aerodrome | NOTAMs (Canadian aerodromes) | NAV CANADA CFPS |
| Aerodrome | Sketch and VFR terminal procedures charts (Canada) | your own chart pack, see below |

The name in the top left corner is typed out letter by letter, in turn the app's and the
section's; tap it to switch between Information and Tools. **LIGHT** / **DARK** beside it turns
the whole app black on white or back to white on black (the home-screen widget stays dark).

History keeps one radar picture per three hours and one chart of each kind per valid time, for a
week. A picture is kept whenever you look at it, and with every background update while the phone
is on Wi-Fi (not on mobile data: a week of pictures is around 10 MB per region). Tap a line of the
history to see the picture.

The dot beside an identifier is the flight category of the latest METAR: green VFR, blue MVFR,
red IFR, magenta LIFR. An aerodrome that reports no weather of its own gets the nearest METAR
(within 60 NM) and TAF (within 100 NM); the line above the report says which station it is and how
far away, and the dot is a ring.

Only the words that matter are coloured. **Red**: the ceiling and/or visibility that make a report
LIFR (ceiling below 500 ft, visibility below 1 statute mile). **Yellow**: values that meet one of
the location's weather watch targets. Where both apply, red wins. In a TAF each group is judged on
its own.

**Weather watch** (WATCH on a location's screen, or press and hold the location in the list): each
location has its own targets for ceiling, visibility, temperature, wind and gust, each "at or
below" or "at or above" a value. When a new TAF starts to forecast one of them you get a
notification, once per target until the forecast drops it again.

On the fire and smoke map the stars are satellite hotspots (red: seen in the last 6 hours, orange:
6 to 12, yellow: 12 to 24), the outlined patches are fires that had a hotspot in the last three days,
and the rings are 100 and 200 NM from the aerodrome. SURFACE colours the smoke by the visibility it
leaves at the surface, in statute miles; ALOFT shows how much smoke there is in the whole column of
air. It is a model forecast: expect the edges of a plume to be off by tens of miles. Hotspots are
anything hot enough to be seen from orbit, so crop burning and prescribed fires show too. A layer
that could not be loaded, or an hour the forecast has nothing for, is named under the map: a map
with no smoke drawn on it only means "no smoke" when nothing is said there. The fire agencies'
lists (Canada and US) can lag behind, most of all late in the season.

The runway symbol shows the runways where they lie, to scale with each other and on their true
bearings, drawn as the Canada Flight Supplement draws them: paved runways solid, grass and gravel
dotted, water dashed, each number at the end it is painted on; closed runways are left out. The
positions of the runway ends come from OurAirports. Where it does not have them for every runway
of an aerodrome (many small strips), the runways are drawn through the middle instead, on their
numbers and with their lengths in proportion.

The red arrows move with the wind: a compass radius a second for every 22 kt, so 5 kt drifts and
30 kt rushes, and when the METAR reports gusts they speed up to the gust speed every few seconds.

METAR winds are true. Where the runway ends are known, the head and crosswind on each runway use
the runway's real bearing. Where they are not, they use its number, which is magnetic and rounded
to 10 degrees, turned true with the magnetic variation at the aerodrome (WMM2025): treat those as
close, not exact.

Press the altimeter setting of the current METAR to also see the pressure altitude at the
aerodrome, and its temperature to see the density altitude.

Swipe sideways to move between the Aerodrome and Weather tabs. Pull down to refresh, on the list
and inside a location. Tap a radar picture, chart or sketch to see it full screen (pinch to zoom).

Press any word of a METAR, TAF, ATIS, SIGMET, AIRMET, pilot report or NOTAM on a location's screen to
see what it means; press and hold to copy the whole report. On the Aerodrome tab, **Edit aerodrome
data** lets you change or add frequencies, runways and the elevation, and add your own fields (a
heading and free text). Lines you entered are marked "yours", and the built-in data can be
restored at any time.

The app updates in the background at about ten past every hour (when that hour's reports have
reached the feed), checks again a few times if a report is late, and catches up as soon as the
connection returns after being offline. It also updates whenever it is opened with data older than
ten minutes. All times are UTC.

Not available: US NOTAMs (the FAA does not offer an open NOTAM feed; the app links to the FAA NOTAM
Search site) and US upper winds (the open feed was withdrawn).

## Tools

| Group | Calculations |
| --- | --- |
| Altitude | Pressure and density altitude, cloud base |
| Airspeed | True airspeed, airspeed to fly for a planned true airspeed |
| Wind | Heading and groundspeed, runway wind components, wind found in flight |
| Time, speed, distance | Any one of the three from the other two |
| Fuel | Fuel used, fuel flow, endurance |
| Climb, descent | Rate for a distance, top of descent, glide |
| Planning | Weight and balance, trip planner, holding entry |
| Conversions | Distance, speed, height, temperature, volume, weight, pressure, avgas weight |

Answers appear as you type and what you typed is kept. **Use a location** fills in the elevation,
altimeter setting, temperature, dew point, wind and variation from a saved aerodrome's latest
METAR, and offers its runways. In the trip planner, **Look up distance and course** works between
any two aerodromes of the built-in list, and **Use the upper winds** takes the wind at the leg's
altitude from the forecast stored for a saved Canadian aerodrome.

The flight computer is an aid for planning and study. Check its answers against the aircraft's
own performance and loading data.

## Aerodrome charts (chart pack)

The app can show the aerodrome sketch and the VFR terminal procedures charts from the Canada Flight
Supplement, but none of that is bundled or published here: the CFS is NAV CANADA's publication.
You build a chart pack from your own copy of the CFS and import it on your phone.

```
pip install pymupdf pillow
python3 tools/cfs_charts.py "Canada Flight Supplement.pdf" allmetar-cfs-charts.zip
```

Copy the zip to the phone, open a Canadian aerodrome, and on the Aerodrome tab tap
**Import CFS charts**. To replace the pack when a new CFS edition comes out, tap
**Edit aerodrome data**, then **Replace CFS charts**. Keep the pack to yourself.

## Building

Every push to `main` is built by GitHub Actions and published as a release.

For updates to install over the previous version, builds must be signed with the same key. Store a
PKCS12 keystore (alias `allmetar`, password `allmetar`), base64 encoded, in the repository secret
`SIGNING_KEYSTORE_B64`. Without it each build is signed with a throwaway key.

To build locally, open the folder in Android Studio or run `./gradlew assembleRelease`.

## Refreshing the aerodrome data

```
git clone --depth 1 https://github.com/davidmegginson/ourairports-data
pip install pygeomag
python3 tools/build_airports.py ourairports-data
```

This rewrites `app/src/main/assets/airports.tsv` (Canada and US; airports and seaplane bases, each
with its magnetic variation, and each runway with where its two ends are when OurAirports knows).
