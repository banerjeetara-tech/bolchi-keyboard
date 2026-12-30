#!/bin/bash
# sign.sh <unsigned app> <signed app>
# Signs Bolchi with the NEW key and puts the handover note inside, so a phone that has the old key's Bolchi accepts it as an update and afterwards accepts the new key only.
# From GitHub's locked secrets (never printed, never in the repo): BOLCHIKEY = the locked key text from the key page, BOLCHICODE = the 20 numbers that open it.
# OLDKS = the old, public key file: needed only until signing/handover.lineage is in the repo.
set -euo pipefail
IN=$1; OUT=$2; HERE=$(cd "$(dirname "$0")" && pwd)
D=$(mktemp -d); trap 'rm -rf "$D"' EXIT; umask 077
die(){ echo "STOP: $1"; exit 1; }
[ -n "${BOLCHIKEY:-}" ] || die "the secret BOLCHIKEY is missing on GitHub"
[ -n "${BOLCHICODE:-}" ] || die "the secret BOLCHICODE is missing on GitHub"
CODE=$(printf %s "$BOLCHICODE" | tr -cd 0-9)
[ "${#CODE}" = 20 ] || die "BOLCHICODE does not hold 20 numbers"
T=$(printf %s "$BOLCHIKEY" | tr -d '[:space:]')
[[ "$T" =~ ^(BOLCHI1\.([A-Za-z0-9+/=]+)\.([A-Za-z0-9+/=]+))\.([0-9a-f]{12})$ ]] || die "BOLCHIKEY is not the whole text from the key page"
[ "$(printf %s "${BASH_REMATCH[1]}" | sha256sum | cut -c1-12)" = "${BASH_REMATCH[4]}" ] || die "part of BOLCHIKEY is missing or changed"
printf %s "${BASH_REMATCH[2]}" | base64 -d > "$D/locked.der"
printf %s "${BASH_REMATCH[3]}" | base64 -d > "$D/cert.der"
export CODE; openssl pkcs8 -inform DER -in "$D/locked.der" -passin env:CODE -out "$D/key.pem" 2>/dev/null || die "the numbers in BOLCHICODE do not open BOLCHIKEY"
openssl pkcs8 -topk8 -nocrypt -in "$D/key.pem" -outform DER -out "$D/key.pk8"; openssl x509 -inform DER -in "$D/cert.der" -out "$D/cert.pem"
[ "$(openssl pkey -in "$D/key.pem" -pubout)" = "$(openssl x509 -in "$D/cert.pem" -noout -pubkey)" ] || die "key and certificate do not belong together"
export NEWFP=$(sha256sum "$D/cert.der" | cut -c1-64); NAME=${NEWFP:0:8}; echo "New key: ${NAME^^}"
export OLDFP=$(tr -d '[:space:]' < "$HERE/old-cert.sha256")
# after the first release the new key's fingerprint stands in the repo: another key by mistake (an old spare, a second try) then stops here
if [ -f "$HERE/new-cert.sha256" ]; then [ "$(tr -d '[:space:]' < "$HERE/new-cert.sha256")" = "$NEWFP" ] || die "this is not the key Bolchi was released with"; fi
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
if [ -n "${NOTE_OUT:-}" ]; then cp "$LIN" "$NOTE_OUT/handover.lineage"; echo "$NEWFP" > "$NOTE_OUT/new-cert.sha256"; fi      # public, both belong in signing/ after the first release
