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
    # a slow emulator sometimes shows "<some system app> isn't responding" on top of everything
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
add_station() {
  tap content-desc "Add location" || return 1
  sleep 3
  adb shell input text "$1"
  sleep 3
  shot "search-$1"
  tap text "$1" TextView || return 1
  sleep 2
}

adb install -r allmetar.apk || exit 1
adb logcat -c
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
sleep 30
shot list-three

# --- weather watch: on, visibility at or above 1 SM (nearly every report meets it; LIFR stays red)
tap text WATCH
sleep 2
shot watch-off
tap text "WATCH IS OFF"
sleep 1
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

# --- Canadian aerodrome: view, edit, own fields, decode
tap text CYWG TextView
sleep 4
tap text AERODROME
sleep 2
shot cywg-aerodrome
tap text "EDIT AERODROME DATA"
sleep 2
shot edit-mode
tap text ATIS TextView
sleep 2
shot edit-frequency-dialog
tap text "~cancel"
sleep 1
tap text "+ ADD FREQUENCY"
sleep 2
type_into 0 "FBO"
type_into 1 "122.95"
shot add-frequency-dialog
tap text "~save"
sleep 2
adb shell input swipe 540 1900 540 700 400; sleep 1
shot edit-mode-lower
tap text "+ ADD FIELD"
sleep 2
type_into 0 "Circuit"
type_into 1 "Left%shand,%s1000%sft%sAGL"
shot add-field-dialog
tap text "~save"
sleep 2
shot edit-mode-with-field
adb shell input keyevent 4
sleep 2
tap text METAR; sleep 1; tap text AERODROME; sleep 2
shot aerodrome-after-editing
adb shell input swipe 540 1900 540 700 400; sleep 1
shot aerodrome-after-editing-2

# --- chart pack: import made-up drawings through the system file picker
python3 tools/make_test_pack.py allmetar-test-charts.zip
adb push allmetar-test-charts.zip /sdcard/Download/allmetar-test-charts.zip
sleep 3
# back to the top of the page first (the last of these may pull to refresh, which is harmless)
adb shell input swipe 540 900 540 1800 200; adb shell input swipe 540 900 540 1800 200; adb shell input swipe 540 900 540 1800 200
sleep 2
if scroll_to text "IMPORT CFS CHARTS"; then
  shot charts-not-imported
  tap text "IMPORT CFS CHARTS"
  sleep 5
  shot file-picker
  if pick_file allmetar-test-charts.zip; then
    sleep 2
    shot charts-just-picked
    sleep 6
    shot charts-imported
    if scroll_to content-desc "AERODROME SKETCH"; then
      adb shell input swipe 540 1500 540 1100 300; sleep 1
      shot chart-sketch
      tap content-desc "AERODROME SKETCH"
      sleep 3
      shot chart-fullscreen
      adb shell 'input tap 540 1300 & sleep 0.12; input tap 540 1300; wait'
      sleep 2
      shot chart-zoomed
      tap text ROTATE
      sleep 2
      shot chart-rotated
      adb shell input keyevent 4
      sleep 2
      adb shell input swipe 540 1800 540 600 400; sleep 1
      shot chart-procedures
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
press_in text "~Q) CZ" 60 182
sleep 2
shot decode-notam-word
tap text METAR
sleep 2
shot cywg-metar
press_in text "~KT " 330 46
sleep 2
shot decode-metar-wind
tap text METAR; sleep 1
press_in text "~KT " 60 46
sleep 2
shot decode-metar-station
tap text METAR; sleep 1
press_in text "~KT " 480 46
sleep 2
shot decode-metar-third
tap text METAR; sleep 1
press_in text "~KT " 200 92
sleep 2
shot decode-metar-second-line
adb shell input swipe 540 1900 540 600 400; sleep 1
shot cywg-metar-history
adb shell input swipe 540 1900 540 300 200; adb shell input swipe 540 1900 540 300 200; adb shell input swipe 540 1900 540 300 200; sleep 1
shot cywg-metar-history-end
swipe_left
sleep 6
shot swiped-to-taf
adb shell input swipe 540 900 540 1700 200; adb shell input swipe 540 900 540 1700 200; sleep 1
shot cywg-taf
press_in text "~KT " 40 46
sleep 2
shot decode-taf-first
tap text TAF; sleep 1
press_in text "~KT " 120 137
sleep 2
shot decode-taf-change-group
tap text TAF
sleep 1

