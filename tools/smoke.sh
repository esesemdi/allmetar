#!/bin/bash
# CI only: installs the built APK on an emulator, drives every screen against the live feeds
# and saves screenshots plus diagnostics into ./shots.
set -u
PKG=io.github.esesemdi.allmetar
OUT=shots
mkdir -p "$OUT"
N=0

shot() { N=$((N + 1)); adb exec-out screencap -p > "$OUT/$(printf '%02d' $N)-$1.png"; echo "shot $N $1"; }
dump() {
  local try
  for try in 1 2 3 4; do
    adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
    adb exec-out cat /sdcard/ui.xml > ui.xml
    # A slow emulator sometimes shows "<some system app> isn't responding" on top of everything.
    # That dialog is a window of its own, so the dump of the app's window does not show it.
    if adb shell dumpsys window windows 2> /dev/null | grep -q "Application Not Responding"; then
      echo "dismissing a system not-responding dialog (Wait)" | tee -a "$OUT/notes.txt"
      adb shell input tap 400 1360
      sleep 3
      continue
    fi
    if grep -q "isn&apos;t responding\|isn't responding" ui.xml; then
      local xy
      if xy=$(python3 tools/ui_find.py ui.xml text Wait); then
        echo "dismissing a system not-responding dialog"
        adb shell input tap $xy
        sleep 3
        continue
      fi
    fi
    return 0
  done
}
# tap ATTR VALUE [CLASS] [INDEX]
tap() {
  dump
  local xy
  if xy=$(python3 tools/ui_find.py ui.xml "$@"); then
    adb shell input tap $xy
    echo "tap $* -> $xy"
    return 0
  fi
  echo "NOT FOUND: $*" | tee -a "$OUT/problems.txt"
  cp ui.xml "$OUT/notfound-$N.xml"
  return 1
}
# press_in ATTR VALUE DX DY: tap at an offset from the top-left corner of a node (to hit one word of a report)
press_in() {
  dump
  local b
  if b=$(python3 tools/ui_find.py ui.xml "$1" "$2" TextView 0 bounds); then
    set -- $b "$3" "$4"
    adb shell input tap $(( $1 + $5 )) $(( $2 + $6 ))
    echo "press at $(( $1 + $5 )) $(( $2 + $6 ))"
    return 0
  fi
  echo "NOT FOUND for press: $1 $2" | tee -a "$OUT/problems.txt"
  return 1
}
# press_word ATTR VALUE REGEX: taps the first word of a report that matches (the report is found like press_in)
press_word() {
  dump
  local xy
  if xy=$(python3 tools/ui_find.py ui.xml "$1" "$2" TextView 0 word "$3" "$DENSITY"); then
    adb shell input tap $xy
    echo "press word $3 at $xy"
    return 0
  fi
  echo "WORD NOT FOUND: $3 in $2" | tee -a "$OUT/problems.txt"
  return 1
}
# find_xy ATTR VALUE [CLASS] [INDEX]: like tap, but only reports where the node is (and stays quiet)
find_xy() { dump; python3 tools/ui_find.py ui.xml "$@"; }
# scroll_to ATTR VALUE ...: scrolls the page up until the node is on screen
scroll_to() {
  local i
  for i in 1 2 3 4 5 6; do
    if find_xy "$@" > /dev/null; then return 0; fi
    adb shell input swipe 540 1700 540 1000 300
    sleep 1
  done
  return 1
}
pull_down() { adb shell input swipe 540 700 540 1700 600; }
swipe_left() { adb shell input swipe 950 1300 150 1300 150; }
swipe_right() { adb shell input swipe 150 1300 950 1300 150; }
# pick_file NAME: chooses a file in the system file picker
pick_file() {
  local xy i
  for i in 1 2 3; do
    if xy=$(find_xy text "$1"); then
      adb shell input tap $xy
      echo "picked $1 at $xy"
      return 0
    fi
    if [ "$i" = 1 ]; then
      if xy=$(find_xy content-desc "Show roots"); then adb shell input tap $xy; sleep 2; fi
      if xy=$(find_xy text "Downloads"); then adb shell input tap $xy; fi
      sleep 4
    else
      sleep 4
    fi
  done
  echo "FILE NOT FOUND IN PICKER: $1" | tee -a "$OUT/problems.txt"
  cp ui.xml "$OUT/picker.xml"
  shot picker-failed
  adb shell input keyevent 4
  sleep 1
  adb shell input keyevent 4
  return 1
}
type_into() { # type_into INDEX TEXT: focus the INDEX-th text box on screen and type
  tap class android.widget.EditText - "$1" || return 1
  sleep 1
  adb shell input text "$2"
  sleep 1
}
# fill_fields V1 V2 ...: types into the first text box, then moves on with TAB for each further value
# ("-" skips a box); the keyboard is put away at the end
fill_fields() {
  tap class android.widget.EditText - 0 || return 1
  sleep 1.5
  local first=1 v
  for v in "$@"; do
    if [ "$first" = 0 ]; then adb shell input keyevent 61; sleep 0.6; fi
    first=0
    if [ "$v" != "-" ]; then adb shell input text "$v"; sleep 0.6; fi
  done
  adb shell input keyevent 4
  sleep 1.5
}
# type_at DESC TEXT: types into the text box with that label and puts the keyboard away
type_at() {
  tap content-desc "$1" EditText || return 1
  sleep 1.5
  adb shell input text "$2"
  sleep 0.8
  adb shell input keyevent 4
  sleep 1.5
}
# tap_if ATTR VALUE [CLASS] [INDEX]: taps the node when it is there; its absence is not a problem
tap_if() {
  local xy
  if xy=$(find_xy "$@"); then
    adb shell input tap $xy
    echo "tap $* -> $xy"
    return 0
  fi
  return 1
}
long_press() { # long_press ATTR VALUE [CLASS]
  local xy
  if xy=$(find_xy "$@"); then
    adb shell input swipe $xy $xy 900
    return 0
  fi
  echo "NOT FOUND for long press: $*" | tee -a "$OUT/problems.txt"
  return 1
}
open_tool() { # open_tool TITLE: from the tools menu
  scroll_to text "$1" || { echo "TOOL NOT IN MENU: $1" | tee -a "$OUT/problems.txt"; return 1; }
  tap text "$1" || return 1
  sleep 2
}
back_to_menu() {
  adb shell input keyevent 4
  sleep 2
  # back at the top of the menu
  adb shell input swipe 540 900 540 1900 200; adb shell input swipe 540 900 540 1900 200
  sleep 1
}
# back_from_picture: leaves a picture shown full screen; when none opened (the picture had not
# loaded), BACK would leave the location instead, so nothing is pressed
back_from_picture() {
  if find_xy text WEATHER > /dev/null; then
    echo "no full-screen picture opened after shot $N" | tee -a "$OUT/notes.txt"
  else
    adb shell input keyevent 4
  fi
}
add_station() {
  tap content-desc "Add location" || return 1
  sleep 3
  adb shell input text "$1"
  sleep 3
  shot "search-$1"
  tap text "$1" TextView || return 1
  sleep 2
}

