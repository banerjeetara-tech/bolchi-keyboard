#!/bin/bash
# try.sh <bolchi.apk> <script>...: puts Bolchi on the pretend phone (signing/phone.sh start) as Tara's screen and runs the scripts. Prints the results and the pictures (base64) in the log.
set -uo pipefail
cd "$(dirname "$0")"; ADB=$ANDROID_HOME/platform-tools/adb; BT=$(ls -d $ANDROID_HOME/build-tools/* | sort -V | tail -1); PLAT=$(ls -d $ANDROID_HOME/platforms/android-3[4-9]* | sort -V | tail -1)
W=$(mktemp -d); keytool -genkeypair -keystore $W/k -storepass testtest -alias t -keyalg RSA -keysize 2048 -validity 9000 -dname CN=t >/dev/null 2>&1
mk(){ # dir package out
  mkdir -p $W/$3; $BT/aapt2 link -o $W/$3.apk -I $PLAT/android.jar --manifest $1/AndroidManifest.xml --rename-manifest-package $2 || exit 1
  javac -nowarn --release 17 -d $W/$3 -cp $PLAT/android.jar $1/*.java 2>&1 | grep -v "^Note\|warning" ; $BT/d8 --release --min-api 28 --lib $PLAT/android.jar --output $W/$3 $(find $W/$3 -name '*.class') || exit 1
  (cd $W/$3 && zip -q ../$3.apk classes.dex); $BT/zipalign -f 4 $W/$3.apk $W/$3-a.apk; $BT/apksigner sign --ks $W/k --ks-pass pass:testtest $W/$3-a.apk; $ADB install -r -g $W/$3-a.apk || exit 1; }
mk box com.whatsapp chat; mk box com.tara.notesbox notes; mk trial com.tara.trial trial
$ADB shell wm size 1248x1972; $ADB shell wm density 480; sleep 3
A="$1"; shift; if ! $BT/apksigner verify "$A" >/dev/null 2>&1; then $BT/apksigner sign --ks $W/k --ks-pass pass:testtest "$A"; fi; $ADB install -r "$A" || exit 1
P=com.tara.bolchi; for x in RECORD_AUDIO READ_CONTACTS RECEIVE_SMS POST_NOTIFICATIONS; do $ADB shell pm grant $P android.permission.$x; done
for x in com.tara.trial $P; do $ADB shell cmd appops set --uid $x RECORD_AUDIO allow; $ADB shell cmd appops set $x RECORD_AUDIO allow; done
$ADB shell ime enable $P/.BolchiIME; $ADB shell ime set $P/.BolchiIME; $ADB shell settings put secure show_ime_with_hard_keyboard 1
$ADB shell settings put secure voice_recognition_service com.tara.trial/trial.Ear; $ADB shell settings put global window_animation_scale 0; $ADB shell cmd time_zone_detector set_auto_detection_enabled false 2>/dev/null; $ADB shell setprop persist.sys.timezone Asia/Kolkata; $ADB shell settings put system screen_off_timeout 1800000
$ADB shell cmd tts 2>/dev/null; $ADB shell pm list packages | grep -iE "tts|chrome|quicksearch|messaging|calendar|photos|documentsui|mediapicker" | tr "\n" " "; echo
$ADB push -q pics /sdcard/Pictures/ 2>/dev/null; $ADB shell cmd media_session volume --stream 3 --set 1 >/dev/null 2>&1; $ADB shell "for f in /sdcard/Pictures/pics/*; do am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://\$f >/dev/null; done"
$ADB logcat -c; for s in "$@"; do echo "=== $s"; $ADB shell "rm -rf /data/local/tmp/trialout; mkdir -p /data/local/tmp/trialout; chmod 777 /data/local/tmp/trialout; setenforce 0"; $ADB push -q $s /data/local/tmp/trial.txt >/dev/null; $ADB shell am instrument -w com.tara.trial/trial.Trial
  rm -rf $W/o; $ADB pull -q /data/local/tmp/trialout $W/o >/dev/null; echo "<<<LOG"; cat $W/o/log.txt; echo "LOG>>>"; for f in $W/o/*.webp; do [ -f "$f" ] && echo "PICTURE $(basename $f) $(base64 -w0 $f)"; done; done
echo "=== crashes"; $ADB logcat -d -b crash | head -80; echo "=== bolchi notes"; $ADB shell cat /data/data/$P/shared_prefs/bolchi.xml | grep -E "kbEvents|crash|problem|nextWhy|fixWhy" | cut -c1-1500; $ADB logcat -d -s TRIAL | tail -60
echo "=== tile"; $ADB logcat -d | grep -iE "Background activity|BAL_|HandsFree|TileLifecycle|TileService|CustomTile|ForegroundServiceStart" | grep -v "dumpsys" | cut -c1-260 | tail -60
exit 0
