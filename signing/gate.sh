#!/bin/bash
# final check before publishing. APP=file OLDFP/NEWFP=public fingerprints written in the repo. Anything unexpected stops the release.
set -euo pipefail
die(){ echo "STOP: $1"; exit 1; }
for f in "$OLDFP" "$NEWFP"; do [[ "$f" =~ ^[0-9a-f]{64}$ ]] || die "fingerprint missing"; done
[ "$OLDFP" != "$NEWFP" ] || die "same key twice"
V=$("${AS:-apksigner}" verify -v --min-sdk-version 28 --print-certs "$APP") || die "file does not verify"
grep -qx 'Verified using v3 scheme (APK Signature Scheme v3): true' <<<"$V" || die "not v3"
if "${AS:-apksigner}" verify --min-sdk-version 24 --max-sdk-version 27 "$APP" >/dev/null 2>&1; then die "old-style signature inside"; fi
# the wording before it differs between versions of the tool ("Signer #1 ...", "V3 Signer: ..."): every signer named must be the new key
S=$(grep 'certificate SHA-256 digest: ' <<<"$V" | sed 's/.*: //' | sort -u) || { echo "$V"; die "no signer"; }
[ "$S" = "$NEWFP" ] || die "signer is not the new key (or not the only one)"
L=$("${AS:-apksigner}" lineage --in "$APP" --print-certs) || die "no handover note"
C=$(grep 'certificate SHA-256 digest: ' <<<"$L" | sed 's/.*: //') || die "empty handover note"
[ "$C" = "$OLDFP"$'\n'"$NEWFP" ] || { echo "$L"; die "handover note is not old then new"; }
P=$(sed -n '/^Signer #1 /,/^Signer #2 /p' <<<"$L" | grep -E 'capability *: true' | sed 's/ *:.*//') || die "old key cannot hand over"
[ "$P" = "Has installed data capability" ] || die "old key still has power"
echo "PASS"
