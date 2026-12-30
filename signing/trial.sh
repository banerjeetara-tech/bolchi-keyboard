#!/bin/bash
# trial.sh <unsigned app>: the whole signing once with THROWAWAY keys (old and new), for branches. The result is deleted: a phone must never get it.
set -euo pipefail
IN=$1; D=$(mktemp -d); trap 'rm -rf "$D"' EXIT; cp -r "$(dirname "$0")" "$D/s"; rm -f "$D/s/handover.lineage" "$D/s/new-cert.sha256"
export OLDPASS=trialtrial
keytool -genkeypair -keystore "$D/old.p12" -storetype PKCS12 -storepass:env OLDPASS -alias old -keyalg RSA -keysize 2048 -validity 9000 -dname "CN=Trial old" 2>/dev/null
keytool -exportcert -keystore "$D/old.p12" -storepass:env OLDPASS -alias old 2>/dev/null | sha256sum | cut -c1-64 > "$D/s/old-cert.sha256"
export BOLCHICODE=12345678901234567890
openssl req -x509 -newkey rsa:3072 -nodes -keyout "$D/k.pem" -out "$D/c.der" -outform DER -subj "/CN=Trial new" -days 9000 2>/dev/null
openssl pkcs8 -topk8 -in "$D/k.pem" -v2 aes-256-cbc -v2prf hmacWithSHA256 -iter 1000 -passout env:BOLCHICODE -outform DER -out "$D/l.der"
B="BOLCHI1.$(base64 -w0 < "$D/l.der").$(base64 -w0 < "$D/c.der")"; export BOLCHIKEY="$B.$(printf %s "$B" | sha256sum | cut -c1-12)"
OLDKS="$D/old.p12" NOTE_OUT="$D/s" bash "$D/s/sign.sh" "$IN" "$D/out.apk"
rm "$D/out.apk"; bash "$D/s/sign.sh" "$IN" "$D/out.apk"; echo "again with the kept handover note: fine"
# and it must stop when something is wrong
if BOLCHICODE=12345678901234567891 bash "$D/s/sign.sh" "$IN" "$D/x.apk"; then echo "TRIAL FAILED: a wrong code signed"; exit 1; fi
if BOLCHIKEY="${BOLCHIKEY:0:2500}" bash "$D/s/sign.sh" "$IN" "$D/x.apk"; then echo "TRIAL FAILED: half a key signed"; exit 1; fi
if BOLCHIKEY= bash "$D/s/sign.sh" "$IN" "$D/x.apk"; then echo "TRIAL FAILED: no key signed"; exit 1; fi
[ ! -e "$D/x.apk" ] || { echo "TRIAL FAILED: a file was left"; exit 1; }
echo "Trial signing passed"