# pixels per dp, to work out where a word of a report sits
DENSITY=$(adb shell wm density | awk '/density/ {d=$NF} END {printf "%.4f", d / 160}')
echo "density $DENSITY"

adb install -r allmetar.apk || exit 1
adb logcat -c
# no "isn't responding" dialogs from the emulator's own apps over the app under test
adb shell settings put global hide_error_dialogs 1
sleep 20   # let the freshly booted system settle
adb shell am start -W -n $PKG/.MainActivity
sleep 4
dump
shot empty

add_station CYWG
sleep 25
shot list-one
add_station KGFK
add_station CKK7
add_station KMSP
sleep 35
shot list-three
# the name in the corner is typed out, the app's and the section's in turn
shot corner-a
sleep 1.2
shot corner-b
sleep 1.2
shot corner-c
sleep 1.2
shot corner-d

# --- weather watch of one location: on (asks for notifications), visibility at or above 1 SM
long_press text CYWG TextView
sleep 2
shot menu
tap text "Weather watch"
sleep 2
shot watch-off
tap text "WATCH IS OFF"
sleep 3
shot watch-permission
if tap_if text "Allow"; then
  sleep 2
else
  echo "no notification permission dialog; granting it directly" | tee -a "$OUT/notes.txt"
  adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
fi
tap text VISIBILITY
sleep 2
tap text "At or above"
sleep 1
type_into 0 "1"
shot watch-target-dialog
tap text "~save"
sleep 2
shot watch-on
adb shell input keyevent 4
sleep 2
shot list-with-watch

