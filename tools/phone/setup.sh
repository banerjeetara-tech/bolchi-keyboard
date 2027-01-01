#!/bin/bash
# setup.sh (read by speed.sh): the stand-in apps and the screen. As try.sh: puts Bolchi on the pretend phone (signing/phone.sh start) as Tara's screen and runs the scripts. Prints the results and the pictures (base64) in the log.
ADB=$ANDROID_HOME/platform-tools/adb; BT=$(ls -d $ANDROID_HOME/build-tools/* | sort -V | tail -1); PLAT=$(ls -d $ANDROID_HOME/platforms/android-3[4-9]* | sort -V | tail -1)
W=$(mktemp -d); keytool -genkeypair -keystore $W/k -storepass testtest -alias t -keyalg RSA -keysize 2048 -validity 9000 -dname CN=t >/dev/null 2>&1
mk(){ # dir package out
  mkdir -p $W/$3; $BT/aapt2 link -o $W/$3.apk -I $PLAT/android.jar --manifest $1/AndroidManifest.xml --rename-manifest-package $2 || exit 1
  javac -nowarn --release 17 -d $W/$3 -cp $PLAT/android.jar $1/*.java 2>&1 | grep -v "^Note\|warning" ; $BT/d8 --release --min-api 28 --lib $PLAT/android.jar --output $W/$3 $(find $W/$3 -name '*.class') || exit 1
  (cd $W/$3 && zip -q ../$3.apk classes.dex); $BT/zipalign -f 4 $W/$3.apk $W/$3-a.apk; $BT/apksigner sign --ks $W/k --ks-pass pass:testtest $W/$3-a.apk; $ADB install -r -g $W/$3-a.apk || exit 1; }
mk box com.whatsapp chat; mk box com.tara.notesbox notes; mk trial com.tara.trial trial
$ADB shell wm size 1248x1972; $ADB shell wm density 480; sleep 3
