#!/bin/bash
# sign.sh <unsigned app> <signed app>
# Signs Bolchi with the NEW key and puts the handover note inside, so a phone that has the old key's Bolchi accepts it as an update and afterwards accepts the new key only.
# From GitHub's locked secrets (never printed, never in the repo): BOLCHIKEY = the locked key text from the key page, BOLCHICODE = the 18 numbers that open it.
# signing/expected-key: the first 8 signs of the new key's fingerprint, as the key page showed them to Tara. Without it, or with another key in GitHub, nothing is signed.
# signing/handover.lineage = the handover note from the old key (removed from the repo on 31 Dec 2026). OLDKS = an old key file to write such a note with: only trial.sh uses it, with throwaway keys.
set -euo pipefail
IN=$1; OUT=$2; HERE=$(cd "$(dirname "$0")" && pwd)
D=$(mktemp -d); trap 'rm -rf "$D"' EXIT; umask 077
die(){ echo "STOP: $1"; exit 1; }
[ -n "${BOLCHIKEY:-}" ] || die "the secret BOLCHIKEY is missing on GitHub"
[ -n "${BOLCHICODE:-}" ] || die "the secret BOLCHICODE is missing on GitHub"
CODE=$(printf %s "$BOLCHICODE" | sed 's/০/0/g;s/১/1/g;s/২/2/g;s/৩/3/g;s/৪/4/g;s/৫/5/g;s/৬/6/g;s/৭/7/g;s/৮/8/g;s/৯/9/g' | tr -cd 0-9)
[ "${#CODE}" = 18 ] || die "BOLCHICODE does not hold 18 numbers"
T=$(printf %s "$BOLCHIKEY" | LC_ALL=C tr -cd '!-~')          # line breaks, spaces and invisible signs from copying are dropped; words around the key do no harm
[[ "$T" =~ (BOLCHI1\.([A-Za-z0-9+/=]+)\.([A-Za-z0-9+/=]+))\.([0-9a-f]{12}) ]] || die "BOLCHIKEY is not the whole text from the key page"
[ "$(printf %s "${BASH_REMATCH[1]}" | sha256sum | cut -c1-12)" = "${BASH_REMATCH[4]}" ] || die "part of BOLCHIKEY is missing or changed"
printf %s "${BASH_REMATCH[2]}" | base64 -d > "$D/locked.der"
printf %s "${BASH_REMATCH[3]}" | base64 -d > "$D/cert.der"
export CODE; openssl pkcs8 -inform DER -in "$D/locked.der" -passin env:CODE -out "$D/key.pem" 2>/dev/null || die "the numbers in BOLCHICODE do not open BOLCHIKEY"
openssl pkcs8 -topk8 -nocrypt -in "$D/key.pem" -outform DER -out "$D/key.pk8"; openssl x509 -inform DER -in "$D/cert.der" -out "$D/cert.pem"
[ "$(openssl pkey -in "$D/key.pem" -pubout)" = "$(openssl x509 -in "$D/cert.pem" -noout -pubkey)" ] || die "key and certificate do not belong together"
export NEWFP=$(sha256sum "$D/cert.der" | cut -c1-64); NAME=${NEWFP:0:8}; echo "New key: ${NAME^^}"
export OLDFP=$(tr -d '[:space:]' < "$HERE/old-cert.sha256")
# GitHub must hold the very key whose name Tara reported: a second try or an old spare by mistake stops here, before a phone ever sees it
WANT=$(tr -d '[:space:]' < "$HERE/expected-key" 2>/dev/null | tr a-f A-F) || true
[[ "$WANT" =~ ^[0-9A-F]{8}$ ]] || die "signing/expected-key does not name the key yet"
[ "$WANT" = "${NAME^^}" ] || die "GitHub holds key ${NAME^^}, but Tara's key is $WANT"
LIN="$HERE/handover.lineage"
if [ ! -f "$LIN" ]; then
  [ -n "${OLDKS:-}" ] || die "no handover note and no old key file"
  LIN="$D/handover.lineage"; export OLDPASS
  "${AS:-apksigner}" rotate --out "$LIN" --old-signer --ks "$OLDKS" --ks-pass env:OLDPASS --set-installed-data true --set-shared-uid false --set-permission false --set-rollback false --set-auth false \
    --new-signer --key "$D/key.pk8" --cert "$D/cert.pem"
fi
"${AS:-apksigner}" sign --min-sdk-version 28 ${ROT:-} --v1-signing-enabled false --v2-signing-enabled false --v3-signing-enabled true --v4-signing-enabled false \
  --lineage "$LIN" --key "$D/key.pk8" --cert "$D/cert.pem" --out "$OUT" "$IN"
APP="$OUT" bash "$HERE/gate.sh" || { rm -f "$OUT"; exit 1; }
if [ -n "${NOTE_OUT:-}" ]; then cp "$LIN" "$NOTE_OUT/handover.lineage"; fi      # public (it is inside every app file too); belongs in signing/ after the first release