# --- Canadian aerodrome: now, daylight, edit, own fields
tap text CYWG TextView
sleep 4
tap text AERODROME
sleep 2
shot cywg-aerodrome
if scroll_to content-desc "Daylight"; then
  adb shell input swipe 540 1700 540 1300 300; sleep 1
  shot cywg-daylight
else
  echo "NO DAYLIGHT BAR" | tee -a "$OUT/problems.txt"
fi
adb shell input swipe 540 900 540 1800 200; adb shell input swipe 540 900 540 1800 200; adb shell input swipe 540 900 540 1800 200; sleep 2
tap text "EDIT AERODROME DATA"
sleep 2
shot edit-mode
tap text "+ ADD FREQUENCY"
sleep 2
type_into 0 "FBO"
type_into 1 "122.95"
shot add-frequency-dialog
tap text "~save"
sleep 2
if scroll_to text "+ ADD FIELD"; then
  tap text "+ ADD FIELD"
  sleep 2
  type_into 0 "Circuit"
  type_into 1 "Left%shand,%s1000%sft%sAGL"
  tap text "~save"
  sleep 2
  shot edit-mode-with-field
fi
adb shell input keyevent 4
sleep 2

# --- chart pack: import made-up drawings through the system file picker
python3 tools/make_test_pack.py allmetar-test-charts.zip
adb push allmetar-test-charts.zip /sdcard/Download/allmetar-test-charts.zip
sleep 3
# back to the top of the page first (the last of these may pull to refresh, which is harmless)
adb shell input swipe 540 900 540 1800 200; adb shell input swipe 540 900 540 1800 200; adb shell input swipe 540 900 540 1800 200
sleep 2
if scroll_to text "IMPORT CFS CHARTS"; then
  tap text "IMPORT CFS CHARTS"
  sleep 5
  if pick_file allmetar-test-charts.zip; then
    sleep 8
    shot charts-imported
    if scroll_to content-desc "AERODROME SKETCH"; then
      adb shell input swipe 540 1500 540 1100 300; sleep 1
      shot chart-sketch
      # a refresh redraws the page; the chart has to stay where it is
      adb shell cmd jobscheduler run -f $PKG 1 > /dev/null 2>&1
      sleep 0.4
      shot chart-while-refreshing-1
      shot chart-while-refreshing-2
      shot chart-while-refreshing-3
      sleep 12
      shot chart-after-refresh
      tap content-desc "AERODROME SKETCH"
      sleep 3
      shot chart-fullscreen
      back_from_picture
      sleep 2
    else
      echo "CHART NOT SHOWN AFTER IMPORT" | tee -a "$OUT/problems.txt"
    fi
  fi
else
  echo "IMPORT BUTTON NOT FOUND" | tee -a "$OUT/problems.txt"
fi
scroll_to text "~NOTAMS"
adb shell input swipe 540 1700 540 900 400; sleep 1
shot cywg-notams
press_in text "~Q) CZ" 230 92
sleep 2
shot decode-notam-qualifier
tap text AERODROME; sleep 1

# --- WEATHER: TAF on top, then the current METAR taken apart, then the raw reports folded away
swipe_left
sleep 4
if ! find_xy text '/TAF (AMD |COR )?CYWG[\s\S]*' TextView > /dev/null; then
  echo "the first swipe to the weather tab did not take" | tee -a "$OUT/notes.txt"
  swipe_left
  sleep 4
