#!/bin/bash
# Imports the signing certificate into a temporary keychain and stores the notarization key, for
# use by ugs-fx/macosx-signing.sh. Does nothing for the secrets that are not configured.
#
# MACOS_CERTIFICATE:          the certificate with its private key, a base64 encoded .p12
# MACOS_CERTIFICATE_PASSWORD: the password of the .p12
# MACOS_NOTARY_KEY_CONTENT:   the content of the App Store Connect API key (.p8)
set -euo pipefail
umask 077

if [ -n "${MACOS_CERTIFICATE:-}" ]; then
  keychain="$RUNNER_TEMP/signing.keychain-db"
  certificate="$RUNNER_TEMP/certificate.p12"
  password=$(uuidgen)
  printf '%s' "$MACOS_CERTIFICATE" | base64 --decode > "$certificate"
  security create-keychain -p "$password" "$keychain"
  security set-keychain-settings -lut 21600 "$keychain"
  security unlock-keychain -p "$password" "$keychain"
  security import "$certificate" -k "$keychain" -P "$MACOS_CERTIFICATE_PASSWORD" -T /usr/bin/codesign
  security set-key-partition-list -S apple-tool:,apple: -s -k "$password" "$keychain" > /dev/null
  security list-keychains -d user -s "$keychain" login.keychain-db
  rm "$certificate"
else
  echo "No signing certificate is configured, the application will not be signed"
fi

if [ -n "${MACOS_NOTARY_KEY_CONTENT:-}" ]; then
  printf '%s\n' "$MACOS_NOTARY_KEY_CONTENT" > "$RUNNER_TEMP/notary-key.p8"
  echo "MACOS_NOTARY_KEY=$RUNNER_TEMP/notary-key.p8" >> "$GITHUB_ENV"
fi
