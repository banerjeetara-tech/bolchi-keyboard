#!/bin/bash
# phone.sh start | update <old app> <new app> | refuse <app>: tries an update on a pretend phone (Android emulator) on GitHub, with Android's own installer.
# Why: 162 passed every signature check on a computer and was still refused by Tara's phone (30 Dec 2026). Only a real install shows that.
set -euo pipefail
export ANDROID_AVD_HOME=$HOME/avd; mkdir -p $ANDROID_AVD_HOME
P=com.tara.bolchi; SDK=$ANDROID_HOME; ADB=$SDK/platform-tools/adb; T=$SDK/cmdline-tools/latest/bin
die(){ echo "STOP (pretend phone): $1"; exit 1; }
ver(){ $ADB shell dumpsys package $P | grep -m1 versionCode | sed 's/.*versionCode=\([0-9]*\).*/\1/'; }
case $1 in
start)
  sudo sh -c "echo 'KERNEL==\"kvm\", GROUP=\"kvm\", MODE=\"0666\", OPTIONS+=\"static_node=kvm\"' > /etc/udev/rules.d/99-kvm.rules; udevadm control --reload-rules; udevadm trigger --name-match=kvm"
  # Android 17, like her phone
  L=$($T/sdkmanager --list 2>/dev/null | grep -oE 'system-images;android-[0-9.]+;google_apis;x86_64' | sort -t- -k3 -V | uniq); echo "$L" | tail -4
  I=${IMAGE:-system-images;android-37.0;google_apis;x86_64}; echo "Pretend phone: $I"
  (yes 2>/dev/null || true) | $T/sdkmanager --install emulator platform-tools "$I" >/dev/null 2>&1 || die "no pretend phone to download"
  echo no | $T/avdmanager create avd -n bolchi -k "$I" --force >/dev/null
  nohup $SDK/emulator/emulator -avd bolchi -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 4096 -partition-size 6000 > "$RUNNER_TEMP/emu.log" 2>&1 &
  timeout 420 $ADB wait-for-device || { tail -20 "$RUNNER_TEMP/emu.log"; die "it did not start"; }
  for i in $(seq 1 90); do [ "$($ADB shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break; sleep 4; done
  [ "$($ADB shell getprop sys.boot_completed | tr -d '\r')" = 1 ] || die "it did not finish starting"
  for i in 1 2 3 4 5 6; do $ADB root && break; sleep 8; $ADB wait-for-device; done; sleep 5; $ADB wait-for-device; sleep 10
  [ "$($ADB shell id -u | tr -d '\r')" = 0 ] || die "no full access to it"
  echo "Android $($ADB shell getprop ro.build.version.release | tr -d '\r'), chips $($ADB shell getprop ro.product.cpu.abilist | tr -d '\r')";;
update)
  $ADB uninstall $P >/dev/null 2>&1 || true
  $ADB install "$2" || die "the old Bolchi does not install at all"; B=$(ver); echo "installed: $B"
  U=$($ADB shell stat -c %U /data/data/$P | tr -d '\r')
  $ADB shell "mkdir -p /data/data/$P/shared_prefs && echo '<map><string name=\"ownWords\">kemonacho</string></map>' > /data/data/$P/shared_prefs/bolchi.xml && chown -R $U:$U /data/data/$P/shared_prefs && restorecon -R /data/data/$P" 2>/dev/null
  $ADB shell ime enable $P/.BolchiIME; $ADB shell ime set $P/.BolchiIME; $ADB shell settings put secure show_ime_with_hard_keyboard 1
  $ADB install -r "$3" || die "Android refuses the update"
  A=$(ver); echo "updated: $B to $A"; [ "$A" -gt "$B" ] || die "the version did not go up"
  words(){ local W; W=$($ADB shell cat /data/data/$P/shared_prefs/bolchi.xml); [[ "$W" == *kemonacho* ]] || die "the learned words are gone $1"; }
  crash(){ local C; C=$($ADB logcat -d -b crash); if [[ "$C" == *"$P"* ]]; then head -40 <<<"$C"; die "$1 crashes"; fi; }
  words "after the update"
  C=$($ADB shell settings get secure default_input_method); [[ "$C" == $P/* ]] || die "Bolchi is no longer the chosen keyboard"
  $ADB logcat -b all -c || true
  S=$($ADB shell am start -W -n $P/.SetupActivity 2>&1); [[ "$S" == *"Status: ok"* ]] || { echo "$S"; die "the Bolchi app does not open"; }
  sleep 8; crash "the Bolchi app"
  S=$($ADB shell dumpsys activity activities); [[ "$S" =~ ResumedActivity[^$'\n']*$P/.SetupActivity ]] || die "the Bolchi app does not stay open"
  words "after opening"
  # the keyboard itself: tap the first text box of the Bolchi app; Bolchi's keys must come up
  K=no; for i in 1 2 3 4 5 6; do
    $ADB shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1 || true; X=$($ADB shell cat /sdcard/u.xml 2>/dev/null) || X=
    if [[ "$X" =~ class=\"android.widget.EditText\"[^\>]*bounds=\"\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]\" ]]; then R=("${BASH_REMATCH[@]}"); echo "text box at ${R[*]:1}"
      $ADB shell input tap $(((R[1]+R[3])/2)) $(((R[2]+R[4])/2))
    else echo "no text box in sight, scrolling"; $ADB shell input swipe 160 400 160 150 300; fi
    sleep 5; S=$($ADB shell dumpsys input_method); if [[ "$S" == *mInputShown=true* ]]; then K=yes; break; fi
  done
  if [ -n "${SHOW:-}" ]; then $ADB exec-out screencap -p > shot.png; echo "PICTURE $(base64 -w0 shot.png)"; fi
  crash "the keyboard"
  [ $K = yes ] || { grep -iE 'inputshown|mCurMethodId|mShowRequested' <<<"$S" | head; die "the keyboard does not come up"; }
  echo "PASS: the update goes in; words, keyboard choice, the app and the keyboard are fine";;
refuse)
  O=$($ADB install -r -d "$2" 2>&1) && die "it takes an app signed with the old key"
  [[ "$O" == *INSTALL_FAILED_UPDATE_INCOMPATIBLE* ]] || { echo "$O"; die "not installed, but for another reason than the key"; }
  echo "refused as it should be: signed with the old key";;
esac