fi
shot swiped-to-weather
press_in text '/TAF (AMD |COR )?CYWG[\s\S]*' 120 137
sleep 2
shot decode-taf-change-group
tap text WEATHER; sleep 1
if scroll_to content-desc "~Cloud cover"; then
  adb shell input swipe 540 1700 540 1500 300; sleep 1
  shot cywg-cloud-cover
else
  echo "NO CLOUD COVER DRAWING" | tee -a "$OUT/problems.txt"
fi
if scroll_to content-desc "Wind on the runways"; then
  adb shell input swipe 540 1700 540 1000 300; sleep 1
  shot cywg-runway-compass-a
  sleep 0.4
  shot cywg-runway-compass-b
  # under it: what the wind means for each runway, then the METAR as it was sent
  adb shell input swipe 540 1700 540 1100 300; sleep 1
  shot cywg-current-metar
  if find_xy text '/(METAR |SPECI )?CYWG \d{6}Z .*' TextView > /dev/null; then
    # the altimeter setting also says the pressure altitude, the temperature the density altitude
    if press_word text '/(METAR |SPECI )?CYWG \d{6}Z .*' 'A\d{4}'; then
      sleep 2
      shot decode-altimeter-with-pressure-altitude
      tap text WEATHER; sleep 1
    fi
    if press_word text '/(METAR |SPECI )?CYWG \d{6}Z .*' 'M?\d{2}/M?\d{2}'; then
      sleep 2
      shot decode-temperature-with-density-altitude
      tap text WEATHER; sleep 1
    fi
  else
    echo "NO RAW METAR UNDER THE RUNWAYS" | tee -a "$OUT/problems.txt"
  fi
  dump
  if grep -q 'text="PRESS ALT"' ui.xml; then
    echo "THE METAR IN WORDS IS STILL THERE" | tee -a "$OUT/problems.txt"
  fi
else
  echo "NO RUNWAY COMPASS" | tee -a "$OUT/problems.txt"
fi
# a Canadian aerodrome with an ATIS: its frequency and the way to NAV CANADA's page
dump
if grep -q 'text="OPEN NC-AEROVIEW"' ui.xml; then
  shot cywg-atis-link
else
  echo "NO ATIS LINK FOR CYWG" | tee -a "$OUT/problems.txt"
fi
if scroll_to content-desc "Open reports"; then
  shot cywg-reports-closed
  tap content-desc "Open reports"; sleep 2
  adb shell input swipe 540 1700 540 1100 300; sleep 1
  shot cywg-reports-open
  if find_xy text '/(METAR |SPECI )?CYWG \d{6}Z .*' TextView > /dev/null; then
    press_in text '/(METAR |SPECI )?CYWG \d{6}Z .*' 330 46
    sleep 2
    shot decode-metar-wind
    tap text WEATHER; sleep 1
  else
    echo "NO METAR LINE AMONG THE REPORTS" | tee -a "$OUT/problems.txt"
  fi
  if find_xy text '/[\s\S]* UU?A /OV[\s\S]*' TextView > /dev/null; then
    press_in text '/[\s\S]* UU?A /OV[\s\S]*' 560 46
    sleep 2
    shot decode-pirep
    tap text WEATHER; sleep 1
  else
    echo "no pilot report near CYWG at the moment" | tee -a "$OUT/notes.txt"
  fi
else
  echo "NO REPORTS FOLD" | tee -a "$OUT/problems.txt"
fi

# --- radar, charts and upper winds follow the reports
if scroll_to content-desc "Radar"; then
  adb shell input swipe 540 1700 540 1200 300; sleep 6
  shot cywg-radar
  tap text RAIN; sleep 6
  shot cywg-radar-rain
  tap content-desc "Radar"; sleep 3
  shot radar-fullscreen
  back_from_picture
  sleep 2
else
  echo "NO RADAR PICTURE" | tee -a "$OUT/problems.txt"
  shot no-radar
