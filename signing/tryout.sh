#!/bin/bash
# tryout.sh <unsigned app> <out> <out signed with the old key>: for branches. The REAL old key hands over to a throwaway new key, so a pretend phone with the public 161 can try the update.
# The second file is what a faker could make (same app, old public key): the pretend phone must refuse it after the update. Both stay on GitHub's machine; never hand them out.
set -euo pipefail
D=$(mktemp -d); trap 'rm -rf "$D"' EXIT; AS=${AS:-apksigner}; K=app/bolchi.keystore
openssl req -x509 -newkey rsa:3072 -nodes -keyout "$D/k.pem" -out "$D/c.pem" -subj "/CN=Try-out" -days 9000 2>/dev/null; openssl pkcs8 -topk8 -nocrypt -in "$D/k.pem" -outform DER -out "$D/k.pk8"
"$AS" rotate --out "$D/l" --old-signer --ks $K --ks-pass env:OLDPASS --set-installed-data true --set-shared-uid false --set-permission false --set-rollback false --set-auth false --new-signer --key "$D/k.pk8" --cert "$D/c.pem"
"$AS" sign --min-sdk-version 28 ${ROT:-} --v1-signing-enabled false --v2-signing-enabled false --v3-signing-enabled true --v4-signing-enabled false --lineage "$D/l" --key "$D/k.pk8" --cert "$D/c.pem" --out "$2" "$1"
"$AS" sign --min-sdk-version 28 --ks $K --ks-pass env:OLDPASS --v4-signing-enabled false --out "$3" "$1"