# --- radar and GFA under the TAF
if scroll_to content-desc "Radar"; then
  adb shell input swipe 540 1700 540 1100 300; sleep 5
  shot cywg-radar
  tap text RAIN; sleep 6
  shot cywg-radar-rain
  tap text SNOW; sleep 4
  tap content-desc "Radar"; sleep 3
  shot radar-fullscreen
  adb shell 'input tap 540 1200 & sleep 0.12; input tap 540 1200; wait'
  sleep 2
  shot radar-zoomed
  adb shell input keyevent 4
  sleep 2
else
  echo "NO RADAR PICTURE" | tee -a "$OUT/problems.txt"
  shot no-radar
fi
if scroll_to content-desc "GFA"; then
  adb shell input swipe 540 1700 540 900 300; sleep 5
  shot cywg-gfa
  tap text "ICING & TURB"; sleep 6
  shot cywg-gfa-turb
  tap text '/\d\d \d\dZ' TextView 1; sleep 6
  shot cywg-gfa-next-time
  tap content-desc "GFA"; sleep 3
  shot gfa-fullscreen
  adb shell input keyevent 4
  sleep 2
else
  echo "NO GFA PICTURE" | tee -a "$OUT/problems.txt"
  shot no-gfa
fi

# --- swipe back through the tabs; pull down to refresh inside a location
shot back-from-fullscreen
adb logcat -d -s AllMetarPager:D | tail -5 > "$OUT/pager-before.txt" 2>&1
swipe_right
sleep 2
adb logcat -d -s AllMetarPager:D | tail -40 > "$OUT/pager-first-swipe.txt" 2>&1
shot swiped-to-metar
swipe_right
sleep 2
shot swiped-to-aerodrome
swipe_left
sleep 2
shot swiped-forward-to-metar
adb shell input swipe 540 900 540 1800 200; adb shell input swipe 540 900 540 1800 200
sleep 1
# hold the pull so the screenshot shows it, then let go
adb shell input swipe 540 700 540 1700 2500 &
sleep 1.6
shot pulling-to-refresh
wait
sleep 1
shot pulled-to-refresh-location
sleep 10
adb shell input keyevent 4
sleep 2

# --- US aerodrome (no in-app NOTAMs) and one without weather reports
tap text KGFK TextView
sleep 3
tap text AERODROME
sleep 2
adb shell input swipe 540 1900 540 900 400; sleep 1
shot kgfk-aerodrome
tap text TAF
sleep 8
shot kgfk-taf
if scroll_to content-desc "GFA"; then
  adb shell input swipe 540 1700 540 1300 300; sleep 6
  shot kgfk-radar-gfa
  tap text SURFACE; sleep 6
  tap text "+9H"; sleep 6
  adb shell input swipe 540 1700 540 1200 300; sleep 2
  shot kgfk-gfa-surface
else
  echo "NO US GFA" | tee -a "$OUT/problems.txt"
  shot kgfk-no-gfa
fi
adb shell input keyevent 4
sleep 2
tap text CKK7 TextView
sleep 3
tap text METAR
sleep 2
shot ckk7-metar
tap text AERODROME
sleep 2
shot ckk7-aerodrome
adb shell input keyevent 4
sleep 2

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
adb shell dumpsys jobscheduler | grep "JobStatus{.*$PKG" > "$OUT/jobs-while-offline.txt" 2>&1
adb shell svc wifi enable; adb shell svc data enable
# no tap here: the app should update by itself once the connection is back
sleep 100
shot online-again-automatic
adb shell dumpsys jobscheduler | grep "JobStatus{.*$PKG" > "$OUT/jobs-back-online.txt" 2>&1
pull_down
sleep 15
shot online-again

# --- long-press menu
dump
if xy=$(python3 tools/ui_find.py ui.xml text KGFK TextView); then
  adb shell input swipe $xy $xy 900
  sleep 2
  shot menu
  adb shell input keyevent 4
  sleep 1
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