fi
if scroll_to content-desc "GFA"; then
  adb shell input swipe 540 1700 540 900 300; sleep 6
  shot cywg-gfa
  tap text "ICING & TURB"; sleep 6
  shot cywg-gfa-turb
else
  echo "NO GFA PICTURE" | tee -a "$OUT/problems.txt"
  shot no-gfa
fi
if scroll_to text "UPPER WINDS"; then
  adb shell input swipe 540 1700 540 1000 300; sleep 2
  shot cywg-upper-winds
else
  echo "NO UPPER WINDS SECTION" | tee -a "$OUT/problems.txt"
fi

# --- fires and smoke are folded away until asked for
if scroll_to content-desc "Open fire and smoke"; then
  shot cywg-fire-closed
  tap content-desc "Open fire and smoke"; sleep 3
  if scroll_to content-desc "Fire and smoke"; then
    adb shell input swipe 540 1700 540 1000 300; sleep 10
    shot cywg-fire
    tap text ALOFT; sleep 2
    tap text "+24H"; sleep 8
    shot cywg-fire-aloft-24h
    tap text SURFACE; sleep 2
    tap text "+48H"; sleep 8
    shot cywg-fire-surface-48h
    tap content-desc "Fire and smoke"; sleep 3
    shot fire-fullscreen
    back_from_picture
    sleep 2
  else
    echo "NO FIRE AND SMOKE MAP" | tee -a "$OUT/problems.txt"
    shot no-fire-map
  fi
else
  echo "NO FIRE AND SMOKE FOLD" | tee -a "$OUT/problems.txt"
fi

# --- history: reports and the pictures that were looked at above
if scroll_to content-desc "Open history"; then
  shot cywg-history-closed
  tap content-desc "Open history"
  sleep 3
  adb shell input swipe 540 1700 540 900 400; sleep 1
  shot cywg-history-open
  if tap_if content-desc "~GFA " || tap_if content-desc "~RADAR"; then
    sleep 3
    shot history-picture
    back_from_picture
    sleep 2
  else
    echo "NO PICTURE IN THE HISTORY" | tee -a "$OUT/problems.txt"
  fi
  adb shell input swipe 540 1900 540 300 200; adb shell input swipe 540 1900 540 300 200; sleep 1
  shot cywg-history-further
else
  echo "NO HISTORY FOLD" | tee -a "$OUT/problems.txt"
fi

# --- swipe back to the aerodrome; pull down to refresh inside a location
swipe_right
sleep 2
shot swiped-to-aerodrome
swipe_left
sleep 2
adb shell input swipe 540 900 540 1800 200; adb shell input swipe 540 900 540 1800 200; adb shell input swipe 540 900 540 1800 200; adb shell input swipe 540 900 540 1800 200
sleep 1
adb shell input swipe 540 700 540 1700 2500 &
sleep 1.6
shot pulling-to-refresh
wait
sleep 12
tap text WATCH
sleep 2
shot watch-from-location
adb shell input keyevent 4
sleep 1
adb shell input keyevent 4
sleep 2

# --- US aerodrome (no in-app NOTAMs, no upper winds) and a strip without its own reports
tap text KGFK TextView
sleep 3
tap text AERODROME
sleep 2
shot kgfk-aerodrome
tap text WEATHER
sleep 6
shot kgfk-weather
adb shell input swipe 540 1800 540 700 400; sleep 1
shot kgfk-weather-2
adb shell input swipe 540 1800 540 700 400; sleep 1
shot kgfk-weather-3
if scroll_to content-desc "Open reports"; then
  tap content-desc "Open reports"; sleep 2
  adb shell input swipe 540 1700 540 1000 300; sleep 1
  shot kgfk-reports
  if find_xy text '/[\s\S]* UU?A /OV[\s\S]*' TextView > /dev/null; then
    press_in text '/[\s\S]* UU?A /OV[\s\S]*' 300 46
    sleep 2
    shot kgfk-decode-pirep
    tap text WEATHER; sleep 1
  fi
fi
if scroll_to content-desc "GFA"; then
  adb shell input swipe 540 1700 540 1000 300; sleep 8
  shot kgfk-gfa
