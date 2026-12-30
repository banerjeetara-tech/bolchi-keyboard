#!/bin/bash
# tryout.sh <unsigned app> <out> <out signed with the old key> <old app>...: for branches, which have no real key. A throwaway old key signs the old apps again (in place) and hands over to a throwaway new key,
# so a pretend phone can try the same update as on main. The third file is what a faker could make (same app, old key): the pretend phone must refuse it after the update. All stay on GitHub's machine; never hand them out.
set -euo pipefail
D=$(mktemp -d); trap 'rm -rf "$D"' EXIT; AS=${AS:-apksigner}
for k in old new; do openssl req -x509 -newkey rsa:3072 -nodes -keyout "$D/$k.pem" -out "$D/$k.crt" -subj "/CN=Try-out $k" -days 9000 2>/dev/null; openssl pkcs8 -topk8 -nocrypt -in "$D/$k.pem" -outform DER -out "$D/$k.pk8"; done
OLD="--key $D/old.pk8 --cert $D/old.crt"; NEW="--key $D/new.pk8 --cert $D/new.crt"
"$AS" rotate --out "$D/l" --old-signer $OLD --set-installed-data true --set-shared-uid false --set-permission false --set-rollback false --set-auth false --new-signer $NEW
"$AS" sign --min-sdk-version 28 ${ROT:-} --v1-signing-enabled false --v2-signing-enabled false --v3-signing-enabled true --v4-signing-enabled false --lineage "$D/l" $NEW --out "$2" "$1"
"$AS" sign --min-sdk-version 28 --v4-signing-enabled false $OLD --out "$3" "$1"
for a in "${@:4}"; do "$AS" sign --v3-signing-enabled false --v4-signing-enabled false $OLD --out "$D/a.apk" "$a"; mv "$D/a.apk" "$a"; done
