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
  $ADB install "$2" || die "the old Bolchi does not install at all"; echo "installed: $(ver)"
  U=$($ADB shell stat -c %U /data/data/$P | tr -d '\r')
  $ADB shell "mkdir -p /data/data/$P/shared_prefs && echo '<map><string name=\"ownWords\">kemonacho</string></map>' > /data/data/$P/shared_prefs/bolchi.xml && chown -R $U:$U /data/data/$P/shared_prefs && restorecon -R /data/data/$P"
  $ADB shell ime enable $P/.BolchiIME; $ADB shell ime set $P/.BolchiIME; B=$(ver)
  $ADB install -r "$3" || die "Android refuses the update"
  A=$(ver); echo "updated: $B to $A"; [ "$A" -gt "$B" ] || die "the version did not go up"
  $ADB shell cat /data/data/$P/shared_prefs/bolchi.xml | grep -q kemonacho || die "the learned words are gone"
  $ADB shell settings get secure default_input_method | grep -q $P || die "Bolchi is no longer the chosen keyboard"
  $ADB logcat -c; $ADB shell am start -W -n $P/.SetupActivity | grep -E 'Status|Error' || true; sleep 8
  $ADB logcat -d -b crash | grep -q "$P" && { $ADB logcat -d -b crash | head -30; die "the Bolchi app crashes"; }
  $ADB shell pidof $P >/dev/null || die "the Bolchi app does not stay open"
  $ADB shell cat /data/data/$P/shared_prefs/bolchi.xml | grep -q kemonacho || die "the learned words are gone after opening"
  # the keyboard itself: tap the first text box of the Bolchi app and see whether Bolchi comes up
  K=no; for i in 1 2 3 4; do
    XY=$($ADB exec-out uiautomator dump /dev/tty 2>/dev/null | grep -oE 'class="android.widget.EditText"[^>]*bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | head -1 | sed -E 's/.*\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]"/\1 \2 \3 \4/') || true
    if [ -n "$XY" ]; then set -- $XY; $ADB shell input tap $((($1+$3)/2)) $((($2+$4)/2)); else $ADB shell input swipe 500 1500 500 700; fi; sleep 5
    if $ADB shell dumpsys input_method | grep -q 'mInputShown=true'; then K=yes; break; fi
  done
  [ $K = yes ] || die "the keyboard does not come up"
  if [ -n "${SHOW:-}" ]; then $ADB exec-out screencap -p > shot.png; (command -v convert >/dev/null && convert shot.png -resize 540x -quality 60 shot.jpg && echo "PICTURE $(base64 -w0 shot.jpg)") || ls -l shot.png; fi
  $ADB logcat -d -b crash | grep -q "$P" && { $ADB logcat -d -b crash | head -30; die "the keyboard crashes"; }
  echo "PASS: the update goes in; words, keyboard choice, the app and the keyboard are fine";;
refuse)
  if O=$($ADB install -r -d "$2" 2>&1); then die "it takes an app signed with the old key"; fi
  echo "refused as it should be: $(echo "$O" | grep -oE 'INSTALL_[A-Z_]+[^]]{0,120}' | head -1)";;
esac