fi
if scroll_to content-desc "Open fire and smoke"; then
  tap content-desc "Open fire and smoke"; sleep 3
  if scroll_to content-desc "Fire and smoke"; then
    adb shell input swipe 540 1700 540 1000 300; sleep 10
    shot kgfk-fire
  fi
fi
adb shell input keyevent 4
sleep 2
# --- a large US airport: runways where they lie, and the ATIS as text
tap text KMSP TextView
sleep 3
tap text WEATHER
sleep 6
if scroll_to content-desc "Wind on the runways"; then
  adb shell input swipe 540 1700 540 1000 300; sleep 1
  shot kmsp-runways-a
  sleep 0.5
  shot kmsp-runways-b
fi
if scroll_to text ATIS; then
  adb shell input swipe 540 1700 540 900 300; sleep 1
  shot kmsp-atis
  if find_xy text '/[A-Z]{3} (ARR |DEP |ATIS )?INFO [A-Z] \d{4}Z\.[\s\S]*' TextView > /dev/null; then
    press_word text '/[A-Z]{3} (ARR |DEP |ATIS )?INFO [A-Z] \d{4}Z\.[\s\S]*' 'INFO' && { sleep 2; shot decode-atis-info; tap text WEATHER; sleep 1; }
    press_word text '/[A-Z]{3} (ARR |DEP |ATIS )?INFO [A-Z] \d{4}Z\.[\s\S]*' 'A\d{4}' && { sleep 2; shot decode-atis-altimeter; tap text WEATHER; sleep 1; }
    press_word text '/[A-Z]{3} (ARR |DEP |ATIS )?INFO [A-Z] \d{4}Z\.[\s\S]*' '(RWYS?|RY),?' && { sleep 2; shot decode-atis-runway; tap text WEATHER; sleep 1; }
  else
    echo "NO ATIS TEXT FOR KMSP" | tee -a "$OUT/problems.txt"
  fi
else
  echo "NO ATIS SECTION FOR KMSP" | tee -a "$OUT/problems.txt"
fi
adb shell input keyevent 4
sleep 2
tap text CKK7 TextView
sleep 3
tap text WEATHER
sleep 3
shot ckk7-weather
if scroll_to content-desc "Wind on the runways"; then
  adb shell input swipe 540 1700 540 1000 300; sleep 1
  shot ckk7-runways
fi
adb shell input swipe 540 900 540 1900 200; adb shell input swipe 540 900 540 1900 200; sleep 1
tap text AERODROME
sleep 2
shot ckk7-aerodrome
adb shell input keyevent 4
sleep 2

# --- TOOLS: the flight computer
tap content-desc "Switch section"
sleep 2
shot tools-menu
adb shell input swipe 540 1900 540 900 400; sleep 1
shot tools-menu-2
adb shell input swipe 540 900 540 1900 200; adb shell input swipe 540 900 540 1900 200; sleep 1

if open_tool "Pressure and density altitude"; then
  shot tool-altitude-empty
  tap text "USE A LOCATION"; sleep 2
  shot tool-pick-location
  tap text "~CYWG  "; sleep 2
  shot tool-altitude
  back_to_menu
fi
if open_tool "Runway wind components"; then
  tap text "USE A LOCATION"; sleep 2
  tap text "~CYWG  "; sleep 2
  shot tool-runway-picker
  tap_if text "36" || tap_if text "31" || echo "NO RUNWAY PICKER" | tee -a "$OUT/problems.txt"
  sleep 2
  shot tool-runway-wind
  back_to_menu
fi
if open_tool "Heading and groundspeed"; then
  fill_fields 270 100 320 25 3
  shot tool-heading
  back_to_menu
fi
if open_tool "True airspeed"; then
  fill_fields 95 6500 -5
  shot tool-true-airspeed
  back_to_menu
fi
if open_tool "Time, speed, distance"; then
  fill_fields 87 105
  shot tool-time
  back_to_menu
