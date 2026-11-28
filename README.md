# AllMetar

A minimalist Android app for aviation weather: up to 10 saved aerodromes, each with its current
METAR, recent and week-long METAR history, TAFs, frequencies, runways and (for Canada) NOTAMs.
Includes a 4x1 home-screen widget showing the current METAR of one saved location.

**Not an official briefing source.** Always confirm weather, NOTAMs and aerodrome data with
NAV CANADA / FAA sources and current publications (CFS, Chart Supplement) before flight.

## Install

1. On your phone, open the [latest release](../../releases/latest) and download `allmetar.apk`.
2. Open the file and allow your browser to install apps when Android asks.

To add the widget: long-press the home screen, choose Widgets, find AllMetar, place it and pick a location.
Long-press the widget to change its location later.

## What it shows

| Section | Content | Source |
| --- | --- | --- |
| List | Current METAR of each saved location | aviationweather.gov |
| METAR | 5 latest reports, plus one report every 3 hours for the past 7 days | aviationweather.gov |
| TAF | Current TAF | aviationweather.gov |
| TAF | Radar still and graphic area forecast (Canada) | NAV CANADA CFPS |
| TAF | Radar still and regional forecast charts (contiguous US) | weather.gov, aviationweather.gov |
| Aerodrome | Frequencies, runways, elevation | OurAirports (bundled, community data) |
| Aerodrome | NOTAMs (Canadian aerodromes) | NAV CANADA CFPS |
| Aerodrome | Sketch and VFR terminal procedures charts (Canada) | your own chart pack, see below |

Only the words that matter are coloured. **Red**: the ceiling and/or visibility that make a report
LIFR (ceiling below 500 ft, visibility below 1 statute mile). **Yellow**: values that meet one of
your weather watch targets. Where both apply, red wins. In a TAF each group is judged on its own.

**Weather watch** (WATCH on the main screen): set targets for ceiling, visibility, temperature, wind
and gust, each "at or below" or "at or above" a value, and switch the watch on.

Swipe sideways to move between the Aerodrome, METAR and TAF tabs. Pull down to refresh, on the list
and inside a location. Tap a radar picture, chart or sketch to see it full screen (pinch to zoom).

Press any word of a METAR, TAF or NOTAM on a location's screen to see what it means; press and hold
to copy the whole report. On the Aerodrome tab, **Edit aerodrome data** lets you change or add
frequencies, runways and the elevation, and add your own fields (a heading and free text). Lines you
entered are marked "yours", and the built-in data can be restored at any time.

The app updates in the background at about ten past every hour (when that hour's reports have
reached the feed), checks again a few times if a report is late, and catches up as soon as the
connection returns after being offline. It also updates whenever it is opened with data older than
ten minutes. All times are UTC.

US NOTAMs are not shown: the FAA does not offer an open NOTAM feed. The app links to the FAA
NOTAM Search site instead.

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
python3 tools/build_airports.py ourairports-data
```

This rewrites `app/src/main/assets/airports.tsv` (Canada and US; airports and seaplane bases).
