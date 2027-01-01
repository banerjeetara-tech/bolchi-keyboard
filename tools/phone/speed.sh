#!/bin/bash
# speed.sh <apk url>...: types the same lines in several versions of Bolchi on one and the same pretend phone, right after the update ("fresh") and with the code fully prepared ("ready", as after a night on the charger),
# and prints what the Keyboard diary measured. Only numbers of one run can be compared with each other.
set -uo pipefail
cd "$(dirname "$0")"; source ./setup.sh; P=com.tara.bolchi; mkdir -p $W/v
$ADB shell settings put secure show_ime_with_hard_keyboard 1; $ADB shell settings put global window_animation_scale 0; $ADB shell settings put system screen_off_timeout 1800000
prep(){ $ADB uninstall $P >/dev/null 2>&1; $ADB install "$1" >/dev/null || { echo "NO INSTALL $1"; return 1; }; for x in RECORD_AUDIO READ_CONTACTS RECEIVE_SMS POST_NOTIFICATIONS; do $ADB shell pm grant $P android.permission.$x; done; $ADB shell ime enable $P/.BolchiIME >/dev/null; $ADB shell ime set $P/.BolchiIME >/dev/null; }
run(){ $ADB shell "rm -rf /data/local/tmp/trialout; mkdir -p /data/local/tmp/trialout; chmod 777 /data/local/tmp/trialout; setenforce 0"; $ADB push -q $1 /data/local/tmp/trial.txt >/dev/null; $ADB shell am instrument -w com.tara.trial/trial.Trial >/dev/null; $ADB shell cat /data/local/tmp/trialout/log.txt | grep "PROB\|SEE" | cut -c1-260 | head -4; }
diary(){ $ADB shell input keyevent HOME; sleep 3; $ADB shell am kill com.whatsapp; sleep 3; $ADB shell cat /data/data/$P/shared_prefs/bolchi.xml | grep -oE '[0-9:]{8} typing in [^&]*' | sed 's/&#10;/\n/g' | grep -a typing | tail -${2:-1} | sed "s/^/DIARY $1: /"; }
state(){ sleep 4; $ADB shell dumpsys package dexopt | grep -A3 "\[$P\]" | tr -s ' \n' ' ' | cut -c1-220; echo; }
for ROUND in ${ROUNDS:-1 2}; do for U in "$@"; do case $U in http*) F=$W/v/$(echo $U | grep -oE 'build-[0-9]+').apk; [ -f $F ] || curl -sSfLo $F $U;; *) F=$W/v/new-${U:0:7}.apk; if [ ! -f $F ]; then (cd ../..; git worktree add -q ../new-$U $U; cd ../new-$U; gradle assembleRelease --no-daemon -q; cp app/build/outputs/apk/release/app-release-unsigned.apk $F); unzip -l $F | grep prof; $BT/apksigner sign --ks $W/k --ks-pass pass:testtest $F; fi;; esac; N=$(basename $F .apk)
  prep $F || continue; echo "== round $ROUND $N"; state
  run speed/fast.txt; diary "$N fresh fast"; run speed/slow.txt; diary "$N fresh stops"
  $ADB shell am force-stop $P; $ADB shell cmd package compile -m speed -f $P; state; $ADB shell ime set $P/.BolchiIME >/dev/null
  run speed/fast.txt; diary "$N ready fast"; run speed/slow.txt; diary "$N ready stops"
done; [ $ROUND = 1 ] && run speed/people.txt; done; true
echo "=== preparing"; $ADB logcat -d | grep -iE "artd|dex2oat|ArtService|profile" | grep -i "bolchi\|error\|fail" | cut -c1-260 | tail -25; echo "=== crashes"; $ADB logcat -d -b crash | head -40; exit 0