fi
if open_tool "Top of descent"; then
  fill_fields 5500 500 110
  shot tool-descent
  back_to_menu
fi
if open_tool "Weight and balance"; then
  shot tool-balance-empty
  type_at "Weight of Empty aircraft" 1120
  type_at "Arm of Empty aircraft" 32.5
  type_at "Weight of Front seats" 340
  type_at "Arm of Front seats" 39
  type_at "Weight of Fuel" 150
  type_at "Arm of Fuel" 42.2
  if scroll_to content-desc "Maximum weight" EditText; then
    type_at "Maximum weight" 1670
    type_at "Forward CG limit" 31
    type_at "Aft CG limit" 36.5
  fi
  adb shell input swipe 540 1700 540 700 400; sleep 1
  shot tool-balance
  back_to_menu
fi
if open_tool "Trip planner"; then
  fill_fields 105 6.1
  tap text "+ ADD LEG"; sleep 2
  tap class android.widget.EditText - 0; sleep 1.5
  adb shell input text "CYWG"; sleep 0.6
  adb shell input keyevent 61; sleep 0.6
  adb shell input text "CYBR"; sleep 0.6
  adb shell input keyevent 4; sleep 1.5
  tap text "LOOK UP DISTANCE AND COURSE"; sleep 2
  shot trip-leg-looked-up
  if scroll_to content-desc "Altitude" EditText; then
    type_at "Altitude" 4500
    if scroll_to text "USE THE UPPER WINDS"; then
      tap text "USE THE UPPER WINDS"; sleep 3
      shot trip-leg-winds
    fi
  fi
  tap text "~save"; sleep 2
  shot tool-trip
  back_to_menu
fi
if open_tool "Holding entry"; then
  fill_fields 270 140
  shot tool-hold
  tap text LEFT; sleep 1
  shot tool-hold-left
  back_to_menu
fi
if open_tool "Unit conversions"; then
  fill_fields 100
  shot tool-conversions
  back_to_menu
fi
tap content-desc "Switch section"
sleep 2
shot back-in-information

# --- the light look: black on white, everywhere, and back
if tap content-desc "Light mode"; then
  sleep 3
  shot light-list
  tap text CYWG TextView
  sleep 3
  tap text AERODROME; sleep 2
  shot light-aerodrome
  if scroll_to content-desc "~daylight"; then
    shot light-daylight
  fi
  adb shell input swipe 540 900 540 1900 200; adb shell input swipe 540 900 540 1900 200; sleep 1
  tap text WEATHER; sleep 4
  shot light-weather
  if scroll_to content-desc "Wind on the runways"; then
    adb shell input swipe 540 1700 540 900 300; sleep 1
    shot light-runways
    if press_word text '/(METAR |SPECI )?CYWG \d{6}Z .*' '\d{5}(G\d{2})?KT'; then
      sleep 2
      shot light-decode
      tap text WEATHER; sleep 1
    fi
  fi
  if scroll_to content-desc "Radar"; then
    adb shell input swipe 540 1700 540 1000 300; sleep 6
    shot light-radar
  fi
  adb shell input keyevent 4
  sleep 2
  tap content-desc "Switch section"; sleep 2
  shot light-tools
  if open_tool "Runway wind components"; then
    shot light-tool
    back_to_menu
  fi
  tap content-desc "Switch section"; sleep 2
  tap content-desc "Dark mode"; sleep 3
  shot dark-again
else
  echo "NO LIGHT MODE SWITCH" | tee -a "$OUT/problems.txt"
fi

# --- background job: state, forced run
adb shell dumpsys jobscheduler > "$OUT/jobs-before.txt" 2>&1
adb shell cmd jobscheduler run -f $PKG 1 > "$OUT/job-run.txt" 2>&1
sleep 20
adb shell dumpsys jobscheduler > "$OUT/jobs-after.txt" 2>&1
grep -n -A25 "$PKG/.UpdateJobService" "$OUT/jobs-before.txt" | head -80 > "$OUT/job-before-summary.txt"
grep -n -A25 "$PKG/.UpdateJobService" "$OUT/jobs-after.txt" | head -80 > "$OUT/job-after-summary.txt"
rm -f "$OUT/jobs-before.txt" "$OUT/jobs-after.txt"
shot after-job

