#!/usr/bin/env bash
# Signs an APK with key rotation: the old app key (Android debug key, 1024-bit RSA)
# hands over to the new 4096-bit release key, using APK Signature Scheme v3.
# Android 9+ (all devices, minSdk 28) then accepts the APK as an update of the
# installed keyboard and from then on trusts only the new key.
#
# Does nothing (the APK keeps its old-key signature from Gradle) until the new key's
# secrets exist, so it is safe to run before they are set up.
#
# Usage: tools/signing/sign-rotated.sh <apk>
# Environment:
#   SIGNING_KEYSTORE_FILE  old key (decoded from SIGNING_KEYSTORE_B64)
#   NEW_KEYSTORE_FILE      new key, PKCS12 (decoded from SIGNING_NEW_KEYSTORE_B64)
#   NEW_KEY_PASSWORD       its password (secret SIGNING_NEW_PASSWORD)
set -euo pipefail

apk="$1"
if [ -z "${NEW_KEYSTORE_FILE:-}" ] || [ -z "${SIGNING_KEYSTORE_FILE:-}" ]; then
  echo "No new signing key set up: the APK stays signed with the old key only."
  exit 0
fi

APKSIGNER=$(ls -d "$ANDROID_HOME"/build-tools/*/ | sort -V | tail -1)apksigner
OLD=(--ks "$SIGNING_KEYSTORE_FILE" --ks-key-alias androiddebugkey
     --ks-pass pass:android --key-pass pass:android)
NEW=(--ks "$NEW_KEYSTORE_FILE" --ks-key-alias hackerskeyboard-ng
     --ks-pass env:NEW_KEY_PASSWORD --key-pass env:NEW_KEY_PASSWORD)
lineage="${RUNNER_TEMP:-/tmp}/signing-lineage.bin"

# The lineage says, signed by the old key: "the new key takes over from me".
"$APKSIGNER" rotate --out "$lineage" --old-signer "${OLD[@]}" --new-signer "${NEW[@]}"

# Old key for the v2 signature, new key + lineage for v3. --rotation-min-sdk-version 28:
# rotate on Android 9 and newer (the default, 33, would leave Android 11/12 on the old key).
"$APKSIGNER" sign "${OLD[@]}" --next-signer "${NEW[@]}" \
  --lineage "$lineage" --rotation-min-sdk-version 28 "$apk"

echo "Signed with key rotation (old key -> new key)."