# --- offline: refresh must fail visibly and keep the data
adb shell svc wifi disable; adb shell svc data disable
sleep 5
pull_down
sleep 12
shot offline
# A location added now has no TAF yet. Its watch has to speak up once the forecast arrives.
add_station CYQR
sleep 3
if long_press text CYQR TextView; then
  sleep 2
  tap text "Weather watch"; sleep 2
  tap text "WATCH IS OFF"; sleep 2
  tap_if text "Allow" && sleep 2
  tap text VISIBILITY; sleep 2
  tap text "At or above"; sleep 1
  type_into 0 "1"
  tap text "~save"; sleep 2
  shot watch-set-offline
  adb shell input keyevent 4
  sleep 2
fi
adb shell svc wifi enable; adb shell svc data enable
# no tap here: the app should update by itself once the connection is back
sleep 100
shot online-again-automatic
pull_down
sleep 25
shot online-again
adb shell dumpsys notification --noredact 2> /dev/null | grep -B2 -A12 "pkg=$PKG" | cut -c1-300 | head -60 > "$OUT/notification.txt"
adb shell cmd statusbar expand-notifications
sleep 3
shot notification
if tap text "~CYQR weather watch"; then
  sleep 4
  shot opened-from-notification
  adb shell input keyevent 4
  sleep 2
else
  echo "NO WATCH NOTIFICATION" | tee -a "$OUT/problems.txt"
  adb shell cmd statusbar collapse
  sleep 2
fi
if long_press text CYQR TextView; then
  sleep 2
  tap text "Weather watch"; sleep 2
  shot watch-with-forecast
  adb shell input keyevent 4
  sleep 2
fi

# --- widget: location picker, then try to place it on the home screen
adb shell am start -W -n $PKG/.WidgetConfigActivity --ei appWidgetId 4242
sleep 3
shot widget-picker
adb shell input keyevent 4
adb shell input keyevent 3
sleep 3
shot home
adb shell input swipe 540 1300 540 1300 1200
sleep 2
shot home-longpress
if tap text "Widgets"; then
  sleep 4
  shot widget-sheet
  dump
  if ! python3 tools/ui_find.py ui.xml text "~AllMetar" > /dev/null; then
    tap class android.widget.EditText || tap text "~Search"
    sleep 2
    adb shell input text "AllMetar"
    sleep 4
    shot widget-search
  fi
  tap text "~AllMetar"
  sleep 3
  shot widget-app-open
  dump
  cp ui.xml "$OUT/widget-sheet.xml"
  if xy=$(python3 tools/ui_find.py ui.xml text "~Current METAR") || xy=$(python3 tools/ui_find.py ui.xml content-desc "~Current METAR"); then
    adb shell input tap $xy
    sleep 2
    shot widget-tapped
    if tap text "Add"; then
      sleep 4
    else
      adb shell input draganddrop $xy 540 900 1500
      sleep 4
    fi
    shot widget-after-add
    tap text CYWG TextView
    sleep 5
    adb shell input keyevent 3
    sleep 3
    shot home-with-widget
  fi
fi

# --- diagnostics
adb logcat -d > logcat-all.txt 2>&1
grep -E "FATAL EXCEPTION|AndroidRuntime|$PKG" logcat-all.txt | grep -v -E "AccessibilityNodeInfoDumper|AllMetarPager" | cut -c1-400 | tail -300 > "$OUT/logcat.txt"
if grep -A12 "FATAL EXCEPTION" logcat-all.txt | grep -q "$PKG"; then
  echo "CRASH" | tee -a "$OUT/problems.txt"
  grep -B2 -A40 "FATAL EXCEPTION" logcat-all.txt | head -200 > "$OUT/crash.txt"
fi
adb shell dumpsys appwidget > "$OUT/appwidget.txt" 2>&1
ls -la "$OUT"
exit 0
